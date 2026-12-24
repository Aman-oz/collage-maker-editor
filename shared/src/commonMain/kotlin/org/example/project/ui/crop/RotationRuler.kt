package org.example.project.ui.crop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material3.Icon
import org.jetbrains.compose.resources.vectorResource
import photocollagemaker.shared.generated.resources.Res
import photocollagemaker.shared.generated.resources.ic_reset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import org.example.project.i18n.tr

/** Ruler distance for one degree. */
private val DegreeSpacing = 9.dp

/**
 * The straighten ruler: the angle above a strip of degree ticks that scrolls under a fixed centre
 * mark, with a straighten (back to 0°) button on its left and a quarter-turn button on its right.
 *
 * Dragging moves the ruler with the finger and a fling glides on; each degree passed gives a light
 * haptic tick, and 0° and every 15° a firmer one (on iOS Compose maps these to
 * `UISelectionFeedbackGenerator` and a light `UIImpactFeedbackGenerator`).
 */
@Composable
internal fun RotationRuler(
    value: Float,
    onValueChange: (Float) -> Unit,
    onRotateQuarterTurn: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pxPerDegree = with(density) { DegreeSpacing.toPx() }
    val angle = remember { Animatable(value).apply { updateBounds(CropRotationRange.start, CropRotationRange.endInclusive) } }
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    // A value set from outside (a new photo, say) moves the ruler without ticking.
    val echo = remember { floatArrayOf(Float.NaN) }
    LaunchedEffect(value) {
        if (!angle.isRunning && abs(angle.value - value) > 0.001f) {
            echo[0] = value
            angle.snapTo(value)
        }
    }

    LaunchedEffect(angle) {
        var previous = angle.value
        snapshotFlow { angle.value }.collect { current ->
            if (current == echo[0]) {
                echo[0] = Float.NaN
                previous = current
                return@collect
            }
            // At most one tick a frame, the firmer one if a 15° mark was among the degrees passed.
            val low = minOf(previous, current)
            val high = maxOf(previous, current)
            val first = ceil(low).toInt().let { if (it.toFloat() == low && current > previous) it + 1 else it }
            val last = floor(high).toInt().let { if (it.toFloat() == high && current < previous) it - 1 else it }
            if (first <= last) {
                val major = (first..last).any { it % 15 == 0 }
                haptics.performHapticFeedback(
                    if (major) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentFrequentTick,
                )
            }
            previous = current
            currentOnValueChange(current)
        }
    }

    val draggableState = rememberDraggableState { delta ->
        scope.launch(start = CoroutineStart.UNDISPATCHED) { angle.snapTo(angle.value - delta / pxPerDegree) }
    }

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = formatDegrees(angle.value),
            color = if (angle.value.roundToTenth() == 0f) scheme.onSurface.copy(alpha = 0.7f) else scheme.primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            modifier = Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RulerButton(
                icon = vectorResource(Res.drawable.ic_reset),
                contentDescription = tr("Straighten"),
                enabled = enabled && angle.value != 0f,
                onClick = {
                    scope.launch {
                        angle.animateTo(0f, spring(stiffness = 300f))
                    }
                },
            )
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .draggable(
                        state = draggableState,
                        orientation = Orientation.Horizontal,
                        enabled = enabled,
                        startDragImmediately = true,
                        onDragStarted = { angle.stop() },
                        onDragStopped = { velocity ->
                            angle.animateDecay(-velocity / pxPerDegree, exponentialDecay(frictionMultiplier = 1.6f))
                        },
                    ),
            ) {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val current = angle.value
                val tickColor = scheme.onSurface
                val halfDegrees = (centerX / pxPerDegree).toInt() + 1
                val start = (current - halfDegrees).toInt().coerceAtLeast(CropRotationRange.start.toInt())
                val end = (current + halfDegrees).toInt().coerceAtMost(CropRotationRange.endInclusive.toInt())
                for (degree in start..end) {
                    val x = centerX + (degree - current) * pxPerDegree
                    // Ticks fade towards the ends of the strip, like a wheel turning away.
                    val fade = (1f - abs(x - centerX) / centerX).coerceIn(0f, 1f)
                    val height = when {
                        degree % 15 == 0 -> size.height * 0.62f
                        degree % 5 == 0 -> size.height * 0.44f
                        else -> size.height * 0.3f
                    }
                    val color = if (degree == 0) scheme.primary else tickColor
                    drawLine(
                        color = color.copy(alpha = (if (degree % 5 == 0) 0.75f else 0.4f) * fade),
                        start = Offset(x, centerY - height / 2f),
                        end = Offset(x, centerY + height / 2f),
                        strokeWidth = (if (degree % 15 == 0) 1.6.dp else 1.dp).toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                drawLine(
                    color = scheme.primary,
                    start = Offset(centerX, 0f),
                    end = Offset(centerX, size.height),
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            RulerButton(
                icon = Icons.Rounded.Rotate90DegreesCw,
                contentDescription = tr("Rotate"),
                enabled = enabled,
                onClick = onRotateQuarterTurn,
            )
        }
    }
}

@Composable
private fun RulerButton(icon: ImageVector, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) onSurface else onSurface.copy(alpha = 0.35f),
            modifier = Modifier.size(22.dp),
        )
    }
}

private fun Float.roundToTenth(): Float = (this * 10f).roundToInt() / 10f

/** "0.0°", "-12.5°": one decimal, and never "-0.0°". */
internal fun formatDegrees(degrees: Float): String {
    val tenths = (degrees * 10f).roundToInt()
    val sign = if (tenths < 0) "-" else ""
    val magnitude = abs(tenths)
    return "$sign${magnitude / 10}.${magnitude % 10}°"
}
