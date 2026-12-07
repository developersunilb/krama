package com.krama.core

/** Side effects the platform layer performs when the engine crosses a boundary. */
sealed class Effect {
    data class RingBell(val sound: BellSound, val volume: Float) : Effect()
    data class Vibrate(val durationMs: Int) : Effect()
    data class StartAudio(
        val uri: String,
        val name: String,
        val volume: Float,
        val repeat: Int,
        /** Stop playback after this many ms; null = play to the end. */
        val maxDurationMs: Long?,
        /** True when the sequence is waiting on this playback to finish. */
        val blocking: Boolean,
    ) : Effect()
    /** Read [text] aloud with the device text-to-speech voice. */
    data class Speak(val text: String, val volume: Float, val rate: Float, val blocking: Boolean) : Effect()
    data object StopAudio : Effect()
    data object StopVibration : Effect()
}

/** Where an item sits inside repeat groups, outermost first. */
data class Round(val groupId: String, val groupLabel: String, val round: Int, val of: Int)

enum class ItemDisplay { COUNTDOWN, COUNT_UP, BELL, AUDIO, INSTANT }

/**
 * One concrete unit of execution after repeat groups are expanded.
 * [durationMs] null means open-ended: the item ends on an external event
 * (the user taps Next, or blocking audio finishes).
 */
data class PlanItem(
    val step: Step,
    val title: String,
    val subtitle: String,
    val display: ItemDisplay,
    val durationMs: Long?,
    val startEffects: List<Effect>,
    val endEffects: List<Effect>,
    val rounds: List<Round>,
    /** True if this item terminates the sequence (a STOP step). */
    val terminates: Boolean = false,
    /** Best-known length in ms for open-ended audio (0 = unknown); only used for display and progress. */
    val estMs: Long = 0L,
)

class PlanTooLargeException(message: String) : IllegalArgumentException(message)

object ExecutionPlanner {

    fun defaultTitle(type: StepType): String = when (type) {
        StepType.COUNTDOWN -> "Countdown"
        StepType.BELL -> "Bell"
        StepType.PLAY_AUDIO -> "Play audio"
        StepType.PLAYLIST -> "Playlist"
        StepType.SPEAK -> "Speak text"
        StepType.WAIT -> "Wait"
        StepType.REPEAT -> "Repeat"
        StepType.COUNT_UP -> "Count up"
        StepType.VIBRATION -> "Vibrate"
        StepType.STOP_AUDIO -> "Stop audio"
        StepType.STOP -> "End sequence"
    }

    fun title(step: Step): String = step.label.ifBlank { defaultTitle(step.type) }

    /** Expands [steps] into a flat, deterministic list of items. */
    fun plan(steps: List<Step>): List<PlanItem> {
        val out = ArrayList<PlanItem>()
        expand(steps.map { it.sanitized() }, emptyList(), out)
        return out
    }

    private fun guard(out: List<PlanItem>) {
        if (out.size > Limits.MAX_PLAN_ITEMS) {
            throw PlanTooLargeException("This sequence expands to more than ${Limits.MAX_PLAN_ITEMS} steps. Reduce repeat counts.")
        }
    }

