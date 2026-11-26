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
import org.junit.Assert.assertEquals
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
