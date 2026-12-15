package ai.duck.microduck

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import java.io.File
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The fused shell, the same shape as the iOS one: a live duck first, an
 * instrument underneath, a viewfinder on demand.
 *
 * - **Live**: drag on the scene to drive. Press ahead to walk forward, either
 *   side to turn; release to stop. Tap the sparkle for the skill ring.
 * - **Instrument**: the Time button raises the sheet — the scrubber over the
 *   ticks the core kept, freeze, step, rewind, fork, speed, the numbers, the
 *   sensors and the fingerprint.
 * - **Director**: a letterboxed viewfinder with the tick in the corner.
 */
/** Persists only the destination id across process death (B7). */
private val ShellRouteStateSaver = listSaver<ShellRouteState, String>(
    save = { listOf(it.savedId()) },
    restore = { ShellRouteState.fromSavedId(it.firstOrNull()) },
)

/// The single-press rewind step: 25 ticks at the core's 50 Hz = half a
/// second, the same step the iOS shell takes (DuckController.rewind, the
/// gobackward.5 button). Rewind-play stays its own coarser 200-tick stride;
/// only the two shells' single presses had to agree.
private const val REWIND_STEP_TICKS = 25
/// The rewind-play cadence, shared by the sheet's loop and its chip.
private const val REWIND_PLAY_TICKS = 200

