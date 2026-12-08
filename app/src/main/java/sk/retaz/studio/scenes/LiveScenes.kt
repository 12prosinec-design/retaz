package sk.retaz.studio.scenes

import sk.retaz.studio.render.Colors
import sk.retaz.studio.render.Fonts
import sk.retaz.studio.render.Frame
import sk.retaz.studio.render.PixelFont
import sk.retaz.studio.render.TextFit
import sk.retaz.studio.render.WeatherIcons
import sk.retaz.studio.render.text
import sk.retaz.studio.render.textCentered
import sk.retaz.studio.weather.WeatherKind
import sk.retaz.studio.weather.WeatherNow
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Scenes drawn by the phone again and again: clocks, weather, countdowns, generative art. */
object LiveScenes {
    private val DIGIT_FONTS = listOf(Fonts.TINY, Fonts.ATARI, Fonts.SINCLAIR, Fonts.LCD, Fonts.BOLD)
    private val DAYS = listOf("PO", "UT", "ST", "ŠT", "PI", "SO", "NE")
    private val MONTHS = listOf("JAN", "FEB", "MAR", "APR", "MÁJ", "JÚN", "JÚL", "AUG", "SEP", "OKT", "NOV", "DEC")

    fun tempColor(t: Double): Int = when {
        t.isNaN() -> 0xFFFFFF
        t < -5 -> 0x8A00FF
        t < 0 -> 0x0040FF
        t < 8 -> 0x00E8FF
        t < 16 -> 0x00FF20
        t < 23 -> 0xFFE000
        t < 29 -> 0xFF7000
        else -> 0xFF0000
    }

    private fun hh(c: SceneContext): String {
        val h = if (c.use24h) c.now.hour else ((c.now.hour + 11) % 12 + 1)
        return "%02d".format(h)
    }

    private fun mm(c: SceneContext) = "%02d".format(c.now.minute)

    /** Text centred in a box with the biggest font that fits. */
    private fun fitText(
        f: Frame, s: String, x: Int, y: Int, w: Int, h: Int, color: Int,
        colorAt: ((Int, Int) -> Int)? = null, fonts: List<PixelFont> = DIGIT_FONTS,
    ) {
        val fit = TextFit.best(s, w, h, fonts, mono = true, maxScale = 4)
        val ty = y + (h - fit.glyphHeight) / 2
        f.textCentered(s, x, ty, w, fit.font, color, fit.scale, mono = true, colorAt = colorAt)
    }

    private fun twoLines(
        f: Frame, top: String, bottom: String, c1: Int, c2: Int, reserve: Int = 0,
        at1: ((Int, Int) -> Int)? = null, at2: ((Int, Int) -> Int)? = null,
    ) {
        val h = f.h - reserve
        if (f.h == 1) return
        if (f.w >= f.h * 2 - 4) {
            fitText(f, "$top:$bottom", 0, 0, f.w, h, c1, at1)
            return
        }
        val half = (h - 1) / 2
        fitText(f, top, 0, 0, f.w, half, c1, at1)
        fitText(f, bottom, 0, half + 1, f.w, h - half - 1, c2, at2)
    }

    private fun weatherOr(c: SceneContext): WeatherNow = c.weather ?: WeatherNow.UNKNOWN

    private fun minuteKey(c: SceneContext, extra: String = "") = "%02d%02d%s".format(c.now.hour, c.now.minute, extra)

    private fun clock(id: String, title: String, refresh: Int = 60, key: ((SceneContext) -> String)? = null, draw: (Frame, SceneContext) -> Unit) =
        FnScene(id, title, Category.CLOCK, Delivery.LIVE, refreshSec = refresh, keyFn = key ?: { c -> minuteKey(c) }) { f, c, _ -> draw(f, c) }

    private fun weather(id: String, title: String, draw: (Frame, SceneContext) -> Unit) =
        FnScene(
            id, title, Category.WEATHER, Delivery.LIVE, refreshSec = 60, usesWeather = true,
            keyFn = { c -> val w = weatherOr(c); "${w.tempText}${w.code}${w.isDay}${c.now.hour}${c.now.minute / 10}" },
        ) { f, c, _ -> draw(f, c) }

