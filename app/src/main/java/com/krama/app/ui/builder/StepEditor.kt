package com.krama.app.ui.builder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krama.app.ui.components.DurationEditor
import com.krama.app.ui.components.GlyphTile
import com.krama.app.ui.components.Stepper
import com.krama.app.ui.components.visualFor
import com.krama.core.BellSound
import com.krama.core.ExecutionPlanner
import com.krama.core.Limits
import com.krama.core.Step
import com.krama.core.StepType

/** Contents of the bottom sheet that edits a single control. Changes apply live. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StepEditor(
    step: Step,
    onChange: ((Step) -> Step) -> Unit,
    onPickAudio: () -> Unit,
    onPickPlaylist: () -> Unit,
    onPreviewBell: (BellSound, Float) -> Unit,
    onPreviewSpeech: (String, Float, Float) -> Unit = { _, _, _ -> },
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    val visual = visualFor(step.type)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphTile(visual.glyph, visual.mist, size = 48.dp, fontSize = 24)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(visual.name, style = MaterialTheme.typography.titleLarge)
                Text(visual.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onDone) { Text("Done") }
        }
        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = step.label,
            onValueChange = { v -> onChange { it.copy(label = v.take(60)) } },
            label = { Text("Name (optional)") },
            placeholder = { Text(ExecutionPlanner.defaultTitle(step.type)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))

        when (step.type) {
            StepType.COUNTDOWN, StepType.WAIT -> {
                Section("Duration")
                DurationEditor(step.durationSec, { v -> onChange { it.copy(durationSec = v) } })
                if (step.type == StepType.COUNTDOWN) {
                    Spacer(Modifier.height(12.dp))
                    CompletionOptions(step, onChange, onPreviewBell)
                }
            }
            StepType.COUNT_UP -> {
                Section("Target")
                ToggleRow("Stop at a target time", step.durationSec > 0) { on ->
                    onChange { it.copy(durationSec = if (on) 600 else 0) }
                }
                if (step.durationSec > 0) {
                    DurationEditor(step.durationSec, { v -> onChange { it.copy(durationSec = v) } })
                } else {
                    Text(
                        "Counts up until you tap Done in the player.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                CompletionOptions(step, onChange, onPreviewBell)
            }
            StepType.BELL -> {
                Section("Sound")
                BellPicker(step.bellSound, step.volume, onPreviewBell) { b -> onChange { it.copy(bellSound = b) } }
                Spacer(Modifier.height(12.dp))
                Stepper("Strikes", step.repetitions, 1..Limits.MAX_BELL_REPETITIONS) { v -> onChange { it.copy(repetitions = v) } }
                if (step.repetitions > 1) {
                    Stepper("Seconds between strikes", step.intervalSec, 1..120, "s") { v -> onChange { it.copy(intervalSec = v) } }
                }
                VolumeRow(step.volume) { v -> onChange { it.copy(volume = v) } }
            }
            StepType.PLAY_AUDIO -> {
                Section("Audio file")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        step.audioName.ifBlank { "No file chosen" },
                        style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = onPickAudio) { Text(if (step.audioUri.isBlank()) "Choose…" else "Change…") }
                }
                Text(
                    "Files are picked with Android’s file picker. KRAMA only reads the files you choose.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                VolumeRow(step.volume) { v -> onChange { it.copy(volume = v) } }
                Stepper("Play", step.audioRepeat, 1..Limits.MAX_AUDIO_REPEAT, "×") { v -> onChange { it.copy(audioRepeat = v) } }
                ToggleRow("Wait for audio before continuing", step.waitForAudio) { on -> onChange { it.copy(waitForAudio = on) } }
                ToggleRow("Limit playback length", step.durationSec > 0) { on -> onChange { it.copy(durationSec = if (on) 300 else 0) } }
                if (step.durationSec > 0) DurationEditor(step.durationSec, { v -> onChange { it.copy(durationSec = v) } })
            }
            StepType.PLAYLIST -> {
                Section("Tracks" + if (step.tracks.isNotEmpty()) " · ${step.tracks.size} · ${com.krama.core.Durations.human(com.krama.core.Durations.playlist(step))}" else "")
                if (step.tracks.isEmpty()) {
                    Text(
                        "No tracks yet. Add audio files from your phone and they play one after another.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                step.tracks.forEachIndexed { i, t ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(26.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (t.durSec > 0) com.krama.core.Durations.clock(t.durSec.toLong()) else "length unknown",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(enabled = i > 0, onClick = { onChange { s -> s.copy(tracks = s.tracks.swap(i, i - 1)) } }) { Text("↑") }
                        TextButton(enabled = i < step.tracks.size - 1, onClick = { onChange { s -> s.copy(tracks = s.tracks.swap(i, i + 1)) } }) { Text("↓") }
                        TextButton(onClick = { onChange { s -> s.copy(tracks = s.tracks.filterIndexed { k, _ -> k != i }) } }) {
                            Text("✕", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onPickPlaylist, enabled = step.tracks.size < Limits.MAX_TRACKS, modifier = Modifier.fillMaxWidth()) { Text("+ Add audio files…") }
                Text(
                    "Files are picked with Android’s file picker. Select several at once. KRAMA only reads the files you choose.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(12.dp))
                Section("Playback")
                ToggleRow("Shuffle", step.shuffle) { on -> onChange { it.copy(shuffle = on) } }
                Stepper("Play whole playlist", step.loops, 1..Limits.MAX_PLAYLIST_LOOPS, "×") { v -> onChange { it.copy(loops = v) } }
                Stepper("Gap between tracks", step.gapSec, 0..Limits.MAX_GAP_SEC, "s") { v -> onChange { it.copy(gapSec = v) } }
                VolumeRow(step.volume) { v -> onChange { it.copy(volume = v) } }
            }
            StepType.SPEAK -> {
                Section("Text to read aloud")
                OutlinedTextField(
                    value = step.text, onValueChange = { v -> onChange { it.copy(text = v.take(Limits.MAX_SPEAK_CHARS)) } },
                    modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6,
                    placeholder = { Text("e.g. Halfway there. Keep your eyes closed and breathe slowly.") },
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { onPreviewSpeech(step.text, step.rate, step.volume) }) { Text("▶  Hear it") }
                Text(
                    "Uses your phone’s own text-to-speech voice (Google). About ${com.krama.core.Durations.speakSec(step)} s at this speed.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(12.dp))
                Section("Speed")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.8f to "Slow", 1f to "Normal", 1.25f to "Brisk").forEach { (r, n) ->
                        FilterChip(selected = step.rate == r, onClick = { onChange { it.copy(rate = r) } }, label = { Text(n) })
                    }
                }
                VolumeRow(step.volume) { v -> onChange { it.copy(volume = v) } }
                ToggleRow("Wait until it finishes", step.speakWait) { on -> onChange { it.copy(speakWait = on) } }
                Text(
                    "If you pause the sequence while it is speaking, the text is read again from the start on resume.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StepType.REPEAT -> {
                Section("Rounds")
                Stepper("Repeat the group", step.repeatCount, 1..Limits.MAX_REPEAT_COUNT, "×") { v -> onChange { it.copy(repeatCount = v) } }
                Text(
                    "Drag controls into the group, or tap “Add to group” under it. Groups can be nested ${Limits.MAX_GROUP_DEPTH} levels deep.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StepType.VIBRATION -> {
                Section("Length")
                Stepper("Vibrate for", step.vibrationMs / 100, 1..50, "00 ms") { v -> onChange { it.copy(vibrationMs = v * 100) } }
            }
            StepType.STOP_AUDIO -> Text("Stops any audio started by a Play audio control. The sequence carries on.", style = MaterialTheme.typography.bodyMedium)
            StepType.STOP -> Text("Ends the sequence here. Steps after this are not played.", style = MaterialTheme.typography.bodyMedium)
        }

        Spacer(Modifier.height(20.dp))
        HorizontalDivider()
        Row(Modifier.padding(vertical = 8.dp)) {
            TextButton(onClick = onDuplicate) { Text("Duplicate") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun <T> List<T>.swap(a: Int, b: Int): List<T> =
    toMutableList().also { val t = it[a]; it[a] = it[b]; it[b] = t }

@Composable
private fun Section(title: String) {
    Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun VolumeRow(volume: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Volume", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(80.dp))
        Slider(value = volume, onValueChange = onChange, valueRange = 0f..1f, modifier = Modifier.weight(1f))
        Text("${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(48.dp))
    }
}

@Composable
private fun CompletionOptions(step: Step, onChange: ((Step) -> Step) -> Unit, onPreviewBell: (BellSound, Float) -> Unit) {
    Section("When it ends")
    ToggleRow("Ring a bell", step.endBell) { on -> onChange { it.copy(endBell = on) } }
    if (step.endBell) {
        BellPicker(step.bellSound, step.volume, onPreviewBell) { b -> onChange { it.copy(bellSound = b) } }
        VolumeRow(step.volume) { v -> onChange { it.copy(volume = v) } }
    }
    ToggleRow("Vibrate", step.endVibrate) { on -> onChange { it.copy(endVibrate = on) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BellPicker(selected: BellSound, volume: Float, onPreview: (BellSound, Float) -> Unit, onSelect: (BellSound) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BellSound.entries.forEach { b ->
            FilterChip(
                selected = b == selected,
                onClick = {
                    onSelect(b)
                    onPreview(b, volume)
                },
                label = { Text(b.displayName) },
                leadingIcon = { Text("🔔", fontSize = 14.sp) },
            )
        }
    }
}

private val EmojiChoices = listOf(
    "🧘", "🌅", "🌙", "🕉️", "🪷", "🙏", "🌿", "🍃", "🌸", "🌊", "🔥", "☀️",
    "⏳", "⏱️", "🔔", "🎵", "📖", "✍️", "💪", "🏃", "🚴", "🫁", "💤", "☕",
    "🍅", "🎯", "🧠", "❤️", "⭐", "🌈", "🏔️", "🕯️",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmojiPickerDialog(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose an icon") },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EmojiChoices.forEach { e ->
                    Text(
                        e, fontSize = 26.sp,
                        modifier = Modifier.clip(CircleShape)
                            .background(if (e == current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { onPick(e) }
                            .padding(8.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
