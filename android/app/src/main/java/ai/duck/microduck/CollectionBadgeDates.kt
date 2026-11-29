package ai.duck.microduck

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate

/**
 * The day each collection badge was first seen earned, kept on this phone.
 * The core counts the moods and tricks but has no concept of a badge; the
 * shell notices the crossing and writes the day it noticed. A badge that was
 * already earned before this build has no date — it stays empty rather than
 * inventing one.
 */
internal object CollectionBadgeDates {
    private const val PREFS = "duck"
    private const val KEY = "duck_collection_badges_v1"

    fun load(context: Context): Map<String, String> = try {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyMap()
        val json = JSONObject(raw)
        buildMap {
            for (id in json.keys()) {
                val date = json.optString(id, "")
                if (date.isNotBlank()) put(id, date)
            }
        }
    } catch (_: Throwable) {
        emptyMap()
    }

    /** Record today for any newly earned badge; existing dates never move. */
    fun record(context: Context, earnedIDs: List<String>) {
        if (earnedIDs.isEmpty()) return
        val current = load(context).toMutableMap()
        val today = LocalDate.now().toString()
        var changed = false
        for (id in earnedIDs) {
            if (current[id] == null) {
                current[id] = today
                changed = true
            }
        }
        if (!changed) return
        val json = JSONObject()
        current.forEach { (id, date) -> json.put(id, date) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, json.toString()).apply()
    }
}
