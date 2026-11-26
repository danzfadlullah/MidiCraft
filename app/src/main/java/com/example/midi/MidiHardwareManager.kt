package com.example.midi

import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import com.example.model.ExternalMidiDeviceUi
import com.example.model.MidiLogEntry
import com.example.model.MidiPitchHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class IncomingMidiEvent(
    val isNoteOn: Boolean,
    val channel: Int,
    val pitch: Int,
    val velocity: Int,
    val pitchBendValue: Int? = null,
)

class MidiHardwareManager(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val hasMidiFeature = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_MIDI)
    private val midiManager: MidiManager? = if (hasMidiFeature) {
        appContext.getSystemService(Context.MIDI_SERVICE) as? MidiManager
    } else null

    private val _isMidiSupported = MutableStateFlow(midiManager != null)
    val isMidiSupported: StateFlow<Boolean> = _isMidiSupported.asStateFlow()

    private val _devices = MutableStateFlow<List<ExternalMidiDeviceUi>>(emptyList())
    val devices: StateFlow<List<ExternalMidiDeviceUi>> = _devices.asStateFlow()

    private val _connectedInputDeviceId = MutableStateFlow<Int?>(null)
    val connectedInputDeviceId: StateFlow<Int?> = _connectedInputDeviceId.asStateFlow()

    private val _logs = MutableStateFlow<List<MidiLogEntry>>(emptyList())
    val logs: StateFlow<List<MidiLogEntry>> = _logs.asStateFlow()

    private val _incomingEvents = MutableSharedFlow<IncomingMidiEvent>(extraBufferCapacity = 128)
    val incomingEvents: SharedFlow<IncomingMidiEvent> = _incomingEvents.asSharedFlow()

    private val logIdGen = AtomicLong(1L)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val openDevices = mutableMapOf<Int, MidiDevice>()
    private val openInputPorts = mutableMapOf<Int, MidiInputPort>() // App sends TO device's input port
    private var activeOutputPort: MidiOutputPort? = null // App receives FROM device's output port

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: MidiDeviceInfo) {
            refreshDevices()
            appendLog("SYS", "Terhubung: ${device.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI Device"}")
        }

        override fun onDeviceRemoved(device: MidiDeviceInfo) {
            closeDeviceResources(device.id)
            if (_connectedInputDeviceId.value == device.id) {
                _connectedInputDeviceId.value = null
            }
            refreshDevices()
            appendLog("SYS", "Terputus: ${device.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI Device"}")
        }
    }

    init {
        midiManager?.let { manager ->
            @Suppress("DEPRECATION")
            manager.registerDeviceCallback(deviceCallback, mainHandler)
            refreshDevices()
        }
    }

    fun refreshDevices() {
        val manager = midiManager ?: return
        @Suppress("DEPRECATION")
        val rawDevices = manager.devices.toList()
        _devices.value = rawDevices.map { info ->
            val props = info.properties
            ExternalMidiDeviceUi(
                id = info.id,
                name = props.getString(MidiDeviceInfo.PROPERTY_NAME)
                    ?: props.getString(MidiDeviceInfo.PROPERTY_PRODUCT)
                    ?: "Perangkat MIDI #${info.id}",
                manufacturer = props.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER) ?: "Generic MIDI",
                hasInputPort = info.inputPortCount > 0,
                hasOutputPort = info.outputPortCount > 0,
            )
        }
    }

    fun connectInputDevice(deviceId: Int?) {
        activeOutputPort?.runCatching { close() }
        activeOutputPort = null
        _connectedInputDeviceId.value = deviceId
        if (deviceId == null) return

        val manager = midiManager ?: return
        @Suppress("DEPRECATION")
        val info = manager.devices.firstOrNull { it.id == deviceId } ?: return
        if (info.outputPortCount <= 0) return

        openOrGetDevice(info) { midiDevice ->
            val outPort = midiDevice.openOutputPort(0) ?: return@openOrGetDevice
            activeOutputPort = outPort
            outPort.connect(object : MidiReceiver() {
                override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
                    parseIncomingBytes(msg, offset, count)
                }
            })
            appendLog("IN", "Mendengarkan input dari ${info.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "Device"}")
        }
    }

    fun sendNoteOn(deviceId: Int?, channel: Int, pitch: Int, velocity: Int) {
        if (deviceId == null) return
        val status = 0x90 or (channel and 0x0F)
        sendRawToDevice(deviceId, byteArrayOf(status.toByte(), (pitch and 0x7F).toByte(), (velocity and 0x7F).toByte()))
        appendLog("OUT", "Note On Ch${channel + 1} ${MidiPitchHelper.pitchToNoteName(pitch)} vel=$velocity")
    }

    fun sendNoteOff(deviceId: Int?, channel: Int, pitch: Int) {
        if (deviceId == null) return
        val status = 0x80 or (channel and 0x0F)
        sendRawToDevice(deviceId, byteArrayOf(status.toByte(), (pitch and 0x7F).toByte(), 0))
    }

    fun sendProgramChange(deviceId: Int?, channel: Int, program: Int) {
        if (deviceId == null) return
        val status = 0xC0 or (channel and 0x0F)
        sendRawToDevice(deviceId, byteArrayOf(status.toByte(), (program and 0x7F).toByte()))
        appendLog("OUT", "Program Ch${channel + 1} #$program")
    }

    fun sendPitchBend(deviceId: Int?, channel: Int, bendValue: Int) {
        if (deviceId == null) return
        val clamped14 = (bendValue.coerceIn(-8192, 8191) + 8192).coerceIn(0, 16383)
        val lsb = clamped14 and 0x7F
        val msb = (clamped14 shr 7) and 0x7F
        val status = 0xE0 or (channel and 0x0F)
        sendRawToDevice(deviceId, byteArrayOf(status.toByte(), lsb.toByte(), msb.toByte()))
    }

    fun sendPitchBendRange(deviceId: Int?, channel: Int, semitones: Int) {
        if (deviceId == null) return
        val ccStatus = (0xB0 or (channel and 0x0F)).toByte()
        val semi = semitones.coerceIn(1, 12).toByte()
        // RPN 00 00 (Pitch Bend Sensitivity) + Data Entry MSB = semitones
        sendRawToDevice(deviceId, byteArrayOf(ccStatus, 101, 0))
        sendRawToDevice(deviceId, byteArrayOf(ccStatus, 100, 0))
        sendRawToDevice(deviceId, byteArrayOf(ccStatus, 6, semi))
        sendRawToDevice(deviceId, byteArrayOf(ccStatus, 38, 0))
        appendLog("OUT", "PB Range Ch${channel + 1} +/-${semitones}st")
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun release() {
        midiManager?.unregisterDeviceCallback(deviceCallback)
        activeOutputPort?.runCatching { close() }
        openInputPorts.values.forEach { it.runCatching { close() } }
        openDevices.values.forEach { it.runCatching { close() } }
        openInputPorts.clear()
        openDevices.clear()
    }

    private fun sendRawToDevice(deviceId: Int, data: ByteArray) {
        val existingPort = openInputPorts[deviceId]
        if (existingPort != null) {
            runCatching { existingPort.send(data, 0, data.size) }
            return
        }
        val manager = midiManager ?: return
        @Suppress("DEPRECATION")
        val info = manager.devices.firstOrNull { it.id == deviceId } ?: return
        if (info.inputPortCount <= 0) return

        openOrGetDevice(info) { device ->
            val port = openInputPorts.getOrPut(deviceId) {
                device.openInputPort(0) ?: return@openOrGetDevice
            }
            runCatching { port.send(data, 0, data.size) }
        }
    }

    private fun openOrGetDevice(info: MidiDeviceInfo, onReady: (MidiDevice) -> Unit) {
        val cached = openDevices[info.id]
        if (cached != null) {
            onReady(cached)
            return
        }
        midiManager?.openDevice(
            info,
            { device ->
                if (device != null) {
                    openDevices[info.id] = device
                    onReady(device)
                }
            },
            mainHandler,
        )
    }

    private fun closeDeviceResources(deviceId: Int) {
        openInputPorts.remove(deviceId)?.runCatching { close() }
        openDevices.remove(deviceId)?.runCatching { close() }
    }

    private fun parseIncomingBytes(msg: ByteArray, offset: Int, count: Int) {
        var i = offset
        val end = (offset + count).coerceAtMost(msg.size)
        while (i < end) {
            val status = msg[i].toInt() and 0xFF
            if (status < 0x80) {
                i++
                continue
            }
            val cmd = status and 0xF0
            val ch = status and 0x0F
            when (cmd) {
                0x90 -> {
                    if (i + 2 < end) {
                        val pitch = msg[i + 1].toInt() and 0x7F
                        val vel = msg[i + 2].toInt() and 0x7F
                        val isOn = vel > 0
                        _incomingEvents.tryEmit(IncomingMidiEvent(isOn, ch, pitch, vel))
                        appendLog("IN", "${if (isOn) "NoteOn" else "NoteOff"} Ch${ch + 1} ${MidiPitchHelper.pitchToNoteName(pitch)} v=$vel")
                        i += 3
                    } else break
                }
                0x80 -> {
                    if (i + 2 < end) {
                        val pitch = msg[i + 1].toInt() and 0x7F
                        _incomingEvents.tryEmit(IncomingMidiEvent(false, ch, pitch, 0))
                        appendLog("IN", "NoteOff Ch${ch + 1} ${MidiPitchHelper.pitchToNoteName(pitch)}")
                        i += 3
                    } else break
                }
                0xB0 -> {
                    if (i + 2 < end) {
                        val cc = msg[i + 1].toInt() and 0x7F
                        val value = msg[i + 2].toInt() and 0x7F
                        appendLog("IN", "CC#$cc=$value Ch${ch + 1}")
                        i += 3
                    } else break
                }
                0xE0 -> {
                    if (i + 2 < end) {
                        val lsb = msg[i + 1].toInt() and 0x7F
                        val msb = msg[i + 2].toInt() and 0x7F
                        val bend14 = ((msb shl 7) or lsb) - 8192
                        _incomingEvents.tryEmit(IncomingMidiEvent(false, ch, 0, 0, pitchBendValue = bend14))
                        appendLog("IN", "PitchBend Ch${ch + 1} $bend14")
                        i += 3
                    } else break
                }
                0xC0, 0xD0 -> i += 2
                else -> i += 1
            }
        }
    }

    private fun appendLog(direction: String, summary: String) {
        val entry = MidiLogEntry(
            id = logIdGen.getAndIncrement(),
            timestampLabel = timeFmt.format(Date()),
            direction = direction,
            messageSummary = summary,
        )
        _logs.value = (listOf(entry) + _logs.value).take(80)
    }
}
