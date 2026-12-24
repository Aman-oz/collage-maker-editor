/*
 * The BMP, QOI, ICO, GIF and TIFF writers follow the encoders ImageToolbox uses
 * (https://github.com/T8RIN/ImageToolbox, Copyright 2023 T8RIN, Apache License 2.0): its ICO
 * backend's six icon sizes and 32-bit DIB entries, the QOI spec's encoder, and a static GIF as its
 * GifEncoder writes one. They are plain Kotlin, so both platforms write the same bytes.
 */
package org.example.project.ui.phototools

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint

/** Unpremultiplied `0xAARRGGBB` pixels of [image], row by row. */
internal fun argbPixels(image: ImageBitmap): IntArray {
    val pixels = IntArray(image.width * image.height)
    image.readPixels(pixels, 0, 0, image.width, image.height)
    return pixels
}

/** zlib-wrapped DEFLATE (RFC 1950) of [data] at [level] 0–9, as PNG's IDAT and TIFF's Adobe Deflate want. */
internal expect fun zlibDeflate(data: ByteArray, level: Int): ByteArray

/** A growable byte buffer with the little- and big-endian writes the file formats need. */
internal class ByteWriter(capacity: Int = 1024) {
    private var buf = ByteArray(capacity.coerceAtLeast(16))
    var size = 0
        private set

    private fun ensure(extra: Int) {
        if (size + extra <= buf.size) return
        var n = buf.size * 2
        while (n < size + extra) n *= 2
        buf = buf.copyOf(n)
    }

    fun u8(v: Int) { ensure(1); buf[size++] = v.toByte() }
    fun u16le(v: Int) { u8(v); u8(v shr 8) }
    fun u32le(v: Int) { u16le(v); u16le(v ushr 16) }
    fun u16be(v: Int) { u8(v shr 8); u8(v) }
    fun u32be(v: Int) { u16be(v ushr 16); u16be(v) }
    fun ascii(text: String) = text.forEach { u8(it.code) }
    fun bytes(b: ByteArray, from: Int = 0, to: Int = b.size) {
        ensure(to - from)
        b.copyInto(buf, size, from, to)
        size += to - from
    }
    fun setU32le(at: Int, v: Int) {
        buf[at] = v.toByte(); buf[at + 1] = (v shr 8).toByte(); buf[at + 2] = (v shr 16).toByte(); buf[at + 3] = (v ushr 24).toByte()
    }
    fun toByteArray(): ByteArray = buf.copyOf(size)
}

/** The formats written here rather than by the platform's encoder. */
internal fun encodeInKotlin(image: ImageBitmap, format: PhotoFormat, quality: Int): ByteArray? = when (format) {
    PhotoFormat.Bmp -> encodeBmp(image)
    PhotoFormat.Qoi -> encodeQoi(image)
    PhotoFormat.Ico -> encodeIco(image)
    PhotoFormat.Gif -> encodeGif(image, quality)
    PhotoFormat.Tiff -> encodeTiff(image)
    else -> null
}

// ---- BMP --------------------------------------------------------------------------------------

/** A 24-bit, bottom-up BMP (the image is already on white: BMP readers widely ignore alpha). */
internal fun encodeBmp(image: ImageBitmap): ByteArray {
    val w = image.width
    val h = image.height
    val rowBytes = (w * 3 + 3) and 3.inv()
    val dataSize = rowBytes * h
    val out = ByteWriter(54 + dataSize)
    out.ascii("BM"); out.u32le(54 + dataSize); out.u32le(0); out.u32le(54)
    out.u32le(40); out.u32le(w); out.u32le(h); out.u16le(1); out.u16le(24); out.u32le(0)
    out.u32le(dataSize); out.u32le(2835); out.u32le(2835); out.u32le(0); out.u32le(0)
    val row = IntArray(w)
    val line = ByteArray(rowBytes)
    for (y in h - 1 downTo 0) {
        image.readPixels(row, 0, y, w, 1)
        for (x in 0 until w) {
            val p = row[x]
            line[x * 3] = p.toByte(); line[x * 3 + 1] = (p shr 8).toByte(); line[x * 3 + 2] = (p shr 16).toByte()
        }
        out.bytes(line)
    }
    return out.toByteArray()
}

