package com.example.data.git

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.revwalk.RevCommit
import org.eclipse.jgit.storage.file.FileRepositoryBuilder
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import org.eclipse.jgit.treewalk.filter.PathFilter
import java.io.ByteArrayOutputStream
import java.io.File

data class GitFileChange(
    val path: String,
    val status: String, // ADDED, MODIFIED, DELETED, UNTRACKED, CONFLICT
    val isStaged: Boolean
)

data class GitBranchInfo(
    val name: String,
    val fullName: String,
    val isCurrent: Boolean,
    val isRemote: Boolean
)

data class GitCommitInfo(
    val sha: String,
    val shortSha: String,
    val message: String,
    val author: String,
    val timestampMs: Long
)

data class GitSnapshot(
    val isInitialized: Boolean = false,
    val currentBranch: String = "main",
    val remoteUrl: String = "",
    val changes: List<GitFileChange> = emptyList(),
    val branches: List<GitBranchInfo> = emptyList(),
    val commits: List<GitCommitInfo> = emptyList(),
    val tags: List<String> = emptyList(),
    val stashes: List<String> = emptyList()
)

/**
 * Real full Git engine powered by Eclipse JGit for on-device Clone, Pull, Fetch,
 * Push, Status, Diff, Stage/Unstage, Commit, Branching, Merge, History, Tags, and Stash.
 */
class LocalGitEngine {

    private fun creds(token: String) =
        UsernamePasswordCredentialsProvider("x-access-token", token)

    private fun openGit(repoDir: File): Git {
        val gitDir = File(repoDir, ".git")
        val repository = FileRepositoryBuilder()
            .setGitDir(gitDir)
            .readEnvironment()
            .findGitDir(repoDir)
            .build()
        return Git(repository)
    }

    suspend fun cloneRepo(
        cloneUrl: String,
        targetDir: File,
        branch: String?,
        token: String
    ): Unit = withContext(Dispatchers.IO) {
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()
        val cmd = Git.cloneRepository()
            .setURI(cloneUrl)
            .setDirectory(targetDir)
            .setCredentialsProvider(creds(token))
        if (!branch.isNullOrBlank()) {
            cmd.setBranch(branch)
        }
        cmd.call().use { /* closed */ }
    }

    suspend fun initRepo(repoDir: File, remoteUrl: String? = null, initialBranch: String = "main"): Unit =
        withContext(Dispatchers.IO) {
            repoDir.mkdirs()
            Git.init().setDirectory(repoDir).setInitialBranch(initialBranch).call().use { git ->
                if (!remoteUrl.isNullOrBlank()) {
                    val config = git.repository.config
                    config.setString("remote", "origin", "url", remoteUrl)
                    config.setString("remote", "origin", "fetch", "+refs/heads/*:refs/remotes/origin/*")
                    config.save()
                }
            }
        }

    suspend fun readSnapshot(repoDir: File): GitSnapshot = withContext(Dispatchers.IO) {
        val gitDir = File(repoDir, ".git")
        if (!gitDir.exists()) return@withContext GitSnapshot(isInitialized = false)

        openGit(repoDir).use { git ->
            val currentBranch = git.repository.branch ?: "HEAD"
            val remoteUrl = git.repository.config.getString("remote", "origin", "url") ?: ""

            val status = git.status().call()
            val changes = mutableListOf<GitFileChange>()
            status.added.forEach { changes.add(GitFileChange(it, "ADDED", true)) }
            status.changed.forEach { changes.add(GitFileChange(it, "MODIFIED", true)) }
            status.removed.forEach { changes.add(GitFileChange(it, "DELETED", true)) }
            status.modified.forEach { changes.add(GitFileChange(it, "MODIFIED", false)) }
            status.missing.forEach { changes.add(GitFileChange(it, "DELETED", false)) }
            status.untracked.forEach { changes.add(GitFileChange(it, "UNTRACKED", false)) }
            status.conflicting.forEach { changes.add(GitFileChange(it, "CONFLICT", false)) }

            val localBranches = git.branchList().call().map { ref ->
                val short = ref.name.removePrefix("refs/heads/")
                GitBranchInfo(short, ref.name, short == currentBranch, false)
            }
            val remoteBranches = git.branchList()
                .setListMode(org.eclipse.jgit.api.ListBranchCommand.ListMode.REMOTE)
                .call()
                .map { ref ->
                    val short = ref.name.removePrefix("refs/remotes/")
                    GitBranchInfo(short, ref.name, false, true)
                }

            val commits = mutableListOf<GitCommitInfo>()
            try {
                val headId = git.repository.resolve(Constants.HEAD)
                if (headId != null) {
                    val logIter: Iterable<RevCommit> = git.log().setMaxCount(60).call()
                    logIter.forEach { c ->
                        commits.add(
                            GitCommitInfo(
                                sha = c.name,
                                shortSha = c.name.take(7),
                                message = c.shortMessage,
                                author = c.authorIdent?.name ?: "Unknown",
                                timestampMs = c.commitTime.toLong() * 1000L
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                // empty repo without commits yet
            }

            val tags = try {
                git.tagList().call().map { it.name.removePrefix("refs/tags/") }
            } catch (_: Exception) {
                emptyList()
            }

            val stashes = try {
                git.stashList().call().mapIndexed { idx, c -> "stash@{$idx}: ${c.shortMessage}" }
            } catch (_: Exception) {
                emptyList()
            }

            GitSnapshot(
                isInitialized = true,
                currentBranch = currentBranch,
                remoteUrl = remoteUrl,
                changes = changes.sortedWith(compareBy({ !it.isStaged }, { it.path })),
                branches = localBranches + remoteBranches,
                commits = commits,
                tags = tags,
                stashes = stashes
            )
        }
    }

    suspend fun getFileDiff(repoDir: File, filePath: String): String = withContext(Dispatchers.IO) {
        val gitDir = File(repoDir, ".git")
        if (!gitDir.exists()) return@withContext ""
        openGit(repoDir).use { git ->
            val out = ByteArrayOutputStream()
            val entries = git.diff().setPathFilter(PathFilter.create(filePath)).setOutputStream(out).call()
            if (entries.isEmpty()) {
                val file = File(repoDir, filePath)
                if (file.exists() && file.isFile && file.length() < 100_000) {
                    return@withContext file.readLines().take(200).joinToString("\n") { "+$it" }
                }
                return@withContext "لا توجد فروقات نصية لهذا الملف."
            }
            DiffFormatter(out).use { df ->
                df.setRepository(git.repository)
                entries.forEach { df.format(it) }
            }
            out.toString("UTF-8").ifBlank { "لا توجد فروقات نصية." }
        }
    }

    suspend fun stageFile(repoDir: File, path: String) = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            val file = File(repoDir, path)
            if (file.exists()) {
                git.add().addFilepattern(path).call()
            } else {
                git.rm().addFilepattern(path).call()
            }
        }
    }

    suspend fun unstageFile(repoDir: File, path: String) = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            git.reset().addPath(path).call()
        }
    }

