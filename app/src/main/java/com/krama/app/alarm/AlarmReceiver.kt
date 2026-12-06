package com.krama.app.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.krama.app.MainActivity
import com.krama.app.R
import com.krama.app.container
import com.krama.app.execution.ExecutionService
import com.krama.app.execution.LaunchResult
import kotlinx.coroutines.launch

private const val TAG = "KramaAlarm"

/** Fires when a wake-up alarm is due and starts its sequence through the one coordinator. */
class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_FIRE = "com.krama.app.action.ALARM_FIRE"
        const val EXTRA_SEQUENCE_ID = "sequenceId"
        const val CHANNEL_ID = "alarms"
        private const val NOTIFICATION_ID = 2001

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java)
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(CHANNEL_ID, "Wake-up alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                            description = "Announces when a scheduled sequence starts or is skipped."
                        }
                    )
                }
            }
        }

        fun notify(context: Context, title: String, text: String) {
            ensureChannel(context)
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).setAction(ExecutionService.ACTION_OPEN_PLAYER).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title).setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_ALARM)
                .setContentIntent(open).setAutoCancel(true).setTimeoutAfter(60_000)
                .build()
            try { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n) } catch (e: SecurityException) { Log.i(TAG, "notification not permitted") }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val id = intent.getStringExtra(EXTRA_SEQUENCE_ID) ?: return
        val pending = goAsync()
        val c = context.applicationContext.container
        c.appScope.launch {
            try {
                val seq = c.repository.get(id)
                if (seq == null || !seq.schedule.enabled) {
                    Log.i(TAG, "alarm for $id ignored: sequence missing or alarm switched off")
                } else {
                    // One-off alarms switch themselves off; repeating ones are rescheduled below.
                    if (seq.schedule.daysMask == 0) c.repository.save(seq.copy(schedule = seq.schedule.copy(enabled = false)))
                    else c.alarms.rescheduleAll()
                    when (val r = c.coordinator.launch(id)) {
                        is LaunchResult.Started -> notify(context, seq.name, "Wake-up sequence started")
                        is LaunchResult.Busy -> {
                            Log.i(TAG, "alarm skipped: ${r.runningName} is already running")
                            notify(context, "Alarm skipped", "“${seq.name}” did not start because “${r.runningName}” is already running.")
                        }
                        is LaunchResult.Invalid -> notify(context, "Alarm could not start", r.reason)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "alarm handling failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}
