package com.example.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BottomLaneMode
import com.example.model.DRUM_MIDI_CHANNEL
import com.example.model.EditorTool
import com.example.model.GridSnap
import com.example.model.MidiNote
import com.example.model.MidiPitchHelper
import com.example.model.MidiProject
import com.example.model.MidiTrack
import com.example.model.PitchBendEvent
import com.example.ui.theme.BlackKeyDark
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.GridBarLine
import com.example.ui.theme.GridLine
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RackCard
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val DEFAULT_DRUM_PITCH_ROWS = listOf(
    59, 57, 56, 55, 54, 53, 52, 51, 50, 49, 48, 47, 45, 46, 44, 43, 42, 41, 40, 39, 38, 37, 36, 35,
)

private data class DragNotePreview(
    val noteId: String,
    val isResize: Boolean,
    val pitch: Int,
    val startTick: Long,
    val durationTicks: Long,
)

private data class WhiteKeySpan(
    val pitch: Int,
    val rowIdx: Int,
    val topRow: Float,
    val bottomRow: Float,
)

private fun whiteKeySpanForRow(
    pitch: Int,
    rowIdx: Int,
    lastRowIdx: Int,
): WhiteKeySpan {
    val (upExtend, downExtend) = when (pitch.mod(12)) {
        0 -> 0.5f to 1.0f // C: black C# above, white B below
        2 -> 0.5f to 1.5f // D: black D# above, black C# below
        4 -> 0.0f to 1.5f // E: white F above, black D# below
        5 -> 0.5f to 1.0f // F: black F# above, white E below
        7 -> 0.5f to 1.5f // G: black G# above, black F# below
        9 -> 0.5f to 1.5f // A: black A# above, black G# below
        11 -> 0.0f to 1.5f // B: white C above, black A# below
        else -> 0.0f to 1.0f
    }
    val top = (rowIdx - upExtend).coerceAtLeast(0f)
    val bottom = (rowIdx + downExtend).coerceAtMost((lastRowIdx + 1).toFloat())
    return WhiteKeySpan(pitch = pitch, rowIdx = rowIdx, topRow = top, bottomRow = bottom)
}

private fun findPitchAtKeyboardOffset(
    offset: Offset,
    keyWidthPx: Float,
    rowHeightPx: Float,
    pitchRows: List<Int>,
    isDrumTrack: Boolean,
): Int {
    val rawRow = (offset.y / rowHeightPx).toInt().coerceIn(0, pitchRows.lastIndex)
    if (isDrumTrack) {
        return pitchRows[rawRow]
    }
    val blackKeyWidth = keyWidthPx * 0.58f
    val rawPitch = pitchRows[rawRow]
    if (offset.x <= blackKeyWidth && MidiPitchHelper.isBlackKey(rawPitch)) {
        return rawPitch
    }
    val rowFloat = offset.y / rowHeightPx
    for (idx in pitchRows.indices) {
        val p = pitchRows[idx]
        if (!MidiPitchHelper.isBlackKey(p)) {
            val span = whiteKeySpanForRow(p, idx, pitchRows.lastIndex)
            if (rowFloat >= span.topRow && rowFloat <= span.bottomRow) {
                return p
            }
        }
    }
    return rawPitch
}

