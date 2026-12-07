package com.krama.app.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krama.app.data.AppSettings
import com.krama.app.ui.components.PauseGlyph
import com.krama.app.ui.components.PlayGlyph
import com.krama.app.ui.components.StopGlyph
import com.krama.app.ui.components.visualFor
import com.krama.app.ui.theme.Krama
import com.krama.app.ui.theme.TimerTextStyle
import com.krama.core.Durations
import com.krama.core.ExecStatus
import com.krama.core.ItemDisplay
import com.krama.core.PlayerView

/**
 * Calm, distraction-free execution screen. It renders [view] from the coordinator and
 * sends commands back; it keeps no timer of its own.
 *
 * Navigation: Stop returns to Sequences automatically (MainScreen observes the execution
 * ending). The only explicit navigation control is the minimise arrow, which leaves the
 * sequence running in the background with a banner on the Sequences screen.
 */
@Composable
fun PlayerScreen(
    view: PlayerView?,
    completed: PlayerView?,
    settings: AppSettings,
    onTogglePause: () -> Unit,
    onSkip: () -> Unit,
    onStop: () -> Unit,
    onDone: () -> Unit,
    onMinimise: () -> Unit,
) {
    val hostView = LocalView.current
    DisposableEffect(settings.keepScreenOn, view != null) {
        hostView.keepScreenOn = settings.keepScreenOn && view != null
        onDispose { hostView.keepScreenOn = false }
    }

    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding(),
    ) {
        when {
            view != null -> RunningContent(view, settings.confirmStop, onTogglePause, onSkip, onStop, onMinimise)
            completed != null -> CompletedContent(completed, onDone)
            else -> Unit // Stopped: MainScreen is already navigating back to Sequences.
        }
    }
}

@Composable
private fun RunningContent(
    v: PlayerView,
    confirmStop: Boolean,
    onTogglePause: () -> Unit,
    onSkip: () -> Unit,
    onStop: () -> Unit,
    onMinimise: () -> Unit,
) {
    var askStop by remember { mutableStateOf(false) }
    val paused = v.status == ExecStatus.PAUSED
    val visual = v.stepType?.let { visualFor(it) }
    val accent = visual?.accent ?: MaterialTheme.colorScheme.primary

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header: single navigation control + sequence name.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onMinimise) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Sequences")
            }
            Spacer(Modifier.weight(1f))
            StatusPill(paused)
        }
        Spacer(Modifier.height(8.dp))
        Text(v.sequenceName, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (v.rounds.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                v.rounds.forEach { r ->
                    Text(
                        "${r.groupLabel} · ${r.round} of ${r.of}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Krama.colors.lavender,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Krama.colors.lavenderMist)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // Ring with the time.
        val target = when {
            v.itemProgress != null -> 1f - v.itemProgress!!
            else -> 1f
        }
        val ring by animateFloatAsState(target, animationSpec = tween(260, easing = LinearEasing), label = "ring")
        val track = MaterialTheme.colorScheme.surfaceContainerHigh
        Box(Modifier.size(290.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 14.dp.toPx()
                drawArc(track, 0f, 360f, useCenter = false, style = Stroke(stroke))
                drawArc(
                    accent.copy(alpha = if (paused) 0.45f else 1f), -90f, 360f * ring, useCenter = false,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
                Text(visual?.glyph ?: "✨", fontSize = 30.sp)
                Spacer(Modifier.height(4.dp))
                Text(v.title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                AnimatedContent(
                    targetState = timeText(v),
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                    label = "time",
                ) { t ->
                    Text(t, style = TimerTextStyle.copy(fontSize = if (t.length > 5) 52.sp else 64.sp), color = MaterialTheme.colorScheme.onBackground)
                }
                if (v.subtitle.isNotBlank()) {
                    Text(v.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2)
                }
            }
        }

        v.notice?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }

        Spacer(Modifier.height(20.dp))
        Text(
            v.nextTitle?.let { "Up next · $it" } ?: "Last step",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { v.overallProgress },
            modifier = Modifier.fillMaxWidth(0.8f).height(6.dp).clip(RoundedCornerShape(50)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(4.dp))
        Text("Step ${v.itemNumber} of ${v.itemCount}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Spacer(Modifier.height(32.dp))

        // Controls: Stop · Pause/Resume · Next
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            ControlColumn("Stop") {
                OutlinedIconButton(onClick = { if (confirmStop) askStop = true else onStop() }, modifier = Modifier.size(60.dp)) {
                    StopGlyph(MaterialTheme.colorScheme.error, Modifier.size(22.dp))
                }
            }
            ControlColumn(if (paused) "Resume" else "Pause") {
                FilledIconButton(
                    onClick = onTogglePause,
                    modifier = Modifier.size(84.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                    if (paused) PlayGlyph(MaterialTheme.colorScheme.onPrimary, Modifier.size(34.dp))
                    else PauseGlyph(MaterialTheme.colorScheme.onPrimary, Modifier.size(34.dp))
                }
            }
            ControlColumn(if (v.display == ItemDisplay.COUNT_UP && v.remainingSec == null) "Done" else "Next") {
                OutlinedIconButton(onClick = onSkip, enabled = v.canSkip, modifier = Modifier.size(60.dp)) {
                    Text("⏭", fontSize = 22.sp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (askStop) {
        AlertDialog(
            onDismissRequest = { askStop = false },
            title = { Text("Stop this sequence?") },
            text = { Text("Timers and audio will end and you’ll return to your sequences.") },
            confirmButton = {
                TextButton(onClick = {
                    askStop = false
                    onStop()
                }) { Text("Stop", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { askStop = false }) { Text("Keep going") } },
        )
    }
}

private fun timeText(v: PlayerView): String = when {
    v.display == ItemDisplay.COUNT_UP -> Durations.clock(v.elapsedSec)
    v.remainingSec != null -> Durations.clock(v.remainingSec!!)
    v.display == ItemDisplay.AUDIO -> Durations.clock(v.elapsedSec)
    else -> "—"
}

@Composable
private fun StatusPill(paused: Boolean) {
    val c = Krama.colors
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (paused) c.terracottaMist else c.sageMist)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (paused) c.terracotta else c.sage))
        Spacer(Modifier.width(6.dp))
        Text(if (paused) "Paused" else "Running", style = MaterialTheme.typography.labelLarge, color = if (paused) c.terracotta else c.sage)
    }
}

@Composable
private fun ControlColumn(label: String, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        content()
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CompletedContent(v: PlayerView, onDone: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(132.dp).clip(CircleShape).background(Krama.colors.sageMist), contentAlignment = Alignment.Center) {
            Text("🙏", fontSize = 56.sp)
        }
        Spacer(Modifier.height(24.dp))
        Text("Sequence complete", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text(v.sequenceName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        v.notice?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onDone,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth(0.6f).height(52.dp),
        ) { Text("Done") }
    }
}
