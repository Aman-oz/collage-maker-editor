/*
 * ImageToolbox's PNG compression types (https://github.com/T8RIN/ImageToolbox, Copyright 2023
 * T8RIN, Apache License 2.0), with the same controls and defaults:
 *  - PNG Lossless: the platform's PNG encoder.
 *  - PNG Lossy (Aire's toPNG): Xiaolin Wu quantisation to "max colours", Jarvis–Judice–Ninke
 *    dithering, nearest-colour mapping, zlib at the "effort" level.
 *  - ImageQuant (libimagequant): the fewest colours that reach the quality target, refined by
 *    k-means for slower "speed" settings, Floyd–Steinberg dithering.
 *  - OxiPNG: lossless re-encoding that reduces the colour type and bit depth where nothing is lost
 *    and tries more row filters at higher "effort" levels, keeping the smallest file.
 * libimagequant and oxipng are native C/Rust libraries; these are Kotlin re-implementations of
 * their approach, so both platforms behave the same without a native dependency.
 */
package org.example.project.ui.phototools

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/** Compress's compression types: a file-size target (any format), or one of ImageToolbox's PNG types. */
enum class CompressionType(val label: String) {
    TargetSize("Target size"),
    PngLossless("PNG Lossless"),
    PngLossy("PNG Lossy"),
    OxiPng("OxiPNG"),
    ImageQuant("ImageQuant"),
}

/**
 * ImageToolbox's ranges and defaults for each PNG type's controls, except PNG Lossy's colours:
 * ImageToolbox allows up to 1024 (default 512), but more than 256 can't be a palette PNG, and a
 * dithered true-colour PNG is bigger than the lossless one (2.1 MB against 1.9 MB on a
 * 1668×1089 photo). So PNG Lossy stops at 256, like ImageQuant.
 */
val PngLossyColorsRange = 2..256
const val PngLossyDefaultColors = 256
val PngLossyEffortRange = 0..9
const val PngLossyDefaultEffort = 7
val OxiPngEffortRange = 0..6
const val OxiPngDefaultEffort = 2
val ImageQuantQualityRange = 0..100
const val ImageQuantDefaultQuality = 85
val ImageQuantSpeedRange = 1..10
const val ImageQuantDefaultSpeed = 3
/** libimagequant writes a palette, so at most 256 colours (ImageToolbox's 512 default is capped there). */
val ImageQuantColorsRange = 2..256
const val ImageQuantDefaultColors = 256

/** An encoded PNG and the pixels it holds (the quantised picture, for the preview). */
internal class PngResult(val bytes: ByteArray, val pixels: IntArray)

// ---- PNG writing ------------------------------------------------------------------------------

private val CrcTable = IntArray(256) { n ->
    var c = n
    repeat(8) { c = if (c and 1 != 0) (0xEDB88320.toInt() xor (c ushr 1)) else c ushr 1 }
    c
}

private fun crc(bytes: ByteArray, from: Int, to: Int): Int {
    var c = -1
    for (i in from until to) c = CrcTable[(c xor bytes[i].toInt()) and 0xFF] xor (c ushr 8)
    return c.inv()
}

private fun ByteWriter.chunk(type: String, data: ByteArray) {
    u32be(data.size)
    val body = ByteArray(4 + data.size)
    for (i in 0 until 4) body[i] = type[i].code.toByte()
    data.copyInto(body, 4)
    bytes(body)
    u32be(crc(body, 0, body.size))
}

/** PNG colour types. */
private const val Gray = 0
private const val Rgb = 2
private const val Indexed = 3
private const val GrayAlpha = 4
private const val Rgba = 6

/** Row filters: the five PNG filters, plus the per-row heuristics that pick one. */
private enum class RowFilter { None, Sub, Up, Average, Paeth, MinSum, Entropy }

