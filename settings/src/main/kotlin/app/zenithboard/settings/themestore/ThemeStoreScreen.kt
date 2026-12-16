package app.zenithboard.settings.themestore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zenithboard.core.theme.ThemeDefinition

/**
 * The in-app theme store: browse the online catalogue, preview each palette as a
 * miniature keyboard, and apply one in a single tap. Applied state is read straight
 * from the settings flow, so the list is always honest about what is in effect.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeStoreScreen(onClose: () -> Unit, viewModel: ThemeStoreViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val appliedId = viewModel.appliedId(settings)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Theme store") },
                navigationIcon = { TextButton(onClick = onClose) { Text("Back") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (val current = state) {
                is ThemeStoreViewModel.State.Loading -> {
                    Text("Loading themes…", style = MaterialTheme.typography.bodyMedium)
                }

                is ThemeStoreViewModel.State.Ready -> {
                    Text(
                        current.result.statusLine(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    for (theme in current.result.themes) {
                        ThemeCard(
                            theme = theme,
                            applied = theme.id == appliedId,
                            onApply = { viewModel.apply(theme) },
                        )
                    }
                    if (current.result.themes.isEmpty()) {
                        Text(
                            "The catalogue is empty right now — check back later.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun ThemeStoreClient.Result.statusLine(): String =
    when (this) {
        is ThemeStoreClient.Result.Online -> "Online catalogue · ${themes.size} themes"
        is ThemeStoreClient.Result.Bundled -> reason
    }

@Composable
private fun ThemeCard(theme: ThemeDefinition, applied: Boolean, onApply: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniKeyboardPreview(theme)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(theme.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (theme.isDark) "Dark" else "Light",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (applied) {
            Text(
                "Applied",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            Button(onClick = onApply) { Text("Apply") }
        }
    }
}

/** Three keys and an accent bar: enough of a keyboard to recognise the palette. */
@Composable
private fun MiniKeyboardPreview(theme: ThemeDefinition) {
    Column(
        modifier = Modifier
            .width(72.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(theme.keyboardBackground))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(width = 16.dp, height = 14.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(theme.keyBackground)),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(theme.accent)),
        )
    }
}
