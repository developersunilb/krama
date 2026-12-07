package com.krama.app.data

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.krama.core.BellSound
import android.content.Context
import com.krama.core.Codec
import com.krama.core.Schedule
import com.krama.core.Sequence
import com.krama.core.Step
import com.krama.core.StepTree
import com.krama.core.StepType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

object Ids {
    fun new(): String = UUID.randomUUID().toString()
}

class SequenceRepository(
    private val dao: SequenceDao,
    private val contentResolver: ContentResolver,
) {
    /** Called after sequences are saved, deleted or imported so wake-up alarms can be rescheduled. */
    var onSchedulesChanged: (() -> Unit)? = null

    val sequences: Flow<List<Sequence>> = dao.observeAll().map { list -> list.mapNotNull { it.toModelOrNull() } }

    suspend fun get(id: String): Sequence? = dao.get(id)?.toModelOrNull()

    suspend fun getAll(): List<Sequence> = dao.getAll().mapNotNull { it.toModelOrNull() }

    suspend fun save(sequence: Sequence): Sequence {
        val now = System.currentTimeMillis()
        val existing = dao.get(sequence.id)
        val toSave = sequence.copy(
            name = sequence.name.trim().ifBlank { "Untitled sequence" },
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            lastUsedAt = existing?.lastUsedAt ?: sequence.lastUsedAt,
        )
        dao.upsert(toSave.toEntity())
        reconcileAudioPermissions()
        onSchedulesChanged?.invoke()
        return toSave
    }

    suspend fun delete(id: String) {
        dao.delete(id)
        reconcileAudioPermissions()
        onSchedulesChanged?.invoke()
    }

    suspend fun duplicate(id: String): Sequence? {
        val src = get(id) ?: return null
        val copy = src.copy(
            id = Ids.new(),
            name = "${src.name} (copy)".take(80),
            steps = src.steps.map { StepTree.cloneWithNewIds(it, Ids::new) },
            lastUsedAt = null,
            schedule = src.schedule.copy(enabled = false), // a copy never doubles up an alarm
        )
        return save(copy)
    }

    suspend fun markUsed(id: String) = dao.markUsed(id, System.currentTimeMillis())

    /**
     * Adds imported sequences without ever overwriting an existing one: clashing ids get
     * fresh ids, clashing names get an "(imported)" suffix. Returns how many were added.
     */
    suspend fun importAll(imported: List<Sequence>): Int {
        val existing = getAll()
        val ids = existing.map { it.id }.toMutableSet()
        val names = existing.map { it.name }.toMutableSet()
        for (q in imported) {
            var s = q.copy(lastUsedAt = null)
            if (s.id in ids) s = s.copy(id = Ids.new(), steps = s.steps.map { StepTree.cloneWithNewIds(it, Ids::new) })
            if (s.name in names) s = s.copy(name = "${s.name} (imported)".take(80))
            ids += s.id
            names += s.name
            dao.upsert(s.copy(createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()).toEntity())
        }
        onSchedulesChanged?.invoke()
        return imported.size
    }

    /** Creates a couple of example sequences on first run so the app is useful immediately. */
    suspend fun seedIfEmpty() {
        if (dao.count() > 0) return
        val quick = Sequence(
            id = Ids.new(), name = "Quick test", icon = "⏳",
            description = "A 10-second countdown between two bells.",
            steps = listOf(
                Step(Ids.new(), StepType.BELL, bellSound = BellSound.SOFT_CHIME),
                Step(Ids.new(), StepType.COUNTDOWN, durationSec = 10),
                Step(Ids.new(), StepType.BELL, bellSound = BellSound.SINGING_BOWL),
            ),
        )
        val sit = Sequence(
            id = Ids.new(), name = "Morning sit", icon = "🌅",
            description = "Three rounds of breathing, then quiet sitting.",
            steps = listOf(
                Step(Ids.new(), StepType.BELL, bellSound = BellSound.SINGING_BOWL, repetitions = 3, intervalSec = 6),
                Step(
                    Ids.new(), StepType.REPEAT, label = "Breathing rounds", repeatCount = 3,
                    children = listOf(
                        Step(Ids.new(), StepType.COUNTDOWN, label = "Breathe", durationSec = 60),
                        Step(Ids.new(), StepType.WAIT, label = "Rest", durationSec = 15),
                    ),
                ),
                Step(Ids.new(), StepType.COUNTDOWN, label = "Silent sitting", durationSec = 10 * 60, endBell = true, bellSound = BellSound.TEMPLE_BELL),
            ),
        )
        save(sit)
        save(quick)
    }

    /**
     * Fills in audio lengths for sequences saved before lengths were stored (or whose length
     * could not be read at the time). Safe to run on every launch; only touches rows that change.
     */
    suspend fun backfillAudioLengths(context: Context) {
        for (q in getAll()) {
            var changed = false
            suspend fun fix(steps: List<Step>): List<Step> = steps.map { s ->
                var n = s
                if (s.type == StepType.PLAY_AUDIO && s.audioUri.isNotBlank() && s.audioDurSec == 0) {
                    val d = AudioLength.seconds(context, s.audioUri)
                    if (d > 0) { n = n.copy(audioDurSec = d); changed = true }
                }
                if (s.type == StepType.PLAYLIST) {
                    n = n.copy(tracks = s.tracks.map { t ->
                        if (t.uri.isNotBlank() && t.durSec == 0) {
                            val d = AudioLength.seconds(context, t.uri)
                            if (d > 0) { changed = true; t.copy(durSec = d) } else t
                        } else t
                    })
                }
                if (s.type == StepType.REPEAT) n = n.copy(children = fix(s.children))
                n
            }
            val fixed = fix(q.steps)
            if (changed) dao.upsert(q.copy(steps = fixed).toEntity())
        }
    }

    /**
     * Releases persisted read access for audio files no longer referenced by any sequence,
     * so removing a step or deleting a sequence revokes KRAMA's access to that file.
     */
    private suspend fun reconcileAudioPermissions() {
        try {
            val referenced = getAll().flatMap { StepTree.all(it.steps) }
                .flatMap { s ->
                    when (s.type) {
                        StepType.PLAY_AUDIO -> listOf(s.audioUri)
                        StepType.PLAYLIST -> s.tracks.map { it.uri }
                        else -> emptyList()
                    }
                }.filter { it.isNotBlank() }.toSet()
            for (perm in contentResolver.persistedUriPermissions) {
                if (perm.uri.toString() !in referenced) {
                    contentResolver.releasePersistableUriPermission(perm.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    Log.i("KramaRepo", "Released audio permission for ${perm.uri}")
                }
            }
        } catch (e: Exception) {
            Log.w("KramaRepo", "Could not reconcile audio permissions", e)
        }
    }

    fun takeAudioPermission(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            Log.w("KramaRepo", "Persistable permission not offered for $uri", e)
        }
    }
}

private fun Sequence.toEntity() = SequenceEntity(
    id = id, name = name, icon = icon, description = description,
    stepsJson = Codec.stepsToJson(steps), createdAt = createdAt, updatedAt = updatedAt, lastUsedAt = lastUsedAt,
    scheduleEnabled = schedule.enabled, scheduleHour = schedule.hour, scheduleMinute = schedule.minute, scheduleDays = schedule.daysMask,
)

private fun SequenceEntity.toModelOrNull(): Sequence? = try {
    Sequence(
        id = id, name = name, icon = icon, description = description,
        steps = Codec.stepsFromJson(stepsJson), createdAt = createdAt, updatedAt = updatedAt, lastUsedAt = lastUsedAt,
        schedule = Schedule(scheduleEnabled, scheduleHour, scheduleMinute, scheduleDays).sanitized(),
    )
} catch (e: Exception) {
    Log.e("KramaRepo", "Sequence $id could not be read", e)
    null
}
