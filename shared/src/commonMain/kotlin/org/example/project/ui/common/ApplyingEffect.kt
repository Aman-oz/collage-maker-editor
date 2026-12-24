/*
 * The "applying" effect is adapted from ImageToolbox (https://github.com/T8RIN/ImageToolbox,
 * Copyright 2023 T8RIN, Apache License 2.0): its Modifier.shimmer (the picture fading into a
 * placeholder that a light sweeps across), EnhancedLoadingIndicator (Material 3's morphing loading
 * indicator on a slowly turning star, MaterialStarShape) and ImageContainer's fades.
 */
package org.example.project.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * The least time the effect stays up once it starts, so even an instant apply reads as one: the
 * picture fades out, the loader turns for a moment, and the new picture fades in.
 */
internal const val MinApplyingMillis = 1500L

/** One sweep of the light while something is being applied, as in ImageToolbox (plus its 200 ms rest). */
private const val SweepMillis = 1700
private const val SweepDelayMillis = 200

/** The star behind the loader turns once every 1.3 s, with ImageToolbox's RotationEasing. */
private const val StarTurnMillis = 1300
private val RotationEasing = CubicBezierEasing(0.46f, 0.03f, 0.52f, 0.96f)

/**
 * Whether the applying effect should show: while [processing], and for at least
 * [MinApplyingMillis] from the moment it started (so a quick result still gets the whole effect).
 * A change of [applyKey] after the first composition starts it too, for an apply with no wait of
 * its own (an editor's Done); it then runs for the minimum time.
 */
@Composable
internal fun rememberApplying(processing: Boolean, applyKey: Any? = null): Boolean {
    var active by remember { mutableStateOf(false) }
    val startedAt = remember { arrayOfNulls<TimeMark>(1) }
    // Counts applyKey changes after the first composition; each one is an apply to show.
    var applies by remember { mutableIntStateOf(0) }
    val firstKey = remember { booleanArrayOf(true) }
    LaunchedEffect(applyKey) {
        if (firstKey[0]) firstKey[0] = false else applies++
    }
    val handled = remember { intArrayOf(0) }
    LaunchedEffect(processing, applies) {
        if (processing || applies != handled[0]) {
            handled[0] = applies
            // A new apply mid-effect starts the minimum again; ongoing work keeps its start.
            if (!active || !processing) startedAt[0] = TimeSource.Monotonic.markNow()
            active = true
        }
        if (processing || !active) return@LaunchedEffect
        val elapsed = startedAt[0]?.elapsedNow()?.inWholeMilliseconds ?: MinApplyingMillis
        if (elapsed < MinApplyingMillis) delay(MinApplyingMillis - elapsed)
        active = false
    }
    return active || processing
}

/**
 * ImageToolbox's image "applying" effect. While [processing] (and for at least
 * [MinApplyingMillis] each time it starts), the picture springs away into a tinted placeholder that
 * a soft light sweeps across from the top-left corner, and the loader (Material 3's morphing
 * indicator on a turning star) fades in over its centre; then the loader fades out and the new
 * picture springs back in. A change of [applyKey] after the first composition plays the effect
 * too, for an apply with no wait of its own. It draws only over the picture and takes no touches,
 * so the screen's back and close buttons keep working.
 *
 * [shape] clips the placeholder (match the picture's own clip). [indicatorSize] is the loader's
 * largest size; on a small picture it shrinks to fit.
 */
@Composable
internal fun ApplyingEffect(
    processing: Boolean,
    modifier: Modifier = Modifier,
    applyKey: Any? = null,
    shape: Shape = RectangleShape,
    showIndicator: Boolean = true,
    indicatorSize: Dp = 76.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val active = rememberApplying(processing, applyKey)
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        // The picture fades into the placeholder; the loader stays on top of it, outside the fade.
        Box(
            modifier = Modifier.matchParentSize().applyingShimmerNow(active, shape),
            contentAlignment = Alignment.Center,
            content = content,
        )
        AnimatedVisibility(
            visible = active && showIndicator,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            ApplyingIndicator(size = min(indicatorSize, min(maxWidth, maxHeight) * 0.45f))
        }
    }
}

