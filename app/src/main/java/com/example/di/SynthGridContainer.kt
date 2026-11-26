package com.example.di

import android.content.Context
import com.example.ai.AiMusicAgentRepository
import com.example.audio.PolyphonicSynthEngine
import com.example.data.local.MidiProjectRepository
import com.example.data.local.SoundFontLibraryRepository
import com.example.data.local.SynthGridDatabase
import com.example.data.prefs.AiPreferencesStore
import com.example.midi.MidiHardwareManager

class SynthGridContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database: SynthGridDatabase by lazy {
        SynthGridDatabase.getInstance(appContext)
    }

    val projectRepository: MidiProjectRepository by lazy {
        MidiProjectRepository(database.midiProjectDao())
    }

    val soundFontRepository: SoundFontLibraryRepository by lazy {
        SoundFontLibraryRepository(appContext, database.midiProjectDao())
    }

    val aiPreferencesStore: AiPreferencesStore by lazy {
        AiPreferencesStore(appContext)
    }

    val midiHardwareManager: MidiHardwareManager by lazy {
        MidiHardwareManager(appContext)
    }

    val synthEngine: PolyphonicSynthEngine by lazy {
        PolyphonicSynthEngine()
    }

    val aiAgentRepository: AiMusicAgentRepository by lazy {
        AiMusicAgentRepository()
    }

    fun release() {
        midiHardwareManager.release()
        synthEngine.release()
    }
}
