package sk.retaz.studio.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import sk.retaz.studio.core.AnimStyle
import sk.retaz.studio.core.DeviceInfo
import sk.retaz.studio.core.DeviceStatus
import sk.retaz.studio.core.Fairy
import sk.retaz.studio.core.Layout
import sk.retaz.studio.core.Motion
import sk.retaz.studio.core.Quantizer
import sk.retaz.studio.core.Step
import sk.retaz.studio.core.Upload
import sk.retaz.studio.data.Prefs
import sk.retaz.studio.render.Frame
import java.time.ZonedDateTime

enum class ConnState { DISCONNECTED, CONNECTING, CONNECTED }

data class FoundDevice(val address: String, val name: String, val rssi: Int, val isFairy: Boolean)

/** What the light currently does (so brightness/speed changes know what to resend). */
enum class LightMode { NONE, COLOR, PRESET, PICTURE, ANIMATION, MUSIC }

/** Mirror of what is on the light, for the preview in the app. */
data class Shown(val frames: List<Frame>, val motion: Motion = Motion.STILL, val label: String = "")

/** Single, app-wide owner of the connection to the light. */
@SuppressLint("MissingPermission")
object FairyManager {
    private const val TAG = "FairyManager"

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var appContext: Context

    val state = MutableStateFlow(ConnState.DISCONNECTED)
    val deviceName = MutableStateFlow<String?>(null)
    val info = MutableStateFlow<DeviceInfo?>(null)
    val status = MutableStateFlow<DeviceStatus?>(null)
    val mtu = MutableStateFlow(0)
    /** Upload progress 0..1 while a picture is being sent, null otherwise. */
    val progress = MutableStateFlow<Float?>(null)
    val lastError = MutableStateFlow<String?>(null)
    val shown = MutableStateFlow<Shown?>(null)
    val mode = MutableStateFlow(LightMode.NONE)
    val power = MutableStateFlow(true)

    val scanResults = MutableStateFlow<List<FoundDevice>>(emptyList())
    val scanning = MutableStateFlow(false)
    val waiting = MutableStateFlow(false)

    lateinit var layout: StateFlow<Layout>
        private set

    @Volatile var connectionId = 0
        private set

    private var conn: FairyConnection? = null
    private var notifyJob: Job? = null
    private val sendLock = Mutex()
    @Volatile private var userDisconnect = false
    private var reconnectJob: Job? = null

    /** Last picture settings so brightness/speed changes can be applied without re-uploading. */
    private var lastMotion = Motion.STILL
    private var lastAnimStyle = AnimStyle.FLIP
    private var lastPreset = 1
    private var lastMusic: ByteArray? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        ContextCompat.registerReceiver(
            appContext, btStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        layout = combine(info, Prefs.layoutOverride, Prefs.flipX, Prefs.flipY) { i, o, fx, fy ->
            val base = Prefs.parseLayout(o) ?: Layout.from(i) ?: Layout(20, 20)
            base.copy(flipX = fx, flipY = fy)
        }.stateIn(scope, SharingStarted.Eagerly, Layout(20, 20))
    }

    private val adapter: BluetoothAdapter?
        get() = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter

    val bluetoothOn: Boolean get() = adapter?.isEnabled == true
    val connected: Boolean get() = state.value == ConnState.CONNECTED

    // ---- scanning -----------------------------------------------------------

    private fun isFairy(result: ScanResult, name: String?): Boolean {
        if (name?.startsWith(Fairy.NAME_PREFIX, true) == true) return true
        return result.scanRecord?.serviceUuids?.any {
            val s = it.uuid.toString().lowercase()
            s.startsWith("49535343-") && s.endsWith("-9fafd205e455")
        } == true
    }

