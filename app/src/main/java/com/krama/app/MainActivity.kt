package com.krama.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krama.app.data.AppSettings
import com.krama.app.data.ThemeMode
import com.krama.app.execution.ExecutionService
import com.krama.app.ui.MainScreen
import com.krama.app.ui.theme.KramaTheme
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Single activity. Navigation between Sequences, Builder, Player and Settings is handled
 * inside Compose (see MainScreen); nothing in normal navigation ever calls finish().
 */
class MainActivity : ComponentActivity() {

    /** Set when opened from the running-sequence notification. */
    private val openPlayerRequest = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        val container = container
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            KramaTheme(darkTheme = dark) {
                MainScreen(container = container, settings = settings, openPlayerRequest = openPlayerRequest)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == ExecutionService.ACTION_OPEN_PLAYER) openPlayerRequest.value += 1
    }
}
