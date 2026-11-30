package ai.duck.microduck

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The seven official lamp colours map to distinct, non-transparent tones. */
class StageLedTest {
    @Test
    fun `every official colour maps to a visible tone`() {
        for (name in listOf("white", "red", "green", "blue", "yellow", "cyan", "magenta")) {
            assertNotEquals("$name is not transparent", Color.Transparent, ledTone(name))
        }
    }

    @Test
    fun `off and unknown are transparent`() {
        assertEquals(Color.Transparent, ledTone(null))
        assertEquals(Color.Transparent, ledTone("off"))
        assertEquals(Color.Transparent, ledTone("ultraviolet"))
    }

    @Test
    fun `distinct names keep distinct tones`() {
        assertNotEquals(ledTone("red"), ledTone("blue"))
        assertNotEquals(ledTone("green"), ledTone("yellow"))
    }
}
