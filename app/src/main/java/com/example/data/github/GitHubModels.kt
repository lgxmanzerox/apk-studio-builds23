package com.example.data.github

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GitHubUser(
    val login: String,
    val name: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String = "",
    @Json(name = "public_repos") val publicRepos: Int = 0
)

@JsonClass(generateAdapter = true)
data class GitHubRepo(
    val id: Long,
    val name: String,
    @Json(name = "full_name") val fullName: String,
    val description: String? = null,
    @Json(name = "private") val isPrivate: Boolean = false,
    @Json(name = "default_branch") val defaultBranch: String = "main",
    @Json(name = "clone_url") val cloneUrl: String = "",
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "updated_at") val updatedAt: String = "",
    val size: Long = 0,
    val language: String? = null
)

@JsonClass(generateAdapter = true)
data class CreateRepoRequest(
    val name: String,
    val description: String = "",
    @Json(name = "private") val isPrivate: Boolean = true,
    @Json(name = "auto_init") val autoInit: Boolean = true
)

@JsonClass(generateAdapter = true)
data class UpdateRepoRequest(
    val name: String? = null,
    val description: String? = null,
    @Json(name = "private") val isPrivate: Boolean? = null,
    @Json(name = "default_branch") val defaultBranch: String? = null
)

@JsonClass(generateAdapter = true)
data class RepoContentItem(
    val name: String,
    val path: String,
    val type: String, // "file" or "dir"
    val size: Long = 0,
    val sha: String = "",
    @Json(name = "download_url") val downloadUrl: String? = null,
    val content: String? = null
)

@JsonClass(generateAdapter = true)
data class PutFileRequest(
    val message: String,
    val content: String, // Base64
    val branch: String,
    val sha: String? = null
)

@JsonClass(generateAdapter = true)
data class DeleteFileRequest(
    val message: String,
    val sha: String,
    val branch: String
)

@JsonClass(generateAdapter = true)
data class GitBranch(
    val name: String,
    val commit: GitBranchCommit
)

@JsonClass(generateAdapter = true)
data class GitBranchCommit(
    val sha: String
)

@JsonClass(generateAdapter = true)
data class GitRefResponse(
    val ref: String,
    @Json(name = "object") val obj: GitRefObject
)

@JsonClass(generateAdapter = true)
data class GitRefObject(
    val sha: String,
    val type: String = "commit"
)

@JsonClass(generateAdapter = true)
data class GitCommitDetail(
    val sha: String,
    val tree: GitTreeRef
)

@JsonClass(generateAdapter = true)
data class GitTreeRef(
    val sha: String
)

@JsonClass(generateAdapter = true)
data class GitTreeResponse(
    val sha: String,
    val tree: List<GitTreeEntry>,
    val truncated: Boolean = false
)

@JsonClass(generateAdapter = true)
data class GitTreeEntry(
    val path: String,
    val mode: String,
    val type: String,
    val sha: String? = null,
    val size: Long? = null
)

@JsonClass(generateAdapter = true)
data class CreateBlobRequest(
    val content: String,
    val encoding: String = "base64"
)

@JsonClass(generateAdapter = true)
data class CreatedShaResponse(
    val sha: String
)

@JsonClass(generateAdapter = true)
data class CreateTreeRequest(
    @Json(name = "base_tree") val baseTree: String? = null,
    val tree: List<GitTreeEntry>
)

@JsonClass(generateAdapter = true)
data class CreateCommitRequest(
    val message: String,
    val tree: String,
    val parents: List<String>
)

@JsonClass(generateAdapter = true)
data class UpdateRefRequest(
    val sha: String,
    val force: Boolean = false
)

@JsonClass(generateAdapter = true)
data class CreateRefRequest(
    val ref: String,
    val sha: String
)

@JsonClass(generateAdapter = true)
data class SecretsPublicKey(
    @Json(name = "key_id") val keyId: String,
    val key: String
)

@JsonClass(generateAdapter = true)
data class PutSecretRequest(
    @Json(name = "encrypted_value") val encryptedValue: String,
    @Json(name = "key_id") val keyId: String
)

@JsonClass(generateAdapter = true)
data class WorkflowRunsResponse(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "workflow_runs") val workflowRuns: List<WorkflowRun> = emptyList()
)

@JsonClass(generateAdapter = true)
data class WorkflowRun(
    val id: Long,
    val name: String? = null,
    @Json(name = "head_branch") val headBranch: String? = null,
    @Json(name = "head_sha") val headSha: String = "",
    @Json(name = "run_number") val runNumber: Int = 0,
    val status: String? = null, // queued, in_progress, completed
    val conclusion: String? = null, // success, failure, cancelled, etc.
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "updated_at") val updatedAt: String = "",
    @Json(name = "display_title") val displayTitle: String = ""
)

@JsonClass(generateAdapter = true)
data class WorkflowJobsResponse(
    val jobs: List<WorkflowJob> = emptyList()
)

@JsonClass(generateAdapter = true)
data class WorkflowJob(
    val id: Long,
    val name: String,
    val status: String = "",
    val conclusion: String? = null,
    val steps: List<WorkflowStep> = emptyList()
)

@JsonClass(generateAdapter = true)
data class WorkflowStep(
    val name: String,
    val status: String = "",
    val conclusion: String? = null,
    val number: Int = 0
)

@JsonClass(generateAdapter = true)
data class ArtifactsResponse(
    @Json(name = "total_count") val totalCount: Int = 0,
    val artifacts: List<ArtifactItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ArtifactItem(
    val id: Long,
    val name: String,
    @Json(name = "size_in_bytes") val sizeInBytes: Long = 0,
    @Json(name = "archive_download_url") val archiveDownloadUrl: String = "",
    val expired: Boolean = false,
    @Json(name = "created_at") val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class DispatchWorkflowRequest(
    val ref: String
)

@JsonClass(generateAdapter = true)
data class WorkflowsListResponse(
    val workflows: List<WorkflowMeta> = emptyList()
)

@JsonClass(generateAdapter = true)
data class WorkflowMeta(
    val id: Long,
    val name: String,
    val path: String,
    val state: String = "active"
)

@JsonClass(generateAdapter = true)
data class ReleaseItem(
    val id: Long,
    @Json(name = "tag_name") val tagName: String,
    val name: String? = null,
    val assets: List<ReleaseAsset> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ReleaseAsset(
    val id: Long,
    val name: String,
    val size: Long = 0,
    @Json(name = "browser_download_url") val browserDownloadUrl: String = "",
    @Json(name = "content_type") val contentType: String = ""
)
