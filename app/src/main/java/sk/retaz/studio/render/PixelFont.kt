package sk.retaz.studio.render

import java.text.Normalizer

/** Bitmap font with glyphs for ASCII 32..126 (diacritics are stripped, ° is synthesized). */
class PixelFont(
    val name: String,
    val height: Int,
    /** Rows of empty space above digits inside the glyph cell. */
    val digitTop: Int,
    val digitHeight: Int,
    data: IntArray,
    val spacing: Int = 1,
) {
    private val widths = IntArray(96)
    private val rows = Array(96) { IntArray(height) }

    init {
        var p = 0
        for (i in 0 until 95) {
            widths[i] = data[p++]
            for (r in 0 until height) rows[i][r] = data[p++]
        }
        // index 95 = degree sign
        if (height <= 5) {
            widths[95] = 2; rows[95][0] = 0b11; rows[95][1] = 0b11
        } else {
            widths[95] = 3; rows[95][0] = 0b010; rows[95][1] = 0b101; rows[95][2] = 0b010
        }
    }

    val digitWidth: Int = (0..9).maxOf { widths['0'.code - 32 + it] }

    private fun index(ch: Char): Int = when {
        ch == '°' -> 95
        ch.code in 32..126 -> ch.code - 32
        else -> '?'.code - 32
    }

    fun glyphWidth(ch: Char, mono: Boolean = false): Int =
        if (mono && ch.isDigit()) digitWidth else widths[index(ch)]

    fun isOn(ch: Char, x: Int, y: Int): Boolean {
        val i = index(ch)
        val w = widths[i]
        if (x !in 0 until w || y !in 0 until height) return false
        return (rows[i][y] shr (w - 1 - x)) and 1 == 1
    }

    /** Width in pixels of [text] at [scale]. */
    fun measure(text: String, scale: Int = 1, mono: Boolean = false): Int {
        val t = normalize(text)
        if (t.isEmpty()) return 0
        var w = 0
        for (c in t) w += glyphWidth(c, mono) * scale
        return w + spacing * scale * (t.length - 1)
    }

    /** First row with a lit pixel (top of the letter shape). */
    fun glyphTop(ch: Char): Int {
        val i = index(ch)
        for (r in 0 until height) if (rows[i][r] != 0) return r
        return 0
    }

    /** Fonts tall enough to carry accents above letters. */
    val supportsAccents: Boolean get() = height >= 6

    companion object {
        private val marks = Regex("\\p{M}+")
        fun normalize(s: String): String =
            Normalizer.normalize(s.replace('°', '\u0001'), Normalizer.Form.NFD).replace(marks, "").replace('\u0001', '°')

        /** Base letter + combining marks for every visible character (same count as [normalize]). */
        fun decompose(s: String): List<Pair<Char, String>> {
            val out = ArrayList<Pair<Char, String>>()
            for (ch in Normalizer.normalize(s, Normalizer.Form.NFC)) {
                if (ch == '°') { out += ch to ""; continue }
                val d = Normalizer.normalize(ch.toString(), Normalizer.Form.NFD)
                if (d.isEmpty()) continue
                if (Character.getType(d[0]) == Character.NON_SPACING_MARK.toInt()) {
                    // stray combining mark: attach to previous letter
                    if (out.isNotEmpty()) out[out.size - 1] = out.last().first to (out.last().second + d)
                    continue
                }
                out += d[0] to d.substring(1)
            }
            return out
        }
    }
}

object Fonts {
    val TINY = PixelFont("Mini 3×5", TINY_HEIGHT, TINY_DIGIT_TOP, TINY_DIGIT_HEIGHT, TINY_DATA)
    val LCD = PixelFont("LCD 5×7", LCD_HEIGHT, LCD_DIGIT_TOP, LCD_DIGIT_HEIGHT, LCD_DATA)
    val ATARI = PixelFont("Retro 4×6", ATARI_HEIGHT, ATARI_DIGIT_TOP, ATARI_DIGIT_HEIGHT, ATARI_DATA)
    val SINCLAIR = PixelFont("Klasik 5×6", SINCLAIR_HEIGHT, SINCLAIR_DIGIT_TOP, SINCLAIR_DIGIT_HEIGHT, SINCLAIR_DATA)
    val BOLD = PixelFont("Tučné 6×7", BOLD_HEIGHT, BOLD_DIGIT_TOP, BOLD_DIGIT_HEIGHT, BOLD_DATA)
    val ALL = listOf(TINY, ATARI, SINCLAIR, LCD, BOLD)
}

