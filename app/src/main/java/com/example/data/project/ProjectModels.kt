package com.example.data.project

enum class ProjectType(val labelAr: String) {
    ANDROID_GRADLE("Android Kotlin + Gradle"),
    FLUTTER("Flutter"),
    WEB_APP("تطبيق ويب (HTML/CSS/JS)"),
    OTHER("مشروع عام")
}

data class ProjectConfig(
    val sourceName: String = "",
    val localDirPath: String = "",
    val projectType: ProjectType = ProjectType.OTHER,
    val fileCount: Int = 0,
    val totalBytes: Long = 0L,
    val oversizedFiles: List<String> = emptyList(),
    val buildMode: String = "DEBUG", // DEBUG or RELEASE
    val appName: String = "",
    val applicationId: String = "",
    val versionName: String = "1.0",
    val versionCode: Int = 1,
    val mainActivity: String = ".MainActivity",
    val minSdk: Int = 24,
    val targetSdk: Int = 35,
    val compileSdk: Int = 35,
    val selectedAbis: Set<String> = setOf("arm64-v8a", "armeabi-v7a"),
    val supportsRtl: Boolean = true,
    val allowBackup: Boolean = true,
    val usesCleartextTraffic: Boolean = false,
    val permissions: List<String> = listOf("android.permission.INTERNET"),
    val missingKeystores: List<String> = emptyList(),
    val hasGradleWrapper: Boolean = false,
    val existingWorkflows: List<String> = emptyList()
) {
    val hasSdkMismatch: Boolean
        get() = compileSdk < targetSdk
}

data class ProjectDiffItem(
    val fieldKey: String,
    val labelAr: String,
    val oldValue: String,
    val newValue: String,
    val useNew: Boolean = true
)

data class ProjectUpdateComparison(
    val newConfig: ProjectConfig,
    val items: List<ProjectDiffItem>
)

data class WebToApkConfig(
    val appName: String = "تطبيق ويب",
    val packageId: String = "com.aistudio.webapp.app",
    val versionName: String = "1.0.0",
    val versionCode: Int = 1,
    val sourceMode: String = "URL", // URL or ZIP
    val targetUrl: String = "https://example.com",
    val localWebZipUri: String = "",
    val localWebZipName: String = "",
    val enableJavaScript: Boolean = true,
    val enableDomStorage: Boolean = true,
    val enablePullToRefresh: Boolean = true,
    val fullscreenMode: Boolean = false,
    val offlineCache: Boolean = true,
    val allowExternalLinks: Boolean = false,
    val supportsRtl: Boolean = true,
    val allowCleartextHttp: Boolean = false,
    val screenOrientation: String = "unspecified" // unspecified, portrait, landscape
)
