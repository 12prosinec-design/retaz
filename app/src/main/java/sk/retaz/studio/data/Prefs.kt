package sk.retaz.studio.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import sk.retaz.studio.core.Layout
import sk.retaz.studio.core.Pacing
import java.time.LocalDate
import java.util.UUID

/** What can be shown on the light (also one step of a playlist). */
enum class ItemKind { SCENE, IMAGE, EFFECT, PRESET, COLOR }

data class ShowItem(
    val kind: ItemKind,
    val title: String,
    val id: String = UUID.randomUUID().toString(),
    val sceneId: String = "",
    /** Motion name (see core.Motion) – null = scene default. */
    val motion: String? = null,
    val text: String = "",
    val color: Int = 0xFF0000,
    val imagePath: String = "",
    val effect: String = "",
    val preset: Int = 1,
    val speed: Int = 50,
    val durationSec: Int = 60,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("kind", kind.name); put("title", title); put("id", id); put("scene", sceneId)
        if (motion != null) put("motion", motion)
        put("text", text); put("color", color); put("image", imagePath); put("effect", effect)
        put("preset", preset); put("speed", speed); put("dur", durationSec)
    }

    companion object {
        fun fromJson(o: JSONObject) = ShowItem(
            kind = runCatching { ItemKind.valueOf(o.optString("kind")) }.getOrDefault(ItemKind.SCENE),
            title = o.optString("title"),
            id = o.optString("id", UUID.randomUUID().toString()),
            sceneId = o.optString("scene"),
            motion = if (o.has("motion")) o.optString("motion") else null,
            text = o.optString("text"),
            color = o.optInt("color", 0xFF0000),
            imagePath = o.optString("image"),
            effect = o.optString("effect"),
            preset = o.optInt("preset", 1),
            speed = o.optInt("speed", 50),
            durationSec = o.optInt("dur", 60),
        )
    }
}

data class Place(val name: String, val lat: Double, val lon: Double)

/** Switch the light on/off at given times (done by the phone app). */
data class Schedule(
    val enabled: Boolean = false,
    val onMinute: Int = 17 * 60,
    val offMinute: Int = 23 * 60,
)

/** Persistent app settings exposed as flows so the UI updates automatically. */
object Prefs {
    private lateinit var sp: SharedPreferences

    val lastAddress = MutableStateFlow<String?>(null)
    val lastName = MutableStateFlow<String?>(null)
    val autoConnect = MutableStateFlow(true)
    val keepAwake = MutableStateFlow(true)
    val brightness = MutableStateFlow(80)
    val speed = MutableStateFlow(50)
    val hue = MutableStateFlow(0)
    val sat = MutableStateFlow(100)
    /** "auto" or "WxH". */
    val layoutOverride = MutableStateFlow("auto")
    val flipX = MutableStateFlow(false)
    val flipY = MutableStateFlow(false)
    val pacing = MutableStateFlow("SAFE")
    val use24h = MutableStateFlow(true)
    val place = MutableStateFlow<Place?>(null)
    val favorites = MutableStateFlow<List<Int>>(emptyList())
    val playlist = MutableStateFlow<List<ShowItem>>(emptyList())
    val shuffle = MutableStateFlow(false)
    val schedule = MutableStateFlow(Schedule())
    val countdownDate = MutableStateFlow<LocalDate?>(null)
    val countdownTitle = MutableStateFlow("")
    val notifyEnabled = MutableStateFlow(false)
    val notifyApps = MutableStateFlow<Set<String>>(emptySet())
    val notifyColor = MutableStateFlow(0x00FF20)
    val lastShow = MutableStateFlow<ShowItem?>(null)
    val resumeOnStart = MutableStateFlow(true)
    val customText = MutableStateFlow("AHOJ")

    var weatherCache: String?
        get() = sp.getString("weatherCache", null)
        set(v) { sp.edit().putString("weatherCache", v).apply() }

