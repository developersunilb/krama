package com.krama.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krama.app.AppContainer
import com.krama.app.BuildConfig
import com.krama.app.data.AppSettings
import com.krama.app.data.ThemeMode
import com.krama.app.ui.builder.BellPicker
import com.krama.app.ui.theme.Krama
import com.krama.core.Codec
import com.krama.core.ImportException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    settings: AppSettings,
    onBack: () -> Unit,
    onPrivacy: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val repo = container.settings
    var volume by remember(settings.defaultVolume) { mutableFloatStateOf(settings.defaultVolume) }

    BackHandler(onBack = onBack)

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val msg = try {
                val all = container.repository.getAll()
                val json = Codec.exportJson(all, System.currentTimeMillis())
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: error("Could not open the file")
                }
                "Exported ${all.size} sequence${if (all.size == 1) "" else "s"}"
            } catch (e: Exception) {
                "Export failed: ${e.message}"
            }
            snackbar.showSnackbar(msg)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val msg = try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readBytes()
                        if (bytes.size > 5_000_000) throw ImportException("File is too large")
                        String(bytes, Charsets.UTF_8)
                    } ?: throw ImportException("Could not open the file")
                }
                val sequences = Codec.importJson(text)
                val n = container.repository.importAll(sequences)
                "Imported $n sequence${if (n == 1) "" else "s"}. Existing sequences were not changed."
            } catch (e: ImportException) {
                "Import failed: ${e.message}"
            } catch (e: Exception) {
                "Import failed: ${e.message ?: "unreadable file"}"
            }
            snackbar.showSnackbar(msg)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text("Settings") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Group("Appearance") {
                Text("Theme", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { i, mode ->
                        SegmentedButton(
                            selected = settings.theme == mode,
                            onClick = { scope.launch { repo.setTheme(mode) } },
                            shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                        ) { Text(mode.label) }
                    }
                }
            }

            Group("Sound") {
                Text("Default bell for new controls", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                BellPicker(settings.defaultBell, volume, { b, v -> container.effects.previewBell(b, v) }) { b ->
                    scope.launch { repo.setDefaultBell(b) }
                }
                Spacer(Modifier.height(12.dp))
                Text("Default volume", style = MaterialTheme.typography.bodyLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Slider(
                        value = volume,
                        onValueChange = { volume = it },
                        onValueChangeFinished = { scope.launch { repo.setDefaultVolume(volume) } },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                }
                Text(
                    "Bells and audio follow your phone’s media volume.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Group("Behaviour") {
                SwitchRow("Haptic feedback in the builder", settings.haptics) { scope.launch { repo.setHaptics(it) } }
                SwitchRow("Keep screen on while a sequence plays", settings.keepScreenOn) { scope.launch { repo.setKeepScreenOn(it) } }
                SwitchRow("Ask before stopping a sequence", settings.confirmStop) { scope.launch { repo.setConfirmStop(it) } }
            }

            Group("Your data") {
                LinkRow("Export sequences", "Save all sequences to a JSON file") {
                    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    exportLauncher.launch("krama-sequences-$stamp.json")
                }
                LinkRow("Import sequences", "Add sequences from a KRAMA JSON file") {
                    importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                }
                Text(
                    "Exports contain your sequences only. Audio files are referenced, not copied.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            Group("About") {
                Text("KRAMA · क्रम", style = MaterialTheme.typography.titleLarge)
                Text("Order, sequence, progression.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Create your rhythm. Organise your moments.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                LinkRow("Privacy", "Everything stays on this phone", onPrivacy)
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Text(
        title.uppercase(), style = MaterialTheme.typography.labelMedium, letterSpacing = 1.2.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp),
    )
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Krama.colors.card),
        border = BorderStroke(1.dp, Krama.colors.line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                title = { Text("Privacy") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            Text("Your sequences never leave this phone.", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            listOf(
                "No account, no login, no registration." ,
                "No internet access: KRAMA does not request the Internet permission at all.",
                "No analytics, tracking, advertising or telemetry of any kind.",
                "Sequences are stored in a private database on this device. Android cloud backup is turned off for KRAMA.",
                "Audio files are chosen with Android’s system file picker. KRAMA can read only the files you pick, and never scans your storage.",
                "Removing a Play audio control or deleting its sequence releases KRAMA’s access to that file.",
                "Export creates a file only where you choose to save it.",
            ).forEach { line ->
                Row(Modifier.padding(vertical = 6.dp)) {
                    Text("•", style = MaterialTheme.typography.bodyLarge, color = Krama.colors.sage)
                    Spacer(Modifier.width(10.dp))
                    Text(line, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Permissions", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            listOf(
                "Notifications — shows the running sequence with Pause and Stop. Optional.",
                "Foreground service (media playback) — keeps bells, timers and audio going when the screen is off.",
                "Wake lock — keeps timing accurate with the screen off, held only while a sequence is running.",
                "Vibration — for Vibrate controls and optional completion vibration.",
            ).forEach { line ->
                Text("• $line", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp))
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}
