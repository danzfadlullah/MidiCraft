package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.DRUM_MIDI_CHANNEL
import com.example.model.DrumEditorMode
import com.example.model.EditorTool
import com.example.model.GridSnap
import com.example.model.MidiTrack
import com.example.model.StemRole
import com.example.model.SynthEngineType
import com.example.model.TargetStemOption
import com.example.model.displayChannelNumber
import com.example.ui.components.AiStudioContent
import com.example.ui.components.AppSettingsSheetContent
import com.example.ui.components.InstrumentRackContent
import com.example.ui.components.LiveDrumKitStage
import com.example.ui.components.LivePitchBendWheel
import com.example.ui.components.MidiHardwareContent
import com.example.ui.components.PianoRoll
import com.example.ui.theme.ElevatedCard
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
import com.example.ui.theme.TrackAmber
import com.example.viewmodel.StudioViewModel

private enum class StudioSheetType {
    NONE,
    INSTRUMENT_RACK,
    MIDI_HARDWARE,
    AI_STUDIO,
    APP_SETTINGS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    onBack: () -> Unit,
) {
    val project by viewModel.project.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val pitchBendEvents by viewModel.pitchBendEvents.collectAsStateWithLifecycle()
    val livePitchBendValue by viewModel.livePitchBendValue.collectAsStateWithLifecycle()
    val bottomLaneMode by viewModel.bottomLaneMode.collectAsStateWithLifecycle()
    val drumEditorMode by viewModel.drumEditorMode.collectAsStateWithLifecycle()
    val selectedTrackId by viewModel.selectedTrackId.collectAsStateWithLifecycle()
    val selectedNoteIds by viewModel.selectedNoteIds.collectAsStateWithLifecycle()
    val activeTool by viewModel.activeTool.collectAsStateWithLifecycle()
    val gridSnap by viewModel.gridSnap.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val autoRollEnabled by viewModel.autoRollEnabled.collectAsStateWithLifecycle()
    val playheadTick by viewModel.playheadTick.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val sf2Presets by viewModel.activeTrackSf2Presets.collectAsStateWithLifecycle()
    val soundFonts by viewModel.soundFonts.collectAsStateWithLifecycle()
    val presetsByLibraryId by viewModel.presetsByLibraryId.collectAsStateWithLifecycle()
    val isImportingSf2 by viewModel.isImportingSf2.collectAsStateWithLifecycle()
    val isMidiSupported by viewModel.isMidiSupported.collectAsStateWithLifecycle()
    val midiDevices by viewModel.midiDevices.collectAsStateWithLifecycle()
    val connectedInputDeviceId by viewModel.connectedInputDeviceId.collectAsStateWithLifecycle()
    val midiLogs by viewModel.midiLogs.collectAsStateWithLifecycle()

    val aiSettings by viewModel.aiSettings.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val updateUiState by viewModel.updateUiState.collectAsStateWithLifecycle()
    val updateSettings by viewModel.updateSettings.collectAsStateWithLifecycle()

    val activeTrack = remember(tracks, selectedTrackId) {
        tracks.firstOrNull { it.id == selectedTrackId } ?: tracks.firstOrNull()
    }
    val activeTrackNotes = remember(notes, activeTrack) {
        notes.filter { it.trackId == activeTrack?.id }
    }
    val activeTrackPitchBends = remember(pitchBendEvents, activeTrack) {
        pitchBendEvents.filter { it.trackId == activeTrack?.id }
    }
    val isDrumTrack = activeTrack?.midiChannel == DRUM_MIDI_CHANNEL

    var activeSheet by remember { mutableStateOf(StudioSheetType.NONE) }
    var showAddTrackDialog by remember { mutableStateOf(false) }
    var showProjectSettingsDialog by remember { mutableStateOf(false) }
    var zoomX by remember { mutableFloatStateOf(1f) }

    // Pending audio transcription parameters for SAF launcher callback
    var pendingAudioStem by remember { mutableStateOf(TargetStemOption.ALL_INSTRUMENTS) }
    var pendingAudioNotes by remember { mutableStateOf("") }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.retryInstallIfPermitted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val exportMidiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/midi"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportProjectToMidi(uri, context.contentResolver)
        }
    }

    val loadSf2Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.loadSoundFontForActiveTrack(uri, context.contentResolver)
        }
    }

    val importSf2ToLibraryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importSoundFontToLibrary(uri, context.contentResolver)
        }
    }

    val pickAudioTranscribeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.runLocalAudioTranscription(uri, context.contentResolver, pendingAudioStem, pendingAudioNotes)
        }
    }

    BackHandler {
        if (activeSheet != StudioSheetType.NONE) {
            activeSheet = StudioSheetType.NONE
        } else {
            viewModel.stop()
            onBack()
        }
    }

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val ticksPerBeat = project.ppqn.coerceAtLeast(1)
    val totalBeatsFromStart = playheadTick / ticksPerBeat
    val currentBar = (totalBeatsFromStart / project.timeSigNumerator) + 1
    val currentBeat = (totalBeatsFromStart % project.timeSigNumerator) + 1

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
        ) {
            // --- TOP TRANSPORT & STUDIO HEADER ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SlatePanel)
                    .border(0.5.dp, GridLine)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = {
                        viewModel.stop()
                        onBack()
                    },
                    modifier = Modifier.testTag("studio_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = TextPrimary)
                }

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showProjectSettingsDialog = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("project_settings_trigger"),
                ) {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${project.bpm} BPM • ${project.timeSigNumerator}/${project.timeSigDenominator} • $currentBar:$currentBeat",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan,
                    )
                }

                // Transport buttons
                IconButton(
                    onClick = { viewModel.togglePlayPause() },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (isPlaying) NeonCyan else RackCard)
                        .testTag("transport_play_pause_button"),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_pause),
                        tint = if (isPlaying) ObsidianBg else NeonCyan,
                    )
                }

                IconButton(
                    onClick = { viewModel.stop() },
                    modifier = Modifier.testTag("transport_stop_button"),
                ) {
                    Icon(Icons.Default.Stop, contentDescription = stringResource(R.string.cd_stop), tint = TextPrimary)
                }

                IconButton(
                    onClick = { viewModel.toggleRecording() },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isRecording) NeonCrimson.copy(alpha = 0.25f) else Color.Transparent)
                        .testTag("transport_record_button"),
                ) {
                    Icon(
                        Icons.Default.FiberManualRecord,
                        contentDescription = stringResource(R.string.cd_record),
                        tint = if (isRecording) NeonCrimson else TextSecondary,
                    )
                }

                IconButton(
                    onClick = { viewModel.toggleLoop() },
                    modifier = Modifier.testTag("transport_loop_button"),
                ) {
                    Icon(
                        Icons.Default.Repeat,
                        contentDescription = stringResource(R.string.cd_loop),
                        tint = if (project.loopEnabled) NeonCyan else TextMuted,
                    )
                }

                IconButton(onClick = { viewModel.undo() }, enabled = canUndo, modifier = Modifier.testTag("undo_button")) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.cd_undo), tint = if (canUndo) TextPrimary else TextMuted)
                }
                IconButton(onClick = { viewModel.redo() }, enabled = canRedo, modifier = Modifier.testTag("redo_button")) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = stringResource(R.string.cd_redo), tint = if (canRedo) TextPrimary else TextMuted)
                }

                // Studio Feature Sheet Triggers
                OutlinedButton(
                    onClick = { activeSheet = StudioSheetType.INSTRUMENT_RACK },
                    modifier = Modifier.testTag("open_instrument_rack_button"),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = NeonCyan)
                    Spacer(Modifier.width(4.dp))
                    Text("Synth/.sf2", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = { activeSheet = StudioSheetType.MIDI_HARDWARE },
                    modifier = Modifier.testTag("open_midi_hub_button"),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(Icons.Default.Cable, contentDescription = null, modifier = Modifier.size(16.dp), tint = NeonCyan)
                    Spacer(Modifier.width(4.dp))
                    Text("MIDI (${midiDevices.size})", style = MaterialTheme.typography.labelLarge)
                }

                Button(
                    onClick = { activeSheet = StudioSheetType.AI_STUDIO },
                    modifier = Modifier.testTag("open_ai_studio_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonViolet, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("AI Agents", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = {
                        val safeName = project.title.replace(Regex("[^a-zA-Z0-9._-]"), "_") + ".mid"
                        exportMidiLauncher.launch(safeName)
                    },
                    modifier = Modifier.testTag("export_midi_button"),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = TrackAmber)
                    Spacer(Modifier.width(4.dp))
                    Text("Ekspor .mid", style = MaterialTheme.typography.labelLarge)
                }

                IconButton(
                    onClick = { activeSheet = StudioSheetType.APP_SETTINGS },
                    modifier = Modifier.size(48.dp).testTag("open_app_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.cd_app_settings),
                        tint = NeonViolet,
                    )
                }
            }

            // --- SECONDARY PIANO ROLL TOOL & SNAP BAR ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RackCard)
                    .border(0.5.dp, GridLine)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isDrumTrack) {
                    DrumEditorMode.entries.forEach { mode ->
                        FilterChip(
                            selected = drumEditorMode == mode,
                            onClick = { viewModel.setDrumEditorMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("drum_mode_${mode.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TrackAmber.copy(alpha = 0.25f),
                                selectedLabelColor = TrackAmber,
                            ),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }

                EditorTool.entries.forEach { tool ->
                    FilterChip(
                        selected = activeTool == tool,
                        onClick = { viewModel.selectTool(tool) },
                        label = { Text(tool.label) },
                        modifier = Modifier.testTag("tool_chip_${tool.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                            selectedLabelColor = NeonCyan,
                        ),
                    )
                }

                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.GridOn, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                GridSnap.entries.forEach { snap ->
                    FilterChip(
                        selected = gridSnap == snap,
                        onClick = { viewModel.selectGridSnap(snap) },
                        label = { Text(snap.label) },
                        modifier = Modifier.testTag("snap_chip_${snap.name.lowercase()}"),
                    )
                }

                OutlinedButton(
                    onClick = { viewModel.quantizeActiveNotes() },
                    modifier = Modifier.testTag("quantize_button"),
                ) {
                    Text("Quantize")
                }

                OutlinedButton(onClick = { viewModel.transposeActiveNotes(-1) }) { Text("-1 St") }
                OutlinedButton(onClick = { viewModel.transposeActiveNotes(1) }) { Text("+1 St") }

                if (selectedNoteIds.isNotEmpty()) {
                    Button(
                        onClick = { viewModel.deleteSelectedNotes() },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCrimson),
                        modifier = Modifier.testTag("delete_selected_notes_button"),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Hapus (${selectedNoteIds.size})")
                    }
                }

                FilterChip(
                    selected = autoRollEnabled,
                    onClick = { viewModel.toggleAutoRoll() },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.FastForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("Auto-Roll") },
                    modifier = Modifier.testTag("auto_roll_toggle_chip"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                        selectedLabelColor = NeonCyan,
                        selectedLeadingIconColor = NeonCyan,
                    ),
                )

                IconButton(onClick = { zoomX = (zoomX - 0.25f).coerceAtLeast(0.5f) }) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Perkecil grid", tint = TextSecondary)
                }
                IconButton(onClick = { zoomX = (zoomX + 0.25f).coerceAtMost(2.5f) }) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Perbesar grid", tint = TextSecondary)
                }
            }

            // --- ADAPTIVE BODY: TRACK STRIP + PIANO ROLL ---
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isWide = maxWidth >= 780.dp
                if (isWide) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        // Left Side Track Strip Panel
                        Column(
                            modifier = Modifier
                                .width(240.dp)
                                .fillMaxHeight()
                                .background(SlatePanel)
                                .border(0.5.dp, GridLine)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Tracks (${tracks.size})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                IconButton(
                                    onClick = { showAddTrackDialog = true },
                                    modifier = Modifier.testTag("add_track_button"),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Tambah track", tint = NeonCyan)
                                }
                            }
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(tracks, key = { it.id }) { track ->
                                    TrackStripCard(
                                        track = track,
                                        selected = track.id == activeTrack?.id,
                                        onSelect = { viewModel.selectTrack(track.id) },
                                        onToggleMute = { viewModel.toggleMute(track.id) },
                                        onToggleSolo = { viewModel.toggleSolo(track.id) },
                                        onVolumeChange = { viewModel.updateTrackVolume(track.id, it) },
                                        onDelete = { viewModel.deleteTrack(track.id) },
                                    )
                                }
                            }
                        }

                        // Right Workspace: Live Drum Kit OR Piano Roll + Pitch Bend Wheel
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            if (isDrumTrack && drumEditorMode == DrumEditorMode.LIVE_KIT) {
                                LiveDrumKitStage(
                                    project = project,
                                    activeTrack = activeTrack,
                                    drumNoteCount = activeTrackNotes.size,
                                    gridSnap = gridSnap,
                                    isPlaying = isPlaying,
                                    isRecording = isRecording,
                                    playheadTick = playheadTick,
                                    onToggleRecord = { viewModel.toggleRecording() },
                                    onDrumHit = { pitch, vel -> viewModel.triggerLiveDrumHit(pitch, vel) },
                                )
                            } else {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    PianoRoll(
                                        project = project,
                                        activeTrack = activeTrack,
                                        notes = activeTrackNotes,
                                        selectedNoteIds = selectedNoteIds,
                                        activeTool = activeTool,
                                        gridSnap = gridSnap,
                                        playheadTick = playheadTick,
                                        zoomX = zoomX,
                                        onAddNote = { pitch, start, dur -> viewModel.addNote(pitch, start, dur) },
                                        onDeleteNote = { viewModel.deleteNote(it) },
                                        onToggleSelectNote = { viewModel.toggleSelectNote(it) },
                                        onMoveOrResizeNote = { id, p, s, d -> viewModel.moveOrResizeNote(id, p, s, d) },
                                        onUpdateVelocity = { id, vel -> viewModel.updateNoteVelocity(id, vel) },
                                        onSeekPlayhead = { viewModel.seekTo(it) },
                                        onAuditionKey = { pitch, down -> viewModel.auditionPitch(pitch, down) },
                                        onTapAuditionPitch = { pitch -> viewModel.auditionTap(pitch) },
                                        pitchBendEvents = activeTrackPitchBends,
                                        bottomLaneMode = bottomLaneMode,
                                        onBottomLaneModeChange = { viewModel.setBottomLaneMode(it) },
                                        onUpsertPitchBend = { tick, value -> viewModel.upsertPitchBendPoint(tick, value) },
                                        onDeletePitchBend = { viewModel.deletePitchBendPoint(it) },
                                        onClearPitchBend = { viewModel.clearTrackPitchBend() },
                                        isPlaying = isPlaying,
                                        autoRollEnabled = autoRollEnabled,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                    )
                                    if (!isDrumTrack) {
                                        LivePitchBendWheel(
                                            rangeSemitones = activeTrack?.synthParams?.pitchBendRangeSemitones ?: 2,
                                            currentBendValue = livePitchBendValue,
                                            enabled = true,
                                            onPitchBendChange = { value, commit -> viewModel.onLivePitchBend(value, commit) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Compact Horizontal Track Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SlatePanel)
                                .border(0.5.dp, GridLine)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            tracks.forEach { track ->
                                CompactTrackPill(
                                    track = track,
                                    selected = track.id == activeTrack?.id,
                                    onSelect = { viewModel.selectTrack(track.id) },
                                    onToggleMute = { viewModel.toggleMute(track.id) },
                                    onToggleSolo = { viewModel.toggleSolo(track.id) },
                                )
                            }
                            OutlinedButton(
                                onClick = { showAddTrackDialog = true },
                                modifier = Modifier.testTag("add_track_button"),
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Track")
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            if (isDrumTrack && drumEditorMode == DrumEditorMode.LIVE_KIT) {
                                LiveDrumKitStage(
                                    project = project,
                                    activeTrack = activeTrack,
                                    drumNoteCount = activeTrackNotes.size,
                                    gridSnap = gridSnap,
                                    isPlaying = isPlaying,
                                    isRecording = isRecording,
                                    playheadTick = playheadTick,
                                    onToggleRecord = { viewModel.toggleRecording() },
                                    onDrumHit = { pitch, vel -> viewModel.triggerLiveDrumHit(pitch, vel) },
                                )
                            } else {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    PianoRoll(
                                        project = project,
                                        activeTrack = activeTrack,
                                        notes = activeTrackNotes,
                                        selectedNoteIds = selectedNoteIds,
                                        activeTool = activeTool,
                                        gridSnap = gridSnap,
                                        playheadTick = playheadTick,
                                        zoomX = zoomX,
                                        onAddNote = { pitch, start, dur -> viewModel.addNote(pitch, start, dur) },
                                        onDeleteNote = { viewModel.deleteNote(it) },
                                        onToggleSelectNote = { viewModel.toggleSelectNote(it) },
                                        onMoveOrResizeNote = { id, p, s, d -> viewModel.moveOrResizeNote(id, p, s, d) },
                                        onUpdateVelocity = { id, vel -> viewModel.updateNoteVelocity(id, vel) },
                                        onSeekPlayhead = { viewModel.seekTo(it) },
                                        onAuditionKey = { pitch, down -> viewModel.auditionPitch(pitch, down) },
                                        onTapAuditionPitch = { pitch -> viewModel.auditionTap(pitch) },
                                        pitchBendEvents = activeTrackPitchBends,
                                        bottomLaneMode = bottomLaneMode,
                                        onBottomLaneModeChange = { viewModel.setBottomLaneMode(it) },
                                        onUpsertPitchBend = { tick, value -> viewModel.upsertPitchBendPoint(tick, value) },
                                        onDeletePitchBend = { viewModel.deletePitchBendPoint(it) },
                                        onClearPitchBend = { viewModel.clearTrackPitchBend() },
                                        isPlaying = isPlaying,
                                        autoRollEnabled = autoRollEnabled,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                    )
                                    if (!isDrumTrack) {
                                        LivePitchBendWheel(
                                            rangeSemitones = activeTrack?.synthParams?.pitchBendRangeSemitones ?: 2,
                                            currentBendValue = livePitchBendValue,
                                            enabled = true,
                                            onPitchBendChange = { value, commit -> viewModel.onLivePitchBend(value, commit) },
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

    // Modal Sheets for Rack / MIDI Hardware / AI Studio
    if (activeSheet != StudioSheetType.NONE) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeSheet = StudioSheetType.NONE },
            sheetState = sheetState,
            containerColor = ObsidianBg,
            contentColor = TextPrimary,
        ) {
            Box(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                when (activeSheet) {
                    StudioSheetType.INSTRUMENT_RACK -> activeTrack?.let { tr ->
                        InstrumentRackContent(
                            track = tr,
                            sf2Presets = sf2Presets,
                            onUpdateParams = { viewModel.updateTrackSynthParams(tr.id, it) },
                            onPickSoundFont = { loadSf2Launcher.launch(arrayOf("*/*")) },
                            onOpenSoundFontManager = { activeSheet = StudioSheetType.APP_SETTINGS },
                            onSelectSf2Preset = { viewModel.selectSf2Preset(tr.id, it) },
                            onAuditionNote = { pitch, _ -> viewModel.auditionTap(pitch) },
                        )
                    }
                    StudioSheetType.MIDI_HARDWARE -> {
                        MidiHardwareContent(
                            isMidiSupported = isMidiSupported,
                            devices = midiDevices,
                            connectedInputDeviceId = connectedInputDeviceId,
                            activeTrack = activeTrack,
                            logs = midiLogs,
                            onRefresh = { viewModel.refreshMidiDevices() },
                            onSelectInputDevice = { viewModel.connectMidiInput(it) },
                            onSelectOutputDeviceForTrack = { devId, devName ->
                                activeTrack?.let { viewModel.setTrackExternalDevice(it.id, devId, devName) }
                            },
                            onClearLogs = { viewModel.clearMidiLogs() },
                        )
                    }
                    StudioSheetType.AI_STUDIO -> {
                        AiStudioContent(
                            aiSettings = aiSettings,
                            aiState = aiState,
                            activeTrackName = activeTrack?.name ?: "-",
                            selectedNotesCount = selectedNoteIds.size,
                            onSelectPersona = { viewModel.selectAiPersona(it) },
                            onSelectProviderAndModel = { p, m -> viewModel.selectAiProviderAndModel(p, m) },
                            onSaveCredentials = { o, c, u, ck, cm -> viewModel.saveAiCredentials(o, c, u, ck, cm) },
                            onRunCompose = { act, key, genre, bars, prompt ->
                                viewModel.runAiCompose(act, key, genre, bars, prompt)
                            },
                            onPickLocalAudioForTranscription = { stem, extra ->
                                pendingAudioStem = stem
                                pendingAudioNotes = extra
                                pickAudioTranscribeLauncher.launch(arrayOf("audio/*", "video/mp4"))
                            },
                            onRunYouTubeTranscription = { url, stem, extra ->
                                viewModel.runYouTubeReferenceTranscription(url, stem, extra)
                            },
                            onApplyResult = { res, replace, single, adoptBpm ->
                                viewModel.applyAiResult(res, replace, single, adoptBpm)
                                activeSheet = StudioSheetType.NONE
                            },
                            onDismissErrorOrPreview = { viewModel.resetAiState() },
                        )
                    }
                    StudioSheetType.APP_SETTINGS -> {
                        AppSettingsSheetContent(
                            soundFonts = soundFonts,
                            presetsByLibraryId = presetsByLibraryId,
                            isImportingSf2 = isImportingSf2,
                            tracks = tracks,
                            initialSelectedTrackId = activeTrack?.id,
                            midiDeviceCount = midiDevices.size,
                            onImportSoundFont = { importSf2ToLibraryLauncher.launch(arrayOf("*/*")) },
                            onLoadPresets = { viewModel.loadSoundFontPresets(it) },
                            onRenameSoundFont = { id, newName -> viewModel.renameSoundFont(id, newName) },
                            onDeleteSoundFont = { viewModel.deleteSoundFont(it) },
                            onAuditionPreset = { entry, preset, pitches ->
                                viewModel.auditionSoundFontPreset(entry, preset, pitches)
                            },
                            onAssignToTrack = { trackId, entry, preset ->
                                viewModel.assignSoundFontPresetToTrack(trackId, entry, preset)
                            },
                            onRevertTrackToBuiltIn = { trackId ->
                                viewModel.revertTrackToBuiltInSynth(trackId)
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
                            onClose = { activeSheet = StudioSheetType.NONE },
                        )
                    }
                    StudioSheetType.NONE -> Unit
                }
            }
        }
    }

    if (showAddTrackDialog) {
        AddTrackDialog(
            onDismiss = { showAddTrackDialog = false },
            onAdd = { name, role, engine ->
                viewModel.addTrack(name, role, engine)
                showAddTrackDialog = false
            },
        )
    }

    if (showProjectSettingsDialog) {
        ProjectSettingsDialog(
            currentTitle = project.title,
            currentBpm = project.bpm,
            currentBars = project.totalBars,
            onDismiss = { showProjectSettingsDialog = false },
            onSave = { t, b, bars ->
                viewModel.updateTitle(t)
                viewModel.updateBpm(b)
                viewModel.updateTotalBars(bars)
                showProjectSettingsDialog = false
            },
        )
    }
}

@Composable
private fun CompactTrackPill(
    track: MidiTrack,
    selected: Boolean,
    onSelect: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
) {
    val color = Color(track.colorHex)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) color.copy(alpha = 0.2f) else RackCard)
            .border(1.dp, if (selected) color else GridLine, RoundedCornerShape(10.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("track_pill_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Column {
            Text(track.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1)
            Text(
                text = "Ch ${displayChannelNumber(track.midiChannel)} • ${track.synthParams.engineType.displayName}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
            )
        }
        MiniMsButton("M", track.isMuted, NeonCrimson, onToggleMute)
        MiniMsButton("S", track.isSolo, TrackAmber, onToggleSolo)
    }
}

@Composable
private fun TrackStripCard(
    track: MidiTrack,
    selected: Boolean,
    onSelect: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDelete: () -> Unit,
) {
    val color = Color(track.colorHex)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) color.copy(alpha = 0.16f) else RackCard)
            .border(1.dp, if (selected) color else GridLine, RoundedCornerShape(10.dp))
            .clickable(onClick = onSelect)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
                Text(track.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MiniMsButton("M", track.isMuted, NeonCrimson, onToggleMute)
                MiniMsButton("S", track.isSolo, TrackAmber, onToggleSolo)
            }
        }
        Text(
            text = "Ch ${displayChannelNumber(track.midiChannel)} • ${track.synthParams.sf2PresetName ?: track.synthParams.engineType.displayName}",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = track.volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..1.1f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color),
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Hapus track", tint = TextMuted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun MiniMsButton(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) activeColor else ElevatedCard)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) ObsidianBg else TextSecondary,
        )
    }
}

