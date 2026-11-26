package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GridSnap
import com.example.model.MidiPitchHelper
import com.example.model.MidiProject
import com.example.model.MidiTrack
import com.example.model.displayChannelNumber
import com.example.ui.theme.GridBarLine
import com.example.ui.theme.GridLine
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RackCard
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackAmber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class DrumPieceKind {
    CYMBAL,
    DRUMHEAD,
    SNARE,
    KICK,
}

private data class DrumKitPiece(
    val id: String,
    val label: String,
    val pitch: Int,
    val normX: Float,
    val normY: Float,
    val normRadius: Float,
    val zOrder: Float,
    val kind: DrumPieceKind,
)

private val OVERHEAD_DRUM_KIT = listOf(
    // Bottom Double Kick
    DrumKitPiece("kick_l", "KICK", 36, 0.34f, 0.81f, 0.155f, 1.0f, DrumPieceKind.KICK),
    DrumKitPiece("kick_r", "KICK", 35, 0.67f, 0.81f, 0.155f, 1.0f, DrumPieceKind.KICK),
    // Rack Toms & Floor Tom
    DrumKitPiece("floor", "FLOOR", 41, 0.13f, 0.64f, 0.132f, 2.0f, DrumPieceKind.DRUMHEAD),
    DrumKitPiece("tom_mid", "TOM", 47, 0.37f, 0.39f, 0.105f, 2.0f, DrumPieceKind.DRUMHEAD),
    DrumKitPiece("tom_hi", "TOM", 50, 0.53f, 0.33f, 0.105f, 2.0f, DrumPieceKind.DRUMHEAD),
    DrumKitPiece("tom_lo", "TOM", 45, 0.69f, 0.42f, 0.112f, 2.0f, DrumPieceKind.DRUMHEAD),
    // Center Snare
    DrumKitPiece("snare", "SNARE", 38, 0.51f, 0.61f, 0.138f, 2.5f, DrumPieceKind.SNARE),
    // Top & Side Metallic Cymbals
    DrumKitPiece("open_hh", "OPEN HH", 46, 0.88f, 0.74f, 0.112f, 3.0f, DrumPieceKind.CYMBAL),
    DrumKitPiece("close_hh", "CLOSE HH", 42, 0.86f, 0.50f, 0.108f, 3.2f, DrumPieceKind.CYMBAL),
    DrumKitPiece("crash_l", "CRASH", 49, 0.21f, 0.22f, 0.145f, 3.4f, DrumPieceKind.CYMBAL),
    DrumKitPiece("splash", "SPLASH", 55, 0.42f, 0.15f, 0.095f, 3.5f, DrumPieceKind.CYMBAL),
    DrumKitPiece("crash_r", "CRASH", 57, 0.63f, 0.19f, 0.135f, 3.4f, DrumPieceKind.CYMBAL),
    DrumKitPiece("ride", "RIDE", 51, 0.85f, 0.24f, 0.152f, 3.6f, DrumPieceKind.CYMBAL),
)

