package sk.retaz.studio.core

/**
 * Bluetooth protocol of "Hello Fairy" lights (strings and curtains).
 *
 * Every command is `AA TYPE LEN payload… SUM`, SUM = low byte of the sum of all previous bytes.
 * Multi-byte values are big-endian. Pure Kotlin, so it can be unit-tested.
 *
 * Based on the community reverse-engineering work in nzrutman/hello_fairy_ble,
 * rvanderp3/vanderlights and the ESPHome fairy.yaml.
 */
object Fairy {
    const val SERVICE_UUID = "49535343-fe7d-4ae5-8fa9-9fafd205e455"
    const val WRITE_UUID = "49535343-8841-43f4-a8d4-ecbe34729bb3"
    const val NOTIFY_UUID = "49535343-1e4d-4bd9-ba61-23c647249616"
    const val CCCD_UUID = "00002902-0000-1000-8000-00805f9b34fb"
    const val NAME_PREFIX = "Hello Fairy"

    /** Max pixel entries in one DA packet (3 + 1 + 79*3 + 1 = 242 bytes). */
    const val PIXELS_PER_PACKET = 79

    const val COLOR_OFF = 0xFE
    const val COLOR_WHITE = 0xFF
    const val HUE_MAX = 180

    fun packet(type: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        require(payload.size <= 255)
        val out = ByteArray(payload.size + 4)
        out[0] = 0xAA.toByte(); out[1] = type.toByte(); out[2] = payload.size.toByte()
        System.arraycopy(payload, 0, out, 3, payload.size)
        var sum = 0
        for (i in 0 until out.size - 1) sum += out[i].toInt() and 0xFF
        out[out.size - 1] = sum.toByte()
        return out
    }

    fun packet(type: Int, vararg payload: Int): ByteArray = packet(type, ByteArray(payload.size) { payload[it].toByte() })

    fun checksumOk(p: ByteArray): Boolean {
        if (p.size < 4 || (p[0].toInt() and 0xFF) != 0xAA) return false
        var sum = 0
        for (i in 0 until p.size - 1) sum += p[i].toInt() and 0xFF
        return (sum and 0xFF) == (p.last().toInt() and 0xFF)
    }

    private fun be16(v: Int) = intArrayOf((v shr 8) and 0xFF, v and 0xFF)

    fun info() = packet(0x00)
    fun status() = packet(0x01)
    fun power(on: Boolean) = packet(0x02, if (on) 1 else 0)

    /** Solid colour. [hue] 0–359, [sat] and [value] 0–1000. */
    fun color(hue: Int, sat: Int, value: Int): ByteArray {
        val h = ((hue % 360) + 360) % 360
        val s = sat.coerceIn(0, 1000)
        val v = value.coerceIn(10, 1000)
        return packet(0x03, 1, *be16(h), *be16(s), *be16(v))
    }

    /** Built-in effect [n] (1…~130, depends on model) at brightness [value] 0–1000. */
    fun scene(n: Int, value: Int): ByteArray = packet(0x03, 2, n.coerceIn(1, 255), *be16(value.coerceIn(10, 1000)))

    /** Speed of built-in effects 0–100. */
    fun speed(speed: Int) = packet(0x0C, speed.coerceIn(0, 100))

    /**
     * Music mode using the light's own microphone. [mode] 1–4, [sensitivity] 1–100,
     * [brightness] and [saturation] in %, [hue] 0–360.
     */
    fun music(mode: Int, sensitivity: Int, brightness: Int, hue: Int, saturation: Int, autoColor: Boolean): ByteArray {
        val m = mode.coerceIn(1, 4)
        val auto = autoColor || m == 1
        return packet(
            0x03, 3, (m shl 4) or (if (auto) 1 else 0), sensitivity.coerceIn(1, 100),
            *be16(brightness.coerceIn(1, 100) * 10), *be16(hue.coerceIn(0, 360)), *be16(saturation.coerceIn(0, 100) * 10),
        )
    }

    /** Sets the light's clock: UTC seconds + offset from UTC in minutes. */
    fun clockSync(epochSeconds: Long, offsetMinutes: Int): ByteArray {
        val s = epochSeconds
        val off = kotlin.math.abs(offsetMinutes)
        return packet(
            0x05, ((s shr 24) and 0xFF).toInt(), ((s shr 16) and 0xFF).toInt(), ((s shr 8) and 0xFF).toInt(), (s and 0xFF).toInt(),
            if (offsetMinutes < 0) 0 else 1, *be16(off),
        )
    }

    /** Power countdown on the light itself: after [seconds] switch to [targetOn]. 0 cancels. */
    fun countdown(seconds: Int, targetOn: Boolean): ByteArray {
        val s = seconds.coerceIn(0, 86_400)
        return packet(0x04, (s shr 24) and 0xFF, (s shr 16) and 0xFF, (s shr 8) and 0xFF, s and 0xFF, if (targetOn) 1 else 0)
    }

