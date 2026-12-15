package ai.duck.microduck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Random

/**
 * The five small games (2026-11-25), inline on Play more like Echo and RPS.
 *
 * Each one only asks the duck for verbs it actually has and reads only the
 * fields /state actually publishes: the kicks, the 13 official moods, the
 * today-vs-day_started deltas, and the room-sound classifier's events. No
 * game tallies a score the duck did not earn — the counters are the vet
 * book's own.
 */

/** The 13 official robotd moods the core loads. */
internal val officialMoods = listOf(
    "angry", "curious", "defiant", "devastated", "excited", "impatient",
    "laugh", "mmh", "mock", "no", "sad", "yes", "yes_fast",
)

/** Each mood's official timeline length, from upstream's keyframes. */
internal fun moodDurationMs(name: String): Long = when (name) {
    "angry" -> 2500
    "curious" -> 2900
    "defiant" -> 2100
    "devastated" -> 8500
    "excited" -> 3300
    "impatient" -> 2500
    "laugh" -> 2900
    "mmh" -> 1900
    "mock" -> 2500
    "no" -> 1700
    "sad" -> 7500
    "yes" -> 1400
    "yes_fast" -> 1400
    else -> 2500
}

private fun moodSeed(fingerprint: String, round: Int): Long {
    var hash = -3750763034362895579L // 0xcbf29ce484222325
    for (byte in fingerprint.toByteArray(Charsets.UTF_8)) {
        hash = hash xor byte.toLong()
        hash *= 0x100000001b3L
    }
    return hash xor (round.toLong() * 2_654_435_761L)
}

private fun playingEmotion(state: String?): Boolean = try {
    state != null && JSONObject(state).optJSONObject("emotion") != null
} catch (_: Throwable) {
    false
}

/**
 * Start a verb the core may refuse for a moment — a move still finishing, a
 * mood of its own, the duck's own idle ritual — and retry until it is really
 * taken. A refusal is the core saying "not right now", never the child's
 * answer: no game may turn one into a wrong guess or an unspoken verdict.
 *
 * The window is short and the caller still learns the truth: the round only
 * advances when this answers true.
 */
private suspend fun startWhenFree(core: DuckCore?, name: String, tries: Int = 24): Boolean {
    var started = (core?.skill(name) ?: 0) != 0
    var waited = 0
    while (!started && waited < tries) {
        delay(250L)
        waited += 1
        started = (core?.skill(name) ?: 0) != 0
    }
    return started
}

/** The same retry for the ground pick, which has its own door (0 = started). */
private suspend fun pickWhenFree(core: DuckCore?, tries: Int = 24): Boolean {
    var started = core?.groundPick() == 0
    var waited = 0
    while (!started && waited < tries) {
        delay(250L)
        waited += 1
        started = core?.groundPick() == 0
    }
    return started
}

/** The today-quest a game's real actions move, if any (the core's ids). */
internal fun gameQuestId(game: String): String? = when (game) {
    "kick-rally" -> "skills"
    "mood-charade" -> "moods"
    "sound-simon" -> "clap"
    "red-light" -> "walk"
    else -> null
}

/**
 * The one-line note a game card shows from the real board: the quest's own
 * title and done flag, straight from /state.quests. No board entry -> no
 * note. Pure, so both ends can test it against a canned board.
 */
internal fun gameQuestNote(quests: QuestBoardUi, game: String): String? {
    val quest = quests.quests.firstOrNull { it.id == gameQuestId(game) } ?: return null
    return (if (quest.done) Copy.questNoteDonePrefix else Copy.questNotePrefix) + quest.title
}

