package com.example

import com.example.ai.AiMidiJsonMapper
import com.example.audio.SoundFontParser
import com.example.midi.SmfCodec
import com.example.model.DRUM_MIDI_CHANNEL
import com.example.model.MidiNote
import com.example.model.MidiProject
import com.example.model.MidiTrack
import com.example.model.PitchBendEvent
import com.example.model.StemRole
import com.example.model.SynthEngineType
import com.example.model.SynthParams
import com.example.model.displayChannelNumber
import com.example.update.GitHubReleaseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ExampleUnitTest {
    @Test
    fun smfCodec_roundTripType1_preservesTracksAndNotes() {
        val project = MidiProject(id = "p1", title = "Test Song", bpm = 128, totalBars = 4)
        val lead = MidiTrack(
            id = "t1",
            projectId = "p1",
            name = "Lead",
            stemRole = StemRole.MELODY,
            midiChannel = 0,
            synthParams = SynthParams(engineType = SynthEngineType.WARM_ANALOG),
        )
        val drums = MidiTrack(
            id = "t2",
            projectId = "p1",
            name = "Drums",
            stemRole = StemRole.DRUMS,
            midiChannel = DRUM_MIDI_CHANNEL,
            synthParams = SynthParams(engineType = SynthEngineType.DRUM_KIT_808),
        )
        val notes = listOf(
            MidiNote(trackId = "t1", pitch = 60, startTick = 0L, durationTicks = 480L, velocity = 100),
            MidiNote(trackId = "t1", pitch = 64, startTick = 480L, durationTicks = 480L, velocity = 95),
            MidiNote(trackId = "t2", pitch = 36, startTick = 0L, durationTicks = 240L, velocity = 120),
        )

        val out = ByteArrayOutputStream()
        SmfCodec.writeSmfType1(project, listOf(lead, drums), notes, out)
        val bytes = out.toByteArray()
        assertTrue(bytes.size > 32)

        val imported = SmfCodec.readSmf(ByteArrayInputStream(bytes), fallbackTitle = "Imported")
        assertEquals(128, imported.project.bpm)
        assertEquals(2, imported.tracks.size)
        assertEquals(3, imported.notes.size)
        assertEquals(DRUM_MIDI_CHANNEL, imported.tracks[1].midiChannel)
        assertEquals(10, displayChannelNumber(imported.tracks[1].midiChannel))
    }

    @Test
    fun smfCodec_roundTripType1_preservesPitchBendEventsAndRange() {
        val project = MidiProject(id = "p2", title = "Bend Song", bpm = 120, totalBars = 2)
        val lead = MidiTrack(
            id = "t1",
            projectId = "p2",
            name = "Synth Lead",
            stemRole = StemRole.MELODY,
            midiChannel = 0,
            synthParams = SynthParams(engineType = SynthEngineType.WARM_ANALOG, pitchBendRangeSemitones = 12),
        )
        val notes = listOf(
            MidiNote(trackId = "t1", pitch = 62, startTick = 0L, durationTicks = 960L, velocity = 105),
        )
        val bends = listOf(
            PitchBendEvent(trackId = "t1", tick = 240L, value = 4096),
            PitchBendEvent(trackId = "t1", tick = 480L, value = -8192),
            PitchBendEvent(trackId = "t1", tick = 720L, value = 0),
        )

        val out = ByteArrayOutputStream()
        SmfCodec.writeSmfType1(project, listOf(lead), notes, out, bends)
        val imported = SmfCodec.readSmf(ByteArrayInputStream(out.toByteArray()), fallbackTitle = "Imported Bend")

        assertEquals(1, imported.tracks.size)
        assertEquals(12, imported.tracks[0].synthParams.pitchBendRangeSemitones)
        assertEquals(3, imported.pitchBendEvents.size)
        assertEquals(240L, imported.pitchBendEvents[0].tick)
        assertEquals(4096, imported.pitchBendEvents[0].value)
        assertEquals(480L, imported.pitchBendEvents[1].tick)
        assertEquals(-8192, imported.pitchBendEvents[1].value)
        assertEquals(720L, imported.pitchBendEvents[2].tick)
        assertEquals(0, imported.pitchBendEvents[2].value)
    }

    @Test
    fun soundFontParser_parsesPresetsAndRejectsInvalidFile() {
        val sf2Bytes = buildMinimalSf2Bytes(bankName = "StudioBank", presetName = "Warm Grand", bank = 0, program = 2)
        val loaded = SoundFontParser.parse(sf2Bytes, "studio_grand.sf2")

        assertEquals("studio_grand.sf2", loaded.fileName)
        assertEquals("StudioBank", loaded.bankName)
        assertEquals(1, loaded.presets.size)
        assertEquals("Warm Grand", loaded.presets[0].name)
        assertEquals(0, loaded.presets[0].bank)
        assertEquals(2, loaded.presets[0].program)
        assertTrue(loaded.sampleBuffer.isNotEmpty())

        assertThrows(IllegalArgumentException::class.java) {
            SoundFontParser.parse("NOT_A_VALID_SF2_HEADER".toByteArray(), "bad.sf2")
        }
    }

    @Test
    fun aiMidiJsonMapper_parsesFlexibleJsonWithStems() {
        val raw = """
            ```json
            {
              "summary": "Pola drum rock 4 bar",
              "detectedBpm": 110,
              "detectedKey": "E Minor",
              "stems": [
                {
                  "stemRole": "DRUMS",
                  "trackName": "Rock Kit",
                  "suggestedEngine": "DRUM_KIT_808",
                  "notes": [
                    {"pitch": 36, "startBeat": 0.0, "durationBeats": 0.5, "velocity": 115},
                    {"pitch": 38, "startBeat": 1.0, "durationBeats": 0.5, "velocity": 110}
                  ]
                }
              ]
            }
            ```
        """.trimIndent()

        val result = AiMidiJsonMapper.parseFlexibleJson(raw, "Drum Designer", "OpenAI • GPT-4o")
        assertEquals(110, result.detectedBpm)
        assertEquals("E Minor", result.detectedKey)
        assertEquals(1, result.stems.size)
        assertEquals(StemRole.DRUMS, result.stems[0].stemRole)
        assertEquals(2, result.stems[0].notes.size)
    }

    @Test
    fun smfCodec_readSmf_fullLengthNo4BarLoop_splitsChannelsMapsGmAndFlushesUnclosedNotes() {
        val ppqn = 480
        // Track 0: Initial BPM 132 at tick 0, outro BPM 75 at bar 150
        val tempoTrack = ByteArrayOutputStream().apply {
            // 0 delta: FF 51 03 -> 132 BPM (454545 us)
            write(0x00); write(0xFF); write(0x51); write(0x03)
            val usStart = 60_000_000 / 132
            write((usStart shr 16) and 0xFF); write((usStart shr 8) and 0xFF); write(usStart and 0xFF)
            // Long delta: 150 bars * 4 beats * 480 ticks = 288000 ticks
            writeTestVlq(this, 288_000L)
            write(0xFF); write(0x51); write(0x03)
            val usSlow = 60_000_000 / 75
            write((usSlow shr 16) and 0xFF); write((usSlow shr 8) and 0xFF); write(usSlow and 0xFF)
            write(0x00); write(0xFF); write(0x2F); write(0x00)
        }.toByteArray()

        // Track 1: Multi-channel Format-1 track containing Ch 2 Bass (Prog 33) + Ch 10 Drum (note 75) + unclosed note at bar 150
        val multiChannelTrack = ByteArrayOutputStream().apply {
            // Track name "Main Arrangement"
            val name = "Main Arrangement".toByteArray(Charsets.UTF_8)
            write(0x00); write(0xFF); write(0x03); write(name.size); write(name)
            // Ch 2 (0xC2): GM Electric Bass Finger (program 33)
            write(0x00); write(0xC2); write(33)
            // Ch 2 Note On pitch 28 (E1 bass) at tick 0
            write(0x00); write(0x92); write(28); write(110)
            // Ch 2 Note Off pitch 28 at tick 960
            writeTestVlq(this, 960L); write(0x82); write(28); write(0)
            // Ch 10 (channel 9 -> 0x99): GM Claves pitch 75 (delta 0)
            write(0x00); write(0x99); write(75); write(100)
            writeTestVlq(this, 240L); write(0x89); write(75); write(0)
            // Unclosed Bass note at tick 288_000 (delta = 288_000 - 1200 = 286_800) with pitch bend
            writeTestVlq(this, 286_800L); write(0x92); write(31); write(115)
            writeTestVlq(this, 480L); write(0xE2); write(0x00); write(0x60) // +4096 bend
            write(0x00); write(0xFF); write(0x2F); write(0x00)
        }.toByteArray()

        // Track 2: Strings Pad (Prog 48) on Ch 0
        val padTrack = ByteArrayOutputStream().apply {
            write(0x00); write(0xC0); write(48)
            write(0x00); write(0x90); write(108); write(90) // C8 high note
            writeTestVlq(this, 1920L); write(0x80); write(108); write(0)
            write(0x00); write(0xFF); write(0x2F); write(0x00)
        }.toByteArray()

        val smfOut = ByteArrayOutputStream().apply {
            write("MThd".toByteArray(Charsets.US_ASCII))
            write(byteArrayOf(0, 0, 0, 6))
            write(byteArrayOf(0, 1)) // Format 1
            write(byteArrayOf(0, 3)) // 3 MTrk chunks
            write(byteArrayOf(((ppqn shr 8) and 0xFF).toByte(), (ppqn and 0xFF).toByte()))
            listOf(tempoTrack, multiChannelTrack, padTrack).forEach { chunk ->
                write("MTrk".toByteArray(Charsets.US_ASCII))
                write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(chunk.size).array())
                write(chunk)
            }
        }.toByteArray()

        val imported = SmfCodec.readSmf(ByteArrayInputStream(smfOut), fallbackTitle = "Full Song")
        assertEquals(132, imported.project.bpm)
        assertFalse(imported.project.loopEnabled)
        assertTrue(imported.project.totalBars >= 151)
        assertEquals(
            imported.project.totalBars.toLong() * ppqn * 4L,
            imported.project.loopEndTick,
        )
        assertEquals(3, imported.tracks.size)
        val bassTrack = imported.tracks.first { it.midiChannel == 2 }
        val drumTrack = imported.tracks.first { it.midiChannel == DRUM_MIDI_CHANNEL }
        val padImported = imported.tracks.first { it.midiChannel == 0 }
        assertEquals(SynthEngineType.SUB_BASS, bassTrack.synthParams.engineType)
        assertEquals(SynthEngineType.DRUM_KIT_808, drumTrack.synthParams.engineType)
        assertEquals(SynthEngineType.WARM_PAD, padImported.synthParams.engineType)
        assertEquals(2, imported.notes.count { it.trackId == bassTrack.id }) // Includes unclosed note flushed at EoT
        assertEquals(1, imported.notes.count { it.trackId == drumTrack.id })
        assertEquals(1, imported.pitchBendEvents.size)
    }

    private fun writeTestVlq(out: ByteArrayOutputStream, value: Long) {
        var v = value
        var buffer = (v and 0x7F).toInt()
        while (true) {
            v = v ushr 7
            if (v <= 0L) break
            buffer = (buffer shl 8) or ((v and 0x7F).toInt() or 0x80)
        }
        while (true) {
            out.write(buffer and 0xFF)
            if ((buffer and 0x80) == 0) break
            buffer = buffer ushr 8
        }
    }

    @Test
    fun gitHubReleaseParser_normalizesSlugComparesSemVerAndSelectsBestApk() {
        assertEquals("wildan/SynthGrid-Studio", GitHubReleaseParser.normalizeRepoSlug("wildan/SynthGrid-Studio"))
        assertEquals(
            "wildan/SynthGrid-Studio",
            GitHubReleaseParser.normalizeRepoSlug("https://github.com/wildan/SynthGrid-Studio/releases"),
        )
        assertEquals(
            "wildan/SynthGrid-Studio",
            GitHubReleaseParser.normalizeRepoSlug("git@github.com:wildan/SynthGrid-Studio.git"),
        )
        assertNull(GitHubReleaseParser.normalizeRepoSlug("invalid-slug"))

        val json = """
            [
              {
                "tag_name": "latest-main",
                "name": "SynthGrid Studio (Latest Main Build)",
                "body": "CI rolling build",
                "html_url": "https://github.com/wildan/SynthGrid-Studio/releases/tag/latest-main",
                "published_at": "2026-11-28T05:00:00Z",
                "draft": false,
                "prerelease": true,
                "assets": [
                  {
                    "name": "app-debug.apk",
                    "browser_download_url": "https://example.com/main-debug.apk",
                    "size": 12000000
                  }
                ]
              },
              {
                "tag_name": "v1.2.0",
                "name": "SynthGrid Studio v1.2.0",
                "body": "Auto-Roll & Full MIDI import",
                "html_url": "https://github.com/wildan/SynthGrid-Studio/releases/tag/v1.2.0",
                "published_at": "2026-11-27T10:00:00Z",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "app-debug.apk",
                    "browser_download_url": "https://example.com/v1.2.0-debug.apk",
                    "size": 14000000
                  },
                  {
                    "name": "app-release.apk",
                    "browser_download_url": "https://example.com/v1.2.0-release.apk",
                    "size": 11500000
                  }
                ]
              }
            ]
        """.trimIndent()

        val stableOnly = GitHubReleaseParser.parseReleasesJson(json, includePrereleases = false)
        assertEquals(1, stableOnly.size)
        assertEquals("v1.2.0", stableOnly[0].tagName)
        assertEquals("app-release.apk", stableOnly[0].apkAssetName)

        val updateFrom10 = GitHubReleaseParser.selectBestUpdate(stableOnly, currentVersionName = "1.0")
        assertEquals("v1.2.0", updateFrom10?.tagName)

        val noUpdateOn120 = GitHubReleaseParser.selectBestUpdate(stableOnly, currentVersionName = "1.2.0")
        assertNull(noUpdateOn120)

        val withPre = GitHubReleaseParser.parseReleasesJson(json, includePrereleases = true)
        assertEquals(2, withPre.size)
        val rollingOnly = listOf(withPre.first())
        assertEquals("latest-main", GitHubReleaseParser.selectBestUpdate(rollingOnly, "1.2.0", "")?.tagName)
        assertNull(GitHubReleaseParser.selectBestUpdate(rollingOnly, "1.2.0", "2026-11-28T05:00:00Z"))
    }

    private fun buildMinimalSf2Bytes(
        bankName: String,
        presetName: String,
        bank: Int,
        program: Int,
    ): ByteArray {
        fun chunk(id: String, data: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(id.toByteArray(Charsets.US_ASCII))
            val lenBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(data.size)
            out.write(lenBuf.array())
            out.write(data)
            if (data.size % 2 == 1) out.write(0)
            return out.toByteArray()
        }

        fun listChunk(type: String, vararg children: ByteArray): ByteArray {
            val inner = ByteArrayOutputStream()
            inner.write(type.toByteArray(Charsets.US_ASCII))
            children.forEach { inner.write(it) }
            return chunk("LIST", inner.toByteArray())
        }

        val info = listChunk("INFO", chunk("INAM", (bankName + "\u0000").toByteArray(Charsets.UTF_8)))
        val smpl = listChunk("sdta", chunk("smpl", ByteArray(64)))

        val shdr = ByteBuffer.allocate(46 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("Sine220\u0000".toByteArray(Charsets.US_ASCII))
            position(20)
            putInt(0); putInt(32); putInt(0); putInt(0); putInt(44100)
            put(60.toByte())
            position(46)
            put("EOS\u0000".toByteArray(Charsets.US_ASCII))
        }.array()

        val inst = ByteBuffer.allocate(22 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("Inst0\u0000".toByteArray(Charsets.US_ASCII))
            putShort(20, 0)
            put("EOI\u0000".toByteArray(Charsets.US_ASCII))
            putShort(22 + 20, 1)
        }.array()

        val ibag = ByteBuffer.allocate(4 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0, 0)
            putShort(4, 1)
        }.array()

        val igen = ByteBuffer.allocate(4 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0, 53); putShort(2, 0)
            putShort(4, 0); putShort(6, 0)
        }.array()

        val phdr = ByteBuffer.allocate(38 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(presetName.take(19).toByteArray(Charsets.UTF_8))
            putShort(20, program.toShort())
            putShort(22, bank.toShort())
            putShort(24, 0)
            position(38)
            put("EOP\u0000".toByteArray(Charsets.US_ASCII))
            putShort(38 + 24, 1)
        }.array()

        val pbag = ByteBuffer.allocate(4 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0, 0)
            putShort(4, 1)
        }.array()

        val pgen = ByteBuffer.allocate(4 * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0, 41); putShort(2, 0)
            putShort(4, 0); putShort(6, 0)
        }.array()

        val pdta = listChunk(
            "pdta",
            chunk("phdr", phdr),
            chunk("pbag", pbag),
            chunk("pgen", pgen),
            chunk("inst", inst),
            chunk("ibag", ibag),
            chunk("igen", igen),
            chunk("shdr", shdr),
        )

        val body = ByteArrayOutputStream().apply {
            write("sfbk".toByteArray(Charsets.US_ASCII))
            write(info)
            write(smpl)
            write(pdta)
        }.toByteArray()

        return chunk("RIFF", body)
    }
}