    // ---------------------------------------------------------------- DIY pictures

    /** D0 picture settings: [motion], [brightness] 0–100, [speed] 0–100, [action]. */
    fun picture(motion: Int, brightness: Int, speed: Int, action: Int) =
        packet(0xD0, motion, brightness.coerceIn(0, 100), speed.coerceIn(0, 100), action)

    const val ACT_EDIT = 0
    const val ACT_SHOW = 1
    const val ACT_PLAY_ANIM = 2
    const val ACT_NEW = 3
    const val ACT_SAVE = 4
    const val ACT_HMODE = 6
    const val ACT_NEW_ANIM = 7

    /** D7 frame bookkeeping: state 0 begin, 2 end. */
    fun slot(frame: Int, state: Int) = packet(0xD7, frame, state)

    /** DC animation style: 0 flip (blink), 1 cross-fade (breathe). */
    fun animStyle(style: Int) = packet(0xDC, style)

    /** DA packets with pixel entries (led index, colour byte) for [frameNo]. */
    fun pixelPackets(frameNo: Int, entries: List<Pair<Int, Int>>): List<ByteArray> =
        entries.chunked(PIXELS_PER_PACKET).map { chunk ->
            val payload = ByteArray(1 + chunk.size * 3)
            payload[0] = frameNo.toByte()
            chunk.forEachIndexed { i, (idx, c) ->
                payload[1 + i * 3] = (idx shr 8).toByte()
                payload[2 + i * 3] = idx.toByte()
                payload[3 + i * 3] = c.toByte()
            }
            packet(0xDA, payload)
        }
}

/** How a picture moves on the light (D0 "direction"). Works without the phone. */
enum class Motion(val code: Int, val title: String, val stringCode: Int) {
    STILL(0, "Stojí", 0),
    UP(1, "Hore", 4),
    DOWN(2, "Dole", 3),
    LEFT(3, "Doľava", 3),
    RIGHT(4, "Doprava", 4),
    BLINK(5, "Bliká", 5),
    BREATHE(6, "Dýcha (stmieva sa)", 6),
    LOOP_UP(7, "Dookola hore", 4),
    LOOP_DOWN(8, "Dookola dole", 3),
    LOOP_LEFT(9, "Dookola doľava", 3),
    LOOP_RIGHT(10, "Dookola doprava", 4);

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: STILL
    }
}

/** How a multi-picture animation is played by the light. */
enum class AnimStyle(val code: Int, val title: String) { FLIP(0, "Prepínanie"), FADE(1, "Prelínanie") }

/** What the light told us about itself. */
data class DeviceInfo(
    val firmware: String,
    val model: String,
    val ledCount: Int,
    val columns: Int,
    val rows: Int,
    val diyType: Int,
) {
    val isCurtain get() = rows > 1 && columns > 1

    companion object {
        fun parse(p: ByteArray): DeviceInfo? {
            if (p.size < 31 || (p[1].toInt() and 0xFF) != 0x00 || !Fairy.checksumOk(p)) return null
            val d = p.copyOfRange(3, p.size - 1)
            fun u(i: Int) = d[i].toInt() and 0xFF
            val fw = String(d, 0, 5, Charsets.US_ASCII).trim { it <= ' ' }
            val modelBytes = d.copyOfRange(5, 20)
            val end = modelBytes.indexOf(0).let { if (it < 0) modelBytes.size else it }
            val model = String(modelBytes, 0, end, Charsets.US_ASCII).trim()
            return DeviceInfo(fw, model, (u(20) shl 8) or u(21), u(22), u(24), u(26))
        }
    }
}

/** Current state reported by the light. */
data class DeviceStatus(
    val power: Boolean,
    val mode: Int,
    val hue: Int = 0,
    val sat: Int = 1000,
    val value: Int = 1000,
    val scene: Int = 0,
    val countdownSec: Int = 0,
) {
    companion object {
        fun parse(p: ByteArray): DeviceStatus? {
            if (p.size < 9 || (p[1].toInt() and 0xFF) != 0x01 || !Fairy.checksumOk(p)) return null
            val d = p.copyOfRange(3, p.size - 1)
            if (d.size < 5) return null
            fun u(i: Int) = if (i < d.size) d[i].toInt() and 0xFF else 0
            fun u16(i: Int) = (u(i) shl 8) or u(i + 1)
            val power = u(3)
            if (power !in 0..1) return null
            val mode = u(4)
            val cd = (u(0) shl 16) or (u(1) shl 8) or u(2)
            return when (mode) {
                1 -> DeviceStatus(power == 1, 1, hue = u16(5), sat = u16(7), value = u16(9), countdownSec = cd)
                2 -> DeviceStatus(power == 1, 2, scene = u(5), value = u16(6), countdownSec = cd)
                else -> DeviceStatus(power == 1, mode, countdownSec = cd)
            }
        }
    }
}