@Composable
fun Shell(
    core: DuckCore?,
    skills: List<String>,
    input: DuckInput,
    surface: Surface,
    onSurface: (Surface) -> Unit,
    quack: (() -> Unit)? = null,
    onFeed: (() -> Unit)? = null,
    onWheee: ((Boolean) -> Unit)? = null,
    onPhoto: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hapticView = LocalView.current
    // A badge just unlocked (ProgressStore sets latestUnlock only on a fresh
    // unlock during a real record, never at launch): the duck celebrates with
    // its own excited emotion, and the ripple follows the voice.
    val growth by DuckProgress.snapshot.collectAsState()
    LaunchedEffect(growth.latestUnlock) {
        val id = growth.latestUnlock
        if (!id.isNullOrEmpty()) {
            core?.skill("excited")
            DuckHaptics.success(hapticView)
        }
    }
    // Tickle: four quick belly touches inside three seconds earn a laugh.
    // The window is the shell's own; every touch is still a real pet.
    var petBurst by remember { mutableStateOf(0) }
    var petBurstAt by remember { mutableStateOf(0L) }
    // A head-glance (touch on the side of the head) holds the turn until
    // this moment passes; the state poll below releases it.
    var headGlanceUntil by remember { mutableStateOf(0L) }
    // One hand, one ledger: every pet path (stage belly, big buttons, pad,
    // screen reader) goes through here, so no path silently skips the count.
    val petTheDuck: () -> Unit = {
        // No ledger here: the stroke is credited when the core's own pet
        // counter rises, so a tap that never reached the duck counts
        // nothing.
        postDuckCommand("/pet")
        DuckHaptics.pet(hapticView)
        val now = System.currentTimeMillis()
        if (now - petBurstAt > 3_000) petBurst = 0
        petBurstAt = now
        petBurst += 1
        if (petBurst >= 4) {
            petBurst = 0
            core?.skill("laugh")
            DuckHaptics.success(hapticView)
        }
    }
    // The same three body bands as iOS, for every stage layout: head = a
    // curious look or a glance, belly = a real pet, feet = a kick.
    val handleBodyTap: (Float, Float) -> Boolean = bodyTap@{ x, y ->
        val duck = core ?: return@bodyTap false
        when (bodyZoneAt(x, y)) {
            BodyZone.Outside -> false
            BodyZone.HeadCrown -> {
                duck.skill("curious")
                DuckHaptics.selection(hapticView)
                true
            }
            BodyZone.HeadLeft, BodyZone.HeadRight -> {
                val yaw = if (bodyZoneAt(x, y) == BodyZone.HeadRight) 0.7 else -0.7
                duck.setHead(0.0, 0.0, yaw, 0.0)
                headGlanceUntil = System.currentTimeMillis() + 1200
                DuckHaptics.selection(hapticView)
                true
            }
            BodyZone.Feet -> {
                duck.skill("kick_left")
                DuckHaptics.medium(hapticView)
                true
            }
            BodyZone.Belly -> {
                petTheDuck()
                true
            }
        }
    }
    // D7: debug-only recomposition counter (recorded by the smoke). The
    // debuggable flag stands in for BuildConfig, which AGP 8 no longer
    // generates for this module.
    val debuggable = (context.applicationInfo.flags and
        android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    if (debuggable) {
        SideEffect { DuckPerf.shellCompositions++ }
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(5000)
                android.util.Log.i("duck-perf", "recompose=${DuckPerf.shellCompositions}")
            }
        }
    }
    // The pet-sound stream is only enabled when the official classifier was
    // actually staged (AssetStager copies assets/pet-detect before the core
    // exists). No model, no PCM frames: the mic stays the RMS room only.
    val petSoundStaged = remember {
        File(context.filesDir, "duck/pet-detect/pet_detect.onnx").isFile
    }
    // One route table (B7): every sheet is a DuckRoute, the skill ring is the
    // overlay field. Opening replaces the sheet (one at a time, never
    // stacked); back closes the ring first, then the sheet. Only the
    // destination id survives process death - the photo and every controller
    // value stay out of the Saver.
    var routeState by rememberSaveable(stateSaver = ShellRouteStateSaver) {
        mutableStateOf(ShellRouteState())
    }
    val route = routeState.sheet
    fun open(route: DuckRoute) {
        routeState = ShellOverlayReducer.reduce(routeState, ShellRouteAction.Open(route))
    }
    // D4: a 250 ms drive pulse — the same nudge a tap sends, exposed as an
    // accessibility action; it never fights a live touch (it only zeroes the
    // stick it set).
    fun pulseDrive(target: DuckInput, vx: Double, wz: Double) {
        target.vx = vx
        target.wz = wz
        Handler(Looper.getMainLooper()).postDelayed({
            if (target.vx == vx && target.wz == wz) {
                target.vx = 0.0
                target.wz = 0.0
            }
        }, 250)
    }

    fun closeSheet() {
        routeState = ShellOverlayReducer.reduce(routeState, ShellRouteAction.CloseSheet)
    }
    val ringOpen = routeState.overlay == ShellOverlay.Ring
    fun setRing(open: Boolean) {
        routeState = ShellOverlayReducer.reduce(
            routeState,
            if (open) ShellRouteAction.OpenRing else ShellRouteAction.CloseRing,
        )
    }
    // The phone as the official DKPD pad: 30 Hz at a PAIRED neighbour only.
    val padSender = remember { PadSender(input) }
    var padTargetName by remember { mutableStateOf("") }
    var peers by remember { mutableStateOf(PeersUi()) }
    var quests by remember { mutableStateOf(QuestBoardUi()) }
    // The back key closes the topmost layer instead of leaving the app:
    // the ring first, then the sheet. With nothing open the system default
    // (leave) stands (B2, IA-4 companion).
    BackHandler(enabled = routeState.layerCount > 0) {
        routeState = ShellOverlayReducer.reduce(routeState, ShellRouteAction.Back)
    }
    // The drawer's night row follows /state.night, so it can offer
    // good night or good morning honestly.
    var nightActive by remember { mutableStateOf(false) }
    val dance = remember(context) { DanceStudio(context) }
    var danceShow by remember { mutableStateOf(0) }
    var aiConfig by remember { mutableStateOf(AIStore.load(context)) }
    var aiStatus by remember { mutableStateOf("") }
    var aiDecision by remember { mutableStateOf("") }
    var aiError by remember { mutableStateOf<String?>(null) }
    var aiThinking by remember { mutableStateOf(false) }
    var lastAIThink by remember { mutableStateOf(0L) }
    val aiScope = rememberCoroutineScope()
    // The system voice for the duck's answers (`say`): the same
    // possession-mode channel the diary reads with, rendering through the
    // duck's own playback session. The beak follows through /mouth.
    val speaker = remember(context) {
        Speaker(context) { speaking ->
            postDuckCommand(
                "/mouth",
                org.json.JSONObject().put("open", if (speaking) 1.0 else 0.0).toString(),
            )
        }
    }
    // The one-line pill above the rail: care by default, a room sound, a
    // block or the model's decision for a moment.
    var soundLine by remember { mutableStateOf<String?>(null) }
    // The duck's real portrait for the model, refreshed with the same poll.
    var aiPortraitText by remember { mutableStateOf("") }

    // One decision: fetch what the duck sees, ask the endpoint, execute the
    // validated answer. The core never talks to the network.
    val thinkAI: () -> Unit = {
        if (!aiThinking) {
            val config = aiConfig
            aiThinking = true
            aiError = null
            aiStatus = Copy.aiThinking
            aiScope.launch {
                val state = withContext(Dispatchers.IO) { fetchRawState() }
                val skills = withContext(Dispatchers.IO) { fetchSkillNames() }
                val heard = withContext(Dispatchers.IO) { fetchLastHeard() } ?: ""
                val result: Pair<AIDecision?, String?> = withContext(Dispatchers.IO) {
                    if (state == null) null to "the duck did not answer /state"
                    else AIBrain.think(
                        config,
                        state,
                        skills,
                        heard,
                        aiPortraitText,
                    )
                }
                val decision = result.first
                val error = result.second
                if (decision != null) {
                    // The duck's answer first, but only after the same trust
                    // guard as the chat sheet: an invented number is never
                    // spoken. A rejected sentence still lets a real body
                    // action run; the sentence itself is dropped.
                    val safeSay = decision.say.takeIf { it.isNotEmpty() }
                        ?.let { ModelGuard.check(it, (state ?: "") + "\n" + heard) }
                    if (decision.say.isNotEmpty() && safeSay == null) {
                        aiError = Copy.chatGuard
                    }
                    if (safeSay != null) {
                        withContext(Dispatchers.Main) {
                            speaker.speak(
                                safeSay,
                                if (Copy.language == Copy.Language.Chinese) {
                                    java.util.Locale.SIMPLIFIED_CHINESE
                                } else {
                                    java.util.Locale.US
                                },
                            )
                        }
                    }
                    aiDecision = executeAIDecision(decision, safeSay, core)
                    soundLine = aiDecision
                    aiStatus = if (config.enabled) Copy.aiOn else Copy.aiOff
                }
                if (error != null) {
                    aiError = error
                    aiStatus = Copy.aiOffline
                }
                aiThinking = false
            }
        }
    }
    var carrying by remember { mutableStateOf(false) }
    // The pad's D-pad modes, reduced to what a phone can do: drive, look,
    // crouch/lean the standing body, and draw a path.
    var stick by remember { mutableStateOf("drive") }
    // Path mode: the stroke the child drew, in stage pixels, and the stage's
    // own size (the mapping to metres is the stage's short side spans 2.2 m).
    var pathPoints by remember { mutableStateOf(emptyList<Offset>()) }
    var stagePx by remember { mutableStateOf(IntSize.Zero) }
    // What the core says about the walk it is running, from the top-level
    // "path" object of /state: active, the reached/total counts and the
    // accepted body-frame waypoints as posted.
    var pathActive by remember { mutableStateOf(false) }
    // This walk's real baseline: life.metres/falls at the moment it started,
    // so the remembered route can say what this walk actually did.
    var pathStartMetres by remember { mutableStateOf<Double?>(null) }
    var pathStartFalls by remember { mutableStateOf(0) }
    // A route just ran its whole course: offer to keep the moment as a
    // postcard for a few seconds (the shutter is the same capture Director
    // uses; the core has already fired its excited celebration).
    var pathPostcardReady by remember { mutableStateOf(false) }
    var pathProgress by remember { mutableStateOf(0 to 0) }
    var pathActivePoints by remember { mutableStateOf(emptyList<List<Double>>()) }
    // The draw-time mapping, remembered when the stroke is posted so the walk
    // can be re-projected onto the stage while it runs.
    var pathOrigin by remember { mutableStateOf(Offset.Zero) }
    var pathMpp by remember { mutableStateOf(0f) }
    // A Go is on the wire; a second tap must not queue the walk twice.
    var pathPosting by remember { mutableStateOf(false) }
    // A Stop press makes the walk's end a stop, not a finish.
    var pathCancelRequested by remember { mutableStateOf(false) }
    val pathScope = rememberCoroutineScope()
    // A stroke feeds the collector: about 0.05 m between kept points — the
    // floor the stage's own scale gives — and 64 points at most, the cap the
    // core walks.
    val onPathDraw: (Offset) -> Unit = { point ->
        val last = pathPoints.lastOrNull()
        val spacing = 0.05f * min(stagePx.width, stagePx.height).coerceAtLeast(1) / 2.2f
        if (last == null || hypot(point.x - last.x, point.y - last.y) >= spacing) {
            if (pathPoints.size < 64) pathPoints = pathPoints + point
        }
    }
    // Walk it: the stroke becomes metres in the duck's body frame at the
    // stroke's start and one POST /path. A refusal (caps, server down) leaves
    // the drawing up so the child can clear it or try again.
    val goPath: () -> Unit = {
        val metres = pathMetres(pathPoints, stagePx)
        if (metres != null && pathWalkable(metres) && !pathPosting) {
            pathPosting = true
            // Remember the draw-time mapping for the walk's re-projection.
            pathOrigin = pathPoints.first()
            pathMpp = 2.2f / min(stagePx.width, stagePx.height).coerceAtLeast(1)
            pathScope.launch {
                val queued = withContext(Dispatchers.IO) { postPath(metres) }
                pathPosting = false
                // The accepted walk renders from /state.path; the drawn
                // stroke only survives a refusal.
                if (queued) pathPoints = emptyList()
            }
        }
    }
    // Flipping this re-renders every Copy string in the shell.
    var languageTick by remember { mutableStateOf(0) }

    // The haptic map (D3): the mode flip; first composition stays silent.
    var hapticArmed by remember { mutableStateOf(false) }
    LaunchedEffect(stick) { if (hapticArmed) DuckHaptics.selection(hapticView); hapticArmed = true }

    // One flip for both entries (the landscape menu and the duck panel):
    // persisted like iOS's UserDefaults setter, because a process death
    // must not quietly drop the choice (the font-scale smoke restart came
    // back English before this saved).
    fun flipLanguage() {
        Copy.save(
            context,
            if (Copy.language == Copy.Language.English) Copy.Language.Chinese else Copy.Language.English,
        )
        languageTick += 1
        soundLine = null
    }
    // The face's flashlight: 0 is off, 1..7 are robotd's seven colours. The
    // top-bar chip and the sheet's chip both write here, so the two never
    // disagree about whether the light is on.
    var flashlightState by remember { mutableStateOf(0) }
    // The core's own face reading, polled with the same /state. The stage
    // dot and the sheet's palette read this, never the tap-time local state,
    // so a rule or a dance that changes the lamp shows the real colour.
    var faceUi by remember { mutableStateOf(FaceUi()) }
    // The one menu that replaced the row of chips.
    var menuOpen by remember { mutableStateOf(false) }
    // The last skill the ring sent to the core. A skill's own label is brief;
    // this verdict outlives it, so the top bar can say what just ran.
    var lastSkill by remember { mutableStateOf("") }
    // The floor props' real cues: the idle glance and the vet counters.
    // Every move they show is a move the core accepted (StageProps.kt).
    var propCues by remember { mutableStateOf(PropCues()) }
    // The core's own state word from /state.label. The raw string is the
    // protocol's; the top bar maps it through Copy.behaviourOf before it is
    // shown, and the instrument keeps the raw one.
    var behaviourRaw by remember { mutableStateOf("") }
    // One tap flips the light, exactly like `robot.flashlight` on the duck.
    // The core takes its own lock, so this stays off the render thread's
    // critical path.
    val toggleFlashlight: () -> Unit = {
        val duck = core
        if (duck != null) {
            flashlightState = duck.flashlight(true, false, "white")
            faceUi = faceUi.copy(color = if (flashlightState == 0) null else "white")
        }
    }
    // The seven official colours, set through the same intent a rule uses.
    val setFlashlightColor: (String) -> Unit = { color ->
        val duck = core
        if (duck != null) {
            flashlightState = duck.flashlight(false, true, color)
            faceUi = faceUi.copy(color = color)
        }
    }

    // First-launch hint: one SharedPreferences flag, shown once and never
    // again. The coroutine runs on the Compose dispatcher, so the 4 s delay
    // and the flip back happen on the main thread.
    val hintPrefs = remember(context) {
        context.getSharedPreferences("duck", Context.MODE_PRIVATE)
    }
    var hintDismiss by remember { mutableStateOf(!hintPrefs.getBoolean("hintShown", false)) }
    LaunchedEffect(hintDismiss) {
        if (hintDismiss) {
            hintPrefs.edit().putBoolean("hintShown", true).apply()
            delay(6000)
            hintDismiss = false
        }
    }
    // The self-play switch: off by default — a duck that walks off on its own
    // must be asked for. When on, an idle duck takes a real step toward a
    // prop and plays with it (see StageProps.selfPlayDue).
    var selfPlay by remember { mutableStateOf(hintPrefs.getBoolean("self_play", false)) }
    val toggleSelfPlay: () -> Unit = {
        selfPlay = !selfPlay
        hintPrefs.edit().putBoolean("self_play", selfPlay).apply()
    }

    // The companion layer: the pill reads the core's own numbers once a
    // second. The state is kept as numbers; the words are computed at
    // composition, so a language switch is immediate.
    var careUi by remember { mutableStateOf<CareUi?>(null) }
    // The duck has given its getting-sleepy cue; the stage offers a tuck-in
    // until it is really asleep or wakes up.
    var sleepy by remember { mutableStateOf(false) }
    // The brass bell answers the duck that is really there (asleep, hungry,
    // sad, happy) with a core sound word. One lambda, every bell entrance.
    val ringTheBell: () -> Unit = {
        val tag = bellAnswer(
            asleep = careUi?.asleep == true,
            hunger = careUi?.hunger ?: 0.0,
            mood = careUi?.mood ?: 0.0,
            emotion = propCues.emotion,
        )
        val duck = core
        if (duck != null) duck.queueSound(tag) else quack?.invoke()
        // Parity with iOS: a bell rung while a recording is open is a real
        // sound step, with the tag the duck actually answered.
        dance.record("sound", tag, tag)
        soundLine = Copy.heardSound(tag)
    }
    // The core's own life book: the meal gate and the record layer both read
    // it, so one parse per tick serves the whole shell.
    var lifeUi by remember { mutableStateOf<LifeUi?>(null) }
    // A tap only arms this gate; the meal is credited when /state.life.fed
    // rises. A refusal or a timeout credits nothing.
    var feedGate by remember { mutableStateOf(FeedGate()) }
    val requestFeed: () -> Unit = {
        if (!feedGate.isArmed) {
            feedGate = feedGate.arm(lifeUi?.fed, System.currentTimeMillis())
            DuckHaptics.medium(hapticView)
            onFeed?.invoke()
        }
    }
    LaunchedEffect(core) {
        val duck = core ?: return@LaunchedEffect
        var lastSoundTick = -1
        var lastRuleTick = -1
        var lastPeerTick = -1
        var lastGiftTick = -1
        var lastChorusTick = -1
        // The night is a state, not an event, so the edge is the guard: the
        // inactive object is zeroed, and only the last active publish knows
        // how long the quiet lasted.
        var lastNightActive = false
        var lastNightQuiet = 0.0
        // Growth ledger baseline: the first read only sets it.
        var lastSkillsTotal: Int? = null
        var lastSelfTick = 0L
        // Lifelike autonomy (2026-11-26): one act per spell, re-armed only by
        // the state falling back.
        var moodRollArmed = false
        var hungerGrumbled = false
        var sleepCueCooed = false
        var sleepCueChirped = false
        var longIdleShown = false
        var selfBeats = 0
        while (true) {
            // One /state for the whole shell: no extra fetch can race the
            // snapshot it persists.
            val stateText = withContext(Dispatchers.IO) { fetchRawState() }
            stateText?.let { faceUi = parseFace(it) }
            val careNow = stateText?.let(::parseCare)
            if (careNow != null) {
                // A bond milestone, named once: care.bond is the core's own
                // number, and a crossing is a real moment. The pref remembers
                // it was said so a reconnect cannot repeat it.
                val previousBond = careUi?.bond
                careUi = careNow
                if (careNow.asleep) sleepy = false
                if (previousBond != null) {
                    val prefs = context.getSharedPreferences("duck", android.content.Context.MODE_PRIVATE)
                    for (threshold in listOf(0.5, 0.8)) {
                        val key = "bond_milestone_" + (threshold * 100).toInt()
                        if (previousBond < threshold && careNow.bond >= threshold &&
                            !prefs.getBoolean(key, false)
                        ) {
                            val editor = prefs.edit().putBoolean(key, true)
                            if (prefs.getString(key + "_date", null) == null) {
                                editor.putString(key + "_date", java.time.LocalDate.now().toString())
                            }
                            editor.apply()
                            soundLine = Copy.bondMilestone((threshold * 100).toInt())
                            duck.skill("excited")
                            DuckHaptics.success(hapticView)
                        }
                    }
                }
            }
            val label = stateText?.let(::parseLabel)
            if (label != null) behaviourRaw = label
            stateText?.let(::parsePropCues)?.let { if (it != propCues) propCues = it }
            // A happy duck rolls once; a hungry one grumbles once. Both are
            // the shell reading the core's own numbers, re-armed by them.
            if (careNow != null) {
                if (careNow.mood < 0.7) moodRollArmed = true
                if (careNow.hunger < 0.6) hungerGrumbled = false
                val calm = !careNow.asleep && !propCues.paused && !propCues.carrying &&
                    propCues.emotion.isEmpty() &&
                    (behaviourRaw == "walk" || behaviourRaw == "stand")
                if (calm && moodRollArmed && careNow.mood >= 0.8) {
                    if (duck.skill("roulade") != 0) {
                        moodRollArmed = false
                        launch {
                            delay(1600)
                            duck.skill("yes")
                        }
                    }
                }
                if (calm && !hungerGrumbled && careNow.hunger >= 0.8 && propCues.idleS >= 10.0) {
                    duck.queueSound("inquire")
                    hungerGrumbled = true
                }
                // The last little sounds before it dozes: care.idle_s is the
                // same derived clock care.rs uses, and /sound never touches
                // care, so the 720 s doze keeps its schedule.
                val sleepIdle = propCues.idleS * maxOf(propCues.careScale, 1.0)
                if (sleepIdle < 30.0) {
                    sleepCueCooed = false
                    sleepCueChirped = false
                    longIdleShown = false
                    sleepy = false
                } else if (calm) {
                    val cue = sleepCue(sleepIdle, sleepCueCooed, sleepCueChirped)
                    if (cue != null) {
                        if (cue == "chirp") sleepCueChirped = true else sleepCueCooed = true
                        duck.queueSound(cue)
                        sleepy = true
                        soundLine = if (cue == "chirp") Copy.sleepChirpLine else Copy.sleepCooLine
                    }
                }
            }
            // Self-play: with the switch on, an idle duck walks to a prop and
            // plays with it. Every guard is a real /state field; the walk is
            // the real velocity policy and the verb is the core's own. The
            // sheet/ring gate keeps it from moving under an open panel.
            if (selfPlay && routeState.sheet == null &&
                routeState.overlay != ShellOverlay.Ring &&
                selfPlayDue(propCues, careUi?.asleep == true, true, lastSelfTick)
            ) {
                // A long idle earns one show: three real beats at its own
                // props, in order, once per long idle. Checked before the
                // ordinary beat so the show is not replaced by a stroll.
                val showIdle = propCues.idleS * maxOf(propCues.careScale, 1.0)
                if (showDue(showIdle, true, longIdleShown)) {
                    longIdleShown = true
                    lastSelfTick = propCues.tick
                    launch {
                        for (beat in SHOW_BEATS) {
                            // The duck's own show never enters a recording:
                            // this is the core's skill door, not the UI's.
                            duck.skill(beat)
                            delay(if (beat == "curious") 3200 else 1600)
                        }
                        // The show closes with the loaded skill it has run
                        // least — a real fourth beat. A refusal is skipped.
                        practiceSkill(lifeUi?.skills ?: emptyMap())?.let { duck.skill(it) }
                    }
                } else {
                    selfBeats += 1
                    if (selfBeats % 2 == 0) {
                        // A short stroll of its own: the same real velocity
                        // channel the stick uses, nobody steering it. The
                        // odometer is the proof (life.metres), and a slip is
                        // reported as a slip.
                        val sign = if ((duck.fingerprint().hashCode() and 1) == 0) 1.0 else -1.0
                        input.vx = 0.30
                        input.wz = sign * 0.25
                        lastSelfTick = propCues.tick
                        launch {
                            delay(2000)
                            input.vx = 0.0
                            input.wz = 0.0
                        }
                    } else {
                        val prop = lifeUi?.let { life ->
                            selfPlayPropByPractice(
                                life.skills,
                                life.emotions,
                                duck.fingerprint(),
                                propCues.tick,
                            )
                        } ?: selfPlayProp(duck.fingerprint(), propCues.tick)
                        val side = prop.side()
                        input.vx = 0.35
                        input.wz = -side * 0.5
                        launch {
                            delay(1200)
                            input.vx = 0.0
                            input.wz = 0.0
                            delay(150)
                            val accepted = reactProp(prop, duck)
                            if (accepted.isNotEmpty()) {
                                lastSelfTick = propCues.tick
                                lastSkill = accepted
                            }
                        }
                    }
                }
            }
            val nightNow = stateText?.let(::parseNight)
            if (nightNow != null) nightActive = nightNow.active
            val event = stateText?.let(::parseSoundEvent)
            if (event != null && event.kind.isNotEmpty() && event.tick != lastSoundTick) {
                lastSoundTick = event.tick
                soundLine = Copy.heardSound(event.kind)
            }
            val rule = stateText?.let(::parseRuleEvent)
            if (rule != null && rule.tick != lastRuleTick) {
                lastRuleTick = rule.tick
                soundLine = rule.text
                RuleJournal.record(context, rule.text)
            }
            val peersNow = stateText?.let(::parsePeers)
            if (peersNow != null) peers = peersNow
            val questsNow = stateText?.let(::parseQuestsFromState)
            if (questsNow != null && questsNow.quests.isNotEmpty()) quests = questsNow
            val peerEvent = stateText?.let(::parsePeerEvent)
            if (peerEvent != null && peerEvent.tick != lastPeerTick) {
                lastPeerTick = peerEvent.tick
                soundLine = peerEvent.text
            }
            // A neighbour's gift lands on a published tick; the guard keeps
            // the same gift from raising its pill on every poll.
            val giftEvent = stateText?.let(::parseGiftEvent)
            if (giftEvent != null && giftEvent.tick != lastGiftTick) {
                // The first publish after launch may still carry the last
                // gift from a previous session: it raises the pill (the user
                // may not have seen it), but it must not enter today's
                // ledger - that would be inventing history (docs/
                // PROGRESS_ANDROID.md). Later ticks are new gifts.
                val firstObservation = lastGiftTick == -1
                lastGiftTick = giftEvent.tick
                // A neighbour's treat increments the same life.fed counter a
                // local feed does; a rise during our armed tap is not proof
                // our peck happened. Drop the gate rather than credit one.
                if (feedGate.isArmed) feedGate = FeedGate()
                soundLine = giftEvent.text
                // The wall credits a gift only on the core's own verdict
                // (gift_event.ok: it ate, it played the mood). A refused or
                // busy gift is not an achievement.
                if (giftEvent.ok && !firstObservation) DuckProgress.record(ProgressEvent.Peer)
            }
            // Growth ledger: metres count as sessions (increment, settle on a
            // quiet poll); rolls count only new executions since the first
            // read. The first read sets the baselines and credits nothing -
            // history before this feature existed is honestly empty.
            val lifeNow = stateText?.let(::parseLifeFromState)
            if (lifeNow != null) {
                lifeUi = lifeNow
                aiPortraitText = aiPortrait(careUi, lifeNow)
                // The meal gate: only a real rise in life.fed credits the
                // day and the recording. The first read of an early tap only
                // establishes its baseline.
                val (nextGate, verdict) = feedGate.poll(
                    lifeNow.fed,
                    System.currentTimeMillis(),
                )
                feedGate = nextGate
                if (verdict == FeedVerdict.Credited) {
                    dance.record("feed", label = Copy.feed)
                    DuckProgress.record(ProgressEvent.Feed)
                    DuckHaptics.success(hapticView)
                }
                // A stroke is credited when the core's own counter rises.
                if (DuckProgress.creditPets(lifeNow.pets)) {
                    dance.record("pet", label = Copy.danceStepPet)
                    DuckHaptics.pet(hapticView)
                }
                // Walking is credited in sessions; a quiet poll settles one.
                val walked = DuckProgress.settleWalk(lifeNow.metres)
                if (walked > 0) DuckProgress.record(ProgressEvent.Walk, walked)
                // Every real skill counts as a trick — kick, roll, ground
                // pick — not only roulade. The first read only sets the
                // baseline; history before this feature existed is not
                // back-filled.
                val last = lastSkillsTotal
                if (last == null) {
                    lastSkillsTotal = lifeNow.skillsTotal
                } else {
                    if (lifeNow.skillsTotal > last) {
                        repeat(minOf(lifeNow.skillsTotal - last, 10)) {
                            DuckProgress.record(ProgressEvent.Trick)
                        }
                    }
                    lastSkillsTotal = lifeNow.skillsTotal
                }
                DuckProgress.updateLife(
                    skillsTotal = lifeNow.skillsTotal,
                    pets = lifeNow.pets,
                    soundPets = lifeNow.soundPets,
                    metres = lifeNow.metres,
                    fed = lifeNow.fed,
                    longestWalk = lifeNow.longestWalk,
                )
            }
            // The night: a chosen sleep, ended by the morning verb or by a
            // real hand. Its end is the active->inactive edge, and the pill
            // uses the quiet the last active publish carried.
            if (nightNow != null) {
                if (lastNightActive && !nightNow.active && lastNightQuiet > 0.0) {
                    soundLine = Copy.goodMorningLine((lastNightQuiet / 60.0).roundToInt())
                }
                lastNightActive = nightNow.active
                if (nightNow.active) lastNightQuiet = nightNow.quietSeconds
            }
            // A chorus is a shared moment: the pill names the room size on
            // the inactive->active edge, once per song (started_tick guard).
            val chorusNow = stateText?.let(::parseChorus)
            if (chorusNow != null) {
                if (chorusNow.active && chorusNow.startedTick != lastChorusTick) {
                    lastChorusTick = chorusNow.startedTick
                    soundLine = Copy.chorusLine(chorusNow.peers)
                }
            }
            // The path runner: the same publish carries whether a walk is on,
            // the progress through it and the waypoints as accepted.
            if (headGlanceUntil != 0L && System.currentTimeMillis() > headGlanceUntil) {
                headGlanceUntil = 0L
                if (!carrying && stick != "head") duck.setHead(0.0, 0.0, 0.0, 0.0)
            }
            // A failed /state fetch is NOT an inactive path. Coercing it to
            // PathUi() would fire the finish branch mid-walk: save a partial
            // route, celebrate, then save a second card at the real finish.
            val pathNow = stateText?.let(::parsePathFromState)
            if (pathNow != null) {
                // The first active publish of a route sets this walk's real
                // baseline; only the deltas since then belong to the card.
                if (pathNow.active && !pathActive) {
                    pathStartMetres = lifeUi?.metres
                    pathStartFalls = lifeUi?.falls ?: 0
                }
                // Only the core's own `finished` flag says the duck reached
                // its last waypoint. A fall, bedtime, a mode swap or the
                // child's Stop ends the route without one, and must not be
                // announced as "walked the whole path".
                if (!pathNow.active && pathActive && pathNow.finished) {
                    soundLine = Copy.pathDone
                    // The walk just finished with these really-accepted
                    // waypoints still in hand: keep the route so "walk it
                    // again" is real.
                    val startMetres = pathStartMetres
                    val walked = if (startMetres != null && lifeUi != null) {
                        (lifeUi!!.metres - startMetres).coerceAtLeast(0.0)
                    } else {
                        0.0
                    }
                    val fell = ((lifeUi?.falls ?: 0) - pathStartFalls).coerceAtLeast(0)
                    RouteBook.add(context, pathActivePoints, walked, fell)
                    // The child's own remembered choice: keep the moment
                    // without asking. Off by default.
                    if (context.getSharedPreferences("duck", android.content.Context.MODE_PRIVATE)
                            .getBoolean("auto_postcard", false) && onPhoto != null
                    ) {
                        onPhoto()
                    } else {
                        pathPostcardReady = true
                    }
                    DuckHaptics.success(hapticView)
                }
                if (!pathNow.active) {
                    pathCancelRequested = false
                    pathStartMetres = null
                    pathStartFalls = 0
                }
                pathProgress = pathNow.reached to pathNow.total
                pathActive = pathNow.active
                pathActivePoints = pathNow.points
            }
            val now = System.currentTimeMillis()
            if (aiConfig.enabled && !aiThinking &&
                now - lastAIThink >= maxOf(10, aiConfig.interval) * 1000L
            ) {
                lastAIThink = now
                thinkAI()
            }
            delay(1500)
        }
    }

    LaunchedEffect(pathPostcardReady) {
        if (pathPostcardReady) {
            kotlinx.coroutines.delay(15_000)
            pathPostcardReady = false
        }
    }
    // A clap or a whistle stays on screen for a moment, then the care line
    // has the slot back.
    LaunchedEffect(soundLine) {
        if (soundLine != null) {
            delay(4000)
            soundLine = null
        }
    }

    // The microphone: a toggle in the instrument sheet. Off by default; the
    // feed, the permission launcher and the summary live here so the sheet has
    // one owner. The mic is the room, never the duck's senses. The state is
    // declared before the launcher because the launcher's callback reads it.
    var micState by remember { mutableStateOf(MicState.Off) }
    var micFeed by remember { mutableStateOf<MicFeed?>(null) }
    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            // The feed is created here, not in onToggleMic: that path only
            // launches the prompt, so by the time the callback runs micFeed is
            // still null and starting it here is the one place it can begin.
            micFeed = MicFeed(petSound = petSoundStaged).also { it.start() }
            micState = MicState.On
        } else {
            micState = MicState.Denied
        }
    }
    // The one room-mic switch: the instrument row and the sound game.
    val toggleMic: () -> Unit = {
        when (micState) {
            MicState.Off -> {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    micFeed = MicFeed(petSound = petSoundStaged).also { it.start() }
                    micState = MicState.On
                } else {
                    audioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            MicState.On -> {
                micFeed?.stop()
                micFeed = null
                micState = MicState.Off
            }
            MicState.Denied -> audioLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    // Spoken commands: a second, independent channel. It is a command path
    // (the core maps 翻滚/坐下/开心 to skills), never a sense, and it is off
    // until the toggle is tapped. The holder is created here on the main
    // thread because SpeechRecognizer and its callbacks must live on the main
    // Looper; the sheet reads its Compose state directly.
    val speechFeed = remember(context) { SpeechFeed(context) }
    // A spoken word reaches the same pill the room sounds use: without it,
    // a transcript that no verb matched vanished — the ear worked and the
    // screen said nothing, which reads as a deaf duck. The instrument sheet
    // keeps the longer transcript; this is the glance.
    var lastSpoken by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(speechFeed.lastHeard) {
        val heard = speechFeed.lastHeard
        if (!heard.isNullOrBlank() && heard != lastSpoken) {
            lastSpoken = heard
            soundLine = heard
        }
    }
    // A fresh transcript asks the model for one decision immediately: a
    // conversation cannot wait out the periodic think. Same 10 s floor.
    LaunchedEffect(Unit) {
        speechFeed.onUtterance = { _ ->
            val now = System.currentTimeMillis()
            if (aiConfig.enabled && !aiThinking && now - lastAIThink >= 10_000L) {
                lastAIThink = now
                thinkAI()
            }
        }
    }
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            speechFeed.start()
        } else {
            speechFeed.markDenied()
        }
    }
    // Stop both feeds only when the shell leaves composition (the activity is
    // going away). Toggling the mic off stops it explicitly in onToggleMic; a
    // DisposableEffect keyed on micState would fire its onDispose the instant
    // micState flips to On and kill the feed right after it started. The pad
    // leaves through the same door: a disposed shell owns no sender.
    DisposableEffect(Unit) {
        onDispose {
            micFeed?.stop()
            speechFeed.stop()
            padSender.stop()
        }
    }
    // The pause door. A backgrounded phone cannot hold the stick the pad
    // claims: the 30 Hz sender would keep driving a duck nobody is watching,
    // so it stops here and the peer row's pad chip goes back to "send" - the
    // same tap that dialled it dials it again, and the chip never claims a
    // target the sender is not holding. The same door parks the away recap's
    // baseline - the core's lifetime counters, read from one /state - so the
    // recap measures the spell away instead of a window that has drifted.
    val shellLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val awayScope = rememberCoroutineScope()
    // The recap belongs to the return, not to the moment a sheet happens to
    // open: "while you were away" is the spell between the pause and the
    // resume, so it is measured when the app comes back. Whatever the person
    // does in the foreground afterwards is foreground work and must not slip
    // into a line that says the duck did it while it was away.
    var awaySummary by remember { mutableStateOf<String?>(null) }
    DisposableEffect(shellLifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> {
                    padSender.stop()
                    padTargetName = ""
                    // Off the main thread, joined briefly: a kill right after
                    // the pause must not lose the baseline (MainActivity.onPause
                    // joins its own save the same way).
                    val park = Thread { AwayStore.park(context, fetchRawState()) }
                    park.start()
                    try { park.join(400) } catch (_: InterruptedException) {}
                }
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    awayScope.launch {
                        var answered = false
                        var summary: String? = null
                        withContext(Dispatchers.IO) {
                            val baseline = AwayStore.baseline(context)
                            if (baseline != null) {
                                for (attempt in 0 until 3) {
                                    val state = fetchRawState()
                                    if (state != null) {
                                        answered = true
                                        summary = awayRecap(state, baseline)
                                        break
                                    }
                                    // A core that was asleep may need a
                                    // moment to answer; a slow wake-up must
                                    // not silence the recap.
                                    if (attempt < 2) delay(750)
                                }
                            }
                        }
                        // A read that never answered says nothing, so an
                        // older recap stays on screen rather than being
                        // replaced by a guess. A window with nothing in it
                        // clears the row: nothing happened away, so nothing
                        // is claimed.
                        if (answered) awaySummary = summary
                    }
                }
                else -> {}
            }
        }
        shellLifecycle.lifecycle.addObserver(observer)
        onDispose { shellLifecycle.lifecycle.removeObserver(observer) }
    }
    // The instrument is the lab, the live stage is the room. The renderer
    // cannot see a Compose sheet, so the shell tells it which surface is up
    // and the floor switches to the cold checkerboard there (STAGE_LOOK §3).
    LaunchedEffect(route) { input.instrumentOpen = route == DuckRoute.Instrument }

    val _unused = languageTick
    // Director's indicator answers "is the camera really showing" the way
    // iOS's does. MainActivity writes the availability into input.cameraActive
    // (a @Volatile plain field, outside Compose), so the shell polls it into
    // state — cheap, and the only way the overlay can recompose on it.
    var cameraActive by remember { mutableStateOf(input.cameraActive) }
    LaunchedEffect(Unit) {
        while (true) {
            cameraActive = input.cameraActive
            delay(500)
        }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Portrait is the product; landscape is the two-hand instrument and
        // demo layout. A width under 600 keeps phones (and a narrow split
        // view) in the one-thumb shell; wider surfaces keep the wide chrome.
        val portrait = maxWidth < 600.dp && maxHeight > maxWidth
        // A gesture interrupted by a rotation never reports its release, and
        // the core is not recreated. Hand the duck back neutral once whenever
        // the shell swaps between the portrait and wide compositions.
        LaunchedEffect(portrait) {
            input.vx = 0.0
            input.wz = 0.0
            core?.setHead(0.0, 0.0, 0.0, 0.0)
            core?.releaseBody()
            // A draft is measured in the old screen space, which the new
            // orientation no longer means.
            pathPoints = emptyList()
        }
        if (portrait) {
            val duck = core
            if (duck != null) {
                // The viewfinder's frame is scene, not chrome: it is drawn
                // under the column so the rail and deck stay legible.
                if (surface == Surface.Director) {
                    DirectorOverlay(duck, cameraActive, Modifier.fillMaxSize())
                }
                // A prop verb the child asked for — by touch or screen reader
                // — is a dance step while recording; the duck's own self-play
                // goes through the poll instead and never records.
                fun playProp(prop: StageProp) {
                    reactProp(prop, duck).takeIf { it.isNotEmpty() }?.let { accepted ->
                        lastSkill = accepted
                        dance.record("skill", accepted, skillLabel(accepted))
                    }
                }
                Column(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PortraitTitleBar(
                        core = duck,
                        carrying = carrying,
                        lastSkill = lastSkill,
                        behaviourRaw = behaviourRaw,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DuckTheme.Space.lg, vertical = DuckTheme.Space.sm),
                    )
                    // The stage. Steering is translation-based from wherever
                    // the thumb lands: a hidden centre-origin joystick makes
                    // a resting thumb command a reversal. In path mode the
                    // same stage draws the walk instead.
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onSizeChanged { stagePx = it },
                    ) {
                        Spacer(
                            Modifier
                                .fillMaxSize()
                                .portraitStageGesture(
                                    core = duck,
                                    input = input,
                                    carrying = carrying,
                                    stick = stick,
                                    pathActive = pathActive,
                                    onPathDraw = onPathDraw,
                                    ringOpen = { ringOpen },
                                    onLongPress = { setRing(true) },
                                    onSkillAccepted = { accepted ->
                                        lastSkill = accepted
                                        // A dance records what the child did:
                                        // a prop tap is a real verb like a
                                        // skill tile (self-play never comes
                                        // through this callback).
                                        dance.record("skill", accepted, skillLabel(accepted))
                                    },
                                    onBodyTap = handleBodyTap,
                                    onToggleSelfPlay = toggleSelfPlay,
                                )
                                // D4: the stage is one accessible element with
                                // the four actions a TalkBack user needs.
                                .semantics {
                                    contentDescription = Copy.duckStage
                                    customActions = listOf(
                                        CustomAccessibilityAction(Copy.walkStep) {
                                            pulseDrive(input, 0.6, 0.0)
                                            true
                                        },
                                        CustomAccessibilityAction(Copy.turnLeft) {
                                            pulseDrive(input, 0.0, 0.6)
                                            true
                                        },
                                        CustomAccessibilityAction(Copy.turnRight) {
                                            pulseDrive(input, 0.0, -0.6)
                                            true
                                        },
                                        CustomAccessibilityAction(Copy.petIt) {
                                            petTheDuck()
                                            true
                                        },
                                        // The floor props are scene, so a
                                        // screen reader reaches them through
                                        // the same stage element's actions.
                                        CustomAccessibilityAction(Copy.propPlayBall) {
                                            playProp(StageProp.Ball)
                                            true
                                        },
                                        CustomAccessibilityAction(Copy.propPlayHoop) {
                                            playProp(StageProp.Hoop)
                                            true
                                        },
                                        CustomAccessibilityAction(Copy.propPlayBlocks) {
                                            playProp(StageProp.Block)
                                            true
                                        },
                                        CustomAccessibilityAction(Copy.propPlayMirror) {
                                            playProp(StageProp.Mirror)
                                            true
                                        },
                                        CustomAccessibilityAction(Copy.propPlayCushion) {
                                            playProp(StageProp.Cushion)
                                            true
                                        },
                                        CustomAccessibilityAction(Copy.selfPlayAction) {
                                            toggleSelfPlay()
                                            true
                                        },
                                    )
                                },
                        )
                        // The duck's real pulse, visible: a soft amber ring, never taking a touch.
                        HeartRipple(
                            bpm = careUi?.heartBpm ?: 0.0,
                            modifier = Modifier.matchParentSize(),
                        )
                        // The room's light over the render; cold key in sleep mode.
                        // Director is a live camera frame: a warm wash and a
                        // vignette over it would tint what the lens saw, so the
                        // room light stays off there — same rule as iOS.
                        if (surface != Surface.Director) {
                            RoomLight(night = nightActive, modifier = Modifier.matchParentSize())
                        }
                        // The duck's own lamp, visible where the child acts:
                        // bound to /state.leds.color, never to a local guess.
                        StageLed(
                            name = faceUi.color,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = DuckTheme.Space.lg, end = DuckTheme.Space.lg),
                        )
                        // The floor props: scene, not chrome. They take no
                        // touches (the stage gesture reads taps against the
                        // same zones) and answer only the duck's own moves.
                        StagePropsStage(
                            cues = propCues,
                            asleep = careUi?.asleep == true,
                            selfPlay = selfPlay,
                            modifier = Modifier.matchParentSize(),
                        )
                        // The stroke is scene, not chrome: it draws over the
                        // stage and never takes a touch from the gesture.
                        if (stick == "path" || pathActive) {
                            PathOverlay(
                                drawn = pathPoints,
                                active = pathActive,
                                accepted = pathActivePoints,
                                reached = pathProgress.first,
                                origin = pathOrigin,
                                mpp = pathMpp,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                    }
                    // The one-time gesture hint lives in the column, above
                    // the rail: no magic bottom offset to drift onto a button.
                    AnimatedVisibility(visible = hintDismiss) {
                        Text(
                            Copy.firstLaunchHint,
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = DuckTheme.Type.Caption,
                            modifier = Modifier.padding(bottom = DuckTheme.Space.xs),
                        )
                    }
                    // Once the hint is gone, the same slot answers "how is it
                    // doing" — or, for a moment, what a clap or a whistle just
                    // did. The care words are derived here, not stored, so a
                    // language switch reaches the pill on the same frame.
                    val mood = careUi?.let { Copy.moodLine(it.hunger, it.mood, it.asleep) }
                    val pill = soundLine ?: mood ?: ""
                    if (!hintDismiss && pill.isNotEmpty()) {
                        Text(
                            pill,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = DuckTheme.Type.Caption,
                            modifier = Modifier
                                .padding(bottom = DuckTheme.Space.xs)
                                // D4: every event the shell voices reaches
                                // TalkBack through the same live region.
                                .semantics { liveRegion = LiveRegionMode.Polite }
                                .testTag(if (soundLine != null) "sound-pill" else "care-pill"),
                        )
                    }
                    if (sleepy && careUi?.asleep != true) {
                        PathChip(Copy.tuckIn, testTag = "tuck-in") {
                            postDuckCommand("/night", """{"on":true}""")
                            sleepy = false
                            soundLine = Copy.tuckInDone
                        }
                    }
                    // Path mode's one row: draw, walk it, clear — or the
                    // progress and the stop chip while the duck walks.
                    PathBar(
                        drawing = stick == "path" && !pathActive,
                        canGo = !pathPosting && pathWalkable(
                            pathMetres(pathPoints, stagePx) ?: emptyList(),
                        ),
                        active = pathActive,
                        reached = pathProgress.first,
                        total = pathProgress.second,
                        onGo = goPath,
                        onClear = { pathPoints = emptyList() },
                        onCancel = {
                            pathCancelRequested = true
                            postPathCancel()
                        },
                        onPostcard = if (pathPostcardReady && onPhoto != null) {
                            {
                                pathPostcardReady = false
                                onPhoto()
                            }
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DuckTheme.Space.lg),
                    )
                    // The observation HUD: a few REAL numbers the stage is
                    // running with - the same /state the instrument sheet
                    // reads, drawn over the duck instead of behind a sheet.
                    if (input.hudOn && core != null) {
                        Text(
                            "tick ${core.tickIndex()} · ${core.mode()} · mouth %.2f".format(
                                core.status().getOrNull(12) ?: 0.0,
                            ),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = DuckTheme.Type.Caption,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .padding(horizontal = DuckTheme.Space.lg)
                                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(DuckTheme.Radius.tiny))
                                .padding(horizontal = DuckTheme.Space.sm, vertical = DuckTheme.Space.xs)
                                .testTag("hud-overlay"),
                        )
                    }
                    // The second player: the right edge belongs to them -
                    // three verbs at arm's length while player one drives.
                    if (input.p2On && core != null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
                        Row(
                            Modifier.padding(end = DuckTheme.Space.sm),
                            horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.xs),
                        ) {
                            ButtonChip(Copy.bigButtonAction(0), "p2-pet") {
                                petTheDuck()
                            }
                            ButtonChip(Copy.bigButtonAction(2), "p2-quack") { ringTheBell() }
                            ButtonChip(Copy.bigButtonAction(3), "p2-sit") { core.sit() }
                        }
                        }
                    }
                    DuckShelf(
                        hunger = careUi?.hunger ?: 0.0,
                        carrying = carrying,
                        onFeed = requestFeed,
                        onSkills = { setRing(true) },
                        onQuack = ringTheBell,
                        onGrab = {
                            val next = !carrying
                            carrying = next
                            core.carry(0.0, 0.0, 0.0, next)
                        },
                        onMore = { open(DuckRoute.More) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DuckTheme.Space.sm, vertical = DuckTheme.Space.sm),
                    )
                }
                // Direction A: the wall carries the clock (time machine) and
                // the brass gauge (readings), floating over the room.
                Column(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(y = 70.dp)
                        .padding(end = DuckTheme.Space.xs),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.xs),
                ) {
                    DuckWallClock(
                        onOpen = { open(DuckRoute.Instrument) },
                        onHold = { duck.setPaused(true) },
                    )
                    DuckWallGauge(onOpen = { open(DuckRoute.Instrument) })
                }
            }
        } else {
            // Driving: a drag on the scene becomes the twist the real pad sends.
            // While the duck is held, the same drag moves the hand — a carry is an
            // external force, and the pickup classifier decides what the policy
            // does about it. In path mode the drag draws instead: the same
            // collector the portrait stage feeds, one behaviour in both
            // orientations (a stroke is a walk). The wide layout has no tap
            // detector, so a waypoint only ever comes from a stroke here.
            Box(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { stagePx = it }
                    .pointerInput(core, carrying, stick, pathActive) {
                        val duck = core ?: return@pointerInput
                        var start = Offset.Zero
                        detectDragGestures(
                            onDragStart = {
                                start = it
                                if (stick == "path" && !pathActive && !carrying && !ringOpen) {
                                    onPathDraw(it)
                                }
                            },
                            onDrag = { change, _ ->
                                // The skill ring is up: no carry, no drive
                                // while it is.
                                if (ringOpen) {
                                    input.vx = 0.0
                                    input.wz = 0.0
                                    return@detectDragGestures
                                }
                                change.consume()
                                val width = size.width.toFloat().coerceAtLeast(1f)
                                val height = size.height.toFloat().coerceAtLeast(1f)
                                if (carrying) {
                                    val dx = (change.position.x - start.x) / (width * 0.5f)
                                    val dy = (change.position.y - start.y) / (height * 0.5f)
                                    duck.carry(dx * 0.35, 0.0, -dy * 0.30, true)
                                    return@detectDragGestures
                                }
                                val dx = (change.position.x - width * 0.5f) / (width * 0.5f)
                                val dy = (change.position.y - height * 0.52f) / (height * 0.5f)
                                if (stick == "path" && !pathActive) {
                                    // Drawing, not steering. While the duck
                                    // walks the path the drag is an external
                                    // twist again — the branch below runs, and
                                    // the core hands the walk back to the
                                    // child's hand.
                                    onPathDraw(change.position)
                                } else when (stick) {
                                    "head" -> duck.setHead(
                                        0.0,
                                        dy.toDouble() * 0.6,
                                        dx.toDouble() * 1.2,
                                        0.0,
                                    )
                                    "body" -> duck.setBody(-dy.toDouble() * 0.05, dx.toDouble() * 0.12, 0.0)
                                    else -> {
                                        val forward = -dy
                                        input.vx = deadzone(forward.toFloat()).toDouble() * 0.4
                                        input.wz = -deadzone(dx.toFloat()).toDouble() * 1.0
                                    }
                                }
                            },
                            onDragEnd = {
                                if (!carrying) {
                                    input.vx = 0.0
                                    input.wz = 0.0
                                    // Leaving a mode puts back what it moved. The
                                    // body release is a different call: setting
                                    // (0,0,0) starts holding nominal, and a held
                                    // pose zeroes the twist for good.
                                    duck.setHead(0.0, 0.0, 0.0, 0.0)
                                    duck.releaseBody()
                                }
                            },
                            onDragCancel = {
                                if (!carrying) {
                                    input.vx = 0.0
                                    input.wz = 0.0
                                    duck.setHead(0.0, 0.0, 0.0, 0.0)
                                    duck.releaseBody()
                                }
                            },
                        )
                    }
                    // A tap on the duck is a touch on its body, by part:
                    // head = a curious look, belly = a coo (pet), feet = a
                    // kick — the same zones and the same real reactions as
                    // iOS. Taps outside the duck do nothing (drive is a drag),
                    // and path mode / carrying / the ring own their gestures.
                    .pointerInput(core, stick, pathActive, ringOpen, carrying) {
                        val duck = core ?: return@pointerInput
                        detectTapGestures { offset ->
                            if (ringOpen || carrying || (stick == "path" && !pathActive)) {
                                return@detectTapGestures
                            }
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val x = offset.x / w
                            val y = offset.y / h
                            if (x < 0.25f || x > 0.75f || y < 0.33f || y > 0.68f) {
                                return@detectTapGestures
                            }
                            // One body map for portrait and landscape.
                            handleBodyTap(x, y)
                        }
                    }
                    // The same 0.35 s hold as portrait: hold still on the scene
                    // and the ring comes up. A drag cancels it (the drag
                    // detector consumes movement), so driving never opens it.
                    .sceneLongPress(enabled = core != null) { setRing(true) },
            )

            // The stroke the wide layout draws, and the walk it becomes —
            // scene, not chrome, so it never takes a touch from the drag.
            if (stick == "path" || pathActive) {
                PathOverlay(
                    drawn = pathPoints,
                    active = pathActive,
                    accepted = pathActivePoints,
                    reached = pathProgress.first,
                    origin = pathOrigin,
                    mpp = pathMpp,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (surface != Surface.Director) {
                // The same room light the portrait stage carries: the wide
                // layout was missing it, so a sleeping duck had no cold key.
                RoomLight(night = nightActive, modifier = Modifier.fillMaxSize())
            }
            if (surface == Surface.Director) {
                DirectorOverlay(core, cameraActive, Modifier.fillMaxSize())
            }

            // Path mode's row, the same one the portrait rail hosts, under the
            // top bar so the thumb clusters in the corners keep their space.
            PathBar(
                drawing = stick == "path" && !pathActive,
                canGo = !pathPosting && pathWalkable(
                    pathMetres(pathPoints, stagePx) ?: emptyList(),
                ),
                active = pathActive,
                reached = pathProgress.first,
                total = pathProgress.second,
                onGo = goPath,
                onClear = { pathPoints = emptyList() },
                onCancel = {
                    pathCancelRequested = true
                    postPathCancel()
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .systemBarsPadding()
                    .padding(top = DuckTheme.Space.xxxl, start = DuckTheme.Space.md, end = DuckTheme.Space.md)
                    .fillMaxWidth(),
            )

            // Top bar: the duck's state, and ONE menu. Six text chips in a row
            // was a desktop panel crammed onto a phone: on a small landscape
            // screen they ran off the edge and nothing was legible. The stick
            // modes, the surface, the language and the flashlight now live in a
            // menu that a thumb can open.
            TopBar(
                core = core,
                carrying = carrying,
                lastSkill = lastSkill,
                behaviourRaw = behaviourRaw,
                menuOpen = menuOpen,
                onMenuOpen = { menuOpen = it },
                onStick = { stick = it },
                onSurface = onSurface,
                onFlashlight = toggleFlashlight,
                onRules = { open(DuckRoute.Rules) },
                onDance = { open(DuckRoute.Dance) },
                onPeers = { open(DuckRoute.Peers) },
                onAI = { open(DuckRoute.AI) },
                onLanguage = { flipLanguage() },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    // Fullscreen theme: keep the menu out of the display cutout.
                    .systemBarsPadding()
                    .padding(DuckTheme.Space.md),
            )

        // Bottom bar: the duck itself is the primary control, so the one
        // action that needs the thumb gets it — the rest are one row of
        // small targets on the other side.
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .systemBarsPadding()
                .padding(DuckTheme.Space.md),
            horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
        ) {
            RoundChip(Copy.time, size = 48.dp, testTag = "duck-time") { open(DuckRoute.Instrument) }
            RoundChip(Copy.skills, size = 48.dp, testTag = "duck-skills") { setRing(true) }
            core?.let { duck ->
                WheeeChip(
                    Copy.quack,
                    testTag = "duck-quack",
                    onTap = { ringTheBell() },
                    onHold = { onWheee?.invoke(it) },
                )
            }
            // A treat on the floor: the official ground-pick peck, counted
            // in the life record. POST /feed; the loop refuses when busy.
            RoundChip(Copy.feed, size = 48.dp, testTag = "duck-feed") { requestFeed() }
        }
        // Pick the duck up or put it down: the biggest target on screen, in
        // the corner a thumb reaches first.
        core?.let { duck ->
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .systemBarsPadding()
                    .padding(DuckTheme.Space.md),
            ) {
                RoundChip(
                    if (carrying) Copy.putDown else Copy.grab,
                    size = 62.dp,
                    selected = carrying,
                    testTag = "duck-grab",
                ) {
                    carrying = !carrying
                    if (carrying) duck.carry(0.0, 0.0, 0.0, true) else duck.carry(0.0, 0.0, 0.0, false)
                }
            }
        }

        // First-launch hint: one small centered caption above the bottom bar,
        // shown once (SharedPreferences flag) and fading out after 4 s.
        // AnimatedVisibility's default enter/exit are a fade, so no explicit
        // transition is needed; the timer only flips the flag off.
        AnimatedVisibility(
            visible = hintDismiss && core != null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = DuckTheme.Space.xxxl),
        ) {
            Text(
                Copy.firstLaunchHint,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = DuckTheme.Type.Caption,
            )
        }

        }

        // The Director shutter: one tap reads the frame on screen back, puts
        // it over the camera still (or over the studio when there is no
        // camera) and opens the preview. Outside the portrait/landscape
        // branches: the camera exists in both.
        if (surface == Surface.Director && core != null && onPhoto != null) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .systemBarsPadding()
                    .padding(top = DuckTheme.Space.xxxl, end = DuckTheme.Space.lg),
            ) {
                RoundChip(
                    Copy.photoShort,
                    size = 64.dp,
                    selected = true,
                    selectedColor = Color.White.copy(alpha = 0.28f),
                    testTag = "duck-photo",
                    onClick = onPhoto,
                )
            }
        }

        // The ring is shell-wide: portrait anchors it to the bottom (the duck
        // above it stays visible), landscape keeps the centred card.
        if (ringOpen && core != null) {
            SkillRing(
                skills = skills,
                bottomAnchored = portrait,
                onPick = { name ->
                    val accepted = when (name) {
                        "sit" -> core.sit() == 0
                        "ground_pick" -> core.groundPick() == 0
                        else -> core.skill(name) != 0
                    }
                    // Only a verb the core really took becomes a dance step:
                    // a refusal is not a move, and retrying must not leave a
                    // phantom step in an open recording.
                    if (accepted) {
                        dance.record("skill", name, skillLabel(name))
                        lastSkill = name
                    }
                    setRing(false)
                },
                onClose = { setRing(false) },
            )
        }
    }

    if (route == DuckRoute.Instrument && core != null) {
        InstrumentSheet(
            core,
            input = input,
            micState = micState,
            flashlightState = flashlightState,
            ledColor = faceUi.color,
            onFlashlight = toggleFlashlight,
            onLedColor = setFlashlightColor,
            speechFeed = speechFeed,
            petSoundStaged = petSoundStaged,
            onToggleSpeech = {
                when (speechFeed.state) {
                    SpeechState.Off, SpeechState.Denied, SpeechState.Unavailable -> {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            speechFeed.start()
                        } else {
                            voiceLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                    SpeechState.Listening -> speechFeed.stop()
                }
            },
            onToggleMic = toggleMic,
            quests = quests,
            // The recap of the spell away, measured by the shell when the app
            // came back: the sheet only shows what the shell already knows.
            awaySummary = awaySummary,
            // One sheet at a time, like the More drawer: the instrument
            // closes itself before handing over, or two ModalBottomSheets
            // stack with two scrims and two back behaviors (P1-20).
            onPostcards = { open(DuckRoute.Postcards) },
            onDex = { open(DuckRoute.Dex) },
            onDiary = { open(DuckRoute.Diary) },
        ) { closeSheet() }
    }

    if (route == DuckRoute.Diary) {
        DiarySheet(onClose = { closeSheet() })
    }

    if (route == DuckRoute.Dex) {
        CollectionSheet(onClose = { closeSheet() })
    }

    if (route == DuckRoute.Postcards) {
        PostcardsSheet(
            onClose = { closeSheet() },
            onOpenDirector = { closeSheet(); onSurface(Surface.Director) },
        )
    }

    if (route == DuckRoute.Progress) {
        QuestsSheet(quests, onClose = { closeSheet() })
    }

    // The More drawer: every row is one tap from Live. Rows that open a
    // sheet close the drawer first (one sheet at a time, like the shell).
    if (route == DuckRoute.More) {
        MoreSheet(
            board = quests,
            peers = peers,
            aiConfig = aiConfig,
            nightActive = nightActive,
            twoPlayerOn = input.p2On,
            stick = stick,
            onPath = {
                stick = "path"
                core?.setHead(0.0, 0.0, 0.0, 0.0)
                core?.releaseBody()
                closeSheet()
            },
            onOpen = { open(it) },
            onNight = {
                postDuckCommand(
                    "/night",
                    org.json.JSONObject().put("on", !nightActive).toString(),
                )
            },
            onTwoPlayer = { input.p2On = !input.p2On },
            onClose = { closeSheet() },
        )
    }

    if (route == DuckRoute.PlayMore) {
        PlayMoreSheet(
            core = core,
            quests = quests,
            input = input,
            micState = micState,
            onToggleMic = toggleMic,
            stick = stick,
            surfaceIsDirector = surface == Surface.Director,
            onToggleDirector = {
                onSurface(if (surface == Surface.Director) Surface.Live else Surface.Director)
            },
            onMode = { mode ->
                stick = mode
                core?.setHead(0.0, 0.0, 0.0, 0.0)
                core?.releaseBody()
            },
            onClose = { closeSheet() },
        )
    }

    if (route == DuckRoute.DuckPanel) {
        DuckPanelSheet(
            flashlightState = flashlightState,
            ledColor = faceUi.color,
            onFlashlight = toggleFlashlight,
            onLanguage = { flipLanguage() },
            onOpen = { open(it) },
            onClose = { closeSheet() },
        )
    }

    if (route == DuckRoute.Tools) {
        ToolsSheet(
            input = input,
            depth = DepthStatus.last,
            onOpen = { open(it) },
            onClose = { closeSheet() },
        )
    }

    if (route == DuckRoute.Modes) {
        ModeDialog(
            current = stick,
            onPick = { mode ->
                stick = mode
                core?.setHead(0.0, 0.0, 0.0, 0.0)
                core?.releaseBody()
                closeSheet()
            },
            onClose = { closeSheet() },
        )
    }

    if (route == DuckRoute.Dance && core != null) {
        DanceSheet(
            studio = dance,
            onSkill = { name ->
                val accepted = when (name) {
                    "sit" -> core.sit() == 0
                    "ground_pick" -> core.groundPick() == 0
                    else -> core.skill(name) != 0
                }
                if (accepted) {
                    dance.record("skill", name, skillLabel(name))
                }
            },
            onSound = { tag ->
                dance.record("sound", tag, tag)
                // The step's own tag, through the core's voice door — not a
                // fixed chirp that would make every sound step the same.
                core.queueSound(tag)
            },
            onFeed = requestFeed,
            onLight = { color ->
                dance.record("light", color, color)
                // The duck's own LED: the same client intent a rule uses.
                postDuckCommand(
                    "/flashlight",
                    """{"toggle":false,"on":${color != "off"},"color":"$color"}""",
                )
            },
            onClose = { closeSheet() },
        )
    }

    if (route == DuckRoute.Big && core != null) {
        BigButtonsSheet(
            onPet = petTheDuck,
            onFeed = requestFeed,
            onQuack = ringTheBell,
            onSit = { core.sit() },
            onClose = { closeSheet() },
            care = careUi,
        )
    }

    if (route == DuckRoute.Rules && core != null) {
        RulesSheet(studio = dance, onClose = { closeSheet() })
    }

    if (route == DuckRoute.Peers) {
        PeersSheet(
            peers = peers,
            onStart = { startPeers(context, android.os.Build.MODEL) },
            onGreet = { id -> greetPeer(context, id) },
            onPad = { peer ->
                if (padSender.active) {
                    padSender.stop()
                    padTargetName = ""
                } else if (padSender.start(peer.addr)) {
                    padTargetName = peer.name
                }
            },
            onPadTarget = padTargetName,
            onPair = { code, id ->
                // The pair code is a shared secret both phones keep; saving
                // it here lets the core be re-armed after a relaunch.
                context.getSharedPreferences("duck", android.content.Context.MODE_PRIVATE)
                    .edit().putString("pair_code", code).apply()
                Thread {
                    postDuckCommand(
                        "/peers/pair",
                        org.json.JSONObject()
                            .put("code", code)
                            .apply { if (id != null) put("id", id) }
                            .toString(),
                    )
                }.start()
            },
            onNetPad = { on -> postDuckCommand("/pad", """{"on":$on}""") },
            onClose = { closeSheet() },
        )
    }

    if (route == DuckRoute.AI) {
        AISheet(
            config = aiConfig,
            status = aiStatus,
            decision = aiDecision,
            error = aiError,
            onSave = { config ->
                aiConfig = config
                AIStore.save(context, config)
                aiStatus = if (config.enabled) Copy.aiOn else Copy.aiOff
                aiError = null
            },
            onThink = { config ->
                aiConfig = config
                AIStore.save(context, config)
                lastAIThink = System.currentTimeMillis()
                thinkAI()
            },
            onClose = { closeSheet() },
        )
    }
}

