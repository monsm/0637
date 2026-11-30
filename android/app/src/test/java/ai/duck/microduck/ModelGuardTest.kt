package ai.duck.microduck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelGuardTest {
    private val facts = """{"tick":42,"care":{"hunger":0.2},"metres":3.5}"""

    @Test
    fun `a truthful short answer passes`() {
        assertEquals("The duck walked 3.5 metres.", ModelGuard.check(" The duck walked 3.5 metres. ", facts))
    }

    @Test
    fun `an invented number is rejected`() {
        assertNull(ModelGuard.check("It walked 9 metres.", facts))
    }

    @Test
    fun `a URL is rejected`() {
        assertNull(ModelGuard.check("See https://example.test", facts))
    }

    @Test
    fun `an empty or runaway answer is rejected`() {
        assertNull(ModelGuard.check("   ", facts))
        assertNull(ModelGuard.check("x".repeat(ModelGuard.MAX_CHARS + 1), facts))
    }

    @Test
    fun `a number that only appears inside another number is rejected`() {
        assertNull(ModelGuard.check("you did 3 tricks", """{"bond":0.3,"battery":73}"""))
    }

    @Test
    fun `an exact numeric value passes even with a different trailing zero`() {
        assertEquals("73%", ModelGuard.check("73%", """{"battery":73}"""))
    }
}
