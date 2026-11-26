package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiAgentPersona
import com.example.model.AiModelCatalog
import com.example.model.AiProviderSettings
import com.example.model.AiProviderType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aiPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "synthgrid_ai_prefs")

class AiPreferencesStore(private val context: Context) {

    private object Keys {
        val SELECTED_PERSONA = stringPreferencesKey("selected_persona")
        val SELECTED_PROVIDER = stringPreferencesKey("selected_provider")
        val SELECTED_MODEL_ID = stringPreferencesKey("selected_model_id")
        val OPENAI_API_KEY = stringPreferencesKey("openai_api_key")
        val CLAUDE_API_KEY = stringPreferencesKey("claude_api_key")
        val CUSTOM_BASE_URL = stringPreferencesKey("custom_base_url")
        val CUSTOM_API_KEY = stringPreferencesKey("custom_api_key")
        val CUSTOM_MODEL_NAME = stringPreferencesKey("custom_model_name")
    }

    val settingsFlow: Flow<AiProviderSettings> = context.aiPrefsDataStore.data.map { prefs ->
        val persona = prefs[Keys.SELECTED_PERSONA]
            ?.let { runCatching { AiAgentPersona.valueOf(it) }.getOrNull() }
            ?: AiAgentPersona.MELODY_ARCHITECT

        val provider = prefs[Keys.SELECTED_PROVIDER]
            ?.let { runCatching { AiProviderType.valueOf(it) }.getOrNull() }
            ?: AiProviderType.GEMINI_FIREBASE

        val modelId = prefs[Keys.SELECTED_MODEL_ID] ?: AiModelCatalog.defaultModelFor(provider)

        AiProviderSettings(
            selectedPersona = persona,
            selectedProvider = provider,
            selectedModelId = modelId,
            openAiApiKey = prefs[Keys.OPENAI_API_KEY].orEmpty(),
            claudeApiKey = prefs[Keys.CLAUDE_API_KEY].orEmpty(),
            customBaseUrl = prefs[Keys.CUSTOM_BASE_URL] ?: "http://10.0.2.2:11434/v1",
            customApiKey = prefs[Keys.CUSTOM_API_KEY].orEmpty(),
            customModelName = prefs[Keys.CUSTOM_MODEL_NAME] ?: "llama3.2",
        )
    }

    suspend fun updatePersona(persona: AiAgentPersona) {
        context.aiPrefsDataStore.edit { it[Keys.SELECTED_PERSONA] = persona.name }
    }

    suspend fun updateProviderAndModel(provider: AiProviderType, modelId: String) {
        context.aiPrefsDataStore.edit { prefs ->
            prefs[Keys.SELECTED_PROVIDER] = provider.name
            prefs[Keys.SELECTED_MODEL_ID] = modelId
        }
    }

    suspend fun updateCredentials(
        openAiKey: String,
        claudeKey: String,
        customBaseUrl: String,
        customApiKey: String,
        customModelName: String,
    ) {
        context.aiPrefsDataStore.edit { prefs ->
            prefs[Keys.OPENAI_API_KEY] = openAiKey.trim()
            prefs[Keys.CLAUDE_API_KEY] = claudeKey.trim()
            prefs[Keys.CUSTOM_BASE_URL] = customBaseUrl.trim()
            prefs[Keys.CUSTOM_API_KEY] = customApiKey.trim()
            prefs[Keys.CUSTOM_MODEL_NAME] = customModelName.trim()
        }
    }
}
