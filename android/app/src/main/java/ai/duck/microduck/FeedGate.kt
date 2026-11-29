package ai.duck.microduck

/** What one /state poll says about an armed feed. */
enum class FeedVerdict { Idle, Waiting, Credited, Refused }

/**
 * The truth gate for feeding: a tap only arms the gate, and the meal is
 * credited when the core's own `life.fed` counter rises afterwards.
 *
 * The shells used to record the meal (and a choreography step) before POSTing
 * /feed. The core refuses a peck from a sitting or busy duck and leaves
 * `life.fed` untouched, so the child was told about a meal that never
 * happened. This gate reads only the core's counter; a refusal, a timeout or
 * a restore credits nothing.
 *
 * A tap before the first /state read arms with no baseline; the first poll
 * establishes it without crediting, so an early tap can still feed the duck
 * but is never falsely counted.
 */
data class FeedGate(
    val armed: Boolean = false,
    val armedFed: Int? = null,
    val armedAtMs: Long = 0L,
) {
    val isArmed: Boolean get() = armed

    fun arm(fedNow: Int?, nowMs: Long): FeedGate =
        FeedGate(armed = true, armedFed = fedNow, armedAtMs = nowMs)

    /** Poll the core's counter. Returns the next gate and the verdict. */
    fun poll(
        fedNow: Int,
        nowMs: Long,
        timeoutMs: Long = 6_000L,
    ): Pair<FeedGate, FeedVerdict> {
        if (!armed) return this to FeedVerdict.Idle
        val baseline = armedFed
        if (baseline == null) {
            return copy(armedFed = fedNow) to FeedVerdict.Waiting
        }
        return when {
            fedNow > baseline -> FeedGate() to FeedVerdict.Credited
            fedNow < baseline -> FeedGate() to FeedVerdict.Refused
            nowMs - armedAtMs >= timeoutMs -> FeedGate() to FeedVerdict.Refused
            else -> this to FeedVerdict.Waiting
        }
    }
}
