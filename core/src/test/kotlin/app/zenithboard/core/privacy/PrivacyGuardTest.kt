package app.zenithboard.core.privacy

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyGuardTest {

    @After
    fun detachSink() {
        PrivacyGuard.sink = null
    }

    @Test
    fun withoutASinkLoggingIsANoOp() {
        // Must not throw, and must not print anything anywhere.
        PrivacyGuard.log("test", "message nobody will read")
    }

    @Test
    fun sinkOnlyEverSeesSanitizedMessages() {
        val seen = ArrayList<String>()
        PrivacyGuard.sink = { _, message -> seen += message }

        PrivacyGuard.log("voice", "failed for someone@example.com at 10.0.0.5")
        PrivacyGuard.logThrowable(
            "voice",
            "start",
            IllegalStateException("token d4f5a6b7c8d9e0f1a2b3c4d5"),
        )

        assertEquals(2, seen.size)
        assertEquals("failed for ${DataSanitizer.REDACTED_CONTACT} at ${DataSanitizer.REDACTED_NETWORK}", seen[0])
        assertTrue(seen[1].startsWith("start: IllegalStateException: token ${DataSanitizer.REDACTED_TOKEN}"))
    }

    @Test
    fun describeReportsShapeOnly() {
        assertEquals("len=6", PrivacyGuard.describe("secret"))
        assertEquals("len=0", PrivacyGuard.describe(""))
        assertEquals("none", PrivacyGuard.describe(null))
    }

    @Test
    fun analyticsIsDroppedInLocalOnlyMode() {
        val forwarded = ArrayList<AnalyticsEvent>()
        val gate = AnalyticsGate(localOnly = { true }, transport = { event, _ -> forwarded += event })

        gate.track(AnalyticsEvent.VOICE_STARTED)
        gate.track(AnalyticsEvent.VOICE_COMPLETED, mapOf(AnalyticsDimension.DURATION_MS to 1200L))

        assertTrue(forwarded.isEmpty())
    }

    @Test
    fun analyticsForwardsEnumEventsAndNumericDimensionsOnly() {
        var capturedEvent: AnalyticsEvent? = null
        var capturedDimensions: Map<AnalyticsDimension, Long>? = null
        val gate = AnalyticsGate(
            localOnly = { false },
            transport = { event, dimensions ->
                capturedEvent = event
                capturedDimensions = dimensions
            },
        )

        gate.track(
            AnalyticsEvent.SUGGESTION_ACCEPTED,
            mapOf(AnalyticsDimension.KIND to 2L, AnalyticsDimension.COUNT to 1L),
        )

        assertEquals(AnalyticsEvent.SUGGESTION_ACCEPTED, capturedEvent)
        assertEquals(mapOf(AnalyticsDimension.KIND to 2L, AnalyticsDimension.COUNT to 1L), capturedDimensions)
    }

    @Test
    fun sanitizerDescribeCarriesNoCharactersOfTheContent() {
        val description = DataSanitizer.describe("abc")

        assertEquals(PrivacyGuard.describe("abc"), description)
        assertFalse(description.contains("abc"))
    }
}
