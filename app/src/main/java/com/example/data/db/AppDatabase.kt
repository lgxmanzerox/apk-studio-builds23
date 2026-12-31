package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        WorkflowTemplateEntity::class,
        RepoTemplateLinkEntity::class,
        UploadJobEntity::class,
        UploadBlobEntity::class,
        DownloadJobEntity::class,
        KeystoreRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun workflowTemplateDao(): WorkflowTemplateDao
    abstract fun repoTemplateLinkDao(): RepoTemplateLinkDao
    abstract fun uploadDao(): UploadDao
    abstract fun downloadDao(): DownloadDao
    abstract fun keystoreDao(): KeystoreDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "apk_studio_v2.db"
                ).build().also { db ->
                    INSTANCE = db
                    CoroutineScope(Dispatchers.IO).launch {
                        seedBuiltInTemplates(db.workflowTemplateDao())
                    }
                }
            }
        }

        private suspend fun seedBuiltInTemplates(dao: WorkflowTemplateDao) {
            val existing = dao.getAll()
            if (existing.isEmpty()) {
                DefaultWorkflowTemplates.builtIns.forEach { dao.upsert(it) }
                return
            }
            // Refresh built-in templates safely without touching user-created custom templates
            val hasAnyDefault = existing.any { it.isDefault }
            DefaultWorkflowTemplates.builtIns.forEach { builtIn ->
                val match = existing.firstOrNull { it.isBuiltIn && it.fileName == builtIn.fileName }
                if (match == null) {
                    dao.upsert(builtIn.copy(isDefault = !hasAnyDefault && builtIn.isDefault))
                } else if (match.yamlContent != builtIn.yamlContent || match.description != builtIn.description) {
                    dao.upsert(
                        match.copy(
                            name = builtIn.name,
                            description = builtIn.description,
                            projectType = builtIn.projectType,
                            yamlContent = builtIn.yamlContent,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }
}

object DefaultWorkflowTemplates {
    val ANDROID_DEBUG_YAML = """
name: Build Android Debug APK

on:
  push:
    branches: [ "{{branch}}" ]
  workflow_dispatch:

permissions:
  contents: read

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Setup JDK {{java_version}}
        uses: actions/setup-java@v5
        with:
          distribution: 'temurin'
          java-version: '{{java_version}}'

      - name: Accept Android SDK Licenses
        run: |
          SDK_DIR="${'$'}{ANDROID_HOME:-${'$'}{ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
          echo "ANDROID_HOME=${'$'}SDK_DIR" >> "${'$'}GITHUB_ENV"
          echo "ANDROID_SDK_ROOT=${'$'}SDK_DIR" >> "${'$'}GITHUB_ENV"
          SDKMANAGER="${'$'}SDK_DIR/cmdline-tools/latest/bin/sdkmanager"
          if [ -x "${'$'}SDKMANAGER" ]; then
            yes | "${'$'}SDKMANAGER" --licenses > /dev/null 2>&1 || true
          fi

      - name: Ensure debug keystore exists
        run: |
          if [ ! -f "debug.keystore" ]; then
            keytool -genkeypair -v -storetype PKCS12 \
              -keystore debug.keystore \
              -alias androiddebugkey \
              -storepass android \
              -keypass android \
              -keyalg RSA -keysize 2048 -validity 10000 \
              -dname "CN=Android Debug,O=Android,C=US"
          fi
          if [ ! -f "my-upload-key.jks" ]; then
            keytool -genkeypair -v -storetype PKCS12 \
              -keystore my-upload-key.jks \
              -alias upload \
              -storepass android \
              -keypass android \
              -keyalg RSA -keysize 2048 -validity 10000 \
              -dname "CN=APK Studio,O=APK Studio Builder,C=SA"
          fi

      - name: Ensure Gradle wrapper is executable
        run: |
          if [ -f "./gradlew" ]; then
            chmod +x ./gradlew
          fi

      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v4

      - name: Build Debug APK
        run: |
          if [ -f "./gradlew" ]; then
            ./gradlew {{gradle_task}} --stacktrace
          else
            gradle {{gradle_task}} --stacktrace
          fi

      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: app-debug-apk
          path: |
            app/build/outputs/apk/**/*.apk
            **/build/outputs/apk/debug/*.apk
          if-no-files-found: error
    """.trimIndent()

    val ANDROID_RELEASE_SIGNED_YAML = """
name: Build Signed Release APK

on:
  push:
    branches: [ "{{branch}}" ]
  workflow_dispatch:

permissions:
  contents: write

jobs:
  release-build:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Setup JDK {{java_version}}
        uses: actions/setup-java@v5
        with:
          distribution: 'temurin'
          java-version: '{{java_version}}'

      - name: Accept Android SDK Licenses
        run: |
          SDK_DIR="${'$'}{ANDROID_HOME:-${'$'}{ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
          echo "ANDROID_HOME=${'$'}SDK_DIR" >> "${'$'}GITHUB_ENV"
          echo "ANDROID_SDK_ROOT=${'$'}SDK_DIR" >> "${'$'}GITHUB_ENV"
          SDKMANAGER="${'$'}SDK_DIR/cmdline-tools/latest/bin/sdkmanager"
          if [ -x "${'$'}SDKMANAGER" ]; then
            yes | "${'$'}SDKMANAGER" --licenses > /dev/null 2>&1 || true
          fi

      - name: Prepare Signing Keystores
        env:
          KEYSTORE_BASE64: ${'$'}{{ secrets.KEYSTORE_BASE64 }}
          KEYSTORE_PASSWORD: ${'$'}{{ secrets.KEYSTORE_PASSWORD }}
          KEY_ALIAS: ${'$'}{{ secrets.KEY_ALIAS }}
          KEY_PASSWORD: ${'$'}{{ secrets.KEY_PASSWORD }}
        run: |
          if [ -n "${'$'}KEYSTORE_BASE64" ]; then
            printf '%s' "${'$'}KEYSTORE_BASE64" | tr -d '\r\n ' | base64 -d > "${'$'}GITHUB_WORKSPACE/my-upload-key.jks"
          fi
          if [ ! -f "${'$'}GITHUB_WORKSPACE/my-upload-key.jks" ]; then
            echo "::warning::KEYSTORE_BASE64 secret not set or keystore missing; generating fallback keystore"
            PASS="${'$'}{KEYSTORE_PASSWORD:-android}"
            KPASS="${'$'}{KEY_PASSWORD:-${'$'}PASS}"
            ALIAS="${'$'}{KEY_ALIAS:-upload}"
            keytool -genkeypair -v -storetype PKCS12 \
              -keystore "${'$'}GITHUB_WORKSPACE/my-upload-key.jks" \
              -alias "${'$'}ALIAS" \
              -storepass "${'$'}PASS" \
              -keypass "${'$'}KPASS" \
              -keyalg RSA -keysize 2048 -validity 10000 \
              -dname "CN=APK Studio,O=APK Studio Builder,C=SA"
            echo "STORE_PASSWORD=${'$'}PASS" >> "${'$'}GITHUB_ENV"
            echo "KEY_PASSWORD=${'$'}KPASS" >> "${'$'}GITHUB_ENV"
          else
            echo "STORE_PASSWORD=${'$'}{KEYSTORE_PASSWORD}" >> "${'$'}GITHUB_ENV"
            echo "KEY_PASSWORD=${'$'}{KEY_PASSWORD:-${'$'}KEYSTORE_PASSWORD}" >> "${'$'}GITHUB_ENV"
          fi
          if [ ! -f "${'$'}GITHUB_WORKSPACE/debug.keystore" ]; then
            keytool -genkeypair -v -storetype PKCS12 \
              -keystore "${'$'}GITHUB_WORKSPACE/debug.keystore" \
              -alias androiddebugkey \
              -storepass android \
              -keypass android \
              -keyalg RSA -keysize 2048 -validity 10000 \
              -dname "CN=Android Debug,O=Android,C=US"
          fi

      - name: Build Release APK
        env:
          KEYSTORE_PATH: ${'$'}{{ github.workspace }}/my-upload-key.jks
          KEY_ALIAS: ${'$'}{{ secrets.KEY_ALIAS || 'upload' }}
        run: |
          if [ -f "./gradlew" ]; then
            chmod +x ./gradlew
            ./gradlew assembleRelease --stacktrace
          else
            echo "::error::gradlew not found in repository root"
            exit 1
          fi

      - name: Upload Release APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: app-release-apk
          path: app/build/outputs/apk/release/*.apk
          if-no-files-found: error
    """.trimIndent()

    val ANDROID_RELEASE_GITHUB_ASSET_YAML = """
name: Build & Publish Direct APK Release

on:
  workflow_dispatch:
    inputs:
      tag:
        description: 'Release tag'
        default: 'v1.0.0'
        required: true

permissions:
  contents: write

jobs:
  publish:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v5
        with:
          distribution: 'temurin'
          java-version: '{{java_version}}'
      - name: Accept Android SDK Licenses
        run: |
          SDK_DIR="${'$'}{ANDROID_HOME:-${'$'}{ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
          echo "ANDROID_HOME=${'$'}SDK_DIR" >> "${'$'}GITHUB_ENV"
          echo "ANDROID_SDK_ROOT=${'$'}SDK_DIR" >> "${'$'}GITHUB_ENV"
          SDKMANAGER="${'$'}SDK_DIR/cmdline-tools/latest/bin/sdkmanager"
          if [ -x "${'$'}SDKMANAGER" ]; then
            yes | "${'$'}SDKMANAGER" --licenses > /dev/null 2>&1 || true
          fi
      - name: Ensure keystores exist
        run: |
          if [ ! -f "debug.keystore" ]; then
            keytool -genkeypair -v -storetype PKCS12 \
              -keystore debug.keystore \
              -alias androiddebugkey \
              -storepass android \
              -keypass android \
              -keyalg RSA -keysize 2048 -validity 10000 \
              -dname "CN=Android Debug,O=Android,C=US"
          fi
          if [ ! -f "my-upload-key.jks" ]; then
            keytool -genkeypair -v -storetype PKCS12 \
              -keystore my-upload-key.jks \
              -alias upload \
              -storepass android \
              -keypass android \
              -keyalg RSA -keysize 2048 -validity 10000 \
              -dname "CN=APK Studio,O=APK Studio Builder,C=SA"
          fi
      - name: Build APK
        run: |
          chmod +x ./gradlew
          ./gradlew {{gradle_task}} --stacktrace
      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: direct-apk-artifact
          path: app/build/outputs/apk/**/*.apk
      - name: Attach APK to GitHub Release
        uses: softprops/action-gh-release@v2
        with:
          tag_name: ${'$'}{{ inputs.tag || 'latest-build' }}
          files: app/build/outputs/apk/**/*.apk
          generate_release_notes: true
    """.trimIndent()

    val FLUTTER_APK_YAML = """
name: Build Flutter APK

on:
  push:
    branches: [ "{{branch}}" ]
  workflow_dispatch:

jobs:
  flutter-build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v5
        with:
          distribution: 'temurin'
          java-version: '17'
      - uses: subosito/flutter-action@v2
        with:
          channel: 'stable'
      - run: flutter pub get
      - run: flutter build apk --release
      - uses: actions/upload-artifact@v4
        with:
          name: flutter-release-apk
          path: build/app/outputs/flutter-apk/*.apk
    """.trimIndent()

    val builtIns = listOf(
        WorkflowTemplateEntity(
            name = "Android Debug APK (افتراضي)",
            description = "يبني نسخة Debug من مشروع Gradle/Kotlin ويرفع ملف APK كـ Artifact تلقائي بدون أخطاء SDK",
            projectType = "ANDROID_GRADLE",
            fileName = "build-apk.yml",
            yamlContent = ANDROID_DEBUG_YAML,
            isDefault = true,
            isBuiltIn = true
        ),
        WorkflowTemplateEntity(
            name = "Android Release موقّع (Secrets)",
            description = "يفك تشفير Keystore من GitHub Secrets إلى my-upload-key.jks ويبني نسخة Release موقّعة رقمياً",
            projectType = "ANDROID_GRADLE",
            fileName = "build-release.yml",
            yamlContent = ANDROID_RELEASE_SIGNED_YAML,
            isDefault = false,
            isBuiltIn = true
        ),
        WorkflowTemplateEntity(
            name = "بناء ونشر APK مباشر في Releases",
            description = "ينشئ Artifact ويرفق ملف APK مباشرة داخل GitHub Release للتحميل المباشر بدون ZIP",
            projectType = "ANDROID_GRADLE",
            fileName = "release-apk.yml",
            yamlContent = ANDROID_RELEASE_GITHUB_ASSET_YAML,
            isDefault = false,
            isBuiltIn = true
        ),
        WorkflowTemplateEntity(
            name = "Flutter Release APK",
            description = "قالب جاهز لبناء مشاريع Flutter ورفع ملف APK النهائي تلقائياً",
            projectType = "FLUTTER",
            fileName = "flutter-apk.yml",
            yamlContent = FLUTTER_APK_YAML,
            isDefault = false,
            isBuiltIn = true
        )
    )

    fun render(template: String, branch: String, javaVersion: String = "17", gradleTask: String = "assembleDebug"): String {
        return template
            .replace("{{branch}}", branch.ifBlank { "main" })
            .replace("{{java_version}}", javaVersion)
            .replace("{{gradle_task}}", gradleTask)
    }

    /**
     * Detects known broken/deprecated workflow entries that cause failures on modern
     * GitHub Actions ubuntu-latest (ubuntu-26.04) runners.
     */
    fun detectLegacyIssues(yaml: String): List<String> {
        val issues = mutableListOf<String>()
        if (yaml.contains("android-actions/setup-android")) {
            issues.add("يستخدم android-actions/setup-android الذي يفشل بخطأ Failed to find package 'tools' على خوادم GitHub الجديدة")
        }
        if (Regex("""packages:\s*['"]?[^\n]*\btools\b""").containsMatchIn(yaml)) {
            issues.add("يطلب الحزمة الملغاة 'tools' في sdkmanager")
        }
        if (hasSetupGradleArguments(yaml)) {
            issues.add("يستخدم المعامل الملغى arguments: مع gradle/actions/setup-gradle@v4 (يجب فصله إلى خطوة run مستقلة)")
        }
        if (yaml.contains("actions/setup-java@v4")) {
            issues.add("يستخدم actions/setup-java@v4 القديم (يُنصح بالترقية إلى v5)")
        }
        return issues
    }

    private fun hasSetupGradleArguments(yaml: String): Boolean {
        val lines = yaml.lines()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.contains("gradle/actions/setup-gradle")) {
                val baseIndent = line.takeWhile { it == ' ' }.length
                var j = i + 1
                while (j < lines.size) {
                    val next = lines[j]
                    val trimmed = next.trim()
                    if (trimmed.isEmpty()) {
                        j++
                        continue
                    }
                    val nextIndent = next.takeWhile { it == ' ' }.length
                    if (nextIndent < baseIndent || (nextIndent <= baseIndent && trimmed.startsWith("- "))) {
                        break
                    }
                    if (trimmed.startsWith("arguments:")) {
                        return true
                    }
                    j++
                }
            }
            i++
        }
        return false
    }

    /**
     * Replaces legacy android-actions/setup-android step blocks with a safe shell step
     * using the pre-installed Android SDK on GitHub runners, splits removed `arguments:`
     * out of `gradle/actions/setup-gradle`, and upgrades setup-java@v4 -> v5.
     */
    fun autoFixLegacyYaml(yaml: String): String {
        val result = yaml.replace("actions/setup-java@v4", "actions/setup-java@v5")

        val lines = result.lines()
        val out = mutableListOf<String>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.contains("android-actions/setup-android")) {
                val prevNameIdx = if (out.isNotEmpty() && out.last().trimStart().startsWith("- name:")) out.lastIndex else -1
                val stepIndent = if (prevNameIdx >= 0) {
                    out[prevNameIdx].takeWhile { it == ' ' }
                } else {
                    line.takeWhile { it == ' ' }
                }
                if (prevNameIdx >= 0) {
                    out.removeAt(prevNameIdx)
                }

                val bodyIndentLen = stepIndent.length + 2
                var j = i + 1
                while (j < lines.size) {
                    val next = lines[j]
                    val trimmed = next.trim()
                    if (trimmed.isEmpty()) {
                        j++
                        continue
                    }
                    val nextIndent = next.takeWhile { it == ' ' }.length
                    if (nextIndent >= bodyIndentLen && !trimmed.startsWith("- ")) {
                        j++
                    } else {
                        break
                    }
                }

                val sub = "$stepIndent  "
                val cmd = "$stepIndent    "
                out.add("${stepIndent}- name: Accept Android SDK Licenses")
                out.add("${sub}run: |")
                out.add("${cmd}SDK_DIR=\"\${ANDROID_HOME:-\${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}\"")
                out.add("${cmd}echo \"ANDROID_HOME=\$SDK_DIR\" >> \"\$GITHUB_ENV\"")
                out.add("${cmd}echo \"ANDROID_SDK_ROOT=\$SDK_DIR\" >> \"\$GITHUB_ENV\"")
                out.add("${cmd}SDKMANAGER=\"\$SDK_DIR/cmdline-tools/latest/bin/sdkmanager\"")
                out.add("${cmd}if [ -x \"\$SDKMANAGER\" ]; then")
                out.add("${cmd}  yes | \"\$SDKMANAGER\" --licenses > /dev/null 2>&1 || true")
                out.add("${cmd}fi")
                i = j
            } else if (line.contains("gradle/actions/setup-gradle")) {
                val prevNameIdx = if (out.isNotEmpty() && out.last().trimStart().startsWith("- name:")) out.lastIndex else -1
                val stepIndent = if (prevNameIdx >= 0) {
                    out[prevNameIdx].takeWhile { it == ' ' }
                } else {
                    line.takeWhile { it == ' ' }
                }
                val originalName = if (prevNameIdx >= 0) {
                    out[prevNameIdx].trimStart().removePrefix("- name:").trim()
                } else {
                    "Run Gradle"
                }

                val bodyIndentLen = stepIndent.length + 2
                var j = i + 1
                val otherWithLines = mutableListOf<String>()
                var extractedArgs: String? = null
                var insideWith = false
                var withIndentLen = -1
                val otherStepLines = mutableListOf<String>()

                while (j < lines.size) {
                    val next = lines[j]
                    val trimmed = next.trim()
                    if (trimmed.isEmpty()) {
                        j++
                        continue
                    }
                    val nextIndent = next.takeWhile { it == ' ' }.length
                    if (nextIndent < bodyIndentLen || (nextIndent <= stepIndent.length && trimmed.startsWith("- "))) {
                        break
                    }
                    if (trimmed == "with:") {
                        insideWith = true
                        withIndentLen = nextIndent
                    } else if (insideWith && nextIndent > withIndentLen) {
                        if (trimmed.startsWith("arguments:")) {
                            extractedArgs = trimmed.removePrefix("arguments:").trim().trim('\'', '"')
                        } else {
                            otherWithLines.add(next)
                        }
                    } else {
                        insideWith = false
                        otherStepLines.add(next)
                    }
                    j++
                }

                if (extractedArgs != null) {
                    val usesLine = line.trimStart().removePrefix("- ").trimStart()
                    if (prevNameIdx >= 0) {
                        out[prevNameIdx] = "${stepIndent}- name: Setup Gradle"
                    } else {
                        out.add("${stepIndent}- name: Setup Gradle")
                    }
                    out.add("${stepIndent}  $usesLine")
                    if (otherWithLines.isNotEmpty()) {
                        out.add("${stepIndent}  with:")
                        out.addAll(otherWithLines)
                    }
                    out.addAll(otherStepLines)
                    out.add("")
                    val sub = "$stepIndent  "
                    val cmd = "$stepIndent    "
                    val runName = if (originalName.equals("Setup Gradle", ignoreCase = true)) "Run Gradle" else originalName
                    out.add("${stepIndent}- name: $runName")
                    out.add("${sub}run: |")
                    out.add("${cmd}if [ -f \"./gradlew\" ]; then")
                    out.add("${cmd}  ./gradlew $extractedArgs")
                    out.add("${cmd}else")
                    out.add("${cmd}  gradle $extractedArgs")
                    out.add("${cmd}fi")
                    i = j
                } else {
                    out.add(line)
                    i++
                }
            } else {
                out.add(line)
                i++
            }
        }
        return out.joinToString("\n")
    }
}
