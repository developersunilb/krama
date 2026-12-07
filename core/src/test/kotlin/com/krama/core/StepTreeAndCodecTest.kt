package com.krama.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StepTreeAndCodecTest {
    private var n = 0
    private fun id() = "n${n++}"
    private fun cd(id: String) = Step(id, StepType.COUNTDOWN, durationSec = 60)
    private fun rep(id: String, vararg kids: Step) = Step(id, StepType.REPEAT, children = kids.toList())

    private fun ids(steps: List<Step>): String = steps.joinToString(",") {
        if (it.children.isEmpty() && it.type != StepType.REPEAT) it.id else "${it.id}[${ids(it.children)}]"
    }

    @Test fun insertAtTopAndIntoGroup() {
        var t = listOf(cd("a"), rep("g", cd("x")))
        t = StepTree.insert(t, Slot(null, 1), cd("b"))
        t = StepTree.insert(t, Slot("g", 0), cd("y"))
        assertEquals("a,b,g[y,x]", ids(t))
    }

    @Test fun moveDownWithinSameParentAdjustsIndex() {
        val t = listOf(cd("a"), cd("b"), cd("c"))
        // Drop "a" above "c" (slot index 2 in the pre-move tree) -> b,a,c
        assertEquals("b,a,c", ids(StepTree.move(t, "a", Slot(null, 2))!!))
        // Drop "a" at the end -> b,c,a
        assertEquals("b,c,a", ids(StepTree.move(t, "a", Slot(null, 3))!!))
        // Drop "c" at the top -> c,a,b
        assertEquals("c,a,b", ids(StepTree.move(t, "c", Slot(null, 0))!!))
    }

    @Test fun moveIntoAndOutOfGroups() {
        val t = listOf(cd("a"), rep("g", cd("x")), cd("b"))
        val into = StepTree.move(t, "a", Slot("g", 1))!!
        assertEquals("g[x,a],b", ids(into))
        val out = StepTree.move(into, "x", Slot(null, 2))!!
        assertEquals("g[a],b,x", ids(out))
    }

    @Test fun cannotDropGroupIntoItself() {
        val t = listOf(rep("g", rep("h", cd("x"))))
        assertNull(StepTree.move(t, "g", Slot("h", 0)))
        assertNull(StepTree.move(t, "g", Slot("g", 0)))
    }

    @Test fun nestingDepthIsLimited() {
        val t = listOf(rep("g1", rep("g2", rep("g3"))))
        assertTrue(StepTree.canPlace(t, cd("x"), Slot("g3", 0)))
        assertFalse(StepTree.canPlace(t, rep("g4"), Slot("g3", 0)))
        assertFalse(StepTree.canPlace(t, cd("x"), Slot("missing", 0)))
        assertFalse(StepTree.canPlace(listOf(cd("a")), cd("x"), Slot("a", 0)))
    }

    @Test fun duplicateDeepCopiesWithNewIds() {
        val t = listOf(rep("g", cd("x")), cd("b"))
        val (out, newId) = StepTree.duplicate(t, "g", ::id)
        assertEquals(3, out.size)
        assertEquals(newId, out[1].id)
        assertNotEquals("x", out[1].children[0].id)
        val all = StepTree.all(out).map { it.id }
        assertEquals(all.size, all.toSet().size)
    }

    @Test fun nudgeMovesWithinParent() {
        val t = listOf(cd("a"), cd("b"), cd("c"))
        assertEquals("b,a,c", ids(StepTree.nudge(t, "a", +1)))
        assertEquals("a,b,c", ids(StepTree.nudge(t, "a", -1)))
    }

    @Test fun rowsIncludeGroupEndsWithCorrectSlots() {
        val t = listOf(cd("a"), rep("g", cd("x")), cd("b"))
        val rows = StepTree.rows(t)
        assertEquals(listOf("s:a", "s:g", "s:x", "e:g", "s:b"), rows.map { it.key })
        assertEquals(Slot("g", 1), rows[3].slotBefore)
        assertEquals(Slot(null, 2), rows[4].slotBefore)
        assertEquals(1, rows[2].depth)
    }

    @Test fun removeDeletesNestedStep() {
        val t = listOf(rep("g", cd("x"), cd("y")))
        assertEquals("g[y]", ids(StepTree.remove(t, "x")))
    }

    @Test fun sequenceJsonRoundTrip() {
        val q = Sequence(
            id = "q1", name = "Morning \"Sadhana\"\nक्रम", icon = "🌅", description = "d",
            steps = listOf(
                Step("b", StepType.BELL, bellSound = BellSound.GONG, repetitions = 3, volume = 0.5f),
                rep("g", cd("x"), Step("au", StepType.PLAY_AUDIO, audioUri = "content://a/b", audioName = "om.mp3")),
            ),
            createdAt = 10L, updatedAt = 20L, lastUsedAt = 30L,
        )
        val back = Codec.sequenceFromJson(Codec.sequenceToJson(q))
        assertEquals(q, back)
    }

    @Test fun exportImportRoundTripAndValidation() {
        val q = Sequence("q", "N", steps = listOf(cd("a")))
        val json = Codec.exportJson(listOf(q), 1L)
        assertEquals(listOf(q), Codec.importJson(json))
        fun rejects(text: String) {
            try { Codec.importJson(text); throw AssertionError("accepted: $text") } catch (_: ImportException) {}
        }
        rejects("not json")
        rejects("{\"format\":\"other\",\"sequences\":[]}")
        rejects("{\"format\":\"krama\",\"version\":1,\"sequences\":[]}")
        rejects("{\"format\":\"krama\",\"version\":1,\"sequences\":[{\"id\":\"x\",\"steps\":[{\"id\":\"a\",\"type\":\"NUKE\"}]}]}")
        rejects("{\"format\":\"krama\",\"version\":99,\"sequences\":[{\"id\":\"x\"}]}")
    }

    @Test fun importClampsOutOfRangeValues() {
        val text = "{\"format\":\"krama\",\"version\":1,\"sequences\":[{\"id\":\"x\",\"name\":\"\",\"steps\":[" +
            "{\"id\":\"a\",\"type\":\"COUNTDOWN\",\"durationSec\":-5}," +
            "{\"id\":\"b\",\"type\":\"REPEAT\",\"repeatCount\":100000,\"children\":[]}]}]}"
        val q = Codec.importJson(text).single()
        assertEquals("Untitled sequence", q.name)
        assertEquals(0, q.steps[0].durationSec)
        assertEquals(Limits.MAX_REPEAT_COUNT, q.steps[1].repeatCount)
    }

    @Test fun clockFormatting() {
        assertEquals("0:10", Durations.clock(10))
        assertEquals("12:30", Durations.clock(750))
        assertEquals("1:05:09", Durations.clock(3909))
        assertEquals("1 h 5 min", Durations.human(3900))
    }
}
