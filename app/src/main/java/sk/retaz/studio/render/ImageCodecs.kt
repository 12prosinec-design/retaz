package sk.retaz.studio.render

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater

/** Minimal PNG writer: 8-bit RGB, no alpha (the panel firmware expects RGB). */
object PngEncoder {
    fun encode(f: Frame): ByteArray {
        val raw = ByteArray((f.w * 3 + 1) * f.h)
        var p = 0
        for (y in 0 until f.h) {
            raw[p++] = 0 // filter: none
            for (x in 0 until f.w) {
                val c = f.px[y * f.w + x]
                raw[p++] = (c shr 16).toByte(); raw[p++] = (c shr 8).toByte(); raw[p++] = c.toByte()
            }
        }
        val deflater = Deflater(9)
        deflater.setInput(raw); deflater.finish()
        val z = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!deflater.finished()) z.write(buf, 0, deflater.deflate(buf))
        deflater.end()

        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10))
        val ihdr = ByteArray(13)
        be32(ihdr, 0, f.w); be32(ihdr, 4, f.h)
        ihdr[8] = 8; ihdr[9] = 2; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0
        chunk(out, "IHDR", ihdr)
        chunk(out, "IDAT", z.toByteArray())
        chunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun chunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val len = ByteArray(4); be32(len, 0, data.size); out.write(len)
        val t = type.toByteArray(Charsets.US_ASCII)
        out.write(t); out.write(data)
        val crc = CRC32(); crc.update(t); crc.update(data)
        val c = ByteArray(4); be32(c, 0, crc.value.toInt()); out.write(c)
    }

    private fun be32(b: ByteArray, o: Int, v: Int) {
        b[o] = (v ushr 24).toByte(); b[o + 1] = (v ushr 16).toByte(); b[o + 2] = (v ushr 8).toByte(); b[o + 3] = v.toByte()
    }
}

/** Animated GIF89a writer with one global palette (most compatible with small decoders). */
object GifEncoder {

