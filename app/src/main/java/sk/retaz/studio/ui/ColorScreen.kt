package sk.retaz.studio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sk.retaz.studio.ble.FairyManager
import sk.retaz.studio.core.Motion
import sk.retaz.studio.data.ItemKind
import sk.retaz.studio.data.Prefs
import sk.retaz.studio.data.ShowItem
import sk.retaz.studio.player.ColorEffect
import sk.retaz.studio.player.Player
import sk.retaz.studio.render.Colors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Ready-made colours (name, RGB). */
val SWATCHES = listOf(
    0xFF0000 to "Červená", 0xFF5000 to "Oranžová", 0xFFB000 to "Zlatá", 0xFFFF00 to "Žltá",
    0x80FF00 to "Limetková", 0x00FF00 to "Zelená", 0x00FF90 to "Mätová", 0x00FFFF to "Tyrkysová",
    0x0090FF to "Azúrová", 0x0000FF to "Modrá", 0x6000FF to "Indigo", 0xA000FF to "Fialová",
    0xFF00FF to "Purpurová", 0xFF0080 to "Ružová", 0xFF8080 to "Lososová", 0xFFFFFF to "Biela",
    0xFFD8A0 to "Teplá biela",
)

private enum class LightStyle(val title: String) { STEADY("Svieti"), BLINK("Bliká"), BREATHE("Stmieva sa"), PULSE("Pulzuje plynule") }

