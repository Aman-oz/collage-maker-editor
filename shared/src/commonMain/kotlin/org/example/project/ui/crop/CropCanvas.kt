/*
 * The free-corners part of this file (touch radii, handle scaling, edge handles, the loupe that
 * follows a dragged corner) is ported from ImageToolbox's FreeCornersCropper, Copyright (c)
 * 2024-2026 T8RIN (Malik Mukhametzyanov), licensed under the Apache License, Version 2.0
 * (http://www.apache.org/licenses/LICENSE-2.0). Changes: rewritten for Compose Multiplatform, the
 * Android-only `Modifier.magnifier` replaced by a loupe drawn on the canvas, and merged with this
 * app's rectangle crop and rotation.
 */
package org.example.project.ui.crop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.example.project.i18n.tr
import org.example.project.ui.common.excludeSystemGestures
import org.example.project.ui.common.navSharedElement

/** Where the crop sits on screen: view space (see CropGeometry.kt) scaled by [scale] about [center]. */
private class StageGeometry(val center: Offset, val scale: Float) {
    fun toScreen(p: Offset): Offset = center + p * scale
    fun toView(p: Offset): Offset = (p - center) / scale
    fun toScreen(r: Rect): Rect = Rect(toScreen(r.topLeft), toScreen(r.bottomRight))
}

private val HandleRadius = 8.dp
private val MagnifierRadius = 50.dp
private const val MagnifierZoom = 2f

/**
 * The photo, turned by the crop's rotation and fitted to the stage, with the crop rectangle (or the
 * free-corners quad) over it. Drags move corners, edges or — if allowed — the whole crop; the
 * magnifier shows what's under a dragged corner or edge.
 */