/**
 * ImageToolbox's EnhancedLoadingIndicator: Material 3's morphing loading indicator in the primary
 * colour, on a star of the highest surface tinted 10 % towards the primary container, which turns
 * once every 1.3 s and casts a faint scrim shadow.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ApplyingIndicator(size: Dp = 76.dp, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val starColor = lerp(scheme.surfaceContainerHighest, scheme.primaryContainer, 0.1f)
    val shadowColor = scheme.scrim.copy(alpha = 0.31f)
    val rotation by rememberInfiniteTransition(label = "applyingStar").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(StarTurnMillis, easing = RotationEasing), RepeatMode.Restart),
        label = "applyingStarTurn",
    )
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    rotationZ = rotation
                    shadowElevation = 1.5.dp.toPx()
                    shape = MaterialStarShape
                    ambientShadowColor = shadowColor
                    spotShadowColor = shadowColor
                }
                .background(starColor, MaterialStarShape),
        )
        LoadingIndicator(modifier = Modifier.size(size / 1.2f), color = scheme.primary)
    }
}

/**
 * The drawing half of [ApplyingEffect], for a picture that already has its own container and its
 * own loader: fades this element's content out to the placeholder and sweeps the light while
 * [visible], kept up for at least [MinApplyingMillis] each time.
 */
@Composable
internal fun Modifier.applyingShimmer(visible: Boolean, shape: Shape = RectangleShape): Modifier =
    applyingShimmerNow(rememberApplying(visible), shape)

/** The shimmer drawing itself, shown exactly while [visible]. */
@Composable
private fun Modifier.applyingShimmerNow(visible: Boolean, shape: Shape): Modifier {
    val scheme = MaterialTheme.colorScheme
    // ImageToolbox: the placeholder is the surface at 16 dp of tonal elevation and the light is the
    // primary colour at half strength.
    val placeholder = scheme.surfaceColorAtElevation(16.dp)
    val highlight = scheme.primary.copy(alpha = 0.5f)

    // The content springs to nothing and the placeholder springs in (both spring(), as there).
    val contentAlpha by animateFloatAsState(if (visible) 0f else 1f, spring(), label = "applyingContent")
    val placeholderAlpha by animateFloatAsState(if (visible) 1f else 0f, spring(), label = "applyingPlaceholder")
    val showing by remember { derivedStateOf { placeholderAlpha > 0.01f } }
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(showing) {
        if (!showing) return@LaunchedEffect
        // infiniteRepeatable(tween(1700, delayMillis = 200), Restart), run only while it can be seen.
        while (true) {
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(SweepMillis, delayMillis = SweepDelayMillis, easing = LinearEasing))
        }
    }

    return drawWithContent {
        if (contentAlpha >= 0.999f) {
            drawContent()
        } else if (contentAlpha > 0.001f) {
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = contentAlpha })
                drawContent()
                canvas.restore()
            }
        }
        if (placeholderAlpha <= 0.001f) return@drawWithContent

        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, placeholder, alpha = placeholderAlpha)
        val progress = sweep.value
        // The light grows from the top-left corner; brightest at 60 % of the sweep, then it fades.
        val lightAlpha = if (progress <= 0.6f) progress / 0.6f else (1f - progress) / 0.4f
        val radius = max(size.width, size.height) * progress * 2f
        if (radius > 0f && lightAlpha > 0f) {
            drawOutline(
                outline,
                Brush.radialGradient(
                    colors = listOf(highlight.copy(alpha = 0f), highlight, highlight.copy(alpha = 0f)),
                    center = Offset.Zero,
                    radius = radius,
                ),
                alpha = placeholderAlpha * lightAlpha.coerceIn(0f, 1f),
            )
        }
    }
}