    /**
     * [diff] = later frames store only the rectangle that changed (like Pillow does) – tiny files for clocks.
     * [loop] = false plays the animation once and stays on the last frame.
     */
    fun encode(frames: List<AnimFrame>, diff: Boolean = false, loop: Boolean = true): ByteArray {
        require(frames.isNotEmpty())
        val w = frames[0].frame.w
        val h = frames[0].frame.h
        val (palette, mapper) = buildPalette(frames.map { it.frame })
        var bits = 1
        while ((1 shl bits) < palette.size) bits++
        val tableSize = 1 shl bits

        val out = ByteArrayOutputStream()
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        le16(out, w); le16(out, h)
        out.write(0x80 or 0x70 or (bits - 1)) // global table, 8-bit colour resolution
        out.write(0); out.write(0)
        for (i in 0 until tableSize) {
            val c = if (i < palette.size) palette[i] else 0
            out.write((c shr 16) and 0xFF); out.write((c shr 8) and 0xFF); out.write(c and 0xFF)
        }
        if (frames.size > 1 && loop) {
            // NETSCAPE2.0 infinite loop
            out.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
            out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            out.write(byteArrayOf(3, 1, 0, 0, 0))
        }
        val minCode = maxOf(2, bits)
        var prev: IntArray? = null
        for (af in frames) {
            // Graphic control extension: disposal = 1 (do not dispose), no transparency
            out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0x04))
            le16(out, (af.delayMs / 10).coerceIn(2, 65535))
            out.write(0); out.write(0)
            // Changed rectangle (whole frame unless diff mode)
            var x0 = 0; var y0 = 0; var x1 = w - 1; var y1 = h - 1
            val pv = prev
            if (diff && pv != null) {
                x0 = w; y0 = h; x1 = -1; y1 = -1
                for (y in 0 until h) for (x in 0 until w) {
                    if (pv[y * w + x] != af.frame.px[y * w + x]) {
                        if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
                    }
                }
                if (x1 < 0) { x0 = 0; y0 = 0; x1 = 0; y1 = 0 } // nothing changed: 1×1 frame
            }
            val rw = x1 - x0 + 1; val rh = y1 - y0 + 1
            out.write(0x2C); le16(out, x0); le16(out, y0); le16(out, rw); le16(out, rh); out.write(0)
            val idx = ByteArray(rw * rh) { i -> mapper(af.frame.px[(y0 + i / rw) * w + x0 + i % rw]).toByte() }
            prev = af.frame.px
            out.write(minCode)
            val data = lzw(idx, minCode)
            var p = 0
            while (p < data.size) {
                val n = minOf(255, data.size - p)
                out.write(n); out.write(data, p, n); p += n
            }
            out.write(0)
        }
        out.write(0x3B)
        return out.toByteArray()
    }

    /** Exact palette if ≤256 colours, otherwise progressively coarser quantization. */
    private fun buildPalette(frames: List<Frame>): Pair<IntArray, (Int) -> Int> {
        for (shift in 0..5) {
            val mask = (0xFF shl shift) and 0xFF
            val full = (mask shl 16) or (mask shl 8) or mask
            val set = LinkedHashSet<Int>()
            var ok = true
            loop@ for (f in frames) for (c in f.px) {
                set.add(c and full)
                if (set.size > 256) { ok = false; break@loop }
            }
            if (ok) {
                val pal = set.toIntArray()
                val map = HashMap<Int, Int>(pal.size * 2)
                pal.forEachIndexed { i, c -> map[c] = i }
                // round reduced colours up a little so they are not darker
                val half = if (shift == 0) 0 else (1 shl (shift - 1))
                val display = IntArray(pal.size) {
                    val c = pal[it]
                    if (half == 0) c else Colors.rgb(
                        Colors.red(c) + half, Colors.green(c) + half, Colors.blue(c) + half,
                    )
                }
                return display to { c: Int -> map[c and full] ?: 0 }
            }
        }
        // fallback 3-3-2
        val pal = IntArray(256) { i ->
            Colors.rgb(((i shr 5) and 7) * 255 / 7, ((i shr 2) and 7) * 255 / 7, (i and 3) * 255 / 3)
        }
        return pal to { c: Int ->
            ((Colors.red(c) * 7 / 255) shl 5) or ((Colors.green(c) * 7 / 255) shl 2) or (Colors.blue(c) * 3 / 255)
        }
    }

    /** GIF variable-length LZW (same timing as omggif). */
    fun lzw(indices: ByteArray, minCodeSize: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val clear = 1 shl minCodeSize
        val eoi = clear + 1
        var nextCode = eoi + 1
        var codeSize = minCodeSize + 1
        var cur = 0L
        var curShift = 0
        val table = HashMap<Int, Int>()

        fun emit(code: Int) {
            cur = cur or (code.toLong() shl curShift)
            curShift += codeSize
            while (curShift >= 8) {
                out.write((cur and 0xFF).toInt()); cur = cur ushr 8; curShift -= 8
            }
        }

        emit(clear)
        if (indices.isEmpty()) { emit(eoi); if (curShift > 0) out.write((cur and 0xFF).toInt()); return out.toByteArray() }
        var prefix = indices[0].toInt() and 0xFF
        for (i in 1 until indices.size) {
            val k = indices[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            val found = table[key]
            if (found != null) {
                prefix = found
            } else {
                emit(prefix)
                if (nextCode == 4096) {
                    emit(clear)
                    nextCode = eoi + 1
                    codeSize = minCodeSize + 1
                    table.clear()
                } else {
                    if (nextCode >= (1 shl codeSize)) codeSize++
                    table[key] = nextCode++
                }
                prefix = k
            }
        }
        emit(prefix)
        emit(eoi)
        if (curShift > 0) out.write((cur and 0xFF).toInt())
        return out.toByteArray()
    }

    private fun le16(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
    }
}

/** Minimal GIF decoder used by unit tests to verify the encoder round-trip. */
object GifDecoder {
    data class Decoded(val w: Int, val h: Int, val frames: List<IntArray>, val delays: List<Int>)