/** Writes a PNG of [rows] (unfiltered scanlines, [bpp] bytes per pixel rounded up) with [filter] and zlib [level]. */
private fun writePng(
    width: Int,
    height: Int,
    colorType: Int,
    bitDepth: Int,
    rows: Array<ByteArray>,
    bpp: Int,
    filter: RowFilter,
    level: Int,
    palette: IntArray? = null,
): ByteArray {
    val stride = rows.firstOrNull()?.size ?: 0
    val filtered = ByteArray((stride + 1) * height)
    val candidate = ByteArray(stride)
    val best = ByteArray(stride)
    var prev = ByteArray(stride)
    for (y in 0 until height) {
        val row = rows[y]
        val o = y * (stride + 1)
        val chosen = when (filter) {
            RowFilter.MinSum, RowFilter.Entropy -> {
                var bestType = 0
                var bestScore = Long.MAX_VALUE
                for (type in 0..4) {
                    applyFilter(type, row, prev, bpp, candidate)
                    val score = if (filter == RowFilter.MinSum) sumAbs(candidate) else entropyScore(candidate)
                    if (score < bestScore) { bestScore = score; bestType = type; candidate.copyInto(best) }
                }
                best.copyInto(filtered, o + 1)
                bestType
            }
            else -> {
                val type = filter.ordinal
                applyFilter(type, row, prev, bpp, candidate)
                candidate.copyInto(filtered, o + 1)
                type
            }
        }
        filtered[o] = chosen.toByte()
        prev = row
    }
    val out = ByteWriter(filtered.size / 2 + 256)
    out.bytes(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10))
    val ihdr = ByteWriter(13).apply { u32be(width); u32be(height); u8(bitDepth); u8(colorType); u8(0); u8(0); u8(0) }
    out.chunk("IHDR", ihdr.toByteArray())
    if (palette != null) {
        val plte = ByteWriter(palette.size * 3)
        palette.forEach { plte.u8(it shr 16); plte.u8(it shr 8); plte.u8(it) }
        out.chunk("PLTE", plte.toByteArray())
        val lastAlpha = palette.indexOfLast { (it ushr 24) != 0xFF }
        if (lastAlpha >= 0) out.chunk("tRNS", ByteArray(lastAlpha + 1) { (palette[it] ushr 24).toByte() })
    }
    out.chunk("IDAT", zlibDeflate(filtered, level))
    out.chunk("IEND", ByteArray(0))
    return out.toByteArray()
}

private fun applyFilter(type: Int, row: ByteArray, prev: ByteArray, bpp: Int, out: ByteArray) {
    for (i in row.indices) {
        val x = row[i].toInt() and 0xFF
        val a = if (i >= bpp) row[i - bpp].toInt() and 0xFF else 0
        val b = prev[i].toInt() and 0xFF
        val c = if (i >= bpp) prev[i - bpp].toInt() and 0xFF else 0
        out[i] = when (type) {
            1 -> x - a
            2 -> x - b
            3 -> x - ((a + b) ushr 1)
            4 -> x - paeth(a, b, c)
            else -> x
        }.toByte()
    }
}

private fun paeth(a: Int, b: Int, c: Int): Int {
    val p = a + b - c
    val pa = abs(p - a); val pb = abs(p - b); val pc = abs(p - c)
    return if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c
}

private fun sumAbs(row: ByteArray): Long {
    var s = 0L
    for (v in row) s += abs(v.toInt())
    return s
}

private fun entropyScore(row: ByteArray): Long {
    val counts = IntArray(256)
    for (v in row) counts[v.toInt() and 0xFF]++
    var bits = 0.0
    for (n in counts) if (n > 0) bits -= n * ln(n.toDouble() / row.size)
    return (bits * 16).toLong()
}

/** Packs palette [indices] of one row at [bitDepth] bits per pixel, high bits first. */
private fun packRow(indices: ByteArray, from: Int, width: Int, bitDepth: Int): ByteArray {
    if (bitDepth == 8) return indices.copyOfRange(from, from + width)
    val perByte = 8 / bitDepth
    val out = ByteArray((width + perByte - 1) / perByte)
    for (x in 0 until width) {
        val v = indices[from + x].toInt() and 0xFF
        val shift = 8 - bitDepth * (x % perByte + 1)
        out[x / perByte] = (out[x / perByte].toInt() or (v shl shift)).toByte()
    }
    return out
}

