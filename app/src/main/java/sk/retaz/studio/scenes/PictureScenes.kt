package sk.retaz.studio.scenes

import sk.retaz.studio.core.AnimStyle
import sk.retaz.studio.core.Motion
import sk.retaz.studio.render.Frame
import sk.retaz.studio.render.Icons
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pixel-art sprite. Characters: '.' off, R red, O orange, Y yellow, L lime, G green, C cyan,
 * B blue, P purple, M magenta, K pink, W white.
 */
class Sprite(rows: List<String>) {
    val w = rows.maxOf { it.length }
    val h = rows.size
    private val px = Array(h) { y -> CharArray(w) { x -> rows[y].getOrElse(x) { '.' } } }
    fun at(x: Int, y: Int): Char = px[y][x]

    companion object {
        /** Builds a left-right symmetric sprite from the left half (including the middle column). */
        fun sym(vararg half: String) = Sprite(half.map { it + it.dropLast(1).reversed() })
        fun of(vararg rows: String) = Sprite(rows.toList())
    }
}

object Pal {
    val MAP = mapOf(
        'R' to 0xFF0000, 'O' to 0xFF7000, 'Y' to 0xFFE000, 'L' to 0x90FF00, 'G' to 0x00FF20,
        'C' to 0x00E8FF, 'B' to 0x0040FF, 'P' to 0x8A00FF, 'M' to 0xFF00C8, 'K' to 0xFF3070, 'W' to 0xFFFFFF,
    )
    val RAINBOW = intArrayOf(0xFF0000, 0xFF7000, 0xFFE000, 0x00FF20, 0x00E8FF, 0x0040FF, 0x8A00FF, 0xFF00C8)

    /** Rainbow colour for any (even negative) index. */
    fun rb(i: Int) = RAINBOW[Math.floorMod(i, RAINBOW.size)]
}

/** Drawing helpers shared by the scene files. */
object Draw {
    fun sprite(
        f: Frame, s: Sprite, dx: Int = 0, dy: Int = 0, swap: Map<Char, Char> = emptyMap(),
        scaleX: Float = 1f, scaleY: Float = 1f, x0: Int? = null, y0: Int? = null,
    ) {
        val sw = (s.w * scaleX).roundToInt().coerceAtLeast(1)
        val sh = (s.h * scaleY).roundToInt().coerceAtLeast(1)
        val ox = (x0 ?: ((f.w - sw) / 2)) + dx
        val oy = (y0 ?: ((f.h - sh) / 2)) + dy
        for (y in 0 until sh) for (x in 0 until sw) {
            val sx = ((x + 0.5f) / sw * s.w).toInt().coerceIn(0, s.w - 1)
            val sy = ((y + 0.5f) / sh * s.h).toInt().coerceIn(0, s.h - 1)
            var ch = s.at(sx, sy)
            ch = swap[ch] ?: ch
            if (ch == '.') continue
            val c = Pal.MAP[ch] ?: continue
            f.set(ox + x, oy + y, c)
        }
    }

    /** Sprite scaled to the largest whole factor that fits (2x on big curtains). */
    fun spriteFit(f: Frame, s: Sprite, dx: Int = 0, dy: Int = 0, swap: Map<Char, Char> = emptyMap()) {
        val k = minOf(f.w / s.w, f.h / s.h).coerceIn(1, 4)
        sprite(f, s, dx, dy, swap, k.toFloat(), k.toFloat())
    }

    fun fillPolygon(f: Frame, xs: FloatArray, ys: FloatArray, c: Int) {
        val minY = ys.min().toInt(); val maxY = ys.max().toInt() + 1
        for (y in minY..maxY) {
            val py = y + 0.5f
            val nodes = ArrayList<Float>()
            var j = xs.size - 1
            for (i in xs.indices) {
                if ((ys[i] < py && ys[j] >= py) || (ys[j] < py && ys[i] >= py)) {
                    nodes += xs[i] + (py - ys[i]) / (ys[j] - ys[i]) * (xs[j] - xs[i])
                }
                j = i
            }
            nodes.sort()
            var k = 0
            while (k + 1 < nodes.size) {
                for (x in nodes[k].roundToInt() until nodes[k + 1].roundToInt()) f.set(x, y, c)
                k += 2
            }
        }
    }

    fun star(f: Frame, cx: Float, cy: Float, r: Float, c: Int, rot: Double = -PI / 2, points: Int = 5, inner: Float = 0.45f) {
        val n = points * 2
        val xs = FloatArray(n); val ys = FloatArray(n)
        for (i in 0 until n) {
            val rr = if (i % 2 == 0) r else r * inner
            val a = rot + i * PI / points
            xs[i] = cx + (cos(a) * rr).toFloat(); ys[i] = cy + (sin(a) * rr).toFloat()
        }
        fillPolygon(f, xs, ys, c)
    }

    /** Random dots, the same every time for the same [seed]. */
    fun sprinkle(f: Frame, seed: Int, count: Int, colors: IntArray, avoidLit: Boolean = true) {
        val rnd = Random(seed)
        repeat(count) {
            val x = rnd.nextInt(f.w); val y = rnd.nextInt(f.h)
            if (!avoidLit || f[x, y] == 0) f.set(x, y, colors[rnd.nextInt(colors.size)])
        }
    }

    fun heart(f: Frame, cx: Float, cy: Float, size: Float, c: Int) {
        for (y in 0 until f.h) for (x in 0 until f.w) {
            val px = (x + 0.5f - cx) / size
            val py = -(y + 0.5f - cy) / size + 0.25f
            val a = px * px + py * py - 1
            if (a * a * a - px * px * py * py * py <= 0) f.set(x, y, c)
        }
    }
}

