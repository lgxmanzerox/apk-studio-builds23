package com.example

import com.example.data.db.DownloadJobEntity
import com.example.data.db.KeystoreRecordEntity
import com.example.data.db.RepoTemplateLinkEntity
import com.example.data.db.UploadJobEntity
import com.example.data.db.WorkflowTemplateEntity
import com.example.data.git.GitSnapshot
import com.example.data.github.ArtifactItem
import com.example.data.github.GitBranch
import com.example.data.github.GitHubRepo
import com.example.data.github.ReleaseItem
import com.example.data.github.RepoContentItem
import com.example.data.github.WorkflowJob
import com.example.data.github.WorkflowRun
import com.example.data.prefs.UserPrefs
import com.example.data.project.ProjectConfig
import com.example.data.project.ProjectUpdateComparison
import com.example.data.project.WebToApkConfig

enum class StudioTab(val labelRes: Int) {
    PROJECT(R.string.nav_project),
    SETTINGS(R.string.nav_settings),
    GIT(R.string.nav_git),
    BUILD(R.string.nav_build),
    TRANSFERS(R.string.nav_transfers)
}

data class MainUiState(
    val activeTab: StudioTab = StudioTab.PROJECT,
    val buildSubMode: Int = 0, // 0 = GitHub Cloud, 1 = Web -> APK
    val prefs: UserPrefs = UserPrefs(),
    val repos: List<GitHubRepo> = emptyList(),
    val branches: List<GitBranch> = emptyList(),
    val repoContents: List<RepoContentItem> = emptyList(),
    val repoBrowserPath: String = "",
    val repoFilePreviewTitle: String = "",
    val repoFilePreviewContent: String = "",
    val isLoadingRepos: Boolean = false,
    val isLoadingBrowser: Boolean = false,
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val toastMessage: String? = null,
    val errorBanner: String? = null,
    val showGitHubSheet: Boolean = false,
    val showRepoBrowserSheet: Boolean = false,
    val showLogsDialog: Boolean = false,
    val projectConfig: ProjectConfig = ProjectConfig(),
    val pendingUpdateComparison: ProjectUpdateComparison? = null,
    val webToApkConfig: WebToApkConfig = WebToApkConfig(),
    val templates: List<WorkflowTemplateEntity> = emptyList(),
    val repoTemplateLinks: Map<String, RepoTemplateLinkEntity> = emptyMap(),
    val selectedTemplateId: Long? = null,
    val workflowEditorName: String = "",
    val workflowEditorFileName: String = "build-apk.yml",
    val workflowEditorYaml: String = "",
    val workflowRuns: List<WorkflowRun> = emptyList(),
    val selectedRunJobs: List<WorkflowJob> = emptyList(),
    val selectedRunArtifacts: List<ArtifactItem> = emptyList(),
    val repoReleases: List<ReleaseItem> = emptyList(),
    val selectedRunId: Long? = null,
    val logsTitle: String = "",
    val logsContent: String = "",
    val isLoadingRuns: Boolean = false,
    val isLoadingLogs: Boolean = false,
    val isNetworkOffline: Boolean = false,
    val uploadJobs: List<UploadJobEntity> = emptyList(),
    val downloadJobs: List<DownloadJobEntity> = emptyList(),
    val keystores: List<KeystoreRecordEntity> = emptyList(),
    val gitSnapshot: GitSnapshot = GitSnapshot(),
    val selectedDiffPath: String = "",
    val selectedDiffText: String = "",
    val gitOutputLog: String = "",
    val lastExportZipReadyDir: String = ""
) {
    val isGitHubConnected: Boolean
        get() = prefs.githubUsername.isNotBlank() && prefs.encryptedToken.isNotBlank()

    val selectedRepo: GitHubRepo?
        get() = repos.firstOrNull { it.fullName == prefs.selectedRepoFullName }

    val activeTransfersCount: Int
        get() = uploadJobs.count { it.status == "RUNNING" || it.status == "QUEUED" || it.status == "WAITING_NETWORK" } +
            downloadJobs.count { it.status == "RUNNING" || it.status == "QUEUED" || it.status == "WAITING_NETWORK" || it.status == "EXTRACTING" }
}
