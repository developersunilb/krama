package com.krama.app.ui.builder

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.krama.app.data.AppSettings
import com.krama.app.data.Ids
import com.krama.app.data.SequenceRepository
import com.krama.core.Schedule
import com.krama.core.Sequence
import com.krama.core.Slot
import com.krama.core.Step
import com.krama.core.StepTree
import com.krama.core.StepType
import kotlinx.coroutines.launch

/**
 * Editing state for one sequence. All tree changes go through core [StepTree] so the
 * behaviour the user sees is the behaviour that is unit-tested.
 */
class BuilderViewModel(
    private val repository: SequenceRepository,
) : ViewModel() {

    /**
     * One instance is reused for every visit to the builder; [load] resets it for a new
     * editing session (identified by [token]) so old drafts and undo history are not kept.
     */
    private var sessionToken: String? = null
    private var sequenceId: String? = null
    private var defaults: AppSettings = AppSettings()

    var loaded by mutableStateOf(false)
        private set
    var id: String = Ids.new()
        private set
    val isNew: Boolean get() = sequenceId == null

    var name by mutableStateOf("")
    var icon by mutableStateOf("🧘")
    var description by mutableStateOf("")
    var schedule by mutableStateOf(Schedule())
        private set
    var steps by mutableStateOf<List<Step>>(emptyList())
        private set
    var dirty by mutableStateOf(false)
        private set
    var canUndo by mutableStateOf(false)
        private set

    /** Step currently open in the editor sheet. */
    var editingId by mutableStateOf<String?>(null)
        private set

    /** Id of the most recently added step, so the screen can scroll to / highlight it. */
    var lastAddedId by mutableStateOf<String?>(null)
        private set

    private val history = ArrayDeque<List<Step>>()
    private var createdAt = 0L
    private var lastUsedAt: Long? = null

    /** Starts an editing session. Calling it again with the same token (e.g. after rotation) keeps the draft. */
    fun load(sequenceId: String?, token: String, defaults: AppSettings) {
        if (sessionToken == token) return
        sessionToken = token
        this.sequenceId = sequenceId
        this.defaults = defaults
        id = sequenceId ?: Ids.new()
        loaded = false
        name = ""
        icon = "🧘"
        description = ""
        schedule = Schedule()
        steps = emptyList()
        dirty = false
        history.clear()
        canUndo = false
        editingId = null
        lastAddedId = null
        createdAt = 0L
        lastUsedAt = null
        viewModelScope.launch {
            if (sequenceId != null) {
                repository.get(sequenceId)?.let { q ->
                    if (sessionToken != token) return@launch
                    name = q.name
                    icon = q.icon
                    description = q.description
                    schedule = q.schedule
                    steps = q.steps
                    createdAt = q.createdAt
                    lastUsedAt = q.lastUsedAt
                }
            }
            if (sessionToken == token) loaded = true
        }
    }

    fun markDirty() { dirty = true }

    fun updateSchedule(s: Schedule) { schedule = s.sanitized(); dirty = true }

    private fun commit(newSteps: List<Step>) {
        if (newSteps == steps) return
        history.addLast(steps)
        while (history.size > 60) history.removeFirst()
        canUndo = true
        steps = newSteps
        dirty = true
    }

    fun undo() {
        val prev = history.removeLastOrNull() ?: return
        steps = prev
        canUndo = history.isNotEmpty()
        dirty = true
        if (editingId != null && StepTree.find(steps, editingId!!) == null) editingId = null
    }

    fun newStep(type: StepType): Step {
        val id = Ids.new()
        return when (type) {
            StepType.COUNTDOWN -> Step(id, type, durationSec = 300)
            StepType.WAIT -> Step(id, type, durationSec = 10)
            StepType.COUNT_UP -> Step(id, type, durationSec = 0)
            StepType.BELL -> Step(id, type, bellSound = defaults.defaultBell, volume = defaults.defaultVolume)
            StepType.PLAY_AUDIO -> Step(id, type, volume = defaults.defaultVolume)
            StepType.REPEAT -> Step(id, type, repeatCount = 3)
            StepType.VIBRATION -> Step(id, type, vibrationMs = 400)
            StepType.PLAYLIST -> Step(id, type, volume = defaults.defaultVolume)
            StepType.SPEAK -> Step(id, type, volume = defaults.defaultVolume)
            StepType.STOP_AUDIO, StepType.STOP -> Step(id, type)
        }.copy(bellSound = defaults.defaultBell)
    }

    /** Adds a new control at [slot] (end of the sequence by default). Returns false if not allowed there. */
    fun add(type: StepType, slot: Slot = Slot(null, steps.size)): Boolean {
        val step = newStep(type)
        if (!StepTree.canPlace(steps, step, slot)) return false
        commit(StepTree.insert(steps, slot, step))
        lastAddedId = step.id
        return true
    }

    fun move(stepId: String, slot: Slot): Boolean {
        val moved = StepTree.move(steps, stepId, slot) ?: return false
        commit(moved)
        return true
    }

    fun nudge(stepId: String, delta: Int) = commit(StepTree.nudge(steps, stepId, delta))

    fun duplicate(stepId: String) {
        val (out, newId) = StepTree.duplicate(steps, stepId, Ids::new)
        // A duplicated group could exceed the nesting limit only if the original did; safe.
        commit(out)
        lastAddedId = newId
    }

    fun delete(stepId: String) {
        if (editingId == stepId) editingId = null
        commit(StepTree.remove(steps, stepId))
    }

    // ---- editor sheet: one undo entry per editing session -------------------------------

    fun beginEdit(stepId: String) {
        history.addLast(steps)
        canUndo = true
        editingId = stepId
    }

    fun endEdit() {
        // Drop the snapshot if nothing actually changed during this session.
        if (history.lastOrNull() == steps) {
            history.removeLast()
            canUndo = history.isNotEmpty()
        }
        editingId = null
    }

    fun updateStep(stepId: String, transform: (Step) -> Step) {
        steps = StepTree.update(steps, stepId) { transform(it).sanitized() }
        dirty = true
    }

    suspend fun save(): Sequence {
        val saved = repository.save(
            Sequence(
                id = id, name = name.trim().ifBlank { "Untitled sequence" }, icon = icon,
                description = description.trim(), steps = steps, createdAt = createdAt, lastUsedAt = lastUsedAt, schedule = schedule,
            )
        )
        name = saved.name
        dirty = false
        return saved
    }
}
