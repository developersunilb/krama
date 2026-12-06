package com.krama.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.krama.app.container

/** Re-creates wake-up alarms after a reboot, app update, or a clock / time-zone change. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED -> context.applicationContext.container.alarms.rescheduleAll()
        }
    }
}