@Composable
fun LiveDrumKitStage(
    project: MidiProject,
    activeTrack: MidiTrack?,
    drumNoteCount: Int,
    gridSnap: GridSnap,
    isPlaying: Boolean,
    isRecording: Boolean,
    playheadTick: Long,
    onToggleRecord: () -> Unit,
    onDrumHit: (pitch: Int, velocity: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val hitTimestamps = remember { mutableStateMapOf<String, Long>() }
    var frameNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lastHitText = remember { androidx.compose.runtime.mutableStateOf("Ketuk drum atau simbal (multi-touch aktif)") }
    var canvasSize by remember { androidx.compose.runtime.mutableStateOf(IntSize.Zero) }

    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis {
                frameNowMs = System.currentTimeMillis()
            }
        }
    }

    val labelStyle = remember {
        TextStyle(
            fontFamily = SpaceGroteskFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.7.sp,
        )
    }

    val ticksPerBeat = project.ppqn.coerceAtLeast(1)
    val totalBeats = playheadTick / ticksPerBeat
    val currentBar = (totalBeats / project.timeSigNumerator) + 1
    val currentBeat = (totalBeats % project.timeSigNumerator) + 1
    val channelDisplay = displayChannelNumber(activeTrack?.midiChannel ?: 9)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .testTag("live_drum_kit_stage"),
    ) {
        // Live Drum Kit Telemetry & Record Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SlatePanel)
                .border(0.5.dp, GridLine)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(NeonCyan.copy(alpha = 0.16f))
                        .border(1.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "CH $channelDisplay • KIT DRUM",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = NeonCyan,
                    )
                }
                Text(
                    text = "Bar $currentBar:$currentBeat • Snap ${gridSnap.label} • $drumNoteCount hit",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = TextSecondary,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = lastHitText.value,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    maxLines = 1,
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isRecording) NeonCrimson.copy(alpha = 0.25f) else RackCard)
                        .border(1.dp, if (isRecording) NeonCrimson else GridLine, RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleRecord)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("drum_stage_record_chip"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.FiberManualRecord,
                        contentDescription = "Rekam Drum",
                        tint = if (isRecording) NeonCrimson else TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (isRecording && isPlaying) "MEREKAM" else if (isRecording) "REC SIAP" else "REKAM",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isRecording) NeonCrimson else TextSecondary,
                    )
                }
            }
        }

        // Responsive Overhead 12-Piece Multi-Touch Drum Stage
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF171E2C), ObsidianBg),
                    ),
                )
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(OVERHEAD_DRUM_KIT) {
                        awaitPointerEventScope {
                            val activePointers = mutableSetOf<PointerId>()
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { change ->
                                    if (change.pressed && change.id !in activePointers) {
                                        activePointers.add(change.id)
                                        val hitPiece = findTopDrumPiece(
                                            pos = change.position,
                                            stageSize = canvasSize,
                                            pieces = OVERHEAD_DRUM_KIT,
                                        )
                                        if (hitPiece != null) {
                                            hitTimestamps[hitPiece.id] = System.currentTimeMillis()
                                            val vel = computeExpressiveVelocity(change.position, hitPiece, canvasSize)
                                            lastHitText.value = "${hitPiece.label} (${MidiPitchHelper.pitchToLabel(hitPiece.pitch, true)}) v=$vel"
                                            onDrumHit(hitPiece.pitch, vel)
                                        }
                                        change.consume()
                                    } else if (!change.pressed) {
                                        activePointers.remove(change.id)
                                    }
                                }
                            }
                        }
                    }
                    .testTag("drum_stage_canvas"),
            ) {
                // Ribbed studio drum mat texture
                val stripeGap = 14f
                var y = 0f
                while (y < size.height) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.025f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 2f,
                    )
                    y += stripeGap
                }

                // Subtle stage spotlight under center Snare/Kick
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(NeonCyan.copy(alpha = 0.09f), Color.Transparent),
                        center = Offset(size.width * 0.51f, size.height * 0.62f),
                        radius = size.minDimension * 0.55f,
                    ),
                    center = Offset(size.width * 0.51f, size.height * 0.62f),
                    radius = size.minDimension * 0.55f,
                )

                val unit = minOf(size.width * 0.92f, size.height * 1.05f)
                val sortedPieces = OVERHEAD_DRUM_KIT.sortedBy { it.zOrder }

                sortedPieces.forEach { piece ->
                    val center = Offset(size.width * piece.normX, size.height * piece.normY)
                    val baseR = unit * piece.normRadius
                    val elapsed = (frameNowMs - (hitTimestamps[piece.id] ?: 0L)).coerceAtLeast(0L)
                    val hitPulse = if (elapsed in 1..190) 1f - (elapsed / 190f) else 0f
                    val drawR = baseR * (1f + 0.055f * hitPulse)

                    when (piece.kind) {
                        DrumPieceKind.CYMBAL -> drawMetallicCymbal(piece, center, drawR, hitPulse, textMeasurer, labelStyle)
                        DrumPieceKind.DRUMHEAD -> drawNeonDrumhead(piece, center, drawR, hitPulse, isSnare = false, isKick = false, textMeasurer, labelStyle)
                        DrumPieceKind.SNARE -> drawNeonDrumhead(piece, center, drawR, hitPulse, isSnare = true, isKick = false, textMeasurer, labelStyle)
                        DrumPieceKind.KICK -> drawNeonDrumhead(piece, center, drawR, hitPulse, isSnare = false, isKick = true, textMeasurer, labelStyle)
                    }
                }
            }
        }
    }
}


