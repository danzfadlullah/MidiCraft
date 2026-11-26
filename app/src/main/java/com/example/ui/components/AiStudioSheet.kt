package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.AiAgentPersona
import com.example.model.AiComposeAction
import com.example.model.AiGenerationResult
import com.example.model.AiModelCatalog
import com.example.model.AiOperationState
import com.example.model.AiProviderSettings
import com.example.model.AiProviderType
import com.example.model.TargetStemOption
import com.example.model.TranscriptionSourceMode
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.GridLine
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCrimsonMuted
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RackCard
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackAmber
import com.example.ui.theme.TrackEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiStudioContent(
    aiSettings: AiProviderSettings,
    aiState: AiOperationState,
    activeTrackName: String,
    selectedNotesCount: Int,
    onSelectPersona: (AiAgentPersona) -> Unit,
    onSelectProviderAndModel: (AiProviderType, String) -> Unit,
    onSaveCredentials: (
        openAiKey: String,
        claudeKey: String,
        customBaseUrl: String,
        customApiKey: String,
        customModelName: String,
    ) -> Unit,
    onRunCompose: (action: AiComposeAction, key: String, genre: String, bars: Int, prompt: String) -> Unit,
    onPickLocalAudioForTranscription: (targetStem: TargetStemOption, extraNotes: String) -> Unit,
    onRunYouTubeTranscription: (url: String, targetStem: TargetStemOption, extraNotes: String) -> Unit,
    onApplyResult: (
        result: AiGenerationResult,
        replaceActiveTrackNotes: Boolean,
        insertIntoActiveTrackOnly: Boolean,
        adoptDetectedBpm: Boolean,
    ) -> Unit,
    onDismissErrorOrPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var showCredentialsDialog by remember { mutableStateOf(false) }
    var showModelMenu by remember { mutableStateOf(false) }

    // Compose tab state
    var selectedAction by remember { mutableStateOf(AiComposeAction.GENERATE_MELODY) }
    var musicalKey by remember { mutableStateOf("C Minor") }
    var genre by remember { mutableStateOf("Synthwave / Electronic") }
    var bars by remember { mutableIntStateOf(4) }
    var composePrompt by remember { mutableStateOf("") }

    // Transcription tab state
    var sourceMode by remember { mutableStateOf(TranscriptionSourceMode.LOCAL_AUDIO) }
    var targetStem by remember { mutableStateOf(TargetStemOption.ALL_INSTRUMENTS) }
    var youtubeUrl by remember { mutableStateOf("") }
    var transcriptionNotes by remember { mutableStateOf("") }

    // Apply options
    var replaceActiveNotes by remember { mutableStateOf(false) }
    var adoptDetectedBpm by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // --- HEADER: QUICK AI AGENTS & PROVIDER/MODEL SELECTOR ---
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(RackCard)
                .border(1.dp, NeonViolet.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Psychology, contentDescription = null, tint = NeonViolet)
                    Column {
                        Text("Pemilih Cepat AI Agents", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            aiSettings.selectedPersona.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
                IconButton(
                    onClick = { showCredentialsDialog = true },
                    modifier = Modifier.testTag("ai_provider_settings_button"),
                ) {
                    Icon(Icons.Default.Settings, contentDescription = "Konfigurasi Kunci & Endpoint AI", tint = NeonCyan)
                }
            }

            // Persona Agent Chips
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AiAgentPersona.entries.forEach { persona ->
                    val selected = aiSettings.selectedPersona == persona
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPersona(persona) },
                        label = { Text("${persona.displayName} (${persona.badge})") },
                        modifier = Modifier.testTag("agent_persona_${persona.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonViolet.copy(alpha = 0.25f),
                            selectedLabelColor = NeonViolet,
                        ),
                    )
                }
            }

            // Provider Selector Row (Gemini + OpenAI + Claude + Custom/Ollama)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AiProviderType.entries.forEach { provider ->
                    val selected = aiSettings.selectedProvider == provider
                    val ready = aiSettings.isProviderConfigured(provider)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onSelectProviderAndModel(provider, AiModelCatalog.defaultModelFor(provider))
                        },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(provider.shortLabel)
                                if (provider != AiProviderType.GEMINI_FIREBASE) {
                                    Text(
                                        text = if (ready) "•Siap" else "•Atur",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ready) TrackEmerald else TrackAmber,
                                    )
                                }
                            }
                        },
                        modifier = Modifier.testTag("ai_provider_${provider.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonCyan.copy(alpha = 0.2f),
                            selectedLabelColor = NeonCyan,
                        ),
                    )
                }
            }

            // Active Model Dropdown + Optional Key Prompt
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box {
                    OutlinedButton(
                        onClick = { showModelMenu = true },
                        modifier = Modifier.testTag("ai_model_selector_button"),
                    ) {
                        Text("Model: ${aiSettings.activeModelLabel()}", style = MaterialTheme.typography.labelLarge)
                    }
                    DropdownMenu(
                        expanded = showModelMenu,
                        onDismissRequest = { showModelMenu = false },
                    ) {
                        val models = AiModelCatalog.modelsByProvider[aiSettings.selectedProvider].orEmpty()
                        models.forEach { modelOpt ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(modelOpt.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(modelOpt.note, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                },
                                onClick = {
                                    onSelectProviderAndModel(aiSettings.selectedProvider, modelOpt.id)
                                    showModelMenu = false
                                },
                            )
                        }
                        if (aiSettings.selectedProvider != AiProviderType.GEMINI_FIREBASE) {
                            DropdownMenuItem(
                                text = { Text("Atur API Key / Endpoint...", color = NeonCyan) },
                                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null, tint = NeonCyan) },
                                onClick = {
                                    showModelMenu = false
                                    showCredentialsDialog = true
                                },
                            )
                        }
                    }
                }

                if (!aiSettings.isProviderConfigured()) {
                    TextButton(onClick = { showCredentialsDialog = true }) {
                        Text("Isi API Key / URL", color = TrackAmber)
                    }
                }
            }
        }

        // --- TABS: COMPOSE & EDIT vs AUDIO / YOUTUBE TRANSCRIPTION ---
        TabRow(
            selectedTabIndex = activeTab,
            containerColor = SlatePanel,
            contentColor = NeonCyan,
        ) {
            Tab(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                text = { Text("Komposer & Edit") },
                modifier = Modifier.testTag("ai_tab_compose"),
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                text = { Text("Transkripsi MP3 / YouTube") },
                modifier = Modifier.testTag("ai_tab_transcribe"),
            )
        }

        if (activeTab == 0) {
            // Compose & Edit Tab
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Track Aktif: $activeTrackName" + if (selectedNotesCount > 0) " ($selectedNotesCount nada terpilih)" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonCyan,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AiComposeAction.entries.forEach { action ->
                        FilterChip(
                            selected = selectedAction == action,
                            onClick = {
                                selectedAction = action
                                onSelectPersona(action.defaultPersona)
                            },
                            label = { Text(action.label) },
                            modifier = Modifier.testTag("ai_action_${action.name.lowercase()}"),
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = musicalKey,
                        onValueChange = { musicalKey = it },
                        label = { Text("Kunci / Skala") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = genre,
                        onValueChange = { genre = it },
                        label = { Text("Genre / Gaya") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Panjang:", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    listOf(2, 4, 8).forEach { b ->
                        FilterChip(
                            selected = bars == b,
                            onClick = { bars = b },
                            label = { Text("$b Bar") },
                        )
                    }
                }

                OutlinedTextField(
                    value = composePrompt,
                    onValueChange = { composePrompt = it },
                    label = { Text("Instruksi Tambahan (opsional)") },
                    placeholder = { Text("Mis. buat arpeggio cepat bergaya Daft Punk atau variasi ghost note snare...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("ai_compose_prompt_input"),
                )

                Button(
                    onClick = { onRunCompose(selectedAction, musicalKey, genre, bars, composePrompt) },
                    enabled = aiState !is AiOperationState.Loading,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_ai_compose_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonViolet, contentColor = Color.White),
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Jalankan ${aiSettings.selectedPersona.displayName}")
                }
            }
        } else {
            // Audio MP3 / YouTube Stem Transcription Tab
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TranscriptionSourceMode.entries.forEach { mode ->
                        FilterChip(
                            selected = sourceMode == mode,
                            onClick = { sourceMode = mode },
                            label = { Text(mode.label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (mode == TranscriptionSourceMode.LOCAL_AUDIO) Icons.Default.AudioFile else Icons.Default.VideoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text("Target Stem Instrumen:", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TargetStemOption.entries.forEach { stem ->
                        FilterChip(
                            selected = targetStem == stem,
                            onClick = { targetStem = stem },
                            label = { Text(stem.label) },
                            modifier = Modifier.testTag("stem_option_${stem.name.lowercase()}"),
                        )
                    }
                }

                OutlinedTextField(
                    value = transcriptionNotes,
                    onValueChange = { transcriptionNotes = it },
                    label = { Text("Fokus Tambahan (opsional)") },
                    placeholder = { Text("Mis. fokus pada pola kick & hi-hat 16-beat atau bagian reff...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (sourceMode == TranscriptionSourceMode.LOCAL_AUDIO) {
                    if (aiSettings.selectedProvider != AiProviderType.GEMINI_FIREBASE) {
                        Text(
                            "Catatan: Transkripsi gelombang suara MP3/WAV/MP4 langsung membutuhkan penyedia multimodal Gemini (Firebase AI Logic). Ketuk 'Gemini' di atas untuk menganalisis audio lokal.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TrackAmber,
                        )
                    }
                    Button(
                        onClick = { onPickLocalAudioForTranscription(targetStem, transcriptionNotes) },
                        enabled = aiState !is AiOperationState.Loading,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_audio_transcribe_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianBg),
                    ) {
                        Icon(Icons.Default.AudioFile, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Pilih File MP3 / WAV / MP4 (< 20 MB)")
                    }
                } else {
                    Text(
                        "Mode Tautan YouTube mengambil judul & kreator resmi via YouTube oEmbed untuk menyusun rekonstruksi stem MIDI. Untuk transkripsi audio eksak, unggah file MP3 lokal.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    OutlinedTextField(
                        value = youtubeUrl,
                        onValueChange = { youtubeUrl = it },
                        label = { Text("URL Video YouTube") },
                        placeholder = { Text("https://www.youtube.com/watch?v=...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("youtube_url_input"),
                    )
                    Button(
                        onClick = { onRunYouTubeTranscription(youtubeUrl, targetStem, transcriptionNotes) },
                        enabled = aiState !is AiOperationState.Loading && youtubeUrl.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_youtube_transcribe_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonViolet, contentColor = Color.White),
                    ) {
                        Icon(Icons.Default.VideoLibrary, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Analisis Referensi YouTube")
                    }
                }
            }
        }

        HorizontalDivider(color = GridLine)

        // --- AI OPERATION STATE FEEDBACK & PREVIEW ---
        when (aiState) {
            is AiOperationState.Idle -> Unit
            is AiOperationState.Loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SlatePanel)
                        .border(1.dp, NeonViolet, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = NeonViolet, strokeWidth = 2.5.dp)
                    Text(aiState.stageLabel, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
            }
            is AiOperationState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NeonCrimsonMuted)
                        .border(1.dp, NeonCrimson, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = NeonCrimson)
                        Text("Gagal Memproses AI", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                    Text(aiState.message, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFD9DF))
                    TextButton(onClick = onDismissErrorOrPreview) {
                        Text("Tutup", color = Color.White)
                    }
                }
            }
            is AiOperationState.PreviewReady -> {
                val res = aiState.result
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ElevatedCard)
                        .border(1.dp, TrackEmerald, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Pratinjau Hasil AI Siap", style = MaterialTheme.typography.titleMedium, color = TrackEmerald)
                        IconButton(onClick = onDismissErrorOrPreview) {
                            Icon(Icons.Default.Close, contentDescription = "Batal", tint = TextSecondary)
                        }
                    }

                    Text(res.summary, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Text(
                        buildString {
                            append("Agent: ${res.agentUsedLabel} • ${res.providerModelLabel}")
                            res.detectedBpm?.let { append(" • $it BPM") }
                            res.detectedKey?.let { append(" • $it") }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan,
                    )

                    res.stems.forEach { stem ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(SlatePanel)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = NeonViolet, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(stem.trackName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text("${stem.stemRole.displayName} • ${stem.suggestedEngine.displayName}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                            }
                            Text("${stem.notes.size} nada", style = MaterialTheme.typography.labelMedium, color = TrackEmerald)
                        }
                    }

                    if (res.stems.size == 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Ganti nada track aktif yang ada", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Switch(checked = replaceActiveNotes, onCheckedChange = { replaceActiveNotes = it })
                        }
                    }
                    if (res.detectedBpm != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Terapkan BPM terdeteksi (${res.detectedBpm} BPM)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Switch(checked = adoptDetectedBpm, onCheckedChange = { adoptDetectedBpm = it })
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (res.stems.size > 1) {
                            Button(
                                onClick = { onApplyResult(res, false, false, adoptDetectedBpm) },
                                modifier = Modifier.weight(1f).testTag("apply_ai_multitrack_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = TrackEmerald, contentColor = ObsidianBg),
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Buat ${res.stems.size} Track Baru")
                            }
                        } else {
                            Button(
                                onClick = { onApplyResult(res, replaceActiveNotes, true, adoptDetectedBpm) },
                                modifier = Modifier.weight(1f).testTag("apply_ai_singletrack_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = TrackEmerald, contentColor = ObsidianBg),
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Terapkan ke Track Aktif")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCredentialsDialog) {
        AiCredentialsDialog(
            settings = aiSettings,
            onDismiss = { showCredentialsDialog = false },
            onSave = { oai, claude, url, cKey, cModel ->
                onSaveCredentials(oai, claude, url, cKey, cModel)
                showCredentialsDialog = false
            },
        )
    }
}

@Composable
private fun AiCredentialsDialog(
    settings: AiProviderSettings,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit,
) {
    var openAiKey by remember { mutableStateOf(settings.openAiApiKey) }
    var claudeKey by remember { mutableStateOf(settings.claudeApiKey) }
    var customBaseUrl by remember { mutableStateOf(settings.customBaseUrl) }
    var customApiKey by remember { mutableStateOf(settings.customApiKey) }
    var customModel by remember { mutableStateOf(settings.customModelName) }
    var showKeys by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Konfigurasi Agent Non-Gemini (Opsional)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Gemini (Firebase AI Logic) aktif otomatis tanpa API key. Isi bidang di bawah hanya jika ingin memakai OpenAI, Claude, atau server Ollama/lokal Anda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Tampilkan API Key", style = MaterialTheme.typography.bodySmall)
                    IconButton(onClick = { showKeys = !showKeys }) {
                        Icon(if (showKeys) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = "Toggle visibilitas key")
                    }
                }
                OutlinedTextField(
                    value = openAiKey,
                    onValueChange = { openAiKey = it },
                    label = { Text("OpenAI API Key (opsional)") },
                    visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = claudeKey,
                    onValueChange = { claudeKey = it },
                    label = { Text("Anthropic Claude API Key (opsional)") },
                    visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                HorizontalDivider(color = GridLine)
                Text("Endpoint OpenAI-Compatible / Ollama Lokal", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = customBaseUrl,
                    onValueChange = { customBaseUrl = it },
                    label = { Text("Base URL (mis. http://10.0.2.2:11434/v1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = customModel,
                    onValueChange = { customModel = it },
                    label = { Text("Nama Model (mis. llama3.2 / qwen2.5)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = customApiKey,
                    onValueChange = { customApiKey = it },
                    label = { Text("API Key Kustom (kosongkan untuk Ollama lokal)") },
                    visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(openAiKey, claudeKey, customBaseUrl, customApiKey, customModel) }) {
                Text("Simpan Lokal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    )
}
