package com.example.audio

import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class Sf2Zone(
    val keyLow: Int,
    val keyHigh: Int,
    val rootKey: Int,
    val sampleStart: Int,
    val sampleEnd: Int,
    val loopStart: Int,
    val loopEnd: Int,
    val sampleRate: Int,
    val hasLoop: Boolean,
)

data class Sf2Preset(
    val bank: Int,
    val program: Int,
    val name: String,
    val zones: List<Sf2Zone>,
)

data class LoadedSoundFont(
    val fileName: String,
    val bankName: String,
    val sampleBuffer: ShortArray,
    val presets: List<Sf2Preset>,
)

object SoundFontParser {

    private const val MAX_SAMPLE_SHORTS = 12_000_000 // ~24MB PCM safety limit

    fun parseFile(file: File, fileName: String = file.name): LoadedSoundFont {
        return parse(file.readBytes(), fileName)
    }

    fun parse(inputStream: InputStream, fileName: String): LoadedSoundFont {
        return parse(inputStream.readBytes(), fileName)
    }

    fun parse(bytes: ByteArray, fileName: String): LoadedSoundFont {
        require(bytes.size >= 12) { "File SoundFont terlalu kecil atau rusak." }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val riffId = readFourCc(buf, 0)
        val formType = readFourCc(buf, 8)
        require(riffId == "RIFF" && formType == "sfbk") { "File bukan format SoundFont (.sf2) yang valid." }

        var bankName = fileName.substringBeforeLast('.')
        var samples = ShortArray(0)
        var phdrBytes = ByteArray(0)
        var pbagBytes = ByteArray(0)
        var pgenBytes = ByteArray(0)
        var instBytes = ByteArray(0)
        var ibagBytes = ByteArray(0)
        var igenBytes = ByteArray(0)
        var shdrBytes = ByteArray(0)

        var pos = 12
        while (pos + 8 <= bytes.size) {
            val chunkId = readFourCc(buf, pos)
            val chunkSize = buf.getInt(pos + 4)
            val dataStart = pos + 8
            val dataEnd = (dataStart + chunkSize).coerceAtMost(bytes.size)

            if (chunkId == "LIST" && dataStart + 4 <= dataEnd) {
                val listType = readFourCc(buf, dataStart)
                var subPos = dataStart + 4
                while (subPos + 8 <= dataEnd) {
                    val subId = readFourCc(buf, subPos)
                    val subSize = buf.getInt(subPos + 4)
                    val subDataStart = subPos + 8
                    val subDataEnd = (subDataStart + subSize).coerceAtMost(dataEnd)

                    when {
                        listType == "INFO" && subId == "INAM" -> {
                            bankName = String(bytes, subDataStart, (subDataEnd - subDataStart).coerceAtLeast(0), Charsets.UTF_8)
                                .trimEnd('\u0000', ' ')
                                .ifBlank { bankName }
                        }
                        listType == "sdta" && subId == "smpl" -> {
                            val totalShorts = ((subDataEnd - subDataStart) / 2).coerceAtMost(MAX_SAMPLE_SHORTS)
                            samples = ShortArray(totalShorts)
                            val sBuf = ByteBuffer.wrap(bytes, subDataStart, totalShorts * 2).order(ByteOrder.LITTLE_ENDIAN)
                            sBuf.asShortBuffer().get(samples)
                        }
                        listType == "pdta" -> {
                            val slice = bytes.copyOfRange(subDataStart, subDataEnd)
                            when (subId) {
                                "phdr" -> phdrBytes = slice
                                "pbag" -> pbagBytes = slice
                                "pgen" -> pgenBytes = slice
                                "inst" -> instBytes = slice
                                "ibag" -> ibagBytes = slice
                                "igen" -> igenBytes = slice
                                "shdr" -> shdrBytes = slice
                            }
                        }
                    }
                    subPos = subDataEnd + (subSize and 1)
                }
            }
            pos = dataEnd + (chunkSize and 1)
        }

        val sampleHeaders = parseSampleHeaders(shdrBytes, samples.size)
        val instrumentZones = parseInstrumentZones(instBytes, ibagBytes, igenBytes, sampleHeaders)
        val presets = parsePresets(phdrBytes, pbagBytes, pgenBytes, instrumentZones)

        return LoadedSoundFont(
            fileName = fileName,
            bankName = bankName,
            sampleBuffer = samples,
            presets = presets.sortedWith(compareBy<Sf2Preset> { it.bank }.thenBy { it.program }),
        )
    }

    private data class RawSampleHeader(
        val start: Int,
        val end: Int,
        val loopStart: Int,
        val loopEnd: Int,
        val sampleRate: Int,
        val originalPitch: Int,
    )

    private fun parseSampleHeaders(bytes: ByteArray, maxSamples: Int): List<RawSampleHeader> {
        val count = bytes.size / 46
        if (count <= 1) return emptyList()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return (0 until count - 1).map { idx ->
            val base = idx * 46
            val start = buf.getInt(base + 20).coerceIn(0, maxSamples)
            val end = buf.getInt(base + 24).coerceIn(start, maxSamples)
            val loopStart = buf.getInt(base + 28).coerceIn(start, end)
            val loopEnd = buf.getInt(base + 32).coerceIn(loopStart, end)
            val rate = buf.getInt(base + 36).coerceIn(8000, 96000)
            val pitch = (bytes[base + 40].toInt() and 0xFF).let { if (it in 0..127) it else 60 }
            RawSampleHeader(start, end, loopStart, loopEnd, rate, pitch)
        }
    }