/** The user's own model: endpoint, key and how often it may decide. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AISheet(
    config: AIConfig,
    status: String,
    decision: String,
    error: String?,
    onSave: (AIConfig) -> Unit,
    onThink: (AIConfig) -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var enabled by remember { mutableStateOf(config.enabled) }
    var endpoint by remember { mutableStateOf(config.endpoint) }
    var model by remember { mutableStateOf(config.model) }
    var key by remember { mutableStateOf(config.key) }
    var interval by remember { mutableStateOf(config.interval.toString()) }
    var persona by remember { mutableStateOf(config.persona) }
    val current: () -> AIConfig = {
        AIConfig(
            enabled = enabled,
            endpoint = endpoint,
            model = model,
            key = key,
            interval = interval.toIntOrNull()?.coerceIn(10, 300) ?: 30,
            persona = persona,
        )
    }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = CabinetTray,
    ) {
        // The header rides above the scroll (D4 swipe rule): at 2x fonts an
        // IME or a focus pull can scroll the body, and a scrolled-away title
        // is no focus anchor and no close.
        Column(Modifier.padding(horizontal = DuckTheme.Space.xl)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    Copy.ai,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = DuckTheme.Type.Title,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai-title").duckSheetFirstFocus(),
                )
                CloseChip("ai-close", onClose)
            }
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = DuckTheme.Space.xl),
                verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
            ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Copy.ai, color = Color.White, fontSize = DuckTheme.Type.Label)
                Spacer(Modifier.weight(1f))
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            OutlinedTextField(
                value = endpoint,
                onValueChange = { endpoint = it },
                label = { Text(Copy.aiEndpoint) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai-endpoint"),
            )
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text(Copy.aiModel) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai-model"),
            )
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                label = { Text(Copy.aiKey) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai-key"),
            )
            OutlinedTextField(
                value = persona,
                onValueChange = { persona = it },
                label = { Text(Copy.aiPersona) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai-persona"),
            )
            OutlinedTextField(
                value = interval,
                onValueChange = { interval = it },
                label = { Text(Copy.aiInterval) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai-interval"),
            )
            DuckChipWrap {
                ButtonChip(Copy.aiSave, "ai-save") { onSave(current()) }
                ButtonChip(Copy.aiThinkNow, "ai-think") { onThink(current()) }
            }
            if (status.isNotEmpty()) {
                Text(
                    status,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = DuckTheme.Type.Caption,
                    modifier = Modifier.testTag("ai-status"),
                )
            }
            if (error != null) {
                Text(error, color = DuckTheme.StateWarn, fontSize = DuckTheme.Type.Caption)
            }
            if (decision.isNotEmpty()) {
                Text(
                    decision,
                    color = DuckTheme.AccentData,
                    fontSize = DuckTheme.Type.Caption,
                    modifier = Modifier.testTag("ai-decision"),
                )
            }
            Text(Copy.aiHint, color = Color.White.copy(alpha = 0.5f), fontSize = DuckTheme.Type.Micro)
            Text(Copy.aiNote, color = Color.White.copy(alpha = 0.4f), fontSize = DuckTheme.Type.Micro)
            VoiceChatSection(config = current())
            }
        }
    }
}

/**
 * Other ducks on this Wi-Fi. Discovery is the core's UDP announce; the list
 * updates from /state while this sheet is open. A greeting is one of the
 * duck's social reactions, and the answer comes back as "X answered!". A
 * gift is a treat or a cheer aimed at one duck, sent through /peers/gift.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeersSheet(
    peers: PeersUi,
    onStart: () -> Unit,
    onGreet: (String?) -> Unit,
    onPair: (String, String?) -> Unit,
    onPad: (PeerUi) -> Unit,
    onPadTarget: String,
    onNetPad: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // One gift on the wire; the POST is IO-bound and a refusal is the core's
    // to say, so the sheet stays as it was either way.
    val sendGift: (String, String, String) -> Unit = { id, gift, value ->
        scope.launch {
            withContext(Dispatchers.IO) {
                try {
                    postJson(
                        "/peers/gift",
                        org.json.JSONObject()
                            .put("id", id)
                            .put("gift", gift)
                            .put("value", value)
                            .toString(),
                    )
                } catch (_: Throwable) {
                }
            }
        }
    }
    // A chorus is for the room: the default two official moves, posted on IO
    // like a gift. The core broadcasts and starts the shared countdown.
    val startChorus: () -> Unit = {
        scope.launch {
            withContext(Dispatchers.IO) {
                try {
                    postJson("/chorus", "{}")
                } catch (_: Throwable) {
                }
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = CabinetTray,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(DuckTheme.Space.xl),
            verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.md),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        Copy.peers,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = DuckTheme.Type.Title,
                        modifier = Modifier.testTag("peers-title").duckSheetFirstFocus(),
                    )
                    if (peers.name.isNotEmpty()) {
                        Text(
                            "${Copy.name} · ${peers.name}",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = DuckTheme.Type.Caption,
                        )
                    }
                }
                CloseChip("peers-close", onClose)
            }
            var netPadOn by remember { mutableStateOf(false) }
    val pairContext = LocalContext.current
    var pairCode by remember {
        mutableStateOf(
            pairContext.getSharedPreferences("duck", android.content.Context.MODE_PRIVATE)
                .getString("pair_code", "") ?: "",
        )
    }
    OutlinedTextField(
        value = pairCode,
        onValueChange = { text -> pairCode = text.filter { it.isDigit() }.take(6) },
        label = { Text(Copy.pairCode) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("peers-pair-code"),
    )
    Text(
        Copy.pairNote,
        color = Color.White.copy(alpha = 0.6f),
        fontSize = DuckTheme.Type.Micro,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(Copy.netPad, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Caption)
        Spacer(Modifier.size(8.dp))
        ButtonChip(
            if (netPadOn) Copy.stateOn else Copy.stateOff,
            "peers-netpad",
        ) {
            netPadOn = !netPadOn
            onNetPad(netPadOn)
        }
    }
    Text(
        Copy.netPadNote,
        color = Color.White.copy(alpha = 0.6f),
        fontSize = DuckTheme.Type.Micro,
    )
    // The same mic disclosure the instrument sheet carries (iOS shows
    // voiceNote in both its PeersSheet and its instrument): the room's
    // voice path records locally and hands the words to the duck only.
    Text(
        Copy.voiceNote,
        color = Color.White.copy(alpha = 0.55f),
        fontSize = DuckTheme.Type.Micro,
    )

    if (peers.peers.isEmpty()) {
        DuckEmptyState(
            title = Copy.peersEmpty,
            actionTitle = Copy.emptyRetryAction,
            onAction = onStart,
            testTag = "peers-empty",
        )
    } else {
        peers.peers.forEachIndexed { index, peer ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(DuckTheme.Radius.thumb))
                    .padding(horizontal = DuckTheme.Space.md, vertical = DuckTheme.Space.sm),
                verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(
                                if (peer.replied) DuckTheme.StateGood else DuckTheme.AccentData,
                                CircleShape,
                            ),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            peer.name,
                            color = Color.White,
                            fontSize = DuckTheme.Type.Label,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("peer-row-$index"),
                        )
                        Text(
                            if (peer.replied) Copy.peerRepliedLabel else Copy.peerNew,
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = DuckTheme.Type.Micro,
                        )
                    }
                    if (!peer.paired) {
                        ButtonChip(Copy.pairCode, "peer-pair-$index") {
                            if (pairCode.length == 6) onPair(pairCode, peer.id)
                        }
                    }
                    ButtonChip(Copy.peerSayHi, "peer-greet-$index") { onGreet(peer.id) }
                }
                // Gifts in the greeting's own chip language: a treat
                // feeds through the real peck, a cheer runs the
                // official excited timeline on the other duck.
                DuckChipWrap {
                    ButtonChip(Copy.giftTreat, "gift-treat-${peer.id}") {
                        sendGift(peer.id, "treat", "")
                    }
                    ButtonChip(Copy.giftEmotion, "gift-emotion-${peer.id}") {
                        sendGift(peer.id, "emotion", "excited")
                    }
                    // This phone as the official pad, aimed at THIS
                    // paired neighbour. One tap dials, one stops.
                    if (peer.paired && peer.addr.isNotEmpty()) {
                        ButtonChip(
                            if (onPadTarget == peer.name) Copy.padTarget else Copy.padSender,
                            "pad-send-${peer.id}",
                        ) { onPad(peer) }
                    }
                }
            }
        }
        ButtonChip(Copy.peerSayAll, "peer-greet-all") { onGreet(null) }
        if (pairCode.length == 6) {
            ButtonChip(Copy.pairCode, "peers-pair-code-set") { onPair(pairCode, null) }
        }
    }
    // A lone duck sees the ensemble and the chorus as disabled affordances
    // rather than losing the idea of them (IA-4): the meeting's call was
    // "disabled when alone, never gone". PathChip carries the enabled face;
    // the click stays wired and simply does nothing while disabled.
    val canEnsemble = peers.peers.isNotEmpty()
    val sendEnsemble: (List<String>, List<String>) -> Unit = { moves, sounds ->
        val body = org.json.JSONObject()
            .put("moves", org.json.JSONArray(moves))
            .put("sounds", org.json.JSONArray(sounds))
        Thread { postDuckCommand("/ensemble", body.toString()) }.start()
    }
    DuckChipWrap {
        PathChip(Copy.formation, enabled = canEnsemble, testTag = "ensemble-formation") {
            sendEnsemble(listOf("laugh", "yes_fast", "excited", "curious"), emptyList())
        }
        PathChip(Copy.roleDance, enabled = canEnsemble, testTag = "ensemble-roles") {
            sendEnsemble(listOf("laugh", "yes_fast", "excited", "curious", "sad", "inquire"), emptyList())
        }
        PathChip(Copy.voiceChoir, enabled = canEnsemble, testTag = "ensemble-choir") {
            sendEnsemble(listOf("laugh", "curious"), listOf("chirp", "coo", "greet", "inquire"))
        }
    }
    // A chorus needs someone to sing with: a lone duck sees the
    // disabled affordance rather than losing the idea of it.
    PathChip(
        Copy.chorus,
        enabled = canEnsemble,
        testTag = "chorus-start",
    ) { startChorus() }
    if (peers.name.isEmpty()) {
        ButtonChip(Copy.peerFind, "peers-start") { onStart() }
    }
        }
    }
}

/**
 * The block program, edited as big chips: when a clap/whistle/pet happens,
 * make the duck do one of its own moves, moods or sounds. Every edit is POSTed
 * to the core, which runs it; the shell keeps the copy across launches.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RulesSheet(studio: DanceStudio, onClose: () -> Unit) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var rules by remember { mutableStateOf(emptyList<RuleUi>()) }
    var journal by remember { mutableStateOf(emptyList<String>()) }
    var creationsNote by remember { mutableStateOf("") }
    // Whether the core's own program has been read. Until it has, the list
    // here is not the duck's program but the default empty one, and merging
    // an import into it would replace everything the child built.
    var rulesLoaded by remember { mutableStateOf(false) }
    var trigger by remember { mutableStateOf("clap") }
    var action by remember { mutableStateOf("skill") }
    var value by remember { mutableStateOf("roulade") }
    LaunchedEffect(Unit) {
        journal = RuleJournal.load(context)
        withContext(Dispatchers.IO) { fetchRules() }?.let {
            rules = it
            rulesLoaded = true
        }
    }
    // Show the new program at once, then keep it only if the core took it.
    // A refusal puts the old program back and says so: the editor must never
    // show blocks the duck is not running.
    fun applyRules(next: List<RuleUi>) {
        val previous = rules
        rules = next
        saveRules(context, next) { accepted ->
            if (!accepted) {
                rules = previous
                Toast.makeText(context, Copy.rulesRefusedText, Toast.LENGTH_LONG).show()
            }
        }
    }
    val triggers = listOf("clap", "whistle", "pet", "timer")
    var timerPeriod by remember { mutableStateOf(60) }
    val kinds = listOf("skill", "emotion", "sound", "light")
    val values = when (action) {
        "skill" -> listOf("roulade", "kick_left", "kick_right", "sit", "ground_pick")
        "light" -> listOf("red", "green", "blue", "yellow", "cyan", "magenta", "white", "off")
        "emotion" -> listOf(
            "excited", "laugh", "curious", "yes", "no", "sad", "angry",
            "defiant", "impatient", "mock", "mmh", "yes_fast", "devastated",
        )
        else -> listOf("chirp", "coo", "greet", "inquire", "peck", "alarm")
    }
    LaunchedEffect(action) {
        // A prop pick sets both at once; only a kind change that leaves the
        // old value meaningless resets it.
        if (value !in values) value = values.first()
    }
    // One paste action for both the empty state and its own chip.
    val pasteClip: () -> Unit = {
        pasteRulesFromClip(context, rules, rulesLoaded, ::applyRules)
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = CabinetTray,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(DuckTheme.Space.xl),
            verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.md),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    Copy.blocks,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = DuckTheme.Type.Title,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rules-title").duckSheetFirstFocus(),
                )
                CloseChip("rules-close", onClose)
            }
            if (rules.isEmpty()) {
                DuckEmptyState(
                    title = Copy.rulesEmpty,
                    actionTitle = Copy.rulesPaste,
                    onAction = pasteClip,
                    testTag = "rules-empty",
                )
            }
            // A program travels between phones as text: the share sheet
            // carries the versioned document, paste reads one back and
            // merges it into what the child already built.
            DuckChipWrap {
                ButtonChip(Copy.rulesShare, "rules-share") {
                    if (rules.isNotEmpty()) {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, rulesShareText(rules))
                        context.startActivity(
                            android.content.Intent.createChooser(send, Copy.rulesShare),
                        )
                    }
                }
                ButtonChip(Copy.rulesPaste, "rules-paste") { pasteClip() }
            }
            rules.forEachIndexed { index, rule ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            DuckTheme.BgSurface,
                            RoundedCornerShape(DuckTheme.Radius.thumb),
                        )
                        .padding(horizontal = DuckTheme.Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
                ) {
                    Text(
                        "${Copy.ruleWhen} ${Copy.ruleTrigger(rule.trigger)} → " +
                            when (rule.action) {
                                "sound" -> rule.value
                                "light" -> Copy.lightColour(rule.value)
                                else -> skillLabel(rule.value)
                            } +
                            rule.then.takeIf { it.isNotEmpty() }
                                ?.joinToString(" + ") {
                                    if (it.action == "sound") it.value else skillLabel(it.value)
                                }
                                ?.let { " + $it" }.orEmpty() +
                            if (rule.trigger == "timer") {
                                rule.periodS?.let { " · ${Copy.ruleEvery(it)}" } ?: ""
                            } else {
                                ""
                            },
                        color = Color.White,
                        fontSize = DuckTheme.Type.Label,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = DuckTheme.Space.md)
                            .testTag("rule-$index"),
                    )
                    CloseChip("rule-delete-$index", {
                        applyRules(rules.filterIndexed { at, _ -> at != index })
                    })
                }
            }
            if (journal.isNotEmpty()) {
                Text(
                    Copy.ruleJournal,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = DuckTheme.Type.Caption,
                    fontWeight = FontWeight.SemiBold,
                )
                journal.forEach { line ->
                    Text(
                        line,
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = DuckTheme.Type.Caption,
                        modifier = Modifier.testTag("rule-journal-line"),
                    )
                }
            }
            Text(
                Copy.creations,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = DuckTheme.Type.Caption,
                fontWeight = FontWeight.SemiBold,
            )
            if (creationsNote.isNotEmpty()) {
                Text(
                    creationsNote,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = DuckTheme.Type.Micro,
                    modifier = Modifier.testTag("creations-note"),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
            ) {
                ButtonChip(Copy.creationsExport, "creations-export") {
                    val text = exportCreations(studio, rules)
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, text)
                    context.startActivity(Intent.createChooser(send, Copy.creations))
                }
                ButtonChip(Copy.creationsImport, "creations-import") {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as android.content.ClipboardManager
                    val text = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                    val imported = importCreations(studio, text)
                    creationsNote = when {
                        imported == null -> Copy.creationsFailed
                        // A dances-only document must not touch the program.
                        imported.isEmpty() -> Copy.creationsDone
                        // Never merge into a program we have not read yet:
                        // the paste path refuses this same state and posts
                        // nothing, so an early import cannot wipe the child's
                        // blocks by merging into an empty in-memory list.
                        !rulesLoaded -> Copy.rulesNotReady
                        else -> {
                            applyRules(mergeRules(rules, imported))
                            Copy.creationsDone
                        }
                    }
                }
            }
            Text(
                Copy.ruleGuide,
                color = Color.White.copy(alpha = 0.45f),
                fontSize = DuckTheme.Type.Micro,
                modifier = Modifier.testTag("rule-guide"),
            )
            Text(Copy.ruleWhen, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Label)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
            ) {
                triggers.forEach { option ->
                    RuleChip(
                        Copy.ruleTrigger(option),
                        "rule-trigger-$option",
                        trigger == option,
                    ) { trigger = option }
                }
            }
            if (trigger == "timer") {
                // The WHEN, in the duck's own clock: four honest beats.
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
                ) {
                    listOf(30, 60, 120, 300).forEach { seconds ->
                        RuleChip(
                            "${seconds}s",
                            "rule-timer-$seconds",
                            timerPeriod == seconds,
                        ) { timerPeriod = seconds }
                    }
                }
            }
            // "Test" is never a fake trigger: it says which real input proves
            // the rule, and the journal above shows it firing for real.
            Text(
                when (trigger) {
                    "pet" -> Copy.ruleTestPet
                    "clap" -> Copy.ruleTestClap
                    "whistle" -> Copy.ruleTestWhistle
                    "timer" -> Copy.ruleTestTimer
                    else -> ""
                },
                color = Color.White.copy(alpha = 0.5f),
                fontSize = DuckTheme.Type.Micro,
                modifier = Modifier.testTag("rule-trigger-hint"),
            )
            Text(Copy.ruleThen, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Label)
            // The five floor props as one-tap actions: the child writes
            // "clap -> kick the ball" without learning a wire name. Each
            // pick is an existing action/value pair.
            Text(Copy.ruleProps, color = Color.White.copy(alpha = 0.6f), fontSize = DuckTheme.Type.Caption)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
            ) {
                RULE_PROP_PICKS.forEach { pick ->
                    RuleChip(
                        when (pick.id) {
                            "ball" -> Copy.propPlayBall
                            "hoop" -> Copy.propPlayHoop
                            "block" -> Copy.propPlayBlocks
                            "cushion" -> Copy.propPlayCushion
                            else -> Copy.propPlayMirror
                        },
                        "rule-prop-${pick.id}",
                        action == pick.action && value == pick.value,
                    ) {
                        if (action != pick.action) action = pick.action
                        value = pick.value
                    }
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
            ) {
                kinds.forEach { option ->
                    RuleChip(
                        Copy.ruleKind(option),
                        "rule-kind-$option",
                        action == option,
                    ) { action = option }
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
            ) {
                values.forEach { option ->
                    RuleChip(
                        when (action) {
                            "sound" -> option
                            "light" -> Copy.lightColour(option)
                            else -> skillLabel(option)
                        },
                        "rule-value-$option",
                        value == option,
                    ) { value = option }
                }
            }
            var chain by remember { mutableStateOf(emptyList<RuleStep>()) }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    Copy.ruleChain,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = DuckTheme.Type.Caption,
                )
                Spacer(Modifier.weight(1f))
                ButtonChip(Copy.ruleChainAdd, "rule-chain-add") {
                    if (chain.size < 4) chain = chain + RuleStep(action, value)
                }
            }
            if (chain.isNotEmpty()) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.xs),
                ) {
                    chain.forEachIndexed { index, step ->
                        RuleChip(
                            if (step.action == "sound") step.value else skillLabel(step.value),
                            "rule-chain-$index",
                            false,
                        ) { chain = chain.filterIndexed { at, _ -> at != index } }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${rules.size}/8",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = DuckTheme.Type.Micro,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.weight(1f))
                ButtonChip(
                    if (rules.size >= 8) Copy.ruleLimit else Copy.addRule,
                    "rule-add",
                ) {
                    if (rules.size < 8) {
                        applyRules(rules + RuleUi(trigger, action, value, chain, periodS = if (trigger == "timer") timerPeriod else null))
                        chain = emptyList()
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleChip(
    label: String,
    tag: String,
    selected: Boolean,
    onPick: () -> Unit,
) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .background(
                if (selected) Color.White.copy(alpha = 0.92f)
                else Color.White.copy(alpha = 0.10f),
                RoundedCornerShape(DuckTheme.Radius.panel),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = label,
                role = Role.Button,
            ) { onPick() }
            .testTag(tag)
            .padding(horizontal = DuckTheme.Space.md, vertical = DuckTheme.Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Color.Black else Color.White.copy(alpha = 0.85f),
            fontSize = DuckTheme.Type.Caption,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

enum class Surface { Live, Director }

/**
 * The status capsule and the one menu, shared by both compositions so the
 * portrait bar and the wide bar cannot drift apart. The capsule carries the
 * duck's name, its live label and the last skill the ring ran; the menu holds
 * the stick modes, the surface, the language and the flashlight.
 */
