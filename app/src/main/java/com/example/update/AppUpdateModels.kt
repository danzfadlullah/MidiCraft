package com.example.update

data class AppUpdateSettings(
    val githubRepo: String = "",
    val autoCheckEnabled: Boolean = true,
    val includePrereleases: Boolean = false,
    val skippedVersionTag: String = "",
    val lastCheckedAtMillis: Long = 0L,
    val lastInstalledPrereleaseAt: String = "",
)

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val body: String,
    val htmlUrl: String,
    val publishedAt: String,
    val isPrerelease: Boolean,
    val apkAssetName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
)

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState

    data object Checking : AppUpdateUiState

    data class UpToDate(
        val checkedAtMillis: Long,
        val latestTag: String?,
    ) : AppUpdateUiState

    data class UpdateAvailable(
        val release: GitHubReleaseInfo,
        val showStartupBanner: Boolean = true,
    ) : AppUpdateUiState

    data class Downloading(
        val release: GitHubReleaseInfo,
        val progressPercent: Int?,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateUiState

    data class ReadyToInstall(
        val release: GitHubReleaseInfo,
        val apkPath: String,
    ) : AppUpdateUiState

    data class NeedsInstallPermission(
        val release: GitHubReleaseInfo,
        val apkPath: String,
    ) : AppUpdateUiState

    data class Error(
        val message: String,
    ) : AppUpdateUiState
}
