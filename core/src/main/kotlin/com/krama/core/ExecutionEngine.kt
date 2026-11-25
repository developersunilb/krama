package com.krama.core

import com.krama.core.Sequence
import com.krama.core.SequenceStep
import com.krama.core.StepType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

sealed class ExecutionEvent {
    data class StepStarted(val stepId: String, val type: StepType) : ExecutionEvent()
    data class StepCompleted(val stepId: String) : ExecutionEvent()
    data class SequenceCompleted(val sequenceId: String) : ExecutionEvent()
    data class Error(val message: String) : ExecutionEvent()
}

data class ExecutionState(
    val running: Boolean = false,
    val paused: Boolean = false,
    val currentStepId: String? = null,
    val remainingSeconds: Int = 0,
    val progress: Float = 0f,
    val completed: Boolean = false
)

class ExecutionEngine {
    private val _state = MutableStateFlow(ExecutionState())
    val state: StateFlow<ExecutionState> = _state

    private val _events = MutableStateFlow<ExecutionEvent?>(null)
    val events: StateFlow<ExecutionEvent?> = _events

    private var started = false

    fun start(sequence: Sequence) {
        if (started) return
        started = true
        _state.value = ExecutionState(running = true)
        runSteps(sequence.steps)
    }

    private fun runSteps(steps: List<SequenceStep>) {
        for (step in steps) {
            _state.value = _state.value.copy(currentStepId = step.id)
            _events.value = ExecutionEvent.StepStarted(step.id, step.type)
            // Execution handled by platform-specific runners; engine tracks state.
            _events.value = ExecutionEvent.StepCompleted(step.id)
        }
        _state.value = _state.value.copy(completed = true, running = false)
    }

    fun pause() { if (_state.value.running) _state.value = _state.value.copy(paused = true) }
    fun resume() { if (_state.value.running) _state.value = _state.value.copy(paused = false) }
    fun stop() {
        started = false
        _state.value = ExecutionState()
        _events.value = null
    }
}
""" filePath="E:\Krama\app\src\main\java\com\krama\app\engine\ExecutionEngine.kt"