/** One write plus the pause after it. */
data class Step(val bytes: ByteArray, val delayAfterMs: Long, val label: String = "")

/** Pacing of picture uploads. Safe = the values verified on real curtains. */
data class Pacing(val betweenPixelPacketsMs: Long, val beforeCommitMs: Long, val betweenCommandsMs: Long) {
    companion object {
        val SAFE = Pacing(300, 1200, 40)
        val FAST = Pacing(90, 500, 30)
        val TURBO = Pacing(50, 250, 25)
    }
}

/** Builds complete upload sequences for pictures and animations. */
object Upload {
    /** Device LED index for the picture pixel x,y (column-major, `x * rows + y`). */
    fun ledIndex(x: Int, y: Int, rows: Int) = x * rows + y

    private fun entries(colors: ByteArray, cols: Int, rows: Int): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>(cols * rows)
        for (x in 0 until cols) for (y in 0 until rows) {
            out += ledIndex(x, y, rows) to (colors[y * cols + x].toInt() and 0xFF)
        }
        return out
    }

    /**
     * Still picture that then moves according to [motion]. [colors] are row-major colour bytes
     * (see [Quantizer]). [hMode] adds the "H-mode" command needed by some 600-LED curtains.
     */
    fun still(
        colors: ByteArray, cols: Int, rows: Int, motion: Motion, brightness: Int, speed: Int,
        pacing: Pacing = Pacing.SAFE, hMode: Boolean = false, isString: Boolean = false,
    ): List<Step> {
        val m = if (isString) motion.stringCode else motion.code
        val c = pacing.betweenCommandsMs
        val steps = ArrayList<Step>()
        if (hMode) steps += Step(Fairy.picture(m, brightness, speed, Fairy.ACT_HMODE), c, "H-mode")
        steps += Step(Fairy.picture(0, 100, 100, Fairy.ACT_NEW), c, "nový obrázok")
        steps += Step(Fairy.picture(0, 100, 100, Fairy.ACT_EDIT), c + 100, "úprava")
        val pk = Fairy.pixelPackets(1, entries(colors, cols, rows))
        pk.forEachIndexed { i, p ->
            steps += Step(p, if (i == pk.lastIndex) pacing.beforeCommitMs else pacing.betweenPixelPacketsMs, "body ${i + 1}/${pk.size}")
        }
        steps += Step(Fairy.picture(m, brightness, speed, Fairy.ACT_SAVE), c, "uloženie")
        steps += Step(Fairy.picture(m, brightness, speed, Fairy.ACT_SHOW), c, "zobrazenie")
        return steps
    }

    /** Multi-picture animation played by the light itself (2 pictures are the verified case). */
    fun animation(
        frames: List<ByteArray>, cols: Int, rows: Int, style: AnimStyle, brightness: Int, speed: Int,
        pacing: Pacing = Pacing.SAFE,
    ): List<Step> {
        require(frames.size >= 2)
        val c = pacing.betweenCommandsMs
        val dir = style.code
        val steps = ArrayList<Step>()
        steps += Step(Fairy.picture(5, 100, 100, Fairy.ACT_NEW_ANIM), c, "nová animácia")
        frames.forEachIndexed { i, colors ->
            val n = i + 1
            steps += Step(Fairy.slot(n, 0), c, "snímka $n")
            if (n == 1) steps += Step(Fairy.picture(5, 100, 100, Fairy.ACT_EDIT), 250, "úprava")
            val pk = Fairy.pixelPackets(n, entries(colors, cols, rows))
            pk.forEachIndexed { j, p ->
                val wait = if (j == pk.lastIndex) maxOf(pacing.betweenPixelPacketsMs, 300) else pacing.betweenPixelPacketsMs
                steps += Step(p, wait, "snímka $n: ${j + 1}/${pk.size}")
            }
            steps += Step(Fairy.slot(n, 2), c, "koniec snímky $n")
        }
        steps += Step(Fairy.picture(dir, brightness, speed, Fairy.ACT_PLAY_ANIM), c, "spustenie")
        steps += Step(Fairy.animStyle(dir), 200, "štýl")
        return steps
    }

    /** Only changes how the already uploaded picture moves (no re-upload). */
    fun playback(motion: Motion, brightness: Int, speed: Int, isString: Boolean = false) =
        Fairy.picture(if (isString) motion.stringCode else motion.code, brightness, speed, Fairy.ACT_SHOW)

    fun animPlayback(style: AnimStyle, brightness: Int, speed: Int) = listOf(
        Fairy.picture(style.code, brightness, speed, Fairy.ACT_PLAY_ANIM),
        Fairy.animStyle(style.code),
    )
}