@Composable
private fun TopBar(
    core: DuckCore?,
    carrying: Boolean,
    lastSkill: String,
    behaviourRaw: String,
    menuOpen: Boolean,
    onMenuOpen: (Boolean) -> Unit,
    onStick: (String) -> Unit,
    onSurface: (Surface) -> Unit,
    onFlashlight: () -> Unit,
    onRules: () -> Unit,
    onDance: () -> Unit,
    onPeers: () -> Unit,
    onAI: () -> Unit,
    onLanguage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier
                .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(DuckTheme.Radius.control))
                .padding(horizontal = DuckTheme.Space.md, vertical = DuckTheme.Space.sm),
        ) {
            Text(Copy.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = DuckTheme.Type.Body)
            Text(
                when {
                    core == null -> Copy.waking
                    carrying -> Copy.held
                    core.paused() -> Copy.freeze
                    // The wire word is the core's; a person reads the
                    // translated one. The sheet still keeps the raw label.
                    // Until the first /state poll lands there is no word to
                    // translate, so say the honest thing: Live.
                    behaviourRaw.isEmpty() -> Copy.live
                    else -> Copy.behaviourOf(behaviourRaw)
                },
                color = Color.White.copy(alpha = 0.7f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier.testTag("duck-label"),
            )
            if (lastSkill.isNotEmpty()) {
                Text(
                    // The ring's verdict outlives the move. The protocol name
                    // is `kick_left`; the shell says what a person calls it.
                    skillLabel(lastSkill),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = DuckTheme.Type.Micro,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("duck-last-skill"),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Box {
            RoundChip("⋯", size = 48.dp, testTag = "duck-menu") { onMenuOpen(true) }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { onMenuOpen(false) },
                modifier = Modifier.background(DuckTheme.BgSurface),
            ) {
                DropdownMenuItem(
                    text = { Text(Copy.stick("drive"), color = Color.White) },
                    onClick = { onStick("drive"); onMenuOpen(false) },
                )
                DropdownMenuItem(
                    text = { Text(Copy.stick("head"), color = Color.White) },
                    onClick = { onStick("head"); onMenuOpen(false) },
                )
                DropdownMenuItem(
                    text = { Text(Copy.stick("body"), color = Color.White) },
                    onClick = { onStick("body"); onMenuOpen(false) },
                )
                DropdownMenuItem(
                    text = { Text(Copy.stick("path"), color = Color.White) },
                    onClick = { onStick("path"); onMenuOpen(false) },
                    modifier = Modifier.testTag("mode-path"),
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                DropdownMenuItem(
                    text = { Text(Copy.live, color = Color.White) },
                    onClick = { onSurface(Surface.Live); onMenuOpen(false) },
                )
                DropdownMenuItem(
                    text = { Text(Copy.director, color = Color.White) },
                    onClick = { onSurface(Surface.Director); onMenuOpen(false) },
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                DropdownMenuItem(
                    text = { Text(Copy.flashlight, color = Color.White) },
                    onClick = { onFlashlight(); onMenuOpen(false) },
                )
                DropdownMenuItem(
                    text = { Text(Copy.blocks, color = Color.White) },
                    onClick = { onRules(); onMenuOpen(false) },
                )
                DropdownMenuItem(
                    text = { Text(Copy.dance, color = Color.White) },
                    onClick = { onDance(); onMenuOpen(false) },
                )
                DropdownMenuItem(
                    text = { Text(Copy.peers, color = Color.White) },
                    onClick = { onPeers(); onMenuOpen(false) },
                )
                DropdownMenuItem(
                    text = { Text(Copy.ai, color = Color.White) },
                    onClick = { onAI(); onMenuOpen(false) },
                )
                DropdownMenuItem(
                    text = { Text(Copy.language.label, color = Color.White) },
                    onClick = { onLanguage(); onMenuOpen(false) },
                )
            }
        }
    }
}

/**
 * The portrait title bar (B4 §1): read-only. Name, what the duck is doing,
 * and the ring's last verdict; every menu moved into the More drawer.
 */
@Composable
private fun PortraitTitleBar(
    core: DuckCore?,
    carrying: Boolean,
    lastSkill: String,
    behaviourRaw: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier
                .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(DuckTheme.Radius.control))
                .padding(horizontal = DuckTheme.Space.md, vertical = DuckTheme.Space.sm),
        ) {
            Text(Copy.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = DuckTheme.Type.Body)
            Text(
                when {
                    core == null -> Copy.waking
                    carrying -> Copy.held
                    core.paused() -> Copy.freeze
                    behaviourRaw.isEmpty() -> Copy.live
                    else -> Copy.behaviourOf(behaviourRaw)
                },
                color = Color.White.copy(alpha = 0.7f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier.testTag("duck-label"),
            )
            if (lastSkill.isNotEmpty()) {
                Text(
                    skillLabel(lastSkill),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = DuckTheme.Type.Micro,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("duck-last-skill"),
                )
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

/** A 48 dp close target shared by the ring and the instrument sheet. */
@Composable
internal fun CloseChip(tag: String, onClose: () -> Unit, size: Dp = 48.dp) {
    Box(
        Modifier
            .size(size.coerceAtLeast(48.dp))
            .background(Color.White.copy(alpha = 0.10f), CircleShape)
            // The glyph alone is noise to TalkBack: name the action, and let
            // a double-tap run the same close the finger tap does.
            .semantics { contentDescription = Copy.close }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = Copy.close,
                role = Role.Button,
            ) { onClose() }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text("×", color = Color.White.copy(alpha = 0.9f), fontSize = DuckTheme.Type.Body)
    }
}

/**
 * Portrait steering is translation-based from wherever the thumb lands:
 * 8 dp of slack, 90 dp for full scale, up is forward and sideways turns.
 * A tap on the duck posts /pet; a tap on the floor in drive mode nudges the
 * duck for 250 ms; a stationary 0.35 s hold opens the skill ring.
 * In path mode the same stage draws instead: the down lays the first
 * waypoint, the drag lays the rest, and while the duck walks its path the
 * stage takes no stroke at all — the cancel chip is the only control, and a
 * drag is the external twist that hands the walk back to the child's hand.
 */
private fun Modifier.portraitStageGesture(
    core: DuckCore,
    input: DuckInput,
    carrying: Boolean,
    stick: String,
    pathActive: Boolean,
    onPathDraw: (Offset) -> Unit,
    ringOpen: () -> Boolean,
    onLongPress: () -> Unit,
    onSkillAccepted: (String) -> Unit,
    onBodyTap: (Float, Float) -> Boolean,
    onToggleSelfPlay: () -> Unit,
): Modifier = pointerInput(core, carrying, stick, pathActive) {
    val deadzone = 8.dp.toPx()
    val fullScale = 90.dp.toPx()
    val handler = Handler(Looper.getMainLooper())
    // A new touch invalidates any pending pulse reset, so an old timer cannot
    // stop the shove a newer gesture just started.
    var pulseToken = 0
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        pulseToken += 1
        input.vx = 0.0
        input.wz = 0.0
        var dragged = false
        var longPressed = false
        var finished = false
        var last = down
        // Path mode draws: the down lays the first waypoint, the ring guard
        // comes first — nothing is collected while it is up — and a carry
        // keeps moving the hand.
        if (stick == "path" && !pathActive && !carrying && !ringOpen()) {
            onPathDraw(down.position)
        }
        // A Handler, not a coroutine: `awaitEachGesture` runs in a restricted
        // suspension scope and cannot launch on another scope.
        val hold = Runnable {
            if (!dragged && !longPressed) {
                longPressed = true
                onLongPress()
            }
        }
        handler.postDelayed(hold, 350)
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                last = change
                val dx = change.position.x - down.position.x
                val dy = change.position.y - down.position.y
                val distance = hypot(dx, dy)
                if (!dragged && distance >= deadzone) {
                    dragged = true
                    handler.removeCallbacks(hold)
                }
                if (dragged && !longPressed) {
                    // The skill ring is up: no carry, no drive while it is —
                    // the gesture that opened it must not steer underneath.
                    if (ringOpen()) {
                        input.vx = 0.0
                        input.wz = 0.0
                        return@awaitEachGesture
                    }
                    change.consume()
                    if (carrying) {
                        val halfWidth = size.width.toFloat().coerceAtLeast(1f) * 0.5f
                        val halfHeight = size.height.toFloat().coerceAtLeast(1f) * 0.5f
                        core.carry(
                            (dx / halfWidth * 0.35f).toDouble(),
                            0.0,
                            (-dy / halfHeight * 0.30f).toDouble(),
                            true,
                        )
                    } else if (stick == "path" && !pathActive) {
                        // Drawing, not steering: the collector keeps the
                        // spacing and the cap. While the duck walks, the drag
                        // steers below — an external twist the core answers by
                        // handing the walk back.
                        onPathDraw(change.position)
                    } else {
                        val scale = min(distance / fullScale, 1f)
                        val nx = if (distance > 0f) dx / distance * scale else 0f
                        val ny = if (distance > 0f) dy / distance * scale else 0f
                        when (stick) {
                            "head" -> core.setHead(
                                0.0,
                                (ny * 0.6f).toDouble(),
                                (nx * 1.2f).toDouble(),
                                0.0,
                            )
                            "body" -> core.setBody(
                                (-ny * 0.05f).toDouble(),
                                (nx * 0.12f).toDouble(),
                                0.0,
                            )
                            else -> {
                                input.vx = (-ny * 0.4f).toDouble()
                                input.wz = (-nx * 1.0f).toDouble()
                            }
                        }
                    }
                }
                if (!change.pressed) break
            }
            handler.removeCallbacks(hold)
            if (carrying) {
                // A held duck stays where the hand left it.
                finished = true
                return@awaitEachGesture
            }
            val heldFor = last.uptimeMillis - down.uptimeMillis
            val wasTap = last.changedToUp() && !dragged && heldFor < 300
            if (wasTap && !longPressed) {
                // A path tap is the one waypoint it already laid on the down;
                // pet and the drive pulse are other modes' words.
                if (stick != "path") {
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val height = size.height.toFloat().coerceAtLeast(1f)
                    val x = last.position.x
                    val y = last.position.y
                    // The floor props keep the floor: a tap there asks the
                    // duck to play, and it answers with its own real verb.
                    val prop = StagePropsLayout.hit(x / width, y / height)
                    val insideDuck = x > width * 0.25f && x < width * 0.75f &&
                        y > height * 0.33f && y < height * 0.68f
                    if (StagePropsLayout.hitToggle(x / width, y / height)) {
                        onToggleSelfPlay()
                        finished = true
                        return@awaitEachGesture
                    }
                    if (prop != null) {
                        reactProp(prop, core).takeIf { it.isNotEmpty() }?.let(onSkillAccepted)
                        finished = true
                        return@awaitEachGesture
                    }
                    if (insideDuck) {
                        // Head / belly / feet answer differently, exactly as
                        // on the wide layout and on iOS.
                        onBodyTap(x / width, y / height)
                    } else if (stick == "drive") {
                        val dx = x - width * 0.5f
                        val dy = y - height * 0.5f
                        val norm = maxOf(hypot(dx, dy), 1f)
                        input.vx = (-dy / norm * 0.6f).toDouble()
                        input.wz = (-dx / norm * 0.6f).toDouble()
                        val token = pulseToken
                        handler.postDelayed({
                            if (pulseToken == token) {
                                input.vx = 0.0
                                input.wz = 0.0
                            }
                        }, 250)
                    }
                }
                finished = true
            } else {
                input.vx = 0.0
                input.wz = 0.0
                core.setHead(0.0, 0.0, 0.0, 0.0)
                core.releaseBody()
                finished = true
            }
        } finally {
            handler.removeCallbacks(hold)
            // A gesture cancelled by the system never reports its release;
            // hand the duck back neutral rather than leaving a walk latched.
            if (!finished && !carrying) {
                input.vx = 0.0
                input.wz = 0.0
                core.setHead(0.0, 0.0, 0.0, 0.0)
                core.releaseBody()
            }
        }
    }
}

/**
 * The wide layout's scene hold: 0.35 s of stillness opens the ring. This is a
 * second pointer stream beside the drag detector; a drag consumes movement
 * once the touch slop is crossed, which cancels [waitForUpOrCancellation] and
 * with it the hold.
 */
private fun Modifier.sceneLongPress(
    enabled: Boolean,
    onLongPress: () -> Unit,
): Modifier {
    if (!enabled) return this
    return pointerInput(enabled) {
        awaitEachGesture {
            // A foundation helper, not a coroutine: the restricted pointer
            // scope cannot launch timers on its own.
            val down = awaitFirstDown(requireUnconsumed = false)
            if (awaitLongPressOrCancellation(down.id) != null) {
                onLongPress()
            }
        }
    }
}

/**
 * Queue a drawn walk: POST /path with the stroke in metres, body frame at the
 * path's start (+x forward, +y left), the first element the duck's own origin
 * — the core drops it. The answer is a queue verdict; a refusal (over the 64
 * point or 20 m caps) comes back as {"ok":false} and nothing is queued.
 * Synchronous on purpose: the caller owns the thread.
 */
internal fun postPath(points: List<List<Double>>): Boolean {
    val array = org.json.JSONArray()
    points.forEach { point ->
        val pair = org.json.JSONArray()
        pair.put(point[0])
        pair.put(point[1])
        array.put(pair)
    }
    return try {
        postJson("/path", org.json.JSONObject().put("points", array).toString())
    } catch (_: Throwable) {
        false
    }
}

/// POST /path/cancel, fire-and-forget: {"ok":true} always, a no-op when
/// nothing is active.
internal fun postPathCancel() {
    Thread {
        try {
            postJson("/path/cancel", "{}")
        } catch (_: Throwable) {
        }
    }.start()
}

/// The walk the path runner reports, from the top-level "path" object of
/// GET /state: active, the waypoints reached and owed, and the accepted
/// body-frame list as posted. An object nobody published (an older core, a
/// dead server) reads as "nothing walking".
data class PathUi(
    val active: Boolean = false,
    val reached: Int = 0,
    val total: Int = 0,
    val points: List<List<Double>> = emptyList(),
    val finished: Boolean = false,
)

internal fun parsePathFromState(stateText: String): PathUi = try {
    val path = org.json.JSONObject(stateText).optJSONObject("path") ?: return PathUi()
    val array = path.optJSONArray("points") ?: org.json.JSONArray()
    PathUi(
        active = path.optBoolean("active", false),
        reached = path.optInt("reached", 0),
        total = path.optInt("total", 0),
        points = (0 until array.length()).mapNotNull { index ->
            val pair = array.optJSONArray(index) ?: return@mapNotNull null
            listOf(pair.optDouble(0, 0.0), pair.optDouble(1, 0.0))
        },
        finished = path.optBoolean("finished", false),
    )
} catch (_: Throwable) {
    PathUi()
}

/// The stroke in metres, body frame at the stroke's start: screen up is
/// forward, screen left is +y left. The stage's short side spans 2.2 m, the
/// mapping the post assumes. Null while the stage has no size yet.
internal fun pathMetres(points: List<Offset>, stagePx: IntSize): List<List<Double>>? {
    val short = min(stagePx.width, stagePx.height)
    if (points.isEmpty() || short <= 0) return null
    val metresPerPoint = 2.2f / short
    val x0 = points.first().x
    val y0 = points.first().y
    return points.map { point ->
        listOf(
            (-(point.y - y0) * metresPerPoint).toDouble(),
            (-(point.x - x0) * metresPerPoint).toDouble(),
        )
    }
}

/// The waypoints the core would keep from a posted stroke: the origin (the
/// first element) dropped, then anything 0.1 m or more from the last kept
/// one. The go chip's enabled state is this count, so the UI never invites
/// the refusal the core would answer.
internal fun keptWaypoints(metres: List<List<Double>>): List<List<Double>> {
    val kept = mutableListOf<List<Double>>()
    for (point in metres.drop(1)) {
        val last = kept.lastOrNull()
        if (last == null || hypot(point[0] - last[0], point[1] - last[1]) >= 0.1) {
            kept.add(point)
        }
    }
    return kept
}

/// A stroke is walkable when two or more waypoints survive the thinning and
/// the whole polyline — the duck's real walking distance, origin included —
/// stays inside the core's 20 m budget.
internal fun pathWalkable(metres: List<List<Double>>): Boolean {
    if (keptWaypoints(metres).size < 2) return false
    var total = 0.0
    for (index in 1 until metres.size) {
        total += hypot(
            metres[index][0] - metres[index - 1][0],
            metres[index][1] - metres[index - 1][1],
        )
    }
    return total <= 20.0
}

@Composable
private fun SurfaceChip(
    label: String,
    selected: Boolean,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .padding(horizontal = DuckTheme.Space.xxs)
            // The chip was a 26 dp target; every control gets a 48 dp floor.
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .background(
                if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent,
                CircleShape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = label,
                role = Role.Button,
            ) { onClick() }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = DuckTheme.Space.sm, vertical = DuckTheme.Space.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = DuckTheme.Type.Caption)
    }
}

