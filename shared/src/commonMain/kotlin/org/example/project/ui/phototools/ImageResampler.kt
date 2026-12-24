/*
 * A separable resampler for ImageToolbox's scale modes and colour spaces
 * (https://github.com/T8RIN/ImageToolbox, Copyright 2023 T8RIN, Apache License 2.0), written in
 * plain Kotlin so it runs the same on iOS and Android.
 */
package org.example.project.ui.phototools

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.cbrt
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Resizes [source] to [width] × [height] with [mode]'s kernel, blending in [space]. [ScaleMode.Base]
 * is the platform's scaling and [ScaleMode.Nearest] picks pixels; every other mode filters rows,
 * then columns, widening the kernel by the reduction when shrinking so no detail aliases.
 * Memory stays small: only as many filtered rows as the kernel spans are kept at once.
 */
internal suspend fun resample(source: ImageBitmap, width: Int, height: Int, mode: ScaleMode, space: ScaleColorSpace): ImageBitmap {
    if (width == source.width && height == source.height) return source
    val kernel = mode.kernel
    if (mode == ScaleMode.Base || (kernel == null && mode != ScaleMode.Nearest)) return scaleImage(source, PixelSize(width, height))
    if (kernel == null) return nearest(source, width, height)

    val sw = source.width
    val sh = source.height
    val horizontal = contributions(sw, width, kernel)
    val vertical = contributions(sh, height, kernel)
    val pipe = ColorPipeline.of(space)

    val rowIn = IntArray(sw)
    val decoded = FloatArray(sw * 4)
    val slots = vertical.maxTaps
    val cache = Array(slots) { FloatArray(width * 4) }
    val cachedRow = IntArray(slots) { -1 }

    fun filteredRow(y: Int): FloatArray {
        val slot = y % slots
        val out = cache[slot]
        if (cachedRow[slot] == y) return out
        source.readPixels(rowIn, 0, y, sw, 1)
        pipe.decodeRow(rowIn, decoded)
        for (x in 0 until width) {
            var r = 0f
            var g = 0f
            var b = 0f
            var a = 0f
            var si = horizontal.start[x] * 4
            var wi = horizontal.offset[x]
            repeat(horizontal.count[x]) {
                val w = horizontal.weights[wi++]
                r += decoded[si] * w
                g += decoded[si + 1] * w
                b += decoded[si + 2] * w
                a += decoded[si + 3] * w
                si += 4
            }
            val o = x * 4
            out[o] = r
            out[o + 1] = g
            out[o + 2] = b
            out[o + 3] = a
        }
        cachedRow[slot] = y
        return out
    }

    val pixels = IntArray(width * height)
    val acc = FloatArray(width * 4)
    for (y in 0 until height) {
        if (y % 16 == 0) currentCoroutineContext().ensureActive()
        acc.fill(0f)
        var wi = vertical.offset[y]
        for (k in 0 until vertical.count[y]) {
            val row = filteredRow(vertical.start[y] + k)
            val w = vertical.weights[wi++]
            for (i in acc.indices) acc[i] += row[i] * w
        }
        pipe.encodeRow(acc, pixels, y * width)
    }
    return argbToImageBitmap(pixels, width, height)
}

/** Each output pixel's run of source pixels and their normalised weights, along one axis. */
private class Contributions(val start: IntArray, val count: IntArray, val offset: IntArray, val weights: FloatArray, val maxTaps: Int)

