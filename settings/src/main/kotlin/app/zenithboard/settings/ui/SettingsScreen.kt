package app.zenithboard.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zenithboard.settings.ApiKeyKind
import app.zenithboard.settings.UserSettings
import app.zenithboard.settings.VoiceProcessingMode
import app.zenithboard.settings.themestore.ThemeStoreScreen
import kotlinx.coroutines.launch

/**
 * The whole settings surface: privacy, voice processing, appearance, the proxy tunnel and
 * API keys. Every control maps to exactly one repository setter, so nothing here can
 * bypass the policy that reads those settings back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onClose: () -> Unit, viewModel: SettingsViewModel = viewModel()) {
    val settings by viewModel.settings.collectAsState()
    var showThemeStore by remember { mutableStateOf(false) }
    val current = settings ?: return

    if (showThemeStore) {
        ThemeStoreScreen(onClose = { showThemeStore = false })
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ZenithBoard settings") },
                navigationIcon = { TextButton(onClick = onClose) { Text("Done") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SectionTitle("Privacy")
            SwitchRow("Local-Only mode", "No network for any feature; everything stays on this device.", current.localOnly) {
                viewModel.setLocalOnly(it)
            }
            SwitchRow(
                "Cloud voice in incognito fields",
                "Lets a cloud recognizer hear dictation typed into private fields. " +
                    "Off: incognito fields use the on-device recognizer only.",
                current.cloudInIncognito,
            ) {
                viewModel.setCloudInIncognito(it)
            }

            SectionTitle("Voice processing")
            ChoiceRow(
                label = "Where speech is recognised",
                choices = listOf(
                    "Automatic" to VoiceProcessingMode.AUTO,
                    "On device" to VoiceProcessingMode.ON_DEVICE,
                    "Cloud" to VoiceProcessingMode.CLOUD,
                ),
                selected = current.voiceMode,
                onSelect = viewModel::setVoiceMode,
            )

            SectionTitle("Translation")
            SwitchRow(
                "Translate dictation",
                "Spoken text is translated before it lands in the field; the offline engine " +
                    "runs first and a cloud engine is used only with your own key.",
                current.translationEnabled,
            ) {
                viewModel.setTranslationEnabled(it)
            }
            ChoiceRow("Translate into", SettingsViewModel.LANGUAGE_CHOICES, current.translationTargetLanguage) {
                viewModel.setTranslationTargetLanguage(it)
            }

            SectionTitle("Layout")
            ChoiceRow("One-handed", SettingsViewModel.ONE_HANDED_CHOICES, current.oneHanded) {
                viewModel.setOneHanded(it)
            }

            SectionTitle("Developer")
            SwitchRow(
                "Hacker mode",
                "A function-key row with sticky Ctrl/Alt, a command palette (/date, /copy, …) " +
                    "and hardware-keycode events for terminal apps.",
                current.developerMode,
            ) {
                viewModel.setDeveloperMode(it)
            }

            FeedbackSection(current, viewModel)

            AppearanceSection(current, viewModel) { showThemeStore = true }

            SectionTitle("Proxy tunnel")
            ProxyField(current.proxyUrl.orEmpty()) { viewModel.setProxyUrl(it) }

            SectionTitle("API keys")
            KeyField("Voice transcription key", current.voiceApiKey, ApiKeyKind.VOICE, viewModel)
            KeyField("OpenAI key (translation + AI writing)", current.translationApiKey, ApiKeyKind.TRANSLATION, viewModel)
            KeyField("GIF search key", current.gifApiKey, ApiKeyKind.GIF, viewModel)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AppearanceSection(current: UserSettings, viewModel: SettingsViewModel, onOpenThemeStore: () -> Unit) {
    SectionTitle("Appearance")
    ChoiceRow("Theme", SettingsViewModel.THEME_CHOICES, current.themePresetId, viewModel::setThemePreset)
    TextButton(onClick = onOpenThemeStore) {
        Text("Explore online themes →")
    }
    SwitchRow("Dynamic colour", "Take the accent colours from the wallpaper on supported devices.", current.dynamicColor) {
        viewModel.setDynamicColor(it)
    }
    ChoiceRow("Icon pack", SettingsViewModel.ICON_PACK_CHOICES, current.iconPackId, viewModel::setIconPack)
}

@Composable
private fun FeedbackSection(
    current: UserSettings,
    viewModel: SettingsViewModel,
) {
    SectionTitle("Feedback")
    SwitchRow(
        "Key vibration",
        "A light tick on every key touch, following the system's keyboard-tap strength.",
        current.hapticsEnabled,
    ) {
        viewModel.setHapticsEnabled(it)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(Modifier.height(8.dp))
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun <T> ChoiceRow(
    label: String,
    choices: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((title, value) in choices) {
                FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(title) })
            }
        }
    }
}

@Composable
private fun ProxyField(initial: String, onSave: suspend (String) -> Boolean) {
    var address by remember(initial) { mutableStateOf(initial) }
    var rejected by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column {
        OutlinedTextField(
            value = address,
            onValueChange = {
                address = it
                rejected = false
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Proxy address") },
            placeholder = { Text("socks5://127.0.0.1:1080") },
            isError = rejected,
            supportingText = {
                Text(if (rejected) "Use http:// or socks5:// followed by host and port." else "Leave empty to connect directly.")
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                scope.launch {
                    rejected = !onSave(address)
                }
            }) {
                Text("Save")
            }
            TextButton(onClick = {
                address = ""
                scope.launch {
                    onSave("")
                }
            }) {
                Text("Remove")
            }
        }
    }
}

@Composable
private fun KeyField(label: String, storedKey: String?, kind: ApiKeyKind, viewModel: SettingsViewModel) {
    var value by remember(storedKey) { mutableStateOf(storedKey.orEmpty()) }
    val scope = rememberCoroutineScope()

    OutlinedTextField(
        value = value,
        onValueChange = { value = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            TextButton(onClick = {
                scope.launch {
                    viewModel.setApiKey(kind, value)
                }
            }) {
                Text("Save")
            }
        },
    )
}
