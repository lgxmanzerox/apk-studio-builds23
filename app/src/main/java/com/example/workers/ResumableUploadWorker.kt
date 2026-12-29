package com.example.workers

import android.content.Context
import android.util.Base64
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.db.AppDatabase
import com.example.data.github.CreateBlobRequest
import com.example.data.github.CreateCommitRequest
import com.example.data.github.CreateRefRequest
import com.example.data.github.CreateTreeRequest
import com.example.data.github.DispatchWorkflowRequest
import com.example.data.github.GitHubClient
import com.example.data.github.GitTreeEntry
import com.example.data.github.UpdateRefRequest
import com.example.data.prefs.AppPreferences
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Resumable background uploader using GitHub Git Data API.
 * Persists every uploaded Git blob SHA in Room so interrupted large uploads
 * continue directly from the next un-uploaded file instead of restarting.
 */
class ResumableUploadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val db = AppDatabase.getInstance(applicationContext)
        val uploadDao = db.uploadDao()
        val job = uploadDao.getJob(jobId) ?: return Result.failure()

        if (job.status == "PAUSED" || job.status == "CANCELLED" || job.status == "COMPLETED") {
            return Result.success()
        }

        val prefs = AppPreferences(applicationContext)
        val gh = GitHubClient(prefs)
        val (owner, repo) = try {
            GitHubClient.splitRepo(job.repoFullName)
        } catch (e: Exception) {
            uploadDao.updateJobStatus(jobId, "FAILED", e.message ?: "اسم المستودع غير صالح")
            return Result.failure()
        }

        val notifId = 2000 + (jobId.hashCode() and 0x7FFF)
        setForeground(
            NotificationHelper.buildTransferForegroundInfo(
                applicationContext,
                notifId,
                "رفع إلى ${job.repoFullName}",
                "جارٍ تجهيز الملفات...",
                0,
                job.totalFiles.coerceAtLeast(1),
                indeterminate = true
            )
        )

        uploadDao.updateJobStatus(jobId, "RUNNING", "")

        try {
            val rootDir = File(job.localDirPath)
            val allBlobs = uploadDao.getBlobs(jobId)
            val remoteShas = gh.getRemoteTreeBlobShas(job.repoFullName, job.branch)

            var uploadedCount = allBlobs.count { it.isUploaded }
            var uploadedBytes = allBlobs.filter { it.isUploaded }.sumOf { it.byteSize }

            val pending = allBlobs.filter { !it.isUploaded && !it.isDeleted }
            for (blob in pending) {
                if (isStopped) {
                    val fresh = uploadDao.getJob(jobId)
                    if (fresh?.status == "RUNNING") {
                        uploadDao.updateJobStatus(jobId, "PAUSED", "")
                    }
                    return Result.success()
                }
                val freshJob = uploadDao.getJob(jobId)
                if (freshJob?.status == "PAUSED" || freshJob?.status == "CANCELLED") {
                    return Result.success()
                }

                val file = File(rootDir, blob.relativePath)
                if (!file.exists() || !file.isFile) {
                    uploadDao.markBlobError(jobId, blob.relativePath, "الملف غير موجود")
                    continue
                }

                if (file.length() > MAX_GITHUB_FILE_BYTES) {
                    uploadDao.markBlobError(jobId, blob.relativePath, "يتجاوز حد GitHub (100 MB)")
                    continue
                }

                val bytes = file.readBytes()
                val localGitSha = computeGitBlobSha(bytes)
                val remoteSha = remoteShas[blob.relativePath]

                val finalSha = if (remoteSha != null && remoteSha == localGitSha) {
                    // Unchanged file already exists in remote repository — skip upload!
                    remoteSha
                } else {
                    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    val created = uploadBlobWithRetry(gh, owner, repo, b64)
                    created
                }

                uploadDao.markBlobUploaded(jobId, blob.relativePath, finalSha)
                uploadedCount++
                uploadedBytes += blob.byteSize

                uploadDao.updateJobProgress(jobId, uploadedCount, uploadedBytes)
                setForeground(
                    NotificationHelper.buildTransferForegroundInfo(
                        applicationContext,
                        notifId,
                        "رفع إلى ${job.repoFullName}",
                        "$uploadedCount / ${job.totalFiles} ملف • ${blob.relativePath.substringAfterLast('/')}",
                        uploadedCount,
                        job.totalFiles.coerceAtLeast(1)
                    )
                )
            }

            // Build single atomic tree + commit
            val refreshedBlobs = uploadDao.getBlobs(jobId)
            val missing = refreshedBlobs.count { !it.isUploaded && !it.isDeleted }
            if (missing > 0) {
                uploadDao.updateJobStatus(jobId, "WAITING_NETWORK", "تبقّى $missing ملف — سيتم الاستئناف عند تحسن الاتصال")
                return Result.retry()
            }

            val baseRef = try {
                gh.api.getRef(owner, repo, job.branch)
            } catch (_: Exception) {
                null
            }
            val baseCommit = baseRef?.let {
                try {
                    gh.api.getGitCommit(owner, repo, it.obj.sha)
                } catch (_: Exception) {
                    null
                }
            }

            val treeEntries = refreshedBlobs
                .filter { it.isUploaded && it.gitBlobSha.isNotBlank() && !it.isDeleted }
                .map { b ->
                    val mode = if (b.relativePath.endsWith("gradlew") || b.relativePath.endsWith(".sh")) "100755" else "100644"
                    GitTreeEntry(path = b.relativePath, mode = mode, type = "blob", sha = b.gitBlobSha)
                }

            val newTree = gh.api.createTree(
                owner,
                repo,
                CreateTreeRequest(baseTree = baseCommit?.tree?.sha, tree = treeEntries)
            )
            val parents = if (baseRef != null) listOf(baseRef.obj.sha) else emptyList()
            val newCommit = gh.api.createCommit(
                owner,
                repo,
                CreateCommitRequest(message = job.commitMessage, tree = newTree.sha, parents = parents)
            )

            if (baseRef != null) {
                gh.api.updateRef(owner, repo, job.branch, UpdateRefRequest(sha = newCommit.sha, force = false))
            } else {
                gh.api.createRef(owner, repo, CreateRefRequest(ref = "refs/heads/${job.branch}", sha = newCommit.sha))
            }

            if (job.triggerWorkflow && job.workflowFilePath.isNotBlank()) {
                val wfFile = job.workflowFilePath.substringAfterLast('/')
                try {
                    gh.api.dispatchWorkflow(owner, repo, wfFile, DispatchWorkflowRequest(ref = job.branch))
                } catch (_: Exception) {
                    // Push trigger already starts workflow if configured on push
                }
            }

            uploadDao.markCompleted(jobId, newCommit.sha)
            NotificationHelper.showCompletedNotification(
                applicationContext,
                notifId,
                "اكتمل الرفع إلى ${job.repoFullName}",
                "تم رفع ${job.totalFiles} ملف بـ Commit ${newCommit.sha.take(7)}"
            )
            return Result.success()
        } catch (ce: CancellationException) {
            uploadDao.updateJobStatus(jobId, "PAUSED", "")
            throw ce
        } catch (io: IOException) {
            uploadDao.updateJobStatus(jobId, "WAITING_NETWORK", "انقطع الاتصال: ${io.message ?: "سيتم الاستئناف تلقائياً"}")
            return Result.retry()
        } catch (e: Exception) {
            val isRateOrNetwork = e.message?.contains("429") == true ||
                e.message?.contains("502") == true ||
                e.message?.contains("503") == true ||
                e.message?.contains("504") == true ||
                e.message?.contains("timeout", ignoreCase = true) == true
            return if (isRateOrNetwork && runAttemptCount < 5) {
                uploadDao.updateJobStatus(jobId, "WAITING_NETWORK", "إعادة المحاولة تلقائياً: ${e.message}")
                Result.retry()
            } else {
                uploadDao.updateJobStatus(jobId, "FAILED", e.message ?: "فشل الرفع")
                NotificationHelper.showCompletedNotification(
                    applicationContext,
                    notifId,
                    "توقف الرفع",
                    e.message ?: "حدث خطأ أثناء رفع الملفات",
                    isError = true
                )
                Result.failure()
            }
        }
    }

    private suspend fun uploadBlobWithRetry(
        gh: GitHubClient,
        owner: String,
        repo: String,
        base64Content: String
    ): String {
        var lastError: Exception? = null
        repeat(3) { attempt ->
            try {
                return gh.api.createBlob(owner, repo, CreateBlobRequest(content = base64Content)).sha
            } catch (e: Exception) {
                lastError = e
                kotlinx.coroutines.delay((attempt + 1) * 1500L)
            }
        }
        throw lastError ?: IOException("فشل رفع الملف بعد عدة محاولات")
    }

    private fun computeGitBlobSha(bytes: ByteArray): String {
        val header = "blob ${bytes.size}\u0000".toByteArray(Charsets.US_ASCII)
        val md = MessageDigest.getInstance("SHA-1")
        md.update(header)
        md.update(bytes)
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val KEY_JOB_ID = "upload_job_id"
        private const val MAX_GITHUB_FILE_BYTES = 100L * 1024L * 1024L
    }
}
