package org.example.project.ui.crop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import org.example.project.ui.common.toReadable
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/** Renders the [rect] region of [source] into a new, correctly-sized [ImageBitmap]. */
internal fun cropImageBitmap(source: ImageBitmap, rect: IntRect): ImageBitmap {
    val width = rect.width.coerceAtLeast(1)
    val height = rect.height.coerceAtLeast(1)
    val cropped = ImageBitmap(width, height)
    Canvas(cropped).drawImageRect(
        image = source,
        srcOffset = IntOffset(rect.left, rect.top),
        srcSize = IntSize(width, height),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(width, height),
        paint = Paint(),
    )
    return cropped
}

internal fun fullImageRect(bitmap: ImageBitmap): Rect =
    Rect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())

/** The largest [ratio] (width/height) rect that fits centered within [bitmap]. */
internal fun centeredRectForRatio(bitmap: ImageBitmap, ratio: Float): Rect {
    val bw = bitmap.width.toFloat()
    val bh = bitmap.height.toFloat()
    var w = bw
    var h = bw / ratio
    if (h > bh) {
        h = bh
        w = bh * ratio
    }
    val left = (bw - w) / 2f
    val top = (bh - h) / 2f
    return Rect(left, top, left + w, top + h)
}

internal fun Rect.toIntRectClamped(bitmap: ImageBitmap): IntRect {
    val l = left.roundToInt().coerceIn(0, bitmap.width)
    val t = top.roundToInt().coerceIn(0, bitmap.height)
    val r = right.roundToInt().coerceIn(0, bitmap.width)
    val b = bottom.roundToInt().coerceIn(0, bitmap.height)
    return IntRect(l, t, r.coerceAtLeast(l + 1), b.coerceAtLeast(t + 1))
}

/**
 * [rect] (in crop view space, see CropGeometry.kt) of [source] turned by [rotation] degrees.
 * Unrotated crops that stay on the photo copy pixels exactly; anything else is resampled, with
 * whatever falls outside the photo left transparent.
 */
internal fun renderRectCrop(image: ImageBitmap, rotation: Float, rect: Rect): ImageBitmap {
    // A hardware bitmap (Android) can't be drawn into a bitmap canvas.
    val source = image.toReadable()
    val halfWidth = source.width / 2f
    val halfHeight = source.height / 2f
    if (rotation == 0f) {
        val inBitmap = rect.translate(halfWidth, halfHeight)
        if (inBitmap.isInside(fullImageRect(source))) return cropImageBitmap(source, inBitmap.toIntRectClamped(source))
    }
    val width = rect.width.roundToInt().coerceAtLeast(1)
    val height = rect.height.roundToInt().coerceAtLeast(1)
    val output = ImageBitmap(width, height)
    Canvas(output).apply {
        translate(-rect.left, -rect.top)
        rotate(rotation)
        drawImage(source, Offset(-halfWidth, -halfHeight), Paint().apply { filterQuality = FilterQuality.High })
    }
    return output
}

/**
 * The free-corners crop: the quad [points] (view space, clockwise from top-left) of [source] turned
 * by [rotation], flattened into a rectangle by a perspective transform, the way ImageToolbox's
 * FreeCrop warps it with OpenCV.
 */
internal fun renderQuadCrop(image: ImageBitmap, rotation: Float, points: List<Offset>): ImageBitmap {
    val source = image.toReadable()
    val (quadWidth, quadHeight) = quadOutputSize(points)
    val width = quadWidth.roundToInt().coerceAtLeast(1)
    val height = quadHeight.roundToInt().coerceAtLeast(1)
    val target = listOf(Offset(0f, 0f), Offset(width.toFloat(), 0f), Offset(width.toFloat(), height.toFloat()), Offset(0f, height.toFloat()))
    val output = ImageBitmap(width, height)
    Canvas(output).apply {
        concat(perspectiveTransform(points, target))
        rotate(rotation)
        drawImage(source, Offset(-source.width / 2f, -source.height / 2f), Paint().apply { filterQuality = FilterQuality.High })
    }
    return output
}

/**
 * [source] cut to [shape] stretched over the whole bitmap, transparent outside it, the way
 * ImageToolbox's CropAgent masks a crop: the shape is drawn, then the photo over it with SrcIn so
 * the edge stays anti-aliased.
 */
internal fun applyCropMask(source: ImageBitmap, shape: Shape): ImageBitmap {
    val output = ImageBitmap(source.width, source.height)
    val bounds = Rect(0f, 0f, source.width.toFloat(), source.height.toFloat())
    Canvas(output).apply {
        saveLayer(bounds, Paint())
        drawPath(maskPath(shape, bounds, Density(1f)), Paint())
        drawImage(source, Offset.Zero, Paint().apply { blendMode = BlendMode.SrcIn })
        restore()
    }
    return output
}
