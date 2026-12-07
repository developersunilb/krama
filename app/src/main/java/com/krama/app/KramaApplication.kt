package com.krama.app

import android.app.Application
import android.content.Context
import com.krama.app.alarm.AlarmScheduler
import com.krama.app.data.KramaDatabase
import com.krama.app.data.SequenceRepository
import com.krama.app.data.SettingsRepository
import com.krama.app.execution.EffectPlayer
import com.krama.app.execution.ExecutionCoordinator
import com.krama.app.execution.ExecutionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Simple manual dependency injection: one instance of each long-lived object per process. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val database = KramaDatabase.create(context)
    val repository = SequenceRepository(database.sequences(), context.contentResolver)
    val settings = SettingsRepository(context)
    val effects = EffectPlayer(context, appScope)
    val alarms = AlarmScheduler(context, repository, appScope).also { repository.onSchedulesChanged = it::rescheduleAll }
    val coordinator = ExecutionCoordinator(context, database.executions(), repository, effects, appScope)
}

class KramaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ExecutionService.ensureChannel(this)
        container.coordinator.restore()
        container.appScope.launch {
            if (container.settings.claimFirstRun()) container.repository.seedIfEmpty()
            container.alarms.rescheduleAll()
            container.repository.backfillAudioLengths(this@KramaApplication)
        }
    }
}

val Context.container: AppContainer get() = (applicationContext as KramaApplication).container
