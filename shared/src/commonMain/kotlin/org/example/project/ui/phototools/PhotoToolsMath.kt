/*
 * Parts of this file are adapted from ImageToolbox (https://github.com/T8RIN/ImageToolbox),
 * Copyright 2023 T8RIN (Malik Mukhametzyanov), licensed under the Apache License, Version 2.0:
 * the "by limit" box fitting (LimitsImageScaler), the "resize by weight" idea of trading quality
 * then size for a byte budget (WeightImageScaler), and the part sizes of the grid split
 * (ImageSplitter). http://www.apache.org/licenses/LICENSE-2.0
 */
package org.example.project.ui.phototools

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlinx.serialization.Serializable
import org.example.project.i18n.tr

/** The four Photo Tools. Titles and descriptions are English keys, translated where shown. */
@Serializable
enum class PhotoTool(private val englishTitle: String, private val englishDescription: String) {
    Resize("Resize", "Change the width and height, or pick a quick size"),
    Compress("Compress", "Make photos lighter with less quality or size"),
    Convert("Convert", "Convert HEIC, JPG, PNG and WEBP photos"),
    Split("Split", "Cut a photo into a grid of pieces, saved in order"),
    ;

    val title: String get() = tr(englishTitle)
    val description: String get() = tr(englishDescription)
}

enum class SizeUnit { Pixels, Percent }

/** A width × height in pixels. */
data class PixelSize(val width: Int, val height: Int)

/**
 * What Compress's quality slider is called at the value it is on, so the number has a word beside
 * it. The steps are JPEG's usual reading: under 30 the blocks show, from 85 up the loss is hard to
 * see on a photo.
 */
enum class CompressQuality(private val englishLabel: String) {
    Low("Low"),
    Acceptable("Acceptable"),
    Good("Good"),
    Best("Best"),
    ;

    val label: String get() = tr(englishLabel)
}

fun compressQualityOf(quality: Int): CompressQuality = when {
    quality < 30 -> CompressQuality.Low
    quality < 60 -> CompressQuality.Acceptable
    quality < 85 -> CompressQuality.Good
    else -> CompressQuality.Best
}

/** Compress's two sliders, both percentages: the quality written, and the size kept. */
val CompressQualityRange = 10..100
val CompressDimensionsRange = 10..100

/** Resize's quick sizes, each the longest side the photo is taken to. */
val ResizeQuickPresets: List<Int> = listOf(720, 1080, 1280, 1920)

/** The grid presets offered by Split, as columns × rows; custom is premium. */
val SplitPresets: List<PixelSize> = listOf(PixelSize(2, 1), PixelSize(1, 2), PixelSize(2, 2), PixelSize(3, 3))

const val SplitMaxCount = 10

