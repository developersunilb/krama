package com.krama.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakTest {
    private fun sp(text: String, wait: Boolean = true, rate: Float = 1f) =
        Step("s", StepType.SPEAK, text = text, speakWait = wait, rate = rate)

    @Test fun blockingSpeechIsAnOpenAudioItemWithEstimate() {
        val plan = ExecutionPlanner.plan(listOf(sp("one two three four five six")))
        val item = plan.single()
        assertEquals(ItemDisplay.AUDIO, item.display)
        assertEquals(null, item.durationMs)
        assertEquals(4_000L, item.estMs)   // ceil(6 / 2.4) = 3, plus 1
        val fx = item.startEffects.single() as Effect.Speak
        assertTrue(fx.blocking); assertEquals("one two three four five six", fx.text)
    }

    @Test fun backgroundSpeechIsInstant() {
        val item = ExecutionPlanner.plan(listOf(sp("hello there", wait = false))).single()
        assertEquals(ItemDisplay.INSTANT, item.display)
        assertEquals(0L, Durations.estimate(sp("hello there", wait = false)))
    }

    @Test fun estimateScalesWithRateAndEmptyTextIsZero() {
        assertEquals(0L, Durations.speakSec(sp("   ")))
        assertTrue(Durations.speakSec(sp("a b c d e f g h", rate = 1.8f)) < Durations.speakSec(sp("a b c d e f g h", rate = 0.8f)))
    }

    @Test fun jsonRoundTripAndOldFilesStillLoad() {
        val s = sp("Keep breathing", wait = false, rate = 1.25f).copy(volume = 0.5f)
        val back = Codec.stepsFromJson(Codec.stepsToJson(listOf(s))).single()
        assertEquals("Keep breathing", back.text); assertEquals(false, back.speakWait); assertEquals(1.25f, back.rate)
        val old = Codec.stepsFromJson("""[{"id":"a","type":"BELL"}]""").single()
        assertEquals(true, old.speakWait); assertEquals(1f, old.rate); assertEquals("", old.text)
    }

    @Test fun sanitizeClampsTextAndRate() {
        val s = sp("x".repeat(900), rate = 9f).sanitized()
        assertEquals(Limits.MAX_SPEAK_CHARS, s.text.length); assertEquals(Limits.MAX_SPEAK_RATE, s.rate)
    }
}
