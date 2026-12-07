package com.krama.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krama.app.ui.theme.Krama
import com.krama.core.Durations
import com.krama.core.ExecutionPlanner
import com.krama.core.Step
import com.krama.core.StepType

/** Visual identity of each control: glyph, accent colours, name and one-line description. */
data class StepVisual(
    val glyph: String,
    val name: String,
    val description: String,
    val accent: Color,
    val mist: Color,
)

@Composable
fun visualFor(type: StepType): StepVisual {
    val c = Krama.colors
    return when (type) {
        StepType.COUNTDOWN -> StepVisual("⏳", "Countdown", "Count down a set time", c.sage, c.sageMist)
        StepType.BELL -> StepVisual("🔔", "Bell", "Ring a calming bell", c.terracotta, c.terracottaMist)
        StepType.PLAY_AUDIO -> StepVisual("🎵", "Play audio", "Play a file from your phone", c.lavender, c.lavenderMist)
        StepType.PLAYLIST -> StepVisual("🎶", "Playlist", "Play several files in order", c.lavender, c.lavenderMist)
        StepType.SPEAK -> StepVisual("💬", "Text", "Read text aloud with the phone’s voice", c.terracotta, c.terracottaMist)
        StepType.WAIT -> StepVisual("🍃", "Wait", "A quiet pause between steps", c.sage, c.sageMist)
        StepType.REPEAT -> StepVisual("🔁", "Repeat", "Repeat a group of steps", c.lavender, c.lavenderMist)
        StepType.COUNT_UP -> StepVisual("⏱️", "Count up", "Track elapsed time", c.sage, c.sageMist)
        StepType.VIBRATION -> StepVisual("📳", "Vibrate", "A gentle buzz", c.terracotta, c.terracottaMist)
        StepType.STOP_AUDIO -> StepVisual("🔇", "Stop audio", "Silence playing audio", c.grey, c.greyMist)
        StepType.STOP -> StepVisual("🏁", "End", "Finish the sequence here", c.rose, c.roseMist)
    }
}

/** Library order shown in the builder palette. */
val LibraryOrder = listOf(
    StepType.COUNTDOWN, StepType.BELL, StepType.REPEAT, StepType.WAIT, StepType.PLAY_AUDIO, StepType.PLAYLIST, StepType.SPEAK,
    StepType.COUNT_UP, StepType.VIBRATION, StepType.STOP_AUDIO, StepType.STOP,
)

/** Short human summary of a step's configuration, shown under its title. */
fun summaryOf(s: Step): String = when (s.type) {
    StepType.COUNTDOWN, StepType.WAIT -> buildString {
        append(Durations.human(s.durationSec.toLong()))
        if (s.endBell) append(" · bell at end")
        if (s.endVibrate) append(" · vibrate")
    }
    StepType.COUNT_UP -> if (s.durationSec > 0) "Up to ${Durations.human(s.durationSec.toLong())}" else "Until you tap Next"
    StepType.BELL -> buildString {
        append(s.bellSound.displayName)
        if (s.repetitions > 1) append(" · ${s.repetitions}× every ${s.intervalSec}s")
    }
    StepType.PLAY_AUDIO -> buildString {
        append(s.audioName.ifBlank { "Choose a file" })
        if (s.audioDurSec > 0) append(" · ${Durations.clock(s.audioDurSec.toLong())}")
        if (s.audioRepeat > 1) append(" · ${s.audioRepeat}×")
        if (s.durationSec > 0) append(" · max ${Durations.human(s.durationSec.toLong())}")
        if (!s.waitForAudio) append(" · in background")
    }
    StepType.PLAYLIST -> if (s.tracks.isEmpty()) "Add audio files" else buildString {
        append("${s.tracks.size} track${if (s.tracks.size == 1) "" else "s"} · ${Durations.human(Durations.playlist(s))}")
        if (s.shuffle) append(" · shuffled")
        if (s.loops > 1) append(" · ${s.loops}×")
    }
    StepType.SPEAK -> if (s.text.isBlank()) "Add the text to read" else buildString {
        append("“").append(s.text.trim().take(60)).append(if (s.text.trim().length > 60) "…”" else "”")
        if (!s.speakWait) append(" · in background")
    }
    StepType.REPEAT -> "${s.repeatCount} rounds · ${s.children.size} step${if (s.children.size == 1) "" else "s"}"
    StepType.VIBRATION -> "${s.vibrationMs} ms"
    StepType.STOP_AUDIO -> "Stops any playing audio"
    StepType.STOP -> "Nothing after this runs"
}

fun titleOf(s: Step): String = ExecutionPlanner.title(s)

