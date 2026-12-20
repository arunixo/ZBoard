package app.zenithboard

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.zenithboard.ime.PackInstaller
import app.zenithboard.ime.ZenithImeService
import app.zenithboard.languages.LanguagesActivity
import app.zenithboard.migration.MigrationService
import app.zenithboard.settings.ui.SettingsActivity
import app.zenithboard.ui.LauncherIconPicker
import app.zenithboard.update.DiagnosticsManager
import app.zenithboard.update.UpdateChecker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * Setup screen: the three steps Android requires before a new keyboard can be used, the
 * v2 extras (Language store, Keyboard health, update check, migration, the launcher icon
 * variants) and a field to try the keyboard in.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var diagnostics: DiagnosticsManager

    @Inject lateinit var updater: UpdateChecker

    @Inject lateinit var migration: MigrationService

    @Inject lateinit var packInstaller: PackInstaller

    private var enabled by mutableStateOf(false)
    private var selected by mutableStateOf(false)
    private var microphoneGranted by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { SetupScreen() } }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        // The enabled list holds input-method *service* components; comparing this
        // activity's own name against it never matched, so setup step 1 stayed
        // unchecked even with the keyboard enabled — and the picker check was wrong
        // the same way. Compare against the IME service instead.
        val ime = ComponentName(this, ZenithImeService::class.java)
        val enabledMethods =
            Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_INPUT_METHODS)
                .orEmpty().split(':').filter { it.isNotEmpty() }
        enabled = enabledMethods.any { ComponentName.unflattenFromString(it) == ime }
        selected = ComponentName.unflattenFromString(
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty(),
        ) == ime
        microphoneGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    @Composable
    private fun SetupScreen() {
        var draft by remember { mutableStateOf("") }
        val microphoneLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                microphoneGranted = it
            }

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.setup_privacy_note), style = MaterialTheme.typography.bodyMedium)

            SetupStep(
                title = stringResource(R.string.setup_step_enable),
                done = enabled,
                buttonLabel = stringResource(R.string.setup_open_keyboard_settings),
            ) {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }

            SetupStep(
                title = stringResource(R.string.setup_step_select),
                done = selected,
                buttonLabel = stringResource(R.string.setup_choose_keyboard),
            ) {
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
            }

            SetupStep(
                title = stringResource(R.string.setup_step_voice),
                done = microphoneGranted,
                buttonLabel = stringResource(R.string.setup_grant_microphone),
            ) {
                microphoneLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }

            Button(
                onClick = { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.setup_open_app_settings))
            }

            Button(
                onClick = { startActivity(Intent(this@MainActivity, LanguagesActivity::class.java)) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.setup_language_store))
            }

            CrashReportDialog()

            HealthSection(diagnostics)
            UpdateSection(updater)
            MigrationSection(migration, packInstaller)
            IconSection()

            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text(stringResource(R.string.setup_try_field_label)) },
                placeholder = { Text(stringResource(R.string.setup_try_field_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    /** Keyboard health: five on-device checks, run on demand and shown with their status. */
    @Composable
    private fun HealthSection(diagnostics: DiagnosticsManager) {
        var results by remember { mutableStateOf<List<DiagnosticsManager.Diagnostic>?>(null) }
        val scope = rememberCoroutineScope()
        Section(stringResource(R.string.setup_health_title)) {
            TextButton(onClick = {
                scope.launch {
                    // Diagnostics read system state; a fault here is a report line, not a crash.
                    results = runCatching { diagnostics.run() }.getOrNull() ?: emptyList()
                }
            }) { Text(stringResource(R.string.setup_health_run)) }
            results?.forEach { result ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = when (result.status) {
                            DiagnosticsManager.Status.OK -> "OK"
                            DiagnosticsManager.Status.WARNING -> "!"
                            DiagnosticsManager.Status.FAILED -> "×"
                        },
                        color = when (result.status) {
                            DiagnosticsManager.Status.OK -> MaterialTheme.colorScheme.primary
                            DiagnosticsManager.Status.WARNING -> MaterialTheme.colorScheme.tertiary
                            DiagnosticsManager.Status.FAILED -> MaterialTheme.colorScheme.error
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text("${result.label}: ${result.detail}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    /** Update check: asks GitHub for the newest release and opens its page when newer. */
    @Composable
    private fun UpdateSection(updater: UpdateChecker) {
        var info by remember { mutableStateOf<UpdateChecker.UpdateInfo?>(null) }
        val scope = rememberCoroutineScope()
        Section(stringResource(R.string.setup_update_title)) {
            TextButton(onClick = {
                scope.launch {
                    // A failed check leaves the previous state alone instead of crashing.
                    info = runCatching { updater.check() }.getOrNull() ?: info
                    info?.releaseUrl?.takeIf { info?.isUpdateAvailable == true }?.let { url ->
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    }
                }
            }) { Text(stringResource(R.string.setup_update_check)) }
            info?.let { found ->
                Text(
                    text =
                        if (found.isUpdateAvailable) {
                            "v${found.latestVersion} is available (installed: v${found.currentVersion}); the release page just opened"
                        } else {
                            "Up to date (installed: v${found.currentVersion})"
                        },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }

    /**
     * Migration: export and import the keyboard's own settings document, and the one-tap
     * import of the system personal dictionary (where Gboard's learned words live).
     */
    @Composable
    private fun MigrationSection(
        migration: MigrationService,
        packInstaller: PackInstaller,
    ) {
        var note by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()
        val exportLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                if (uri != null) {
                    scope.launch {
                        // A fault must close the export cleanly, never crash the setup screen.
                        val outcome =
                            runCatching {
                                contentResolver.openOutputStream(uri)?.use { out -> out.write(migration.export().toByteArray()) }
                                "Exported (API keys are never exported)"
                            }.getOrElse { "Export failed: ${it.message ?: "unknown error"}" }
                        note = outcome
                    }
                }
            }
        val importLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    scope.launch {
                        val applied =
                            runCatching {
                                val text = contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                                text?.let { migration.import(it) } ?: 0
                            }.getOrElse {
                                packInstaller.warmUp()
                                -1
                            }
                        packInstaller.warmUp()
                        note =
                            when {
                                applied > 0 -> "Imported $applied settings groups"
                                applied == 0 -> "That file was not a ZenithBoard export"
                                else -> "Import failed — the file could not be read"
                            }
                    }
                }
            }
        val dictionaryPermission =
            rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) {
                    scope.launch {
                        val count =
                            runCatching { migration.importSystemDictionary() }.getOrElse { -1 }
                        packInstaller.warmUp()
                        note =
                            when {
                                count > 0 -> "$count words imported from the system personal dictionary"
                                count == 0 -> "The system personal dictionary is empty (or unreadable)"
                                else -> "Dictionary import failed on this device"
                            }
                    }
                }
            }
        Section(stringResource(R.string.setup_migration_title)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { exportLauncher.launch("zenithboard-export.json") }) {
                    Text(stringResource(R.string.setup_migration_export))
                }
                TextButton(onClick = { importLauncher.launch(arrayOf("application/json")) }) {
                    Text(stringResource(R.string.setup_migration_import))
                }
            }
            TextButton(onClick = { dictionaryPermission.launch("android.permission.READ_USER_DICTIONARY") }) {
                Text(stringResource(R.string.setup_migration_dictionary))
            }
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            Text(stringResource(R.string.setup_migration_table_title), style = MaterialTheme.typography.labelLarge)
            for ((from, to) in migration.shortcutTable) {
                Text("· $from → $to", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    /** The launcher icon variants; a tap switches the icon through the enabled alias. */
    @Composable
    private fun IconSection() {
        val currentAlias = remember { LauncherIconPicker.current(this@MainActivity) }
        Section(stringResource(R.string.setup_icon_title)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (variant in LauncherIconPicker.VARIANTS) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            painter = painterResource(variant.preview),
                            contentDescription = variant.label,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { LauncherIconPicker.apply(this@MainActivity, variant.aliasSuffix) },
                        )
                        Text(
                            text = variant.label,
                            style = MaterialTheme.typography.labelSmall,
                            color =
                                if (currentAlias == variant.aliasSuffix) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                        )
                    }
                }
            }
        }
    }

    /** A titled card area for the v2 extras. */
    @Composable
    private fun Section(title: String, content: @Composable () -> Unit) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }

    /**
     * Offers the trace [ZenithApplication] recorded for the last uncaught crash. The IME
     * runs in this process, so a keyboard that dies on start lands here — copying the
     * report is how a field device hands the exact stack back for a fix.
     */
    @Composable
    private fun CrashReportDialog() {
        var visible by remember {
            mutableStateOf(File(filesDir, ZenithApplication.LAST_CRASH_FILE).exists())
        }
        if (!visible) return
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { visible = false },
            title = { Text(stringResource(R.string.crash_dialog_title)) },
            text = { Text(stringResource(R.string.crash_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val file = File(filesDir, ZenithApplication.LAST_CRASH_FILE)
                        val report = runCatching { file.readText() }.getOrDefault("")
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("ZenithBoard crash report", report))
                        file.delete()
                        visible = false
                        Toast.makeText(context, context.getString(R.string.crash_dialog_copied), Toast.LENGTH_LONG).show()
                    },
                ) {
                    Text(stringResource(R.string.crash_dialog_copy))
                }
            },
            dismissButton = {
                TextButton(onClick = { visible = false }) {
                    Text(stringResource(R.string.crash_dialog_later))
                }
            },
        )
    }

    /** One numbered step: a tick or a cross, the step's title and, while it is open, a button. */
    @Composable
    private fun SetupStep(
        title: String,
        done: Boolean,
        buttonLabel: String,
        onClick: () -> Unit,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (done) Icons.Default.Check else Icons.Default.Close,
                    contentDescription = null,
                    tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (done) {
                    Text(
                        text = stringResource(R.string.setup_step_done),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            if (!done) Button(onClick = onClick) { Text(buttonLabel) }
        }
    }
}