    private fun parseInstrumentZones(
        instBytes: ByteArray,
        ibagBytes: ByteArray,
        igenBytes: ByteArray,
        samples: List<RawSampleHeader>,
    ): List<List<Sf2Zone>> {
        val instCount = instBytes.size / 22
        if (instCount <= 1 || ibagBytes.size < 4 || igenBytes.size < 4) return emptyList()
        val instBuf = ByteBuffer.wrap(instBytes).order(ByteOrder.LITTLE_ENDIAN)
        val ibagBuf = ByteBuffer.wrap(ibagBytes).order(ByteOrder.LITTLE_ENDIAN)
        val igenBuf = ByteBuffer.wrap(igenBytes).order(ByteOrder.LITTLE_ENDIAN)
        val ibagCount = ibagBytes.size / 4
        val igenCount = igenBytes.size / 4

        return (0 until instCount - 1).map { i ->
            val bagStart = instBuf.getShort(i * 22 + 20).toInt() and 0xFFFF
            val bagEnd = (instBuf.getShort((i + 1) * 22 + 20).toInt() and 0xFFFF).coerceAtMost(ibagCount - 1)
            val zones = mutableListOf<Sf2Zone>()
            for (b in bagStart until bagEnd) {
                val genStart = ibagBuf.getShort(b * 4).toInt() and 0xFFFF
                val genEnd = (ibagBuf.getShort((b + 1) * 4).toInt() and 0xFFFF).coerceAtMost(igenCount)
                var keyLow = 0
                var keyHigh = 127
                var rootOverride: Int? = null
                var sampleMode = 0
                var sampleId: Int? = null

                for (g in genStart until genEnd) {
                    val oper = igenBuf.getShort(g * 4).toInt() and 0xFFFF
                    val amount = igenBuf.getShort(g * 4 + 2).toInt()
                    when (oper) {
                        43 -> { // keyRange
                            keyLow = amount and 0xFF
                            keyHigh = (amount shr 8) and 0xFF
                        }
                        58 -> rootOverride = amount and 0x7F // overridingRootKey
                        54 -> sampleMode = amount and 0x03 // sampleModes
                        53 -> sampleId = amount and 0xFFFF // sampleID
                    }
                }
                val sh = sampleId?.let { samples.getOrNull(it) }
                if (sh != null && sh.end > sh.start) {
                    zones += Sf2Zone(
                        keyLow = keyLow,
                        keyHigh = keyHigh,
                        rootKey = rootOverride ?: sh.originalPitch,
                        sampleStart = sh.start,
                        sampleEnd = sh.end,
                        loopStart = sh.loopStart,
                        loopEnd = sh.loopEnd,
                        sampleRate = sh.sampleRate,
                        hasLoop = (sampleMode == 1 || sampleMode == 3) && sh.loopEnd > sh.loopStart + 16,
                    )
                }
            }
            zones
        }
    }

    private fun parsePresets(
        phdrBytes: ByteArray,
        pbagBytes: ByteArray,
        pgenBytes: ByteArray,
        instrumentZones: List<List<Sf2Zone>>,
    ): List<Sf2Preset> {
        val count = phdrBytes.size / 38
        if (count <= 1 || pbagBytes.size < 4 || pgenBytes.size < 4) return emptyList()
        val phdrBuf = ByteBuffer.wrap(phdrBytes).order(ByteOrder.LITTLE_ENDIAN)
        val pbagBuf = ByteBuffer.wrap(pbagBytes).order(ByteOrder.LITTLE_ENDIAN)
        val pgenBuf = ByteBuffer.wrap(pgenBytes).order(ByteOrder.LITTLE_ENDIAN)
        val pbagCount = pbagBytes.size / 4
        val pgenCount = pgenBytes.size / 4

        return (0 until count - 1).mapNotNull { idx ->
            val base = idx * 38
            val name = String(phdrBytes, base, 20, Charsets.UTF_8).trimEnd('\u0000', ' ').ifBlank { "Preset $idx" }
            val program = phdrBuf.getShort(base + 20).toInt() and 0xFFFF
            val bank = phdrBuf.getShort(base + 22).toInt() and 0xFFFF
            val bagStart = phdrBuf.getShort(base + 24).toInt() and 0xFFFF
            val bagEnd = (phdrBuf.getShort((idx + 1) * 38 + 24).toInt() and 0xFFFF).coerceAtMost(pbagCount - 1)

            val zones = mutableListOf<Sf2Zone>()
            for (b in bagStart until bagEnd) {
                val genStart = pbagBuf.getShort(b * 4).toInt() and 0xFFFF
                val genEnd = (pbagBuf.getShort((b + 1) * 4).toInt() and 0xFFFF).coerceAtMost(pgenCount)
                var instId: Int? = null
                var pKeyLow = 0
                var pKeyHigh = 127
                for (g in genStart until genEnd) {
                    val oper = pgenBuf.getShort(g * 4).toInt() and 0xFFFF
                    val amount = pgenBuf.getShort(g * 4 + 2).toInt()
                    when (oper) {
                        43 -> {
                            pKeyLow = amount and 0xFF
                            pKeyHigh = (amount shr 8) and 0xFF
                        }
                        41 -> instId = amount and 0xFFFF // instrument
                    }
                }
                val instZones = instId?.let { instrumentZones.getOrNull(it) }.orEmpty()
                instZones.forEach { z ->
                    val lo = maxOf(z.keyLow, pKeyLow)
                    val hi = minOf(z.keyHigh, pKeyHigh)
                    if (lo <= hi) {
                        zones += z.copy(keyLow = lo, keyHigh = hi)
                    }
                }
            }
            if (zones.isEmpty()) null else Sf2Preset(bank = bank, program = program, name = name, zones = zones)
        }
    }

    private fun readFourCc(buf: ByteBuffer, offset: Int): String {
        val bytes = ByteArray(4)
        for (i in 0 until 4) bytes[i] = buf.get(offset + i)
        return String(bytes, Charsets.US_ASCII)
    }
}
