package sk.retaz.studio.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sk.retaz.studio.ble.FairyManager
import sk.retaz.studio.core.Layout
import sk.retaz.studio.core.Motion
import sk.retaz.studio.data.ItemKind
import sk.retaz.studio.data.Prefs
import sk.retaz.studio.data.ShowItem
import sk.retaz.studio.player.Player
import sk.retaz.studio.render.AnimFrame
import sk.retaz.studio.render.FitMode
import sk.retaz.studio.render.Frame
import sk.retaz.studio.render.Imaging
import sk.retaz.studio.scenes.Category
import sk.retaz.studio.scenes.Delivery
import sk.retaz.studio.scenes.Scene
import sk.retaz.studio.scenes.Scenes
import java.io.File

/** Categories shown on the Pictures tab (clocks & weather have their own tab). */
private val PICTURE_CATEGORIES = Category.entries.filter { it != Category.CLOCK && it != Category.WEATHER && it != Category.COUNTDOWN }

/** Renders a preview of [scene] for the given layout. */
fun previewFrames(scene: Scene, item: ShowItem, l: Layout): List<Frame> = runCatching {
    val ctx = Player.contextFor(item, l.cols, l.rows, 0)
    (0 until scene.frameCount).map { scene.render(ctx, it) }
}.getOrDefault(emptyList())

fun sceneItem(scene: Scene, motion: Motion? = null, text: String = "", color: Int = Prefs.hue.value.let { sk.retaz.studio.render.Colors.hsv(it.toFloat()) }) =
    ShowItem(ItemKind.SCENE, scene.title, sceneId = scene.id, motion = motion?.name, text = text, color = color)

@Composable
fun PicturesScreen() {
    val layout by FairyManager.layout.collectAsState()
    var category by remember { mutableStateOf<Category?>(null) }
    var detail by remember { mutableStateOf<Scene?>(null) }
    var showGallery by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }

    val scenes = remember(category, layout.isString) {
        val base = if (category == null) Scenes.ALL.filter { it.category in PICTURE_CATEGORIES } else Scenes.of(category!!)
        if (layout.isString) base.filter { it.forString } .ifEmpty { base } else base
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chip("Všetko (${Scenes.ALL.count { it.category in PICTURE_CATEGORIES }})", category == null) { category = null }
            PICTURE_CATEGORIES.forEach { c -> Chip(c.title, c == category) { category = c } }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showGallery = true }) { Text("Moje obrázky a GIFy") }
                    OutlinedButton(onClick = { showEditor = true }) { Text("Nakresliť") }
                }
            }
            items(scenes, key = { it.id }) { s ->
                val frames = remember(s.id, layout) { previewFrames(s, sceneItem(s), layout) }
                Card(onClick = { detail = s }) {
                    LedPreview(frames, Modifier.fillMaxWidth(), animate = false)
                    Spacer(Modifier.height(6.dp))
                    Text(s.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val tag = when (s.delivery) { Delivery.STILL -> null; Delivery.FLIP -> "animácia"; Delivery.LIVE -> "živé z telefónu" }
                    if (tag != null) Text(tag, style = MaterialTheme.typography.labelSmall, color = Ui.Amber)
                }
            }
        }
    }
    detail?.let { SceneDialog(it) { detail = null } }
    if (showGallery) GalleryDialog { showGallery = false }
    if (showEditor) EditorDialog { showEditor = false }
}

@Composable
fun SceneDialog(scene: Scene, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val layout by FairyManager.layout.collectAsState()
    val customText by Prefs.customText.collectAsState()
    var motion by remember { mutableStateOf(scene.motion) }
    var text by remember { mutableStateOf(customText) }
    var color by remember { mutableIntStateOf(sk.retaz.studio.render.Colors.hsv(Prefs.hue.value.toFloat(), Prefs.sat.value / 100f)) }
    val item = sceneItem(scene, if (scene.delivery == Delivery.FLIP) null else motion, text, color)
    val frames = remember(scene.id, layout, text, color) { previewFrames(scene, item, layout) }
    var added by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(scene.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                LedPreview(frames, Modifier.fillMaxWidth(), motion = if (scene.delivery == Delivery.STILL || scene.delivery == Delivery.LIVE) motion else Motion.STILL)
                Hint(
                    when (scene.delivery) {
                        Delivery.STILL -> "Obrázok sa nahrá do reťaze a hýbe sa sám – telefón potom nie je potrebný."
                        Delivery.FLIP -> "Dva obrázky, ktoré reťaz sama strieda."
                        Delivery.LIVE -> "Telefón obrázok priebežne obnovuje (každých ${scene.refreshSec} s)."
                    },
                )
                if (scene.usesText) {
                    OutlinedTextField(text, { text = it.take(60) }, label = { Text("Text") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (scene.usesColor) {
                    SectionTitle("Farba")
                    FlowRowCompat { SWATCHES.forEach { (c, _) -> ColorDot(c, c == color, 30) { color = c } } }
                }
                if (scene.delivery != Delivery.FLIP) {
                    SectionTitle("Pohyb")
                    MotionPicker(motion, layout.isString) { motion = it }
                }
                if (added) Hint("Pridané do playlistu ✔")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (scene.usesText) Prefs.setCustomText(text)
                Player.play(item, ctx)
                onDismiss()
            }) { Text("Zobraziť na reťazi") }
        },
        dismissButton = {
            TextButton(onClick = {
                if (scene.usesText) Prefs.setCustomText(text)
                Prefs.setPlaylist(Prefs.playlist.value + item)
                added = true
            }) { Text("Do playlistu") }
        },
    )
}

