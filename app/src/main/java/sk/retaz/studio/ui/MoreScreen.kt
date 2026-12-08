package sk.retaz.studio.ui

import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.launch
import sk.retaz.studio.ble.FairyManager
import sk.retaz.studio.core.Layout
import sk.retaz.studio.data.ItemKind
import sk.retaz.studio.data.Prefs
import sk.retaz.studio.player.NotifyService
import sk.retaz.studio.player.Player

private fun hm(m: Int) = "%d:%02d".format(m / 60, m % 60)

@Composable
fun MoreScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val playlist by Prefs.playlist.collectAsState()
    val shuffle by Prefs.shuffle.collectAsState()
    val running by Player.playlistRunning.collectAsState()
    val schedule by Prefs.schedule.collectAsState()
    val notifyOn by Prefs.notifyEnabled.collectAsState()
    val notifyApps by Prefs.notifyApps.collectAsState()
    val notifyColor by Prefs.notifyColor.collectAsState()
    val layoutOverride by Prefs.layoutOverride.collectAsState()
    val flipX by Prefs.flipX.collectAsState()
    val flipY by Prefs.flipY.collectAsState()
    val pacing by Prefs.pacing.collectAsState()
    val use24h by Prefs.use24h.collectAsState()
    val autoConnect by Prefs.autoConnect.collectAsState()
    val keepAwake by Prefs.keepAwake.collectAsState()
    val resume by Prefs.resumeOnStart.collectAsState()
    val info by FairyManager.info.collectAsState()
    val layout by FairyManager.layout.collectAsState()
    var sleepMsg by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        // ---- playlist -------------------------------------------------------
        SectionTitle("Playlist (prehrávanie za sebou)")
        if (playlist.isEmpty()) Hint("Prázdny. Pridaj obrázky, hodiny či efekty tlačidlom „Do playlistu“ na karte Obrázky.")
        playlist.forEachIndexed { i, item ->
            Card(Modifier.padding(vertical = 3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            when (item.kind) {
                                ItemKind.SCENE -> "obrázok"; ItemKind.IMAGE -> "môj obrázok"; ItemKind.EFFECT -> "efekt"
                                ItemKind.PRESET -> "vstavaný efekt"; ItemKind.COLOR -> "farba"
                            } + " · ${item.durationSec} s",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = {
                        val next = listOf(15, 30, 60, 120, 300, 600).let { o -> o[(o.indexOf(item.durationSec) + 1) % o.size] }
                        Prefs.setPlaylist(playlist.toMutableList().also { it[i] = item.copy(durationSec = next) })
                    }) { Text("⏱") }
                    if (i > 0) TextButton(onClick = {
                        Prefs.setPlaylist(playlist.toMutableList().also { val t = it[i - 1]; it[i - 1] = it[i]; it[i] = t })
                    }) { Text("▲") }
                    TextButton(onClick = { Prefs.setPlaylist(playlist.filterIndexed { j, _ -> j != i }) }) { Text("✕", color = Ui.Danger) }
                }
            }
        }
        if (playlist.isNotEmpty()) {
            Hint("⏱ mení dĺžku zobrazenia, ▲ posúva vyššie.")
            SwitchRow("Náhodné poradie", shuffle) { Prefs.setShuffle(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (running) OutlinedButton(onClick = { Player.stop() }) { Text("Zastaviť") }
                else Button(onClick = { Player.playPlaylist(ctx) }) { Text("Spustiť playlist") }
                TextButton(onClick = { Prefs.setPlaylist(emptyList()) }) { Text("Vymazať všetko") }
            }
        }

        // ---- sleep timer ------------------------------------------------------
        SectionTitle("Vypnúť o…")
        Hint("Reťaz sa sama vypne po zvolenom čase (časovač beží v reťazi).")
        FlowRowCompat {
            listOf(15, 30, 60, 90, 120, 240).forEach { m ->
                Chip(if (m < 60) "$m min" else "${m / 60}${if (m % 60 != 0) ",5" else ""} h", false) {
                    scope.launch { sleepMsg = if (FairyManager.countdownOff(m)) "Reťaz sa vypne o ${hm(m)} h" else "Reťaz nie je pripojená" }
                }
            }
        }
        sleepMsg?.let { Hint(it) }

        // ---- schedule ---------------------------------------------------------
        SectionTitle("Automatické zapínanie")
        SwitchRow("Zapínať a vypínať podľa času", schedule.enabled,
            "Telefón musí byť v dosahu a aplikácia spustená na pozadí.") { Prefs.setSchedule(schedule.copy(enabled = it)) }
        if (schedule.enabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    TimePickerDialog(ctx, { _, h, m -> Prefs.setSchedule(schedule.copy(onMinute = h * 60 + m)) }, schedule.onMinute / 60, schedule.onMinute % 60, true).show()
                }) { Text("Zapnúť o ${hm(schedule.onMinute)}") }
                OutlinedButton(onClick = {
                    TimePickerDialog(ctx, { _, h, m -> Prefs.setSchedule(schedule.copy(offMinute = h * 60 + m)) }, schedule.offMinute / 60, schedule.offMinute % 60, true).show()
                }) { Text("Vypnúť o ${hm(schedule.offMinute)}") }
            }
            Hint("Po zapnutí sa zobrazí to, čo svietilo naposledy.")
        }

        // ---- notifications ------------------------------------------------------
        SectionTitle("Upozornenia z telefónu")
        val granted = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        SwitchRow("Bliknúť pri správe alebo hovore", notifyOn, if (granted) null else "Najprv povoľ prístup k upozorneniam.") {
            Prefs.setNotify(it)
            if (it && !granted) {
                val i = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                runCatching { ctx.startActivity(i) }
            }
        }
        if (notifyOn) {
            if (!granted) OutlinedButton(onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }) { Text("Povoliť prístup k upozorneniam") }
            Hint("Aplikácie (keď nevyberieš žiadnu, reaguje na všetky):")
            FlowRowCompat {
                NotifyService.COMMON_APPS.forEach { (pkg, name) ->
                    Chip(name, pkg in notifyApps) {
                        Prefs.setNotify(true, if (pkg in notifyApps) notifyApps - pkg else notifyApps + pkg)
                    }
                }
            }
            Hint("Farba bliknutia (hovor bliká vždy zelenou):")
            FlowRowCompat { SWATCHES.take(16).forEach { (c, _) -> ColorDot(c, c == notifyColor, 28) { Prefs.setNotify(true, color = c) } } }
            TextButton(onClick = { Player.flash(notifyColor) }) { Text("Vyskúšať") }
        }

        // ---- settings -----------------------------------------------------------
        SectionTitle("Nastavenia reťaze")
        info?.let { Hint("Pripojený model: ${it.model}, ${it.ledCount} LED (${it.columns} × ${it.rows}), firmvér ${it.firmware}") }
        Hint("Rozmer: ${layout.cols} × ${layout.rows}")
        FlowRowCompat {
            Chip("Automaticky", layoutOverride == "auto") { Prefs.setLayoutOverride("auto") }
            Layout.PRESETS.forEach { (name, l) ->
                val v = "${l.cols}x${l.rows}"
                Chip(name, layoutOverride == v) { Prefs.setLayoutOverride(v) }
            }
        }
        SwitchRow("Zrkadliť vodorovne", flipX, "Ak sú obrázky obrátené zľava doprava") { Prefs.setFlip(it, flipY) }
        SwitchRow("Prevrátiť zvislo", flipY, "Ak sú obrázky hore nohami") { Prefs.setFlip(flipX, it) }
        Hint("Rýchlosť prenosu obrázkov (ak sa obrázky zobrazujú zle, zvoľ Bezpečná):")
        FlowRowCompat {
            listOf("SAFE" to "Bezpečná", "FAST" to "Rýchla", "TURBO" to "Turbo").forEach { (k, n) -> Chip(n, pacing == k) { Prefs.setPacing(k) } }
        }
        SwitchRow("24-hodinový čas", use24h) { Prefs.set24h(it) }
        SwitchRow("Automaticky sa pripojiť", autoConnect, "Po spustení aplikácie sa pripojí k poslednej reťazi") { Prefs.setAutoConnect(it) }
        SwitchRow("Bežať aj so zhasnutou obrazovkou", keepAwake, "Potrebné pre hodiny, počasie a efekty z telefónu") { Prefs.setKeepAwake(it) }
        SwitchRow("Po spustení pokračovať", resume, "Obnoví hodiny alebo efekt, ktorý bežal naposledy") { Prefs.setResume(it) }
        TextButton(onClick = { FairyManager.disconnect(); Prefs.forgetDevice() }) { Text("Zabudnúť reťaz", color = Ui.Danger) }

        SectionTitle("O aplikácii")
        Hint("Svetelná reťaz – ovládanie svetiel Hello Fairy cez Bluetooth. Počasie: Open-Meteo.com. Pôvodná aplikácia Hello Fairy musí byť zatvorená, inak sa reťaz nepripojí.")
        Spacer(Modifier.height(24.dp))
    }
}
