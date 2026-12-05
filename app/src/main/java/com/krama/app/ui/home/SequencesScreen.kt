package com.krama.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krama.app.AppContainer
import com.krama.app.ui.UiFormat
import com.krama.app.ui.components.EmojiTile
import com.krama.app.ui.components.KramaMark
import com.krama.app.ui.components.PlayGlyph
import com.krama.app.ui.components.SectionLabel
import com.krama.app.ui.components.StopGlyph
import com.krama.app.ui.theme.Krama
import com.krama.app.ui.theme.Palette
import com.krama.app.ui.theme.Radii
import com.krama.app.ui.theme.Space
import com.krama.app.ui.theme.WordmarkStyle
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
        topBar = { HomeHeader(onSettings) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreate,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New sequence", fontWeight = FontWeight.SemiBold) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = Radii.pill,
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
                    placeholder = { Text("Find a rhythm") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear search") }
                    },
                    singleLine = true,
                    shape = Radii.pill,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Krama.colors.card,
                        focusedContainerColor = Krama.colors.card,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.gutter, vertical = Space.xs),
                )
            }

            when {
                sequences == null -> Unit
                sequences!!.isEmpty() -> EmptyState(onCreate)
                filtered.isNullOrEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.TopCenter) {
                    Text("No rhythms match “$query”.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = Space.gutter, end = Space.gutter, top = Space.xs, bottom = 108.dp),
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 4.dp, top = Space.xs, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SectionLabel("Your rhythms")
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${filtered.size} ${if (filtered.size == 1) "sequence" else "sequences"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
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
            shape = Radii.large,
            title = { Text("Delete “${seq.name}”?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("This sequence will be removed from this phone. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    toDelete = null
                    scope.launch { container.repository.delete(seq.id) }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            shape = Radii.large,
            title = { Text("Stop this sequence?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("“${running?.sequenceName ?: ""}” will end now.") },
            confirmButton = { TextButton(onClick = { confirmStop = false; onStopRunning() }) { Text("Stop", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold) } },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Keep going") } },
        )
    }
}

@Composable
private fun HomeHeader(onSettings: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = Space.gutter, end = Space.sm, top = Space.sm, bottom = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KramaMark(MaterialTheme.colorScheme.primary, Modifier.size(32.dp))
            Spacer(Modifier.width(Space.sm))
            Column(Modifier.weight(1f)) {
                Text("KRAMA", style = WordmarkStyle, color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
                Text(
                    "your rhythms, in order",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RunningBanner(view: PlayerView, onOpen: () -> Unit, onStop: () -> Unit) {
    val paused = view.status == ExecStatus.PAUSED
    val c = Krama.colors
    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = if (paused) c.terracottaMist else c.sageMist),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.gutter, vertical = Space.xs),
    ) {
        Row(Modifier.padding(start = Space.md, end = Space.xs, top = Space.sm, bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (paused) c.terracotta else c.sage))
            Spacer(Modifier.width(Space.sm))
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
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onOpen) { Text("Open", fontWeight = FontWeight.SemiBold) }
            IconButton(onClick = onStop) { StopGlyph(if (paused) c.terracotta else c.sage, Modifier.size(18.dp)) }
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
    val c = Krama.colors
    Card(
        onClick = onEdit,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = c.card),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, c.line, RoundedCornerShape(24.dp)),
    ) {
        Row(Modifier.padding(Space.md), verticalAlignment = Alignment.CenterVertically) {
            EmojiTile(sequence.icon, c.sageMist, size = 56.dp, fontSize = 27)
            Spacer(Modifier.width(Space.sm))
            Column(Modifier.weight(1f)) {
                Text(
                    sequence.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (sequence.description.isNotBlank()) {
                    Text(
                        sequence.description, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(Space.xs))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MetaPill(UiFormat.durationLabel(sequence))
                    MetaPill("${sequence.stepCount()} steps")
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    UiFormat.lastUsedLabel(sequence.lastUsedAt, System.currentTimeMillis()),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(Space.xs))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FilledIconButton(
                    onClick = onPlay,
                    modifier = Modifier
                        .size(54.dp)
                        .semantics { contentDescription = "Play ${sequence.name}" },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isRunning) c.terracotta else MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    PlayGlyph(Color.White, Modifier.size(24.dp))
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
                    }
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = Radii.medium) {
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
private fun MetaPill(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clip(Radii.pill).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** Calm illustration: a cairn of three pebbles on a sage halo. */
@Composable
private fun EmptyState(onCreate: () -> Unit) {
    val c = Krama.colors
    Column(
        Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(Modifier.size(168.dp)) {
            val w = size.width
            drawCircle(c.lavenderMist, radius = w * 0.48f, center = Offset(w / 2, w / 2))
            drawCircle(c.sageMist, radius = w * 0.34f, center = Offset(w / 2, w / 2))
            drawOval(c.sage, topLeft = Offset(w * 0.22f, w * 0.62f), size = Size(w * 0.56f, w * 0.17f))
            drawOval(Palette.Sage, topLeft = Offset(w * 0.31f, w * 0.47f), size = Size(w * 0.38f, w * 0.14f))
            drawOval(c.terracotta, topLeft = Offset(w * 0.38f, w * 0.35f), size = Size(w * 0.24f, w * 0.11f))
        }
        Spacer(Modifier.height(Space.lg))
        Text("Create your rhythm", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(Space.xs))
        Text(
            "Build a sequence of bells, timers and quiet pauses — for meditation, focus, training or anything you like.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(Space.lg))
        TextButton(onClick = onCreate) { Text("Create your first sequence", fontWeight = FontWeight.SemiBold) }
    }
}