/** A font + integer scale that fits a box. */
data class FontFit(val font: PixelFont, val scale: Int) {
    val glyphHeight get() = font.digitHeight * scale
}

object TextFit {
    /**
     * Largest font/scale combination whose digit height fits [maxH] and text width fits [maxW].
     * [preferred] fonts win ties.
     */
    fun best(
        text: String,
        maxW: Int,
        maxH: Int,
        fonts: List<PixelFont> = Fonts.ALL,
        mono: Boolean = true,
        maxScale: Int = 8,
    ): FontFit {
        var best: FontFit? = null
        for (f in fonts) for (s in 1..maxScale) {
            if (f.digitHeight * s > maxH) break
            if (f.measure(text, s, mono) > maxW) break
            val cand = FontFit(f, s)
            if (best == null || cand.glyphHeight > best.glyphHeight ||
                (cand.glyphHeight == best.glyphHeight && fonts.indexOf(f) < fonts.indexOf(best.font))
            ) best = cand
        }
        return best ?: FontFit(Fonts.TINY, 1)
    }
}

/**
 * Draws [text] with its digit-box top at y (glyph padding above digits is skipped).
 * [colorAt] can supply per-pixel colours (gradients). Returns drawn width.
 */
fun Frame.text(
    text: String,
    x: Int,
    y: Int,
    font: PixelFont,
    color: Int,
    scale: Int = 1,
    mono: Boolean = true,
    shadow: Int? = null,
    colorAt: ((Int, Int) -> Int)? = null,
    hideIndex: Int = -1,
): Int {
    var cx = x
    val top = y - font.digitTop * scale
    for ((ci, pair) in PixelFont.decompose(text).withIndex()) {
        val (ch, marks) = pair
        val gw = font.glyphWidth(ch, mono)
        if (ci == hideIndex) { cx += gw * scale + font.spacing * scale; continue }
        val realW = font.glyphWidth(ch, false)
        val off = (gw - realW) / 2 * scale
        fun plot(gx: Int, gy: Int) {
            for (sy in 0 until scale) for (sx in 0 until scale) {
                val px = cx + off + gx * scale + sx
                val py = top + gy * scale + sy
                if (shadow != null) set(px + 1, py + 1, shadow)
                set(px, py, colorAt?.invoke(px, py) ?: color)
            }
        }
        for (gy in 0 until font.height) for (gx in 0 until realW) if (font.isOn(ch, gx, gy)) plot(gx, gy)
        if (marks.isNotEmpty() && font.supportsAccents) drawMarks(ch, marks, realW, font.glyphTop(ch), ::plot)
        cx += gw * scale + font.spacing * scale
    }
    return (cx - x - font.spacing * scale).coerceAtLeast(0)
}

/** Text horizontally centred inside [x, x+w). */
fun Frame.textCentered(
    text: String, x: Int, y: Int, w: Int, font: PixelFont, color: Int, scale: Int = 1,
    mono: Boolean = true, shadow: Int? = null, colorAt: ((Int, Int) -> Int)? = null, hideIndex: Int = -1,
): Int {
    val tw = font.measure(text, scale, mono)
    return text(text, x + (w - tw) / 2, y, font, color, scale, mono, shadow, colorAt, hideIndex)
}

/** Fit and centre [text] into the box, returns the fit used. */
fun Frame.textFit(
    text: String, x: Int, y: Int, w: Int, h: Int, color: Int,
    fonts: List<PixelFont> = Fonts.ALL, mono: Boolean = true, maxScale: Int = 8,
    shadow: Int? = null, colorAt: ((Int, Int) -> Int)? = null, hideIndex: Int = -1,
): FontFit {
    val fit = TextFit.best(text, w, h, fonts, mono, maxScale)
    val ty = y + (h - fit.glyphHeight) / 2
    textCentered(text, x, ty, w, fit.font, color, fit.scale, mono, shadow, colorAt, hideIndex)
    return fit
}

/** Classic seven-segment digits drawn at any size. */
object SevenSeg {
    // segments a b c d e f g
    private val MAP = intArrayOf(
        0b1111110, 0b0110000, 0b1101101, 0b1111001, 0b0110011,
        0b1011011, 0b1011111, 0b1110000, 0b1111111, 0b1111011,
    )

