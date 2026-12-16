package ai.duck.microduck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Fixture tests for the intent-route verdict the branch chains read (A/B
 * load and push & compare).
 *
 * The routes answer {"ok":true,…} or {"ok":false,"error":…}; the chain
 * stops on the first refusal and shows that reason, so a misread verdict
 * would either dress the trunk in the new policy or tell the person the
 * push landed when it did not. These pin the body shapes the core really
 * sends, the same way IntentClientTest pins the GET parsers.
 */
class BranchVerdictTest {

    @Test
    fun `ok true is accepted with no message even when other fields ride along`() {
        assertNull(parseBranchVerdict("""{"ok":true,"label":"branch-b","tick":12}"""))
        assertNull(parseBranchVerdict("""{"ok":true}"""))
    }

    @Test
    fun `a refusal carries the core's own reason`() {
        assertEquals(
            "fork refused: at most 8 branches",
            parseBranchVerdict("""{"ok":false,"error":"fork refused: at most 8 branches"}"""),
        )
        assertEquals(
            "missing dir",
            parseBranchVerdict("""{"ok":false,"error":"missing dir"}"""),
        )
    }

    @Test
    fun `a refusal without an error still reads as refused`() {
        assertEquals("request failed", parseBranchVerdict("""{"ok":false}"""))
    }

    @Test
    fun `a body that is not a verdict is refused, never accepted`() {
        assertEquals("request failed", parseBranchVerdict("not json"))
        assertEquals("request failed", parseBranchVerdict(""))
        assertEquals("request failed", parseBranchVerdict("[]"))
    }
}
