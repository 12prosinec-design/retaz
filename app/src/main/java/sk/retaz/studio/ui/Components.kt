package sk.retaz.studio.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import sk.retaz.studio.core.Motion
import sk.retaz.studio.core.Quantizer
import sk.retaz.studio.render.Frame
import kotlin.math.min
import kotlin.math.sin

fun Int.toColor(): Color = Color(0xFF000000 or (this.toLong() and 0xFFFFFF))

/**
 * Shows a picture the way the LED chain will show it: one round dot per LED,
 * with the light's colour limits applied and the chosen motion simulated.
 */
@Composable
fun LedPreview(
    frames: List<Frame>,
    modifier: Modifier = Modifier,
    motion: Motion = Motion.STILL,
    simulate: Boolean = true,
    animate: Boolean = true,
) {
    if (frames.isEmpty()) return
    val shown = remember(frames, simulate) { if (simulate) frames.map { Quantizer.simulate(it) } else frames }
    val w = shown[0].w; val h = shown[0].h
    val moving = animate && (motion != Motion.STILL || shown.size > 1)
    val t: State<Float> = if (moving) {
        rememberInfiniteTransition(label = "led").animateFloat(
            0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), label = "t",
        )
    } else remember { mutableFloatStateOf(0f) }
    val ratio = (w.toFloat() / h).coerceIn(0.5f, 8f)
    Canvas(
        modifier
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF05060A)),
    ) {
        val tv = t.value
        val cell = min(size.width / w, size.height / h)
        val ox = (size.width - cell * w) / 2; val oy = (size.height - cell * h) / 2
        val frame = if (shown.size > 1) shown[((tv * 4).toInt()) % shown.size] else shown[0]
        val shiftSteps = (tv * maxOf(w, h) * 2).toInt()
        val level = when (motion) {
            Motion.BLINK -> if (((tv * 8).toInt()) % 2 == 0) 1f else 0.08f
            Motion.BREATHE -> 0.15f + 0.85f * (0.5f + 0.5f * sin(tv * 4 * Math.PI.toFloat()))
            else -> 1f
        }
        for (y in 0 until h) for (x in 0 until w) {
            var sx = x; var sy = y
            var visible = true
            when (motion) {
                Motion.LOOP_LEFT -> sx = Math.floorMod(x + shiftSteps, w)
                Motion.LOOP_RIGHT -> sx = Math.floorMod(x - shiftSteps, w)
                Motion.LOOP_UP -> sy = Math.floorMod(y + shiftSteps, h)
                Motion.LOOP_DOWN -> sy = Math.floorMod(y - shiftSteps, h)
                Motion.LEFT -> { sx = x + w - Math.floorMod(shiftSteps, 2 * w); visible = sx in 0 until w }
                Motion.RIGHT -> { sx = x - w + Math.floorMod(shiftSteps, 2 * w); visible = sx in 0 until w }
                Motion.UP -> { sy = y + h - Math.floorMod(shiftSteps, 2 * h); visible = sy in 0 until h }
                Motion.DOWN -> { sy = y - h + Math.floorMod(shiftSteps, 2 * h); visible = sy in 0 until h }
                else -> {}
            }
            val c = if (visible) frame.px[sy * w + sx] else 0
            val center = Offset(ox + (x + 0.5f) * cell, oy + (y + 0.5f) * cell)
            if (c == 0) {
                drawCircle(Color(0xFF14161C), cell * 0.22f, center)
            } else {
                val col = c.toColor()
                drawCircle(col.copy(alpha = 0.22f * level), cell * 0.62f, center)
                drawCircle(col.copy(alpha = level), cell * 0.36f, center)
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val base = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    Column(
        (if (onClick != null) base.clickable(onClick = onClick) else base).padding(14.dp),
        content = content,
    )
}

@Composable
fun LabeledSlider(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit, onDone: () -> Unit = {}, suffix: String = "") {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("$value$suffix", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            onValueChangeFinished = onDone,
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, subtitle: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked, onChange)
    }
}

@Composable
fun ColorDot(color: Int, selected: Boolean = false, size: Int = 36, onClick: () -> Unit) {
    Spacer(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(color.toColor())
            .border(if (selected) 3.dp else 1.dp, if (selected) Color.White else Color(0x33FFFFFF), CircleShape)
            .clickable(onClick = onClick),
    )
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
fun MotionPicker(selected: Motion, isString: Boolean, onPick: (Motion) -> Unit) {
    val options = if (isString) listOf(Motion.STILL, Motion.LOOP_RIGHT, Motion.LOOP_LEFT, Motion.BLINK, Motion.BREATHE)
    else Motion.entries
    FlowRowCompat {
        options.forEach { m -> Chip(m.title, m == selected) { onPick(m) } }
    }
}

/** Simple wrapping row (FlowRow without the experimental API). */
@Composable
fun FlowRowCompat(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gap = 8.dp.roundToPx()
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        var x = 0; var y = 0; var rowH = 0
        val positions = placeables.map { p ->
            if (x > 0 && x + p.width > constraints.maxWidth) { x = 0; y += rowH + gap; rowH = 0 }
            val pos = x to y
            x += p.width + gap; rowH = maxOf(rowH, p.height)
            pos
        }
        layout(constraints.maxWidth, y + rowH) {
            placeables.forEachIndexed { i, p -> p.place(positions[i].first, positions[i].second) }
        }
    }
}

@Composable
fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
fun ButtonsRow(content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}