private fun contributions(srcSize: Int, dstSize: Int, kernel: Kernel): Contributions {
    val scale = srcSize.toDouble() / dstSize
    val filterScale = max(1.0, scale) * kernel.blur
    val support = kernel.support * filterScale
    val start = IntArray(dstSize)
    val count = IntArray(dstSize)
    val offset = IntArray(dstSize)
    val weights = ArrayList<Float>(dstSize * (ceil(support * 2).toInt() + 2))
    var maxTaps = 1
    for (i in 0 until dstSize) {
        val center = (i + 0.5) * scale
        val left = max(0, floor(center - support).toInt())
        val right = min(srcSize - 1, ceil(center + support).toInt())
        val local = DoubleArray(right - left + 1)
        var sum = 0.0
        for (j in left..right) {
            val d = kotlin.math.abs(j + 0.5 - center) / filterScale
            val w = if (d > kernel.support) 0.0 else kernel.weight(d)
            local[j - left] = w
            sum += w
        }
        // Trim zero weights at both ends so the inner loops do no wasted work.
        var first = 0
        var last = local.size - 1
        while (first < last && local[first] == 0.0) first++
        while (last > first && local[last] == 0.0) last--
        offset[i] = weights.size
        if (sum == 0.0) {
            // A kernel too narrow to reach any pixel centre: take the nearest one.
            start[i] = center.toInt().coerceIn(0, srcSize - 1)
            count[i] = 1
            weights += 1f
        } else {
            start[i] = left + first
            count[i] = last - first + 1
            for (k in first..last) weights += (local[k] / sum).toFloat()
        }
        maxTaps = max(maxTaps, count[i])
    }
    return Contributions(start, count, offset, weights.toFloatArray(), maxTaps)
}

private suspend fun nearest(source: ImageBitmap, width: Int, height: Int): ImageBitmap {
    val sw = source.width
    val row = IntArray(sw)
    val xs = IntArray(width) { x -> ((x + 0.5) * sw / width).toInt().coerceIn(0, sw - 1) }
    val out = IntArray(width * height)
    var lastY = -1
    for (y in 0 until height) {
        if (y % 64 == 0) currentCoroutineContext().ensureActive()
        val sy = ((y + 0.5) * source.height / height).toInt().coerceIn(0, source.height - 1)
        if (sy != lastY) {
            source.readPixels(row, 0, sy, sw, 1)
            lastY = sy
        }
        val o = y * width
        for (x in 0 until width) out[o + x] = row[xs[x]]
    }
    return argbToImageBitmap(out, width, height)
}

// --- Colour spaces ------------------------------------------------------------------------------

/** Turns 8-bit sRGB pixels into premultiplied working values and back. */
private abstract class ColorPipeline {
    /** [r], [g], [b] are 0..1 sRGB-encoded; writes three working values at [o]. */
    abstract fun toWork(r: Float, g: Float, b: Float, out: FloatArray, o: Int)

    /** Reads three working values at [o]; returns 0..1 sRGB-encoded values into [rgb]. */
    abstract fun fromWork(src: FloatArray, o: Int, rgb: FloatArray)

    private val rgbTmp = FloatArray(3)

    fun decodeRow(row: IntArray, out: FloatArray) {
        for (i in row.indices) {
            val p = row[i]
            val a = (p ushr 24) / 255f
            val o = i * 4
            toWork(((p shr 16) and 0xFF) * Inv255, ((p shr 8) and 0xFF) * Inv255, (p and 0xFF) * Inv255, out, o)
            out[o] *= a
            out[o + 1] *= a
            out[o + 2] *= a
            out[o + 3] = a
        }
    }

