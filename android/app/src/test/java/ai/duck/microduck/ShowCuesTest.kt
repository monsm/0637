package ai.duck.microduck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The one-duck show: a long idle earns one three-beat routine, and every
 * beat is a verb the duck already has.
 */
class ShowCuesTest {
    @Test
    fun theShowHoldsUntilTheLongIdle() {
        assertFalse(showDue(239.9, enabled = true, done = false))
    }

    @Test
    fun aLongIdleEarnsOneShow() {
        assertTrue(showDue(240.0, enabled = true, done = false))
        assertFalse("a second show needs a new long idle", showDue(300.0, enabled = true, done = true))
    }

    @Test
    fun theSwitchMustBeOn() {
        assertFalse(showDue(300.0, enabled = false, done = false))
    }

    @Test
    fun theBeatsAreTheDucksOwnStandingVerbs() {
        assertEquals(listOf("roulade", "curious", "kick_left"), SHOW_BEATS)
    }

    @Test
    fun thePracticePicksTheLeastUsedOtherSkill() {
        val counts = mapOf(
            "roulade" to 4,
            "curious" to 2,
            "kick_left" to 5,
            "sit" to 3,
            "ground_pick" to 1,
        )
        assertEquals("ground_pick", practiceSkill(counts))
    }

    @Test
    fun thePracticeSkipsShowBeatsAndTiesByName() {
        assertEquals(null, practiceSkill(mapOf("roulade" to 1)))
        assertEquals(
            "coo",
            practiceSkill(mapOf("peck" to 2, "coo" to 2)),
        )
    }

    @Test
    fun anEmptyBookHasNoPractice() {
        assertEquals(null, practiceSkill(emptyMap()))
    }

    @Test
    fun theBellAnswersTheDucksRealState() {
        assertEquals("coo", bellAnswer(asleep = true, hunger = 0.99, mood = 0.9, emotion = "excited"))
        assertEquals("inquire", bellAnswer(asleep = false, hunger = 0.8, mood = 0.9, emotion = ""))
        assertEquals("coo", bellAnswer(asleep = false, hunger = 0.2, mood = -0.5, emotion = ""))
        assertEquals("chirp", bellAnswer(asleep = false, hunger = 0.2, mood = 0.7, emotion = ""))
        assertEquals("peck", bellAnswer(asleep = false, hunger = 0.2, mood = 0.0, emotion = "curious"))
        assertEquals("chirp", bellAnswer(asleep = false, hunger = 0.2, mood = 0.0, emotion = ""))
    }
}
