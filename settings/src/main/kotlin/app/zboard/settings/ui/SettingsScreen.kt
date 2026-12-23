package app.zboard.settings.ui

import android.content.Context
import android.content.Intent
import android.provider.OpenableColumns
import android.provider.UserDictionary
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zboard.core.theme.RboardPackParser
import app.zboard.core.theme.ThemeDefinition
import app.zboard.settings.ApiKeyKind
import app.zboard.settings.LauncherIconVisibility
import app.zboard.settings.UserSettings
import app.zboard.settings.VoiceProcessingMode
import app.zboard.settings.themestore.ThemeStoreScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * The whole settings surface, arranged in Gboard's order: languages, preferences,
 * voice, translation, emoji & GIFs, theme, privacy, advanced. Every control maps
 * to exactly one repository setter, so nothing here can bypass the policy that
 * reads those settings back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onClose: () -> Unit, viewModel: SettingsViewModel = viewModel()) {
    val settings by viewModel.settings.collectAsState()
    var showThemeStore by remember { mutableStateOf(false) }
    val current = settings ?: return
    val context = LocalContext.current

    if (showThemeStore) {
        ThemeStoreScreen(onClose = { showThemeStore = false })
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ZBoard settings") },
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
            // Gboard's order: languages, preferences, voice, emoji & GIFs,
            // theme, privacy, advanced.
            LanguagesSection(context)
            PreferencesSection(current, viewModel, context)
            AppearanceSection(current, viewModel) { showThemeStore = true }
            CorrectionsSection(current, viewModel)
            GlideSection(current, viewModel)
            VoiceSection(current, viewModel)
            ClipboardSection(current, viewModel)
            DictionarySection()
            EmojiSection(current, viewModel)
            TranslationSection(current, viewModel)
            PrivacySection(current, viewModel)
            AdvancedSection(current, viewModel)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AppearanceSection(current: UserSettings, viewModel: SettingsViewModel, onOpenThemeStore: () -> Unit) {
    SectionTitle("Theme")
    ChoiceRow("Theme", SettingsViewModel.THEME_CHOICES, current.themePresetId, viewModel::setThemePreset)
    TextButton(onClick = onOpenThemeStore) {
        Text("Explore online themes →")
    }
    RboardImportRow(viewModel)
    SwitchRow("Dynamic colour", "Take the accent colours from the wallpaper on supported devices.", current.dynamicColor) {
        viewModel.setDynamicColor(it)
    }
    ChoiceRow("Icon pack", SettingsViewModel.ICON_PACK_CHOICES, current.iconPackId, viewModel::setIconPack)
}

/**
 * Opens an Rboard / Gboard pack (`.pack`, `.zip`, or a lone theme zip) from any
 * file manager and turns it into this keyboard's colours. A pack with many
 * themes asks which one to keep; a pack with one applies it straight away;
 * anything unreadable says so. Parsing runs off the main thread, and saving an
 * imported theme moves no other setting.
 */
@Composable
private fun RboardImportRow(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingThemes by remember { mutableStateOf<List<ThemeDefinition>?>(null) }
    val pickPack =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val themes =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val resolver = context.contentResolver
                            val displayName =
                                resolver.query(uri, null, null, null, null)?.use { cursor ->
                                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                    if (cursor.moveToFirst() && index >= 0) cursor.getString(index) else null
                                }
                            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                            bytes?.let { RboardPackParser.parse(it, displayName) } ?: emptyList()
                        }.getOrDefault(emptyList())
                    }
                when {
                    themes.isEmpty() ->
                        Toast.makeText(context, "No themes found in that file.", Toast.LENGTH_SHORT).show()
                    themes.size == 1 -> {
                        viewModel.applyCustomTheme(themes.single())
                        Toast.makeText(context, "Imported “${themes.single().name}”.", Toast.LENGTH_SHORT).show()
                    }
                    else -> pendingThemes = themes
                }
            }
        }
    TextButton(onClick = { pickPack.launch(arrayOf("*/*")) }) {
        Text("Import Rboard pack…")
    }
    pendingThemes?.let { themes ->
        AlertDialog(
            onDismissRequest = { pendingThemes = null },
            title = { Text("Choose a theme") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    themes.forEach { theme ->
                        TextButton(
                            onClick = {
                                viewModel.applyCustomTheme(theme)
                                Toast.makeText(context, "Imported “${theme.name}”.", Toast.LENGTH_SHORT).show()
                                pendingThemes = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(theme.name, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingThemes = null }) {
                    Text("Cancel")
                }
            },
        )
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

private val VOICE_MODE_CHOICES =
    listOf(
        "Automatic" to VoiceProcessingMode.AUTO,
        "On device" to VoiceProcessingMode.ON_DEVICE,
        "Cloud" to VoiceProcessingMode.CLOUD,
    )

@Composable
private fun LanguagesSection(context: Context) {
    SectionTitle("Languages")
    TextButton(
        onClick = {
            runCatching {
                context.startActivity(
                    Intent().setClassName(
                        context.packageName,
                        "app.zboard.languages.LanguagesActivity",
                    ),
                )
            }
        },
    ) {
        Text("Manage languages →")
    }
}

@Composable
private fun PreferencesSection(current: UserSettings, viewModel: SettingsViewModel, context: Context) {
    SectionTitle("Preferences")
    SwitchRow(
        "Number row",
        "Show1-0 above the letter rows on the main page.",
        current.numberRow,
    ) {
        viewModel.setNumberRow(it)
    }
    SwitchRow(
        "Language switch key",
        "Show the globe key that jumps between installed languages.",
        current.languageSwitchKey,
    ) {
        viewModel.setLanguageSwitchKey(it)
    }
    ChoiceRow("One-handed", SettingsViewModel.ONE_HANDED_CHOICES, current.oneHanded) {
        viewModel.setOneHanded(it)
    }
    SwitchRow(
        "Split keyboard",
        "Two halves with an empty gap in the middle; drag the centre bar to re-seat it.",
        current.splitEnabled,
    ) {
        viewModel.setSplitEnabled(it)
    }
    SwitchRow(
        "Key vibration",
        "A light tick on every key touch, following the system's keyboard-tap strength.",
        current.hapticsEnabled,
    ) {
        viewModel.setHapticsEnabled(it)
    }
    ScaleRow(
        title = "Key height",
        detail = "Taller keys are easier to hit; shorter ones fit more on screen.",
        value = current.keyHeightScale,
        range = 0.85f..1.30f,
    ) {
        viewModel.setKeyHeightScale(it)
    }
    ScaleRow(
        title = "Key text size",
        detail = "The label size on every key, independent of the key height.",
        value = current.textScale,
        range = 0.75f..1.50f,
    ) {
        viewModel.setTextScale(it)
    }
    ScaleRow(
        title = "Key gap",
        detail = "The space between keys.",
        value = current.keyGapScale,
        range = 0.5f..1.60f,
    ) {
        viewModel.setKeyGapScale(it)
    }
    SwitchRow(
        "Show in app list",
        "Hide the launcher icon. The keyboard keeps working; switch this back on to bring the icon back.",
        current.launcherIconVisible,
    ) {
        LauncherIconVisibility.setVisible(context, it)
        viewModel.setLauncherIconVisible(it)
    }
}

@Composable
private fun GlideSection(current: UserSettings, viewModel: SettingsViewModel) {
    SectionTitle("Glide typing")
    SwitchRow(
        "Swipe to type",
        "Trace across the keys to write a word; lifting the finger inserts what was traced.",
        current.glideEnabled,
    ) {
        viewModel.setGlideEnabled(it)
    }
    SwitchRow(
        "Glide trail",
        "Show how your finger moves across the keyboard.",
        current.glideTrail,
    ) {
        viewModel.setGlideTrail(it)
    }
    SwitchRow(
        "Glide delete",
        "Delete words by gliding left from the Delete key.",
        current.glideDelete,
    ) {
        viewModel.setGlideDelete(it)
    }
    SwitchRow(
        "Glide cursor control",
        "Glide across the space bar to move the cursor.",
        current.glideCursor,
    ) {
        viewModel.setGlideCursor(it)
    }
}

/**
 * Backup / restore of every setting as one JSON document. The file travels through
 * the system's document picker (SAF) and never touches the network; API keys are
 * not part of a backup — see [app.zboard.settings.SettingsBackup].
 */
@Composable
private fun BackupRestoreRow(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var notice by remember { mutableStateOf<String?>(null) }

    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val ok =
                    runCatching {
                        val body = viewModel.exportSettings()
                        val stream = context.contentResolver.openOutputStream(uri) ?: error("no stream")
                        stream.use { it.write(body.toByteArray()) }
                    }.isSuccess
                notice = if (ok) "Backup written to the picked file." else "Backup failed."
            }
        }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val ok =
                    runCatching {
                        val stream = context.contentResolver.openInputStream(uri) ?: error("no stream")
                        val body = stream.use { it.readBytes().decodeToString() }
                        viewModel.importSettings(body)
                    }.getOrDefault(false)
                notice =
                    if (ok) {
                        "Backup restored."
                    } else {
                        "That file is not a ZBoard settings backup."
                    }
            }
        }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { exportLauncher.launch("zboard-settings.json") }) {
            Text("Backup settings")
        }
        OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
            Text("Restore")
        }
    }
    notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun ScaleRow(
    title: String,
    detail: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * "Corrections and suggestions" — Gboard's serial position (Theme, then this,
 * then Glide typing). Every switch here is wired to the engine; the contact one
 * additionally needs a runtime permission, so enabling it asks for contacts
 * access first and only records the setting when access is granted; nothing is
 * ever uploaded — see `ZenithImeService.loadContactNames`.
 */
