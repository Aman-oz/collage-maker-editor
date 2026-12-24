/*
 * The Image Cutting controls and preview are ported from ImageToolbox's image-cutting feature
 * (CutParamsSelector and CutPreview; https://github.com/T8RIN/ImageToolbox, Copyright 2026 T8RIN
 * (Malik Mukhametzyanov), Apache License 2.0: http://www.apache.org/licenses/LICENSE-2.0).
 */
package org.example.project.ui.phototools

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.fletchmckee.liquid.liquefiable
import io.github.fletchmckee.liquid.rememberLiquidState
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import org.example.project.i18n.tr
import org.example.project.ui.common.LiquidSliderThumb

/**
 * Image Cutting's options: the vertical pivot line and the horizontal one, each a range slider,
 * and nothing else — the cut is saved in the photo's own format. (ImageToolbox gives each line an
 * inverse selection as well, keeping the part between the lines; this app always joins the parts
 * around them, so the lines mean one thing.)
 */
@Composable
internal fun CutOptions(s: PhotoToolSettings, onSettings: OnSettings) {
    ToolRangeSlider(
        label = tr("Vertical Pivot Line"),
        start = s.cutVerticalStart,
        end = s.cutVerticalEnd,
        onRange = { a, b -> onSettings { it.copy(cutVerticalStart = a, cutVerticalEnd = b) } },
    )
    ToolRangeSlider(
        label = tr("Horizontal Pivot Line"),
        start = s.cutHorizontalStart,
        end = s.cutHorizontalEnd,
        onRange = { a, b -> onSettings { it.copy(cutHorizontalStart = a, cutHorizontalEnd = b) } },
    )
}

/**
 * A 0..1 range on the app's glassy slider: two thumbs (each a Liquid Glass drop while held) with
 * the fill between them. A touch moves the nearer thumb. Always laid out left to right, so the
 * slider's left end is the photo's left edge (ImageToolbox flips the pair for RTL instead).
 */
@Composable
internal fun ToolRangeSlider(
    label: String,
    start: Float,
    end: Float,
    onRange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(label, Modifier.weight(1f))
            Text(
                text = "${percent(start)} – ${percent(end)}",
                color = scheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            RangeTrack(start, end, onRange)
        }
    }
}

private fun percent(f: Float): String = "${(f * 100).roundToInt()}%"

@Composable
private fun RangeTrack(start: Float, end: Float, onRange: (Float, Float) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val thumbWidth: Dp = 32.dp
    val thumbHeight: Dp = 18.dp
    val glassTint = if (scheme.surface.luminance() > 0.5f) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.12f)
    val trackColor = scheme.onSurface.copy(alpha = 0.12f)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(40.dp)) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val radius = with(density) { thumbWidth.toPx() } / 2f
        val usable = (widthPx - radius * 2).coerceAtLeast(1f)
        fun toX(v: Float) = radius + v * usable
        fun toValue(x: Float) = ((x - radius) / usable).coerceIn(0f, 1f)

        val current by rememberUpdatedState(start to end)
        val report by rememberUpdatedState(onRange)
        // 0: the start thumb, 1: the end thumb, -1: none held.
        var held by remember { mutableStateOf(-1) }
        val liquidState = rememberLiquidState()

        fun move(thumb: Int, x: Float) {
            val (a, b) = current
            val v = toValue(x)
            if (thumb == 0) report(minOf(v, b), b) else report(a, maxOf(v, a))
        }

        fun nearest(x: Float): Int {
            val (a, b) = current
            val da = abs(x - toX(a))
            val db = abs(x - toX(b))
            return when {
                da < db -> 0
                db < da -> 1
                // On top of each other: the side the finger is on decides.
                else -> if (x < toX(a)) 0 else 1
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .liquefiable(liquidState)
                .pointerInput(Unit) {
                    // Horizontal only, so a vertical swipe over the slider still scrolls the options.
                    detectHorizontalDragGestures(
                        onDragStart = { pos -> held = nearest(pos.x).also { move(it, pos.x) } },
                        onDragEnd = { held = -1 },
                        onDragCancel = { held = -1 },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            if (held >= 0) move(held, change.position.x)
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = { pos ->
                            val thumb = nearest(pos.x)
                            held = thumb
                            tryAwaitRelease()
                            if (held == thumb) held = -1
                        },
                        onTap = { pos -> move(nearest(pos.x), pos.x) },
                    )
                },
        ) {
            val y = size.height / 2f
            val stroke = 4.dp.toPx()
            drawLine(trackColor, Offset(radius, y), Offset(widthPx - radius, y), stroke, StrokeCap.Round)
            drawLine(ToolAccent, Offset(toX(start), y), Offset(toX(end), y), stroke, StrokeCap.Round)
        }
        LiquidSliderThumb(
            liquidState = liquidState,
            pressed = held == 0,
            centerX = toX(start),
            width = thumbWidth,
            height = thumbHeight,
            accentColor = ToolAccent,
            glassTint = glassTint,
            modifier = Modifier.align(Alignment.CenterStart),
        )
        LiquidSliderThumb(
            liquidState = liquidState,
            pressed = held == 1,
            centerX = toX(end),
            width = thumbWidth,
            height = thumbHeight,
            accentColor = ToolAccent,
            glassTint = glassTint,
            modifier = Modifier.align(Alignment.CenterStart),
        )
    }
}

/**
 * The preview's gestures in Image Cutting: a touch near one of the four pivot lines drags it;
 * anywhere else, holding shows the cut result ([onHold]), as "Hold to compare" does elsewhere.
 */
