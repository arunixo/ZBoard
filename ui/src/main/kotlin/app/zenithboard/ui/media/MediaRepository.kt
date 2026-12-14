package app.zenithboard.ui.media

import app.zenithboard.core.privacy.DenialReason
import app.zenithboard.ui.keyboard.MediaKind
import java.io.IOException

/** One GIF, sticker or emoji the user can insert. */
data class MediaItem(
    val id: String,
    val title: String,
    /** Small still preview, what the grid loads first. */
    val previewUrl: String,
    /** Full-size animated file. */
    val fullUrl: String,
    val width: Int,
    val height: Int,
) {
    /** Aspect ratio of the full-size file; never zero, so a broken record cannot break layout. */
    val aspectRatio: Float get() = if (height > 0) width.toFloat() / height else 1f

    companion object {
        /** Emoji need no network: they are plain characters. */
        fun emoji(character: String) = MediaItem(
            id = "emoji-${character.codePointAt(0)}",
            title = character,
            previewUrl = "",
            fullUrl = "",
            width = 1,
            height = 1,
        )
    }
}

/** One page of search results. */
data class MediaPage(val items: List<MediaItem>, val totalCount: Int, val offset: Int) {
    val endReached: Boolean get() = offset + items.size >= totalCount
}

/** Why a search did not return anything. */
enum class MediaFailure { NO_CREDENTIAL, NETWORK_BLOCKED, NETWORK_ERROR, SERVICE_ERROR }

class MediaException(val failure: MediaFailure, val reason: DenialReason? = null) : IOException(failure.name)

/** Searches GIFs and stickers. Emoji come from [EmojiCatalog] and never touch this. */
interface MediaRepository {
    /** Searches [kind] (GIF or stickers) for [query], starting at result [offset]. */
    suspend fun search(
        kind: MediaKind,
        query: String,
        fieldIncognito: Boolean,
        offset: Int,
        limit: Int = DEFAULT_PAGE_SIZE,
    ): MediaPage

    companion object {
        const val DEFAULT_PAGE_SIZE = 24
        const val MIN_QUERY_LENGTH = 2
    }
}