    fun encodeRow(src: FloatArray, out: IntArray, at: Int) {
        val n = src.size / 4
        for (i in 0 until n) {
            val o = i * 4
            val a = src[o + 3].coerceIn(0f, 1f)
            if (a <= 0f) {
                out[at + i] = 0
                continue
            }
            src[o] /= a
            src[o + 1] /= a
            src[o + 2] /= a
            fromWork(src, o, rgbTmp)
            val r = (rgbTmp[0].coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            val g = (rgbTmp[1].coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            val b = (rgbTmp[2].coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            val ai = (a * 255f + 0.5f).toInt()
            out[at + i] = (ai shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    companion object {
        fun of(space: ScaleColorSpace): ColorPipeline = when (space) {
            ScaleColorSpace.SRGB, ScaleColorSpace.F32sRGB -> Identity()
            ScaleColorSpace.Linear -> TransferOnly(Transfer.Srgb)
            ScaleColorSpace.F32Rec709 -> TransferOnly(Transfer.Rec709)
            ScaleColorSpace.F32Gamma22 -> TransferOnly(Transfer.Gamma22)
            ScaleColorSpace.F32Gamma28 -> TransferOnly(Transfer.Gamma28)
            ScaleColorSpace.XYZ -> XyzPipeline()
            ScaleColorSpace.LAB -> LabPipeline()
            ScaleColorSpace.LUV -> LuvPipeline()
            ScaleColorSpace.Sigmoidal -> SigmoidalPipeline()
            ScaleColorSpace.OklabSRGB -> OklabPipeline(Transfer.Srgb)
            ScaleColorSpace.OklabRec709 -> OklabPipeline(Transfer.Rec709)
            ScaleColorSpace.OklabGamma22 -> OklabPipeline(Transfer.Gamma22)
            ScaleColorSpace.OklabGamma28 -> OklabPipeline(Transfer.Gamma28)
        }
    }
}

private const val Inv255 = 1f / 255f

/** An encoding curve with a fast table each way: 256 entries in, 16 384 entries out. */
private class Transfer(decode: (Double) -> Double, encode: (Double) -> Double) {
    private val toLinear = FloatArray(256) { decode(it / 255.0).toFloat() }
    private val fromLinear = FloatArray(EncodeSteps + 1) { encode(it.toDouble() / EncodeSteps).toFloat() }

    fun decode(v: Float): Float = toLinear[(v * 255f + 0.5f).toInt().coerceIn(0, 255)]
    fun encode(l: Float): Float = fromLinear[(l * EncodeSteps + 0.5f).toInt().coerceIn(0, EncodeSteps)]

    companion object {
        private const val EncodeSteps = 16384
        val Srgb = Transfer(
            decode = { c -> if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) },
            encode = { l -> if (l <= 0.0031308) l * 12.92 else 1.055 * l.pow(1 / 2.4) - 0.055 },
        )
        val Rec709 = Transfer(
            decode = { v -> if (v < 0.081) v / 4.5 else ((v + 0.099) / 1.099).pow(1 / 0.45) },
            encode = { l -> if (l < 0.018) 4.5 * l else 1.099 * l.pow(0.45) - 0.099 },
        )
        val Gamma22 = Transfer(decode = { it.pow(2.2) }, encode = { it.pow(1 / 2.2) })
        val Gamma28 = Transfer(decode = { it.pow(2.8) }, encode = { it.pow(1 / 2.8) })
    }
}

private class Identity : ColorPipeline() {
    override fun toWork(r: Float, g: Float, b: Float, out: FloatArray, o: Int) {
        out[o] = r; out[o + 1] = g; out[o + 2] = b
    }

    override fun fromWork(src: FloatArray, o: Int, rgb: FloatArray) {
        rgb[0] = src[o]; rgb[1] = src[o + 1]; rgb[2] = src[o + 2]
    }
}

private class TransferOnly(private val t: Transfer) : ColorPipeline() {
    override fun toWork(r: Float, g: Float, b: Float, out: FloatArray, o: Int) {
        out[o] = t.decode(r); out[o + 1] = t.decode(g); out[o + 2] = t.decode(b)
    }

    override fun fromWork(src: FloatArray, o: Int, rgb: FloatArray) {
        rgb[0] = t.encode(src[o]); rgb[1] = t.encode(src[o + 1]); rgb[2] = t.encode(src[o + 2])
    }
}

// Linear sRGB ↔ CIE XYZ (D65).
private fun linearToXyz(r: Float, g: Float, b: Float, out: FloatArray, o: Int) {
    out[o] = 0.4124564f * r + 0.3575761f * g + 0.1804375f * b
    out[o + 1] = 0.2126729f * r + 0.7151522f * g + 0.0721750f * b
    out[o + 2] = 0.0193339f * r + 0.1191920f * g + 0.9503041f * b
}

private fun xyzToLinear(x: Float, y: Float, z: Float, rgb: FloatArray) {
    rgb[0] = 3.2404542f * x - 1.5371385f * y - 0.4985314f * z
    rgb[1] = -0.9692660f * x + 1.8760108f * y + 0.0415560f * z
    rgb[2] = 0.0556434f * x - 0.2040259f * y + 1.0572252f * z
}

private fun encodeSrgb(rgb: FloatArray) {
    rgb[0] = Transfer.Srgb.encode(rgb[0]); rgb[1] = Transfer.Srgb.encode(rgb[1]); rgb[2] = Transfer.Srgb.encode(rgb[2])
}

private class XyzPipeline : ColorPipeline() {
    override fun toWork(r: Float, g: Float, b: Float, out: FloatArray, o: Int) =
        linearToXyz(Transfer.Srgb.decode(r), Transfer.Srgb.decode(g), Transfer.Srgb.decode(b), out, o)

    override fun fromWork(src: FloatArray, o: Int, rgb: FloatArray) {
        xyzToLinear(src[o], src[o + 1], src[o + 2], rgb)
        encodeSrgb(rgb)
    }
}

private const val WhiteX = 0.95047f
private const val WhiteZ = 1.08883f
private const val LabEpsilon = 216f / 24389f
private const val LabKappa = 24389f / 27f

private fun labF(t: Float): Float = if (t > LabEpsilon) cbrt(t.toDouble()).toFloat() else (LabKappa * t + 16f) / 116f
private fun labFInv(f: Float): Float = (f * f * f).let { if (it > LabEpsilon) it else (116f * f - 16f) / LabKappa }

private class LabPipeline : ColorPipeline() {
    private val xyz = FloatArray(3)

    override fun toWork(r: Float, g: Float, b: Float, out: FloatArray, o: Int) {
        linearToXyz(Transfer.Srgb.decode(r), Transfer.Srgb.decode(g), Transfer.Srgb.decode(b), xyz, 0)
        val fx = labF(xyz[0] / WhiteX)
        val fy = labF(xyz[1])
        val fz = labF(xyz[2] / WhiteZ)
        out[o] = 116f * fy - 16f
        out[o + 1] = 500f * (fx - fy)
        out[o + 2] = 200f * (fy - fz)
    }

    override fun fromWork(src: FloatArray, o: Int, rgb: FloatArray) {
        val fy = (src[o] + 16f) / 116f
        val fx = fy + src[o + 1] / 500f
        val fz = fy - src[o + 2] / 200f
        xyzToLinear(labFInv(fx) * WhiteX, labFInv(fy), labFInv(fz) * WhiteZ, rgb)
        encodeSrgb(rgb)
    }
}

private const val LuvUn = 0.19783000664283f
private const val LuvVn = 0.46831999493879f

private class LuvPipeline : ColorPipeline() {
    private val xyz = FloatArray(3)

    override fun toWork(r: Float, g: Float, b: Float, out: FloatArray, o: Int) {
        linearToXyz(Transfer.Srgb.decode(r), Transfer.Srgb.decode(g), Transfer.Srgb.decode(b), xyz, 0)
        val (x, y, z) = Triple(xyz[0], xyz[1], xyz[2])
        val l = if (y > LabEpsilon) 116f * cbrt(y.toDouble()).toFloat() - 16f else LabKappa * y
        val d = x + 15f * y + 3f * z
        if (d <= 0f || l <= 0f) {
            out[o] = l.coerceAtLeast(0f); out[o + 1] = 0f; out[o + 2] = 0f
            return
        }
        out[o] = l
        out[o + 1] = 13f * l * (4f * x / d - LuvUn)
        out[o + 2] = 13f * l * (9f * y / d - LuvVn)
    }

    override fun fromWork(src: FloatArray, o: Int, rgb: FloatArray) {
        val l = src[o]
        if (l <= 0f) {
            rgb[0] = 0f; rgb[1] = 0f; rgb[2] = 0f
            return
        }
        val u = src[o + 1] / (13f * l) + LuvUn
        val v = src[o + 2] / (13f * l) + LuvVn
        val y = if (l > 8f) ((l + 16f) / 116f).let { it * it * it } else l / LabKappa
        if (v <= 0f) {
            rgb[0] = 0f; rgb[1] = 0f; rgb[2] = 0f
            return
        }
        val x = y * 9f * u / (4f * v)
        val z = y * (12f - 3f * u - 20f * v) / (4f * v)
        xyzToLinear(x, y, z, rgb)
        encodeSrgb(rgb)
    }
}

/** ImageMagick's sigmoidal-contrast resize (contrast 6.5, midpoint 50 %), over linear light. */
private const val SigmoidBeta = 6.5

private class SigmoidalPipeline : ColorPipeline() {
    private fun sig(x: Double) = 1 / (1 + exp(SigmoidBeta * (0.5 - x)))
    private val sig0 = sig(0.0)
    private val sig1 = sig(1.0)

    private fun forward(l: Float): Float = ((sig(l.toDouble()) - sig0) / (sig1 - sig0)).toFloat()
    private fun backward(v: Float): Float {
        val y = (v.toDouble() * (sig1 - sig0) + sig0).coerceIn(1e-9, 1 - 1e-9)
        return (0.5 - ln(1 / y - 1) / SigmoidBeta).toFloat()
    }

    override fun toWork(r: Float, g: Float, b: Float, out: FloatArray, o: Int) {
        out[o] = forward(Transfer.Srgb.decode(r))
        out[o + 1] = forward(Transfer.Srgb.decode(g))
        out[o + 2] = forward(Transfer.Srgb.decode(b))
    }

    override fun fromWork(src: FloatArray, o: Int, rgb: FloatArray) {
        rgb[0] = Transfer.Srgb.encode(backward(src[o]))
        rgb[1] = Transfer.Srgb.encode(backward(src[o + 1]))
        rgb[2] = Transfer.Srgb.encode(backward(src[o + 2]))
    }
}

/** Björn Ottosson's Oklab, over the linear light of [t]'s curve. */
private class OklabPipeline(private val t: Transfer) : ColorPipeline() {
    override fun toWork(r: Float, g: Float, b: Float, out: FloatArray, o: Int) {
        val lr = t.decode(r)
        val lg = t.decode(g)
        val lb = t.decode(b)
        val l = cbrt((0.4122214708f * lr + 0.5363325363f * lg + 0.0514459929f * lb).toDouble()).toFloat()
        val m = cbrt((0.2119034982f * lr + 0.6806995451f * lg + 0.1073969566f * lb).toDouble()).toFloat()
        val s = cbrt((0.0883024619f * lr + 0.2817188376f * lg + 0.6299787005f * lb).toDouble()).toFloat()
        out[o] = 0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s
        out[o + 1] = 1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s
        out[o + 2] = 0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s
    }

    override fun fromWork(src: FloatArray, o: Int, rgb: FloatArray) {
        val lab0 = src[o]
        val lab1 = src[o + 1]
        val lab2 = src[o + 2]
        val l = (lab0 + 0.3963377774f * lab1 + 0.2158037573f * lab2).let { it * it * it }
        val m = (lab0 - 0.1055613458f * lab1 - 0.0638541728f * lab2).let { it * it * it }
        val s = (lab0 - 0.0894841775f * lab1 - 1.2914855480f * lab2).let { it * it * it }
        rgb[0] = t.encode(4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s)
        rgb[1] = t.encode(-1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s)
        rgb[2] = t.encode(-0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s)
    }
}

/** Rounds to the nearest whole pixel, never below 1. */
internal fun Double.toPixels(): Int = roundToInt().coerceAtLeast(1)