private fun paletteBitDepth(colors: Int): Int = when {
    colors <= 2 -> 1
    colors <= 4 -> 2
    colors <= 16 -> 4
    else -> 8
}

private fun indexedPng(q: Quantized, w: Int, h: Int, filter: RowFilter, level: Int): ByteArray {
    val depth = paletteBitDepth(q.palette.size)
    val rows = Array(h) { y -> packRow(q.indices, y * w, w, depth) }
    return writePng(w, h, Indexed, depth, rows, 1, filter, level, q.palette)
}

private fun truecolorPng(pixels: IntArray, w: Int, h: Int, alpha: Boolean, gray: Boolean, filter: RowFilter, level: Int): ByteArray {
    val channels = (if (gray) 1 else 3) + (if (alpha) 1 else 0)
    val rows = Array(h) { y ->
        val row = ByteArray(w * channels)
        for (x in 0 until w) {
            val p = pixels[y * w + x]
            var o = x * channels
            if (gray) {
                row[o++] = (p shr 16).toByte()
            } else {
                row[o++] = (p shr 16).toByte(); row[o++] = (p shr 8).toByte(); row[o++] = p.toByte()
            }
            if (alpha) row[o] = (p ushr 24).toByte()
        }
        row
    }
    val type = when {
        gray && alpha -> GrayAlpha
        gray -> Gray
        alpha -> Rgba
        else -> Rgb
    }
    return writePng(w, h, type, 8, rows, channels, filter, level)
}

// ---- Quantisation (Xiaolin Wu, "Efficient Statistical Computations for Optimal Color Quantization", 1991)

internal enum class Dither { None, FloydSteinberg, JarvisJudiceNinke }

/** A palette ([palette] as ARGB) and one palette index per pixel. */
internal class Quantized(val palette: IntArray, val indices: ByteArray, val mapped: IntArray)

private const val Side = 33
private fun at(r: Int, g: Int, b: Int) = (r * Side + g) * Side + b

private class Box(var r0: Int = 0, var r1: Int = 0, var g0: Int = 0, var g1: Int = 0, var b0: Int = 0, var b1: Int = 0) {
    val volume get() = (r1 - r0) * (g1 - g0) * (b1 - b0)
}

/** Wu's cumulative colour moments over a 32×32×32 histogram of the (not fully transparent) pixels. */
private class WuHistogram(pixels: IntArray) {
    val wt = LongArray(Side * Side * Side)
    val mr = LongArray(wt.size)
    val mg = LongArray(wt.size)
    val mb = LongArray(wt.size)
    val ma = LongArray(wt.size)
    val m2 = DoubleArray(wt.size)

    init {
        for (p in pixels) {
            val a = p ushr 24
            if (a == 0) continue
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            val i = at((r shr 3) + 1, (g shr 3) + 1, (b shr 3) + 1)
            wt[i]++; mr[i] += r.toLong(); mg[i] += g.toLong(); mb[i] += b.toLong(); ma[i] += a.toLong()
            m2[i] += (r * r + g * g + b * b).toDouble()
        }
        val area = LongArray(Side); val areaR = LongArray(Side); val areaG = LongArray(Side); val areaB = LongArray(Side); val areaA = LongArray(Side)
        val area2 = DoubleArray(Side)
        for (r in 1 until Side) {
            area.fill(0); areaR.fill(0); areaG.fill(0); areaB.fill(0); areaA.fill(0); area2.fill(0.0)
            for (g in 1 until Side) {
                var line = 0L; var lineR = 0L; var lineG = 0L; var lineB = 0L; var lineA = 0L; var line2 = 0.0
                for (b in 1 until Side) {
                    val i = at(r, g, b)
                    line += wt[i]; lineR += mr[i]; lineG += mg[i]; lineB += mb[i]; lineA += ma[i]; line2 += m2[i]
                    area[b] += line; areaR[b] += lineR; areaG[b] += lineG; areaB[b] += lineB; areaA[b] += lineA; area2[b] += line2
                    val p = at(r - 1, g, b)
                    wt[i] = wt[p] + area[b]; mr[i] = mr[p] + areaR[b]; mg[i] = mg[p] + areaG[b]; mb[i] = mb[p] + areaB[b]
                    ma[i] = ma[p] + areaA[b]; m2[i] = m2[p] + area2[b]
                }
            }
        }
    }

