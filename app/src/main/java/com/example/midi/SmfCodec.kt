package com.example.midi

import com.example.data.local.FullProjectBundle
import com.example.model.DEFAULT_PPQN
import com.example.model.DRUM_MIDI_CHANNEL
import com.example.model.MidiNote
import com.example.model.MidiProject
import com.example.model.MidiTrack
import com.example.model.PitchBendEvent
import com.example.model.StemRole
import com.example.model.SynthEngineType
import com.example.model.SynthParams
import com.example.ui.theme.TrackNeonPalette
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlin.math.roundToLong

object SmfCodec {

    fun writeSmfType1(
        project: MidiProject,
        tracks: List<MidiTrack>,
        notes: List<MidiNote>,
        outputStream: OutputStream,
        pitchBendEvents: List<PitchBendEvent> = emptyList(),
    ) {
        val header = ByteArrayOutputStream().apply {
            write("MThd".toByteArray(Charsets.US_ASCII))
            writeInt32(6)
            writeInt16(1) // Format 1: multi-track synchronous
            writeInt16(1 + tracks.size)
            writeInt16(project.ppqn.coerceIn(24, 960))
        }.toByteArray()
        outputStream.write(header)

        // Track 0: Tempo & Time Signature Meta Track
        val tempoTrack = ByteArrayOutputStream().apply {
            // Time signature: FF 58 04 nn dd cc bb
            writeVlq(0L)
            write(0xFF)
            write(0x58)
            write(0x04)
            write(project.timeSigNumerator.coerceIn(1, 16))
            val dd = when (project.timeSigDenominator) {
                2 -> 1
                4 -> 2
                8 -> 3
                16 -> 4
                else -> 2
            }
            write(dd)
            write(24)
            write(8)

            // Tempo: FF 51 03 tt tt tt (microseconds per quarter note)
            val usPerQuarter = (60_000_000L / project.bpm.coerceIn(30, 300)).toInt()
            writeVlq(0L)
            write(0xFF)
            write(0x51)
            write(0x03)
            write((usPerQuarter shr 16) and 0xFF)
            write((usPerQuarter shr 8) and 0xFF)
            write(usPerQuarter and 0xFF)

            // End of Track
            writeVlq(0L)
            write(0xFF)
            write(0x2F)
            write(0x00)
        }.toByteArray()
        writeTrackChunk(outputStream, tempoTrack)

        // Note + Pitch Bend Tracks
        val notesByTrack = notes.groupBy { it.trackId }
        val bendsByTrack = pitchBendEvents.groupBy { it.trackId }

        tracks.forEach { track ->
            val trackEvents = ByteArrayOutputStream()
            val channel = track.midiChannel.coerceIn(0, 15)

            // Track name meta event
            val nameBytes = track.name.take(64).toByteArray(Charsets.UTF_8)
            trackEvents.writeVlq(0L)
            trackEvents.write(0xFF)
            trackEvents.write(0x03)
            trackEvents.writeVlq(nameBytes.size.toLong())
            trackEvents.write(nameBytes)

            // Program Change (Channel 10 drum uses bank program 0)
            trackEvents.writeVlq(0L)
            trackEvents.write(0xC0 or channel)
            val program = if (channel == DRUM_MIDI_CHANNEL) 0 else track.synthParams.engineType.gmProgram
            trackEvents.write(program.coerceIn(0, 127))

            // Volume CC7
            trackEvents.writeVlq(0L)
            trackEvents.write(0xB0 or channel)
            trackEvents.write(7)
            trackEvents.write((track.volume * 127f).toInt().coerceIn(0, 127))

            // RPN 00/00 Pitch Bend Sensitivity if non-default or pitch bend data exists
            val pbRange = track.synthParams.pitchBendRangeSemitones.coerceIn(1, 12)
            val trackBends = bendsByTrack[track.id].orEmpty()
            if (channel != DRUM_MIDI_CHANNEL && (pbRange != 2 || trackBends.isNotEmpty())) {
                val cc = 0xB0 or channel
                trackEvents.writeVlq(0L); trackEvents.write(cc); trackEvents.write(101); trackEvents.write(0)
                trackEvents.writeVlq(0L); trackEvents.write(cc); trackEvents.write(100); trackEvents.write(0)
                trackEvents.writeVlq(0L); trackEvents.write(cc); trackEvents.write(6); trackEvents.write(pbRange)
                trackEvents.writeVlq(0L); trackEvents.write(cc); trackEvents.write(38); trackEvents.write(0)
            }

            val trackNotes = notesByTrack[track.id].orEmpty()
            val rawEvents = mutableListOf<RawMidiEvent>()
            trackNotes.forEach { note ->
                val start = note.startTick.coerceAtLeast(0L)
                val end = (start + note.durationTicks.coerceAtLeast(1L))
                val pitch = note.pitch.coerceIn(0, 127)
                val vel = note.velocity.coerceIn(1, 127)
                rawEvents += RawMidiEvent(tick = start, status = 0x90 or channel, data1 = pitch, data2 = vel)
                rawEvents += RawMidiEvent(tick = end, status = 0x80 or channel, data1 = pitch, data2 = 0)
            }
            trackBends.forEach { pb ->
                val clamped14 = (pb.value.coerceIn(-8192, 8191) + 8192).coerceIn(0, 16383)
                val lsb = clamped14 and 0x7F
                val msb = (clamped14 shr 7) and 0x7F
                rawEvents += RawMidiEvent(
                    tick = pb.tick.coerceAtLeast(0L),
                    status = 0xE0 or channel,
                    data1 = lsb,
                    data2 = msb,
                )
            }
            rawEvents.sortWith(compareBy<RawMidiEvent> { it.tick }.thenBy { (it.status and 0xF0) == 0x90 })

            var lastTick = 0L
            rawEvents.forEach { ev ->
                val delta = (ev.tick - lastTick).coerceAtLeast(0L)
                lastTick = ev.tick
                trackEvents.writeVlq(delta)
                trackEvents.write(ev.status)
                trackEvents.write(ev.data1)
                trackEvents.write(ev.data2)
            }

            // End of Track
            trackEvents.writeVlq(0L)
            trackEvents.write(0xFF)
            trackEvents.write(0x2F)
            trackEvents.write(0x00)

            writeTrackChunk(outputStream, trackEvents.toByteArray())
        }
        outputStream.flush()
    }

