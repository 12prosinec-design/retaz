package sk.retaz.studio.player

import android.content.Context
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import sk.retaz.studio.ble.FairyManager
import sk.retaz.studio.core.Motion
import sk.retaz.studio.data.ItemKind
import sk.retaz.studio.data.Prefs
import sk.retaz.studio.data.ShowItem
import sk.retaz.studio.render.Colors
import sk.retaz.studio.render.Frame
import sk.retaz.studio.render.Imaging
import sk.retaz.studio.scenes.Delivery
import sk.retaz.studio.scenes.Scene
import sk.retaz.studio.scenes.SceneContext
import sk.retaz.studio.scenes.Scenes
import sk.retaz.studio.weather.WeatherRepo
import java.time.LocalDateTime

/**
 * Plays one [ShowItem] or a playlist. Pictures and built-in effects need the phone only for the
 * upload; colour effects, clocks, weather and long texts keep running in the phone.
 */
object Player {
    val current = MutableStateFlow<ShowItem?>(null)
    val playlistRunning = MutableStateFlow(false)
    /** Human readable status (e.g. "Posielam obrázok…"). */
    val status = MutableStateFlow<String?>(null)

    /** Kitchen timer: end time and total length. */
    val timerEnd = MutableStateFlow(0L)
    private var timerTotalSec = 0L

    private var job: Job? = null
    private var appContext: Context? = null
    private val scope get() = FairyManager.scope

    fun init(context: Context) { appContext = context.applicationContext }

    val running: Boolean get() = job?.isActive == true

    fun play(item: ShowItem, context: Context? = null) {
        context?.let { appContext = it.applicationContext }
        stopJob()
        playlistRunning.value = false
        current.value = item
        Prefs.setLastShow(item)
        startService()
        job = scope.launch { playLoop(item, untilMs = Long.MAX_VALUE) }
    }

    fun playPlaylist(context: Context? = null) {
        context?.let { appContext = it.applicationContext }
        val items = Prefs.playlist.value
        if (items.isEmpty()) return
        stopJob()
        playlistRunning.value = true
        startService()
        job = scope.launch {
            var order = items
            while (true) {
                if (Prefs.shuffle.value) order = order.shuffled()
                for (it in order) {
                    current.value = it
                    val end = System.currentTimeMillis() + it.durationSec * 1000L
                    playLoop(it, untilMs = end)
                    // an item that could not be shown must not make the loop spin
                    val left = end - System.currentTimeMillis()
                    if (left > 0) delay(minOf(left, 3000L))
                }
                order = Prefs.playlist.value.ifEmpty { return@launch }
            }
        }
    }

    fun stop() {
        stopJob()
        playlistRunning.value = false
        current.value = null
        status.value = null
        Effects.preview.value = null
    }

    private fun stopJob() {
        job?.cancel(); job = null
    }

    fun startTimer(minutes: Int, context: Context? = null) {
        timerTotalSec = minutes * 60L
        timerEnd.value = System.currentTimeMillis() + timerTotalSec * 1000
        play(ShowItem(ItemKind.SCENE, "Minútka $minutes min", sceneId = "timer"), context)
    }

    /** Resumes what was shown before the app was closed. */
    fun resume(context: Context): Boolean {
        val last = Prefs.lastShow.value ?: return false
        if (!Prefs.resumeOnStart.value) return false
        // pictures stay in the light by themselves – only phone-driven content has to be restarted
        val needsPhone = when (last.kind) {
            ItemKind.EFFECT -> true
            ItemKind.SCENE -> Scenes.byId(last.sceneId)?.delivery == Delivery.LIVE && last.sceneId != "timer"
            else -> false
        }
        if (!needsPhone) return false
        play(last, context)
        return true
    }

    /** Short colour flash (phone notifications), then the previous content returns. */
    fun flash(color: Int, times: Int = 3) {
        val resume = current.value
        val wasPlaylist = playlistRunning.value
        stopJob()
        job = scope.launch {
            if (!FairyManager.connected) return@launch
            val h = Colors.hue(color).toInt(); val s = Effects.satOf(color)
            repeat(times) {
                FairyManager.setColor(h, s, 100)
                delay(350)
                FairyManager.setColor(h, s, 1)
                delay(250)
            }
            FairyManager.setColor(h, s, 100)
            delay(1500)
            when {
                wasPlaylist -> playPlaylist()
                resume != null -> play(resume)
                else -> FairyManager.setColor(Prefs.hue.value, Prefs.sat.value)
            }
        }
    }

    private fun startService() {
        appContext?.let { PlayerService.start(it) }
    }

    fun contextFor(item: ShowItem, w: Int, h: Int, tick: Int): SceneContext = SceneContext(
        w = w, h = h,
        now = LocalDateTime.now(),
        weather = WeatherRepo.current.value,
        text = item.text.ifBlank { Prefs.customText.value },
        color = item.color,
        targetDate = Prefs.countdownDate.value,
        targetTitle = if (item.sceneId == "timer") timerTotalSec.toString() else Prefs.countdownTitle.value,
        timerEndMillis = timerEnd.value,
        use24h = Prefs.use24h.value,
        tick = tick,
    )

    /** Waits until the light is connected (the background reconnect brings it back). */
    private suspend fun awaitConnection() {
        if (FairyManager.connected) return
        status.value = "Čakám na reťaz…"
        FairyManager.ensureConnected()
        while (!FairyManager.connected) delay(1000)
        status.value = null
    }

