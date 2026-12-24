/*
 * Resize types, anchors, canvas positions and presets are ported from ImageToolbox
 * (https://github.com/T8RIN/ImageToolbox, Copyright 2023 T8RIN, Apache License 2.0):
 * ResizeType, ResizeAnchor, Position, Preset and AndroidImageScaler / AndroidImageTransformer.
 */
package org.example.project.ui.phototools

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.example.project.i18n.tr

/** How "By size" fits the photo to the width × height typed in. */
enum class ResizeType(private val englishLabel: String, private val englishDescription: String) {
    Explicit("Explicit", "Makes the photo exactly this width and height; it may stretch."),
    Flexible("Flexible", "Keeps the photo's proportions, sized from the side you choose."),
    Crop("Crop", "Puts the photo on a canvas of this size; what falls outside is cut off."),
    Fit("Fit", "Fits the whole photo inside this size; the space around it is filled."),
    ;

    val label: String get() = tr(englishLabel)
    val description: String get() = tr(englishDescription)
}

/** Which side a [ResizeType.Flexible] resize follows. */
enum class ResizeAnchor(private val englishLabel: String) {
    Default("Auto"),
    Width("Width"),
    Height("Height"),
    Max("Larger"),
    Min("Smaller"),
    ;

    val label: String get() = tr(englishLabel)
}

/** Where the photo sits on a Crop or Fit canvas, in reading order (ImageToolbox's Position.entriesSorted). */
enum class CanvasPosition { TopLeft, TopCenter, TopRight, CenterLeft, Center, CenterRight, BottomLeft, BottomCenter, BottomRight }

/** The blur radius slider's range, in thousandths of the canvas's longer side (ImageToolbox: 5..100, 35 by default). */
val CanvasBlurRange: IntRange = 5..100
const val DefaultCanvasBlur = 35

/** ImageToolbox's default percentage presets. */
val PercentPresets: List<Int> = listOf(100, 90, 80, 70, 60, 50)

/** Telegram's sticker size: 512 px on the longer side, as a lossless PNG. */
const val TelegramSide = 512

/** An aspect-ratio preset: [ratio] is width / height. */
data class AspectPreset(val label: String, val ratio: Float)

/** A pick of ImageToolbox's aspect ratios (DomainAspectRatio.defaultList), the ones people post at. */
val AspectPresets: List<AspectPreset> = listOf(
    AspectPreset("1:1", 1f),
    AspectPreset("4:5", 4f / 5),
    AspectPreset("3:4", 3f / 4),
    AspectPreset("2:3", 2f / 3),
    AspectPreset("9:16", 9f / 16),
    AspectPreset("4:3", 4f / 3),
    AspectPreset("3:2", 3f / 2),
    AspectPreset("16:9", 16f / 9),
    AspectPreset("1.91:1", 1.91f),
    AspectPreset("21:9", 21f / 9),
)

/**
 * ImageToolbox's Preset.AspectRatio: the photo's own size grown on one side to [ratio]. Without
 * [fit] the other side is kept and the canvas is cut to the ratio (a crop); with it the canvas grows
 * so the whole photo fits inside.
 */