    fun digit(f: Frame, d: Int, x: Int, y: Int, w: Int, h: Int, t: Int, on: Int, off: Int? = null) {
        val m = if (d in 0..9) MAP[d] else 0
        val mid = y + (h - t) / 2
        fun seg(bit: Int, draw: () -> Unit, ghost: () -> Unit) {
            if ((m shr (6 - bit)) and 1 == 1) draw() else if (off != null) ghost()
        }
        fun hseg(sy: Int, c: Int) = f.fillRect(x + t, sy, w - 2 * t, t, c)
        fun vseg(sx: Int, sy: Int, len: Int, c: Int) = f.fillRect(sx, sy, t, len, c)
        val upperLen = mid - y - t + t
        val lowerLen = y + h - t - (mid + t) + t
        seg(0, { hseg(y, on) }, { hseg(y, off!!) })
        seg(1, { vseg(x + w - t, y + t, upperLen - t, on) }, { vseg(x + w - t, y + t, upperLen - t, off!!) })
        seg(2, { vseg(x + w - t, mid + t, lowerLen - t, on) }, { vseg(x + w - t, mid + t, lowerLen - t, off!!) })
        seg(3, { hseg(y + h - t, on) }, { hseg(y + h - t, off!!) })
        seg(4, { vseg(x, mid + t, lowerLen - t, on) }, { vseg(x, mid + t, lowerLen - t, off!!) })
        seg(5, { vseg(x, y + t, upperLen - t, on) }, { vseg(x, y + t, upperLen - t, off!!) })
        seg(6, { hseg(mid, on) }, { hseg(mid, off!!) })
    }

    /** Draws "HH:MM" style string of digits and ':' centred in the box. */
    fun string(
        f: Frame, s: String, bx: Int, by: Int, bw: Int, bh: Int, on: Int, off: Int?,
        colonOn: Boolean = true, colorFor: ((Int) -> Int)? = null,
    ) {
        val digits = s.count { it.isDigit() }
        val colons = s.count { it == ':' }
        // choose digit width/height
        var h = bh
        var w = (h * 0.55f).toInt().coerceAtLeast(3)
        var t = (h / 9).coerceIn(1, 4)
        var gap = (w / 4).coerceAtLeast(1)
        fun total() = digits * w + (digits - 1) * gap + colons * (t + gap)
        while (total() > bw && h > 5) {
            h--; w = (h * 0.55f).toInt().coerceAtLeast(3); t = (h / 9).coerceIn(1, 4); gap = (w / 4).coerceAtLeast(1)
        }
        var x = bx + (bw - total()) / 2
        val y = by + (bh - h) / 2
        var di = 0
        for (ch in s) {
            if (ch == ':') {
                if (colonOn) {
                    f.fillRect(x, y + h / 3 - t / 2, t, t, on)
                    f.fillRect(x, y + 2 * h / 3 - t / 2, t, t, on)
                }
                x += t + gap
            } else if (ch.isDigit()) {
                digit(f, ch - '0', x, y, w, h, t, colorFor?.invoke(di) ?: on, off)
                x += w + gap; di++
            } else {
                x += w + gap
            }
        }
    }
}

/** Slovak/Czech/German accents drawn as tiny pixel marks above the base letter. */
private fun drawMarks(base: Char, marks: String, w: Int, top: Int, plot: (Int, Int) -> Unit) {
    val c = (w - 1) / 2
    val gap = if (top >= 3) 1 else 0 // lowercase letters have room for a gap above them
    val a = top - 2 - gap // upper row of the mark
    val b = top - 1 - gap // lower row
    for (m in marks) when (m) {
        '\u0301' -> { plot(c + 1, a); plot(c, b) } // acute  á é í ó ú ý ĺ ŕ
        '\u030C' -> if (base in "ldtL") {
            plot(w, top); plot(w, top + 1) // ľ ď ť Ľ – apostrophe-like caron
        } else {
            plot(c - 1, a); plot(c + 1, a); plot(c, b) // caron  č š ž ň
        }
        '\u0302' -> { plot(c - 1, b); plot(c, a); plot(c + 1, b) } // circumflex ô
        '\u0308' -> { plot(c - 1, b); plot(c + 1, b) } // diaeresis ä ö ü
        '\u030A' -> { plot(c, a); plot(c, b) } // ring ů
        else -> {}
    }
}
