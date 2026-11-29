package com.krama.app.ui.builder

import android.os.SystemClock
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import com.krama.core.BuilderRow
import com.krama.core.Slot
import com.krama.core.Step
import com.krama.core.StepTree
import com.krama.core.StepType

/** What is being dragged: an existing step (by id) or a new control from the library. */
sealed class DragPayload {
    data class Existing(val stepId: String) : DragPayload()
    data class New(val type: StepType) : DragPayload()
}

/**
 * Where a drop would land. [beforeKey] is the key of the on-screen row the insertion line is
 * drawn above ([END_KEY] = after the last step). [valid] is false when the drop would break a
 * rule (e.g. nesting groups too deeply), in which case the line is drawn in the error colour.
 */
data class DropTarget(val slot: Slot, val beforeKey: String, val depth: Int, val valid: Boolean)

const val END_KEY = "end"

/**
 * Shared drag-and-drop state for the builder. Positions are in root coordinates.
 * Row bounds are kept in a plain map (not Compose state) because they are only read from
 * event handlers and the drag loop, never during composition.
 */
@Stable
class DragDropState {
    var payload by mutableStateOf<DragPayload?>(null)
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set
    var target by mutableStateOf<DropTarget?>(null)
        private set

    val rowBounds = HashMap<String, Rect>()
    var workspaceBounds: Rect = Rect.Zero

    /** Time of the last drop, used to swallow the click that can follow a long-press release. */
    private var lastDropAt = 0L

    val isDragging: Boolean get() = payload != null

    fun start(p: DragPayload, at: Offset) {
        payload = p
        pointer = at
        target = null
    }

    fun moveTo(at: Offset) {
        pointer = at
    }

    fun finish(): Pair<DragPayload, DropTarget?>? {
        val p = payload ?: return null
        val t = target
        payload = null
        target = null
        lastDropAt = SystemClock.uptimeMillis()
        return p to t
    }

    fun cancel() {
        payload = null
        target = null
        lastDropAt = SystemClock.uptimeMillis()
    }

    fun clickAllowed(): Boolean = SystemClock.uptimeMillis() - lastDropAt > 400

    /** Recomputes [target] from the pointer position against the rows currently on screen. */
    fun updateTarget(rows: List<BuilderRow>, steps: List<Step>, newStep: (StepType) -> Step) {
        val p = payload ?: run { target = null; return }
        if (!workspaceBounds.contains(pointer)) {
            target = null
            return
        }
        val excluded: Set<String> = when (p) {
            is DragPayload.Existing -> StepTree.subtreeIds(steps, p.stepId)
            is DragPayload.New -> emptySet()
        }
        var candidate: BuilderRow? = null
        for (row in rows) {
            val ownerId = when (row) {
                is BuilderRow.StepRow -> row.step.id
                is BuilderRow.GroupEnd -> row.group.id
            }
            if (ownerId in excluded) continue
            val b = rowBounds[row.key] ?: continue
            if (pointer.y < b.center.y) {
                candidate = row
                break
            }
        }
        val slot = candidate?.slotBefore ?: Slot(null, steps.size)
        val dragged: Step? = when (p) {
            is DragPayload.Existing -> StepTree.find(steps, p.stepId)
            is DragPayload.New -> newStep(p.type)
        }
        val valid = dragged != null && StepTree.canPlace(steps, dragged, slot)
        target = DropTarget(slot, candidate?.key ?: END_KEY, candidate?.depth ?: 0, valid)
    }
}

/** Reports this element's bounds (unclipped, in root coordinates) under [key]. */
fun Modifier.trackBounds(state: DragDropState, key: String): Modifier =
    this.onGloballyPositioned { c -> state.rowBounds[key] = Rect(c.positionInRoot(), c.size.toSize()) }

private class OriginHolder {
    var origin: Offset = Offset.Zero
}

/**
 * Makes this element a drag source: long-press then drag. The pointer is converted to root
 * coordinates from the element's *current* position, so it stays correct while the
 * workspace auto-scrolls underneath the finger.
 */
@Composable
fun Modifier.dragSource(
    state: DragDropState,
    key: Any,
    payload: DragPayload,
    onStart: () -> Unit,
    onDrop: (DragPayload, DropTarget?) -> Unit,
): Modifier {
    val holder = remember { OriginHolder() }
    val currentPayload by rememberUpdatedState(payload)
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnDrop by rememberUpdatedState(onDrop)
    return this
        .onGloballyPositioned { holder.origin = it.positionInRoot() }
        .pointerInput(key) {
            detectDragGesturesAfterLongPress(
                onDragStart = { local ->
                    state.start(currentPayload, holder.origin + local)
                    currentOnStart()
                },
                onDrag = { change, _ ->
                    change.consume()
                    state.moveTo(holder.origin + change.position)
                },
                onDragEnd = {
                    state.finish()?.let { (p, t) -> currentOnDrop(p, t) }
                },
                onDragCancel = { state.cancel() },
            )
        }
}
