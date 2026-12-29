package com.example

import android.app.Application
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.crypto.KeystoreGenerator
import com.example.data.crypto.SecureVault
import com.example.data.db.AppDatabase
import com.example.data.db.DefaultWorkflowTemplates
import com.example.data.db.DownloadJobEntity
import com.example.data.db.KeystoreRecordEntity
import com.example.data.db.RepoTemplateLinkEntity
import com.example.data.db.UploadBlobEntity
import com.example.data.db.UploadJobEntity
import com.example.data.db.WorkflowTemplateEntity
import com.example.data.git.LocalGitEngine
import com.example.data.github.CreateRepoRequest
import com.example.data.github.DispatchWorkflowRequest
import com.example.data.github.GitHubClient
import com.example.data.github.GitHubRepo
import com.example.data.github.UpdateRepoRequest
import com.example.data.prefs.AppPreferences
import com.example.data.project.ProjectConfig
import com.example.data.project.ProjectDiffItem
import com.example.data.project.ProjectImporter
import com.example.data.project.WebToApkConfig
import com.example.data.project.WebToApkGenerator
import com.example.workers.TransferScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx get() = getApplication<Application>()
    private val db = AppDatabase.getInstance(ctx)
    private val prefs = AppPreferences(ctx)
    private val gh = GitHubClient(prefs)
    private val git = LocalGitEngine()

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var runPollingJob: Job? = null
    private val autoQueuedArtifacts = mutableSetOf<Long>()

    private val activeProjectDir: File
        get() = File(ctx.filesDir, "workspace_project")

    init {
        observeLocalData()
    }

    private fun observeLocalData() {
        viewModelScope.launch {
            prefs.prefsFlow.collect { p ->
                _state.update { it.copy(prefs = p) }
                if (p.githubUsername.isNotBlank() && p.encryptedToken.isNotBlank() && _state.value.repos.isEmpty()) {
                    refreshRepos(silent = true)
                }
                if (p.lastProjectDir.isNotBlank() && _state.value.projectConfig.localDirPath.isBlank()) {
                    val dir = File(p.lastProjectDir)
                    if (dir.exists()) {
                        val analyzed = withContext(Dispatchers.IO) {
                            ProjectImporter.analyzeDirectory(dir, p.lastProjectName.ifBlank { dir.name })
                        }
                        _state.update { it.copy(projectConfig = analyzed) }
                        refreshGitSnapshot()
                    }
                }
            }
        }
        viewModelScope.launch {
            db.workflowTemplateDao().observeAll().collect { list ->
                _state.update { st ->
                    val currentSel = st.selectedTemplateId?.let { id -> list.firstOrNull { it.id == id } }
                        ?: list.firstOrNull { it.isDefault }
                        ?: list.firstOrNull()
                    if (st.workflowEditorYaml.isBlank() && currentSel != null) {
                        st.copy(
                            templates = list,
                            selectedTemplateId = currentSel.id,
                            workflowEditorName = currentSel.name,
                            workflowEditorFileName = currentSel.fileName,
                            workflowEditorYaml = currentSel.yamlContent
                        )
                    } else {
                        st.copy(templates = list)
                    }
                }
            }
        }
        viewModelScope.launch {
            db.repoTemplateLinkDao().observeAll().collect { links ->
                _state.update { it.copy(repoTemplateLinks = links.associateBy { l -> l.repoFullName }) }
            }
        }
        viewModelScope.launch {
            db.uploadDao().observeJobs().collect { jobs ->
                _state.update { it.copy(uploadJobs = jobs) }
            }
        }
        viewModelScope.launch {
            db.downloadDao().observeJobs().collect { jobs ->
                _state.update { it.copy(downloadJobs = jobs) }
            }
        }
        viewModelScope.launch {
            db.keystoreDao().observeAll().collect { ks ->
                _state.update { it.copy(keystores = ks) }
            }
        }
    }

    // Navigation & feedback
    fun selectTab(tab: StudioTab) {
        _state.update { it.copy(activeTab = tab) }
        if (tab == StudioTab.BUILD && _state.value.isGitHubConnected) {
            refreshWorkflowRuns(silent = true)
            startRunsPolling()
        } else {
            runPollingJob?.cancel()
        }
        if (tab == StudioTab.GIT) {
            refreshGitSnapshot()
        }
    }

    fun setBuildSubMode(mode: Int) = _state.update { it.copy(buildSubMode = mode) }
    fun setShowGitHubSheet(show: Boolean) = _state.update { it.copy(showGitHubSheet = show) }
    fun setShowRepoBrowserSheet(show: Boolean) {
        _state.update { it.copy(showRepoBrowserSheet = show) }
        if (show) browseRepoPath("")
    }
    fun dismissLogsDialog() = _state.update { it.copy(showLogsDialog = false) }
    fun clearToast() = _state.update { it.copy(toastMessage = null) }
    fun clearError() = _state.update { it.copy(errorBanner = null) }
    fun setTheme(dark: Boolean, useSystem: Boolean) {
        viewModelScope.launch { prefs.setTheme(dark, useSystem) }
    }
    fun setAutoDownload(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoDownload(enabled) }
    }

    private fun toast(msg: String) = _state.update { it.copy(toastMessage = msg) }
    private fun showError(msg: String) = _state.update { it.copy(errorBanner = msg) }

    // GitHub Auth & Repositories
    fun connectGitHubWithToken(rawToken: String) {
        val token = rawToken.trim()
        if (token.isBlank()) {
            showError("الرجاء إدخال رمز GitHub Personal Access Token")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ التحقق من حساب GitHub...") }
            try {
                val user = gh.verifyToken(token)
                prefs.saveGitHubSession(token, user.login, user.name.orEmpty(), user.avatarUrl)
                _state.update { it.copy(isBusy = false) }
                toast("تم الربط بحساب @${user.login}")
                refreshRepos()
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل الربط بـ GitHub")
            }
        }
    }

    fun disconnectGitHub() {
        viewModelScope.launch {
            prefs.clearGitHubSession()
            _state.update {
                it.copy(
                    repos = emptyList(),
                    branches = emptyList(),
                    workflowRuns = emptyList(),
                    toastMessage = "تم فصل حساب GitHub"
                )
            }
        }
    }

    fun refreshRepos(silent: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(isLoadingRepos = true) }
            try {
                val list = gh.api.listUserRepos()
                val current = _state.value.prefs.selectedRepoFullName
                if (current.isBlank() && list.isNotEmpty()) {
                    prefs.setSelectedRepo(list.first().fullName, list.first().defaultBranch)
                }
                _state.update { it.copy(repos = list, isLoadingRepos = false, isNetworkOffline = false) }
                refreshWorkflowRuns(silent = true)
            } catch (e: IOException) {
                _state.update { it.copy(isLoadingRepos = false, isNetworkOffline = true) }
                if (!silent) showError("لا يوجد اتصال بالإنترنت حالياً")
            } catch (e: Exception) {
                _state.update { it.copy(isLoadingRepos = false) }
                if (!silent) showError(e.message ?: "تعذر جلب المستودعات")
            }
        }
    }

    fun selectRepo(repo: GitHubRepo) {
        viewModelScope.launch {
            prefs.setSelectedRepo(repo.fullName, repo.defaultBranch)
            // Apply repo-linked template if exists
            val link = db.repoTemplateLinkDao().getForRepo(repo.fullName)
            if (link != null) {
                val tpl = db.workflowTemplateDao().getById(link.templateId)
                if (tpl != null) {
                    _state.update {
                        it.copy(
                            selectedTemplateId = tpl.id,
                            workflowEditorName = tpl.name,
                            workflowEditorFileName = tpl.fileName,
                            workflowEditorYaml = tpl.yamlContent
                        )
                    }
                }
            }
            toast("تم اختيار ${repo.fullName}")
            refreshBranches()
            refreshWorkflowRuns(silent = true)
        }
    }

    fun createRepo(name: String, description: String, isPrivate: Boolean, autoInit: Boolean) {
        if (name.isBlank()) {
            showError("الرجاء إدخال اسم المستودع")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ إنشاء المستودع...") }
            try {
                val created = gh.api.createRepo(
                    CreateRepoRequest(name.trim(), description.trim(), isPrivate, autoInit)
                )
                prefs.setSelectedRepo(created.fullName, created.defaultBranch)
                _state.update { it.copy(isBusy = false) }
                toast("تم إنشاء ${created.fullName}")
                refreshRepos()
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل إنشاء المستودع")
            }
        }
    }

    fun updateRepo(repo: GitHubRepo, newName: String, newDesc: String, isPrivate: Boolean, defaultBranch: String) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ تحديث إعدادات المستودع...") }
            try {
                val (owner, oldName) = GitHubClient.splitRepo(repo.fullName)
                val updated = gh.api.updateRepo(
                    owner, oldName,
                    UpdateRepoRequest(
                        name = newName.trim().ifBlank { oldName },
                        description = newDesc.trim(),
                        isPrivate = isPrivate,
                        defaultBranch = defaultBranch.trim().ifBlank { repo.defaultBranch }
                    )
                )
                if (_state.value.prefs.selectedRepoFullName == repo.fullName) {
                    prefs.setSelectedRepo(updated.fullName, updated.defaultBranch)
                }
                _state.update { it.copy(isBusy = false) }
                toast("تم تحديث ${updated.fullName}")
                refreshRepos()
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل تعديل المستودع")
            }
        }
    }

    fun deleteRepo(repo: GitHubRepo) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ حذف المستودع...") }
            try {
                val (owner, name) = GitHubClient.splitRepo(repo.fullName)
                val resp = gh.api.deleteRepo(owner, name)
                if (!resp.isSuccessful) {
                    throw IllegalStateException("فشل الحذف (${resp.code()}): تأكد أن Token يملك صلاحية delete_repo")
                }
                if (_state.value.prefs.selectedRepoFullName == repo.fullName) {
                    prefs.setSelectedRepo("", "main")
                }
                _state.update { it.copy(isBusy = false) }
                toast("تم حذف ${repo.fullName}")
                refreshRepos()
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "تعذر حذف المستودع")
            }
        }
    }

    fun refreshBranches() {
        val fullName = _state.value.prefs.selectedRepoFullName
        if (fullName.isBlank()) return
        viewModelScope.launch {
            try {
                val (owner, repo) = GitHubClient.splitRepo(fullName)
                val list = gh.api.listBranches(owner, repo)
                _state.update { it.copy(branches = list) }
            } catch (_: Exception) {
            }
        }
    }

    // Remote repo browser & atomic folder delete
    fun browseRepoPath(path: String) {
        val fullName = _state.value.prefs.selectedRepoFullName
        if (fullName.isBlank()) {
            showError("اختر مستودعاً أولاً")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoadingBrowser = true, repoBrowserPath = path, repoFilePreviewTitle = "", repoFilePreviewContent = "") }
            try {
                val (owner, repo) = GitHubClient.splitRepo(fullName)
                val items = gh.api.listContents(owner, repo, path.trim('/'), _state.value.prefs.selectedBranch)
                    .sortedWith(compareBy({ it.type != "dir" }, { it.name.lowercase() }))
                _state.update { it.copy(repoContents = items, isLoadingBrowser = false) }
            } catch (e: Exception) {
                _state.update { it.copy(repoContents = emptyList(), isLoadingBrowser = false) }
                showError(e.message ?: "تعذر تصفح المجلد (قد يكون المستودع فارغاً)")
            }
        }
    }

    fun previewRemoteFile(item: com.example.data.github.RepoContentItem) {
        val fullName = _state.value.prefs.selectedRepoFullName
        if (fullName.isBlank()) return
        viewModelScope.launch {
            try {
                val (owner, repo) = GitHubClient.splitRepo(fullName)
                val file = gh.api.getFileContent(owner, repo, item.path, _state.value.prefs.selectedBranch)
                val decoded = if (!file.content.isNullOrBlank()) {
                    String(Base64.decode(file.content.replace("\n", ""), Base64.DEFAULT), Charsets.UTF_8)
                } else {
                    "لا يمكن عرض محتوى الملف الثنائي."
                }
                _state.update { it.copy(repoFilePreviewTitle = item.path, repoFilePreviewContent = decoded.take(20_000)) }
            } catch (e: Exception) {
                showError(e.message ?: "تعذر قراءة الملف")
            }
        }
    }

    fun closeRemotePreview() = _state.update { it.copy(repoFilePreviewTitle = "", repoFilePreviewContent = "") }

    fun deleteRemotePathAtomically(path: String) {
        val fullName = _state.value.prefs.selectedRepoFullName
        val branch = _state.value.prefs.selectedBranch
        if (fullName.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ حذف $path في Commit واحد...") }
            try {
                val sha = gh.deleteFolderAtomically(fullName, branch, path)
                _state.update { it.copy(isBusy = false) }
                toast("تم حذف $path (${sha.take(7)})")
                val parent = path.substringBeforeLast('/', "")
                browseRepoPath(parent)
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل حذف المسار")
            }
        }
    }

    // Project import & smart update diff
    fun importZipProject(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ فك ضغط الأرشيف وتحليل المشروع...") }
            try {
                val analyzed = ProjectImporter.importZip(ctx, uri, activeProjectDir)
                handleNewlyImportedProject(analyzed)
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل استيراد ملف ZIP")
            }
        }
    }

    fun importFolderProject(treeUri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ نسخ المجلد وتحليل المشروع...") }
            try {
                val analyzed = ProjectImporter.importFolder(ctx, treeUri, activeProjectDir)
                handleNewlyImportedProject(analyzed)
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل استيراد المجلد")
            }
        }
    }

    fun importMultipleFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ استيراد ${uris.size} ملفات...") }
            try {
                val analyzed = ProjectImporter.importMultipleFiles(ctx, uris, activeProjectDir)
                handleNewlyImportedProject(analyzed)
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل استيراد الملفات")
            }
        }
    }

    private suspend fun handleNewlyImportedProject(newCfg: ProjectConfig) {
        val old = _state.value.projectConfig
        prefs.setLastProject(newCfg.localDirPath, newCfg.sourceName)
        if (old.localDirPath.isNotBlank() && old.appName.isNotBlank()) {
            val comparison = ProjectImporter.compareConfigs(old, newCfg)
            if (comparison.items.isNotEmpty()) {
                _state.update { it.copy(isBusy = false, pendingUpdateComparison = comparison) }
                return
            }
        }
        _state.update { it.copy(isBusy = false, projectConfig = newCfg) }
        toast("تم تحليل ${newCfg.sourceName} (${newCfg.fileCount} ملف)")
        refreshGitSnapshot()
    }

    fun applyProjectUpdateComparison(selectedItems: List<ProjectDiffItem>) {
        val comp = _state.value.pendingUpdateComparison ?: return
        val old = _state.value.projectConfig
        val neu = comp.newConfig
        val chosenKeys = selectedItems.filter { it.useNew }.map { it.fieldKey }.toSet()

        val merged = neu.copy(
            buildMode = old.buildMode,
            appName = if ("appName" in chosenKeys) neu.appName else old.appName,
            applicationId = if ("applicationId" in chosenKeys) neu.applicationId else old.applicationId,
            versionName = if ("versionName" in chosenKeys) neu.versionName else old.versionName,
            versionCode = if ("versionCode" in chosenKeys) neu.versionCode else old.versionCode,
            minSdk = if ("minSdk" in chosenKeys) neu.minSdk else old.minSdk,
            targetSdk = if ("targetSdk" in chosenKeys) neu.targetSdk else old.targetSdk,
            compileSdk = if ("compileSdk" in chosenKeys) neu.compileSdk else old.compileSdk,
            permissions = if ("permissions" in chosenKeys) neu.permissions else old.permissions,
            selectedAbis = old.selectedAbis
        )
        _state.update { it.copy(projectConfig = merged, pendingUpdateComparison = null) }
        toast("تم تحديث المشروع ودمج الإعدادات المختارة (${merged.fileCount} ملف)")
        refreshGitSnapshot()
    }

    fun dismissProjectUpdateComparison() {
        val comp = _state.value.pendingUpdateComparison ?: return
        _state.update { it.copy(projectConfig = comp.newConfig, pendingUpdateComparison = null) }
        toast("تم استبدال بيانات المشروع بالنسخة الجديدة")
    }

    fun updateProjectConfig(transform: (ProjectConfig) -> ProjectConfig) {
        _state.update { it.copy(projectConfig = transform(it.projectConfig)) }
    }

    fun bumpVersionCode() {
        _state.update {
            val c = it.projectConfig
            it.copy(projectConfig = c.copy(versionCode = c.versionCode + 1))
        }
        toast("تمت زيادة Version Code إلى ${_state.value.projectConfig.versionCode}")
    }

    // Web -> APK generator
    fun updateWebToApkConfig(transform: (WebToApkConfig) -> WebToApkConfig) {
        _state.update { it.copy(webToApkConfig = transform(it.webToApkConfig)) }
    }

    fun generateWebToApkProject(uploadAfter: Boolean = false) {
        val cfg = _state.value.webToApkConfig
        if (cfg.sourceMode == "URL" && !cfg.targetUrl.startsWith("http")) {
            showError("أدخل رابطاً صالحاً يبدأ بـ https:// أو http://")
            return
        }
        if (cfg.sourceMode == "ZIP" && cfg.localWebZipUri.isBlank()) {
            showError("اختر ملف ZIP يحتوي على index.html أولاً")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ توليد مشروع Android WebView كامل...") }
            try {
                val outDir = File(ctx.filesDir, "webapp_project")
                val analyzed = WebToApkGenerator.generateProject(ctx, cfg, outDir)
                prefs.setLastProject(analyzed.localDirPath, analyzed.sourceName)
                _state.update {
                    it.copy(
                        isBusy = false,
                        projectConfig = analyzed,
                        lastExportZipReadyDir = outDir.absolutePath
                    )
                }
                toast("تم توليد مشروع ${cfg.appName} بنجاح (${analyzed.fileCount} ملف)")
                if (uploadAfter) {
                    startResumableUploadAndBuild(workflowOverride = "build-web-apk.yml")
                }
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل توليد مشروع Web→APK")
            }
        }
    }

    fun exportCurrentProjectToZip(outputUri: Uri) {
        val dirPath = _state.value.projectConfig.localDirPath
        if (dirPath.isBlank()) {
            showError("لا يوجد مشروع جاهز للتصدير")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ تصدير ملف ZIP...") }
            try {
                WebToApkGenerator.exportDirectoryToZip(File(dirPath), outputUri, ctx)
                _state.update { it.copy(isBusy = false) }
                toast("تم حفظ ملف ZIP بنجاح")
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل تصدير ZIP")
            }
        }
    }

    // Keystore generation, import, backup & GitHub Secrets upload
    fun generateKeystore(cn: String, org: String, country: String, years: Int, alias: String, password: String) {
        val pass = password.ifBlank { KeystoreGenerator.generateStrongPassword(20) }
        val safeAlias = alias.trim().ifBlank { "upload" }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ توليد شهادة PKCS12...") }
            try {
                val outFile = File(ctx.filesDir, "keystores/ks_${System.currentTimeMillis()}.p12")
                val info = withContext(Dispatchers.Default) {
                    KeystoreGenerator.generatePkcs12(outFile, cn, org, country, years, safeAlias, pass, pass)
                }
                val record = KeystoreRecordEntity(
                    label = cn.ifBlank { "مفتاح جديد" },
                    filePath = info.file.absolutePath,
                    alias = info.alias,
                    storeType = info.storeType,
                    encryptedStorePass = SecureVault.encrypt(info.storePassword),
                    encryptedKeyPass = SecureVault.encrypt(info.keyPassword),
                    commonName = cn.ifBlank { "APK Studio App" },
                    organization = org.ifBlank { "APK Studio Builder" },
                    country = country.ifBlank { "SA" },
                    validityYears = years.coerceIn(1, 50),
                    sha256Fingerprint = info.sha256Fingerprint
                )
                db.keystoreDao().upsert(record)
                _state.update { it.copy(isBusy = false) }
                toast("تم إنشاء مفتاح التوقيع PKCS12 وحفظه مشفّراً")
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل توليد Keystore")
            }
        }
    }

    /**
     * Generates missing Gradle signing keystore files (e.g. debug.keystore, my-upload-key.jks)
     * directly inside the active project root directory and refreshes missingKeystores immediately.
     */
    fun generateMissingProjectKeystores(
        cn: String,
        org: String,
        country: String,
        years: Int,
        alias: String = "upload",
        password: String = ""
    ) {
        val cfg = _state.value.projectConfig
        if (cfg.localDirPath.isBlank() || !File(cfg.localDirPath).exists()) {
            showError("استورد مشروعاً أولاً لتتمكن من إضافة ملفات Keystore المفقودة إليه")
            return
        }
        val targets = cfg.missingKeystores.ifEmpty { listOf("debug.keystore", "my-upload-key.jks") }
        val rootDir = File(cfg.localDirPath)
        val safeYears = years.coerceIn(1, 50)
        val releasePass = password.ifBlank { KeystoreGenerator.generateStrongPassword(20) }
        val releaseAlias = alias.trim().ifBlank { "upload" }

        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ إنشاء وإضافة ملفات Keystore للمشروع...") }
            try {
                val createdNames = mutableListOf<String>()
                withContext(Dispatchers.Default) {
                    targets.forEach { ksName ->
                        val destFile = File(rootDir, ksName)
                        if (ksName.equals("debug.keystore", ignoreCase = true)) {
                            KeystoreGenerator.generatePkcs12(
                                outputFile = destFile,
                                commonName = "Android Debug",
                                organization = "Android",
                                country = "US",
                                validityYears = 30,
                                alias = "androiddebugkey",
                                storePassword = "android",
                                keyPassword = "android"
                            )
                            createdNames.add(ksName)
                        } else {
                            val info = KeystoreGenerator.generatePkcs12(
                                outputFile = destFile,
                                commonName = cn.ifBlank { cfg.appName.ifBlank { "APK Studio App" } },
                                organization = org.ifBlank { "APK Studio Builder" },
                                country = country.ifBlank { "SA" },
                                validityYears = safeYears,
                                alias = releaseAlias,
                                storePassword = releasePass,
                                keyPassword = releasePass
                            )
                            // Also store a backup copy encrypted in Room for export & GitHub Secrets upload
                            val backupFile = File(ctx.filesDir, "keystores/proj_${System.currentTimeMillis()}_$ksName").apply {
                                parentFile?.mkdirs()
                            }
                            destFile.copyTo(backupFile, overwrite = true)
                            val record = KeystoreRecordEntity(
                                label = "${cn.ifBlank { cfg.appName.ifBlank { "Project" } }} ($ksName)",
                                filePath = backupFile.absolutePath,
                                alias = info.alias,
                                storeType = info.storeType,
                                encryptedStorePass = SecureVault.encrypt(info.storePassword),
                                encryptedKeyPass = SecureVault.encrypt(info.keyPassword),
                                commonName = cn.ifBlank { cfg.appName.ifBlank { "APK Studio App" } },
                                organization = org.ifBlank { "APK Studio Builder" },
                                country = country.ifBlank { "SA" },
                                validityYears = safeYears,
                                sha256Fingerprint = info.sha256Fingerprint
                            )
                            db.keystoreDao().upsert(record)
                            createdNames.add(ksName)
                        }
                    }
                }

                // Re-analyze project directory while keeping all user-edited metadata intact
                val refreshed = withContext(Dispatchers.IO) {
                    ProjectImporter.analyzeDirectory(rootDir, cfg.sourceName)
                }
                _state.update { st ->
                    st.copy(
                        isBusy = false,
                        projectConfig = st.projectConfig.copy(
                            fileCount = refreshed.fileCount,
                            totalBytes = refreshed.totalBytes,
                            missingKeystores = refreshed.missingKeystores
                        )
                    )
                }
                toast("تم إنشاء وإضافة: ${createdNames.joinToString(", ")} إلى جذر المشروع")
                refreshGitSnapshot()
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل إنشاء ملفات Keystore المفقودة")
            }
        }
    }

    fun importKeystoreFile(uri: Uri, alias: String, storePass: String, keyPass: String) {
        viewModelScope.launch {
            try {
                val name = ProjectImporter.queryDisplayName(ctx, uri) ?: "imported.jks"
                val outFile = File(ctx.filesDir, "keystores/${System.currentTimeMillis()}_$name").apply {
                    parentFile?.mkdirs()
                }
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { input.copyTo(it) }
                } ?: throw IllegalStateException("تعذر فتح ملف Keystore")

                val type = if (name.endsWith(".p12", true) || name.endsWith(".pfx", true)) "PKCS12" else "JKS"
                val record = KeystoreRecordEntity(
                    label = name.substringBeforeLast('.'),
                    filePath = outFile.absolutePath,
                    alias = alias.ifBlank { "upload" },
                    storeType = type,
                    encryptedStorePass = SecureVault.encrypt(storePass),
                    encryptedKeyPass = SecureVault.encrypt(keyPass.ifBlank { storePass }),
                    commonName = name,
                    organization = "Imported",
                    country = "—",
                    validityYears = 25,
                    sha256Fingerprint = "مفتاح مستورد ($type)"
                )
                db.keystoreDao().upsert(record)
                toast("تم استيراد $name بنجاح")
            } catch (e: Exception) {
                showError(e.message ?: "فشل استيراد Keystore")
            }
        }
    }

    fun uploadKeystoreSecretsToGitHub(record: KeystoreRecordEntity) {
        val repoFullName = _state.value.prefs.selectedRepoFullName
        if (repoFullName.isBlank()) {
            showError("اختر مستودع GitHub أولاً")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ تشفير ورفع مفاتيح التوقيع كـ GitHub Secrets...") }
            try {
                val file = File(record.filePath)
                if (!file.exists()) throw IllegalStateException("ملف Keystore غير موجود")
                val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                val storePass = SecureVault.decrypt(record.encryptedStorePass)
                val keyPass = SecureVault.decrypt(record.encryptedKeyPass)
                gh.uploadSecrets(
                    repoFullName,
                    mapOf(
                        "KEYSTORE_BASE64" to b64,
                        "KEYSTORE_PASSWORD" to storePass,
                        "KEY_ALIAS" to record.alias,
                        "KEY_PASSWORD" to keyPass
                    )
                )
                db.keystoreDao().markSynced(record.id, repoFullName)
                _state.update { it.copy(isBusy = false) }
                toast("تم رفع 4 أسرار توقيع مشفّرة إلى $repoFullName")
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل رفع Secrets")
            }
        }
    }

    fun exportKeystoreBackup(record: KeystoreRecordEntity, outputUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val src = File(record.filePath)
                ctx.contentResolver.openOutputStream(outputUri)?.use { out ->
                    src.inputStream().use { it.copyTo(out) }
                }
                toast("تم تصدير نسخة احتياطية من ${record.label}")
            } catch (e: Exception) {
                showError(e.message ?: "فشل تصدير المفتاح")
            }
        }
    }

    fun deleteKeystoreRecord(record: KeystoreRecordEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(record.filePath).delete() }
            db.keystoreDao().deleteById(record.id)
            toast("تم حذف المفتاح المحلي")
        }
    }

    // Persistent Workflow Templates Library
    fun selectWorkflowTemplate(template: WorkflowTemplateEntity) {
        _state.update {
            it.copy(
                selectedTemplateId = template.id,
                workflowEditorName = template.name,
                workflowEditorFileName = template.fileName,
                workflowEditorYaml = template.yamlContent
            )
        }
    }

    fun updateWorkflowEditor(name: String? = null, fileName: String? = null, yaml: String? = null) {
        _state.update {
            it.copy(
                workflowEditorName = name ?: it.workflowEditorName,
                workflowEditorFileName = fileName ?: it.workflowEditorFileName,
                workflowEditorYaml = yaml ?: it.workflowEditorYaml
            )
        }
    }

    fun autoFixWorkflowEditorYaml() {
        val current = _state.value.workflowEditorYaml
        if (current.isBlank()) return
        val fixed = DefaultWorkflowTemplates.autoFixLegacyYaml(current)
        if (fixed != current) {
            _state.update { it.copy(workflowEditorYaml = fixed) }
            toast("تم إصلاح Workflow تلقائياً (إزالة packages: tools وترقية setup-java إلى v5)")
        } else {
            toast("لا توجد مشاكل قديمة معروفة في هذا الملف")
        }
    }

    fun saveWorkflowTemplate(asNew: Boolean) {
        val st = _state.value
        if (st.workflowEditorName.isBlank() || st.workflowEditorYaml.isBlank()) {
            showError("أدخل اسم القالب ومحتوى YAML أولاً")
            return
        }
        viewModelScope.launch {
            val safeFile = st.workflowEditorFileName.trim().ifBlank { "build-apk.yml" }
                .let { if (it.endsWith(".yml") || it.endsWith(".yaml")) it else "$it.yml" }
            val existing = if (!asNew && st.selectedTemplateId != null) {
                db.workflowTemplateDao().getById(st.selectedTemplateId)
            } else null
            val entity = if (existing != null && !existing.isBuiltIn) {
                existing.copy(
                    name = st.workflowEditorName.trim(),
                    fileName = safeFile,
                    yamlContent = st.workflowEditorYaml,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                WorkflowTemplateEntity(
                    name = st.workflowEditorName.trim(),
                    description = "قالب مخصص محفوظ دائماً للاستخدام على جميع البناءات",
                    projectType = "CUSTOM",
                    fileName = safeFile,
                    yamlContent = st.workflowEditorYaml,
                    isDefault = false,
                    isBuiltIn = false,
                    updatedAt = System.currentTimeMillis()
                )
            }
            val newId = db.workflowTemplateDao().upsert(entity)
            _state.update { it.copy(selectedTemplateId = newId, workflowEditorFileName = safeFile) }
            toast(if (existing != null && !existing.isBuiltIn) "تم تحديث القالب المحفوظ" else "تم حفظ القالب بشكل دائم")
        }
    }

    fun setDefaultWorkflowTemplate(id: Long) {
        viewModelScope.launch {
            db.workflowTemplateDao().clearDefault()
            db.workflowTemplateDao().setDefault(id)
            toast("تم تعيين القالب كافتراضي لجميع البناءات")
        }
    }

    fun assignTemplateToCurrentRepo(templateId: Long) {
        val repoFullName = _state.value.prefs.selectedRepoFullName
        if (repoFullName.isBlank()) {
            showError("اختر مستودعاً أولاً")
            return
        }
        viewModelScope.launch {
            db.repoTemplateLinkDao().upsert(
                RepoTemplateLinkEntity(
                    repoFullName = repoFullName,
                    templateId = templateId,
                    defaultBranch = _state.value.prefs.selectedBranch
                )
            )
            toast("تم ربط القالب بـ $repoFullName")
        }
    }

    fun deleteWorkflowTemplate(template: WorkflowTemplateEntity) {
        if (template.isBuiltIn) {
            showError("لا يمكن حذف القوالب الأساسية — يمكنك تعديلها وحفظها كقالب جديد")
            return
        }
        viewModelScope.launch {
            db.workflowTemplateDao().deleteById(template.id)
            toast("تم حذف القالب")
        }
    }

    fun pushWorkflowOnlyToRepo() {
        val st = _state.value
        val repoFullName = st.prefs.selectedRepoFullName
        if (repoFullName.isBlank()) {
            showError("اختر مستودع GitHub أولاً")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ حفظ ملف Workflow في المستودع...") }
            try {
                val gradleTask = if (st.projectConfig.buildMode == "RELEASE") "assembleRelease" else "assembleDebug"
                val rawRendered = DefaultWorkflowTemplates.render(st.workflowEditorYaml, st.prefs.selectedBranch, "17", gradleTask)
                val autoFixed = if (DefaultWorkflowTemplates.detectLegacyIssues(rawRendered).isNotEmpty()) {
                    DefaultWorkflowTemplates.autoFixLegacyYaml(rawRendered)
                } else rawRendered
                if (autoFixed != rawRendered) {
                    _state.update { it.copy(workflowEditorYaml = DefaultWorkflowTemplates.autoFixLegacyYaml(it.workflowEditorYaml)) }
                }
                gh.saveWorkflowFileToRepo(repoFullName, st.prefs.selectedBranch, st.workflowEditorFileName, autoFixed)
                _state.update { it.copy(isBusy = false) }
                toast(
                    if (autoFixed != rawRendered) {
                        "تم إصلاح setup-android تلقائياً وحفظ ${st.workflowEditorFileName} في $repoFullName"
                    } else {
                        "تم حفظ ${st.workflowEditorFileName} في $repoFullName"
                    }
                )
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل حفظ Workflow في المستودع")
            }
        }
    }

    // Resumable Upload & Build Launch
    fun startResumableUploadAndBuild(workflowOverride: String? = null) {
        val st = _state.value
        if (!st.isGitHubConnected) {
            _state.update { it.copy(showGitHubSheet = true) }
            showError("اربط حساب GitHub أولاً")
            return
        }
        if (st.prefs.selectedRepoFullName.isBlank()) {
            _state.update { it.copy(showGitHubSheet = true) }
            showError("اختر مستودعاً أولاً")
            return
        }
        val dirPath = st.projectConfig.localDirPath
        if (dirPath.isBlank() || !File(dirPath).exists()) {
            showError("استورد مشروعاً أو ولّد مشروع Web→APK أولاً")
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ تطبيق الإعدادات وتجهيز قائمة الرفع القابل للاستئناف...") }
            try {
                // 1. Patch project files (App Name, Package ID, Version Code, SDK, Permissions)
                ProjectImporter.applyConfigPatches(st.projectConfig)

                val rootDir = File(dirPath)
                // 2. Write rendered workflow YAML into .github/workflows/
                val wfFileName = (workflowOverride ?: st.workflowEditorFileName).ifBlank { "build-apk.yml" }
                    .let { if (it.endsWith(".yml") || it.endsWith(".yaml")) it else "$it.yml" }
                if (workflowOverride == null && st.workflowEditorYaml.isNotBlank()) {
                    val gradleTask = if (st.projectConfig.buildMode == "RELEASE") "assembleRelease" else "assembleDebug"
                    val rawRendered = DefaultWorkflowTemplates.render(st.workflowEditorYaml, st.prefs.selectedBranch, "17", gradleTask)
                    val rendered = if (DefaultWorkflowTemplates.detectLegacyIssues(rawRendered).isNotEmpty()) {
                        DefaultWorkflowTemplates.autoFixLegacyYaml(rawRendered)
                    } else rawRendered
                    val wfFile = File(rootDir, ".github/workflows/$wfFileName")
                    wfFile.parentFile?.mkdirs()
                    wfFile.writeText(rendered, Charsets.UTF_8)
                }

                // 3. Collect all non-ignored files and persist checkpoints in Room
                val files = withContext(Dispatchers.IO) {
                    rootDir.walkTopDown()
                        .filter { it.isFile }
                        .filter {
                            val rel = it.relativeTo(rootDir).path.replace('\\', '/')
                            !ProjectImporter.shouldIgnoreRelativePath(rel)
                        }
                        .toList()
                }
                val jobId = "up_${UUID.randomUUID().toString().take(8)}"
                val blobs = withContext(Dispatchers.IO) {
                    files.map { f ->
                        val rel = f.relativeTo(rootDir).path.replace('\\', '/')
                        UploadBlobEntity(
                            jobId = jobId,
                            relativePath = rel,
                            sha256 = sha256Short(f),
                            byteSize = f.length()
                        )
                    }
                }
                val totalBytes = blobs.sumOf { it.byteSize }
                val job = UploadJobEntity(
                    id = jobId,
                    repoFullName = st.prefs.selectedRepoFullName,
                    branch = st.prefs.selectedBranch,
                    commitMessage = "APK Studio: ${st.projectConfig.appName.ifBlank { "Project" }} v${st.projectConfig.versionName} (${st.projectConfig.versionCode})",
                    localDirPath = dirPath,
                    workflowFilePath = ".github/workflows/$wfFileName",
                    totalFiles = blobs.size,
                    totalBytes = totalBytes,
                    status = "QUEUED",
                    triggerWorkflow = true
                )
                db.uploadDao().upsertJob(job)
                db.uploadDao().upsertBlobs(blobs)
                TransferScheduler.enqueueUpload(ctx, jobId)

                _state.update { it.copy(isBusy = false, activeTab = StudioTab.TRANSFERS) }
                toast("بدأ الرفع القابل للاستئناف (${blobs.size} ملف) — يمكنك إغلاق الشاشة وسيستمر بالخلفية")
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل تجهيز مهمة الرفع")
            }
        }
    }

    fun pauseUpload(jobId: String) {
        viewModelScope.launch {
            db.uploadDao().updateJobStatus(jobId, "PAUSED")
            TransferScheduler.cancelUpload(ctx, jobId)
        }
    }

    fun resumeUpload(jobId: String) {
        viewModelScope.launch {
            db.uploadDao().updateJobStatus(jobId, "QUEUED", "")
            TransferScheduler.enqueueUpload(ctx, jobId)
        }
    }

    fun deleteUploadJob(jobId: String) {
        viewModelScope.launch {
            TransferScheduler.cancelUpload(ctx, jobId)
            db.uploadDao().deleteBlobsForJob(jobId)
            db.uploadDao().deleteJob(jobId)
        }
    }

    // Actions Runs, Logs, Releases & Resumable Auto-Download
    fun refreshWorkflowRuns(silent: Boolean = false) {
        val fullName = _state.value.prefs.selectedRepoFullName
        if (fullName.isBlank() || !_state.value.isGitHubConnected) return
        viewModelScope.launch {
            if (!silent) _state.update { it.copy(isLoadingRuns = true) }
            try {
                val (owner, repo) = GitHubClient.splitRepo(fullName)
                val runsResp = gh.api.listWorkflowRuns(owner, repo)
                val releases = try {
                    gh.api.listReleases(owner, repo)
                } catch (_: Exception) {
                    emptyList()
                }
                _state.update {
                    it.copy(
                        workflowRuns = runsResp.workflowRuns,
                        repoReleases = releases,
                        isLoadingRuns = false,
                        isNetworkOffline = false
                    )
                }

                // Auto-queue APK artifact download for newly completed successful latest run
                if (_state.value.prefs.autoDownloadApk) {
                    val latestSuccess = runsResp.workflowRuns.firstOrNull {
                        it.status == "completed" && it.conclusion == "success"
                    }
                    if (latestSuccess != null) {
                        val arts = try {
                            gh.api.listRunArtifacts(owner, repo, latestSuccess.id).artifacts
                        } catch (_: Exception) {
                            emptyList()
                        }
                        arts.firstOrNull { !it.expired && it.id !in autoQueuedArtifacts }?.let { art ->
                            val existing = db.downloadDao().findByArtifact(latestSuccess.id, art.id)
                            if (existing == null) {
                                autoQueuedArtifacts.add(art.id)
                                enqueueArtifactDownload(fullName, latestSuccess.id, art)
                            }
                        }
                    }
                }
            } catch (_: IOException) {
                _state.update { it.copy(isLoadingRuns = false, isNetworkOffline = true) }
            } catch (e: Exception) {
                _state.update { it.copy(isLoadingRuns = false) }
                if (!silent) showError(e.message ?: "تعذر تحديث حالة البناء")
            }
        }
    }

    private fun startRunsPolling() {
        runPollingJob?.cancel()
        runPollingJob = viewModelScope.launch {
            while (isActive) {
                delay(12_000L)
                val hasActive = _state.value.workflowRuns.any { it.status != "completed" }
                if (hasActive || _state.value.isNetworkOffline) {
                    refreshWorkflowRuns(silent = true)
                }
            }
        }
    }

    fun inspectWorkflowRun(runId: Long) {
        val fullName = _state.value.prefs.selectedRepoFullName
        if (fullName.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(selectedRunId = runId, isLoadingRuns = true) }
            try {
                val (owner, repo) = GitHubClient.splitRepo(fullName)
                val jobs = gh.api.listRunJobs(owner, repo, runId).jobs
                val artifacts = gh.api.listRunArtifacts(owner, repo, runId).artifacts
                _state.update {
                    it.copy(
                        selectedRunJobs = jobs,
                        selectedRunArtifacts = artifacts,
                        isLoadingRuns = false
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(isLoadingRuns = false) }
                showError(e.message ?: "تعذر جلب تفاصيل البناء")
            }
        }
    }

    fun openJobLogs(jobId: Long, jobName: String) {
        val fullName = _state.value.prefs.selectedRepoFullName
        if (fullName.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(showLogsDialog = true, isLoadingLogs = true, logsTitle = jobName, logsContent = "") }
            try {
                val text = gh.fetchJobLogsText(fullName, jobId)
                _state.update { it.copy(isLoadingLogs = false, logsContent = text) }
            } catch (e: Exception) {
                _state.update { it.copy(isLoadingLogs = false, logsContent = e.message ?: "لا تتوفر Logs حالياً") }
            }
        }
    }

    fun triggerManualDispatch() {
        val st = _state.value
        val fullName = st.prefs.selectedRepoFullName
        if (fullName.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ تشغيل Workflow...") }
            try {
                val (owner, repo) = GitHubClient.splitRepo(fullName)
                val wfFile = st.workflowEditorFileName.ifBlank { "build-apk.yml" }
                val resp = gh.api.dispatchWorkflow(owner, repo, wfFile, DispatchWorkflowRequest(st.prefs.selectedBranch))
                if (!resp.isSuccessful) {
                    throw IllegalStateException("تعذر التشغيل (${resp.code()}): تأكد أن ملف $wfFile موجود بالمستودع ويدعم workflow_dispatch")
                }
                _state.update { it.copy(isBusy = false) }
                toast("تم إرسال أمر بناء جديد!")
                delay(2000L)
                refreshWorkflowRuns()
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                showError(e.message ?: "فشل تشغيل البناء")
            }
        }
    }

    fun rerunWorkflow(runId: Long) {
        val fullName = _state.value.prefs.selectedRepoFullName
        if (fullName.isBlank()) return
        viewModelScope.launch {
            try {
                val (owner, repo) = GitHubClient.splitRepo(fullName)
                gh.api.rerunWorkflow(owner, repo, runId)
                toast("تمت إعادة تشغيل البناء")
                refreshWorkflowRuns()
            } catch (e: Exception) {
                showError(e.message ?: "فشلت إعادة التشغيل")
            }
        }
    }

    fun cancelWorkflowRun(runId: Long) {
        val fullName = _state.value.prefs.selectedRepoFullName
        if (fullName.isBlank()) return
        viewModelScope.launch {
            try {
                val (owner, repo) = GitHubClient.splitRepo(fullName)
                gh.api.cancelWorkflowRun(owner, repo, runId)
                toast("تم إلغاء عملية البناء")
                refreshWorkflowRuns()
            } catch (e: Exception) {
                showError(e.message ?: "تعذر إلغاء البناء")
            }
        }
    }

    fun enqueueArtifactDownload(repoFullName: String, runId: Long, artifact: com.example.data.github.ArtifactItem) {
        viewModelScope.launch {
            val id = "dl_${runId}_${artifact.id}"
            val existing = db.downloadDao().getJob(id)
            if (existing != null && existing.status == "COMPLETED") {
                toast("هذا الملف تم تنزيله مسبقاً")
                return@launch
            }
            val job = DownloadJobEntity(
                id = id,
                repoFullName = repoFullName,
                runId = runId,
                artifactId = artifact.id,
                artifactName = artifact.name,
                fileName = "${artifact.name}.zip",
                downloadUrl = artifact.archiveDownloadUrl,
                isZipArtifact = true,
                totalBytes = artifact.sizeInBytes,
                status = "QUEUED"
            )
            db.downloadDao().upsert(job)
            TransferScheduler.enqueueDownload(ctx, id)
            toast("تمت إضافة ${artifact.name} لقائمة التنزيلات المستأنفة")
        }
    }

    fun enqueueDirectReleaseDownload(repoFullName: String, assetName: String, url: String, sizeBytes: Long) {
        viewModelScope.launch {
            val id = "rel_${UUID.randomUUID().toString().take(8)}"
            val job = DownloadJobEntity(
                id = id,
                repoFullName = repoFullName,
                runId = 0,
                artifactId = 0,
                artifactName = assetName,
                fileName = assetName,
                downloadUrl = url,
                isZipArtifact = assetName.endsWith(".zip", true),
                totalBytes = sizeBytes,
                status = "QUEUED"
            )
            db.downloadDao().upsert(job)
            TransferScheduler.enqueueDownload(ctx, id)
            _state.update { it.copy(activeTab = StudioTab.TRANSFERS) }
            toast("بدأ التنزيل المباشر المستأنف لـ $assetName")
        }
    }

    fun pauseDownload(jobId: String) {
        viewModelScope.launch {
            db.downloadDao().updateStatus(jobId, "PAUSED")
            TransferScheduler.cancelDownload(ctx, jobId)
        }
    }

    fun resumeDownload(jobId: String) {
        viewModelScope.launch {
            db.downloadDao().updateStatus(jobId, "QUEUED", "")
            TransferScheduler.enqueueDownload(ctx, jobId)
        }
    }

    fun deleteDownloadJob(jobId: String) {
        viewModelScope.launch {
            TransferScheduler.cancelDownload(ctx, jobId)
            File(ctx.filesDir, "downloads_temp/$jobId.part").delete()
            db.downloadDao().delete(jobId)
        }
    }

    // Full Local Git Engine (Eclipse JGit)
    private fun gitWorkspaceDir(): File {
        val projPath = _state.value.projectConfig.localDirPath
        return if (projPath.isNotBlank()) File(projPath) else activeProjectDir
    }

    fun refreshGitSnapshot() {
        viewModelScope.launch {
            try {
                val snap = git.readSnapshot(gitWorkspaceDir())
                _state.update { it.copy(gitSnapshot = snap) }
            } catch (_: Exception) {
            }
        }
    }

    fun cloneSelectedRepo() {
        val repo = _state.value.selectedRepo
        if (repo == null) {
            showError("اختر مستودعاً من قائمة GitHub أولاً")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ استنساخ ${repo.fullName} عبر JGit...") }
            try {
                val token = prefs.getDecryptedToken()
                val cloneDir = File(ctx.filesDir, "git_clones/${repo.name}")
                git.cloneRepo(repo.cloneUrl, cloneDir, repo.defaultBranch, token)
                val analyzed = ProjectImporter.analyzeDirectory(cloneDir, repo.name)
                prefs.setLastProject(analyzed.localDirPath, analyzed.sourceName)
                _state.update { it.copy(isBusy = false, projectConfig = analyzed, gitOutputLog = "تم Clone لـ ${repo.fullName} بنجاح") }
                refreshGitSnapshot()
                toast("تم استنساخ المستودع محلياً")
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false, gitOutputLog = e.message.orEmpty()) }
                showError(e.message ?: "فشل Clone")
            }
        }
    }

    fun initLocalGitRepo() {
        val dir = gitWorkspaceDir()
        val remote = _state.value.selectedRepo?.cloneUrl
        viewModelScope.launch {
            try {
                git.initRepo(dir, remote, _state.value.prefs.selectedBranch)
                refreshGitSnapshot()
                toast("تم تهيئة مستودع Git محلياً")
            } catch (e: Exception) {
                showError(e.message ?: "فشل تهيئة Git")
            }
        }
    }

    fun loadGitDiff(path: String) {
        viewModelScope.launch {
            try {
                val diff = git.getFileDiff(gitWorkspaceDir(), path)
                _state.update { it.copy(selectedDiffPath = path, selectedDiffText = diff) }
            } catch (e: Exception) {
                showError(e.message ?: "تعذر قراءة Diff")
            }
        }
    }

    fun clearGitDiff() = _state.update { it.copy(selectedDiffPath = "", selectedDiffText = "") }

    fun toggleStageFile(path: String, stage: Boolean) {
        viewModelScope.launch {
            try {
                if (stage) git.stageFile(gitWorkspaceDir(), path) else git.unstageFile(gitWorkspaceDir(), path)
                refreshGitSnapshot()
            } catch (e: Exception) {
                showError(e.message ?: "تعذر تحديث حالة الملف")
            }
        }
    }

    fun gitStageAll() {
        viewModelScope.launch {
            try {
                git.stageAll(gitWorkspaceDir())
                refreshGitSnapshot()
                toast("تم تجهيز (Stage) جميع التعديلات")
            } catch (e: Exception) {
                showError(e.message ?: "تعذر تنفيذ Stage All")
            }
        }
    }

    fun gitCommit(message: String) {
        viewModelScope.launch {
            try {
                val p = _state.value.prefs
                val sha = git.commit(gitWorkspaceDir(), message, p.gitAuthorName, p.gitAuthorEmail)
                _state.update { it.copy(gitOutputLog = "Commit ${sha.take(7)}: $message") }
                refreshGitSnapshot()
                toast("تم إنشاء Commit (${sha.take(7)})")
            } catch (e: Exception) {
                showError(e.message ?: "فشل Commit (تأكد من وجود ملفات في Stage)")
            }
        }
    }

    fun gitPush() {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ Push إلى GitHub...") }
            try {
                val res = git.push(gitWorkspaceDir(), prefs.getDecryptedToken())
                _state.update { it.copy(isBusy = false, gitOutputLog = res) }
                refreshGitSnapshot()
                toast("تم Push بنجاح")
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false, gitOutputLog = e.message.orEmpty()) }
                showError(e.message ?: "فشل Push")
            }
        }
    }

    fun gitPull() {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = "جارٍ Pull من GitHub...") }
            try {
                val res = git.pull(gitWorkspaceDir(), prefs.getDecryptedToken())
                _state.update { it.copy(isBusy = false, gitOutputLog = res) }
                refreshGitSnapshot()
                toast(res)
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false, gitOutputLog = e.message.orEmpty()) }
                showError(e.message ?: "فشل Pull")
            }
        }
    }

    fun gitFetch() {
        viewModelScope.launch {
            try {
                git.fetch(gitWorkspaceDir(), prefs.getDecryptedToken())
                refreshGitSnapshot()
                toast("تم Fetch الفروع البعيدة")
            } catch (e: Exception) {
                showError(e.message ?: "فشل Fetch")
            }
        }
    }

    fun gitCreateBranch(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            try {
                git.createBranch(gitWorkspaceDir(), name)
                refreshGitSnapshot()
                toast("تم إنشاء الفرع $name والانتقال إليه")
            } catch (e: Exception) {
                showError(e.message ?: "فشل إنشاء الفرع")
            }
        }
    }

    fun gitCheckoutBranch(name: String) {
        viewModelScope.launch {
            try {
                git.checkoutBranch(gitWorkspaceDir(), name)
                refreshGitSnapshot()
                toast("تم الانتقال إلى الفرع $name")
            } catch (e: Exception) {
                showError(e.message ?: "فشل تبديل الفرع")
            }
        }
    }

    fun gitMergeBranch(name: String) {
        viewModelScope.launch {
            try {
                val res = git.mergeBranch(gitWorkspaceDir(), name)
                _state.update { it.copy(gitOutputLog = "Merge $name: $res") }
                refreshGitSnapshot()
                toast("نتيجة الدمج: $res")
            } catch (e: Exception) {
                showError(e.message ?: "فشل الدمج")
            }
        }
    }

    fun gitDeleteBranch(name: String) {
        viewModelScope.launch {
            try {
                git.deleteBranch(gitWorkspaceDir(), name)
                refreshGitSnapshot()
                toast("تم حذف الفرع $name")
            } catch (e: Exception) {
                showError(e.message ?: "فشل حذف الفرع")
            }
        }
    }

    fun gitCreateTag(tag: String) {
        if (tag.isBlank()) return
        viewModelScope.launch {
            try {
                git.createTag(gitWorkspaceDir(), tag)
                refreshGitSnapshot()
                toast("تم إنشاء Tag: $tag")
            } catch (e: Exception) {
                showError(e.message ?: "فشل إنشاء Tag")
            }
        }
    }

    fun gitStashSave() {
        viewModelScope.launch {
            try {
                git.stashSave(gitWorkspaceDir())
                refreshGitSnapshot()
                toast("تم حفظ التعديلات في Stash")
            } catch (e: Exception) {
                showError(e.message ?: "فشل Stash")
            }
        }
    }

    fun gitStashPop() {
        viewModelScope.launch {
            try {
                git.stashPop(gitWorkspaceDir())
                refreshGitSnapshot()
                toast("تم استعادة Stash")
            } catch (e: Exception) {
                showError(e.message ?: "لا يوجد Stash محفوظ")
            }
        }
    }

    private fun sha256Short(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { ins ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }.take(16)
    }

    override fun onCleared() {
        super.onCleared()
        runPollingJob?.cancel()
    }
}