private fun pieceGeometry(piece: DrumKitPiece, stageSize: IntSize): Pair<Offset, Float> {
    val w = stageSize.width.toFloat().coerceAtLeast(1f)
    val h = stageSize.height.toFloat().coerceAtLeast(1f)
    val unit = minOf(w * 0.92f, h * 1.05f)
    return Offset(w * piece.normX, h * piece.normY) to (unit * piece.normRadius)
}

private fun findTopDrumPiece(
    pos: Offset,
    stageSize: IntSize,
    pieces: List<DrumKitPiece>,
): DrumKitPiece? {
    return pieces
        .sortedByDescending { it.zOrder }
        .firstOrNull { piece ->
            val (center, radius) = pieceGeometry(piece, stageSize)
            hypot(pos.x - center.x, pos.y - center.y) <= radius * 1.04f
        }
}

private fun computeExpressiveVelocity(
    pos: Offset,
    piece: DrumKitPiece,
    stageSize: IntSize,
): Int {
    val (center, radius) = pieceGeometry(piece, stageSize)
    val distRatio = (hypot(pos.x - center.x, pos.y - center.y) / radius.coerceAtLeast(1f)).coerceIn(0f, 1f)
    return (122 - (distRatio * 24f)).roundToInt().coerceIn(88, 125)
}

private fun DrawScope.drawMetallicCymbal(
    piece: DrumKitPiece,
    center: Offset,
    radius: Float,
    hitPulse: Float,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
) {
    // Drop shadow
    drawCircle(
        color = Color.Black.copy(alpha = 0.55f),
        radius = radius * 1.04f,
        center = Offset(center.x + 4f, center.y + 6f),
    )

    // Brushed metallic bronze sweep sheen
    drawCircle(
        brush = Brush.sweepGradient(
            colors = listOf(
                Color(0xFF7B4E1E),
                Color(0xFFE7BA73),
                Color(0xFFFBE2A8),
                Color(0xFFA9702D),
                Color(0xFF6A4016),
                Color(0xFFD99E52),
                Color(0xFF7B4E1E),
            ),
            center = center,
        ),
        radius = radius,
        center = center,
    )

    // Lathe concentric grooves
    listOf(0.86f, 0.72f, 0.58f, 0.44f).forEach { factor ->
        drawCircle(
            color = Color(0xFF53310F).copy(alpha = 0.35f),
            radius = radius * factor,
            center = center,
            style = Stroke(width = 1.4f),
        )
    }

    // Impact glow ring
    if (hitPulse > 0f) {
        drawCircle(
            color = NeonCyan.copy(alpha = 0.55f * hitPulse),
            radius = radius * (1.02f + 0.08f * (1f - hitPulse)),
            center = center,
            style = Stroke(width = 5f * hitPulse),
        )
    }

    // Outer metallic edge
    drawCircle(
        color = if (hitPulse > 0f) Color(0xFFFFF3C4) else Color(0xFFF3CA80).copy(alpha = 0.7f),
        radius = radius,
        center = center,
        style = Stroke(width = 2.2f),
    )

    // Center raised bell & chrome wingnut
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF1C1), Color(0xFF9C692B)),
            center = center,
            radius = radius * 0.24f,
        ),
        radius = radius * 0.22f,
        center = center,
    )
    drawCircle(
        color = Color(0xFF1F242D),
        radius = radius * 0.075f,
        center = center,
    )

    // Label tucked cleanly near lower rim
    val layout = textMeasurer.measure(
        text = piece.label,
        style = labelStyle.copy(
            color = Color(0xFF181108),
            fontSize = if (radius < 54f) 9.sp else 11.sp,
        ),
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(
            x = center.x - layout.size.width * 0.5f,
            y = center.y + radius * 0.44f - layout.size.height * 0.5f,
        ),
    )
}

