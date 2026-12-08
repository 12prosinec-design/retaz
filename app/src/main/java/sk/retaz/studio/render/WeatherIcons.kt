package sk.retaz.studio.render

import sk.retaz.studio.weather.WeatherKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Procedural pixel-art weather icons that look right at any size from ~7 px up. */
object WeatherIcons {
    private const val SUN = 0xFFC400
    private const val SUN_CORE = 0xFFE860
    private const val MOON = 0xF4E9B0
    private const val CLOUD = 0xD8DEE8
    private const val CLOUD_DARK = 0x8A93A3
    private const val STORM_CLOUD = 0x5E6575
    private const val DROP = 0x3C8CFF
    private const val SNOW = 0xFFFFFF
    private const val BOLT = 0xFFE000
    private const val FOG = 0xA0A8B4

    /**
     * Draws an icon into the square box (x, y, s). [phase] animates rain/snow/sun rays
     * (any integer, wraps around).
     */
    fun draw(f: Frame, kind: WeatherKind, isDay: Boolean, x: Int, y: Int, s: Int, phase: Int = 0) {
        when (kind) {
            WeatherKind.CLEAR -> if (isDay) sun(f, x, y, s, phase) else moon(f, x, y, s)
            WeatherKind.PARTLY -> {
                if (isDay) sun(f, x, y, (s * 0.72f).toInt(), phase) else moon(f, x, y, (s * 0.66f).toInt())
                cloud(f, x + s * 0.18f, y + s * 0.3f, s * 0.82f, CLOUD)
            }
            WeatherKind.CLOUDY -> {
                cloud(f, x + s * 0.12f, y + s * 0.08f, s * 0.6f, CLOUD_DARK)
                cloud(f, x.toFloat(), y + s * 0.22f, s.toFloat(), CLOUD)
            }
            WeatherKind.FOG -> {
                cloud(f, x + s * 0.05f, y.toFloat(), s * 0.9f, CLOUD_DARK)
                val lines = if (s < 12) 2 else 3
                for (i in 0 until lines) {
                    val ly = y + s * (0.62f + i * 0.14f)
                    val off = ((phase + i) % 3) - 1
                    f.hline(x + 1 + off + i % 2, x + s - 2 + off, ly.toInt(), FOG)
                }
            }
            WeatherKind.DRIZZLE -> precip(f, x, y, s, phase, DROP, sparse = true, snow = false, dark = false)
            WeatherKind.RAIN -> precip(f, x, y, s, phase, DROP, sparse = false, snow = false, dark = false)
            WeatherKind.SNOW -> precip(f, x, y, s, phase, SNOW, sparse = false, snow = true, dark = false)
            WeatherKind.STORM -> {
                cloud(f, x.toFloat(), y.toFloat(), s.toFloat() * 0.98f, STORM_CLOUD, heightFactor = 0.62f)
                bolt(f, x, y, s, phase)
            }
        }
    }

    private fun sun(f: Frame, x: Int, y: Int, s: Int, phase: Int) {
        val cx = x + s / 2f; val cy = y + s / 2f
        val core = s * 0.25f
        if (s < 9) {
            f.fillCircle(cx, cy, s * 0.32f, SUN)
            return
        }
        val rays = 8
        val rot = (phase % 4) * (PI / 16)
        for (i in 0 until rays) {
            val a = i * 2 * PI / rays + rot
            val r1 = s * 0.34f; val r2 = s * 0.48f
            f.lineAA(
                cx + (cos(a) * r1).toFloat(), cy + (sin(a) * r1).toFloat(),
                cx + (cos(a) * r2).toFloat(), cy + (sin(a) * r2).toFloat(), SUN,
            )
        }
        f.fillCircle(cx, cy, core, SUN)
        f.fillCircle(cx - core * 0.25f, cy - core * 0.25f, core * 0.5f, SUN_CORE)
    }