object Sprites {
    val HEART = Sprite.sym(
        "...RRRR..", "..RRRRRR.", ".RRRRRRRR", "RRRRRRRRR", "RRRRRRRRR", "RRRRRRRRR", "RRRRRRRRR",
        ".RRRRRRRR", "..RRRRRRR", "...RRRRRR", "....RRRRR", ".....RRRR", "......RRR", ".......RR", "........R",
    )
    val HEART_SMALL = Sprite.sym(
        "..RR..", ".RRRR.", "RRRRRR", "RRRRRR", ".RRRRR", "..RRRR", "...RRR", "....RR", ".....R",
    )
    val TREE = Sprite.sym(
        ".......Y", "......YY", ".......Y", ".......G", "......GG", ".....GGR", "....GGGG", "......GG",
        ".....GGG", "....GGGB", "...GGGGG", "..GGGGRG", "....GGGG", "...GGGGG", "..GYGGGG", ".GGGGGMG",
        "GGGGGGGG", ".......O", "......OO",
    )
    val SNOWMAN = Sprite.sym(
        "...BBBB", "...BBBB", ".BBBBBB", "...WWWW", "..WBWWW", "..WWWWO", "...WWWW", "..RRRRR",
        ".WWWWWW", "WWWWWWB", "WWWWWWW", "WWWWWWB", "WWWWWWW", ".WWWWWW", "..WWWWW",
    )
    val BELL = Sprite.sym(
        "......Y", ".....YY", "....YYY", "...YYYY", "...YYYY", "...YYYY", "..YYYYY", "..YYYYY",
        ".YYYYYY", "YYYYYYY", "YYYYYYY", "......O", ".....OO",
    )
    val GIFT = Sprite.sym(
        "..YY...", "...YY..", "....YYY", "RRRRRRY", "RRRRRRY", "YYYYYYY", ".RRRRRY", ".RRRRRY",
        ".RRRRRY", ".RRRRRY", ".RRRRRY", ".RRRRRY",
    )
    val PUMPKIN = Sprite.sym(
        ".......G", "......GG", "..OOOOOO", ".OOOOOOO", "OOOYYOOO", "OOYYYOOO", "OOOOOOOY", "OOOOOOYY",
        "OOOOOOOO", "OOYOYOYO", "OOYYYYYY", ".OOYOYOY", "..OOOOOO",
    )
    val GHOST = Sprite.sym(
        "....WWW", "..WWWWW", ".WWWWWW", ".WWBBWW", ".WWBBWW", "WWWWWWW", "WWWWWWW", "WWWWWWW",
        "WWWWWWW", "WW.WWW.", "W...W..",
    )
    val BUTTERFLY = Sprite.sym(
        ".MM....", "MMMM...", "MPPMM..", "MPPMMM.", "MMMMMMW", ".MMMMMW", "..MMMMW", "..CCCCW",
        ".CCCCCW", ".CYCCCW", "..CC...",
    )
    val CAT = Sprite.sym(
        ".O......", ".OO.....", ".OOO....", ".OOOOOOO", "OOOOOOOO", "OOGGOOOO", "OOGGOOOO", "OOOOOOOO",
        "WWOOOOOM", "OOOOOOWO", "WWOOOWOW", ".OOOOOOO", "..OOOOOO",
    )
    val CAT_WINK = Sprite.sym(
        ".O......", ".OO.....", ".OOO....", ".OOOOOOO", "OOOOOOOO", "OOOOOOOO", "OGGGOOOO", "OOOOOOOO",
        "WWOOOOOM", "OOOOOOWO", "WWOOOWOW", ".OOOOOOO", "..OOOOOO",
    )
    val ROCKET = Sprite.sym(
        "......W", ".....WW", "....WWW", "....WWB", "....WBB", "....WWB", "....WWW", "....WWW",
        "...RWWW", "..RRWWW", "..RR.YY", ".....OY", "......R",
    )
    val MUSHROOM = Sprite.sym(
        "....RRR", "..RRWRR", ".RRRRRR", "RWWRRRR", "RRRRRRW", ".RRRRRR", "...WWWW", "...WWWW", "...WWWW", "....WWW",
    )
    val BUNNY = Sprite.sym(
        "..WW...", "..WMW..", "..WMW..", "..WWW..", "..WWWWW", ".WWWWWW", ".WBWWWW", ".WWWWWM", "..WWWWW", "...WWWW",
    )
    val CHICK = Sprite.sym(
        "....YYY", "...YYYY", "..YBYYY", "..YYYYO", "..YYYYY", ".YYYYYY", "YYYYYYY", "YYYYYYY", ".YYYYYY",
        "..YYYYY", "....O.O",
    )
    val CROWN = Sprite.sym("Y..Y..Y", "YY.YY.Y", "YYYYYYY", "YRYYBYY", "YYYYYYY", "YYYYYYY")
    val DIAMOND = Sprite.sym(
        "..CCCCC", ".CCWCCC", "CCCCCCC", ".CCCCCC", "..CCCCC", "...CCCC", "....CCC", ".....CC", "......C",
    )
    val FLOWER = Sprite.sym(
        "....MMM", "...MMMM", "..MMMYY", "..MMYYY", "..MMMYY", "...MMMM", "....MMM", "......G",
        "..GG..G", "...GG.G", "....GGG", "......G", "......G",
    )
    val FISH = Sprite.of(
        "....OOOOO......", "..OOOOOOOOO...O", ".OOWOOOOOOOO.OO", "OOOOOOOOOOOOOOO",
        ".OOOOOOOOOOO.OO", "..OOOOOOOOO...O", "....OOOOO......",
    )
    val CAR = Sprite.of(
        "....RRRRRR......", "...RCCRRCCRR....", "..RRCCRRCCRRR...", "YRRRRRRRRRRRRRRY",
        "RRRRRRRRRRRRRRRR", "..WWW.....WWW...", "...W.......W....",
    )
    val ALIEN = Sprite.sym(
        "...GGGG", ".GGGGGG", "GGGGGGG", "GWWGGGG", "GWBGGGG", "GGGGGGG", ".GGGGGG", "..GGRRR", "...GGGG",
        "....GGG",
    )
    val ROBOT = Sprite.sym(
        "......R", "......W", "..WWWWW", "..WCCWW", "..WCCWW", "..WWWWW", "..WRRRR", "..WWWWW", "....WWW",
        "WWWWWWW", "W.WWWYW", "W.WWWWW", "..WW.WW",
    )
    val SANTA_HAT = Sprite.sym(
        ".......", "......R", ".....RR", "....RRR", "...RRRR", "..RRRRR", ".RRRRRR", "WWWWWWW", "WWWWWWW",
    )
    val CANDLE = Sprite.sym(
        "......Y", ".....YY", ".....OY", "......O", "......W", "....RRR", "....RRR", "....RRR", "....RRR",
        "....RRR", "....RRR", "..GGGGG", "GGGGGGG",
    )
    val STAR_SANTA = Sprite.sym("......Y", ".....YY", "YYYYYYY", "..YYYYY", "...YYYY", "..YY..Y", ".Y.....")
    val HOUSE = Sprite.sym(
        "......R", ".....RR", "....RRR", "...RRRR", "..RRRRR", ".RRRRRR", "RRRRRRR", ".WWWWWW", ".WYYWWW",
        ".WYYWWW", ".WWWWOO", ".WWWWOO", ".WWWWOO",
    )
    val TROPHY = Sprite.sym(
        "YYYYYYY", "Y.YYYYY", "Y.YYYYY", ".YYYYYY", "..YYYYY", "...YYYY", "......Y", "......Y", "....YYY",
        "...YYYY",
    )
    val BALLOON = Sprite.sym(
        "...RRR", "..RRRR", ".RWRRR", ".RRRRR", ".RRRRR", "..RRRR", "...RRR", ".....R", "....W.", ".....W",
        "....W.",
    )
    val SKULL = Sprite.sym(
        "..WWWWW", ".WWWWWW", "WWWWWWW", "WRRWWWW", "WRRWWWW", "WWWWWW.", ".WWWWWW", "..W.W.W",
    )
    val EGG = Sprite.sym(
        "....MM", "...MMM", "..YYYY", ".YYYYY", ".CCCCC", ".C.C.C", "CCCCCC", "GGGGGG", "G.G.G.", "GGGGGG",
        ".RRRRR", "..RRRR", "...RRR",
    )
    val UMBRELLA = Sprite.sym(
        "....RRR", "..RRRRR", ".RRRRYY", "RRRYYYY", "RRYYYY.", "......W", "......W", "......W", "......W",
        "....W.W", ".....WW",
    )
}

