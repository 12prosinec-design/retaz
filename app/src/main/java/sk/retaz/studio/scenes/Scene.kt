package sk.retaz.studio.scenes

import sk.retaz.studio.core.AnimStyle
import sk.retaz.studio.core.Motion
import sk.retaz.studio.render.Frame
import sk.retaz.studio.weather.WeatherNow
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * How a scene reaches the light:
 *  - [STILL]  one picture, the light moves it by itself ([Scene.motion]) – works without the phone,
 *  - [FLIP]   two pictures the light alternates by itself – works without the phone,
 *  - [LIVE]   the phone draws a new picture regularly (clocks, weather, generative art).
 */
enum class Delivery { STILL, FLIP, LIVE }

enum class Category(val title: String) {
    XMAS("Vianoce"),
    WINTER("Zima"),
    LOVE("Láska"),
    PARTY("Párty"),
    NATURE("Príroda"),
    ANIMALS("Zvieratká"),
    HOLIDAY("Sviatky"),
    FUN("Zábava"),
    PATTERN("Vzory"),
    MOTION("Pohyb"),
    GENERATIVE("Živé"),
    CLOCK("Hodiny"),
    WEATHER("Počasie"),
    COUNTDOWN("Odpočty"),
    TEXT("Text"),
}

/** Everything a scene may need to draw itself. */
data class SceneContext(
    val w: Int,
    val h: Int,
    val now: LocalDateTime = LocalDateTime.now(),
    val weather: WeatherNow? = null,
    val text: String = "",
    val color: Int = 0xFF0000,
    val targetDate: LocalDate? = null,
    val targetTitle: String = "",
    val timerEndMillis: Long = 0L,
    val use24h: Boolean = true,
    /** Increases with every LIVE refresh so generative scenes evolve. */
    val tick: Int = 0,
)

abstract class Scene(
    val id: String,
    val title: String,
    val category: Category,
    val delivery: Delivery,
    /** Default movement for STILL scenes. */
    val motion: Motion = Motion.STILL,
    val animStyle: AnimStyle = AnimStyle.FLIP,
    /** For LIVE scenes: how often a new picture is drawn. */
    val refreshSec: Int = 60,
    /** Looks good on a single-row string as well. */
    val forString: Boolean = false,
    /** Uses [SceneContext.text]. */
    val usesText: Boolean = false,
    /** Uses [SceneContext.color]. */
    val usesColor: Boolean = false,
    val usesWeather: Boolean = false,
) {
    /** Number of pictures (FLIP = 2). */
    open val frameCount: Int get() = if (delivery == Delivery.FLIP) 2 else 1

    /** Picture [index] (0 or 1 for FLIP). */
    abstract fun render(ctx: SceneContext, index: Int = 0): Frame

    /** Fingerprint of what a LIVE scene shows; the light is updated only when it changes. */
    open fun key(ctx: SceneContext): String = ctx.now.withSecond(0).withNano(0).toString() + ctx.tick
}

/** Scene from a drawing lambda. */
class FnScene(
    id: String, title: String, category: Category, delivery: Delivery,
    motion: Motion = Motion.STILL, animStyle: AnimStyle = AnimStyle.FLIP, refreshSec: Int = 60,
    forString: Boolean = false, usesText: Boolean = false, usesColor: Boolean = false, usesWeather: Boolean = false,
    private val keyFn: ((SceneContext) -> String)? = null,
    private val draw: (Frame, SceneContext, Int) -> Unit,
) : Scene(id, title, category, delivery, motion, animStyle, refreshSec, forString, usesText, usesColor, usesWeather) {
    override fun render(ctx: SceneContext, index: Int): Frame = Frame(ctx.w, ctx.h).also { draw(it, ctx, index) }
    override fun key(ctx: SceneContext): String = keyFn?.invoke(ctx) ?: super.key(ctx)
}

object Scenes {
    val ALL: List<Scene> by lazy {
        PictureScenes.ALL + PatternScenes.ALL + LiveScenes.ALL + TextScenes.ALL
    }

    fun byId(id: String?): Scene? = ALL.firstOrNull { it.id == id }

    fun of(category: Category) = ALL.filter { it.category == category }
}
