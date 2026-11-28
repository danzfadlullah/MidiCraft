package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.prefs.UpdatePreferencesStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class AppUpdateManager(
    private val appContext: Context,
    private val preferencesStore: UpdatePreferencesStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val settings: StateFlow<AppUpdateSettings> = preferencesStore.settingsFlow
        .stateIn(scope, SharingStarted.Eagerly, AppUpdateSettings())

    private val _uiState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    private val startupCheckTriggered = AtomicBoolean(false)
    private var activeCheckJob: Job? = null
    private var activeDownloadJob: Job? = null

    init {
        cleanupOldUpdateApksAsync()
    }

    fun checkOnAppLaunchIfEnabled() {
        if (!startupCheckTriggered.compareAndSet(false, true)) return
        scope.launch {
            val currentSettings = preferencesStore.settingsFlow.first()
            if (!currentSettings.autoCheckEnabled) return@launch
            val repo = GitHubReleaseParser.normalizeRepoSlug(currentSettings.githubRepo) ?: return@launch
            val now = System.currentTimeMillis()
            val cooldownMs = TimeUnit.HOURS.toMillis(2)
            if (currentSettings.lastCheckedAtMillis > 0L && (now - currentSettings.lastCheckedAtMillis) < cooldownMs) {
                return@launch
            }
            runCheck(
                repoSlug = repo,
                includePrereleases = currentSettings.includePrereleases,
                skippedTag = currentSettings.skippedVersionTag,
                lastInstalledPrereleaseAt = currentSettings.lastInstalledPrereleaseAt,
                silentOnFailure = true,
                respectSkippedTag = true,
            )
        }
    }

    fun checkForUpdatesManual() {
        if (activeDownloadJob?.isActive == true) return
        activeCheckJob?.cancel()
        activeCheckJob = scope.launch {
            val currentSettings = preferencesStore.settingsFlow.first()
            val repo = GitHubReleaseParser.normalizeRepoSlug(currentSettings.githubRepo)
            if (repo == null) {
                _uiState.value = AppUpdateUiState.Error(
                    "Repositori GitHub belum diatur. Isi format owner/repo terlebih dahulu.",
                )
                return@launch
            }
            runCheck(
                repoSlug = repo,
                includePrereleases = currentSettings.includePrereleases,
                skippedTag = currentSettings.skippedVersionTag,
                lastInstalledPrereleaseAt = currentSettings.lastInstalledPrereleaseAt,
                silentOnFailure = false,
                respectSkippedTag = false,
            )
        }
    }

    private suspend fun runCheck(
        repoSlug: String,
        includePrereleases: Boolean,
        skippedTag: String,
        lastInstalledPrereleaseAt: String,
        silentOnFailure: Boolean,
        respectSkippedTag: Boolean,
    ) {
        if (!silentOnFailure) {
            _uiState.value = AppUpdateUiState.Checking
        }
        try {
            val releases = withContext(Dispatchers.IO) {
                val url = "https://api.github.com/repos/$repoSlug/releases?per_page=10"
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "SynthGridStudio-Android/${BuildConfig.VERSION_NAME}")
                    .build()

                client.newCall(request).execute().use { response ->
                    when {
                        response.code == 404 -> throw IllegalStateException(
                            "Repositori '$repoSlug' atau halaman Releases tidak ditemukan.",
                        )
                        response.code == 403 -> throw IllegalStateException(
                            "Batas API GitHub tercapai sementara. Coba beberapa saat lagi.",
                        )
                        !response.isSuccessful -> throw IllegalStateException(
                            "Gagal memeriksa update (HTTP ${response.code}).",
                        )
                        else -> Unit
                    }
                    val body = response.body?.string().orEmpty()
                    GitHubReleaseParser.parseReleasesJson(body, includePrereleases)
                }
            }

            val checkedAt = System.currentTimeMillis()
            preferencesStore.recordCheckTimestamp(checkedAt)

            val bestUpdate = GitHubReleaseParser.selectBestUpdate(
                releases = releases,
                currentVersionName = BuildConfig.VERSION_NAME,
                lastInstalledPrereleaseAt = lastInstalledPrereleaseAt,
            )

            if (bestUpdate == null) {
                if (!silentOnFailure) {
                    _uiState.value = AppUpdateUiState.UpToDate(
                        checkedAtMillis = checkedAt,
                        latestTag = releases.firstOrNull()?.tagName,
                    )
                }
                return
            }

            if (respectSkippedTag && bestUpdate.tagName == skippedTag) {
                return
            }

            _uiState.value = AppUpdateUiState.UpdateAvailable(
                release = bestUpdate,
                showStartupBanner = true,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!silentOnFailure) {
                _uiState.value = AppUpdateUiState.Error(
                    e.localizedMessage ?: "Gagal memeriksa pembaruan dari GitHub.",
                )
            }
        }
    }

    fun downloadAndInstall(release: GitHubReleaseInfo, uiContext: Context) {
        if (activeDownloadJob?.isActive == true) return
        activeDownloadJob = scope.launch {
            val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
            val safeTag = release.tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val targetApk = File(updatesDir, "SynthGrid-$safeTag.apk")
            val tempApk = File(updatesDir, "SynthGrid-$safeTag.apk.tmp")

            _uiState.value = AppUpdateUiState.Downloading(
                release = release,
                progressPercent = 0,
                downloadedBytes = 0L,
                totalBytes = release.apkSizeBytes,
            )

            try {
                withContext(Dispatchers.IO) {
                    val request = Request.Builder()
                        .url(release.apkDownloadUrl)
                        .header("Accept", "application/octet-stream")
                        .header("User-Agent", "SynthGridStudio-Android/${BuildConfig.VERSION_NAME}")
                        .build()

                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IllegalStateException("Gagal mengunduh APK (HTTP ${response.code}).")
                        }
                        val body = response.body ?: throw IllegalStateException("Respons unduhan kosong.")
                        val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                        var downloaded = 0L
                        var lastEmitTime = 0L

                        body.byteStream().use { input ->
                            FileOutputStream(tempApk).use { output ->
                                val buffer = ByteArray(16 * 1024)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    val now = System.currentTimeMillis()
                                    if (now - lastEmitTime >= 100L) {
                                        lastEmitTime = now
                                        val pct = if (totalBytes > 0L) {
                                            ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                        } else null
                                        _uiState.value = AppUpdateUiState.Downloading(
                                            release = release,
                                            progressPercent = pct,
                                            downloadedBytes = downloaded,
                                            totalBytes = totalBytes,
                                        )
                                    }
                                }
                                output.flush()
                            }
                        }
                    }

                    if (targetApk.exists()) targetApk.delete()
                    if (!tempApk.renameTo(targetApk)) {
                        tempApk.copyTo(targetApk, overwrite = true)
                        tempApk.delete()
                    }
                    if (!targetApk.exists() || targetApk.length() < 1024L) {
                        throw IllegalStateException("File APK hasil unduhan tidak valid atau terpotong.")
                    }
                }

                if (release.isPrerelease && release.publishedAt.isNotBlank()) {
                    preferencesStore.recordInstalledPrereleaseAt(release.publishedAt)
                }

                launchApkInstaller(release = release, apkFile = targetApk, uiContext = uiContext)
            } catch (e: CancellationException) {
                tempApk.delete()
                _uiState.value = AppUpdateUiState.UpdateAvailable(release = release, showStartupBanner = true)
                throw e
            } catch (e: Exception) {
                tempApk.delete()
                _uiState.value = AppUpdateUiState.Error(
                    e.localizedMessage ?: "Gagal mengunduh file APK pembaruan.",
                )
            }
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
    }

    fun launchApkInstaller(
        release: GitHubReleaseInfo,
        apkFile: File,
        uiContext: Context,
    ) {
        if (!apkFile.exists()) {
            _uiState.value = AppUpdateUiState.Error("File APK tidak ditemukan. Silakan unduh ulang.")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appContext.packageManager.canRequestPackageInstalls()) {
            _uiState.value = AppUpdateUiState.NeedsInstallPermission(
                release = release,
                apkPath = apkFile.absolutePath,
            )
            return
        }

        try {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile,
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            _uiState.value = AppUpdateUiState.ReadyToInstall(
                release = release,
                apkPath = apkFile.absolutePath,
            )
            uiContext.startActivity(installIntent)
        } catch (e: Exception) {
            _uiState.value = AppUpdateUiState.Error(
                e.localizedMessage ?: "Tidak dapat membuka installer APK sistem.",
            )
        }
    }

    fun openInstallPermissionSettings(uiContext: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${appContext.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            uiContext.startActivity(intent)
        }
    }

    fun retryInstallIfPermitted(uiContext: Context) {
        val state = _uiState.value
        if (state is AppUpdateUiState.NeedsInstallPermission) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || appContext.packageManager.canRequestPackageInstalls()) {
                launchApkInstaller(state.release, File(state.apkPath), uiContext)
            }
        }
    }

    fun dismissBanner() {
        val state = _uiState.value
        if (state is AppUpdateUiState.UpdateAvailable) {
            _uiState.value = state.copy(showStartupBanner = false)
        }
    }

    fun skipVersion(tagName: String) {
        scope.launch {
            preferencesStore.setSkippedVersionTag(tagName)
            _uiState.value = AppUpdateUiState.Idle
        }
    }

    fun saveGithubRepo(repoInput: String, onInvalid: () -> Unit = {}) {
        scope.launch {
            val normalized = preferencesStore.updateRepo(repoInput)
            if (repoInput.isNotBlank() && normalized == null) {
                onInvalid()
            } else {
                _uiState.value = AppUpdateUiState.Idle
            }
        }
    }

    fun setAutoCheckEnabled(enabled: Boolean) {
        scope.launch { preferencesStore.setAutoCheckEnabled(enabled) }
    }

    fun setIncludePrereleases(include: Boolean) {
        scope.launch { preferencesStore.setIncludePrereleases(include) }
    }

    private fun cleanupOldUpdateApksAsync() {
        scope.launch(Dispatchers.IO) {
            val updatesDir = File(appContext.cacheDir, "updates")
            if (!updatesDir.exists()) return@launch
            val cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(24)
            updatesDir.listFiles()?.forEach { file ->
                if (file.name.endsWith(".tmp") || file.lastModified() < cutoff) {
                    file.delete()
                }
            }
        }
    }
}
