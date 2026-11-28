package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.update.AppUpdateSettings
import com.example.update.GitHubReleaseParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.updatePrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "synthgrid_update_prefs")

class UpdatePreferencesStore(private val context: Context) {

    private object Keys {
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val AUTO_CHECK_ENABLED = booleanPreferencesKey("auto_check_enabled")
        val INCLUDE_PRERELEASES = booleanPreferencesKey("include_prereleases")
        val SKIPPED_VERSION_TAG = stringPreferencesKey("skipped_version_tag")
        val LAST_CHECKED_AT_MILLIS = longPreferencesKey("last_checked_at_millis")
        val LAST_INSTALLED_PRERELEASE_AT = stringPreferencesKey("last_installed_prerelease_at")
    }

    private val buildConfigRepoDefault: String
        get() = GitHubReleaseParser.normalizeRepoSlug(BuildConfig.GITHUB_UPDATE_REPO).orEmpty()

    val settingsFlow: Flow<AppUpdateSettings> = context.updatePrefsDataStore.data.map { prefs ->
        val storedRepo = prefs[Keys.GITHUB_REPO]?.trim().orEmpty()
        AppUpdateSettings(
            githubRepo = storedRepo.ifEmpty { buildConfigRepoDefault },
            autoCheckEnabled = prefs[Keys.AUTO_CHECK_ENABLED] ?: true,
            includePrereleases = prefs[Keys.INCLUDE_PRERELEASES] ?: false,
            skippedVersionTag = prefs[Keys.SKIPPED_VERSION_TAG].orEmpty(),
            lastCheckedAtMillis = prefs[Keys.LAST_CHECKED_AT_MILLIS] ?: 0L,
            lastInstalledPrereleaseAt = prefs[Keys.LAST_INSTALLED_PRERELEASE_AT].orEmpty(),
        )
    }

    suspend fun updateRepo(repoInput: String): String? {
        val normalized = GitHubReleaseParser.normalizeRepoSlug(repoInput)
        context.updatePrefsDataStore.edit { prefs ->
            prefs[Keys.GITHUB_REPO] = normalized.orEmpty()
            prefs[Keys.SKIPPED_VERSION_TAG] = ""
        }
        return normalized
    }

    suspend fun setAutoCheckEnabled(enabled: Boolean) {
        context.updatePrefsDataStore.edit { it[Keys.AUTO_CHECK_ENABLED] = enabled }
    }

    suspend fun setIncludePrereleases(include: Boolean) {
        context.updatePrefsDataStore.edit {
            it[Keys.INCLUDE_PRERELEASES] = include
            it[Keys.SKIPPED_VERSION_TAG] = ""
        }
    }

    suspend fun setSkippedVersionTag(tag: String) {
        context.updatePrefsDataStore.edit { it[Keys.SKIPPED_VERSION_TAG] = tag }
    }

    suspend fun recordCheckTimestamp(millis: Long) {
        context.updatePrefsDataStore.edit { it[Keys.LAST_CHECKED_AT_MILLIS] = millis }
    }

    suspend fun recordInstalledPrereleaseAt(publishedAt: String) {
        context.updatePrefsDataStore.edit { it[Keys.LAST_INSTALLED_PRERELEASE_AT] = publishedAt }
    }
}