    /** Returns true if a STOP step was reached (nothing after it can run). */
    private fun expand(steps: List<Step>, rounds: List<Round>, out: MutableList<PlanItem>): Boolean {
        for (s in steps) {
            guard(out)
            when (s.type) {
                StepType.REPEAT -> {
                    for (r in 1..s.repeatCount) {
                        val stopped = expand(s.children, rounds + Round(s.id, title(s), r, s.repeatCount), out)
                        if (stopped) return true
                    }
                }
                StepType.BELL -> {
                    for (r in 1..s.repetitions) {
                        val sub = if (s.repetitions > 1) "Strike $r of ${s.repetitions}" else s.bellSound.displayName
                        out += PlanItem(
                            step = s, title = title(s), subtitle = sub, display = ItemDisplay.BELL,
                            durationMs = if (r < s.repetitions) s.intervalSec * 1000L else 0L,
                            startEffects = listOf(Effect.RingBell(s.bellSound, s.volume)),
                            endEffects = emptyList(), rounds = rounds,
                        )
                    }
                }
                StepType.COUNTDOWN, StepType.WAIT -> out += PlanItem(
                    step = s, title = title(s),
                    subtitle = Durations.human(s.durationSec.toLong()),
                    display = ItemDisplay.COUNTDOWN,
                    durationMs = s.durationSec * 1000L,
                    startEffects = emptyList(),
                    endEffects = completionEffects(s),
                    rounds = rounds,
                )
                StepType.COUNT_UP -> out += PlanItem(
                    step = s, title = title(s),
                    subtitle = if (s.durationSec > 0) "Target ${Durations.human(s.durationSec.toLong())}" else "Tap Next when you are done",
                    display = ItemDisplay.COUNT_UP,
                    durationMs = if (s.durationSec > 0) s.durationSec * 1000L else null,
                    startEffects = emptyList(),
                    endEffects = completionEffects(s),
                    rounds = rounds,
                )
                StepType.PLAY_AUDIO -> {
                    val maxMs = if (s.durationSec > 0) s.durationSec * 1000L else null
                    val blocking = s.waitForAudio
                    out += PlanItem(
                        step = s, title = title(s),
                        subtitle = s.audioName.ifBlank { "No file selected" },
                        display = if (blocking) ItemDisplay.AUDIO else ItemDisplay.INSTANT,
                        // Blocking with a max duration is timed; blocking without one waits for the
                        // end of playback; non-blocking starts playback and moves straight on.
                        durationMs = if (blocking) maxMs else 0L,
                        startEffects = listOf(Effect.StartAudio(s.audioUri, s.audioName, s.volume, s.audioRepeat, maxMs, blocking)),
                        endEffects = if (blocking && maxMs != null) listOf(Effect.StopAudio) else emptyList(),
                        rounds = rounds,
                        estMs = if (blocking) Durations.audioLen(s) * 1000L else 0L,
                    )
                }
                StepType.SPEAK -> {
                    val fx = Effect.Speak(s.text, s.volume, s.rate, s.speakWait)
                    out += PlanItem(
                        step = s, title = title(s), subtitle = s.text.trim().take(80),
                        display = if (s.speakWait) ItemDisplay.AUDIO else ItemDisplay.INSTANT,
                        durationMs = if (s.speakWait) null else 0L,
                        startEffects = listOf(fx), endEffects = emptyList(), rounds = rounds,
                        estMs = if (s.speakWait) Durations.speakSec(s) * 1000L else 0L,
                    )
                }
                StepType.PLAYLIST -> {
                    val n = s.tracks.size
                    var k = 0
                    for (loop in 1..s.loops) {
                        val order = if (s.shuffle) shuffled(s.tracks, s.id + ":" + loop) else s.tracks
                        for (t in order) {
                            guard(out)
                            k++
                            if (s.gapSec > 0 && k > 1) out += PlanItem(
                                step = s, title = title(s), subtitle = "Next track soon", display = ItemDisplay.COUNTDOWN,
                                durationMs = s.gapSec * 1000L, startEffects = emptyList(), endEffects = emptyList(), rounds = rounds,
                            )
                            val sub = "${title(s)} · track ${(k - 1) % n + 1} of $n" + if (s.loops > 1) " · round $loop of ${s.loops}" else ""
                            out += PlanItem(
                                step = s, title = t.name, subtitle = sub, display = ItemDisplay.AUDIO, durationMs = null,
                                startEffects = listOf(Effect.StartAudio(t.uri, t.name, s.volume, 1, null, true)),
                                endEffects = emptyList(), rounds = rounds, estMs = t.durSec * 1000L,
                            )
                        }
                    }
                }
                StepType.VIBRATION -> out += instant(s, rounds, listOf(Effect.Vibrate(s.vibrationMs)))
                StepType.STOP_AUDIO -> out += instant(s, rounds, listOf(Effect.StopAudio))
                StepType.STOP -> {
                    out += instant(s, rounds, emptyList()).copy(terminates = true)
                    return true
                }
            }
        }
        return false
    }

    /**
     * Deterministic shuffle: the same [seed] always gives the same order, so a plan rebuilt after
     * the process was killed lines up with the saved item index. FNV-1a seeded LCG, same as the web app.
     */
    fun shuffled(items: List<Track>, seed: String): List<Track> {
        var h = 2166136261L
        for (c in seed) { h = h xor c.code.toLong(); h = (h * 16777619L) and 0xFFFFFFFFL }
        val a = items.toMutableList()
        for (i in a.size - 1 downTo 1) {
            h = (h * 1664525L + 1013904223L) and 0xFFFFFFFFL
            val j = (h % (i + 1)).toInt()
            val t = a[i]; a[i] = a[j]; a[j] = t
        }
        return a
    }

    private fun instant(s: Step, rounds: List<Round>, effects: List<Effect>) = PlanItem(
        step = s, title = title(s), subtitle = "", display = ItemDisplay.INSTANT, durationMs = 0L,
        startEffects = effects, endEffects = emptyList(), rounds = rounds,
    )

    private fun completionEffects(s: Step): List<Effect> = buildList {
        if (s.endBell) add(Effect.RingBell(s.bellSound, s.volume))
        if (s.endVibrate) add(Effect.Vibrate(600))
    }

    /** Sum of all known durations, used for overall progress. */
    fun knownTotalMs(plan: List<PlanItem>): Long = plan.sumOf { weight(it) }

    /** Known length of an item for progress: real duration, else the audio length estimate. */
    fun weight(i: PlanItem): Long = i.durationMs?.takeIf { it > 0 } ?: i.estMs
}
