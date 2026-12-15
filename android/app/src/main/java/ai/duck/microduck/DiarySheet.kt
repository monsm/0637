package ai.duck.microduck

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The duck's diary: today's REAL record, and — when the person configured
 * their own model — the paragraph that model writes from those facts.
 * Without a model the facts stand alone; nothing here is fabricated.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiarySheet(onClose: () -> Unit) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var lines by remember { mutableStateOf(emptyList<String>()) }
    var modelText by remember { mutableStateOf("") }
    var modelError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(true) }
    var archive by remember { mutableStateOf(emptyList<String>()) }
    // The system voice reading the day aloud — the honest stand-in, not the
    // duck's own formant synth. While it speaks the callback drives the same
    // client intent a robot-side chorus writes (POST /mouth), so the beak
    // opens on the duck itself and /state shows it to any client watching.
    // The core keeps the honest overrides: asleep shuts the beak regardless.
    var ttsSpeaking by remember { mutableStateOf(false) }
    val speaker = remember {
        Speaker(context) { speaking ->
            ttsSpeaking = speaking
            postDuckCommand("/mouth", if (speaking) """{"open":1.0}""" else """{"open":0.0}""")
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            // The engine outlives the sheet; a duck that keeps reading the
            // room after the page is gone would be a wrong mouth too.
            speaker.shutdown()
        }
    }
    LaunchedEffect(Unit) {
        val today = java.time.LocalDate.now().toString()
        val cached = withContext(Dispatchers.IO) { DiaryStore.load(context) }
        val cachedToday = cached[today]
        val facts = withContext(Dispatchers.IO) {
            // Today means today: the core's /days today row carries the real
            // increments since midnight. Lifetime metres and the 40-event ring
            // are not a day, and the diary must not call them one.
            val day = fetchDaysBoard()?.today
            val care = fetchCare()
            val lines = buildList {
                if (day != null) {
                    if (day.pets > 0) add(Copy.awayPets(day.pets))
                    if (day.fed > 0) add(Copy.awayFeeds(day.fed))
                    if (day.rolls > 0) add(Copy.diaryRolls(day.rolls))
                    if (day.falls > 0) add(Copy.awayFalls(day.falls))
                    if (day.softLandings > 0) add("${Copy.daysSoftLandings} ×${day.softLandings}")
                    if (day.claps > 0) add(Copy.diaryClaps(day.claps))
                    if (day.whistles > 0) add(Copy.diaryWhistles(day.whistles))
                    if (day.groundPicks > 0) add(Copy.diaryPicks(day.groundPicks))
                    if (day.sitDowns > 0) add(Copy.diarySits(day.sitDowns))
                    if (day.metres >= 0.5) add(Copy.todayMetres(day.metres))
                }
            }
            val summary = buildString {
                append("Today's real facts (the core's /days today row; never lifetime numbers):\n")
                append("pets="); append(day?.pets ?: 0)
                append(" fed="); append(day?.fed ?: 0)
                append(" rolls="); append(day?.rolls ?: 0)
                append(" falls="); append(day?.falls ?: 0)
                append(" soft_landings="); append(day?.softLandings ?: 0)
                append(" claps="); append(day?.claps ?: 0)
                append(" whistles="); append(day?.whistles ?: 0)
                append(" ground_picks="); append(day?.groundPicks ?: 0)
                append(" sit_downs="); append(day?.sitDowns ?: 0)
                append("\nmetres_today="); append("%.1f".format(day?.metres ?: 0.0))
                append(" hunger="); append("%.2f".format(care?.hunger ?: 0.0))
                append(" mood="); append("%.2f".format(care?.mood ?: 0.0))
                append("\nWrite in ")
                append(if (Copy.language == Copy.Language.Chinese) "Chinese." else "English.")
            }
            lines to summary
        }
        lines = facts.first
        archive = cached.entries
            .filter { it.key != today }
            .sortedByDescending { it.key }
            .take(7)
            .map { (day, entry) ->
                Copy.diaryArchiveLine(day, entry.model.ifEmpty {
                    entry.lines.firstOrNull().orEmpty()
                })
            }
        // Keep this day under its date; a model paragraph, once written for
        // the day, is not silently rewritten on every open.
        DiaryStore.save(context, today, facts.first, cachedToday?.model.orEmpty())
        val config = AIStore.load(context)
        if (!cachedToday?.model.isNullOrEmpty()) {
            modelText = cachedToday?.model.orEmpty()
            busy = false
            return@LaunchedEffect
        }
        if (!config.enabled || config.endpoint.isBlank()) {
            busy = false
            return@LaunchedEffect
        }
        val (text, error) = withContext(Dispatchers.IO) {
            AIBrain.writeDiary(config, facts.second)
        }
        // The day's paragraph may only quote the facts it was given.
        val safe = text?.let { ModelGuard.check(it, facts.second) }
        modelText = safe.orEmpty()
        modelError = if (text != null && safe == null) Copy.diaryGuard else error
        busy = false
        if (modelText.isNotEmpty()) {
            DiaryStore.save(context, today, facts.first, modelText)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = CabinetTray,
    ) {
        Column(Modifier.padding(DuckTheme.Space.xl), verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Copy.diary,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = DuckTheme.Type.Title,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("diary-title").duckSheetFirstFocus(),
                )
                val shareText = if (modelText.isNotEmpty()) modelText else lines.joinToString("\n")
                if (shareText.isNotEmpty()) {
                    ButtonChip(
                        if (ttsSpeaking) Copy.stopSpeaking else Copy.speak,
                        "diary-speak",
                    ) {
                        if (ttsSpeaking) {
                            speaker.stop()
                        } else {
                            // Copy.language is Compose state: read it here, on
                            // the main thread, and hand the locale down.
                            val locale = if (Copy.language == Copy.Language.Chinese) {
                                java.util.Locale.SIMPLIFIED_CHINESE
                            } else {
                                java.util.Locale.US
                            }
                            speaker.speak(shareText, locale)
                        }
                    }
                    ButtonChip(Copy.share, "diary-share") {
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, shareText)
                        context.startActivity(Intent.createChooser(send, Copy.diary))
                    }
                }
                CloseChip("diary-close", onClose)
            }
            Text(
                Copy.diaryFactsTitle,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = DuckTheme.Type.Caption,
                fontWeight = FontWeight.SemiBold,
            )
            if (lines.isEmpty()) {
                DuckEmptyState(
                    title = Copy.diaryEmpty,
                    actionTitle = Copy.emptyPlayAction,
                    onAction = onClose,
                    testTag = "diary-empty",
                )
            } else {
                LazyColumn(Modifier.heightIn(min = 120.dp, max = 260.dp)) {
                    items(lines) { line ->
                        Text(
                            "· $line",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = DuckTheme.Type.Label,
                            modifier = Modifier.padding(vertical = DuckTheme.Space.xxs),
                        )
                    }
                }
            }
            Text(
                Copy.diaryModelTitle,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = DuckTheme.Type.Caption,
                fontWeight = FontWeight.SemiBold,
            )
            when {
                busy -> Text(Copy.diaryBusy, color = Color.White.copy(alpha = 0.6f), fontSize = DuckTheme.Type.Caption)
                modelText.isNotEmpty() -> Text(
                    modelText,
                    color = Color.White,
                    fontSize = DuckTheme.Type.Label,
                    modifier = Modifier.testTag("diary-model-text"),
                )
                modelError != null -> Text(
                    modelError.orEmpty(),
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = DuckTheme.Type.Caption,
                )
                else -> Text(
                    Copy.diaryNeedModel,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = DuckTheme.Type.Caption,
                )
            }
            if (archive.isNotEmpty()) {
                Text(
                    Copy.diaryArchive,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = DuckTheme.Type.Caption,
                    fontWeight = FontWeight.SemiBold,
                )
                archive.forEachIndexed { index, line ->
                    Text(
                        line,
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = DuckTheme.Type.Caption,
                        modifier = Modifier.testTag("diary-archive-$index"),
                    )
                }
            }
            Text(
                Copy.speakNote,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = DuckTheme.Type.Caption,
            )
        }
    }
}