@Composable
internal fun CropCanvas(
    state: CropState,
    image: ImageBitmap,
    accent: Color,
    loupeBackground: Color,
    cropSharedKey: Any?,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val boxWidth = constraints.maxWidth.toFloat()
        val boxHeight = constraints.maxHeight.toFloat()
        val insetPx = with(density) { CropStageInset.toPx() }
        val imageWidth = image.width.toFloat()
        val imageHeight = image.height.toFloat()
        val rotation = state.rotation
        val rotatedBounds = rotatedImageBounds(imageWidth, imageHeight, rotation)
        val scale = min((boxWidth - 2 * insetPx) / rotatedBounds.width, (boxHeight - 2 * insetPx) / rotatedBounds.height)
            .coerceAtLeast(0.0001f)
        val geometry = StageGeometry(Offset(boxWidth / 2f, boxHeight / 2f), scale)
        val latestGeometry = rememberUpdatedState(geometry)

        val handleRadiusPx = with(density) { HandleRadius.toPx() }
        val rectHandleTouchPx = with(density) { 28.dp.toPx() }
        val radii = with(density) {
            QuadTouchRadii(
                strictCorner = max(handleRadiusPx * 1.9f, 22.dp.toPx()),
                corner = max(handleRadiusPx * 3.2f, 30.dp.toPx()),
                edge = max(handleRadiusPx * 2.5f, 22.dp.toPx()),
            )
        }
        val minSizePx = with(density) { 40.dp.toPx() }

        // With "fit to image" off the crop may go anywhere on the stage, short of the very edge.
        val looseBounds = Rect(
            geometry.toView(Offset(handleRadiusPx, handleRadiusPx)),
            geometry.toView(Offset(boxWidth - handleRadiusPx, boxHeight - handleRadiusPx)),
        )
        SideEffect { state.onLooseBoundsChanged(looseBounds) }

        // The quarter-turn button bakes the turn into the bitmap at once; this turns the old
        // picture into the new one instead of jumping.
        val quarterTurn = remember { Animatable(0f) }
        val seenQuarterTurns = remember { intArrayOf(state.quarterTurnCount) }
        LaunchedEffect(state.quarterTurnCount) {
            if (state.quarterTurnCount != seenQuarterTurns[0]) {
                seenQuarterTurns[0] = state.quarterTurnCount
                quarterTurn.snapTo(-90f)
                quarterTurn.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow))
            }
        }

        var rectHandle by remember { mutableStateOf<CropHandle?>(null) }
        var quadTarget by remember { mutableStateOf<QuadDragTarget?>(null) }
        // The view-space point the loupe looks at while a corner or edge is dragged.
        var magnifierFocus by remember { mutableStateOf<Offset?>(null) }

        val selectedCorner = (quadTarget as? QuadDragTarget.Corner)?.index
        val selectedEdge = quadTarget as? QuadDragTarget.Edge
        val pointScales = List(4) { index -> animateFloatAsState(if (index == selectedCorner) 1.4f else 1f) }
        val edgeScales = QuadEdges.map { (first, second) ->
            animateFloatAsState(if (selectedEdge?.firstIndex == first && selectedEdge.secondIndex == second) 1.4f else 1f)
        }

        val drawPhoto: DrawScope.(StageGeometry) -> Unit = { g ->
            withTransform({
                translate(g.center.x, g.center.y)
                scale(g.scale, g.scale, pivot = Offset.Zero)
                rotate(rotation, pivot = Offset.Zero)
                translate(-imageWidth / 2f, -imageHeight / 2f)
            }) {
                drawImage(image = image, filterQuality = FilterQuality.Medium)
            }
        }

        val stageModifier = Modifier.fillMaxSize().graphicsLayer { rotationZ = quarterTurn.value }

        Canvas(modifier = stageModifier.semantics { contentDescription = tr("Photo to crop") }) {
            drawPhoto(geometry)
        }

        if (cropSharedKey != null) {
            // The shared element: a box exactly over the crop, showing the same pixels the photo
            // underneath shows there. At rest it can't be told apart from the photo; in a
            // transition it is the cropped picture that flies to the next screen, or that the next
            // screen's photo shrinks back into. The handles canvas still draws over it.
            val cropBox = geometry.toScreen(if (state.freeCorners) state.points.boundingRect() else state.cropRect)
            Box(
                modifier = Modifier
                    .offset { IntOffset(cropBox.left.roundToInt(), cropBox.top.roundToInt()) }
                    .size(with(density) { cropBox.width.toDp() }, with(density) { cropBox.height.toDp() })
                    .navSharedElement(cropSharedKey)
                    .clipToBounds(),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    translate(-cropBox.left, -cropBox.top) { drawPhoto(geometry) }
                }
            }
        }

        // The handles sit near the screen's sides, where Android's back swipe would take the drag.
        val handleZone = with(density) { 24.dp.toPx() }
        val handleSpots = if (state.freeCorners) {
            val screenPoints = state.points.map(geometry::toScreen)
            screenPoints + QuadEdges.map { (first, second) -> (screenPoints[first] + screenPoints[second]) / 2f }
        } else {
            val rect = geometry.toScreen(state.cropRect)
            listOf(rect.topLeft, rect.topRight, rect.bottomLeft, rect.bottomRight, rect.centerLeft, rect.centerRight)
        }
        val exclusionRects = handleSpots.map { Rect(it, handleZone) }

        Canvas(
            modifier = stageModifier.excludeSystemGestures(exclusionRects).pointerInput(state, image) {
                fun finish() {
                    rectHandle = null
                    quadTarget = null
                    magnifierFocus = null
                }
                var gestureRect = state.cropRect
                detectDragGestures(
                    onDragStart = { start ->
                        val g = latestGeometry.value
                        if (state.freeCorners) {
                            quadTarget = findQuadDragTarget(state.points.map(g::toScreen), start, radii, state.moveAreaEnabled)
                        } else {
                            gestureRect = state.cropRect
                            rectHandle = hitTest(start, g.toScreen(gestureRect), rectHandleTouchPx)
                                ?.takeUnless { it == CropHandle.Move && !state.moveAreaEnabled }
                        }
                    },
                    onDragEnd = ::finish,
                    onDragCancel = ::finish,
                    onDrag = { change, dragAmount ->
                        val g = latestGeometry.value
                        val delta = dragAmount / g.scale
                        val target = quadTarget
                        val handle = rectHandle
                        if (state.freeCorners && target != null) {
                            change.consume()
                            val points = state.points
                            val moved = if (target is QuadDragTarget.Corner) {
                                points.toMutableList().also { it[target.index] = state.constrainPoint(it[target.index] + delta) }
                            } else {
                                constrainedStep(
                                    current = points,
                                    delta = delta,
                                    step = { d -> points.mapIndexed { i, p -> if (i in target.pointIndices) p + d else p } },
                                    valid = { candidate -> target.pointIndices.all { state.isPointAllowed(candidate[it]) } },
                                )
                            }
                            state.updatePoints(moved)
                            magnifierFocus = if (state.magnifierEnabled) target.focusPoint(moved) else null
                        } else if (!state.freeCorners && handle != null) {
                            change.consume()
                            val bounds = if (state.coerceToImage) {
                                rotatedImageBounds(image.width.toFloat(), image.height.toFloat(), state.rotation)
                            } else {
                                state.freeBounds()
                            }
                            val minSize = minSizePx / g.scale
                            val ratio = state.selectedOption.ratio
                            val from = gestureRect
                            gestureRect = constrainedStep(
                                current = from,
                                delta = delta,
                                step = { d ->
                                    when (handle) {
                                        is CropHandle.Corner -> resizeCropRect(from, handle.corner, d, ratio, bounds, minSize)
                                        is CropHandle.Edge -> resizeCropEdge(from, handle.edge, d, ratio, bounds, minSize)
                                        CropHandle.Move -> translateCropRect(from, d, bounds)
                                    }
                                },
                                valid = state::isRectAllowed,
                            )
                            state.updateCropRect(gestureRect)
                            magnifierFocus = if (state.magnifierEnabled) handle.focusPoint(gestureRect) else null
                        }
                    },
                )
            },
        ) {
            val photoQuad = imageQuad(imageWidth, imageHeight, rotation).map(geometry::toScreen)
            // The loupe leaves the handles out, so what's under the dragged corner stays visible.
            val scene: DrawScope.(Boolean) -> Unit = { withHandles ->
                if (state.freeCorners) {
                    drawQuadOverlay(
                        points = state.points.map(geometry::toScreen),
                        photoQuad = photoQuad,
                        accent = accent,
                        handleRadius = handleRadiusPx,
                        pointScales = pointScales.map { it.value },
                        edgeScales = edgeScales.map { it.value },
                        withHandles = withHandles,
                    )
                } else {
                    val screenRect = geometry.toScreen(state.cropRect)
                    val mask = if (state.mask.isRectangle) null else maskPath(state.maskShape, screenRect, this)
                    drawCropOverlay(screenRect, photoQuad, accent, withHandles, mask)
                }
            }
            scene(true)

            val focus = magnifierFocus
            if (focus != null) {
                val focusOnScreen = geometry.toScreen(focus)
                val radius = MagnifierRadius.toPx()
                val gap = radius + 36.dp.toPx()
                val above = focusOnScreen.y - gap - radius >= 0f
                val loupeCenter = Offset(
                    x = focusOnScreen.x.coerceIn(radius, max(radius, size.width - radius)),
                    y = if (above) focusOnScreen.y - gap else focusOnScreen.y + gap,
                )
                val circle = Path().apply { addOval(Rect(loupeCenter, radius)) }
                clipPath(circle) {
                    drawRect(loupeBackground)
                    withTransform({
                        translate(loupeCenter.x, loupeCenter.y)
                        scale(MagnifierZoom, MagnifierZoom, pivot = Offset.Zero)
                        translate(-focusOnScreen.x, -focusOnScreen.y)
                    }) {
                        drawPhoto(geometry)
                        scene(false)
                    }
                    val arm = 7.dp.toPx()
                    val cross = 1.5.dp.toPx()
                    drawLine(Color.White, loupeCenter - Offset(arm, 0f), loupeCenter + Offset(arm, 0f), strokeWidth = cross, cap = StrokeCap.Round)
                    drawLine(Color.White, loupeCenter - Offset(0f, arm), loupeCenter + Offset(0f, arm), strokeWidth = cross, cap = StrokeCap.Round)
                }
                drawCircle(Color.Black.copy(alpha = 0.25f), radius + 1.5.dp.toPx(), loupeCenter, style = Stroke(1.dp.toPx()))
                drawCircle(Color.White, radius, loupeCenter, style = Stroke(2.dp.toPx()))
            }
        }
    }
}

