package com.krama.core

enum class ExecStatus { RUNNING, PAUSED, COMPLETED, STOPPED;
    val isActive: Boolean get() = this == RUNNING || this == PAUSED
}

/**
 * Authoritative, serialisable execution state.
 *
 * Time is modelled absolutely rather than by counting ticks: while RUNNING, the elapsed
 * time inside the current item is `itemElapsedMs + (now - anchorMs)`, where `now` comes
 * from a monotonic clock. Pausing folds the running segment into [itemElapsedMs];
 * resuming sets a fresh [anchorMs]. Nothing drifts, however late a tick arrives.
 */
data class ExecutionState(
    val executionId: String,
    val sequenceId: String,
    val sequenceName: String,
    val status: ExecStatus,
    val itemIndex: Int,
    val itemElapsedMs: Long,
    val anchorMs: Long,
    val startedAtWallMs: Long,
    /** Set when an item could not run (e.g. missing audio file) so the UI can say so. */
    val notice: String? = null,
) {
    fun elapsedInItem(nowMs: Long): Long =
        if (status == ExecStatus.RUNNING) itemElapsedMs + (nowMs - anchorMs).coerceAtLeast(0) else itemElapsedMs
}

data class Transition(val state: ExecutionState, val effects: List<Effect>)

/** What the player shows. Derived purely from plan + state + now. */
data class PlayerView(
    val executionId: String,
    val sequenceId: String,
    val sequenceName: String,
    val status: ExecStatus,
    val title: String,
    val subtitle: String,
    val display: ItemDisplay,
    val stepType: StepType?,
    /** Whole seconds remaining in the current item (ceil), null when open-ended. */
    val remainingSec: Long?,
    val elapsedSec: Long,
    /** 0..1 progress through the current item, null when open-ended. */
    val itemProgress: Float?,
    /** 0..1 progress through known durations of the whole sequence. */
    val overallProgress: Float,
    val rounds: List<Round>,
    val nextTitle: String?,
    val itemNumber: Int,
    val itemCount: Int,
    val canSkip: Boolean,
    val notice: String?,
    /** Monotonic time at which the current item ends, null if open-ended/paused. */
    val itemEndsAtMs: Long?,
)

/**
 * Deterministic execution engine. It holds no mutable state and no clock: callers pass the
 * plan, the current state and `now`. This makes every transition unit-testable and lets the
 * Android coordinator persist and restore state at will.
 */
object ExecutionEngine {

    /** Effects from boundaries further in the past than this are dropped when catching up. */
    const val STALE_EFFECT_MS = 5_000L

    fun start(
        plan: List<PlanItem>,
        executionId: String,
        sequenceId: String,
        sequenceName: String,
        nowMs: Long,
        wallMs: Long,
    ): Transition {
        val initial = ExecutionState(
            executionId = executionId, sequenceId = sequenceId, sequenceName = sequenceName,
            status = ExecStatus.RUNNING, itemIndex = 0, itemElapsedMs = 0L, anchorMs = nowMs,
            startedAtWallMs = wallMs,
        )
        if (plan.isEmpty()) return Transition(initial.copy(status = ExecStatus.COMPLETED), emptyList())
        val effects = ArrayList<Effect>()
        effects += plan[0].startEffects
        // Pass through any zero-length items at the start (e.g. a bell followed by a countdown).
        val t = advance(plan, initial, nowMs, effects)
        return t
    }

    /**
     * Moves past every item whose duration has elapsed. Leftover time carries into the next
     * item so boundaries stay exact. Effects whose boundary is older than [STALE_EFFECT_MS]
     * (e.g. after the process was killed) are dropped, except StopAudio which is always kept.
     */
    fun tick(plan: List<PlanItem>, state: ExecutionState, nowMs: Long): Transition {
        if (state.status != ExecStatus.RUNNING) return Transition(state, emptyList())
        return advance(plan, state, nowMs, ArrayList())
    }

