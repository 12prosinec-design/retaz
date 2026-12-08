package sk.retaz.studio.render

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** One picture for the panel: [w] x [h] opaque 0xRRGGBB pixels. Pure Kotlin so it is unit-testable. */
class Frame(val w: Int, val h: Int) {
    val px = IntArray(w * h)

    fun inside(x: Int, y: Int) = x in 0 until w && y in 0 until h

    operator fun get(x: Int, y: Int): Int = if (inside(x, y)) px[y * w + x] else 0

    fun set(x: Int, y: Int, c: Int) {
        if (inside(x, y)) px[y * w + x] = c and 0xFFFFFF
    }

    /** Alpha-blend [c] over the existing pixel. [a] 0..1. */
    fun blend(x: Int, y: Int, c: Int, a: Float) {
        if (!inside(x, y) || a <= 0f) return
        val i = y * w + x
        px[i] = Colors.lerp(px[i], c, a.coerceAtMost(1f))
    }

    /** Additive light (saturating). */
    fun add(x: Int, y: Int, c: Int) {
        if (!inside(x, y)) return
        val i = y * w + x
        px[i] = Colors.add(px[i], c)
    }

    fun fill(c: Int) = px.fill(c and 0xFFFFFF)

    fun fillRect(x: Int, y: Int, rw: Int, rh: Int, c: Int) {
        for (yy in max(0, y) until min(h, y + rh)) for (xx in max(0, x) until min(w, x + rw)) px[yy * w + xx] = c and 0xFFFFFF
    }

    fun rect(x: Int, y: Int, rw: Int, rh: Int, c: Int) {
        hline(x, x + rw - 1, y, c); hline(x, x + rw - 1, y + rh - 1, c)
        vline(x, y, y + rh - 1, c); vline(x + rw - 1, y, y + rh - 1, c)
    }

    fun hline(x0: Int, x1: Int, y: Int, c: Int) {
        for (x in min(x0, x1)..max(x0, x1)) set(x, y, c)
    }

    fun vline(x: Int, y0: Int, y1: Int, c: Int) {
        for (y in min(y0, y1)..max(y0, y1)) set(x, y, c)
    }

    /** Bresenham line. */
    fun line(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) {
        var x = x0; var y = y0
        val dx = abs(x1 - x0); val dy = -abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1; val sy = if (y0 < y1) 1 else -1
        var err = dx + dy
        while (true) {
            set(x, y, c)
            if (x == x1 && y == y1) break
            val e2 = 2 * err
            if (e2 >= dy) { err += dy; x += sx }
            if (e2 <= dx) { err += dx; y += sy }
        }
    }

    /** Anti-aliased line (Xiaolin Wu) in float coordinates. */
    fun lineAA(x0: Float, y0: Float, x1: Float, y1: Float, c: Int) {
        val steps = max(abs(x1 - x0), abs(y1 - y0)).let { if (it < 1f) 1 else (it * 2).roundToInt() }
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            dot(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, c)
        }
    }

    /** Draw a sub-pixel dot spreading its light over the 4 neighbours. */
    fun dot(fx: Float, fy: Float, c: Int, intensity: Float = 1f) {
        val x0 = kotlin.math.floor(fx).toInt(); val y0 = kotlin.math.floor(fy).toInt()
        val ax = fx - x0; val ay = fy - y0
        blendMax(x0, y0, c, (1 - ax) * (1 - ay) * intensity)
        blendMax(x0 + 1, y0, c, ax * (1 - ay) * intensity)
        blendMax(x0, y0 + 1, c, (1 - ax) * ay * intensity)
        blendMax(x0 + 1, y0 + 1, c, ax * ay * intensity)
    }

    /** Keeps the brighter of existing pixel and the scaled colour (good for AA strokes). */
    fun blendMax(x: Int, y: Int, c: Int, a: Float) {
        if (!inside(x, y) || a <= 0.02f) return
        val i = y * w + x
        px[i] = Colors.max(px[i], Colors.scale(c, a.coerceAtMost(1f)))
    }

    fun circle(cx: Int, cy: Int, r: Int, c: Int) {
        var x = r; var y = 0; var err = 1 - r
        while (x >= y) {
            set(cx + x, cy + y, c); set(cx + y, cy + x, c); set(cx - y, cy + x, c); set(cx - x, cy + y, c)
            set(cx - x, cy - y, c); set(cx - y, cy - x, c); set(cx + y, cy - x, c); set(cx + x, cy - y, c)
            y++
            if (err < 0) err += 2 * y + 1 else { x--; err += 2 * (y - x) + 1 }
        }
    }

    fun fillCircle(cx: Float, cy: Float, r: Float, c: Int) {
        val r2 = r * r
        for (y in (cy - r).toInt() - 1..(cy + r).toInt() + 1) for (x in (cx - r).toInt() - 1..(cx + r).toInt() + 1) {
            val dx = x + 0.5f - cx; val dy = y + 0.5f - cy
            if (dx * dx + dy * dy <= r2) set(x, y, c)
        }
    }

    /** Soft round glow (radial falloff), additive. */
    fun glow(cx: Float, cy: Float, r: Float, c: Int, strength: Float = 1f) {
        for (y in (cy - r).toInt() - 1..(cy + r).toInt() + 1) for (x in (cx - r).toInt() - 1..(cx + r).toInt() + 1) {
            val d = sqrt((x + 0.5f - cx).let { it * it } + (y + 0.5f - cy).let { it * it })
            if (d < r) add(x, y, Colors.scale(c, (1 - d / r) * (1 - d / r) * strength))
        }
    }

    fun ring(cx: Float, cy: Float, r: Float, c: Int, from: Float = 0f, to: Float = 1f) {
        val steps = (r * 8).toInt().coerceAtLeast(16)
        for (i in 0..steps) {
            val t = from + (to - from) * i / steps
            val a = (t * 2 * Math.PI - Math.PI / 2)
            dot(cx + (cos(a) * r).toFloat(), cy + (sin(a) * r).toFloat(), c)
        }
    }

    fun copy(): Frame = Frame(w, h).also { System.arraycopy(px, 0, it.px, 0, px.size) }

    fun copyFrom(o: Frame) { System.arraycopy(o.px, 0, px, 0, min(px.size, o.px.size)) }

    fun dim(f: Float) { for (i in px.indices) px[i] = Colors.scale(px[i], f) }

    /** Paints [src] at x,y (black pixels of src are treated as transparent when [keyBlack]). */
    fun draw(src: Frame, x: Int, y: Int, keyBlack: Boolean = true) {
        for (yy in 0 until src.h) for (xx in 0 until src.w) {
            val c = src.px[yy * src.w + xx]
            if (!keyBlack || c != 0) set(x + xx, y + yy, c)
        }
    }

    override fun equals(other: Any?) = other is Frame && other.w == w && other.h == h && other.px.contentEquals(px)
    override fun hashCode() = px.contentHashCode() * 31 + w
}

