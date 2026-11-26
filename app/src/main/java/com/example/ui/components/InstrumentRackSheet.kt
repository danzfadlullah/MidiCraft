package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.audio.Sf2Preset
import com.example.model.DRUM_MIDI_CHANNEL
import com.example.model.MidiTrack
import com.example.model.SynthEngineType
import com.example.model.SynthParams
import com.example.model.displayChannelNumber
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.GridLine
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RackCard
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstrumentRackContent(
    track: MidiTrack,
    sf2Presets: List<Sf2Preset>,
    onUpdateParams: (SynthParams) -> Unit,
    onPickSoundFont: () -> Unit,
    onOpenSoundFontManager: () -> Unit,
    onSelectSf2Preset: (Sf2Preset) -> Unit,
    onAuditionNote: (Int, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val params = track.synthParams
    val trackColor = Color(track.colorHex)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = trackColor)
                Column {
                    Text(
                        text = "Rak Instrumen Virtual — ${track.name}",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Ch ${displayChannelNumber(track.midiChannel)} • ${params.engineType.subtitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        // Audition Pads
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val testNotes = if (track.midiChannel == 9) {
                listOf(36 to "Kick", 38 to "Snare", 42 to "Hi-Hat", 49 to "Crash")
            } else {
                listOf(60 to "C4", 64 to "E4", 67 to "G4", 72 to "C5")
            }
            testNotes.forEach { (pitch, label) ->
                OutlinedButton(
                    onClick = { onAuditionNote(pitch, true) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("audition_pad_$label"),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Synth Engine / VST-style Module Selector
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Modul Synth & Instrumen",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SynthEngineType.entries.forEach { engine ->
                    val selected = params.engineType == engine
                    FilterChip(
                        selected = selected,
                        onClick = { onUpdateParams(params.copy(engineType = engine)) },
                        label = { Text(engine.displayName) },
                        modifier = Modifier.testTag("engine_chip_${engine.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = trackColor.copy(alpha = 0.22f),
                            selectedLabelColor = trackColor,
                        ),
                    )
                }
            }
        }

        // SoundFont (.sf2) Integration Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(RackCard)
                .border(1.dp, if (params.engineType == SynthEngineType.SOUNDFONT_SF2) NeonViolet else GridLine, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.AudioFile, contentDescription = null, tint = NeonViolet)
                    Column {
                        Text("Dukungan SoundFont (.sf2)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            text = params.sf2FileName?.let { "Aktif: $it • ${params.sf2PresetName ?: ""}" }
                                ?: "Muat file .sf2 lokal untuk bank instrumen orkestra/synth realistis",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onPickSoundFont,
                    modifier = Modifier.weight(1f).testTag("load_soundfont_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonViolet, contentColor = Color.White),
                ) {
                    Text("Impor .sf2 Baru")
                }
                OutlinedButton(
                    onClick = onOpenSoundFontManager,
                    modifier = Modifier.weight(1f).testTag("open_sf2_manager_from_rack_button"),
                ) {
                    Text("Manajer .sf2", color = NeonViolet)
                }
            }

            if (sf2Presets.isNotEmpty()) {
                Text("Preset dalam SoundFont:", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sf2Presets.take(32).forEach { preset ->
                        val active = params.sf2Bank == preset.bank && params.sf2Program == preset.program
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) NeonViolet.copy(alpha = 0.25f) else ElevatedCard)
                                .border(1.dp, if (active) NeonViolet else GridLine, RoundedCornerShape(8.dp))
                                .clickable { onSelectSf2Preset(preset) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "${preset.program}: ${preset.name}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) NeonViolet else TextPrimary,
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = GridLine)

        // ADSR Envelope Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SlatePanel)
                .border(1.dp, GridLine, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("ADSR Envelope", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            RackSlider("Attack", "${params.attackMs.roundToInt()} ms", params.attackMs, 2f..800f, trackColor) {
                onUpdateParams(params.copy(attackMs = it))
            }
            RackSlider("Decay", "${params.decayMs.roundToInt()} ms", params.decayMs, 20f..1500f, trackColor) {
                onUpdateParams(params.copy(decayMs = it))
            }
            RackSlider("Sustain", "${(params.sustainLevel * 100).roundToInt()}%", params.sustainLevel, 0.05f..1f, trackColor) {
                onUpdateParams(params.copy(sustainLevel = it))
            }
            RackSlider("Release", "${params.releaseMs.roundToInt()} ms", params.releaseMs, 20f..2000f, trackColor) {
                onUpdateParams(params.copy(releaseMs = it))
            }
        }

        // Filter & Master FX Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SlatePanel)
                .border(1.dp, GridLine, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Filter & Efek Studio", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            RackSlider("Cutoff LPF", "${params.cutoffHz.roundToInt()} Hz", params.cutoffHz, 200f..12000f, NeonCyan) {
                onUpdateParams(params.copy(cutoffHz = it))
            }
            RackSlider("Detune", "${params.detuneCents.roundToInt()} ct", params.detuneCents, 0f..40f, NeonCyan) {
                onUpdateParams(params.copy(detuneCents = it))
            }
            RackSlider("Delay Mix", "${(params.delayMix * 100).roundToInt()}%", params.delayMix, 0f..0.8f, NeonViolet) {
                onUpdateParams(params.copy(delayMix = it))
            }
            RackSlider("Reverb Space", "${(params.reverbMix * 100).roundToInt()}%", params.reverbMix, 0f..0.8f, NeonViolet) {
                onUpdateParams(params.copy(reverbMix = it))
            }

            if (track.midiChannel != DRUM_MIDI_CHANNEL) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Rentang Pitch Bend (Semitone)",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(2, 5, 7, 12).forEach { semi ->
                        val selected = params.pitchBendRangeSemitones == semi
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdateParams(params.copy(pitchBendRangeSemitones = semi)) },
                            label = { Text("±$semi st") },
                            modifier = Modifier.testTag("pb_range_${semi}_chip"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonViolet.copy(alpha = 0.25f),
                                selectedLabelColor = NeonViolet,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RackSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = ObsidianBg,
            ),
        )
    }
}
