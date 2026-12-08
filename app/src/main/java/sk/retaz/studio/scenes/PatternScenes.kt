package sk.retaz.studio.scenes

import sk.retaz.studio.core.AnimStyle
import sk.retaz.studio.core.Motion
import sk.retaz.studio.render.Colors
import sk.retaz.studio.render.Fonts
import sk.retaz.studio.render.Frame
import sk.retaz.studio.render.PixelFont
import sk.retaz.studio.render.text
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Procedural patterns – they fit any size, most of them also a single-row string. */
object PatternScenes {
    private fun hueAt(t: Float) = Colors.hsv(t * 360f, 1f, 1f)

    val ALL: List<Scene> by lazy {
        listOf(
            FnScene("solid", "Plná farba", Category.PATTERN, Delivery.STILL, Motion.STILL, forString = true, usesColor = true) { f, c, _ ->
                f.fill(c.color)
            },
            // ---- colour effects that run inside the light (they keep going without the phone) ----
            FnScene("solid_pulse", "Plynulé pulzovanie", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FADE, forString = true, usesColor = true) { f, c, i ->
                if (i == 0) f.fill(c.color)
            },
            FnScene("solid_flash", "Blikanie (zap/vyp)", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FLIP, forString = true, usesColor = true) { f, c, i ->
                if (i == 0) f.fill(c.color)
            },
            FnScene("fade_complement", "Prelínanie s doplnkovou farbou", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FADE, forString = true, usesColor = true) { f, c, i ->
                f.fill(if (i == 0) c.color else Colors.hsv(Colors.hue(c.color) + 180f))
            },
            FnScene("fade_xmas", "Vianočné prelínanie", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FADE, forString = true) { f, _, i ->
                f.fill(if (i == 0) 0xFF0000 else 0x00FF00)
            },
            FnScene("flip_police", "Majáky", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FLIP, forString = true) { f, _, i ->
                f.fill(if (i == 0) 0xFF0000 else 0x0000FF)
            },
            FnScene("fade_ocean", "Oceán", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FADE, forString = true) { f, _, i ->
                f.fill(if (i == 0) 0x0030FF else 0x00E0FF)
            },
            FnScene("fade_aurora", "Polárna žiara", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FADE, forString = true) { f, _, i ->
                f.fill(if (i == 0) 0x00FF60 else 0x9000FF)
            },
            FnScene("fade_candle", "Sviečka", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FADE, forString = true) { f, _, i ->
                f.fill(if (i == 0) 0xFF5000 else 0xFFA000)
            },
            FnScene("fade_heart", "Tlkot srdca", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FADE, forString = true) { f, _, i ->
                if (i == 0) f.fill(0xFF0020)
            },
            FnScene("fade_twinkle", "Trblietanie", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FADE, forString = true) { f, _, i ->
                val r = Random(7 + i)
                for (x in 0 until f.w) for (y in 0 until f.h) {
                    if (r.nextFloat() < 0.45f) f.set(x, y, if (r.nextFloat() < 0.3f) 0xFFFFFF else Colors.hsv(r.nextFloat() * 360f, 1f, 1f))
                }
            },
            FnScene("two_colors", "Dve farby striedavo", Category.PATTERN, Delivery.FLIP, forString = true, usesColor = true) { f, c, i ->
                val other = Colors.hsv(Colors.hue(c.color) + 180f)
                f.fill(if (i == 0) c.color else other)
            },
            FnScene("rainbow_h", "Dúha (beží)", Category.MOTION, Delivery.STILL, Motion.LOOP_LEFT, forString = true) { f, _, _ ->
                for (x in 0 until f.w) for (y in 0 until f.h) f.set(x, y, hueAt(x / f.w.toFloat()))
            },
            FnScene("rainbow_v", "Dúha (padá)", Category.MOTION, Delivery.STILL, Motion.LOOP_DOWN) { f, _, _ ->
                for (y in 0 until f.h) for (x in 0 until f.w) f.set(x, y, hueAt(y / f.h.toFloat()))
            },
            FnScene("rainbow_diag", "Dúha šikmo", Category.MOTION, Delivery.STILL, Motion.LOOP_LEFT) { f, _, _ ->
                for (y in 0 until f.h) for (x in 0 until f.w) f.set(x, y, hueAt(((x + y) % f.w) / f.w.toFloat()))
            },
            FnScene("rainbow_rings", "Dúhové kruhy", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FADE) { f, _, i ->
                val cx = (f.w - 1) / 2f; val cy = (f.h - 1) / 2f
                for (y in 0 until f.h) for (x in 0 until f.w) {
                    val d = sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy))
                    f.set(x, y, Pal.RAINBOW[((d / 1.5f).toInt() + i * 2) % Pal.RAINBOW.size])
                }
            },
            FnScene("rainbow_wheel", "Dúhové koleso", Category.PATTERN, Delivery.FLIP) { f, _, i ->
                val cx = (f.w - 1) / 2f; val cy = (f.h - 1) / 2f
                for (y in 0 until f.h) for (x in 0 until f.w) {
                    val a = (atan2(y - cy, x - cx) / (2 * PI) + 0.5 + i * 0.125) % 1.0
                    f.set(x, y, hueAt(a.toFloat()))
                }
            },
            FnScene("comet", "Kométa", Category.MOTION, Delivery.STILL, Motion.LOOP_RIGHT, forString = true, usesColor = true) { f, c, _ ->
                val len = maxOf(4, f.w / 3)
                for (y in 0 until f.h) {
                    val head = (f.w * 2 / 3 + y * 3) % f.w
                    for (k in 0 until len) {
                        val x = (head - k + f.w) % f.w
                        f.set(x, y, if (k == 0) 0xFFFFFF else if (k < len / 2) c.color else Colors.hsv(Colors.hue(c.color) + 30f))
                    }
                }
            },
            FnScene("running_dots", "Bežiace bodky", Category.MOTION, Delivery.STILL, Motion.LOOP_RIGHT, forString = true) { f, _, _ ->
                for (y in 0 until f.h) for (x in 0 until f.w) if ((x + y) % 5 == 0) f.set(x, y, Pal.RAINBOW[(x / 5) % Pal.RAINBOW.size])
            },
            FnScene("stripes_color", "Pruhy vlastnej farby", Category.MOTION, Delivery.STILL, Motion.LOOP_LEFT, forString = true, usesColor = true) { f, c, _ ->
                for (y in 0 until f.h) for (x in 0 until f.w) f.set(x, y, if ((x / 2) % 2 == 0) c.color else 0xFFFFFF)
            },
            FnScene("stripes_rgb", "Farebné pruhy", Category.MOTION, Delivery.STILL, Motion.LOOP_RIGHT, forString = true) { f, _, _ ->
                for (y in 0 until f.h) for (x in 0 until f.w) f.set(x, y, Pal.RAINBOW[(x / 2) % Pal.RAINBOW.size])
            },
            FnScene("matrix", "Matrix", Category.MOTION, Delivery.STILL, Motion.LOOP_DOWN) { f, _, _ ->
                val rnd = Random(81)
                for (x in 0 until f.w) {
                    if (rnd.nextInt(3) == 0) continue
                    val head = rnd.nextInt(f.h); val len = 3 + rnd.nextInt(maxOf(1, f.h / 2))
                    for (k in 0 until len) f.set(x, (head - k + f.h) % f.h, if (k == 0) 0xFFFFFF else 0x00FF20)
                }
            },
            FnScene("bubbles", "Bubliny", Category.MOTION, Delivery.STILL, Motion.LOOP_UP) { f, _, _ ->
                val rnd = Random(82)
                repeat(maxOf(2, f.w * f.h / 60)) {
                    val x = rnd.nextInt(f.w); val y = rnd.nextInt(f.h); val r = 1 + rnd.nextInt(2)
                    f.circle(x, y, r, if (it % 2 == 0) 0x00E8FF else 0x0040FF)
                }
            },
            FnScene("sparks", "Iskry", Category.MOTION, Delivery.STILL, Motion.LOOP_UP) { f, _, _ ->
                Draw.sprinkle(f, 83, f.w * f.h / 8, intArrayOf(0xFF0000, 0xFF7000, 0xFFE000))
            },
            FnScene("waves", "Vlny", Category.MOTION, Delivery.STILL, Motion.LOOP_LEFT) { f, _, _ ->
                val cols = intArrayOf(0x00E8FF, 0x0040FF, 0x8A00FF)
                for (x in 0 until f.w) {
                    val t = x / f.w.toDouble() * 2 * PI
                    for (k in 0 until 3) {
                        val y = (f.h * (0.25 + k * 0.25) + 2.2 * sin(t * 2 + k)).roundToInt()
                        f.set(x, y, cols[k]); f.set(x, y + 1, cols[k])
                    }
                }
            },
            FnScene("zigzag", "Cik-cak", Category.MOTION, Delivery.STILL, Motion.LOOP_LEFT) { f, _, _ ->
                for (x in 0 until f.w) for (row in 0 until (f.h + 4) / 5) {
                    val y = row * 5 + abs((x % 8) - 4) / 2
                    f.set(x, y, Pal.RAINBOW[row % Pal.RAINBOW.size])
                }
            },
            FnScene("arrows", "Šípky", Category.MOTION, Delivery.STILL, Motion.LOOP_RIGHT) { f, _, _ ->
                val cy = f.h / 2
                for (base in 0 until f.w step 7) for (k in 0..3) {
                    f.set(base + k, cy - (3 - k), 0xFFE000); f.set(base + k, cy + (3 - k), 0xFFE000)
                    f.set(base + k + 1, cy - (3 - k), 0xFF7000); f.set(base + k + 1, cy + (3 - k), 0xFF7000)
                }
            },
            FnScene("fire", "Oheň", Category.MOTION, Delivery.FLIP, animStyle = AnimStyle.FADE, forString = true) { f, _, i ->
                val rnd = Random(84 + i)
                for (x in 0 until f.w) {
                    val hgt = if (f.h == 1) 1 else (f.h * (0.45 + rnd.nextDouble() * 0.45)).roundToInt()
                    for (k in 0 until hgt) {
                        val t = k / hgt.toFloat()
                        val c = when {
                            f.h == 1 -> intArrayOf(0xFF0000, 0xFF7000, 0xFFE000)[rnd.nextInt(3)]
                            t < 0.35f -> 0xFFE000
                            t < 0.7f -> 0xFF7000
                            else -> 0xFF0000
                        }
                        f.set(x, f.h - 1 - k, c)
                    }
                }
            },
            FnScene("checker", "Šachovnica", Category.PATTERN, Delivery.FLIP, forString = true, usesColor = true) { f, c, i ->
                val s = if (f.h == 1) 1 else 2
                for (y in 0 until f.h) for (x in 0 until f.w) f.set(x, y, if (((x / s) + (y / s) + i) % 2 == 0) c.color else 0xFFFFFF)
            },
            FnScene("polka", "Bodky", Category.PATTERN, Delivery.FLIP) { f, _, i ->
                for (y in 0 until f.h) for (x in 0 until f.w) {
                    val ox = if ((y / 4) % 2 == 0) 0 else 2
                    if ((x + ox) % 4 == 1 && y % 4 == 1) {
                        val c = Pal.RAINBOW[((x / 4) + (y / 4) + i * 3) % Pal.RAINBOW.size]
                        f.set(x, y, c); f.set(x + 1, y, c); f.set(x, y + 1, c); f.set(x + 1, y + 1, c)
                    }
                }
            },
            FnScene("tunnel", "Tunel", Category.PATTERN, Delivery.FLIP) { f, _, i ->
                val cx = (f.w - 1) / 2f; val cy = (f.h - 1) / 2f
                for (y in 0 until f.h) for (x in 0 until f.w) {
                    val d = maxOf(abs(x - cx), abs(y - cy)).toInt()
                    if ((d + i) % 2 == 0) f.set(x, y, Pal.RAINBOW[(d / 2) % Pal.RAINBOW.size])
                }
            },
            FnScene("diamonds", "Kosoštvorce", Category.PATTERN, Delivery.STILL, Motion.LOOP_DOWN) { f, _, _ ->
                for (y in 0 until f.h) for (x in 0 until f.w) {
                    val d = abs((x % 6) - 3) + abs((y % 6) - 3)
                    if (d == 3) f.set(x, y, Pal.RAINBOW[((x / 6) + (y / 6)) % Pal.RAINBOW.size])
                }
            },
            FnScene("spiral", "Špirála", Category.PATTERN, Delivery.STILL, Motion.BREATHE) { f, _, _ ->
                val cx = (f.w - 1) / 2f; val cy = (f.h - 1) / 2f
                for (y in 0 until f.h) for (x in 0 until f.w) {
                    val d = sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy))
                    val a = atan2(y - cy, x - cx)
                    val v = ((d / 2.2 - a / (2 * PI)) % 1.0 + 1.0) % 1.0
                    if (v < 0.45) f.set(x, y, hueAt((d / (f.w / 2f)).coerceAtMost(1f)))
                }
            },
            FnScene("plaid", "Káro", Category.PATTERN, Delivery.STILL, Motion.STILL) { f, _, _ ->
                for (y in 0 until f.h) for (x in 0 until f.w) {
                    val a = (x % 6) < 2; val b = (y % 6) < 2
                    if (a && b) f.set(x, y, 0xFFFFFF) else if (a || b) f.set(x, y, 0xFF0000) else if ((x + y) % 2 == 0) f.set(x, y, 0x00FF20)
                }
            },
            FnScene("gold_twinkle", "Zlaté svetielka", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FADE, forString = true) { f, _, i ->
                Draw.sprinkle(f, 90 + i, f.w * f.h / 3, intArrayOf(0xFFE000, 0xFF9000, 0xFFFFFF))
            },
            FnScene("ice_twinkle", "Ľadové svetielka", Category.PATTERN, Delivery.FLIP, animStyle = AnimStyle.FADE, forString = true) { f, _, i ->
                Draw.sprinkle(f, 92 + i, f.w * f.h / 3, intArrayOf(0xFFFFFF, 0x00E8FF, 0x0040FF))
            },
            FnScene("fire_ice", "Oheň a ľad", Category.PATTERN, Delivery.FLIP, forString = true) { f, _, i ->
                for (y in 0 until f.h) for (x in 0 until f.w) {
                    val left = x < f.w / 2
                    f.set(x, y, if (left xor (i == 1)) (if ((x + y) % 2 == 0) 0xFF0000 else 0xFF7000) else (if ((x + y) % 2 == 0) 0x0040FF else 0x00E8FF))
                }
            },
            FnScene("sunset", "Západ slnka", Category.PATTERN, Delivery.STILL, Motion.BREATHE, forString = true) { f, _, _ ->
                for (y in 0 until f.h) for (x in 0 until f.w) {
                    val t = if (f.h == 1) x / f.w.toFloat() else y / f.h.toFloat()
                    f.set(x, y, Colors.gradient(t, 0x8A00FF, 0xFF00C8, 0xFF0000, 0xFF7000, 0xFFE000))
                }
            },
            FnScene("hourglass", "Presýpacie hodiny", Category.PATTERN, Delivery.FLIP) { f, _, i ->
                val cx = (f.w - 1) / 2f
                for (y in 0 until f.h) {
                    val half = abs(y - (f.h - 1) / 2f) / ((f.h - 1) / 2f) * (f.w / 2f - 2) + 1
                    f.set((cx - half).roundToInt(), y, 0xFFFFFF); f.set((cx + half).roundToInt(), y, 0xFFFFFF)
                    val top = y < f.h / 2
                    if ((top && i == 0 && y > 2) || (!top && i == 1 && y > f.h * 0.65)) {
                        for (x in (cx - half + 1).roundToInt()..(cx + half - 1).roundToInt()) f.set(x, y, 0xFFE000)
                    }
                }
            },
            FnScene("traffic", "Semafor", Category.PATTERN, Delivery.FLIP) { f, _, i ->
                val cx = f.w / 2f; val r = f.h / 7f
                f.rect((cx - r - 2).toInt(), 0, (2 * r + 4).roundToInt(), f.h, 0xFFFFFF)
                f.fillCircle(cx, f.h * 0.2f, r, if (i == 0) 0xFF0000 else 0)
                f.fillCircle(cx, f.h * 0.8f, r, if (i == 1) 0x00FF20 else 0)
            },
        )
    }
}