@Composable
private fun AddTrackDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, role: StemRole, engine: SynthEngineType) -> Unit,
) {
    var name by remember { mutableStateOf("Synth Track") }
    var selectedRole by remember { mutableStateOf(StemRole.MELODY) }
    var selectedEngine by remember { mutableStateOf(SynthEngineType.WARM_ANALOG) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Track Baru") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Track") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Peran Stem:", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StemRole.entries.forEach { role ->
                        FilterChip(
                            selected = selectedRole == role,
                            onClick = {
                                selectedRole = role
                                if (role == StemRole.DRUMS) selectedEngine = SynthEngineType.DRUM_KIT_808
                                if (role == StemRole.BASS) selectedEngine = SynthEngineType.SUB_BASS
                                name = role.displayName
                            },
                            label = { Text(role.displayName) },
                        )
                    }
                }
                Text("Mesin Instrumen:", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SynthEngineType.entries.filter { it != SynthEngineType.SOUNDFONT_SF2 }.forEach { eng ->
                        FilterChip(
                            selected = selectedEngine == eng,
                            onClick = { selectedEngine = eng },
                            label = { Text(eng.displayName) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onAdd(name, selectedRole, selectedEngine) }) {
                Text("Tambah")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@Composable
private fun ProjectSettingsDialog(
    currentTitle: String,
    currentBpm: Int,
    currentBars: Int,
    onDismiss: () -> Unit,
    onSave: (String, Int, Int) -> Unit,
) {
    var title by remember { mutableStateOf(currentTitle) }
    var bpmText by remember { mutableStateOf(currentBpm.toString()) }
    var barsText by remember { mutableStateOf(currentBars.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pengaturan Proyek") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul Komposisi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = bpmText,
                    onValueChange = { bpmText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Tempo BPM (40-240)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = barsText,
                    onValueChange = { barsText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Jumlah Bar (2-2048)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bpm = bpmText.toIntOrNull() ?: currentBpm
                    val bars = barsText.toIntOrNull() ?: currentBars
                    onSave(title, bpm, bars)
                },
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