// ---- QOI (https://qoiformat.org/qoi-specification.pdf) ----------------------------------------

internal fun encodeQoi(image: ImageBitmap): ByteArray = encodeQoi(argbPixels(image), image.width, image.height)

internal fun encodeQoi(pixels: IntArray, w: Int, h: Int): ByteArray {
    val alpha = pixels.any { (it ushr 24) != 0xFF }
    val out = ByteWriter(14 + pixels.size * 2 + 8)
    out.ascii("qoif"); out.u32be(w); out.u32be(h); out.u8(if (alpha) 4 else 3); out.u8(0)
    val index = IntArray(64)
    var prev = 0xFF000000.toInt()
    var run = 0
    for (i in pixels.indices) {
        val px = pixels[i]
        if (px == prev) {
            run++
            if (run == 62 || i == pixels.lastIndex) { out.u8(0xC0 or (run - 1)); run = 0 }
            continue
        }
        if (run > 0) { out.u8(0xC0 or (run - 1)); run = 0 }
        val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val b = px and 0xFF; val a = px ushr 24
        val slot = (r * 3 + g * 5 + b * 7 + a * 11) % 64
        if (index[slot] == px) {
            out.u8(slot)
        } else {
            index[slot] = px
            if (a == prev ushr 24) {
                val vr = (r - ((prev shr 16) and 0xFF)).toByte().toInt()
                val vg = (g - ((prev shr 8) and 0xFF)).toByte().toInt()
                val vb = (b - (prev and 0xFF)).toByte().toInt()
                val vgr = vr - vg
                val vgb = vb - vg
                if (vr in -2..1 && vg in -2..1 && vb in -2..1) {
                    out.u8(0x40 or ((vr + 2) shl 4) or ((vg + 2) shl 2) or (vb + 2))
                } else if (vgr in -8..7 && vg in -32..31 && vgb in -8..7) {
                    out.u8(0x80 or (vg + 32)); out.u8(((vgr + 8) shl 4) or (vgb + 8))
                } else {
                    out.u8(0xFE); out.u8(r); out.u8(g); out.u8(b)
                }
            } else {
                out.u8(0xFF); out.u8(r); out.u8(g); out.u8(b); out.u8(a)
            }
        }
        prev = px
    }
    repeat(7) { out.u8(0) }
    out.u8(1)
    return out.toByteArray()
}

// ---- ICO --------------------------------------------------------------------------------------

/** ImageToolbox's icon sizes: each is the photo fitted, centred, on a transparent square. */
internal val IcoSizes = listOf(16, 32, 48, 64, 128, 256)

internal fun encodeIco(image: ImageBitmap): ByteArray {
    val entries = IcoSizes.map { side -> side to icoBitmap(iconSquare(image, side)) }
    val out = ByteWriter()
    out.u16le(0); out.u16le(1); out.u16le(entries.size)
    var offset = 6 + entries.size * 16
    for ((side, data) in entries) {
        val dim = if (side == 256) 0 else side
        out.u8(dim); out.u8(dim); out.u8(0); out.u8(0)
        out.u16le(1); out.u16le(32); out.u32le(data.size); out.u32le(offset)
        offset += data.size
    }
    entries.forEach { out.bytes(it.second) }
    return out.toByteArray()
}

private fun iconSquare(image: ImageBitmap, side: Int): ImageBitmap {
    val fit = fitInsideSize(PixelSize(image.width, image.height), PixelSize(side, side))
    val scaled = scaleImage(image, fit)
    val out = ImageBitmap(side, side)
    Canvas(out).drawImage(scaled, Offset(((side - fit.width) / 2).toFloat(), ((side - fit.height) / 2).toFloat()), Paint())
    return out
}

