package com.example.viewmodel

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.AiMusicAgentRepository
import com.example.audio.PolyphonicSynthEngine
import com.example.audio.SequencerEngine
import com.example.audio.Sf2Preset
import com.example.data.local.MidiProjectRepository
import com.example.data.local.SoundFontLibraryRepository
import com.example.data.prefs.AiPreferencesStore
import com.example.midi.MidiHardwareManager
import com.example.midi.SmfCodec
import com.example.model.AiAgentPersona
import com.example.model.AiComposeAction
import com.example.model.AiGenerationResult
import com.example.model.AiOperationState
import com.example.model.AiProviderSettings
import com.example.model.AiProviderType
import com.example.model.BottomLaneMode
import com.example.model.DEFAULT_PPQN
import com.example.model.DRUM_MIDI_CHANNEL
import com.example.model.DrumEditorMode
import com.example.model.EditorTool
import com.example.model.ExternalMidiDeviceUi
import com.example.model.GridSnap
import com.example.model.MidiLogEntry
import com.example.model.MidiNote
import com.example.model.MidiProject
import com.example.model.MidiTrack
import com.example.model.PitchBendEvent
import com.example.model.SoundFontLibraryEntry
import com.example.model.StemRole
import com.example.model.SynthEngineType
import com.example.model.SynthParams
import com.example.model.TargetStemOption
import com.example.ui.theme.TrackNeonPalette
import com.example.update.AppUpdateManager
import com.example.update.AppUpdateSettings
import com.example.update.AppUpdateUiState
import com.example.update.GitHubReleaseInfo
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToLong

private data class TimelineSnapshot(
    val project: MidiProject,
    val tracks: List<MidiTrack>,
    val notes: List<MidiNote>,
    val pitchBendEvents: List<PitchBendEvent> = emptyList(),
)

