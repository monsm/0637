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

    /** Record today for any newly earned badge; existing dates never move.
     *
     * The first observation only establishes a baseline of badges that were
     * already earned: those stay undated (their true day predates this
     * build). Only a badge that crosses after that baseline gets today. */
    fun record(context: Context, earnedIDs: List<String>) {
        if (earnedIDs.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seenKey = KEY + "_seen"
        val seenRaw = prefs.getString(seenKey, null)
        if (seenRaw == null) {
            prefs.edit()
                .putString(seenKey, org.json.JSONArray(earnedIDs).toString())
                .apply()
            return
        }
        val seen = try {
            val array = org.json.JSONArray(seenRaw)
            (0 until array.length()).mapNotNull { array.optString(it, "").ifBlank { null } }.toMutableSet()
        } catch (_: Throwable) {
            mutableSetOf()
        }
        val current = load(context).toMutableMap()
        val today = LocalDate.now().toString()
        var changed = false
        for (id in earnedIDs) {
            if (current[id] == null && id !in seen) {
                current[id] = today
                changed = true
            }
            seen.add(id)
        }
        val editor = prefs.edit()
            .putString(seenKey, org.json.JSONArray(seen.toList()).toString())
        if (changed) {
            val json = JSONObject()
            current.forEach { (id, date) -> json.put(id, date) }
            editor.putString(KEY, json.toString())
        }
        editor.apply()
    }
}
