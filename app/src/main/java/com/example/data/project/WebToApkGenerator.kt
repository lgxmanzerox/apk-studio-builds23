package com.example.data.project

import android.content.Context
import android.net.Uri
import com.example.data.db.DefaultWorkflowTemplates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Generates a complete, real, build-ready Android Kotlin/Gradle WebView project
 * from either a live URL or a bundled HTML/CSS/JS ZIP archive.
 * The generated project can be exported as a ZIP or pushed straight to GitHub
 * Actions to compile a real signed APK.
 */
object WebToApkGenerator {

    suspend fun generateProject(
        context: Context,
        config: WebToApkConfig,
        outputDir: File
    ): ProjectConfig = withContext(Dispatchers.IO) {
        if (outputDir.exists()) outputDir.deleteRecursively()
        outputDir.mkdirs()

        val pkg = config.packageId.trim().lowercase()
            .replace(Regex("[^a-z0-9.]"), "_")
            .ifBlank { "com.aistudio.webapp.app" }
        val pkgPath = pkg.replace('.', '/')

        // settings.gradle.kts
        writeFile(
            File(outputDir, "settings.gradle.kts"),
            """
            pluginManagement {
                repositories {
                    google()
                    mavenCentral()
                    gradlePluginPortal()
                }
            }
            dependencyResolutionManagement {
                repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                repositories {
                    google()
                    mavenCentral()
                }
            }
            rootProject.name = "${escapeKotlin(config.appName)}"
            include(":app")
            """.trimIndent()
        )

        // Root build.gradle.kts
        writeFile(
            File(outputDir, "build.gradle.kts"),
            """
            plugins {
                id("com.android.application") version "8.7.2" apply false
                id("org.jetbrains.kotlin.android") version "2.0.21" apply false
            }
            """.trimIndent()
        )

        // gradle.properties
        writeFile(
            File(outputDir, "gradle.properties"),
            """
            org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
            android.useAndroidX=true
            android.nonTransitiveRClass=true
            """.trimIndent()
        )

        // app/build.gradle.kts
        writeFile(
            File(outputDir, "app/build.gradle.kts"),
            """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
            }

            android {
                namespace = "$pkg"
                compileSdk = 35

                defaultConfig {
                    applicationId = "$pkg"
                    minSdk = 24
                    targetSdk = 35
                    versionCode = ${config.versionCode}
                    versionName = "${escapeKotlin(config.versionName)}"
                }

                buildTypes {
                    release {
                        isMinifyEnabled = false
                    }
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                kotlinOptions {
                    jvmTarget = "17"
                }
            }

            dependencies {
                implementation("androidx.core:core-ktx:1.15.0")
                implementation("androidx.appcompat:appcompat:1.7.0")
                implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
            }
            """.trimIndent()
        )

        // strings.xml
        writeFile(
            File(outputDir, "app/src/main/res/values/strings.xml"),
            """
            <resources>
                <string name="app_name">${escapeXml(config.appName)}</string>
            </resources>
            """.trimIndent()
        )

        // themes.xml
        val themeParent = if (config.fullscreenMode) {
            "Theme.AppCompat.Light.NoActionBar"
        } else {
            "Theme.AppCompat.Light.NoActionBar"
        }
        writeFile(
            File(outputDir, "app/src/main/res/values/themes.xml"),
            """
            <resources>
                <style name="Theme.WebApp" parent="$themeParent">
                    <item name="android:windowFullscreen">${config.fullscreenMode}</item>
                </style>
            </resources>
            """.trimIndent()
        )

        // AndroidManifest.xml
        val orientationAttr = when (config.screenOrientation) {
            "portrait" -> """android:screenOrientation="portrait""""
            "landscape" -> """android:screenOrientation="landscape""""
            else -> ""
        }
        writeFile(
            File(outputDir, "app/src/main/AndroidManifest.xml"),
            """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <uses-permission android:name="android.permission.INTERNET" />
                <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

                <application
                    android:allowBackup="true"
                    android:label="@string/app_name"
                    android:supportsRtl="${config.supportsRtl}"
                    android:usesCleartextTraffic="${config.allowCleartextHttp}"
                    android:theme="@style/Theme.WebApp">
                    <activity
                        android:name=".MainActivity"
                        android:exported="true"
                        android:configChanges="orientation|screenSize|keyboardHidden"
                        $orientationAttr>
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
            """.trimIndent()
        )

        // Bundle local HTML/CSS/JS ZIP into assets/www if ZIP mode
        val startUrl = if (config.sourceMode == "ZIP" && config.localWebZipUri.isNotBlank()) {
            val wwwDir = File(outputDir, "app/src/main/assets/www").apply { mkdirs() }
            val uri = Uri.parse(config.localWebZipUri)
            val canonical = wwwDir.canonicalPath
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val out = File(wwwDir, entry.name)
                            if (out.canonicalPath.startsWith(canonical + File.separator)) {
                                out.parentFile?.mkdirs()
                                FileOutputStream(out).use { zis.copyTo(it) }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
            "file:///android_asset/www/index.html"
        } else {
            config.targetUrl.trim().ifBlank { "https://example.com" }
        }

        // MainActivity.kt
        val pullToRefreshCode = if (config.enablePullToRefresh) {
            """
            val swipe = androidx.swiperefreshlayout.widget.SwipeRefreshLayout(this).apply {
                addView(webView)
                setOnRefreshListener {
                    webView.reload()
                }
            }
            setContentView(swipe)
            """.trimIndent()
        } else {
            "setContentView(webView)"
        }

        val finishRefreshLine = if (config.enablePullToRefresh) {
            "(webView.parent as? androidx.swiperefreshlayout.widget.SwipeRefreshLayout)?.isRefreshing = false"
        } else ""

        writeFile(
            File(outputDir, "app/src/main/java/$pkgPath/MainActivity.kt"),
            """
            package $pkg

            import android.annotation.SuppressLint
            import android.content.Intent
            import android.net.Uri
            import android.os.Bundle
            import android.webkit.WebChromeClient
            import android.webkit.WebResourceRequest
            import android.webkit.WebSettings
            import android.webkit.WebView
            import android.webkit.WebViewClient
            import androidx.appcompat.app.AppCompatActivity

            class MainActivity : AppCompatActivity() {
                private lateinit var webView: WebView
                private val startUrl = "${escapeKotlin(startUrl)}"
                private val allowExternal = ${config.allowExternalLinks}

                @SuppressLint("SetJavaScriptEnabled")
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    webView = WebView(this).apply {
                        settings.javaScriptEnabled = ${config.enableJavaScript}
                        settings.domStorageEnabled = ${config.enableDomStorage}
                        settings.databaseEnabled = ${config.enableDomStorage}
                        settings.allowFileAccess = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.cacheMode = ${if (config.offlineCache) "WebSettings.LOAD_DEFAULT" else "WebSettings.LOAD_NO_CACHE"}
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val url = request?.url?.toString() ?: return false
                                if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("file://")) {
                                    if (allowExternal && !url.startsWith("file://") && request.url?.host != Uri.parse(startUrl).host) {
                                        startActivity(Intent(Intent.ACTION_VIEW, request.url))
                                        return true
                                    }
                                    return false
                                }
                                return try {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    true
                                } catch (_: Exception) {
                                    true
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                $finishRefreshLine
                            }
                        }
                    }

                    $pullToRefreshCode

                    if (savedInstanceState == null) {
                        webView.loadUrl(startUrl)
                    } else {
                        webView.restoreState(savedInstanceState)
                    }
                }

                override fun onSaveInstanceState(outState: Bundle) {
                    super.onSaveInstanceState(outState)
                    webView.saveState(outState)
                }

                @Deprecated("Deprecated in Java")
                override fun onBackPressed() {
                    if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
                }
            }
            """.trimIndent()
        )

        // GitHub Actions workflow using Gradle without requiring pre-bundled gradlew binary
        writeFile(
            File(outputDir, ".github/workflows/build-web-apk.yml"),
            """
            name: Build WebView APK

            on:
              push:
                branches: [ "main" ]
              workflow_dispatch:

            permissions:
              contents: read

            jobs:
              build-apk:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@v4
                  - uses: actions/setup-java@v5
                    with:
                      distribution: 'temurin'
                      java-version: '17'
                  - name: Accept Android SDK Licenses
                    run: |
                      SDK_DIR="${'$'}{ANDROID_HOME:-${'$'}{ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
                      echo "ANDROID_HOME=${'$'}SDK_DIR" >> "${'$'}GITHUB_ENV"
                      echo "ANDROID_SDK_ROOT=${'$'}SDK_DIR" >> "${'$'}GITHUB_ENV"
                      SDKMANAGER="${'$'}SDK_DIR/cmdline-tools/latest/bin/sdkmanager"
                      if [ -x "${'$'}SDKMANAGER" ]; then
                        yes | "${'$'}SDKMANAGER" --licenses > /dev/null 2>&1 || true
                      fi
                  - name: Setup Gradle
                    uses: gradle/actions/setup-gradle@v4
                    with:
                      gradle-version: '8.9'
                  - name: Build Debug APK
                    run: gradle assembleDebug --stacktrace
                  - uses: actions/upload-artifact@v4
                    with:
                      name: webapp-debug-apk
                      path: app/build/outputs/apk/debug/*.apk
                      if-no-files-found: error
            """.trimIndent()
        )

        writeFile(
            File(outputDir, "README.md"),
            "# ${config.appName}\n\nتم توليد مشروع Android WebView بواسطة **APK Studio**.\nالمصدر: `$startUrl`\n"
        )

        ProjectImporter.analyzeDirectory(outputDir, "${config.appName} (Web→APK)")
    }

    suspend fun exportDirectoryToZip(sourceDir: File, outputUri: Uri, context: Context) =
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(outputUri)?.use { out ->
                ZipOutputStream(out).use { zos ->
                    sourceDir.walkTopDown().filter { it.isFile }.forEach { file ->
                        val rel = file.relativeTo(sourceDir).path.replace('\\', '/')
                        zos.putNextEntry(ZipEntry(rel))
                        FileInputStream(file).use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            } ?: throw IllegalStateException("تعذر حفظ ملف ZIP")
        }

    private fun writeFile(file: File, content: String) {
        file.parentFile?.mkdirs()
        file.writeText(content, Charsets.UTF_8)
    }

    private fun escapeKotlin(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")
    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
