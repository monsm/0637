package ai.duck.microduck

import androidx.compose.runtime.MutableState
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The phone's input mirrors: the flags the two shells read while composing.
 *
 * There is no Robolectric here, so the compose snapshot machinery cannot run
 * in a JVM test: reading a snapshot state goes through the global snapshot,
 * which hands its notifications to the Android main looper. The test
 * therefore looks at the shape of the class instead. A flag the shells read
 * in composition has to be snapshot state, not a plain field.
 */
class DuckInputStateTest {

    @Test
    fun `the HUD toggle is snapshot state, so the flip recomposes`() {
        // The tools chip (MorePages) and the stage overlay (Shell) both read
        // hudOn while composing. A plain @Volatile var would leave the old
        // picture on screen, so the value has to live in a MutableState.
        val fields = DuckInput::class.java.declaredFields
        assertNull("hudOn must not be a plain field", fields.firstOrNull { it.name == "hudOn" })
        val delegate = fields.firstOrNull { it.name.startsWith("hudOn") }
        assertNotNull("the HUD toggle must keep a field of its own", delegate)
        assertTrue(
            "the HUD toggle must be snapshot state",
            MutableState::class.java.isAssignableFrom(delegate!!.type),
        )
    }
}
