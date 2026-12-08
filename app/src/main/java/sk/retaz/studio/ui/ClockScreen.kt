package sk.retaz.studio.ui

import android.Manifest
import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import sk.retaz.studio.ble.FairyManager
import sk.retaz.studio.data.Place
import sk.retaz.studio.data.Prefs
import sk.retaz.studio.player.Player
import sk.retaz.studio.scenes.Category
import sk.retaz.studio.scenes.Scene
import sk.retaz.studio.scenes.Scenes
import sk.retaz.studio.weather.WeatherRepo
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun ClockScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val place by Prefs.place.collectAsState()
    val weather by WeatherRepo.current.collectAsState()
    val wError by WeatherRepo.error.collectAsState()
    val loading by WeatherRepo.loading.collectAsState()
    val cdDate by Prefs.countdownDate.collectAsState()
    val cdTitle by Prefs.countdownTitle.collectAsState()
    var detail by remember { mutableStateOf<Scene?>(null) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var title by remember(cdTitle) { mutableStateOf(cdTitle) }

    val locPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        scope.launch {
            val p = WeatherRepo.locate(ctx)
            if (p != null) { Prefs.setPlace(p); WeatherRepo.refresh(p) } else WeatherRepo.error.value = "Polohu sa nepodarilo zistiť – vyhľadaj mesto."
        }
    }

    LaunchedEffect(place) { if (place != null) WeatherRepo.fresh() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        SectionTitle("Hodiny")
        Hint("Čas prepočítava telefón a posiela ho do reťaze každú minútu.")
        SceneStrip(Scenes.of(Category.CLOCK)) { detail = it }
        OutlinedButton(onClick = { scope.launch { FairyManager.syncClock() } }) { Text("Nastaviť čas v reťazi podľa telefónu") }

        SectionTitle("Počasie")
        Card {
            Text(place?.name ?: "Mesto nie je nastavené", style = MaterialTheme.typography.titleSmall)
            weather?.let { w ->
                Text("${"%.0f".format(w.tempC)} °C, pocitovo ${"%.0f".format(w.feelsC)} °C, vietor ${"%.0f".format(w.windKmh)} km/h, vlhkosť ${w.humidity} %",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (loading) Hint("Načítavam…")
            wError?.let { Text(it, color = Ui.Danger, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, label = { Text("Mesto") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                Button(onClick = { scope.launch { results = WeatherRepo.search(query) } }, enabled = query.isNotBlank()) { Text("Hľadať") }
                OutlinedButton(onClick = {
                    locPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                }) { Text("Moja poloha") }
            }
            results.forEach { p ->
                Text(p.name, modifier = Modifier.fillMaxWidth().clickable {
                    Prefs.setPlace(p); results = emptyList(); query = ""
                    scope.launch { WeatherRepo.refresh(p) }
                }.padding(vertical = 8.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        SceneStrip(Scenes.of(Category.WEATHER)) { detail = it }

        SectionTitle("Odpočty")
        Card {
            Text("Vlastný odpočet", style = MaterialTheme.typography.titleSmall)
            Hint("Napr. narodeniny, dovolenka. Reťaz ukáže počet dní.")
            OutlinedTextField(title, { title = it.take(20) }, label = { Text("Názov (nepovinné)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedButton(onClick = {
                    val d = cdDate ?: LocalDate.now().plusDays(7)
                    DatePickerDialog(ctx, { _, y, m, day -> Prefs.setCountdown(LocalDate.of(y, m + 1, day), title) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                }) { Text(cdDate?.format(DateTimeFormatter.ofPattern("d. M. yyyy")) ?: "Vybrať dátum") }
                if (title != cdTitle) Button(onClick = { Prefs.setCountdown(cdDate, title) }) { Text("Uložiť") }
            }
        }
        Spacer(Modifier.height(8.dp))
        SceneStrip(Scenes.of(Category.COUNTDOWN).filter { it.id != "timer" }) { detail = it }

        SectionTitle("Minútka")
        Hint("Reťaz ukazuje zostávajúci čas a na konci nápis „ČAS!“.")
        FlowRowCompat {
            listOf(1, 3, 5, 10, 15, 20, 30, 45, 60).forEach { m -> Chip("$m min", false) { Player.startTimer(m, ctx) } }
        }
        Spacer(Modifier.height(24.dp))
    }
    detail?.let { SceneDialog(it) { detail = null } }
}

@Composable
private fun SceneStrip(scenes: List<Scene>, onPick: (Scene) -> Unit) {
    val layout by FairyManager.layout.collectAsState()
    val weather by WeatherRepo.current.collectAsState()
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        scenes.forEach { s ->
            val frames = remember(s.id, layout, weather) { previewFrames(s, sceneItem(s), layout) }
            Card(Modifier.width(120.dp), onClick = { onPick(s) }) {
                LedPreview(frames, Modifier.fillMaxWidth(), animate = false)
                Spacer(Modifier.height(6.dp))
                Text(s.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
