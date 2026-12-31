package com.example.data.project

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

object ProjectImporter {
    private val IGNORED_DIRS = setOf(
        ".git", ".gradle", "build", ".idea", "node_modules", ".dart_tool", ".cxx"
    )
    private val IGNORED_FILES = setOf(
        "local.properties", ".DS_Store", "Thumbs.db"
    )
    private const val MAX_GITHUB_FILE_SIZE = 100L * 1024L * 1024L

    fun shouldIgnoreRelativePath(path: String): Boolean {
        val parts = path.replace('\\', '/').trim('/').split('/')
        if (parts.isEmpty()) return true
        if (parts.last() in IGNORED_FILES) return true
        if (parts.dropLast(1).any { it in IGNORED_DIRS }) return true
        return false
    }

    suspend fun importZip(context: Context, zipUri: Uri, targetDir: File): ProjectConfig =
        withContext(Dispatchers.IO) {
            if (targetDir.exists()) targetDir.deleteRecursively()
            targetDir.mkdirs()

            val zipName = queryDisplayName(context, zipUri) ?: "project.zip"
            val canonicalRoot = targetDir.canonicalPath

            context.contentResolver.openInputStream(zipUri)?.use { input ->
                ZipInputStream(input).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name.replace('\\', '/')
                        if (!entry.isDirectory && !shouldIgnoreRelativePath(name)) {
                            val outFile = File(targetDir, name)
                            if (outFile.canonicalPath.startsWith(canonicalRoot + File.separator)) {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: throw IllegalStateException("تعذر فتح ملف ZIP")

            // Unwrap single enclosing root folder inside the ZIP automatically
            val effectiveDir = unwrapSingleRootDir(targetDir)
            analyzeDirectory(effectiveDir, zipName)
        }

    suspend fun importFolder(context: Context, treeUri: Uri, targetDir: File): ProjectConfig =
        withContext(Dispatchers.IO) {
            if (targetDir.exists()) targetDir.deleteRecursively()
            targetDir.mkdirs()

            val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                ?: throw IllegalStateException("تعذر الوصول للمجلد المحدد")
            val folderName = rootDoc.name ?: "folder-project"
            copyDocTree(context, rootDoc, targetDir, "")
            analyzeDirectory(targetDir, folderName)
        }

    suspend fun importMultipleFiles(context: Context, uris: List<Uri>, targetDir: File): ProjectConfig =
        withContext(Dispatchers.IO) {
            if (targetDir.exists()) targetDir.deleteRecursively()
            targetDir.mkdirs()
            uris.forEach { uri ->
                val name = queryDisplayName(context, uri) ?: return@forEach
                val out = File(targetDir, name)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(out).use { output -> input.copyTo(output) }
                }
            }
            analyzeDirectory(targetDir, "${uris.size} ملفات")
        }

    private fun copyDocTree(context: Context, doc: DocumentFile, destRoot: File, relPrefix: String) {
        doc.listFiles().forEach { child ->
            val name = child.name ?: return@forEach
            val rel = if (relPrefix.isEmpty()) name else "$relPrefix/$name"
            if (shouldIgnoreRelativePath(rel)) return@forEach
            if (child.isDirectory) {
                if (name !in IGNORED_DIRS) {
                    copyDocTree(context, child, destRoot, rel)
                }
            } else {
                val out = File(destRoot, rel)
                out.parentFile?.mkdirs()
                context.contentResolver.openInputStream(child.uri)?.use { input ->
                    FileOutputStream(out).use { output -> input.copyTo(output) }
                }
            }
        }
    }

    private fun unwrapSingleRootDir(dir: File): File {
        val children = dir.listFiles() ?: return dir
        if (children.size == 1 && children[0].isDirectory) {
            return children[0]
        }
        return dir
    }

    fun analyzeDirectory(rootDir: File, sourceName: String): ProjectConfig {
        val files = rootDir.walkTopDown()
            .filter { it.isFile }
            .filter {
                val rel = it.relativeTo(rootDir).path.replace('\\', '/')
                !shouldIgnoreRelativePath(rel)
            }
            .toList()

        val totalBytes = files.sumOf { it.length() }
        val oversized = files
            .filter { it.length() > MAX_GITHUB_FILE_SIZE }
            .map { it.relativeTo(rootDir).path.replace('\\', '/') }

        val hasGradle = files.any { it.name == "build.gradle.kts" || it.name == "build.gradle" }
        val hasPubspec = files.any { it.name == "pubspec.yaml" }
        val hasIndexHtml = files.any { it.name.equals("index.html", ignoreCase = true) }

        val projectType = when {
            hasPubspec -> ProjectType.FLUTTER
            hasGradle -> ProjectType.ANDROID_GRADLE
            hasIndexHtml -> ProjectType.WEB_APP
            else -> ProjectType.OTHER
        }

        val appGradle = files.firstOrNull {
            val rel = it.relativeTo(rootDir).path.replace('\\', '/')
            rel == "app/build.gradle.kts" || rel == "app/build.gradle"
        } ?: files.firstOrNull { it.name == "build.gradle.kts" || it.name == "build.gradle" }

        val manifest = files.firstOrNull {
            it.name == "AndroidManifest.xml" && it.path.contains("src/main")
        } ?: files.firstOrNull { it.name == "AndroidManifest.xml" }

        val stringsXml = files.firstOrNull {
            it.name == "strings.xml" && it.path.contains("values/strings.xml")
        }

        val gradleText = appGradle?.safeReadText().orEmpty()
        val manifestText = manifest?.safeReadText().orEmpty()
        val stringsText = stringsXml?.safeReadText().orEmpty()

        val appId = extractRegex(gradleText, """applicationId\s*[=]?\s*["']([^"']+)["']""")
            ?: extractRegex(gradleText, """namespace\s*[=]?\s*["']([^"']+)["']""")
            ?: extractRegex(manifestText, """package\s*=\s*["']([^"']+)["']""")
            ?: ""

        val versionName = extractRegex(gradleText, """versionName\s*[=]?\s*["']([^"']+)["']""") ?: "1.0"
        val versionCode = extractRegex(gradleText, """versionCode\s*[=]?\s*(\d+)""")?.toIntOrNull() ?: 1

        val minSdk = extractRegex(gradleText, """minSdk(?:Version)?\s*[=(]?\s*(\d+)""")?.toIntOrNull() ?: 24
        val targetSdk = extractRegex(gradleText, """targetSdk(?:Version)?\s*[=(]?\s*(\d+)""")?.toIntOrNull() ?: 35
        val compileSdk = extractRegex(gradleText, """compileSdk(?:Version)?\s*(?:=\s*release\(|\s*[=(]?\s*)(\d+)""")?.toIntOrNull()
            ?: maxOf(targetSdk, 35)

        val appName = extractRegex(stringsText, """<string\s+name="app_name"\s*>([^<]+)</string>""")
            ?: extractRegex(manifestText, """android:label="([^"@]+)"""")
            ?: sourceName.substringBeforeLast('.')

        val mainActivity = extractRegex(
            manifestText,
            """<activity[^>]*android:name="([^"]+)"[^>]*>[\s\S]*?android\.intent\.category\.LAUNCHER"""
        ) ?: ".MainActivity"

        val permissions = Regex("""<uses-permission[^>]*android:name="([^"]+)"""")
            .findAll(manifestText)
            .map { it.groupValues[1] }
            .distinct()
            .toList()
            .ifEmpty { listOf("android.permission.INTERNET") }

        val supportsRtl = !manifestText.contains("""android:supportsRtl="false"""")
        val allowBackup = !manifestText.contains("""android:allowBackup="false"""")
        val cleartext = manifestText.contains("""android:usesCleartextTraffic="true"""")

        val missingKeystores = mutableListOf<String>()
        val relSet = files.map { it.relativeTo(rootDir).path.replace('\\', '/') }.toSet()
        listOf("my-upload-key.jks", "debug.keystore", "upload-keystore.p12", "release.keystore").forEach { ksName ->
            if (gradleText.contains(ksName) && relSet.none { it.endsWith(ksName) }) {
                missingKeystores.add(ksName)
            }
        }

        val workflows = files
            .filter {
                val rel = it.relativeTo(rootDir).path.replace('\\', '/')
                rel.startsWith(".github/workflows/") && (rel.endsWith(".yml") || rel.endsWith(".yaml"))
            }
            .map { it.name }

        val hasWrapper = relSet.any { it == "gradlew" }

        return ProjectConfig(
            sourceName = sourceName,
            localDirPath = rootDir.absolutePath,
            projectType = projectType,
            fileCount = files.size,
            totalBytes = totalBytes,
            oversizedFiles = oversized,
            appName = appName,
            applicationId = appId,
            versionName = versionName,
            versionCode = versionCode,
            mainActivity = mainActivity,
            minSdk = minSdk,
            targetSdk = targetSdk,
            compileSdk = compileSdk,
            supportsRtl = supportsRtl,
            allowBackup = allowBackup,
            usesCleartextTraffic = cleartext,
            permissions = permissions,
            missingKeystores = missingKeystores,
            hasGradleWrapper = hasWrapper,
            existingWorkflows = workflows
        )
    }

    /**
     * Compares an existing ProjectConfig against a newly imported ZIP/folder so the user
     * can review and choose which updated metadata fields to apply (no more stale metadata!).
     */
    fun compareConfigs(old: ProjectConfig, new: ProjectConfig): ProjectUpdateComparison {
        val diffs = mutableListOf<ProjectDiffItem>()
        fun check(key: String, label: String, oldV: String, newV: String) {
            if (newV.isNotBlank() && oldV != newV) {
                diffs.add(ProjectDiffItem(key, label, oldV.ifBlank { "—" }, newV))
            }
        }
        check("appName", "اسم التطبيق", old.appName, new.appName)
        check("applicationId", "معرف الحزمة (Package ID)", old.applicationId, new.applicationId)
        check("versionName", "اسم الإصدار (Version Name)", old.versionName, new.versionName)
        if (old.versionCode != new.versionCode) {
            diffs.add(ProjectDiffItem("versionCode", "رقم الإصدار (Version Code)", old.versionCode.toString(), new.versionCode.toString()))
        }
        if (old.minSdk != new.minSdk) {
            diffs.add(ProjectDiffItem("minSdk", "الحد الأدنى (minSdk)", "API ${old.minSdk}", "API ${new.minSdk}"))
        }
        if (old.targetSdk != new.targetSdk) {
            diffs.add(ProjectDiffItem("targetSdk", "المستهدف (targetSdk)", "API ${old.targetSdk}", "API ${new.targetSdk}"))
        }
        if (old.compileSdk != new.compileSdk) {
            diffs.add(ProjectDiffItem("compileSdk", "التجميع (compileSdk)", "API ${old.compileSdk}", "API ${new.compileSdk}"))
        }
        if (old.permissions.toSet() != new.permissions.toSet()) {
            diffs.add(ProjectDiffItem("permissions", "الصلاحيات", "${old.permissions.size} صلاحية", "${new.permissions.size} صلاحية"))
        }
        return ProjectUpdateComparison(newConfig = new, items = diffs)
    }

    /**
     * Patches the local Android Gradle project files (strings.xml, build.gradle(.kts), AndroidManifest.xml)
     * with the user's edited ProjectConfig right before uploading to GitHub.
     */
    suspend fun applyConfigPatches(config: ProjectConfig) = withContext(Dispatchers.IO) {
        val rootDir = File(config.localDirPath)
        if (!rootDir.exists()) return@withContext

        // Patch strings.xml app_name
        val stringsFile = rootDir.walkTopDown().firstOrNull {
            it.isFile && it.path.replace('\\', '/').endsWith("src/main/res/values/strings.xml")
        }
        if (stringsFile != null && config.appName.isNotBlank()) {
            val content = stringsFile.readText()
            val updated = if (content.contains("""name="app_name"""")) {
                content.replace(
                    Regex("""(<string\s+name="app_name"\s*>)[^<]*(</string>)"""),
                    "$1${escapeXml(config.appName)}$2"
                )
            } else {
                content.replace("</resources>", "    <string name=\"app_name\">${escapeXml(config.appName)}</string>\n</resources>")
            }
            stringsFile.writeText(updated)
        }

        // Patch app/build.gradle.kts or app/build.gradle
        val gradleFile = File(rootDir, "app/build.gradle.kts").takeIf { it.exists() }
            ?: File(rootDir, "app/build.gradle").takeIf { it.exists() }
        if (gradleFile != null) {
            var text = gradleFile.readText()
            if (config.applicationId.isNotBlank()) {
                text = text.replace(
                    Regex("""(applicationId\s*[=]?\s*["'])[^"']+(['"])"""),
                    "$1${config.applicationId}$2"
                )
            }
            text = text.replace(
                Regex("""(versionName\s*[=]?\s*["'])[^"']+(['"])"""),
                "$1${config.versionName}$2"
            )
            text = text.replace(
                Regex("""(versionCode\s*[=]?\s*)\d+"""),
                "$1${config.versionCode}"
            )
            text = text.replace(
                Regex("""(minSdk(?:Version)?\s*[=(]?\s*)\d+"""),
                "$1${config.minSdk}"
            )
            text = text.replace(
                Regex("""(targetSdk(?:Version)?\s*[=(]?\s*)\d+"""),
                "$1${config.targetSdk}"
            )
            gradleFile.writeText(text)
        }

        // Patch AndroidManifest.xml flags + permissions
        val manifestFile = rootDir.walkTopDown().firstOrNull {
            it.isFile && it.path.replace('\\', '/').endsWith("src/main/AndroidManifest.xml")
        }
        if (manifestFile != null) {
            var m = manifestFile.readText()
            m = updateBooleanAttr(m, "android:supportsRtl", config.supportsRtl)
            m = updateBooleanAttr(m, "android:allowBackup", config.allowBackup)
            m = updateBooleanAttr(m, "android:usesCleartextTraffic", config.usesCleartextTraffic)

            // Sync uses-permission entries cleanly
            val existingPerms = Regex("""<uses-permission[^>]*android:name="([^"]+)"[^/]*/>""")
                .findAll(m)
                .map { it.groupValues[1] }
                .toSet()

            val toAdd = config.permissions.filter { it !in existingPerms }
            val appTagRegex = Regex("""<application(?=\s|>)""")
            if (toAdd.isNotEmpty() && appTagRegex.containsMatchIn(m)) {
                val addBlock = toAdd.joinToString("\n") {
                    """    <uses-permission android:name="$it" />"""
                } + "\n\n"
                m = appTagRegex.replaceFirst(m, "$addBlock    <application")
            }
            manifestFile.writeText(m)
        }
    }

    private fun updateBooleanAttr(xml: String, attr: String, value: Boolean): String {
        // Recover manifests previously corrupted with literal "\n" after <application
        val cleaned = xml.replace("<application\\n", "<application\n")
        val appOpenTagRegex = Regex("""<application(?=\s|>)[^>]*>""")
        val match = appOpenTagRegex.find(cleaned) ?: return cleaned
        val tag = match.value
        val attrRegex = Regex("""$attr="(true|false)"""")
        val updatedTag = if (attrRegex.containsMatchIn(tag)) {
            tag.replace(attrRegex, "$attr=\"$value\"")
        } else {
            val tagPrefix = "<application"
            tagPrefix + "\n        $attr=\"$value\"" + tag.removePrefix(tagPrefix)
        }
        return cleaned.replaceRange(match.range, updatedTag)
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun extractRegex(text: String, pattern: String): String? =
        Regex(pattern).find(text)?.groupValues?.getOrNull(1)?.trim()

    private fun File.safeReadText(): String = try {
        if (length() > 500_000) "" else readText(Charsets.UTF_8)
    } catch (_: Exception) {
        ""
    }

    fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
