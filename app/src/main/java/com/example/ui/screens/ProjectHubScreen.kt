package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.ProjectSummary
import com.example.ui.components.AppSettingsSheetContent
import com.example.ui.components.AppUpdateDetailsDialog
import com.example.ui.components.AppUpdateStartupBanner
import com.example.ui.theme.GridLine
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RackCard
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.update.AppUpdateUiState
import com.example.update.GitHubReleaseInfo
import com.example.viewmodel.ProjectListViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectHubScreen(
    viewModel: ProjectListViewModel,
    onOpenProject: (String) -> Unit,
) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val soundFonts by viewModel.soundFonts.collectAsStateWithLifecycle()
    val presetsBySoundFontId by viewModel.presetsBySoundFontId.collectAsStateWithLifecycle()
    val isImportingSf2 by viewModel.isImportingSf2.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val updateUiState by viewModel.updateUiState.collectAsStateWithLifecycle()
    val updateSettings by viewModel.updateSettings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showAppSettingsSheet by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ProjectSummary?>(null) }
    var inspectedUpdateRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.retryInstallIfPermitted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val importMidiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importMidiFile(uri, context.contentResolver, onImported = onOpenProject)
        }
    }

    val importSf2Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importSoundFont(uri, context.contentResolver)
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1040.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Hero Studio Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, GridLine, RoundedCornerShape(16.dp)),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero),
                        contentDescription = stringResource(id = R.string.cd_hero_banner),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        ObsidianBg.copy(alpha = 0.92f),
                                        ObsidianBg.copy(alpha = 0.65f),
                                        Color.Transparent,
                                    ),
                                ),
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = NeonCyan)
                            Text(
                                text = "SYNTHGRID STUDIO",
                                style = MaterialTheme.typography.labelLarge,
                                color = NeonCyan,
                            )
                        }
                        Text(
                            text = "MIDI Editor & AI DAW",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Piano Roll multi-track, rak synth & SoundFont (.sf2), MIDI eksternal, ekspor .mid, dan Multi-Agent AI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(ObsidianBg.copy(alpha = 0.78f))
                            .border(1.dp, NeonViolet.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
                            .clickable { showAppSettingsSheet = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("open_app_settings_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.cd_app_settings),
                            tint = NeonViolet,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (soundFonts.isNotEmpty()) "Pengaturan (${soundFonts.size} .sf2)" else "Pengaturan",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                        )
                        if (updateUiState is AppUpdateUiState.UpdateAvailable ||
                            updateUiState is AppUpdateUiState.ReadyToInstall
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(NeonCyan),
                            )
                        }
                    }
                }

                // In-App Auto-Update Banner (GitHub Releases)
                AppUpdateStartupBanner(
                    updateState = updateUiState,
                    onOpenDetails = { inspectedUpdateRelease = it },
                    onDownloadAndInstall = { viewModel.downloadAndInstallUpdate(it, context) },
                    onCancelDownload = { viewModel.cancelUpdateDownload() },
                    onOpenInstallPermission = { viewModel.openInstallPermissionSettings(context) },
                    onInstallApk = { rel, path -> viewModel.installDownloadedApk(rel, path, context) },
                    onDismissBanner = { viewModel.dismissUpdateBanner() },
                )

                // Quick Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { showNewProjectDialog = true },
                        modifier = Modifier.weight(1f).height(50.dp).testTag("create_project_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianBg),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(id = R.string.new_project))
                    }
                    OutlinedButton(
                        onClick = {
                            importMidiLauncher.launch(arrayOf("audio/midi", "audio/x-midi", "application/octet-stream", "*/*"))
                        },
                        modifier = Modifier.weight(1f).height(50.dp).testTag("import_midi_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, tint = NeonViolet)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(id = R.string.import_midi), color = TextPrimary)
                    }
                }

                Text(
                    text = "${stringResource(id = R.string.projects_header)} (${projects.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )

                if (projects.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(SlatePanel)
                            .border(1.dp, GridLine, RoundedCornerShape(16.dp))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(40.dp))
                            Text(stringResource(id = R.string.no_projects_title), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(stringResource(id = R.string.no_projects_desc), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                } else {
                    BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        val columns = if (maxWidth >= 680.dp) 2 else 1
                        if (columns == 1) {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 16.dp),
                            ) {
                                items(projects, key = { it.project.id }) { summary ->
                                    ProjectCard(
                                        summary = summary,
                                        onClick = { onOpenProject(summary.project.id) },
                                        onDelete = { pendingDelete = summary },
                                    )
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(bottom = 16.dp),
                            ) {
                                items(projects, key = { it.project.id }) { summary ->
                                    ProjectCard(
                                        summary = summary,
                                        onClick = { onOpenProject(summary.project.id) },
                                        onDelete = { pendingDelete = summary },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewProjectDialog) {
        NewProjectDialog(
            onDismiss = { showNewProjectDialog = false },
            onCreate = { title, bpm ->
                showNewProjectDialog = false
                viewModel.createNewProject(title, bpm, onCreated = onOpenProject)
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Hapus Proyek?") },
            text = { Text("Proyek '${target.project.title}' beserta seluruh track dan nada MIDI akan dihapus permanen.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteProject(target.project.id)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCrimson),
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Batal") }
            },
        )
    }

    if (showAppSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAppSettingsSheet = false },
            sheetState = sheetState,
            containerColor = ObsidianBg,
            contentColor = TextPrimary,
        ) {
            Box(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                AppSettingsSheetContent(
                    soundFonts = soundFonts,
                    presetsByLibraryId = presetsBySoundFontId,
                    isImportingSf2 = isImportingSf2,
                    onImportSoundFont = { importSf2Launcher.launch(arrayOf("*/*")) },
                    onLoadPresets = { viewModel.loadSoundFontPresets(it) },
                    onRenameSoundFont = { id, newName -> viewModel.renameSoundFont(id, newName) },
                    onDeleteSoundFont = { viewModel.deleteSoundFont(it) },
                    onAuditionPreset = { entry, preset, pitches ->
                        viewModel.auditionSoundFontPreset(entry, preset, pitches)
                    },
                    updateUiState = updateUiState,
                    updateSettings = updateSettings,
                    onSaveUpdateRepo = { viewModel.saveUpdateRepo(it) },
                    onToggleAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
                    onToggleIncludePrereleases = { viewModel.setIncludePrereleases(it) },
                    onCheckForUpdates = { viewModel.checkForUpdates() },
                    onDownloadAndInstallUpdate = { viewModel.downloadAndInstallUpdate(it, context) },
                    onCancelUpdateDownload = { viewModel.cancelUpdateDownload() },
                    onOpenInstallPermission = { viewModel.openInstallPermissionSettings(context) },
                    onInstallDownloadedApk = { rel, path -> viewModel.installDownloadedApk(rel, path, context) },
                    onClose = { showAppSettingsSheet = false },
                )
            }
        }
    }

    inspectedUpdateRelease?.let { rel ->
        AppUpdateDetailsDialog(
            release = rel,
            updateState = updateUiState,
            onDismiss = { inspectedUpdateRelease = null },
            onSkipVersion = { viewModel.skipUpdateVersion(it) },
            onDownloadAndInstall = { viewModel.downloadAndInstallUpdate(it, context) },
            onCancelDownload = { viewModel.cancelUpdateDownload() },
            onOpenInstallPermission = { viewModel.openInstallPermissionSettings(context) },
            onInstallApk = { r, path -> viewModel.installDownloadedApk(r, path, context) },
        )
    }
}

@Composable
private fun ProjectCard(
    summary: ProjectSummary,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val dateStr = remember(summary.project.updatedAtMillis) {
        SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(summary.project.updatedAtMillis))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(RackCard)
            .border(1.dp, GridLine, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("project_card_${summary.project.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(NeonCyan.copy(alpha = 0.14f))
                    .border(1.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = NeonCyan)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = summary.project.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${summary.project.bpm} BPM • ${summary.project.timeSigNumerator}/${summary.project.timeSigDenominator} • ${summary.trackCount} Track • ${summary.noteCount} Nada",
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonCyan,
                )
                Text(
                    text = "Diubah $dateStr",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("delete_project_${summary.project.id}"),
        ) {
            Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus proyek", tint = TextSecondary)
        }
    }
}

@Composable
private fun NewProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, bpm: Int) -> Unit,
) {
    var title by remember { mutableStateOf("Komposisi Baru") }
    var bpm by remember { mutableIntStateOf(120) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Proyek MIDI Baru") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul Komposisi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_project_title_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Tempo Awal:", style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { bpm = (bpm - 5).coerceAtLeast(40) }) { Text("-5") }
                        Text("$bpm BPM", style = MaterialTheme.typography.labelLarge, color = NeonCyan)
                        OutlinedButton(onClick = { bpm = (bpm + 5).coerceAtMost(240) }) { Text("+5") }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, bpm) },
                modifier = Modifier.testTag("confirm_create_project_button"),
            ) {
                Text("Buka Studio")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
