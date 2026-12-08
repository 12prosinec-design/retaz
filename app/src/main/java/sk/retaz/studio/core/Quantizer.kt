package sk.retaz.studio.core

import sk.retaz.studio.render.Colors
import sk.retaz.studio.render.Frame

/**
 * The light can show per pixel only: a fully saturated hue (0–179 = hue / 2), white, or off.
 * There is no per-pixel brightness, so dark colours become "off" and greys become white.
 */
object Quantizer {
    /** Pixels darker than this (0–255 of the brightest channel) are switched off. */
    var darkThreshold = 60

    fun byteOf(c: Int): Int {
        val r = Colors.red(c); val g = Colors.green(c); val b = Colors.blue(c)
        val mx = maxOf(r, g, b); val mn = minOf(r, g, b)
        if (mx < darkThreshold) return Fairy.COLOR_OFF
        val sat = if (mx == 0) 0f else (mx - mn) / mx.toFloat()
        if (sat < 0.28f) return Fairy.COLOR_WHITE
        val h = Colors.hue(c)
        return (Math.round(h / 2f) % Fairy.HUE_MAX)
    }

    /** How a colour byte looks on the light (for previews). */
    fun preview(b: Int): Int = when (b) {
        Fairy.COLOR_OFF -> 0x000000
        Fairy.COLOR_WHITE -> 0xFFFFFF
        else -> Colors.hsv(b * 2f, 1f, 1f)
    }

    /** Row-major colour bytes of [f] after applying the hanging orientation. */
    fun quantize(f: Frame, layout: Layout): ByteArray {
        val o = layout.orient(f)
        return ByteArray(o.w * o.h) { byteOf(o.px[it]).toByte() }
    }

    /** What the light will really show – used by all previews. */
    fun simulate(f: Frame): Frame {
        val out = Frame(f.w, f.h)
        for (i in f.px.indices) out.px[i] = preview(byteOf(f.px[i]))
        return out
    }
}

/** Size and orientation of the light. Pictures are always drawn [cols] x [rows]. */
data class Layout(
    val cols: Int = 20,
    val rows: Int = 20,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
) {
    val isString get() = rows == 1
    val count get() = cols * rows

    fun orient(f: Frame): Frame {
        if (!flipX && !flipY) return f
        val out = Frame(f.w, f.h)
        for (y in 0 until f.h) for (x in 0 until f.w) {
            out.px[y * f.w + x] = f[if (flipX) f.w - 1 - x else x, if (flipY) f.h - 1 - y else y]
        }
        return out
    }

    companion object {
        /** Best guess from what the light reports. */
        fun from(info: DeviceInfo?): Layout? {
            info ?: return null
            if (info.columns in 2..64 && info.rows in 2..64) return Layout(info.columns, info.rows)
            return when (info.ledCount) {
                400 -> Layout(20, 20)
                600 -> Layout(30, 20)
                in 1..400 -> Layout(info.ledCount, 1)
                else -> null
            }
        }

        val PRESETS = listOf(
            "Záves 20 × 20 (400 LED)" to Layout(20, 20),
            "Záves 30 × 20 (600 LED)" to Layout(30, 20),
            "Záves 10 × 20 (200 LED)" to Layout(10, 20),
            "Reťaz 100 LED" to Layout(100, 1),
            "Reťaz 200 LED" to Layout(200, 1),
        )
    }
}
