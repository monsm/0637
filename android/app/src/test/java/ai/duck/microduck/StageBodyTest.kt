package ai.duck.microduck

import org.junit.Assert.assertEquals
import org.junit.Test

/** The stage's three body bands are the same on both ends. */
class StageBodyTest {
    @Test
    fun `outside the duck's box is outside`() {
        assertEquals(BodyZone.Outside, bodyZoneAt(0.1f, 0.5f))
        assertEquals(BodyZone.Outside, bodyZoneAt(0.9f, 0.5f))
        assertEquals(BodyZone.Outside, bodyZoneAt(0.5f, 0.2f))
        assertEquals(BodyZone.Outside, bodyZoneAt(0.5f, 0.8f))
    }

    @Test
    fun `the head band splits into crown and sides`() {
        assertEquals(BodyZone.HeadCrown, bodyZoneAt(0.5f, 0.36f))
        assertEquals(BodyZone.HeadLeft, bodyZoneAt(0.32f, 0.36f))
        assertEquals(BodyZone.HeadRight, bodyZoneAt(0.68f, 0.36f))
    }

    @Test
    fun `the middle is the belly and the bottom is the feet`() {
        assertEquals(BodyZone.Belly, bodyZoneAt(0.5f, 0.5f))
        assertEquals(BodyZone.Feet, bodyZoneAt(0.5f, 0.65f))
    }
}
