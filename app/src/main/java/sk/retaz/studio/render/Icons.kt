package sk.retaz.studio.render

/**
 * Small original pixel-art icons (8×8). Each row is a string; characters map to colours:
 * '.' transparent, others via [PALETTE]. The letter 'a' is replaced by a caller-supplied colour.
 */
object Icons {
    private val PALETTE = mapOf(
        'w' to 0xFFFFFF, 'k' to 0x202020, 'r' to 0xFF2030, 'R' to 0xA00818, 'p' to 0xFF6EA8,
        'o' to 0xFF8A00, 'y' to 0xFFD400, 'Y' to 0xC09000, 'g' to 0x30E040, 'G' to 0x107820,
        'b' to 0x2A7BFF, 'B' to 0x0E3A90, 'c' to 0x30E8FF, 'v' to 0x9A48FF, 'n' to 0x8A5A2A,
        'N' to 0x5A3612, 's' to 0xB8C0CC, 'S' to 0x6A7280, 'e' to 0xFFE0B8,
    )

    class Icon(val id: String, val title: String, rows: List<String>) {
        val w = rows.maxOf { it.length }
        val h = rows.size
        private val px = Array(h) { y -> CharArray(w) { x -> rows[y].getOrElse(x) { '.' } } }
        fun at(x: Int, y: Int): Char = px[y.coerceIn(0, h - 1)][x.coerceIn(0, w - 1)]
    }

