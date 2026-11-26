package com.example.model

enum class AiAgentPersona(
    val displayName: String,
    val badge: String,
    val description: String,
    val systemInstruction: String,
) {
    MELODY_ARCHITECT(
        displayName = "Melody Architect",
        badge = "Melodi",
        description = "Merancang motif melodi ekspresif, hook catchy, dan phrasing lead.",
        systemInstruction = "You are Melody Architect, an expert electronic and acoustic melody composer. Craft memorable, singable motifs with balanced phrasing, rhythmic variety, and expressive velocity dynamics.",
    ),
    HARMONY_THEORIST(
        displayName = "Harmony Theorist",
        badge = "Akor",
        description = "Menyusun progresi akor, voicing jazz/pop/EDM, dan counter-melody.",
        systemInstruction = "You are Harmony Theorist, a master of voice leading, chord extensions (7ths, 9ths, sus4), and lush harmonic accompaniment.",
    ),
    DRUM_DESIGNER(
        displayName = "Drum Designer",
        badge = "Groove",
        description = "Membuat pola perkusi GM, ghost notes, hi-hat rolls, dan groove dinamis.",
        systemInstruction = "You are Drum & Groove Designer. Build tight General MIDI percussion patterns (channel 9: Kick 36, Snare 38, Clap 39, Closed Hat 42, Open Hat 46, Toms 45/48/50, Crash 49, Ride 51) with human ghost notes.",
    ),
    STEM_TRANSCRIBER(
        displayName = "Stem Transcriber",
        badge = "Transkripsi",
        description = "Menganalisis audio MP3/video atau referensi lagu menjadi stem MIDI presisi.",
        systemInstruction = "You are Stem Transcriber, an elite audio-to-MIDI transcription specialist. Listen carefully to tempo, rhythmic hits, bass notes, chord voicings, and lead melodies, accurately mapping each requested instrument stem to MIDI notes.",
    ),
    MIDI_POLISH_EDITOR(
        displayName = "MIDI Polish Editor",
        badge = "Editor",
        description = "Mengedit, memvariasikan, menghumanisasi velocity, atau memperbaiki nada terpilih.",
        systemInstruction = "You are MIDI Polish & Arrangement Editor. Refine existing MIDI phrases by improving groove, adding passing tones, fixing out-of-scale notes, or sculpting expressive dynamics.",
    ),
}

enum class AiProviderType(
    val displayName: String,
    val shortLabel: String,
    val supportsDirectAudioBytes: Boolean,
) {
    GEMINI_FIREBASE("Gemini (Firebase AI Logic)", "Gemini", true),
    OPENAI("OpenAI (GPT)", "OpenAI", false),
    CLAUDE("Anthropic Claude", "Claude", false),
    OPENAI_COMPATIBLE("Custom / Ollama Lokal", "Custom/Ollama", false),
}

data class AiModelOption(
    val id: String,
    val displayName: String,
    val note: String,
    val provider: AiProviderType,
    val requiresBlazeNote: Boolean = false,
)

object AiModelCatalog {
    val modelsByProvider: Map<AiProviderType, List<AiModelOption>> = mapOf(
        AiProviderType.GEMINI_FIREBASE to listOf(
            AiModelOption(
                id = "gemini-3.8-flash",
                displayName = "Gemini 3.8 Flash",
                note = "Bawaan • Seimbang & Multimodal Audio",
                provider = AiProviderType.GEMINI_FIREBASE,
            ),
            AiModelOption(
                id = "gemini-3.5-flash-lite",
                displayName = "Gemini 3.5 Flash-Lite",
                note = "Ultra Cepat • Sketsa Instan",
                provider = AiProviderType.GEMINI_FIREBASE,
            ),
            AiModelOption(
                id = "gemini-4-argon",
                displayName = "Gemini 4 Argon",
                note = "Kompleks • Membutuhkan paket Firebase Blaze",
                provider = AiProviderType.GEMINI_FIREBASE,
                requiresBlazeNote = true,
            ),
        ),
        AiProviderType.OPENAI to listOf(
            AiModelOption("gpt-4o", "GPT-4o", "Serbaguna & Harmoni Presisi", AiProviderType.OPENAI),
            AiModelOption("gpt-4.1-mini", "GPT-4.1 Mini", "Cepat & Hemat Token", AiProviderType.OPENAI),
            AiModelOption("o4-mini", "o4-mini", "Penalaran Komposisi", AiProviderType.OPENAI),
        ),
        AiProviderType.CLAUDE to listOf(
            AiModelOption("claude-sonnet-4-5", "Claude Sonnet 4.5", "Kreativitas & Musikalitas Tinggi", AiProviderType.CLAUDE),
            AiModelOption("claude-3-5-haiku-latest", "Claude 3.5 Haiku", "Respon Cepat", AiProviderType.CLAUDE),
        ),
        AiProviderType.OPENAI_COMPATIBLE to listOf(
            AiModelOption("custom-model", "Model Kustom Endpoint", "Ollama / LM Studio / OpenRouter", AiProviderType.OPENAI_COMPATIBLE),
        ),
    )

