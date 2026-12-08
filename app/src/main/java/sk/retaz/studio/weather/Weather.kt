package sk.retaz.studio.weather

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.LocationManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import sk.retaz.studio.data.Place
import sk.retaz.studio.data.Prefs
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.util.Locale
import kotlin.coroutines.resume

/** Weather from Open-Meteo (free, no API key). */
object WeatherRepo {
    val current = MutableStateFlow<WeatherNow?>(null)
    val loading = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)

    private const val MAX_AGE_MS = 15 * 60 * 1000L

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", "RetazStudio/1.0")
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    suspend fun refresh(place: Place? = Prefs.place.value): WeatherNow? = withContext(Dispatchers.IO) {
        val p = place ?: run { error.value = "Nastav mesto pre počasie"; return@withContext null }
        loading.value = true
        try {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&hourly=temperature_2m,weather_code,is_day,precipitation_probability" +
                "&timezone=auto&forecast_days=5"
            val raw = get(url)
            val w = parse(raw, p.name)
            current.value = w
            error.value = null
            Prefs.weatherCache = JSONObject().put("place", p.name).put("raw", raw).put("at", w.fetchedAt).toString()
            w
        } catch (e: Exception) {
            error.value = "Počasie sa nepodarilo načítať (${e.message})"
            null
        } finally {
            loading.value = false
        }
    }

    /** Restores the last downloaded weather (used offline after a restart). */
    fun loadCache() {
        if (current.value != null) return
        val c = Prefs.weatherCache ?: return
        runCatching {
            val o = JSONObject(c)
            current.value = parse(o.getString("raw"), o.optString("place"), o.optLong("at"))
        }
    }

    private fun parse(raw: String, placeName: String, fetchedAt: Long = System.currentTimeMillis()): WeatherNow {
        run {
            val o = JSONObject(raw)
            val cur = o.getJSONObject("current")
            val d = o.getJSONObject("daily")
            val times = d.getJSONArray("time")
            val codes = d.getJSONArray("weather_code")
            val tmax = d.getJSONArray("temperature_2m_max")
            val tmin = d.getJSONArray("temperature_2m_min")
            val prob = d.optJSONArray("precipitation_probability_max")
            val days = (0 until times.length()).map { i ->
                DayForecast(
                    LocalDate.parse(times.getString(i)), codes.optInt(i), tmax.optDouble(i), tmin.optDouble(i),
                    prob?.optInt(i, 0) ?: 0,
                )
            }
            val hourly = o.optJSONObject("hourly")?.let { hj ->
                val ht = hj.getJSONArray("time"); val htemp = hj.getJSONArray("temperature_2m")
                val hcode = hj.getJSONArray("weather_code"); val hday = hj.optJSONArray("is_day")
                val hprob = hj.optJSONArray("precipitation_probability")
                (0 until ht.length()).map { i ->
                    HourForecast(
                        java.time.LocalDateTime.parse(ht.getString(i)), htemp.optDouble(i), hcode.optInt(i),
                        (hday?.optInt(i, 1) ?: 1) == 1, hprob?.optInt(i, 0) ?: 0,
                    )
                }
            } ?: emptyList()
            return WeatherNow(
                place = placeName,
                tempC = cur.optDouble("temperature_2m"),
                feelsC = cur.optDouble("apparent_temperature"),
                humidity = cur.optInt("relative_humidity_2m"),
                windKmh = cur.optDouble("wind_speed_10m"),
                code = cur.optInt("weather_code"),
                isDay = cur.optInt("is_day", 1) == 1,
                daily = days,
                fetchedAt = fetchedAt,
                hourly = hourly,
            )
        }
    }

    /** Refreshes if older than 15 minutes; returns the best weather we have. */
    suspend fun fresh(): WeatherNow? {
        val c = current.value
        if (c == null || System.currentTimeMillis() - c.fetchedAt > MAX_AGE_MS) refresh()
        return current.value
    }

    suspend fun search(name: String): List<Place> = withContext(Dispatchers.IO) {
        try {
            val q = URLEncoder.encode(name.trim(), "UTF-8")
            val o = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=8&language=sk&format=json"))
            val r = o.optJSONArray("results") ?: return@withContext emptyList()
            (0 until r.length()).map { i ->
                val it = r.getJSONObject(i)
                val label = listOfNotNull(
                    it.optString("name").takeIf { s -> s.isNotBlank() },
                    it.optString("admin1").takeIf { s -> s.isNotBlank() },
                    it.optString("country_code").takeIf { s -> s.isNotBlank() },
                ).joinToString(", ")
                Place(label, it.getDouble("latitude"), it.getDouble("longitude"))
            }
        } catch (e: Exception) {
            error.value = "Vyhľadávanie zlyhalo (${e.message})"
            emptyList()
        }
    }

    /** Current device location (needs location permission). */
    @SuppressLint("MissingPermission")
    suspend fun locate(context: Context): Place? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).filter {
            runCatching { lm.isProviderEnabled(it) }.getOrDefault(false)
        }
        var loc = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (loc == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && providers.isNotEmpty()) {
            loc = withTimeoutOrNull(15_000) {
                suspendCancellableCoroutine { cont ->
                    lm.getCurrentLocation(providers.first(), null, context.mainExecutor) { l -> if (cont.isActive) cont.resume(l) }
                }
            }
        }
        val l = loc ?: return null
        val name = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                Geocoder(context, Locale("sk")).getFromLocation(l.latitude, l.longitude, 1)?.firstOrNull()?.locality
            }.getOrNull()
        } ?: "Moja poloha"
        return Place(name, l.latitude, l.longitude)
    }
}