@Composable
private fun CorrectionsSection(current: UserSettings, viewModel: SettingsViewModel) {
    SectionTitle("Corrections and suggestions")
    SwitchRow(
        "Auto-capitalisation",
        "Capitalise the first word of each sentence while using the on-screen keyboard.",
        current.autoCapitalize,
    ) {
        viewModel.setAutoCapitalize(it)
    }
    SwitchRow(
        "Suggestion strip",
        "Show word suggestions and access features above the keys.",
        current.suggestionsEnabled,
    ) {
        viewModel.setSuggestionsEnabled(it)
    }
    SwitchRow(
        "Next-word suggestions",
        "Use previous words as context to suggest what comes next.",
        current.nextWordSuggestions,
    ) {
        viewModel.setNextWordSuggestions(it)
    }
    val context = LocalContext.current
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.setContactSuggestions(granted)
        }
    SwitchRow(
        "Suggest contacts",
        "Access information from contacts for suggestions. Names are read on this device only.",
        current.contactSuggestions,
    ) { enable ->
        if (!enable) {
            viewModel.setContactSuggestions(false)
            return@SwitchRow
        }
        val granted =
            context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.setContactSuggestions(true)
        } else {
            permissionLauncher.launch(android.Manifest.permission.READ_CONTACTS)
        }
    }
}

