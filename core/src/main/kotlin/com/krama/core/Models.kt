package com.krama.core

/**
 * The kinds of control a user can place in a sequence.
 *
 * The visual START / END anchors in the builder are not steps: every sequence
 * implicitly starts at its first step and ends after its last one.
 */
enum class StepType {
    COUNTDOWN,
    BELL,
    PLAY_AUDIO,
    WAIT,
    REPEAT,
    COUNT_UP,
    VIBRATION,
    STOP_AUDIO,
    STOP;

    val isTimed: Boolean get() = this == COUNTDOWN || this == WAIT || this == COUNT_UP
}

/** Built-in bell sounds. Audio assets are synthesised for KRAMA and bundled in the app. */
enum class BellSound(val displayName: String) {
    SINGING_BOWL("Singing bowl"),
    TEMPLE_BELL("Temple bell"),
    TINGSHA("Tingsha"),
    SOFT_CHIME("Soft chime"),
    GONG("Deep gong");

    companion object {
        fun fromName(name: String?): BellSound = entries.firstOrNull { it.name == name } ?: SINGING_BOWL
    }
}

object Limits {
    const val MAX_DURATION_SEC = 24 * 3600 - 1
    const val MAX_BELL_REPETITIONS = 21
    const val MAX_BELL_INTERVAL_SEC = 600
    const val MAX_REPEAT_COUNT = 99
    const val MAX_AUDIO_REPEAT = 99
    const val MAX_VIBRATION_MS = 5000

    /** Maximum nesting of REPEAT groups (a group inside a group inside a group). */
    const val MAX_GROUP_DEPTH = 3

    /** Upper bound on the expanded execution plan, protecting against runaway nested repeats. */
    const val MAX_PLAN_ITEMS = 20_000
}

/**
 * One control in a sequence. A flat property bag keeps editing and serialisation simple;
 * each [StepType] reads only the properties relevant to it.
 */
data class Step(
    val id: String,
    val type: StepType,
    /** Optional user-supplied name shown instead of the default type name. */
    val label: String = "",
    /**
     * COUNTDOWN / WAIT: length of the step.
     * COUNT_UP: target length; 0 means "until I tap Next".
     * PLAY_AUDIO: optional maximum playback length; 0 means play the whole file.
     */
    val durationSec: Int = 0,
    val bellSound: BellSound = BellSound.SINGING_BOWL,
    /** BELL: number of strikes. */
    val repetitions: Int = 1,
    /** BELL: seconds between strikes. */
    val intervalSec: Int = 5,
    /** BELL / PLAY_AUDIO volume, 0..1. */
    val volume: Float = 0.8f,
    /** COUNTDOWN / COUNT_UP: ring a bell when the step completes. */
    val endBell: Boolean = false,
    /** COUNTDOWN / COUNT_UP: vibrate when the step completes. */
    val endVibrate: Boolean = false,
    val audioUri: String = "",
    val audioName: String = "",
    /** PLAY_AUDIO: how many times to play the file back to back. */
    val audioRepeat: Int = 1,
    /** PLAY_AUDIO: when true the sequence waits for playback to finish before continuing. */
    val waitForAudio: Boolean = true,
    /** REPEAT: number of rounds. */
    val repeatCount: Int = 3,
    /** VIBRATION: length in milliseconds. */
    val vibrationMs: Int = 400,
    /** REPEAT: the steps inside the group. */
    val children: List<Step> = emptyList(),
) {
    /** Returns a copy with every numeric property clamped into its valid range. */
    fun sanitized(): Step = copy(
        durationSec = durationSec.coerceIn(0, Limits.MAX_DURATION_SEC),
        repetitions = repetitions.coerceIn(1, Limits.MAX_BELL_REPETITIONS),
        intervalSec = intervalSec.coerceIn(1, Limits.MAX_BELL_INTERVAL_SEC),
        volume = if (volume.isNaN()) 0.8f else volume.coerceIn(0f, 1f),
        audioRepeat = audioRepeat.coerceIn(1, Limits.MAX_AUDIO_REPEAT),
        repeatCount = repeatCount.coerceIn(1, Limits.MAX_REPEAT_COUNT),
        vibrationMs = vibrationMs.coerceIn(50, Limits.MAX_VIBRATION_MS),
        label = label.take(60),
        children = if (type == StepType.REPEAT) children.map { it.sanitized() } else emptyList(),
    )
}

data class Sequence(
    val id: String,
    val name: String,
    val icon: String = "🧘",
    val description: String = "",
    val steps: List<Step> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val lastUsedAt: Long? = null,
) {
    /**
     * Estimated running time in seconds. Open-ended steps (count-up without a target,
     * audio played to the end) contribute 0 because their length is not known in advance.
     */
    fun estimatedDurationSec(): Long = Durations.estimate(steps)

    /** True when the estimate excludes steps whose length is only known at run time. */
    fun hasOpenEndedSteps(): Boolean = StepTree.all(steps).any { Durations.isOpenEnded(it) }

    fun stepCount(): Int = StepTree.all(steps).size
}

object Durations {
    fun estimate(steps: List<Step>): Long {
        var total = 0L
        for (s in steps) {
            total += estimate(s)
            if (s.type == StepType.STOP) break
        }
        return total
    }

    fun estimate(s: Step): Long = when (s.type) {
        StepType.COUNTDOWN, StepType.WAIT, StepType.COUNT_UP -> s.durationSec.toLong()
        StepType.BELL -> (s.repetitions - 1).coerceAtLeast(0).toLong() * s.intervalSec
        StepType.PLAY_AUDIO -> if (s.waitForAudio) s.durationSec.toLong() else 0L
        StepType.REPEAT -> estimate(s.children) * s.repeatCount
        else -> 0L
    }

    fun isOpenEnded(s: Step): Boolean = when (s.type) {
        StepType.COUNT_UP -> s.durationSec == 0
        StepType.PLAY_AUDIO -> s.waitForAudio && s.durationSec == 0
        else -> false
    }

    /** "1:05:09", "12:30", "0:45" */
    fun clock(totalSec: Long): String {
        val t = totalSec.coerceAtLeast(0)
        val h = t / 3600
        val m = (t % 3600) / 60
        val s = t % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    /** "1 h 5 min", "12 min", "45 s" — for summaries. */
    fun human(totalSec: Long): String {
        val t = totalSec.coerceAtLeast(0)
        val h = t / 3600
        val m = (t % 3600) / 60
        val s = t % 60
        return when {
            h > 0 && m > 0 -> "$h h $m min"
            h > 0 -> "$h h"
            m > 0 && s > 0 -> "$m min $s s"
            m > 0 -> "$m min"
            else -> "$s s"
        }
    }
}
