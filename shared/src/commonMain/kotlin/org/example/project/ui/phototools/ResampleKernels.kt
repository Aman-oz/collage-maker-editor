/*
 * The scale modes and colour spaces are the ones ImageToolbox offers
 * (https://github.com/T8RIN/ImageToolbox, Copyright 2023 T8RIN, Apache License 2.0), which runs them
 * through native libraries (aire, trickle). Here every kernel is written out in Kotlin from its
 * published formula, so the same choices work on iOS and Android.
 */
package org.example.project.ui.phototools

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** A resampling kernel: its weight at a distance of [x] source pixels (x ≥ 0), zero past [support]. */
internal class Kernel(val support: Double, val blur: Double = 1.0, val weight: (Double) -> Double)

/**
 * How pixels are resampled when a photo changes size. [Base] is the platform's own scaling (the
 * fastest); the rest go through the app's resampler with their kernel. EWA kernels are radial in
 * ImageToolbox; here they are applied separably (rows, then columns) with the same profile.
 */
enum class ScaleMode(val label: String, internal val kernel: Kernel?) {
    Base("Basic", null),
    Bilinear("Bilinear", Kernel(1.0) { x -> 1 - x }),
    Nearest("Nearest", null),
    Box("Box", Kernel(0.5) { 1.0 }),
    Area("Area", Kernel(0.5) { 1.0 }),
    Hermite("Hermite", bcSpline(0.0, 0.0)),
    BSpline("B-Spline", bcSpline(1.0, 0.0)),
    Mitchell("Mitchell", bcSpline(1.0 / 3, 1.0 / 3)),
    Catmull("Catmull-Rom", bcSpline(0.0, 0.5)),
    Cubic("Cubic", bcSpline(0.0, 1.0)),
    Bicubic("Bicubic", keysCubic(-0.75)),
    Robidoux("Robidoux", bcSpline(0.37821575509399867, 0.31089212245300067)),
    RobidouxSharp("Robidoux Sharp", bcSpline(0.2620145123990142, 0.3689927438004929)),
    Quadric("Quadric", Kernel(1.5, weight = ::quadratic)),
    Gaussian("Gaussian", Kernel(2.0) { x -> exp(-2.0 * x * x) }),
    Lagrange2("Lagrange 2", Kernel(1.5) { x -> lagrange(x, 1.5) }),
    Lagrange3("Lagrange 3", Kernel(2.0) { x -> lagrange(x, 2.0) }),
    Lanczos2("Lanczos 2", lanczos(2.0)),
    Lanczos3("Lanczos 3", lanczos(3.0)),
    Lanczos4("Lanczos 4", lanczos(4.0)),
    Lanczos6("Lanczos 6", lanczos(6.0)),
    Lanczos2Jinc("Lanczos 2 Jinc", jincLanczos(1)),
    Lanczos3Jinc("Lanczos 3 Jinc", jincLanczos(2)),
    Lanczos4Jinc("Lanczos 4 Jinc", jincLanczos(3)),
    Lanczos6Jinc("Lanczos 6 Jinc", jincLanczos(5)),
    Hann("Hann", windowedSinc(3.0, ::hann)),
    Hanning("Hanning", windowedSinc(2.0, ::hann)),
    Hamming("Hamming", windowedSinc(3.0) { t -> 0.54 + 0.46 * cos(PI * t) }),
    Blackman("Blackman", windowedSinc(3.0, ::blackman)),
    Welch("Welch", windowedSinc(3.0) { t -> 1 - t * t }),
    Bartlett("Bartlett", windowedSinc(3.0) { t -> 1 - abs(t) }),
    BartlettHann("Bartlett-Hann", windowedSinc(3.0) { t -> 0.62 - 0.24 * abs(t) + 0.38 * cos(PI * t) }),
    Bohman("Bohman", windowedSinc(3.0) { t -> val a = abs(t); (1 - a) * cos(PI * a) + sin(PI * a) / PI }),
    Kaiser("Kaiser", windowedSinc(3.0) { t -> besselI0(6.5 * sqrt((1 - t * t).coerceAtLeast(0.0))) / besselI0(6.5) }),
    Sphinx("Sphinx", Kernel(2.0) { x -> sphinx(x) }),
    Ginseng("Ginseng", Kernel(3.0) { x -> sinc(x) * jinc(x * JincZeros[0] / 3.0) }),
    Spline16("Spline 16", Kernel(2.0, weight = ::spline16)),
    Spline36("Spline 36", Kernel(3.0, weight = ::spline36)),
    Spline64("Spline 64", Kernel(4.0, weight = ::spline64)),
    MagicKernel("Magic Kernel", Kernel(1.5, weight = ::quadratic)),
    MagicKernelSharp2013("Magic Kernel Sharp 2013", Kernel(2.5, weight = ::magicSharp2013)),
    MagicKernelSharp2021("Magic Kernel Sharp 2021", Kernel(4.5, weight = ::magicSharp2021)),
    EwaQuadric("EWA Quadric", Kernel(1.5, weight = ::quadratic)),
    EwaRobidoux("EWA Robidoux", bcSpline(0.37821575509399867, 0.31089212245300067)),
    EwaRobidouxSharp("EWA Robidoux Sharp", bcSpline(0.2620145123990142, 0.3689927438004929)),
    EwaHanning("EWA Hanning", windowedJinc(2, window = ::hann)),
    EwaBlackman("EWA Blackman", windowedJinc(2, window = ::blackman)),
    EwaGinseng("EWA Ginseng", windowedJinc(2) { t -> sinc(t) }),
    EwaLanczos3Jinc("EWA Lanczos 3 Jinc", jincLanczos(2)),
    EwaLanczosSharp("EWA Lanczos Sharp", jincLanczos(2, blur = 0.9812505644269356)),
    EwaLanczos4Sharpest("EWA Lanczos 4 Sharpest", jincLanczos(3, blur = 0.8845120932605005)),
    EwaLanczosSoft("EWA Lanczos Soft", jincLanczos(2, blur = 1.0164667662867047)),
    HaasnSoft("Haasn Soft", windowedJinc(2, blur = 1.11, window = ::hann)),
    ;

