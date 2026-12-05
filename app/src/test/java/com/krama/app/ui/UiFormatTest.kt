package com.krama.app.ui

import com.krama.core.Sequence
import com.krama.core.Step
import com.krama.core.StepType
import org.junit.Assert.assertEquals
import org.junit.Test

class UiFormatTest {

    private fun seq(vararg steps: Step, name: String = "Test") =
        Sequence(id = "s1", name = name, steps = steps.toList())

    @Test
    fun emptySequenceIsUntimed() {
        assertEquals("Untimed", UiFormat.durationLabel(seq()))
    }

    @Test
    fun fixedDurationShowsEstimate() {
        val s = seq(Step("a", StepType.COUNTDOWN, durationSec = 600))
        assertEquals("≈ 10 min", UiFormat.durationLabel(s))
    }

    @Test
    fun openEndedStepAddsPlus() {
        val s = seq(
            Step("a", StepType.COUNTDOWN, durationSec = 60),
            Step("b", StepType.COUNT_UP, durationSec = 0),
        )
        assertEquals("≈ 1 min +", UiFormat.durationLabel(s))
    }

    @Test
    fun neverUsed() {
        assertEquals("Not used yet", UiFormat.lastUsedLabel(null, 1_000_000L))
    }

    @Test
    fun usedJustNow() {
        val now = 10_000_000L
        assertEquals("Used just now", UiFormat.lastUsedLabel(now - 30_000L, now))
    }

    @Test
    fun usedMinutesAndHoursAgo() {
        val now = 100_000_000L
        assertEquals("Used 5 min ago", UiFormat.lastUsedLabel(now - 5 * 60_000L, now))
        assertEquals("Used 3 h ago", UiFormat.lastUsedLabel(now - 3 * 3_600_000L, now))
    }

    @Test
    fun usedDaysAgo() {
        val now = 1_000_000_000L
        assertEquals("Used 3 days ago", UiFormat.lastUsedLabel(now - 3 * 24 * 3_600_000L, now))
    }
}
