package app.zenithboard

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.zenithboard.ime.ZenithImeService
import app.zenithboard.settings.ui.SettingsActivity
import dagger.hilt.android.AndroidEntryPoint

/**
 * Setup screen: the three steps Android requires before a new keyboard can be used,
 * each showing whether it is done, plus a field to try the keyboard and a link to the
 * keyboard's own settings.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val componentName = ComponentName(this, ZenithImeService::class.java).flattenToShortString()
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
        val enabledMethods =
            Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_INPUT_METHODS)
                .orEmpty().split(':')
        enabled = componentName in enabledMethods
        selected = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) == componentName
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

            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text(stringResource(R.string.setup_try_field_label)) },
                placeholder = { Text(stringResource(R.string.setup_try_field_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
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