class StudioViewModel(
    private val projectId: String,
    private val projectRepository: MidiProjectRepository,
    private val soundFontRepository: SoundFontLibraryRepository,
    private val aiPreferencesStore: AiPreferencesStore,
    private val synthEngine: PolyphonicSynthEngine,
    private val midiHardwareManager: MidiHardwareManager,
    private val aiRepository: AiMusicAgentRepository,
    private val appUpdateManager: AppUpdateManager,
) : ViewModel() {

    private val sequencer = SequencerEngine(synthEngine, midiHardwareManager, viewModelScope)

    private val _project = MutableStateFlow(MidiProject(id = projectId))
    val project: StateFlow<MidiProject> = _project.asStateFlow()

    private val _tracks = MutableStateFlow<List<MidiTrack>>(emptyList())
    val tracks: StateFlow<List<MidiTrack>> = _tracks.asStateFlow()

    private val _notes = MutableStateFlow<List<MidiNote>>(emptyList())
    val notes: StateFlow<List<MidiNote>> = _notes.asStateFlow()

    private val _pitchBendEvents = MutableStateFlow<List<PitchBendEvent>>(emptyList())
    val pitchBendEvents: StateFlow<List<PitchBendEvent>> = _pitchBendEvents.asStateFlow()

    private val _livePitchBendValue = MutableStateFlow(0)
    val livePitchBendValue: StateFlow<Int> = _livePitchBendValue.asStateFlow()

    private val _bottomLaneMode = MutableStateFlow(BottomLaneMode.VELOCITY)
    val bottomLaneMode: StateFlow<BottomLaneMode> = _bottomLaneMode.asStateFlow()

    private val _drumEditorMode = MutableStateFlow(DrumEditorMode.GRID)
    val drumEditorMode: StateFlow<DrumEditorMode> = _drumEditorMode.asStateFlow()

    private val _selectedTrackId = MutableStateFlow<String?>(null)
    val selectedTrackId: StateFlow<String?> = _selectedTrackId.asStateFlow()

    private val _selectedNoteIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedNoteIds: StateFlow<Set<String>> = _selectedNoteIds.asStateFlow()

    private val _activeTool = MutableStateFlow(EditorTool.DRAW)
    val activeTool: StateFlow<EditorTool> = _activeTool.asStateFlow()

    private val _gridSnap = MutableStateFlow(GridSnap.SIXTEENTH)
    val gridSnap: StateFlow<GridSnap> = _gridSnap.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _autoRollEnabled = MutableStateFlow(true)
    val autoRollEnabled: StateFlow<Boolean> = _autoRollEnabled.asStateFlow()

    val isPlaying: StateFlow<Boolean> = sequencer.isPlaying
    val playheadTick: StateFlow<Long> = sequencer.playheadTick

    val isMidiSupported: StateFlow<Boolean> = midiHardwareManager.isMidiSupported
    val midiDevices: StateFlow<List<ExternalMidiDeviceUi>> = midiHardwareManager.devices
    val connectedInputDeviceId: StateFlow<Int?> = midiHardwareManager.connectedInputDeviceId
    val midiLogs: StateFlow<List<MidiLogEntry>> = midiHardwareManager.logs

    val aiSettings: StateFlow<AiProviderSettings> = aiPreferencesStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AiProviderSettings())

    private val _aiState = MutableStateFlow<AiOperationState>(AiOperationState.Idle)
    val aiState: StateFlow<AiOperationState> = _aiState.asStateFlow()

    val soundFonts: StateFlow<List<SoundFontLibraryEntry>> = soundFontRepository.observeLibrary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _presetsByLibraryId = MutableStateFlow<Map<String, List<Sf2Preset>>>(emptyMap())
    val presetsByLibraryId: StateFlow<Map<String, List<Sf2Preset>>> = _presetsByLibraryId.asStateFlow()

    private val _isImportingSf2 = MutableStateFlow(false)
    val isImportingSf2: StateFlow<Boolean> = _isImportingSf2.asStateFlow()

    private val _sf2PresetsByTrack = MutableStateFlow<Map<String, List<Sf2Preset>>>(emptyMap())
    val activeTrackSf2Presets: StateFlow<List<Sf2Preset>> = combine(_selectedTrackId, _sf2PresetsByTrack) { tid, map ->
        tid?.let { map[it] }.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val updateUiState: StateFlow<AppUpdateUiState> = appUpdateManager.uiState
    val updateSettings: StateFlow<AppUpdateSettings> = appUpdateManager.settings

    private val undoStack = ArrayDeque<TimelineSnapshot>()
    private val redoStack = ArrayDeque<TimelineSnapshot>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()
    private val auditionReleaseJobs = mutableMapOf<Int, Job>()

    private val activeRecordedNotes = mutableMapOf<Int, Pair<Long, Int>>() // pitch -> (startTick, velocity)
    private var saveJob: Job? = null

    init {
        synthEngine.start()
        loadProject()
        observeIncomingMidi()
    }

    private fun loadProject() {
        viewModelScope.launch {
            val bundle = projectRepository.loadFullProject(projectId)
            if (bundle != null) {
                _project.value = bundle.project
                _tracks.value = bundle.tracks
                _notes.value = bundle.notes
                _pitchBendEvents.value = bundle.pitchBendEvents
                _selectedTrackId.value = bundle.tracks.firstOrNull()?.id
                sequencer.updateTimeline(bundle.project, bundle.tracks, bundle.notes, bundle.pitchBendEvents)
                restoreTrackSoundFonts(bundle.tracks)
            }
        }
    }

    private suspend fun restoreTrackSoundFonts(tracks: List<MidiTrack>) {
        val trackPresets = mutableMapOf<String, List<Sf2Preset>>()
        val libPresets = mutableMapOf<String, List<Sf2Preset>>()
        tracks.forEach { track ->
            val params = track.synthParams
            if (params.engineType == SynthEngineType.SOUNDFONT_SF2 || !params.sf2LibraryId.isNullOrBlank()) {
                val restored = soundFontRepository.findAndLoadForTrack(params.sf2LibraryId, params.sf2FileName)
                if (restored != null) {
                    val (entry, loaded) = restored
                    synthEngine.setTrackSoundFont(track.id, loaded)
                    trackPresets[track.id] = loaded.presets
                    libPresets[entry.id] = loaded.presets
                }
            }
        }
        if (trackPresets.isNotEmpty()) {
            _sf2PresetsByTrack.value = _sf2PresetsByTrack.value + trackPresets
        }
        if (libPresets.isNotEmpty()) {
            _presetsByLibraryId.value = _presetsByLibraryId.value + libPresets
        }
    }

    private fun observeIncomingMidi() {
        viewModelScope.launch {
            midiHardwareManager.incomingEvents.collect { ev ->
                val activeTrack = _tracks.value.firstOrNull { it.id == _selectedTrackId.value } ?: return@collect
                if (ev.pitchBendValue != null) {
                    onLivePitchBend(ev.pitchBendValue, commitToLane = true)
                    return@collect
                }
                if (ev.isNoteOn) {
                    synthEngine.noteOn(
                        trackId = activeTrack.id,
                        channel = activeTrack.midiChannel,
                        pitch = ev.pitch,
                        velocity = ev.velocity,
                        params = activeTrack.synthParams,
                        volume = activeTrack.volume,
                        pan = activeTrack.pan,
                    )
                    if (_isRecording.value && sequencer.isPlaying.value) {
                        activeRecordedNotes[ev.pitch] = sequencer.playheadTick.value to ev.velocity
                    }
                } else {
                    synthEngine.noteOff(activeTrack.id, ev.pitch)
                    if (_isRecording.value && sequencer.isPlaying.value) {
                        activeRecordedNotes.remove(ev.pitch)?.let { (startTick, vel) ->
                            val endTick = sequencer.playheadTick.value
                            val dur = (endTick - startTick).coerceAtLeast(_gridSnap.value.ticks / 2)
                            val snap = _gridSnap.value.ticks
                            val snappedStart = ((startTick + snap / 2) / snap) * snap
                            addNote(ev.pitch, snappedStart, dur, vel)
                        }
                    }
                }
            }
        }
    }

    // --- Transport Controls ---
    fun togglePlayPause() = sequencer.togglePlayPause()
    fun stop() = sequencer.stop()
    fun seekTo(tick: Long) = sequencer.seekTo(tick)

    fun toggleRecording() {
        _isRecording.value = !_isRecording.value
        if (_isRecording.value && !sequencer.isPlaying.value) {
            sequencer.play()
        }
    }

    fun toggleAutoRoll() {
        _autoRollEnabled.value = !_autoRollEnabled.value
    }

    fun toggleLoop() {
        commitTimelineChange(pushUndo = true) {
            _project.value = _project.value.copy(loopEnabled = !_project.value.loopEnabled)
        }
    }

    fun updateBpm(newBpm: Int) {
        val clamped = newBpm.coerceIn(40, 240)
        _project.value = _project.value.copy(bpm = clamped)
        syncAndPersist()
    }

    fun updateTitle(newTitle: String) {
        val clean = newTitle.trim().ifBlank { return }
        _project.value = _project.value.copy(title = clean)
        syncAndPersist()
    }

    fun updateTotalBars(bars: Int) {
        val clamped = bars.coerceIn(2, 2048)
        val p = _project.value
        val ticksPerBar = p.ppqn.toLong() * p.timeSigNumerator * 4L / p.timeSigDenominator
        _project.value = p.copy(
            totalBars = clamped,
            loopEndTick = p.loopEndTick.coerceAtMost(clamped * ticksPerBar),
        )
        syncAndPersist()
    }

    // --- Editor Tools & Note Mutations ---
    fun selectTool(tool: EditorTool) {
        _activeTool.value = tool
        if (tool != EditorTool.SELECT) {
            _selectedNoteIds.value = emptySet()
        }
    }

    fun selectGridSnap(snap: GridSnap) {
        _gridSnap.value = snap
    }

    fun auditionPitch(pitch: Int, isDown: Boolean) {
        val track = _tracks.value.firstOrNull { it.id == _selectedTrackId.value } ?: return
        auditionReleaseJobs.remove(pitch)?.cancel()
        if (isDown) {
            synthEngine.noteOn(track.id, track.midiChannel, pitch, 105, track.synthParams, track.volume, track.pan)
            midiHardwareManager.sendNoteOn(track.externalOutputDeviceId, track.midiChannel, pitch, 105)
            // Safety fallback release in case a pointer stream is interrupted
            auditionReleaseJobs[pitch] = viewModelScope.launch {
                delay(4000L)
                synthEngine.noteOff(track.id, pitch)
                midiHardwareManager.sendNoteOff(track.externalOutputDeviceId, track.midiChannel, pitch)
                auditionReleaseJobs.remove(pitch)
            }
        } else {
            synthEngine.noteOff(track.id, pitch)
            midiHardwareManager.sendNoteOff(track.externalOutputDeviceId, track.midiChannel, pitch)
        }
    }

    fun setDrumEditorMode(mode: DrumEditorMode) {
        _drumEditorMode.value = mode
    }

    fun setBottomLaneMode(mode: BottomLaneMode) {
        _bottomLaneMode.value = mode
    }

    fun triggerLiveDrumHit(pitch: Int, velocity: Int = 112) {
        val track = _tracks.value.firstOrNull { it.id == _selectedTrackId.value } ?: return
        if (pitch == 42) {
            synthEngine.chokeTrackPitch(track.id, 46)
        }
        synthEngine.noteOn(
            trackId = track.id,
            channel = track.midiChannel,
            pitch = pitch,
            velocity = velocity.coerceIn(1, 127),
            params = track.synthParams,
            volume = track.volume,
            pan = track.pan,
        )
        midiHardwareManager.sendNoteOn(track.externalOutputDeviceId, track.midiChannel, pitch, velocity)

        if (_isRecording.value && sequencer.isPlaying.value) {
            val snap = _gridSnap.value.ticks.coerceAtLeast(1L)
            val tick = sequencer.playheadTick.value
            val snappedStart = ((tick + snap / 2) / snap) * snap
            val alreadyExists = _notes.value.any {
                it.trackId == track.id && it.pitch == pitch && it.startTick == snappedStart
            }
            if (!alreadyExists) {
                val drumNote = MidiNote(
                    trackId = track.id,
                    pitch = pitch.coerceIn(0, 127),
                    startTick = snappedStart.coerceAtLeast(0L),
                    durationTicks = snap.coerceAtLeast(DEFAULT_PPQN / 8L),
                    velocity = velocity.coerceIn(1, 127),
                )
                commitTimelineChange(pushUndo = true) {
                    _notes.value = _notes.value + drumNote
                }
            }
        }
    }

    fun onLivePitchBend(value: Int, commitToLane: Boolean) {
        val track = _tracks.value.firstOrNull { it.id == _selectedTrackId.value } ?: return
        if (track.midiChannel == DRUM_MIDI_CHANNEL) return
        val clamped = value.coerceIn(-8192, 8191)
        _livePitchBendValue.value = clamped
        synthEngine.setTrackPitchBend(track.id, clamped, track.synthParams.pitchBendRangeSemitones)
        midiHardwareManager.sendPitchBend(track.externalOutputDeviceId, track.midiChannel, clamped)

        if (commitToLane && _isRecording.value && sequencer.isPlaying.value) {
            val step = (_gridSnap.value.ticks / 2L).coerceAtLeast(DEFAULT_PPQN / 16L)
            val rawTick = sequencer.playheadTick.value
            val snappedTick = ((rawTick + step / 2) / step) * step
            upsertPitchBendInternal(track.id, snappedTick, clamped, pushUndo = false)
        }
    }

    fun upsertPitchBendPoint(tick: Long, value: Int) {
        val track = _tracks.value.firstOrNull { it.id == _selectedTrackId.value } ?: return
        upsertPitchBendInternal(track.id, tick.coerceAtLeast(0L), value.coerceIn(-8192, 8191), pushUndo = true)
    }

    private fun upsertPitchBendInternal(trackId: String, tick: Long, value: Int, pushUndo: Boolean) {
        val existing = _pitchBendEvents.value.firstOrNull { it.trackId == trackId && it.tick == tick }
        commitTimelineChange(pushUndo = pushUndo) {
            _pitchBendEvents.value = if (existing != null) {
                _pitchBendEvents.value.map { if (it.id == existing.id) it.copy(value = value) else it }
            } else {
                (_pitchBendEvents.value + PitchBendEvent(trackId = trackId, tick = tick, value = value))
                    .sortedBy { it.tick }
            }
        }
    }

    fun deletePitchBendPoint(eventId: String) {
        commitTimelineChange(pushUndo = true) {
            _pitchBendEvents.value = _pitchBendEvents.value.filterNot { it.id == eventId }
        }
    }

    fun clearTrackPitchBend() {
        val track = _tracks.value.firstOrNull { it.id == _selectedTrackId.value } ?: return
        commitTimelineChange(pushUndo = true) {
            _pitchBendEvents.value = _pitchBendEvents.value.filterNot { it.trackId == track.id }
        }
        _livePitchBendValue.value = 0
        synthEngine.setTrackPitchBend(track.id, 0, track.synthParams.pitchBendRangeSemitones)
    }

    fun auditionTap(pitch: Int, durationMs: Long = 260L) {
        val track = _tracks.value.firstOrNull { it.id == _selectedTrackId.value } ?: return
        auditionReleaseJobs.remove(pitch)?.cancel()
        synthEngine.noteOn(track.id, track.midiChannel, pitch, 105, track.synthParams, track.volume, track.pan)
        midiHardwareManager.sendNoteOn(track.externalOutputDeviceId, track.midiChannel, pitch, 105)
        auditionReleaseJobs[pitch] = viewModelScope.launch {
            delay(durationMs)
            synthEngine.noteOff(track.id, pitch)
            midiHardwareManager.sendNoteOff(track.externalOutputDeviceId, track.midiChannel, pitch)
            auditionReleaseJobs.remove(pitch)
        }
    }

    fun addNote(
        pitch: Int,
        startTick: Long,
        durationTicks: Long = _gridSnap.value.ticks,
        velocity: Int = 100,
    ) {
        val track = _tracks.value.firstOrNull { it.id == _selectedTrackId.value } ?: return
        val newNote = MidiNote(
            trackId = track.id,
            pitch = pitch.coerceIn(0, 127),
            startTick = startTick.coerceAtLeast(0L),
            durationTicks = durationTicks.coerceAtLeast(DEFAULT_PPQN / 8L),
            velocity = velocity.coerceIn(1, 127),
        )
        commitTimelineChange(pushUndo = true) {
            _notes.value = _notes.value + newNote
        }
        // Brief note preview audition
        viewModelScope.launch {
            synthEngine.noteOn(track.id, track.midiChannel, newNote.pitch, newNote.velocity, track.synthParams, track.volume, track.pan)
            delay(160L)
            synthEngine.noteOff(track.id, newNote.pitch)
        }
    }

    fun deleteNote(noteId: String) {
        commitTimelineChange(pushUndo = true) {
            _notes.value = _notes.value.filterNot { it.id == noteId }
            _selectedNoteIds.value = _selectedNoteIds.value - noteId
        }
    }

    fun moveOrResizeNote(noteId: String, newPitch: Int, newStartTick: Long, newDurationTicks: Long) {
        commitTimelineChange(pushUndo = true) {
            _notes.value = _notes.value.map { n ->
                if (n.id == noteId) {
                    n.copy(
                        pitch = newPitch.coerceIn(0, 127),
                        startTick = newStartTick.coerceAtLeast(0L),
                        durationTicks = newDurationTicks.coerceAtLeast(DEFAULT_PPQN / 8L),
                    )
                } else n
            }
        }
    }

    fun toggleSelectNote(noteId: String) {
        val cur = _selectedNoteIds.value
        _selectedNoteIds.value = if (noteId in cur) cur - noteId else cur + noteId
    }

    fun selectAllTrackNotes() {
        val tid = _selectedTrackId.value ?: return
        _selectedNoteIds.value = _notes.value.filter { it.trackId == tid }.map { it.id }.toSet()
    }

    fun clearNoteSelection() {
        _selectedNoteIds.value = emptySet()
    }

    fun deleteSelectedNotes() {
        val sel = _selectedNoteIds.value
        if (sel.isEmpty()) return
        commitTimelineChange(pushUndo = true) {
            _notes.value = _notes.value.filterNot { it.id in sel }
            _selectedNoteIds.value = emptySet()
        }
    }

    fun updateNoteVelocity(noteId: String, velocity: Int) {
        val clamped = velocity.coerceIn(1, 127)
        _notes.value = _notes.value.map { if (it.id == noteId) it.copy(velocity = clamped) else it }
        syncAndPersist()
    }

    fun quantizeActiveNotes() {
        val tid = _selectedTrackId.value ?: return
        val sel = _selectedNoteIds.value
        val snap = _gridSnap.value.ticks.coerceAtLeast(1L)
        commitTimelineChange(pushUndo = true) {
            _notes.value = _notes.value.map { n ->
                val target = if (sel.isNotEmpty()) n.id in sel else n.trackId == tid
                if (target) {
                    val snappedStart = ((n.startTick + snap / 2) / snap) * snap
                    n.copy(startTick = snappedStart.coerceAtLeast(0L))
                } else n
            }
        }
        _statusBanner.value = "Nada di-quantize ke grid ${_gridSnap.value.label}."
    }

    fun transposeActiveNotes(semitones: Int) {
        val tid = _selectedTrackId.value ?: return
        val sel = _selectedNoteIds.value
        commitTimelineChange(pushUndo = true) {
            _notes.value = _notes.value.map { n ->
                val target = if (sel.isNotEmpty()) n.id in sel else n.trackId == tid
                if (target) n.copy(pitch = (n.pitch + semitones).coerceIn(0, 127)) else n
            }
        }
    }

    // --- Undo / Redo ---
    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(TimelineSnapshot(_project.value, _tracks.value, _notes.value, _pitchBendEvents.value))
        restoreSnapshot(prev)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(TimelineSnapshot(_project.value, _tracks.value, _notes.value, _pitchBendEvents.value))
        restoreSnapshot(next)
    }

    private fun restoreSnapshot(snap: TimelineSnapshot) {
        _project.value = snap.project
        _tracks.value = snap.tracks
        _notes.value = snap.notes
        _pitchBendEvents.value = snap.pitchBendEvents
        if (_tracks.value.none { it.id == _selectedTrackId.value }) {
            _selectedTrackId.value = _tracks.value.firstOrNull()?.id
        }
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        syncAndPersist()
    }

    private fun commitTimelineChange(pushUndo: Boolean, block: () -> Unit) {
        if (pushUndo) {
            if (undoStack.size >= 40) undoStack.removeFirst()
            undoStack.addLast(TimelineSnapshot(_project.value, _tracks.value, _notes.value, _pitchBendEvents.value))
            redoStack.clear()
            _canUndo.value = true
            _canRedo.value = false
        }
        block()
        syncAndPersist()
    }

    private fun syncAndPersist() {
        sequencer.updateTimeline(_project.value, _tracks.value, _notes.value, _pitchBendEvents.value)
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(350L)
            projectRepository.saveFullProject(_project.value, _tracks.value, _notes.value, _pitchBendEvents.value)
        }
    }

    // --- Track & Instrument Rack ---
    fun selectTrack(trackId: String) {
        _selectedTrackId.value = trackId
        _selectedNoteIds.value = emptySet()
    }

    fun addTrack(name: String, role: StemRole, engine: SynthEngineType) {
        val current = _tracks.value
        val color = TrackNeonPalette[current.size % TrackNeonPalette.size]
        val channel = if (role == StemRole.DRUMS) DRUM_MIDI_CHANNEL else {
            val used = current.map { it.midiChannel }.toSet()
            (0..15).firstOrNull { it != DRUM_MIDI_CHANNEL && it !in used } ?: (current.size % 8)
        }
        val track = MidiTrack(
            projectId = _project.value.id,
            name = name.trim().ifBlank { role.displayName },
            stemRole = role,
            midiChannel = channel,
            colorHex = color,
            synthParams = SynthParams(engineType = engine),
            sortOrder = current.size,
        )
        commitTimelineChange(pushUndo = true) {
            _tracks.value = current + track
            _selectedTrackId.value = track.id
        }
    }

    fun deleteTrack(trackId: String) {
        if (_tracks.value.size <= 1) {
            _statusBanner.value = "Minimal harus ada 1 track di proyek."
            return
        }
        commitTimelineChange(pushUndo = true) {
            _tracks.value = _tracks.value.filterNot { it.id == trackId }
            _notes.value = _notes.value.filterNot { it.trackId == trackId }
            _pitchBendEvents.value = _pitchBendEvents.value.filterNot { it.trackId == trackId }
            if (_selectedTrackId.value == trackId) {
                _selectedTrackId.value = _tracks.value.firstOrNull()?.id
            }
        }
    }

    fun toggleMute(trackId: String) {
        _tracks.value = _tracks.value.map { if (it.id == trackId) it.copy(isMuted = !it.isMuted) else it }
        syncAndPersist()
    }

    fun toggleSolo(trackId: String) {
        _tracks.value = _tracks.value.map { if (it.id == trackId) it.copy(isSolo = !it.isSolo) else it }
        syncAndPersist()
    }

    fun updateTrackVolume(trackId: String, volume: Float) {
        _tracks.value = _tracks.value.map { if (it.id == trackId) it.copy(volume = volume.coerceIn(0f, 1.2f)) else it }
        syncAndPersist()
    }

    fun updateTrackPan(trackId: String, pan: Float) {
        _tracks.value = _tracks.value.map { if (it.id == trackId) it.copy(pan = pan.coerceIn(-1f, 1f)) else it }
        syncAndPersist()
    }

    fun updateTrackSynthParams(trackId: String, params: SynthParams) {
        val oldTrack = _tracks.value.firstOrNull { it.id == trackId }
        _tracks.value = _tracks.value.map { if (it.id == trackId) it.copy(synthParams = params) else it }
        if (oldTrack != null && oldTrack.synthParams.pitchBendRangeSemitones != params.pitchBendRangeSemitones) {
            midiHardwareManager.sendPitchBendRange(
                deviceId = oldTrack.externalOutputDeviceId,
                channel = oldTrack.midiChannel,
                semitones = params.pitchBendRangeSemitones,
            )
        }
        syncAndPersist()
    }

    fun setTrackExternalDevice(trackId: String, deviceId: Int?, deviceName: String?) {
        _tracks.value = _tracks.value.map {
            if (it.id == trackId) {
                it.copy(externalOutputDeviceId = deviceId, externalOutputDeviceName = deviceName)
            } else it
        }
        syncAndPersist()
    }

    // --- SoundFont (.sf2) Persistent Library & Track Assignment ---
    fun loadSoundFontForActiveTrack(uri: Uri, contentResolver: ContentResolver) {
        val trackId = _selectedTrackId.value
        importSoundFontToLibrary(uri, contentResolver, assignToTrackId = trackId)
    }

    fun importSoundFontToLibrary(
        uri: Uri,
        contentResolver: ContentResolver,
        assignToTrackId: String? = null,
        onImported: (SoundFontLibraryEntry) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isImportingSf2.value = true
            try {
                val (entry, loaded) = soundFontRepository.importFromUri(uri, contentResolver)
                _presetsByLibraryId.value = _presetsByLibraryId.value + (entry.id to loaded.presets)
                val targetTrackId = assignToTrackId
                if (targetTrackId != null) {
                    val targetTrack = _tracks.value.firstOrNull { it.id == targetTrackId }
                    val defaultPreset = if (targetTrack?.midiChannel == DRUM_MIDI_CHANNEL) {
                        loaded.presets.firstOrNull { it.bank == 128 } ?: loaded.presets.firstOrNull()
                    } else {
                        loaded.presets.firstOrNull { it.bank != 128 } ?: loaded.presets.firstOrNull()
                    }
                    synthEngine.setTrackSoundFont(targetTrackId, loaded)
                    _sf2PresetsByTrack.value = _sf2PresetsByTrack.value + (targetTrackId to loaded.presets)
                    val currentParams = targetTrack?.synthParams ?: SynthParams()
                    updateTrackSynthParams(
                        targetTrackId,
                        currentParams.copy(
                            engineType = SynthEngineType.SOUNDFONT_SF2,
                            sf2LibraryId = entry.id,
                            sf2FileName = entry.originalFileName,
                            sf2PresetName = defaultPreset?.name ?: entry.bankName,
                            sf2Bank = defaultPreset?.bank ?: 0,
                            sf2Program = defaultPreset?.program ?: 0,
                        ),
                    )
                    _statusBanner.value = "SoundFont '${entry.displayName}' disimpan & diterapkan ke track."
                } else {
                    _statusBanner.value = "SoundFont '${entry.displayName}' disimpan (${entry.presetCount} preset)."
                }
                onImported(entry)
            } catch (e: Exception) {
                _statusBanner.value = e.localizedMessage ?: "Gagal memuat SoundFont (.sf2)."
            } finally {
                _isImportingSf2.value = false
            }
        }
    }

    fun loadSoundFontPresets(entry: SoundFontLibraryEntry) {
        if (_presetsByLibraryId.value.containsKey(entry.id)) return
        viewModelScope.launch {
            val loaded = soundFontRepository.loadSoundFont(entry)
            if (loaded != null) {
                _presetsByLibraryId.value = _presetsByLibraryId.value + (entry.id to loaded.presets)
            }
        }
    }

    fun assignSoundFontPresetToTrack(
        trackId: String,
        entry: SoundFontLibraryEntry,
        preset: Sf2Preset,
    ) {
        viewModelScope.launch {
            val loaded = soundFontRepository.loadSoundFont(entry)
            if (loaded == null) {
                _statusBanner.value = "File SoundFont '${entry.displayName}' tidak ditemukan."
                return@launch
            }
            _presetsByLibraryId.value = _presetsByLibraryId.value + (entry.id to loaded.presets)
            _sf2PresetsByTrack.value = _sf2PresetsByTrack.value + (trackId to loaded.presets)
            synthEngine.setTrackSoundFont(trackId, loaded)
            val track = _tracks.value.firstOrNull { it.id == trackId } ?: return@launch
            updateTrackSynthParams(
                trackId,
                track.synthParams.copy(
                    engineType = SynthEngineType.SOUNDFONT_SF2,
                    sf2LibraryId = entry.id,
                    sf2FileName = entry.originalFileName,
                    sf2PresetName = preset.name,
                    sf2Bank = preset.bank,
                    sf2Program = preset.program,
                ),
            )
            _statusBanner.value = "Track '${track.name}' memakai ${entry.displayName} • ${preset.name}."
        }
    }

    fun revertTrackToBuiltInSynth(trackId: String) {
        val track = _tracks.value.firstOrNull { it.id == trackId } ?: return
        val defaultEngine = when (track.stemRole) {
            StemRole.DRUMS -> SynthEngineType.DRUM_KIT_808
            StemRole.BASS -> SynthEngineType.SUB_BASS
            StemRole.CHORDS -> SynthEngineType.FM_BELL
            StemRole.PAD -> SynthEngineType.WARM_PAD
            else -> SynthEngineType.WARM_ANALOG
        }
        synthEngine.clearTrackSoundFont(trackId)
        _sf2PresetsByTrack.value = _sf2PresetsByTrack.value - trackId
        updateTrackSynthParams(
            trackId,
            track.synthParams.copy(
                engineType = defaultEngine,
                sf2LibraryId = null,
                sf2FileName = null,
                sf2PresetName = null,
                sf2Bank = 0,
                sf2Program = 0,
            ),
        )
        _statusBanner.value = "Track '${track.name}' dikembalikan ke ${defaultEngine.displayName}."
    }

    fun auditionSoundFontPreset(entry: SoundFontLibraryEntry, preset: Sf2Preset, pitches: List<Int>) {
        viewModelScope.launch {
            val loaded = soundFontRepository.loadSoundFont(entry) ?: return@launch
            if (!_presetsByLibraryId.value.containsKey(entry.id)) {
                _presetsByLibraryId.value = _presetsByLibraryId.value + (entry.id to loaded.presets)
            }
            synthEngine.start()
            pitches.forEach { pitch ->
                synthEngine.previewSoundFontNote(
                    soundFont = loaded,
                    bank = preset.bank,
                    program = preset.program,
                    pitch = pitch,
                )
            }
            delay(420L)
            pitches.forEach { pitch ->
                synthEngine.noteOff(PolyphonicSynthEngine.PREVIEW_SF2_TRACK_ID, pitch)
            }
        }
    }

    fun renameSoundFont(id: String, newName: String) {
        viewModelScope.launch {
            soundFontRepository.renameEntry(id, newName)
            _statusBanner.value = "Nama SoundFont diperbarui."
        }
    }

    fun deleteSoundFont(id: String) {
        viewModelScope.launch {
            val targetEntry = soundFonts.value.firstOrNull { it.id == id }
            soundFontRepository.deleteEntry(id)
            _presetsByLibraryId.value = _presetsByLibraryId.value - id
            // Safely revert any track using the deleted SoundFont
            val affectedTracks = _tracks.value.filter { tr ->
                tr.synthParams.sf2LibraryId == id ||
                    (targetEntry != null && tr.synthParams.sf2FileName == targetEntry.originalFileName && tr.synthParams.engineType == SynthEngineType.SOUNDFONT_SF2)
            }
            affectedTracks.forEach { tr ->
                revertTrackToBuiltInSynth(tr.id)
            }
            _statusBanner.value = "File SoundFont (.sf2) dihapus dari pustaka."
        }
    }

    fun selectSf2Preset(trackId: String, preset: Sf2Preset) {
        val currentParams = _tracks.value.firstOrNull { it.id == trackId }?.synthParams ?: SynthParams()
        updateTrackSynthParams(
            trackId,
            currentParams.copy(
                engineType = SynthEngineType.SOUNDFONT_SF2,
                sf2PresetName = preset.name,
                sf2Bank = preset.bank,
                sf2Program = preset.program,
            ),
        )
    }

    // --- External MIDI ---
    fun refreshMidiDevices() = midiHardwareManager.refreshDevices()
    fun connectMidiInput(deviceId: Int?) = midiHardwareManager.connectInputDevice(deviceId)
    fun clearMidiLogs() = midiHardwareManager.clearLogs()

    // --- Export .mid ---
    fun exportProjectToMidi(uri: Uri, contentResolver: ContentResolver) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        SmfCodec.writeSmfType1(
                            project = _project.value,
                            tracks = _tracks.value,
                            notes = _notes.value,
                            outputStream = out,
                            pitchBendEvents = _pitchBendEvents.value,
                        )
                    } ?: throw IllegalStateException("Tidak dapat membuka tujuan penyimpanan.")
                }
                _statusBanner.value = "Berhasil mengekspor '${_project.value.title}.mid' (Standard MIDI File)."
            } catch (e: Exception) {
                _statusBanner.value = e.localizedMessage ?: "Gagal mengekspor file .mid."
            }
        }
    }

    // --- AI Agents & Transcription ---
    fun selectAiPersona(persona: AiAgentPersona) {
        viewModelScope.launch { aiPreferencesStore.updatePersona(persona) }
    }

    fun selectAiProviderAndModel(provider: AiProviderType, modelId: String) {
        viewModelScope.launch { aiPreferencesStore.updateProviderAndModel(provider, modelId) }
    }

    fun saveAiCredentials(
        openAiKey: String,
        claudeKey: String,
        customBaseUrl: String,
        customApiKey: String,
        customModelName: String,
    ) {
        viewModelScope.launch {
            aiPreferencesStore.updateCredentials(
                openAiKey = openAiKey,
                claudeKey = claudeKey,
                customBaseUrl = customBaseUrl,
                customApiKey = customApiKey,
                customModelName = customModelName,
            )
            _statusBanner.value = "Konfigurasi penyedia AI disimpan secara lokal."
        }
    }

    fun runAiCompose(
        action: AiComposeAction,
        musicalKey: String,
        genre: String,
        bars: Int,
        prompt: String,
    ) {
        val activeTrack = _tracks.value.firstOrNull { it.id == _selectedTrackId.value } ?: return
        val trackNotes = _notes.value.filter { it.trackId == activeTrack.id }
        val settings = aiSettings.value

        viewModelScope.launch {
            _aiState.value = AiOperationState.Loading(
                "Menjalankan ${settings.selectedPersona.displayName} (${settings.activeModelLabel()})...",
            )
            try {
                val result = aiRepository.composeOrEdit(
                    settings = settings,
                    action = action,
                    project = _project.value,
                    activeTrack = activeTrack,
                    existingTrackNotes = trackNotes,
                    musicalKey = musicalKey,
                    genre = genre,
                    bars = bars,
                    userPrompt = prompt,
                )
                _aiState.value = AiOperationState.PreviewReady(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiState.value = AiOperationState.Error(e.localizedMessage ?: "Permintaan AI gagal.")
            }
        }
    }

    fun runLocalAudioTranscription(
        uri: Uri,
        contentResolver: ContentResolver,
        targetStem: TargetStemOption,
        extraNotes: String,
    ) {
        val settings = aiSettings.value
        viewModelScope.launch {
            _aiState.value = AiOperationState.Loading("Membaca file audio/video lokal...")
            try {
                val fileName = resolveFileName(uri, contentResolver)
                val mimeType = contentResolver.getType(uri) ?: guessAudioMimeType(fileName)
                val bytes = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Gagal membaca file audio yang dipilih.")
                }
                _aiState.value = AiOperationState.Loading(
                    "Menganalisis audio & mengekstrak ${targetStem.label} via ${settings.activeModelLabel()}...",
                )
                val result = aiRepository.transcribeLocalMedia(
                    settings = settings,
                    mediaBytes = bytes,
                    mimeType = mimeType,
                    fileName = fileName,
                    targetStem = targetStem,
                    project = _project.value,
                    extraNotes = extraNotes,
                )
                _aiState.value = AiOperationState.PreviewReady(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiState.value = AiOperationState.Error(e.localizedMessage ?: "Transkripsi audio gagal.")
            }
        }
    }

    fun runYouTubeReferenceTranscription(
        youtubeUrl: String,
        targetStem: TargetStemOption,
        extraNotes: String,
    ) {
        val settings = aiSettings.value
        viewModelScope.launch {
            _aiState.value = AiOperationState.Loading("Mengambil metadata referensi YouTube...")
            try {
                val result = aiRepository.transcribeFromYouTubeReference(
                    settings = settings,
                    youtubeUrl = youtubeUrl,
                    targetStem = targetStem,
                    project = _project.value,
                    extraNotes = extraNotes,
                )
                _aiState.value = AiOperationState.PreviewReady(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiState.value = AiOperationState.Error(e.localizedMessage ?: "Gagal memproses referensi YouTube.")
            }
        }
    }

    fun applyAiResult(
        result: AiGenerationResult,
        replaceActiveTrackNotes: Boolean,
        insertIntoActiveTrackOnly: Boolean,
        adoptDetectedBpm: Boolean,
    ) {
        val ppqn = _project.value.ppqn.toDouble()
        val activeTrack = _tracks.value.firstOrNull { it.id == _selectedTrackId.value } ?: return

        commitTimelineChange(pushUndo = true) {
            if (adoptDetectedBpm && result.detectedBpm != null) {
                _project.value = _project.value.copy(bpm = result.detectedBpm.coerceIn(40, 240))
            }

            if (insertIntoActiveTrackOnly || result.stems.size == 1) {
                val stem = result.stems.first()
                val newNotes = stem.notes.map { n ->
                    MidiNote(
                        trackId = activeTrack.id,
                        pitch = n.pitch,
                        startTick = (n.startBeat * ppqn).roundToLong().coerceAtLeast(0L),
                        durationTicks = (n.durationBeats * ppqn).roundToLong().coerceAtLeast((ppqn / 8).toLong()),
                        velocity = n.velocity,
                    )
                }
                val baseNotes = if (replaceActiveTrackNotes) {
                    _notes.value.filterNot { it.trackId == activeTrack.id }
                } else {
                    _notes.value
                }
                _notes.value = baseNotes + newNotes
            } else {
                // Multi-track stem creation!
                val currentTracks = _tracks.value.toMutableList()
                val addedNotes = mutableListOf<MidiNote>()
                result.stems.forEachIndexed { idx, stem ->
                    val color = TrackNeonPalette[(currentTracks.size) % TrackNeonPalette.size]
                    val newTrackId = UUID.randomUUID().toString()
                    val ch = if (stem.stemRole == StemRole.DRUMS) DRUM_MIDI_CHANNEL else {
                        val used = currentTracks.map { it.midiChannel }.toSet()
                        (0..15).firstOrNull { it != DRUM_MIDI_CHANNEL && it !in used } ?: (idx % 8)
                    }
                    currentTracks += MidiTrack(
                        id = newTrackId,
                        projectId = _project.value.id,
                        name = stem.trackName,
                        stemRole = stem.stemRole,
                        midiChannel = ch,
                        colorHex = color,
                        synthParams = SynthParams(engineType = stem.suggestedEngine),
                        sortOrder = currentTracks.size,
                    )
                    stem.notes.forEach { n ->
                        addedNotes += MidiNote(
                            trackId = newTrackId,
                            pitch = n.pitch,
                            startTick = (n.startBeat * ppqn).roundToLong().coerceAtLeast(0L),
                            durationTicks = (n.durationBeats * ppqn).roundToLong().coerceAtLeast((ppqn / 8).toLong()),
                            velocity = n.velocity,
                        )
                    }
                }
                _tracks.value = currentTracks
                _notes.value = _notes.value + addedNotes
                _selectedTrackId.value = currentTracks.lastOrNull()?.id
            }
        }
        _aiState.value = AiOperationState.Idle
        _statusBanner.value = "Hasil AI (${result.stems.sumOf { it.notes.size }} nada) diterapkan ke komposisi."
    }

    fun resetAiState() {
        _aiState.value = AiOperationState.Idle
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    // --- App Updates (GitHub Releases) ---
    fun checkForUpdates() = appUpdateManager.checkForUpdatesManual()

    fun downloadAndInstallUpdate(release: GitHubReleaseInfo, context: Context) =
        appUpdateManager.downloadAndInstall(release, context)

    fun installDownloadedApk(release: GitHubReleaseInfo, apkPath: String, context: Context) =
        appUpdateManager.launchApkInstaller(release, File(apkPath), context)

    fun cancelUpdateDownload() = appUpdateManager.cancelDownload()

    fun openInstallPermissionSettings(context: Context) =
        appUpdateManager.openInstallPermissionSettings(context)

    fun retryInstallIfPermitted(context: Context) =
        appUpdateManager.retryInstallIfPermitted(context)

    fun skipUpdateVersion(tagName: String) = appUpdateManager.skipVersion(tagName)

    fun saveUpdateRepo(repoInput: String) {
        appUpdateManager.saveGithubRepo(repoInput) {
            _statusBanner.value = "Format repositori tidak valid. Gunakan owner/repo atau URL GitHub."
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) = appUpdateManager.setAutoCheckEnabled(enabled)

    fun setIncludePrereleases(include: Boolean) = appUpdateManager.setIncludePrereleases(include)

    override fun onCleared() {
        super.onCleared()
        sequencer.stop()
    }

    private fun guessAudioMimeType(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "m4a" -> "audio/mp4"
            "ogg" -> "audio/ogg"
            "aac" -> "audio/aac"
            "mp4" -> "video/mp4"
            else -> "audio/mpeg"
        }
    }

    private fun resolveFileName(uri: Uri, contentResolver: ContentResolver): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx) ?: "audio_file"
            }
        }
        return uri.lastPathSegment ?: "audio_file"
    }

    class Factory(
        private val projectId: String,
        private val projectRepository: MidiProjectRepository,
        private val soundFontRepository: SoundFontLibraryRepository,
        private val aiPreferencesStore: AiPreferencesStore,
        private val synthEngine: PolyphonicSynthEngine,
        private val midiHardwareManager: MidiHardwareManager,
        private val aiRepository: AiMusicAgentRepository,
        private val appUpdateManager: AppUpdateManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StudioViewModel(
                projectId = projectId,
                projectRepository = projectRepository,
                soundFontRepository = soundFontRepository,
                aiPreferencesStore = aiPreferencesStore,
                synthEngine = synthEngine,
                midiHardwareManager = midiHardwareManager,
                aiRepository = aiRepository,
                appUpdateManager = appUpdateManager,
            ) as T
        }
    }
}
