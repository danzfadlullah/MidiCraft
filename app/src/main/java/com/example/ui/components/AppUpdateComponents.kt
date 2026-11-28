package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.GridLine
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.TrackEmerald
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RackCard
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackAmber
import com.example.update.AppUpdateSettings
import com.example.update.AppUpdateUiState
import com.example.update.GitHubReleaseInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppUpdateStartupBanner(
    updateState: AppUpdateUiState,
    onOpenDetails: (GitHubReleaseInfo) -> Unit,
    onDownloadAndInstall: (GitHubReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onInstallApk: (GitHubReleaseInfo, String) -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = when (updateState) {
        is AppUpdateUiState.UpdateAvailable -> updateState.showStartupBanner
        is AppUpdateUiState.Downloading,
        is AppUpdateUiState.NeedsInstallPermission,
        is AppUpdateUiState.ReadyToInstall -> true
        else -> false
    }

    AnimatedVisibility(visible = visible, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SlatePanel)
                .border(1.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                .padding(12.dp)
                .testTag("app_update_banner"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (updateState) {
                is AppUpdateUiState.UpdateAvailable -> {
                    val rel = updateState.release
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = NeonCyan)
                            Column {
                                Text(
                                    text = "Update Tersedia • ${rel.tagName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NeonCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${rel.apkAssetName} (${formatUpdateBytes(rel.apkSizeBytes)})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismissBanner,
                            modifier = Modifier.size(48.dp).testTag("dismiss_update_banner_button"),
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Tutup notifikasi update", tint = TextSecondary)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onOpenDetails(rel) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("update_banner_details_button"),
                        ) {
                            Text("Detail Rilis")
                        }
                        Button(
                            onClick = { onDownloadAndInstall(rel) },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianBg),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("update_banner_install_button"),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.update_download_install))
                        }
                    }
                }

                is AppUpdateUiState.Downloading -> {
                    val pct = updateState.progressPercent
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Mengunduh ${updateState.release.tagName} (${pct?.let { "$it%" } ?: "..."})",
                            style = MaterialTheme.typography.titleSmall,
                            color = NeonCyan,
                        )
                        Text(
                            text = "${formatUpdateBytes(updateState.downloadedBytes)} / ${formatUpdateBytes(updateState.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = TextSecondary,
                        )
                    }
                    if (pct != null) {
                        LinearProgressIndicator(
                            progress = { (pct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = NeonCyan,
                            trackColor = RackCard,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = NeonCyan,
                            trackColor = RackCard,
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onCancelDownload, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Batalkan", color = NeonCrimson)
                        }
                    }
                }

                is AppUpdateUiState.NeedsInstallPermission -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = TrackAmber)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Izin Instalasi APK Diperlukan",
                                style = MaterialTheme.typography.titleSmall,
                                color = TrackAmber,
                            )
                            Text(
                                text = "Aktifkan \"Izinkan dari sumber ini\" untuk SynthGrid, lalu kembali untuk langsung memasang ${updateState.release.tagName}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    Button(
                        onClick = onOpenInstallPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = TrackAmber, contentColor = ObsidianBg),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_install_permission_button"),
                    ) {
                        Text("Buka Setelan Izin Instalasi")
                    }
                }

                is AppUpdateUiState.ReadyToInstall -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "APK ${updateState.release.tagName} Siap Dipasang",
                                style = MaterialTheme.typography.titleSmall,
                                color = TrackEmerald,
                            )
                            Text(
                                text = "Jika dialog installer belum muncul, ketuk Pasang APK.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        Button(
                            onClick = { onInstallApk(updateState.release, updateState.apkPath) },
                            colors = ButtonDefaults.buttonColors(containerColor = TrackEmerald, contentColor = ObsidianBg),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("relaunch_apk_installer_button"),
                        ) {
                            Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pasang APK")
                        }
                    }
                }

                else -> Unit
            }
        }
    }
}