    companion object {
        /** ImageToolbox's default (ImageScaleMode.Default). */
        val Default = Bilinear
    }
}

/**
 * The colour space the resampler blends pixels in. Blending in linear light keeps fine bright
 * detail from darkening; the perceptual spaces (LAB, LUV, Oklab) keep hues from muddying. All
 * work in 32-bit floats. ImageToolbox's LCH and Jzazbz spaces are left out (see [ResizeSupport]).
 */
enum class ScaleColorSpace(val label: String) {
    Linear("Linear"),
    SRGB("sRGB"),
    F32sRGB("F32 sRGB"),
    XYZ("XYZ"),
    LAB("LAB"),
    LUV("LUV"),
    Sigmoidal("Sigmoidal"),
    F32Rec709("F32 Rec.709"),
    F32Gamma22("F32 Gamma 2.2"),
    F32Gamma28("F32 Gamma 2.8"),
    OklabSRGB("Oklab sRGB"),
    OklabRec709("Oklab Rec.709"),
    OklabGamma22("Oklab Gamma 2.2"),
    OklabGamma28("Oklab Gamma 2.8"),
    ;

    companion object {
        /** ImageToolbox's default (ScaleColorSpace.Default). */
        val Default = Linear
    }
}

// --- Kernel building blocks -------------------------------------------------------------------

private fun sinc(x: Double): Double = if (x < 1e-8) 1.0 else sin(PI * x) / (PI * x)

/** Jinc normalised to 1 at 0: 2·J1(πx)/(πx). */
private fun jinc(x: Double): Double {
    if (x < 1e-8) return 1.0
    val px = PI * x
    return 2 * besselJ1(px) / px
}

/** The first zeros of [jinc], the support radii of the jinc-based (EWA) kernels. */
private val JincZeros = doubleArrayOf(
    1.2196698912665045, 2.2331305943815286, 3.2383154841662362, 4.2410628637960699,
    5.2427643768701817, 6.2439216898644877,
)

private fun bcSpline(b: Double, c: Double) = Kernel(2.0) { x ->
    when {
        x < 1 -> ((12 - 9 * b - 6 * c) * x * x * x + (-18 + 12 * b + 6 * c) * x * x + (6 - 2 * b)) / 6
        x < 2 -> ((-b - 6 * c) * x * x * x + (6 * b + 30 * c) * x * x + (-12 * b - 48 * c) * x + (8 * b + 24 * c)) / 6
        else -> 0.0
    }
}

private fun keysCubic(a: Double) = Kernel(2.0) { x ->
    when {
        x < 1 -> ((a + 2) * x - (a + 3)) * x * x + 1
        x < 2 -> ((a * x - 5 * a) * x + 8 * a) * x - 4 * a
        else -> 0.0
    }
}

private fun lanczos(n: Double) = Kernel(n) { x -> sinc(x) * sinc(x / n) }

/** A jinc windowed by a wider jinc, out to the jinc's [zeroIndex]-th zero (Lanczos 2/3/4/6 Jinc). */
private fun jincLanczos(zeroIndex: Int, blur: Double = 1.0): Kernel {
    val support = JincZeros[zeroIndex]
    return Kernel(support, blur) { x -> jinc(x) * jinc(x * JincZeros[0] / support) }
}

private fun windowedSinc(support: Double, window: (Double) -> Double) = Kernel(support) { x -> sinc(x) * window(x / support) }

private fun windowedJinc(zeroIndex: Int, blur: Double = 1.0, window: (Double) -> Double): Kernel {
    val support = JincZeros[zeroIndex]
    return Kernel(support, blur) { x -> jinc(x) * window(x / support) }
}

