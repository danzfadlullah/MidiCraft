package com.example.data.local

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.audio.LoadedSoundFont
import com.example.audio.SoundFontParser
import com.example.model.SoundFontLibraryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class SoundFontLibraryRepository(
    context: Context,
    private val dao: MidiProjectDao,
) {
    private val storageDir = File(context.applicationContext.filesDir, "soundfonts").apply {
        if (!exists()) mkdirs()
    }

    private val memoryCache = ConcurrentHashMap<String, LoadedSoundFont>()

    fun observeLibrary(): Flow<List<SoundFontLibraryEntry>> {
        return dao.observeSoundFonts().map { rows -> rows.map { it.toDomain() } }
    }

    suspend fun getAllEntries(): List<SoundFontLibraryEntry> = withContext(Dispatchers.IO) {
        dao.getSoundFonts().map { it.toDomain() }
    }

    suspend fun importFromUri(
        uri: Uri,
        contentResolver: ContentResolver,
    ): Pair<SoundFontLibraryEntry, LoadedSoundFont> = withContext(Dispatchers.IO) {
        val rawName = resolveFileName(uri, contentResolver)
        val fileName = if (rawName.endsWith(".sf2", ignoreCase = true)) rawName else "$rawName.sf2"
        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Tidak dapat membuka file SoundFont (.sf2) yang dipilih.")
        importFromBytes(bytes, fileName)
    }

    suspend fun importFromBytes(
        bytes: ByteArray,
        fileName: String,
    ): Pair<SoundFontLibraryEntry, LoadedSoundFont> = withContext(Dispatchers.IO) {
        val normalizedName = if (fileName.endsWith(".sf2", ignoreCase = true)) fileName else "$fileName.sf2"
        val loaded = SoundFontParser.parse(bytes, normalizedName)
        val id = UUID.randomUUID().toString()
        val localFileName = "$id.sf2"
        val targetFile = File(storageDir, localFileName)

        try {
            if (!storageDir.exists()) storageDir.mkdirs()
            targetFile.writeBytes(bytes)
            val banks = loaded.presets.map { it.bank }.distinct().sorted()
            val banksSummary = if (banks.isEmpty()) {
                "Tidak ada bank"
            } else {
                banks.joinToString(", ") { b -> if (b == 128) "128 (Drum)" else "$b" }
            }
            val displayName = normalizedName.substringBeforeLast('.').ifBlank { loaded.bankName }
            val entry = SoundFontLibraryEntry(
                id = id,
                displayName = displayName,
                originalFileName = normalizedName,
                bankName = loaded.bankName,
                localFileName = localFileName,
                fileSizeBytes = bytes.size.toLong(),
                presetCount = loaded.presets.size,
                banksSummary = banksSummary,
                addedAtMillis = System.currentTimeMillis(),
            )
            dao.upsertSoundFont(entry.toEntity())
            memoryCache[entry.id] = loaded
            entry to loaded
        } catch (e: Exception) {
            targetFile.delete()
            throw e
        }
    }

    suspend fun loadSoundFont(entry: SoundFontLibraryEntry): LoadedSoundFont? = withContext(Dispatchers.IO) {
        memoryCache[entry.id]?.let { return@withContext it }
        val file = File(storageDir, entry.localFileName)
        if (!file.exists()) return@withContext null
        runCatching {
            val loaded = SoundFontParser.parseFile(file, entry.originalFileName)
            memoryCache[entry.id] = loaded
            loaded
        }.getOrNull()
    }

    suspend fun findAndLoadForTrack(
        sf2LibraryId: String?,
        sf2FileName: String?,
    ): Pair<SoundFontLibraryEntry, LoadedSoundFont>? = withContext(Dispatchers.IO) {
        val entries = dao.getSoundFonts().map { it.toDomain() }
        val entry = when {
            !sf2LibraryId.isNullOrBlank() -> entries.firstOrNull { it.id == sf2LibraryId }
            !sf2FileName.isNullOrBlank() -> entries.firstOrNull {
                it.originalFileName.equals(sf2FileName, ignoreCase = true) ||
                    it.displayName.equals(sf2FileName.substringBeforeLast('.'), ignoreCase = true)
            }
            else -> null
        } ?: return@withContext null

        val loaded = loadSoundFont(entry) ?: return@withContext null
        entry to loaded
    }

    suspend fun renameEntry(id: String, newDisplayName: String) = withContext(Dispatchers.IO) {
        val cleaned = newDisplayName.trim()
        if (cleaned.isNotEmpty()) {
            dao.renameSoundFont(id, cleaned)
        }
    }

    suspend fun deleteEntry(id: String) = withContext(Dispatchers.IO) {
        val entity = dao.getSoundFontById(id)
        dao.deleteSoundFontById(id)
        memoryCache.remove(id)
        if (entity != null) {
            File(storageDir, entity.localFileName).delete()
        }
    }

    private fun resolveFileName(uri: Uri, contentResolver: ContentResolver): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val value = cursor.getString(idx)
                    if (!value.isNullOrBlank()) return value
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "soundfont.sf2" } ?: "soundfont.sf2"
    }
}
