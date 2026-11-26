package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ExternalMidiDeviceUi
import com.example.model.MidiLogEntry
import com.example.model.MidiTrack
import com.example.model.displayChannelNumber
import com.example.ui.theme.GridLine
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RackCard
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackEmerald

@Composable
fun MidiHardwareContent(
    isMidiSupported: Boolean,
    devices: List<ExternalMidiDeviceUi>,
    connectedInputDeviceId: Int?,
    activeTrack: MidiTrack?,
    logs: List<MidiLogEntry>,
    onRefresh: () -> Unit,
    onSelectInputDevice: (Int?) -> Unit,
    onSelectOutputDeviceForTrack: (Int?, String?) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Cable, contentDescription = null, tint = NeonCyan)
                Column {
                    Text("Perangkat MIDI Eksternal", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text(
                        text = if (isMidiSupported) {
                            "${devices.size} perangkat USB/BLE/Virtual terdeteksi"
                        } else {
                            "Perangkat Android ini tidak melaporkan fitur sistem MIDI"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("refresh_midi_devices_button"),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Segarkan perangkat MIDI", tint = NeonCyan)
            }
        }

        // Input MIDI Controller Section (Recording & Live Audition)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SlatePanel)
                .border(1.dp, GridLine, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Input MIDI (Keyboard / Controller Masuk)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(
                "Pilih perangkat eksternal untuk merekam langsung ke Piano Roll atau memainkan synth aktif.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )

            val outputPortDevices = devices.filter { it.hasOutputPort }
            if (outputPortDevices.isEmpty()) {
                Text(
                    "Belum ada perangkat MIDI Input terhubung. Sambungkan keyboard USB-OTG atau controller BLE MIDI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                outputPortDevices.forEach { dev ->
                    val selected = connectedInputDeviceId == dev.id
                    DeviceSelectRow(
                        name = dev.name,
                        subtitle = dev.manufacturer,
                        selected = selected,
                        onClick = { onSelectInputDevice(if (selected) null else dev.id) },
                    )
                }
            }
        }

        // Output MIDI Routing Section (Per Active Track)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SlatePanel)
                .border(1.dp, GridLine, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = activeTrack?.let { "Output MIDI Track Aktif (${it.name} • Ch ${displayChannelNumber(it.midiChannel)})" }
                    ?: "Output MIDI Track Aktif (-)",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            Text(
                "Kirim pesan Note On/Off dari track ini ke synth hardware atau DAW eksternal.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )

            val inputPortDevices = devices.filter { it.hasInputPort }
            DeviceSelectRow(
                name = "Synth Internal Saja",
                subtitle = "Tidak mengirim ke perangkat eksternal",
                selected = activeTrack?.externalOutputDeviceId == null,
                onClick = { onSelectOutputDeviceForTrack(null, null) },
            )
            inputPortDevices.forEach { dev ->
                val selected = activeTrack?.externalOutputDeviceId == dev.id
                DeviceSelectRow(
                    name = dev.name,
                    subtitle = "${dev.manufacturer} • Port Input",
                    selected = selected,
                    onClick = { onSelectOutputDeviceForTrack(dev.id, dev.name) },
                )
            }
        }

        // Live MIDI Message Monitor
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianBg)
                .border(1.dp, GridLine, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Monitor Pesan MIDI Langsung", style = MaterialTheme.typography.titleSmall, color = NeonViolet)
                OutlinedButton(onClick = onClearLogs) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bersihkan")
                }
            }
            if (logs.isEmpty()) {
                Text(
                    "Belum ada lalu lintas pesan MIDI...",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted,
                )
            } else {
                logs.take(16).forEach { log ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(log.timestampLabel, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text(
                            log.direction,
                            style = MaterialTheme.typography.labelSmall,
                            color = when (log.direction) {
                                "IN" -> TrackEmerald
                                "OUT" -> NeonCyan
                                else -> NeonViolet
                            },
                        )
                        Text(log.messageSummary, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceSelectRow(
    name: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) NeonCyan.copy(alpha = 0.14f) else RackCard)
            .border(1.dp, if (selected) NeonCyan else GridLine, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        if (selected) {
            Icon(Icons.Default.CheckCircle, contentDescription = "Terpilih", tint = NeonCyan)
        }
    }
}
