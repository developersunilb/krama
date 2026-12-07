package com.krama.app.execution

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.krama.app.data.ActiveExecutionEntity
import com.krama.app.data.ExecutionDao
import com.krama.app.data.Ids
import com.krama.app.data.SequenceRepository
import com.krama.core.Codec
import com.krama.core.Effect
import com.krama.core.ExecStatus
import com.krama.core.ExecutionEngine
import com.krama.core.ExecutionPlanner
import com.krama.core.ExecutionState
import com.krama.core.PlanItem
import com.krama.core.PlanTooLargeException
import com.krama.core.PlayerView
import com.krama.core.Sequence
import com.krama.core.Transition
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "KramaExec"

sealed class LaunchResult {
    data object Started : LaunchResult()
    /** Another sequence is genuinely active; the UI offers to open or stop it. */
    data class Busy(val runningSequenceId: String, val runningName: String) : LaunchResult()
    data class Invalid(val reason: String) : LaunchResult()
}

/**
 * The one application-scoped authority for sequence execution.
 *
 * - Holds the single active execution (plan + state) in memory and mirrors every
 *   transition to the `active_execution` table, which is the persistent source of truth.
 * - Drives time with a coroutine loop that reads the monotonic clock; the loop only decides
 *   *when* to look, the engine computes *what* is true, so late wake-ups never cause drift.
 * - Terminal states (STOPPED / COMPLETED) delete the persisted row immediately, so a stopped
 *   execution can never block a new launch or be resurrected after restart.
 * - The UI only observes [view]; it never runs its own timer.
 */