@Composable
fun AppUpdateSettingsSection(
    updateState: AppUpdateUiState,
    updateSettings: AppUpdateSettings,
    onSaveRepo: (String) -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onToggleIncludePrereleases: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onDownloadAndInstall: (GitHubReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onInstallApk: (GitHubReleaseInfo, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var repoInput by remember(updateSettings.githubRepo) { mutableStateOf(updateSettings.githubRepo) }
    LaunchedEffect(updateSettings.githubRepo) {
        if (repoInput != updateSettings.githubRepo) {
            repoInput = updateSettings.githubRepo
        }
    }

    val lastCheckedLabel = remember(updateSettings.lastCheckedAtMillis) {
        if (updateSettings.lastCheckedAtMillis <= 0L) {
            "Belum pernah diperiksa"
        } else {
            val fmt = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
            "Terakhir dicek: ${fmt.format(Date(updateSettings.lastCheckedAtMillis))}"
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlatePanel)
            .border(1.dp, NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("app_update_settings_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = NeonCyan)
                Column {
                    Text(
                        text = stringResource(R.string.update_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Versi terpasang: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • $lastCheckedLabel",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = TextSecondary,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    val trimmed = repoInput.trim()
                    if (trimmed != updateSettings.githubRepo) {
                        onSaveRepo(trimmed)
                    }
                    onCheckNow()
                },
                enabled = updateState !is AppUpdateUiState.Checking && updateState !is AppUpdateUiState.Downloading,
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianBg),
                modifier = Modifier.heightIn(min = 48.dp).testTag("check_updates_button"),
            ) {
                if (updateState is AppUpdateUiState.Checking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = ObsidianBg, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(if (updateState is AppUpdateUiState.Checking) "Mengecek..." else stringResource(R.string.update_check_now))
            }
        }

        // GitHub Repository input row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = repoInput,
                onValueChange = { repoInput = it },
                label = { Text("Repositori GitHub (owner/repo)") },
                placeholder = { Text("mis. username/SynthGrid-Studio") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("update_repo_input"),
            )
            OutlinedButton(
                onClick = { onSaveRepo(repoInput) },
                enabled = repoInput.trim() != updateSettings.githubRepo,
                modifier = Modifier.heightIn(min = 48.dp).testTag("save_update_repo_button"),
            ) {
                Text("Simpan")
            }
        }

        // Toggle Switches
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Cek update otomatis", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Text(
                    "Periksa rilis GitHub terbaru secara senyap saat aplikasi dibuka.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            Switch(
                checked = updateSettings.autoCheckEnabled,
                onCheckedChange = onToggleAutoCheck,
                modifier = Modifier.testTag("auto_check_updates_switch"),
                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = NeonCyan),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Sertakan build prarilis (latest-main)", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Text(
                    "Ikut memantau build rolling otomatis dari branch main selain tag v*.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            Switch(
                checked = updateSettings.includePrereleases,
                onCheckedChange = onToggleIncludePrereleases,
                modifier = Modifier.testTag("include_prerelease_updates_switch"),
                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = NeonViolet),
            )
        }

        // Status Feedback Box
        when (updateState) {
            is AppUpdateUiState.UpToDate -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(RackCard)
                        .border(1.dp, TrackEmerald.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                        .testTag("update_status_up_to_date"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = TrackEmerald)
                    Text(
                        text = buildString {
                            append("Aplikasi sudah menggunakan versi terbaru (v${BuildConfig.VERSION_NAME})")
                            updateState.latestTag?.let { append(" • Rilis GitHub: $it") }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TrackEmerald,
                    )
                }
            }

            is AppUpdateUiState.UpdateAvailable -> {
                val rel = updateState.release
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElevatedCard)
                        .border(1.dp, NeonCyan.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                        .testTag("update_status_available"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Pembaruan Ditemukan: ${rel.releaseName} (${rel.tagName})",
                        style = MaterialTheme.typography.titleSmall,
                        color = NeonCyan,
                    )
                    Text(
                        text = "Paket: ${rel.apkAssetName} • ${formatUpdateBytes(rel.apkSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = TextSecondary,
                    )
                    if (rel.body.isNotBlank()) {
                        Text(
                            text = rel.body.take(280),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = { onDownloadAndInstall(rel) },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianBg),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_download_update_button"),
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unduh & Pasang ${rel.tagName}")
                    }
                }
            }

            is AppUpdateUiState.Downloading -> {
                val pct = updateState.progressPercent
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(RackCard)
                        .border(1.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Mengunduh ${updateState.release.tagName}...", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                        Text(
                            text = "${pct?.let { "$it% • " } ?: ""}${formatUpdateBytes(updateState.downloadedBytes)} / ${formatUpdateBytes(updateState.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = TextSecondary,
                        )
                    }
                    if (pct != null) {
                        LinearProgressIndicator(
                            progress = { (pct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = NeonCyan,
                            trackColor = SlatePanel,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = NeonCyan, trackColor = SlatePanel)
                    }
                    OutlinedButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp),
                    ) {
                        Text("Batalkan", color = NeonCrimson)
                    }
                }
            }

            is AppUpdateUiState.NeedsInstallPermission -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(RackCard)
                        .border(1.dp, TrackAmber.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "APK ${updateState.release.tagName} telah diunduh. Aktifkan izin \"Izinkan dari sumber ini\" di setelan sistem untuk memasang langsung.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TrackAmber,
                    )
                    Button(
                        onClick = onOpenInstallPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = TrackAmber, contentColor = ObsidianBg),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text("Buka Setelan Izin Instalasi")
                    }
                }
            }

            is AppUpdateUiState.ReadyToInstall -> {
                Button(
                    onClick = { onInstallApk(updateState.release, updateState.apkPath) },
                    colors = ButtonDefaults.buttonColors(containerColor = TrackEmerald, contentColor = ObsidianBg),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pasang APK ${updateState.release.tagName}")
                }
            }

            is AppUpdateUiState.Error -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(RackCard)
                        .border(1.dp, NeonCrimson.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                        .testTag("update_status_error"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = NeonCrimson)
                    Text(
                        text = updateState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonCrimson,
                    )
                }
            }

            else -> Unit
        }
    }
}

