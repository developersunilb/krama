package com.krama.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.krama.core.BellSound
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val defaultBell: BellSound = BellSound.SINGING_BOWL,
    val defaultVolume: Float = 0.8f,
    val haptics: Boolean = true,
    val keepScreenOn: Boolean = false,
    val confirmStop: Boolean = true,
    val notificationAsked: Boolean = false,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "krama_settings")

class SettingsRepository(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val bell = stringPreferencesKey("default_bell")
        val volume = floatPreferencesKey("default_volume")
        val haptics = booleanPreferencesKey("haptics")
        val keepScreenOn = booleanPreferencesKey("keep_screen_on")
        val confirmStop = booleanPreferencesKey("confirm_stop")
        val notificationAsked = booleanPreferencesKey("notification_asked")
        val seeded = booleanPreferencesKey("seeded")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            theme = ThemeMode.entries.firstOrNull { it.name == p[K.theme] } ?: ThemeMode.SYSTEM,
            defaultBell = BellSound.fromName(p[K.bell]),
            defaultVolume = p[K.volume] ?: 0.8f,
            haptics = p[K.haptics] ?: true,
            keepScreenOn = p[K.keepScreenOn] ?: false,
            confirmStop = p[K.confirmStop] ?: true,
            notificationAsked = p[K.notificationAsked] ?: false,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setTheme(v: ThemeMode) = context.dataStore.edit { it[K.theme] = v.name }
    suspend fun setDefaultBell(v: BellSound) = context.dataStore.edit { it[K.bell] = v.name }
    suspend fun setDefaultVolume(v: Float) = context.dataStore.edit { it[K.volume] = v.coerceIn(0f, 1f) }
    suspend fun setHaptics(v: Boolean) = context.dataStore.edit { it[K.haptics] = v }
    suspend fun setKeepScreenOn(v: Boolean) = context.dataStore.edit { it[K.keepScreenOn] = v }
    suspend fun setConfirmStop(v: Boolean) = context.dataStore.edit { it[K.confirmStop] = v }
    suspend fun setNotificationAsked() = context.dataStore.edit { it[K.notificationAsked] = true }

    /** Returns true exactly once, the first time it is called on this install. */
    suspend fun claimFirstRun(): Boolean {
        var first = false
        context.dataStore.edit {
            if (it[K.seeded] != true) {
                first = true
                it[K.seeded] = true
            }
        }
        return first
    }
}
