package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import com.example.model.DRUM_MIDI_CHANNEL
import com.example.model.MidiPitchHelper
import com.example.model.SynthEngineType
import com.example.model.SynthParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

class PolyphonicSynthEngine {

    companion object {
        const val PREVIEW_SF2_TRACK_ID = "__sf2_preview__"
        private const val SAMPLE_RATE = 44100
        const val BUFFER_FRAMES = 512
        const val MAX_VOICES = 24
        const val DELAY_BUFFER_LEN = 22050 // ~0.5s stereo delay
    }

    private enum class EnvStage { ATTACK, DECAY, SUSTAIN, RELEASE, DONE }

    private class Voice {
        var active = false
        var trackId = ""
        var pitch = 60
        var velocity = 1.0f
        var channel = 0
        var params = SynthParams()
        var pan = 0f
        var volume = 0.85f

        var freqHz = 440.0
        var phase = 0.0
        var phase2 = 0.0
        var modPhase = 0.0
        var filterState = 0.0
        var drumTime = 0.0
        var noiseSeed = Random.nextInt()

        var envStage = EnvStage.DONE
        var envLevel = 0.0
        var envReleaseStart = 0.0
        var stageSamples = 0L

        var sf2Zone: Sf2Zone? = null
        var sf2Pos = 0.0
        var sf2Step = 1.0
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val voices = Array(MAX_VOICES) { Voice() }
    private val voiceLock = Any()
    private val soundFontsByTrack = ConcurrentHashMap<String, LoadedSoundFont>()
    private val trackPitchBendSemitones = ConcurrentHashMap<String, Float>()

    private var audioJob: Job? = null
    private var audioTrack: AudioTrack? = null

    private val delayL = FloatArray(DELAY_BUFFER_LEN)
    private val delayR = FloatArray(DELAY_BUFFER_LEN)
    private var delayIdx = 0
    private var lfoPhase = 0.0

