package com.krama.app.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads how long an audio file plays, off the main thread. Returns 0 when it cannot be determined. */
object AudioLength {
    suspend fun seconds(context: Context, uri: String): Int = withContext(Dispatchers.IO) {
        if (uri.isBlank()) return@withContext 0
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, Uri.parse(uri))
            val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            ((ms + 999) / 1000).coerceIn(0, 86_399).toInt()
        } catch (e: Exception) {
            Log.w("KramaAudioLen", "Could not read length of $uri", e)
            0
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }
}
