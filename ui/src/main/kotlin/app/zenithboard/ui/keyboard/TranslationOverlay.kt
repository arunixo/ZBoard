package app.zenithboard.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenithboard.core.translate.TranslationResult
import app.zenithboard.ui.theme.KeyboardColors
import app.zenithboard.ui.theme.toColor

/**
 * The translation overlay: what was spoken, what the engine made of it, and an editable
 * field with the final text. Swap puts the original back so the user can send it
 * untranslated; Commit lands the edited text; Discard closes without typing anything.
 */
@Composable
fun TranslationOverlay(
    colors: KeyboardColors,
    pending: TranslationResult,
    onResolve: (Boolean, String) -> Unit,
    modifier: Modifier = Modifier,
    /** What the first line calls the source text: a dictation says "Spoken:", a writing tool says "Text:". */
    originalLabel: String = "Spoken: ",
    /** The small line under the source; null hides it. */
    engineLine: String? =
        (if (pending.usedLocal) "Offline engine" else "Cloud engine") +
            " ${pending.sourceLanguage} > ${pending.targetLanguage}",
    /** Placeholder of the editable result field. */
    editPlaceholder: String = "Translation",
    /** A writing tool can Swap back to the original text; a photo scan has nothing to swap to. */
    showSwap: Boolean = true,
) {
    var edited by remember(pending) { mutableStateOf(pending.translated) }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.panelBackground.toColor())
                .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = originalLabel + pending.original,
            color = colors.panelText.toColor(),
            fontSize = 13.sp,
        )
        if (engineLine != null) {
            Text(
                text = engineLine,
                color = colors.accent.toColor(),
                fontSize = 11.sp,
            )
        }
        OutlinedTextField(
            value = edited,
            onValueChange = { edited = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(editPlaceholder, color = colors.panelText.toColor()) },
        )
        Row {
            if (showSwap) {
                TextButton(onClick = { edited = pending.original }) { Text("Swap") }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { onResolve(false, "") }) { Text("Discard") }
            TextButton(onClick = { onResolve(true, edited) }) { Text("Commit") }
        }
    }
}