    private fun countdown(id: String, title: String, draw: (Frame, SceneContext) -> Unit) =
        FnScene(id, title, Category.COUNTDOWN, Delivery.LIVE, refreshSec = 60, keyFn = { c -> minuteKey(c) }) { f, c, _ -> draw(f, c) }

    private fun daysTo(from: LocalDate, month: Int, day: Int): Long {
        var t = LocalDate.of(from.year, month, day)
        if (t.isBefore(from)) t = t.plusYears(1)
        return ChronoUnit.DAYS.between(from, t)
    }

    private fun bigNumberWithTitle(f: Frame, number: String, title: String, color: Int, titleColor: Int) {
        if (f.h < 12) { fitText(f, number, 0, 0, f.w, f.h, color); return }
        f.textCentered(title, 0, 0, f.w, Fonts.TINY, titleColor, 1, mono = false)
        fitText(f, number, 0, 7, f.w, f.h - 7, color)
    }

    private fun rainbowText(f: Frame, s: String) = TextScenes.draw(f, s) { x, _, l -> Pal.rb(x.coerceIn(0, f.w - 1) * 8 / f.w + l) }

    val ALL: List<Scene> by lazy {
        listOf(
            clock("clock_big", "Veľké hodiny") { f, c -> twoLines(f, hh(c), mm(c), 0x00E8FF, 0xFF7000) },
            clock("clock_rainbow", "Dúhové hodiny") { f, c ->
                val shift = c.now.minute % 8
                val at: (Int, Int) -> Int = { x, y -> Pal.rb(x.coerceIn(0, f.w - 1) * 8 / f.w + y.coerceIn(0, f.h - 1) * 8 / f.h + shift) }
                twoLines(f, hh(c), mm(c), 0, 0, 0, at, at)
            },
            clock("clock_daycolor", "Hodiny farbou dňa") { f, c ->
                val hue = (c.now.hour * 60 + c.now.minute) / 1440f * 360f
                twoLines(f, hh(c), mm(c), Colors.hsv(hue), Colors.hsv(hue + 40f))
            },
            clock("clock_bar", "Hodiny + priebeh hodiny") { f, c ->
                twoLines(f, hh(c), mm(c), 0xFFFFFF, 0xFFE000, reserve = 2)
                val n = (c.now.minute + 1) * f.w / 60
                for (x in 0 until f.w) f.set(x, f.h - 1, if (x < n) 0x00FF20 else 0)
            },
            clock("clock_seconds", "Hodiny so sekundami", refresh = 10, key = { c -> minuteKey(c, "%02d".format(c.now.second / 10)) }) { f, c ->
                twoLines(f, hh(c), mm(c), 0x00E8FF, 0x00E8FF, reserve = 2)
                val n = (c.now.second / 10 + 1) * f.w / 6
                for (x in 0 until n) f.set(x, f.h - 1, 0xFF00C8)
            },
            clock("clock_binary", "Binárne hodiny") { f, c ->
                val digits = intArrayOf(c.now.hour / 10, c.now.hour % 10, c.now.minute / 10, c.now.minute % 10)
                val colW = f.w / 4
                val dot = maxOf(1, minOf(colW - 1, (f.h - 3) / 4))
                digits.forEachIndexed { i, d ->
                    for (bit in 0 until 4) {
                        val on = (d shr bit) and 1 == 1
                        val x = i * colW + (colW - dot) / 2
                        val y = f.h - (bit + 1) * (dot + 1)
                        if (on) f.fillRect(x, y, dot, dot, if (i < 2) 0xFF0000 else 0x00FF20)
                        else f.set(x + dot / 2, y + dot / 2, 0x0040FF)
                    }
                }
            },
            clock("clock_analog", "Ručičkové hodiny") { f, c ->
                val cx = (f.w - 1) / 2f; val cy = (f.h - 1) / 2f; val r = minOf(f.w, f.h) / 2f - 0.5f
                for (k in 0 until 12) {
                    val a = k * PI / 6 - PI / 2
                    f.set((cx + cos(a) * r).roundToInt(), (cy + sin(a) * r).roundToInt(), if (k % 3 == 0) 0xFFFFFF else 0x0040FF)
                }
                val ma = c.now.minute * PI / 30 - PI / 2
                val ha = ((c.now.hour % 12) + c.now.minute / 60.0) * PI / 6 - PI / 2
                f.line(cx.roundToInt(), cy.roundToInt(), (cx + cos(ma) * r * 0.85).roundToInt(), (cy + sin(ma) * r * 0.85).roundToInt(), 0x00E8FF)
                f.line(cx.roundToInt(), cy.roundToInt(), (cx + cos(ha) * r * 0.55).roundToInt(), (cy + sin(ha) * r * 0.55).roundToInt(), 0xFF7000)
                f.set(cx.roundToInt(), cy.roundToInt(), 0xFF0000)
            },
            clock("clock_date", "Hodiny + dátum") { f, c ->
                if (f.h < 18) { twoLines(f, hh(c), mm(c), 0xFFFFFF, 0xFFE000); return@clock }
                f.textCentered("${hh(c)}:${mm(c)}", 0, 1, f.w, Fonts.TINY, 0x00E8FF, 1, mono = true)
                f.textCentered(DAYS[c.now.dayOfWeek.value - 1], 0, 8, f.w, Fonts.TINY, 0xFF00C8, 1, mono = false)
                f.textCentered("%d.%d".format(c.now.dayOfMonth, c.now.monthValue), 0, 14, f.w, Fonts.TINY, 0xFFE000, 1, mono = false)
            },
            clock("clock_temp", "Hodiny + počasie") { f, c ->
                val w = weatherOr(c)
                if (f.h < 18) { twoLines(f, hh(c), mm(c), 0xFFFFFF, tempColor(w.tempC)); return@clock }
                f.textCentered("${hh(c)}:${mm(c)}", 0, 0, f.w, Fonts.TINY, 0xFFFFFF, 1, mono = true)
                WeatherIcons.draw(f, w.kind, w.isDay, (f.w - 8) / 2, 6, 8)
                f.textCentered(w.tempText, 0, 15, f.w, Fonts.TINY, tempColor(w.tempC), 1, mono = false)
            },
            clock("clock_alternate", "Striedavo čas a počasie", refresh = 15, key = { c -> minuteKey(c, (c.now.second / 15 % 2).toString()) }) { f, c ->
                val w = weatherOr(c)
                if ((c.now.second / 15) % 2 == 0) twoLines(f, hh(c), mm(c), 0x00E8FF, 0xFF7000)
                else {
                    val s = minOf(f.w, f.h - 6)
                    WeatherIcons.draw(f, w.kind, w.isDay, (f.w - s) / 2, 0, s)
                    f.textCentered(w.tempText, 0, f.h - 5, f.w, Fonts.TINY, tempColor(w.tempC), 1, mono = false)
                }
            },
            clock("clock_dots", "Bodkové hodiny") { f, c ->
                val h12 = (c.now.hour % 12).let { if (it == 0) 12 else it }
                val m5 = c.now.minute / 5
                for (i in 0 until 12) {
                    val x = (i % 3) * 3 + 1; val y = (i / 3) * 4 + 2
                    if (i < h12) f.fillRect(x, y, 2, 2, 0xFF7000) else f.set(x, y, 0x0040FF)
                    val x2 = f.w / 2 + (i % 3) * 3 + 1
                    if (i < m5) f.fillRect(x2, y, 2, 2, 0x00E8FF) else f.set(x2, y, 0x0040FF)
                }
                for (k in 0 until c.now.minute % 5) f.set(f.w / 2 + k * 2 + 1, f.h - 2, 0xFFFFFF)
            },
            clock("clock_sky", "Obloha podľa času") { f, c ->
                val hr = c.now.hour + c.now.minute / 60f
                val day = hr in 6.5f..19.5f
                val t = ((hr - 6f) / 14f).coerceIn(0f, 1f)
                val x = (t * (f.w - 1)).roundToInt()
                val y = (f.h * 0.6f - sin(t * PI).toFloat() * f.h * 0.45f).roundToInt()
                if (day) f.fillCircle(x + 0.5f, y + 0.5f, 2.2f, 0xFFE000)
                else {
                    Draw.sprinkle(f, c.now.dayOfYear, f.w * f.h / 25, intArrayOf(0xFFFFFF))
                    f.fillCircle(f.w * 0.7f, f.h * 0.25f, 2.2f, 0xFFFFFF)
                }
                for (xx in 0 until f.w) f.set(xx, f.h - 1, 0x00FF20)
                f.text(hh(c), 0, f.h - 7, Fonts.TINY, 0xFF7000, 1, mono = true)
                f.text(mm(c), f.w - 7, f.h - 7, Fonts.TINY, 0xFF7000, 1, mono = true)
            },
            FnScene("date_big", "Veľký dátum", Category.CLOCK, Delivery.LIVE, refreshSec = 300, keyFn = { c -> c.now.toLocalDate().toString() }) { f, c, _ ->
                bigNumberWithTitle(f, c.now.dayOfMonth.toString(), MONTHS[c.now.monthValue - 1], 0xFFFFFF, 0xFF0000)
            },
            FnScene("nameday", "Meniny dnes", Category.CLOCK, Delivery.LIVE, refreshSec = 4, keyFn = { c -> "n${c.tick}${c.now.toLocalDate()}" }) { f, c, _ ->
                val d = c.now.toLocalDate()
                val names = listOfNotNull(NameDays.holiday(d)) +
                    NameDays.of(d).split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val items = listOf("MENINY") + names.ifEmpty { listOf("-") }
                val item = items[c.tick % items.size]
                val color = if (item == "MENINY") 0xFFE000 else Pal.RAINBOW[(c.tick * 3) % 8]
                TextScenes.draw(f, item) { _, _, _ -> color }
            },

            // ---- Počasie
            weather("weather_now", "Počasie teraz") { f, c ->
                val w = weatherOr(c)
                if (f.h < 12) { fitText(f, w.tempText, 0, 0, f.w, f.h, tempColor(w.tempC)); return@weather }
                val s = minOf(f.w, f.h - 6)
                WeatherIcons.draw(f, w.kind, w.isDay, (f.w - s) / 2, 0, s, c.tick)
                f.textCentered(w.tempText, 0, f.h - 5, f.w, Fonts.TINY, tempColor(w.tempC), 1, mono = false)
            },
            weather("weather_icon", "Ikona počasia") { f, c ->
                val w = weatherOr(c)
                val s = minOf(f.w, f.h)
                WeatherIcons.draw(f, w.kind, w.isDay, (f.w - s) / 2, (f.h - s) / 2, s, c.tick)
            },
            weather("weather_temp", "Veľká teplota") { f, c ->
                val w = weatherOr(c)
                val t = if (w.tempC.isNaN()) "--" else Math.round(w.tempC).toString()
                fitText(f, t, 0, 0, f.w, f.h - 2, tempColor(w.tempC))
                for (x in 0 until f.w) f.set(x, f.h - 1, tempColor(w.tempC))
            },
            weather("weather_thermo", "Teplomer") { f, c ->
                val w = weatherOr(c)
                val t = if (w.tempC.isNaN()) 0.0 else w.tempC
                val frac = ((t + 15) / 50).coerceIn(0.0, 1.0)
                val bx = 2; val top = 1; val bottom = f.h - 4
                f.rect(bx - 1, top - 1, 4, bottom - top + 2, 0xFFFFFF)
                f.fillCircle(bx + 1f, bottom + 1.5f, 2.3f, tempColor(t))
                val fillTop = bottom - ((bottom - top) * frac).roundToInt()
                for (y in fillTop..bottom) { f.set(bx, y, tempColor(t)); f.set(bx + 1, y, tempColor(t)) }
                val tx = bx + 5
                fitText(f, w.tempText, tx, 0, f.w - tx, f.h, tempColor(t))
            },
            weather("weather_tomorrow", "Počasie zajtra") { f, c ->
                val w = weatherOr(c)
                val d = w.daily.getOrNull(1)
                if (d == null) { TextScenes.draw(f, "?") { _, _, _ -> 0xFFFFFF }; return@weather }
                f.textCentered("ZAJ", 0, 0, f.w, Fonts.TINY, 0xFF00C8, 1, mono = false)
                val s = minOf(f.w, f.h - 12).coerceAtLeast(6)
                WeatherIcons.draw(f, WeatherKind.of(d.code), true, (f.w - s) / 2, 6, s)
                f.textCentered("${Math.round(d.tMax)}°", 0, f.h - 5, f.w, Fonts.TINY, tempColor(d.tMax), 1, mono = false)
            },
            weather("weather_rain", "Šanca na dážď") { f, c ->
                val w = weatherOr(c)
                val p = w.nextHours(c.now, 1).firstOrNull()?.precipProb ?: (w.daily.firstOrNull()?.precipProb ?: 0)
                val rows = (p / 100.0 * f.h).roundToInt()
                for (y in f.h - rows until f.h) for (x in 0 until f.w) if ((x + y) % 3 == 0) f.set(x, y, 0x0040FF)
                fitText(f, "$p%", 0, 0, f.w, f.h, 0x00E8FF)
            },
            weather("weather_hours", "Teplota na ďalšie hodiny") { f, c ->
                val w = weatherOr(c)
                val hrs = w.nextHours(c.now, f.w).map { it.tempC }
                if (hrs.isEmpty()) { TextScenes.draw(f, "?") { _, _, _ -> 0xFFFFFF }; return@weather }
                val mn = hrs.min(); val mx = hrs.max().coerceAtLeast(mn + 1)
                hrs.forEachIndexed { x, t ->
                    val hgt = 1 + ((t - mn) / (mx - mn) * (f.h - 7)).roundToInt()
                    for (y in f.h - hgt until f.h) f.set(x, y, tempColor(t))
                }
                f.textCentered(w.tempText, 0, 0, f.w, Fonts.TINY, 0xFFFFFF, 1, mono = false)
            },

            // ---- Odpočty
            countdown("cd_xmas", "Do Vianoc") { f, c ->
                val d = daysTo(c.now.toLocalDate(), 12, 24)
                if (d == 0L) rainbowText(f, "VESELÉ VIANOCE") else bigNumberWithTitle(f, d.toString(), "XMAS", 0x00FF20, 0xFF0000)
            },
            countdown("cd_newyear", "Do Nového roka") { f, c ->
                val today = c.now.toLocalDate()
                when {
                    today.monthValue == 1 && today.dayOfMonth == 1 -> rainbowText(f, "PF ${today.year}")
                    today.monthValue == 12 && today.dayOfMonth == 31 -> {
                        val left = 24 * 60 - (c.now.hour * 60 + c.now.minute)
                        bigNumberWithTitle(f, if (left > 60) "${left / 60}h" else "${left}m", "SIL", 0xFFE000, 0xFF00C8)
                    }
                    else -> bigNumberWithTitle(f, daysTo(today, 1, 1).toString(), "${today.year + 1}", 0xFFE000, 0x00E8FF)
                }
            },
            countdown("cd_custom", "Vlastný odpočet (dni)") { f, c ->
                val target = c.targetDate ?: c.now.toLocalDate().plusDays(10)
                val d = ChronoUnit.DAYS.between(c.now.toLocalDate(), target)
                val title = c.targetTitle.ifBlank { "DNI" }.uppercase().take(5)
                if (d <= 0) rainbowText(f, if (d == 0L) "DNES!" else "UŽ BOLO")
                else bigNumberWithTitle(f, d.toString(), title, 0xFF00C8, 0x00E8FF)
            },
            FnScene(
                "timer", "Minútka", Category.COUNTDOWN, Delivery.LIVE, refreshSec = 5,
                keyFn = { c -> ((c.timerEndMillis - System.currentTimeMillis()).coerceAtLeast(0) / 5000).toString() },
            ) { f, c, _ ->
                val left = ((c.timerEndMillis - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
                if (left == 0L) {
                    TextScenes.draw(f, "ČAS!") { _, _, _ -> 0xFF0000 }
                } else {
                    val s = if (left >= 600) "${(left + 59) / 60}" else "%d:%02d".format(left / 60, (left % 60) / 5 * 5)
                    fitText(f, s, 0, 0, f.w, f.h - 2, if (left < 60) 0xFF0000 else 0x00FF20)
                    val total = c.targetTitle.toLongOrNull() ?: left
                    val n = (left * f.w / total.coerceAtLeast(1)).toInt()
                    for (x in 0 until f.w) f.set(x, f.h - 1, if (x < n) 0xFFE000 else 0)
                }
            },

            // ---- Živé (generatívne)
            FnScene("gen_plasma", "Plazma", Category.GENERATIVE, Delivery.LIVE, refreshSec = 5, forString = true, keyFn = { c -> "p${c.tick}" }) { f, c, _ ->
                val t = c.tick * 0.35
                for (y in 0 until f.h) for (x in 0 until f.w) {
                    val v = sin(x / 3.0 + t) + sin(y / 2.5 - t) + sin((x + y) / 4.0 + t * 0.7)
                    f.set(x, y, Colors.hsv(((v + 3) / 6 * 360).toFloat()))
                }
            },
            FnScene("gen_life", "Hra života", Category.GENERATIVE, Delivery.LIVE, refreshSec = 4, keyFn = { c -> "l${c.tick}" }) { f, c, _ ->
                val g = Life.state(f.w, f.h, c.tick)
                for (y in 0 until f.h) for (x in 0 until f.w) if (g[y * f.w + x]) f.set(x, y, Pal.RAINBOW[(x + y + c.tick) / 3 % 8])
            },
            FnScene("gen_lava", "Lávová lampa", Category.GENERATIVE, Delivery.LIVE, refreshSec = 5, keyFn = { c -> "v${c.tick}" }) { f, c, _ ->
                val t = c.tick * 0.25
                val blobs = (0 until 4).map { k ->
                    Pair(
                        f.w / 2f + (f.w / 3f) * sin(t * (0.6 + k * 0.2) + k).toFloat(),
                        f.h / 2f + (f.h / 2.4f) * sin(t * (0.4 + k * 0.15) + k * 2).toFloat(),
                    )
                }
                for (y in 0 until f.h) for (x in 0 until f.w) {
                    var s = 0f
                    for ((bx, by) in blobs) s += 9f / ((x - bx) * (x - bx) + (y - by) * (y - by) + 1f)
                    if (s > 0.9f) f.set(x, y, if (s > 2f) 0xFFE000 else 0xFF0000)
                    else if ((x + y) % 7 == 0) f.set(x, y, 0x8A00FF)
                }
            },
            FnScene("gen_kaleido", "Kaleidoskop", Category.GENERATIVE, Delivery.LIVE, refreshSec = 5, keyFn = { c -> "k${c.tick}" }) { f, c, _ ->
                val rnd = Random(c.tick)
                val hw = (f.w + 1) / 2; val hh = (f.h + 1) / 2
                repeat(maxOf(1, hw * hh / 3)) {
                    val x = rnd.nextInt(hw); val y = rnd.nextInt(hh)
                    val col = Pal.RAINBOW[rnd.nextInt(8)]
                    f.set(x, y, col); f.set(f.w - 1 - x, y, col); f.set(x, f.h - 1 - y, col); f.set(f.w - 1 - x, f.h - 1 - y, col)
                }
            },
            FnScene("gen_random", "Náhodné obrázky", Category.GENERATIVE, Delivery.LIVE, refreshSec = 20, forString = true, keyFn = { c -> "r${c.tick}" }) { f, c, _ ->
                val pool = (PictureScenes.ALL + PatternScenes.ALL).filter { it.delivery != Delivery.LIVE && !it.usesText }
                val s = pool[(c.tick * 7919) % pool.size]
                f.copyFrom(s.render(c, c.tick % s.frameCount))
            },
        )
    }
}

/** Conway's game of life, restarted when it dies out. */
object Life {
    private var cacheW = 0
    private var cacheH = 0
    private var cacheGen = 0
    private var cacheGrid: BooleanArray? = null

    @Synchronized
    fun state(w: Int, h: Int, tick: Int): BooleanArray {
        var g = cacheGrid
        var gen = cacheGen
        if (g == null || cacheW != w || cacheH != h || gen > tick) { g = seed(w, h, 0); gen = 0 }
        while (gen < tick) {
            val n = step(g!!, w, h)
            g = if (n.contentEquals(g) || n.none { it } || gen % 80 == 79) seed(w, h, gen + 1) else n
            gen++
        }
        cacheW = w; cacheH = h; cacheGen = gen; cacheGrid = g
        return g!!
    }

    private fun seed(w: Int, h: Int, s: Int): BooleanArray {
        val r = Random(s * 31 + 7)
        return BooleanArray(w * h) { r.nextInt(100) < 32 }
    }

    private fun step(g: BooleanArray, w: Int, h: Int): BooleanArray = BooleanArray(w * h) { i ->
        val x = i % w; val y = i / w
        var n = 0
        for (dy in -1..1) for (dx in -1..1) if (dx != 0 || dy != 0) {
            if (g[((y + dy + h) % h) * w + (x + dx + w) % w]) n++
        }
        if (g[i]) n == 2 || n == 3 else n == 3
    }
}