/** The loupe follows the dragged corner, or the middle of the dragged edge; not a whole-rect move. */
private fun CropHandle.focusPoint(rect: Rect): Offset? = when (this) {
    is CropHandle.Corner -> when (corner) {
        RectCorner.TopLeft -> rect.topLeft
        RectCorner.TopRight -> rect.topRight
        RectCorner.BottomLeft -> rect.bottomLeft
        RectCorner.BottomRight -> rect.bottomRight
    }
    is CropHandle.Edge -> when (edge) {
        RectEdge.Left -> rect.centerLeft
        RectEdge.Top -> rect.topCenter
        RectEdge.Right -> rect.centerRight
        RectEdge.Bottom -> rect.bottomCenter
    }
    CropHandle.Move -> null
}

private fun polygonPath(points: List<Offset>): Path = Path().apply {
    moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
    close()
}

/** Dims the photo outside [crop] (the stage around the photo is left alone). */
private fun DrawScope.drawScrim(photoQuad: List<Offset>, crop: Path) {
    clipPath(crop, clipOp = ClipOp.Difference) {
        drawPath(polygonPath(photoQuad), Color.Black.copy(alpha = 0.5f))
    }
}

/**
 * The rectangle crop: scrim, then the accent border, rule-of-thirds grid, inset corner brackets and
 * white edge bars. With a crop [mask], the scrim also covers what the mask cuts away and the mask's
 * outline is drawn inside the rectangle.
 */