object PictureScenes {
    private fun spriteStill(
        id: String, title: String, cat: Category, s: Sprite, motion: Motion = Motion.STILL,
        extra: ((Frame) -> Unit)? = null,
    ) = FnScene(id, title, cat, Delivery.STILL, motion) { f, _, _ ->
        extra?.invoke(f)
        Draw.spriteFit(f, s)
    }

    private fun spriteSwap(
        id: String, title: String, cat: Category, s: Sprite, swap: Map<Char, Char>,
        style: AnimStyle = AnimStyle.FLIP, extra: ((Frame, Int) -> Unit)? = null,
    ) = FnScene(id, title, cat, Delivery.FLIP, animStyle = style) { f, _, i ->
        extra?.invoke(f, i)
        Draw.spriteFit(f, s, swap = if (i == 1) swap else emptyMap())
    }

    private fun spriteMove(
        id: String, title: String, cat: Category, s: Sprite, a: Pair<Int, Int>, b: Pair<Int, Int>,
        extra: ((Frame, Int) -> Unit)? = null,
    ) = FnScene(id, title, cat, Delivery.FLIP) { f, _, i ->
        extra?.invoke(f, i)
        val (dx, dy) = if (i == 0) a else b
        Draw.spriteFit(f, s, dx, dy)
    }

    private fun spriteTwo(id: String, title: String, cat: Category, s1: Sprite, s2: Sprite) =
        FnScene(id, title, cat, Delivery.FLIP) { f, _, i -> Draw.spriteFit(f, if (i == 0) s1 else s2) }

    private fun spriteSquish(id: String, title: String, cat: Category, s: Sprite, sx: Float, sy: Float) =
        FnScene(id, title, cat, Delivery.FLIP) { f, _, i ->
            val k = minOf(f.w / s.w, f.h / s.h).coerceIn(1, 4).toFloat()
            if (i == 0) Draw.sprite(f, s, scaleX = k, scaleY = k) else Draw.sprite(f, s, scaleX = k * sx, scaleY = k * sy)
        }

    private val snowA: (Frame, Int) -> Unit = { f, i -> Draw.sprinkle(f, 100 + i, f.w * f.h / 14, intArrayOf(0xFFFFFF)) }

    private fun iconScenes(): List<Scene> = Icons.ALL.map { icon ->
        FnScene("icon_${icon.id}", icon.title, Category.FUN, Delivery.STILL, Motion.BREATHE) { f, _, _ ->
            val size = (minOf(f.w, f.h) / 8 * 8).coerceAtLeast(8)
            Icons.draw(f, icon, (f.w - size) / 2, (f.h - size) / 2, size, 0xFFFFFF)
        }
    }

