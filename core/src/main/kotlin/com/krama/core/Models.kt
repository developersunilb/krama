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
    PLAYLIST,
    SPEAK,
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
    const val MAX_TRACKS = 100
    const val MAX_GAP_SEC = 60
    const val MAX_PLAYLIST_LOOPS = 99
    const val MAX_SPEAK_CHARS = 600
    const val MIN_SPEAK_RATE = 0.5f
    const val MAX_SPEAK_RATE = 1.8f

    /** Maximum nesting of REPEAT groups (a group inside a group inside a group). */
    const val MAX_GROUP_DEPTH = 3

    /** Upper bound on the expanded execution plan, protecting against runaway nested repeats. */
    const val MAX_PLAN_ITEMS = 20_000
}

/** One audio file in a PLAYLIST step. [durSec] is 0 when the length could not be read. */
data class Track(
    val id: String,
    val name: String,
    val uri: String,
    val durSec: Int = 0,
)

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
    /** PLAY_AUDIO: length of the chosen file in whole seconds (0 = unknown). */
    val audioDurSec: Int = 0,
    /** PLAYLIST: the files, played in order (or shuffled). */
    val tracks: List<Track> = emptyList(),
    /** PLAYLIST: shuffle once per loop, deterministically from the step id. */
    val shuffle: Boolean = false,
    /** PLAYLIST: how many times the whole list plays. */
    val loops: Int = 1,
    /** PLAYLIST: silent seconds between tracks. */
    val gapSec: Int = 0,
    /** SPEAK: the text read aloud by the device text-to-speech voice. */
    val text: String = "",
    /** SPEAK: when true the sequence waits until the speech has finished. */
    val speakWait: Boolean = true,
    /** SPEAK: speech rate, 1.0 = normal. */
    val rate: Float = 1f,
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
        audioDurSec = audioDurSec.coerceIn(0, Limits.MAX_DURATION_SEC),
        loops = loops.coerceIn(1, Limits.MAX_PLAYLIST_LOOPS),
        gapSec = gapSec.coerceIn(0, Limits.MAX_GAP_SEC),
        text = text.take(Limits.MAX_SPEAK_CHARS),
        rate = if (rate.isNaN()) 1f else rate.coerceIn(Limits.MIN_SPEAK_RATE, Limits.MAX_SPEAK_RATE),
        tracks = tracks.take(Limits.MAX_TRACKS).map { it.copy(name = it.name.take(120), durSec = it.durSec.coerceIn(0, Limits.MAX_DURATION_SEC)) },
        children = if (type == StepType.REPEAT) children.map { it.sanitized() } else emptyList(),
    )
}

/**
 * Optional wake-up schedule. [daysMask] bit 0 = Monday ... bit 6 = Sunday; 0 means "once" (the next
 * time the clock reaches [hour]:[minute]).
 */
data class Schedule(
    val enabled: Boolean = false,
    val hour: Int = 6,
    val minute: Int = 30,
    val daysMask: Int = 0b0011111,
) {
    fun sanitized() = copy(hour = hour.coerceIn(0, 23), minute = minute.coerceIn(0, 59), daysMask = daysMask and 0x7F)
    fun runsOn(dayIndexMon0: Int): Boolean = daysMask == 0 || (daysMask shr dayIndexMon0) and 1 == 1
    fun timeText(): String = "%02d:%02d".format(hour, minute)
    fun daysText(): String = when (daysMask) {
        0 -> "Once"
        0x7F -> "Every day"
        0b0011111 -> "Mon–Fri"
        0b1100000 -> "Weekends"
        else -> listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").filterIndexed { i, _ -> (daysMask shr i) and 1 == 1 }.joinToString(" ")
    }
    fun summary(): String = "${timeText()} · ${daysText()}"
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
    val schedule: Schedule = Schedule(),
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
        StepType.PLAY_AUDIO -> if (s.waitForAudio) audioLen(s) else 0L
        StepType.PLAYLIST -> playlist(s)
        StepType.SPEAK -> if (s.speakWait) speakSec(s) else 0L
        StepType.REPEAT -> estimate(s.children) * s.repeatCount
        else -> 0L
    }

    /** Play length of a PLAY_AUDIO step: known file length x repeats, capped by the optional limit. */
    fun audioLen(s: Step): Long {
        val len = if (s.audioDurSec > 0) s.audioDurSec.toLong() * s.audioRepeat else 0L
        return if (s.durationSec > 0) (if (len > 0) minOf(len, s.durationSec.toLong()) else s.durationSec.toLong()) else len
    }

    /** Rough speaking time: about 2.4 words a second at normal speed, plus a second of lead-in. */
    fun speakSec(s: Step): Long {
        val words = s.text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
        return if (words == 0) 0L else Math.ceil(words / (2.4 * s.rate)).toLong() + 1
    }

    /** Sum of the tracks over every loop plus the gaps between consecutive tracks. */
    fun playlist(s: Step): Long {
        val n = s.tracks.size
        if (n == 0) return 0L
        val sum = s.tracks.sumOf { it.durSec.toLong() }
        return sum * s.loops + maxOf(0L, n.toLong() * s.loops - 1) * s.gapSec
    }

    fun isOpenEnded(s: Step): Boolean = when (s.type) {
        StepType.COUNT_UP -> s.durationSec == 0
        StepType.PLAY_AUDIO -> s.waitForAudio && audioLen(s) == 0L
        StepType.PLAYLIST -> s.tracks.any { it.durSec == 0 }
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