    private fun advance(
        plan: List<PlanItem>,
        state0: ExecutionState,
        nowMs: Long,
        effects: MutableList<Effect>,
    ): Transition {
        var state = state0
        while (state.status == ExecStatus.RUNNING) {
            val item = plan.getOrNull(state.itemIndex) ?: return finish(state, effects, ExecStatus.COMPLETED)
            if (item.terminates) return finish(state, effects, ExecStatus.COMPLETED)
            val duration = item.durationMs ?: return Transition(state, effects)
            val elapsed = state.elapsedInItem(nowMs)
            if (elapsed < duration) return Transition(state, effects)
            val overflow = elapsed - duration
            val stale = overflow > STALE_EFFECT_MS
            effects.addAll(filterStale(item.endEffects, stale))
            state = enter(plan, state, state.itemIndex + 1, overflow, nowMs, effects, stale)
        }
        return Transition(state, effects)
    }

    private fun enter(
        plan: List<PlanItem>,
        state: ExecutionState,
        index: Int,
        carriedMs: Long,
        nowMs: Long,
        effects: MutableList<Effect>,
        stale: Boolean,
    ): ExecutionState {
        val next = state.copy(itemIndex = index, itemElapsedMs = carriedMs, anchorMs = nowMs, notice = null)
        val item = plan.getOrNull(index) ?: return next
        effects.addAll(filterStale(item.startEffects, stale))
        return next
    }

    private fun filterStale(list: List<Effect>, stale: Boolean): List<Effect> =
        if (!stale) list else list.filter { it is Effect.StopAudio || it is Effect.StopVibration }

    private fun finish(state: ExecutionState, effects: MutableList<Effect>, status: ExecStatus): Transition {
        // Completion stops user audio but lets a final bell or vibration finish naturally.
        effects += Effect.StopAudio
        return Transition(state.copy(status = status, itemElapsedMs = 0L, anchorMs = 0L), effects)
    }

    fun pause(state: ExecutionState, nowMs: Long): Transition {
        if (state.status != ExecStatus.RUNNING) return Transition(state, emptyList())
        return Transition(
            state.copy(status = ExecStatus.PAUSED, itemElapsedMs = state.elapsedInItem(nowMs), anchorMs = 0L),
            emptyList(),
        )
    }

    fun resume(plan: List<PlanItem>, state: ExecutionState, nowMs: Long): Transition {
        if (state.status != ExecStatus.PAUSED) return Transition(state, emptyList())
        val running = state.copy(status = ExecStatus.RUNNING, anchorMs = nowMs)
        return advance(plan, running, nowMs, ArrayList())
    }

    fun stop(state: ExecutionState): Transition {
        if (!state.status.isActive) return Transition(state, emptyList())
        return Transition(
            state.copy(status = ExecStatus.STOPPED, itemElapsedMs = 0L, anchorMs = 0L),
            listOf(Effect.StopAudio, Effect.StopVibration),
        )
    }

    /** Ends the current item early (the Next button). Works while running or paused. */
    fun skip(plan: List<PlanItem>, state: ExecutionState, nowMs: Long): Transition {
        if (!state.status.isActive) return Transition(state, emptyList())
        val item = plan.getOrNull(state.itemIndex) ?: return Transition(state, emptyList())
        val effects = ArrayList<Effect>()
        if (item.display == ItemDisplay.AUDIO) effects += Effect.StopAudio
        effects += item.endEffects
        val wasPaused = state.status == ExecStatus.PAUSED
        val entered = enter(plan, state.copy(status = ExecStatus.RUNNING), state.itemIndex + 1, 0L, nowMs, effects, false)
        val t = advance(plan, entered, nowMs, effects)
        return if (wasPaused && t.state.status == ExecStatus.RUNNING) {
            // Stay paused on the new item; keep its start effects (e.g. bell) as the user asked to move on.
            Transition(t.state.copy(status = ExecStatus.PAUSED, itemElapsedMs = 0L, anchorMs = 0L), t.effects)
        } else t
    }

