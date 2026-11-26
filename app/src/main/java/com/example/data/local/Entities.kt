package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.MidiNote
import com.example.model.MidiProject
import com.example.model.MidiTrack
import com.example.model.PitchBendEvent
import com.example.model.SoundFontLibraryEntry
import com.example.model.StemRole
import com.example.model.SynthEngineType
import com.example.model.SynthParams

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val bpm: Int,
    val timeSigNumerator: Int,
    val timeSigDenominator: Int,
    val ppqn: Int,
    val totalBars: Int,
    val loopEnabled: Boolean,
    val loopStartTick: Long,
    val loopEndTick: Long,
    val updatedAtMillis: Long,
)

@Entity(
    tableName = "tracks",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("projectId")],
)
data class TrackEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val name: String,
    val stemRole: String,
    val midiChannel: Int,
    val colorHex: Long,
    val isMuted: Boolean,
    val isSolo: Boolean,
    val volume: Float,
    val pan: Float,
    val engineType: String,
    val attackMs: Float,
    val decayMs: Float,
    val sustainLevel: Float,
    val releaseMs: Float,
    val cutoffHz: Float,
    val resonance: Float,
    val detuneCents: Float,
    val chorusMix: Float,
    val delayMix: Float,
    val reverbMix: Float,
    val sf2FileName: String?,
    val sf2PresetName: String?,
    val sf2Bank: Int,
    val sf2Program: Int,
    val externalOutputDeviceId: Int?,
    val externalOutputDeviceName: String?,
    val sortOrder: Int,
    val pitchBendRangeSemitones: Int = 2,
    val sf2LibraryId: String? = null,
)

@Entity(
    tableName = "notes",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("trackId")],
)
data class NoteEntity(
    @PrimaryKey val id: String,
    val trackId: String,
    val pitch: Int,
    val startTick: Long,
    val durationTicks: Long,
    val velocity: Int,
)

@Entity(
    tableName = "pitch_bend_events",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("trackId")],
)
data class PitchBendEntity(
    @PrimaryKey val id: String,
    val trackId: String,
    val tick: Long,
    val value: Int,
)

@Entity(tableName = "soundfont_library")
data class SoundFontEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val originalFileName: String,
    val bankName: String,
    val localFileName: String,
    val fileSizeBytes: Long,
    val presetCount: Int,
    val banksSummary: String,
    val addedAtMillis: Long,
)

data class ProjectSummaryRow(
    @Embedded val project: ProjectEntity,
    val trackCount: Int,
    val noteCount: Int,
)

fun ProjectEntity.toDomain(): MidiProject = MidiProject(
    id = id,
    title = title,
    bpm = bpm,
    timeSigNumerator = timeSigNumerator,
    timeSigDenominator = timeSigDenominator,
    ppqn = ppqn,
    totalBars = totalBars,
    loopEnabled = loopEnabled,
    loopStartTick = loopStartTick,
    loopEndTick = loopEndTick,
    updatedAtMillis = updatedAtMillis,
)

fun MidiProject.toEntity(): ProjectEntity = ProjectEntity(
    id = id,
    title = title,
    bpm = bpm,
    timeSigNumerator = timeSigNumerator,
    timeSigDenominator = timeSigDenominator,
    ppqn = ppqn,
    totalBars = totalBars,
    loopEnabled = loopEnabled,
    loopStartTick = loopStartTick,
    loopEndTick = loopEndTick,
    updatedAtMillis = updatedAtMillis,
)

