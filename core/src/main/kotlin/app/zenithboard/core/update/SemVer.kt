package app.zenithboard.core.update

/**
 * Just the three numbers a release tag carries; anything after them (a build suffix such
 * as "-rc1") is ignored. Used to compare the running version against the latest GitHub
 * release without pulling in a versioning library.
 */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int =
        compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch)

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val VERSION = Regex("v?(\\d+)\\.(\\d+)(?:\\.(\\d+))?")

        /** Parses "v2.0.0", "2.1", "v2.0.0-rc1"; null when the tag carries no version. */
        fun parse(tag: String?): SemVer? =
            tag?.let { VERSION.find(it.trim()) }?.let { match ->
                SemVer(
                    major = match.groupValues[1].toInt(),
                    minor = match.groupValues[2].toInt(),
                    patch = match.groupValues[3].ifEmpty { "0" }.toInt(),
                )
            }
    }
}