@Composable
private fun RoundChip(
    label: String,
    size: Dp = 52.dp,
    selected: Boolean = false,
    selectedColor: Color = Color.White.copy(alpha = 0.24f),
    testTag: String? = null,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size.coerceAtLeast(48.dp))
            .clip(CircleShape)
            .background(
                if (selected) selectedColor else Color.White.copy(alpha = 0.10f),
                CircleShape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = label,
                role = Role.Button,
            ) { onClick() }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = Color.White.copy(alpha = 0.9f),
            fontSize = DuckTheme.Type.Caption,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The quack chip with a hold: tap quacks, hold rides the duck. detectTapGestures
 * fires onLongPress while the finger is still down, so the release is awaited in
 * onPress: tryAwaitRelease() resumes on lift or cancellation (and on disposal of
 * the pointer input itself), and the finally always lets the ride go, so a held
 * ride cannot outlive the gesture. A plain tap never started one, so its release
 * sends nothing.
 */
@Composable
private fun WheeeChip(
    label: String,
    size: Dp = 52.dp,
    testTag: String? = null,
    onTap: () -> Unit,
    onHold: (Boolean) -> Unit,
) {
    Box(
        Modifier
            .size(size.coerceAtLeast(48.dp))
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f), CircleShape)
            .pointerInput(Unit) {
                var riding = false
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = {
                        riding = true
                        onHold(true)
                    },
                    onPress = {
                        try {
                            tryAwaitRelease()
                        } finally {
                            if (riding) {
                                riding = false
                                onHold(false)
                            }
                        }
                    },
                )
            }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = Color.White.copy(alpha = 0.9f),
            fontSize = DuckTheme.Type.Caption,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// The 13 official robotd emotions ride the same /skills list as the action