@Composable
fun ColorScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val hue by Prefs.hue.collectAsState()
    val sat by Prefs.sat.collectAsState()
    val favs by Prefs.favorites.collectAsState()
    val speed by Prefs.speed.collectAsState()
    var style by remember { mutableStateOf(LightStyle.STEADY) }
    var pending by remember { mutableStateOf<Job?>(null) }
    var localSpeed by remember(speed) { mutableIntStateOf(speed) }

    val rgb = Colors.hsv(hue.toFloat(), sat / 100f, 1f)

    fun apply(h: Int, s: Int, live: Boolean) {
        Prefs.setColor(h, s)
        val color = Colors.hsv(h.toFloat(), s / 100f, 1f)
        if (live) {
            if (Player.current.value != null) Player.stop()
            scope.launch { FairyManager.setColor(h, s, fast = true) }
            return
        }
        pending?.cancel()
        pending = scope.launch {
            delay(80)
            when (style) {
                LightStyle.STEADY -> Player.play(ShowItem(ItemKind.COLOR, "Farba", color = color), ctx)
                LightStyle.BLINK -> Player.play(ShowItem(ItemKind.SCENE, "Blikajúca farba", sceneId = "solid", color = color, motion = Motion.BLINK.name), ctx)
                LightStyle.BREATHE -> Player.play(ShowItem(ItemKind.SCENE, "Stmievajúca sa farba", sceneId = "solid", color = color, motion = Motion.BREATHE.name), ctx)
                LightStyle.PULSE -> Player.play(ShowItem(ItemKind.SCENE, "Pulzujúca farba", sceneId = "solid_pulse", color = color), ctx)
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ColorDot(rgb, true, 44) {}
            Spacer(Modifier.size(12.dp))
            Column {
                Text("Vybraná farba", style = MaterialTheme.typography.titleMedium)
                Hint("Ťahaj prstom po kruhu – reťaz mení farbu hneď.")
            }
        }
        Spacer(Modifier.height(8.dp))
        ColorWheel(hue, sat, Modifier.fillMaxWidth(0.85f).align(Alignment.CenterHorizontally),
            onChange = { h, s -> apply(h, s, live = true) },
            onDone = { h, s -> apply(h, s, live = false) })

        LabeledSlider("Sýtosť (menej = belšia)", sat, 0..100, { Prefs.setColor(hue, it); scope.launch { FairyManager.setColor(hue, it, fast = true) } },
            onDone = { apply(hue, Prefs.sat.value, false) }, suffix = " %")

        SectionTitle("Ako má svietiť")
        FlowRowCompat {
            LightStyle.entries.forEach { s -> Chip(s.title, s == style) { style = s; apply(hue, sat, false) } }
        }
        Hint("Všetky režimy bežia priamo v reťazi – Bluetooth aj telefón potom môžeš vypnúť.")
        if (style != LightStyle.STEADY) {
            LabeledSlider("Rýchlosť", localSpeed, 0..100, { localSpeed = it; Prefs.setSpeed(it) },
                onDone = { scope.launch { FairyManager.applySpeed() } }, suffix = " %")
        }

        SectionTitle("Rýchly výber")
        FlowRowCompat {
            SWATCHES.forEach { (c, _) ->
                ColorDot(c, false) { apply(Colors.hue(c).toInt(), sk.retaz.studio.player.Effects.satOf(c), false) }
            }
        }

        SectionTitle("Moje obľúbené farby")
        if (favs.isEmpty()) Hint("Zatiaľ žiadne. Ulož si farby, ktoré máš rád – použije ich aj efekt „Prelínanie mojich farieb“.")
        FlowRowCompat {
            favs.forEach { c ->
                ColorDot(c, false) { apply(Colors.hue(c).toInt(), sk.retaz.studio.player.Effects.satOf(c), false) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { if (rgb !in favs) Prefs.setFavorites(favs + rgb) }) { Text("Uložiť farbu") }
            if (favs.isNotEmpty()) OutlinedButton(onClick = { Prefs.setFavorites(favs.dropLast(1)) }) { Text("Odobrať poslednú") }
        }

        SectionTitle("Biele svetlo")
        FlowRowCompat {
            listOf("Studená" to 0xFFFFFF, "Neutrálna" to 0xFFE8C8, "Teplá" to 0xFFD8A0, "Sviečková" to 0xFFB060).forEach { (n, c) ->
                Chip(n, false) { apply(Colors.hue(c).toInt(), sk.retaz.studio.player.Effects.satOf(c), false) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ColorWheel(hue: Int, sat: Int, modifier: Modifier, onChange: (Int, Int) -> Unit, onDone: (Int, Int) -> Unit) {
    var last by remember { mutableStateOf(hue to sat) }
    fun pick(pos: Offset, w: Float, h: Float): Pair<Int, Int> {
        val cx = w / 2; val cy = h / 2; val r = min(cx, cy)
        val dx = pos.x - cx; val dy = pos.y - cy
        val ang = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
        val hh = ((ang + 360f + 90f) % 360f).toInt()
        val ss = (hypot(dx, dy) / r * 100).toInt().coerceIn(0, 100)
        return hh to ss
    }
    Canvas(
        modifier
            .aspectRatio(1f)
            .pointerInput(Unit) {
                detectTapGestures { p ->
                    val v = pick(p, size.width.toFloat(), size.height.toFloat()); last = v; onDone(v.first, v.second)
                }
            }
            .pointerInput(Unit) {
                var lastSent = 0L
                detectDragGestures(
                    onDragEnd = { onDone(last.first, last.second) },
                ) { change, _ ->
                    val v = pick(change.position, size.width.toFloat(), size.height.toFloat())
                    last = v
                    val now = System.currentTimeMillis()
                    if (now - lastSent > 60) { lastSent = now; onChange(v.first, v.second) }
                }
            },
    ) {
        val r = size.minDimension / 2
        val c = center
        // hue: 0° at the top, clockwise
        val sweep = (0..12).map { i -> Colors.hsv((i * 30f + 90f) % 360f, 1f, 1f).toColor() }
        drawCircle(Brush.sweepGradient(sweep, c), r, c)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), c, r), r, c)
        val a = Math.toRadians((hue - 90).toDouble())
        val d = r * sat / 100f
        val p = Offset(c.x + (cos(a) * d).toFloat(), c.y + (sin(a) * d).toFloat())
        drawCircle(Color.Black, 15.dp.toPx(), p, style = Stroke(4.dp.toPx()))
        drawCircle(Color.White, 13.dp.toPx(), p, style = Stroke(3.dp.toPx()))
    }
}
