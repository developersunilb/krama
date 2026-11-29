package com.krama.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krama.app.AppContainer
import com.krama.app.data.AppSettings
import com.krama.app.execution.LaunchResult
import com.krama.app.ui.builder.BuilderScreen
import com.krama.app.ui.home.SequencesScreen
import com.krama.app.ui.player.PlayerScreen
import com.krama.app.ui.settings.PrivacyScreen
import com.krama.app.ui.settings.SettingsScreen
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "KramaNav"

/** App destinations. Simple state-based navigation; no navigation library needed. */
sealed class Screen {
    data object Sequences : Screen()
    data class Builder(val sequenceId: String?, val token: String = UUID.randomUUID().toString()) : Screen()
    data object Player : Screen()
    data object Settings : Screen()
    data object Privacy : Screen()
}

private val ScreenSaver = Saver<Screen, String>(
    save = {
        when (it) {
            Screen.Sequences -> "sequences"
            is Screen.Builder -> "builder|${it.sequenceId ?: ""}|${it.token}"
            Screen.Player -> "player"
            Screen.Settings -> "settings"
            Screen.Privacy -> "privacy"
        }
    },
    restore = { s ->
        when {
            s.startsWith("builder|") -> s.split("|").let { Screen.Builder(it.getOrNull(1)?.ifBlank { null }, it.getOrNull(2) ?: UUID.randomUUID().toString()) }
            s == "player" -> Screen.Player
            s == "settings" -> Screen.Settings
            s == "privacy" -> Screen.Privacy
            else -> Screen.Sequences
        }
    },
)

private data class BusyPrompt(val requestedId: String, val runningName: String)

@Composable
fun MainScreen(container: AppContainer, settings: AppSettings, openPlayerRequest: StateFlow<Int>) {
    val coordinator = container.coordinator
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var screen by rememberSaveable(stateSaver = ScreenSaver) { mutableStateOf<Screen>(Screen.Sequences) }
    var busy by remember { mutableStateOf<BusyPrompt?>(null) }

    val view by coordinator.view.collectAsStateWithLifecycle()
    val completed by coordinator.completed.collectAsStateWithLifecycle()
    val openRequest by openPlayerRequest.collectAsStateWithLifecycle()

    fun go(to: Screen) {
        Log.i(TAG, "navigate ${screen::class.simpleName} -> ${to::class.simpleName}")
        screen = to
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Log.i(TAG, "notification permission granted=$granted")
    }

    fun maybeAskNotifications() {
        if (Build.VERSION.SDK_INT < 33 || settings.notificationAsked) return
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        scope.launch { container.settings.setNotificationAsked() }
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    fun launch(sequenceId: String) {
        if (coordinator.view.value?.sequenceId == sequenceId) {
            go(Screen.Player) // already running: just show it
            return
        }
        scope.launch {
            when (val r = coordinator.launch(sequenceId)) {
                LaunchResult.Started -> {
                    maybeAskNotifications()
                    go(Screen.Player)
                }
                is LaunchResult.Busy -> busy = BusyPrompt(sequenceId, r.runningName)
                is LaunchResult.Invalid -> snackbar.showSnackbar(r.reason)
            }
        }
    }

    // Opened from the notification: show the player if something is active.
    LaunchedEffect(openRequest) {
        if (openRequest > 0 && coordinator.view.value != null) go(Screen.Player)
    }

    // The player follows the authoritative execution: once it is stopped (no view and no
    // completion summary) return to Sequences inside the app. Never finish() the activity.
    LaunchedEffect(screen, view, completed) {
        if (screen == Screen.Player && view == null && completed == null) go(Screen.Sequences)
    }

    BackHandler(enabled = screen != Screen.Sequences && screen !is Screen.Builder) {
        when (screen) {
            Screen.Privacy -> go(Screen.Settings)
            Screen.Player -> {
                // Leave the player; a running sequence keeps going and stays visible as a banner.
                if (view == null) coordinator.dismissCompleted()
                go(Screen.Sequences)
            }
            else -> go(Screen.Sequences)
        }
    }

    AnimatedContent(
        targetState = screen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        contentKey = { s -> if (s is Screen.Builder) "builder-${s.token}" else s::class.simpleName },
        label = "screen",
    ) { s ->
        when (s) {
            Screen.Sequences -> SequencesScreen(
                container = container,
                snackbar = snackbar,
                running = view,
                confirmStopEnabled = settings.confirmStop,
                onLaunch = ::launch,
                onEdit = { id -> go(Screen.Builder(id)) },
                onCreate = { go(Screen.Builder(null)) },
                onOpenPlayer = { go(Screen.Player) },
                onStopRunning = { coordinator.stop() },
                onSettings = { go(Screen.Settings) },
            )
            is Screen.Builder -> BuilderScreen(
                container = container,
                sequenceId = s.sequenceId,
                token = s.token,
                settings = settings,
                onClose = { go(Screen.Sequences) },
                onPreview = { id -> launch(id) },
            )
            Screen.Player -> PlayerScreen(
                view = view,
                completed = completed,
                settings = settings,
                onTogglePause = { coordinator.togglePause() },
                onSkip = { coordinator.skip() },
                onStop = { coordinator.stop() },
                onDone = {
                    coordinator.dismissCompleted()
                    go(Screen.Sequences)
                },
                onMinimise = { go(Screen.Sequences) },
            )
            Screen.Settings -> SettingsScreen(
                container = container,
                settings = settings,
                onBack = { go(Screen.Sequences) },
                onPrivacy = { go(Screen.Privacy) },
            )
            Screen.Privacy -> PrivacyScreen(onBack = { go(Screen.Settings) })
        }
    }

    busy?.let { prompt ->
        AlertDialog(
            onDismissRequest = { busy = null },
            title = { Text("A sequence is already running") },
            text = { Text("“${prompt.runningName}” is running. Only one sequence can run at a time.") },
            confirmButton = {
                TextButton(onClick = {
                    busy = null
                    scope.launch {
                        coordinator.stop().join()
                        launch(prompt.requestedId)
                    }
                }) { Text("Stop it and start this") }
            },
            dismissButton = {
                TextButton(onClick = {
                    busy = null
                    go(Screen.Player)
                }) { Text("Open player") }
            },
        )
    }
}
