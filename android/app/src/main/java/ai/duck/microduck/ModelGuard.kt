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
        for (match in number.findAll(text)) {
            if (!facts.contains(match.value)) return null
        }
        return text
    }
}