fun TrackEntity.toDomain(): MidiTrack = MidiTrack(
    id = id,
    projectId = projectId,
    name = name,
    stemRole = runCatching { StemRole.valueOf(stemRole) }.getOrDefault(StemRole.MELODY),
    midiChannel = midiChannel,
    colorHex = colorHex,
    isMuted = isMuted,
    isSolo = isSolo,
    volume = volume,
    pan = pan,
    synthParams = SynthParams(
        engineType = runCatching { SynthEngineType.valueOf(engineType) }.getOrDefault(SynthEngineType.WARM_ANALOG),
        attackMs = attackMs,
        decayMs = decayMs,
        sustainLevel = sustainLevel,
        releaseMs = releaseMs,
        cutoffHz = cutoffHz,
        resonance = resonance,
        detuneCents = detuneCents,
        chorusMix = chorusMix,
        delayMix = delayMix,
        reverbMix = reverbMix,
        sf2LibraryId = sf2LibraryId,
        sf2FileName = sf2FileName,
        sf2PresetName = sf2PresetName,
        sf2Bank = sf2Bank,
        sf2Program = sf2Program,
        pitchBendRangeSemitones = pitchBendRangeSemitones.coerceIn(1, 12),
    ),
    externalOutputDeviceId = externalOutputDeviceId,
    externalOutputDeviceName = externalOutputDeviceName,
    sortOrder = sortOrder,
)

fun MidiTrack.toEntity(): TrackEntity = TrackEntity(
    id = id,
    projectId = projectId,
    name = name,
    stemRole = stemRole.name,
    midiChannel = midiChannel,
    colorHex = colorHex,
    isMuted = isMuted,
    isSolo = isSolo,
    volume = volume,
    pan = pan,
    engineType = synthParams.engineType.name,
    attackMs = synthParams.attackMs,
    decayMs = synthParams.decayMs,
    sustainLevel = synthParams.sustainLevel,
    releaseMs = synthParams.releaseMs,
    cutoffHz = synthParams.cutoffHz,
    resonance = synthParams.resonance,
    detuneCents = synthParams.detuneCents,
    chorusMix = synthParams.chorusMix,
    delayMix = synthParams.delayMix,
    reverbMix = synthParams.reverbMix,
    sf2FileName = synthParams.sf2FileName,
    sf2PresetName = synthParams.sf2PresetName,
    sf2Bank = synthParams.sf2Bank,
    sf2Program = synthParams.sf2Program,
    externalOutputDeviceId = externalOutputDeviceId,
    externalOutputDeviceName = externalOutputDeviceName,
    sortOrder = sortOrder,
    pitchBendRangeSemitones = synthParams.pitchBendRangeSemitones.coerceIn(1, 12),
    sf2LibraryId = synthParams.sf2LibraryId,
)

fun NoteEntity.toDomain(): MidiNote = MidiNote(
    id = id,
    trackId = trackId,
    pitch = pitch,
    startTick = startTick,
    durationTicks = durationTicks,
    velocity = velocity,
)

fun MidiNote.toEntity(): NoteEntity = NoteEntity(
    id = id,
    trackId = trackId,
    pitch = pitch,
    startTick = startTick,
    durationTicks = durationTicks,
    velocity = velocity,
)

fun PitchBendEntity.toDomain(): PitchBendEvent = PitchBendEvent(
    id = id,
    trackId = trackId,
    tick = tick,
    value = value,
)

fun PitchBendEvent.toEntity(): PitchBendEntity = PitchBendEntity(
    id = id,
    trackId = trackId,
    tick = tick,
    value = value,
)

fun SoundFontEntity.toDomain(): SoundFontLibraryEntry = SoundFontLibraryEntry(
    id = id,
    displayName = displayName,
    originalFileName = originalFileName,
    bankName = bankName,
    localFileName = localFileName,
    fileSizeBytes = fileSizeBytes,
    presetCount = presetCount,
    banksSummary = banksSummary,
    addedAtMillis = addedAtMillis,
)

fun SoundFontLibraryEntry.toEntity(): SoundFontEntity = SoundFontEntity(
    id = id,
    displayName = displayName,
    originalFileName = originalFileName,
    bankName = bankName,
    localFileName = localFileName,
    fileSizeBytes = fileSizeBytes,
    presetCount = presetCount,
    banksSummary = banksSummary,
    addedAtMillis = addedAtMillis,
)
