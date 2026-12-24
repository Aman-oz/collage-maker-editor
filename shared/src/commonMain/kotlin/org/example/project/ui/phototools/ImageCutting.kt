/*
 * Image Cutting is ported from ImageToolbox's image-cutting feature (AndroidImageCutter and
 * CutPreview; https://github.com/T8RIN/ImageToolbox, Copyright 2026 T8RIN (Malik Mukhametzyanov),
 * Apache License 2.0: http://www.apache.org/licenses/LICENSE-2.0).
 */
package org.example.project.ui.phototools

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import org.example.project.i18n.tr

/** Split's two modes: the grid of pieces, or ImageToolbox's Image Cutting (one merged picture). */
enum class SplitMode(private val englishLabel: String) {
    Grid("Grid"),
    Cut("Image Cutting"),
    ;

    val label: String get() = tr(englishLabel)
}

/** A run of [length] pixels from [start] along one side of the photo. */
data class Span(val start: Int, val length: Int) {
    val end: Int get() = start + length
}

/**
 * What a cut keeps: the [columns] (x spans) and [rows] (y spans) of the photo. Every column ×
 * row cell is kept, and the cells are joined in order into one [width] × [height] picture.
 */
data class CutPlan(val columns: List<Span>, val rows: List<Span>) {
    val width: Int get() = columns.sumOf { it.length }
    val height: Int get() = rows.sumOf { it.length }
}

/**
 * ImageToolbox's toCutBounds: the pivot pair [start]..[end] (fractions of [size]) in pixels, or
 * `null` for no cut: the whole side, or a range that rounds to nothing.
 */
fun cutBounds(start: Float, end: Float, size: Int): Pair<Int, Int>? {
    if (start <= 0f && end >= 1f) return null
    val s = (start * size).roundToInt()
    val e = (end * size).roundToInt()
    // Rounded out to the whole side, it would keep nothing (ImageToolbox then falls back to the photo).
    if (s <= 0 && e >= size) return null
    return if (s in 0..size && e in 0..size && s < e) s to e else null
}

/**
 * The spans one side keeps: all of it with no cut, otherwise the parts before and after the lines,
 * which the cut then joins (cutVertically / cutHorizontally).
 */
fun keptSpans(bounds: Pair<Int, Int>?, size: Int): List<Span> {
    if (bounds == null) return listOf(Span(0, size))
    val (s, e) = bounds
    return buildList {
        if (s > 0) add(Span(0, s))
        if (e < size) add(Span(e, size - e))
    }
}

/** The cut [settings] make of a [source]-sized photo. */
fun cutPlan(source: PixelSize, settings: PhotoToolSettings): CutPlan {
    val x = cutBounds(settings.cutVerticalStart, settings.cutVerticalEnd, source.width)
    val y = cutBounds(settings.cutHorizontalStart, settings.cutHorizontalEnd, source.height)
    return CutPlan(columns = keptSpans(x, source.width), rows = keptSpans(y, source.height))
}

/**
 * The preview's kept areas as fractions of the photo (CutPreview.toPreviewRects), or `null` when
 * nothing is cut. Each is (left, top, right, bottom).
 */
fun cutPreviewRects(settings: PhotoToolSettings): List<FloatArray>? {
    fun range(start: Float, end: Float): Pair<Float, Float>? =
        if (start <= 0f && end >= 1f) null else start.coerceIn(0f, 1f) to end.coerceIn(0f, 1f)

    fun segments(r: Pair<Float, Float>?): List<Pair<Float, Float>> = when (r) {
        null -> listOf(0f to 1f)
        else -> buildList {
            if (r.first > 0f) add(0f to r.first)
            if (r.second < 1f) add(r.second to 1f)
        }
    }

    val v = range(settings.cutVerticalStart, settings.cutVerticalEnd)
    val h = range(settings.cutHorizontalStart, settings.cutHorizontalEnd)
    if (v == null && h == null) return null
    val xs = segments(v)
    val ys = segments(h)
    return buildList {
        for (x in xs) for (y in ys) {
            if (x.second > x.first && y.second > y.first) add(floatArrayOf(x.first, y.first, x.second, y.second))
        }
    }
}

/** Cuts [source] by [plan] and joins what is kept, pixel for pixel. */
internal fun cutAndMerge(source: ImageBitmap, plan: CutPlan): ImageBitmap {
    val whole = plan.columns.singleOrNull()?.let { it.start == 0 && it.length == source.width } == true &&
        plan.rows.singleOrNull()?.let { it.start == 0 && it.length == source.height } == true
    if (whole || plan.width <= 0 || plan.height <= 0) return source
    val out = ImageBitmap(plan.width, plan.height)
    val canvas = Canvas(out)
    val paint = Paint()
    var dy = 0
    for (row in plan.rows) {
        var dx = 0
        for (column in plan.columns) {
            canvas.drawImageRect(
                image = source,
                srcOffset = IntOffset(column.start, row.start),
                srcSize = IntSize(column.length, row.length),
                dstOffset = IntOffset(dx, dy),
                dstSize = IntSize(column.length, row.length),
                paint = paint,
            )
            dx += column.length
        }
        dy += row.length
    }
    return out
}

/** The format a cut is saved in: the one picked (when this device can write it), else the photo's own. */
internal fun cutOutputFormat(settings: PhotoToolSettings, original: PhotoFormat?, writable: List<PhotoFormat>): PhotoFormat =
    PhotoFormat.entries.getOrNull(settings.cutFormat)?.takeIf { it in writable }
        ?: outputFormatFor(original, writable, needsLossy = false)
