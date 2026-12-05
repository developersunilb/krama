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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krama.app.ui.theme.Krama
import com.krama.app.ui.theme.Radii
import com.krama.app.ui.theme.Space
import com.krama.core.Durations
import com.krama.core.ExecutionPlanner
import com.krama.core.Step
import com.krama.core.StepType

/** Visual identity of each control: accent colours, name and one-line description. */
data class StepVisual(
    val name: String,
    val description: String,
    val accent: Color,
    val mist: Color,
)

@Composable
fun visualFor(type: StepType): StepVisual {
    val c = Krama.colors
    return when (type) {
        StepType.COUNTDOWN -> StepVisual("Countdown", "Count down a set time", c.sage, c.sageMist)
        StepType.BELL -> StepVisual("Bell", "Ring a calming bell", c.terracotta, c.terracottaMist)
        StepType.PLAY_AUDIO -> StepVisual("Play audio", "Play a file from your phone", c.lavender, c.lavenderMist)
        StepType.WAIT -> StepVisual("Wait", "A quiet pause between steps", c.sage, c.sageMist)
        StepType.REPEAT -> StepVisual("Repeat", "Repeat a group of steps", c.lavender, c.lavenderMist)
        StepType.COUNT_UP -> StepVisual("Count up", "Track elapsed time", c.sage, c.sageMist)
        StepType.VIBRATION -> StepVisual("Vibrate", "A gentle buzz", c.terracotta, c.terracottaMist)
        StepType.STOP_AUDIO -> StepVisual("Stop audio", "Silence playing audio", c.grey, c.greyMist)
        StepType.STOP -> StepVisual("End", "Finish the sequence here", c.rose, c.roseMist)
    }
}

/** Library order shown in the builder palette. */
val LibraryOrder = listOf(
    StepType.COUNTDOWN, StepType.BELL, StepType.REPEAT, StepType.WAIT, StepType.PLAY_AUDIO,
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
        if (s.audioRepeat > 1) append(" · ${s.audioRepeat}×")
        if (s.durationSec > 0) append(" · max ${Durations.human(s.durationSec.toLong())}")
        if (!s.waitForAudio) append(" · in background")
    }
    StepType.REPEAT -> "${s.repeatCount} rounds · ${s.children.size} step${if (s.children.size == 1) "" else "s"}"
    StepType.VIBRATION -> "${s.vibrationMs} ms"
    StepType.STOP_AUDIO -> "Stops any playing audio"
    StepType.STOP -> "Nothing after this runs"
}

fun titleOf(s: Step): String = ExecutionPlanner.title(s)

/** A soft rounded tile that holds a step's line icon in its accent colour. */
@Composable
fun StepTile(type: StepType, accent: Color, mist: Color, size: Dp = 46.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(mist),
        contentAlignment = Alignment.Center,
    ) { StepIcon(type, accent, Modifier.size(size * 0.52f)) }
}

/** A soft rounded tile that holds a user-chosen emoji (sequence identity). */
@Composable
fun EmojiTile(text: String, background: Color, size: Dp = 52.dp, fontSize: Int = 26) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.34f)).background(background),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = fontSize.sp) }
}

/** Small tracked section label used to separate groups of content. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        letterSpacing = 1.4.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

// ---- Small hand-drawn icons (material-icons-core has no pause/stop/drag glyphs) -------------

@Composable
fun PauseGlyph(color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val w = size.width * 0.22f
        val h = size.height * 0.68f
        val top = (size.height - h) / 2
        drawRoundRect(color, Offset(size.width * 0.23f, top), Size(w, h), CornerRadius(w / 2.4f))
        drawRoundRect(color, Offset(size.width * 0.55f, top), Size(w, h), CornerRadius(w / 2.4f))
    }
}

@Composable
fun PlayGlyph(color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val p = Path().apply {
            moveTo(size.width * 0.30f, size.height * 0.16f)
            lineTo(size.width * 0.84f, size.height * 0.5f)
            lineTo(size.width * 0.30f, size.height * 0.84f)
            close()
        }
        drawPath(p, color)
    }
}

@Composable
fun StopGlyph(color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val s = size.minDimension * 0.64f
        drawRoundRect(color, Offset((size.width - s) / 2, (size.height - s) / 2), Size(s, s), CornerRadius(s / 4))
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
        drawPath(p, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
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
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
            NumberBox("hrs", h, Radii.medium, onUp = { set(h + 1, m, s) }, onDown = { set(h - 1, m, s) }) { set(it, m, s) }
            NumberBox("min", m, Radii.medium, onUp = { set(h, m + 1, s) }, onDown = { set(h, m - 1, s) }) { set(h, it, s) }
            NumberBox("sec", s, Radii.medium, onUp = { set(h, m, s + 1) }, onDown = { set(h, m, s - 1) }) { set(h, m, it) }
        }
        Spacer(Modifier.size(Space.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            presets.forEach { p ->
                val selected = p == totalSec
                Box(
                    Modifier.clip(CircleShape)
                        .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickableNoRipple { onChange(p) }
                        .padding(horizontal = 13.dp, vertical = 8.dp)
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
private fun NumberBox(unit: String, value: Int, shape: androidx.compose.ui.graphics.Shape, onUp: () -> Unit, onDown: () -> Unit, onValue: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick = onUp, modifier = Modifier.size(40.dp)) { Text("+", fontSize = 18.sp) }
        OutlinedTextField(
            value = value.toString(),
            onValueChange = { t -> onValue(t.filter(Char::isDigit).take(2).toIntOrNull() ?: 0) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
            shape = shape,
            modifier = Modifier.width(78.dp).padding(vertical = 4.dp),
            suffix = { Text(unit, style = MaterialTheme.typography.labelSmall) },
        )
        FilledTonalIconButton(onClick = onDown, modifier = Modifier.size(40.dp)) { Text("−", fontSize = 18.sp) }
    }
}

/** Integer stepper used for repetitions, rounds, etc. */
@Composable
fun Stepper(label: String, value: Int, range: IntRange, suffix: String = "", onValue: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = { onValue((value - 1).coerceIn(range)) }, enabled = value > range.first, modifier = Modifier.size(40.dp)) { Text("−", fontSize = 20.sp) }
        Text(
            "$value$suffix",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 58.dp),
        )
        FilledTonalIconButton(onClick = { onValue((value + 1).coerceIn(range)) }, enabled = value < range.last, modifier = Modifier.size(40.dp)) { Text("+", fontSize = 20.sp) }
    }
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)
