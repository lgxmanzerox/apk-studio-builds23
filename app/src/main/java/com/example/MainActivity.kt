package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Source
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.DownloadJobEntity
import com.example.data.db.KeystoreRecordEntity
import com.example.data.project.ProjectImporter
import com.example.ui.components.TopStudioBar
import com.example.ui.screens.BuildScreen
import com.example.ui.screens.GitScreen
import com.example.ui.screens.ProjectScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TransfersScreen
import com.example.ui.sheets.GitHubAccountSheet
import com.example.ui.sheets.HelpGuideSheet
import com.example.ui.sheets.HelpSection
import com.example.ui.sheets.ProjectUpdateDiffDialog
import com.example.ui.sheets.RepoBrowserSheet
import com.example.ui.theme.ApkStudioTheme
import com.example.ui.theme.Rose50
import com.example.ui.theme.Rose600
import java.io.File

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val dark = if (state.prefs.useSystemTheme) isSystemInDarkTheme() else state.prefs.darkTheme
            ApkStudioTheme(darkTheme = dark) {
                ApkStudioRoot(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun ApkStudioRoot(
    state: MainUiState,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Pending metadata for SAF import/export flows
    var pendingKeystoreImportMeta by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var pendingKeystoreExport by remember { mutableStateOf<KeystoreRecordEntity?>(null) }
    var helpSection by remember { mutableStateOf<HelpSection?>(null) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Best-effort for transfer progress notifications */ }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.importZipProject(uri)
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) viewModel.importFolderProject(uri)
    }
    val multiFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.importMultipleFiles(uris)
    }
    val webZipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val name = ProjectImporter.queryDisplayName(context, uri) ?: "webapp.zip"
            viewModel.updateWebToApkConfig {
                it.copy(localWebZipUri = uri.toString(), localWebZipName = name)
            }
        }
    }
    val exportZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) viewModel.exportCurrentProjectToZip(uri)
    }
    val keystoreImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val meta = pendingKeystoreImportMeta
        if (uri != null && meta != null) {
            viewModel.importKeystoreFile(uri, meta.first, meta.second, meta.third)
        }
        pendingKeystoreImportMeta = null
    }
    val keystoreExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val rec = pendingKeystoreExport
        if (uri != null && rec != null) {
            viewModel.exportKeystoreBackup(rec, uri)
        }
        pendingKeystoreExport = null
    }

    BackHandler(enabled = state.activeTab != StudioTab.PROJECT) {
        viewModel.selectTab(StudioTab.PROJECT)
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    val topSubtitle = remember(state.projectConfig.sourceName, state.prefs.selectedRepoFullName) {
        when {
            state.projectConfig.sourceName.isNotBlank() -> state.projectConfig.sourceName
            state.prefs.selectedRepoFullName.isNotBlank() -> state.prefs.selectedRepoFullName
            else -> "محوّل ومُدير بناء مشاريع أندرويد"
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
            ) {
                TopStudioBar(
                    subtitle = topSubtitle,
                    githubUsername = state.prefs.githubUsername,
                    isConnected = state.isGitHubConnected,
                    onAccountClick = { viewModel.setShowGitHubSheet(true) },
                    onRunsClick = { viewModel.selectTab(StudioTab.BUILD) },
                    onQuickBuildClick = {
                        ensureNotificationPermission()
                        viewModel.selectTab(StudioTab.BUILD)
                    }
                )
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                StudioTab.entries.forEach { tab ->
                    val selected = state.activeTab == tab
                    val (activeIcon, inactiveIcon) = when (tab) {
                        StudioTab.PROJECT -> Icons.Rounded.Folder to Icons.Outlined.Folder
                        StudioTab.SETTINGS -> Icons.Rounded.Tune to Icons.Outlined.Tune
                        StudioTab.GIT -> Icons.Rounded.Source to Icons.Outlined.Source
                        StudioTab.BUILD -> Icons.Rounded.Inventory2 to Icons.Outlined.Inventory2
                        StudioTab.TRANSFERS -> Icons.Rounded.Download to Icons.Outlined.Download
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = { viewModel.selectTab(tab) },
                        modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                        icon = {
                            if (tab == StudioTab.TRANSFERS && state.activeTransfersCount > 0) {
                                BadgedBox(badge = { Badge { Text("${state.activeTransfersCount}") } }) {
                                    Icon(if (selected) activeIcon else inactiveIcon, contentDescription = null)
                                }
                            } else {
                                Icon(if (selected) activeIcon else inactiveIcon, contentDescription = null)
                            }
                        },
                        label = {
                            Text(
                                text = stringResource(tab.labelRes),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Global dismissible error banner
                state.errorBanner?.let { err ->
                    Surface(
                        color = Rose50,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Rose600, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = Rose600,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = viewModel::clearError) {
                                Icon(Icons.Rounded.Close, contentDescription = "إغلاق التنبيه", tint = Rose600)
                            }
                        }
                    }
                }

                // Main screen content
                Box(modifier = Modifier.weight(1f)) {
                    when (state.activeTab) {
                        StudioTab.PROJECT -> ProjectScreen(
                            state = state,
                            onImportZip = { zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                            onImportFolder = { folderPicker.launch(null) },
                            onImportMultiple = { multiFilePicker.launch(arrayOf("*/*")) },
                            onOpenWebToApk = {
                                viewModel.setBuildSubMode(1)
                                viewModel.selectTab(StudioTab.BUILD)
                            },
                            onExportZip = {
                                val name = state.projectConfig.appName.ifBlank { "project" }
                                exportZipLauncher.launch("${name}.zip")
                            },
                            onOpenRepoBrowser = { viewModel.setShowRepoBrowserSheet(true) },
                            onGoToSettings = { viewModel.selectTab(StudioTab.SETTINGS) },
                            onGoToBuild = { viewModel.selectTab(StudioTab.BUILD) },
                            onOpenHelp = { helpSection = HelpSection.USAGE }
                        )

                        StudioTab.SETTINGS -> SettingsScreen(
                            state = state,
                            onUpdateConfig = viewModel::updateProjectConfig,
                            onBumpVersionCode = viewModel::bumpVersionCode,
                            onGenerateKeystore = viewModel::generateKeystore,
                            onGenerateMissingKeystores = viewModel::generateMissingProjectKeystores,
                            onRequestImportKeystore = { alias, storePass, keyPass ->
                                pendingKeystoreImportMeta = Triple(alias, storePass, keyPass)
                                keystoreImportLauncher.launch(arrayOf("*/*"))
                            },
                            onUploadKeystoreSecrets = viewModel::uploadKeystoreSecretsToGitHub,
                            onExportKeystore = { rec ->
                                pendingKeystoreExport = rec
                                val ext = if (rec.storeType == "PKCS12") "p12" else "jks"
                                keystoreExportLauncher.launch("${rec.label}.$ext")
                            },
                            onDeleteKeystore = viewModel::deleteKeystoreRecord,
                            onSetTheme = viewModel::setTheme,
                            onSetAutoDownload = viewModel::setAutoDownload,
                            onGoToBuild = { viewModel.selectTab(StudioTab.BUILD) },
                            onOpenHelp = { helpSection = HelpSection.USAGE }
                        )

                        StudioTab.GIT -> GitScreen(
                            state = state,
                            onRefresh = viewModel::refreshGitSnapshot,
                            onCloneRepo = viewModel::cloneSelectedRepo,
                            onInitLocal = viewModel::initLocalGitRepo,
                            onPull = viewModel::gitPull,
                            onPush = viewModel::gitPush,
                            onFetch = viewModel::gitFetch,
                            onStageToggle = viewModel::toggleStageFile,
                            onStageAll = viewModel::gitStageAll,
                            onLoadDiff = viewModel::loadGitDiff,
                            onClearDiff = viewModel::clearGitDiff,
                            onCommit = viewModel::gitCommit,
                            onCreateBranch = viewModel::gitCreateBranch,
                            onCheckoutBranch = viewModel::gitCheckoutBranch,
                            onMergeBranch = viewModel::gitMergeBranch,
                            onDeleteBranch = viewModel::gitDeleteBranch,
                            onCreateTag = viewModel::gitCreateTag,
                            onStashSave = viewModel::gitStashSave,
                            onStashPop = viewModel::gitStashPop,
                            onOpenRepoBrowser = { viewModel.setShowRepoBrowserSheet(true) },
                            onOpenGitHelp = { helpSection = HelpSection.GIT }
                        )

                        StudioTab.BUILD -> BuildScreen(
                            state = state,
                            onSetSubMode = viewModel::setBuildSubMode,
                            onOpenGitHubSheet = { viewModel.setShowGitHubSheet(true) },
                            onLaunchCloudBuild = {
                                ensureNotificationPermission()
                                viewModel.startResumableUploadAndBuild()
                            },
                            onManualDispatch = viewModel::triggerManualDispatch,
                            onSelectTemplate = viewModel::selectWorkflowTemplate,
                            onUpdateEditor = viewModel::updateWorkflowEditor,
                            onAutoFixYaml = viewModel::autoFixWorkflowEditorYaml,
                            onSaveTemplate = viewModel::saveWorkflowTemplate,
                            onSetDefaultTemplate = viewModel::setDefaultWorkflowTemplate,
                            onAssignTemplateToRepo = viewModel::assignTemplateToCurrentRepo,
                            onDeleteTemplate = viewModel::deleteWorkflowTemplate,
                            onPushWorkflowOnly = viewModel::pushWorkflowOnlyToRepo,
                            onRefreshRuns = { viewModel.refreshWorkflowRuns() },
                            onInspectRun = viewModel::inspectWorkflowRun,
                            onOpenJobLogs = viewModel::openJobLogs,
                            onRerunWorkflow = viewModel::rerunWorkflow,
                            onCancelRun = viewModel::cancelWorkflowRun,
                            onDownloadArtifact = { repo, runId, art ->
                                ensureNotificationPermission()
                                viewModel.enqueueArtifactDownload(repo, runId, art)
                            },
                            onDownloadReleaseAsset = { repo, name, url, size ->
                                ensureNotificationPermission()
                                viewModel.enqueueDirectReleaseDownload(repo, name, url, size)
                            },
                            onDismissLogs = viewModel::dismissLogsDialog,
                            onUpdateWebConfig = viewModel::updateWebToApkConfig,
                            onPickWebZip = { webZipPicker.launch(arrayOf("application/zip", "*/*")) },
                            onGenerateWebProject = { uploadAfter ->
                                if (uploadAfter) ensureNotificationPermission()
                                viewModel.generateWebToApkProject(uploadAfter)
                            },
                            onExportWebProjectZip = {
                                val name = state.webToApkConfig.appName.ifBlank { "webapp_android" }
                                exportZipLauncher.launch("${name}_android.zip")
                            }
                        )

                        StudioTab.TRANSFERS -> TransfersScreen(
                            state = state,
                            onPauseUpload = viewModel::pauseUpload,
                            onResumeUpload = { id ->
                                ensureNotificationPermission()
                                viewModel.resumeUpload(id)
                            },
                            onDeleteUpload = viewModel::deleteUploadJob,
                            onPauseDownload = viewModel::pauseDownload,
                            onResumeDownload = { id ->
                                ensureNotificationPermission()
                                viewModel.resumeDownload(id)
                            },
                            onDeleteDownload = viewModel::deleteDownloadJob,
                            onShareDownloadedApk = { job -> shareDownloadedFile(context, job) }
                        )
                    }
                }
            }

            // Busy progress scrim
            if (state.isBusy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    Card(shape = MaterialTheme.shapes.large) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = state.busyMessage.ifBlank { "جارٍ المعالجة..." },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.showGitHubSheet) {
        GitHubAccountSheet(
            state = state,
            onDismiss = { viewModel.setShowGitHubSheet(false) },
            onConnectToken = viewModel::connectGitHubWithToken,
            onDisconnect = viewModel::disconnectGitHub,
            onRefreshRepos = { viewModel.refreshRepos() },
            onSelectRepo = viewModel::selectRepo,
            onCreateRepo = viewModel::createRepo,
            onUpdateRepo = viewModel::updateRepo,
            onDeleteRepo = viewModel::deleteRepo,
            onBrowseRepo = { repo ->
                viewModel.selectRepo(repo)
                viewModel.setShowGitHubSheet(false)
                viewModel.setShowRepoBrowserSheet(true)
            }
        )
    }

    if (state.showRepoBrowserSheet) {
        RepoBrowserSheet(
            state = state,
            onDismiss = { viewModel.setShowRepoBrowserSheet(false) },
            onNavigatePath = viewModel::browseRepoPath,
            onPreviewFile = viewModel::previewRemoteFile,
            onClosePreview = viewModel::closeRemotePreview,
            onDeletePathAtomically = viewModel::deleteRemotePathAtomically
        )
    }

    state.pendingUpdateComparison?.let { comp ->
        ProjectUpdateDiffDialog(
            comparison = comp,
            onApplySelected = viewModel::applyProjectUpdateComparison,
            onUseAllNew = viewModel::dismissProjectUpdateComparison
        )
    }

    helpSection?.let { initial ->
        HelpGuideSheet(
            initialSection = initial,
            onDismiss = { helpSection = null },
            onNavigateToTab = { tab ->
                helpSection = null
                viewModel.selectTab(tab)
            }
        )
    }
}

private fun shareDownloadedFile(context: android.content.Context, job: DownloadJobEntity) {
    val file = File(job.extractedApkPath)
    if (!file.exists()) return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val mime = if (file.extension.equals("apk", true)) {
        "application/vnd.android.package-archive"
    } else {
        "application/octet-stream"
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "مشاركة ${file.name}"))
}