/** 左右开弓: alternate feet on the count; each correct tap is a real kick. */
@Composable
fun KickRally(core: DuckCore?, quests: QuestBoardUi = QuestBoardUi()) {
    var step by remember { mutableStateOf(0) }
    var notice by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    // The kick this round is still asking the core for. A reset has to drop
    // it: a kick that takes a moment may land in the NEXT round.
    var kick by remember { mutableStateOf<Job?>(null) }
    val leftTurn = step % 2 == 0
    val status = when {
        step >= 6 -> Copy.rallyDone
        else -> Copy.rallyStep(step + 1) + " · " +
            if (leftTurn) Copy.rallyLeftTurn else Copy.rallyRightTurn
    }
    fun tap(left: Boolean) {
        if (left != leftTurn || step >= 6) {
            notice = Copy.rallyWrong
            return
        }
        // The child's foot is right; the kick itself may wait for the body to
        // be free. The round moves on, and the kick is asked for until taken —
        // a refusal is the duck finishing its last move, not a wrong foot.
        notice = ""
        step += 1
        val verb = if (left) "kick_left" else "kick_right"
        val last = step >= 6
        kick?.cancel()
        kick = scope.launch {
            if (!startWhenFree(core, verb)) {
                // The turn was right; the body never kicked. Say so instead
                // of letting the round look performed.
                notice = Copy.gameMissed
                return@launch
            }
            if (last) startWhenFree(core, "excited")
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                Copy.rallyTitle,
                color = Color.White,
                fontSize = DuckTheme.Type.Label,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (notice.isNotEmpty()) notice else status,
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier
                    .testTag("rally-status")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        gameQuestNote(quests, "kick-rally")?.let {
            Text(
                it,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = DuckTheme.Type.Micro,
                modifier = Modifier.testTag("quest-note-kick-rally"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            PathChip(Copy.rallyLeftTurn, enabled = step < 6, testTag = "rally-left") { tap(true) }
            PathChip(Copy.rallyRightTurn, enabled = step < 6, testTag = "rally-right") { tap(false) }
        }
        PathChip(Copy.rallyGo, testTag = "rally-start") {
            // A reset ends the kick this round is still asking for, or a
            // late one from the last round would land in the new one.
            kick?.cancel(); kick = null
            step = 0; notice = ""
        }
    }
}

/** 情绪哑剧: the duck performs a real mood; the child names it. */
@Composable
fun MoodCharade(core: DuckCore?, quests: QuestBoardUi = QuestBoardUi()) {
    var answer by remember { mutableStateOf("") }
    var choices by remember { mutableStateOf(emptyList<String>()) }
    var phase by remember { mutableStateOf(0) } // 0 idle, 1 performing, 2 guessing, 3 answered
    var outcome by remember { mutableStateOf("") }
    var round by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val fingerprint = core?.fingerprint().orEmpty()

    fun start() {
        round += 1
        val seed = moodSeed(fingerprint, round)
        val index = Math.floorMod(seed, officialMoods.size.toLong()).toInt()
        answer = officialMoods[index]
        val others = officialMoods.filter { it != answer }
        val pick = others.shuffled(Random(seed)).take(3)
        choices = (pick + answer).shuffled(Random(seed xor 0x5DEECE66DL))
        outcome = ""
        phase = 1
        // A duck still finishing its last move is not a wrong guess: wait for
        // a free body instead of reporting charadesWrong, which would be a
        // lie about the child. The round opens only when the core really took
        // the mood; if it never does, the round stays closed rather than
        // claiming an answer that was never given.
        scope.launch {
            var started = (core?.skill(answer) ?: 0) != 0
            var waited = 0
            while (!started && waited < 24) {
                delay(250L)
                waited += 1
                started = (core?.skill(answer) ?: 0) != 0
            }
            if (!started) {
                phase = 0
                return@launch
            }
            // The guess opens when the mood's own timeline ends. The
            // published durations are the honest clock; polling /state would
            // let a slow fetch leave the chips disabled after the smoke
            // already saw idle.
            delay(moodDurationMs(answer) + 300L)
            phase = 2
        }
    }
    fun guess(mood: String) {
        if (phase != 2) return
        val right = mood == answer
        outcome = if (right) Copy.charadesRight else Copy.charadesWrong
        phase = 3
        // The nod is the duck's own verdict and a busy body may refuse it for
        // a moment; ask again until it really plays.
        val verdict = if (right) "yes" else "no"
        scope.launch { startWhenFree(core, verdict) }
    }
    val status = when (phase) {
        1 -> "…"
        2 -> Copy.charadesPrompt
        3 -> outcome
        else -> outcome
    }
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                Copy.charadesTitle,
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
                    .testTag("charade-status")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        gameQuestNote(quests, "mood-charade")?.let {
            Text(
                it,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = DuckTheme.Type.Micro,
                modifier = Modifier.testTag("quest-note-mood-charade"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            choices.take(2).forEach { mood ->
                PathChip(
                    skillLabel(mood),
                    enabled = phase == 2,
                    testTag = "charade-$mood",
                ) { guess(mood) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            choices.drop(2).forEach { mood ->
                PathChip(
                    skillLabel(mood),
                    enabled = phase == 2,
                    testTag = "charade-$mood",
                ) { guess(mood) }
            }
        }
        PathChip(
            Copy.charadeGo,
            enabled = phase == 0 || phase == 3,
            testTag = "charade-start",
        ) { start() }
    }
}

/** 表情木头人: the duck calls the round with its own timelines. */
@Composable
fun MoodFreeze(core: DuckCore?) {
    val sequence = listOf("excited", "angry", "excited", "yes")
    var playing by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun start() {
        if (playing) return
        playing = true
        scope.launch {
            // The round clock is each mood's own timeline length (excited
            // 3.3 s, angry 2.5 s, yes 1.7 s) plus a breath. Polling /state
            // would let a slow fetch skip a mood and let other games'
            // emotions bleed in; the published durations are the honest
            // schedule.
            for (mood in sequence) {
                banner = if (mood == "excited") Copy.freezeMove else Copy.freezeStop
                // Each mood really plays before its clock runs: the banner
                // must not call a round the duck never performed.
                if (!startWhenFree(core, mood)) {
                    banner = Copy.gameMissed
                    delay(800)
                    continue
                }
                delay(
                    when (mood) {
                        "excited" -> 3600
                        "angry" -> 2800
                        else -> 2000
                    }
                )
            }
            banner = Copy.freezeDone
            playing = false
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                Copy.freezeTitle,
                color = Color.White,
                fontSize = DuckTheme.Type.Label,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                banner,
                color = Color.White.copy(alpha = 0.75f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier
                    .testTag("freeze-banner")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        PathChip(Copy.freezeGo, enabled = !playing, testTag = "freeze-start") { start() }
    }
}

/** 它今天有没有: the duck answers from its own day facts, with the number. */
@Composable
fun DidItHappenToday(core: DuckCore?) {
    var fact by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun ask(field: String, tag: String) {
        scope.launch {
            // The fact is the answer; the duck's nod is a bonus. The answer
            // goes on the screen as soon as the record is read: a duck that is
            // busy with a move must not hide what the card already knows, and
            // a card that cannot reach the duck says so instead of staying
            // blank. The read is retried: one lost request must not read as
            // a duck without a day.
            var life: JSONObject? = null
            repeat(3) {
                if (life != null) return@repeat
                val state = withContext(Dispatchers.IO) { fetchRawState() } ?: return@repeat
                life = try {
                    JSONObject(state).optJSONObject("life")
                } catch (_: Throwable) {
                    null
                }
                if (life == null) delay(300)
            }
            if (life == null) {
                fact = Copy.todayNoAnswer
                return@launch
            }
            val started = life.optJSONObject("day_started")
            val today = life.optDouble(field, 0.0)
            val base = started?.optDouble(field, 0.0) ?: 0.0
            val delta = (today - base).coerceAtLeast(0.0)
            // The verdict must match the number the child reads: a delta
            // that rounds to 0.0 m would otherwise answer "yes" beside
            // "今天走了 0.0 米".
            val shown = if (field == "metres") {
                kotlin.math.round(delta * 10) / 10
            } else {
                kotlin.math.round(delta)
            }
            val yes = shown > 0.0
            fact = if (field == "metres") {
                (if (yes) Copy.todayYes else Copy.todayNo) + " · " + Copy.todayMetres(delta)
            } else {
                (if (yes) Copy.todayYes else Copy.todayNo) + " · " + Copy.todayCount(delta.toInt())
            }
            // The duck nods after the answer is on the screen: the body may
            // be busy with a move of its own, and the fact does not wait for
            // it.
            startWhenFree(core, if (yes) "yes" else "no")
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                Copy.todayTitle,
                color = Color.White,
                fontSize = DuckTheme.Type.Label,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                fact,
                color = DuckTheme.Brass,
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier
                    .testTag("today-fact")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            PathChip(Copy.todayWalk, testTag = "today-walk") { ask("metres", "walk") }
            PathChip(Copy.todayPets, testTag = "today-pets") { ask("pets", "pets") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            PathChip(Copy.todayFalls, testTag = "today-falls") { ask("falls", "falls") }
            PathChip(Copy.todayFed, testTag = "today-fed") { ask("fed", "fed") }
        }
    }
}

/** 声音指挥官: the room answers with a clap or a whistle; the duck reacts. */
@Composable
fun SoundSimon(
    core: DuckCore?,
    quests: QuestBoardUi = QuestBoardUi(),
    micState: MicState = MicState.Off,
    onToggleMic: () -> Unit = {},
) {
    var status by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun listen(kind: String) {
        if (listening) return
        // The duck can only hear the room through its microphone, and that
        // one is off by default. Saying so is the difference between a game
        // that explains itself and one that waits in silence for a clap
        // nothing can hear.
        if (micState != MicState.On) {
            status = Copy.soundNeedMic
            return
        }
        listening = true
        status = if (kind == "clap") Copy.soundPromptLaugh else Copy.soundPromptCurious
        scope.launch {
            val start = try {
                JSONObject(withContext(Dispatchers.IO) { fetchRawState() } ?: "{}")
                    .optLong("tick", 0L)
            } catch (_: Throwable) {
                0L
            }
            var heard = false
            val deadline = System.currentTimeMillis() + 25_000
            while (System.currentTimeMillis() < deadline) {
                delay(300)
                val state = withContext(Dispatchers.IO) { fetchRawState() } ?: continue
                val event = try {
                    JSONObject(state).optJSONObject("sound_event")
                } catch (_: Throwable) {
                    null
                }
                if (event != null && event.optString("kind") == kind &&
                    event.optLong("tick", 0L) > start
                ) {
                    heard = true
                    break
                }
            }
            status = if (heard) Copy.soundHeard else Copy.soundMissed
            listening = false
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                Copy.soundTitle,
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
                    .testTag("soundgame-status")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        gameQuestNote(quests, "sound-simon")?.let {
            Text(
                it,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = DuckTheme.Type.Micro,
                modifier = Modifier.testTag("quest-note-sound-simon"),
            )
        }
        if (micState != MicState.On) {
            PathChip(Copy.soundMicOn, testTag = "sound-mic-on") {
                onToggleMic()
                status = Copy.soundNeedMic
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            PathChip(Copy.soundPromptLaugh, enabled = !listening, testTag = "sound-clap") {
                listen("clap")
            }
            PathChip(Copy.soundPromptCurious, enabled = !listening, testTag = "sound-whistle") {
                listen("whistle")
            }
        }
    }
}

/** 反向指令: the prompt names a mood; the child must perform its opposite.
 * Emotions always start fresh (no idempotent already-in-state answer like
 * sit/stand), so every correct press is a real mood with a real counter. */
@Composable
fun ReverseCommand(core: DuckCore?) {
    // prompt -> the opposite the child must press.
    val pairs = listOf(
        "laugh" to "sad",
        "sad" to "laugh",
        "excited" to "curious",
        "curious" to "excited",
    )
    var round by remember { mutableStateOf(0) }
    var notice by remember { mutableStateOf("") }
    // The last requested mood never reached the body: the round finished,
    // but the duck did not perform it, and the status says so.
    var missed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val prompt = pairs[round % pairs.size].first
    val answer = pairs[round % pairs.size].second
    val faces = listOf("laugh", "sad", "excited", "curious")
    fun press(mood: String) {
        if (round >= 4) return
        if (mood != answer) {
            notice = Copy.reverseWrong
            return
        }
        // The right mood may wait for the body to be free; the round still
        // moves on and the mood is asked for until taken. A refusal is the
        // duck finishing its last move, not the child being wrong.
        notice = ""
        round += 1
        missed = false
        scope.launch {
            if (!startWhenFree(core, mood)) missed = true
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(Copy.reverseTitle, color = Color.White, fontSize = DuckTheme.Type.Label, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(
                if (notice.isNotEmpty()) notice
                else if (round >= 4) (if (missed) Copy.gameMissed else Copy.rallyDone)
                else skillLabel(prompt),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier.testTag("reverse-status").semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            faces.take(2).forEach { mood ->
                PathChip(skillLabel(mood), testTag = "reverse-$mood") { press(mood) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            faces.drop(2).forEach { mood ->
                PathChip(skillLabel(mood), testTag = "reverse-$mood") { press(mood) }
            }
            PathChip(Copy.echoStart, testTag = "reverse-start") { round = 0; notice = "" }
        }
    }
}

/** 照我做: show one real pose at a time; the child makes the duck do it. */
@Composable
fun PostureMirror(core: DuckCore?) {
    val poses = listOf("sit", "stand", "ground_pick", "roulade")
    var round by remember { mutableStateOf(0) }
    var notice by remember { mutableStateOf("") }
    // The last requested pose never reached the body.
    var missed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun press(name: String) {
        if (round >= poses.size) return
        if (name != poses[round]) {
            notice = Copy.reverseWrong
            return
        }
        // The right pose may wait for the body to settle; the round moves on
        // and the pose is asked for until the core takes it.
        notice = ""
        round += 1
        missed = false
        scope.launch {
            val landed = if (name == "ground_pick") pickWhenFree(core) else startWhenFree(core, name)
            if (!landed) missed = true
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(Copy.postureTitle, color = Color.White, fontSize = DuckTheme.Type.Label, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(
                if (notice.isNotEmpty()) notice
                else if (round >= poses.size) (if (missed) Copy.gameMissed else Copy.rallyDone)
                else Copy.posturePrompt + " · " + skillLabel(poses[round]),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier.testTag("posture-status").semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            PathChip(skillLabel("sit"), testTag = "posture-sit") { press("sit") }
            PathChip(skillLabel("stand"), testTag = "posture-stand") { press("stand") }
            PathChip(skillLabel("ground_pick"), testTag = "posture-pick") { press("ground_pick") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            PathChip(skillLabel("roulade"), testTag = "posture-roll") { press("roulade") }
            PathChip(Copy.echoStart, testTag = "posture-start") { round = 0; notice = "" }
        }
    }
}

/** 红灯停绿灯行: green keeps a real forward command going; red stops dead. */
@Composable
fun RedLightGreenLight(core: DuckCore?, input: DuckInput, quests: QuestBoardUi = QuestBoardUi()) {
    var green by remember { mutableStateOf(false) }
    LaunchedEffect(green) {
        while (green) {
            input.vx = 0.4
            input.wz = 0.0
            delay(100)
        }
        input.vx = 0.0
        input.wz = 0.0
    }
    // Closing the sheet while the light is green cancels the effect above
    // mid-delay, so the stop below the loop never runs: the stick would keep
    // the last push with no one watching. The dispose clears it.
    DisposableEffect(Unit) {
        onDispose {
            input.vx = 0.0
            input.wz = 0.0
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(Copy.lightTitle, color = Color.White, fontSize = DuckTheme.Type.Label, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(
                if (green) Copy.lightGreen else Copy.lightRed,
                color = if (green) DuckTheme.StateGood else Color.White.copy(alpha = 0.7f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier.testTag("light-status").semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        gameQuestNote(quests, "red-light")?.let {
            Text(
                it,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = DuckTheme.Type.Micro,
                modifier = Modifier.testTag("quest-note-red-light"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            PathChip(Copy.lightGreen, testTag = "light-green") { green = true }
            PathChip(Copy.lightRed, testTag = "light-red") { green = false }
        }
    }
}

/** Fast-forward: the care clock at 60× for twenty seconds, then it stops
 *  itself. The label says exactly that; the card shows the real before → after
 *  of hunger and mood, and leaving the page always puts the clock back to 1×. */
@Composable
fun FastForwardDay() {
    var fast by remember { mutableStateOf(false) }
    var baseline by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var result by remember { mutableStateOf("") }
    var care by remember { mutableStateOf(CareUi()) }
    val scope = rememberCoroutineScope()

    // The before → after must be read at the stopping instant, not from the
    // last 1 Hz poll: a second of 60× care is a real minute of hunger.
    fun finish() {
        if (!fast) return
        fast = false
        postDuckCommand("/config", "{\"care_time_scale\":1}")
        val base = baseline ?: return
        scope.launch {
            val now = withContext(Dispatchers.IO) { fetchCare() } ?: care
            care = now
            result = Copy.fastResult(base.first, now.hunger, base.second, now.mood)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            care = withContext(Dispatchers.IO) { fetchCare() } ?: care
            delay(1000)
        }
    }
    LaunchedEffect(fast) {
        if (!fast) return@LaunchedEffect
        delay(20_000)
        finish()
    }
    DisposableEffect(Unit) {
        onDispose { postDuckCommand("/config", "{\"care_time_scale\":1}") }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(Copy.fastTitle, color = Color.White, fontSize = DuckTheme.Type.Label, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(
                if (fast) Copy.fastOn else Copy.fastNote,
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier.testTag("fast-status").semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (result.isNotEmpty()) {
            Text(
                result,
                color = Color.White.copy(alpha = 0.65f),
                fontSize = DuckTheme.Type.Micro,
                modifier = Modifier.testTag("fast-result"),
            )
        }
        PathChip(if (fast) Copy.fastOff else Copy.fastStart, testTag = "fast-toggle") {
            if (!fast) {
                baseline = care.hunger to care.mood
                result = ""
                fast = true
                postDuckCommand("/config", "{\"care_time_scale\":60}")
            } else {
                finish()
            }
        }
    }
}

/** 找一找: the prompt names a body part; the touch is the real reaction. */
@Composable
fun FindIt(core: DuckCore?) {
    val parts = listOf("head", "belly", "feet")
    var round by remember { mutableStateOf(0) }
    var notice by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val prompts = mapOf("head" to Copy.findHead, "belly" to Copy.findBelly, "feet" to Copy.findFeet)
    fun press(part: String) {
        if (round >= parts.size || part != parts[round]) {
            notice = Copy.reverseWrong
            return
        }
        notice = ""
        round += 1
        when (part) {
            "head" -> scope.launch { startWhenFree(core, "curious") }
            "belly" -> postDuckCommand("/pet")
            else -> scope.launch { startWhenFree(core, "kick_left") }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(Copy.findTitle, color = Color.White, fontSize = DuckTheme.Type.Label, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(
                if (notice.isNotEmpty()) notice
                else if (round >= parts.size) Copy.rallyDone else Copy.findPrompt + " · " + prompts[parts[round]],
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier.testTag("find-status").semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            parts.forEach { part ->
                PathChip(prompts.getValue(part), testTag = "find-$part") { press(part) }
            }
        }
        PathChip(Copy.echoStart, testTag = "find-start") { round = 0; notice = "" }
    }
}

/** 小账本: today's real deltas, read straight from the duck's own book. */
@Composable
fun LittleLedger(core: DuckCore?) {
    var lines by remember { mutableStateOf(listOf<String>()) }
    val scope = rememberCoroutineScope()
    fun read() {
        scope.launch {
            val state = withContext(Dispatchers.IO) { fetchRawState() } ?: return@launch
            val life = try { JSONObject(state).optJSONObject("life") } catch (_: Throwable) { null } ?: return@launch
            val day = life.optJSONObject("day_started")
            fun delta(name: String) = (life.optDouble(name, 0.0) - (day?.optDouble(name, 0.0) ?: 0.0)).coerceAtLeast(0.0)
            val skills = life.optJSONObject("skills")
            var tricks = 0
            if (skills != null) {
                for (key in skills.keys()) tricks += skills.optInt(key, 0)
            }
            // `skills` is a lifetime map; the day baseline is the only honest
            // way to call part of it today's.
            tricks = (tricks - (day?.optInt("skills_total", 0) ?: 0)).coerceAtLeast(0)
            lines = listOf(
                Copy.ledgerWalk + " " + Copy.todayMetres(delta("metres")),
                Copy.ledgerPets + " " + Copy.todayCount(delta("pets").toInt()),
                Copy.ledgerFalls + " " + Copy.todayCount(delta("falls").toInt()),
                Copy.ledgerFed + " " + Copy.todayCount(delta("fed").toInt()),
                Copy.ledgerSkills + " " + Copy.todayCount(tricks),
            )
            startWhenFree(core, "yes")
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(Copy.ledgerTitle, color = Color.White, fontSize = DuckTheme.Type.Label, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            PathChip(Copy.ledgerRefresh, testTag = "ledger-read") { read() }
        }
        lines.forEach { line ->
            Text(line, color = DuckTheme.Brass, fontSize = DuckTheme.Type.Caption, modifier = Modifier.testTag("ledger-line"))
        }
    }
}

/** The four voices the whisper can use, and the chooser by wall-clock second
 * (a pure function so the pads and the test agree). */
internal val whisperTags = listOf("chirp", "coo", "inquire", "peck")
internal fun whisperTarget(second: Long): String = whisperTags[(second % whisperTags.size).toInt()]

/** 传悄悄话: the duck whispers one of its voices; the child names it. */
@Composable
fun WhisperGame(core: DuckCore?) {
    val tags = whisperTags
    var target by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf(0) } // 0 idle, 1 guessing, 2 answered
    var notice by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun listen() {
        target = whisperTarget(System.currentTimeMillis() / 1000)
        notice = ""
        phase = 1
        core?.queueSound(target)
    }
    fun guess(tag: String) {
        if (phase != 1) return
        val right = tag == target
        notice = if (right) Copy.charadesRight else Copy.charadesWrong
        phase = 2
        // The verdict is a real yes or no: the duck nods or shakes its head
        // with it. A busy body refuses for a moment — a move finishing, or a
        // mood of its own still playing — and that refusal is not the child's
        // answer, so retry until the core really performs the verdict. A mood
        // of the duck's own can run for several seconds; the verdict waits it
        // out rather than being dropped.
        val verdict = if (right) "yes" else "no"
        scope.launch { startWhenFree(core, verdict, 40) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(Copy.whisperTitle, color = Color.White, fontSize = DuckTheme.Type.Label, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(
                when (phase) {
                    1 -> Copy.whisperPrompt
                    2 -> notice
                    else -> ""
                },
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier.testTag("whisper-status").semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            tags.take(2).forEach { tag ->
                PathChip(Copy.echoSound(tag), enabled = phase == 1, testTag = "whisper-$tag") { guess(tag) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
            tags.drop(2).forEach { tag ->
                PathChip(Copy.echoSound(tag), enabled = phase == 1, testTag = "whisper-$tag") { guess(tag) }
            }
            PathChip(if (phase == 0) Copy.whisperListen else Copy.whisperAgain, testTag = "whisper-start") { listen() }
        }
    }
}