    fun readSmf(inputStream: InputStream, fallbackTitle: String = "MIDI Impor"): FullProjectBundle {
        val data = DataInputStream(inputStream.buffered())
        val mthd = ByteArray(4)
        data.readFully(mthd)
        require(String(mthd, Charsets.US_ASCII) == "MThd") { "File bukan Standard MIDI File (.mid) yang valid." }

        val headerLen = data.readInt()
        val format = data.readUnsignedShort()
        val trackCount = data.readUnsignedShort()
        val division = data.readUnsignedShort()
        if (headerLen > 6) {
            data.skipBytes(headerLen - 6)
        }
        val sourcePpqn = if ((division and 0x8000) == 0 && division > 0) division else DEFAULT_PPQN

        var detectedBpm = 120
        var timeSigNum = 4
        var timeSigDen = 4

        data class ParsedNote(val channel: Int, val trackName: String?, val pitch: Int, val startTick: Long, val durationTicks: Long, val velocity: Int)
        data class ParsedBend(val channel: Int, val tick: Long, val value: Int)
        data class ParsedBucket(
            val trackName: String?,
            val notes: MutableList<ParsedNote>,
            val bends: MutableList<ParsedBend>,
        )

        val parsedTrackBuckets = mutableListOf<ParsedBucket>()
        val channelPrograms = mutableMapOf<Int, Int>()
        val channelBendRanges = mutableMapOf<Int, Int>()

        for (t in 0 until trackCount) {
            val chunkId = ByteArray(4)
            runCatching { data.readFully(chunkId) }.getOrElse { break }
            val chunkLen = data.readInt()
            val chunkBytes = ByteArray(chunkLen)
            data.readFully(chunkBytes)
            if (String(chunkId, Charsets.US_ASCII) != "MTrk") continue

            var pos = 0
            var absTick = 0L
            var runningStatus = 0
            var currentTrackName: String? = null
            val activeNotes = mutableMapOf<Long, Pair<Long, Int>>() // (ch << 8 | pitch) -> (startTick, vel)
            val collectedNotes = mutableListOf<ParsedNote>()
            val collectedBends = mutableListOf<ParsedBend>()
            val rpnMsb = mutableMapOf<Int, Int>()
            val rpnLsb = mutableMapOf<Int, Int>()

            fun readByte(): Int = chunkBytes[pos++].toInt() and 0xFF
            fun readVlq(): Long {
                var value = 0L
                while (pos < chunkBytes.size) {
                    val b = readByte()
                    value = (value shl 7) or (b and 0x7F).toLong()
                    if ((b and 0x80) == 0) break
                }
                return value
            }

            while (pos < chunkBytes.size) {
                val delta = readVlq()
                absTick += delta
                if (pos >= chunkBytes.size) break

                var status = chunkBytes[pos].toInt() and 0xFF
                if (status < 0x80) {
                    status = runningStatus
                } else {
                    pos++
                    if (status < 0xF0) runningStatus = status
                }

                when {
                    status == 0xFF -> {
                        if (pos >= chunkBytes.size) break
                        val metaType = readByte()
                        val metaLen = readVlq().toInt().coerceAtLeast(0)
                        val endPos = (pos + metaLen).coerceAtMost(chunkBytes.size)
                        val metaBytes = chunkBytes.copyOfRange(pos, endPos)
                        pos = endPos
                        when (metaType) {
                            0x03 -> {
                                val text = String(metaBytes, Charsets.UTF_8).trim()
                                if (text.isNotBlank()) currentTrackName = text
                            }
                            0x51 -> if (metaBytes.size >= 3) {
                                val usPerQuarter = ((metaBytes[0].toInt() and 0xFF) shl 16) or
                                    ((metaBytes[1].toInt() and 0xFF) shl 8) or
                                    (metaBytes[2].toInt() and 0xFF)
                                if (usPerQuarter > 0) {
                                    detectedBpm = (60_000_000L / usPerQuarter).toInt().coerceIn(30, 300)
                                }
                            }
                            0x58 -> if (metaBytes.size >= 2) {
                                timeSigNum = (metaBytes[0].toInt() and 0xFF).coerceIn(1, 16)
                                val pow = metaBytes[1].toInt() and 0xFF
                                timeSigDen = (1 shl pow).coerceIn(2, 16)
                            }
                            0x2F -> break
                        }
                    }
                    status == 0xF0 || status == 0xF7 -> {
                        val len = readVlq().toInt().coerceAtLeast(0)
                        pos = (pos + len).coerceAtMost(chunkBytes.size)
                    }
                    (status and 0xF0) == 0x90 -> {
                        if (pos + 1 >= chunkBytes.size) break
                        val ch = status and 0x0F
                        val pitch = readByte() and 0x7F
                        val vel = readByte() and 0x7F
                        val key = (ch.toLong() shl 8) or pitch.toLong()
                        if (vel > 0) {
                            activeNotes[key] = absTick to vel
                        } else {
                            activeNotes.remove(key)?.let { (start, startVel) ->
                                collectedNotes += ParsedNote(ch, currentTrackName, pitch, start, (absTick - start).coerceAtLeast(1L), startVel)
                            }
                        }
                    }
                    (status and 0xF0) == 0x80 -> {
                        if (pos + 1 >= chunkBytes.size) break
                        val ch = status and 0x0F
                        val pitch = readByte() and 0x7F
                        readByte()
                        val key = (ch.toLong() shl 8) or pitch.toLong()
                        activeNotes.remove(key)?.let { (start, startVel) ->
                            collectedNotes += ParsedNote(ch, currentTrackName, pitch, start, (absTick - start).coerceAtLeast(1L), startVel)
                        }
                    }
                    (status and 0xF0) == 0xB0 -> {
                        if (pos + 1 >= chunkBytes.size) break
                        val ch = status and 0x0F
                        val cc = readByte() and 0x7F
                        val value = readByte() and 0x7F
                        when (cc) {
                            101 -> rpnMsb[ch] = value
                            100 -> rpnLsb[ch] = value
                            6 -> if (rpnMsb[ch] == 0 && rpnLsb[ch] == 0) {
                                channelBendRanges[ch] = value.coerceIn(1, 12)
                            }
                        }
                    }
                    (status and 0xF0) == 0xE0 -> {
                        if (pos + 1 >= chunkBytes.size) break
                        val ch = status and 0x0F
                        val lsb = readByte() and 0x7F
                        val msb = readByte() and 0x7F
                        val bend14 = ((msb shl 7) or lsb) - 8192
                        collectedBends += ParsedBend(ch, absTick, bend14.coerceIn(-8192, 8191))
                    }
                    (status and 0xF0) == 0xC0 -> {
                        if (pos >= chunkBytes.size) break
                        val ch = status and 0x0F
                        val prog = readByte() and 0x7F
                        channelPrograms[ch] = prog
                    }
                    (status and 0xF0) == 0xD0 -> {
                        if (pos >= chunkBytes.size) break
                        pos += 1
                    }
                    else -> {
                        pos = (pos + 2).coerceAtMost(chunkBytes.size)
                    }
                }
            }

            if (collectedNotes.isNotEmpty() || collectedBends.isNotEmpty()) {
                parsedTrackBuckets += ParsedBucket(currentTrackName, collectedNotes, collectedBends)
            }
        }

        val scale = DEFAULT_PPQN.toDouble() / sourcePpqn.toDouble()
        val projectId = UUID.randomUUID().toString()
        val tracks = mutableListOf<MidiTrack>()
        val notes = mutableListOf<MidiNote>()
        val pitchBendEvents = mutableListOf<PitchBendEvent>()

        val channelGroups: List<ParsedBucket> = if (format == 0 || parsedTrackBuckets.size == 1) {
            val allNotes = parsedTrackBuckets.flatMap { it.notes }
            val allBends = parsedTrackBuckets.flatMap { it.bends }
            val channels = (allNotes.map { it.channel } + allBends.map { it.channel }).distinct().sorted()
            channels.map { ch ->
                val label = if (ch == DRUM_MIDI_CHANNEL) "Drum Kit (Ch 10)" else "Channel ${ch + 1}"
                ParsedBucket(
                    trackName = label,
                    notes = allNotes.filter { it.channel == ch }.toMutableList(),
                    bends = allBends.filter { it.channel == ch }.toMutableList(),
                )
            }
        } else {
            parsedTrackBuckets
        }

        channelGroups.forEachIndexed { index, bucket ->
            val trackNotes = bucket.notes
            val dominantCh = (trackNotes.map { it.channel } + bucket.bends.map { it.channel })
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key ?: (index % 15)
            val isDrum = dominantCh == DRUM_MIDI_CHANNEL
            val avgPitch = if (trackNotes.isNotEmpty()) trackNotes.map { it.pitch }.average() else 60.0
            val role = when {
                isDrum -> StemRole.DRUMS
                avgPitch < 52.0 -> StemRole.BASS
                trackNotes.size > 20 -> StemRole.MELODY
                else -> StemRole.CHORDS
            }
            val engine = when (role) {
                StemRole.DRUMS -> SynthEngineType.DRUM_KIT_808
                StemRole.BASS -> SynthEngineType.SUB_BASS
                StemRole.CHORDS -> SynthEngineType.FM_BELL
                else -> SynthEngineType.WARM_ANALOG
            }
            val trackId = UUID.randomUUID().toString()
            val bendRange = channelBendRanges[dominantCh] ?: 2
            tracks += MidiTrack(
                id = trackId,
                projectId = projectId,
                name = bucket.trackName?.take(32) ?: role.displayName,
                stemRole = role,
                midiChannel = dominantCh,
                colorHex = TrackNeonPalette[index % TrackNeonPalette.size],
                synthParams = SynthParams(
                    engineType = engine,
                    pitchBendRangeSemitones = bendRange,
                ),
                sortOrder = index,
            )
            trackNotes.forEach { n ->
                val startScaled = (n.startTick * scale).roundToLong().coerceAtLeast(0L)
                val durScaled = (n.durationTicks * scale).roundToLong().coerceAtLeast((DEFAULT_PPQN / 16).toLong())
                notes += MidiNote(
                    trackId = trackId,
                    pitch = n.pitch.coerceIn(0, 127),
                    startTick = startScaled,
                    durationTicks = durScaled,
                    velocity = n.velocity.coerceIn(1, 127),
                )
            }
            bucket.bends.forEach { pb ->
                pitchBendEvents += PitchBendEvent(
                    trackId = trackId,
                    tick = (pb.tick * scale).roundToLong().coerceAtLeast(0L),
                    value = pb.value,
                )
            }
        }

        if (tracks.isEmpty()) {
            tracks += MidiTrack(
                projectId = projectId,
                name = "Lead Synth",
                stemRole = StemRole.MELODY,
                midiChannel = 0,
                colorHex = TrackNeonPalette[0],
            )
        }

        val maxEndTick = notes.maxOfOrNull { it.startTick + it.durationTicks } ?: (DEFAULT_PPQN * 4L * 4L)
        val ticksPerBar = DEFAULT_PPQN.toLong() * timeSigNum * 4L / timeSigDen
        val totalBars = ((maxEndTick + ticksPerBar - 1) / ticksPerBar).toInt().coerceIn(4, 128)

        val project = MidiProject(
            id = projectId,
            title = fallbackTitle,
            bpm = detectedBpm,
            timeSigNumerator = timeSigNum,
            timeSigDenominator = timeSigDen,
            ppqn = DEFAULT_PPQN,
            totalBars = totalBars,
            loopEnabled = true,
            loopStartTick = 0L,
            loopEndTick = ticksPerBar * 4L.coerceAtMost(totalBars.toLong()),
        )
        return FullProjectBundle(project, tracks, notes, pitchBendEvents)
    }

    private data class RawMidiEvent(
        val tick: Long,
        val status: Int,
        val data1: Int,
        val data2: Int,
    )

    private fun writeTrackChunk(out: OutputStream, bytes: ByteArray) {
        out.write("MTrk".toByteArray(Charsets.US_ASCII))
        out.writeInt32(bytes.size)
        out.write(bytes)
    }

    private fun OutputStream.writeInt32(value: Int) {
        write((value ushr 24) and 0xFF)
        write((value ushr 16) and 0xFF)
        write((value ushr 8) and 0xFF)
        write(value and 0xFF)
    }

    private fun OutputStream.writeInt16(value: Int) {
        write((value ushr 8) and 0xFF)
        write(value and 0xFF)
    }

    private fun ByteArrayOutputStream.writeVlq(value: Long) {
        var v = value.coerceAtLeast(0L)
        var buffer = (v and 0x7F).toInt()
        while (true) {
            v = v ushr 7
            if (v <= 0L) break
            buffer = (buffer shl 8) or ((v and 0x7F).toInt() or 0x80)
        }
        while (true) {
            write(buffer and 0xFF)
            if ((buffer and 0x80) == 0) break
            buffer = buffer ushr 8
        }
    }
}