// skills. The split lives in the shell; the wire names stay the protocol's.
private val emotionSkills = setOf(
    "angry", "curious", "defiant", "devastated", "excited", "impatient",
    "laugh", "mmh", "mock", "no", "sad", "yes", "yes_fast",
)

@Composable
private fun SkillRing(
    skills: List<String>,
    bottomAnchored: Boolean = false,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
) {
    // Group, don't filter: an unknown future skill falls into Actions rather
    // than disappearing from the ring.
    val actions = skills.filter { it !in emotionSkills }
    val emotions = skills.filter { it in emotionSkills }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .pointerInput(Unit) { detectTapGestures { onClose() } },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = if (bottomAnchored) Alignment.BottomCenter else Alignment.Center,
        ) {
            Column(
                (
                    if (bottomAnchored) {
                        Modifier.fillMaxWidth().fillMaxHeight(0.72f)
                    } else {
                        Modifier.fillMaxHeight(0.86f).widthIn(max = 360.dp)
                    }
                    )
                    .padding(horizontal = DuckTheme.Space.md)
                    .background(DuckTheme.BgSurface.copy(alpha = 0.96f), RoundedCornerShape(DuckTheme.Radius.panel))
                    // Taps on the panel itself (headings, padding) must not
                    // bubble to the scrim's dismissal: consuming them here
                    // keeps only taps outside the panel closing the ring.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(DuckTheme.Space.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        Copy.skills,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = DuckTheme.Type.Body,
                    )
                    Spacer(Modifier.weight(1f))
                    // The ring's own 48 dp dismissal: tapping the scrim works
                    // too, but a visible target is what a thumb looks for.
                    CloseChip("ring-close", onClose)
                }
                Spacer(Modifier.height(DuckTheme.Space.sm))
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
                ) {
                    if (actions.isNotEmpty()) {
                        SkillHeading(Copy.actions)
                        actions.forEach { name -> SkillChip(name, onPick) }
                    }
                    if (emotions.isNotEmpty()) {
                        if (actions.isNotEmpty()) Spacer(Modifier.height(DuckTheme.Space.sm))
                        SkillHeading(Copy.emotions)
                        emotions.forEach { name -> SkillChip(name, onPick) }
                    }
                    // `sit` and `ground_pick` are already in the skills list
                    // (/skills publishes them now); the ring shows the list,
                    // not a second copy.
                }
            }
        }
    }
}

@Composable
private fun SkillHeading(label: String) {
    Text(
        label,
        color = Color.White.copy(alpha = 0.55f),
        fontSize = DuckTheme.Type.Caption,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun SkillChip(name: String, onPick: (String) -> Unit) {
    val hapticView = LocalView.current
    Box(
        Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .background(Color.White.copy(alpha = 0.16f), CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = skillLabel(name),
                role = Role.Button,
            ) {
                DuckHaptics.selection(hapticView)
                onPick(name)
            }
            .testTag("ring-$name")
            .padding(horizontal = DuckTheme.Space.lg, vertical = DuckTheme.Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(skillLabel(name), color = Color.White, fontSize = DuckTheme.Type.Label)
    }
}

@Composable
private fun DirectorOverlay(
    core: DuckCore?,
    cameraActive: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .background(Color.Black.copy(alpha = 0.55f))
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .background(Color.Black.copy(alpha = 0.55f))
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = DuckTheme.Space.lg, top = DuckTheme.Space.lg),
        ) {
            // The recording dot answers "is there a lens here at all": red
            // over a live camera, orange over the dark studio (simulator,
            // denied permission, no back camera). iOS draws the same pair.
            Box(
                Modifier
                    .size(7.dp)
                    .background(if (cameraActive) Color.Red else DuckTheme.StateWarn, CircleShape),
            )
            Text(
                if (cameraActive) Copy.viewfinder else Copy.cameraUnavailable,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = DuckTheme.Type.Micro,
                modifier = Modifier.padding(start = DuckTheme.Space.xs),
            )
        }
    }
}

