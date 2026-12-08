package sk.retaz.studio.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import sk.retaz.studio.ble.FairyManager
import sk.retaz.studio.core.Fairy
import sk.retaz.studio.data.ItemKind
import sk.retaz.studio.data.Prefs
import sk.retaz.studio.data.ShowItem
import sk.retaz.studio.player.ColorEffect
import sk.retaz.studio.player.Effects
import sk.retaz.studio.player.Player
import sk.retaz.studio.core.Motion
import sk.retaz.studio.render.Colors
import sk.retaz.studio.scenes.Scenes

/** Names of the light's built-in effects that are known; the rest are numbered. */
val PRESET_NAMES = mapOf(
    8 to "Modrá s ružovými iskrami", 17 to "Ohňostroj", 18 to "Vianoce", 20 to "Halloween",
    39 to "Oslava (modrá-biela-červená)", 40 to "Červená a zlatá", 41 to "Modro-biele rozplývanie",
    46 to "Valentín", 47 to "Deň sv. Patrika", 48 to "Jarný deň", 50 to "Cukrová palička",
    54 to "Snehový deň", 56 to "Modré iskry", 57 to "Biele iskry",
)

/** Effects stored in the light: scene id, optional motion for the "solid" picture, "Title – description". */
private val STANDALONE: List<Triple<String, Motion?, String>> = listOf(
    Triple("solid", Motion.BREATHE, "Stmievanie – vybraná farba sa stmieva a rozsvecuje"),
    Triple("solid_pulse", null, "– vybraná farba plynulo zhasína a rozsvecuje sa"),
    Triple("solid", Motion.BLINK, "Blikanie – vybraná farba bliká"),
    Triple("solid_flash", null, "– vybraná farba sa zapína a vypína"),
    Triple("fade_complement", null, "– vybraná a opačná farba sa prelínajú"),
    Triple("rainbow_h", null, "– dúha beží po reťazi dookola"),
    Triple("fade_xmas", null, "– červená a zelená sa pomaly prelínajú"),
    Triple("flip_police", null, "– striedanie červenej a modrej"),
    Triple("fade_ocean", null, "– modrá a tyrkysová ako vlny"),
    Triple("fade_aurora", null, "– zelená a fialová"),
    Triple("fade_candle", null, "– teplá oranžová a žltá"),
    Triple("fade_heart", null, "– červená pulzuje"),
    Triple("fade_twinkle", null, "– farebné bodky sa rozsvecujú a zhasínajú"),
)

private val MUSIC_MODES = listOf(1 to "Dúhový rytmus", 2 to "Pulz", 3 to "Vlna", 4 to "Spektrum")

@Composable
fun EffectsScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by Player.current.collectAsState()
    val preview by Effects.preview.collectAsState()
    val speed by Prefs.speed.collectAsState()
    var localSpeed by remember(speed) { mutableIntStateOf(speed) }
    var showAllPresets by remember { mutableStateOf(false) }
    var musicMode by remember { mutableIntStateOf(1) }
    var sensitivity by remember { mutableIntStateOf(70) }
    var pendingMic by remember { mutableStateOf(false) }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok && pendingMic) Player.play(ShowItem(ItemKind.EFFECT, ColorEffect.MUSIC_PHONE.title, effect = ColorEffect.MUSIC_PHONE.name), ctx)
        pendingMic = false
    }

    fun playEffect(e: ColorEffect) {
        if (e == ColorEffect.MUSIC_PHONE &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingMic = true
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        Player.play(ShowItem(ItemKind.EFFECT, e.title, effect = e.name), ctx)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        LabeledSlider("Rýchlosť efektov", localSpeed, 0..100, { localSpeed = it; Prefs.setSpeed(it) },
            onDone = { scope.launch { FairyManager.applySpeed() } }, suffix = " %")

        SectionTitle("Efekty bez telefónu")
        Hint("Uložia sa do reťaze a bežia ďalej, aj keď vypneš Bluetooth alebo telefón.")
        STANDALONE.forEach { (id, motion, desc) ->
            val scene = Scenes.byId(id) ?: return@forEach
            val active = current?.kind == ItemKind.SCENE && current?.sceneId == id && current?.motion == motion?.name
            Card(Modifier.padding(vertical = 4.dp), onClick = {
                Player.play(ShowItem(ItemKind.SCENE, if (motion == null) scene.title else desc.substringBefore(" –"), sceneId = id,
                    color = Colors.hsv(Prefs.hue.value.toFloat(), Prefs.sat.value / 100f, 1f), motion = motion?.name), ctx)
            }) {
                Column {
                    Text(if (motion == null) scene.title else desc.substringBefore(" –"), style = MaterialTheme.typography.titleSmall,
                        color = if (active) Ui.Cyan else MaterialTheme.colorScheme.onSurface)
                    Text(desc.substringAfter("– "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        SectionTitle("Efekty z telefónu")
        Hint("⚠ Riadi ich telefón – zastavia sa, keď vypneš Bluetooth alebo sa vzdiališ. Na celú noc použi efekty bez telefónu vyššie.")
        ColorEffect.entries.forEach { e ->
            val active = current?.kind == ItemKind.EFFECT && current?.effect == e.name
            Card(Modifier.padding(vertical = 4.dp), onClick = { playEffect(e) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.title, style = MaterialTheme.typography.titleSmall, color = if (active) Ui.Cyan else MaterialTheme.colorScheme.onSurface)
                        Text(e.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (active) preview?.let { ColorDot(it, false, 26) {} }
                }
            }
        }

        SectionTitle("Hudba – mikrofón reťaze")
        Hint("Reťaz počúva hudbu vlastným mikrofónom a bliká do rytmu. Telefón nie je potrebný.")
        FlowRowCompat { MUSIC_MODES.forEach { (m, n) -> Chip(n, m == musicMode) { musicMode = m } } }
        LabeledSlider("Citlivosť", sensitivity, 1..100, { sensitivity = it }, suffix = " %")
        Button(onClick = {
            Player.stop()
            scope.launch {
                FairyManager.setMusic(Fairy.music(musicMode, sensitivity, Prefs.brightness.value, Prefs.hue.value, Prefs.sat.value, autoColor = true))
            }
        }) { Text("Zapnúť hudobný režim") }

        SectionTitle("Vstavané efekty reťaze")
        Hint("Bežia priamo v reťazi, aj keď je telefón vypnutý. Počet efektov závisí od modelu.")
        val numbers = if (showAllPresets) (1..130).toList() else ((1..7) + PRESET_NAMES.keys).distinct().sorted()
        numbers.forEach { n ->
            val active = current?.kind == ItemKind.PRESET && current?.preset == n
            Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Card(onClick = { Player.play(ShowItem(ItemKind.PRESET, PRESET_NAMES[n] ?: "Efekt $n", preset = n), ctx) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$n", style = MaterialTheme.typography.labelLarge, color = Ui.Amber, modifier = Modifier.size(36.dp, 20.dp))
                        Text(PRESET_NAMES[n] ?: "Efekt č. $n", color = if (active) Ui.Cyan else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showAllPresets = !showAllPresets }) {
                Text(if (showAllPresets) "Ukázať len pomenované" else "Ukázať všetkých 130")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