/** One day's diary, kept under its date. */
internal data class DiaryEntry(
    val day: String,
    val lines: List<String>,
    val model: String,
)

/**
 * The diary archive: one entry per calendar day, capped at 30 days. The
 * facts are the core's /days today row; the model paragraph is written once
 * for its day and cached, so reopening the page does not rewrite yesterday.
 */
internal object DiaryStore {
    private const val PREFS = "duck"
    private const val KEY = "duck_diary_v1"

    fun load(context: Context): Map<String, DiaryEntry> = try {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyMap()
        val json = JSONObject(raw)
        buildMap {
            for (day in json.keys()) {
                val item = json.optJSONObject(day) ?: continue
                val array = item.optJSONArray("lines")
                val lines = if (array == null) emptyList() else {
                    (0 until array.length()).mapNotNull { index ->
                        array.optString(index, "").ifBlank { null }
                    }
                }
                put(day, DiaryEntry(day, lines, item.optString("model", "")))
            }
        }
    } catch (_: Throwable) {
        emptyMap()
    }

    fun save(context: Context, day: String, lines: List<String>, model: String) {
        val current = load(context).toMutableMap()
        current[day] = DiaryEntry(day, lines, model)
        val kept = current.entries.sortedByDescending { it.key }.take(30)
        val json = JSONObject()
        for (entry in kept) {
            json.put(
                entry.key,
                JSONObject()
                    .put("lines", org.json.JSONArray(entry.value.lines))
                    .put("model", entry.value.model),
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, json.toString()).apply()
    }
}
