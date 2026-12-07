package com.krama.app.execution

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import android.media.SoundPool
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.krama.app.R
import com.krama.core.BellSound
import com.krama.core.Effect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "KramaEffects"

fun BellSound.rawRes(): Int = when (this) {
    BellSound.SINGING_BOWL -> R.raw.bell_singing_bowl
    BellSound.TEMPLE_BELL -> R.raw.bell_temple
    BellSound.TINGSHA -> R.raw.bell_tingsha
    BellSound.SOFT_CHIME -> R.raw.bell_soft_chime
    BellSound.GONG -> R.raw.bell_gong
}

/**
 * Performs the platform side effects requested by the execution engine: bells (SoundPool),
 * user audio (Media3 ExoPlayer) and vibration. Must be used from the main thread.
 */
class EffectPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    /** Called when blocking or non-blocking audio ends; [error] is non-null if it could not play. */
    var onAudioFinished: ((token: String, error: String?) -> Unit)? = null

    /**
     * Called when ExoPlayer pauses or resumes itself because of audio focus (e.g. a phone call)
     * or because headphones were unplugged. [canAutoResume] is false for unplugging.
     */
    var onAudioInterrupted: ((interrupted: Boolean, canAutoResume: Boolean) -> Unit)? = null

    // ---- Bells ---------------------------------------------------------------------------

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val soundIds = HashMap<BellSound, Int>()
    private val loaded = HashSet<Int>()
    private val pendingBells = ArrayList<Pair<Int, Float>>()

    init {
        soundPool.setOnLoadCompleteListener { pool, sampleId, status ->
            if (status == 0) {
                loaded += sampleId
                val ready = pendingBells.filter { it.first == sampleId }
                pendingBells.removeAll(ready.toSet())
                ready.forEach { (id, vol) -> pool.play(id, vol, vol, 1, 0, 1f) }
            } else {
                Log.w(TAG, "Bell sample $sampleId failed to load: $status")
            }
        }
        BellSound.entries.forEach { soundIds[it] = soundPool.load(context, it.rawRes(), 1) }
    }

    fun ringBell(sound: BellSound, volume: Float) {
        val id = soundIds[sound] ?: return
        val v = volume.coerceIn(0f, 1f)
        if (id in loaded) soundPool.play(id, v, v, 1, 0, 1f) else pendingBells += id to v
    }

    /** Short preview used by the builder and settings. */
    fun previewBell(sound: BellSound, volume: Float) = ringBell(sound, volume)

    fun stopBells() {
        soundPool.autoPause()
        pendingBells.clear()
    }

    // ---- Vibration -----------------------------------------------------------------------

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun vibrate(ms: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createOneShot(ms.toLong().coerceIn(20L, 5000L), VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun stopVibration() {
        vibrator?.cancel()
    }

    // ---- User audio ----------------------------------------------------------------------

    private var player: ExoPlayer? = null
    private var audioToken: String? = null
    private var limitJob: Job? = null

    private fun ensurePlayer(): ExoPlayer = player ?: ExoPlayer.Builder(context)
        .setAudioAttributes(
            androidx.media3.common.AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            /* handleAudioFocus = */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
        .also { p ->
            p.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) finishAudio(null)
                }

                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (audioToken == null) return
                    Log.i(TAG, "playWhenReady=$playWhenReady reason=$reason")
                    when (reason) {
                        // Permanent focus loss (another media app took over): pause, no auto-resume.
                        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ->
                            if (!playWhenReady) scope.launch { onAudioInterrupted?.invoke(true, false) }
                        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY ->
                            if (!playWhenReady) scope.launch { onAudioInterrupted?.invoke(true, false) }
                    }
                }

                // Transient focus loss (e.g. a phone call) suppresses playback, then lifts it.
                override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                    if (audioToken == null) return
                    when (playbackSuppressionReason) {
                        // Media3 holds playback itself and resumes it when focus returns, so the
                        // sequence is NOT paused for a short interruption such as a notification
                        // sound. (Pausing here used to leave wake-up audio stuck on "Paused".)
                        Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS ->
                            Log.i(TAG, "Transient audio focus loss: playback held by Media3, sequence keeps running")
                        Player.PLAYBACK_SUPPRESSION_REASON_NONE ->
                            Log.i(TAG, "Audio focus back: playback resumes by itself")
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    Log.w(TAG, "Audio playback failed", error)
                    finishAudio("Audio file unavailable — skipped")
                }
            })
            player = p
        }

    fun startAudio(effect: Effect.StartAudio, token: String) {
        stopAudio()
        if (effect.uri.isBlank()) {
            reportLater(token, "No audio file selected — skipped")
            return
        }
        val uri = Uri.parse(effect.uri)
        val readable = try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (e: Exception) {
            Log.w(TAG, "Audio not readable: $uri", e)
            false
        }
        if (!readable) {
            reportLater(token, "“${effect.name.ifBlank { "Audio file" }}” is no longer available — skipped")
            return
        }
        val p = ensurePlayer()
        audioToken = token
        p.setMediaItems(List(effect.repeat.coerceAtLeast(1)) { MediaItem.fromUri(uri) })
        p.volume = effect.volume.coerceIn(0f, 1f)
        p.prepare()
        p.play()
        Log.i(TAG, "Audio started token=$token repeat=${effect.repeat} max=${effect.maxDurationMs}")
        val max = effect.maxDurationMs
        if (max != null) {
            // Count only time actually spent playing so pausing the sequence pauses the limit too.
            limitJob = scope.launch {
                var played = 0L
                while (isActive && played < max) {
                    delay(200)
                    if (player?.isPlaying == true) played += 200
                }
                if (isActive && audioToken == token) finishAudio(null)
            }
        }
    }

    private fun reportLater(token: String, error: String) {
        // Deliver asynchronously so the engine is never re-entered while applying effects.
        scope.launch { onAudioFinished?.invoke(token, error) }
    }

    private fun finishAudio(error: String?) {
        val token = audioToken ?: return
        audioToken = null
        limitJob?.cancel()
        player?.stop()
        player?.clearMediaItems()
        Log.i(TAG, "Audio finished token=$token error=$error")
        scope.launch { onAudioFinished?.invoke(token, error) }
    }

    fun pauseAudio() {
        player?.pause()
        // Text-to-speech has no pause: stop it and say the whole text again on resume.
        if (speakToken != null) { tts?.stop(); abandonSpeechFocus() }
    }

    fun resumeAudio() {
        if (audioToken != null) player?.play()
        val s = pendingSpeech
        val t = speakToken
        if (s != null && t != null) speak(s, t)
    }

    // ---- Text to speech ------------------------------------------------------------------

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsFailed = false
    private val ttsWaiting = ArrayList<Runnable>()
    private var speakToken: String? = null          // execution waiting on speech (blocking only)
    private var pendingSpeech: Effect.Speak? = null // text to repeat after a pause
    private var utteranceCounter = 0
    private var speechFocus: AudioFocusRequest? = null

    private fun ensureTts() {
        if (tts != null) return
        ttsFailed = false
        tts = TextToSpeech(context) { status ->
            scope.launch {
                val engine = tts
                if (status != TextToSpeech.SUCCESS || engine == null) {
                    ttsFailed = true
                } else {
                    var r = engine.setLanguage(Locale.getDefault())
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) r = engine.setLanguage(Locale.ENGLISH)
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) ttsFailed = true
                    engine.setAudioAttributes(
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                    )
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) { scope.launch { speechEnded(utteranceId, null) } }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) { scope.launch { speechEnded(utteranceId, "Text to speech failed — skipped") } }
                        override fun onError(utteranceId: String?, errorCode: Int) { scope.launch { speechEnded(utteranceId, "Text to speech failed — skipped") } }
                    })
                    ttsReady = !ttsFailed
                }
                val waiting = ttsWaiting.toList(); ttsWaiting.clear()
                waiting.forEach { it.run() }
            }
        }
    }

    private fun speechEnded(utteranceId: String?, error: String?) {
        val token = speakToken ?: return
        if (utteranceId == null || !utteranceId.startsWith("$token#")) return   // stale / preview
        speakToken = null
        pendingSpeech = null
        abandonSpeechFocus()
        Log.i(TAG, "Speech finished token=$token error=$error")
        scope.launch { onAudioFinished?.invoke(token, error) }
    }

    /** Reads text aloud. Blocking speech reports back through [onAudioFinished]. */
    fun speak(effect: Effect.Speak, token: String) {
        tts?.stop()
        if (effect.text.isBlank()) {
            if (effect.blocking) reportLater(token, "No text to read — skipped")
            return
        }
        speakToken = if (effect.blocking) token else null
        pendingSpeech = if (effect.blocking) effect else null
        ensureTts()
        val run = Runnable {
            val engine = tts
            if (engine == null || !ttsReady) {
                speakToken = null; pendingSpeech = null
                if (effect.blocking) reportLater(token, "Text to speech is not available on this phone — skipped")
            } else if (effect.blocking && speakToken != token) {
                // cancelled while the engine was starting
            } else {
                engine.setSpeechRate(effect.rate.coerceIn(0.5f, 1.8f))
                requestSpeechFocus()
                val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, effect.volume.coerceIn(0f, 1f)) }
                val id = "$token#${++utteranceCounter}"
                if (engine.speak(effect.text, TextToSpeech.QUEUE_FLUSH, params, id) != TextToSpeech.SUCCESS) {
                    speakToken = null; pendingSpeech = null; abandonSpeechFocus()
                    if (effect.blocking) reportLater(token, "Text to speech failed — skipped")
                }
            }
        }
        if (ttsReady || ttsFailed) run.run() else ttsWaiting += run
    }

    /** Builder preview ("Hear it"). Does not touch the running sequence. */
    fun previewSpeech(text: String, rate: Float, volume: Float) {
        speakToken = null
        speak(Effect.Speak(text.ifBlank { "Hello from KRAMA" }, volume, rate, false), "preview")
    }

    private fun requestSpeechFocus() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || speechFocus != null) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener { }
            .build()
        speechFocus = req
        am.requestAudioFocus(req)
    }

    private fun abandonSpeechFocus() {
        val req = speechFocus ?: return
        speechFocus = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) (context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.abandonAudioFocusRequest(req)
    }

    private fun stopSpeech() {
        speakToken = null
        pendingSpeech = null
        tts?.stop()
        abandonSpeechFocus()
    }

    /** Releases the engine when no sequence is running. */
    fun shutdownSpeech() {
        stopSpeech()
        tts?.shutdown()
        tts = null
        ttsReady = false
        ttsWaiting.clear()
    }

    fun stopAudio() {
        stopSpeech()
        limitJob?.cancel()
        limitJob = null
        audioToken = null
        player?.let {
            it.stop()
            it.clearMediaItems()
        }
    }

    /** Stops everything audible or tactile. Used on Stop and on completion. */
    fun stopAll() {
        stopAudio()
        stopBells()
        stopVibration()
        shutdownSpeech()
        player?.release()
        player = null
    }
}