    private suspend fun playLoop(item: ShowItem, untilMs: Long) {
        awaitConnection()
        when (item.kind) {
            ItemKind.COLOR -> {
                val h = Colors.hue(item.color).toInt(); val s = Effects.satOf(item.color)
                Prefs.setColor(h, s)
                FairyManager.setColor(h, s)
                Effects.preview.value = null
                idleUntil(untilMs) { FairyManager.setColor(h, s) }
            }
            ItemKind.PRESET -> {
                Effects.preview.value = null
                FairyManager.setPreset(item.preset)
                idleUntil(untilMs) { FairyManager.setPreset(item.preset) }
            }
            ItemKind.EFFECT -> {
                val effect = runCatching { ColorEffect.valueOf(item.effect) }.getOrDefault(ColorEffect.RAINBOW)
                FairyManager.shown.value = null
                val ej = scope.launch { Effects.run(effect) }
                try { waitUntil(untilMs) } finally { ej.cancel() }
            }
            ItemKind.IMAGE -> {
                val l = FairyManager.layout.value
                val frames = Imaging.loadSaved(item.imagePath, l.cols, l.rows).map { it.frame }
                if (frames.isEmpty()) { status.value = "Obrázok sa nenašiel"; return }
                showFrames(frames, item, untilMs)
            }
            ItemKind.SCENE -> {
                val scene = Scenes.byId(item.sceneId) ?: return
                playScene(scene, item, untilMs)
            }
        }
    }

    private suspend fun playScene(scene: Scene, item: ShowItem, untilMs: Long) {
        val l = FairyManager.layout.value
        val motion = item.motion?.let { Motion.of(it) } ?: scene.motion
        when (scene.delivery) {
            Delivery.STILL -> {
                val f = scene.render(contextFor(item, l.cols, l.rows, 0), 0)
                upload { FairyManager.showPicture(f, motion, item.title) }
                idleUntil(untilMs) { FairyManager.showPicture(f, motion, item.title) }
            }
            Delivery.FLIP -> {
                val ctx = contextFor(item, l.cols, l.rows, 0)
                val frames = (0 until scene.frameCount).map { scene.render(ctx, it) }
                upload { FairyManager.showAnimation(frames, scene.animStyle, item.title) }
                idleUntil(untilMs) { FairyManager.showAnimation(frames, scene.animStyle, item.title) }
            }
            Delivery.LIVE -> {
                var tick = 0
                var lastKey = ""
                var lastConn = -1
                val liveMotion = item.motion?.let { Motion.of(it) } ?: Motion.STILL
                while (System.currentTimeMillis() < untilMs) {
                    if (!FairyManager.connected) awaitConnection()
                    if (scene.usesWeather) WeatherRepo.fresh()
                    val lay = FairyManager.layout.value
                    val ctx = contextFor(item, lay.cols, lay.rows, tick)
                    val key = scene.key(ctx)
                    if (key != lastKey || lastConn != FairyManager.connectionId) {
                        val f = scene.render(ctx, 0)
                        if (upload { FairyManager.showPicture(f, liveMotion, item.title) }) {
                            lastKey = key; lastConn = FairyManager.connectionId
                        }
                    }
                    tick++
                    val wait = minOf(scene.refreshSec * 1000L, untilMs - System.currentTimeMillis())
                    if (wait > 0) delay(wait)
                }
            }
        }
    }

    /** Pictures from the gallery: 1 = still, 2 = animation in the light, more = slideshow from the phone. */
    private suspend fun showFrames(frames: List<Frame>, item: ShowItem, untilMs: Long) {
        val motion = item.motion?.let { Motion.of(it) } ?: Motion.STILL
        when {
            frames.size == 1 -> {
                upload { FairyManager.showPicture(frames[0], motion, item.title) }
                idleUntil(untilMs) { FairyManager.showPicture(frames[0], motion, item.title) }
            }
            frames.size == 2 -> {
                upload { FairyManager.showAnimation(frames, sk.retaz.studio.core.AnimStyle.FLIP, item.title) }
                idleUntil(untilMs) { FairyManager.showAnimation(frames, sk.retaz.studio.core.AnimStyle.FLIP, item.title) }
            }
            else -> {
                var i = 0
                while (System.currentTimeMillis() < untilMs) {
                    if (!FairyManager.connected) awaitConnection()
                    upload { FairyManager.showPicture(frames[i % frames.size], Motion.STILL, item.title) }
                    i++
                    delay(500)
                }
            }
        }
    }

    private suspend fun upload(block: suspend () -> Boolean): Boolean {
        status.value = "Posielam do reťaze…"
        val ok = block()
        status.value = if (ok) null else "Prenos zlyhal – skúsim znova po pripojení"
        return ok
    }

    /** Keeps the item until [untilMs]; re-sends it when the light reconnects (it may have been switched off). */
    private suspend fun idleUntil(untilMs: Long, resend: suspend () -> Boolean) {
        var conn = FairyManager.connectionId
        while (System.currentTimeMillis() < untilMs) {
            delay(minOf(2000L, (untilMs - System.currentTimeMillis()).coerceAtLeast(1)))
            if (FairyManager.connected && FairyManager.connectionId != conn) {
                conn = FairyManager.connectionId
                upload(resend)
            }
        }
    }

    private suspend fun waitUntil(untilMs: Long) {
        while (System.currentTimeMillis() < untilMs) delay(minOf(5000L, (untilMs - System.currentTimeMillis()).coerceAtLeast(1)))
    }
}
