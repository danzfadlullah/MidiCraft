package com.example.data.local

import com.example.model.DEFAULT_PPQN
import com.example.model.DRUM_MIDI_CHANNEL
import com.example.model.MidiNote
import com.example.model.MidiProject
import com.example.model.MidiTrack
import com.example.model.PitchBendEvent
import com.example.model.StemRole
import com.example.model.SynthEngineType
import com.example.model.SynthParams
import com.example.ui.theme.TrackNeonPalette
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

data class ProjectSummary(
    val project: MidiProject,
    val trackCount: Int,
    val noteCount: Int,
)

data class FullProjectBundle(
    val project: MidiProject,
    val tracks: List<MidiTrack>,
    val notes: List<MidiNote>,
    val pitchBendEvents: List<PitchBendEvent> = emptyList(),
)

class MidiProjectRepository(private val dao: MidiProjectDao) {

    fun observeProjectSummaries(): Flow<List<ProjectSummary>> {
        return dao.observeProjectSummaries().map { rows ->
            rows.map { row ->
                ProjectSummary(
                    project = row.project.toDomain(),
                    trackCount = row.trackCount,
                    noteCount = row.noteCount,
                )
            }
        }
    }

    suspend fun loadFullProject(projectId: String): FullProjectBundle? {
        val project = dao.getProject(projectId)?.toDomain() ?: return null
        val tracks = dao.getTracks(projectId).map { it.toDomain() }
        val notes = dao.getNotesForProject(projectId).map { it.toDomain() }
        val pitchBends = dao.getPitchBendEventsForProject(projectId).map { it.toDomain() }
        return FullProjectBundle(
            project = project,
            tracks = tracks,
            notes = notes,
            pitchBendEvents = pitchBends,
        )
    }

    suspend fun saveFullProject(
        project: MidiProject,
        tracks: List<MidiTrack>,
        notes: List<MidiNote>,
        pitchBendEvents: List<PitchBendEvent> = emptyList(),
    ) {
        val stamped = project.copy(updatedAtMillis = System.currentTimeMillis())
        dao.saveFullProjectSnapshot(
            project = stamped.toEntity(),
            tracks = tracks.mapIndexed { idx, t -> t.copy(sortOrder = idx).toEntity() },
            notes = notes.map { it.toEntity() },
            pitchBendEvents = pitchBendEvents.map { it.toEntity() },
        )
    }

    suspend fun createEmptyProject(title: String = "Komposisi Baru", bpm: Int = 120): String {
        val projectId = UUID.randomUUID().toString()
        val project = MidiProject(
            id = projectId,
            title = title,
            bpm = bpm,
            totalBars = 8,
            loopEndTick = DEFAULT_PPQN * 4L * 4L,
        )
        val leadTrack = MidiTrack(
            projectId = projectId,
            name = "Lead Synth",
            stemRole = StemRole.MELODY,
            midiChannel = 0,
            colorHex = TrackNeonPalette[0],
            synthParams = SynthParams(engineType = SynthEngineType.WARM_ANALOG),
            sortOrder = 0,
        )
        val chordTrack = MidiTrack(
            projectId = projectId,
            name = "Electric Keys",
            stemRole = StemRole.CHORDS,
            midiChannel = 1,
            colorHex = TrackNeonPalette[4],
            synthParams = SynthParams(engineType = SynthEngineType.FM_BELL, attackMs = 8f, releaseMs = 450f),
            sortOrder = 1,
        )
        val drumTrack = MidiTrack(
            projectId = projectId,
            name = "808 Drum Kit",
            stemRole = StemRole.DRUMS,
            midiChannel = DRUM_MIDI_CHANNEL,
            colorHex = TrackNeonPalette[2],
            synthParams = SynthParams(engineType = SynthEngineType.DRUM_KIT_808),
            sortOrder = 2,
        )
        saveFullProject(project, listOf(leadTrack, chordTrack, drumTrack), emptyList())
        return projectId
    }

    suspend fun deleteProject(projectId: String) {
        dao.deleteProjectById(projectId)
    }

