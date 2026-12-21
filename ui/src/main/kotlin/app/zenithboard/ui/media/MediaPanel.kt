package app.zenithboard.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenithboard.ui.icons.IconPack
import app.zenithboard.ui.icons.KeyIcon
import app.zenithboard.ui.icons.KeyboardIcon
import app.zenithboard.ui.keyboard.KeyboardAction
import app.zenithboard.ui.keyboard.MediaKind
import app.zenithboard.ui.theme.KeyboardColors
import app.zenithboard.ui.theme.toColor
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private val PanelHeight = 240.dp
private val HeaderHeight = 44.dp
private const val SEARCH_DEBOUNCE_MILLIS = 300L
private const val LOAD_MORE_AHEAD = 6

/**
 * The emoji, GIF and sticker picker. Emoji come from the bundled catalog; GIFs and
 * stickers are searched online, loaded page by page as the grid is scrolled, and each
 * image is fetched lazily by Coil only when its cell is composed.
 */
@Composable
fun MediaPanel(
    kind: MediaKind,
    repository: MediaRepository,
    fieldIncognito: Boolean,
    colors: KeyboardColors,
    iconPack: IconPack,
    onAction: (KeyboardAction) -> Unit,
    modifier: Modifier = Modifier,
    emojiCellDp: Float = 44f,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(PanelHeight)
            .background(colors.panelBackground.toColor()),
    ) {
        when (kind) {
            MediaKind.EMOJI -> EmojiPicker(colors, iconPack, onAction, emojiCellDp)
            else -> MediaGrid(kind, repository, fieldIncognito, colors, iconPack, onAction)
        }
    }
}

@Composable
private fun PanelHeader(
    colors: KeyboardColors,
    iconPack: IconPack,
    onAction: (KeyboardAction) -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HeaderHeight)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { content() }
        HeaderKey(KeyboardIcon.BACKSPACE, colors, iconPack) { onAction(KeyboardAction.Backspace) }
        HeaderKey(KeyboardIcon.LANGUAGE, colors, iconPack) { onAction(KeyboardAction.ClosePanel) }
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

@Composable
private fun failureText(failure: MediaFailure): String = when (failure) {
    MediaFailure.NO_CREDENTIAL -> "Add a Giphy API key in ZenithBoard settings to search GIFs."
    MediaFailure.NETWORK_BLOCKED -> "GIF search is offline right now (Local-Only mode or an incognito field)."
    MediaFailure.NETWORK_ERROR -> "GIF search could not reach the service."
    MediaFailure.SERVICE_ERROR -> "The GIF service returned an error."
}

@Composable
private fun MediaGrid(
    kind: MediaKind,
    repository: MediaRepository,
    fieldIncognito: Boolean,
    colors: KeyboardColors,
    iconPack: IconPack,
    onAction: (KeyboardAction) -> Unit,
) {
    var query by remember(kind) { mutableStateOf("") }
    var items by remember(kind) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var offset by remember(kind) { mutableStateOf(0) }
    var endReached by remember(kind) { mutableStateOf(false) }
    var loading by remember(kind) { mutableStateOf(false) }
    var failure by remember(kind) { mutableStateOf<MediaFailure?>(null) }
    // Bumped on every new search so a slow answer to an old query is dropped.
    var searchVersion by remember(kind) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyStaggeredGridState()

    fun search(reset: Boolean) {
        val trimmed = query.trim()
        if (reset) {
            if (trimmed.length < MediaRepository.MIN_QUERY_LENGTH) {
                searchVersion++
                items = emptyList()
                failure = null
                return
            }
            searchVersion++
        } else if (loading || endReached || trimmed.length < MediaRepository.MIN_QUERY_LENGTH) {
            return
        }
        val version = searchVersion
        val from = if (reset) 0 else offset
        loading = true
        scope.launch {
            try {
                val page = repository.search(kind, trimmed, fieldIncognito, from)
                if (version != searchVersion) return@launch
                items = if (reset) page.items else items + page.items
                offset = page.offset + page.items.size
                endReached = page.endReached
                failure = null
            } catch (denied: MediaException) {
                if (version == searchVersion) failure = denied.failure
            } finally {
                loading = false
            }
        }
    }

    // A new query restarts the search after a short pause, so we ask once per word typed.
    LaunchedEffect(query, fieldIncognito) {
        delay(SEARCH_DEBOUNCE_MILLIS)
        search(reset = true)
    }

    // Fetch the next page when the user scrolls close to the end of the current one.
    LaunchedEffect(kind) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collectLatest { lastVisible -> if (lastVisible >= items.size - LOAD_MORE_AHEAD) search(reset = false) }
    }

    PanelHeader(colors, iconPack, onAction) {
        SearchField(query, colors, placeholder = if (kind == MediaKind.GIF) "Search GIFs" else "Search stickers") { query = it }
    }
    val problem = failure
    if (problem != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = failureText(problem),
                color = colors.panelText.toColor(),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(16.dp),
            )
        }
        return
    }
    if (loading && items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = colors.accent.toColor())
        }
        return
    }
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Adaptive(96.dp),
        state = gridState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalItemSpacing = 4.dp,
    ) {
        items(items, key = { it.id }) { item ->
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(item.previewUrl).crossfade(true).build(),
                contentDescription = item.title,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxWidth()
                    // Reserving the cell's height from the image's aspect ratio keeps the
                    // scroll position stable while the files arrive.
                    .aspectRatio(item.aspectRatio)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onAction(KeyboardAction.InsertMedia(item)) },
            )
        }
    }
}

@Composable
private fun SearchField(query: String, colors: KeyboardColors, placeholder: String, onQuery: (String) -> Unit) {
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        singleLine = true,
        textStyle = TextStyle(color = colors.panelText.toColor(), fontSize = 16.sp),
        cursorBrush = SolidColor(colors.accent.toColor()),
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(colors.key.toColor())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = colors.panelText.toColor().copy(alpha = 0.6f),
                        fontSize = 16.sp,
                        maxLines = 1,
                    )
                }
                inner()
            }
        },
    )
}

@Composable
private fun EmojiPicker(
    colors: KeyboardColors,
    iconPack: IconPack,
    onAction: (KeyboardAction) -> Unit,
    emojiCellDp: Float = 44f,
) {
    var query by remember { mutableStateOf("") }
    var tone by remember { mutableStateOf(SkinTone.DEFAULT) }
    val index = remember { EmojiSearchIndex() }
    // The catalogue is small and fully in memory, so re-filtering per query is instant.
    // With no query the most-used emoji lead the page (in-memory counts only).
    val items = remember(query, tone) {
        index.searchWithRecents(EmojiUsageTracker.recent(), query).map { item ->
            val character = EmojiSkinTones.apply(item.title, tone)
            if (character == item.title) item else item.copy(title = character)
        }
    }
    PanelHeader(colors, iconPack, onAction) {
        SearchField(query, colors, placeholder = "Search emoji") { query = it }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (candidate in SkinTone.entries) {
            Text(
                text = EmojiSkinTones.apply("\uD83D\uDC4D", candidate),
                fontSize = 20.sp,
                color = colors.panelText.toColor(),
                modifier = Modifier
                    .clip(CircleShape)
                    .background((if (tone == candidate) colors.accent else colors.key).toColor())
                    .clickable { tone = candidate }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(emojiCellDp.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
    ) {
        items(items, key = { it.id }) { item ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onAction(KeyboardAction.InsertMedia(item)) },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = item.title, fontSize = 26.sp, maxLines = 1, overflow = TextOverflow.Clip)
            }
        }
    }
}
