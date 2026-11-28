package com.example.model

import java.util.UUID

const val DEFAULT_PPQN = 480
const val DRUM_MIDI_CHANNEL = 9 // 0-indexed MIDI wire channel 9 = Standard GM Channel 10

fun displayChannelNumber(zeroIndexedChannel: Int): Int = zeroIndexedChannel.coerceIn(0, 15) + 1

enum class StemRole(val displayName: String, val defaultChannel: Int) {
    MELODY("Melodi", 0),
    CHORDS("Akor / Piano", 1),
    BASS("Bass", 2),
    PAD("Pad / Synth", 3),
    DRUMS("Drum Kit (Ch 10)", DRUM_MIDI_CHANNEL),
    FX("FX / Arpeggio", 4),
}

enum class SynthEngineType(val displayName: String, val subtitle: String, val gmProgram: Int) {
    WARM_ANALOG("Warm Analog", "Dual Saw + Resonant LPF", 81),
    FM_BELL("FM Electric / Bell", "2-Op FM Harmonic Synthesis", 4),
    WAVETABLE_PLUCK("Wavetable Pluck", "Harmonic Pluck & Snap Filter", 80),
    WARM_PAD("Atmosphere Pad", "Chorus Detuned Stereo Pad", 89),
    SUB_BASS("Sub & Acid Bass", "Deep Sine + Warm Drive", 38),
    DRUM_KIT_808("808 / GM Drum Kit", "Kick, Snare, Hats & Toms", 0),
    SOUNDFONT_SF2("SoundFont (.sf2)", "Sampel Instrumen .sf2 Kustom", 0),
}

data class SynthParams(
    val engineType: SynthEngineType = SynthEngineType.WARM_ANALOG,
    val attackMs: Float = 12f,
    val decayMs: Float = 240f,
    val sustainLevel: Float = 0.65f,
    val releaseMs: Float = 280f,
    val cutoffHz: Float = 4200f,
    val resonance: Float = 0.25f,
    val detuneCents: Float = 8f,
    val chorusMix: Float = 0.20f,
    val delayMix: Float = 0.15f,
    val reverbMix: Float = 0.22f,
    val sf2LibraryId: String? = null,
    val sf2FileName: String? = null,
    val sf2PresetName: String? = null,
    val sf2Bank: Int = 0,
    val sf2Program: Int = 0,
    val pitchBendRangeSemitones: Int = 2,
)

data class SoundFontLibraryEntry(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val originalFileName: String,
    val bankName: String,
    val localFileName: String,
    val fileSizeBytes: Long,
    val presetCount: Int,
    val banksSummary: String,
    val addedAtMillis: Long = System.currentTimeMillis(),
)

