/*
 * Parts of this file (the free-corners drag targets and hit testing: [QuadDragTarget],
 * [findQuadDragTarget], [edgeTouch], [isInsidePolygon], [quadOutputSize]) are ported from
 * ImageToolbox's FreeCornersCropper (lib/opencv-tools), Copyright (c) 2024-2026 T8RIN
 * (Malik Mukhametzyanov), licensed under the Apache License, Version 2.0
 * (http://www.apache.org/licenses/LICENSE-2.0). Changes: rewritten for Compose Multiplatform,
 * points kept in the crop's own view space, and the OpenCV warp replaced by a homography drawn
 * through a Compose [Matrix].
 */
package org.example.project.ui.crop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * The crop's "view space": bitmap pixel units, origin at the image's center, axes along the screen.
 * The image sits in it rotated by the crop's rotation (clockwise degrees, as Canvas.rotate turns),
 * and the crop rectangle / free corners stay axis-aligned to the screen while the photo turns under
 * them, the way a straighten tool behaves.
 */

internal fun Offset.rotatedBy(degrees: Float): Offset {
    if (degrees == 0f) return this
    val radians = degrees * PI.toFloat() / 180f
    val c = cos(radians)
    val s = sin(radians)
    return Offset(x * c - y * s, x * s + y * c)
}

/** A bitmap pixel position in view space. */
internal fun imageToView(point: Offset, width: Float, height: Float, rotation: Float): Offset =
    (point - Offset(width / 2f, height / 2f)).rotatedBy(rotation)

/** A view-space position in the bitmap's own pixels. */
internal fun viewToImage(point: Offset, width: Float, height: Float, rotation: Float): Offset =
    point.rotatedBy(-rotation) + Offset(width / 2f, height / 2f)

/** The bitmap's four corners in view space, clockwise from its top-left. */
internal fun imageQuad(width: Float, height: Float, rotation: Float): List<Offset> =
    listOf(Offset(0f, 0f), Offset(width, 0f), Offset(width, height), Offset(0f, height))
        .map { imageToView(it, width, height, rotation) }

/** The axis-aligned box around the rotated bitmap, centered on the origin. */
internal fun rotatedImageBounds(width: Float, height: Float, rotation: Float): Rect {
    val radians = rotation * PI.toFloat() / 180f
    val c = abs(cos(radians))
    val s = abs(sin(radians))
    val halfWidth = (width * c + height * s) / 2f
    val halfHeight = (width * s + height * c) / 2f
    return Rect(-halfWidth, -halfHeight, halfWidth, halfHeight)
}

private const val InsideEpsilon = 0.5f

internal fun isInsideImage(point: Offset, width: Float, height: Float, rotation: Float): Boolean {
    val p = viewToImage(point, width, height, rotation)
    return p.x >= -InsideEpsilon && p.x <= width + InsideEpsilon && p.y >= -InsideEpsilon && p.y <= height + InsideEpsilon
}

internal fun Rect.corners(): List<Offset> = listOf(topLeft, topRight, bottomRight, bottomLeft)

internal fun Rect.isInsideImage(width: Float, height: Float, rotation: Float): Boolean =
    corners().all { isInsideImage(it, width, height, rotation) }

internal fun Rect.isInside(bounds: Rect): Boolean =
    left >= bounds.left - InsideEpsilon && top >= bounds.top - InsideEpsilon &&
        right <= bounds.right + InsideEpsilon && bottom <= bounds.bottom + InsideEpsilon

/** The nearest point of the rotated bitmap to [point]. */
internal fun clampPointToImage(point: Offset, width: Float, height: Float, rotation: Float): Offset {
    val p = viewToImage(point, width, height, rotation)
    return imageToView(Offset(p.x.coerceIn(0f, width), p.y.coerceIn(0f, height)), width, height, rotation)
}

internal fun Offset.coerceIn(bounds: Rect): Offset =
    Offset(x.coerceIn(bounds.left, bounds.right), y.coerceIn(bounds.top, bounds.bottom))

/**
 * [rect] shrunk about its center, keeping its proportions, until it lies inside the rotated bitmap.
 * A center outside the bitmap is first pulled onto it. Never grows the rect.
 */
internal fun fitRectInsideImage(rect: Rect, width: Float, height: Float, rotation: Float): Rect {
    val center = clampPointToImage(rect.center, width, height, rotation)
    val centerInImage = viewToImage(center, width, height, rotation)
    var scale = 1f
    val halfWidth = rect.width / 2f
    val halfHeight = rect.height / 2f
    for (corner in listOf(Offset(-halfWidth, -halfHeight), Offset(halfWidth, -halfHeight), Offset(halfWidth, halfHeight), Offset(-halfWidth, halfHeight))) {
        val d = corner.rotatedBy(-rotation)
        scale = min(scale, maxStep(centerInImage.x, d.x, width))
        scale = min(scale, maxStep(centerInImage.y, d.y, height))
    }
    scale = scale.coerceAtLeast(0f)
    return Rect(center.x - halfWidth * scale, center.y - halfHeight * scale, center.x + halfWidth * scale, center.y + halfHeight * scale)
}

