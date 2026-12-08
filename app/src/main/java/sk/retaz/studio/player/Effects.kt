package sk.retaz.studio.player

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import sk.retaz.studio.ble.FairyManager
import sk.retaz.studio.data.Prefs
import sk.retaz.studio.render.Colors
import sk.retaz.studio.weather.WeatherRepo
import java.time.LocalTime
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Colour effects driven by the phone: the whole chain gets one colour that the app changes
 * many times per second. They need the phone nearby (unlike pictures and built-in effects).
 */
enum class ColorEffect(val title: String, val description: String) {
    RAINBOW("Dúha", "Plynulo prechádza všetkými farbami"),
    FADE_FAVORITES("Prelínanie mojich farieb", "Pomaly sa prelína medzi tvojimi obľúbenými farbami"),
    RANDOM("Náhodné farby", "Skáče na náhodnú farbu"),
    BREATHE("Dýchanie", "Vybraná farba sa pomaly stmieva a rozsvecuje"),
    BLINK("Blikanie", "Vybraná farba bliká"),
    STROBE("Stroboskop", "Rýchle biele záblesky"),
    CANDLE("Sviečka / krb", "Teplé mihotanie ako plameň"),
    HEARTBEAT("Tlkot srdca", "Červený dvojitý pulz"),
    POLICE("Majáky", "Striedanie červenej a modrej"),
    STORM("Búrka", "Tmavomodrá s bleskami"),
    XMAS("Vianočné farby", "Červená, zelená a zlatá sa striedajú"),
    OCEAN("Oceán", "Vlny modrej a tyrkysovej"),
    AURORA("Polárna žiara", "Zelená a fialová sa pomaly vlnia"),
    DISCO("Disko", "Rýchle farebné zmeny"),
    SUNRISE("Východ slnka (budík)", "Za 15 minút sa rozsvieti z tmavočervenej do bielej"),
    SLEEP("Usínanie", "Za 15 minút sa stmie a potom vypne"),
    DAYLIGHT("Farba podľa času dňa", "Ráno teplá, cez deň biela, večer oranžová, v noci tlmená"),
    TEMPERATURE("Farba podľa teploty vonku", "Modrá v mraze … červená v horúčave"),
    MUSIC_PHONE("Hudba (mikrofón telefónu)", "Bliká do rytmu hudby, ktorú počuje telefón"),
}

object Effects {
    /** Current colour shown by an effect (for the in-app preview). */
    val preview = MutableStateFlow<Int?>(null)

    private data class Out(val hue: Int, val sat: Int, val value: Int)

    private var lastSent: Out? = null

    private suspend fun out(h: Float, s: Int, v: Int) {
        val o = Out(((h % 360f + 360f) % 360f).toInt(), s.coerceIn(0, 100), v.coerceIn(1, 100))
        val max = Prefs.brightness.value
        val scaled = o.copy(value = (o.value * max / 100).coerceAtLeast(1))
        preview.value = Colors.hsv(scaled.hue.toFloat(), scaled.sat / 100f, scaled.value / 100f)
        if (scaled == lastSent) return
        if (FairyManager.setColor(scaled.hue, scaled.sat, scaled.value, fast = true)) lastSent = scaled
    }

    /** 0 slow … 100 fast → multiplier. */
    private fun speedK() = 0.15f + Prefs.speed.value / 100f * 2.5f

    private fun favHues(): List<Pair<Float, Int>> {
        val favs = Prefs.favorites.value
        if (favs.size >= 2) return favs.map { Colors.hue(it) to satOf(it) }
        return listOf(0f to 100, 120f to 100, 240f to 100, 50f to 100)
    }

    fun satOf(c: Int): Int {
        val mx = maxOf(Colors.red(c), Colors.green(c), Colors.blue(c)); val mn = minOf(Colors.red(c), Colors.green(c), Colors.blue(c))
        return if (mx == 0) 0 else (mx - mn) * 100 / mx
    }