/** Text on the light – short texts fit on the picture, long texts are shown word by word. */
object TextScenes {
    private val FONTS = listOf(Fonts.TINY, Fonts.ATARI, Fonts.SINCLAIR, Fonts.LCD, Fonts.BOLD)

    data class TextLayout(val font: PixelFont, val scale: Int, val lines: List<String>)

    /** Wraps [text] into lines with the biggest font that still fits w×h (long words are split). */
    fun layout(text: String, w: Int, h: Int): TextLayout {
        val words = text.trim().uppercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return TextLayout(Fonts.TINY, 1, emptyList())
        for (split in listOf(false, true)) {
            var best: TextLayout? = null
            var bestH = 0
            for (font in FONTS) for (scale in 1..3) {
                val gh = font.digitHeight * scale
                val lines = wrap(words, font, scale, w, split) ?: continue
                val total = lines.size * gh + (lines.size - 1) * maxOf(1, scale)
                if (total <= h && gh > bestH) { best = TextLayout(font, scale, lines); bestH = gh }
            }
            if (best != null) return best
        }
        return TextLayout(Fonts.TINY, 1, wrap(words, Fonts.TINY, 1, w, true) ?: words)
    }

    private fun wrap(words: List<String>, font: PixelFont, scale: Int, w: Int, split: Boolean): List<String>? {
        val pieces = ArrayList<String>()
        for (wd in words) {
            if (font.measure(wd, scale, false) <= w) { pieces += wd; continue }
            if (!split) return null
            var cur = ""
            for (ch in wd) {
                if (font.measure(cur + ch, scale, false) > w && cur.isNotEmpty()) { pieces += cur; cur = "" }
                cur += ch
            }
            if (cur.isNotEmpty()) pieces += cur
        }
        val lines = ArrayList<String>()
        var cur = ""
        for (p in pieces) {
            val cand = if (cur.isEmpty()) p else "$cur $p"
            if (font.measure(cand, scale, false) <= w) cur = cand else { if (cur.isNotEmpty()) lines += cur; cur = p }
        }
        if (cur.isNotEmpty()) lines += cur
        return lines
    }

