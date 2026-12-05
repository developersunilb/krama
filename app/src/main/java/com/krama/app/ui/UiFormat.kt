package com.krama.app.ui

import com.krama.core.Durations
import com.krama.core.Sequence

/**
 * Pure, Android-free formatting helpers for the sequence list. Kept out of the composables so
 * the wording rules can be unit tested on the JVM without an emulator.
 */
object UiFormat {

    /** "Untimed", "≈ 10 min", or "≈ 5 min +" when the estimate excludes open-ended steps. */
    fun durationLabel(s: Sequence): String {
        val sec = s.estimatedDurationSec()
        val base = if (sec == 0L) "Untimed" else "≈ ${Durations.human(sec)}"
        return if (s.hasOpenEndedSteps() && sec > 0) "$base +" else base
    }

    /** Relative "last used" wording. [now] is passed in so the result is deterministic in tests. */
    fun lastUsedLabel(at: Long?, now: Long): String {
        if (at == null) return "Not used yet"
        val min = (now - at) / 60_000
        return when {
            min < 1 -> "Used just now"
            min < 60 -> "Used $min min ago"
            min < 24 * 60 -> "Used ${min / 60} h ago"
            min < 2 * 24 * 60 -> "Used yesterday"
            else -> "Used ${min / (24 * 60)} days ago"
        }
    }
}