/** One icon's image: a 40-byte BITMAPINFOHEADER (height doubled for the mask), BGRA rows bottom-up, an empty AND mask. */
private fun icoBitmap(image: ImageBitmap): ByteArray {
    val w = image.width
    val h = image.height
    val andMask = ((w + 31) / 32) * 4 * h
    val xor = w * h * 4
    val out = ByteWriter(40 + xor + andMask)
    out.u32le(40); out.u32le(w); out.u32le(h * 2); out.u16le(1); out.u16le(32); out.u32le(0); out.u32le(xor + andMask)
    out.u32le(0); out.u32le(0); out.u32le(0); out.u32le(0)
    val pixels = argbPixels(image)
    for (y in h - 1 downTo 0) {
        for (x in 0 until w) {
            val p = pixels[y * w + x]
            out.u8(p); out.u8(p shr 8); out.u8(p shr 16); out.u8(p ushr 24)
        }
    }
    out.bytes(ByteArray(andMask))
    return out.toByteArray()
}

// ---- GIF --------------------------------------------------------------------------------------

/**
 * A single-frame GIF89a. GIF holds at most 256 colours, so the photo is quantised (Wu's method,
 * Floyd–Steinberg dithering); [quality] 1–100 sets the palette from 2 up to the full 256 colours.
 * Fully transparent pixels get a transparent palette entry.
 */
internal fun encodeGif(image: ImageBitmap, quality: Int): ByteArray = encodeGif(argbPixels(image), image.width, image.height, quality)

internal fun encodeGif(pixels: IntArray, w: Int, h: Int, quality: Int): ByteArray {
    // GIF transparency is on/off: anything under half opacity counts as transparent.
    for (i in pixels.indices) {
        val a = pixels[i] ushr 24
        pixels[i] = if (a < 128) 0 else pixels[i] or (0xFF shl 24)
    }
    val colors = 2 + (254 * (quality.coerceIn(1, 100) - 1) / 99)
    val q = quantize(pixels, w, h, colors, Dither.FloydSteinberg)
    val paletteBits = bitsFor(q.palette.size)
    val tableSize = 1 shl paletteBits
    val transparent = q.palette.indexOfFirst { (it ushr 24) == 0 }

    val out = ByteWriter(pixels.size / 2 + 1024)
    out.ascii("GIF89a")
    out.u16le(w); out.u16le(h)
    out.u8(0x80 or ((paletteBits - 1) shl 4) or (paletteBits - 1)); out.u8(0); out.u8(0)
    for (i in 0 until tableSize) {
        val c = q.palette.getOrElse(i) { 0 }
        out.u8(c shr 16); out.u8(c shr 8); out.u8(c)
    }
    if (transparent >= 0) {
        out.u8(0x21); out.u8(0xF9); out.u8(4); out.u8(0x01); out.u16le(0); out.u8(transparent); out.u8(0)
    }
    out.u8(0x2C); out.u16le(0); out.u16le(0); out.u16le(w); out.u16le(h); out.u8(0)
    val minCode = paletteBits.coerceAtLeast(2)
    out.u8(minCode)
    val lzw = lzwEncode(q.indices, minCode)
    var i = 0
    while (i < lzw.size) {
        val n = minOf(255, lzw.size - i)
        out.u8(n); out.bytes(lzw, i, i + n)
        i += n
    }
    out.u8(0)
    out.u8(0x3B)
    return out.toByteArray()
}

private fun bitsFor(colors: Int): Int {
    var bits = 1
    while ((1 shl bits) < colors) bits++
    return bits
}