class ExecutionCoordinator(
    private val context: Context,
    private val executionDao: ExecutionDao,
    private val repository: SequenceRepository,
    private val effects: EffectPlayer,
    private val scope: CoroutineScope,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private data class Active(val sequence: Sequence, val plan: List<PlanItem>, val state: ExecutionState)

    private val mutex = Mutex()
    private val restored = CompletableDeferred<Unit>()
    private var active: Active? = null
    private var loop: Job? = null

    private val _view = MutableStateFlow<PlayerView?>(null)
    /** Live player state of the active execution, null when nothing is running or paused. */
    val view: StateFlow<PlayerView?> = _view.asStateFlow()

    private val _completed = MutableStateFlow<PlayerView?>(null)
    /** Final view of the last execution that ran to completion (not stopped). Cleared on dismiss/launch. */
    val completed: StateFlow<PlayerView?> = _completed.asStateFlow()

    /** True when the current pause was caused by an audio interruption (e.g. a phone call). */
    private var pausedByInterruption = false

    @Volatile private var foregroundGate: CompletableDeferred<Unit>? = null

    /** Called by [ExecutionService] once it has entered the foreground. */
    fun onServiceForeground() { foregroundGate?.complete(Unit) }

    init {
        effects.onAudioFinished = { token, error -> onAudioFinished(token, error) }
        effects.onAudioInterrupted = { interrupted, canAutoResume -> onAudioInterrupted(interrupted, canAutoResume) }
    }

    // ---------------------------------------------------------------- restore after process start

    /** Reconciles with the persisted execution. Called once from Application.onCreate. */
    fun restore() {
        scope.launch {
            mutex.withLock {
                try {
                    val row = executionDao.get()
                    if (row == null) {
                        Log.i(TAG, "restore: no active execution")
                    } else {
                        val state = Codec.stateFromJson(row.stateJson)
                        val sequence = Codec.sequenceFromJson(row.sequenceJson)
                        val rebooted = kotlin.math.abs(row.bootWallMs - bootWallMs()) > 60_000L
                        if (rebooted || !state.status.isActive) {
                            Log.i(TAG, "restore: discarding execution ${state.executionId} (rebooted=$rebooted status=${state.status})")
                            executionDao.clear()
                        } else {
                            val plan = ExecutionPlanner.plan(sequence.steps)
                            active = Active(sequence, plan, state)
                            Log.i(TAG, "restore: resumed execution ${state.executionId} status=${state.status} item=${state.itemIndex}")
                            // Catch up on anything that elapsed while the process was gone.
                            applyLocked(ExecutionEngine.tick(plan, state, clock()), forceSave = true)
                            val a = active
                            if (a != null && !startService() && a.state.status == ExecStatus.RUNNING) {
                                // Restarted in the background without permission to run a foreground
                                // service: pause safely so the user can resume from the app.
                                Log.i(TAG, "restore: no foreground service allowed; pausing ${a.state.executionId}")
                                applyLocked(ExecutionEngine.pause(a.state, clock()))
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "restore failed; clearing persisted execution", e)
                    runCatching { executionDao.clear() }
                    active = null
                    _view.value = null
                } finally {
                    restored.complete(Unit)
                }
            }
        }
    }

    // ---------------------------------------------------------------- commands

    suspend fun launch(sequenceId: String): LaunchResult {
        restored.await()
        return mutex.withLock {
            val running = active
            Log.i(TAG, "launch requested for $sequenceId; active lookup -> ${running?.state?.executionId ?: "none"}")
            if (running != null) {
                return@withLock LaunchResult.Busy(running.sequence.id, running.sequence.name)
            }
            val sequence = repository.get(sequenceId)
                ?: return@withLock LaunchResult.Invalid("This sequence no longer exists.")
            if (sequence.steps.isEmpty()) {
                return@withLock LaunchResult.Invalid("Add at least one control before starting.")
            }
            val plan = try {
                ExecutionPlanner.plan(sequence.steps)
            } catch (e: PlanTooLargeException) {
                return@withLock LaunchResult.Invalid(e.message ?: "Sequence is too large.")
            }
            _completed.value = null
            val executionId = Ids.new()
            val t = ExecutionEngine.start(plan, executionId, sequence.id, sequence.name, clock(), System.currentTimeMillis())
            active = Active(sequence, plan, t.state)
            Log.i(TAG, "start: execution=$executionId sequence='${sequence.name}' items=${plan.size} status=${t.state.status}")
            if (t.state.status.isActive) {
                // Promote the foreground service BEFORE any sound starts. Starting playback while
                // the app is still in the background (an alarm firing with the app closed) makes
                // the audio-focus request fail, which used to pause the run immediately.
                _view.value = ExecutionEngine.view(plan, t.state, clock())
                val gate = CompletableDeferred<Unit>()
                foregroundGate = gate
                if (startService()) withTimeoutOrNull(2_000L) { gate.await() }
                    ?: Log.w(TAG, "foreground service not confirmed within 2s; starting anyway")
                foregroundGate = null
            }
            applyLocked(t, forceSave = true)
            repository.markUsed(sequence.id)
            LaunchResult.Started
        }
    }

    fun pause() = command("pause") { a, now ->
        pausedByInterruption = false
        effects.pauseAudio()
        ExecutionEngine.pause(a.state, now)
    }

    fun resume() = command("resume") { a, now ->
        pausedByInterruption = false
        effects.resumeAudio()
        ExecutionEngine.resume(a.plan, a.state, now)
    }

    fun skip() = command("skip") { a, now -> ExecutionEngine.skip(a.plan, a.state, now) }

    fun stop(): Job = command("stop") { a, _ -> ExecutionEngine.stop(a.state) }

    fun togglePause() = command("toggle") { a, now ->
        pausedByInterruption = false
        if (a.state.status == ExecStatus.RUNNING) {
            effects.pauseAudio()
            ExecutionEngine.pause(a.state, now)
        } else {
            effects.resumeAudio()
            ExecutionEngine.resume(a.plan, a.state, now)
        }
    }

    suspend fun awaitRestored() = restored.await()

    fun dismissCompleted() {
        _completed.value = null
    }

    /**
     * Audio focus was lost (call, another app) or headphones were unplugged. Pause the whole
     * sequence so timing and audio stay in step; auto-resume only after a transient focus loss
     * that we paused for, never after the user paused manually.
     */
    private fun onAudioInterrupted(interrupted: Boolean, canAutoResume: Boolean) {
        command(if (interrupted) "audioInterrupted" else "audioRestored") { a, now ->
            when {
                interrupted && a.state.status == ExecStatus.RUNNING -> {
                    Log.i(TAG, "AUTO-PAUSE: audio focus lost permanently or output unplugged (canAutoResume=$canAutoResume)")
                    pausedByInterruption = canAutoResume
                    effects.pauseAudio()
                    ExecutionEngine.pause(a.state, now)
                }
                !interrupted && pausedByInterruption && a.state.status == ExecStatus.PAUSED -> {
                    pausedByInterruption = false
                    effects.resumeAudio()
                    ExecutionEngine.resume(a.plan, a.state, now)
                }
                else -> {
                    if (!interrupted && a.state.status == ExecStatus.PAUSED) effects.pauseAudio()
                    Transition(a.state, emptyList())
                }
            }
        }
    }

    private fun onAudioFinished(token: String, error: String?) {
        command("audioFinished") { a, now ->
            if (a.state.executionId != token) {
                Log.i(TAG, "audioFinished for stale token $token ignored")
                Transition(a.state, emptyList())
            } else {
                ExecutionEngine.audioFinished(a.plan, a.state, now, error)
            }
        }
    }

    private fun command(name: String, block: (Active, Long) -> Transition): Job = scope.launch {
        restored.await()
        mutex.withLock {
            val a = active
            if (a == null) {
                Log.i(TAG, "$name ignored: no active execution")
                return@withLock
            }
            val t = block(a, clock())
            Log.i(TAG, "$name: execution=${a.state.executionId} ${a.state.status} -> ${t.state.status} item=${t.state.itemIndex}")
            applyLocked(t, forceSave = true)
        }
    }

    // ---------------------------------------------------------------- state application

    /** Applies a transition. Caller must hold [mutex]. */
    private suspend fun applyLocked(t: Transition, forceSave: Boolean = false) {
        val a = active ?: return
        val previous = a.state
        val next = a.copy(state = t.state)
        active = next

        for (e in t.effects) perform(e, t.state.executionId)

        when (t.state.status) {
            ExecStatus.STOPPED, ExecStatus.COMPLETED -> {
                if (t.state.status == ExecStatus.STOPPED) effects.stopAll() else { effects.stopAudio(); effects.shutdownSpeech() }
                active = null
                pausedByInterruption = false
                // Publish to the UI first, then clear persistence in a non-cancellable block:
                // when the sequence completes naturally this runs *inside* the tick loop, and
                // cancelling that loop before a suspend call would abort the cleanup.
                _completed.value = if (t.state.status == ExecStatus.COMPLETED) ExecutionEngine.view(next.plan, t.state, clock()) else null
                _view.value = null
                val oldLoop = loop
                loop = null
                withContext(NonCancellable) { executionDao.clear() }
                if (oldLoop !== currentCoroutineContext()[Job]) oldLoop?.cancel()
                Log.i(TAG, "status ${previous.status} -> ${t.state.status}: execution ${t.state.executionId} cleared; active=none")
            }
            ExecStatus.RUNNING, ExecStatus.PAUSED -> {
                val changed = previous.itemIndex != t.state.itemIndex || previous.status != t.state.status ||
                    previous.notice != t.state.notice
                if (changed || forceSave) save(next)
                _view.value = ExecutionEngine.view(next.plan, t.state, clock())
                if (t.state.status == ExecStatus.RUNNING) ensureLoop() else {
                    loop?.cancel()
                    loop = null
                }
            }
        }
    }

    private fun perform(e: Effect, executionId: String) {
        try {
            when (e) {
                is Effect.RingBell -> effects.ringBell(e.sound, e.volume)
                is Effect.Vibrate -> effects.vibrate(e.durationMs)
                is Effect.StartAudio -> effects.startAudio(e, executionId)
                is Effect.Speak -> effects.speak(e, executionId)
                Effect.StopAudio -> effects.stopAudio()
                Effect.StopVibration -> effects.stopVibration()
            }
        } catch (ex: Exception) {
            Log.e(TAG, "effect $e failed", ex)
        }
    }

    private suspend fun save(a: Active) {
        executionDao.save(
            ActiveExecutionEntity(
                stateJson = Codec.stateToJson(a.state),
                sequenceJson = Codec.sequenceToJson(a.sequence),
                bootWallMs = bootWallMs(),
            )
        )
    }

    private fun ensureLoop() {
        if (loop?.isActive == true) return
        loop = scope.launch {
            while (true) {
                val wait: Long = mutex.withLock {
                    val a = active
                    if (a == null || a.state.status != ExecStatus.RUNNING) return@withLock -1L
                    val now = clock()
                    applyLocked(ExecutionEngine.tick(a.plan, a.state, now))
                    val cur = active
                    if (cur == null || cur.state.status != ExecStatus.RUNNING) return@withLock -1L
                    val boundary = ExecutionEngine.msUntilBoundary(cur.plan, cur.state, now) ?: Long.MAX_VALUE
                    minOf(boundary, 250L).coerceAtLeast(10L)
                }
                if (wait < 0) break
                delay(wait)
            }
        }
    }

    private fun startService(): Boolean = try {
        ContextCompat.startForegroundService(context, Intent(context, ExecutionService::class.java))
        true
    } catch (e: Exception) {
        // e.g. ForegroundServiceStartNotAllowedException when restored from the background.
        Log.w(TAG, "Could not start foreground service", e)
        false
    }

    private fun bootWallMs(): Long = System.currentTimeMillis() - SystemClock.elapsedRealtime()
}
