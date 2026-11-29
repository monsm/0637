package ai.duck.microduck

/**
 * The one-duck show: three real beats at its own props, in the order a child
 * would meet them. Each is a standing verb the duck already has, so a
 * refused beat is simply skipped and the next still runs.
 */
internal val SHOW_BEATS = listOf("roulade", "curious", "kick_left")

/**
 * A show waits for this much derived idle (care-seconds, scaled like the
 * doze clock). Long enough that it is a reward for being left alone.
 */
internal const val SHOW_IDLE_SECONDS = 240.0

/**
 * Whether the show is due: the self-play switch is on, this long idle has
 * not had its show yet, and the duck has really been alone that long.
 */
internal fun showDue(idleS: Double, enabled: Boolean, done: Boolean): Boolean =
    enabled && !done && idleS >= SHOW_IDLE_SECONDS

/**
 * After the show, the duck practises the loaded skill it has run least — the
 * one a child would call its weakest trick. The counts are the core's own
 * lifetime book; the three show beats are excluded so the practice adds a
 * fourth, real move rather than repeating the routine. Ties go by name so the
 * choice is deterministic.
 */
internal fun practiceSkill(
    counts: Map<String, Int>,
    excluding: Collection<String> = SHOW_BEATS,
): String? = counts.entries
    .filter { it.key.isNotBlank() && it.key !in excluding }
    .minWithOrNull(compareBy({ it.value }, { it.key }))
    ?.key

/**
 * The bell answers the duck that is really there: a sleeping duck gets a soft
 * coo, a hungry one its own inquire, a sad one a low coo, a happy or excited
 * one a chirp. Every tag is a core sound word, so the answer is the duck's
 * real synthesis, not a shell-side clip.
 */
internal fun bellAnswer(
    asleep: Boolean,
    hunger: Double,
    mood: Double,
    emotion: String,
): String = when {
    asleep -> "coo"
    hunger >= 0.8 -> "inquire"
    emotion == "sad" || mood < -0.3 -> "coo"
    emotion == "excited" || emotion == "laugh" || mood > 0.6 -> "chirp"
    emotion == "curious" -> "peck"
    else -> "chirp"
}

/** The four bond stages the core's `care.bond` really distinguishes. */
enum class BondStage { Stranger, Warming, Close, Bonded }

fun bondStage(bond: Double): BondStage = when {
    bond >= 0.8 -> BondStage.Bonded
    bond >= 0.5 -> BondStage.Close
    bond >= 0.25 -> BondStage.Warming
    else -> BondStage.Stranger
}

fun bondStageName(stage: BondStage): String = when (stage) {
    BondStage.Stranger -> Copy.bondStageStranger
    BondStage.Warming -> Copy.bondStageWarming
    BondStage.Close -> Copy.bondStageClose
    BondStage.Bonded -> Copy.bondStageBonded
}

/** What the stage really changes in the core (care.rs): mood target and bpm. */
fun bondStageEffect(stage: BondStage): String = when (stage) {
    BondStage.Stranger -> Copy.bondEffectStranger
    BondStage.Warming -> Copy.bondEffectWarming
    BondStage.Close -> Copy.bondEffectClose
    BondStage.Bonded -> Copy.bondEffectBonded
}