    fun decode(b: ByteArray): Decoded {
        var p = 6
        fun u8() = b[p++].toInt() and 0xFF
        fun u16() = u8() or (u8() shl 8)
        val w = u16(); val h = u16(); val packed = u8(); p += 2
        var global = IntArray(0)
        if (packed and 0x80 != 0) {
            val n = 1 shl ((packed and 7) + 1)
            global = IntArray(n) { (u8() shl 16) or (u8() shl 8) or u8() }
        }
        val frames = ArrayList<IntArray>(); val delays = ArrayList<Int>()
        var delay = 0
        while (p < b.size) {
            when (u8()) {
                0x21 -> {
                    val label = u8()
                    if (label == 0xF9) { u8(); u8(); delay = u16() * 10; u8(); u8() } else {
                        while (true) { val n = u8(); if (n == 0) break; p += n }
                    }
                }
                0x2C -> {
                    val fx = u16(); val fy = u16(); val fw = u16(); val fh = u16(); val pk = u8()
                    var pal = global
                    if (pk and 0x80 != 0) { val n = 1 shl ((pk and 7) + 1); pal = IntArray(n) { (u8() shl 16) or (u8() shl 8) or u8() } }
                    val minCode = u8()
                    val data = ByteArrayOutputStream()
                    while (true) { val n = u8(); if (n == 0) break; data.write(b, p, n); p += n }
                    val idx = unlzw(data.toByteArray(), minCode, fw * fh)
                    val canvas = frames.lastOrNull()?.copyOf() ?: IntArray(w * h)
                    for (i in 0 until fw * fh) {
                        val x = fx + i % fw; val y = fy + i / fw
                        if (x < w && y < h) canvas[y * w + x] = pal[idx[i].toInt() and 0xFF]
                    }
                    frames += canvas
                    delays += delay
                }
                0x3B -> break
                else -> break
            }
        }
        return Decoded(w, h, frames, delays)
    }

    private fun unlzw(data: ByteArray, minCode: Int, count: Int): ByteArray {
        val out = ByteArray(count)
        var op = 0
        val clear = 1 shl minCode; val eoi = clear + 1
        var codeSize = minCode + 1
        val prefix = IntArray(4096); val suffix = IntArray(4096); val len = IntArray(4096)
        fun reset(): Int { for (i in 0 until clear) { prefix[i] = -1; suffix[i] = i; len[i] = 1 }; return eoi + 1 }
        var next = reset()
        var old = -1
        var bitPos = 0
        val tmp = IntArray(4096)
        fun read(): Int {
            var v = 0
            for (i in 0 until codeSize) {
                val byte = bitPos ushr 3
                if (byte >= data.size) return eoi
                if ((data[byte].toInt() shr (bitPos and 7)) and 1 == 1) v = v or (1 shl i)
                bitPos++
            }
            return v
        }
        fun firstOf(c: Int): Int { var x = c; while (prefix[x] != -1) x = prefix[x]; return suffix[x] }
        fun write(c: Int) {
            var x = c; var n = 0
            while (x != -1) { tmp[n++] = suffix[x]; x = prefix[x] }
            for (i in n - 1 downTo 0) if (op < count) out[op++] = tmp[i].toByte()
        }
        while (op < count) {
            val code = read()
            if (code == clear) { codeSize = minCode + 1; next = reset(); old = -1; continue }
            if (code == eoi) break
            if (old == -1) { write(code); old = code; continue }
            if (code < next) {
                write(code)
                if (next < 4096) { prefix[next] = old; suffix[next] = firstOf(code); len[next] = len[old] + 1; next++ }
            } else {
                val f = firstOf(old)
                if (next < 4096) { prefix[next] = old; suffix[next] = f; len[next] = len[old] + 1; next++ }
                write(next - 1)
            }
            old = code
            if (next >= (1 shl codeSize) && codeSize < 12) codeSize++
        }
        return out
    }
}
