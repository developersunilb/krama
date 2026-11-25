package com.krama.core

enum class StepType { START, COUNTDOWN, BELL, PLAY_AUDIO, WAIT, REPEAT, COUNT_UP, VIBRATION, STOP_AUDIO, STOP }

data class CountdownConfig(val hours: Int = 0, val minutes: Int = 1, val seconds: Int = 0) {
    val totalSeconds: Int get() = hours * 3600 + minutes * 60 + seconds
}

data class BellConfig(val sound: String = "default", val repetitions: Int = 1, val intervalSeconds: Int = 2, val volume: Float = 1f)

data class AudioConfig(val uri: String = "", val volume: Float = 1f, val repeatCount: Int = 1, val maxDurationSeconds: Int? = null)

data class WaitConfig(val hours: Int = 0, val minutes: Int = 0, val seconds: Int = 5) {
    val totalSeconds: Int get() = hours * 3600 + minutes * 60 + seconds
}

data class RepeatConfig(val count: Int = 3, val infinite: Boolean = false)

data class VibrationConfig(val enabled: Boolean = true, val durationMs: Long = 200)

data class StepConfig(
    val countdown: CountdownConfig? = null,
    val bell: BellConfig? = null,
    val audio: AudioConfig? = null,
    val wait: WaitConfig? = null,
    val repeat: RepeatConfig? = null,
    val vibration: VibrationConfig? = null
)

data class SequenceStep(
    val id: String,
    val type: StepType,
    val config: StepConfig = StepConfig(),
    val children: List<SequenceStep> = emptyList()
)

data class Sequence(
    val id: String,
    val name: String,
    val icon: String = "🧘",
    val description: String = "",
    val steps: List<SequenceStep> = emptyList()
) {
    fun estimatedDurationSeconds(): Int = steps.sumOf { estimate(it) }
    private fun estimate(s: SequenceStep): Int = when (s.type) {
        StepType.COUNTDOWN -> s.config.countdown?.totalSeconds ?: 0
        StepType.WAIT -> s.config.wait?.totalSeconds ?: 0
        StepType.REPEAT -> {
            val c = s.config.repeat?.count ?: 1
            s.children.sumOf { estimate(it) } * c
        }
        else -> 0
    }
}
""" filePath="E:\Krama\app\src\main\java\com\krama\app\data\model\Models.kt"