    fun draw(f: Frame, text: String, colorAt: (Int, Int, Int) -> Int) {
        val l = layout(text, f.w, f.h)
        if (l.lines.isEmpty()) return
        val gh = l.font.digitHeight * l.scale
        val gap = maxOf(1, l.scale)
        val total = l.lines.size * gh + (l.lines.size - 1) * gap
        var y = (f.h - total) / 2
        l.lines.forEachIndexed { li, line ->
            val tw = l.font.measure(line, l.scale, false)
            f.text(line, (f.w - tw) / 2, y, l.font, 0xFFFFFF, l.scale, mono = false, colorAt = { px, py -> colorAt(px, py, li) })
            y += gh + gap
        }
    }

    private fun rainbowAt(f: Frame, x: Int, line: Int) = Pal.rb(x.coerceIn(0, f.w - 1) * 8 / f.w + line)

    private fun textScene(id: String, title: String, fixed: String?, cat: Category = Category.TEXT, motion: Motion = Motion.STILL, rainbow: Boolean = false) =
        FnScene(id, title, cat, Delivery.STILL, motion, usesText = fixed == null, usesColor = !rainbow) { f, c, _ ->
            val t = fixed ?: c.text.ifBlank { "AHOJ" }
            draw(f, t) { x, _, line -> if (rainbow) rainbowAt(f, x, line) else c.color }
        }