@Composable
fun PianoRoll(
    project: MidiProject,
    activeTrack: MidiTrack?,
    notes: List<MidiNote>,
    selectedNoteIds: Set<String>,
    activeTool: EditorTool,
    gridSnap: GridSnap,
    playheadTick: Long,
    zoomX: Float,
    onAddNote: (pitch: Int, startTick: Long, durationTicks: Long) -> Unit,
    onDeleteNote: (noteId: String) -> Unit,
    onToggleSelectNote: (noteId: String) -> Unit,
    onMoveOrResizeNote: (noteId: String, pitch: Int, startTick: Long, durationTicks: Long) -> Unit,
    onUpdateVelocity: (noteId: String, velocity: Int) -> Unit,
    onSeekPlayhead: (tick: Long) -> Unit,
    onAuditionKey: (pitch: Int, isDown: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onTapAuditionPitch: ((pitch: Int) -> Unit)? = null,
    pitchBendEvents: List<PitchBendEvent> = emptyList(),
    bottomLaneMode: BottomLaneMode = BottomLaneMode.VELOCITY,
    onBottomLaneModeChange: (BottomLaneMode) -> Unit = {},
    onUpsertPitchBend: (tick: Long, value: Int) -> Unit = { _, _ -> },
    onDeletePitchBend: (eventId: String) -> Unit = {},
    onClearPitchBend: () -> Unit = {},
    isPlaying: Boolean = false,
    autoRollEnabled: Boolean = true,
) {
    val isDrumTrack = activeTrack?.midiChannel == DRUM_MIDI_CHANNEL
    val minNotePitch = notes.minOfOrNull { it.pitch } ?: 48
    val maxNotePitch = notes.maxOfOrNull { it.pitch } ?: 84
    val extraDrumPitches = remember(isDrumTrack, notes) {
        if (!isDrumTrack) emptyList() else notes.map { it.pitch }.distinct().sortedDescending()
    }
    val pitchRows = remember(isDrumTrack, minNotePitch, maxNotePitch, extraDrumPitches) {
        if (isDrumTrack) {
            (extraDrumPitches + DEFAULT_DRUM_PITCH_ROWS).distinct().sortedDescending()
        } else {
            val topPitch = maxOf(108, maxNotePitch).coerceIn(0, 127)
            val bottomPitch = minOf(21, minNotePitch).coerceIn(0, topPitch)
            (topPitch downTo bottomPitch).toList()
        }
    }
    val rowHeightDp = if (isDrumTrack) 34.dp else 26.dp
    val keyColumnWidthDp = if (isDrumTrack) 92.dp else 78.dp

    val ticksPerBeat = project.ppqn.toFloat().coerceAtLeast(1f)
    val beatsPerBar = (project.timeSigNumerator * 4f / project.timeSigDenominator).coerceAtLeast(1f)
    val totalBeats = project.totalBars * beatsPerBar
    val totalTicks = (totalBeats * ticksPerBeat).toLong()

    val density = LocalDensity.current
    val pxPerBeat = with(density) { (64.dp * zoomX).toPx() }
    val rowHeightPx = with(density) { rowHeightDp.toPx() }
    val keyColumnWidthPx = with(density) { keyColumnWidthDp.toPx() }
    val resizeEdgeHandlePx = with(density) { 16.dp.toPx() }
    val totalCanvasWidthDp = with(density) { (totalBeats * pxPerBeat).toDp() }
    val totalCanvasHeightDp = rowHeightDp * pitchRows.size

    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState(initial = 0)
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var centeredTrackKey by remember { mutableStateOf<String?>(null) }
    val trackColor = activeTrack?.let { Color(it.colorHex) } ?: NeonCyan
    val textMeasurer = rememberTextMeasurer()

    // Center vertical scroll around active track's notes when opening or switching tracks
    LaunchedEffect(activeTrack?.id, isDrumTrack, viewportHeightPx) {
        val trackKey = "${activeTrack?.id ?: "none"}:$isDrumTrack"
        if (viewportHeightPx > 0 && centeredTrackKey != trackKey && pitchRows.isNotEmpty()) {
            val targetPitch = if (notes.isNotEmpty()) {
                val sorted = notes.map { it.pitch }.sorted()
                sorted[sorted.size / 2]
            } else {
                if (isDrumTrack) pitchRows.first() else 60
            }
            val targetIdx = pitchRows.indexOf(targetPitch).takeIf { it >= 0 } ?: 0
            val targetCenterPx = (targetIdx + 0.5f) * rowHeightPx
            val desiredScroll = (targetCenterPx - viewportHeightPx * 0.45f)
                .roundToInt()
                .coerceIn(0, vScroll.maxValue.coerceAtLeast(0))
            vScroll.scrollTo(desiredScroll)
            centeredTrackKey = trackKey
        }
    }

    // Auto-Roll horizontal follow during playback without fighting manual touch scrolls
    val latestPlayheadTick by rememberUpdatedState(playheadTick)
    val latestPxPerBeat by rememberUpdatedState(pxPerBeat)
    val latestViewportWidthPx by rememberUpdatedState(viewportWidthPx)

    LaunchedEffect(isPlaying, autoRollEnabled) {
        if (!isPlaying || !autoRollEnabled) return@LaunchedEffect
        while (isActive) {
            withFrameNanos { }
            val vpWidth = latestViewportWidthPx
            if (vpWidth <= 0 || hScroll.isScrollInProgress) continue
            val phX = (latestPlayheadTick / ticksPerBeat) * latestPxPerBeat
            val cur = hScroll.value.toFloat()
            val rightThreshold = cur + vpWidth * 0.72f
            if (phX > rightThreshold || phX < cur) {
                val targetX = (phX - vpWidth * 0.18f)
                    .roundToInt()
                    .coerceIn(0, hScroll.maxValue.coerceAtLeast(0))
                val delta = abs(targetX - hScroll.value)
                if (delta > 3) {
                    if (delta > vpWidth * 1.4f) {
                        hScroll.scrollTo(targetX)
                    } else {
                        hScroll.animateScrollTo(
                            value = targetX,
                            animationSpec = tween(durationMillis = 240),
                        )
                    }
                }
            }
        }
    }

    // When stopped/seeked offscreen while paused, follow playhead if Auto-Roll is enabled
    LaunchedEffect(playheadTick) {
        if (!isPlaying && autoRollEnabled && viewportWidthPx > 0 && !hScroll.isScrollInProgress) {
            val phX = (playheadTick / ticksPerBeat) * pxPerBeat
            if (phX < hScroll.value || phX > hScroll.value + viewportWidthPx) {
                val targetX = (phX - viewportWidthPx * 0.18f)
                    .roundToInt()
                    .coerceIn(0, hScroll.maxValue.coerceAtLeast(0))
                if (abs(targetX - hScroll.value) > 4) {
                    hScroll.animateScrollTo(targetX)
                }
            }
        }
    }

    var activePreviewPitch by remember { mutableStateOf<Int?>(null) }
    var dragPreview by remember { mutableStateOf<DragNotePreview?>(null) }
    var dragAccumX by remember { mutableFloatStateOf(0f) }
    var dragAccumY by remember { mutableFloatStateOf(0f) }

    val keyLabelStyle = remember {
        TextStyle(
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
        )
    }
    val rulerBarStyle = remember {
        TextStyle(
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextSecondary,
        )
    }
    val noteBadgeStyle = remember {
        TextStyle(
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = ObsidianBg,
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .testTag("piano_roll"),
    ) {
        // Timeline Bar/Beat Ruler
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(SlatePanel)
                .border(0.5.dp, GridLine),
        ) {
            Box(
                modifier = Modifier
                    .width(keyColumnWidthDp)
                    .fillMaxHeight()
                    .background(RackCard)
                    .border(0.5.dp, GridLine),
                contentAlignment = Alignment.Center,
            ) {
                val cornerLabel = activePreviewPitch?.let { pitch ->
                    MidiPitchHelper.pitchToLabel(pitch, isDrumTrack)
                } ?: if (isDrumTrack) "CH10 DRUM" else "PIANO"
                val isPreviewing = activePreviewPitch != null
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isPreviewing) NeonCyan.copy(alpha = 0.2f) else Color.Transparent)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = cornerLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPreviewing) NeonCyan else TextSecondary,
                        maxLines = 1,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(hScroll)
                    .pointerInput(totalTicks, pxPerBeat) {
                        detectTapGestures { offset ->
                            val tappedTick = ((offset.x / pxPerBeat) * ticksPerBeat)
                                .toLong()
                                .coerceIn(0L, totalTicks)
                            onSeekPlayhead(tappedTick)
                        }
                    },
            ) {
                Canvas(
                    modifier = Modifier
                        .width(totalCanvasWidthDp)
                        .fillMaxHeight(),
                ) {
                    val totalBars = project.totalBars
                    val barWidthPx = beatsPerBar * pxPerBeat
                    val visLeft = (hScroll.value - barWidthPx).coerceAtLeast(0f)
                    val visRight = (hScroll.value + (if (viewportWidthPx > 0) viewportWidthPx.toFloat() else 2400f) + barWidthPx)
                    val firstBar = (visLeft / barWidthPx).toInt().coerceIn(0, (totalBars - 1).coerceAtLeast(0))
                    val lastBar = (visRight / barWidthPx).toInt().coerceIn(firstBar, (totalBars - 1).coerceAtLeast(0))

                    for (bar in firstBar..lastBar) {
                        val barX = bar * barWidthPx
                        drawLine(
                            color = GridBarLine,
                            start = Offset(barX, 0f),
                            end = Offset(barX, size.height),
                            strokeWidth = 2f,
                        )
                        val barLabel = textMeasurer.measure(
                            text = "${bar + 1}",
                            style = rulerBarStyle,
                        )
                        drawText(
                            textLayoutResult = barLabel,
                            topLeft = Offset(barX + 5f, 5f),
                        )
                        for (b in 1 until beatsPerBar.toInt()) {
                            val bx = barX + b * pxPerBeat
                            drawLine(
                                color = GridLine,
                                start = Offset(bx, size.height * 0.45f),
                                end = Offset(bx, size.height),
                                strokeWidth = 1f,
                            )
                        }
                    }
                    if (project.loopEnabled) {
                        val lsX = (project.loopStartTick / ticksPerBeat) * pxPerBeat
                        val leX = (project.loopEndTick / ticksPerBeat) * pxPerBeat
                        drawRect(
                            color = NeonCyan.copy(alpha = 0.22f),
                            topLeft = Offset(lsX, 0f),
                            size = Size((leX - lsX).coerceAtLeast(4f), 6f),
                        )
                    }
                    val phX = (playheadTick / ticksPerBeat) * pxPerBeat
                    drawLine(
                        color = NeonCyan,
                        start = Offset(phX, 0f),
                        end = Offset(phX, size.height),
                        strokeWidth = 3f,
                    )
                }
            }
        }

        // Main Piano Roll Grid (Vertical Staggered Piano Keyboard + Note Sequencing Canvas)
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            // Left Vertical Staggered Piano Keyboard / Drum Pad Strip
            Box(
                modifier = Modifier
                    .width(keyColumnWidthDp)
                    .fillMaxHeight()
                    .verticalScroll(vScroll)
                    .background(ObsidianBg)
                    .testTag("piano_keyboard_rail"),
            ) {
                Canvas(
                    modifier = Modifier
                        .width(keyColumnWidthDp)
                        .height(totalCanvasHeightDp)
                        .pointerInput(pitchRows, isDrumTrack, rowHeightPx, keyColumnWidthPx) {
                            detectTapGestures(
                                onPress = { offset ->
                                    val pressedPitch = findPitchAtKeyboardOffset(
                                        offset = offset,
                                        keyWidthPx = keyColumnWidthPx,
                                        rowHeightPx = rowHeightPx,
                                        pitchRows = pitchRows,
                                        isDrumTrack = isDrumTrack,
                                    )
                                    activePreviewPitch = pressedPitch
                                    onAuditionKey(pressedPitch, true)
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        onAuditionKey(pressedPitch, false)
                                        if (activePreviewPitch == pressedPitch) {
                                            activePreviewPitch = null
                                        }
                                    }
                                },
                            )
                        },
                ) {
                    if (isDrumTrack) {
                        pitchRows.forEachIndexed { idx, pitch ->
                            val y = idx * rowHeightPx
                            val isActive = activePreviewPitch == pitch
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = if (isActive) {
                                        listOf(NeonCyan.copy(alpha = 0.45f), ElevatedCard)
                                    } else {
                                        listOf(RackCard, SlatePanel)
                                    },
                                ),
                                topLeft = Offset(2f, y + 2f),
                                size = Size(size.width - 4f, rowHeightPx - 4f),
                                cornerRadius = CornerRadius(6f, 6f),
                            )
                            drawRoundRect(
                                color = if (isActive) NeonCyan else GridLine,
                                topLeft = Offset(2f, y + 2f),
                                size = Size(size.width - 4f, rowHeightPx - 4f),
                                cornerRadius = CornerRadius(6f, 6f),
                                style = Stroke(width = if (isActive) 2f else 1f),
                            )
                            val label = MidiPitchHelper.pitchToLabel(pitch, true)
                            val layout = textMeasurer.measure(
                                text = label,
                                style = keyLabelStyle.copy(color = if (isActive) NeonCyan else TextPrimary),
                            )
                            drawText(
                                textLayoutResult = layout,
                                topLeft = Offset(
                                    x = 8f,
                                    y = y + (rowHeightPx - layout.size.height) * 0.5f,
                                ),
                            )
                        }
                    } else {
                        val blackKeyWidth = size.width * 0.58f

                        // 1) Render interlocking White Keys across full width
                        pitchRows.forEachIndexed { idx, pitch ->
                            if (!MidiPitchHelper.isBlackKey(pitch)) {
                                val span = whiteKeySpanForRow(pitch, idx, pitchRows.lastIndex)
                                val topY = span.topRow * rowHeightPx
                                val bottomY = span.bottomRow * rowHeightPx
                                val keyH = (bottomY - topY).coerceAtLeast(4f)
                                val isActive = activePreviewPitch == pitch
                                val isOctaveRoot = pitch % 12 == 0

                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = when {
                                            isActive -> listOf(
                                                NeonCyan.copy(alpha = 0.55f),
                                                NeonCyan.copy(alpha = 0.25f),
                                            )
                                            isOctaveRoot -> listOf(Color(0xFF28344B), Color(0xFF33425E))
                                            else -> listOf(Color(0xFF1F283B), Color(0xFF29354D))
                                        },
                                    ),
                                    topLeft = Offset(0f, topY),
                                    size = Size(size.width - 2f, keyH),
                                )
                                // Crisp key separator line
                                drawLine(
                                    color = ObsidianBg,
                                    start = Offset(0f, bottomY),
                                    end = Offset(size.width, bottomY),
                                    strokeWidth = 1.5f,
                                )
                                // Subtle right bevel highlight on white key edge
                                drawLine(
                                    color = if (isActive) NeonCyan else Color.White.copy(alpha = 0.14f),
                                    start = Offset(size.width - 2f, topY),
                                    end = Offset(size.width - 2f, bottomY),
                                    strokeWidth = 2f,
                                )

                                // Label C octaves prominently + F markers subtly on right side
                                val semitone = pitch.mod(12)
                                if (isOctaveRoot || semitone == 5) {
                                    val label = MidiPitchHelper.pitchToNoteName(pitch)
                                    val layout = textMeasurer.measure(
                                        text = label,
                                        style = keyLabelStyle.copy(
                                            color = when {
                                                isActive -> Color.White
                                                isOctaveRoot -> NeonCyan
                                                else -> TextSecondary
                                            },
                                            fontWeight = if (isOctaveRoot) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                    )
                                    val centerRowY = idx * rowHeightPx + (rowHeightPx - layout.size.height) * 0.5f
                                    drawText(
                                        textLayoutResult = layout,
                                        topLeft = Offset(
                                            x = (size.width - layout.size.width - 7f).coerceAtLeast(blackKeyWidth + 4f),
                                            y = centerRowY.coerceIn(topY + 2f, (bottomY - layout.size.height - 2f).coerceAtLeast(topY + 2f)),
                                        ),
                                    )
                                }
                            }
                        }

                        // 2) Render raised staggered Black Keys overlaid on left 58%
                        pitchRows.forEachIndexed { idx, pitch ->
                            if (MidiPitchHelper.isBlackKey(pitch)) {
                                val topY = idx * rowHeightPx + 1.5f
                                val keyH = (rowHeightPx - 3f).coerceAtLeast(6f)
                                val isActive = activePreviewPitch == pitch

                                // Drop shadow under raised black key
                                drawRoundRect(
                                    color = Color.Black.copy(alpha = 0.55f),
                                    topLeft = Offset(0f, topY + 2f),
                                    size = Size(blackKeyWidth + 2.5f, keyH + 1.5f),
                                    cornerRadius = CornerRadius(4f, 4f),
                                )
                                // Black key body
                                drawRoundRect(
                                    brush = Brush.horizontalGradient(
                                        colors = if (isActive) {
                                            listOf(NeonCyan.copy(alpha = 0.85f), Color(0xFF0A4D5E))
                                        } else {
                                            listOf(BlackKeyDark, Color(0xFF171F2E))
                                        },
                                    ),
                                    topLeft = Offset(0f, topY),
                                    size = Size(blackKeyWidth, keyH),
                                    cornerRadius = CornerRadius(4f, 4f),
                                )
                                // Specular key cap border
                                drawRoundRect(
                                    color = if (isActive) NeonCyan else GridBarLine.copy(alpha = 0.7f),
                                    topLeft = Offset(0f, topY),
                                    size = Size(blackKeyWidth, keyH),
                                    cornerRadius = CornerRadius(4f, 4f),
                                    style = Stroke(width = if (isActive) 2f else 1f),
                                )
                                if (isActive) {
                                    val label = MidiPitchHelper.pitchToNoteName(pitch)
                                    val layout = textMeasurer.measure(
                                        text = label,
                                        style = keyLabelStyle.copy(color = Color.White, fontSize = 9.sp),
                                    )
                                    drawText(
                                        textLayoutResult = layout,
                                        topLeft = Offset(
                                            x = 5f,
                                            y = topY + (keyH - layout.size.height) * 0.5f,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Right Interactive Note Sequencing Grid Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onSizeChanged { size ->
                        viewportWidthPx = size.width
                        viewportHeightPx = size.height
                    }
                    .horizontalScroll(hScroll)
                    .verticalScroll(vScroll)
                    .testTag("piano_roll_canvas"),
            ) {
                Canvas(
                    modifier = Modifier
                        .width(totalCanvasWidthDp)
                        .height(totalCanvasHeightDp)
                        .pointerInput(notes, activeTool, gridSnap, pitchRows, pxPerBeat, rowHeightPx) {
                            detectTapGestures { offset ->
                                val rowIdx = (offset.y / rowHeightPx).toInt().coerceIn(0, pitchRows.lastIndex)
                                val tappedPitch = pitchRows[rowIdx]
                                val rawTick = ((offset.x / pxPerBeat) * ticksPerBeat).toLong().coerceAtLeast(0L)
                                val hitNote = notes.lastOrNull { n ->
                                    n.pitch == tappedPitch && rawTick in n.startTick..(n.startTick + n.durationTicks)
                                }

                                when (activeTool) {
                                    EditorTool.DRAW -> {
                                        if (hitNote != null) {
                                            onDeleteNote(hitNote.id)
                                        } else {
                                            val snapped = (rawTick / gridSnap.ticks) * gridSnap.ticks
                                            onAddNote(tappedPitch, snapped, gridSnap.ticks)
                                            if (onTapAuditionPitch != null) {
                                                onTapAuditionPitch(tappedPitch)
                                            } else {
                                                onAuditionKey(tappedPitch, true)
                                            }
                                        }
                                    }
                                    EditorTool.ERASE -> {
                                        if (hitNote != null) onDeleteNote(hitNote.id)
                                    }
                                    EditorTool.SELECT -> {
                                        if (hitNote != null) onToggleSelectNote(hitNote.id)
                                    }
                                    EditorTool.RESIZE -> {
                                        if (hitNote != null) {
                                            val nextDur = hitNote.durationTicks + gridSnap.ticks
                                            onMoveOrResizeNote(hitNote.id, hitNote.pitch, hitNote.startTick, nextDur)
                                        }
                                    }
                                }
                            }
                        }
                        .pointerInput(notes, activeTool, gridSnap, pitchRows, pxPerBeat, rowHeightPx, resizeEdgeHandlePx) {
                            detectDragGestures(
                                onDragStart = { startOffset ->
                                    val rowIdx = (startOffset.y / rowHeightPx).toInt().coerceIn(0, pitchRows.lastIndex)
                                    val pitch = pitchRows[rowIdx]
                                    val rawTick = ((startOffset.x / pxPerBeat) * ticksPerBeat).toLong()
                                    val hit = notes.lastOrNull { n ->
                                        n.pitch == pitch && rawTick in n.startTick..(n.startTick + n.durationTicks)
                                    }
                                    if (hit != null) {
                                        val noteStartPx = (hit.startTick / ticksPerBeat) * pxPerBeat
                                        val noteWidthPx = ((hit.durationTicks / ticksPerBeat) * pxPerBeat).coerceAtLeast(10f)
                                        val nearRightEdge = noteWidthPx >= 28f &&
                                            startOffset.x >= (noteStartPx + noteWidthPx - resizeEdgeHandlePx)
                                        val isResizeMode = activeTool == EditorTool.RESIZE || nearRightEdge
                                        dragPreview = DragNotePreview(
                                            noteId = hit.id,
                                            isResize = isResizeMode,
                                            pitch = hit.pitch,
                                            startTick = hit.startTick,
                                            durationTicks = hit.durationTicks,
                                        )
                                        activePreviewPitch = hit.pitch
                                    } else {
                                        dragPreview = null
                                    }
                                    dragAccumX = 0f
                                    dragAccumY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    val currentPreview = dragPreview ?: return@detectDragGestures
                                    val originalNote = notes.firstOrNull { it.id == currentPreview.noteId }
                                        ?: return@detectDragGestures
                                    change.consume()
                                    dragAccumX += dragAmount.x
                                    dragAccumY += dragAmount.y

                                    val deltaTicks = ((dragAccumX / pxPerBeat) * ticksPerBeat).roundToLong()
                                    val snappedDelta = ((deltaTicks.toDouble() / gridSnap.ticks).roundToInt()) * gridSnap.ticks
                                    if (currentPreview.isResize) {
                                        val newDur = (originalNote.durationTicks + snappedDelta)
                                            .coerceAtLeast(gridSnap.ticks)
                                        dragPreview = currentPreview.copy(durationTicks = newDur)
                                    } else {
                                        val rowShift = (dragAccumY / rowHeightPx).roundToInt()
                                        val curRow = pitchRows.indexOf(originalNote.pitch).takeIf { it >= 0 } ?: 0
                                        val newPitch = pitchRows[(curRow + rowShift).coerceIn(0, pitchRows.lastIndex)]
                                        val newStart = (originalNote.startTick + snappedDelta).coerceAtLeast(0L)
                                        dragPreview = currentPreview.copy(pitch = newPitch, startTick = newStart)
                                        activePreviewPitch = newPitch
                                    }
                                },
                                onDragEnd = {
                                    val committed = dragPreview
                                    if (committed != null) {
                                        onMoveOrResizeNote(
                                            committed.noteId,
                                            committed.pitch,
                                            committed.startTick,
                                            committed.durationTicks,
                                        )
                                    }
                                    dragPreview = null
                                    activePreviewPitch = null
                                },
                                onDragCancel = {
                                    dragPreview = null
                                    activePreviewPitch = null
                                },
                            )
                        },
                ) {
                    // Row backgrounds & horizontal lines
                    pitchRows.forEachIndexed { idx, pitch ->
                        val top = idx * rowHeightPx
                        val isBlack = !isDrumTrack && MidiPitchHelper.isBlackKey(pitch)
                        val isOctaveRoot = !isDrumTrack && pitch % 12 == 0
                        val isActiveRow = activePreviewPitch == pitch
                        val rowColor = when {
                            isActiveRow -> NeonCyan.copy(alpha = 0.14f)
                            isBlack -> BlackKeyDark.copy(alpha = 0.65f)
                            isOctaveRoot -> SlatePanel.copy(alpha = 0.72f)
                            else -> ObsidianBg
                        }
                        drawRect(
                            color = rowColor,
                            topLeft = Offset(0f, top),
                            size = Size(size.width, rowHeightPx),
                        )
                        drawLine(
                            color = if (isOctaveRoot) GridBarLine.copy(alpha = 0.55f) else GridLine.copy(alpha = 0.5f),
                            start = Offset(0f, top),
                            end = Offset(size.width, top),
                            strokeWidth = if (isOctaveRoot) 1.5f else 1f,
                        )
                    }

                    // Vertical grid lines (snap subdivisions + beat + bar) culled to visible viewport
                    val snapBeats = gridSnap.ticks / ticksPerBeat
                    val visLeftPx = (hScroll.value - pxPerBeat).coerceAtLeast(0f)
                    val visRightPx = hScroll.value + (if (viewportWidthPx > 0) viewportWidthPx.toFloat() else 2400f) + pxPerBeat
                    val startBeatStep = floor(visLeftPx / (snapBeats * pxPerBeat)).toInt().coerceAtLeast(0)
                    var stepIdx = startBeatStep
                    while (true) {
                        val beatPos = stepIdx * snapBeats
                        if (beatPos > totalBeats) break
                        val x = beatPos * pxPerBeat
                        if (x > visRightPx) break
                        val isBar = (beatPos % beatsPerBar) < 0.01f
                        val isBeat = (beatPos % 1f) < 0.01f
                        drawLine(
                            color = when {
                                isBar -> GridBarLine
                                isBeat -> GridLine
                                else -> GridLine.copy(alpha = 0.35f)
                            },
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = if (isBar) 2f else 1f,
                        )
                        stepIdx++
                    }

                    // Render MIDI Notes
                    val activeDrag = dragPreview
                    notes.forEach { note ->
                        val x = (note.startTick / ticksPerBeat) * pxPerBeat
                        val w = ((note.durationTicks / ticksPerBeat) * pxPerBeat).coerceAtLeast(12f)
                        if (x + w < visLeftPx || x > visRightPx) return@forEach
                        val rowIdx = pitchRows.indexOf(note.pitch)
                        if (rowIdx < 0) return@forEach
                        val y = rowIdx * rowHeightPx + 2.5f
                        val h = (rowHeightPx - 5f).coerceAtLeast(8f)
                        val isBeingDragged = activeDrag?.noteId == note.id
                        val isSelected = note.id in selectedNoteIds
                        val velAlpha = ((0.5f + (note.velocity / 127f) * 0.5f) * (if (isBeingDragged) 0.28f else 1f))
                            .coerceIn(0.2f, 1f)

                        drawRoundRect(
                            color = trackColor.copy(alpha = velAlpha),
                            topLeft = Offset(x, y),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(6f, 6f),
                        )
                        // Subtle top inner sheen
                        drawLine(
                            color = Color.White.copy(alpha = if (isBeingDragged) 0.1f else 0.3f),
                            start = Offset(x + 4f, y + 1.5f),
                            end = Offset((x + w - 4f).coerceAtLeast(x + 4f), y + 1.5f),
                            strokeWidth = 1.5f,
                        )
                        if (isSelected) {
                            drawRoundRect(
                                color = Color.White,
                                topLeft = Offset(x, y),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(6f, 6f),
                                style = Stroke(width = 3f),
                            )
                        }
                        // Right-edge resize handle bar
                        drawRect(
                            color = Color.White.copy(alpha = 0.45f),
                            topLeft = Offset(x + w - 4.5f, y + 3f),
                            size = Size(3f, (h - 6f).coerceAtLeast(2f)),
                        )
                        // Pitch badge inside wider notes
                        if (w >= 46f && !isBeingDragged) {
                            val label = MidiPitchHelper.pitchToLabel(note.pitch, isDrumTrack)
                            val layout = textMeasurer.measure(text = label, style = noteBadgeStyle)
                            if (layout.size.width + 10f <= w) {
                                drawText(
                                    textLayoutResult = layout,
                                    topLeft = Offset(
                                        x = x + 6f,
                                        y = y + (h - layout.size.height) * 0.5f,
                                    ),
                                )
                            }
                        }
                    }

                    // Render live drag/resize ghost preview
                    if (activeDrag != null) {
                        val ghostRow = pitchRows.indexOf(activeDrag.pitch)
                        if (ghostRow >= 0) {
                            val gx = (activeDrag.startTick / ticksPerBeat) * pxPerBeat
                            val gw = ((activeDrag.durationTicks / ticksPerBeat) * pxPerBeat).coerceAtLeast(12f)
                            val gy = ghostRow * rowHeightPx + 2.5f
                            val gh = (rowHeightPx - 5f).coerceAtLeast(8f)

                            drawRoundRect(
                                color = trackColor.copy(alpha = 0.45f),
                                topLeft = Offset(gx, gy),
                                size = Size(gw, gh),
                                cornerRadius = CornerRadius(6f, 6f),
                            )
                            drawRoundRect(
                                color = NeonCyan,
                                topLeft = Offset(gx, gy),
                                size = Size(gw, gh),
                                cornerRadius = CornerRadius(6f, 6f),
                                style = Stroke(
                                    width = 2.5f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                                ),
                            )
                        }
                    }

                    // Playhead line
                    val phX = (playheadTick / ticksPerBeat) * pxPerBeat
                    drawLine(
                        color = NeonCyan,
                        start = Offset(phX, 0f),
                        end = Offset(phX, size.height),
                        strokeWidth = 3f,
                    )
                }
            }
        }

        // Bottom Lane: Velocity or Pitch Bend Curve
        val effectiveLaneMode = if (isDrumTrack) BottomLaneMode.VELOCITY else bottomLaneMode
        val pbRange = activeTrack?.synthParams?.pitchBendRangeSemitones ?: 2
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .background(SlatePanel)
                .border(0.5.dp, GridLine),
        ) {
            Column(
                modifier = Modifier
                    .width(keyColumnWidthDp)
                    .fillMaxHeight()
                    .background(RackCard)
                    .border(0.5.dp, GridLine)
                    .padding(4.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (effectiveLaneMode == BottomLaneMode.VELOCITY) {
                                NeonCyan.copy(alpha = 0.22f)
                            } else {
                                Color.Transparent
                            },
                        )
                        .clickable { onBottomLaneModeChange(BottomLaneMode.VELOCITY) }
                        .padding(vertical = 3.dp)
                        .testTag("lane_mode_velocity"),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "VEL",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = if (effectiveLaneMode == BottomLaneMode.VELOCITY) NeonCyan else TextSecondary,
                    )
                }
                if (!isDrumTrack) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (effectiveLaneMode == BottomLaneMode.PITCH_BEND) {
                                    NeonViolet.copy(alpha = 0.28f)
                                } else {
                                    Color.Transparent
                                },
                            )
                            .clickable { onBottomLaneModeChange(BottomLaneMode.PITCH_BEND) }
                            .padding(vertical = 3.dp)
                            .testTag("lane_mode_pitch_bend"),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "BEND ±$pbRange",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = if (effectiveLaneMode == BottomLaneMode.PITCH_BEND) NeonViolet else TextSecondary,
                        )
                    }
                    if (effectiveLaneMode == BottomLaneMode.PITCH_BEND && pitchBendEvents.isNotEmpty()) {
                        Text(
                            text = "RESET 0",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                            color = NeonCrimson,
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .clickable(onClick = onClearPitchBend)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                .testTag("clear_pitch_bend_button"),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(hScroll)
                    .testTag(if (effectiveLaneMode == BottomLaneMode.VELOCITY) "velocity_lane" else "pitch_bend_lane"),
            ) {
                if (effectiveLaneMode == BottomLaneMode.VELOCITY) {
                    Canvas(
                        modifier = Modifier
                            .width(totalCanvasWidthDp)
                            .fillMaxHeight()
                            .pointerInput(notes, pxPerBeat) {
                                detectTapGestures { offset ->
                                    val rawTick = ((offset.x / pxPerBeat) * ticksPerBeat).toLong()
                                    val target = notes.minByOrNull { abs(it.startTick - rawTick) }
                                    if (target != null && abs(target.startTick - rawTick) < ticksPerBeat) {
                                        val newVel = ((1f - (offset.y / size.height)) * 127f)
                                            .roundToInt()
                                            .coerceIn(10, 127)
                                        onUpdateVelocity(target.id, newVel)
                                    }
                                }
                            },
                    ) {
                        val midY = size.height * 0.5f
                        drawLine(GridLine.copy(alpha = 0.5f), Offset(0f, midY), Offset(size.width, midY), 1f)
                        notes.forEach { note ->
                            val x = (note.startTick / ticksPerBeat) * pxPerBeat
                            val barH = (note.velocity / 127f) * (size.height - 8f)
                            val isSel = note.id in selectedNoteIds
                            drawRoundRect(
                                color = if (isSel) Color.White else trackColor,
                                topLeft = Offset(x, size.height - barH - 4f),
                                size = Size(8f, barH),
                                cornerRadius = CornerRadius(3f, 3f),
                            )
                        }
                        val phX = (playheadTick / ticksPerBeat) * pxPerBeat
                        drawLine(NeonCyan, Offset(phX, 0f), Offset(phX, size.height), 2f)
                    }
                } else {
                    Canvas(
                        modifier = Modifier
                            .width(totalCanvasWidthDp)
                            .fillMaxHeight()
                            .pointerInput(pitchBendEvents, activeTool, gridSnap, pxPerBeat, totalTicks) {
                                detectTapGestures { offset ->
                                    val rawTick = ((offset.x / pxPerBeat) * ticksPerBeat)
                                        .toLong()
                                        .coerceIn(0L, totalTicks)
                                    val snapped = (rawTick / gridSnap.ticks) * gridSnap.ticks
                                    if (activeTool == EditorTool.ERASE) {
                                        val hit = pitchBendEvents.minByOrNull { abs(it.tick - rawTick) }
                                        if (hit != null && abs(hit.tick - rawTick) <= gridSnap.ticks) {
                                            onDeletePitchBend(hit.id)
                                        }
                                    } else {
                                        val norm = (1f - 2f * (offset.y / size.height)).coerceIn(-1f, 1f)
                                        val val14 = if (abs(norm) < 0.08f) 0 else (norm * 8191f).roundToInt().coerceIn(-8192, 8191)
                                        onUpsertPitchBend(snapped, val14)
                                    }
                                }
                            }
                            .pointerInput(gridSnap, pxPerBeat, totalTicks) {
                                var dragPos = Offset.Zero
                                detectDragGestures(
                                    onDragStart = { start ->
                                        dragPos = start
                                        val rawTick = ((start.x / pxPerBeat) * ticksPerBeat)
                                            .toLong()
                                            .coerceIn(0L, totalTicks)
                                        val snapped = (rawTick / gridSnap.ticks) * gridSnap.ticks
                                        val norm = (1f - 2f * (start.y / size.height)).coerceIn(-1f, 1f)
                                        val val14 = (norm * 8191f).roundToInt().coerceIn(-8192, 8191)
                                        onUpsertPitchBend(snapped, val14)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragPos += dragAmount
                                        val rawTick = ((dragPos.x / pxPerBeat) * ticksPerBeat)
                                            .toLong()
                                            .coerceIn(0L, totalTicks)
                                        val snapped = (rawTick / gridSnap.ticks) * gridSnap.ticks
                                        val norm = (1f - 2f * (dragPos.y / size.height)).coerceIn(-1f, 1f)
                                        val val14 = if (abs(norm) < 0.06f) 0 else (norm * 8191f).roundToInt().coerceIn(-8192, 8191)
                                        onUpsertPitchBend(snapped, val14)
                                    },
                                )
                            },
                    ) {
                        val midY = size.height * 0.5f
                        val usableHalf = (size.height * 0.42f).coerceAtLeast(4f)
                        drawLine(GridBarLine, Offset(0f, midY), Offset(size.width, midY), 1.5f)
                        drawLine(GridLine.copy(alpha = 0.4f), Offset(0f, midY - usableHalf), Offset(size.width, midY - usableHalf), 1f)
                        drawLine(GridLine.copy(alpha = 0.4f), Offset(0f, midY + usableHalf), Offset(size.width, midY + usableHalf), 1f)

                        val sorted = pitchBendEvents.sortedBy { it.tick }
                        if (sorted.isNotEmpty()) {
                            val curvePath = Path()
                            val fillPath = Path()
                            val firstX = (sorted.first().tick / ticksPerBeat) * pxPerBeat
                            val firstY = midY - (sorted.first().value / 8192f) * usableHalf
                            curvePath.moveTo(0f, midY)
                            curvePath.lineTo(firstX, firstY)
                            fillPath.moveTo(firstX, midY)
                            fillPath.lineTo(firstX, firstY)

                            sorted.forEach { ev ->
                                val x = (ev.tick / ticksPerBeat) * pxPerBeat
                                val y = midY - (ev.value / 8192f) * usableHalf
                                curvePath.lineTo(x, y)
                                fillPath.lineTo(x, y)
                            }
                            val lastX = (sorted.last().tick / ticksPerBeat) * pxPerBeat
                            val lastY = midY - (sorted.last().value / 8192f) * usableHalf
                            curvePath.lineTo(size.width, lastY)
                            fillPath.lineTo(size.width, lastY)
                            fillPath.lineTo(size.width, midY)
                            fillPath.close()

                            drawPath(
                                path = fillPath,
                                color = NeonViolet.copy(alpha = 0.22f),
                            )
                            drawPath(
                                path = curvePath,
                                color = NeonViolet,
                                style = Stroke(width = 2.5f),
                            )
                            sorted.forEach { ev ->
                                val x = (ev.tick / ticksPerBeat) * pxPerBeat
                                val y = midY - (ev.value / 8192f) * usableHalf
                                drawCircle(
                                    color = NeonCyan,
                                    radius = 5f,
                                    center = Offset(x, y),
                                )
                                drawCircle(
                                    color = ObsidianBg,
                                    radius = 2f,
                                    center = Offset(x, y),
                                )
                            }
                        }

                        val phX = (playheadTick / ticksPerBeat) * pxPerBeat
                        drawLine(NeonCyan, Offset(phX, 0f), Offset(phX, size.height), 2f)
                    }
                }
            }
        }
    }
}

