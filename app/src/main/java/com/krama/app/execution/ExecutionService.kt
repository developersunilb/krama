package com.krama.app.execution

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.krama.app.KramaApplication
import com.krama.app.MainActivity
import com.krama.app.R
import com.krama.core.Durations
import com.krama.core.ExecStatus
import com.krama.core.PlayerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val TAG = "KramaService"

/**
 * Keeps an execution alive while KRAMA is in the background or the screen is off.
 *
 * It owns no execution logic: it observes [ExecutionCoordinator.view], shows the ongoing
 * notification (with Pause/Resume and Stop), holds a partial wake lock only while the
 * sequence is RUNNING so boundaries fire on time with the screen off, and stops itself as
 * soon as nothing is active.
 */
class ExecutionService : Service() {

    companion object {
        const val CHANNEL_ID = "execution"
        const val NOTIFICATION_ID = 1001
        const val ACTION_TOGGLE = "com.krama.app.action.TOGGLE"
        const val ACTION_STOP = "com.krama.app.action.STOP"
        const val ACTION_OPEN_PLAYER = "com.krama.app.action.OPEN_PLAYER"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java)
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(CHANNEL_ID, "Running sequence", NotificationManager.IMPORTANCE_LOW).apply {
                            description = "Shows the sequence that is currently running, with pause and stop controls."
                            setShowBadge(false)
                        }
                    )
                }
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null
    private var observing = false
    private var inForeground = false

    private val coordinator: ExecutionCoordinator
        get() = (application as KramaApplication).container.coordinator

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel(this)
        // Always enter the foreground promptly, as Android requires after startForegroundService().
        goForeground(coordinator.view.value)

        when (intent?.action) {
            ACTION_TOGGLE -> coordinator.togglePause()
            ACTION_STOP -> {
                Log.i(TAG, "Stop pressed in notification")
                coordinator.stop()
            }
        }

        if (!observing) {
            observing = true
            scope.launch {
                // After a sticky restart the coordinator may still be restoring from the database.
                coordinator.awaitRestored()
                coordinator.view
                    .map { v -> v?.let { NotificationKey(it.executionId, it.itemNumber, it.status, it.title, if (it.status == ExecStatus.PAUSED) it.remainingSec else null, it.notice) } to v }
                    .distinctUntilChanged { a, b -> a.first == b.first }
                    .collect { (_, v) -> onView(v) }
            }
        }
        return START_STICKY
    }

    private data class NotificationKey(
        val executionId: String, val item: Int, val status: ExecStatus, val title: String,
        val pausedRemaining: Long?, val notice: String?,
    )

    private fun onView(v: PlayerView?) {
        if (v == null) {
            Log.i(TAG, "No active execution; stopping service")
            releaseWakeLock()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            inForeground = false
            stopSelf()
            return
        }
        if (v.status == ExecStatus.RUNNING) acquireWakeLock() else releaseWakeLock()
        try {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildNotification(v))
        } catch (e: SecurityException) {
            // Notification permission denied: execution continues, just without updates.
            Log.i(TAG, "Notification update not permitted")
        }
    }

    private fun goForeground(v: PlayerView?) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(v), type)
            inForeground = true
            coordinator.onServiceForeground()
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed", e)
        }
    }

    private fun buildNotification(v: PlayerView?): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).setAction(ACTION_OPEN_PLAYER)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (v == null) {
            return b.setContentTitle("KRAMA").setContentText("Preparing sequence…").build()
        }
        val paused = v.status == ExecStatus.PAUSED
        val remainingMs = v.remainingSec?.let { it * 1000 }
        b.setContentTitle(v.sequenceName)
        val detail = buildString {
            append(v.title)
            if (v.rounds.isNotEmpty()) append(" · round ${v.rounds.last().round}/${v.rounds.last().of}")
            if (paused) append(" · Paused")
            if (paused && v.remainingSec != null) append(" · ${Durations.clock(v.remainingSec!!)} left")
        }
        b.setContentText(detail)
        if (!paused && remainingMs != null) {
            // The system renders the countdown itself; no per-second notification updates needed.
            b.setUsesChronometer(true)
            b.setChronometerCountDown(true)
            b.setWhen(System.currentTimeMillis() + remainingMs)
            b.setShowWhen(true)
        } else {
            b.setShowWhen(false)
        }
        b.addAction(
            0, if (paused) "Resume" else "Pause",
            PendingIntent.getService(this, 1, Intent(this, ExecutionService::class.java).setAction(ACTION_TOGGLE), PendingIntent.FLAG_IMMUTABLE),
        )
        b.addAction(
            0, "Stop",
            PendingIntent.getService(this, 2, Intent(this, ExecutionService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE),
        )
        return b.build()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "krama:execution").apply {
            setReferenceCounted(false)
            // Safety net: re-acquired on every notification-relevant change while running.
            acquire(4 * 60 * 60 * 1000L)
        }
        Log.i(TAG, "Wake lock acquired")
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        observing = false
        super.onDestroy()
    }
}