fun aspectPresetSize(source: PixelSize, ratio: Float, fit: Boolean): PixelSize {
    val w = source.width.toFloat()
    val h = source.height.toFloat()
    val condition = if (fit) ratio > w / h else ratio < w / h
    return if (condition) {
        PixelSize((h * ratio).roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
    } else {
        PixelSize(w.roundToInt().coerceAtLeast(1), (w / ratio).roundToInt().coerceAtLeast(1))
    }
}

/** ImageToolbox's flexible resize: the photo's own proportions, sized by [anchor] from [width] × [height]. */
fun flexibleSize(source: PixelSize, width: Int, height: Int, anchor: ResizeAnchor): PixelSize {
    val aspect = source.width.toFloat() / source.height
    val byWidth = PixelSize(width, (width / aspect).toInt().coerceAtLeast(1))
    val byHeight = PixelSize((height * aspect).toInt().coerceAtLeast(1), height)
    return when (anchor) {
        ResizeAnchor.Max -> if (width >= height) byWidth else byHeight
        ResizeAnchor.Min -> if (width >= height) byHeight else byWidth
        ResizeAnchor.Width -> byWidth
        ResizeAnchor.Height -> byHeight
        ResizeAnchor.Default -> {
            val longest = max(width, height)
            if (source.height >= source.width) {
                PixelSize((longest * aspect).toInt().coerceAtLeast(1), longest)
            } else {
                PixelSize(longest, (longest / aspect).toInt().coerceAtLeast(1))
            }
        }
    }
}

/** The size [ResizeType.Fit] draws the photo at: as large as fits inside the canvas, proportions kept. */
fun fitInsideSize(source: PixelSize, target: PixelSize): PixelSize {
    val f = min(target.width.toDouble() / source.width, target.height.toDouble() / source.height)
    return PixelSize((source.width * f).roundToInt().coerceIn(1, target.width), (source.height * f).roundToInt().coerceIn(1, target.height))
}

/** The size [ResizeType.Crop] draws the photo at: its own size, or grown to cover the canvas when [upscale] is on. */
fun cropDrawSize(source: PixelSize, target: PixelSize, upscale: Boolean): PixelSize {
    val f = if (upscale) max(target.width.toDouble() / source.width, target.height.toDouble() / source.height).coerceAtLeast(1.0) else 1.0
    return PixelSize((source.width * f).toInt().coerceAtLeast(1), (source.height * f).toInt().coerceAtLeast(1))
}

/** How the resize options in [PhotoToolSettings] turn a photo into its "By size" result. */
internal class ResizeSpec(
    val type: ResizeType,
    val anchor: ResizeAnchor,
    val scaleMode: ScaleMode,
    val colorSpace: ScaleColorSpace,
    /** Crop/Fit background: `null` for the blurred photo, else this ARGB colour (0 = transparent). */
    val canvasColor: Int?,
    val blurRadius: Int,
    val position: CanvasPosition,
    val upscaleToFit: Boolean,
)

/** Resizes [source] to the [target] box the settings asked for, the ImageToolbox way for each [ResizeSpec.type]. */
internal suspend fun resizeBy(source: ImageBitmap, target: PixelSize, spec: ResizeSpec): ImageBitmap {
    val size = PixelSize(source.width, source.height)
    suspend fun scaled(to: PixelSize) = resample(source, to.width, to.height, spec.scaleMode, spec.colorSpace)
    return when (spec.type) {
        ResizeType.Explicit -> scaled(target)
        ResizeType.Flexible -> scaled(flexibleSize(size, target.width, target.height, spec.anchor))
        ResizeType.Fit -> onCanvas(scaled(fitInsideSize(size, target)), source, target, spec)
        ResizeType.Crop -> {
            val draw = cropDrawSize(size, target, spec.upscaleToFit)
            if (draw == target) scaled(target) else onCanvas(scaled(draw), source, target, spec)
        }
    }
}

/**
 * A [target]-sized canvas: cleared, filled with the colour or with [source] stretched to cover it
 * and blurred, then [image] drawn at the chosen position (cut off where it overhangs).
 */
private fun onCanvas(image: ImageBitmap, source: ImageBitmap, target: PixelSize, spec: ResizeSpec): ImageBitmap {
    val out = ImageBitmap(target.width, target.height)
    val canvas = Canvas(out)
    val color = spec.canvasColor
    if (color == null) {
        val background = blurredCover(source, target, spec.blurRadius)
        canvas.drawImageRect(
            image = background,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(background.width, background.height),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(target.width, target.height),
            paint = Paint().apply { filterQuality = FilterQuality.High },
        )
    } else if (color != 0) {
        canvas.drawRect(0f, 0f, target.width.toFloat(), target.height.toFloat(), Paint().apply { this.color = Color(color) })
    }
    val (left, top) = position(spec.position, target, PixelSize(image.width, image.height))
    canvas.drawImage(image, androidx.compose.ui.geometry.Offset(left.toFloat(), top.toFloat()), Paint())
    return out
}

/** ImageToolbox's Canvas.drawBitmap(bitmap, position): where an [inner] picture's top-left goes on [outer]. */
private fun position(position: CanvasPosition, outer: PixelSize, inner: PixelSize): Pair<Int, Int> {
    val column = position.ordinal % 3
    val row = position.ordinal / 3
    val left = when (column) {
        0 -> 0
        1 -> (outer.width - inner.width) / 2
        else -> outer.width - inner.width
    }
    val top = when (row) {
        0 -> 0
        1 -> (outer.height - inner.height) / 2
        else -> outer.height - inner.height
    }
    return left to top
}

/** The longest side the blurred background is computed at; it is stretched up after, which a blur hides. */
private const val BlurWorkSide = 360

/**
 * [source] stretched to cover [target] and blurred by [radius] thousandths of the target's longer
 * side (ImageToolbox's stack blur radius), worked out small and returned small.
 */
private fun blurredCover(source: ImageBitmap, target: PixelSize, radius: Int): ImageBitmap {
    val cover = max(target.width.toDouble() / source.width, target.height.toDouble() / source.height)
    val work = min(1.0, BlurWorkSide / max(target.width, target.height).toDouble())
    val w = (target.width * work).roundToInt().coerceAtLeast(1)
    val h = (target.height * work).roundToInt().coerceAtLeast(1)
    // The covering picture, centred, as seen through the small canvas.
    val small = ImageBitmap(w, h)
    val srcW = (target.width / cover).roundToInt().coerceIn(1, source.width)
    val srcH = (target.height / cover).roundToInt().coerceIn(1, source.height)
    val canvas = Canvas(small)
    canvas.drawImageRect(
        image = source,
        srcOffset = IntOffset((source.width - srcW) / 2, (source.height - srcH) / 2),
        srcSize = IntSize(srcW, srcH),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(w, h),
        paint = Paint().apply { filterQuality = FilterQuality.High },
    )
    val pixels = IntArray(w * h)
    small.readPixels(pixels, 0, 0, w, h)
    // A stack blur of radius R is close to a Gaussian of sigma R/2, and three box blurs of radius
    // r come within a few percent of a Gaussian of sigma r.
    val r = (radius / 1000.0 * max(w, h) / 2).roundToInt().coerceAtLeast(1)
    repeat(3) { boxBlur(pixels, w, h, r) }
    return argbToImageBitmap(pixels, w, h)
}

/** One horizontal and one vertical running-sum box blur of radius [r], in place, alpha included. */
private fun boxBlur(pixels: IntArray, w: Int, h: Int, r: Int) {
    val tmp = IntArray(pixels.size)
    blurPass(pixels, tmp, w, h, r, horizontal = true)
    blurPass(tmp, pixels, w, h, r, horizontal = false)
}

private fun blurPass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
    val lines = if (horizontal) h else w
    val length = if (horizontal) w else h
    val window = 2 * r + 1
    for (line in 0 until lines) {
        fun index(i: Int): Int {
            val c = i.coerceIn(0, length - 1)
            return if (horizontal) line * w + c else c * w + line
        }
        var sa = 0
        var sr = 0
        var sg = 0
        var sb = 0
        for (i in -r..r) {
            val p = src[index(i)]
            sa += p ushr 24; sr += (p shr 16) and 0xFF; sg += (p shr 8) and 0xFF; sb += p and 0xFF
        }
        for (i in 0 until length) {
            dst[index(i)] = ((sa / window) shl 24) or ((sr / window) shl 16) or ((sg / window) shl 8) or (sb / window)
            val out = src[index(i - r)]
            val inn = src[index(i + r + 1)]
            sa += (inn ushr 24) - (out ushr 24)
            sr += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
            sg += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
            sb += (inn and 0xFF) - (out and 0xFF)
        }
    }
}