/** The largest s with 0 <= start + s * direction <= limit. */
private fun maxStep(start: Float, direction: Float, limit: Float): Float = when {
    direction > 0f -> (limit - start) / direction
    direction < 0f -> start / -direction
    else -> Float.POSITIVE_INFINITY
}

/** The largest [ratio] (width / height) rect centered on the origin that fits [bounds]. */
internal fun centeredRectForRatio(bounds: Rect, ratio: Float): Rect {
    var w = bounds.width
    var h = w / ratio
    if (h > bounds.height) {
        h = bounds.height
        w = h * ratio
    }
    val c = bounds.center
    return Rect(c.x - w / 2f, c.y - h / 2f, c.x + w / 2f, c.y + h / 2f)
}

internal fun List<Offset>.boundingRect(): Rect {
    if (isEmpty()) return Rect.Zero
    return Rect(minOf { it.x }, minOf { it.y }, maxOf { it.x }, maxOf { it.y })
}

/**
 * [step] applied to as much of [delta] as [valid] allows: all of it, else one axis of it (so a
 * drag against a slanted edge slides along it), else the largest valid fraction. [current] when
 * nothing moves.
 */
internal fun <T> constrainedStep(current: T, delta: Offset, step: (Offset) -> T, valid: (T) -> Boolean): T {
    step(delta).let { if (valid(it)) return it }
    val axes = if (abs(delta.x) >= abs(delta.y)) listOf(Offset(delta.x, 0f), Offset(0f, delta.y)) else listOf(Offset(0f, delta.y), Offset(delta.x, 0f))
    for (axis in axes) {
        if (axis == Offset.Zero) continue
        step(axis).let { if (valid(it)) return it }
    }
    var low = 0f
    var high = 1f
    repeat(10) {
        val mid = (low + high) / 2f
        if (valid(step(delta * mid))) low = mid else high = mid
    }
    return if (low > 0f) step(delta * low) else current
}

// ---- Free corners (ported from ImageToolbox's FreeCornersCropper) ----

/** What a touch on the free-corners quad grabs. Points are ordered top-left, top-right, bottom-right, bottom-left. */
internal sealed interface QuadDragTarget {
    data class Corner(val index: Int) : QuadDragTarget
    data class Edge(val firstIndex: Int, val secondIndex: Int) : QuadDragTarget
    data object Overlay : QuadDragTarget

    val pointIndices: List<Int>
        get() = when (this) {
            is Corner -> listOf(index)
            is Edge -> listOf(firstIndex, secondIndex)
            Overlay -> listOf(0, 1, 2, 3)
        }
}

internal val QuadEdges = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0)

/** Only the middle of an edge grabs it, so its ends still reach the corner handles. */
private val EdgeTouchProjectionRange = 0.20f..0.80f

internal data class QuadTouchRadii(val strictCorner: Float, val corner: Float, val edge: Float)

/**
 * A corner right under the finger first, then the nearest edge, then a corner in the wider radius,
 * then (if [overlayDraggable]) the inside of the quad.
 */
internal fun findQuadDragTarget(
    points: List<Offset>,
    touch: Offset,
    radii: QuadTouchRadii,
    overlayDraggable: Boolean,
): QuadDragTarget? {
    touchedCorner(points, touch, radii.strictCorner)?.let { return QuadDragTarget.Corner(it) }
    QuadEdges
        .mapNotNull { (first, second) ->
            val a = points.getOrNull(first) ?: return@mapNotNull null
            val b = points.getOrNull(second) ?: return@mapNotNull null
            val edge = touch.edgeTouch(a, b)
            if (edge.projection in EdgeTouchProjectionRange && edge.distanceSquared < radii.edge * radii.edge) {
                QuadDragTarget.Edge(first, second) to edge.distanceSquared
            } else {
                null
            }
        }
        .minByOrNull { it.second }
        ?.let { return it.first }
    touchedCorner(points, touch, radii.corner)?.let { return QuadDragTarget.Corner(it) }
    return if (overlayDraggable && touch.isInsidePolygon(points)) QuadDragTarget.Overlay else null
}

/** Where the magnifier looks while [this] is dragged: the corner, or the edge's midpoint. */
internal fun QuadDragTarget.focusPoint(points: List<Offset>): Offset? = when (this) {
    is QuadDragTarget.Corner -> points.getOrNull(index)
    is QuadDragTarget.Edge -> {
        val a = points.getOrNull(firstIndex)
        val b = points.getOrNull(secondIndex)
        if (a != null && b != null) (a + b) / 2f else null
    }
    QuadDragTarget.Overlay -> null
}

