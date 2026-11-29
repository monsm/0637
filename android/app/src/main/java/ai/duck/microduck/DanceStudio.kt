package ai.duck.microduck

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Dance Studio: record what the child actually did and replay the same
 * actions through the shell's existing buttons/intents. No new core path.
 */
data class DanceStep(
    val kind: String,
    val value: String = "",
    val label: String = "",
)

/** A kept dance: a name a child chose, and the real steps it recorded. */
data class SavedDance(
    val id: String,
    val name: String,
    val steps: List<DanceStep>,
)

class DanceStudio(context: Context) {
    private val prefs = context.getSharedPreferences("duck", Context.MODE_PRIVATE)
    private val limit = 12
    var steps = mutableListOf<DanceStep>()
        private set
    var shelf = mutableListOf<SavedDance>()
        private set
    var recording = false
        private set
    var playing = false
        private set
    var activeStep = -1
        private set

    init {
        val raw = prefs.getString("dance_v1", null) ?: "[]"
        try {
            val array = JSONArray(raw)
            for (i in 0 until minOf(array.length(), limit)) {
                val item = array.optJSONObject(i) ?: continue
                steps.add(
                    DanceStep(
                        item.optString("kind", ""),
                        item.optString("value", ""),
                        item.optString("label", ""),
                    )
                )
            }
        } catch (_: Throwable) {
        }
        loadShelf()
    }

    fun toggleRecording(): Boolean {
        if (playing) stop()
        recording = !recording
        if (!recording) save()
        return recording
    }

    fun record(kind: String, value: String = "", label: String = "") {
        if (!recording || playing || steps.size >= limit) return
        steps.add(DanceStep(kind, value, label))
        if (steps.size >= limit) {
            recording = false
            save()
        }
    }

    fun clear() {
        steps.clear()
        recording = false
        activeStep = -1
        prefs.edit().remove("dance_v1").commit()
    }

    fun stop() {
        playing = false
        activeStep = -1
    }

    /** Returns the steps to play; the UI owns the 0.8 s pacing and highlight. */
    fun beginPlay(): List<DanceStep>? {
        if (steps.isEmpty() || playing) return null
        recording = false
        playing = true
        activeStep = -1
        return steps.toList()
    }

    fun finished() {
        playing = false
        activeStep = -1
    }

    private fun save() {
        val array = JSONArray()
        steps.forEach { step ->
            array.put(
                JSONObject()
                    .put("kind", step.kind)
                    .put("value", step.value)
                    .put("label", step.label)
            )
        }
        prefs.edit().putString("dance_v1", array.toString()).commit()
    }

    /** Keep the current steps under a name the child typed. */
    fun keepCurrent(name: String): SavedDance? {
        if (steps.isEmpty()) return null
        val trimmed = name.trim().ifEmpty { Copy.danceUntitled }
        val dance = SavedDance(
            id = System.currentTimeMillis().toString(36) + shelf.size.toString(36),
            name = trimmed,
            steps = steps.toList(),
        )
        shelf.add(0, dance)
        saveShelf()
        return dance
    }

    /** Add an already-decoded dance (from the combined creation shelf). */
    fun importSavedDance(dance: SavedDance) {
        shelf.add(0, dance)
        saveShelf()
    }

    fun loadFromShelf(id: String): Boolean {
        val dance = shelf.firstOrNull { it.id == id } ?: return false
        steps.clear()
        steps.addAll(dance.steps.take(limit))
        recording = false
        activeStep = -1
        save()
        return true
    }

    fun deleteFromShelf(id: String) {
        shelf.removeAll { it.id == id }
        saveShelf()
    }

    /** The dance as the same text another phone can import. */
    fun exportDance(id: String): String? {
        val dance = shelf.firstOrNull { it.id == id } ?: return null
        return JSONObject()
            .put("format", "microduck-dance/1")
            .put("name", dance.name)
            .put("steps", JSONArray().apply {
                dance.steps.forEach { step ->
                    put(JSONObject().put("kind", step.kind).put("value", step.value).put("label", step.label))
                }
            })
            .toString()
    }

    fun importDance(text: String): Boolean {
        return try {
            val json = JSONObject(text)
            if (json.optString("format", "") != "microduck-dance/1") return false
            val array = json.optJSONArray("steps") ?: return false
            val imported = mutableListOf<DanceStep>()
            for (i in 0 until minOf(array.length(), limit)) {
                val item = array.optJSONObject(i) ?: continue
                imported.add(
                    DanceStep(
                        item.optString("kind", ""),
                        item.optString("value", ""),
                        item.optString("label", ""),
                    )
                )
            }
            if (imported.isEmpty()) return false
            shelf.add(
                0,
                SavedDance(
                    id = System.currentTimeMillis().toString(36) + shelf.size.toString(36),
                    name = json.optString("name", "").ifBlank { Copy.danceUntitled },
                    steps = imported,
                ),
            )
            saveShelf()
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun loadShelf() {
        shelf.clear()
        val raw = prefs.getString("dance_shelf_v1", null) ?: return
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val stepArray = item.optJSONArray("steps") ?: continue
                val steps = mutableListOf<DanceStep>()
                for (j in 0 until minOf(stepArray.length(), limit)) {
                    val step = stepArray.optJSONObject(j) ?: continue
                    steps.add(
                        DanceStep(
                            step.optString("kind", ""),
                            step.optString("value", ""),
                            step.optString("label", ""),
                        )
                    )
                }
                shelf.add(
                    SavedDance(
                        item.optString("id", ""),
                        item.optString("name", Copy.danceUntitled),
                        steps,
                    )
                )
            }
        } catch (_: Throwable) {
        }
    }

    private fun saveShelf() {
        val array = JSONArray()
        shelf.forEach { dance ->
            array.put(
                JSONObject()
                    .put("id", dance.id)
                    .put("name", dance.name)
                    .put("steps", JSONArray().apply {
                        dance.steps.forEach { step ->
                            put(JSONObject().put("kind", step.kind).put("value", step.value).put("label", step.label))
                        }
                    })
            )
        }
        prefs.edit().putString("dance_shelf_v1", array.toString()).commit()
    }
}
