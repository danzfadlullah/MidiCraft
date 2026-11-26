package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.GridBarLine
import com.example.ui.theme.GridLine
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RackCard
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LivePitchBendWheel(
    rangeSemitones: Int,
    currentBendValue: Int,
    enabled: Boolean,
    onPitchBendChange: (value: Int, commitToLane: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val animatedNorm = remember { Animatable(0f) }
    var dragNorm by remember { mutableFloatStateOf(0f) }

    val displayNorm = if (currentBendValue != 0 && animatedNorm.value == 0f) {
        (currentBendValue / 8192f).coerceIn(-1f, 1f)
    } else {
        animatedNorm.value
    }
    val semitonesDelta = displayNorm * rangeSemitones.coerceIn(1, 12)
    val readoutText = when {
        kotlin.math.abs(semitonesDelta) < 0.05f -> "0.0"
        semitonesDelta > 0f -> String.format(Locale.US, "+%.1f", semitonesDelta)
        else -> String.format(Locale.US, "%.1f", semitonesDelta)
    }

    Column(
        modifier = modifier
            .width(62.dp)
            .fillMaxHeight()
            .background(SlatePanel)
            .border(0.5.dp, GridLine)
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .testTag("live_pitch_bend_wheel"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "BEND",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
        )
        Text(
            text = "${readoutText}st",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
            ),
            color = if (kotlin.math.abs(semitonesDelta) >= 0.05f) NeonViolet else TextPrimary,
            maxLines = 1,
        )

        // Vertical Spring-Loaded Pitch Wheel Track
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianBg)
                .border(1.dp, GridLine, RoundedCornerShape(10.dp))
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            val center = size.height * 0.5f
                            val maxTravel = (size.height * 0.42f).coerceAtLeast(1f)
                            val norm = ((center - startOffset.y) / maxTravel).coerceIn(-1f, 1f)
                            dragNorm = norm
                            scope.launch { animatedNorm.snapTo(norm) }
                            val raw14 = (norm * 8191f).roundToInt().coerceIn(-8192, 8191)
                            onPitchBendChange(raw14, true)
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val maxTravel = (size.height * 0.42f).coerceAtLeast(1f)
                            dragNorm = (dragNorm - (dragAmount / maxTravel)).coerceIn(-1f, 1f)
                            scope.launch { animatedNorm.snapTo(dragNorm) }
                            val raw14 = (dragNorm * 8191f).roundToInt().coerceIn(-8192, 8191)
                            onPitchBendChange(raw14, true)
                        },
                        onDragEnd = {
                            dragNorm = 0f
                            onPitchBendChange(0, true)
                            scope.launch {
                                animatedNorm.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        },
                        onDragCancel = {
                            dragNorm = 0f
                            onPitchBendChange(0, false)
                            scope.launch { animatedNorm.snapTo(0f) }
                        },
                    )
                },
        ) {
            val midY = size.height * 0.5f
            val travel = size.height * 0.40f
            val thumbH = 34f
            val thumbY = (midY - displayNorm * travel) - thumbH * 0.5f

            // Center zero notch
            drawLine(
                color = GridBarLine,
                start = Offset(4f, midY),
                end = Offset(size.width - 4f, midY),
                strokeWidth = 2f,
            )

            // Active pitch bend meter fill from center
            if (kotlin.math.abs(displayNorm) > 0.01f) {
                val top = minOf(midY, midY - displayNorm * travel)
                val height = kotlin.math.abs(displayNorm * travel)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(NeonViolet.copy(alpha = 0.55f), NeonCyan.copy(alpha = 0.45f)),
                    ),
                    topLeft = Offset(size.width * 0.25f, top),
                    size = Size(size.width * 0.5f, height),
                    cornerRadius = CornerRadius(6f, 6f),
                )
            }

            // Ribbed wheel carriage thumb
            val thumbColor = if (enabled) ElevatedCard else RackCard
            drawRoundRect(
                color = thumbColor,
                topLeft = Offset(5f, thumbY),
                size = Size(size.width - 10f, thumbH),
                cornerRadius = CornerRadius(7f, 7f),
            )
            drawRoundRect(
                color = if (!enabled) TextMuted else if (kotlin.math.abs(displayNorm) > 0.02f) NeonViolet else NeonCyan,
                topLeft = Offset(5f, thumbY),
                size = Size(size.width - 10f, thumbH),
                cornerRadius = CornerRadius(7f, 7f),
                style = Stroke(width = 2f),
            )
            // Center tactile grip ridge on thumb
            val thumbMidY = thumbY + thumbH * 0.5f
            drawLine(
                color = if (enabled) Color.White.copy(alpha = 0.7f) else TextMuted,
                start = Offset(11f, thumbMidY),
                end = Offset(size.width - 11f, thumbMidY),
                strokeWidth = 2.5f,
            )
        }

        Text(
            text = "±${rangeSemitones}st",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.sp,
            ),
            color = TextMuted,
        )
    }
}
