package app.zenithboard.packs

import app.zenithboard.core.json.JsonValue
import app.zenithboard.core.json.MiniJson
import app.zenithboard.core.json.asObjectOrNull
import app.zenithboard.core.json.optArray

/** One downloadable language pack as the CDN manifest describes it. */
data class PackEntry(
    val id: String,
    val name: String,
    val nativeName: String,
    /** Integer version, bumped when the pack content changes. */
    val version: Int,
    /** Lower-case hex SHA-256 of the zip bytes; the download is refused on any mismatch. */
    val sha256: String,
    /** Absolute URL of the pack zip. */
    val url: String,
)

/**
 * Parses the `manifest.json` a CDN (or a local server) serves for the Language Store:
 * {"packs":[{"id":…,"name":…,"nativeName":…,"version":…,"sha256":…,"url":…}]}.
 *
 * Entries without a usable id, digest or URL are dropped rather than half-kept: a pack
 * that could not be verified after download must never be offered for install.
 */
object PackManifestParser {

    fun parse(json: String): List<PackEntry> =
        runCatching {
            MiniJson
                .parse(json)
                .optArray("packs")
                .mapNotNull { value ->
                    val fields = value.asObjectOrNull() ?: return@mapNotNull null
                    PackEntry(
                        id = fields.text("id") ?: return@mapNotNull null,
                        name = fields.text("name").orEmpty(),
                        nativeName = fields.text("nativeName").orEmpty(),
                        version = (fields["version"] as? JsonValue.Num)?.toLong()?.toInt() ?: 0,
                        sha256 = (fields.text("sha256") ?: return@mapNotNull null).lowercase(),
                        url = fields.text("url") ?: return@mapNotNull null,
                    )
                }
        }.getOrDefault(emptyList()).filter { it.id.isNotBlank() && it.sha256.length == 64 && it.url.isNotBlank() }

    private fun Map<String, JsonValue>.text(key: String): String? = (this[key] as? JsonValue.Str)?.value
}
