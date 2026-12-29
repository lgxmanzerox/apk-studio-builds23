package com.example.data.github

import android.util.Base64
import com.example.data.crypto.SodiumSealedBox
import com.example.data.prefs.AppPreferences
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class GitHubClient(private val prefs: AppPreferences) {

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val original = chain.request()
            val isGitHubApi = original.url.host.endsWith("api.github.com")
            val token = if (isGitHubApi) {
                runBlocking { prefs.getDecryptedToken() }
            } else {
                ""
            }
            val builder = original.newBuilder()
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "APK-Studio-Android")
            if (token.isNotBlank() && isGitHubApi) {
                builder.header("Authorization", "Bearer $token")
            }
            chain.proceed(builder.build())
        }
        .build()

    private val noRedirectClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val api: GitHubApiService = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubApiService::class.java)

    suspend fun verifyToken(token: String): GitHubUser = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://api.github.com/user")
            .header("Authorization", "Bearer ${token.trim()}")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "APK-Studio-Android")
            .build()
        noRedirectClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("فشل التحقق من الرمز (${resp.code}): تأكد من صحة Token وصلاحيات repo و workflow")
            }
            val body = resp.body?.string().orEmpty()
            moshi.adapter(GitHubUser::class.java).fromJson(body)
                ?: throw IllegalStateException("تعذر قراءة بيانات حساب GitHub")
        }
    }

    /**
     * Atomically deletes an entire folder (or single file) inside a GitHub repository
     * in a single Git commit using the Git Data API tree replacement.
     */
    suspend fun deleteFolderAtomically(
        repoFullName: String,
        branch: String,
        targetPath: String,
        commitMessage: String = "Delete $targetPath via APK Studio"
    ): String = withContext(Dispatchers.IO) {
        val (owner, repo) = splitRepo(repoFullName)
        val cleanPath = targetPath.trim().trim('/')
        require(cleanPath.isNotBlank()) { "لا يمكن حذف المجلد الجذري بالكامل" }

        val ref = api.getRef(owner, repo, branch)
        val commit = api.getGitCommit(owner, repo, ref.obj.sha)
        val treeResp = api.getGitTree(owner, repo, commit.tree.sha, recursive = 1)

        val entriesToRemove = treeResp.tree.filter { entry ->
            entry.type == "blob" && (entry.path == cleanPath || entry.path.startsWith("$cleanPath/"))
        }
        if (entriesToRemove.isEmpty()) {
            throw IllegalStateException("لم يتم العثور على ملفات داخل المسار: $cleanPath")
        }

        // Rebuild full tree excluding target path entries (without base_tree so removals stick cleanly)
        val remainingEntries = treeResp.tree
            .filter { entry ->
                entry.type == "blob" && entry.path != cleanPath && !entry.path.startsWith("$cleanPath/")
            }
            .map { entry ->
                GitTreeEntry(
                    path = entry.path,
                    mode = entry.mode,
                    type = "blob",
                    sha = entry.sha
                )
            }

        val newTree = api.createTree(owner, repo, CreateTreeRequest(baseTree = null, tree = remainingEntries))
        val newCommit = api.createCommit(
            owner,
            repo,
            CreateCommitRequest(
                message = commitMessage,
                tree = newTree.sha,
                parents = listOf(ref.obj.sha)
            )
        )
        api.updateRef(owner, repo, branch, UpdateRefRequest(sha = newCommit.sha, force = false))
        newCommit.sha
    }

    /**
     * Reads remote repository file SHA map for smart diff uploads (skip unchanged files!).
     */
    suspend fun getRemoteTreeBlobShas(repoFullName: String, branch: String): Map<String, String> =
        withContext(Dispatchers.IO) {
            try {
                val (owner, repo) = splitRepo(repoFullName)
                val ref = api.getRef(owner, repo, branch)
                val commit = api.getGitCommit(owner, repo, ref.obj.sha)
                val tree = api.getGitTree(owner, repo, commit.tree.sha, recursive = 1)
                tree.tree
                    .filter { it.type == "blob" && it.sha != null }
                    .associate { it.path to it.sha!! }
            } catch (_: Exception) {
                emptyMap()
            }
        }

    /**
     * Encrypts and uploads a map of secretName -> secretValue to GitHub Actions Secrets
     * using pure-Kotlin libsodium crypto_box_seal.
     */
    suspend fun uploadSecrets(repoFullName: String, secrets: Map<String, String>) =
        withContext(Dispatchers.IO) {
            val (owner, repo) = splitRepo(repoFullName)
            val pubKey = api.getActionsPublicKey(owner, repo)
            secrets.forEach { (name, value) ->
                val encrypted = SodiumSealedBox.encryptForGitHubSecret(value, pubKey.key)
                val resp = api.putActionsSecret(
                    owner,
                    repo,
                    name,
                    PutSecretRequest(encryptedValue = encrypted, keyId = pubKey.keyId)
                )
                if (!resp.isSuccessful) {
                    throw IllegalStateException("تعذر رفع Secret ($name): كود ${resp.code()}")
                }
            }
        }

    suspend fun saveWorkflowFileToRepo(
        repoFullName: String,
        branch: String,
        fileName: String,
        yamlContent: String,
        commitMessage: String = "Update workflow $fileName"
    ) = withContext(Dispatchers.IO) {
        val (owner, repo) = splitRepo(repoFullName)
        val safeFile = fileName.trim().let { if (it.endsWith(".yml") || it.endsWith(".yaml")) it else "$it.yml" }
        val path = ".github/workflows/$safeFile"
        val existingSha = try {
            api.getFileContent(owner, repo, path, branch).sha
        } catch (_: Exception) {
            null
        }
        val b64 = Base64.encodeToString(yamlContent.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val resp = api.putFile(
            owner,
            repo,
            path,
            PutFileRequest(message = commitMessage, content = b64, branch = branch, sha = existingSha)
        )
        if (!resp.isSuccessful) {
            throw IllegalStateException("فشل حفظ ملف Workflow (${resp.code()})")
        }
    }

    /**
     * Resolves a fresh signed download URL for a GitHub Actions artifact (needed on resume
     * because GitHub's artifact signed redirect URLs expire after ~60 seconds).
     */
    suspend fun resolveArtifactDownloadUrl(repoFullName: String, artifactId: Long): String =
        withContext(Dispatchers.IO) {
            val (owner, repo) = splitRepo(repoFullName)
            val token = prefs.getDecryptedToken()
            val req = Request.Builder()
                .url("https://api.github.com/repos/$owner/$repo/actions/artifacts/$artifactId/zip")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "APK-Studio-Android")
                .build()
            noRedirectClient.newCall(req).execute().use { resp ->
                if (resp.code in 301..308) {
                    val loc = resp.header("Location")
                    if (!loc.isNullOrBlank()) return@withContext loc
                }
                if (resp.isSuccessful) {
                    return@withContext req.url.toString()
                }
                throw IllegalStateException("تعذر الحصول على رابط تحميل Artifact (${resp.code})")
            }
        }

    suspend fun fetchJobLogsText(repoFullName: String, jobId: Long): String = withContext(Dispatchers.IO) {
        val (owner, repo) = splitRepo(repoFullName)
        val resp = api.getJobLogs(owner, repo, jobId)
        if (!resp.isSuccessful) {
            throw IllegalStateException("لا تتوفر Logs حالياً (${resp.code()})")
        }
        val text = resp.body()?.string().orEmpty()
        // Keep last 60KB so UI stays snappy
        if (text.length > 60_000) text.takeLast(60_000) else text
    }

    companion object {
        fun splitRepo(fullName: String): Pair<String, String> {
            val parts = fullName.trim().split("/")
            require(parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                "اسم المستودع غير صالح: $fullName"
            }
            return parts[0] to parts[1]
        }
    }
}