    val HEART = Icon("heart", "Srdce", listOf(
        ".rr..rr.", "rwrrrrrr", "rrrrrrrr", "rrrrrrrr", ".rrrrrr.", "..rrrr..", "...rr...", "........",
    ))
    val STAR = Icon("star", "Hviezda", listOf(
        "...y....", "...y....", "..yyy...", "yyyyyyy.", ".yyyyy..", "..yyy...", ".yy.yy..", ".y...y..",
    ))
    val SMILE = Icon("smile", "Smajlík", listOf(
        "..yyyy..", ".yyyyyy.", "yykyykyy", "yyyyyyyy", "ykyyyyky", "yykkkkyy", ".yyyyyy.", "..yyyy..",
    ))
    val NOTE = Icon("note", "Nota", listOf(
        "...aaaa.", "...a..a.", "...a..a.", "...a..a.", ".aaa.aa.", "aaaaaaa.", "aaa.aa..", "........",
    ))
    val SUN = Icon("sun", "Slnko", listOf(
        "y..y..y.", ".y.y.y..", "..yyy...", "yyyyyyy.", "..yyy...", ".y.y.y..", "y..y..y.", "........",
    ))
    val MOON = Icon("moon", "Mesiac", listOf(
        "..eee...", ".ee.....", "ee......", "ee......", "ee......", ".ee...e.", "..eeee..", "........",
    ))
    val SNOWFLAKE = Icon("snow", "Vločka", listOf(
        "...c....", ".c.c.c..", "..ccc...", "ccccccc.", "..ccc...", ".c.c.c..", "...c....", "........",
    ))
    val GIFT = Icon("gift", "Darček", listOf(
        ".y..y...", "..yy....", "rrryrrr.", "rrryrrr.", "yyyyyyy.", "rrryrrr.", "rrryrrr.", "........",
    ))
    val CAKE = Icon("cake", "Torta", listOf(
        "..y.y.y.", "..r.r.r.", ".pppppp.", ".wpwpwp.", "pppppppp", "nnnnnnnn", "NNNNNNNN", "........",
    ))
    val TREE = Icon("tree", "Stromček", listOf(
        "...y....", "...g....", "..gGg...", ".grgGg..", "..gGb...", ".gGygGg.", "ggrgGbgg", "...n....",
    ))
    val BELL = Icon("bell", "Zvonček", listOf(
        "...y....", "..yyy...", ".yyyyy..", ".yyyyy..", ".yyyyy..", "yyyyyyy.", "...Y....", "........",
    ))
    val COFFEE = Icon("coffee", "Káva", listOf(
        "..s.s...", ".s.s....", "wwwwww..", "wnnnnwww", "wnnnnw.w", "wnnnnwww", ".wwww...", "........",
    ))
    val BEER = Icon("beer", "Pivo", listOf(
        ".wwww...", "wwwwww..", "yyyyyyww", "yYyyyy.w", "yyyYyy.w", "yyyyyyww", "yyyyyy..", "........",
    ))
    val HOME = Icon("home", "Domov", listOf(
        "...r....", "..rrr...", ".rrrrr..", "rrrrrrr.", ".wwwww..", ".wbwnw..", ".wwwnw..", "........",
    ))
    val MAIL = Icon("mail", "Správa", listOf(
        "........", "wwwwwwww", "wwswwsww", "wswsswsw", "wsswwssw", "wwwwwwww", "........", "........",
    ))
    val PHONE = Icon("phone", "Telefón", listOf(
        "gg......", "ggg.....", ".gg.....", ".gg.....", "..gg....", "...ggg..", "....ggg.", ".....gg.",
    ))
    val FIRE = Icon("fire", "Oheň", listOf(
        "...r....", "..rr..r.", ".rrro.r.", ".rroorr.", "rrooyorr", "rroyyorr", ".roooor.", "..rrrr..",
    ))
    val BOLT = Icon("bolt", "Blesk", listOf(
        "....yy..", "...yy...", "..yy....", ".yyyyy..", "...yy...", "..yy....", ".yy.....", ".y......",
    ))
    val CHECK = Icon("check", "Fajka", listOf(
        "........", "......g.", ".....gg.", "g...gg..", "gg.gg...", ".ggg....", "..g.....", "........",
    ))
    val WARN = Icon("warn", "Pozor", listOf(
        "...y....", "..yky...", "..yky...", ".yykyy..", ".yykyy..", "yyyyyyy.", "yyykyyy.", "........",
    ))
    val PUMPKIN = Icon("pumpkin", "Tekvica", listOf(
        "...G....", "..oGoo..", ".oooooo.", "oyoooyoo", "oooyoooo", "oyyyyyoo", ".oooooo.", "........",
    ))
    val GHOST = Icon("ghost", "Strašidlo", listOf(
        "..www...", ".wwwww..", "wwkwkww.", "wwwwwww.", "wwwkwww.", "wwwwwww.", "w.ww.ww.", "........",
    ))
    val GAMEPAD = Icon("gamepad", "Hra", listOf(
        "........", ".vvvvvv.", "vvwvvrvv", "vwwwvvvv", "vvwvvvrv", "vvvvvvvv", "vv....vv", "........",
    ))
    val BALL = Icon("ball", "Lopta", listOf(
        "..wwww..", ".wkkwww.", "wwkkwwkw", "wwwwwkkw", "wkwwwwww", "wkkwwkkw", ".wwwwkk.", "..wwww..",
    ))
    val WIFI = Icon("wifi", "Wi-Fi", listOf(
        "........", ".cccccc.", "c......c", "..cccc..", ".c....c.", "...cc...", "...cc...", "........",
    ))
    val CLOCK = Icon("clock", "Hodiny", listOf(
        "..wwww..", ".w..a.w.", "w...a..w", "w...aa.w", "w......w", "w......w", ".w....w.", "..wwww..",
    ))
    val MIC = Icon("mic", "Mikrofón", listOf(
        "...rr...", "..rrrr..", "..rwrr..", "..rrrr..", ".s.rr.s.", "..s..s..", "...ss...", "..ssss..",
    ))
    val CAR = Icon("car", "Auto", listOf(
        "........", "..rrrr..", ".rcccrr.", "rrrrrrrr", "rwrrrrwr", "rrrrrrrr", ".kk..kk.", "........",
    ))

    val ALL: List<Icon> = listOf(
        HEART, STAR, SMILE, NOTE, SUN, MOON, SNOWFLAKE, GIFT, CAKE, TREE, BELL, COFFEE, BEER, HOME, MAIL,
        PHONE, FIRE, BOLT, CHECK, WARN, PUMPKIN, GHOST, GAMEPAD, BALL, WIFI, CLOCK, MIC, CAR,
    )

    fun byId(id: String?): Icon? = ALL.firstOrNull { it.id == id }

    /** Draws [icon] scaled to [size] px (nearest neighbour) with its top-left at x,y. */
    fun draw(f: Frame, icon: Icon, x: Int, y: Int, size: Int, accent: Int = 0xFFFFFF, brightness: Float = 1f) {
        if (size <= 0) return
        for (yy in 0 until size) for (xx in 0 until size) {
            val ch = icon.at(xx * icon.w / size, yy * icon.h / size)
            if (ch == '.') continue
            val c = if (ch == 'a') accent else PALETTE[ch] ?: accent
            f.set(x + xx, y + yy, if (brightness >= 1f) c else Colors.scale(c, brightness))
        }
    }
}
