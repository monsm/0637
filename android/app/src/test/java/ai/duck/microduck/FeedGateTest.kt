package ai.duck.microduck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The feed gate: only a real rise in the core's life.fed counter credits a
 * meal. A refusal (no rise before the timeout), a restore (counter falls) or
 * a first read with no baseline credits nothing.
 */
class FeedGateTest {

    @Test
    fun `an idle gate says idle and never credits`() {
        val (gate, verdict) = FeedGate().poll(fedNow = 9, nowMs = 1_000)
        assertEquals(FeedVerdict.Idle, verdict)
        assertFalse(gate.isArmed)
    }

    @Test
    fun `a rise credits exactly once and clears the gate`() {
        val armed = FeedGate().arm(fedNow = 4, nowMs = 1_000)
        val (waiting, first) = armed.poll(fedNow = 4, nowMs = 2_000)
        assertEquals(FeedVerdict.Waiting, first)
        assertTrue(waiting.isArmed)

        val (cleared, credited) = waiting.poll(fedNow = 5, nowMs = 3_000)
        assertEquals(FeedVerdict.Credited, credited)
        assertFalse(cleared.isArmed)

        // The same rise cannot be credited twice.
        val (_, again) = cleared.poll(fedNow = 5, nowMs = 4_000)
        assertEquals(FeedVerdict.Idle, again)
    }

    @Test
    fun `a feed that never lands is refused after the timeout`() {
        val armed = FeedGate().arm(fedNow = 4, nowMs = 1_000)
        val (still, waiting) = armed.poll(fedNow = 4, nowMs = 5_000)
        assertEquals(FeedVerdict.Waiting, waiting)
        val (cleared, refused) = still.poll(fedNow = 4, nowMs = 7_000)
        assertEquals(FeedVerdict.Refused, refused)
        assertFalse(cleared.isArmed)
    }

    @Test
    fun `a counter that falls is a restore, not a meal`() {
        val armed = FeedGate().arm(fedNow = 7, nowMs = 1_000)
        val (cleared, verdict) = armed.poll(fedNow = 2, nowMs = 2_000)
        assertEquals(FeedVerdict.Refused, verdict)
        assertFalse(cleared.isArmed)
    }

    @Test
    fun `a tap before the first poll establishes the baseline without crediting`() {
        val armed = FeedGate().arm(fedNow = null, nowMs = 1_000)
        val (based, first) = armed.poll(fedNow = 3, nowMs = 1_100)
        assertEquals(FeedVerdict.Waiting, first)
        assertEquals(3, based.armedFed)
        val (_, credited) = based.poll(fedNow = 4, nowMs = 2_000)
        assertEquals(FeedVerdict.Credited, credited)
    }

    @Test
    fun `an arm with a known baseline keeps it`() {
        val armed = FeedGate().arm(fedNow = 11, nowMs = 500)
        assertTrue(armed.isArmed)
        assertEquals(11, armed.armedFed)
    }
}