    fun start() {
        if (audioJob?.isActive == true) return
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(BUFFER_FRAMES * 4)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        runCatching { track.play() }

        audioJob = scope.launch {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
            val pcm = ShortArray(BUFFER_FRAMES * 2)
            val mixL = FloatArray(BUFFER_FRAMES)
            val mixR = FloatArray(BUFFER_FRAMES)

            while (isActive) {
                mixL.fill(0f)
                mixR.fill(0f)
                var maxDelayMix = 0f
                var maxReverbMix = 0f

                synchronized(voiceLock) {
                    for (v in voices) {
                        if (!v.active) continue
                        maxDelayMix = maxOf(maxDelayMix, v.params.delayMix)
                        maxReverbMix = maxOf(maxReverbMix, v.params.reverbMix)
                        renderVoice(v, mixL, mixR)
                    }
                }

                // Master delay / chorus shimmer + soft clipper
                for (i in 0 until BUFFER_FRAMES) {
                    lfoPhase += 2.0 * PI * 0.45 / SAMPLE_RATE
                    if (lfoPhase > 2.0 * PI) lfoPhase -= 2.0 * PI

                    val dryL = mixL[i]
                    val dryR = mixR[i]

                    val dL = delayL[delayIdx]
                    val dR = delayR[delayIdx]
                    val fb = (0.35f + maxReverbMix * 0.3f).coerceAtMost(0.65f)
                    delayL[delayIdx] = dryL + dR * fb
                    delayR[delayIdx] = dryR + dL * fb
                    delayIdx = (delayIdx + 1) % DELAY_BUFFER_LEN

                    val wetAmt = (maxDelayMix * 0.45f + maxReverbMix * 0.25f).coerceAtMost(0.6f)
                    val outL = tanh((dryL + dL * wetAmt) * 0.65).toFloat()
                    val outR = tanh((dryR + dR * wetAmt) * 0.65).toFloat()

                    pcm[i * 2] = (outL * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    pcm[i * 2 + 1] = (outR * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                }

                val written = runCatching { track.write(pcm, 0, pcm.size) }.getOrDefault(-1)
                if (written < 0) break
            }
        }
    }

    fun setTrackSoundFont(trackId: String, soundFont: LoadedSoundFont) {
        soundFontsByTrack[trackId] = soundFont
    }

    fun clearTrackSoundFont(trackId: String) {
        soundFontsByTrack.remove(trackId)
    }

    fun getSoundFontForTrack(trackId: String): LoadedSoundFont? {
        return soundFontsByTrack[trackId]
    }

    fun previewSoundFontNote(
        soundFont: LoadedSoundFont,
        bank: Int,
        program: Int,
        pitch: Int,
        velocity: Int = 108,
    ) {
        setTrackSoundFont(PREVIEW_SF2_TRACK_ID, soundFont)
        val previewParams = SynthParams(
            engineType = SynthEngineType.SOUNDFONT_SF2,
            sf2FileName = soundFont.fileName,
            sf2Bank = bank,
            sf2Program = program,
            attackMs = 6f,
            decayMs = 240f,
            sustainLevel = 0.72f,
            releaseMs = 280f,
        )
        noteOn(
            trackId = PREVIEW_SF2_TRACK_ID,
            channel = if (bank == 128) DRUM_MIDI_CHANNEL else 0,
            pitch = pitch,
            velocity = velocity,
            params = previewParams,
            volume = 0.9f,
            pan = 0f,
        )
    }

    fun noteOn(
        trackId: String,
        channel: Int,
        pitch: Int,
        velocity: Int,
        params: SynthParams,
        volume: Float = 0.85f,
        pan: Float = 0f,
    ) {
        if (audioJob?.isActive != true) start()
        synchronized(voiceLock) {
            val slot = voices.firstOrNull { !it.active }
                ?: voices.minByOrNull { it.envLevel }
                ?: voices[0]

            slot.active = true
            slot.trackId = trackId
            slot.channel = channel
            slot.pitch = pitch.coerceIn(0, 127)
            slot.velocity = (velocity.coerceIn(1, 127) / 127f)
            slot.params = params
            slot.volume = volume.coerceIn(0f, 1.2f)
            slot.pan = pan.coerceIn(-1f, 1f)
            slot.freqHz = MidiPitchHelper.midiToFrequencyHz(slot.pitch)
            slot.phase = 0.0
            slot.phase2 = 0.0
            slot.modPhase = 0.0
            slot.filterState = 0.0
            slot.drumTime = 0.0
            slot.envStage = EnvStage.ATTACK
            slot.envLevel = 0.0
            slot.stageSamples = 0L

            // Bind SoundFont zone if SF2 engine is active
            slot.sf2Zone = null
            if (params.engineType == SynthEngineType.SOUNDFONT_SF2) {
                val sf = getSoundFontForTrack(trackId)
                val preset = sf?.presets?.firstOrNull { it.bank == params.sf2Bank && it.program == params.sf2Program }
                    ?: sf?.presets?.firstOrNull()
                val zone = preset?.zones?.firstOrNull { slot.pitch in it.keyLow..it.keyHigh }
                    ?: preset?.zones?.firstOrNull()
                if (zone != null) {
                    slot.sf2Zone = zone
                    slot.sf2Pos = zone.sampleStart.toDouble()
                    val semiDiff = (slot.pitch - zone.rootKey) / 12.0
                    slot.sf2Step = (zone.sampleRate.toDouble() / SAMPLE_RATE.toDouble()) * Math.pow(2.0, semiDiff)
                }
            }
        }
    }

    fun setTrackPitchBend(trackId: String, rawValue: Int, rangeSemitones: Int) {
        val clamped = rawValue.coerceIn(-8192, 8191)
        val range = rangeSemitones.coerceIn(1, 12)
        val semitones = (clamped / 8192f) * range
        if (clamped == 0) {
            trackPitchBendSemitones.remove(trackId)
        } else {
            trackPitchBendSemitones[trackId] = semitones
        }
    }

    fun resetAllPitchBends() {
        trackPitchBendSemitones.clear()
    }

    fun chokeTrackPitch(trackId: String, pitch: Int) {
        synchronized(voiceLock) {
            for (v in voices) {
                if (v.active && v.trackId == trackId && v.pitch == pitch) {
                    v.active = false
                    v.envStage = EnvStage.DONE
                }
            }
        }
    }

    fun noteOff(trackId: String, pitch: Int) {
        synchronized(voiceLock) {
            for (v in voices) {
                if (v.active && v.trackId == trackId && v.pitch == pitch && v.envStage != EnvStage.RELEASE) {
                    v.envStage = EnvStage.RELEASE
                    v.envReleaseStart = v.envLevel
                    v.stageSamples = 0L
                }
            }
        }
    }

    fun allNotesOff() {
        synchronized(voiceLock) {
            for (v in voices) {
                if (v.active && v.envStage != EnvStage.RELEASE) {
                    v.envStage = EnvStage.RELEASE
                    v.envReleaseStart = v.envLevel
                    v.stageSamples = 0L
                }
            }
        }
    }

    fun release() {
        audioJob?.cancel()
        audioTrack?.runCatching {
            pause()
            flush()
            release()
        }
        audioTrack = null
        scope.cancel()
    }

    private fun renderVoice(v: Voice, mixL: FloatArray, mixR: FloatArray) {
        val isDrum = v.channel == DRUM_MIDI_CHANNEL || v.params.engineType == SynthEngineType.DRUM_KIT_808
        val panL = ((1f - v.pan) * 0.5f).coerceIn(0f, 1f)
        val panR = ((1f + v.pan) * 0.5f).coerceIn(0f, 1f)
        val gain = v.velocity * v.volume * 0.35f

        val atkSamples = ((v.params.attackMs / 1000f) * SAMPLE_RATE).toLong().coerceAtLeast(32L)
        val decSamples = ((v.params.decayMs / 1000f) * SAMPLE_RATE).toLong().coerceAtLeast(64L)
        val relSamples = ((v.params.releaseMs / 1000f) * SAMPLE_RATE).toLong().coerceAtLeast(128L)
        val sustain = v.params.sustainLevel.toDouble().coerceIn(0.05, 1.0)

        val sfBuffer = if (v.sf2Zone != null) getSoundFontForTrack(v.trackId)?.sampleBuffer else null
        val useSf2 = v.sf2Zone != null && sfBuffer != null
        val bendSemi = if (isDrum) 0f else (trackPitchBendSemitones[v.trackId] ?: 0f)
        val bendRatio = if (bendSemi == 0f) 1.0 else Math.pow(2.0, bendSemi / 12.0)

        for (i in 0 until BUFFER_FRAMES) {
            val env = if (isDrum && !useSf2) {
                1.0
            } else {
                advanceEnvelope(v, atkSamples, decSamples, sustain, relSamples)
            }
            if (v.envStage == EnvStage.DONE && (!isDrum || useSf2)) {
                v.active = false
                break
            }

            val sample: Double = when {
                useSf2 && sfBuffer != null -> {
                    renderSf2Sample(v, sfBuffer, bendRatio)
                }
                isDrum -> {
                    val s = renderDrumSample(v)
                    v.drumTime += 1.0 / SAMPLE_RATE
                    if (v.drumTime > 0.85) {
                        v.active = false
                        break
                    }
                    s
                }
                else -> renderSynthSample(v, bendRatio)
            }

            val finalSample = (sample * env * gain).toFloat()
            mixL[i] += finalSample * panL
            mixR[i] += finalSample * panR
        }
    }

    private fun advanceEnvelope(
        v: Voice,
        atkSamples: Long,
        decSamples: Long,
        sustain: Double,
        relSamples: Long,
    ): Double {
        v.stageSamples++
        when (v.envStage) {
            EnvStage.ATTACK -> {
                v.envLevel = (v.stageSamples.toDouble() / atkSamples).coerceIn(0.0, 1.0)
                if (v.stageSamples >= atkSamples) {
                    v.envStage = EnvStage.DECAY
                    v.stageSamples = 0L
                }
            }
            EnvStage.DECAY -> {
                val t = (v.stageSamples.toDouble() / decSamples).coerceIn(0.0, 1.0)
                v.envLevel = 1.0 - t * (1.0 - sustain)
                if (v.stageSamples >= decSamples) {
                    v.envStage = EnvStage.SUSTAIN
                    v.stageSamples = 0L
                }
            }
            EnvStage.SUSTAIN -> {
                v.envLevel = sustain
            }
            EnvStage.RELEASE -> {
                val t = (v.stageSamples.toDouble() / relSamples).coerceIn(0.0, 1.0)
                v.envLevel = v.envReleaseStart * (1.0 - t)
                if (v.stageSamples >= relSamples || v.envLevel <= 0.001) {
                    v.envStage = EnvStage.DONE
                }
            }
            EnvStage.DONE -> v.envLevel = 0.0
        }
        return v.envLevel
    }

    private fun renderSf2Sample(v: Voice, buffer: ShortArray, bendRatio: Double): Double {
        val zone = v.sf2Zone ?: return 0.0
        val idx = v.sf2Pos.toInt()
        if (idx >= zone.sampleEnd - 1) {
            if (zone.hasLoop) {
                v.sf2Pos = zone.loopStart.toDouble()
            } else {
                v.active = false
                return 0.0
            }
        }
        val i0 = v.sf2Pos.toInt().coerceIn(0, buffer.size - 1)
        val i1 = (i0 + 1).coerceIn(0, buffer.size - 1)
        val frac = v.sf2Pos - i0
        val s0 = buffer[i0] / 32768.0
        val s1 = buffer[i1] / 32768.0
        v.sf2Pos += v.sf2Step * bendRatio
        if (zone.hasLoop && v.sf2Pos >= zone.loopEnd) {
            v.sf2Pos = zone.loopStart + (v.sf2Pos - zone.loopEnd)
        }
        return s0 + (s1 - s0) * frac
    }

    private fun renderSynthSample(v: Voice, bendRatio: Double): Double {
        val dt = 1.0 / SAMPLE_RATE
        val effectiveFreq = v.freqHz * bendRatio
        val detuneRatio = Math.pow(2.0, v.params.detuneCents / 1200.0)
        val p1Inc = effectiveFreq * dt
        val p2Inc = effectiveFreq * detuneRatio * dt

        v.phase = (v.phase + p1Inc) % 1.0
        v.phase2 = (v.phase2 + p2Inc) % 1.0

        val raw = when (v.params.engineType) {
            SynthEngineType.WARM_ANALOG -> {
                val saw1 = 2.0 * v.phase - 1.0
                val saw2 = 2.0 * v.phase2 - 1.0
                val sub = sin(2.0 * PI * v.phase * 0.5) * 0.35
                (saw1 + saw2) * 0.4 + sub
            }
            SynthEngineType.FM_BELL -> {
                v.modPhase = (v.modPhase + (v.freqHz * 2.0) * dt) % 1.0
                val modIdx = 2.6 * exp(-v.envLevel * 0.4)
                val mod = sin(2.0 * PI * v.modPhase) * modIdx
                sin(2.0 * PI * v.phase + mod) * 0.85
            }
            SynthEngineType.WAVETABLE_PLUCK -> {
                val h1 = sin(2.0 * PI * v.phase)
                val h2 = sin(4.0 * PI * v.phase) * 0.55
                val h3 = sin(6.0 * PI * v.phase) * 0.35
                val h4 = sin(8.0 * PI * v.phase) * 0.2
                (h1 + h2 + h3 + h4) * 0.55
            }
            SynthEngineType.WARM_PAD -> {
                val tri1 = 1.0 - 4.0 * abs(v.phase - 0.5)
                val tri2 = 1.0 - 4.0 * abs(v.phase2 - 0.5)
                val chorus = sin(lfoPhase) * 0.15
                (tri1 + tri2) * 0.5 + chorus * 0.1
            }
            SynthEngineType.SUB_BASS -> {
                val sine = sin(2.0 * PI * v.phase)
                val saw = (2.0 * v.phase - 1.0) * 0.3
                tanh((sine + saw) * 1.4) * 0.85
            }
            else -> sin(2.0 * PI * v.phase)
        }

        // One-pole resonant low-pass filter
        val fc = v.params.cutoffHz.toDouble().coerceIn(120.0, 14000.0)
        val alpha = (2.0 * PI * fc * dt / (2.0 * PI * fc * dt + 1.0)).coerceIn(0.01, 0.99)
        v.filterState += alpha * (raw - v.filterState)
        return v.filterState
    }

    private fun renderDrumSample(v: Voice): Double {
        val t = v.drumTime
        v.noiseSeed = v.noiseSeed * 1664525 + 1013904223
        val white = ((v.noiseSeed shr 16) and 0xFFFF) / 32768.0 - 1.0

        return when (v.pitch) {
            35, 36 -> { // Kick 808
                val pitchEnv = 48.0 + 130.0 * exp(-t * 36.0)
                v.phase += 2.0 * PI * pitchEnv / SAMPLE_RATE
                val body = sin(v.phase) * exp(-t * 6.8)
                val click = white * exp(-t * 140.0) * 0.25
                tanh((body + click) * 1.35)
            }
            38, 40 -> { // Snare
                v.phase += 2.0 * PI * 185.0 / SAMPLE_RATE
                val tone = sin(v.phase) * exp(-t * 18.0) * 0.6
                val snareNoise = white * exp(-t * 14.0) * 0.75
                tone + snareNoise
            }
            39 -> { // Hand Clap
                val burst = (exp(-t * 35.0) + exp(-abs(t - 0.015) * 45.0) * 0.7 + exp(-abs(t - 0.03) * 20.0) * 0.8) * 0.45
                white * burst
            }
            41, 43 -> { // Floor Tom
                val baseFreq = if (v.pitch == 41) 72.0 else 86.0
                val freq = baseFreq + 58.0 * exp(-t * 20.0)
                v.phase += 2.0 * PI * freq / SAMPLE_RATE
                sin(v.phase) * exp(-t * 7.5) * 0.92
            }
            42, 44 -> { // Closed Hi-Hat
                val high = white - v.filterState
                v.filterState = white * 0.55
                high * exp(-t * 48.0) * 0.65
            }
            46 -> { // Open Hi-Hat
                val high = white - v.filterState
                v.filterState = white * 0.55
                high * exp(-t * 7.5) * 0.65
            }
            55 -> { // Splash Cymbal (fast shimmering attack)
                val high = white - v.filterState
                v.filterState = white * 0.6
                val ring = sin(2.0 * PI * 760.0 * t) * 0.16 + sin(2.0 * PI * 1140.0 * t) * 0.12
                (high * 0.72 + ring) * exp(-t * 5.8)
            }
            49, 51, 52, 57 -> { // Crash / Ride Cymbals
                val high = white - v.filterState
                v.filterState = white * 0.65
                val ring = sin(2.0 * PI * 540.0 * t) * 0.15 + sin(2.0 * PI * 810.0 * t) * 0.1
                (high * 0.7 + ring) * exp(-t * 2.8)
            }
            else -> { // Toms / Percussion
                val baseFreq = 90.0 + ((v.pitch - 40).coerceIn(0, 20) * 14.0)
                val freq = baseFreq + 70.0 * exp(-t * 22.0)
                v.phase += 2.0 * PI * freq / SAMPLE_RATE
                sin(v.phase) * exp(-t * 9.5) * 0.85
            }
        }
    }
}