    private val scanCb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val name = result.scanRecord?.deviceName ?: result.device.name
            val fairy = isFairy(result, name)
            if (name == null && !fairy) return
            val found = FoundDevice(result.device.address, name ?: "Hello Fairy", result.rssi, fairy)
            val list = scanResults.value.filter { it.address != found.address } + found
            scanResults.value = list.sortedWith(compareByDescending<FoundDevice> { it.isFairy }.thenByDescending { it.rssi })
        }
    }

    fun startScan(durationMs: Long = 12_000) {
        val sc = adapter?.bluetoothLeScanner ?: run { lastError.value = "Bluetooth je vypnutý"; return }
        scanResults.value = emptyList()
        scanning.value = true
        try {
            sc.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scanCb)
        } catch (e: Exception) {
            lastError.value = "Hľadanie zlyhalo: ${e.message}"; scanning.value = false; return
        }
        scope.launch { delay(durationMs); stopScan() }
    }

    fun stopScan() {
        if (!scanning.value) return
        scanning.value = false
        try { adapter?.bluetoothLeScanner?.stopScan(scanCb) } catch (_: Exception) {}
    }

    // ---- connection ---------------------------------------------------------

    fun connectAsync(address: String, name: String?) = scope.launch { connect(address, name) }

    suspend fun connect(address: String, name: String?): Boolean {
        stopScan()
        if (state.value == ConnState.CONNECTING) return false
        if (reconnectJob?.isActive == true) { reconnectJob?.cancel(); waiting.value = false; delay(300) }
        userDisconnect = false
        conn?.close(); conn = null
        state.value = ConnState.CONNECTING
        deviceName.value = name ?: address
        lastError.value = null
        val ad = adapter
        if (ad == null || !ad.isEnabled) {
            lastError.value = "Zapni Bluetooth"; state.value = ConnState.DISCONNECTED; return false
        }
        val device = runCatching { ad.getRemoteDevice(address) }.getOrNull()
        if (device == null) { state.value = ConnState.DISCONNECTED; return false }
        val c = FairyConnection(appContext, device) { onLinkLost() }
        if (!c.connect()) {
            state.value = ConnState.DISCONNECTED
            lastError.value = "Nepodarilo sa pripojiť. Je reťaz zapnutá a aplikácia Hello Fairy zatvorená?"
            return false
        }
        finishConnect(c, address, name)
        return true
    }

    private suspend fun finishConnect(c: FairyConnection, address: String, name: String?) {
        conn = c
        waiting.value = false
        mtu.value = c.currentMtu
        notifyJob?.cancel()
        notifyJob = scope.launch {
            c.notifications.collect { data ->
                Log.d(TAG, "notify ${data.joinToString(" ") { "%02x".format(it) }}")
                DeviceInfo.parse(data)?.let { info.value = it }
                DeviceStatus.parse(data)?.let { st ->
                    status.value = st
                    power.value = st.power
                }
            }
        }
        Prefs.setDevice(address, name ?: deviceName.value)
        connectionId++
        state.value = ConnState.CONNECTED
        delay(200)
        c.write(Fairy.info())
        delay(300)
        c.write(Fairy.status())
        delay(150)
        val now = ZonedDateTime.now()
        c.write(Fairy.clockSync(now.toEpochSecond(), now.offset.totalSeconds / 60))
        if (c.currentMtu in 1..244) {
            lastError.value = "Telefón dohodol malý prenos (MTU ${c.currentMtu}). Obrázky sa nemusia preniesť."
        }
    }

    private fun onLinkLost() {
        Log.w(TAG, "link lost")
        state.value = ConnState.DISCONNECTED
        conn = null
        if (!userDisconnect) scheduleReconnect()
    }

    /** Waits in the background until the light is in range again and connects automatically. */
    fun scheduleReconnect() {
        if (reconnectJob?.isActive == true) return
        val addr = Prefs.lastAddress.value ?: return
        if (!Prefs.autoConnect.value) return
        userDisconnect = false
        reconnectJob = scope.launch {
            while (state.value != ConnState.CONNECTED && !userDisconnect) {
                val ad = adapter
                if (ad == null || !ad.isEnabled) { waiting.value = false; delay(5_000); continue }
                if (state.value == ConnState.CONNECTING) { delay(1_000); continue }
                val device = runCatching { ad.getRemoteDevice(addr) }.getOrNull() ?: return@launch
                waiting.value = true
                val c = FairyConnection(appContext, device) { onLinkLost() }
                val ok = withTimeoutOrNull(5 * 60_000L) { c.connect(background = true) } ?: false
                if (!ok) { c.close(); delay(1_000); continue }
                state.value = ConnState.CONNECTING
                deviceName.value = Prefs.lastName.value ?: addr
                finishConnect(c, addr, Prefs.lastName.value)
            }
            waiting.value = false
        }
    }

    fun startWatching() {
        if (!Prefs.autoConnect.value || Prefs.lastAddress.value == null) return
        if (state.value == ConnState.DISCONNECTED) scheduleReconnect()
    }

    suspend fun ensureConnected(): Boolean {
        if (connected) return true
        val addr = Prefs.lastAddress.value ?: return false
        if (reconnectJob?.isActive == true || state.value == ConnState.CONNECTING) {
            withTimeoutOrNull(15_000) { while (state.value != ConnState.CONNECTED) delay(300) }
            return connected
        }
        if (connect(addr, Prefs.lastName.value)) return true
        scheduleReconnect()
        return false
    }

    fun disconnect() {
        userDisconnect = true
        reconnectJob?.cancel()
        waiting.value = false
        notifyJob?.cancel()
        conn?.close(); conn = null
        state.value = ConnState.DISCONNECTED
    }

    private val btStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_ON) {
                if (Prefs.lastAddress.value != null && !userDisconnect && state.value == ConnState.DISCONNECTED) {
                    reconnectJob?.cancel()
                    scope.launch { delay(1_500); scheduleReconnect() }
                }
            }
        }
    }

    // ---- sending ------------------------------------------------------------

    /** Sends one command (waits for any running picture upload). */
    suspend fun send(bytes: ByteArray): Boolean = sendLock.withLock {
        val c = conn ?: return false
        c.write(bytes)
    }

    /**
     * For fast app-driven effects: drops the command if something else is being sent,
     * so effects never queue up behind a picture upload.
     */
    suspend fun sendIfIdle(bytes: ByteArray): Boolean {
        if (!sendLock.tryLock()) return false
        try {
            val c = conn ?: return false
            return c.write(bytes)
        } finally {
            sendLock.unlock()
        }
    }

    fun sendAsync(bytes: ByteArray) = scope.launch { send(bytes) }

    /** Runs an upload sequence; reports progress. */
    suspend fun run(steps: List<Step>): Boolean = sendLock.withLock {
        val c = conn ?: return false
        progress.value = 0f
        try {
            steps.forEachIndexed { i, s ->
                if (!c.write(s.bytes)) {
                    lastError.value = "Prenos sa prerušil (${s.label})"
                    return false
                }
                progress.value = (i + 1) / steps.size.toFloat()
                if (s.delayAfterMs > 0) delay(s.delayAfterMs)
            }
            true
        } finally {
            progress.value = null
        }
    }

    // ---- high level ---------------------------------------------------------

    private val isString get() = layout.value.isString
    private val hMode get() = info.value?.ledCount == 600 || info.value?.model?.contains("M181", true) == true

    suspend fun setPower(on: Boolean): Boolean {
        power.value = on
        return send(Fairy.power(on))
    }

    /** Solid colour of the whole chain (hue 0–359, sat 0–100). */
    suspend fun setColor(hue: Int, sat: Int, brightness: Int = Prefs.brightness.value, fast: Boolean = false): Boolean {
        mode.value = LightMode.COLOR
        val cmd = Fairy.color(hue, sat * 10, brightness * 10)
        return if (fast) sendIfIdle(cmd) else send(cmd)
    }

    suspend fun setPreset(n: Int): Boolean {
        lastPreset = n
        mode.value = LightMode.PRESET
        shown.value = null
        val ok = send(Fairy.scene(n, Prefs.brightness.value * 10))
        delay(60)
        send(Fairy.speed(Prefs.speed.value))
        return ok
    }

    suspend fun setMusic(cmd: ByteArray): Boolean {
        lastMusic = cmd
        mode.value = LightMode.MUSIC
        shown.value = null
        return send(cmd)
    }

    /** Uploads a still picture which the light then moves by itself. */
    suspend fun showPicture(frame: Frame, motion: Motion, label: String): Boolean {
        val l = layout.value
        val f = fit(frame, l)
        val colors = Quantizer.quantize(f, l)
        val steps = Upload.still(colors, l.cols, l.rows, motion, Prefs.brightness.value, Prefs.speed.value, Prefs.pacingValue(), hMode, l.isString)
        val ok = run(steps)
        if (ok) {
            lastMotion = motion; mode.value = LightMode.PICTURE; power.value = true
            shown.value = Shown(listOf(Quantizer.simulate(f)), motion, label)
        }
        return ok
    }

    /** Uploads a 2-picture animation the light plays by itself. */
    suspend fun showAnimation(frames: List<Frame>, style: AnimStyle, label: String): Boolean {
        if (frames.size < 2) return showPicture(frames.first(), Motion.STILL, label)
        val l = layout.value
        val fs = frames.take(2).map { fit(it, l) }
        val steps = Upload.animation(fs.map { Quantizer.quantize(it, l) }, l.cols, l.rows, style, Prefs.brightness.value, Prefs.speed.value, Prefs.pacingValue())
        val ok = run(steps)
        if (ok) {
            lastAnimStyle = style; mode.value = LightMode.ANIMATION; power.value = true
            shown.value = Shown(fs.map { Quantizer.simulate(it) }, Motion.STILL, label)
        }
        return ok
    }

    /** Changes how the current picture moves without uploading it again. */
    suspend fun changeMotion(motion: Motion): Boolean {
        lastMotion = motion
        shown.value = shown.value?.copy(motion = motion)
        return send(Upload.playback(motion, Prefs.brightness.value, Prefs.speed.value, isString))
    }

    /** Applies brightness to whatever the light shows right now. */
    suspend fun applyBrightness() {
        val b = Prefs.brightness.value
        when (mode.value) {
            LightMode.COLOR, LightMode.NONE -> setColor(Prefs.hue.value, Prefs.sat.value, b, fast = true)
            LightMode.PRESET -> sendIfIdle(Fairy.scene(lastPreset, b * 10))
            LightMode.PICTURE -> sendIfIdle(Upload.playback(lastMotion, b, Prefs.speed.value, isString))
            LightMode.ANIMATION -> Upload.animPlayback(lastAnimStyle, b, Prefs.speed.value).forEach { sendIfIdle(it); delay(40) }
            LightMode.MUSIC -> {}
        }
    }

    suspend fun applySpeed() {
        val s = Prefs.speed.value
        when (mode.value) {
            LightMode.PRESET -> sendIfIdle(Fairy.speed(s))
            LightMode.PICTURE -> sendIfIdle(Upload.playback(lastMotion, Prefs.brightness.value, s, isString))
            LightMode.ANIMATION -> Upload.animPlayback(lastAnimStyle, Prefs.brightness.value, s).forEach { sendIfIdle(it); delay(40) }
            else -> {}
        }
    }

    suspend fun countdownOff(minutes: Int): Boolean = send(Fairy.countdown(minutes * 60, false))

    suspend fun syncClock(): Boolean {
        val now = ZonedDateTime.now()
        return send(Fairy.clockSync(now.toEpochSecond(), now.offset.totalSeconds / 60))
    }

    suspend fun requestStatus() = send(Fairy.status())

    /** Pictures are always drawn at the light's size; anything else is scaled. */
    private fun fit(f: Frame, l: Layout): Frame {
        if (f.w == l.cols && f.h == l.rows) return f
        val out = Frame(l.cols, l.rows)
        for (y in 0 until l.rows) for (x in 0 until l.cols) out.px[y * l.cols + x] = f[x * f.w / l.cols, y * f.h / l.rows]
        return out
    }
}