private fun DrawScope.drawNeonDrumhead(
    piece: DrumKitPiece,
    center: Offset,
    radius: Float,
    hitPulse: Float,
    isSnare: Boolean,
    isKick: Boolean,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
) {
    val accent = if (isKick) TrackAmber else NeonCyan

    // Stage shadow
    drawCircle(
        color = Color.Black.copy(alpha = 0.6f),
        radius = radius * 1.05f,
        center = Offset(center.x, center.y + 5f),
    )

    // Outer dark chrome tension hoop
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF3E4B63), Color(0xFF171D29)),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )

    // Tension lug nuts around rim
    val lugCount = 8
    for (i in 0 until lugCount) {
        val angle = (i * 2.0 * PI / lugCount).toFloat()
        val lx = center.x + cos(angle) * radius * 0.94f
        val ly = center.y + sin(angle) * radius * 0.94f
        drawCircle(
            color = Color(0xFF94A3B8),
            radius = (radius * 0.032f).coerceAtLeast(2.2f),
            center = Offset(lx, ly),
        )
    }

    // Main dark drumhead skin
    val headRadius = radius * 0.87f
    drawCircle(
        brush = Brush.radialGradient(
            colors = when {
                isSnare -> listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF1D2638))
                isKick -> listOf(Color(0xFF232C3F), Color(0xFF111622))
                else -> listOf(Color(0xFF1E283B), Color(0xFF121824))
            },
            center = center,
            radius = headRadius,
        ),
        radius = headRadius,
        center = center,
    )

    // Dark neon outer dampener ring (matching reference dark/cyan studio look)
    drawCircle(
        color = accent.copy(alpha = 0.35f + 0.55f * hitPulse),
        radius = radius * 0.77f,
        center = center,
        style = Stroke(width = radius * 0.11f),
    )

    if (isSnare) {
        drawCircle(
            color = Color(0xFFF1F5F9),
            radius = radius * 0.56f,
            center = center,
        )
    }

    // Impact shockwave ripple inside head
    if (hitPulse > 0f) {
        drawCircle(
            color = accent.copy(alpha = 0.45f * hitPulse),
            radius = headRadius * (0.35f + 0.65f * (1f - hitPulse)),
            center = center,
            style = Stroke(width = 4f),
        )
    }

    // Crisp rim highlight
    drawCircle(
        color = if (hitPulse > 0f) accent else GridBarLine,
        radius = radius,
        center = center,
        style = Stroke(width = if (hitPulse > 0f) 3f else 1.8f),
    )

    // Center badge & label
    if (isKick) {
        drawCircle(
            color = Color(0xFFCBD5E1),
            radius = radius * 0.33f,
            center = center,
        )
    }

    val labelColor = when {
        isSnare || isKick -> Color(0xFF0B0E14)
        hitPulse > 0f -> Color.White
        else -> accent
    }
    val layout = textMeasurer.measure(
        text = piece.label,
        style = labelStyle.copy(
            color = labelColor,
            fontSize = if (radius < 54f) 10.sp else 12.sp,
        ),
    )
    val labelY = if (isSnare) center.y + radius * 0.60f - layout.size.height * 0.5f
    else if (isKick) center.y - layout.size.height * 0.5f
    else center.y + radius * 0.50f - layout.size.height * 0.5f

    drawText(
        textLayoutResult = layout,
        topLeft = Offset(
            x = center.x - layout.size.width * 0.5f,
            y = labelY,
        ),
    )
}