@Composable
private fun GalleryDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val layout by FairyManager.layout.collectAsState()
    var files by remember { mutableStateOf(Imaging.listSaved(ctx)) }
    var fit by remember { mutableStateOf(FitMode.CROP) }
    var busy by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<File?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            withContext(Dispatchers.IO) {
                val frames = runCatching { Imaging.load(ctx, uri, layout.cols, layout.rows, fit) }.getOrDefault(emptyList())
                if (frames.isNotEmpty()) Imaging.saveFrames(ctx, frames)
            }
            files = Imaging.listSaved(ctx)
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Moje obrázky") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Hint("Vyber fotku alebo GIF z telefónu. Zmenší sa na ${layout.cols} × ${layout.rows} bodov. GIF s 2 obrázkami beží priamo v reťazi, dlhší GIF prehráva telefón.")
                FlowRowCompat { FitMode.entries.forEach { m -> Chip(when (m) { FitMode.CROP -> "Orezať"; FitMode.FIT -> "Celý"; FitMode.STRETCH -> "Roztiahnuť" }, m == fit) { fit = m } } }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy) {
                    Text(if (busy) "Spracúvam…" else "Pridať z galérie")
                }
                files.forEach { f ->
                    val frames = remember(f.path, layout) { Imaging.loadSaved(f.path, layout.cols, layout.rows).map { it.frame } }
                    Card(Modifier.padding(vertical = 4.dp), onClick = { selected = f }) {
                        Row {
                            LedPreview(frames, Modifier.fillMaxWidth(0.4f))
                            Spacer(Modifier.padding(6.dp))
                            Column {
                                Text(if (frames.size > 1) "Animácia (${frames.size} snímok)" else "Obrázok", style = MaterialTheme.typography.bodyMedium)
                                if (selected == f) {
                                    TextButton(onClick = {
                                        Player.play(ShowItem(ItemKind.IMAGE, "Môj obrázok", imagePath = f.path), ctx); onDismiss()
                                    }) { Text("Zobraziť") }
                                    TextButton(onClick = {
                                        Prefs.setPlaylist(Prefs.playlist.value + ShowItem(ItemKind.IMAGE, "Môj obrázok", imagePath = f.path))
                                    }) { Text("Do playlistu") }
                                    TextButton(onClick = { f.delete(); files = Imaging.listSaved(ctx); selected = null }) { Text("Zmazať", color = Ui.Danger) }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Zavrieť") } },
    )
}

@Composable
private fun EditorDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val layout by FairyManager.layout.collectAsState()
    val frame = remember(layout) { Frame(layout.cols, layout.rows) }
    var version by remember { mutableIntStateOf(0) }
    var pen by remember { mutableIntStateOf(0xFF0000) }
    var motion by remember { mutableStateOf(Motion.STILL) }
    val palette = SWATCHES.map { it.first } + 0x000000

    fun paint(pos: Offset, size: Size) {
        val cell = minOf(size.width / frame.w, size.height / frame.h)
        val x = (pos.x / cell).toInt(); val y = (pos.y / cell).toInt()
        if (frame.inside(x, y) && frame.px[y * frame.w + x] != pen) {
            frame.set(x, y, pen); version++
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kreslenie") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Hint("Kresli prstom. Čierna = zhasnuté svetielko.")
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(frame.w.toFloat() / frame.h)
                        .pointerInput(frame) {
                            detectTapGestures { paint(it, Size(size.width.toFloat(), size.height.toFloat())) }
                        }
                        .pointerInput(frame) {
                            detectDragGestures { change, _ -> paint(change.position, Size(size.width.toFloat(), size.height.toFloat())) }
                        },
                ) {
                    if (version < 0) return@Canvas
                    val cell = minOf(size.width / frame.w, size.height / frame.h)
                    drawRect(Color(0xFF05060A))
                    for (y in 0 until frame.h) for (x in 0 until frame.w) {
                        val c = frame.px[y * frame.w + x]
                        drawCircle(
                            if (c == 0) Color(0xFF1C1F28) else c.toColor(),
                            cell * if (c == 0) 0.25f else 0.42f,
                            Offset((x + 0.5f) * cell, (y + 0.5f) * cell),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRowCompat { palette.forEach { c -> ColorDot(if (c == 0) 0x202020 else c, c == pen, 28) { pen = c } } }
                SectionTitle("Pohyb")
                MotionPicker(motion, layout.isString) { motion = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { frame.fill(0); version++ }) { Text("Vymazať") }
                    TextButton(onClick = { frame.fill(pen); version++ }) { Text("Vyplniť farbou") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val path = Imaging.saveFrames(ctx, listOf(AnimFrame(frame.copy(), 0)))
                Player.play(ShowItem(ItemKind.IMAGE, "Môj obrázok", imagePath = path, motion = motion.name), ctx)
                onDismiss()
            }) { Text("Uložiť a zobraziť") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zrušiť") } },
    )
}