    suspend fun stageAll(repoDir: File) = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            git.add().addFilepattern(".").call()
            git.add().setUpdate(true).addFilepattern(".").call()
        }
    }

    suspend fun commit(
        repoDir: File,
        message: String,
        authorName: String,
        authorEmail: String
    ): String = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            val rev = git.commit()
                .setMessage(message.ifBlank { "Update via APK Studio" })
                .setAuthor(authorName.ifBlank { "APK Studio" }, authorEmail.ifBlank { "user@apkstudio.local" })
                .setCommitter(authorName.ifBlank { "APK Studio" }, authorEmail.ifBlank { "user@apkstudio.local" })
                .call()
            rev.name
        }
    }

    suspend fun push(repoDir: File, token: String): String = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            val results = git.push().setCredentialsProvider(creds(token)).call()
            val summary = results.flatMap { it.remoteUpdates }
                .joinToString("\n") { "${it.remoteName}: ${it.status}" }
            summary.ifBlank { "تم الرفع (Push) بنجاح" }
        }
    }

    suspend fun pull(repoDir: File, token: String): String = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            val res = git.pull().setCredentialsProvider(creds(token)).call()
            if (res.isSuccessful) {
                "تم السحب (Pull): ${res.mergeResult?.mergeStatus ?: "محدّث"}"
            } else {
                "تحذير أثناء السحب: ${res.mergeResult?.mergeStatus ?: "راجع التعارضات"}"
            }
        }
    }

    suspend fun fetch(repoDir: File, token: String) = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            git.fetch().setCredentialsProvider(creds(token)).setRemoveDeletedRefs(true).call()
        }
    }

    suspend fun createBranch(repoDir: File, name: String, checkout: Boolean = true) = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            git.branchCreate().setName(name.trim()).call()
            if (checkout) {
                git.checkout().setName(name.trim()).call()
            }
        }
    }

    suspend fun checkoutBranch(repoDir: File, name: String) = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            git.checkout().setName(name.trim()).call()
        }
    }

    suspend fun deleteBranch(repoDir: File, name: String) = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            git.branchDelete().setBranchNames(name.trim()).setForce(false).call()
        }
    }

    suspend fun mergeBranch(repoDir: File, branchName: String): String = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            val targetId = git.repository.resolve(branchName)
                ?: throw IllegalStateException("الفرع غير موجود: $branchName")
            val res = git.merge().include(targetId).call()
            res.mergeStatus.toString()
        }
    }

    suspend fun createTag(repoDir: File, tagName: String, message: String = "") = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            git.tag().setName(tagName.trim()).setMessage(message).call()
        }
    }

    suspend fun stashSave(repoDir: File, message: String = "APK Studio stash") = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            git.stashCreate().setWorkingDirectoryMessage(message).call()
        }
    }

    suspend fun stashPop(repoDir: File) = withContext(Dispatchers.IO) {
        openGit(repoDir).use { git ->
            git.stashApply().call()
            git.stashDrop().call()
        }
    }
}
