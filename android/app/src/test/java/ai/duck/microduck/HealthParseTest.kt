package ai.duck.microduck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The instrument's why: health reasons, limited_by and the notice. */
class HealthParseTest {
    @Test
    fun `a degraded duck carries its reasons`() {
        val health = parseHealth(
            """{"health":{"verdict":"degraded","reasons":["deadman","stale"]},
               "limited_by":["deadman"],"notice":"warming up"}""",
        )
        assertEquals("degraded", health.verdict)
        assertEquals(listOf("deadman", "stale"), health.reasons)
        assertEquals(listOf("deadman"), health.limitedBy)
        assertEquals("warming up", health.notice)
    }

    @Test
    fun `a healthy duck has no reasons`() {
        val health = parseHealth("""{"health":{"verdict":"healthy","reasons":[]}}""")
        assertEquals("healthy", health.verdict)
        assertTrue(health.reasons.isEmpty())
        assertTrue(health.limitedBy.isEmpty())
    }

    @Test
    fun `garbage is an empty reading, not a crash`() {
        val health = parseHealth("not json")
        assertEquals("", health.verdict)
        assertTrue(health.reasons.isEmpty())
    }
}