/** Every option of every tool, so the screen keeps one value whichever tool is open. */
@Serializable
data class PhotoToolSettings(
    val percentUnit: Boolean = true,
    /** The width (and, unlocked, the height) in px or %; Compress's size slider is the width in %. */
    val width: Int = 50,
    val height: Int = 50,
    val lockAspect: Boolean = true,
    /** Convert's format ([PhotoFormat.ordinal]) and the quality of every lossy write. */
    val convertFormat: Int = PhotoFormat.Jpeg.ordinal,
    val quality: Int = 90,
    val splitColumns: Int = 2,
    val splitRows: Int = 2,
    val customGrid: Boolean = false,
    /** By size, the ImageToolbox options: how the photo meets the typed size, and how it is resampled. */
    val resizeType: Int = ResizeType.Explicit.ordinal,
    val resizeAnchor: Int = ResizeAnchor.Default.ordinal,
    val scaleMode: Int = ScaleMode.Default.ordinal,
    val colorSpace: Int = ScaleColorSpace.Default.ordinal,
    /** Crop and Fit's canvas: the blurred photo, or [canvasColor] (ARGB; 0 is transparent). */
    val canvasBlurred: Boolean = true,
    val canvasColor: Int = 0,
    val blurRadius: Int = DefaultCanvasBlur,
    val canvasPosition: Int = CanvasPosition.Center.ordinal,
    val upscaleToFit: Boolean = false,
    /** Presets: Telegram's sticker size, or an aspect ratio (width / height; 0 for none). */
    val telegram: Boolean = false,
    val aspectRatio: Float = 0f,
    val aspectFit: Boolean = false,
    /** Lossless WEBP when the result is WEBP (ImageToolbox's "true lossless"). */
    val trueLossless: Boolean = false,
    /** Split: the grid ([SplitMode.Grid]) or Image Cutting, with its two pivot pairs (fractions 0..1; 0..1 is no cut). */
    val splitMode: Int = SplitMode.Grid.ordinal,
    val cutVerticalStart: Float = 0f,
    val cutVerticalEnd: Float = 1f,
    val cutHorizontalStart: Float = 0f,
    val cutHorizontalEnd: Float = 1f,
    /** The cut's format ([PhotoFormat.ordinal]), or -1 for the photo's own. */
    val cutFormat: Int = -1,
) {
    val split: SplitMode get() = SplitMode.entries.getOrElse(splitMode) { SplitMode.Grid }
    val unit: SizeUnit get() = if (percentUnit) SizeUnit.Percent else SizeUnit.Pixels
    val format: PhotoFormat get() = PhotoFormat.entries.getOrElse(convertFormat) { PhotoFormat.Jpeg }
    val type: ResizeType get() = if (telegram) ResizeType.Flexible else ResizeType.entries[resizeType]
    val anchor: ResizeAnchor get() = if (telegram) ResizeAnchor.Default else ResizeAnchor.entries[resizeAnchor]
    val scale: ScaleMode get() = ScaleMode.entries[scaleMode]
    val space: ScaleColorSpace get() = ScaleColorSpace.entries[colorSpace]
    val position: CanvasPosition get() = CanvasPosition.entries[canvasPosition]

    internal val resizeSpec: ResizeSpec
        get() = ResizeSpec(type, anchor, scale, space, if (canvasBlurred) null else canvasColor, blurRadius, position, upscaleToFit)

    /** The box "By size" resizes [source] into: a preset's, else the typed width and height. */
    fun bySizeTarget(source: PixelSize): PixelSize = when {
        telegram -> PixelSize(TelegramSide, TelegramSide)
        aspectRatio > 0f -> aspectPresetSize(source, aspectRatio, aspectFit).let { clampOutput(it.width.toDouble(), it.height.toDouble()) }
        else -> targetSizeBySize(source, unit, width, height, lockAspect)
    }

    /** What "By size" actually makes from [source] (Flexible, Crop and Fit may differ from [bySizeTarget]). */
    fun bySizeResult(source: PixelSize): PixelSize {
        val box = bySizeTarget(source)
        return when (type) {
            ResizeType.Flexible -> flexibleSize(source, box.width, box.height, anchor).let { clampOutput(it.width.toDouble(), it.height.toDouble()) }
            else -> box
        }
    }
}

/** The largest side and pixel count an output may have, so a typo like 90000 px can't run out of memory. */
const val MaxOutputSide = 12_000
const val MaxOutputPixels = 50_000_000L

/**
 * "By size": [width] (and [height] when the aspect isn't locked) as pixels or a percentage of the
 * source. Locked, the width drives and the height follows the photo's own aspect, so the same
 * settings suit every photo of a batch.
 */
fun targetSizeBySize(source: PixelSize, unit: SizeUnit, width: Int, height: Int, lockAspect: Boolean): PixelSize {
    val aspect = source.height.toDouble() / source.width
    val (w, h) = when (unit) {
        SizeUnit.Percent -> {
            val wp = width.coerceAtLeast(1) / 100.0
            val hp = if (lockAspect) wp else height.coerceAtLeast(1) / 100.0
            source.width * wp to source.height * hp
        }
        SizeUnit.Pixels -> {
            val w = width.coerceAtLeast(1).toDouble()
            w to if (lockAspect) w * aspect else height.coerceAtLeast(1).toDouble()
        }
    }
    return clampOutput(w, h)
}

/** Scales [w] × [h] down (keeping their ratio) until it fits [MaxOutputSide] and [MaxOutputPixels]. */
fun clampOutput(w: Double, h: Double): PixelSize {
    var f = 1.0
    val side = max(w, h)
    if (side > MaxOutputSide) f = MaxOutputSide / side
    val pixels = w * h * f * f
    if (pixels > MaxOutputPixels) f *= sqrt(MaxOutputPixels / pixels)
    if (f == 1.0) return PixelSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
    // Rounded down when clamped, so rounding can't carry it back over the cap.
    return PixelSize((w * f).toInt().coerceAtLeast(1), (h * f).toInt().coerceAtLeast(1))
}