    private fun moon(f: Frame, x: Int, y: Int, s: Int) {
        val cx = x + s / 2f; val cy = y + s / 2f; val r = s * 0.38f
        val ox = cx + r * 0.55f; val oy = cy - r * 0.35f; val r2 = r * 0.85f
        for (yy in y until y + s) for (xx in x until x + s) {
            val px = xx + 0.5f; val py = yy + 0.5f
            val inA = (px - cx) * (px - cx) + (py - cy) * (py - cy) <= r * r
            val inB = (px - ox) * (px - ox) + (py - oy) * (py - oy) <= r2 * r2
            if (inA && !inB) f.set(xx, yy, MOON)
        }
        if (s >= 14) { // a couple of stars
            f.set(x + (s * 0.8f).toInt(), y + (s * 0.7f).toInt(), 0xFFFFFF)
            f.set(x + (s * 0.65f).toInt(), y + (s * 0.15f).toInt(), 0xB0C0FF)
        }
    }

    /** Fluffy cloud occupying a box of width [s] (height ~0.7 s) at (x,y). */
    fun cloud(f: Frame, x: Float, y: Float, s: Float, color: Int, heightFactor: Float = 0.7f) {
        val hgt = s * heightFactor
        val blobs = arrayOf(
            floatArrayOf(0.30f, 0.62f, 0.22f),
            floatArrayOf(0.52f, 0.42f, 0.27f),
            floatArrayOf(0.74f, 0.60f, 0.21f),
        )
        val shade = Colors.scale(color, 0.72f)
        for (yy in y.toInt() until (y + hgt + 1).toInt()) for (xx in x.toInt() until (x + s + 1).toInt()) {
            val u = (xx + 0.5f - x) / s
            val v = (yy + 0.5f - y) / s
            var inside = u in 0.1f..0.9f && v in 0.55f..0.82f
            for (b in blobs) {
                val dx = u - b[0]; val dy = v - b[1]
                if (dx * dx + dy * dy <= b[2] * b[2]) inside = true
            }
            if (v > 0.83f) inside = false
            if (inside) f.set(xx, yy, if (v > 0.72f) shade else color)
        }
    }

    private fun precip(f: Frame, x: Int, y: Int, s: Int, phase: Int, c: Int, sparse: Boolean, snow: Boolean, dark: Boolean) {
        cloud(f, x.toFloat(), y.toFloat() - s * 0.08f, s.toFloat(), if (dark) STORM_CLOUD else CLOUD, heightFactor = 0.62f)
        val top = y + (s * 0.5f).toInt()
        val bottom = y + s - 1
        val span = (bottom - top + 1).coerceAtLeast(2)
        val cols = if (s < 10) 3 else if (sparse) 3 else 4
        for (i in 0 until cols) {
            val dx = x + (s * (0.22f + i * (0.6f / (cols - 1).coerceAtLeast(1)))).toInt()
            val start = ((phase * (if (snow) 1 else 2) + i * 3) % span)
            val yy = top + start
            if (snow) {
                f.set(dx, yy, c)
                if (s >= 16) { f.set(dx - 1, yy, Colors.scale(c, 0.5f)); f.set(dx + 1, yy, Colors.scale(c, 0.5f)) }
            } else {
                val len = if (s >= 16) 3 else 2
                for (k in 0 until len) {
                    val py = top + (start + k) % span
                    f.set(dx - k / 2, py, Colors.scale(c, 1f - k * 0.25f))
                }
            }
        }
    }

    private fun bolt(f: Frame, x: Int, y: Int, s: Int, phase: Int) {
        val pts = arrayOf(
            floatArrayOf(0.56f, 0.45f), floatArrayOf(0.40f, 0.72f), floatArrayOf(0.54f, 0.72f), floatArrayOf(0.42f, 0.98f),
        )
        val c = if (phase % 6 == 0) 0xFFFFFF else BOLT
        for (i in 0 until pts.size - 1) {
            f.line(
                x + (pts[i][0] * s).toInt(), y + (pts[i][1] * s).toInt(),
                x + (pts[i + 1][0] * s).toInt(), y + (pts[i + 1][1] * s).toInt(), c,
            )
        }
    }

    /** Thermometer-like colour for a temperature. */
    fun tempColor(t: Double): Int = when {
        t.isNaN() -> 0x808080
        t <= -10 -> 0x9CC8FF
        t <= 0 -> 0x6FB0FF
        t <= 10 -> 0x7FE3FF
        t <= 18 -> 0x8CFF8C
        t <= 25 -> 0xFFE066
        t <= 30 -> 0xFFA040
        else -> 0xFF5030
    }

    @Suppress("unused")
    private fun dist(x0: Float, y0: Float, x1: Float, y1: Float) = sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0))
}