@Composable
fun AppUpdateDetailsDialog(
    release: GitHubReleaseInfo,
    updateState: AppUpdateUiState,
    onDismiss: () -> Unit,
    onSkipVersion: (String) -> Unit,
    onDownloadAndInstall: (GitHubReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onInstallApk: (GitHubReleaseInfo, String) -> Unit,
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlatePanel,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Pembaruan ${release.releaseName}", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "v${BuildConfig.VERSION_NAME} → ${release.tagName} • ${release.apkAssetName} (${formatUpdateBytes(release.apkSizeBytes)})",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = NeonCyan,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(RackCard)
                        .border(1.dp, GridLine, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                ) {
                    Text(
                        text = release.body.ifBlank { "Pembaruan build baru dari GitHub Releases siap diunduh dan dipasang." },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                    )
                }

                if (updateState is AppUpdateUiState.Downloading) {
                    val pct = updateState.progressPercent
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Mengunduh... ${pct?.let { "$it%" } ?: ""} (${formatUpdateBytes(updateState.downloadedBytes)} / ${formatUpdateBytes(updateState.totalBytes)})",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonCyan,
                        )
                        if (pct != null) {
                            LinearProgressIndicator(
                                progress = { (pct / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = NeonCyan,
                                trackColor = RackCard,
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = NeonCyan, trackColor = RackCard)
                        }
                    }
                } else if (updateState is AppUpdateUiState.NeedsInstallPermission) {
                    Text(
                        text = "APK selesai diunduh. Aktifkan izin pemasangan aplikasi dari sumber ini di setelan Android agar installer dapat terbuka.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TrackAmber,
                    )
                } else if (updateState is AppUpdateUiState.Error) {
                    Text(
                        text = updateState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonCrimson,
                    )
                }

                if (release.htmlUrl.isNotBlank()) {
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp), tint = TextSecondary)
                        Spacer(Modifier.width(6.dp))
                        Text("Lihat Halaman Rilis di GitHub", color = TextSecondary)
                    }
                }
            }
        },
        confirmButton = {
            when (updateState) {
                is AppUpdateUiState.Downloading -> {
                    OutlinedButton(onClick = onCancelDownload, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Batalkan", color = NeonCrimson)
                    }
                }
                is AppUpdateUiState.NeedsInstallPermission -> {
                    Button(
                        onClick = onOpenInstallPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = TrackAmber, contentColor = ObsidianBg),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Buka Izin")
                    }
                }
                is AppUpdateUiState.ReadyToInstall -> {
                    Button(
                        onClick = { onInstallApk(updateState.release, updateState.apkPath) },
                        colors = ButtonDefaults.buttonColors(containerColor = TrackEmerald, contentColor = ObsidianBg),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Pasang APK")
                    }
                }
                else -> {
                    Button(
                        onClick = { onDownloadAndInstall(release) },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianBg),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("dialog_download_install_button"),
                    ) {
                        Text("Unduh & Pasang")
                    }
                }
            }
        },
        dismissButton = {
            Row {
                if (updateState is AppUpdateUiState.UpdateAvailable) {
                    TextButton(
                        onClick = {
                            onSkipVersion(release.tagName)
                            onDismiss()
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Lewati Versi", color = TextMuted)
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Tutup")
                }
            }
        },
    )
}

private fun formatUpdateBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        val kb = (bytes / 1024.0).coerceAtLeast(1.0)
        String.format(Locale.US, "%.0f KB", kb)
    }
}