data class MidiProject(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Komposisi Baru",
    val bpm: Int = 120,
    val timeSigNumerator: Int = 4,
    val timeSigDenominator: Int = 4,
    val ppqn: Int = DEFAULT_PPQN,
    val totalBars: Int = 8,
    val loopEnabled: Boolean = true,
    val loopStartTick: Long = 0L,
    val loopEndTick: Long = DEFAULT_PPQN * 4L * 4L,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class MidiTrack(
    val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val name: String,
    val stemRole: StemRole = StemRole.MELODY,
    val midiChannel: Int = 0,
    val colorHex: Long = 0xFF00E5FFL,
    val isMuted: Boolean = false,
    val isSolo: Boolean = false,
    val volume: Float = 0.85f,
    val pan: Float = 0f,
    val synthParams: SynthParams = SynthParams(),
    val externalOutputDeviceId: Int? = null,
    val externalOutputDeviceName: String? = null,
    val sortOrder: Int = 0,
)

data class MidiNote(
    val id: String = UUID.randomUUID().toString(),
    val trackId: String,
    val pitch: Int,
    val startTick: Long,
    val durationTicks: Long,
    val velocity: Int = 100,
)

data class PitchBendEvent(
    val id: String = UUID.randomUUID().toString(),
    val trackId: String,
    val tick: Long,
    val value: Int, // 14-bit signed MIDI pitch bend: -8192..+8191 (0 = center)
)

enum class BottomLaneMode(val label: String) {
    VELOCITY("VELOCITY"),
    PITCH_BEND("PITCH BEND"),
}

enum class DrumEditorMode(val label: String) {
    GRID("Grid MIDI"),
    LIVE_KIT("Kit Drum Live"),
}

enum class GridSnap(val label: String, val ticks: Long) {
    QUARTER("1/4", DEFAULT_PPQN.toLong()),
    EIGHTH("1/8", (DEFAULT_PPQN / 2).toLong()),
    SIXTEENTH("1/16", (DEFAULT_PPQN / 4).toLong()),
    THIRTY_SECOND("1/32", (DEFAULT_PPQN / 8).toLong()),
    TRIPLET_EIGHTH("1/8T", (DEFAULT_PPQN / 3).toLong()),
}

enum class EditorTool(val label: String) {
    DRAW("Gambar"),
    SELECT("Pilih"),
    ERASE("Hapus"),
    RESIZE("Panjang"),
}

data class ExternalMidiDeviceUi(
    val id: Int,
    val name: String,
    val manufacturer: String,
    val hasInputPort: Boolean,
    val hasOutputPort: Boolean,
)

data class MidiLogEntry(
    val id: Long,
    val timestampLabel: String,
    val direction: String,
    val messageSummary: String,
)

object MidiPitchHelper {
    private val noteNames = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    private val drumNames = mapOf(
        35 to "Acoustic Kick",
        36 to "Kick 808",
        37 to "Side Stick",
        38 to "Snare",
        39 to "Hand Clap",
        40 to "Electric Snare",
        41 to "Low Floor Tom",
        42 to "Closed Hat",
        43 to "High Floor Tom",
        44 to "Pedal Hat",
        45 to "Low Tom",
        46 to "Open Hat",
        47 to "Low-Mid Tom",
        48 to "Hi-Mid Tom",
        49 to "Crash 1",
        50 to "High Tom",
        51 to "Ride 1",
        52 to "China Cymbal",
        53 to "Ride Bell",
        54 to "Tambourine",
        55 to "Splash Cymbal",
        56 to "Cowbell",
        57 to "Crash 2",
        58 to "Vibraslap",
        59 to "Ride 2",
        60 to "Hi Bongo",
        61 to "Low Bongo",
        62 to "Mute Hi Conga",
        63 to "Open Hi Conga",
        64 to "Low Conga",
        65 to "High Timbale",
        66 to "Low Timbale",
        67 to "High Agogo",
        68 to "Low Agogo",
        69 to "Cabasa",
        70 to "Maracas",
        71 to "Short Whistle",
        72 to "Long Whistle",
        73 to "Short Guiro",
        74 to "Long Guiro",
        75 to "Claves",
        76 to "Hi Wood Block",
        77 to "Low Wood Block",
        78 to "Mute Cuica",
        79 to "Open Cuica",
        80 to "Mute Triangle",
        81 to "Open Triangle",
    )

    fun mapGmProgramToRoleAndEngine(
        channel: Int,
        program: Int?,
        noteCount: Int,
        avgPitch: Double,
    ): Pair<StemRole, SynthEngineType> {
        if (channel == DRUM_MIDI_CHANNEL) {
            return StemRole.DRUMS to SynthEngineType.DRUM_KIT_808
        }
        return when (program) {
            in 0..7 -> StemRole.CHORDS to SynthEngineType.FM_BELL // Piano
            in 8..15 -> StemRole.MELODY to SynthEngineType.FM_BELL // Chromatic Percussion
            in 16..23 -> StemRole.CHORDS to SynthEngineType.WARM_ANALOG // Organ
            in 24..31 -> StemRole.MELODY to SynthEngineType.WAVETABLE_PLUCK // Guitar
            in 32..39 -> StemRole.BASS to SynthEngineType.SUB_BASS // Bass
            in 40..55 -> StemRole.PAD to SynthEngineType.WARM_PAD // Strings / Ensemble / Choir
            in 56..87 -> StemRole.MELODY to SynthEngineType.WARM_ANALOG // Brass / Reed / Pipe / Synth Lead
            in 88..95 -> StemRole.PAD to SynthEngineType.WARM_PAD // Synth Pad
            in 96..103 -> StemRole.FX to SynthEngineType.WAVETABLE_PLUCK // Synth Effects
            in 104..111 -> StemRole.MELODY to SynthEngineType.WAVETABLE_PLUCK // Ethnic
            in 112..119 -> StemRole.FX to SynthEngineType.FM_BELL // Percussive
            in 120..127 -> StemRole.FX to SynthEngineType.WARM_ANALOG // Sound Effects
            else -> when {
                avgPitch < 52.0 -> StemRole.BASS to SynthEngineType.SUB_BASS
                noteCount > 20 -> StemRole.MELODY to SynthEngineType.WARM_ANALOG
                else -> StemRole.CHORDS to SynthEngineType.FM_BELL
            }
        }
    }

    fun pitchToNoteName(pitch: Int): String {
        val clamped = pitch.coerceIn(0, 127)
        val octave = (clamped / 12) - 1
        return "${noteNames[clamped % 12]}$octave"
    }

    fun pitchToLabel(pitch: Int, isDrumTrack: Boolean): String {
        if (isDrumTrack) {
            return drumNames[pitch] ?: pitchToNoteName(pitch)
        }
        return pitchToNoteName(pitch)
    }

    fun isBlackKey(pitch: Int): Boolean {
        return when (pitch.mod(12)) {
            1, 3, 6, 8, 10 -> true
            else -> false
        }
    }

    fun midiToFrequencyHz(pitch: Int): Double {
        return 440.0 * Math.pow(2.0, (pitch - 69) / 12.0)
    }
}