    /** Runs [effect] until the coroutine is cancelled. */
    suspend fun run(effect: ColorEffect) {
        lastSent = null
        if (effect == ColorEffect.MUSIC_PHONE) { music(); return }
        val start = System.currentTimeMillis()
        val rnd = Random(System.nanoTime())
        var t = 0f
        var last = System.currentTimeMillis()
        var randomHue = rnd.nextInt(360).toFloat()
        var nextJump = 0f
        var flash = 0
        while (currentCoroutineContext().isActive) {
            val now = System.currentTimeMillis()
            t += (now - last) / 1000f * speedK()
            last = now
            val h = Prefs.hue.value.toFloat(); val s = Prefs.sat.value
            var stepMs = 100L
            when (effect) {
                ColorEffect.RAINBOW -> out(t * 40f, 100, 100)
                ColorEffect.FADE_FAVORITES -> {
                    val list = favHues()
                    val pos = t * 0.25f
                    val i = pos.toInt() % list.size
                    val a = list[i]; val b = list[(i + 1) % list.size]
                    val f = pos - pos.toInt()
                    var d = b.first - a.first
                    if (d > 180) d -= 360; if (d < -180) d += 360
                    out(a.first + d * f, (a.second + (b.second - a.second) * f).toInt(), 100)
                }
                ColorEffect.RANDOM -> {
                    if (t >= nextJump) { randomHue = rnd.nextInt(360).toFloat(); nextJump = t + 1.5f }
                    out(randomHue, 100, 100)
                }
                ColorEffect.BREATHE -> out(h, s, (8 + 92 * (0.5 + 0.5 * sin(t * 1.6))).toInt())
                ColorEffect.BLINK -> { out(h, s, if ((t * 1.5f).toInt() % 2 == 0) 100 else 1); stepMs = 60 }
                ColorEffect.STROBE -> { out(0f, 0, if ((t * 6f).toInt() % 2 == 0) 100 else 1); stepMs = 40 }
                ColorEffect.CANDLE -> {
                    out(18f + rnd.nextFloat() * 18f, 100, 45 + rnd.nextInt(56)); stepMs = 80L + rnd.nextInt(120)
                }
                ColorEffect.HEARTBEAT -> {
                    val p = (t * 0.9f) % 1f
                    val v = when {
                        p < 0.1f -> 100; p < 0.2f -> 20; p < 0.3f -> 85; else -> 10
                    }
                    out(0f, 100, v); stepMs = 50
                }
                ColorEffect.POLICE -> { out(if ((t * 2f).toInt() % 2 == 0) 0f else 230f, 100, 100); stepMs = 60 }
                ColorEffect.STORM -> {
                    if (flash > 0) { out(220f, 5, 100); flash-- }
                    else {
                        out(230f, 100, 18)
                        if (rnd.nextInt(60) == 0) flash = 1 + rnd.nextInt(3)
                    }
                    stepMs = 70
                }
                ColorEffect.XMAS -> {
                    val cols = listOf(0f, 120f, 45f)
                    val pos = t * 0.4f
                    val i = pos.toInt() % 3
                    val f = ((pos - pos.toInt()) * 3).coerceAtMost(1f)
                    out(cols[i], 100, (30 + 70 * f).toInt())
                }
                ColorEffect.OCEAN -> out(185f + 35f * sin(t * 0.8f), 100, (55 + 45 * sin(t * 1.3f + 1)).toInt())
                ColorEffect.AURORA -> {
                    val k = 0.5f + 0.5f * sin(t * 0.5f)
                    out(130f + (280f - 130f) * k, 100, (50 + 50 * sin(t * 0.9f + 2)).toInt())
                }
                ColorEffect.DISCO -> { out(rnd.nextInt(360).toFloat(), 100, 100); stepMs = (600 - Prefs.speed.value * 5L).coerceAtLeast(120) }
                ColorEffect.SUNRISE, ColorEffect.SLEEP -> {
                    val dur = 15 * 60_000f
                    val p = ((now - start) / dur).coerceIn(0f, 1f)
                    if (effect == ColorEffect.SUNRISE) {
                        // dark red → orange → warm → white
                        out(10f + 40f * p, (100 - 90 * p * p).toInt(), (2 + 98 * p).toInt())
                    } else {
                        out(h, s, (100 * (1 - p)).toInt().coerceAtLeast(1))
                        if (p >= 1f) { FairyManager.setPower(false); preview.value = 0; return }
                    }
                    stepMs = 1000
                }
                ColorEffect.DAYLIGHT -> {
                    val m = LocalTime.now().let { it.hour * 60 + it.minute }
                    val (hh, ss, vv) = when {
                        m < 6 * 60 -> Triple(25f, 100, 8)
                        m < 9 * 60 -> Triple(35f, 70, 70)
                        m < 17 * 60 -> Triple(45f, 10, 100)
                        m < 21 * 60 -> Triple(28f, 85, 80)
                        else -> Triple(20f, 100, 30)
                    }
                    out(hh, ss, vv); stepMs = 30_000
                }
                ColorEffect.TEMPERATURE -> {
                    val w = WeatherRepo.fresh()
                    val tc = w?.tempC ?: 10.0
                    val hue = (240 - ((tc + 10) / 45.0).coerceIn(0.0, 1.0) * 240).toFloat()
                    out(hue, 100, 100); stepMs = 5 * 60_000
                }
                ColorEffect.MUSIC_PHONE -> {}
            }
            delay(stepMs)
        }
    }

    /** Light follows the loudness of the phone microphone. */
    @SuppressLint("MissingPermission")
    private suspend fun music() = withContext(Dispatchers.IO) {
        val rate = 16000
        val n = 512
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minBuf, n * 4))
        } catch (e: Exception) { return@withContext }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return@withContext }
        val pcm = ShortArray(n)
        var peak = 500.0
        var avg = 0.0
        var hue = 0f
        var lastSend = 0L
        rec.startRecording()
        try {
            while (isActive) {
                val r = rec.read(pcm, 0, n)
                if (r <= 0) continue
                var sum = 0.0
                for (i in 0 until r) sum += pcm[i].toDouble() * pcm[i]
                val rms = sqrt(sum / r)
                peak = max(peak * 0.997, rms)
                val level = (rms / peak).coerceIn(0.0, 1.0)
                val beat = rms > avg * 1.5 && rms > peak * 0.35
                avg = avg * 0.92 + rms * 0.08
                if (beat) hue = (hue + 47f) % 360f
                val now = System.currentTimeMillis()
                if (now - lastSend >= 70) {
                    lastSend = now
                    out(hue, 100, (5 + 95 * level * level).toInt())
                }
            }
        } finally {
            runCatching { rec.stop() }
            rec.release()
        }
    }
}