    fun init(context: Context) {
        sp = context.getSharedPreferences("retaz", Context.MODE_PRIVATE)
        lastAddress.value = sp.getString("addr", null)
        lastName.value = sp.getString("name", null)
        autoConnect.value = sp.getBoolean("autoconnect", true)
        keepAwake.value = sp.getBoolean("awake", true)
        brightness.value = sp.getInt("bright", 80)
        speed.value = sp.getInt("speed", 50)
        hue.value = sp.getInt("hue", 0)
        sat.value = sp.getInt("sat", 100)
        layoutOverride.value = sp.getString("layout", "auto") ?: "auto"
        flipX.value = sp.getBoolean("flipX", false)
        flipY.value = sp.getBoolean("flipY", false)
        pacing.value = sp.getString("pacing", "SAFE") ?: "SAFE"
        use24h.value = sp.getBoolean("24h", true)
        place.value = sp.getString("place", null)?.let {
            runCatching { JSONObject(it).let { o -> Place(o.getString("n"), o.getDouble("lat"), o.getDouble("lon")) } }.getOrNull()
        }
        favorites.value = sp.getString("favs", null)?.split(",")?.mapNotNull { it.toIntOrNull() } ?: emptyList()
        playlist.value = sp.getString("playlist", null)?.let {
            runCatching { JSONArray(it).let { a -> (0 until a.length()).map { i -> ShowItem.fromJson(a.getJSONObject(i)) } } }.getOrNull()
        } ?: emptyList()
        shuffle.value = sp.getBoolean("shuffle", false)
        schedule.value = Schedule(sp.getBoolean("schedOn", false), sp.getInt("schedFrom", 17 * 60), sp.getInt("schedTo", 23 * 60))
        countdownDate.value = sp.getString("cdDate", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        countdownTitle.value = sp.getString("cdTitle", "") ?: ""
        notifyEnabled.value = sp.getBoolean("notify", false)
        notifyApps.value = sp.getStringSet("notifyApps", emptySet()) ?: emptySet()
        notifyColor.value = sp.getInt("notifyColor", 0x00FF20)
        lastShow.value = sp.getString("lastShow", null)?.let { runCatching { ShowItem.fromJson(JSONObject(it)) }.getOrNull() }
        resumeOnStart.value = sp.getBoolean("resume", true)
        customText.value = sp.getString("text", "AHOJ") ?: "AHOJ"
    }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) = sp.edit().apply(block).apply()

    fun setDevice(address: String, name: String?) {
        lastAddress.value = address; lastName.value = name
        edit { putString("addr", address); putString("name", name) }
    }

    fun forgetDevice() {
        lastAddress.value = null; lastName.value = null
        edit { remove("addr"); remove("name") }
    }

    fun setAutoConnect(v: Boolean) { autoConnect.value = v; edit { putBoolean("autoconnect", v) } }
    fun setKeepAwake(v: Boolean) { keepAwake.value = v; edit { putBoolean("awake", v) } }
    fun setBrightness(v: Int) { brightness.value = v.coerceIn(1, 100); edit { putInt("bright", brightness.value) } }
    fun setSpeed(v: Int) { speed.value = v.coerceIn(0, 100); edit { putInt("speed", speed.value) } }
    fun setColor(h: Int, s: Int) { hue.value = h; sat.value = s; edit { putInt("hue", h); putInt("sat", s) } }
    fun setLayoutOverride(v: String) { layoutOverride.value = v; edit { putString("layout", v) } }
    fun setFlip(x: Boolean, y: Boolean) { flipX.value = x; flipY.value = y; edit { putBoolean("flipX", x); putBoolean("flipY", y) } }
    fun setPacing(v: String) { pacing.value = v; edit { putString("pacing", v) } }
    fun set24h(v: Boolean) { use24h.value = v; edit { putBoolean("24h", v) } }
    fun setPlace(p: Place?) {
        place.value = p
        edit { if (p == null) remove("place") else putString("place", JSONObject().put("n", p.name).put("lat", p.lat).put("lon", p.lon).toString()) }
    }
    fun setFavorites(v: List<Int>) { favorites.value = v; edit { putString("favs", v.joinToString(",")) } }
    fun setPlaylist(v: List<ShowItem>) {
        playlist.value = v
        edit { putString("playlist", JSONArray().apply { v.forEach { put(it.toJson()) } }.toString()) }
    }
    fun setShuffle(v: Boolean) { shuffle.value = v; edit { putBoolean("shuffle", v) } }
    fun setSchedule(s: Schedule) {
        schedule.value = s
        edit { putBoolean("schedOn", s.enabled); putInt("schedFrom", s.onMinute); putInt("schedTo", s.offMinute) }
    }
    fun setCountdown(d: LocalDate?, title: String) {
        countdownDate.value = d; countdownTitle.value = title
        edit { if (d == null) remove("cdDate") else putString("cdDate", d.toString()); putString("cdTitle", title) }
    }
    fun setNotify(enabled: Boolean, apps: Set<String> = notifyApps.value, color: Int = notifyColor.value) {
        notifyEnabled.value = enabled; notifyApps.value = apps; notifyColor.value = color
        edit { putBoolean("notify", enabled); putStringSet("notifyApps", apps); putInt("notifyColor", color) }
    }
    fun setLastShow(item: ShowItem?) {
        lastShow.value = item
        edit { if (item == null) remove("lastShow") else putString("lastShow", item.toJson().toString()) }
    }
    fun setResume(v: Boolean) { resumeOnStart.value = v; edit { putBoolean("resume", v) } }
    fun setCustomText(v: String) { customText.value = v; edit { putString("text", v) } }

    fun pacingValue(): Pacing = when (pacing.value) {
        "FAST" -> Pacing.FAST
        "TURBO" -> Pacing.TURBO
        else -> Pacing.SAFE
    }

    fun parseLayout(s: String): Layout? = s.split("x").takeIf { it.size == 2 }?.let {
        val w = it[0].toIntOrNull(); val h = it[1].toIntOrNull()
        if (w != null && h != null && w in 1..400 && h in 1..64) Layout(w, h) else null
    }
}