@Composable
fun PianoRollWorkspace(
    project: MidiProject,
    activeTrack: MidiTrack?,
    notes: List<MidiNote>,
    selectedNoteIds: Set<String>,
    activeTool: EditorTool,
    gridSnap: GridSnap,
    playheadTick: Long,
    zoomX: Float,
    onAddNote: (pitch: Int, startTick: Long, durationTicks: Long) -> Unit,
    onDeleteNote: (noteId: String) -> Unit,
    onToggleSelectNote: (noteId: String) -> Unit,
    onMoveOrResizeNote: (noteId: String, pitch: Int, startTick: Long, durationTicks: Long) -> Unit,
    onUpdateVelocity: (noteId: String, velocity: Int) -> Unit,
    onSeekPlayhead: (tick: Long) -> Unit,
    onAuditionKey: (pitch: Int, isDown: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    PianoRoll(
        project = project,
        activeTrack = activeTrack,
        notes = notes,
        selectedNoteIds = selectedNoteIds,
        activeTool = activeTool,
        gridSnap = gridSnap,
        playheadTick = playheadTick,
        zoomX = zoomX,
        onAddNote = onAddNote,
        onDeleteNote = onDeleteNote,
        onToggleSelectNote = onToggleSelectNote,
        onMoveOrResizeNote = onMoveOrResizeNote,
        onUpdateVelocity = onUpdateVelocity,
        onSeekPlayhead = onSeekPlayhead,
        onAuditionKey = onAuditionKey,
        modifier = modifier,
    )
}
