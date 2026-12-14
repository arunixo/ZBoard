package app.zenithboard.languages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zenithboard.packs.InstalledPack

/**
 * The Language Store: packs available on the CDN, what is installed, and which pack the
 * keyboard uses. Installing loads the words straight into the live dictionary.
 */
@Composable
fun LanguageStoreScreen(onClose: () -> Unit, viewModel: LanguagesViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Language store", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Packs add words and a layout to the keyboard. Downloads are checksum-verified " +
                "and stay in this app's private storage; the words go into the keyboard's " +
                "in-memory dictionary, never to any server.",
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = onClose) { Text("Done") }

        when {
            state == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> {
                val loaded = state!!
                if (loaded.message != null) {
                    Text(loaded.message!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (loaded.installed.isNotEmpty()) {
                    Text("Installed", style = MaterialTheme.typography.titleMedium)
                    for (pack in loaded.installed) PackRow(pack = pack, activeId = loaded.activeId, viewModel)
                }
                Text("Available on the CDN", style = MaterialTheme.typography.titleMedium)
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(loaded.available, key = { it.id }) { entry ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text("${entry.name} (${entry.nativeName})", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(
                                "v${entry.version} · verified download",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val alreadyInstalled = loaded.installed.any { it.id == entry.id }
                            when {
                                loaded.activeId == entry.id -> Text("In use", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                                alreadyInstalled -> Button(onClick = { viewModel.activate(entry.id) }) { Text("Use this pack") }
                                else -> Button(onClick = { viewModel.install(entry) }, enabled = !loaded.busy) {
                                    Text(if (loaded.busy) "Downloading…" else "Download")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackRow(
    pack: InstalledPack,
    activeId: String,
    viewModel: LanguagesViewModel,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${pack.name} · v${pack.version}")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (activeId == pack.id) {
                Text("In use", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
            } else {
                TextButton(onClick = { viewModel.activate(pack.id) }) { Text("Use") }
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .clickable { viewModel.uninstall(pack.id) },
                contentAlignment = Alignment.Center,
            ) { Text("✕".take(1), fontSize = 12.sp) }
        }
    }
}
