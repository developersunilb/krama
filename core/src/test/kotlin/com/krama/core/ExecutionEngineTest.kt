package com.krama.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExecutionEngineTest {

    private fun countdown(id: String, sec: Int, endBell: Boolean = false) =
        Step(id = id, type = StepType.COUNTDOWN, durationSec = sec, endBell = endBell)

    private fun startAt(steps: List<Step>, now: Long = 1_000L): Pair<List<PlanItem>, Transition> {
        val plan = ExecutionPlanner.plan(steps)
        return plan to ExecutionEngine.start(plan, "e1", "s1", "Test", now, 0L)
    }

    @Test fun emptySequenceCompletesImmediately() {
        val (_, t) = startAt(emptyList())
        assertEquals(ExecStatus.COMPLETED, t.state.status)
    }

    @Test fun tenSecondCountdownStartsAtTenNotZero() {
        val (plan, t) = startAt(listOf(countdown("c", 10)), now = 5_000L)
        val v = ExecutionEngine.view(plan, t.state, 5_000L)
        assertEquals(ExecStatus.RUNNING, t.state.status)
        assertEquals(10L, v.remainingSec)
    }

    @Test fun countdownDecreasesWithRealTimeAndTransitionsAtExpiry() {
        val steps = listOf(countdown("c", 10), countdown("d", 5))
        val (plan, t0) = startAt(steps, now = 0L)
        var s = t0.state
        val seen = ArrayList<Long>()
        for (ms in 0L..9_000L step 1_000L) {
            s = ExecutionEngine.tick(plan, s, ms).state
            seen += ExecutionEngine.view(plan, s, ms).remainingSec!!
        }
        assertEquals(listOf(10L, 9L, 8L, 7L, 6L, 5L, 4L, 3L, 2L, 1L), seen)
        assertEquals(0, s.itemIndex)
        s = ExecutionEngine.tick(plan, s, 10_000L).state
        assertEquals(1, s.itemIndex)
        assertEquals(5L, ExecutionEngine.view(plan, s, 10_000L).remainingSec)
    }

    @Test fun lateTickCarriesOverflowIntoNextItem() {
        val (plan, t0) = startAt(listOf(countdown("a", 10), countdown("b", 10)), now = 0L)
        val s = ExecutionEngine.tick(plan, t0.state, 12_500L).state
        assertEquals(1, s.itemIndex)
        assertEquals(8L, ExecutionEngine.view(plan, s, 12_500L).remainingSec) // 7.5s left -> ceil 8
    }

    @Test fun pauseFreezesAndResumeContinuesFromSameRemaining() {
        val (plan, t0) = startAt(listOf(countdown("c", 10)), now = 0L)
        var s = ExecutionEngine.tick(plan, t0.state, 3_000L).state
        s = ExecutionEngine.pause(s, 3_000L).state
        assertEquals(ExecStatus.PAUSED, s.status)
        assertEquals(7L, ExecutionEngine.view(plan, s, 3_000L).remainingSec)
        // Long after the original boundary has passed, still paused and nothing advanced.
        s = ExecutionEngine.tick(plan, s, 60_000L).state
        assertEquals(0, s.itemIndex)
        assertEquals(7L, ExecutionEngine.view(plan, s, 60_000L).remainingSec)
        assertNull(ExecutionEngine.msUntilBoundary(plan, s, 60_000L))
        s = ExecutionEngine.resume(plan, s, 60_000L).state
        assertEquals(ExecStatus.RUNNING, s.status)
        assertEquals(7L, ExecutionEngine.view(plan, s, 60_000L).remainingSec)
        assertEquals(5L, ExecutionEngine.view(plan, s, 62_000L).remainingSec)
        s = ExecutionEngine.tick(plan, s, 67_000L).state
        assertEquals(ExecStatus.COMPLETED, s.status)
    }

    @Test fun stopIsTerminalAndStopsAudio() {
        val (plan, t0) = startAt(listOf(countdown("c", 10)), now = 0L)
        val t = ExecutionEngine.stop(t0.state)
        assertEquals(ExecStatus.STOPPED, t.state.status)
        assertTrue(t.effects.contains(Effect.StopAudio))
        // Ticking a stopped execution does nothing.
        assertEquals(ExecStatus.STOPPED, ExecutionEngine.tick(plan, t.state, 99_000L).state.status)
        // Resume cannot resurrect it.
        assertEquals(ExecStatus.STOPPED, ExecutionEngine.resume(plan, t.state, 99_000L).state.status)
    }

    @Test fun bellAtStartRingsAndPassesThrough() {
        val steps = listOf(Step("b", StepType.BELL), countdown("c", 10))
        val (plan, t) = startAt(steps, now = 0L)
        assertEquals(1, t.state.itemIndex)
        assertTrue(t.effects.any { it is Effect.RingBell })
        assertEquals(10L, ExecutionEngine.view(plan, t.state, 0L).remainingSec)
    }

    @Test fun multiStrikeBellSpacesStrikes() {
        val steps = listOf(Step("b", StepType.BELL, repetitions = 3, intervalSec = 4))
        val (plan, t0) = startAt(steps, now = 0L)
        assertEquals(1, t0.effects.count { it is Effect.RingBell })
        val t1 = ExecutionEngine.tick(plan, t0.state, 4_000L)
        assertEquals(1, t1.effects.count { it is Effect.RingBell })
        val t2 = ExecutionEngine.tick(plan, t1.state, 8_000L)
        assertEquals(1, t2.effects.count { it is Effect.RingBell })
        assertEquals(ExecStatus.COMPLETED, t2.state.status)
    }

    @Test fun countdownEndBellFiresAtCompletion() {
        val (plan, t0) = startAt(listOf(countdown("c", 2, endBell = true)), now = 0L)
        assertFalse(t0.effects.any { it is Effect.RingBell })
        val t = ExecutionEngine.tick(plan, t0.state, 2_000L)
        assertTrue(t.effects.any { it is Effect.RingBell })
    }

    @Test fun nestedRepeatsExpandInOrder() {
        val inner = Step("in", StepType.REPEAT, repeatCount = 2, children = listOf(countdown("x", 1)))
        val outer = Step("out", StepType.REPEAT, repeatCount = 3, children = listOf(countdown("a", 1), inner))
        val plan = ExecutionPlanner.plan(listOf(outer))
        assertEquals(3 * (1 + 2), plan.size)
        assertEquals(listOf("a", "x", "x", "a", "x", "x", "a", "x", "x"), plan.map { it.step.id })
        val r = plan[2].rounds
        assertEquals(2, r.size)
        assertEquals(1, r[0].round); assertEquals(2, r[1].round)
        assertEquals(9L, Sequence("s", "n", steps = listOf(outer)).estimatedDurationSec())
    }

    @Test fun stopStepEndsSequenceEarly() {
        val steps = listOf(countdown("a", 1), Step("stop", StepType.STOP), countdown("never", 100))
        val plan = ExecutionPlanner.plan(steps)
        assertEquals(2, plan.size)
        val t0 = ExecutionEngine.start(plan, "e", "s", "n", 0L, 0L)
        val t = ExecutionEngine.tick(plan, t0.state, 1_000L)
        assertEquals(ExecStatus.COMPLETED, t.state.status)
    }

    @Test fun openEndedCountUpWaitsForSkip() {
        val steps = listOf(Step("u", StepType.COUNT_UP), countdown("c", 3))
        val (plan, t0) = startAt(steps, now = 0L)
        var s = ExecutionEngine.tick(plan, t0.state, 500_000L).state
        assertEquals(0, s.itemIndex)
        assertEquals(500L, ExecutionEngine.view(plan, s, 500_000L).elapsedSec)
        s = ExecutionEngine.skip(plan, s, 500_000L).state
        assertEquals(1, s.itemIndex)
        assertEquals(3L, ExecutionEngine.view(plan, s, 500_000L).remainingSec)
    }

    @Test fun blockingAudioWaitsForFinishEvent() {
        val steps = listOf(Step("a", StepType.PLAY_AUDIO, audioUri = "content://x", waitForAudio = true), countdown("c", 3))
        val (plan, t0) = startAt(steps, now = 0L)
        assertTrue(t0.effects.any { it is Effect.StartAudio })
        var s = ExecutionEngine.tick(plan, t0.state, 100_000L).state
        assertEquals(0, s.itemIndex)
        s = ExecutionEngine.audioFinished(plan, s, 100_000L).state
        assertEquals(1, s.itemIndex)
    }

    @Test fun missingAudioIsSkippedWithNotice() {
        val steps = listOf(Step("a", StepType.PLAY_AUDIO, audioUri = "content://gone"), countdown("c", 3))
        val (plan, t0) = startAt(steps, now = 0L)
        val t = ExecutionEngine.audioFinished(plan, t0.state, 10L, failedMessage = "Audio file unavailable")
        assertEquals(1, t.state.itemIndex)
        assertEquals("Audio file unavailable", t.state.notice)
    }

    @Test fun catchUpAfterLongGapDropsStaleBellsButKeepsPosition() {
        val steps = listOf(countdown("a", 10, endBell = true), countdown("b", 10, endBell = true), countdown("c", 100))
        val (plan, t0) = startAt(steps, now = 0L)
        val t = ExecutionEngine.tick(plan, t0.state, 50_000L)
        assertEquals(2, t.state.itemIndex)
        assertFalse(t.effects.any { it is Effect.RingBell })
        assertEquals(70L, ExecutionEngine.view(plan, t.state, 50_000L).remainingSec)
    }

    @Test fun stateSurvivesJsonRoundTrip() {
        val (plan, t0) = startAt(listOf(countdown("a", 10)), now = 1_000L)
        val paused = ExecutionEngine.pause(t0.state, 4_000L).state
        val restored = Codec.stateFromJson(Codec.stateToJson(paused))
        assertEquals(paused, restored)
        assertEquals(7L, ExecutionEngine.view(plan, restored, 999_999L).remainingSec)
    }

    @Test fun repeatedStartsAreIndependentAndDeterministic() {
        val plan = ExecutionPlanner.plan(listOf(countdown("a", 10)))
        val a = ExecutionEngine.start(plan, "e1", "s", "n", 0L, 0L)
        val b = ExecutionEngine.start(plan, "e1", "s", "n", 0L, 0L)
        assertEquals(a, b)
    }

    @Test fun overallProgressAdvances() {
        val (plan, t0) = startAt(listOf(countdown("a", 10), countdown("b", 10)), now = 0L)
        val s = ExecutionEngine.tick(plan, t0.state, 15_000L).state
        assertEquals(0.75f, ExecutionEngine.view(plan, s, 15_000L).overallProgress, 0.001f)
    }

    @Test fun skipWhilePausedStaysPaused() {
        val (plan, t0) = startAt(listOf(countdown("a", 10), countdown("b", 10)), now = 0L)
        val paused = ExecutionEngine.pause(t0.state, 2_000L).state
        val s = ExecutionEngine.skip(plan, paused, 3_000L).state
        assertEquals(ExecStatus.PAUSED, s.status)
        assertEquals(1, s.itemIndex)
        assertEquals(10L, ExecutionEngine.view(plan, s, 50_000L).remainingSec)
    }

    @Test(expected = PlanTooLargeException::class)
    fun runawayRepeatsAreRejected() {
        val l3 = Step("l3", StepType.REPEAT, repeatCount = 99, children = List(5) { countdown("x$it", 1) })
        val l2 = Step("l2", StepType.REPEAT, repeatCount = 99, children = listOf(l3))
        ExecutionPlanner.plan(listOf(l2))
    }
}
