package com.example.ai

import android.util.Log
import com.example.model.AiComposeAction
import com.example.model.AiGenerationResult
import com.example.model.AiProviderSettings
import com.example.model.AiProviderType
import com.example.model.MidiNote
import com.example.model.MidiProject
import com.example.model.MidiTrack
import com.example.model.TargetStemOption
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "AiMusicAgentRepo"
private const val AI_TIMEOUT_MS = 60_000L

class AiMusicAgentRepository(
    private val youTubeOEmbedService: YouTubeOEmbedService = YouTubeOEmbedService(),
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build(),
) {

    suspend fun composeOrEdit(
        settings: AiProviderSettings,
        action: AiComposeAction,
        project: MidiProject,
        activeTrack: MidiTrack,
        existingTrackNotes: List<MidiNote>,
        musicalKey: String,
        genre: String,
        bars: Int,
        userPrompt: String,
    ): AiGenerationResult {
        val ppqn = project.ppqn.toDouble()
        val notesContext = existingTrackNotes.take(48).joinToString(", ") { n ->
            val beat = String.format("%.2f", n.startTick / ppqn)
            val dur = String.format("%.2f", n.durationTicks / ppqn)
            "{pitch:${n.pitch},beat:$beat,dur:$dur,vel:${n.velocity}}"
        }

        val prompt = buildString {
            appendLine("Task: ${action.label}")
            appendLine("Project BPM: ${project.bpm}, Time Signature: ${project.timeSigNumerator}/${project.timeSigDenominator}")
            appendLine("Target Bars: $bars (total beats: ${bars * project.timeSigNumerator})")
            appendLine("Musical Key / Scale: $musicalKey")
            appendLine("Genre / Style: $genre")
            appendLine("Active Track Name: ${activeTrack.name}, StemRole: ${activeTrack.stemRole.name}, MIDI Channel: ${activeTrack.midiChannel}")
            if (notesContext.isNotBlank()) {
                appendLine("Existing Track Notes (sample): [$notesContext]")
            }
            if (userPrompt.isNotBlank()) {
                appendLine("User Instructions: $userPrompt")
            }
            appendLine("Produce exactly 1 stem matching the task unless harmonizing, ensuring startBeat stays within [0.0, ${bars * project.timeSigNumerator.toDouble()}).")
        }

        return executeTextGeneration(settings, prompt)
    }

    suspend fun transcribeLocalMedia(
        settings: AiProviderSettings,
        mediaBytes: ByteArray,
        mimeType: String,
        fileName: String,
        targetStem: TargetStemOption,
        project: MidiProject,
        extraNotes: String,
    ): AiGenerationResult {
        require(mediaBytes.size <= 20 * 1024 * 1024) {
            "Ukuran file melebihi batas 20 MB untuk analisis AI langsung. Gunakan klip audio yang lebih pendek atau terkompresi."
        }
        require(settings.selectedProvider == AiProviderType.GEMINI_FIREBASE) {
            "Transkripsi gelombang audio langsung (MP3/WAV/MP4) membutuhkan penyedia multimodal Gemini (Firebase AI Logic). Silakan pilih Gemini pada pemilih AI Agent."
        }

        val stemRule = when (targetStem) {
            TargetStemOption.ALL_INSTRUMENTS -> "Transcribe ALL audible instruments separated into distinct stems (DRUMS, BASS, CHORDS, MELODY)."
            TargetStemOption.DRUMS_ONLY -> "Transcribe ONLY the drum & percussion groove into 1 stem with stemRole=DRUMS using GM drum pitches (36 Kick, 38 Snare, 42 Closed Hat, 46 Open Hat, 49 Crash)."
            TargetStemOption.BASS_ONLY -> "Transcribe ONLY the bassline into 1 stem with stemRole=BASS."
            TargetStemOption.MELODY_ONLY -> "Transcribe ONLY the lead vocal/instrument melody into 1 stem with stemRole=MELODY."
            TargetStemOption.CHORDS_ONLY -> "Transcribe ONLY the harmonic chord progression/keys into 1 stem with stemRole=CHORDS."
        }

        val prompt = buildString {
            appendLine("Analyze this audio/video file ('$fileName') carefully.")
            appendLine("Detect its true BPM and musical key, then transcribe up to 8 bars of MIDI notes.")
            appendLine("Time Signature reference: ${project.timeSigNumerator}/${project.timeSigDenominator}.")
            appendLine(stemRule)
            if (extraNotes.isNotBlank()) {
                appendLine("Additional user focus: $extraNotes")
            }
        }

        val model = createGeminiModel(settings)
        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                model.generateContent(
                    content {
                        inlineData(mediaBytes, mimeType)
                        text(prompt)
                    },
                )
            }
            val rawJson = response.text ?: throw IllegalStateException("Model Gemini mengembalikan respon kosong.")
            AiMidiJsonMapper.parseDirectJson(
                rawJson = rawJson,
                agentUsedLabel = settings.selectedPersona.displayName,
                providerModelLabel = "Gemini • ${settings.activeModelLabel()}",
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Audio transcription timed out", e)
            throw IllegalStateException("Transkripsi audio melebihi batas waktu 60 detik. Coba klip yang lebih ringkas.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Audio transcription failed", e)
            throw IllegalStateException(e.localizedMessage ?: "Transkripsi audio gagal.", e)
        }
    }

    suspend fun transcribeFromYouTubeReference(
        settings: AiProviderSettings,
        youtubeUrl: String,
        targetStem: TargetStemOption,
        project: MidiProject,
        extraNotes: String,
    ): AiGenerationResult {
        val meta = youTubeOEmbedService.fetchMetadata(youtubeUrl)
        val stemRule = when (targetStem) {
            TargetStemOption.ALL_INSTRUMENTS -> "Reconstruct a multi-track MIDI arrangement with distinct DRUMS, BASS, CHORDS, and MELODY stems capturing the signature groove, chords, and hook."
            TargetStemOption.DRUMS_ONLY -> "Reconstruct ONLY the signature DRUMS stem (channel 9 GM pitches: 36 Kick, 38 Snare, 42 Closed Hat, 46 Open Hat, 49 Crash)."
            TargetStemOption.BASS_ONLY -> "Reconstruct ONLY the BASS stem groove and root movement."
            TargetStemOption.MELODY_ONLY -> "Reconstruct ONLY the main MELODY / vocal hook stem."
            TargetStemOption.CHORDS_ONLY -> "Reconstruct ONLY the CHORDS / harmonic progression stem."
        }

        val prompt = buildString {
            appendLine("Reference Track from YouTube oEmbed Metadata:")
            appendLine("- Title: \"${meta.title}\"")
            appendLine("- Artist / Channel: \"${meta.authorName}\"")
            appendLine("- URL: ${meta.url}")
            appendLine("Estimate the authentic BPM, key, and 4-8 bar MIDI arrangement inspired by this song's musical style and structure.")
            appendLine("Reference Time Signature: ${project.timeSigNumerator}/${project.timeSigDenominator}")
            appendLine(stemRule)
            if (extraNotes.isNotBlank()) {
                appendLine("User notes: $extraNotes")
            }
            appendLine("In summary, clearly note in Indonesian that this was generated from the YouTube reference '${meta.title}' by ${meta.authorName}.")
        }

        return executeTextGeneration(settings, prompt)
    }

    private suspend fun executeTextGeneration(
        settings: AiProviderSettings,
        prompt: String,
    ): AiGenerationResult {
        return try {
            when (settings.selectedProvider) {
                AiProviderType.GEMINI_FIREBASE -> {
                    val model = createGeminiModel(settings)
                    val response = withTimeout(AI_TIMEOUT_MS) {
                        model.generateContent(prompt)
                    }
                    val rawJson = response.text ?: throw IllegalStateException("Model Gemini mengembalikan respon kosong.")
                    AiMidiJsonMapper.parseDirectJson(
                        rawJson = rawJson,
                        agentUsedLabel = settings.selectedPersona.displayName,
                        providerModelLabel = "Gemini • ${settings.activeModelLabel()}",
                    )
                }
                AiProviderType.OPENAI -> callOpenAiCompatible(
                    endpointUrl = "https://api.openai.com/v1/chat/completions",
                    apiKey = settings.openAiApiKey,
                    modelId = settings.selectedModelId,
                    personaInstruction = settings.selectedPersona.systemInstruction,
                    prompt = prompt,
                    useJsonObjectFormat = true,
                    agentLabel = settings.selectedPersona.displayName,
                    providerLabel = "OpenAI • ${settings.activeModelLabel()}",
                )
                AiProviderType.OPENAI_COMPATIBLE -> callOpenAiCompatible(
                    endpointUrl = settings.customBaseUrl.trimEnd('/') + "/chat/completions",
                    apiKey = settings.customApiKey,
                    modelId = settings.customModelName,
                    personaInstruction = settings.selectedPersona.systemInstruction,
                    prompt = prompt,
                    useJsonObjectFormat = false,
                    agentLabel = settings.selectedPersona.displayName,
                    providerLabel = "Custom • ${settings.customModelName}",
                )
                AiProviderType.CLAUDE -> callAnthropicClaude(
                    apiKey = settings.claudeApiKey,
                    modelId = settings.selectedModelId,
                    personaInstruction = settings.selectedPersona.systemInstruction,
                    prompt = prompt,
                    agentLabel = settings.selectedPersona.displayName,
                    providerLabel = "Claude • ${settings.activeModelLabel()}",
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI generation timed out", e)
            throw IllegalStateException("Permintaan AI melebihi batas waktu 60 detik. Silakan coba lagi.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI generation failed", e)
            throw IllegalStateException(e.localizedMessage ?: "Permintaan AI gagal.", e)
        }
    }

    private fun createGeminiModel(settings: AiProviderSettings) =
        Firebase.ai.generativeModel(
            modelName = settings.selectedModelId,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = AiMidiJsonMapper.midiResponseSchema
            },
            systemInstruction = content {
                text(settings.selectedPersona.systemInstruction)
            },
        )

    private suspend fun callOpenAiCompatible(
        endpointUrl: String,
        apiKey: String,
        modelId: String,
        personaInstruction: String,
        prompt: String,
        useJsonObjectFormat: Boolean,
        agentLabel: String,
        providerLabel: String,
    ): AiGenerationResult = withContext(Dispatchers.IO) {
        if (endpointUrl.contains("api.openai.com") && apiKey.isBlank()) {
            throw IllegalStateException("API key OpenAI belum diisi. Ketuk ikon Pengaturan di header AI Agent untuk memasukkannya.")
        }

        val bodyJson = JSONObject().apply {
            put("model", modelId)
            if (useJsonObjectFormat) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
            put(
                "messages",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "system")
                            put("content", "$personaInstruction\n\n${AiMidiJsonMapper.JSON_CONTRACT_INSTRUCTIONS}")
                        },
                    )
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put("content", prompt)
                        },
                    )
                },
            )
        }

        val reqBuilder = Request.Builder()
            .url(endpointUrl)
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .addHeader("Content-Type", "application/json")

        if (apiKey.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $apiKey")
        }

        withTimeout(AI_TIMEOUT_MS) {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    throw IllegalStateException("Error penyedia AI (HTTP ${resp.code}): ${errMsg ?: rawBody.take(180)}")
                }
                val contentText = JSONObject(rawBody)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                AiMidiJsonMapper.parseFlexibleJson(contentText, agentLabel, providerLabel)
            }
        }
    }

    private suspend fun callAnthropicClaude(
        apiKey: String,
        modelId: String,
        personaInstruction: String,
        prompt: String,
        agentLabel: String,
        providerLabel: String,
    ): AiGenerationResult = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) {
            "API key Anthropic Claude belum diisi. Ketuk ikon Pengaturan di header AI Agent untuk memasukkannya."
        }

        val bodyJson = JSONObject().apply {
            put("model", modelId)
            put("max_tokens", 4096)
            put("system", "$personaInstruction\n\n${AiMidiJsonMapper.JSON_CONTRACT_INSTRUCTIONS}")
            put(
                "messages",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put("content", prompt)
                        },
                    )
                },
            )
        }

        val request = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .addHeader("Content-Type", "application/json")
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .build()

        withTimeout(AI_TIMEOUT_MS) {
            httpClient.newCall(request).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    throw IllegalStateException("Error Claude (HTTP ${resp.code}): ${errMsg ?: rawBody.take(180)}")
                }
                val contentArr = JSONObject(rawBody).getJSONArray("content")
                val text = (0 until contentArr.length())
                    .map { contentArr.getJSONObject(it) }
                    .firstOrNull { it.optString("type") == "text" }
                    ?.optString("text")
                    ?: throw IllegalStateException("Respon Claude tidak mengandung teks.")
                AiMidiJsonMapper.parseFlexibleJson(text, agentLabel, providerLabel)
            }
        }
    }
}