/**
 * Clipboard, in Gboard's serial position (after Voice typing). One switch
 * drives both strip behaviours Gboard has: the latest copy as a chip, and the
 * phone number / address pulled out of it. Screenshots-in-clipboard is not
 * offered because our history stores text only — no switch that does nothing.
 */
@Composable
private fun ClipboardSection(current: UserSettings, viewModel: SettingsViewModel) {
    SectionTitle("Clipboard")
    SwitchRow(
        "Show recently copied text in the suggestions bar",
        "The latest copy leads the strip while a field is empty; phone numbers and addresses found in it join as extra chips.",
        current.clipboardSuggestions,
    ) {
        viewModel.setClipboardSuggestions(it)
    }
}

/**
 * The personal dictionary, read straight from the system provider — the words
 * the engine learned live there too, so this list is what Gboard's Dictionary
 * screen shows, minus the per-language folders.
 */
@Composable
private fun DictionarySection() {
    SectionTitle("Dictionary")
    val context = LocalContext.current
    var words by remember { mutableStateOf<List<String>?>(null) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        words =
            runCatching {
                val out = mutableListOf<String>()
                context.contentResolver
                    .query(
                        UserDictionary.Words.CONTENT_URI,
                        arrayOf(UserDictionary.Words.WORD),
                        null,
                        null,
                        null,
                    )?.use { cursor ->
                        while (cursor.moveToNext()) cursor.getString(0)?.takeIf { it.isNotBlank() }?.let(out::add)
                    }
                out.distinct().sorted()
            }.getOrDefault(emptyList())
    }
    TextButton(onClick = { open = true }) {
        Text("Personal dictionary (${words?.size ?: "…"} words) →")
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Personal dictionary") },
            text = {
                val list = words.orEmpty()
                if (list.isEmpty()) {
                    Text("No words yet. Words you type are learned as you go.")
                } else {
                    Column {
                        list.take(40).forEach { word -> Text(word, Modifier.fillMaxWidth().padding(vertical = 6.dp)) }
                        if (list.size > 40) Text("…and ${list.size - 40} more")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun VoiceSection(current: UserSettings, viewModel: SettingsViewModel) {
    SectionTitle("Voice typing")
    ChoiceRow(
        label = "Where speech is recognised",
        choices = VOICE_MODE_CHOICES,
        selected = current.voiceMode,
        onSelect = viewModel::setVoiceMode,
    )
}

@Composable
private fun TranslationSection(current: UserSettings, viewModel: SettingsViewModel) {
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
}

@Composable
private fun EmojiSection(current: UserSettings, viewModel: SettingsViewModel) {
    SectionTitle("Emojis, stickers & GIFs")
    SwitchRow(
        "Emoji fast-access row",
        "Show popular and frequently used emoji on the main keyboard.",
        current.emojiFastRow,
    ) {
        viewModel.setEmojiFastRow(it)
    }
    SwitchRow(
        "Emoji in symbols keyboard",
        "Show a row of recently used emoji on the symbols page.",
        current.emojiInSymbols,
    ) {
        viewModel.setEmojiInSymbols(it)
    }
    ScaleRow(
        title = "Emoji size",
        detail = "The size and number of emoji shown in a row.",
        value = current.emojiSize,
        range = 0.7f..1.6f,
    ) {
        viewModel.setEmojiSize(it)
    }
    SwitchRow(
        "Text-to-emoji options",
        "Replace words with suggested related emoji in one tap.",
        current.textToEmoji,
    ) {
        viewModel.setTextToEmoji(it)
    }
    KeyField("GIF search key", current.gifApiKey, ApiKeyKind.GIF, viewModel)
}

@Composable
private fun PrivacySection(current: UserSettings, viewModel: SettingsViewModel) {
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
}

@Composable
private fun AdvancedSection(current: UserSettings, viewModel: SettingsViewModel) {
    SectionTitle("Advanced")
    BackupRestoreRow(viewModel)
    ProxyField(current.proxyUrl.orEmpty()) { viewModel.setProxyUrl(it) }
    KeyField("Voice transcription key", current.voiceApiKey, ApiKeyKind.VOICE, viewModel)
    KeyField("OpenAI key (translation + AI writing)", current.translationApiKey, ApiKeyKind.TRANSLATION, viewModel)
    SwitchRow(
        "Hacker mode",
        "A function-key row with sticky Ctrl/Alt, a command palette (/date, /copy, …) " +
            "and hardware-keycode events for terminal apps.",
        current.developerMode,
    ) {
        viewModel.setDeveloperMode(it)
    }
    // Identity, said plainly: the settings layout follows Gboard because users
    // know it, but the product is ours alone — no confusion should ever arise.
    Text(
        "ZBoard is an independent open-source keyboard (GPL-3.0). It is not made " +
            "by or affiliated with Google; Gboard inspired this settings structure, " +
            "nothing more. The Z stands for Zenith — the highest point.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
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