@Composable
internal fun Modifier.cutGestures(s: PhotoToolSettings, onSettings: OnSettings, onHold: (Boolean) -> Unit): Modifier {
    val settings by rememberUpdatedState(s)
    val update by rememberUpdatedState(onSettings)
    val hold by rememberUpdatedState(onHold)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            val st = settings
            val distances = floatArrayOf(
                abs(down.position.x - st.cutVerticalStart * w),
                abs(down.position.x - st.cutVerticalEnd * w),
                abs(down.position.y - st.cutHorizontalStart * h),
                abs(down.position.y - st.cutHorizontalEnd * h),
            )
            val line = distances.indices.minBy { distances[it] }
            if (distances[line] > PivotTouchSlop.toPx()) {
                hold(true)
                waitForUpOrCancellation()
                hold(false)
                return@awaitEachGesture
            }
            down.consume()
            drag(down.id) { change ->
                change.consume()
                val fx = (change.position.x / w).coerceIn(0f, 1f)
                val fy = (change.position.y / h).coerceIn(0f, 1f)
                update {
                    when (line) {
                        0 -> it.copy(cutVerticalStart = minOf(fx, it.cutVerticalEnd))
                        1 -> it.copy(cutVerticalEnd = maxOf(fx, it.cutVerticalStart))
                        2 -> it.copy(cutHorizontalStart = minOf(fy, it.cutHorizontalEnd))
                        else -> it.copy(cutHorizontalEnd = maxOf(fy, it.cutHorizontalStart))
                    }
                }
            }
        }
    }
}

/** How close (on either side) a touch must land to a pivot line to drag it. */
private val PivotTouchSlop = 24.dp

/**
 * ImageToolbox's CutFrameBorder over the photo: everything dimmed but the kept areas, whose cut
 * edges are drawn as an accent line with marching ants; plus a grip on each of the four pivot
 * lines, so it is clear they can be dragged.
 */
@Composable
internal fun CutOverlay(s: PhotoToolSettings, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val night = scheme.background.luminance() < 0.5f
    val overlay = Color.Black.copy(alpha = if (night) 0.5f else 0.3f)
    val ants = scheme.primaryContainer
    val rects = remember(s) { cutPreviewRects(s) }
    // rememberAnimatedBorderPhase: 0..80 over a second, repeating.
    val phase by rememberInfiniteTransition(label = "cutAnts").animateFloat(
        initialValue = 0f,
        targetValue = 80f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart),
        label = "cutAntsPhase",
    )
    Canvas(modifier = modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val stroke = 1.5.dp.toPx()
        if (rects != null) {
            drawRect(overlay)
            for (r in rects) {
                drawRect(
                    color = Color.Transparent,
                    topLeft = Offset(r[0] * size.width, r[1] * size.height),
                    size = Size((r[2] - r[0]) * size.width, (r[3] - r[1]) * size.height),
                    blendMode = BlendMode.Clear,
                )
            }
            for (r in rects) {
                var travelled = 0f
                for ((a, b) in meaningfulEdges(r)) {
                    val p = Offset(a.x * size.width, a.y * size.height)
                    val q = Offset(b.x * size.width, b.y * size.height)
                    drawLine(ToolAccent, p, q, stroke)
                    drawLine(ants, p, q, stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 20f), phase - travelled))
                    travelled += hypot(q.x - p.x, q.y - p.y)
                }
            }
        }
        // The grips: a short pill across the middle of each pivot line, kept inside the photo.
        val long = 26.dp.toPx()
        val thin = 6.dp.toPx()
        val ring = 1.dp.toPx()
        fun grip(center: Offset, vertical: Boolean) {
            val sz = if (vertical) Size(thin, long) else Size(long, thin)
            val c = Offset(
                center.x.coerceIn(sz.width / 2 + ring, size.width - sz.width / 2 - ring),
                center.y.coerceIn(sz.height / 2 + ring, size.height - sz.height / 2 - ring),
            )
            val corner = CornerRadius(thin / 2)
            drawRoundRect(ToolAccent, Offset(c.x - sz.width / 2 - ring, c.y - sz.height / 2 - ring), Size(sz.width + ring * 2, sz.height + ring * 2), CornerRadius(thin / 2 + ring))
            drawRoundRect(Color.White, Offset(c.x - sz.width / 2, c.y - sz.height / 2), sz, corner)
        }
        grip(Offset(s.cutVerticalStart * size.width, size.height / 2), vertical = true)
        grip(Offset(s.cutVerticalEnd * size.width, size.height / 2), vertical = true)
        grip(Offset(size.width / 2, s.cutHorizontalStart * size.height), vertical = false)
        grip(Offset(size.width / 2, s.cutHorizontalEnd * size.height), vertical = false)
    }
}

/** The edges of a kept area that are cuts, not the photo's own border, clockwise (toMeaningfulEdges). */
private fun meaningfulEdges(r: FloatArray): List<Pair<Offset, Offset>> {
    val (l, t, rt, b) = r
    fun near(a: Float, v: Float) = abs(a - v) <= 0.001f
    return buildList {
        if (!near(t, 0f)) add(Offset(l, t) to Offset(rt, t))
        if (!near(rt, 1f)) add(Offset(rt, t) to Offset(rt, b))
        if (!near(b, 1f)) add(Offset(rt, b) to Offset(l, b))
        if (!near(l, 0f)) add(Offset(l, b) to Offset(l, t))
    }
}
