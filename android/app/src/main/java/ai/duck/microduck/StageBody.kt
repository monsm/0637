package ai.duck.microduck

/**
 * Where a touch landed on the duck's body. The duck's box is the middle of
 * the stage (25–75% across, 33–68% down), split into a head band, a belly
 * band and a feet band — the same zones the iOS stage uses.
 */
enum class BodyZone { Outside, HeadLeft, HeadCrown, HeadRight, Belly, Feet }

/** Pure mapping from normalised stage coordinates to a body zone. */
fun bodyZoneAt(x: Float, y: Float): BodyZone {
    if (x < 0.25f || x > 0.75f || y < 0.33f || y > 0.68f) return BodyZone.Outside
    val within = (y - 0.33f) / 0.35f
    return when {
        within < 0.35f -> when {
            x - 0.5f < -0.1f -> BodyZone.HeadLeft
            x - 0.5f > 0.1f -> BodyZone.HeadRight
            else -> BodyZone.HeadCrown
        }
        within > 0.7f -> BodyZone.Feet
        else -> BodyZone.Belly
    }
}