    fun vol(c: Box, m: LongArray): Long =
        m[at(c.r1, c.g1, c.b1)] - m[at(c.r1, c.g1, c.b0)] - m[at(c.r1, c.g0, c.b1)] + m[at(c.r1, c.g0, c.b0)] -
            m[at(c.r0, c.g1, c.b1)] + m[at(c.r0, c.g1, c.b0)] + m[at(c.r0, c.g0, c.b1)] - m[at(c.r0, c.g0, c.b0)]

    fun vol2(c: Box): Double =
        m2[at(c.r1, c.g1, c.b1)] - m2[at(c.r1, c.g1, c.b0)] - m2[at(c.r1, c.g0, c.b1)] + m2[at(c.r1, c.g0, c.b0)] -
            m2[at(c.r0, c.g1, c.b1)] + m2[at(c.r0, c.g1, c.b0)] + m2[at(c.r0, c.g0, c.b1)] - m2[at(c.r0, c.g0, c.b0)]

    fun bottom(c: Box, dir: Int, m: LongArray): Long = when (dir) {
        0 -> -m[at(c.r0, c.g1, c.b1)] + m[at(c.r0, c.g1, c.b0)] + m[at(c.r0, c.g0, c.b1)] - m[at(c.r0, c.g0, c.b0)]
        1 -> -m[at(c.r1, c.g0, c.b1)] + m[at(c.r1, c.g0, c.b0)] + m[at(c.r0, c.g0, c.b1)] - m[at(c.r0, c.g0, c.b0)]
        else -> -m[at(c.r1, c.g1, c.b0)] + m[at(c.r1, c.g0, c.b0)] + m[at(c.r0, c.g1, c.b0)] - m[at(c.r0, c.g0, c.b0)]
    }

    fun top(c: Box, dir: Int, pos: Int, m: LongArray): Long = when (dir) {
        0 -> m[at(pos, c.g1, c.b1)] - m[at(pos, c.g1, c.b0)] - m[at(pos, c.g0, c.b1)] + m[at(pos, c.g0, c.b0)]
        1 -> m[at(c.r1, pos, c.b1)] - m[at(c.r1, pos, c.b0)] - m[at(c.r0, pos, c.b1)] + m[at(c.r0, pos, c.b0)]
        else -> m[at(c.r1, c.g1, pos)] - m[at(c.r1, c.g0, pos)] - m[at(c.r0, c.g1, pos)] + m[at(c.r0, c.g0, pos)]
    }

    fun variance(c: Box): Double {
        val r = vol(c, mr).toDouble(); val g = vol(c, mg).toDouble(); val b = vol(c, mb).toDouble()
        val w = vol(c, wt).toDouble()
        return if (w == 0.0) 0.0 else vol2(c) - (r * r + g * g + b * b) / w
    }

    private fun maximize(c: Box, dir: Int, first: Int, last: Int, whole: LongArray, cut: IntArray): Double {
        val baseR = bottom(c, dir, mr); val baseG = bottom(c, dir, mg); val baseB = bottom(c, dir, mb); val baseW = bottom(c, dir, wt)
        var max = 0.0
        cut[dir] = -1
        for (i in first until last) {
            var hr = (baseR + top(c, dir, i, mr)).toDouble(); var hg = (baseG + top(c, dir, i, mg)).toDouble()
            var hb = (baseB + top(c, dir, i, mb)).toDouble(); var hw = (baseW + top(c, dir, i, wt)).toDouble()
            if (hw == 0.0) continue
            var temp = (hr * hr + hg * hg + hb * hb) / hw
            hr = whole[0] - hr; hg = whole[1] - hg; hb = whole[2] - hb; hw = whole[3] - hw
            if (hw == 0.0) continue
            temp += (hr * hr + hg * hg + hb * hb) / hw
            if (temp > max) { max = temp; cut[dir] = i }
        }
        return max
    }