@Composable
fun GlyphTile(glyph: String, background: Color, size: Dp = 44.dp, fontSize: Int = 22) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(background),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, fontSize = fontSize.sp) }
}

// ---- Small hand-drawn icons (material-icons-core has no pause/stop/drag glyphs) -------------

@Composable
fun PauseGlyph(color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val w = size.width * 0.24f
        val h = size.height * 0.72f
        val top = (size.height - h) / 2
        drawRoundRect(color, Offset(size.width * 0.2f, top), Size(w, h), CornerRadius(w / 3))
        drawRoundRect(color, Offset(size.width * 0.56f, top), Size(w, h), CornerRadius(w / 3))
    }
}

@Composable
fun PlayGlyph(color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val p = Path().apply {
            moveTo(size.width * 0.28f, size.height * 0.16f)
            lineTo(size.width * 0.84f, size.height * 0.5f)
            lineTo(size.width * 0.28f, size.height * 0.84f)
            close()
        }
        drawPath(p, color)
    }
}

@Composable
fun StopGlyph(color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val s = size.minDimension * 0.66f
        drawRoundRect(color, Offset((size.width - s) / 2, (size.height - s) / 2), Size(s, s), CornerRadius(s / 5))
    }
}

@Composable
fun DragHandle(color: Color, modifier: Modifier = Modifier.size(width = 14.dp, height = 22.dp)) {
    Canvas(modifier) {
        val r = size.width / 7
        for (row in 0 until 3) for (col in 0 until 2) {
            drawCircle(color, r, Offset(size.width * (0.28f + col * 0.44f), size.height * (0.2f + row * 0.3f)))
        }
    }
}

@Composable
fun UndoGlyph(color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val stroke = size.width * 0.1f
        val p = Path().apply {
            moveTo(size.width * 0.3f, size.height * 0.38f)
            lineTo(size.width * 0.62f, size.height * 0.38f)
            cubicTo(size.width * 0.95f, size.height * 0.38f, size.width * 0.95f, size.height * 0.82f, size.width * 0.62f, size.height * 0.82f)
            lineTo(size.width * 0.35f, size.height * 0.82f)
        }
        drawPath(p, color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        val head = Path().apply {
            moveTo(size.width * 0.1f, size.height * 0.38f)
            lineTo(size.width * 0.36f, size.height * 0.16f)
            lineTo(size.width * 0.36f, size.height * 0.6f)
            close()
        }
        drawPath(head, color)
    }
}

/** Hours / minutes / seconds editor with steppers and quick presets. */
@Composable
fun DurationEditor(
    totalSec: Int,
    onChange: (Int) -> Unit,
    presets: List<Int> = listOf(10, 60, 300, 600, 1200),
    allowZero: Boolean = false,
) {
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    fun set(hh: Int, mm: Int, ss: Int) {
        val v = (hh.coerceIn(0, 23) * 3600 + mm.coerceIn(0, 59) * 60 + ss.coerceIn(0, 59))
        onChange(if (allowZero) v else v.coerceAtLeast(1))
    }
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            NumberBox("h", h) { set(it, m, s) }
            NumberBox("min", m) { set(h, it, s) }
            NumberBox("s", s) { set(h, m, it) }
        }
        Spacer(Modifier.size(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { p ->
                val selected = p == totalSec
                Box(
                    Modifier.clip(CircleShape)
                        .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickableNoRipple { onChange(p) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        Durations.human(p.toLong()).replace(" min", "m").replace(" s", "s").replace(" h", "h"),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun NumberBox(unit: String, value: Int, onValue: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick = { onValue(value + 1) }, modifier = Modifier.size(36.dp)) { Text("+", fontSize = 18.sp) }
        OutlinedTextField(
            value = value.toString(),
            onValueChange = { t -> onValue(t.filter(Char::isDigit).take(2).toIntOrNull() ?: 0) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
            modifier = Modifier.width(76.dp).padding(vertical = 4.dp),
            suffix = { Text(unit, style = MaterialTheme.typography.labelSmall) },
        )
        FilledTonalIconButton(onClick = { onValue((value - 1).coerceAtLeast(0)) }, modifier = Modifier.size(36.dp)) { Text("−", fontSize = 18.sp) }
    }
}

/** Integer stepper used for repetitions, rounds, etc. */
@Composable
fun Stepper(label: String, value: Int, range: IntRange, suffix: String = "", onValue: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = { onValue((value - 1).coerceIn(range)) }, enabled = value > range.first) { Text("−", fontSize = 20.sp) }
        Text(
            "$value$suffix",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 56.dp),
        )
        FilledTonalIconButton(onClick = { onValue((value + 1).coerceIn(range)) }, enabled = value < range.last) { Text("+", fontSize = 20.sp) }
    }
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)
