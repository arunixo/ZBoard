package app.zenithboard.core.gesture

import app.zenithboard.core.predict.TrieDictionary
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Glide-typing decoder v2: scores the traced swipe against every dictionary
 * word of plausible length the way the strong commercial decoders do —
 *
 *  - a hard **start anchor**: the glide must begin at the word's first key, so
 *    a swipe that starts mid-word can never match that word;
 *  - **shape distance**: pointwise distance to the word's centroid polyline,
 *    with the opening third of the path weighted higher because the first
 *    letters decide the word;
 *  - **approach distance**: how close the path passes to the actual key
 *    centres (the polyline can look right while the finger misses the keys);
 *  - **detour penalty**: every key the finger visited that lies far from all
 *    of the word's keys costs score — cuts across unrelated keys lose;
 *  - an end anchor, a length penalty and a frequency bonus on top.
 *
 * The word list is snapshotted once per [TrieDictionary.version] instead of
 * re-walking the trie on every gesture.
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
     * Returns up to [limit] words that best explain [path], best score first
     * (lower is better).
     *
     * Both the path and the ideal polylines are normalised into the unit square
     * of [bounds] and resampled to [SAMPLE_COUNT] points, so the score is
     * independent of keyboard size and swipe speed.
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
        val touched = touchedKeys(sampledPath, keys)
        if (touched.size < 2) return emptyList()

        val centers = keys.mapValues { (_, center) ->
            ((center.x - bounds.left) / bounds.width) to ((center.y - bounds.top) / bounds.height)
        }
        val start = sampledPath.first()
        val end = sampledPath.last()

        val results = ArrayList<Candidate>()
        for (entry in currentWords()) {
            val word = entry.word
            if (word.length !in MIN_WORD_LENGTH..MAX_WORD_LENGTH) continue
            // The glide has to begin at the word's first key — the single
            // strongest signal in swipe typing.
            val firstCenter = centers[word.first()] ?: continue
            val startDistance = euclid(start, firstCenter)
            if (startDistance > START_MAX_DISTANCE) continue
            val wordCenters = ArrayList<Pair<Float, Float>>(word.length)
            var valid = true
            for (c in word) {
                val point = centers[c]
                if (point == null) {
                    valid = false
                    break
                }
                wordCenters.add(point)
            }
            if (!valid) continue
            val ideal = resample(wordCenters, SAMPLE_COUNT)
            val shape = earlyWeightedDistance(sampledPath, ideal)
            val approach = meanNearestKeyDistance(sampledPath, wordCenters)
            val detours = detourCount(touched, centers, wordCenters)
            val endDistance = euclid(end, wordCenters.last())
            val lengthPenalty = abs(word.length - touched.size) * LENGTH_PENALTY
            val frequencyBonus = min(entry.frequency.toDouble(), 1_000_000.0) / 1_000_000.0 * FREQUENCY_WEIGHT
            val score =
                shape +
                    START_WEIGHT * startDistance +
                    END_WEIGHT * endDistance +
                    APPROACH_WEIGHT * approach +
                    detours * DETOUR_WEIGHT +
                    lengthPenalty -
                    frequencyBonus
            results.add(Candidate(word, score))
        }
        return results.sortedBy { it.score }.take(limit)
    }

    /** Snapshot of the dictionary, re-read only when the trie actually changed. */
    private var cachedVersion = -1
    private var cachedWords: List<TrieDictionary.WordCandidate> = emptyList()

    private fun currentWords(): List<TrieDictionary.WordCandidate> {
        val version = dictionary.version()
        if (version != cachedVersion) {
            cachedWords = dictionary.allWords()
            cachedVersion = version
        }
        return cachedWords
    }

    /** Every key the path passed nearest to, i.e. the keys the finger actually visited. */
    private fun touchedKeys(
        sampled: List<Pair<Float, Float>>,
        keys: Map<Char, KeyCenter>,
    ): Set<Char> {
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
        return touched
    }

    /** Visited keys that sit far from every key of the word — the detours. */
    private fun detourCount(
        touched: Set<Char>,
        centers: Map<Char, Pair<Float, Float>>,
        wordCenters: List<Pair<Float, Float>>,
    ): Int {
        var detours = 0
        for (key in touched) {
            val position = centers[key] ?: continue
            val nearest = wordCenters.minOf { euclid(position, it) }
            if (nearest > DETOUR_RADIUS) detours++
        }
        return detours
    }

    private fun euclid(a: Pair<Float, Float>, b: Pair<Float, Float>): Double {
        val dx = (a.first - b.first).toDouble()
        val dy = (a.second - b.second).toDouble()
        return sqrt(dx * dx + dy * dy)
    }

    /** Pointwise distance with the opening third weighted — first letters decide. */
    private fun earlyWeightedDistance(a: List<Pair<Float, Float>>, b: List<Pair<Float, Float>>): Double {
        if (a.isEmpty() || a.size != b.size) return Double.MAX_VALUE
        var sum = 0.0
        var weights = 0.0
        for (i in a.indices) {
            val weight = if (i < EARLY_SAMPLES) EARLY_WEIGHT else 1.0
            sum += weight * euclid(a[i], b[i])
            weights += weight
        }
        return sum / weights
    }

    /** How close the path passes to the word's actual key centres, not the polyline between them. */
    private fun meanNearestKeyDistance(
        samples: List<Pair<Float, Float>>,
        wordCenters: List<Pair<Float, Float>>,
    ): Double {
        if (samples.isEmpty()) return 0.0
        var sum = 0.0
        for (point in samples) {
            var best = Double.MAX_VALUE
            for (center in wordCenters) {
                val distance = euclid(point, center)
                if (distance < best) best = distance
            }
            sum += best
        }
        return sum / samples.size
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

    companion object {
        private const val MIN_PATH_POINTS = 6
        private const val MIN_WORD_LENGTH = 3
        private const val MAX_WORD_LENGTH = 14
        private const val SAMPLE_COUNT = 24
        private const val EARLY_SAMPLES = 8
        private const val EARLY_WEIGHT = 1.6
        // Just under one key pitch (~0.10 normalised): sloppy starts on the edge
        // of the first key pass, an adjacent key or the middle of the word do not.
        private const val START_MAX_DISTANCE = 0.09
        private const val START_WEIGHT = 1.2
        private const val END_WEIGHT = 0.5
        private const val APPROACH_WEIGHT = 0.5
        private const val DETOUR_RADIUS = 0.16
        private const val DETOUR_WEIGHT = 0.05
        private const val LENGTH_PENALTY = 0.02
        private const val FREQUENCY_WEIGHT = 0.07
    }
}
