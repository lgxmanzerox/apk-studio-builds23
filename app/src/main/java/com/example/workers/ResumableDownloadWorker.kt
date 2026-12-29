package com.example.workers

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.db.AppDatabase
import com.example.data.github.GitHubClient
import com.example.data.prefs.AppPreferences
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Resumable APK/Artifact downloader using HTTP Range requests.
 * Automatically renews expiring GitHub Actions artifact signed URLs on resume,
 * unzips artifact archives to extract APKs, and saves cleanly to Downloads/APKStudio.
 */
class ResumableDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val db = AppDatabase.getInstance(applicationContext)
        val dao = db.downloadDao()
        val job = dao.getJob(jobId) ?: return Result.failure()

        if (job.status == "PAUSED" || job.status == "CANCELLED" || job.status == "COMPLETED") {
            return Result.success()
        }

        val prefs = AppPreferences(applicationContext)
        val gh = GitHubClient(prefs)
        val notifId = 4000 + (jobId.hashCode() and 0x7FFF)

        val tempDir = File(applicationContext.filesDir, "downloads_temp").apply { mkdirs() }
        val tempFile = File(tempDir, "${job.id}.part")

        var existingBytes = if (tempFile.exists()) tempFile.length() else 0L

        setForeground(
            NotificationHelper.buildTransferForegroundInfo(
                applicationContext,
                notifId,
                "تنزيل ${job.fileName}",
                "جارٍ الاتصال وتجديد الرابط...",
                0,
                100,
                indeterminate = true
            )
        )

        dao.updateStatus(jobId, "RUNNING", "")

        try {
            // Always resolve fresh redirect URL for GitHub Actions artifacts (they expire after ~60s)
            val resolvedUrl = if (job.artifactId > 0L) {
                gh.resolveArtifactDownloadUrl(job.repoFullName, job.artifactId)
            } else {
                job.downloadUrl
            }

            val reqBuilder = Request.Builder()
                .url(resolvedUrl)
                .header("User-Agent", "APK-Studio-Android")
            if (existingBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                // If server rejected range (416), check if already complete or restart
                if (resp.code == 416 && existingBytes > 0L) {
                    // Range not satisfiable -> assume file already complete if size matches
                    if (job.totalBytes > 0 && existingBytes >= job.totalBytes) {
                        finalizeDownload(dao, job.id, tempFile, job.fileName, job.isZipArtifact, notifId)
                        return Result.success()
                    } else {
                        tempFile.delete()
                        existingBytes = 0L
                        return Result.retry()
                    }
                }

                if (!resp.isSuccessful && resp.code != 206) {
                    throw IOException("فشل التنزيل (HTTP ${resp.code})")
                }

                val isPartial = resp.code == 206
                if (!isPartial && existingBytes > 0L) {
                    tempFile.delete()
                    existingBytes = 0L
                }

                val contentLength = resp.body?.contentLength() ?: -1L
                val totalBytes = when {
                    isPartial && contentLength > 0 -> existingBytes + contentLength
                    contentLength > 0 -> contentLength
                    else -> job.totalBytes
                }

                dao.updateProgress(jobId, existingBytes, totalBytes)

                val bodyStream = resp.body?.byteStream() ?: throw IOException("الاستجابة فارغة")
                FileOutputStream(tempFile, isPartial).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    var lastReportMs = 0L
                    var downloaded = existingBytes

                    while (true) {
                        if (isStopped) {
                            dao.updateProgress(jobId, downloaded, totalBytes)
                            val fresh = dao.getJob(jobId)
                            if (fresh?.status == "RUNNING") {
                                dao.updateStatus(jobId, "PAUSED", "")
                            }
                            return Result.success()
                        }
                        val read = bodyStream.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastReportMs > 450L) {
                            lastReportMs = now
                            val fresh = dao.getJob(jobId)
                            if (fresh?.status == "PAUSED" || fresh?.status == "CANCELLED") {
                                dao.updateProgress(jobId, downloaded, totalBytes)
                                return Result.success()
                            }
                            dao.updateProgress(jobId, downloaded, totalBytes)
                            val pct = if (totalBytes > 0) ((downloaded * 100) / totalBytes).toInt() else 0
                            setForeground(
                                NotificationHelper.buildTransferForegroundInfo(
                                    applicationContext,
                                    notifId,
                                    "تنزيل ${job.fileName}",
                                    "${formatBytes(downloaded)} / ${if (totalBytes > 0) formatBytes(totalBytes) else "..."}",
                                    pct,
                                    100,
                                    indeterminate = totalBytes <= 0
                                )
                            )
                        }
                    }
                    dao.updateProgress(jobId, downloaded, if (totalBytes > 0) totalBytes else downloaded)
                }
            }

            finalizeDownload(dao, job.id, tempFile, job.fileName, job.isZipArtifact, notifId)
            return Result.success()
        } catch (ce: CancellationException) {
            dao.updateStatus(jobId, "PAUSED", "")
            throw ce
        } catch (io: IOException) {
            dao.updateStatus(jobId, "WAITING_NETWORK", "توقف مؤقتاً بسبب الشبكة — سيتم الاستئناف تلقائياً")
            return Result.retry()
        } catch (e: Exception) {
            dao.updateStatus(jobId, "FAILED", e.message ?: "فشل التنزيل")
            NotificationHelper.showCompletedNotification(
                applicationContext,
                notifId,
                "فشل تنزيل ${job.fileName}",
                e.message ?: "خطأ غير معروف",
                isError = true
            )
            return Result.failure()
        }
    }

    private suspend fun finalizeDownload(
        dao: com.example.data.db.DownloadDao,
        jobId: String,
        tempFile: File,
        fileName: String,
        isZipArtifact: Boolean,
        notifId: Int
    ) {
        val outputDir = File(applicationContext.filesDir, "downloads_ready").apply { mkdirs() }
        var apkFile: File? = null
        var finalSavedPath: String

        if (isZipArtifact) {
            dao.updateStatus(jobId, "EXTRACTING", "")
            val extractDir = File(outputDir, "extracted_$jobId").apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }
            val canonicalRoot = extractDir.canonicalPath
            ZipInputStream(FileInputStream(tempFile)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val target = File(extractDir, entry.name)
                        if (target.canonicalPath.startsWith(canonicalRoot + File.separator)) {
                            target.parentFile?.mkdirs()
                            FileOutputStream(target).use { out -> zis.copyTo(out) }
                            if (target.extension.equals("apk", ignoreCase = true) && apkFile == null) {
                                apkFile = target
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            if (apkFile != null) {
                val exported = saveToDownloads(apkFile!!, apkFile!!.name, "application/vnd.android.package-archive")
                finalSavedPath = exported
                tempFile.delete()
            } else {
                val savedZip = File(outputDir, fileName)
                tempFile.copyTo(savedZip, overwrite = true)
                tempFile.delete()
                finalSavedPath = saveToDownloads(savedZip, fileName, "application/zip")
                apkFile = savedZip
            }
        } else {
            val savedFile = File(outputDir, fileName)
            tempFile.copyTo(savedFile, overwrite = true)
            tempFile.delete()
            val mime = if (fileName.endsWith(".apk", ignoreCase = true)) {
                "application/vnd.android.package-archive"
            } else {
                "application/octet-stream"
            }
            finalSavedPath = saveToDownloads(savedFile, fileName, mime)
            apkFile = savedFile
        }

        val current = dao.getJob(jobId)
        if (current != null) {
            dao.update(
                current.copy(
                    status = "COMPLETED",
                    finalOutputPath = finalSavedPath,
                    extractedApkPath = apkFile?.absolutePath ?: "",
                    downloadedBytes = current.totalBytes.coerceAtLeast(current.downloadedBytes),
                    errorMessage = "",
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        NotificationHelper.showCompletedNotification(
            applicationContext,
            notifId,
            "تم تنزيل التطبيق بنجاح",
            apkFile?.name ?: fileName
        )
    }

    private fun saveToDownloads(source: File, displayName: String, mimeType: String): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/APKStudio")
                }
                val resolver = applicationContext.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(source).use { it.copyTo(out) }
                    }
                    return uri.toString()
                }
            }
            source.absolutePath
        } catch (_: Exception) {
            source.absolutePath
        }
    }

    companion object {
        const val KEY_JOB_ID = "download_job_id"

        fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return String.format("%.1f KB", kb)
            val mb = kb / 1024.0
            return String.format("%.2f MB", mb)
        }
    }
}
