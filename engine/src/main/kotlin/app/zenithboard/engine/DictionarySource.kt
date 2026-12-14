package app.zenithboard.engine

import android.content.res.AssetManager
import java.io.File

/** Supplies the bundled word-frequency list that seeds the dictionary. */
interface DictionarySource {
    /** Word paired with its relative frequency; larger means more common. */
    fun words(): List<Pair<String, Int>>
}

/** Reads `word frequency` lines from a bundled asset, one entry per line. */
class AssetDictionarySource(private val assets: AssetManager, private val path: String) : DictionarySource {

    override fun words(): List<Pair<String, Int>> =
        assets.open(path).bufferedReader(Charsets.UTF_8).use { reader ->
            reader.lineSequence().mapNotNull(WordListParser::parseLine).toList()
        }
}

/** Reads the same format from a file on disk — an installed language pack's word list. */
class FileDictionarySource(private val file: File) : DictionarySource {

    override fun words(): List<Pair<String, Int>> =
        if (!file.exists()) {
            emptyList()
        } else {
            file.bufferedReader(Charsets.UTF_8).use { reader ->
                reader.lineSequence().mapNotNull(WordListParser::parseLine).toList()
            }
        }
}

/** Parses the tiny dictionary file format; shared by the asset loader and its tests. */
object WordListParser {

    private const val WORD_GROUP = 1
    private const val FREQUENCY_GROUP = 2
    private val LINE = Regex("""^([^\s#]+)(?:\s+(\d+))?$""")

    /** Returns null for blank lines and `#` comments. */
    fun parseLine(line: String): Pair<String, Int>? {
        val match = LINE.matchEntire(line.trim()) ?: return null
        val word = match.groupValues[WORD_GROUP]
        val frequency = match.groupValues[FREQUENCY_GROUP].toIntOrNull() ?: DEFAULT_FREQUENCY
        return word to frequency
    }

    const val DEFAULT_FREQUENCY = 1
}