    suspend fun seedStarterProjectIfEmpty() {
        if (dao.getProjectCount() > 0) return

        val projectId = UUID.randomUUID().toString()
        val ppqn = DEFAULT_PPQN.toLong()
        val project = MidiProject(
            id = projectId,
            title = "Neon Synthwave Demo",
            bpm = 118,
            totalBars = 8,
            loopEnabled = true,
            loopStartTick = 0L,
            loopEndTick = ppqn * 4L * 4L,
        )

        val leadId = UUID.randomUUID().toString()
        val chordsId = UUID.randomUUID().toString()
        val bassId = UUID.randomUUID().toString()
        val drumId = UUID.randomUUID().toString()

        val tracks = listOf(
            MidiTrack(
                id = leadId,
                projectId = projectId,
                name = "Cyber Lead",
                stemRole = StemRole.MELODY,
                midiChannel = 0,
                colorHex = TrackNeonPalette[0],
                volume = 0.85f,
                synthParams = SynthParams(
                    engineType = SynthEngineType.WARM_ANALOG,
                    attackMs = 10f,
                    decayMs = 260f,
                    sustainLevel = 0.7f,
                    releaseMs = 280f,
                    cutoffHz = 4800f,
                    delayMix = 0.25f,
                    reverbMix = 0.28f,
                ),
                sortOrder = 0,
            ),
            MidiTrack(
                id = chordsId,
                projectId = projectId,
                name = "FM Chords",
                stemRole = StemRole.CHORDS,
                midiChannel = 1,
                colorHex = TrackNeonPalette[4],
                volume = 0.72f,
                synthParams = SynthParams(
                    engineType = SynthEngineType.FM_BELL,
                    attackMs = 8f,
                    decayMs = 420f,
                    sustainLevel = 0.55f,
                    releaseMs = 480f,
                    chorusMix = 0.3f,
                    reverbMix = 0.35f,
                ),
                sortOrder = 1,
            ),
            MidiTrack(
                id = bassId,
                projectId = projectId,
                name = "Sub Drive Bass",
                stemRole = StemRole.BASS,
                midiChannel = 2,
                colorHex = TrackNeonPalette[1],
                volume = 0.9f,
                synthParams = SynthParams(
                    engineType = SynthEngineType.SUB_BASS,
                    attackMs = 4f,
                    decayMs = 180f,
                    sustainLevel = 0.75f,
                    releaseMs = 120f,
                    cutoffHz = 1400f,
                ),
                sortOrder = 2,
            ),
            MidiTrack(
                id = drumId,
                projectId = projectId,
                name = "808 Drum Kit",
                stemRole = StemRole.DRUMS,
                midiChannel = DRUM_MIDI_CHANNEL,
                colorHex = TrackNeonPalette[2],
                volume = 0.92f,
                synthParams = SynthParams(engineType = SynthEngineType.DRUM_KIT_808),
                sortOrder = 3,
            ),
        )

        val notes = mutableListOf<MidiNote>()
        // 4 bars of chords (Am - F - C - G)
        val chordBars = listOf(
            listOf(57, 60, 64),
            listOf(53, 57, 60),
            listOf(48, 52, 55),
            listOf(55, 59, 62),
        )
        val bassRoots = listOf(45, 41, 36, 43)
        val leadMotif = listOf(
            Triple(0L, 69, ppqn),
            Triple(ppqn, 72, ppqn / 2),
            Triple(ppqn * 3 / 2, 76, ppqn),
            Triple(ppqn * 5 / 2, 74, ppqn / 2),
            Triple(ppqn * 3, 72, ppqn),
        )

        for (bar in 0 until 4) {
            val barTick = bar * 4L * ppqn
            chordBars[bar].forEach { pitch ->
                notes += MidiNote(
                    trackId = chordsId,
                    pitch = pitch,
                    startTick = barTick,
                    durationTicks = ppqn * 3 + ppqn / 2,
                    velocity = 84,
                )
            }
            // Driving 8th-note synthwave bassline
            for (eighth in 0 until 8) {
                notes += MidiNote(
                    trackId = bassId,
                    pitch = bassRoots[bar],
                    startTick = barTick + eighth * (ppqn / 2),
                    durationTicks = ppqn * 3 / 8,
                    velocity = if (eighth % 2 == 0) 108 else 86,
                )
            }
            // Lead melody variation
            leadMotif.forEach { (offset, pitch, dur) ->
                val adjustedPitch = if (bar == 1 || bar == 3) pitch - 2 else pitch
                notes += MidiNote(
                    trackId = leadId,
                    pitch = adjustedPitch,
                    startTick = barTick + offset,
                    durationTicks = dur,
                    velocity = 104,
                )
            }
            // 808 Drum pattern (Kick 36, Snare 38, Closed Hat 42, Open Hat 46)
            for (beat in 0 until 4) {
                val beatTick = barTick + beat * ppqn
                if (beat == 0 || beat == 2) {
                    notes += MidiNote(trackId = drumId, pitch = 36, startTick = beatTick, durationTicks = ppqn / 2, velocity = 118)
                }
                if (beat == 1 || beat == 3) {
                    notes += MidiNote(trackId = drumId, pitch = 38, startTick = beatTick, durationTicks = ppqn / 2, velocity = 110)
                }
                notes += MidiNote(trackId = drumId, pitch = 42, startTick = beatTick, durationTicks = ppqn / 4, velocity = 82)
                notes += MidiNote(
                    trackId = drumId,
                    pitch = if (beat == 3) 46 else 42,
                    startTick = beatTick + ppqn / 2,
                    durationTicks = ppqn / 4,
                    velocity = 94,
                )
            }
        }

        saveFullProject(project, tracks, notes)
    }
}