/** The instrument sheet: time machine, numbers, sensors, fingerprint. */
/**
 * Hunger, mood and bond, drawn from the core's own numbers. Fullness fills the
 * first bar: a full bar means a fed duck. The nap is a state, not a number.
 */

/**
 * Three quests from the core's real counters. One progress meter per row;
 * text, percent and a checkmark carry the meaning so it never relies on hue.
 */
@Composable
internal fun QuestCard(board: QuestBoardUi) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(DuckTheme.Radius.control))
            .padding(DuckTheme.Space.md),
        verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                Copy.quests,
                color = Color.White,
                fontSize = DuckTheme.Type.Label,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .weight(1f)
                    .testTag("quests-title"),
            )
            if (board.streak > 0) {
                Text(
                    Copy.questStreakDays(board.streak),
                    color = DuckTheme.StateWarn,
                    fontSize = DuckTheme.Type.Caption,
                )
            }
        }
        // The score, the way iOS's progress board states it: the day's goals
        // and how many are done, in one line.
        Text(
            "${Copy.goalsToday} · ${board.quests.count { it.done }}/${board.quests.size}",
            color = Color.White.copy(alpha = 0.6f),
            fontSize = DuckTheme.Type.Caption,
        )
        if (board.quests.isEmpty()) {
            // The board has not arrived yet, not "no quests": say the
            // difference, the way iOS's progress-quests-offline line does.
            Text(
                Copy.questsOffline,
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier.testTag("progress-quests-offline"),
            )
        } else {
            board.quests.forEachIndexed { index, quest ->
                Column(
                    Modifier.testTag("progress-quest-${quest.id}"),
                    verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.xs),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (quest.done) "✓" else "${index + 1}",
                            color = if (quest.done) DuckTheme.StateGood else Color.White.copy(alpha = 0.55f),
                            fontSize = DuckTheme.Type.Caption,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(18.dp),
                        )
                        Text(
                            quest.title,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = DuckTheme.Type.Caption,
                            maxLines = if (duckLargeText()) 3 else 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (quest.done) Copy.questDone else "${quest.current}/${quest.target}",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = DuckTheme.Type.Micro,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { quest.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(DuckTheme.Radius.tiny))
                            .testTag("quest-progress-$index"),
                        color = if (quest.done) DuckTheme.StateGood else DuckTheme.AccentData,
                        trackColor = Color.White.copy(alpha = 0.10f),
                    )
                }
            }
            if (board.quests.all { it.done }) {
                Text(
                    Copy.questAllDone,
                    color = DuckTheme.StateGood,
                    fontSize = DuckTheme.Type.Caption,
                    modifier = Modifier.testTag("quest-all-done"),
                )
            }
        }
    }
}

@Composable
private fun CareCard(care: CareUi) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                Copy.care,
                color = Color.White,
                fontSize = DuckTheme.Type.Label,
                fontWeight = FontWeight.SemiBold,
            )
            if (care.asleep) {
                Text(
                    Copy.dozing,
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = DuckTheme.Type.Caption,
                    modifier = Modifier.testTag("care-sleep"),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.md)) {
            CareBar(Copy.fullness, care.fullness, DuckTheme.StateWarn, "care-hunger", Modifier.weight(1f))
            CareBar(Copy.mood, care.moodFraction, DuckTheme.AccentData, "care-mood", Modifier.weight(1f))
            CareBar(Copy.bond, care.bondFraction, DuckTheme.AccentData, "care-bond", Modifier.weight(1f))
        }
        // The numbers live here, in the instrument: the stage says how the
        // duck feels, the dashboard says how much.
        Text(
            Copy.careLine(care.hunger, care.mood, care.bond, care.asleep),
            color = Color.White.copy(alpha = 0.6f),
            fontSize = DuckTheme.Type.Caption,
            modifier = Modifier.testTag("care-detail"),
        )
        val stage = bondStage(care.bond)
        Text(
            Copy.bondStageLine(bondStageName(stage), bondStageEffect(stage)),
            color = Color.White.copy(alpha = 0.55f),
            fontSize = DuckTheme.Type.Micro,
            modifier = Modifier.testTag("bond-stage"),
        )
    }
}

/**
 * The night row: one chip to say good night, and while the night runs the
 * quiet it has kept plus the chip that ends it. The chips post the one
 * night verb; neither feeds the duck or otherwise counts as a hand.
 */
@Composable
private fun NightRow(night: NightUi, onNight: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (night.active) {
            Text(
                Copy.nightQuiet((night.quietSeconds / 60.0).roundToInt()),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
                modifier = Modifier.testTag("night-quiet"),
            )
            ButtonChip(Copy.goodMorning, "night-wake") { onNight(false) }
        } else {
            Spacer(Modifier.weight(1f))
            ButtonChip(Copy.goodNight, "night-sleep") { onNight(true) }
        }
    }
}

@Composable
private fun CareBar(
    label: String,
    value: Float,
    tint: Color,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.xs)) {
        Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Caption)
        LinearProgressIndicator(
            progress = { value },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(DuckTheme.Radius.tiny))
                .testTag(tag),
            color = tint,
            trackColor = Color.White.copy(alpha = 0.10f),
        )
        Text(
            "${(value * 100).roundToInt()}%",
            color = Color.White.copy(alpha = 0.6f),
            fontSize = DuckTheme.Type.Micro,
            fontFamily = FontFamily.Monospace,
        )
    }
}

/**
 * The lifetime record's three headline numbers, and the export. The button
 * writes the core's own Markdown document and hands it to the system chooser;
 * there is no separate counting path in the shell.
 */
@Composable
private fun LifeCard(life: LifeUi, onExport: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
        Text(
            Copy.lifeRecord,
            color = Color.White,
            fontSize = DuckTheme.Type.Label,
            fontWeight = FontWeight.SemiBold,
        )
        DuckChipWrap {
            LifeStat("${life.metres.roundToInt()} m", Copy.walked, Modifier.weight(1f))
            LifeStat("${life.rolls}", Copy.rolls, Modifier.weight(1f))
            LifeStat("${life.pickups}", Copy.pickups, Modifier.weight(1f))
        }
        if (life.days.isNotEmpty()) {
            Text(
                life.days.takeLast(7).joinToString(" | "),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
            )
        }
        ButtonChip(Copy.exportVetbook, "export-vetbook", onExport)
    }
}

@Composable
private fun LifeStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(DuckTheme.Radius.thumb))
            .padding(vertical = DuckTheme.Space.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.xxs),
    ) {
        Text(value, color = Color.White, fontSize = DuckTheme.Type.Title, fontWeight = FontWeight.SemiBold)
        Text(label, color = Color.White.copy(alpha = 0.65f), fontSize = DuckTheme.Type.Micro)
    }
}

private val LED_COLORS = listOf("white", "red", "green", "blue", "yellow", "cyan", "magenta")

/** One official lamp colour: a 48 dp target with the real tone inside. */
@Composable
private fun LedSwatch(name: String, onPick: (String) -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = Copy.lightColour(name)) { onPick(name) }
            .semantics { contentDescription = Copy.lightColour(name) }
            .testTag("flashlight-colour-$name"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(28.dp)
                .background(DuckTheme.led(name), CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstrumentSheet(
    core: DuckCore,
    input: DuckInput,
    micState: MicState,
    flashlightState: Int,
    ledColor: String?,
    onFlashlight: () -> Unit,
    onLedColor: (String) -> Unit,
    speechFeed: SpeechFeed,
    petSoundStaged: Boolean,
    onToggleSpeech: () -> Unit,
    onToggleMic: () -> Unit,
    quests: QuestBoardUi,
    awaySummary: String?,
    onPostcards: () -> Unit,
    onDex: () -> Unit,
    onDiary: () -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var detailsOpen by remember { mutableStateOf(false) }
    // The vet book card dialog: a Dialog, not a second sheet, so the shell's
    // one-sheet-at-a-time handover (the smoke test's pin) stays intact. The
    // name keeps clear of the route gate's show* tree on purpose: this opens
    // a preview dialog, the way the photo preview does, not a destination.
    var vetbookCardOpen by remember { mutableStateOf(false) }
    if (vetbookCardOpen) {
        VetbookCardDialog { vetbookCardOpen = false }
    }
    var paused by remember { mutableStateOf(core.paused()) }
    var rewinding by remember { mutableStateOf(false) }
    LaunchedEffect(rewinding) {
        while (rewinding) {
            core.seek(REWIND_PLAY_TICKS)
            delay(150)
        }
    }
    var speed by remember { mutableStateOf(core.speed()) }
    // The reload door's own answer: empty while nothing was asked.
    var reloadNote by remember { mutableStateOf("") }
    var branches by remember { mutableStateOf(0) }
    // Each branch's real work since its fork, beside the trunk's over the
    // same interval. Read from GET /branches; a failed read keeps the last.
    var branchCompare by remember { mutableStateOf(emptyList<BranchCompare>()) }
    // The duck's own state, sampled while the sheet is up: /state publishes the
    // same numbers for a client, so what the sheet shows is what the API says.
    var status by remember { mutableStateOf(core.status()) }
    LaunchedEffect(core) {
        while (true) {
            status = core.status()
            // A rewind or the rail's chip changes the pause elsewhere; the
            // sheet's label must follow, not stay at its composition value.
            paused = core.paused()
            delay(200)
        }
    }
    // The phone sensors the core last saw, polled at 1 Hz so the microphone row
    // shows what the server published (the same GET /sensors the iOS shell
    // reads). The feed POSTs on its own thread; this only reads the summary
    // back. It lives here, in the sheet's own loop, so it costs nothing while
    // the sheet is closed.
    var micSummary by remember { mutableStateOf("—") }
    // The duck's own behaviour: an emotion timeline, or the idle look-around.
    // A static duck reads as switched off, so the sheet says what it is doing.
    var behaviorSummary by remember { mutableStateOf("—") }
    // The face: the status LED, the four-light battery gauge, the pack
    // percentage and the flashlight, published on /state.leds. A duck with
    // no face is a duck that looks broken, so the sheet draws one.
    var face by remember { mutableStateOf(FaceUi()) }
    var health by remember { mutableStateOf(HealthUi()) }
    // The trick book: how many of its own moods and moves the duck has run.
    var trickBook by remember { mutableStateOf("—") }
    // The companion layer, read from /state.care on the same 1 Hz loop.
    var care by remember { mutableStateOf(CareUi()) }
    // The chosen night, the top-level /state.night beside that care: the
    // row says whether the duck is down for the night and how quietly.
    var night by remember { mutableStateOf(NightUi()) }
    var lifeRecord by remember { mutableStateOf(LifeUi()) }
    // The recap of the spell away is measured by the shell, which watches the
    // pause and the resume: the sheet shows the line the shell already
    // brought back, and never measures a window of its own.
    LaunchedEffect(core) {
        while (true) {
            // Every read below is a blocking loopback HTTP call; keep all of
            // them off the main thread so a busy core cannot stall the UI.
            micSummary = withContext(Dispatchers.IO) { fetchMicSummary() }
            behaviorSummary = withContext(Dispatchers.IO) { fetchBehaviorSummary() }
            face = withContext(Dispatchers.IO) { fetchFace() }
            health = withContext(Dispatchers.IO) { fetchHealth() }
            trickBook = withContext(Dispatchers.IO) { fetchTrickBook() }
            withContext(Dispatchers.IO) { fetchCare() }?.let {
                care = it
            }
            // The night rides the same /state: the row is only ever what the
            // core published, and a failed read keeps the last one.
            night = withContext(Dispatchers.IO) { fetchNight() } ?: night
            withContext(Dispatchers.IO) { fetchLifeRecord() }?.let { lifeRecord = it }
            branches = withContext(Dispatchers.IO) { fetchBranchCount() }
            branchCompare = withContext(Dispatchers.IO) { fetchBranchCompare() }
            delay(1000)
        }
    }

    // One night verb: the chip posts, and the row shows what the core
    // accepted. The 1 Hz loop above is the fallback when the tick is slow.
    val setNight: (Boolean) -> Unit = { on ->
        scope.launch {
            val queued = withContext(Dispatchers.IO) {
                postJson("/night", org.json.JSONObject().put("on", on).toString())
            }
            if (queued) withContext(Dispatchers.IO) { fetchNight() }?.let { night = it }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        // Direction A: the instrument reads as a brass gauge on a wooden
        // cabinet door — same wood tone as the drawer.
        containerColor = DuckTheme.WoodDeep,
    ) {
        // The sheet outgrew a phone screen, so its column scrolls and the
        // dense status text collapses behind one chip.
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(DuckTheme.Space.xl),
            verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.md),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    Copy.thisDuck,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sheet-title").duckSheetFirstFocus(),
                )
                // A deterministic dismissal: a portrait medium detent would
                // otherwise make a swipe-down scroll the sheet instead.
                CloseChip("sheet-close", onClose)
            }
            ButtonChip(if (detailsOpen) Copy.showLess else Copy.showMore) { detailsOpen = !detailsOpen }
            QuestCard(quests)
            CareCard(care)
            NightRow(night, setNight)
            if (detailsOpen && status.size >= 14) {
                Text(
                    buildString {
                        append(Copy.bringupText(status[0].toInt()))
                        append(" · ")
                        append(if (status[9] > 0.5) Copy.imu else Copy.imuWarming)
                        // [0 bringup, 1 fallen, 2 gain, 3..5 trunk, 6..8 gravity,
                        //  9 imu_ready, 10 picked_up, 11 p_held, 12 mouth, 13 volts,
                        //  14 has_mouth, 15 fps, 16 ticks/s]
                        append(" · ${Copy.mouth} ${"%.2f".format(status[12])}")
                        if (status[10] > 0.5) append(" · ${Copy.held}")
                        if (status[13] > 0.0) append(" · ${Copy.battery} ${"%.2f".format(status[13])} V")
                        if ((status.getOrNull(15) ?: 0.0) > 0.0) append(
                            " · ${"%.0f".format(status[15])} fps · ${"%.1f".format(status[16])} Hz"
                        )
                    },
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = DuckTheme.Type.Caption,
                )
            }
            // Microphone: the room, not a sense. Off (default) shows "—"; enabling
            // asks RECORD_AUDIO first, denied shows the bilingual denial, granted
            // starts the feed whose 1 Hz summary is read back below.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    Copy.microphone,
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = DuckTheme.Type.Caption,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (micState) {
                            MicState.Off -> "—"
                            MicState.Denied -> Copy.denied
                            MicState.On -> micSummary
                        },
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = DuckTheme.Type.Caption,
                        maxLines = if (duckLargeText()) 3 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    SurfaceChip(if (micState == MicState.On) "ON" else "OFF", micState == MicState.On) {
                        onToggleMic()
                    }
                }
            }
            // The sound-stroke channel only exists when the official model
            // is on this phone. Text, not a control: the one mic toggle above
            // owns both the RMS reading and this PCM stream.
            if (petSoundStaged) {
                Text(
                    Copy.petSoundNote,
                    color = Color.White.copy(alpha = 0.55f),
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    modifier = Modifier.testTag("sheet-pet-sound-note"),
                )
            }
            // Spoken commands: a separate toggle from the room mic. Off until
            // tapped; enabling asks RECORD_AUDIO. The last final transcript is
            // the row's reading, so what the duck heard is visible next to the
            // skill it probably just performed. Unavailable/denied are shown,
            // not thrown: CI has no recognizer and must still render the sheet.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    Copy.voiceCommands,
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = DuckTheme.Type.Caption,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (speechFeed.state) {
                            SpeechState.Off -> speechFeed.lastHeard ?: "—"
                            SpeechState.Listening -> speechFeed.lastHeard ?: Copy.speechListening
                            SpeechState.Denied -> Copy.denied
                            SpeechState.Unavailable -> Copy.speechUnavailable
                        },
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = DuckTheme.Type.Caption,
                        maxLines = if (duckLargeText()) 3 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    SurfaceChip(
                        Copy.voiceEar,
                        speechFeed.state == SpeechState.Listening,
                        testTag = "sheet-voice-toggle",
                    ) {
                        onToggleSpeech()
                    }
                }
            }
            // The disclosure iOS puts beside the same toggle: the toggle
            // asks for RECORD_AUDIO, so the sheet says what the ear does
            // with the audio — recognised on this phone, never sent away.
            Text(
                Copy.voiceNote,
                color = Color.White.copy(alpha = 0.55f),
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Copy.behavior, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Caption)
                Text(
                    behaviorSummary,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = DuckTheme.Type.Caption,
                    maxLines = if (duckLargeText()) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Copy.trickBook, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Caption)
                Text(
                    trickBook,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = DuckTheme.Type.Caption,
                    maxLines = if (duckLargeText()) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            // The token a tool on another machine has to send. The app itself
            // never needs it — it reaches the duck over the loopback address
            // — but a parent pointing an AI client at this phone does.
            val token = core.intentToken()
            if (token.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(Copy.apiToken, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Caption)
                    Text(
                        token,
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = DuckTheme.Type.Micro,
                        maxLines = 3,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
            LifeCard(lifeRecord) { shareVetbook(context) }
            // The provenance: what this build is, the same string iOS shows
            // under its instrument details. The hash never changes for the
            // core's lifetime, so it is remembered, not re-read at 1 Hz.
            if (detailsOpen) {
                val fingerprint = remember(core) { core.fingerprint() }
                if (fingerprint.isNotEmpty()) {
                    Column {
                        Text(
                            Copy.provenance,
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = DuckTheme.Type.Caption,
                        )
                        // Selectable, like the iOS row: a parent copying the
                        // hash for a bug report should not have to retype it.
                        SelectionContainer {
                            Text(
                                fingerprint,
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = DuckTheme.Type.Micro,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("sheet-fingerprint"),
                            )
                        }
                    }
                }
            }
            ButtonChip(Copy.vetbookCardShare, "vetbook-card-open") {
                vetbookCardOpen = true
            }
            ButtonChip(Copy.postcardShelf, "postcards-open", onPostcards)
            ButtonChip(Copy.dex, "dex-open", onDex)
            ButtonChip(Copy.diary, "diary-open", onDiary)
            awaySummary?.let { summary ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(Copy.awayTitle, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Caption)
                    Text(
                        summary,
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = DuckTheme.Type.Caption,
                        maxLines = if (duckLargeText()) 3 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
            // The face: the status LED's verdict, the four-light battery gauge
            // and the pack percentage, all read back from /state.leds.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Copy.face, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Caption)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
                ) {
                    Text(
                        Copy.faceStatus(face.status),
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = DuckTheme.Type.Caption,
                    )
                    Text(
                        gaugeBars(face.bars),
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = DuckTheme.Type.Caption,
                    )
                    Text(
                        face.percent,
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = DuckTheme.Type.Caption,
                    )
                }
            }
            // The health gate's own reasons, verbatim (mapped where a human
            // word exists). A parent can act on "no fresh command".
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Copy.healthTitle, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Caption)
                Text(
                    if (health.verdict.isEmpty()) "—" else Copy.healthVerdict(health.verdict),
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = DuckTheme.Type.Caption,
                    modifier = Modifier.testTag("sheet-health-verdict"),
                )
            }
            if (health.reasons.isNotEmpty()) {
                Text(
                    health.reasons.joinToString(" · ", transform = Copy::healthReason),
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = DuckTheme.Type.Micro,
                    modifier = Modifier.testTag("sheet-health-reasons"),
                )
            }
            if (health.limitedBy.isNotEmpty()) {
                Text(
                    Copy.limitedByTitle + ": " +
                        health.limitedBy.joinToString(" · ", transform = Copy::healthReason),
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = DuckTheme.Type.Micro,
                    modifier = Modifier.testTag("sheet-limited-by"),
                )
            }
            if (health.notice.isNotEmpty()) {
                Text(
                    Copy.noticeTitle + ": " + health.notice,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = DuckTheme.Type.Micro,
                    modifier = Modifier.testTag("sheet-notice"),
                )
            }
            // The duck's own lamp: the core's /state.leds.color is the
            // display, and the palette writes the same /flashlight intent a
            // rule or a dance uses. A rule that lights blue now says blue.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Copy.flashlight, color = Color.White.copy(alpha = 0.75f), fontSize = DuckTheme.Type.Caption)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
                ) {
                    Text(
                        ledColor?.let { Copy.faceColor(it) } ?: Copy.stateOff,
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = DuckTheme.Type.Caption,
                        modifier = Modifier.testTag("sheet-flashlight-color"),
                    )
                    SurfaceChip(
                        if (flashlightState > 0) Copy.stateOn else Copy.stateOff,
                        flashlightState > 0,
                        testTag = "sheet-flashlight-toggle",
                    ) { onFlashlight() }
                }
            }
            // Seven 48 dp swatches do not fit a 320 dp phone in a plain Row;
            // the palette scrolls horizontally so the last colour is always
            // reachable, never clipped behind the sheet edge.
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
            ) {
                for (name in LED_COLORS) {
                    LedSwatch(name, onLedColor)
                }
            }
            // Direction A (design-demos/A-complete.html `.tm-case`): the time
            // controls live in the wooden case, rivets on the top corners;
            // the amber playhead lives on the iOS dial. Every chip keeps its
            // verb and testTag exactly as the tests pin them.
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(DuckTheme.WoodHi, DuckTheme.Wood)),
                        RoundedCornerShape(DuckTheme.Radius.card),
                    )
                    .border(
                        1.dp,
                        Color.Black.copy(alpha = 0.5f),
                        RoundedCornerShape(DuckTheme.Radius.card),
                    )
                    .padding(DuckTheme.Space.sm),
            ) {
                DuckChipWrap {
                    ButtonChip(
                        if (paused) Copy.resume else Copy.freeze,
                        testTag = if (paused) "time-play.fill" else "time-pause.fill",
                    ) {
                        paused = !paused
                        core.setPaused(paused)
                    }
                    ButtonChip(Copy.step) { core.step() }
                    // Rewind-play: while on, the duck walks its own history
                    // backwards, 200 ticks a pop - the same /seek the rewind
                    // chip uses, just continuously.
                    ButtonChip(
                        if (rewinding) Copy.stateOn else Copy.rewindPlay,
                        "rewind-play",
                    ) { rewinding = !rewinding }
                    ButtonChip(Copy.rewind) { core.seek(REWIND_STEP_TICKS) }
                    ButtonChip(Copy.fork) {
                        core.fork()
                        // The JNI call gives no verdict; the count is the truth.
                        scope.launch {
                            branches = withContext(Dispatchers.IO) { fetchBranchCount() }
                            branchCompare = withContext(Dispatchers.IO) { fetchBranchCompare() }
                        }
                    }
                }
                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(DuckTheme.Space.xs),
                    horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
                ) {
                    repeat(2) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .background(DuckTheme.Brass, CircleShape),
                        )
                    }
                }
            }
            DuckChipWrap {
                ButtonChip(Copy.drive + ": " + if (core.mode() == "roller") Copy.roller else Copy.walk) {
                    core.setMode(if (core.mode() == "roller") "walk" else "roller")
                }
            }
            DuckChipWrap {
                listOf(0.25, 0.5, 1.0, 2.0).forEach { option ->
                    ButtonChip(if (option == 1.0) "1×" else "${option}×") {
                        speed = option
                        core.setSpeed(option)
                    }
                }
            }
            if (branchCompare.isNotEmpty()) {
                // Parallel days, compared for real: each branch's metres,
                // falls, rolls and powered seconds since its own fork, with
                // the trunk's over the same interval beside it.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .testTag("branch-compare"),
                    verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.xs),
                ) {
                    Text(
                        Copy.branchCompare,
                        color = Color.White,
                        fontSize = DuckTheme.Type.Body,
                    )
                    branchCompare.forEach { row ->
                        Text(
                            "${row.label} · ${Copy.branchThis} " + Copy.branchLine(
                                row.life.metres, row.life.falls,
                                row.life.rolls, row.life.poweredS,
                            ),
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = DuckTheme.Type.Caption,
                        )
                        Text(
                            "${row.label} · ${Copy.branchTrunk} " + Copy.branchLine(
                                row.trunk.metres, row.trunk.falls,
                                row.trunk.rolls, row.trunk.poweredS,
                            ),
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = DuckTheme.Type.Caption,
                        )
                    }
                }
            }
            // The same footer iOS's instrument sheet has: the reload door
            // and the API line. A load that never happened says so - the
            // core's own refusal, not a cheerful "loaded".
            DuckChipWrap {
                ButtonChip(Copy.reload, "instrument-reload") {
                    scope.launch {
                        // The refusal is read on the thread that made
                        // the call: the core keeps its last error in a
                        // thread-local, so a read on another thread
                        // would find nothing.
                        reloadNote = withContext(Dispatchers.IO) {
                            val code = core.reload()
                            if (code == 0) "" else (core.lastError() ?: "reload failed")
                        }
                    }
                }
            }
            if (reloadNote.isNotEmpty()) {
                Text(
                    reloadNote,
                    color = DuckTheme.StateBad,
                    fontSize = DuckTheme.Type.Caption,
                )
            }
            Text(
                "speed ${speed}× · ${Copy.branches} $branches · ${Copy.api}",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
            )
        }
    }
}