    /** Blocking audio for [executionId] finished (or failed). */
    fun audioFinished(
        plan: List<PlanItem>,
        state: ExecutionState,
        nowMs: Long,
        failedMessage: String? = null,
    ): Transition {
        if (!state.status.isActive) return Transition(state, emptyList())
        val item = plan.getOrNull(state.itemIndex) ?: return Transition(state, emptyList())
        if (item.display != ItemDisplay.AUDIO) {
            return Transition(if (failedMessage != null) state.copy(notice = failedMessage) else state, emptyList())
        }
        if (state.status == ExecStatus.PAUSED) {
            // Playback ended while paused: move to the next item but stay paused.
            val t = skip(plan, state, nowMs)
            return Transition(t.state.copy(notice = failedMessage), t.effects.filter { it !is Effect.StopAudio || t.state.status != ExecStatus.PAUSED })
        }
        val effects = ArrayList<Effect>()
        effects += item.endEffects
        val entered = enter(plan, state, state.itemIndex + 1, 0L, nowMs, effects, false)
        val t = advance(plan, entered, nowMs, effects)
        return if (failedMessage != null) t.copy(state = t.state.copy(notice = failedMessage)) else t
    }

    /** Milliseconds until the current item's boundary, or null if open-ended / not running. */
    fun msUntilBoundary(plan: List<PlanItem>, state: ExecutionState, nowMs: Long): Long? {
        if (state.status != ExecStatus.RUNNING) return null
        val d = plan.getOrNull(state.itemIndex)?.durationMs ?: return null
        return (d - state.elapsedInItem(nowMs)).coerceAtLeast(0)
    }

    fun view(plan: List<PlanItem>, state: ExecutionState, nowMs: Long): PlayerView {
        val item = plan.getOrNull(state.itemIndex)
        val elapsed = state.elapsedInItem(nowMs)
        val duration = item?.durationMs
        val shown = duration ?: item?.estMs?.takeIf { it > 0 }
        val remainingMs = shown?.let { (it - elapsed).coerceAtLeast(0) }
        val total = ExecutionPlanner.knownTotalMs(plan)
        var done = 0L
        for (i in 0 until state.itemIndex.coerceAtMost(plan.size)) done += ExecutionPlanner.weight(plan[i])
        if (item != null) { val w = ExecutionPlanner.weight(item); if (w > 0) done += elapsed.coerceAtMost(w) }
        val terminal = !state.status.isActive
        val nextItem = plan.drop(state.itemIndex + 1).firstOrNull { it.display != ItemDisplay.INSTANT }
        return PlayerView(
            executionId = state.executionId,
            sequenceId = state.sequenceId,
            sequenceName = state.sequenceName,
            status = state.status,
            title = if (terminal) "Complete" else item?.title ?: "Complete",
            subtitle = if (terminal) "" else item?.subtitle ?: "",
            display = item?.display ?: ItemDisplay.INSTANT,
            stepType = item?.step?.type,
            remainingSec = remainingMs?.let { (it + 999) / 1000 },
            elapsedSec = elapsed / 1000,
            itemProgress = if (shown != null && shown > 0) (elapsed.toFloat() / shown).coerceIn(0f, 1f) else null,
            overallProgress = when {
                terminal && state.status == ExecStatus.COMPLETED -> 1f
                total > 0 -> (done.toFloat() / total).coerceIn(0f, 1f)
                plan.isNotEmpty() -> state.itemIndex.toFloat() / plan.size
                else -> 1f
            },
            rounds = item?.rounds ?: emptyList(),
            nextTitle = nextItem?.title,
            itemNumber = (state.itemIndex + 1).coerceAtMost(plan.size),
            itemCount = plan.size,
            canSkip = !terminal && item != null,
            notice = state.notice,
            itemEndsAtMs = if (state.status == ExecStatus.RUNNING && duration != null) nowMs + (duration - elapsed).coerceAtLeast(0) else null,
        )
    }
}