/** ImageToolbox's MaterialStarShape: Material's twelve-point "soft burst", drawn on an 865 × 865 grid. */
internal val MaterialStarShape: Shape = object : Shape {
    private val base = 865.0807f
    private val path = Path().apply {
        moveTo(403.3913f, 8.7356f)
        cubicTo(421.0787f, -2.9119f, 444.002f, -2.9119f, 461.6894f, 8.7356f)
        lineTo(518.743f, 46.3066f)
        cubicTo(528.2839f, 52.5895f, 539.5995f, 55.6215f, 551.0036f, 54.9508f)
        lineTo(619.1989f, 50.9402f)
        cubicTo(640.3404f, 49.6968f, 660.1926f, 61.1585f, 669.6865f, 80.0892f)
        lineTo(700.3109f, 141.1534f)
        cubicTo(705.4321f, 151.365f, 713.7157f, 159.6486f, 723.9273f, 164.7699f)
        lineTo(784.9915f, 195.3942f)
        cubicTo(803.9222f, 204.8881f, 815.3839f, 224.7403f, 814.1406f, 245.8818f)
        lineTo(810.1299f, 314.0771f)
        cubicTo(809.4593f, 325.4812f, 812.4913f, 336.7969f, 818.7742f, 346.3378f)
        lineTo(856.3451f, 403.3913f)
        cubicTo(867.9926f, 421.0787f, 867.9927f, 444.002f, 856.3452f, 461.6894f)
        lineTo(818.7742f, 518.743f)
        cubicTo(812.4913f, 528.2839f, 809.4593f, 539.5995f, 810.1299f, 551.0036f)
        lineTo(814.1406f, 619.1989f)
        cubicTo(815.3839f, 640.3404f, 803.9223f, 660.1926f, 784.9916f, 669.6865f)
        lineTo(723.9274f, 700.3109f)
        cubicTo(713.7158f, 705.4321f, 705.4321f, 713.7157f, 700.3109f, 723.9273f)
        lineTo(669.6866f, 784.9915f)
        cubicTo(660.1926f, 803.9222f, 640.3404f, 815.3839f, 619.1989f, 814.1406f)
        lineTo(551.0036f, 810.1299f)
        cubicTo(539.5995f, 809.4593f, 528.2839f, 812.4913f, 518.743f, 818.7742f)
        lineTo(461.6894f, 856.3451f)
        cubicTo(444.0021f, 867.9926f, 421.0787f, 867.9927f, 403.3914f, 856.3452f)
        lineTo(346.3378f, 818.7742f)
        cubicTo(336.7969f, 812.4913f, 325.4812f, 809.4593f, 314.0771f, 810.1299f)
        lineTo(245.8818f, 814.1406f)
        cubicTo(224.7404f, 815.3839f, 204.8882f, 803.9223f, 195.3942f, 784.9916f)
        lineTo(164.7699f, 723.9274f)
        cubicTo(159.6486f, 713.7158f, 151.365f, 705.4321f, 141.1534f, 700.3109f)
        lineTo(80.0892f, 669.6866f)
        cubicTo(61.1585f, 660.1926f, 49.6968f, 640.3404f, 50.9402f, 619.199f)
        lineTo(54.9508f, 551.0036f)
        cubicTo(55.6215f, 539.5995f, 52.5895f, 528.2839f, 46.3066f, 518.743f)
        lineTo(8.7356f, 461.6894f)
        cubicTo(-2.9119f, 444.0021f, -2.9119f, 421.0787f, 8.7356f, 403.3914f)
        lineTo(46.3066f, 346.3378f)
        cubicTo(52.5895f, 336.7969f, 55.6215f, 325.4813f, 54.9508f, 314.0771f)
        lineTo(50.9402f, 245.8818f)
        cubicTo(49.6968f, 224.7404f, 61.1585f, 204.8882f, 80.0892f, 195.3942f)
        lineTo(141.1534f, 164.7699f)
        cubicTo(151.365f, 159.6486f, 159.6486f, 151.365f, 164.7699f, 141.1534f)
        lineTo(195.3942f, 80.0892f)
        cubicTo(204.8882f, 61.1585f, 224.7403f, 49.6968f, 245.8818f, 50.9402f)
        lineTo(314.0771f, 54.9508f)
        cubicTo(325.4813f, 55.6215f, 336.7969f, 52.5895f, 346.3378f, 46.3066f)
        lineTo(403.3913f, 8.7356f)
        close()
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val scaled = Path().apply {
            addPath(path)
            transform(Matrix().apply { scale(size.width / base, size.height / base) })
        }
        return Outline.Generic(scaled)
    }
}