/**
 * The width that puts [source]'s longer side at [longEdge] px, keeping its proportions — what a
 * quick size ("1920 px") sets. The width itself is what Resize stores, so a portrait photo gets the
 * narrower width that leaves its height at [longEdge].
 */
fun widthForLongEdge(source: PixelSize, longEdge: Int): Int {
    if (source.width >= source.height) return longEdge.coerceAtLeast(1)
    val w = longEdge * source.width.toDouble() / source.height
    return w.roundToInt().coerceAtLeast(1)
}

/**
 * Splits [total] pixels into [count] parts whose sizes differ by at most one, the bigger ones
 * first, so the pieces tile the photo exactly with no pixel lost or repeated.
 */
fun splitPartSizes(total: Int, count: Int): List<Int> {
    val n = count.coerceIn(1, max(1, total))
    val base = total / n
    val extra = total % n
    return List(n) { i -> base + if (i < extra) 1 else 0 }
}

/** The pixel rectangles of a [columns] × [rows] grid over [source], row by row, left to right. */
fun splitRects(source: PixelSize, columns: Int, rows: Int): List<Pair<PixelSize, PixelSize>> {
    val widths = splitPartSizes(source.width, columns)
    val heights = splitPartSizes(source.height, rows)
    val out = mutableListOf<Pair<PixelSize, PixelSize>>()
    var y = 0
    for (h in heights) {
        var x = 0
        for (w in widths) {
            out += PixelSize(x, y) to PixelSize(w, h)
            x += w
        }
        y += h
    }
    return out
}

/**
 * The format a tool writes for a photo that was [original]: its own format when this platform can
 * write it, else JPEG. [needsLossy] (a file-size target) also turns lossless PNG into JPEG, since
 * only a quality setting can trade bytes for detail.
 */
fun outputFormatFor(original: PhotoFormat?, writable: List<PhotoFormat>, needsLossy: Boolean): PhotoFormat {
    // An icon is several sizes in one file; a resized or split photo from one is saved as JPG.
    val keep = original?.takeIf { it in writable && it != PhotoFormat.Ico && (!needsLossy || it.lossy) }
    return keep ?: PhotoFormat.Jpeg
}

/** Lowest and highest quality the file-size search tries; below ~10 JPEG falls apart into blocks. */
const val MinSearchQuality = 10
const val MaxSearchQuality = 95

/** The quality a downscale step encodes at while it looks for a size that fits. */
const val DownscaleQuality = 60

/**
 * Binary search for the highest quality in [low]..[high] whose encoding is at most [maxBytes],
 * calling [encode] about log2(high - low) times. `null` when even [low] is too big.
 */
inline fun searchQuality(maxBytes: Long, low: Int, high: Int, encode: (quality: Int) -> ByteArray): Pair<Int, ByteArray>? {
    var lo = low
    var hi = high
    var best: Pair<Int, ByteArray>? = null
    while (lo <= hi) {
        val mid = (lo + hi) / 2
        val bytes = encode(mid)
        if (bytes.size <= maxBytes) {
            best = mid to bytes
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return best
}

/**
 * The next smaller size to try when a photo is still over [maxBytes] at [bytes]: bytes grow
 * roughly with the pixel count, so the side shrinks by the square root of the ratio, with a
 * little margin, and by at least 7 % so the search always moves (ImageToolbox steps by 0.93).
 */
fun nextDownscale(size: PixelSize, bytes: Long, maxBytes: Long): PixelSize {
    val f = (sqrt(maxBytes.toDouble() / bytes) * 0.95).coerceIn(0.3, 0.93)
    return PixelSize((size.width * f).roundToInt().coerceAtLeast(1), (size.height * f).roundToInt().coerceAtLeast(1))
}

/** "4.8 MB", "312 KB", "900 B" (binary units, as the file-size targets are). */
fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> {
        val tenths = (bytes * 10.0 / (1024 * 1024)).roundToLong()
        "${tenths / 10}.${tenths % 10} MB"
    }
    bytes >= 1024 -> "${(bytes / 1024.0).roundToLong()} KB"
    else -> "$bytes B"
}

/** The change from [original] to [new] as a signed percentage: "−94%", "+12%", "0%". */
fun formatSizeChange(original: Long, new: Long): String {
    if (original <= 0) return ""
    val pct = ((new - original) * 100.0 / original).roundToInt()
    return when {
        pct < 0 -> "−${abs(pct)}%"
        pct > 0 -> "+$pct%"
        else -> "0%"
    }
}
