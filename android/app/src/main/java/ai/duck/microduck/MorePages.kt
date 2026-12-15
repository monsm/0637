package ai.duck.microduck

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * The three destination pages the IA reorder added (boss ruling 2026-11-16):
 * the drawer keeps four groups x four rows, and the rows that used to cram
 * the duck group and the instrument wall move into these pages. Each page
 * carries at most six controls - the boss's cap - and the grouping lives in
 * contracts/features.yaml, the single source of truth.
 */

@Composable
private fun PageHeader(title: String, closeTag: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = DuckTheme.Type.Title,
            modifier = Modifier.weight(1f).testTag("$closeTag-title").duckSheetFirstFocus(),
        )
        CloseChip(closeTag, onClose)
    }
}

/** One row: title, optional note, optional state word, 48 dp tall. */
@Composable
private fun ControlRow(
    title: String,
    note: String? = null,
    state: String? = null,
    tag: String,
    onTap: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(DuckTheme.Radius.thumb))
            .clickable { onTap() }
            .padding(horizontal = DuckTheme.Space.md)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = DuckTheme.Type.Body, fontWeight = FontWeight.Medium)
            if (note != null) {
                Text(
                    note,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = DuckTheme.Type.Caption,
                    maxLines = if (duckLargeText()) 4 else 2,
                )
            }
        }
        if (state != null) {
            Text(
                state,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = DuckTheme.Type.Caption,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** One A/B load, shared by the row and its stacked large-type form. */
private fun loadBranchB(folder: String, context: Context, scope: CoroutineScope) {
    scope.launch {
        val verdict = loadPolicyOnBranchB(folder)
        android.widget.Toast.makeText(
            context,
            verdict ?: Copy.abLoaded,
            if (verdict == null) android.widget.Toast.LENGTH_SHORT
            else android.widget.Toast.LENGTH_LONG,
        ).show()
    }
}

/**
 * Push & compare: drop the last B, checkpoint, fork B, watch B, shove B,
 * watch the trunk
 * again — the sequence iOS pushCompare runs, for the same reason. The shove
 * is not a global intent (ffi.rs apply_intent's global list has Mode, Fork,
 * DropBranch, SelectBranch and friends but not Push), so it lands on the duck
 * `core.selected` names, the trunk by default: a bare push after a fork is a
 * shove of the duck on screen while the new fork sits untouched, and the old
 * "B got the push" toast was false on both counts. Each post waits for the
 * core's own answer before the next is sent; the intent queue drains in
 * order, but parallel HTTP requests reach it in any order. A refused fork or
 * select stops the chain (there is no B to shove), and the toast says what
 * happened: a refusal is the core's own words, a delivered shove gets the
 * switch-branches line. The trunk is re-selected afterwards so the screen
 * keeps watching the duck it watched — the comparison is in /branches.
 */
private fun pushCompare(context: Context, scope: CoroutineScope) {
    scope.launch {
        try {
            val forkVerdict = withContext(Dispatchers.IO) {
                // The last "branch-b" goes first: /branch/select picks the
                // FIRST branch with that label, so without the drop a second
                // press (or one after a Policy A/B load, which uses the same
                // label) would select and shove the older fork, and every
                // press would add another branch until the cap refused it.
                postBranchVerdict("/branch/drop", """{"label":"branch-b"}""")
                postBranchVerdict("/checkpoint", "{}")
                postBranchVerdict("/fork", """{"label":"branch-b"}""")
            }
            val verdict = if (forkVerdict != null) {
                forkVerdict
            } else {
                val selectVerdict = withContext(Dispatchers.IO) {
                    postBranchVerdict("/branch/select", """{"label":"branch-b"}""")
                }
                if (selectVerdict != null) {
                    selectVerdict
                } else {
                    val pushVerdict = withContext(Dispatchers.IO) {
                        postBranchVerdict("/push", """{"vx":0.6,"vy":0.0,"vz":0.0}""")
                    }
                    // Back to the trunk: the screen was watching the duck it is
                    // watching again. An empty label is the core's own trunk.
                    withContext(Dispatchers.IO) {
                        postBranchVerdict("/branch/select", """{"label":""}""")
                    }
                    pushVerdict
                }
            }
            android.widget.Toast.makeText(
                context,
                verdict ?: Copy.pushCompareDone,
                if (verdict == null) android.widget.Toast.LENGTH_SHORT
                else android.widget.Toast.LENGTH_LONG,
            ).show()
        } finally {
            // The sheet can close in the middle of the chain, and the
            // coroutine goes with it: the core would keep watching
            // branch B after the sheet is gone. NonCancellable makes
            // the last post happen even so, which is what iOS gets for
            // free - its chain runs on the controller and is never
            // cancelled.
            withContext(NonCancellable) {
                withContext(Dispatchers.IO) {
                    postBranchVerdict("/branch/select", """{"label":""}""")
                }
            }
        }
    }
}

/**
 * A turn-taking memory game with the duck's own voice: the duck sings a
 * short sequence of its synth sounds (queueSound), the child answers on the
 * same pads in the same order. Each cleared round adds one sound, up to five;
 * a win lets the duck celebrate with its own excited mood. No score, no timer
 * — play, not a test.
 */
private enum class EchoPhase { Idle, Singing, Listening, Won, Lost }

@Composable
private fun EchoGame(core: DuckCore?) {
    val scope = rememberCoroutineScope()
    val hapticView = LocalView.current
    val context = LocalContext.current
    var phase by remember { mutableStateOf(EchoPhase.Idle) }
    var sequence by remember { mutableStateOf(emptyList<String>()) }
    var answer by remember { mutableStateOf(0) }
    val pads = listOf("chirp", "coo", "peck", "inquire")

    fun play(tag: String) {
        core?.queueSound(tag)
    }
    fun sing(seq: List<String>) {
        phase = EchoPhase.Singing
        scope.launch {
            for (tag in seq) {
                play(tag)
                delay(550)
            }
            answer = 0
            phase = EchoPhase.Listening
        }
    }
    fun tap(tag: String) {
        if (phase != EchoPhase.Listening || answer >= sequence.size) return
        play(tag)
        if (tag != sequence[answer]) {
            phase = EchoPhase.Lost
            DuckHaptics.error(hapticView)
            play("alarm")
            return
        }
        answer += 1
        if (answer < sequence.size) return
        if (sequence.size >= 5) {
            phase = EchoPhase.Won
            DuckHaptics.success(hapticView)
            core?.skill("excited")
            GameBook.recordBest(context, "echo", sequence.size)
        } else {
            sequence = sequence + pads.random()
            sing(sequence)
        }
    }
    val status = when (phase) {
        EchoPhase.Idle -> Copy.echoStart
        EchoPhase.Singing -> "…"
        EchoPhase.Listening -> Copy.echoRound(sequence.size)
        EchoPhase.Won -> Copy.echoWon
        EchoPhase.Lost -> Copy.echoAgain
    }
    val best = GameBook.best(context, "echo")
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                Copy.echoTitle,
                color = Color.White,
                fontSize = DuckTheme.Type.Label,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                status,
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
                // TalkBack says whose turn it is: the status text is a live
                // region, so every phase change is spoken without a focus move.
                modifier = Modifier
                    .testTag("echo-status")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (best != null) {
                Text(
                    Copy.echoBest(best),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = DuckTheme.Type.Micro,
                    modifier = Modifier.testTag("echo-best"),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            pads.forEach { tag ->
                PathChip(
                    Copy.echoSound(tag),
                    enabled = phase == EchoPhase.Listening,
                    testTag = "echo-pad-$tag",
                ) { tap(tag) }
            }
        }
        PathChip(
            if (sequence.isEmpty()) Copy.echoStart else Copy.echoAgain,
            testTag = "echo-start",
        ) {
            sequence = listOf(pads.random())
            answer = 0
            sing(sequence)
        }
    }
}

/**
 * Rock-paper-scissors with the duck's body: sit is the rock, stand the
 * paper, a kick the scissors. The duck's answer is mixed from its own
 * provenance fingerprint (the bytes its voice seed comes from) and the
 * round, so the same duck plays the same way on the same round and two
 * ducks differ — a personality, not a coin. Nothing is scored or stored.
 */
private enum class RpsMove(val word: () -> String, val skill: String) {
    Rock({ Copy.rpsRock }, "sit"),
    Paper({ Copy.rpsPaper }, "stand"),
    Scissors({ Copy.rpsScissors }, "kick_left"),
    ;

    /** The move this one beats — entries cannot reference each other in
     * the constructor, so the table lives here. */
    val beats: RpsMove
        get() = when (this) {
            Rock -> Scissors
            Paper -> Rock
            Scissors -> Paper
        }
}

@Composable
private fun RpsGame(core: DuckCore?, fingerprint: () -> String) {
    val hapticView = LocalView.current
    val context = LocalContext.current
    var round by remember { mutableStateOf(0) }
    var outcome by remember { mutableStateOf("") }
    var duckWord by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    // This page's own tally: session only, nothing stored.
    var youScore by remember { mutableStateOf(0) }
    var duckScore by remember { mutableStateOf(0) }

    fun throwMove(mine: RpsMove) {
        if (busy) return
        busy = true
        round += 1
        // FNV-1a over the fingerprint, mixed with the round.
        var hash = -3750763034362895579L // 0xcbf29ce484222325
        val bytes = fingerprint().toByteArray(Charsets.UTF_8)
        for (b in bytes) {
            hash = hash xor b.toLong()
            hash *= 0x100000001b3L
        }
        hash = hash xor (round.toLong() * 2_654_435_761L)
        val theirs = RpsMove.entries[(hash.mod(3)).toInt()]
        duckWord = "${Copy.rpsDuckThrew} ${theirs.word()}"
        core?.skill(theirs.skill)
        outcome = when {
            theirs == mine -> {
                DuckHaptics.selection(hapticView)
                Copy.rpsResult("draw")
            }
            mine.beats == theirs -> {
                DuckHaptics.success(hapticView)
                core?.skill("laugh")
                youScore += 1
                GameBook.recordBest(context, "rps", youScore)
                Copy.rpsResult("win")
            }
            else -> {
                DuckHaptics.medium(hapticView)
                duckScore += 1
                Copy.rpsResult("lose")
            }
        }
        busy = false
    }

    val status = if (outcome.isEmpty()) Copy.echoStart else outcome
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                Copy.rpsTitle,
                color = Color.White,
                fontSize = DuckTheme.Type.Label,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                status,
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier
                    .testTag("rps-status")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(
                "${Copy.rpsYou} $youScore · ${Copy.rpsDuck} $duckScore",
                color = DuckTheme.Brass,
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier.testTag("rps-score"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            RpsMove.entries.forEach { move ->
                PathChip(move.word(), enabled = !busy, testTag = "rps-${move.name.lowercase()}") {
                    throwMove(move)
                }
            }
        }
        GameBook.best(context, "rps")?.let { best ->
            Text(
                Copy.rpsBest(best),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = DuckTheme.Type.Micro,
                modifier = Modifier.testTag("rps-best"),
            )
        }
        if (duckWord.isNotEmpty()) {
            Text(
                duckWord,
                color = DuckTheme.Brass,
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier.testTag("rps-duck"),
            )
        }
    }
}

/** 玩一玩: stick mode, A/B, push-and-compare, HUD - four controls. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayMoreSheet(
    core: DuckCore?,
    quests: QuestBoardUi = QuestBoardUi(),
    input: DuckInput,
    micState: MicState = MicState.Off,
    onToggleMic: () -> Unit = {},
    stick: String,
    surfaceIsDirector: Boolean,
    onToggleDirector: () -> Unit,
    onMode: (String) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var abFolder by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = CabinetTray,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DuckTheme.Space.xl)
                .padding(bottom = DuckTheme.Space.xxl),
            verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.md),
        ) {
            PageHeader(Copy.playMore, "play-more-close", onClose)
            // Direction A moved the Director switch off the Live screen onto
            // this page; toggling hands the sheet over to the viewfinder.
            ButtonChip(
                Copy.director,
                testTag = "surface-toggle",
            ) {
                onToggleDirector()
                onClose()
            }
            if (duckLargeText()) {
                Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.xs)) {
                    listOf("drive", "head", "body").forEach { mode ->
                        ButtonChip(
                            Copy.stick(mode),
                            testTag = "play-more-mode-$mode",
                        ) { onMode(mode) }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
                    listOf("drive", "head", "body").forEach { mode ->
                        ButtonChip(
                            Copy.stick(mode),
                            testTag = "play-more-mode-$mode",
                        ) { onMode(mode) }
                    }
                }
            }
            if (duckLargeText()) {
                Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.xs)) {
                    Text(Copy.abTry, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Caption)
                    OutlinedTextField(
                        value = abFolder,
                        onValueChange = { abFolder = it.take(64) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("play-more-ab-folder"),
                    )
                    ButtonChip(Copy.stateOn, "play-more-ab-load") { loadBranchB(abFolder, context, scope) }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Copy.abTry, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Caption)
                    Column(Modifier.weight(1f).padding(horizontal = DuckTheme.Space.sm)) {
                        OutlinedTextField(
                            value = abFolder,
                            onValueChange = { abFolder = it.take(64) },
                            singleLine = true,
                            modifier = Modifier.testTag("play-more-ab-folder"),
                        )
                    }
                    ButtonChip(Copy.stateOn, "play-more-ab-load") { loadBranchB(abFolder, context, scope) }
                }
            }
            if (duckLargeText()) {
                Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.xs)) {
                    ButtonChip(Copy.pushCompare, "play-more-push") { pushCompare(context, scope) }
                    ButtonChip(
                        if (input.hudOn) Copy.stateOn else Copy.hud,
                        "play-more-hud",
                    ) { input.hudOn = !input.hudOn }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
                    ButtonChip(Copy.pushCompare, "play-more-push") { pushCompare(context, scope) }
                    ButtonChip(
                        if (input.hudOn) Copy.stateOn else Copy.hud,
                        "play-more-hud",
                    ) { input.hudOn = !input.hudOn }
                }
            }
            // Auto postcard: the child's own switch, remembered in the app's
            // prefs; the path-completion branch reads it on both ends.
            val autoPrefs = remember(context) {
                context.getSharedPreferences("duck", android.content.Context.MODE_PRIVATE)
            }
            var autoPostcard by remember { mutableStateOf(autoPrefs.getBoolean("auto_postcard", false)) }
            PathChip(
                if (autoPostcard) Copy.stateOn else Copy.autoPostcard,
                testTag = "play-more-auto-postcard",
            ) {
                autoPostcard = !autoPostcard
                autoPrefs.edit().putBoolean("auto_postcard", autoPostcard).apply()
            }
            Text(Copy.abNote, color = Color.White.copy(alpha = 0.55f), fontSize = DuckTheme.Type.Micro)
            if (stick.isNotBlank()) {
                Text(
                    Copy.stick(stick),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = DuckTheme.Type.Micro,
                )
            }
            // Play: the duck sings a short sequence of its own voices and the
            // child answers in the same order — inline, no route case.
            EchoGame(core)
            // Play: rock-paper-scissors with the duck's body — its own
            // sit/stand/kick answers, chosen by its own fingerprint.
            RpsGame(core) { core?.fingerprint().orEmpty() ?: "" }
            KickRally(core, quests)
            MoodCharade(core, quests)
            MoodFreeze(core)
            DidItHappenToday(core)
            SoundSimon(core, quests, micState, onToggleMic)
            ReverseCommand(core)
            PostureMirror(core)
            RedLightGreenLight(core, input, quests)
            FastForwardDay()
            FindIt(core)
            LittleLedger(core)
            WhisperGame(core)
        }
    }
}

/**
 * The intent routes' verdict, read off the JSON body: {"ok":true,…} is null
 * (the core accepted the step), anything else the core's error text.
 * Fixture-tested so the branch chains cannot drift from what the routes
 * answer — a body that is not a verdict is refused, never accepted.
 */
internal fun parseBranchVerdict(text: String): String? = try {
    val json = org.json.JSONObject(text)
    if (json.optBoolean("ok", false)) null
    else json.optString("error", "request failed")
} catch (_: Exception) {
    "request failed"
}

/**
 * One POST that reads the answer: the intent routes return {"ok":true,…} or
 * {"ok":false,"error":…} — null on ok, the error text otherwise. The
 * fire-and-forget postDuckCommand cannot carry a verdict, and both the A/B
 * load and push & compare decide what to tell the person from it.
 */
private fun postBranchVerdict(path: String, body: String, timeoutMillis: Int = 20000): String? {
    return try {
        val connection = java.net.URL("http://127.0.0.1:8765$path")
            .openConnection() as java.net.HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 2000
        connection.readTimeout = timeoutMillis
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use { it.write(body.toByteArray()) }
        val code = connection.responseCode
        val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: ""
        connection.disconnect()
        // Refusals travel as HTTP 200 with {"ok":false}; a bad request is a
        // 400 with the same JSON shape, so the error stream is read too.
        parseBranchVerdict(text)
    } catch (_: Exception) {
        "no local server"
    }
}

/**
 * The whole A/B load on a worker thread. The core's /reload lands on
 * `core.selected` — the trunk by default — so the bare /reload this used to
 * send dressed branch A in the new set and left a fresh unlabeled fork on the
 * old policy, the exact failure iOS's own comment warns about. The sequence
 * is iOS loadPolicyOnBranchB's: drop the last B (every load otherwise adds a
 * branch until the core's cap of eight refuses the next fork), fork a fresh
 * labeled one, select it, and only then reload. The posts are chained, each
 * waiting for the core's answer: parallel HTTP requests reach the core's
 * intent queue in any order, and a reload that lands before its own fork
 * selects nothing. Null means the folder loaded on branch B; otherwise the
 * core's own reason travels to the sheet.
 */
private suspend fun loadPolicyOnBranchB(folder: String): String? {
    // Dropping the old B is fire-and-forget on the iOS side too: the first
    // load has nothing to drop and a failed drop must not abort the new one.
    withContext(Dispatchers.IO) { postBranchVerdict("/branch/drop", """{"label":"branch-b"}""") }
    val forkVerdict = withContext(Dispatchers.IO) {
        postBranchVerdict("/fork", """{"label":"branch-b"}""")
    }
    if (forkVerdict != null) return forkVerdict
    val selectVerdict = withContext(Dispatchers.IO) {
        postBranchVerdict("/branch/select", """{"label":"branch-b"}""")
    }
    if (selectVerdict != null) return selectVerdict
    // Loading a policy set is seconds of ONNX work; the route allows it 30 s.
    return withContext(Dispatchers.IO) {
        postBranchVerdict("/reload", """{"dir":${org.json.JSONObject.quote(folder)}}""", 35000)
    }
}

/**
 * The palm's heartbeat, owned by the process, not by the sheet. iOS's Heart
 * lives on the DuckController and beats from the 50 Hz tick wherever the
 * person happens to be in the app; a sheet-scoped Heart here would go silent
 * the moment 这只鸭子 closes while `duck_heart_on` stays on — a heart that
 * stops because a page closed is not a heart. The single instance is created
 * with an application context (a sheet-scoped one would also leak the
 * Activity's vibrator) and outlives every sheet; the process's own teardown
 * reaps it.
 *
 * Two clocks, as on iOS: a 1 Hz /state poll on IO fills the bpm the row
 * shows (and keeps the reading fresh for the beat), and a 50 ms tick on the
 * main looper hands the last polled bpm to Heart.tick, whose own wall-clock
 * check decides when a beat is due. The tick's rate IS the beat's ceiling:
 * one tick per 1 s poll could deliver at most 60 bpm, so the duck's resting
 * 72 was felt as 60 and its 118 max was clipped with it.
 */
internal object PalmHeart {
    @Volatile private var heart: Heart? = null
    @Volatile private var poll: Job? = null
    /** Whether the heart is on. The poll only reads while it is: a 1 Hz
     *  loopback request for a heart that is switched off is work nobody
     *  asked for. The tick keeps running either way, so the beat resumes
     *  the moment the heart is switched on again. */
    @Volatile private var enabled = false
    /** The last bpm polled; the panel row shows it. 0 before the first read. */
    @Volatile var bpm: Double = 0.0
        private set

    fun instance(context: Context): Heart {
        val existing = heart
        if (existing != null) return existing
        synchronized(this) {
            heart?.let { return it }
            return Heart(context.applicationContext).also { heart = it }
        }
    }

    /** Both loops start once for the process: the first caller starts them,
     *  and they never stop — the toggle outlives the sheet that showed it,
     *  so the loops do too. The scope carries its own SupervisorJob, so it
     *  keeps running after the sheet's composition scope is gone. The poll
     *  rides Dispatchers.IO so its loopback fetch is never on the main
     *  thread (a fetch there throws into fetchCare's catch and the heart
     *  silently never beats — the defect this replaces). The tick rides the
     *  main looper, where Heart's own contract says the palm is felt. A
     *  failed /state read keeps the last reading, the same honesty the
     *  sheets' polls have. */
    /** Whether the heart is on; the poll reads only while it is. */
    fun setEnabled(on: Boolean) {
        enabled = on
    }

    fun start() {
        if (poll != null) return
        synchronized(this) {
            if (poll != null) return
            val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
            poll = scope.launch {
                while (true) {
                    if (enabled) {
                        withContext(Dispatchers.IO) {
                            fetchCare()?.let { bpm = it.heartBpm }
                        }
                    }
                    delay(1000)
                }
            }
            scope.launch(Dispatchers.Main) {
                while (true) {
                    heart?.tick(bpm, System.currentTimeMillis())
                    delay(50)
                }
            }
        }
    }
}

/** 这只鸭子: heart, flashlight, language, compass, collection, teach words
 *  - six, under the cap. Big buttons moved to the tools page together with
 *  iOS (2026-11-19 H2: the panel was at a seven-control reality; the
 *  contract reordered it to six). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DuckPanelSheet(
    flashlightState: Int,
    ledColor: String?,
    onFlashlight: () -> Unit,
    onLanguage: () -> Unit,
    onOpen: (DuckRoute) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val prefs = remember(context) { context.getSharedPreferences("duck", android.content.Context.MODE_PRIVATE) }
    var heartOn by remember { mutableStateOf(prefs.getBoolean("duck_heart_on", false)) }
    // The process owns the heart; the sheet only shows it. bpmState mirrors
    // PalmHeart.bpm into Compose state so the row recomposes when it moves.
    val heart = remember(context) { PalmHeart.instance(context) }
    var bpmState by remember { mutableStateOf(PalmHeart.bpm) }
    LaunchedEffect(heartOn) {
        heart.setEnabled(heartOn)
        // The process-owned poll reads only while the heart is on.
        PalmHeart.setEnabled(heartOn)
        prefs.edit().putBoolean("duck_heart_on", heartOn).apply()
    }
    LaunchedEffect(Unit) {
        // The poll and the tick are the process's; the sheet only mirrors
        // the bpm into Compose state at 5 Hz so the row moves without
        // recomposing the whole sheet. The mirror loop dies with the
        // composition; the poll and beat do not — the toggle outlives the
        // sheet that showed it.
        PalmHeart.start()
        while (true) {
            bpmState = PalmHeart.bpm
            delay(200)
        }
    }
    var compassOn by remember { mutableStateOf(prefs.getBoolean("duck_compass_on", false)) }
    var tiltOn by remember { mutableStateOf(prefs.getBoolean("duck_tilt_on", false)) }
    // The alias page replaces the panel inside the same sheet rather than
    // stacking a second modal: one sheet at a time, and no new route case
    // (the route table is a frozen contract).
    var aliasOpen by remember { mutableStateOf(false) }
    if (aliasOpen) {
        AliasSheet(onClose = { aliasOpen = false })
        return
    }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = CabinetTray,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DuckTheme.Space.xl)
                .padding(bottom = DuckTheme.Space.xxl),
            verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
        ) {
            PageHeader(Copy.thisDuck, "duck-panel-close", onClose)
            ControlRow(
                Copy.heart,
                note = if (heartOn && bpmState > 0) "%.0f bpm".format(bpmState) else Copy.heartRowNote,
                state = if (heartOn) Copy.stateOn else Copy.stateOff,
                tag = "duck-panel-heart",
            ) { heartOn = !heartOn }
            ControlRow(
                Copy.flashlight,
                note = ledColor?.let { Copy.faceColor(it) } ?: Copy.flashlightOff,
                state = if (ledColor != null || flashlightState > 0) Copy.stateOn else Copy.stateOff,
                tag = "duck-panel-flashlight",
            ) { onFlashlight() }
            ControlRow(
                Copy.languageRow,
                note = Copy.language.label,
                tag = "duck-panel-language",
            ) { onLanguage() }
            ControlRow(
                Copy.compass,
                note = Copy.compassNote,
                state = if (compassOn) Copy.stateOn else Copy.stateOff,
                tag = "duck-panel-compass",
            ) {
                compassOn = !compassOn
                prefs.edit().putBoolean("duck_compass_on", compassOn).apply()
            }
            // Tilt-to-look: the same rotation vector the compass uses steers
            // the head, exactly as the iOS gravity mapping does.
            ControlRow(
                Copy.tiltLook,
                note = if (tiltOn) Copy.tiltLookOn else null,
                state = if (tiltOn) Copy.stateOn else Copy.stateOff,
                tag = "duck-panel-tilt",
            ) {
                tiltOn = !tiltOn
                prefs.edit().putBoolean("duck_tilt_on", tiltOn).apply()
            }
            // The collection page: every mood and trick with the duck's own
            // lifetime count and first day. It opens the Dex route, which now
            // draws the core's /collection record.
            ControlRow(
                Copy.collectionTitle,
                note = Copy.dexRowNote,
                tag = "collection-open",
            ) { onOpen(DuckRoute.Dex) }
            // Teach it words: a phrase on this phone, an existing official
            // intent on the duck. The table is local-first and replayed.
            ControlRow(
                Copy.aliasTitle,
                note = Copy.aliasLocalOnly,
                tag = "alias-open",
            ) { aliasOpen = true }
        }
    }
}

/** 工具: parent time, room lamp, backup, ToF, big buttons, days - six
 *  controls, under the cap. Days is the newest (2026-11-19 K3): a local
 *  sheet, the same replacement the duck panel's words page uses, so the
 *  pinned route table does not grow a case. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ToolsSheet(
    input: DuckInput,
    depth: DepthScan?,
    onOpen: (DuckRoute) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var care by remember { mutableStateOf(CareUi()) }
    var tofStrip by remember { mutableStateOf("—") }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    // The manual lamp scale, mirrored into snapshot state from the @Volatile
    // the renderer reads: the row's percentage is what the tap must move.
    // Seeded from the field, so a sheet reopened mid-darkness shows the
    // darkness it is in.
    var lampScale by remember { mutableStateOf(input.ambientScale) }
    // The days board replaces the tools page inside the same sheet rather
    // than stacking a second modal: one sheet at a time, and no new route
    // case (the route table is a frozen contract) — the alias page pattern.
    var daysOpen by remember { mutableStateOf(false) }
    if (daysOpen) {
        DaysSheet(onClose = { daysOpen = false })
        return
    }
    val backupPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            backupStatus = Copy.backupWorking
            Thread {
                val ok = restoreBackup(context, uri)
                scope.launch { backupStatus = if (ok) Copy.backupDone else Copy.backupFailed }
            }.start()
        }
    }
    // Both reads are blocking loopback HTTP calls, and LaunchedEffect runs
    // on the main dispatcher: a fetch there throws NetworkOnMainThreadException,
    // fetchCare's catch swallows it, and the row keeps the stale number
    // forever. Everything rides Dispatchers.IO, the same as the shell's own
    // 1 Hz poll and the fetch beside it.
    LaunchedEffect(Unit) {
        while (true) {
            care = withContext(Dispatchers.IO) { fetchCare() } ?: care
            tofStrip = withContext(Dispatchers.IO) { fetchTofStrip() }
            delay(1000)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = CabinetTray,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DuckTheme.Space.xl)
                .padding(bottom = DuckTheme.Space.xxl),
            verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
        ) {
            PageHeader(Copy.tools, "tools-close", onClose)
            ControlRow(
                Copy.parentTime,
                note = care.parentMinutes?.let { minutes ->
                    val used = (care.parentUsedS / 60.0).toInt()
                    val left = (care.parentLeftS / 60.0).toInt()
                    val base = Copy.parentUsed(minutes, used, left)
                    if (care.asleep && left <= 0) base + " · " + Copy.parentSleepReason
                    else base
                } ?: Copy.parentOff,
                tag = "tools-parent",
            ) {
                val next = when (care.parentMinutes) {
                    null, 0 -> 15
                    15 -> 30
                    30 -> 60
                    else -> 0
                }
                postDuckCommand("/parent", """{"minutes":$next}""")
            }
            ControlRow(
                Copy.roomLamp,
                // The scale is a plain @Volatile the renderer reads per
                // frame, so writing it recomposes nothing. The lamp row's
                // percentage is mirror state updated on tap: a remembered
                // copy of the same value, so the number follows the lamp
                // instead of the last unrelated recomposition. The lux side
                // needs no mirror — the sensor callback already fires
                // whenever the room changes and the row recomposes with it.
                note = if (input.ambientLux >= 0f) "${input.ambientLux.roundToInt()} lx"
                else "${(lampScale * 100).roundToInt()}%",
                tag = "tools-lamp",
            ) {
                if (input.ambientLux < 0f) {
                    val stops = listOf(0.55f, 0.7f, 0.85f, 1.0f, 1.15f)
                    val next = stops[
                        (stops.indexOf(input.ambientScale.coerceIn(0.55f, 1.15f)) + 1) % stops.size,
                    ]
                    input.ambientScale = next
                    lampScale = next
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(DuckTheme.Radius.thumb))
                    .padding(horizontal = DuckTheme.Space.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(Copy.backup, color = Color.White, fontSize = DuckTheme.Type.Body)
                    Text(
                        backupStatus ?: Copy.backupNote,
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = DuckTheme.Type.Micro,
                        maxLines = 2,
                    )
                }
                ButtonChip(Copy.backupExport, "tools-backup-export") {
                    backupStatus = Copy.backupWorking
                    exportBackup(context)
                }
                ButtonChip(Copy.backupImport, "tools-backup-import") {
                    backupPicker.launch(arrayOf("application/json", "text/plain"))
                }
            }
            // The depth sensor rides the existing ToF row, the same line iOS shows:
            // the core's grid when it publishes one, then the one-shot scan's
            // honest note and box count, then "no depth sensor" or "denied".
            // No new control, no fabricated room.
            val depthNote = when {
                tofStrip != "—" -> tofStrip
                depth == null -> "—"
                depth.floorDistance != null -> if (
                    depth.boxes.isEmpty() || DepthStatus.obstaclesWritten == false
                ) {
                    // The scan note is still true when staging failed; the
                    // box count would claim furniture the core never loaded.
                    Copy.depthScanNote
                } else {
                    "${Copy.depthScanNote} · ${depth.boxes.size}"
                }
                depth.sensorPresent && depth.reason == DepthScan.PERMISSION ->
                    Copy.denied
                !depth.sensorPresent && depth.reason == DepthScan.NO_SENSOR ->
                    Copy.depthUnsupported
                else -> "—"
            }
            ControlRow(
                Copy.tof,
                note = depthNote,
                tag = "tools-tof",
            ) {
                scope.launch {
                    tofStrip = withContext(Dispatchers.IO) { fetchTofStrip() }
                }
            }
            // Big buttons lives here now: the duck panel was over the
            // six-control cap, and both phones moved the row together
            // (2026-11-19 H2). The tag keeps its duck-panel name so the
            // ledger anchor and the UI tests do not churn.
            ControlRow(
                Copy.bigButtons,
                note = Copy.bigButtonsNote,
                tag = "duck-panel-big",
            ) { onOpen(DuckRoute.Big) }
            // Days, the sixth control: the parent's board of the duck's real
            // days. A local sheet (no route case), the same replacement the
            // duck panel's words page uses on both phones.
            ControlRow(
                Copy.daysTitle,
                tag = "days-open",
            ) { daysOpen = true }
        }
    }
}
