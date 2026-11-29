package ai.duck.microduck

import android.content.Context
import org.json.JSONObject

/**
 * The games' best results, kept on this phone. The core counts the duck's
 * life, not a game; these are the child's own play achievements — a real
 * round reached or a real win, never a scripted score. An empty game has no
 * best, and no best is invented for it.
 */
internal object GameBook {
    private const val PREFS = "duck"
    private const val KEY = "duck_ibmuskfqxk_j4"

    fun load(context: Context): Map<String, Int> = try {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyMap()
        val json = JSONObject(raw)
        buildMap {
            for (id in json.keys()) {
                val value = json.optInt(id, 0)
                if (value > 0) put(id, value)
            }
        }
    } catch (_: Throwable) {
        emptyMap()
    }

    fun best(context: Context, id: String): Int? = load(context)[id]

    /** Record a real best; a worse replay never lowers it. */
    fun recordBest(context: Context, id: String, value: Int) {
        if (value <= 0) return
        val current = load(context).toMutableMap()
        if ((current[id] ?: 0) >= value) return
        current[id] = value
        val json = JSONObject()
        current.forEach { (key, best) -> json.put(key, best) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, json.toString()).apply()
    }
}