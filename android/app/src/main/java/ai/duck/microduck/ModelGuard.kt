package ai.duck.microduck

/**
 * The model's answer is accepted only when it stays inside the facts it was
 * given: no URL, no runaway paragraph, and every number in the answer must
 * appear in the facts string. This is the trust boundary between the user's
 * own model and the duck's voice — an invented number is never spoken.
 */
internal object ModelGuard {
    const val MAX_CHARS = 400

    /** The accepted text, or null when the answer must not be shown. */
    fun check(reply: String, facts: String): String? {
        val text = reply.trim()
        if (text.isEmpty() || text.length > MAX_CHARS) return null
        if (text.contains("http://") || text.contains("https://")) return null
        val number = Regex("[0-9]+(?:\\.[0-9]+)?")
        // Compare whole number tokens, not substrings: "3" must not pass
        // because the state happens to contain "0.3" or "73". A value also
        // matches when the same number is written with different trailing
        // zeros (3 == 3.0).
        val factTokens = Regex("[0-9]+(?:\\.[0-9]+)?").findAll(facts)
            .map { it.value }.toSet()
        val factValues = factTokens.mapNotNull { it.toDoubleOrNull() }
        for (match in number.findAll(text)) {
            val token = match.value
            val value = token.toDoubleOrNull()
            val known = factTokens.contains(token) ||
                (value != null && factValues.any { kotlin.math.abs(it - value) < 1e-9 })
            if (!known) return null
        }
        return text
    }
}
