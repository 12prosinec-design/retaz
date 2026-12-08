package sk.retaz.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import sk.retaz.studio.ble.ConnState
import sk.retaz.studio.ble.FairyManager
import sk.retaz.studio.data.Prefs
import sk.retaz.studio.player.PlayerService
import sk.retaz.studio.player.Player

private enum class Tab(val title: String, val icon: ImageVector) {
    COLORS("Farby", Icons.Filled.Palette),
    EFFECTS("Efekty", Icons.Filled.AutoAwesome),
    PICTURES("Obrázky", Icons.Filled.Image),
    CLOCK("Hodiny", Icons.Filled.AccessTime),
    MORE("Viac", Icons.Filled.MoreHoriz),
}

@Composable
fun MainScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showConnect by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopBar(onConnect = { showConnect = true }) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Icon(t.icon, null) }, label = { Text(t.title) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (Tab.entries[tab]) {
                Tab.COLORS -> ColorScreen()
                Tab.EFFECTS -> EffectsScreen()
                Tab.PICTURES -> PicturesScreen()
                Tab.CLOCK -> ClockScreen()
                Tab.MORE -> MoreScreen()
            }
        }
    }
    if (showConnect) ConnectDialog { showConnect = false }
}

@Composable
private fun TopBar(onConnect: () -> Unit) {
    val state by FairyManager.state.collectAsState()
    val name by FairyManager.deviceName.collectAsState()
    val waiting by FairyManager.waiting.collectAsState()
    val power by FairyManager.power.collectAsState()
    val progress by FairyManager.progress.collectAsState()
    val current by Player.current.collectAsState()
    val status by Player.status.collectAsState()
    val error by FairyManager.lastError.collectAsState()
    val bright by Prefs.brightness.collectAsState()
    val scope = rememberCoroutineScope()
    var localBright by remember(bright) { mutableFloatStateOf(bright.toFloat()) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val dotColor = when (state) {
                ConnState.CONNECTED -> Ui.Green
                ConnState.CONNECTING -> Ui.Amber
                ConnState.DISCONNECTED -> if (waiting) Ui.Amber else Ui.Danger
            }
            Column(Modifier.weight(1f).clickable(onClick = onConnect)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.size(10.dp).clip(CircleShape).background(dotColor))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when (state) {
                            ConnState.CONNECTED -> name ?: "Reťaz pripojená"
                            ConnState.CONNECTING -> "Pripájam…"
                            ConnState.DISCONNECTED -> if (waiting) "Čakám na reťaz…" else "Klepni a pripoj reťaz"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                val sub = status ?: error ?: current?.let { "Svieti: ${it.title}" }
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (current != null) {
                IconButton(onClick = { Player.stop() }) { Icon(Icons.Filled.Stop, "Zastaviť") }
            }
            IconButton(onClick = { scope.launch { FairyManager.setPower(!power) } }) {
                Icon(Icons.Filled.PowerSettingsNew, "Zapnúť/vypnúť", tint = if (power) Ui.Green else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("☀", color = Ui.Amber)
            Slider(
                value = localBright,
                onValueChange = {
                    localBright = it
                    Prefs.setBrightness(it.toInt())
                    scope.launch { FairyManager.applyBrightness() }
                },
                onValueChangeFinished = { scope.launch { FairyManager.applyBrightness() } },
                valueRange = 1f..100f,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).height(32.dp),
            )
            Text("${localBright.toInt()} %", style = MaterialTheme.typography.bodySmall)
        }
        progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun ConnectDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val results by FairyManager.scanResults.collectAsState()
    val scanning by FairyManager.scanning.collectAsState()
    val state by FairyManager.state.collectAsState()
    val info by FairyManager.info.collectAsState()
    DisposableEffect(Unit) {
        if (state != ConnState.CONNECTED) FairyManager.startScan()
        onDispose { FairyManager.stopScan() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pripojenie reťaze") },
        text = {
            Column {
                if (state == ConnState.CONNECTED) {
                    Text("Pripojené: ${FairyManager.deviceName.value ?: "Hello Fairy"}")
                    info?.let { Hint("Model ${it.model}, ${it.ledCount} LED, firmvér ${it.firmware}") }
                    TextButton(onClick = { FairyManager.disconnect(); FairyManager.startScan() }) { Text("Odpojiť") }
                } else {
                    Hint(if (scanning) "Hľadám reťaze v okolí… Reťaz musí byť zapnutá a pôvodná aplikácia zatvorená." else "Hľadanie skončilo.")
                }
                LazyColumn(Modifier.height(260.dp)) {
                    items(results.sortedWith(compareByDescending<sk.retaz.studio.ble.FoundDevice> { it.isFairy }.thenByDescending { it.rssi })) { d ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                FairyManager.stopScan()
                                Prefs.setDevice(d.address, d.name)
                                FairyManager.connectAsync(d.address, d.name)
                                PlayerService.start(ctx)
                                onDismiss()
                            }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(if (d.isFairy) "✨" else "•", color = if (d.isFairy) Ui.Amber else Color.Gray)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(d.name, style = MaterialTheme.typography.bodyMedium)
                                Text("${d.address}  ·  signál ${d.rssi} dBm", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { FairyManager.startScan() }) { Text(if (scanning) "Hľadám…" else "Hľadať znova") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zavrieť") } },
    )
}