    fun cut(a: Box, b: Box): Boolean {
        val whole = longArrayOf(vol(a, mr), vol(a, mg), vol(a, mb), vol(a, wt))
        val cut = IntArray(3)
        val maxR = maximize(a, 0, a.r0 + 1, a.r1, whole, cut)
        val maxG = maximize(a, 1, a.g0 + 1, a.g1, whole, cut)
        val maxB = maximize(a, 2, a.b0 + 1, a.b1, whole, cut)
        val dir = if (maxR >= maxG && maxR >= maxB) { if (cut[0] < 0) return false; 0 } else if (maxG >= maxR && maxG >= maxB) 1 else 2
        b.r1 = a.r1; b.g1 = a.g1; b.b1 = a.b1
        when (dir) {
            0 -> { b.r0 = cut[0]; a.r1 = cut[0]; b.g0 = a.g0; b.b0 = a.b0 }
            1 -> { b.g0 = cut[1]; a.g1 = cut[1]; b.r0 = a.r0; b.b0 = a.b0 }
            else -> { b.b0 = cut[2]; a.b1 = cut[2]; b.r0 = a.r0; b.g0 = a.g0 }
        }
        return true
    }

    /** Up to [maxColors] palette colours (each box's mean, alpha included). */
    fun palette(maxColors: Int): IntArray {
        val boxes = Array(maxColors.coerceAtLeast(1)) { Box() }
        boxes[0].apply { r1 = Side - 1; g1 = Side - 1; b1 = Side - 1 }
        val vv = DoubleArray(boxes.size)
        var count = boxes.size
        var next = 0
        var i = 1
        while (i < count) {
            if (cut(boxes[next], boxes[i])) {
                vv[next] = if (boxes[next].volume > 1) variance(boxes[next]) else 0.0
                vv[i] = if (boxes[i].volume > 1) variance(boxes[i]) else 0.0
            } else {
                vv[next] = 0.0
                i--
            }
            next = 0
            var temp = vv[0]
            for (k in 1..i) if (vv[k] > temp) { temp = vv[k]; next = k }
            if (temp <= 0.0) { count = i + 1; break }
            i++
        }
        val out = ArrayList<Int>(count)
        for (k in 0 until count) {
            val w = vol(boxes[k], wt)
            if (w <= 0) continue
            val r = (vol(boxes[k], mr) / w).toInt(); val g = (vol(boxes[k], mg) / w).toInt(); val b = (vol(boxes[k], mb) / w).toInt()
            val a = (vol(boxes[k], ma) / w).toInt()
            out += (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return out.distinct().toIntArray()
    }
}

/** Nearest palette colour, cached per colour cell (6 bits a channel; 5 plus 3 alpha bits with transparency). */
private class PaletteMapper(val palette: IntArray, val alpha: Boolean) {
    private val cache = IntArray(1 shl 18) { -1 }
    private val transparent = palette.indexOfFirst { (it ushr 24) == 0 }

    fun nearest(r: Int, g: Int, b: Int, a: Int): Int {
        if (alpha && a == 0 && transparent >= 0) return transparent
        val key = if (alpha) ((r shr 3) shl 13) or ((g shr 3) shl 8) or ((b shr 3) shl 3) or (a shr 5)
        else ((r shr 2) shl 12) or ((g shr 2) shl 6) or (b shr 2)
        val hit = cache[key]
        if (hit >= 0) return hit
        var best = 0
        var bestD = Int.MAX_VALUE
        for (i in palette.indices) {
            val p = palette[i]
            val pa = p ushr 24
            if (alpha && pa == 0 && a != 0) continue
            val dr = ((p shr 16) and 0xFF) - r; val dg = ((p shr 8) and 0xFF) - g; val db = (p and 0xFF) - b
            val da = if (alpha) pa - a else 0
            val d = dr * dr + dg * dg + db * db + da * da
            if (d < bestD) { bestD = d; best = i }
        }
        cache[key] = best
        return best
    }
}

/** Error-diffusion kernels as (dx, dy, weight) with their divisor. */
private val FloydSteinberg = intArrayOf(1, 0, 7, -1, 1, 3, 0, 1, 5, 1, 1, 1) to 16
private val JarvisJudiceNinke = intArrayOf(
    1, 0, 7, 2, 0, 5,
    -2, 1, 3, -1, 1, 5, 0, 1, 7, 1, 1, 5, 2, 1, 3,
    -2, 2, 1, -1, 2, 3, 0, 2, 5, 1, 2, 3, 2, 2, 1,
) to 48

/** Maps [pixels] onto [palette], diffusing the error with [dither] (colour only; alpha is matched as is). */
internal fun mapToPalette(pixels: IntArray, w: Int, h: Int, palette: IntArray, dither: Dither): Quantized {
    val alpha = palette.any { (it ushr 24) != 0xFF }
    val mapper = PaletteMapper(palette, alpha)
    val indices = ByteArray(pixels.size)
    val mapped = IntArray(pixels.size)
    val kernel = when (dither) {
        Dither.None -> null
        Dither.FloydSteinberg -> FloydSteinberg
        Dither.JarvisJudiceNinke -> JarvisJudiceNinke
    }
    val rows = 3
    val err = Array(rows) { FloatArray(w * 3) }
    for (y in 0 until h) {
        val cur = err[y % rows]
        for (x in 0 until w) {
            val i = y * w + x
            val p = pixels[i]
            val a = p ushr 24
            var r = (p shr 16) and 0xFF; var g = (p shr 8) and 0xFF; var b = p and 0xFF
            if (kernel != null && a != 0) {
                r = (r + cur[x * 3]).toInt().coerceIn(0, 255)
                g = (g + cur[x * 3 + 1]).toInt().coerceIn(0, 255)
                b = (b + cur[x * 3 + 2]).toInt().coerceIn(0, 255)
            }
            val idx = mapper.nearest(r, g, b, a)
            indices[i] = idx.toByte()
            val c = palette[idx]
            mapped[i] = c
            if (kernel != null && a != 0) {
                val er = r - ((c shr 16) and 0xFF); val eg = g - ((c shr 8) and 0xFF); val eb = b - (c and 0xFF)
                val (taps, divisor) = kernel
                var t = 0
                while (t < taps.size) {
                    val nx = x + taps[t]; val ny = y + taps[t + 1]
                    if (nx in 0 until w && ny < h) {
                        val f = taps[t + 2].toFloat() / divisor
                        val row = err[ny % rows]
                        row[nx * 3] += er * f; row[nx * 3 + 1] += eg * f; row[nx * 3 + 2] += eb * f
                    }
                    t += 3
                }
            }
        }
        cur.fill(0f)
    }
    return Quantized(palette, indices, mapped)
}

/** Wu's palette of up to [maxColors] (one kept for full transparency when there is any), then mapped. */
internal fun quantize(pixels: IntArray, w: Int, h: Int, maxColors: Int, dither: Dither): Quantized {
    val palette = wuPalette(pixels, maxColors)
    return mapToPalette(pixels, w, h, palette, dither)
}

private fun wuPalette(pixels: IntArray, maxColors: Int, histogram: WuHistogram = WuHistogram(pixels)): IntArray {
    val hasTransparent = pixels.any { (it ushr 24) == 0 }
    val colors = (if (hasTransparent) maxColors - 1 else maxColors).coerceAtLeast(1)
    val palette = histogram.palette(colors)
    return if (hasTransparent) intArrayOf(0) + palette else palette
}

// ---- The three PNG types ----------------------------------------------------------------------

/**
 * PNG Lossy: [maxColors] 2–256 and [effort] 0–9 (the zlib level), as Aire's toPNG, always written
 * as a palette PNG (colour type 3). From effort 8 the filtered rows are tried too, keeping the
 * smaller file.
 */
internal fun pngLossy(pixels: IntArray, w: Int, h: Int, maxColors: Int, effort: Int): PngResult {
    val q = quantize(pixels, w, h, maxColors.coerceIn(PngLossyColorsRange), Dither.JarvisJudiceNinke)
    val level = effort.coerceIn(PngLossyEffortRange)
    val filters = if (level >= 8) listOf(RowFilter.None, RowFilter.MinSum) else listOf(RowFilter.None)
    val bytes = filters.map { indexedPng(q, w, h, it, level) }.minBy { it.size }
    return PngResult(bytes, q.mapped)
}

/** libimagequant's quality → mean squared error target (colours in 0–1, summed over channels). */
internal fun qualityToMse(quality: Int): Double {
    if (quality <= 0) return 1e20
    if (quality >= 100) return 0.0
    val fudge = maxOf(0.0, 0.016 / (0.001 + quality) - 0.001)
    return fudge + 2.5 / (210.0 + quality).pow(1.2) * (100.1 - quality) / 100.0
}

/**
 * ImageQuant: the fewest colours (up to [maxColors]) whose palette meets [quality]'s error target,
 * as libimagequant chooses them; slower [speed] settings refine the palette with more k-means
 * passes. Dithered with Floyd–Steinberg and written as a palette PNG.
 */
internal fun imageQuant(pixels: IntArray, w: Int, h: Int, quality: Int, speed: Int, maxColors: Int): PngResult {
    val histogram = WuHistogram(pixels)
    val sample = samplePixels(pixels, 60_000)
    val target = qualityToMse(quality.coerceIn(ImageQuantQualityRange))
    val cap = maxColors.coerceIn(ImageQuantColorsRange)
    val iterations = (11 - speed.coerceIn(ImageQuantSpeedRange)) / 2
    var palette = refine(wuPalette(pixels, cap, histogram), sample, iterations)
    if (target > 0.0 && mse(sample, palette) <= target) {
        var lo = 2
        var hi = cap
        while (lo < hi) {
            val mid = (lo + hi) / 2
            val candidate = refine(wuPalette(pixels, mid, histogram), sample, iterations)
            if (mse(sample, candidate) <= target) { hi = mid; palette = candidate } else lo = mid + 1
        }
    }
    val q = mapToPalette(pixels, w, h, palette, Dither.FloydSteinberg)
    return PngResult(indexedPng(q, w, h, RowFilter.None, 9), q.mapped)
}

private fun samplePixels(pixels: IntArray, max: Int): IntArray {
    if (pixels.size <= max) return pixels
    val step = pixels.size.toDouble() / max
    return IntArray(max) { pixels[(it * step).toInt()] }
}

private fun nearestIndex(palette: IntArray, p: Int): Int {
    val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF; val a = p ushr 24
    var best = 0
    var bestD = Int.MAX_VALUE
    for (i in palette.indices) {
        val c = palette[i]
        val dr = ((c shr 16) and 0xFF) - r; val dg = ((c shr 8) and 0xFF) - g; val db = (c and 0xFF) - b; val da = (c ushr 24) - a
        val d = dr * dr + dg * dg + db * db + da * da
        if (d < bestD) { bestD = d; best = i }
    }
    return best
}

/** Mean squared error of [sample] against [palette], channels scaled to 0–1 and premultiplied (as libimagequant measures). */
private fun mse(sample: IntArray, palette: IntArray): Double {
    var sum = 0.0
    for (p in sample) {
        val c = palette[nearestIndex(palette, p)]
        val a1 = (p ushr 24) / 255.0; val a2 = (c ushr 24) / 255.0
        fun ch(v: Int, s: Int) = ((v shr s) and 0xFF) / 255.0
        val dr = ch(p, 16) * a1 - ch(c, 16) * a2; val dg = ch(p, 8) * a1 - ch(c, 8) * a2; val db = ch(p, 0) * a1 - ch(c, 0) * a2
        val da = a1 - a2
        sum += dr * dr + dg * dg + db * db + da * da
    }
    return sum / sample.size
}

/** k-means passes over [sample]: every colour moves to the mean of the pixels nearest to it. */
private fun refine(palette: IntArray, sample: IntArray, iterations: Int): IntArray {
    var current = palette
    repeat(iterations) {
        val n = current.size
        val sr = LongArray(n); val sg = LongArray(n); val sb = LongArray(n); val sa = LongArray(n); val cnt = IntArray(n)
        for (p in sample) {
            val i = nearestIndex(current, p)
            sr[i] += ((p shr 16) and 0xFF).toLong(); sg[i] += ((p shr 8) and 0xFF).toLong(); sb[i] += (p and 0xFF).toLong()
            sa[i] += (p ushr 24).toLong(); cnt[i]++
        }
        current = IntArray(n) { i ->
            if (cnt[i] == 0 || (current[i] ushr 24) == 0) current[i]
            else ((sa[i] / cnt[i]).toInt() shl 24) or ((sr[i] / cnt[i]).toInt() shl 16) or ((sg[i] / cnt[i]).toInt() shl 8) or (sb[i] / cnt[i]).toInt()
        }
    }
    return current
}

/**
 * OxiPNG at [effort] 0–6: lossless. The colour type and bit depth are reduced where no pixel
 * changes (a palette for 256 colours or fewer, grey, no alpha channel when all is opaque), and the
 * row filters tried grow with the level; the smallest result wins.
 */
internal fun oxiPng(pixels: IntArray, w: Int, h: Int, effort: Int): PngResult {
    val level = effort.coerceIn(OxiPngEffortRange)
    val opaque = pixels.all { (it ushr 24) == 0xFF }
    val gray = pixels.all { val r = (it shr 16) and 0xFF; r == ((it shr 8) and 0xFF) && r == (it and 0xFF) }
    val unique = LinkedHashSet<Int>()
    for (p in pixels) { unique += p; if (unique.size > 256) break }
    val filters = when (level) {
        0 -> listOf(RowFilter.None)
        1 -> listOf(RowFilter.MinSum)
        2 -> listOf(RowFilter.None, RowFilter.MinSum)
        3 -> listOf(RowFilter.None, RowFilter.Sub, RowFilter.Up, RowFilter.MinSum)
        4 -> listOf(RowFilter.None, RowFilter.Sub, RowFilter.Up, RowFilter.Average, RowFilter.Paeth, RowFilter.MinSum)
        else -> RowFilter.entries.toList()
    }
    val zlib = if (level == 0) 6 else 9
    var best: ByteArray? = null
    fun consider(bytes: ByteArray) { if (best == null || bytes.size < best!!.size) best = bytes }
    if (unique.size <= 256) {
        // Translucent entries first, so tRNS stays as short as possible.
        val palette = unique.sortedBy { if ((it ushr 24) == 0xFF) 1 else 0 }.toIntArray()
        val lookup = HashMap<Int, Int>(palette.size * 2).apply { palette.forEachIndexed { i, c -> put(c, i) } }
        val indices = ByteArray(pixels.size) { lookup.getValue(pixels[it]).toByte() }
        val q = Quantized(palette, indices, pixels)
        // A palette compresses best unfiltered; the higher levels try the filters on it too.
        for (f in if (level >= 3) filters else listOf(RowFilter.None)) consider(indexedPng(q, w, h, f, zlib))
    }
    if (unique.size > 256 || level >= 5 || gray) {
        for (f in filters) consider(truecolorPng(pixels, w, h, alpha = !opaque, gray = gray, filter = f, level = zlib))
    }
    return PngResult(best!!, pixels)
}
