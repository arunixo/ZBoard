package app.zenithboard.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenithboard.ui.icons.IconPack
import app.zenithboard.ui.icons.KeyIcon
import app.zenithboard.ui.icons.KeyboardIcon
import app.zenithboard.ui.theme.KeyboardColors
import app.zenithboard.ui.theme.toColor

private val PanelHeight = 240.dp
private val HeaderHeight = 44.dp

/**
 * The clipboard history panel: this session's copies, newest first, tapped to
 * paste. The entries are handed in already gated — nothing private ever reaches
 * this composable — and the list lives only while the keyboard does; Clear drops
 * it on the spot.
 */
@Composable
fun ClipboardPanel(
    entries: List<String>,
    colors: KeyboardColors,
    iconPack: IconPack,
    onAction: (KeyboardAction) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .height(PanelHeight)
                .background(colors.panelBackground.toColor()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HeaderHeight)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Clipboard",
                color = colors.panelText.toColor(),
                fontSize = 15.sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            )
            Box(
                modifier = Modifier
                    .height(HeaderHeight)
                    .clickable(onClick = onClear)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "Clear", color = colors.panelText.toColor(), fontSize = 14.sp)
            }
            HeaderKey(KeyboardIcon.LANGUAGE, colors, iconPack) { onAction(KeyboardAction.ClosePanel) }
        }
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Nothing copied yet.",
                    color = colors.panelText.toColor(),
                    fontSize = 14.sp,
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(entries, key = { it }) { clip ->
                    Text(
                        text = clip,
                        color = colors.panelText.toColor(),
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAction(KeyboardAction.PasteClip(clip)) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderKey(icon: KeyboardIcon, colors: KeyboardColors, iconPack: IconPack, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(HeaderHeight)
            .fillMaxHeight()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        KeyIcon(icon, colors.panelText.toColor(), iconPack)
    }
}
