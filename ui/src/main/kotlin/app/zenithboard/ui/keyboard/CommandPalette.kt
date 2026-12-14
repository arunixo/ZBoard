package app.zenithboard.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenithboard.core.command.CommandRegistry
import app.zenithboard.core.command.KeyboardCommand
import app.zenithboard.ui.theme.KeyboardColors
import app.zenithboard.ui.theme.toColor

/**
 * The Command Palette: a search field over the slash commands, drawn in place of the keys.
 * Typing goes to the field itself (not through the key rows), ranking comes from
 * [CommandRegistry.search], and a tap hands the command to the input method to run.
 */
@Composable
fun CommandPalette(
    colors: KeyboardColors,
    onRun: (KeyboardCommand, String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    registry: CommandRegistry = CommandRegistry(),
) {
    var query by remember { mutableStateOf("") }
    val results = remember(query) { registry.search(query, limit = PALETTE_RESULTS) }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.panelBackground.toColor())
                .padding(10.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("/command", color = colors.panelText.toColor()) },
            trailingIcon = { TextButton(onClick = onClose) { Text("Close") } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
        )
        LazyColumn(modifier = Modifier.fillMaxWidth().height(170.dp)) {
            items(results, key = { it.id }) { command ->
                val argument = if (command.takesArgument) query.removePrefix("/${command.id}").trim() else ""
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { onRun(command, argument) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        val shown =
                            if (command.takesArgument) {
                                "${command.invocation} <${command.label.lowercase()}>"
                            } else {
                                command.invocation
                            }
                        Text(text = shown, color = colors.panelText.toColor(), fontSize = 15.sp)
                        Text(text = command.hint, color = colors.panelText.toColor(), fontSize = 11.sp)
                    }
                    Text(text = command.label, color = colors.accent.toColor(), fontSize = 13.sp)
                }
            }
        }
    }
}

private const val PALETTE_RESULTS = 8