/** One step of an animation. */
data class AnimFrame(val frame: Frame, val delayMs: Int)

object Colors {
    const val BLACK = 0x000000
    const val WHITE = 0xFFFFFF
    const val RED = 0xFF2020
    const val GREEN = 0x20FF40
    const val BLUE = 0x2060FF
    const val YELLOW = 0xFFD000
    const val ORANGE = 0xFF7A00
    const val CYAN = 0x00E5FF
    const val MAGENTA = 0xFF30C0
    const val PURPLE = 0x9040FF
    const val PINK = 0xFF6090
    const val AMBER = 0xFFA000

    fun red(c: Int) = (c shr 16) and 0xFF
    fun green(c: Int) = (c shr 8) and 0xFF
    fun blue(c: Int) = c and 0xFF
    fun rgb(rr: Int, gg: Int, bb: Int) = (rr.coerceIn(0, 255) shl 16) or (gg.coerceIn(0, 255) shl 8) or bb.coerceIn(0, 255)

    fun scale(c: Int, f: Float): Int = rgb((red(c) * f).toInt(), (green(c) * f).toInt(), (blue(c) * f).toInt())

    fun lerp(c1: Int, c2: Int, t: Float): Int = rgb(
        (red(c1) + (red(c2) - red(c1)) * t).roundToInt(),
        (green(c1) + (green(c2) - green(c1)) * t).roundToInt(),
        (blue(c1) + (blue(c2) - blue(c1)) * t).roundToInt(),
    )

    fun add(c1: Int, c2: Int) = rgb(red(c1) + red(c2), green(c1) + green(c2), blue(c1) + blue(c2))

    fun max(c1: Int, c2: Int) = rgb(
        maxOf(red(c1), red(c2)), maxOf(green(c1), green(c2)), maxOf(blue(c1), blue(c2)),
    )

    /** Perceived brightness 0..255. */
    fun luma(c: Int) = (red(c) * 299 + green(c) * 587 + blue(c) * 114) / 1000

    /** h 0..360, s,v 0..1 */
    fun hsv(h: Float, s: Float = 1f, v: Float = 1f): Int {
        val hh = ((h % 360f) + 360f) % 360f / 60f
        val i = hh.toInt()
        val f = hh - i
        val p = v * (1 - s); val q = v * (1 - s * f); val t = v * (1 - s * (1 - f))
        val (fr, fg, fb) = when (i) {
            0 -> Triple(v, t, p); 1 -> Triple(q, v, p); 2 -> Triple(p, v, t)
            3 -> Triple(p, q, v); 4 -> Triple(t, p, v); else -> Triple(v, p, q)
        }
        return rgb((fr * 255).roundToInt(), (fg * 255).roundToInt(), (fb * 255).roundToInt())
    }

    fun hue(c: Int): Float {
        val fr = red(c) / 255f; val fg = green(c) / 255f; val fb = blue(c) / 255f
        val mx = maxOf(fr, fg, fb); val mn = minOf(fr, fg, fb); val d = mx - mn
        if (d == 0f) return 0f
        val h = when (mx) {
            fr -> 60 * (((fg - fb) / d) % 6)
            fg -> 60 * ((fb - fr) / d + 2)
            else -> 60 * ((fr - fg) / d + 4)
        }
        return (h + 360) % 360
    }

    /** Multi-stop gradient, t 0..1. */
    fun gradient(t: Float, vararg stops: Int): Int {
        if (stops.size == 1) return stops[0]
        val tt = t.coerceIn(0f, 1f) * (stops.size - 1)
        val i = tt.toInt().coerceAtMost(stops.size - 2)
        return lerp(stops[i], stops[i + 1], tt - i)
    }
}