    /** Long text: a new word every few seconds, drawn by the phone. */
    private fun wordsScene(id: String, title: String, fixed: String?, cat: Category = Category.TEXT) =
        FnScene(id, title, cat, Delivery.LIVE, refreshSec = 4, usesText = fixed == null, keyFn = { c -> "w" + c.tick }) { f, c, _ ->
            val words = (fixed ?: c.text.ifBlank { "AHOJ SVET" }).uppercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
            val chunk = words[c.tick % words.size]
            val color = Pal.RAINBOW[(c.tick * 3) % Pal.RAINBOW.size]
            draw(f, chunk) { _, _, _ -> color }
        }

    val ALL: List<Scene> by lazy {
        listOf(
            textScene("text_own", "Vlastný text", null),
            textScene("text_own_rainbow", "Vlastný text – dúha", null, rainbow = true),
            FnScene("text_own_blink", "Vlastný text – bliká", Category.TEXT, Delivery.FLIP, usesText = true, usesColor = true) { f, c, i ->
                draw(f, c.text.ifBlank { "AHOJ" }) { _, _, _ -> if (i == 0) c.color else Colors.hsv(Colors.hue(c.color) + 180f) }
            },
            textScene("text_own_scroll", "Vlastný text – beží dookola", null, motion = Motion.LOOP_LEFT),
            wordsScene("text_own_words", "Dlhý text – slovo po slove", null),
            FnScene("text_merry", "Veselé Vianoce", Category.XMAS, Delivery.FLIP) { f, _, i ->
                draw(f, if (i == 0) "VESELÉ" else "VIANOCE") { x, _, line -> if (i == 0) 0xFF0000 else 0x00FF20 }
            },
            wordsScene("text_merry_words", "Vianočné prianie (po slovách)", "VESELÉ VIANOCE A ŠŤASTNÝ NOVÝ ROK", Category.XMAS),
            FnScene("text_pf", "PF nový rok", Category.HOLIDAY, Delivery.FLIP) { f, c, i ->
                draw(f, "PF ${c.now.year + if (c.now.monthValue >= 11) 1 else 0}") { x, _, line -> if (i == 0) rainbowAt(f, x, line) else 0xFFE000 }
            },
            textScene("text_love", "LOVE", "LOVE", Category.LOVE),
            textScene("text_ilove", "Ľúbim ťa", "ĽÚBIM ŤA", Category.LOVE),
            textScene("text_hello", "Ahoj", "AHOJ", rainbow = true),
            textScene("text_welcome", "Vitajte", "VITAJTE", rainbow = true),
            textScene("text_party", "Párty", "PÁRTY", Category.PARTY, Motion.BLINK, rainbow = true),
            textScene("text_bday", "Všetko najlepšie", "VŠETKO NAJ", Category.HOLIDAY, rainbow = true),
            textScene("text_open", "Otvorené", "OPEN"),
            textScene("text_boo", "BÚ!", "BÚ!", Category.HOLIDAY, Motion.BLINK),
            textScene("text_goal", "GÓÓÓL", "GÓL!", Category.PARTY, Motion.BLINK, rainbow = true),
            textScene("text_wow", "WOW", "WOW", Category.FUN, Motion.BREATHE, rainbow = true),
        )
    }
}