/** GIF's variable-width LZW, codes packed LSB first. */
internal fun lzwEncode(indices: ByteArray, minCode: Int): ByteArray {
    val clear = 1 shl minCode
    val end = clear + 1
    val out = ByteWriter(indices.size / 2 + 16)
    var bitBuf = 0L
    var bitCount = 0
    var codeSize = minCode + 1
    fun emit(code: Int) {
        bitBuf = bitBuf or (code.toLong() shl bitCount)
        bitCount += codeSize
        while (bitCount >= 8) { out.u8((bitBuf and 0xFF).toInt()); bitBuf = bitBuf ushr 8; bitCount -= 8 }
    }
    val table = HashMap<Int, Int>(8192)
    var next = end + 1
    emit(clear)
    if (indices.isEmpty()) { emit(end); if (bitCount > 0) out.u8(bitBuf.toInt()); return out.toByteArray() }
    var prefix = indices[0].toInt() and 0xFF
    for (k in 1 until indices.size) {
        val c = indices[k].toInt() and 0xFF
        val key = (prefix shl 8) or c
        val found = table[key]
        if (found != null) { prefix = found; continue }
        emit(prefix)
        if (next < 4096) {
            table[key] = next++
            if (next > (1 shl codeSize) && codeSize < 12) codeSize++
        } else {
            emit(clear)
            table.clear()
            next = end + 1
            codeSize = minCode + 1
        }
        prefix = c
    }
    emit(prefix)
    // The decoder adds an entry for that last code too, and may widen before reading End.
    if (next == (1 shl codeSize) && codeSize < 12) codeSize++
    emit(end)
    if (bitCount > 0) out.u8((bitBuf and 0xFF).toInt())
    return out.toByteArray()
}

// ---- TIFF -------------------------------------------------------------------------------------

/**
 * A baseline RGBA TIFF in one strip, Adobe Deflate with the horizontal predictor (lossless; what
 * ImageToolbox's TIFF saver offers among its schemes), alpha as unassociated extra sample.
 */
internal fun encodeTiff(image: ImageBitmap): ByteArray {
    val w = image.width
    val h = image.height
    val pixels = argbPixels(image)
    val raw = ByteArray(w * h * 4)
    for (y in 0 until h) {
        var pr = 0; var pg = 0; var pb = 0; var pa = 0
        for (x in 0 until w) {
            val p = pixels[y * w + x]
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF; val a = p ushr 24
            val o = (y * w + x) * 4
            raw[o] = (r - pr).toByte(); raw[o + 1] = (g - pg).toByte(); raw[o + 2] = (b - pb).toByte(); raw[o + 3] = (a - pa).toByte()
            pr = r; pg = g; pb = b; pa = a
        }
    }
    val strip = zlibDeflate(raw, 6)

    val tags = 15
    val ifdOffset = 8
    val ifdSize = 2 + tags * 12 + 4
    val bitsOffset = ifdOffset + ifdSize
    val resOffset = bitsOffset + 8
    val stripOffset = resOffset + 16
    val out = ByteWriter(stripOffset + strip.size)
    out.ascii("II"); out.u16le(42); out.u32le(ifdOffset)
    out.u16le(tags)
    fun tag(id: Int, type: Int, count: Int, value: Int) { out.u16le(id); out.u16le(type); out.u32le(count); out.u32le(value) }
    fun short(id: Int, value: Int) { out.u16le(id); out.u16le(3); out.u32le(1); out.u16le(value); out.u16le(0) }
    tag(256, 4, 1, w)
    tag(257, 4, 1, h)
    tag(258, 3, 4, bitsOffset)
    short(259, 8) // Adobe Deflate
    short(262, 2) // RGB
    tag(273, 4, 1, stripOffset)
    short(277, 4)
    tag(278, 4, 1, h)
    tag(279, 4, 1, strip.size)
    tag(282, 5, 1, resOffset)
    tag(283, 5, 1, resOffset + 8)
    short(284, 1) // chunky
    short(296, 2) // inches
    short(317, 2) // horizontal differencing
    short(338, 2) // unassociated alpha
    out.u32le(0)
    repeat(4) { out.u16le(8) }
    out.u32le(72); out.u32le(1); out.u32le(72); out.u32le(1)
    out.bytes(strip)
    return out.toByteArray()
}
