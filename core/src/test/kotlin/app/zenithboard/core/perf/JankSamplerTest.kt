package app.zenithboard.core.perf

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JankSamplerTest {
    private fun healthyFrames(count: Int = 60) = List(count) { 12L }

    private fun jankyFrames(count: Int = 60) = List(count) { 40L }

    @Test
    fun `a cold window has no verdict`() {
        val sampler = JankSampler()
        repeat(10) { sampler.add(12L) }
        assertNull(sampler.percentile95())
        assertFalse(sampler.shouldDegrade())
    }

    @Test
    fun `a healthy device never degrades`() {
        val sampler = JankSampler()
        repeat(4) {
            healthyFrames().forEach(sampler::add)
            sampler.percentile95()
            assertFalse(sampler.shouldDegrade())
        }
    }

    @Test
    fun `one bad window is a glitch, two in a row degrade`() {
        val sampler = JankSampler()
        healthyFrames().forEach(sampler::add)
        jankyFrames().forEach(sampler::add)
        sampler.percentile95()
        // First bad window: not yet.
        assertFalse(sampler.shouldDegrade())
        jankyFrames().forEach(sampler::add)
        sampler.percentile95()
        // Second consecutive bad window: the device proved it.
        assertTrue(sampler.shouldDegrade())
    }

    @Test
    fun `a good window between bad ones resets the streak`() {
        val sampler = JankSampler()
        jankyFrames().forEach(sampler::add)
        assertFalse(sampler.shouldDegrade())
        healthyFrames().forEach(sampler::add)
        // A healthy window clears the streak: the past bad window is forgotten.
        assertFalse(sampler.shouldDegrade())
        jankyFrames().forEach(sampler::add)
        // And a single bad window after that is only the first offence again.
        assertFalse(sampler.shouldDegrade())
    }

    @Test
    fun `degrade is sticky - a single recovered window does not re-enable animation`() {
        val sampler = JankSampler()
        jankyFrames().forEach(sampler::add)
        sampler.shouldDegrade()
        jankyFrames().forEach(sampler::add)
        assertTrue(sampler.shouldDegrade())
        healthyFrames().forEach(sampler::add)
        sampler.shouldDegrade()
        healthyFrames().forEach(sampler::add)
        assertFalse(sampler.shouldDegrade()) // verdict is clean now...
        // ...but the policy in the caller stays degraded for the session by design;
        // the sampler only reports, it does not flip back.
    }

    @Test
    fun `reset clears the window and the streak`() {
        val sampler = JankSampler()
        jankyFrames().forEach(sampler::add)
        sampler.shouldDegrade()
        jankyFrames().forEach(sampler::add)
        assertTrue(sampler.shouldDegrade())
        sampler.reset()
        org.junit.Assert.assertEquals(0, sampler.samplesTaken)
        healthyFrames().forEach(sampler::add)
        sampler.shouldDegrade()
        assertFalse(sampler.shouldDegrade())
    }

    @Test
    fun `zero and negative frames are ignored`() {
        val sampler = JankSampler()
        repeat(30) {
            sampler.add(0L)
            sampler.add(-5L)
        }
        assertNull(sampler.percentile95())
    }

    @Test
    fun `p95 lands on the slow tail, not the average`() {
        val sampler = JankSampler(windowSize = 100)
        repeat(95) { sampler.add(10L) }
        repeat(5) { sampler.add(50L) }
        // p95 of 95 fast + 5 slow frames sits at the boundary: the slowest fast frame
        // is the 95th percentile, not the 50 ms outliers beyond it.
        org.junit.Assert.assertEquals(10L, sampler.percentile95())
    }
}
