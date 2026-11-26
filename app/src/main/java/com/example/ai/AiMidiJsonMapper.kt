package com.example.ai

import com.example.model.AiGeneratedNote
import com.example.model.AiGeneratedStem
import com.example.model.AiGenerationResult
import com.example.model.DRUM_MIDI_CHANNEL
import com.example.model.StemRole
import com.example.model.SynthEngineType
import com.google.firebase.ai.type.Schema
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
data class RawAiMidiPayload(
    val summary: String? = null,
    val detectedBpm: Int? = null,
    val detectedKey: String? = null,
    val stems: List<RawAiStem> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class RawAiStem(
    val stemRole: String? = null,
    val trackName: String? = null,
    val suggestedEngine: String? = null,
    val notes: List<RawAiNote> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class RawAiNote(
    val pitch: Int = 60,
    val startBeat: Double = 0.0,
    val durationBeats: Double = 0.5,
    val velocity: Int = 100,
)

object AiMidiJsonMapper {

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val payloadAdapter by lazy {
        moshi.adapter(RawAiMidiPayload::class.java)
    }

    val midiResponseSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "Ringkasan singkat aransemen atau hasil transkripsi dalam Bahasa Indonesia."),
                "detectedBpm" to Schema.integer(description = "Estimasi tempo BPM lagu (40 sampai 240)."),
                "detectedKey" to Schema.string(description = "Kunci nada dan skala, misal C Minor atau G Major."),
                "stems" to Schema.array(
                    description = "Daftar track stem instrumen MIDI yang dihasilkan.",
                    items = Schema.obj(
                        properties = mapOf(
                            "stemRole" to Schema.enumeration(
                                values = listOf("DRUMS", "BASS", "MELODY", "CHORDS", "PAD", "FX"),
                                description = "Peran stem instrumen.",
                            ),
                            "trackName" to Schema.string(description = "Nama track yang deskriptif, misal 808 Drum Kit atau Lead Synth."),
                            "suggestedEngine" to Schema.enumeration(
                                values = listOf(
                                    "WARM_ANALOG",
                                    "FM_BELL",
                                    "WAVETABLE_PLUCK",
                                    "WARM_PAD",
                                    "SUB_BASS",
                                    "DRUM_KIT_808",
                                ),
                                description = "Tipe mesin synth bawaan yang paling cocok.",
                            ),
                            "notes" to Schema.array(
                                description = "Daftar nada MIDI dalam stem ini.",
                                items = Schema.obj(
                                    properties = mapOf(
                                        "pitch" to Schema.integer(description = "MIDI pitch 0..127. Untuk DRUMS gunakan GM percussion: 36 Kick, 38 Snare, 39 Clap, 42 ClosedHat, 46 OpenHat, 45/48/50 Tom, 49 Crash, 51 Ride."),
                                        "startBeat" to Schema.double(description = "Posisi mulai nada dalam ketukan (0.0 adalah awal bar 1, 4.0 adalah awal bar 2 pada 4/4)."),
                                        "durationBeats" to Schema.double(description = "Durasi nada dalam ketukan (misal 0.25 = 1/16, 0.5 = 1/8, 1.0 = 1/4)."),
                                        "velocity" to Schema.integer(description = "Dinamika velocity 1..127."),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            optionalProperties = listOf("detectedBpm", "detectedKey"),
        )
    }

    const val JSON_CONTRACT_INSTRUCTIONS = """
Return ONLY a valid JSON object matching this exact schema (no markdown, no explanation outside JSON):
{
  "summary": "string (ringkasan singkat Bahasa Indonesia)",
  "detectedBpm": 120,
  "detectedKey": "C Minor",
  "stems": [
    {
      "stemRole": "MELODY" | "CHORDS" | "BASS" | "DRUMS" | "PAD" | "FX",
      "trackName": "string",
      "suggestedEngine": "WARM_ANALOG" | "FM_BELL" | "WAVETABLE_PLUCK" | "WARM_PAD" | "SUB_BASS" | "DRUM_KIT_808",
      "notes": [
        { "pitch": 60, "startBeat": 0.0, "durationBeats": 0.5, "velocity": 100 }
      ]
    }
  ]
}
Rules:
- pitch must be 0..127. For DRUMS stemRole, ALWAYS use General MIDI percussion pitches: 36=Kick, 38=Snare, 39=Clap, 42=Closed Hat, 46=Open Hat, 45=Low Tom, 48=Mid Tom, 50=High Tom, 49=Crash, 51=Ride.
- startBeat >= 0.0, durationBeats >= 0.125, velocity 20..127.
- Produce rich, musical, well-quantized MIDI patterns (at least 8-48 notes per stem depending on bar count).
"""

    fun parseDirectJson(
        rawJson: String,
        agentUsedLabel: String,
        providerModelLabel: String,
    ): AiGenerationResult {
        val payload = payloadAdapter.fromJson(rawJson)
            ?: throw IllegalStateException("Respon JSON AI tidak dapat dibaca.")
        return mapPayload(payload, agentUsedLabel, providerModelLabel)
    }

    fun parseFlexibleJson(
        rawText: String,
        agentUsedLabel: String,
        providerModelLabel: String,
    ): AiGenerationResult {
        val trimmed = rawText.trim()
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        require(firstBrace >= 0 && lastBrace > firstBrace) {
            "Respon AI tidak memuat objek JSON MIDI yang valid."
        }
        val sliced = trimmed.substring(firstBrace, lastBrace + 1)
        val payload = payloadAdapter.fromJson(sliced)
            ?: throw IllegalStateException("Respon JSON AI tidak valid.")
        return mapPayload(payload, agentUsedLabel, providerModelLabel)
    }

    private fun mapPayload(
        payload: RawAiMidiPayload,
        agentUsedLabel: String,
        providerModelLabel: String,
    ): AiGenerationResult {
        val summary = payload.summary?.takeIf { it.isNotBlank() } ?: "Hasil generasi AI MIDI siap diterapkan."
        val bpm = payload.detectedBpm?.coerceIn(40, 240)
        val key = payload.detectedKey?.takeIf { it.isNotBlank() && it != "null" }

        val stems = payload.stems.mapIndexedNotNull { i, rawStem ->
            val role = runCatching { StemRole.valueOf(rawStem.stemRole.orEmpty().uppercase()) }
                .getOrDefault(StemRole.MELODY)
            val engine = runCatching { SynthEngineType.valueOf(rawStem.suggestedEngine.orEmpty().uppercase()) }
                .getOrDefault(
                    when (role) {
                        StemRole.DRUMS -> SynthEngineType.DRUM_KIT_808
                        StemRole.BASS -> SynthEngineType.SUB_BASS
                        StemRole.CHORDS -> SynthEngineType.FM_BELL
                        StemRole.PAD -> SynthEngineType.WARM_PAD
                        else -> SynthEngineType.WARM_ANALOG
                    },
                )
            val trackName = rawStem.trackName?.takeIf { it.isNotBlank() } ?: role.displayName
            val channel = if (role == StemRole.DRUMS) DRUM_MIDI_CHANNEL else (i % 8).let { if (it >= DRUM_MIDI_CHANNEL) it + 1 else it }
            val notes = rawStem.notes.map { n ->
                AiGeneratedNote(
                    pitch = n.pitch.coerceIn(0, 127),
                    startBeat = n.startBeat.coerceAtLeast(0.0),
                    durationBeats = n.durationBeats.coerceAtLeast(0.125),
                    velocity = n.velocity.coerceIn(1, 127),
                )
            }.sortedBy { it.startBeat }

            if (notes.isEmpty()) null else AiGeneratedStem(
                stemRole = role,
                trackName = trackName,
                suggestedEngine = engine,
                midiChannel = channel,
                notes = notes,
            )
        }
        require(stems.isNotEmpty()) { "AI tidak menghasilkan nada MIDI pada stem mana pun." }

        return AiGenerationResult(
            summary = summary,
            detectedBpm = bpm,
            detectedKey = key,
            agentUsedLabel = agentUsedLabel,
            providerModelLabel = providerModelLabel,
            stems = stems,
        )
    }
}
