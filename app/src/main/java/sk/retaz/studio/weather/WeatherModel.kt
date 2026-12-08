package sk.retaz.studio.weather

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class DayForecast(
    val date: LocalDate,
    val code: Int,
    val tMax: Double,
    val tMin: Double,
    val precipProb: Int,
)

data class HourForecast(
    val time: LocalDateTime,
    val tempC: Double,
    val code: Int,
    val isDay: Boolean,
    val precipProb: Int,
)

data class WeatherNow(
    val place: String,
    val tempC: Double,
    val feelsC: Double,
    val humidity: Int,
    val windKmh: Double,
    val code: Int,
    val isDay: Boolean,
    val daily: List<DayForecast>,
    val fetchedAt: Long,
    val hourly: List<HourForecast> = emptyList(),
) {
    /**
     * Weather expected at [t]: the measured values near the fetch time, the hourly forecast later
     * (used when clocks are pre-rendered for offline use).
     */
    fun at(t: LocalDateTime): WeatherNow {
        if (hourly.isEmpty() || tempC.isNaN()) return this
        val fetched = if (fetchedAt > 0) java.time.Instant.ofEpochMilli(fetchedAt).atZone(ZoneId.systemDefault()).toLocalDateTime() else null
        if (fetched != null && kotlin.math.abs(java.time.Duration.between(fetched, t).toMinutes()) < 45) return this
        val slot = hourly.lastOrNull { !it.time.isAfter(t) } ?: return this
        if (java.time.Duration.between(slot.time, t).toHours() > 2) return this
        val today = t.toLocalDate()
        return copy(tempC = slot.tempC, feelsC = slot.tempC, code = slot.code, isDay = slot.isDay,
            daily = daily.filter { !it.date.isBefore(today) }.ifEmpty { daily })
    }

    /** Next [n] hourly slots starting at [from]. */
    fun nextHours(from: LocalDateTime, n: Int): List<HourForecast> =
        hourly.filter { !it.time.isBefore(from.withMinute(0).withSecond(0).withNano(0)) }.take(n)

    val kind get() = WeatherKind.of(code)
    val tempText get() = if (tempC.isNaN()) "--°" else "${Math.round(tempC)}°"
    val description get() = WeatherKind.describeSk(code)

    companion object {
        /** Shown on the panel while no real weather is available. */
        val UNKNOWN = WeatherNow("?", Double.NaN, Double.NaN, 0, 0.0, 3, true, emptyList(), 0L)

        /** Sample used for previews when no real weather is loaded yet. */
        val SAMPLE = WeatherNow(
            place = "Ukážka", tempC = 12.0, feelsC = 10.0, humidity = 64, windKmh = 9.0, code = 2, isDay = true,
            daily = listOf(
                DayForecast(LocalDate.now(), 2, 14.0, 6.0, 10),
                DayForecast(LocalDate.now().plusDays(1), 61, 11.0, 5.0, 70),
                DayForecast(LocalDate.now().plusDays(2), 0, 16.0, 4.0, 0),
                DayForecast(LocalDate.now().plusDays(3), 71, 3.0, -2.0, 60),
            ),
            fetchedAt = 0L,
            hourly = (0 until 48).map { i ->
                val t = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0).plusHours(i.toLong())
                val temp = 9.0 + 5 * kotlin.math.sin((t.hour - 9) / 24.0 * 2 * Math.PI)
                HourForecast(t, temp, listOf(2, 2, 3, 61, 61, 3, 1, 0)[(i / 3) % 8], t.hour in 7..17, listOf(5, 10, 40, 70, 60, 20, 5, 0)[(i / 3) % 8])
            },
        )
    }
}

enum class WeatherKind {
    CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, STORM;

    companion object {
        /** WMO weather interpretation codes used by Open-Meteo. */
        fun of(code: Int): WeatherKind = when (code) {
            0 -> CLEAR
            1, 2 -> PARTLY
            3 -> CLOUDY
            45, 48 -> FOG
            51, 53, 55, 56, 57 -> DRIZZLE
            61, 63, 65, 66, 67, 80, 81, 82 -> RAIN
            71, 73, 75, 77, 85, 86 -> SNOW
            95, 96, 99 -> STORM
            else -> CLOUDY
        }

        fun describeSk(code: Int): String = when (code) {
            0 -> "Jasno"
            1 -> "Prevažne jasno"
            2 -> "Polojasno"
            3 -> "Zamračené"
            45, 48 -> "Hmla"
            51, 53, 55 -> "Mrholenie"
            56, 57 -> "Mrznúce mrholenie"
            61 -> "Slabý dážď"
            63 -> "Dážď"
            65 -> "Silný dážď"
            66, 67 -> "Mrznúci dážď"
            71 -> "Slabé sneženie"
            73 -> "Sneženie"
            75 -> "Silné sneženie"
            77 -> "Snehové zrná"
            80, 81, 82 -> "Prehánky"
            85, 86 -> "Snehové prehánky"
            95 -> "Búrka"
            96, 99 -> "Búrka s krúpami"
            else -> "?"
        }
    }
}
