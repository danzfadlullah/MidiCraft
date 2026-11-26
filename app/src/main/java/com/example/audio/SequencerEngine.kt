package com.example.audio

import com.example.midi.MidiHardwareManager
import com.example.model.MidiNote
import com.example.model.MidiProject
import com.example.model.MidiTrack
import com.example.model.PitchBendEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SequencerEngine(
    private val synthEngine: PolyphonicSynthEngine,
    private val midiHardwareManager: MidiHardwareManager,
    private val scope: CoroutineScope,
) {
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playheadTick = MutableStateFlow(0L)
    val playheadTick: StateFlow<Long> = _playheadTick.asStateFlow()

    private var playJob: Job? = null

    @Volatile
    private var currentProject = MidiProject()

    @Volatile
    private var currentTracks: List<MidiTrack> = emptyList()

    @Volatile
    private var currentNotes: List<MidiNote> = emptyList()

    @Volatile
    private var currentPitchBends: List<PitchBendEvent> = emptyList()

    private val soundingNotes = mutableMapOf<String, Triple<String, Int, Int?>>() // noteId -> (trackId, pitch, extDeviceId)
    private val lastAppliedBendByTrack = mutableMapOf<String, Int>()

    fun updateTimeline(
        project: MidiProject,
        tracks: List<MidiTrack>,
        notes: List<MidiNote>,
        pitchBendEvents: List<PitchBendEvent> = emptyList(),
    ) {
        currentProject = project
        currentTracks = tracks
        currentNotes = notes
        currentPitchBends = pitchBendEvents
    }

    fun seekTo(tick: Long) {
        val clamped = tick.coerceAtLeast(0L)
        if (_isPlaying.value) {
            silenceAllSounding()
        }
        resetTrackPitchBends()
        _playheadTick.value = clamped
    }

    fun togglePlayPause() {
        if (_isPlaying.value) pause() else play()
    }

    fun play() {
        if (_isPlaying.value) return
        synthEngine.start()
        _isPlaying.value = true

        playJob = scope.launch(Dispatchers.Default) {
            var lastNs = System.nanoTime()
            var exactTick = _playheadTick.value.toDouble()
            var lastProcessedTick = _playheadTick.value - 1L

            while (isActive && _isPlaying.value) {
                delay(6L)
                val nowNs = System.nanoTime()
                val deltaSec = ((nowNs - lastNs).coerceIn(0L, 100_000_000L)) / 1_000_000_000.0
                lastNs = nowNs

                val proj = currentProject
                val ticksPerSec = (proj.bpm.coerceIn(30, 300) / 60.0) * proj.ppqn
                exactTick += deltaSec * ticksPerSec
                var curTick = exactTick.toLong()

                val loopEnd = proj.loopEndTick.coerceAtLeast(proj.ppqn.toLong() * 4L)
                val maxEnd = (proj.totalBars.toLong() * proj.ppqn * proj.timeSigNumerator * 4L / proj.timeSigDenominator)
                    .coerceAtLeast(loopEnd)

                if (proj.loopEnabled && curTick >= loopEnd) {
                    silenceAllSounding()
                    resetTrackPitchBends()
                    exactTick = proj.loopStartTick.toDouble()
                    curTick = proj.loopStartTick
                    lastProcessedTick = curTick - 1L
                } else if (!proj.loopEnabled && curTick >= maxEnd) {
                    stop()
                    break
                }

                val tracks = currentTracks
                val notes = currentNotes
                val pitchBends = currentPitchBends
                val anySolo = tracks.any { it.isSolo }
                val activeTrackMap = tracks.filter { track ->
                    if (anySolo) track.isSolo else !track.isMuted
                }.associateBy { it.id }

                // Apply Pitch Bend automation events up to curTick
                activeTrackMap.values.forEach { track ->
                    val trackEvents = pitchBends.filter { it.trackId == track.id }
                    if (trackEvents.isNotEmpty()) {
                        val activeEv = trackEvents.lastOrNull { it.tick <= curTick }
                        val targetBend = activeEv?.value ?: 0
                        if (lastAppliedBendByTrack[track.id] != targetBend) {
                            lastAppliedBendByTrack[track.id] = targetBend
                            synthEngine.setTrackPitchBend(
                                trackId = track.id,
                                rawValue = targetBend,
                                rangeSemitones = track.synthParams.pitchBendRangeSemitones,
                            )
                            midiHardwareManager.sendPitchBend(
                                deviceId = track.externalOutputDeviceId,
                                channel = track.midiChannel,
                                bendValue = targetBend,
                            )
                        }
                    }
                }

                // Trigger Note Offs that finished in (lastProcessedTick, curTick]
                val toStop = soundingNotes.entries.filter { (noteId, _) ->
                    val note = notes.firstOrNull { it.id == noteId }
                    note == null || curTick >= note.startTick + note.durationTicks
                }
                toStop.forEach { (noteId, info) ->
                    val (trackId, pitch, extDev) = info
                    val ch = tracks.firstOrNull { it.id == trackId }?.midiChannel ?: 0
                    synthEngine.noteOff(trackId, pitch)
                    midiHardwareManager.sendNoteOff(extDev, ch, pitch)
                    soundingNotes.remove(noteId)
                }

                // Trigger Note Ons in (lastProcessedTick, curTick]
                notes.forEach { note ->
                    val track = activeTrackMap[note.trackId] ?: return@forEach
                    if (note.startTick > lastProcessedTick && note.startTick <= curTick && !soundingNotes.containsKey(note.id)) {
                        synthEngine.noteOn(
                            trackId = track.id,
                            channel = track.midiChannel,
                            pitch = note.pitch,
                            velocity = note.velocity,
                            params = track.synthParams,
                            volume = track.volume,
                            pan = track.pan,
                        )
                        midiHardwareManager.sendNoteOn(
                            deviceId = track.externalOutputDeviceId,
                            channel = track.midiChannel,
                            pitch = note.pitch,
                            velocity = note.velocity,
                        )
                        soundingNotes[note.id] = Triple(track.id, note.pitch, track.externalOutputDeviceId)
                    }
                }

                lastProcessedTick = curTick
                _playheadTick.value = curTick
            }
        }
    }

    fun pause() {
        _isPlaying.value = false
        playJob?.cancel()
        silenceAllSounding()
        resetTrackPitchBends()
    }

    fun stop() {
        _isPlaying.value = false
        playJob?.cancel()
        silenceAllSounding()
        resetTrackPitchBends()
        _playheadTick.value = if (currentProject.loopEnabled) currentProject.loopStartTick else 0L
    }

    private fun resetTrackPitchBends() {
        currentTracks.forEach { track ->
            if (lastAppliedBendByTrack.remove(track.id) != null) {
                midiHardwareManager.sendPitchBend(track.externalOutputDeviceId, track.midiChannel, 0)
            }
        }
        synthEngine.resetAllPitchBends()
    }

    private fun silenceAllSounding() {
        soundingNotes.values.forEach { (trackId, pitch, extDev) ->
            val ch = currentTracks.firstOrNull { it.id == trackId }?.midiChannel ?: 0
            synthEngine.noteOff(trackId, pitch)
            midiHardwareManager.sendNoteOff(extDev, ch, pitch)
        }
        soundingNotes.clear()
        synthEngine.allNotesOff()
    }
}
