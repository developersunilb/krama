package com.krama.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krama.app.AppContainer
import com.krama.app.ui.components.GlyphTile
import com.krama.app.ui.components.PlayGlyph
import com.krama.app.ui.components.StopGlyph
import com.krama.app.ui.theme.Krama
import com.krama.app.ui.theme.Palette
import com.krama.core.Durations
import com.krama.core.ExecStatus
import com.krama.core.PlayerView
import com.krama.core.Sequence
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SequencesScreen(
    container: AppContainer,
    snackbar: SnackbarHostState,
    running: PlayerView?,
    confirmStopEnabled: Boolean,
    onLaunch: (String) -> Unit,
    onEdit: (String) -> Unit,
    onCreate: () -> Unit,
    onOpenPlayer: () -> Unit,
    onStopRunning: () -> Unit,
    onSettings: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sequences by container.repository.sequences.collectAsStateWithLifecycle(initialValue = null)
    var query by remember { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<Sequence?>(null) }
    var confirmStop by remember { mutableStateOf(false) }

    val filtered = sequences?.filter {
        query.isBlank() || it.name.contains(query, ignoreCase = true) || it.description.contains(query, ignoreCase = true)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("KRAMA", style = MaterialTheme.typography.titleLarge, letterSpacing = 3.sp)
                        Text("क्रम · your sequences", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreate,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New sequence") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            AnimatedVisibility(running != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                running?.let {
                    RunningBanner(
                        view = it,
                        onOpen = onOpenPlayer,
                        onStop = { if (confirmStopEnabled) confirmStop = true else onStopRunning() },
                    )
                }
            }

            if (sequences != null && sequences!!.isNotEmpty()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search sequences") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear search") }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Krama.colors.card,
                        focusedContainerColor = Krama.colors.card,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            when {
                sequences == null -> Unit
                sequences!!.isEmpty() -> EmptyState(onCreate)
                filtered.isNullOrEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.TopCenter) {
                    Text("No sequences match “$query”.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(filtered, key = { it.id }) { seq ->
                        SequenceCard(
                            sequence = seq,
                            isRunning = running?.sequenceId == seq.id,
                            onPlay = { onLaunch(seq.id) },
                            onEdit = { onEdit(seq.id) },
                            onDuplicate = {
                                scope.launch {
                                    container.repository.duplicate(seq.id)
                                    snackbar.showSnackbar("Duplicated “${seq.name}”")
                                }
                            },
                            onDelete = { toDelete = seq },
                        )
                    }
                }
            }
        }
    }

    toDelete?.let { seq ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete “${seq.name}”?") },
            text = { Text("This sequence will be removed from this phone. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    toDelete = null
                    scope.launch { container.repository.delete(seq.id) }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("Stop this sequence?") },
            text = { Text("“${running?.sequenceName ?: ""}” will end now.") },
            confirmButton = { TextButton(onClick = { confirmStop = false; onStopRunning() }) { Text("Stop") } },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Keep going") } },
        )
    }
}

@Composable
private fun RunningBanner(view: PlayerView, onOpen: () -> Unit, onStop: () -> Unit) {
    val paused = view.status == ExecStatus.PAUSED
    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (paused) Krama.colors.terracotta else Krama.colors.sage))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (paused) "Paused · ${view.sequenceName}" else "Running · ${view.sequenceName}",
                    style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append(view.title)
                        view.remainingSec?.let { append(" · ${Durations.clock(it)} left") }
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onOpen) { Text("Open") }
            IconButton(onClick = onStop) { StopGlyph(MaterialTheme.colorScheme.onPrimaryContainer) }
        }
    }
}

@Composable
private fun SequenceCard(
    sequence: Sequence,
    isRunning: Boolean,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(
        onClick = onEdit,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Krama.colors.card, contentColor = MaterialTheme.colorScheme.onSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphTile(sequence.icon, Krama.colors.sageMist, size = 56.dp, fontSize = 28)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(sequence.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sequence.description.isNotBlank()) {
                    Text(
                        sequence.description, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Chip(durationLabel(sequence))
                    Chip("${sequence.stepCount()} steps")
                }
                if (sequence.schedule.enabled) {
                    Spacer(Modifier.height(4.dp))
                    Chip("⏰ ${sequence.schedule.summary()}")
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    lastUsedLabel(sequence.lastUsedAt),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FilledIconButton(
                    onClick = onPlay,
                    modifier = Modifier.size(52.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isRunning) Krama.colors.terracotta else MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    PlayGlyph(if (isRunning) Krama.colors.onAccent else MaterialTheme.colorScheme.onPrimary)
                }
                Row {
                    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate() })
                            DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Chip(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

private fun durationLabel(s: Sequence): String {
    val sec = s.estimatedDurationSec()
    val base = if (sec == 0L) "Untimed" else "≈ ${Durations.human(sec)}"
    return if (s.hasOpenEndedSteps() && sec > 0) "$base +" else base
}

private fun lastUsedLabel(at: Long?): String {
    if (at == null) return "Not used yet"
    val diff = System.currentTimeMillis() - at
    val min = diff / 60_000
    return when {
        min < 1 -> "Used just now"
        min < 60 -> "Used $min min ago"
        min < 24 * 60 -> "Used ${min / 60} h ago"
        min < 2 * 24 * 60 -> "Used yesterday"
        else -> "Used ${min / (24 * 60)} days ago"
    }
}

/** Calm illustration: a cairn of three pebbles. */
@Composable
private fun EmptyState(onCreate: () -> Unit) {
    val c = Krama.colors
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(Modifier.size(160.dp)) {
            val w = size.width
            drawCircle(c.lavenderMist, radius = w * 0.48f, center = Offset(w / 2, w / 2))
            drawOval(c.sage, topLeft = Offset(w * 0.22f, w * 0.62f), size = Size(w * 0.56f, w * 0.18f))
            drawOval(Palette.Sage, topLeft = Offset(w * 0.3f, w * 0.46f), size = Size(w * 0.4f, w * 0.15f))
            drawOval(c.terracotta, topLeft = Offset(w * 0.37f, w * 0.33f), size = Size(w * 0.26f, w * 0.12f))
        }
        Spacer(Modifier.height(20.dp))
        Text("Create your rhythm", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            "Build a sequence of bells, timers and audio — for meditation, workouts, focus or anything you like.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        TextButton(onClick = onCreate) { Text("Create your first sequence") }
    }
}
