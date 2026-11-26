package com.example.viewmodel

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.PolyphonicSynthEngine
import com.example.audio.Sf2Preset
import com.example.data.local.MidiProjectRepository
import com.example.data.local.ProjectSummary
import com.example.data.local.SoundFontLibraryRepository
import com.example.midi.SmfCodec
import com.example.model.SoundFontLibraryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ProjectListViewModel(
    private val repository: MidiProjectRepository,
    private val soundFontRepository: SoundFontLibraryRepository,
    private val synthEngine: PolyphonicSynthEngine,
) : ViewModel() {

    val projects: StateFlow<List<ProjectSummary>> = repository.observeProjectSummaries()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    val soundFonts: StateFlow<List<SoundFontLibraryEntry>> = soundFontRepository.observeLibrary()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    private val _presetsBySoundFontId = MutableStateFlow<Map<String, List<Sf2Preset>>>(emptyMap())
    val presetsBySoundFontId: StateFlow<Map<String, List<Sf2Preset>>> = _presetsBySoundFontId.asStateFlow()

    private val _isImportingSf2 = MutableStateFlow(false)
    val isImportingSf2: StateFlow<Boolean> = _isImportingSf2.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.seedStarterProjectIfEmpty()
        }
    }

    fun createNewProject(title: String, bpm: Int, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val cleanTitle = title.trim().ifBlank { "Komposisi Baru" }
            val id = repository.createEmptyProject(cleanTitle, bpm.coerceIn(40, 240))
            onCreated(id)
        }
    }

    fun importMidiFile(
        uri: Uri,
        contentResolver: ContentResolver,
        onImported: (String) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val fileName = resolveFileName(uri, contentResolver)
                    .substringBeforeLast('.')
                    .ifBlank { "MIDI Impor" }
                val bundle = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use { stream ->
                        SmfCodec.readSmf(stream, fallbackTitle = fileName)
                    } ?: throw IllegalStateException("Tidak dapat membuka file MIDI yang dipilih.")
                }
                repository.saveFullProject(
                    project = bundle.project,
                    tracks = bundle.tracks,
                    notes = bundle.notes,
                    pitchBendEvents = bundle.pitchBendEvents,
                )
                _statusMessage.value = "Berhasil mengimpor '${bundle.project.title}' (${bundle.tracks.size} track)."
                onImported(bundle.project.id)
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Gagal membaca file .mid."
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            _statusMessage.value = "Proyek dihapus."
        }
    }

    // --- SoundFont (.sf2) Library Manager ---
    fun importSoundFont(uri: Uri, contentResolver: ContentResolver, onImported: (SoundFontLibraryEntry) -> Unit = {}) {
        viewModelScope.launch {
            _isImportingSf2.value = true
            try {
                val (entry, loaded) = soundFontRepository.importFromUri(uri, contentResolver)
                _presetsBySoundFontId.value = _presetsBySoundFontId.value + (entry.id to loaded.presets)
                _statusMessage.value = "SoundFont '${entry.displayName}' disimpan (${entry.presetCount} preset)."
                onImported(entry)
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Gagal mengimpor file SoundFont (.sf2)."
            } finally {
                _isImportingSf2.value = false
            }
        }
    }

    fun loadSoundFontPresets(entry: SoundFontLibraryEntry) {
        if (_presetsBySoundFontId.value.containsKey(entry.id)) return
        viewModelScope.launch {
            val loaded = soundFontRepository.loadSoundFont(entry)
            if (loaded != null) {
                _presetsBySoundFontId.value = _presetsBySoundFontId.value + (entry.id to loaded.presets)
            }
        }
    }

    fun auditionSoundFontPreset(entry: SoundFontLibraryEntry, preset: Sf2Preset, pitches: List<Int>) {
        viewModelScope.launch {
            val loaded = soundFontRepository.loadSoundFont(entry) ?: return@launch
            if (!_presetsBySoundFontId.value.containsKey(entry.id)) {
                _presetsBySoundFontId.value = _presetsBySoundFontId.value + (entry.id to loaded.presets)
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
            _statusMessage.value = "Nama SoundFont diperbarui."
        }
    }

    fun deleteSoundFont(id: String) {
        viewModelScope.launch {
            soundFontRepository.deleteEntry(id)
            _presetsBySoundFontId.value = _presetsBySoundFontId.value - id
            _statusMessage.value = "File SoundFont (.sf2) dihapus dari pustaka."
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun resolveFileName(uri: Uri, contentResolver: ContentResolver): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx) ?: "imported.mid"
            }
        }
        return uri.lastPathSegment ?: "imported.mid"
    }

    class Factory(
        private val repository: MidiProjectRepository,
        private val soundFontRepository: SoundFontLibraryRepository,
        private val synthEngine: PolyphonicSynthEngine,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProjectListViewModel(repository, soundFontRepository, synthEngine) as T
        }
    }
}
