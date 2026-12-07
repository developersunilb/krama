package com.krama.app.ui.builder

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.krama.app.alarm.AlarmScheduler
import com.krama.app.ui.components.GlyphTile
import com.krama.app.ui.theme.Krama
import com.krama.core.Schedule
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DayLetters = listOf("M", "T", "W", "T", "F", "S", "S")

/** "Wake-up alarm": start this sequence at a set time, even when KRAMA is closed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmCard(schedule: Schedule, onChange: (Schedule) -> Unit) {
    val context = LocalContext.current
    var showPicker by remember { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Krama.colors.card, contentColor = MaterialTheme.colorScheme.onSurface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { toggle(context, schedule, onChange) { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphTile("⏰", Krama.colors.terracottaMist, size = 40.dp, fontSize = 20)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Wake-up alarm", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (schedule.enabled) schedule.summary() else "Start this sequence at a set time",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = schedule.enabled,
                    onCheckedChange = { toggle(context, schedule, onChange) { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) } },
                )
            }
            if (schedule.enabled) {
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { showPicker = true }.padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(timeLabel(context, schedule), style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayLetters.forEachIndexed { i, letter ->
                        val on = (schedule.daysMask shr i) and 1 == 1
                        Box(
                            Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { onChange(schedule.copy(daysMask = schedule.daysMask xor (1 shl i))) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                letter, style = MaterialTheme.typography.titleSmall,
                                color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val next = AlarmScheduler.nextTrigger(schedule)
                Text(
                    "Next: " + next.format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.getDefault())) +
                        (if (schedule.daysMask == 0) " (once, no days selected)" else "") +
                        ". Rings even when KRAMA is closed, as long as the app has not been force-stopped.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Save the sequence to apply changes.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }

    if (showPicker) {
        val state = rememberTimePickerState(schedule.hour, schedule.minute, DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Alarm time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = { onChange(schedule.copy(hour = state.hour, minute = state.minute)); showPicker = false }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } },
        )
    }
}

private fun toggle(context: android.content.Context, s: Schedule, onChange: (Schedule) -> Unit, askNotifications: () -> Unit) {
    val enabling = !s.enabled
    onChange(s.copy(enabled = enabling))
    if (enabling && Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) askNotifications()
}

private fun timeLabel(context: android.content.Context, s: Schedule): String {
    val t = java.time.LocalTime.of(s.hour, s.minute)
    return t.format(
        if (DateFormat.is24HourFormat(context)) DateTimeFormatter.ofPattern("HH:mm") else DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    )
}
