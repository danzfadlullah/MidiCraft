package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.Sf2Preset
import com.example.model.DRUM_MIDI_CHANNEL
import com.example.model.MidiTrack
import com.example.model.SoundFontLibraryEntry
import com.example.model.SynthEngineType
import com.example.model.displayChannelNumber
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.GridLine
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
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
import java.util.Locale

@Composable
fun AppSettingsSheetContent(
    soundFonts: List<SoundFontLibraryEntry>,
    presetsByLibraryId: Map<String, List<Sf2Preset>>,
    isImportingSf2: Boolean,
    tracks: List<MidiTrack> = emptyList(),
    initialSelectedTrackId: String? = null,
    midiDeviceCount: Int = 0,
    onImportSoundFont: () -> Unit,
    onLoadPresets: (SoundFontLibraryEntry) -> Unit,
    onRenameSoundFont: (id: String, newName: String) -> Unit,
    onDeleteSoundFont: (id: String) -> Unit,
    onAuditionPreset: (SoundFontLibraryEntry, Sf2Preset, List<Int>) -> Unit,
    onAssignToTrack: ((trackId: String, entry: SoundFontLibraryEntry, preset: Sf2Preset) -> Unit)? = null,
    onRevertTrackToBuiltIn: ((trackId: String) -> Unit)? = null,
    updateUiState: AppUpdateUiState = AppUpdateUiState.Idle,
    updateSettings: AppUpdateSettings = AppUpdateSettings(),
    onSaveUpdateRepo: (String) -> Unit = {},
    onToggleAutoCheckUpdates: (Boolean) -> Unit = {},
    onToggleIncludePrereleases: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onDownloadAndInstallUpdate: (GitHubReleaseInfo) -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onOpenInstallPermission: () -> Unit = {},
    onInstallDownloadedApk: (GitHubReleaseInfo, String) -> Unit = { _, _ -> },
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedSf2Id by remember(soundFonts) {
        mutableStateOf(soundFonts.firstOrNull()?.id)
    }
    LaunchedEffect(soundFonts) {
        if (selectedSf2Id == null || soundFonts.none { it.id == selectedSf2Id }) {
            selectedSf2Id = soundFonts.firstOrNull()?.id
        }
    }

    val selectedEntry = remember(soundFonts, selectedSf2Id) {
        soundFonts.firstOrNull { it.id == selectedSf2Id } ?: soundFonts.firstOrNull()
    }

    LaunchedEffect(selectedEntry?.id) {
        selectedEntry?.let(onLoadPresets)
    }

    var targetTrackId by remember(tracks, initialSelectedTrackId) {
        mutableStateOf(initialSelectedTrackId ?: tracks.firstOrNull()?.id)
    }
    LaunchedEffect(tracks) {
        if (targetTrackId == null || tracks.none { it.id == targetTrackId }) {
            targetTrackId = tracks.firstOrNull()?.id
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedBankFilter by remember(selectedEntry?.id) { mutableStateOf<Int?>(null) }
    var highlightedPreset by remember(selectedEntry?.id) { mutableStateOf<Sf2Preset?>(null) }
    var renameTarget by remember { mutableStateOf<SoundFontLibraryEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<SoundFontLibraryEntry?>(null) }

    val allPresetsForEntry = remember(selectedEntry, presetsByLibraryId) {
        selectedEntry?.let { presetsByLibraryId[it.id] }.orEmpty()
    }

    LaunchedEffect(allPresetsForEntry) {
        if (highlightedPreset == null || allPresetsForEntry.none {
                it.bank == highlightedPreset?.bank && it.program == highlightedPreset?.program
            }
        ) {
            highlightedPreset = allPresetsForEntry.firstOrNull()
        }
    }

    val availableBanks = remember(allPresetsForEntry) {
        allPresetsForEntry.map { it.bank }.distinct().sorted()
    }

    val filteredPresets by remember(allPresetsForEntry, searchQuery, selectedBankFilter) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase(Locale.getDefault())
            allPresetsForEntry.filter { preset ->
                val bankOk = selectedBankFilter == null || preset.bank == selectedBankFilter
                val queryOk = q.isEmpty() ||
                    preset.name.lowercase(Locale.getDefault()).contains(q) ||
                    preset.program.toString().contains(q) ||
                    "b${preset.bank}:p${preset.program}".contains(q)
                bankOk && queryOk
            }
        }
    }

    val totalStorageBytes = remember(soundFonts) { soundFonts.sumOf { it.fileSizeBytes } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("app_settings_sheet"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(NeonViolet.copy(alpha = 0.2f))
                        .border(1.dp, NeonViolet.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = NeonViolet)
                }
                Column {
                    Text(
                        text = stringResource(R.string.app_settings_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Pustaka SoundFont (.sf2) • ${soundFonts.size} file (${formatBytes(totalStorageBytes)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(48.dp).testTag("close_app_settings_button"),
            ) {
                Icon(Icons.Default.Close, contentDescription = "Tutup pengaturan", tint = TextSecondary)
            }
        }

        // Section 1: SoundFont Manager Action Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SlatePanel)
                .border(1.dp, NeonViolet.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = NeonViolet)
                Column {
                    Text(
                        text = stringResource(R.string.sf2_manager_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Disalin persisten di aplikasi • Siap pakai ulang di semua proyek",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onImportSoundFont,
                enabled = !isImportingSf2,
                colors = ButtonDefaults.buttonColors(containerColor = NeonViolet, contentColor = Color.White),
                modifier = Modifier.heightIn(min = 48.dp).testTag("sf2_manager_import_button"),
            ) {
                if (isImportingSf2) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(if (isImportingSf2) "Memuat..." else "Impor .sf2")
            }
        }

        if (soundFonts.isEmpty()) {
            // Empty Library State
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(RackCard)
                    .border(1.dp, GridLine, RoundedCornerShape(14.dp))
                    .padding(24.dp)
                    .testTag("sf2_empty_state"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.AudioFile, contentDescription = null, tint = NeonViolet, modifier = Modifier.size(40.dp))
                Text(
                    text = "Pustaka SoundFont (.sf2) Masih Kosong",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Text(
                    text = "Impor file .sf2 lokal untuk menyimpannya di pustaka aplikasi, mencari preset per bank, mengaudisi nada, dan menukarnya ke track MIDI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        } else {
            // Responsive Split: Library List + Preset Browser & Track Swapper
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isWide = maxWidth >= 700.dp
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SoundFontLibraryListPane(
                            soundFonts = soundFonts,
                            selectedId = selectedEntry?.id,
                            tracks = tracks,
                            onSelect = { selectedSf2Id = it.id },
                            onRename = { renameTarget = it },
                            onDelete = { deleteTarget = it },
                            modifier = Modifier.weight(0.42f),
                        )
                        SoundFontBrowserAndSwapPane(
                            entry = selectedEntry,
                            presets = filteredPresets,
                            totalPresetCount = allPresetsForEntry.size,
                            availableBanks = availableBanks,
                            selectedBankFilter = selectedBankFilter,
                            searchQuery = searchQuery,
                            highlightedPreset = highlightedPreset,
                            tracks = tracks,
                            targetTrackId = targetTrackId,
                            onSearchChange = { searchQuery = it },
                            onSelectBankFilter = { selectedBankFilter = it },
                            onSelectPreset = { highlightedPreset = it },
                            onAudition = { preset, pitches ->
                                selectedEntry?.let { onAuditionPreset(it, preset, pitches) }
                            },
                            onSelectTargetTrack = { targetTrackId = it },
                            onAssignToTrack = onAssignToTrack,
                            onRevertTrackToBuiltIn = onRevertTrackToBuiltIn,
                            modifier = Modifier.weight(0.58f),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SoundFontLibraryListPane(
                            soundFonts = soundFonts,
                            selectedId = selectedEntry?.id,
                            tracks = tracks,
                            onSelect = { selectedSf2Id = it.id },
                            onRename = { renameTarget = it },
                            onDelete = { deleteTarget = it },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SoundFontBrowserAndSwapPane(
                            entry = selectedEntry,
                            presets = filteredPresets,
                            totalPresetCount = allPresetsForEntry.size,
                            availableBanks = availableBanks,
                            selectedBankFilter = selectedBankFilter,
                            searchQuery = searchQuery,
                            highlightedPreset = highlightedPreset,
                            tracks = tracks,
                            targetTrackId = targetTrackId,
                            onSearchChange = { searchQuery = it },
                            onSelectBankFilter = { selectedBankFilter = it },
                            onSelectPreset = { highlightedPreset = it },
                            onAudition = { preset, pitches ->
                                selectedEntry?.let { onAuditionPreset(it, preset, pitches) }
                            },
                            onSelectTargetTrack = { targetTrackId = it },
                            onAssignToTrack = onAssignToTrack,
                            onRevertTrackToBuiltIn = onRevertTrackToBuiltIn,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Track Swap Matrix even when library is empty (allows reverting tracks to built-in synth)
        if (soundFonts.isEmpty() && tracks.isNotEmpty() && onRevertTrackToBuiltIn != null) {
            val sf2Tracks = tracks.filter { it.synthParams.engineType == SynthEngineType.SOUNDFONT_SF2 }
            if (sf2Tracks.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SlatePanel)
                        .border(1.dp, GridLine, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Track dengan SoundFont Aktif", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    sf2Tracks.forEach { tr ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Ch ${displayChannelNumber(tr.midiChannel)} • ${tr.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                            )
                            OutlinedButton(onClick = { onRevertTrackToBuiltIn(tr.id) }) {
                                Text("Pakai Synth Bawaan")
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = GridLine)

        // Section 2: GitHub Releases Auto-Update & Direct APK Installer
        AppUpdateSettingsSection(
            updateState = updateUiState,
            updateSettings = updateSettings,
            onSaveRepo = onSaveUpdateRepo,
            onToggleAutoCheck = onToggleAutoCheckUpdates,
            onToggleIncludePrereleases = onToggleIncludePrereleases,
            onCheckNow = onCheckForUpdates,
            onDownloadAndInstall = onDownloadAndInstallUpdate,
            onCancelDownload = onCancelUpdateDownload,
            onOpenInstallPermission = onOpenInstallPermission,
            onInstallApk = onInstallDownloadedApk,
        )

        // Section 3: Studio Engine & App Status inside App Settings
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SlatePanel)
                .border(1.dp, GridLine, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Info Engine & Studio", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(
                text = "• Audio Engine: 44.1 kHz Stereo • 24-Voice Polyphonic + .sf2 Sampler\n" +
                    "• Penyimpanan SoundFont: Direktori privat terkelola (${soundFonts.size} arsip)\n" +
                    "• Perangkat MIDI USB/BLE terdeteksi: $midiDeviceCount",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }

    renameTarget?.let { entry ->
        var newName by remember(entry.id) { mutableStateOf(entry.displayName) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Ganti Nama SoundFont") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Nama Tampilan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sf2_rename_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameSoundFont(entry.id, newName)
                        renameTarget = null
                    },
                    enabled = newName.trim().isNotEmpty(),
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Batal") }
            },
        )
    }

    deleteTarget?.let { entry ->
        val usedByCount = tracks.count {
            it.synthParams.sf2LibraryId == entry.id ||
                (it.synthParams.sf2FileName == entry.originalFileName && it.synthParams.engineType == SynthEngineType.SOUNDFONT_SF2)
        }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus File SoundFont?") },
            text = {
                Text(
                    if (usedByCount > 0) {
                        "'${entry.displayName}' sedang dipakai oleh $usedByCount track. Menghapus file ini akan mengembalikan track tersebut ke synth bawaan."
                    } else {
                        "File '${entry.displayName}' (${formatBytes(entry.fileSizeBytes)}) akan dihapus permanen dari pustaka aplikasi."
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSoundFont(entry.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCrimson),
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun SoundFontLibraryListPane(
    soundFonts: List<SoundFontLibraryEntry>,
    selectedId: String?,
    tracks: List<MidiTrack>,
    onSelect: (SoundFontLibraryEntry) -> Unit,
    onRename: (SoundFontLibraryEntry) -> Unit,
    onDelete: (SoundFontLibraryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(RackCard)
            .border(1.dp, GridLine, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Daftar File .sf2 (${soundFonts.size})",
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 100.dp, max = 240.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(soundFonts, key = { it.id }) { entry ->
                val selected = entry.id == selectedId
                val usingTracks = tracks.filter {
                    it.synthParams.engineType == SynthEngineType.SOUNDFONT_SF2 &&
                        (it.synthParams.sf2LibraryId == entry.id || it.synthParams.sf2FileName == entry.originalFileName)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) NeonViolet.copy(alpha = 0.16f) else ElevatedCard)
                        .border(1.dp, if (selected) NeonViolet else GridLine, RoundedCornerShape(10.dp))
                        .clickable { onSelect(entry) }
                        .padding(10.dp)
                        .testTag("sf2_library_card_${entry.id}"),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) NeonViolet else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${formatBytes(entry.fileSizeBytes)} • ${entry.presetCount} preset • Bank ${entry.banksSummary}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row {
                            IconButton(
                                onClick = { onRename(entry) },
                                modifier = Modifier.size(48.dp).testTag("sf2_rename_${entry.id}"),
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Ganti nama", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { onDelete(entry) },
                                modifier = Modifier.size(48.dp).testTag("sf2_delete_${entry.id}"),
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus file", tint = NeonCrimson, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    if (usingTracks.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            usingTracks.forEach { tr ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(tr.colorHex).copy(alpha = 0.18f))
                                        .border(1.dp, Color(tr.colorHex).copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "Ch ${displayChannelNumber(tr.midiChannel)}: ${tr.name}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(tr.colorHex),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SoundFontBrowserAndSwapPane(
    entry: SoundFontLibraryEntry?,
    presets: List<Sf2Preset>,
    totalPresetCount: Int,
    availableBanks: List<Int>,
    selectedBankFilter: Int?,
    searchQuery: String,
    highlightedPreset: Sf2Preset?,
    tracks: List<MidiTrack>,
    targetTrackId: String?,
    onSearchChange: (String) -> Unit,
    onSelectBankFilter: (Int?) -> Unit,
    onSelectPreset: (Sf2Preset) -> Unit,
    onAudition: (Sf2Preset, List<Int>) -> Unit,
    onSelectTargetTrack: (String) -> Unit,
    onAssignToTrack: ((String, SoundFontLibraryEntry, Sf2Preset) -> Unit)?,
    onRevertTrackToBuiltIn: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val activeTargetTrack = remember(tracks, targetTrackId) {
        tracks.firstOrNull { it.id == targetTrackId } ?: tracks.firstOrNull()
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(RackCard)
            .border(1.dp, GridLine, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (entry == null) {
            Text("Pilih file .sf2 untuk melihat daftar preset.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            return@Column
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Preset: ${entry.displayName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Menampilkan ${presets.size} dari $totalPresetCount preset (${entry.bankName})",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
        }

        // Search box
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = NeonCyan) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Bersihkan pencarian", tint = TextSecondary)
                    }
                }
            },
            placeholder = { Text("Cari preset atau nomor program...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("sf2_preset_search_input"),
        )

        // Bank Filter Chips
        if (availableBanks.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = selectedBankFilter == null,
                    onClick = { onSelectBankFilter(null) },
                    label = { Text("Semua Bank") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonViolet.copy(alpha = 0.25f),
                        selectedLabelColor = NeonViolet,
                    ),
                )
                availableBanks.forEach { bank ->
                    val isDrumBank = bank == 128
                    FilterChip(
                        selected = selectedBankFilter == bank,
                        onClick = { onSelectBankFilter(bank) },
                        label = { Text(if (isDrumBank) "Bank 128 (Drum)" else "Bank $bank") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = (if (isDrumBank) TrackAmber else NeonCyan).copy(alpha = 0.22f),
                            selectedLabelColor = if (isDrumBank) TrackAmber else NeonCyan,
                        ),
                    )
                }
            }
        }

        // Live Audition Bar for highlighted preset
        AnimatedVisibility(visible = highlightedPreset != null) {
            highlightedPreset?.let { preset ->
                val isDrumBank = preset.bank == 128
                val auditionPads = if (isDrumBank) {
                    listOf(
                        "Kick" to listOf(36),
                        "Snare" to listOf(38),
                        "Hat" to listOf(42),
                        "Crash" to listOf(49),
                    )
                } else {
                    listOf(
                        "C4" to listOf(60),
                        "E4" to listOf(64),
                        "G4" to listOf(67),
                        "Cmaj" to listOf(60, 64, 67),
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SlatePanel)
                        .border(1.dp, NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Audisi Cepat • B${preset.bank}:P${preset.program} ${preset.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        auditionPads.forEach { (label, pitches) ->
                            OutlinedButton(
                                onClick = { onAudition(preset, pitches) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("sf2_audition_${label.lowercase()}"),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(14.dp), tint = NeonCyan)
                                Spacer(Modifier.width(3.dp))
                                Text(label, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }

        // Preset list (bounded height inside vertical scroll)
        if (presets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SlatePanel),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (totalPresetCount == 0) "Memuat daftar preset..." else "Tidak ada preset yang cocok.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 230.dp)
                    .testTag("sf2_preset_list"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(presets, key = { "${it.bank}_${it.program}_${it.name}" }) { preset ->
                    val isHighlighted = highlightedPreset?.bank == preset.bank &&
                        highlightedPreset.program == preset.program &&
                        highlightedPreset.name == preset.name
                    val isAssignedToTarget = activeTargetTrack?.synthParams?.let { p ->
                        p.engineType == SynthEngineType.SOUNDFONT_SF2 &&
                            (p.sf2LibraryId == entry.id || p.sf2FileName == entry.originalFileName) &&
                            p.sf2Bank == preset.bank &&
                            p.sf2Program == preset.program
                    } == true

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isHighlighted) NeonViolet.copy(alpha = 0.2f) else ElevatedCard)
                            .border(
                                width = 1.dp,
                                color = when {
                                    isAssignedToTarget -> NeonCyan
                                    isHighlighted -> NeonViolet
                                    else -> GridLine
                                },
                                shape = RoundedCornerShape(8.dp),
                            )
                            .clickable {
                                onSelectPreset(preset)
                                onAudition(preset, listOf(if (preset.bank == 128) 36 else 60))
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(SlatePanel)
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = "B${preset.bank}:P${preset.program}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = if (preset.bank == 128) TrackAmber else NeonCyan,
                                )
                            }
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (onAssignToTrack != null && activeTargetTrack != null) {
                            if (isAssignedToTarget) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Aktif di track",
                                    tint = NeonCyan,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                TextButton(
                                    onClick = {
                                        onSelectPreset(preset)
                                        onAssignToTrack(activeTargetTrack.id, entry, preset)
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Pakai", color = NeonViolet)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Track Swap Matrix (visible in Studio context)
        if (tracks.isNotEmpty() && onAssignToTrack != null) {
            HorizontalDivider(color = GridLine)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Tukar SoundFont ke Track MIDI",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tracks.forEach { track ->
                        val selected = track.id == activeTargetTrack?.id
                        val trackColor = Color(track.colorHex)
                        val isSf2 = track.synthParams.engineType == SynthEngineType.SOUNDFONT_SF2
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectTargetTrack(track.id) },
                            leadingIcon = {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(trackColor))
                            },
                            label = {
                                val engineTag = if (isSf2) track.synthParams.sf2PresetName ?: ".sf2" else track.synthParams.engineType.displayName
                                Text("Ch ${displayChannelNumber(track.midiChannel)} ${track.name} ($engineTag)")
                            },
                            modifier = Modifier.testTag("sf2_target_track_${track.id}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = trackColor.copy(alpha = 0.22f),
                                selectedLabelColor = TextPrimary,
                            ),
                        )
                    }
                }

                if (activeTargetTrack != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val applyPreset = highlightedPreset ?: presets.firstOrNull()
                        Button(
                            onClick = {
                                if (applyPreset != null) {
                                    onAssignToTrack(activeTargetTrack.id, entry, applyPreset)
                                }
                            },
                            enabled = applyPreset != null,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("sf2_apply_to_track_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianBg),
                        ) {
                            Text(
                                text = "Terapkan ke ${activeTargetTrack.name}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (activeTargetTrack.synthParams.engineType == SynthEngineType.SOUNDFONT_SF2 && onRevertTrackToBuiltIn != null) {
                            OutlinedButton(
                                onClick = { onRevertTrackToBuiltIn(activeTargetTrack.id) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("sf2_revert_track_button"),
                            ) {
                                Text(
                                    text = if (activeTargetTrack.midiChannel == DRUM_MIDI_CHANNEL) "Synth 808" else "Synth Bawaan",
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        val kb = (bytes / 1024.0).coerceAtLeast(1.0)
        String.format(Locale.US, "%.0f KB", kb)
    }
}
