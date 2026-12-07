package com.krama.app.ui.builder

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.krama.app.AppContainer
import com.krama.app.data.AppSettings
import com.krama.app.ui.components.DragHandle
import com.krama.app.ui.components.GlyphTile
import com.krama.app.ui.components.LibraryOrder
import com.krama.app.ui.components.UndoGlyph
import com.krama.app.ui.components.summaryOf
import com.krama.app.ui.components.titleOf
import com.krama.app.ui.components.visualFor
import com.krama.app.ui.theme.Krama
import com.krama.core.BuilderRow
import com.krama.core.Durations
import com.krama.core.Track
import com.krama.app.data.AudioLength
import com.krama.app.data.Ids
import com.krama.core.StepTree
import com.krama.core.StepType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val Indent = 22.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuilderScreen(
    container: AppContainer,
    sequenceId: String?,
    token: String,
    settings: AppSettings,
    onClose: () -> Unit,
    onPreview: (String) -> Unit,
) {
    val vm: BuilderViewModel = viewModel(key = "builder") { BuilderViewModel(container.repository) }
    // Synchronous so the first frame already shows the right (empty or loading) session.
    remember(token) { vm.load(sequenceId, token, settings) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val snackbar = remember { SnackbarHostState() }
    val drag = remember { DragDropState() }
    val scroll = rememberScrollState()

    var showIconPicker by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }

    val rows = StepTree.rows(vm.steps)
    val currentRows by rememberUpdatedState(rows)
    val currentSteps by rememberUpdatedState(vm.steps)

    // Audio picker (Storage Access Framework). Only the chosen file is ever accessible.
    var audioTarget by remember { mutableStateOf<String?>(null) }
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val target = audioTarget
        if (uri != null && target != null) {
            container.repository.takeAudioPermission(uri)
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment ?: "Audio file"
            vm.updateStep(target) { it.copy(audioUri = uri.toString(), audioName = name, audioDurSec = 0) }
            scope.launch {
                val d = AudioLength.seconds(context, uri.toString())
                vm.updateStep(target) { s -> if (s.audioUri == uri.toString()) s.copy(audioDurSec = d) else s }
                if (d == 0) snackbar.showSnackbar("Could not read this file’s length, so the total time is approximate.")
            }
        }
    }

    // Playlist picker: several files at once, each with a persistable read permission.
    var playlistTarget by remember { mutableStateOf<String?>(null) }
    val pickPlaylist = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        val target = playlistTarget
        if (target != null && uris.isNotEmpty()) {
            scope.launch {
                val added = uris.map { uri ->
                    container.repository.takeAudioPermission(uri)
                    val name = runCatching {
                        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) c.getString(0) else null
                        }
                    }.getOrNull() ?: uri.lastPathSegment ?: "Audio file"
                    Track(Ids.new(), name.substringBeforeLast('.', name), uri.toString(), AudioLength.seconds(context, uri.toString()))
                }
                vm.updateStep(target) { s -> s.copy(tracks = (s.tracks + added).take(com.krama.core.Limits.MAX_TRACKS)) }
            }
        }
    }

    fun handleDrop(payload: DragPayload, target: DropTarget?) {
        if (target == null) return
        if (!target.valid) {
            scope.launch { snackbar.showSnackbar("Repeat groups can be nested up to 3 levels.") }
            return
        }
        when (payload) {
            is DragPayload.Existing -> vm.move(payload.stepId, target.slot)
            is DragPayload.New -> vm.add(payload.type, target.slot)
        }
        if (settings.haptics) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    val onDragStart: () -> Unit = {
        if (settings.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun leave() {
        if (vm.dirty) confirmLeave = true else onClose()
    }

    BackHandler(enabled = true) {
        when {
            vm.editingId != null -> vm.endEdit()
            else -> leave()
        }
    }

    // Drag loop: auto-scroll near the workspace edges and keep the drop target up to date.
    LaunchedEffect(drag.isDragging) {
        if (!drag.isDragging) return@LaunchedEffect
        val zone = with(density) { 80.dp.toPx() }
        val maxSpeed = with(density) { 18.dp.toPx() }
        while (drag.isDragging) {
            val wb = drag.workspaceBounds
            val p = drag.pointer
            val inX = p.x >= wb.left && p.x <= wb.right
            val delta = when {
                !inX -> 0f
                p.y < wb.top + zone && p.y > wb.top - zone -> -maxSpeed * (1f - ((p.y - wb.top).coerceAtLeast(0f) / zone))
                p.y > wb.bottom - zone && p.y < wb.bottom + zone / 2 -> maxSpeed * (1f - ((wb.bottom - p.y).coerceAtLeast(0f) / zone))
                else -> 0f
            }
            if (delta != 0f) scroll.scrollBy(delta)
            drag.updateTarget(currentRows, currentSteps, vm::newStep)
            delay(16)
        }
    }

    // Scroll to the end when a control is appended by tapping.
    LaunchedEffect(vm.lastAddedId) {
        if (vm.lastAddedId != null && !drag.isDragging) scroll.animateScrollTo(scroll.maxValue)
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { rootOrigin = it.positionInRoot() }) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = ::leave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    },
                    title = { Text(if (vm.isNew) "New sequence" else "Edit sequence") },
                    actions = {
                        IconButton(onClick = vm::undo, enabled = vm.canUndo) {
                            UndoGlyph(if (vm.canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                        }
                        TextButton(
                            enabled = vm.loaded && vm.steps.isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    val saved = vm.save()
                                    onPreview(saved.id)
                                }
                            },
                        ) { Text("Try it") }
                        TextButton(
                            enabled = vm.loaded,
                            onClick = {
                                scope.launch {
                                    vm.save()
                                    onClose()
                                }
                            },
                        ) { Text("Save", fontWeight = FontWeight.SemiBold) }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
                // ---- Workspace -------------------------------------------------------------
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onGloballyPositioned { drag.workspaceBounds = it.boundsInRoot() }
                        .verticalScroll(scroll)
                        .padding(horizontal = 16.dp),
                ) {
                    HeaderCard(vm, onIcon = { showIconPicker = true })
                    Spacer(Modifier.height(12.dp))
                    AlarmCard(vm.schedule, onChange = vm::updateSchedule)
                    Spacer(Modifier.height(18.dp))

                    AnchorPill("Start", Krama.colors.sage, Krama.colors.sageMist)
                    Spacer(Modifier.height(6.dp))

                    if (rows.isEmpty()) {
                        EmptyWorkspace(highlight = drag.isDragging && drag.target != null)
                    }

                    val dragged: Set<String> = (drag.payload as? DragPayload.Existing)?.let { StepTree.subtreeIds(vm.steps, it.stepId) } ?: emptySet()

                    rows.forEach { row ->
                        val target = drag.target
                        if (target != null && target.beforeKey == row.key) DropIndicator(target.depth, target.valid)
                        when (row) {
                            is BuilderRow.StepRow -> StepRowCard(
                                row = row,
                                drag = drag,
                                dimmed = row.step.id in dragged,
                                highlight = row.step.id == vm.lastAddedId,
                                onClick = { if (drag.clickAllowed()) vm.beginEdit(row.step.id) },
                                onDragStart = onDragStart,
                                onDrop = ::handleDrop,
                                onMoveUp = { vm.nudge(row.step.id, -1) },
                                onMoveDown = { vm.nudge(row.step.id, +1) },
                                onDuplicate = { vm.duplicate(row.step.id) },
                                onDelete = { vm.delete(row.step.id) },
                            )
                            is BuilderRow.GroupEnd -> GroupEndRow(
                                row = row,
                                drag = drag,
                                dimmed = row.group.id in dragged,
                                canNest = StepTree.containerDepth(vm.steps, row.group.id) < com.krama.core.Limits.MAX_GROUP_DEPTH,
                                onAdd = { type ->
                                    if (!vm.add(type, row.slotBefore)) {
                                        scope.launch { snackbar.showSnackbar("Repeat groups can be nested up to 3 levels.") }
                                    }
                                },
                            )
                        }
                    }
                    val target = drag.target
                    if (target != null && target.beforeKey == END_KEY && rows.isNotEmpty()) DropIndicator(0, target.valid)

                    Spacer(Modifier.height(6.dp))
                    AnchorPill(
                        "End · ${Durations.human(Durations.estimate(vm.steps))}" +
                            (if (StepTree.all(vm.steps).any { Durations.isOpenEnded(it) }) " +" else ""),
                        Krama.colors.terracotta, Krama.colors.terracottaMist,
                    )
                    Spacer(Modifier.height(24.dp))
                }

                // ---- Control library -------------------------------------------------------
                Library(
                    drag = drag,
                    onTap = { type -> if (drag.clickAllowed()) vm.add(type) },
                    onDragStart = onDragStart,
                    onDrop = ::handleDrop,
                )
            }
        }

        // Floating "ghost" that follows the finger while dragging.
        drag.payload?.let { payload ->
            val type = when (payload) {
                is DragPayload.Existing -> StepTree.find(vm.steps, payload.stepId)?.type
                is DragPayload.New -> payload.type
            }
            if (type != null) {
                val v = visualFor(type)
                val label = when (payload) {
                    is DragPayload.Existing -> StepTree.find(vm.steps, payload.stepId)?.let { titleOf(it) } ?: v.name
                    is DragPayload.New -> v.name
                }
                Row(
                    Modifier
                        .offset {
                            IntOffset(
                                (drag.pointer.x - rootOrigin.x - 48.dp.toPx()).roundToInt(),
                                (drag.pointer.y - rootOrigin.y - 34.dp.toPx()).roundToInt(),
                            )
                        }
                        .shadow(12.dp, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .background(Krama.colors.card)
                        .border(2.dp, v.accent, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlyphTile(v.glyph, v.mist, size = 36.dp, fontSize = 18)
                    Spacer(Modifier.width(10.dp))
                    Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }

    // ---- Editor sheet ------------------------------------------------------------------------
    val editing = vm.editingId?.let { StepTree.find(vm.steps, it) }
    if (editing != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = vm::endEdit,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            StepEditor(
                step = editing,
                onChange = { transform -> vm.updateStep(editing.id, transform) },
                onPickAudio = {
                    audioTarget = editing.id
                    pickAudio.launch(arrayOf("audio/*"))
                },
                onPickPlaylist = {
                    playlistTarget = editing.id
                    pickPlaylist.launch(arrayOf("audio/*"))
                },
                onPreviewBell = { b, vol -> container.effects.previewBell(b, vol) },
                onPreviewSpeech = { t, r, v -> container.effects.previewSpeech(t, r, v) },
                onDuplicate = {
                    val id = editing.id
                    vm.endEdit()
                    vm.duplicate(id)
                },
                onDelete = {
                    val id = editing.id
                    vm.endEdit()
                    vm.delete(id)
                },
                onDone = vm::endEdit,
            )
        }
    }

    if (showIconPicker) {
        EmojiPickerDialog(
            current = vm.icon,
            onPick = {
                vm.icon = it
                vm.markDirty()
                showIconPicker = false
            },
            onDismiss = { showIconPicker = false },
        )
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Save changes?") },
            text = { Text("You have unsaved changes to this sequence.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    scope.launch {
                        vm.save()
                        onClose()
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    onClose()
                }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
        )
    }
}

@Composable
private fun HeaderCard(vm: BuilderViewModel, onIcon: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Krama.colors.card, contentColor = MaterialTheme.colorScheme.onSurface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onIcon)) {
                GlyphTile(vm.icon, Krama.colors.sageMist, size = 64.dp, fontSize = 32)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                val fieldColors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = MaterialTheme.colorScheme.primary,
                    unfocusedIndicatorColor = MaterialTheme.colorScheme.outlineVariant,
                )
                androidx.compose.material3.TextField(
                    value = vm.name,
                    onValueChange = { vm.name = it.take(80); vm.markDirty() },
                    placeholder = { Text("Name your sequence") },
                    textStyle = MaterialTheme.typography.titleLarge,
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                androidx.compose.material3.TextField(
                    value = vm.description,
                    onValueChange = { vm.description = it.take(300); vm.markDirty() },
                    placeholder = { Text("Description (optional)") },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun AnchorPill(text: String, fg: Color, bg: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(fg))
        Spacer(Modifier.width(8.dp))
        Text(
            text, style = MaterialTheme.typography.labelLarge, color = fg,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun EmptyWorkspace(highlight: Boolean) {
    val border by animateColorAsState(if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, label = "empty")
    Box(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).height(120.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(BorderStroke(1.5.dp, border), RoundedCornerShape(20.dp))
            .background(Krama.colors.workspace),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("✨", fontSize = 24.sp)
            Text("Tap a control below, or hold and drag it here", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DropIndicator(depth: Int, valid: Boolean) {
    val color = if (valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    Row(Modifier.fillMaxWidth().padding(start = Indent * depth, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(50)).background(color))
    }
}

/** Vertical rails on the left showing which repeat groups a row sits in. */
@Composable
private fun GroupRails(depth: Int) {
    if (depth == 0) return
    Row(Modifier.fillMaxHeight()) {
        repeat(depth) {
            Box(Modifier.width(Indent), contentAlignment = Alignment.Center) {
                Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(50)).background(Krama.colors.lavender.copy(alpha = 0.35f)))
            }
        }
    }
}

@Composable
private fun StepRowCard(
    row: BuilderRow.StepRow,
    drag: DragDropState,
    dimmed: Boolean,
    highlight: Boolean,
    onClick: () -> Unit,
    onDragStart: () -> Unit,
    onDrop: (DragPayload, DropTarget?) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val s = row.step
    val v = visualFor(s.type)
    val isGroup = s.type == StepType.REPEAT
    var menu by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .trackBounds(drag, row.key)
            .padding(vertical = 4.dp)
            .alpha(if (dimmed) 0.35f else 1f),
    ) {
        GroupRails(row.depth)
        Card(
            shape = if (isGroup) RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 8.dp, bottomEnd = 8.dp) else RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isGroup) v.mist else Krama.colors.card,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            border = if (highlight) BorderStroke(1.5.dp, v.accent.copy(alpha = 0.6f)) else null,
            elevation = CardDefaults.cardElevation(defaultElevation = if (isGroup) 0.dp else 1.dp),
            modifier = Modifier
                .weight(1f)
                .dragSource(drag, s.id, DragPayload.Existing(s.id), onDragStart, onDrop)
                .clickable(onClick = onClick),
        ) {
            Row(Modifier.padding(start = 6.dp, end = 2.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(horizontal = 6.dp)) { DragHandle(MaterialTheme.colorScheme.outline) }
                GlyphTile(v.glyph, if (isGroup) Krama.colors.card else v.mist, size = 42.dp, fontSize = 20)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(titleOf(s), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (isGroup) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "× ${s.repeatCount}",
                                style = MaterialTheme.typography.labelLarge, color = Krama.colors.onAccent,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(v.accent).padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        summaryOf(s), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Options", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onClick() })
                        if (row.index > 0) DropdownMenuItem(
                            text = { Text("Move up") },
                            leadingIcon = { Icon(Icons.Filled.KeyboardArrowUp, null) },
                            onClick = { menu = false; onMoveUp() },
                        )
                        if (row.index < row.siblingCount - 1) DropdownMenuItem(
                            text = { Text("Move down") },
                            leadingIcon = { Icon(Icons.Filled.KeyboardArrowDown, null) },
                            onClick = { menu = false; onMoveDown() },
                        )
                        DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate() })
                        DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupEndRow(
    row: BuilderRow.GroupEnd,
    drag: DragDropState,
    dimmed: Boolean,
    canNest: Boolean,
    onAdd: (StepType) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val v = visualFor(StepType.REPEAT)
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).trackBounds(drag, row.key).padding(vertical = 2.dp).alpha(if (dimmed) 0.35f else 1f),
    ) {
        GroupRails(row.depth - 1)
        Box(Modifier.weight(1f)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 20.dp, bottomEnd = 20.dp))
                    .background(v.mist)
                    .clickable { if (drag.clickAllowed()) menu = true }
                    .padding(start = Indent, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = v.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (row.group.children.isEmpty()) "Add steps to repeat" else "Add to group",
                    style = MaterialTheme.typography.labelLarge, color = v.accent,
                )
                Spacer(Modifier.weight(1f))
                Text("end of ${titleOf(row.group).lowercase()}", style = MaterialTheme.typography.labelSmall, color = v.accent)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                LibraryOrder.filter { canNest || it != StepType.REPEAT }.forEach { type ->
                    val tv = visualFor(type)
                    DropdownMenuItem(
                        text = { Text(tv.name) },
                        leadingIcon = { Text(tv.glyph, fontSize = 18.sp) },
                        onClick = { menu = false; onAdd(type) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Library(
    drag: DragDropState,
    onTap: (StepType) -> Unit,
    onDragStart: () -> Unit,
    onDrop: (DragPayload, DropTarget?) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding().padding(top = 12.dp, bottom = 10.dp)) {
            Text(
                "Controls · tap to add, hold to drag",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LibraryOrder.forEach { type ->
                    val v = visualFor(type)
                    Column(
                        Modifier
                            .widthIn(min = 76.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Krama.colors.card)
                            .dragSource(drag, "lib-${type.name}", DragPayload.New(type), onDragStart, onDrop)
                            .clickable { onTap(type) }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        GlyphTile(v.glyph, v.mist, size = 44.dp, fontSize = 22)
                        Spacer(Modifier.height(6.dp))
                        Text(v.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                    }
                }
            }
        }
    }
}
