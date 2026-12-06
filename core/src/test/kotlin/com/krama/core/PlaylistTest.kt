package com.krama.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistTest {
    private fun tr(i: Int, d: Int = 10) = Track("t$i", "Track $i", "content://x/$i", d)
    private fun pl(n: Int, shuffle: Boolean = false, loops: Int = 1, gap: Int = 0, d: Int = 10) =
        Step("p", StepType.PLAYLIST, tracks = (1..n).map { tr(it, d) }, shuffle = shuffle, loops = loops, gapSec = gap)

    @Test fun expandsOneBlockingAudioItemPerTrack() {
        val plan = ExecutionPlanner.plan(listOf(pl(3)))
        assertEquals(3, plan.size)
        assertEquals(listOf("Track 1", "Track 2", "Track 3"), plan.map { it.title })
        assertTrue(plan.all { it.display == ItemDisplay.AUDIO && it.durationMs == null && it.estMs == 10_000L })
        val fx = plan[0].startEffects.single() as Effect.StartAudio
        assertTrue(fx.blocking); assertEquals("content://x/1", fx.uri); assertEquals(1, fx.repeat)
    }

    @Test fun gapsAndLoopsAddItems() {
        val plan = ExecutionPlanner.plan(listOf(pl(2, loops = 2, gap = 3)))
        // 4 tracks and 3 gaps between them
        assertEquals(7, plan.size)
        assertEquals(3, plan.count { it.display == ItemDisplay.COUNTDOWN && it.durationMs == 3000L })
    }

    @Test fun shuffleIsDeterministicAndUsesEveryTrackOncePerLoop() {
        val a = ExecutionPlanner.plan(listOf(pl(8, shuffle = true, loops = 2))).map { it.title }
        val b = ExecutionPlanner.plan(listOf(pl(8, shuffle = true, loops = 2))).map { it.title }
        assertEquals(a, b)
        assertEquals((1..8).map { "Track $it" }, a.take(8).sorted())
        assertEquals((1..8).map { "Track $it" }, a.drop(8).sorted())
        assertFalse(a.take(8) == (1..8).map { "Track $it" })
    }

    @Test fun estimateSumsTracksLoopsAndGaps() {
        assertEquals(30L, Durations.estimate(listOf(pl(3))))
        assertEquals(2 * 30L + 5 * 4L, Durations.estimate(listOf(pl(3, loops = 2, gap = 4))))
        assertFalse(Durations.isOpenEnded(pl(3)))
        assertTrue(Durations.isOpenEnded(pl(3, d = 0)))
    }

    @Test fun audioLengthCountsTowardsEstimate() {
        val s = Step("a", StepType.PLAY_AUDIO, audioDurSec = 125, audioRepeat = 2)
        assertEquals(250L, Durations.estimate(listOf(s)))
        assertEquals(60L, Durations.estimate(listOf(s.copy(durationSec = 60))))
        assertEquals(0L, Durations.estimate(listOf(s.copy(waitForAudio = false))))
        assertTrue(Durations.isOpenEnded(s.copy(audioDurSec = 0)))
        assertFalse(Durations.isOpenEnded(s))
    }

    @Test fun viewUsesEstimateForCountdownAndProgress() {
        val plan = ExecutionPlanner.plan(listOf(pl(2)))
        val t = ExecutionEngine.start(plan, "x", "S", "seq", 0L, 0L)
        val v = ExecutionEngine.view(plan, t.state, 4_000L)
        assertEquals(6L, v.remainingSec)
        assertEquals(0.4f, v.itemProgress!!, 0.001f)
        assertEquals(0.2f, v.overallProgress, 0.001f)
    }

    @Test fun playlistAndScheduleRoundTripThroughJson() {
        val step = pl(2, shuffle = true, loops = 3, gap = 2)
        val q = Sequence("q", "Wake", steps = listOf(step, Step("a", StepType.PLAY_AUDIO, audioDurSec = 99)),
            schedule = Schedule(true, 6, 45, 0b0100001))
        val back = Codec.sequenceFromJson(Codec.sequenceToJson(q))
        assertEquals(q, back)
        val imported = Codec.importJson(Codec.exportJson(listOf(q), 1L)).single()
        assertEquals(q.schedule, imported.schedule)
    }

    @Test fun oldJsonWithoutNewFieldsStillLoads() {
        val old = """{"id":"q","name":"Old","steps":[{"id":"s","type":"PLAY_AUDIO","audioUri":"u","audioName":"n"}]}"""
        val q = Codec.sequenceFromJson(old)
        assertEquals(0, q.steps[0].audioDurSec); assertFalse(q.schedule.enabled)
    }

    @Test fun clampsHostileValues() {
        val json = """{"id":"q","name":"X","schedule":{"enabled":true,"hour":99,"minute":-4,"daysMask":9999},
          "steps":[{"id":"s","type":"PLAYLIST","loops":1000,"gapSec":9999,"tracks":[{"id":"a","name":"n","uri":"u","durSec":-5}]}]}"""
        val q = Codec.sequenceFromJson(json)
        assertEquals(23, q.schedule.hour); assertEquals(0, q.schedule.minute); assertEquals(0x7F and 9999, q.schedule.daysMask)
        assertEquals(Limits.MAX_PLAYLIST_LOOPS, q.steps[0].loops); assertEquals(Limits.MAX_GAP_SEC, q.steps[0].gapSec)
        assertEquals(0, q.steps[0].tracks[0].durSec)
    }

    @Test fun scheduleText() {
        assertEquals("06:30 · Mon–Fri", Schedule(true, 6, 30, 0b0011111).summary())
        assertEquals("07:05 · Once", Schedule(true, 7, 5, 0).summary())
        assertEquals("Sat Sun".let { "Weekends" }, Schedule(daysMask = 0b1100000).daysText())
    }
}
