package com.krama.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.krama.app.MainActivity
import com.krama.app.data.SequenceRepository
import com.krama.core.Schedule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

private const val TAG = "KramaAlarm"

/**
 * Keeps one system alarm per enabled wake-up schedule.
 *
 * Uses [AlarmManager.setAlarmClock]: it fires exactly on time even in Doze, shows the alarm icon in
 * the status bar and, unlike other exact alarms, needs no special permission. Each alarm is a
 * single shot; [AlarmReceiver] reschedules the next occurrence after it fires.
 */
class AlarmScheduler(
    private val context: Context,
    private val repository: SequenceRepository,
    private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("krama_alarms", Context.MODE_PRIVATE)
    private val alarmManager get() = context.getSystemService(AlarmManager::class.java)

    /** Re-reads every sequence and makes the system alarms match. Idempotent. */
    fun rescheduleAll() {
        scope.launch(Dispatchers.Default) {
            try {
                val sequences = repository.getAll()
                // Cancel everything we set before, including alarms of sequences that were deleted.
                for (id in prefs.getStringSet(KEY_IDS, emptySet()).orEmpty()) cancel(id)
                val scheduled = HashSet<String>()
                val now = ZonedDateTime.now()
                for (q in sequences) {
                    val s = q.schedule
                    if (!s.enabled) continue
                    val at = nextTrigger(s, now)
                    set(q.id, q.name, at.toInstant().toEpochMilli())
                    scheduled += q.id
                    Log.i(TAG, "scheduled '${q.name}' for $at")
                }
                prefs.edit().putStringSet(KEY_IDS, scheduled).apply()
            } catch (e: Exception) {
                Log.e(TAG, "rescheduleAll failed", e)
            }
        }
    }

    private fun set(sequenceId: String, name: String, triggerAtMs: Long) {
        val show = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMs, show), operation(sequenceId))
        } catch (e: SecurityException) {
            Log.w(TAG, "Alarm for '$name' could not be set", e)
        }
    }

    private fun cancel(sequenceId: String) {
        alarmManager.cancel(operation(sequenceId))
    }

    private fun operation(sequenceId: String): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_FIRE)
            .setData(Uri.parse("krama://alarm/$sequenceId"))
            .putExtra(AlarmReceiver.EXTRA_SEQUENCE_ID, sequenceId)
        return PendingIntent.getBroadcast(context, sequenceId.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    companion object {
        private const val KEY_IDS = "scheduled_ids"

        /** The next moment strictly after [now] at which [s] should ring. Callers pass an enabled schedule. */
        fun nextTrigger(s: Schedule, now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault())): ZonedDateTime {
            var day = now.withHour(s.hour).withMinute(s.minute).withSecond(0).withNano(0)
            repeat(8) {
                if (day.isAfter(now) && s.runsOn(day.dayOfWeek.dayIndexMon0())) return day
                day = day.plusDays(1).withHour(s.hour).withMinute(s.minute)
            }
            return day
        }

        private fun DayOfWeek.dayIndexMon0(): Int = value - 1
    }
}
