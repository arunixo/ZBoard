package app.zenithboard.core.predict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageModelTest {

    @Test
    fun ngramModelNormalisesCountsIntoProbabilities() {
        val model = NgramLanguageModel(NgramModel(listOf("good" to "night", "good" to "day", "good" to "day")))

        val top = model.topNext(listOf("good"), 5)

        assertEquals(listOf("day", "night"), top.map { it.token })
        assertEquals(2.0 / 3.0, top[0].score, 1e-9)
        assertEquals(0.0, model.probability(listOf("good"), "morning"), 1e-9)
        assertEquals(0.0, model.probability(emptyList(), "morning"), 1e-9)
    }

    @Test
    fun unavailableNeuralBackendLeavesNgramRankingUntouched() {
        val ngrams = NgramModel(listOf("good" to "night", "good" to "morning"))
        val neural = NeuralLanguageModel(UnavailableBackend())
        val engine = PredictionEngine(TrieDictionary(), ngrams, neural)

        val prediction = engine.nextTokenPrediction(listOf("good"), 3)

        assertFalse(neural.isAvailable)
        assertEquals(listOf("morning", "night"), prediction.map { it.token })
    }

    @Test
    fun neuralScoresAreBlendedWithTheNgramTable() {
        val ngrams = NgramModel(listOf("good" to "night", "good" to "morning"))
        val backend = ReadyBackend(mapOf("good" to listOf("night", "evening")))
        val engine = PredictionEngine(TrieDictionary(), ngrams, NeuralLanguageModel(backend))

        val prediction = engine.nextTokenPrediction(listOf("good"), 3)

        // "night" is scored by both models, so it outranks "morning" (n-gram only) and
        // "evening" (neural only).
        assertEquals(listOf("night", "morning", "evening"), prediction.map { it.token })
        assertTrue(prediction[0].score > prediction[1].score)
        assertTrue(prediction[1].score > prediction[2].score)
    }

    @Test
    fun engineSuggestsNextWordsBetweenWords() {
        val ngrams = NgramModel.withDefaultSeeds()
        val engine = PredictionEngine(TrieDictionary(), ngrams)

        val suggestions = engine.suggest("", listOf("Good"), 3)

        assertEquals(3, suggestions.size)
        assertTrue("morning" in suggestions)
    }

    @Test
    fun sessionObservationsAreForgottenWhileSeedsStay() {
        val ngrams = NgramModel.withDefaultSeeds()
        ngrams.observe("zenith", "rocks")

        assertEquals(1, ngrams.association("zenith", "rocks"))
        // Exactly the two session tokens are new: "zenith" and "rocks" are not among the seeds.
        assertEquals(2, ngrams.vocabularySize() - NgramModel.withDefaultSeeds().vocabularySize())

        ngrams.clear()

        assertEquals(0, ngrams.association("zenith", "rocks"))
        assertTrue(ngrams.successors("zenith").isEmpty())
        assertEquals(1, ngrams.association("good", "morning"))
    }

    @Test
    fun zeroLimitYieldsNothing() {
        val model = NgramLanguageModel(NgramModel(listOf("good" to "night")))

        assertTrue(model.topNext(listOf("good"), 0).isEmpty())
        assertTrue(NgramLanguageModel(NgramModel()).topNext(listOf("good"), 1).isEmpty())
    }

    private class UnavailableBackend : NeuralBackend {
        override val isReady = false
        override fun propose(context: List<String>, limit: Int): List<String> = emptyList()
        override fun score(context: List<String>, candidates: List<String>): DoubleArray = DoubleArray(0)
    }

    /** Scores every proposed token as 0.9 so the blend is predictable in the assertion. */
    private class ReadyBackend(private val proposals: Map<String, List<String>>) : NeuralBackend {
        override val isReady = true
        override fun propose(context: List<String>, limit: Int): List<String> =
            proposals[context.lastOrNull()].orEmpty().take(limit)

        override fun score(context: List<String>, candidates: List<String>): DoubleArray =
            DoubleArray(candidates.size) { 0.9 }
    }
}
