package app.zenithboard.core.gesture

import app.zenithboard.core.predict.TrieDictionary
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Glide-typing decoder: compares the traced swipe path against the centroid
 * polyline of every dictionary word of plausible length and ranks the matches.
 *
 * Pure geometry plus dictionary lookup — no Android dependencies, fully unit
 * testable with synthetic layouts.
 */
class GestureDecoder(private val dictionary: TrieDictionary) {

    /** One sampled point of the user's gesture, in keyboard-local pixel coordinates. */
    data class PathPoint(val x: Float, val y: Float)

    /** Center of one rendered key, same coordinate space as [PathPoint]. */
    data class KeyCenter(val key: Char, val x: Float, val y: Float)

    data class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    data class Candidate(val word: String, val score: Double)

    /**
     * Returns up to [limit] words whose centroid polyline best matches [path].
     *
     * Both the path and the ideal polylines are normalised into the unit square of
     * [bounds] and resampled to [SAMPLE_COUNT] points, so the score is independent
     * of keyboard size and swipe speed.
     */
    fun decode(
        path: List<PathPoint>,
        keys: Map<Char, KeyCenter>,
        bounds: Bounds,
        limit: Int = 5,
    ): List<Candidate> {
        if (path.size < MIN_PATH_POINTS || keys.isEmpty() || limit <= 0) return emptyList()
        if (bounds.width <= 0f || bounds.height <= 0f) return emptyList()

        val normalizedPath = path.map {
            ((it.x - bounds.left) / bounds.width) to ((it.y - bounds.top) / bounds.height)
        }
        val sampledPath = resample(normalizedPath, SAMPLE_COUNT)
        val touchedKeys = countDistinctTouchedKeys(sampledPath, keys)
        if (touchedKeys < 2) return emptyList()

        val centers = keys.mapValues { (_, center) ->
            ((center.x - bounds.left) / bounds.width) to ((center.y - bounds.top) / bounds.height)
        }

        val results = ArrayList<Candidate>()
        for (entry in dictionary.allWords()) {
            val word = entry.word
            if (word.length !in MIN_WORD_LENGTH..MAX_WORD_LENGTH) continue
            val polyline = ArrayList<Pair<Float, Float>>(word.length)
            var valid = true
            for (c in word) {
                val point = centers[c]
                if (point == null) {
                    valid = false
                    break
                }
                polyline.add(point)
            }
            if (!valid) continue
            val ideal = resample(polyline, SAMPLE_COUNT)
            val distance = meanDistance(sampledPath, ideal)
            val lengthPenalty = abs(word.length - touchedKeys) * LENGTH_PENALTY
            val frequencyBonus = min(entry.frequency.toDouble(), 1_000_000.0) / 1_000_000.0 * FREQUENCY_WEIGHT
            results.add(Candidate(word, distance + lengthPenalty - frequencyBonus))
        }
        return results.sortedBy { it.score }.take(limit)
    }

    private fun countDistinctTouchedKeys(
        sampled: List<Pair<Float, Float>>,
        keys: Map<Char, KeyCenter>,
    ): Int {
        val touched = HashSet<Char>()
        for ((x, y) in sampled) {
            var best: Char? = null
            var bestDistance = Float.MAX_VALUE
            for ((key, center) in keys) {
                val dx = center.x - x
                val dy = center.y - y
                val distance = dx * dx + dy * dy
                if (distance < bestDistance) {
                    bestDistance = distance
                    best = key
                }
            }
            if (best != null) touched.add(best)
        }
        return touched.size
    }

    private fun resample(points: List<Pair<Float, Float>>, count: Int): List<Pair<Float, Float>> {
        if (points.isEmpty()) return emptyList()
        if (points.size == 1) return List(count) { points[0] }
        if (count < 2) return listOf(points.last())

        val cumulative = FloatArray(points.size)
        for (i in 1 until points.size) {
            val dx = points[i].first - points[i - 1].first
            val dy = points[i].second - points[i - 1].second
            cumulative[i] = cumulative[i - 1] + sqrt(dx * dx + dy * dy)
        }
        val total = cumulative.last()
        if (total <= 1e-6f) return List(count) { points.last() }

        val out = ArrayList<Pair<Float, Float>>(count)
        var segment = 1
        for (k in 0 until count) {
            val target = total * k / (count - 1)
            while (segment < points.size - 1 && cumulative[segment] < target) segment++
            val segmentStart = cumulative[segment - 1]
            val segmentLength = cumulative[segment] - segmentStart
            val fraction = if (segmentLength <= 1e-6f) 0f else ((target - segmentStart) / segmentLength).coerceIn(0f, 1f)
            val a = points[segment - 1]
            val b = points[segment]
            out.add((a.first + (b.first - a.first) * fraction) to (a.second + (b.second - a.second) * fraction))
        }
        return out
    }

    private fun meanDistance(a: List<Pair<Float, Float>>, b: List<Pair<Float, Float>>): Double {
        if (a.isEmpty() || a.size != b.size) return Double.MAX_VALUE
        var sum = 0.0
        for (i in a.indices) {
            val dx = a[i].first - b[i].first
            val dy = a[i].second - b[i].second
            sum += sqrt(dx * dx + dy * dy)
        }
        return sum / a.size
    }

    companion object {
        private const val MIN_PATH_POINTS = 6
        private const val MIN_WORD_LENGTH = 3
        private const val MAX_WORD_LENGTH = 14
        private const val SAMPLE_COUNT = 24
        private const val LENGTH_PENALTY = 0.02
        private const val FREQUENCY_WEIGHT = 0.03
    }
}