private fun hann(t: Double): Double = 0.5 + 0.5 * cos(PI * t)
private fun blackman(t: Double): Double = 0.42 + 0.5 * cos(PI * t) + 0.08 * cos(2 * PI * t)

private fun quadratic(x: Double): Double = when {
    x <= 0.5 -> 0.75 - x * x
    x <= 1.5 -> 0.5 * (x - 1.5) * (x - 1.5)
    else -> 0.0
}

private fun sphinx(x: Double): Double {
    if (x < 1e-8) return 1.0
    val px = PI * x
    return 3 * (sin(px) - px * cos(px)) / (px * px * px)
}

/** ImageMagick's Lagrange kernel for a given [support] (order = 2·support − 1). */
private fun lagrange(x: Double, support: Double): Double {
    if (x > support) return 0.0
    val order = (2 * support).toInt() - 1
    val n = (support + x).toInt()
    var value = 1.0
    for (i in 0..order) {
        if (i != n) value *= (n - i - x) / (n - i)
    }
    return value
}

private fun spline16(x: Double): Double = when {
    x < 1 -> ((x - 9.0 / 5) * x - 1.0 / 5) * x + 1
    x < 2 -> { val t = x - 1; ((-1.0 / 3 * t + 4.0 / 5) * t - 7.0 / 15) * t }
    else -> 0.0
}

private fun spline36(x: Double): Double = when {
    x < 1 -> ((13.0 / 11 * x - 453.0 / 209) * x - 3.0 / 209) * x + 1
    x < 2 -> { val t = x - 1; ((-6.0 / 11 * t + 270.0 / 209) * t - 156.0 / 209) * t }
    x < 3 -> { val t = x - 2; ((1.0 / 11 * t - 45.0 / 209) * t + 26.0 / 209) * t }
    else -> 0.0
}

private fun spline64(x: Double): Double = when {
    x < 1 -> ((49.0 / 41 * x - 6387.0 / 2911) * x - 3.0 / 2911) * x + 1
    x < 2 -> { val t = x - 1; ((-24.0 / 41 * t + 4032.0 / 2911) * t - 2328.0 / 2911) * t }
    x < 3 -> { val t = x - 2; ((6.0 / 41 * t - 1008.0 / 2911) * t + 582.0 / 2911) * t }
    x < 4 -> { val t = x - 3; ((-1.0 / 41 * t + 168.0 / 2911) * t - 97.0 / 2911) * t }
    else -> 0.0
}

/** John Costella's Magic Kernel Sharp (2013). */
private fun magicSharp2013(x: Double): Double = when {
    x <= 0.5 -> 17.0 / 16 - 7.0 / 4 * x * x
    x <= 1.5 -> (1 - x) * (7.0 / 4 - x)
    x <= 2.5 -> -1.0 / 8 * (x - 2.5) * (x - 2.5)
    else -> 0.0
}

/** John Costella's Magic Kernel Sharp (2021). */
private fun magicSharp2021(x: Double): Double = when {
    x <= 0.5 -> 577.0 / 576 - 239.0 / 144 * x * x
    x <= 1.5 -> (140 * x * x - 379 * x + 239) / 144
    x <= 2.5 -> -(24 * x * x - 113 * x + 130) / 144
    x <= 3.5 -> (4 * x * x - 27 * x + 45) / 144
    x <= 4.5 -> -(2 * x - 9) * (2 * x - 9) / 1152
    else -> 0.0
}

/** Modified Bessel function of the first kind, order 0 (series; enough terms for β ≤ 10). */
private fun besselI0(x: Double): Double {
    var sum = 1.0
    var term = 1.0
    val q = x * x / 4
    for (k in 1..30) {
        term *= q / (k.toDouble() * k)
        sum += term
        if (term < sum * 1e-12) break
    }
    return sum
}

/** Bessel function of the first kind, order 1 (Numerical Recipes' rational approximation). */
private fun besselJ1(x: Double): Double {
    val ax = abs(x)
    if (ax < 8.0) {
        val y = x * x
        val a = x * (72362614232.0 + y * (-7895059235.0 + y * (242396853.1 + y * (-2972611.439 + y * (15704.48260 + y * (-30.16036606))))))
        val b = 144725228442.0 + y * (2300535178.0 + y * (18583304.74 + y * (99447.43394 + y * (376.9991397 + y))))
        return a / b
    }
    val z = 8.0 / ax
    val y = z * z
    val xx = ax - 2.356194491
    val p = 1.0 + y * (0.183105e-2 + y * (-0.3516396496e-4 + y * (0.2457520174e-5 + y * (-0.240337019e-6))))
    val q = 0.04687499995 + y * (-0.2002690873e-3 + y * (0.8449199096e-5 + y * (-0.88228987e-6 + y * 0.105787412e-6)))
    val r = sqrt(0.636619772 / ax) * (cos(xx) * p - z * sin(xx) * q)
    return if (x < 0) -r else r
}