    fun defaultModelFor(provider: AiProviderType): String {
        return modelsByProvider[provider]?.firstOrNull()?.id ?: "gemini-3.8-flash"
    }
}

data class AiProviderSettings(
    val selectedPersona: AiAgentPersona = AiAgentPersona.MELODY_ARCHITECT,
    val selectedProvider: AiProviderType = AiProviderType.GEMINI_FIREBASE,
    val selectedModelId: String = "gemini-3.8-flash",
    val openAiApiKey: String = "",
    val claudeApiKey: String = "",
    val customBaseUrl: String = "http://10.0.2.2:11434/v1",
    val customApiKey: String = "",
    val customModelName: String = "llama3.2",
) {
    fun isProviderConfigured(provider: AiProviderType = selectedProvider): Boolean {
        return when (provider) {
            AiProviderType.GEMINI_FIREBASE -> true
            AiProviderType.OPENAI -> openAiApiKey.isNotBlank()
            AiProviderType.CLAUDE -> claudeApiKey.isNotBlank()
            AiProviderType.OPENAI_COMPATIBLE -> customBaseUrl.isNotBlank() && customModelName.isNotBlank()
        }
    }

    fun activeModelLabel(): String {
        return if (selectedProvider == AiProviderType.OPENAI_COMPATIBLE) {
            customModelName.ifBlank { "Custom Model" }
        } else {
            AiModelCatalog.modelsByProvider[selectedProvider]
                ?.firstOrNull { it.id == selectedModelId }
                ?.displayName ?: selectedModelId
        }
    }
}

enum class AiComposeAction(val label: String, val defaultPersona: AiAgentPersona) {
    GENERATE_MELODY("Buat Melodi", AiAgentPersona.MELODY_ARCHITECT),
    CHORD_PROGRESSION("Progresi Akor", AiAgentPersona.HARMONY_THEORIST),
    DRUM_GROOVE("Pola Drum", AiAgentPersona.DRUM_DESIGNER),
    HARMONIZE_EXISTING("Harmonisasi Track", AiAgentPersona.HARMONY_THEORIST),
    EDIT_SELECTED("Edit / Rapikan Nada", AiAgentPersona.MIDI_POLISH_EDITOR),
}

enum class TranscriptionSourceMode(val label: String) {
    LOCAL_AUDIO("File MP3 / Audio / Video Lokal"),
    YOUTUBE_URL("Tautan Video YouTube"),
}

enum class TargetStemOption(val label: String, val roleFilter: StemRole?) {
    ALL_INSTRUMENTS("Semua Instrumen (Multi-Track)", null),
    DRUMS_ONLY("Drum Saja", StemRole.DRUMS),
    BASS_ONLY("Bass Saja", StemRole.BASS),
    MELODY_ONLY("Melodi Utama Saja", StemRole.MELODY),
    CHORDS_ONLY("Akor & Harmoni Saja", StemRole.CHORDS),
}

data class AiGeneratedNote(
    val pitch: Int,
    val startBeat: Double,
    val durationBeats: Double,
    val velocity: Int,
)

data class AiGeneratedStem(
    val stemRole: StemRole,
    val trackName: String,
    val suggestedEngine: SynthEngineType,
    val midiChannel: Int,
    val notes: List<AiGeneratedNote>,
)

data class AiGenerationResult(
    val summary: String,
    val detectedBpm: Int?,
    val detectedKey: String?,
    val agentUsedLabel: String,
    val providerModelLabel: String,
    val stems: List<AiGeneratedStem>,
)

sealed interface AiOperationState {
    data object Idle : AiOperationState
    data class Loading(val stageLabel: String) : AiOperationState
    data class PreviewReady(val result: AiGenerationResult) : AiOperationState
    data class Error(val message: String) : AiOperationState
}