    val ALL: List<Scene> by lazy {
        listOf(
            // ---- Vianoce
            spriteSwap("xmas_tree", "Stromček – svetielka", Category.XMAS, Sprites.TREE, mapOf('R' to 'Y', 'Y' to 'R', 'B' to 'M', 'M' to 'B')),
            spriteStill("xmas_tree_snow", "Stromček v snehu", Category.XMAS, Sprites.TREE, Motion.STILL) { f -> Draw.sprinkle(f, 7, f.w * f.h / 12, intArrayOf(0xFFFFFF)) },
            spriteMove("xmas_bell", "Zvonček", Category.XMAS, Sprites.BELL, -1 to 0, 1 to 0),
            spriteSwap("xmas_gift", "Darček", Category.XMAS, Sprites.GIFT, mapOf('R' to 'G')),
            spriteMove("xmas_snowman", "Snehuliak", Category.XMAS, Sprites.SNOWMAN, 0 to 1, 0 to 1, snowA),
            spriteStill("xmas_hat", "Mikulášska čiapka", Category.XMAS, Sprites.SANTA_HAT, Motion.BREATHE),
            spriteSwap("xmas_candle", "Sviečka", Category.XMAS, Sprites.CANDLE, mapOf('Y' to 'O', 'O' to 'Y'), AnimStyle.FADE),
            spriteSwap("xmas_star", "Betlehemská hviezda", Category.XMAS, Sprites.STAR_SANTA, mapOf('Y' to 'W'), AnimStyle.FADE),
            FnScene("xmas_lights", "Svetielka na šnúre", Category.XMAS, Delivery.FLIP, forString = true) { f, _, i ->
                val cols = intArrayOf(0xFF0000, 0x00FF20, 0x0040FF, 0xFFE000, 0xFF00C8)
                if (f.h == 1) {
                    for (x in 0 until f.w) f.set(x, 0, cols[(x + i * 2) % cols.size])
                } else {
                    for (x in 0 until f.w) {
                        val wire = (f.h / 4 + 2 * sin(x / f.w.toDouble() * 2 * PI)).roundToInt()
                        f.set(x, wire, 0x00FF20)
                        if (x % 3 == 1) {
                            val c = cols[(x / 3 + i) % cols.size]
                            f.set(x, wire + 1, c); f.set(x, wire + 2, c)
                        }
                        val wire2 = wire + f.h / 2
                        f.set(x, wire2, 0x00FF20)
                        if (x % 3 == 2) {
                            val c = cols[(x / 3 + i + 2) % cols.size]
                            f.set(x, wire2 + 1, c); f.set(x, wire2 + 2, c)
                        }
                    }
                }
            },
            FnScene("xmas_candy", "Cukrová palička (pruhy)", Category.XMAS, Delivery.STILL, Motion.LOOP_LEFT, forString = true) { f, _, _ ->
                for (y in 0 until f.h) for (x in 0 until f.w) f.set(x, y, if (((x + y) / 3) % 2 == 0) 0xFF0000 else 0xFFFFFF)
            },
            FnScene("xmas_redgreen", "Červeno-zelené", Category.XMAS, Delivery.FLIP, forString = true) { f, _, i ->
                for (y in 0 until f.h) for (x in 0 until f.w) f.set(x, y, if (((x / 2) + (y / 2) + i) % 2 == 0) 0xFF0000 else 0x00FF20)
            },
            FnScene("xmas_garland", "Girlandy", Category.XMAS, Delivery.STILL, Motion.LOOP_RIGHT) { f, _, _ ->
                for (row in 0 until (f.h + 6) / 7) for (x in 0 until f.w) {
                    val y = row * 7 + (2.5 + 2.5 * cos(x / 5.0 * PI)).roundToInt()
                    f.set(x, y, 0x00FF20)
                    if (x % 5 == 0) f.set(x, y + 1, Pal.RAINBOW[(x / 5 + row) % Pal.RAINBOW.size])
                }
            },

            // ---- Zima
            FnScene("winter_snowfall", "Sneženie", Category.WINTER, Delivery.STILL, Motion.LOOP_DOWN, forString = true) { f, _, _ ->
                Draw.sprinkle(f, 3, f.w * f.h / 9, intArrayOf(0xFFFFFF))
            },
            FnScene("winter_blizzard", "Fujavica", Category.WINTER, Delivery.STILL, Motion.LOOP_LEFT) { f, _, _ ->
                Draw.sprinkle(f, 4, f.w * f.h / 5, intArrayOf(0xFFFFFF, 0x00E8FF))
            },
            FnScene("winter_flake", "Snehová vločka", Category.WINTER, Delivery.FLIP, animStyle = AnimStyle.FADE) { f, _, i ->
                val cx = f.w / 2f; val cy = f.h / 2f; val r = minOf(f.w, f.h) / 2f - 1
                val c = if (i == 0) 0xFFFFFF else 0x00E8FF
                for (k in 0 until 6) {
                    val a = k * PI / 3 + PI / 2
                    val ex = cx + (cos(a) * r).toFloat(); val ey = cy + (sin(a) * r).toFloat()
                    f.line(cx.toInt(), cy.toInt(), ex.roundToInt(), ey.roundToInt(), c)
                    val bx = cx + (cos(a) * r * 0.6).toFloat(); val by = cy + (sin(a) * r * 0.6).toFloat()
                    for (s in listOf(-1, 1)) {
                        val b = a + s * PI / 4
                        f.line(bx.roundToInt(), by.roundToInt(), (bx + cos(b) * r * 0.35).roundToInt(), (by + sin(b) * r * 0.35).roundToInt(), c)
                    }
                }
            },
            FnScene("winter_icicles", "Cencúle", Category.WINTER, Delivery.FLIP, animStyle = AnimStyle.FADE) { f, _, i ->
                val rnd = Random(11)
                for (x in 0 until f.w) {
                    val len = 2 + rnd.nextInt(maxOf(1, f.h / 2))
                    for (y in 0 until len) f.set(x, y, if (y == len - 1 && i == 1) 0xFFFFFF else 0x00E8FF)
                }
                Draw.sprinkle(f, 12 + i, f.w, intArrayOf(0xFFFFFF))
            },
            FnScene("winter_night", "Zimná noc", Category.WINTER, Delivery.FLIP) { f, _, i ->
                for (x in 0 until f.w) {
                    val hill = (f.h * 0.75 + 2 * sin(x / 4.0)).roundToInt()
                    for (y in hill until f.h) f.set(x, y, 0xFFFFFF)
                }
                f.fillCircle(f.w * 0.75f, f.h * 0.22f, 2.6f, 0xFFE000)
                Draw.sprinkle(f, 40 + i, f.w * f.h / 25, intArrayOf(0xFFFFFF, 0xFFE000))
            },

            // ---- Láska
            spriteSquish("love_heartbeat", "Búšiace srdce", Category.LOVE, Sprites.HEART, 0.7f, 0.7f),
            FnScene("love_hearts_rise", "Stúpajúce srdiečka", Category.LOVE, Delivery.STILL, Motion.LOOP_UP) { f, _, _ ->
                val rnd = Random(21)
                val n = maxOf(3, f.w * f.h / 70)
                repeat(n) {
                    val x = rnd.nextInt(f.w); val y = rnd.nextInt(f.h)
                    Draw.sprite(f, Sprites.HEART_SMALL, swap = mapOf('R' to listOf('R', 'K', 'M')[it % 3]), x0 = x - 3, y0 = y - 3, scaleX = 0.6f, scaleY = 0.6f)
                }
            },
            FnScene("love_rain", "Dážď lásky", Category.LOVE, Delivery.STILL, Motion.LOOP_DOWN) { f, _, _ ->
                Draw.sprinkle(f, 22, f.w * f.h / 10, intArrayOf(0xFF0000, 0xFF3070, 0xFF00C8))
            },
            FnScene("love_two", "Dve srdcia", Category.LOVE, Delivery.FLIP) { f, _, i ->
                val s = f.h / 4.5f
                Draw.heart(f, f.w * 0.33f, f.h * (if (i == 0) 0.45f else 0.5f), s, 0xFF0000)
                Draw.heart(f, f.w * 0.67f, f.h * (if (i == 0) 0.55f else 0.5f), s, 0xFF00C8)
            },
            FnScene("love_rainbow_heart", "Dúhové srdce", Category.LOVE, Delivery.STILL, Motion.BREATHE) { f, _, _ ->
                val tmp = Frame(f.w, f.h)
                Draw.heart(tmp, f.w / 2f, f.h * 0.5f, f.h / 2.6f, 0xFFFFFF)
                for (y in 0 until f.h) for (x in 0 until f.w) if (tmp[x, y] != 0) f.set(x, y, Pal.RAINBOW[(y * Pal.RAINBOW.size / f.h).coerceAtMost(7)])
            },
            spriteSwap("love_diamond", "Diamant", Category.LOVE, Sprites.DIAMOND, mapOf('W' to 'C', 'C' to 'W'), AnimStyle.FADE),
            spriteStill("love_crown", "Koruna", Category.LOVE, Sprites.CROWN, Motion.BREATHE),

            // ---- Párty
            FnScene("party_disco", "Disko podlaha", Category.PARTY, Delivery.FLIP, forString = true) { f, _, i ->
                val rnd = Random(30 + i)
                val cell = if (f.h == 1) 2 else maxOf(2, f.w / 5)
                for (cy in 0 until (f.h + cell - 1) / cell) for (cx in 0 until (f.w + cell - 1) / cell) {
                    f.fillRect(cx * cell, cy * cell, cell, cell, Pal.RAINBOW[rnd.nextInt(Pal.RAINBOW.size)])
                }
            },
            FnScene("party_confetti", "Konfety", Category.PARTY, Delivery.FLIP, forString = true) { f, _, i ->
                Draw.sprinkle(f, 31 + i, f.w * f.h / 4, Pal.RAINBOW)
            },
            FnScene("party_fireworks", "Ohňostroj", Category.PARTY, Delivery.FLIP) { f, _, i ->
                val bursts = listOf(Triple(0.3f, 0.35f, 0xFF0000), Triple(0.7f, 0.3f, 0x00E8FF), Triple(0.5f, 0.7f, 0xFFE000))
                bursts.forEachIndexed { k, (bx, by, c) ->
                    val cx = f.w * bx; val cy = f.h * by
                    val big = (k + i) % 2 == 0
                    val r = minOf(f.w, f.h) * (if (big) 0.28f else 0.14f)
                    for (a in 0 until 12) {
                        val ang = a * PI / 6
                        f.set((cx + cos(ang) * r).roundToInt(), (cy + sin(ang) * r).roundToInt(), c)
                        if (big) f.set((cx + cos(ang) * r * 0.6).roundToInt(), (cy + sin(ang) * r * 0.6).roundToInt(), 0xFFFFFF)
                    }
                    f.set(cx.toInt(), cy.toInt(), 0xFFFFFF)
                }
            },
            FnScene("party_police", "Policajné svetlá", Category.PARTY, Delivery.FLIP, forString = true) { f, _, i ->
                val half = f.w / 2
                f.fillRect(0, 0, half, f.h, if (i == 0) 0xFF0000 else 0)
                f.fillRect(half, 0, f.w - half, f.h, if (i == 1) 0x0040FF else 0)
            },
            spriteSquish("party_balloon", "Balón", Category.PARTY, Sprites.BALLOON, 1f, 0.9f),
            FnScene("party_balloons", "Balóny letia", Category.PARTY, Delivery.STILL, Motion.LOOP_UP) { f, _, _ ->
                val rnd = Random(33)
                val n = maxOf(2, f.w / 7)
                for (k in 0 until n) {
                    val x = (k * f.w / n) + rnd.nextInt(3); val y = rnd.nextInt(f.h)
                    val c = Pal.RAINBOW[rnd.nextInt(Pal.RAINBOW.size)]
                    f.fillCircle(x + 2f, y.toFloat(), 2.2f, c)
                    f.set(x + 2, y + 3, 0xFFFFFF); f.set(x + 2, y + 4, 0xFFFFFF)
                }
            },
            spriteSwap("party_trophy", "Pohár víťaza", Category.PARTY, Sprites.TROPHY, mapOf('Y' to 'O')),
            FnScene("party_strobe", "Stroboskop (biely)", Category.PARTY, Delivery.STILL, Motion.BLINK, forString = true) { f, _, _ ->
                f.fill(0xFFFFFF)
            },
            FnScene("party_equalizer", "Ekvalizér", Category.PARTY, Delivery.FLIP) { f, _, i ->
                val rnd = Random(35 + i)
                var x = 0
                while (x < f.w) {
                    val hgt = 2 + rnd.nextInt(maxOf(2, f.h - 2))
                    for (y in 0 until hgt) {
                        val c = when {
                            y > f.h * 0.75 -> 0xFF0000
                            y > f.h * 0.5 -> 0xFFE000
                            else -> 0x00FF20
                        }
                        f.set(x, f.h - 1 - y, c); f.set(x + 1, f.h - 1 - y, c)
                    }
                    x += 3
                }
            },

            // ---- Príroda
            FnScene("nature_sun", "Slnko", Category.NATURE, Delivery.FLIP) { f, _, i ->
                val cx = f.w / 2f; val cy = f.h / 2f; val r = minOf(f.w, f.h) * 0.22f
                f.fillCircle(cx, cy, r, 0xFFE000)
                for (k in 0 until 8) {
                    val a = k * PI / 4 + if (i == 1) PI / 8 else 0.0
                    f.line((cx + cos(a) * (r + 1.5)).roundToInt(), (cy + sin(a) * (r + 1.5)).roundToInt(),
                        (cx + cos(a) * (r + 4.5)).roundToInt(), (cy + sin(a) * (r + 4.5)).roundToInt(), 0xFF7000)
                }
            },
            FnScene("nature_moon", "Mesiac a hviezdy", Category.NATURE, Delivery.FLIP, animStyle = AnimStyle.FADE) { f, _, i ->
                val cx = f.w * 0.45f; val cy = f.h * 0.5f; val r = minOf(f.w, f.h) * 0.33f
                f.fillCircle(cx, cy, r, 0xFFE000)
                f.fillCircle(cx + r * 0.55f, cy - r * 0.3f, r * 0.85f, 0)
                Draw.sprinkle(f, 50 + i, f.w * f.h / 30, intArrayOf(0xFFFFFF))
            },
            FnScene("nature_rain", "Dážď", Category.NATURE, Delivery.STILL, Motion.LOOP_DOWN, forString = true) { f, _, _ ->
                val rnd = Random(51)
                repeat(maxOf(2, f.w * f.h / 18)) {
                    val x = rnd.nextInt(f.w); val y = rnd.nextInt(f.h)
                    f.set(x, y, 0x0040FF); f.set(x, y + 1, 0x00E8FF)
                }
            },
            FnScene("nature_storm", "Búrka", Category.NATURE, Delivery.FLIP) { f, _, i ->
                f.fillCircle(f.w * 0.35f, f.h * 0.25f, f.h * 0.18f, 0xFFFFFF)
                f.fillCircle(f.w * 0.6f, f.h * 0.22f, f.h * 0.22f, 0xFFFFFF)
                f.fillRect((f.w * 0.2f).toInt(), (f.h * 0.25f).toInt(), (f.w * 0.6f).toInt(), (f.h * 0.15f).toInt(), 0xFFFFFF)
                if (i == 1) {
                    val x0 = f.w / 2; val y0 = (f.h * 0.45f).toInt()
                    f.line(x0, y0, x0 - 2, y0 + 4, 0xFFE000); f.line(x0 - 2, y0 + 4, x0 + 1, y0 + 4, 0xFFE000)
                    f.line(x0 + 1, y0 + 4, x0 - 2, f.h - 1, 0xFFE000)
                } else {
                    Draw.sprinkle(f, 52, f.w * f.h / 20, intArrayOf(0x0040FF))
                }
            },
            spriteStill("nature_flower", "Kvietok", Category.NATURE, Sprites.FLOWER, Motion.BREATHE),
            FnScene("nature_meadow", "Lúka", Category.NATURE, Delivery.FLIP) { f, _, i ->
                val rnd = Random(53)
                for (x in 0 until f.w) {
                    val gh = 2 + rnd.nextInt(3)
                    for (y in f.h - gh until f.h) f.set(x, y, 0x00FF20)
                }
                var x = 1
                while (x < f.w - 1) {
                    val top = f.h - 6 - rnd.nextInt(maxOf(1, f.h / 3))
                    for (y in top until f.h - 2) f.set(x, y, 0x00FF20)
                    val c = Pal.RAINBOW[rnd.nextInt(Pal.RAINBOW.size)]
                    val sw = if (i == 0) 0 else (if (x % 2 == 0) 1 else -1)
                    f.set(x + sw, top - 1, c); f.set(x - 1 + sw, top, c); f.set(x + 1 + sw, top, c); f.set(x + sw, top, 0xFFE000)
                    x += 4
                }
                f.fillCircle(f.w - 3f, 3f, 2f, 0xFFE000)
            },
            FnScene("nature_leaves", "Padajúce lístie", Category.NATURE, Delivery.STILL, Motion.LOOP_DOWN) { f, _, _ ->
                val rnd = Random(54)
                repeat(maxOf(3, f.w * f.h / 35)) {
                    val x = rnd.nextInt(f.w); val y = rnd.nextInt(f.h)
                    val c = intArrayOf(0xFF0000, 0xFF7000, 0xFFE000)[rnd.nextInt(3)]
                    f.set(x, y, c); f.set(x + 1, y, c); f.set(x, y + 1, c)
                }
            },
            FnScene("nature_sea", "More", Category.NATURE, Delivery.STILL, Motion.LOOP_LEFT, forString = true) { f, _, _ ->
                for (x in 0 until f.w) {
                    val top = (f.h * 0.4 + 2 * sin(x / f.w.toDouble() * 4 * PI)).roundToInt()
                    for (y in top until f.h) f.set(x, y, if (y == top) 0xFFFFFF else if (y < top + 3) 0x00E8FF else 0x0040FF)
                }
            },
            FnScene("nature_aurora", "Polárna žiara", Category.NATURE, Delivery.STILL, Motion.LOOP_RIGHT) { f, _, _ ->
                for (x in 0 until f.w) {
                    val t = x / f.w.toDouble() * 2 * PI
                    val a = (f.h * 0.3 + 3 * sin(t * 2)).roundToInt()
                    val b = (f.h * 0.55 + 3 * sin(t * 2 + 1.5)).roundToInt()
                    for (y in a until a + 3) f.set(x, y, 0x00FF20)
                    for (y in b until b + 2) f.set(x, y, 0x8A00FF)
                }
                Draw.sprinkle(f, 55, f.w * f.h / 40, intArrayOf(0xFFFFFF))
            },
            FnScene("nature_stars", "Hviezdna obloha", Category.NATURE, Delivery.FLIP, animStyle = AnimStyle.FADE, forString = true) { f, _, i ->
                Draw.sprinkle(f, 56 + i, f.w * f.h / 10, intArrayOf(0xFFFFFF, 0xFFFFFF, 0xFFE000, 0x00E8FF))
            },
            FnScene("nature_shooting", "Padajúce hviezdy", Category.NATURE, Delivery.STILL, Motion.LOOP_DOWN) { f, _, _ ->
                val rnd = Random(57)
                repeat(maxOf(2, f.w / 6)) {
                    val x = rnd.nextInt(f.w); val y = rnd.nextInt(f.h)
                    f.set(x, y, 0xFFFFFF); f.set(x - 1, y - 1, 0xFFE000); f.set(x - 2, y - 2, 0xFF7000)
                }
            },
            spriteSquish("nature_butterfly", "Motýľ", Category.NATURE, Sprites.BUTTERFLY, 0.45f, 1f),
            spriteStill("nature_mushroom", "Hríbik", Category.NATURE, Sprites.MUSHROOM),
            spriteSwap("nature_umbrella", "Dáždnik", Category.NATURE, Sprites.UMBRELLA, mapOf('R' to 'B', 'Y' to 'C')) { f, i ->
                Draw.sprinkle(f, 58 + i, f.w * f.h / 16, intArrayOf(0x0040FF, 0x00E8FF))
            },

            // ---- Zvieratká a postavičky
            spriteTwo("anim_cat", "Mačka žmurká", Category.ANIMALS, Sprites.CAT, Sprites.CAT_WINK),
            FnScene("anim_fish", "Rybka pláva", Category.ANIMALS, Delivery.STILL, Motion.LOOP_LEFT) { f, _, _ ->
                Draw.sprinkle(f, 60, f.w * f.h / 40, intArrayOf(0x00E8FF))
                Draw.sprite(f, Sprites.FISH)
            },
            FnScene("anim_aquarium", "Akvárium", Category.ANIMALS, Delivery.FLIP) { f, _, i ->
                for (x in 0 until f.w) {
                    f.set(x, f.h - 1, 0xFFE000)
                    if (x % 4 == 1) { f.set(x, f.h - 2, 0x00FF20); f.set(x + (i % 2), f.h - 3, 0x00FF20) }
                }
                Draw.sprite(f, Sprites.FISH, scaleX = 0.6f, scaleY = 0.7f, x0 = 1 + i, y0 = 2)
                Draw.sprite(f, Sprites.FISH, swap = mapOf('O' to 'M'), scaleX = 0.5f, scaleY = 0.6f, x0 = f.w - 9 - i, y0 = f.h / 2)
                Draw.sprinkle(f, 61 + i, 4, intArrayOf(0xFFFFFF))
            },
            spriteMove("anim_chick", "Kuriatko", Category.ANIMALS, Sprites.CHICK, 0 to 0, 0 to -1),
            spriteMove("anim_bunny", "Zajko skáče", Category.ANIMALS, Sprites.BUNNY, 0 to 1, 0 to -2),
            spriteMove("anim_alien", "Mimozemšťan", Category.ANIMALS, Sprites.ALIEN, -1 to 0, 1 to 0),
            spriteSwap("anim_robot", "Robot", Category.ANIMALS, Sprites.ROBOT, mapOf('C' to 'R', 'R' to 'G', 'Y' to 'R')),
            FnScene("anim_smiley", "Smajlík žmurká", Category.ANIMALS, Delivery.FLIP) { f, _, i ->
                val cx = f.w / 2f; val cy = f.h / 2f; val r = minOf(f.w, f.h) / 2f - 0.5f
                f.fillCircle(cx, cy, r, 0xFFE000)
                val ex = r * 0.38f; val ey = cy - r * 0.3f
                f.fillRect((cx - ex - 1).roundToInt(), ey.roundToInt() - 1, 2, 3, 0)
                if (i == 0) f.fillRect((cx + ex - 1).roundToInt(), ey.roundToInt() - 1, 2, 3, 0)
                else f.fillRect((cx + ex - 2).roundToInt(), ey.roundToInt(), 3, 1, 0)
                for (k in -4..4) {
                    val a = PI / 2 + k * PI / 14
                    f.set((cx + cos(a) * r * 0.58).roundToInt(), (cy + sin(a) * r * 0.58).roundToInt(), 0)
                }
            },
            FnScene("anim_eyes", "Oči sa pozerajú", Category.ANIMALS, Delivery.FLIP) { f, _, i ->
                val r = minOf(f.w / 4.5f, f.h / 3f)
                for (side in listOf(0.28f, 0.72f)) {
                    val cx = f.w * side; val cy = f.h / 2f
                    f.fillCircle(cx, cy, r, 0xFFFFFF)
                    f.fillCircle(cx + (if (i == 0) -r * 0.4f else r * 0.4f), cy, r * 0.45f, 0x0040FF)
                }
            },
            spriteSwap("anim_house", "Domček", Category.ANIMALS, Sprites.HOUSE, mapOf('Y' to '.')) { f, _ -> f.fillCircle(3f, 3f, 1.5f, 0xFFE000) },
            spriteSwap("anim_rocket", "Raketa", Category.ANIMALS, Sprites.ROCKET, mapOf('Y' to 'R', 'R' to 'Y', 'O' to 'Y')) { f, i ->
                Draw.sprinkle(f, 63 + i, f.w * f.h / 30, intArrayOf(0xFFFFFF))
            },
            FnScene("anim_car", "Autíčko ide", Category.ANIMALS, Delivery.STILL, Motion.LOOP_RIGHT) { f, _, _ ->
                for (x in 0 until f.w step 4) { f.set(x, f.h - 2, 0xFFFFFF); f.set(x + 1, f.h - 2, 0xFFFFFF) }
                Draw.sprite(f, Sprites.CAR, y0 = f.h - 10)
            },

            // ---- Sviatky
            spriteSwap("hol_pumpkin", "Tekvica", Category.HOLIDAY, Sprites.PUMPKIN, mapOf('Y' to 'R')),
            spriteMove("hol_ghost", "Strašidielko", Category.HOLIDAY, Sprites.GHOST, 0 to -1, 0 to 1),
            spriteSwap("hol_skull", "Lebka", Category.HOLIDAY, Sprites.SKULL, mapOf('R' to 'G')),
            FnScene("hol_bats", "Netopiere", Category.HOLIDAY, Delivery.STILL, Motion.LOOP_LEFT) { f, _, _ ->
                f.fillCircle(f.w * 0.7f, f.h * 0.3f, minOf(f.w, f.h) * 0.2f, 0xFF7000)
                val rnd = Random(70)
                repeat(maxOf(2, f.w / 6)) {
                    val x = rnd.nextInt(f.w); val y = 2 + rnd.nextInt(maxOf(1, f.h - 4))
                    f.set(x, y, 0x8A00FF); f.set(x - 1, y - 1, 0x8A00FF); f.set(x + 1, y - 1, 0x8A00FF)
                    f.set(x - 2, y, 0x8A00FF); f.set(x + 2, y, 0x8A00FF)
                }
            },
            spriteSwap("hol_egg", "Kraslica", Category.HOLIDAY, Sprites.EGG, mapOf('M' to 'C', 'Y' to 'M', 'C' to 'Y', 'G' to 'R', 'R' to 'G')),
            FnScene("hol_sk_flag", "Slovenská trikolóra", Category.HOLIDAY, Delivery.STILL, Motion.BREATHE, forString = true) { f, _, _ ->
                if (f.h == 1) {
                    for (x in 0 until f.w) f.set(x, 0, intArrayOf(0xFFFFFF, 0x0040FF, 0xFF0000)[x * 3 / f.w])
                } else {
                    val third = (f.h + 2) / 3
                    f.fillRect(0, 0, f.w, third, 0xFFFFFF)
                    f.fillRect(0, third, f.w, third, 0x0040FF)
                    f.fillRect(0, third * 2, f.w, f.h - third * 2, 0xFF0000)
                    // coat of arms: red shield, white double cross, blue hills
                    val sx = maxOf(1, f.w / 5); val sw = 7; val sy = third - 3; val sh = 10
                    f.fillRect(sx - 1, sy - 1, sw + 2, sh, 0xFFFFFF)
                    f.fillRect(sx, sy, sw, sh - 2, 0xFF0000)
                    for (k in 0 until sw / 2) f.set(sx + sw / 2 - 1 - k + 1, sy + sh - 2 + k / 2, 0xFF0000)
                    val cx = sx + sw / 2
                    f.vline(cx, sy + 1, sy + 6, 0xFFFFFF)
                    f.hline(cx - 1, cx + 1, sy + 2, 0xFFFFFF)
                    f.hline(cx - 2, cx + 2, sy + 4, 0xFFFFFF)
                    f.hline(sx + 1, sx + sw - 2, sy + 7, 0x0040FF)
                    f.set(cx, sy + 6, 0x0040FF)
                }
            },
            FnScene("hol_newyear", "Silvester – šampanské", Category.HOLIDAY, Delivery.FLIP) { f, _, i ->
                val x0 = f.w / 2 - 3
                for (y in f.h / 3 until f.h - 3) for (x in x0 until x0 + 5) f.set(x, y, 0xFFE000)
                f.fillRect(x0 + 1, f.h / 3 - 3, 3, 3, 0x00FF20)
                f.fillRect(x0 + 2, f.h - 3, 1, 2, 0xFFFFFF); f.fillRect(x0, f.h - 1, 5, 1, 0xFFFFFF)
                Draw.sprinkle(f, 75 + i, f.w * f.h / 10, intArrayOf(0xFFFFFF, 0xFFE000))
            },
            FnScene("hol_birthday", "Narodeninová torta", Category.HOLIDAY, Delivery.FLIP) { f, _, i ->
                val top = f.h / 2
                f.fillRect(2, top, f.w - 4, f.h - top - 1, 0xFF3070)
                f.fillRect(2, top + 2, f.w - 4, 1, 0xFFFFFF)
                f.fillRect(1, f.h - 1, f.w - 2, 1, 0xFFFFFF)
                var x = 4
                while (x < f.w - 4) {
                    f.vline(x, top - 4, top - 1, 0x00E8FF)
                    f.set(x, top - 5 - (if ((x + i) % 2 == 0) 1 else 0), if (i == 0) 0xFFE000 else 0xFF7000)
                    x += 4
                }
            },
        ) + iconScenes()
    }
}