@Composable
internal fun ButtonChip(
    label: String,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            // A 48 dp floor in both axes: short labels ("1x", "ON") were
            // narrow targets even when tall enough.
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(DuckTheme.Radius.thumb))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = label,
                role = Role.Button,
            ) { onClick() }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = DuckTheme.Space.md, vertical = DuckTheme.Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = DuckTheme.Type.Caption)
    }
}

/**
 * A path chip: the ButtonChip language with an enabled face. The click stays
 * wired (Role.Button, named) and simply does nothing while disabled, so
 * TalkBack never loses the control.
 */
@Composable
internal fun PathChip(
    label: String,
    enabled: Boolean = true,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            // A 48 dp floor in both axes, the same one every chip got.
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .background(
                Color.White.copy(alpha = if (enabled) 0.10f else 0.05f),
                RoundedCornerShape(DuckTheme.Radius.thumb),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = label,
                role = Role.Button,
            ) { if (enabled) onClick() }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = DuckTheme.Space.md, vertical = DuckTheme.Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White.copy(alpha = if (enabled) 1f else 0.4f), fontSize = DuckTheme.Type.Caption)
    }
}

/**
 * Path mode's one row. Drawing: walk it — real only when two or more
 * waypoints would survive the core's own thinning — and clear. Walking: the
 * step count and the stop chip, because drawing is off until the core says
 * the walk is over.
 */
@Composable
private fun PathBar(
    drawing: Boolean,
    canGo: Boolean,
    active: Boolean,
    reached: Int,
    total: Int,
    onGo: () -> Unit,
    onClear: () -> Unit,
    onCancel: () -> Unit,
    onPostcard: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (!drawing && !active) return
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (active) {
            Text(
                // One-based, like iOS: the child is walking the
                // (reached+1)-st of the total steps.
                Copy.pathStep(reached + 1, total),
                color = Color.White.copy(alpha = 0.75f),
                fontSize = DuckTheme.Type.Caption,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .testTag("path-progress"),
            )
            PathChip(Copy.pathCancel, testTag = "path-cancel", onClick = onCancel)
        } else {
            Spacer(Modifier.weight(1f))
            if (onPostcard != null) {
                PathChip(Copy.pathPostcard, testTag = "path-postcard", onClick = onPostcard)
            }
            PathChip(Copy.pathGo, enabled = canGo, testTag = "path-go", onClick = onGo)
            PathChip(Copy.pathClear, testTag = "path-clear", onClick = onClear)
        }
    }
}

/**
 * The stroke over the stage. Before the walk it is what the child drew; once
 * the core is walking, it re-projects the accepted body-frame waypoints back
 * through the draw mapping (the stroke's start and the metres-per-pixel the
 * draw used), so a rotation mid-walk drifts until the next stroke. Reached
 * waypoints go dim and the rest stay bright — the same reading as the
 * progress text beside them.
 */
@Composable
private fun PathOverlay(
    drawn: List<Offset>,
    active: Boolean,
    accepted: List<List<Double>>,
    reached: Int,
    origin: Offset,
    mpp: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        if (!active && drawn.isNotEmpty()) {
            val stroke = Path()
            stroke.moveTo(drawn.first().x, drawn.first().y)
            drawn.drop(1).forEach { stroke.lineTo(it.x, it.y) }
            drawPath(
                stroke,
                color = DuckTheme.AccentData,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawn.forEach { drawCircle(DuckTheme.AccentData.copy(alpha = 0.7f), 3.dp.toPx(), it) }
        } else if (active && mpp > 0f && accepted.isNotEmpty()) {
            // Metres back to pixels through the inverse of the draw mapping.
            val walk = Path()
            accepted.forEachIndexed { index, point ->
                val here = Offset(
                    origin.x - (point[1] / mpp).toFloat(),
                    origin.y - (point[0] / mpp).toFloat(),
                )
                if (index == 0) walk.moveTo(here.x, here.y) else walk.lineTo(here.x, here.y)
                drawCircle(
                    if (index < reached) Color.White.copy(alpha = 0.25f) else DuckTheme.AccentData,
                    3.dp.toPx(),
                    here,
                )
            }
            drawPath(
                walk,
                color = DuckTheme.AccentData.copy(alpha = 0.8f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

enum class MicState { Off, On, Denied }

/// What the duck had logged when the app last went to the background.
/// Persisted: a process kill between background and return must not erase the
/// baseline, or the recap would silently never appear after a cold start.
///
/// The recap does not subtract two snapshots of the event ring any more. The
/// core keeps at most [MAX_RING_EVENTS] events and pushes the oldest out, so
/// once the ring is full a fresh pet can evict a stale pet and a
/// count-minus-count diff reports zero for a touch that really happened — a
/// number that is not true. The kinds the core counts forever (pets, feeds,
/// falls, moods) are read from /state.life's monotonic totals instead; the
/// ring survives solely for idle_ritual, which has no counter, and only
/// while the ring still had room.
object AwayStore {
    private const val KEY = "away_baseline"
    /** vetbook.rs MAX_EVENTS — the core's own cap; the shell mirrors it, not guesses. */
    private const val MAX_RING_EVENTS = 40

    @Volatile
    private var cached: AwayBaseline? = null

    /**
     * MainActivity's pause write: the event ring on its own. The shell's own
     * park writes the lifetime counters beside it, so this one must not drop
     * them — it only knows about the ring.
     */
    @Synchronized
    fun remember(context: Context, events: List<String>) {
        val counts = events.groupingBy { it }.eachCount()
        write(context, current(context).copy(ring = counts))
    }

    /**
     * Park one /state as the background baseline: the lifetime counters and
     * the event ring from the same read, so the recap's two halves always
     * describe the same moment.
     *
     * A read that failed parks nothing and drops an older baseline: a diff
     * against a baseline from another trip would count the events that
     * happened while the app was in front of the person.
     */
    @Synchronized
    fun park(context: Context, state: String?) {
        val life = state?.let(::parseLifeFromState)
        if (life == null) {
            write(context, current(context).copy(totals = null))
            return
        }
        val totals = AwayTotals(life.pets, life.fed, life.falls, life.emotions)
        val ring = parseLifeEvents(state).groupingBy { it }.eachCount()
        write(context, AwayBaseline(totals, ring))
    }

    /**
     * The parked baseline, or null when the app has never parked one. A
     * baseline without counters is no baseline: the counters are the spine
     * of the recap, and the ring alone cannot say what happened.
     */
    @Synchronized
    fun baseline(context: Context): AwayBaseline? =
        current(context).takeIf { it.totals != null }

    /**
     * Whether the recap's ritual line can be trusted. `current` is the ring
     * just fetched, `known` the parked one: a full ring on either side means
     * an event was dropped somewhere in the window, and a count diff over a
     * window that drops events under-reports or stays silent.
     */
    fun ritualCountsTrusted(current: List<String>, known: Map<String, Int>): Boolean =
        current.size < MAX_RING_EVENTS && known.values.sum() < MAX_RING_EVENTS

    @Synchronized
    private fun current(context: Context): AwayBaseline {
        cached?.let { return it }
        val raw = context.getSharedPreferences("duck", Context.MODE_PRIVATE)
            .getString(KEY, null)
        val parsed = if (raw == null) {
            AwayBaseline()
        } else {
            try {
                val payload = org.json.JSONObject(raw)
                val totals = payload.optJSONObject("totals")
                val emotions = totals?.optJSONObject("emotions")
                val ring = payload.optJSONObject("ring")
                AwayBaseline(
                    totals = totals?.let {
                        AwayTotals(
                            pets = it.optInt("pets", 0),
                            fed = it.optInt("fed", 0),
                            falls = it.optInt("falls", 0),
                            emotions = buildMap {
                                if (emotions != null) {
                                    for (name in emotions.keys()) put(name, emotions.optInt(name, 0))
                                }
                            },
                        )
                    },
                    ring = buildMap {
                        if (ring != null) {
                            for (name in ring.keys()) put(name, ring.optInt(name, 0))
                        }
                    },
                )
            } catch (_: Throwable) {
                // A corrupt baseline is no baseline: reporting the whole ring
                // as "while you were away" would invent an absence that never
                // was.
                AwayBaseline()
            }
        }
        cached = parsed
        return parsed
    }

    @Synchronized
    private fun write(context: Context, baseline: AwayBaseline) {
        cached = baseline
        val payload = org.json.JSONObject()
        baseline.totals?.let { totals ->
            val emotions = org.json.JSONObject()
            for ((name, count) in totals.emotions) emotions.put(name, count)
            payload.put(
                "totals",
                org.json.JSONObject()
                    .put("pets", totals.pets)
                    .put("fed", totals.fed)
                    .put("falls", totals.falls)
                    .put("emotions", emotions),
            )
        }
        val ring = org.json.JSONObject()
        for ((name, count) in baseline.ring) ring.put(name, count)
        payload.put("ring", ring)
        context.getSharedPreferences("duck", Context.MODE_PRIVATE)
            .edit().putString(KEY, payload.toString()).commit()
    }
}

/// The core's monotonic lifetime counters, parked at background and diffed on
/// return. Counters never roll over and never evict, so a rise is exactly
/// what happened while the app was away — the ring's counts can go silent
/// once it is full, these cannot.
data class AwayTotals(
    val pets: Int,
    val fed: Int,
    val falls: Int,
    val emotions: Map<String, Int>,
)

/// What the shell parked when the app went to the background: the lifetime
/// counters and the event ring from one read of /state.
data class AwayBaseline(
    val totals: AwayTotals? = null,
    val ring: Map<String, Int> = emptyMap(),
)

/// The recap of the spell away: the difference between the core's lifetime
/// counters now and the ones parked at the pause.
///
/// The counters are the spine: pets, feeds, falls and moods come from
/// /state.life's totals, which never evict, so a rise is exactly what the
/// duck did while the app was away. Only idle_ritual has no counter in the
/// core, so its line still reads the ring — and only while neither snapshot
/// was full enough to have dropped an event.
private fun awayRecap(state: String, baseline: AwayBaseline): String? {
    val totals = baseline.totals ?: return null
    val now = parseLifeFromState(state) ?: return null
    val parts = mutableListOf<String>()
    val pets = now.pets - totals.pets
    val feeds = now.fed - totals.fed
    val falls = now.falls - totals.falls
    val moods = now.emotions.count { (name, count) -> count > (totals.emotions[name] ?: 0) }
    val ring = parseLifeEvents(state)
    val rituals = if (AwayStore.ritualCountsTrusted(ring, baseline.ring)) {
        val counts = ring.groupingBy { it }.eachCount()
        (counts["idle_ritual"] ?: 0) - (baseline.ring["idle_ritual"] ?: 0)
    } else 0
    if (rituals > 0) parts.add(Copy.awayRituals(rituals))
    if (falls > 0) parts.add(Copy.awayFalls(falls))
    if (feeds > 0) parts.add(Copy.awayFeeds(feeds))
    if (pets > 0) parts.add(Copy.awayPets(pets))
    if (moods > 0) parts.add(Copy.awayMoods(moods))
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** The battery gauge as text: one filled circle per lit LED of the four. */
private fun gaugeBars(bars: Int): String {
    val lit = bars.coerceIn(0, 4)
    return buildString {
        repeat(4) { index -> append(if (index < lit) '●' else '○') }
    }
}
