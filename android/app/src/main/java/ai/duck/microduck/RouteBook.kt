package ai.duck.microduck

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** A finished walk, remembered in body-frame waypoints the duck really ran. */
internal data class RouteCard(
    val id: String,
    val day: String,
    val points: List<List<Double>>,
    /** The real metres this walk added (life.metres delta). */
    val metres: Double = 0.0,
    /** The real falls during this walk (life.falls delta). */
    val falls: Int = 0,
)

/**
 * The postcard shelf's remembered walks. The core publishes the accepted
 * waypoints while a route is active; the shell captures them the moment it
 * finishes, and "walk it again" posts exactly those points through /path.
 * Nothing here invents a route — a stored card is a route the duck took.
 */
internal object RouteBook {
    private const val PREFS = "duck"
    private const val KEY = "duck_routes_v1"
    private const val MAX = 10

    fun load(context: Context): List<RouteCard> = try {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val points = item.optJSONArray("points")?.let { pa ->
                (0 until pa.length()).mapNotNull { j ->
                    val pair = pa.optJSONArray(j) ?: return@mapNotNull null
                    listOf(pair.optDouble(0, 0.0), pair.optDouble(1, 0.0))
                }
            } ?: emptyList()
            if (points.size < 2) null
            else RouteCard(
                item.optString("id", ""),
                item.optString("day", ""),
                points,
                metres = item.optDouble("metres", 0.0),
                falls = item.optInt("falls", 0),
            )
        }
    } catch (_: Throwable) {
        emptyList()
    }

    fun add(
        context: Context,
        points: List<List<Double>>,
        metres: Double = 0.0,
        falls: Int = 0,
    ) {
        if (points.size < 2) return
        val card = RouteCard(
            id = System.currentTimeMillis().toString(36),
            day = LocalDate.now().toString(),
            points = points.takeLast(64),
            metres = metres.coerceAtLeast(0.0),
            falls = falls.coerceAtLeast(0),
        )
        val next = (listOf(card) + load(context)).take(MAX)
        save(context, next)
    }

    fun remove(context: Context, id: String) {
        save(context, load(context).filterNot { it.id == id })
    }

    private fun save(context: Context, cards: List<RouteCard>) {
        val array = JSONArray()
        cards.forEach { card ->
            array.put(
                JSONObject()
                    .put("id", card.id)
                    .put("day", card.day)
                    .put("points", JSONArray().apply {
                        card.points.forEach { pair ->
                            put(JSONArray(listOf(pair[0], pair[1])))
                        }
                    })
                    .put("metres", card.metres)
                    .put("falls", card.falls),
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, array.toString()).apply()
    }
}