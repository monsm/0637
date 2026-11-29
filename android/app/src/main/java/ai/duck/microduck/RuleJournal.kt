package ai.duck.microduck

import android.content.Context
import org.json.JSONArray
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * The last few blocks that really fired, newest first, kept on this phone.
 * The core publishes only the latest `rule_event`; this gives the editor a
 * short journal instead of a single transient pill. Purely local.
 */
internal object RuleJournal {
    private const val PREFS = "duck"
    private const val KEY = "duck_rule_journal_v1"
    private const val MAX = 10
    private val time = DateTimeFormatter.ofPattern("HH:mm")

    fun load(context: Context): List<String> = try {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            array.optString(index, "").ifBlank { null }
        }
    } catch (_: Throwable) {
        emptyList()
    }

    fun record(context: Context, line: String) {
        val stamped = "${time.format(LocalTime.now())} · $line"
        val next = (listOf(stamped) + load(context)).take(MAX)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, JSONArray(next).toString()).apply()
    }
}