private fun touchedCorner(points: List<Offset>, touch: Offset, radius: Float): Int? = points
    .mapIndexedNotNull { index, point ->
        val distanceSquared = (point - touch).getDistanceSquared()
        if (distanceSquared < radius * radius) index to distanceSquared else null
    }
    .minByOrNull { it.second }
    ?.first

internal data class EdgeTouch(val distanceSquared: Float, val projection: Float)

internal fun Offset.edgeTouch(start: Offset, end: Offset): EdgeTouch {
    val segmentX = end.x - start.x
    val segmentY = end.y - start.y
    val lengthSquared = segmentX * segmentX + segmentY * segmentY
    if (lengthSquared == 0f) return EdgeTouch((this - start).getDistanceSquared(), 0f)
    val projection = (((x - start.x) * segmentX + (y - start.y) * segmentY) / lengthSquared).coerceIn(0f, 1f)
    val closest = Offset(start.x + projection * segmentX, start.y + projection * segmentY)
    return EdgeTouch((this - closest).getDistanceSquared(), projection)
}

internal fun Offset.isInsidePolygon(points: List<Offset>): Boolean {
    if (points.size < 3) return false
    var inside = false
    var previous = points.last()
    for (current in points) {
        if ((current.y > y) != (previous.y > y)) {
            val intersectionX = (previous.x - current.x) * (y - current.y) / (previous.y - current.y) + current.x
            if (x < intersectionX) inside = !inside
        }
        previous = current
    }
    return inside
}

/** The flattened size of a quad: its shorter opposite edges, as ImageToolbox's FreeCrop measures it. */
internal fun quadOutputSize(points: List<Offset>): Pair<Float, Float> {
    val (tl, tr, br, bl) = points
    val width = min((tr - tl).getDistance(), (br - bl).getDistance())
    val height = min((bl - tl).getDistance(), (br - tr).getDistance())
    return width to height
}

/** A quad's points are usable: four of them, a convex non-degenerate shape. */
internal fun List<Offset>.isUsableQuad(): Boolean {
    if (size != 4) return false
    var sign = 0
    for (i in 0 until 4) {
        val a = this[i]
        val b = this[(i + 1) % 4]
        val c = this[(i + 2) % 4]
        val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
        if (abs(cross) < 1e-3f) return false
        val s = if (cross > 0f) 1 else -1
        if (sign == 0) sign = s else if (s != sign) return false
    }
    val (w, h) = quadOutputSize(this)
    return w >= 1f && h >= 1f
}

/**
 * The projective transform taking the four [from] points onto the four [to] points, as a Compose
 * [Matrix] (its perspective terms included, which both Android's and Skia's canvases honour).
 */
internal fun perspectiveTransform(from: List<Offset>, to: List<Offset>): Matrix {
    // Solve for h00..h21 (h22 = 1): x' = (h00 x + h01 y + h02) / (h20 x + h21 y + 1), same for y'.
    val a = Array(8) { DoubleArray(9) }
    for (i in 0 until 4) {
        val x = from[i].x.toDouble()
        val y = from[i].y.toDouble()
        val u = to[i].x.toDouble()
        val v = to[i].y.toDouble()
        a[2 * i] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u)
        a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)
    }
    val h = solveLinearSystem(a)
    return Matrix().apply {
        values[Matrix.ScaleX] = h[0].toFloat()
        values[Matrix.SkewX] = h[1].toFloat()
        values[Matrix.TranslateX] = h[2].toFloat()
        values[Matrix.SkewY] = h[3].toFloat()
        values[Matrix.ScaleY] = h[4].toFloat()
        values[Matrix.TranslateY] = h[5].toFloat()
        values[Matrix.Perspective0] = h[6].toFloat()
        values[Matrix.Perspective1] = h[7].toFloat()
        values[Matrix.Perspective2] = 1f
    }
}

/** Gaussian elimination with partial pivoting on an n × (n + 1) augmented matrix. */
private fun solveLinearSystem(a: Array<DoubleArray>): DoubleArray {
    val n = a.size
    for (col in 0 until n) {
        var pivot = col
        for (row in col + 1 until n) if (abs(a[row][col]) > abs(a[pivot][col])) pivot = row
        val tmp = a[col]; a[col] = a[pivot]; a[pivot] = tmp
        val p = a[col][col]
        if (abs(p) < 1e-12) continue
        for (k in col..n) a[col][k] /= p
        for (row in 0 until n) {
            if (row == col) continue
            val f = a[row][col]
            if (f == 0.0) continue
            for (k in col..n) a[row][k] -= f * a[col][k]
        }
    }
    return DoubleArray(n) { a[it][n] }
}

internal fun lerp(a: Offset, b: Offset, t: Float): Offset = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