private fun DrawScope.drawCropOverlay(
    cropRect: Rect,
    photoQuad: List<Offset>,
    accent: Color,
    withHandles: Boolean,
    mask: Path?,
) {
    drawScrim(photoQuad, mask ?: Path().apply { addRect(cropRect) })
    if (mask != null) {
        drawPath(mask, Color.Black.copy(alpha = 0.35f), style = Stroke(width = 3.dp.toPx()))
        drawPath(mask, Color.White, style = Stroke(width = 1.5.dp.toPx()))
    }

    val gridStroke = 1.dp.toPx()
    for (i in 1..2) {
        val x = cropRect.left + cropRect.width * i / 3f
        drawLine(accent, Offset(x, cropRect.top), Offset(x, cropRect.bottom), strokeWidth = gridStroke)
        val y = cropRect.top + cropRect.height * i / 3f
        drawLine(accent, Offset(cropRect.left, y), Offset(cropRect.right, y), strokeWidth = gridStroke)
    }
    drawRect(accent, topLeft = cropRect.topLeft, size = cropRect.size, style = Stroke(width = 3.dp.toPx()))
    if (!withHandles) return

    val inset = 8.dp.toPx()
    val arm = 14.dp.toPx()
    val bracketStroke = 3.dp.toPx()
    if (cropRect.width > 2 * (inset + arm) && cropRect.height > 2 * (inset + arm)) {
        val inner = Rect(cropRect.left + inset, cropRect.top + inset, cropRect.right - inset, cropRect.bottom - inset)
        val brackets = listOf(
            inner.topLeft to Offset(1f, 1f),
            inner.topRight to Offset(-1f, 1f),
            inner.bottomLeft to Offset(1f, -1f),
            inner.bottomRight to Offset(-1f, -1f),
        )
        for ((corner, dir) in brackets) {
            drawLine(accent, corner, corner + Offset(arm * dir.x, 0f), strokeWidth = bracketStroke, cap = StrokeCap.Square)
            drawLine(accent, corner, corner + Offset(0f, arm * dir.y), strokeWidth = bracketStroke, cap = StrokeCap.Square)
        }
    }

    val bar = 11.dp.toPx()
    val barStroke = 6.dp.toPx()
    val center = cropRect.center
    listOf(Offset(center.x, cropRect.top), Offset(center.x, cropRect.bottom)).forEach { mid ->
        drawLine(Color.White, mid - Offset(bar, 0f), mid + Offset(bar, 0f), strokeWidth = barStroke, cap = StrokeCap.Round)
    }
    listOf(Offset(cropRect.left, center.y), Offset(cropRect.right, center.y)).forEach { mid ->
        drawLine(Color.White, mid - Offset(0f, bar), mid + Offset(0f, bar), strokeWidth = barStroke, cap = StrokeCap.Round)
    }
}

/**
 * The free-corners quad: scrim, a thirds grid that follows the quad's sides, the border, a bar on
 * each edge's middle and a round handle on each corner (the dragged one grows).
 */
private fun DrawScope.drawQuadOverlay(
    points: List<Offset>,
    photoQuad: List<Offset>,
    accent: Color,
    handleRadius: Float,
    pointScales: List<Float>,
    edgeScales: List<Float>,
    withHandles: Boolean,
) {
    if (points.size != 4) return
    val frame = polygonPath(points)
    drawScrim(photoQuad, frame)

    val (tl, tr, br, bl) = points
    val gridStroke = 1.dp.toPx()
    for (i in 1..2) {
        val t = i / 3f
        drawLine(accent.copy(alpha = 0.8f), lerp(tl, tr, t), lerp(bl, br, t), strokeWidth = gridStroke)
        drawLine(accent.copy(alpha = 0.8f), lerp(tl, bl, t), lerp(tr, br, t), strokeWidth = gridStroke)
    }
    drawPath(frame, accent, style = Stroke(width = 2.dp.toPx()))
    if (!withHandles) return

    val barStroke = 4.dp.toPx()
    QuadEdges.forEachIndexed { index, (first, second) ->
        val a = points[first]
        val b = points[second]
        val vector = b - a
        val length = vector.getDistance()
        if (length > 0f) {
            val half = min(handleRadius * 1.5f * edgeScales[index], length / 2f)
            val along = vector / length * half
            val mid = (a + b) / 2f
            drawLine(Color.White, mid - along, mid + along, strokeWidth = barStroke * edgeScales[index], cap = StrokeCap.Round)
        }
    }
    points.forEachIndexed { index, point ->
        val radius = handleRadius * pointScales[index]
        drawCircle(accent, radius, point)
        drawCircle(Color.White, radius, point, style = Stroke(2.dp.toPx()))
    }
}
