package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.crypto.SecureVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "apk_studio_prefs")

data class UserPrefs(
    val encryptedToken: String = "",
    val githubUsername: String = "",
    val githubAvatarUrl: String = "",
    val githubName: String = "",
    val selectedRepoFullName: String = "",
    val selectedBranch: String = "main",
    val autoDownloadApk: Boolean = true,
    val darkTheme: Boolean = false,
    val useSystemTheme: Boolean = true,
    val gitAuthorName: String = "",
    val gitAuthorEmail: String = "",
    val lastProjectDir: String = "",
    val lastProjectName: String = ""
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val TOKEN = stringPreferencesKey("github_token_enc")
        val USERNAME = stringPreferencesKey("github_username")
        val AVATAR = stringPreferencesKey("github_avatar")
        val NAME = stringPreferencesKey("github_name")
        val SELECTED_REPO = stringPreferencesKey("selected_repo")
        val SELECTED_BRANCH = stringPreferencesKey("selected_branch")
        val AUTO_DOWNLOAD = booleanPreferencesKey("auto_download_apk")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val USE_SYSTEM_THEME = booleanPreferencesKey("use_system_theme")
        val GIT_NAME = stringPreferencesKey("git_author_name")
        val GIT_EMAIL = stringPreferencesKey("git_author_email")
        val LAST_PROJECT_DIR = stringPreferencesKey("last_project_dir")
        val LAST_PROJECT_NAME = stringPreferencesKey("last_project_name")
    }

    val prefsFlow: Flow<UserPrefs> = context.dataStore.data.map { p ->
        UserPrefs(
            encryptedToken = p[Keys.TOKEN] ?: "",
            githubUsername = p[Keys.USERNAME] ?: "",
            githubAvatarUrl = p[Keys.AVATAR] ?: "",
            githubName = p[Keys.NAME] ?: "",
            selectedRepoFullName = p[Keys.SELECTED_REPO] ?: "",
            selectedBranch = p[Keys.SELECTED_BRANCH] ?: "main",
            autoDownloadApk = p[Keys.AUTO_DOWNLOAD] ?: true,
            darkTheme = p[Keys.DARK_THEME] ?: false,
            useSystemTheme = p[Keys.USE_SYSTEM_THEME] ?: true,
            gitAuthorName = p[Keys.GIT_NAME] ?: "",
            gitAuthorEmail = p[Keys.GIT_EMAIL] ?: "",
            lastProjectDir = p[Keys.LAST_PROJECT_DIR] ?: "",
            lastProjectName = p[Keys.LAST_PROJECT_NAME] ?: ""
        )
    }

    suspend fun getDecryptedToken(): String {
        val enc = prefsFlow.first().encryptedToken
        return if (enc.isBlank()) "" else SecureVault.decrypt(enc)
    }

    suspend fun saveGitHubSession(token: String, username: String, name: String, avatarUrl: String) {
        val enc = SecureVault.encrypt(token.trim())
        context.dataStore.edit { p ->
            p[Keys.TOKEN] = enc
            p[Keys.USERNAME] = username
            p[Keys.NAME] = name
            p[Keys.AVATAR] = avatarUrl
            if (p[Keys.GIT_NAME].isNullOrBlank()) p[Keys.GIT_NAME] = name.ifBlank { username }
            if (p[Keys.GIT_EMAIL].isNullOrBlank()) p[Keys.GIT_EMAIL] = "$username@users.noreply.github.com"
        }
    }

    suspend fun clearGitHubSession() {
        context.dataStore.edit { p ->
            p.remove(Keys.TOKEN)
            p.remove(Keys.USERNAME)
            p.remove(Keys.NAME)
            p.remove(Keys.AVATAR)
        }
    }

    suspend fun setSelectedRepo(fullName: String, branch: String) {
        context.dataStore.edit { p ->
            p[Keys.SELECTED_REPO] = fullName
            p[Keys.SELECTED_BRANCH] = branch.ifBlank { "main" }
        }
    }

    suspend fun setAutoDownload(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_DOWNLOAD] = enabled }
    }

    suspend fun setTheme(dark: Boolean, useSystem: Boolean) {
        context.dataStore.edit {
            it[Keys.DARK_THEME] = dark
            it[Keys.USE_SYSTEM_THEME] = useSystem
        }
    }

    suspend fun setGitIdentity(name: String, email: String) {
        context.dataStore.edit {
            it[Keys.GIT_NAME] = name
            it[Keys.GIT_EMAIL] = email
        }
    }

    suspend fun setLastProject(dir: String, name: String) {
        context.dataStore.edit {
            it[Keys.LAST_PROJECT_DIR] = dir
            it[Keys.LAST_PROJECT_NAME] = name
        }
    }
}
