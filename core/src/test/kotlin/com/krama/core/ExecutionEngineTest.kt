package com.krama.core

import com.krama.core.Sequence
import com.krama.core.SequenceStep
import com.krama.core.StepType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ExecutionEngineTest {
    @Test
    fun emptySequenceCompletes() {
        val engine = ExecutionEngine()
        engine.start(Sequence(id = "s1", name = "Empty", steps = emptyList()))
        assertEquals(true, engine.state.value.completed)
        assertFalse(engine.state.value.running)
    }

    @Test
    fun duplicateStartIgnored() {
        val engine = ExecutionEngine()
        val seq = Sequence(id = "s2", name = "One", steps = listOf(SequenceStep(id = "a", type = StepType.START)))
        engine.start(seq)
        engine.start(seq)
        assertEquals(true, engine.state.value.completed)
    }

    @Test
    fun stopResetsState() {
        val engine = ExecutionEngine()
        engine.start(Sequence(id = "s3", name = "X", steps = emptyList()))
        engine.stop()
        assertFalse(engine.state.value.running)
        assertFalse(engine.state.value.completed)
    }
}
""" filePath="E:\Krama\app\src\test\java\com\krama\app\engine\ExecutionEngineTest.kt"
