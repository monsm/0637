package ai.duck.microduck

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Every word the shell says, in both languages.
 *
 * The duck is the same in either; only the labels change. Chinese is the
 * default when the system language is Chinese, English otherwise, and the
 * chip in the top bar switches it.
 */
object Copy {
    private const val PREFS = "duck"
    private const val KEY = "language"

    enum class Language(val label: String) {
        English("EN") {
            override val tag get() = "en-US"
        },
        Chinese("中文") {
            override val tag get() = "zh-CN"
        };

        /// The BCP-47 tag the speech recogniser listens in. The core's verb
        /// table accepts both languages, but a zh-CN recogniser transcribes
        /// English as Chinese noise, so the ear must match the screen.
        abstract val tag: String
    }

    // Compose snapshot state, not a plain global: a composable that reads a
    // Copy getter must recompose when the chip flips the language. The old
    // `languageTick` only invalidated Shell, and Compose skipped children
    // whose parameters had not changed — the thumb deck stayed English.
    private var cached by mutableStateOf<Language?>(null)

    fun load(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null)
        cached = saved?.let { value -> Language.entries.firstOrNull { it.name == value } }
            ?: if (Locale.getDefault().language.startsWith("zh")) Language.Chinese else Language.English
    }

    fun save(context: Context, language: Language) {
        cached = language
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, language.name).apply()
    }

    var language: Language
        get() = cached ?: if (Locale.getDefault().language.startsWith("zh")) Language.Chinese else Language.English
        set(value) { cached = value }

    private fun pick(en: String, zh: String) = if (language == Language.Chinese) zh else en

    // Live view
    val name get() = "MicroDuck"
    val fell get() = pick("it fell", "摔倒了")
    val waking get() = pick("waking the duck…", "正在唤醒鸭子…")
    val tapHint get() = pick(
        "drag to walk · long-press for skills · tap the duck to pet",
        "拖动走路 · 长按出技能 · 点鸭子摸摸",
    )
    val live get() = pick("Live", "实时")
    val director get() = pick("Director", "取景")
    val time get() = pick("Time", "时间")
    val skills get() = pick("Skills", "技能")
    // Skill ring section headings: actions and robotd emotions.
    val actions get() = pick("Actions", "动作")
    val emotions get() = pick("Emotions", "情绪")
    val sit get() = pick("sit", "坐下")
    val pickUp get() = pick("pick", "抓取")
    val grab get() = pick("Hold", "拎起")
    val putDown get() = pick("Drop", "放下")
    val held get() = pick("in a hand", "在手里")
    val feed get() = pick("Feed", "喂食")
    fun bowlRemaining(percent: Int) = pick("Food left: $percent%", "剩余食物：$percent%")
val awayTitle get() = pick("While you were away", "你不在时")
fun awayRituals(n: Int) = pick("played by itself ×$n", "自己演了 $n 出")
fun awayFalls(n: Int) = pick("fell ×$n", "摔了 $n 次")
fun awayFeeds(n: Int) = pick("ate ×$n", "吃了 $n 次")
fun awayPets(n: Int) = pick("petted ×$n", "被摸 $n 次")
fun awayMoods(n: Int) = pick("$n moods", "$n 种心情")
    // The duck's diary: today's real record, and the paragraph the person's
    // own model writes from it. Without a model the facts stand alone.
    val diary get() = pick("Ducky diary", "鸭子日记")
    val diaryFactsTitle get() = pick("Today, for real", "今天的真实记录")
    val diaryModelTitle get() = pick("Your model wrote", "你的模型写道")
    val diaryBusy get() = pick("Writing…", "正在写…")
    val diaryEmpty get() = pick("Nothing happened yet today.", "今天还什么都没发生。")
    val diaryNeedModel get() = pick(
        "Set a model endpoint in AI companion to hear the day in the duck's own words.",
        "在 AI 伙伴里配置接口，就能听鸭子用自己的话讲这一天。",
    )
    fun diaryGifts(n: Int) = pick("$n gift(s) from neighbours", "收到邻居 $n 份礼物")
    // The speak button on the diary: the system voice reading the real facts
    // (or the model's paragraph) aloud. Honest about the stand-in: this is
    // the phone speaking FOR the duck, not the duck's own formant voice.
    val speak get() = pick("Let it speak", "让它说")
    val stopSpeaking get() = pick("Stop", "停下")
    val speakNote get() = pick(
        "The system voice speaks for it — not the duck's own synth.",
        "系统声音替它说——不是鸭子自己的合成嗓。",
    )
val quack get() = pick("Quack", "叫一声")
    val drive get() = pick("drive", "驱动")
    fun stick(mode: String): String = when (mode) {
        "head" -> pick("look", "看")
        "body" -> pick("pose", "姿态")
        "path" -> pathMode
        else -> pick("drive", "驱动")
    }
    val walk get() = pick("walk", "走")
    val roller get() = pick("roller", "轮")
    // Path mode: draw the walk on the stage, then let the duck follow it.
    val pathMode get() = pick("Path", "画路走")
    val pathGo get() = pick("Walk it", "走这条路")
    val pathClear get() = pick("Clear", "清掉")
    val pathCancel get() = pick("Stop", "不走了")
    fun pathStep(step: Int, total: Int) = pick("Step $step of $total", "第 $step 步，共 $total 步")
    val pathDone get() = pick("Walked the whole path", "走完全程啦")
    val pathPostcard get() = pick("Keep it", "存成明信片")

    // Echo game (玩法: the duck sings, the child answers in the same order).
    val echoTitle get() = pick("Echo game", "回声游戏")
    val echoStart get() = pick("Start", "开始")
    val echoAgain get() = pick("Again", "再来")
    fun echoRound(n: Int) = String.format(pick("Round %d", "第 %d 关"), n)
    val echoWon get() = pick("You learned it!", "你学会啦！")
    // RPS: the duck answers with its body — sit is the rock, stand the
    // paper, a kick the scissors.
    /** A bond milestone, said once when it first crosses (real care.bond). */
    fun bondMilestone(percent: Int): String = if (percent >= 80) {
        pick("It treats you as family", "它把你当自己人了")
    } else {
        pick("It trusts you more", "它更信任你了")
    }
    val bondStageStranger get() = pick("Stranger", "陌生")
    val bondStageWarming get() = pick("Getting used to you", "开始熟悉")
    val bondStageClose get() = pick("Close", "亲近")
    val bondStageBonded get() = pick("Bonded", "黏你")
    val bondEffectStranger get() = pick("Every touch still feels new", "每次接触都还新鲜")
    val bondEffectWarming get() = pick("It settles faster when you are near", "你在旁边时它平静得更快")
    val bondEffectClose get() = pick("Its heart is calmer around you", "有你在，心跳更稳")
    val bondEffectBonded get() = pick(
        "A full bond lifts its mood and slows its heart the most",
        "满羁绊最提心情、最稳心跳",
    )
    fun bondStageLine(name: String, effect: String) = pick("Bond: $name · $effect", "羁绊：$name · $effect")
    fun bondMilestoneDate(percent: Int, date: String) = pick("Bond $percent · $date", "羁绊 $percent · $date")
    val autoPostcard get() = pick("Auto postcard", "自动存明信片")
    val autoPostcardNote get() = pick("When a walk ends", "走完路自动存一张")
    val rpsTitle get() = pick("Rock paper scissors", "猜拳")
    val rpsDuckThrew get() = pick("The duck threw", "鸭子出了")
    val rpsYou get() = pick("You", "你")
    val rpsDuck get() = pick("Duck", "鸭")
    val rpsRock get() = pick("rock", "石头")
    val rpsPaper get() = pick("paper", "布")
    val rpsScissors get() = pick("scissors", "剪刀")
    fun rpsResult(outcome: String): String = when (outcome) {
        "win" -> pick("You win!", "你赢了！")
        "lose" -> pick("The duck wins!", "鸭子赢了！")
        else -> pick("Again!", "再来！")
    }

    // The five small games (2026-11-25). Every word below is a prompt for a
    // real verb; nothing here is a score the duck did not earn.
    val rallyTitle get() = pick("Kick rally", "左右开弓")
    fun rallyStep(n: Int) = String.format(pick("Step %d of 6", "第 %d 步，共 6 步"), n)
    val rallyLeftTurn get() = pick("Left foot", "轮到左踢")
    val rallyRightTurn get() = pick("Right foot", "轮到右踢")
    val rallyWrong get() = pick("Not that foot", "换一只脚")
    val rallyDone get() = pick("Rally done!", "开弓完成！")
    val charadesTitle get() = pick("Mood charade", "情绪哑剧")
    val charadesPrompt get() = pick("Which mood is it?", "它在演什么？")
    val charadesRight get() = pick("Right!", "猜对了！")
    val charadesWrong get() = pick("Not that one", "猜错了")
    val freezeTitle get() = pick("Mood freeze", "表情木头人")
    val freezeMove get() = pick("Dance!", "动起来！")
    val freezeStop get() = pick("Freeze!", "定住！")
    val freezeDone get() = pick("That's the round", "演完了")
    val todayTitle get() = pick("Did it happen today?", "它今天有没有")
    val todayWalk get() = pick("Did we walk today?", "今天走过吗")
    val todayPets get() = pick("Was it petted today?", "今天被摸过吗")
    val todayFalls get() = pick("Did it fall today?", "今天摔过吗")
    val todayFed get() = pick("Did it eat today?", "今天吃过吗")
    val todayYes get() = pick("Yes", "是")
    /** The card could not reach the duck's own record. It says so instead
     *  of staying blank: a card that does nothing looks broken. */
    val todayNoAnswer get() = pick("The duck's day has not arrived yet", "还没收到鸭子今天的记录")
    val todayNo get() = pick("No", "不是")
    fun todayMetres(m: Double) = String.format(pick("Today: %.1f m", "今天走了 %.1f 米"), m)
    fun todayCount(n: Int) = String.format(pick("Today: %d times", "今天 %d 次"), n)
    val soundTitle get() = pick("Sound Simon", "声音指挥官")
    val soundPromptLaugh get() = pick("Clap to make it laugh", "拍手让它笑")
    val soundPromptCurious get() = pick("Whistle to make it curious", "吹口哨让它好奇")
    val soundHeard get() = pick("Heard it!", "听到了！")
    val soundMissed get() = pick("Nothing heard", "没听到")
    // The room microphone is off, so the duck cannot hear the clap or the
    // whistle at all. The game says so and offers the switch.
    val soundNeedMic get() = pick("Turn the room microphone on first", "先打开房间麦克风")
    val soundMicOn get() = pick("Microphone on", "麦克风已开")
    // The seven remaining games (2026-11-26): reverse command / follow the
    // pose / red light / fast-forward day / find it / little ledger / whisper.
    // Pose and mood words come from skillLabel, so only prompts are here.
    val reverseTitle get() = pick("Do the opposite", "反向指令")
    val reverseWrong get() = pick("The other way", "要反过来")
    val postureTitle get() = pick("Follow the pose", "照我做")
    val posturePrompt get() = pick("Do the same one", "做同一个")
    val lightTitle get() = pick("Red light, green light", "红灯停绿灯行")
    val lightGreen get() = pick("Green!", "绿灯！")
    val lightRed get() = pick("Red!", "红灯！")
    val fastTitle get() = pick("Fast-forward the clock", "快进照护时钟")
    val fastOn get() = pick("60× running", "60× 运行中")
    val fastStart get() = pick("Start 60×", "开始 60×")
    val fastOff get() = pick("Fast-forward off", "快进 · 关")
    val fastNote get() = pick("60× · stops itself after 20 s", "60× · 20 秒后自动停")
    fun fastResult(h0: Double, h1: Double, m0: Double, m1: Double) = pick(
        "hunger %.2f → %.2f · mood %.2f → %.2f".format(h0, h1, m0, m1),
        "饥饿 %.2f → %.2f · 心情 %.2f → %.2f".format(h0, h1, m0, m1),
    )
    val findTitle get() = pick("Find it", "找一找")
    val findPrompt get() = pick("Touch where it says", "摸它说的那里")
    val findHead get() = pick("Head", "摸头")
    val findBelly get() = pick("Belly", "摸肚子")
    val findFeet get() = pick("Feet", "摸脚")
    val ledgerTitle get() = pick("Little ledger", "小账本")
    val ledgerRefresh get() = pick("Read it", "读一读")
    val ledgerWalk get() = pick("Walked", "走了")
    val ledgerPets get() = pick("Petted", "被摸")
    val ledgerFalls get() = pick("Fell", "摔倒")
    val ledgerFed get() = pick("Ate", "吃饭")
    val ledgerSkills get() = pick("Tricks", "把戏")
    val whisperTitle get() = pick("Pass a whisper", "传悄悄话")
    val whisperListen get() = pick("Whisper to me", "悄悄说给我听")
    val whisperPrompt get() = pick("What did it say?", "它刚才说了什么？")
    val whisperAgain get() = pick("Again", "再听一次")
    // A game card names the today-quest its real actions move. The title and
    // done flag come from /state.quests; the prefix is the only fixed words.
    // The block editor's prop group: one tap writes "when I clap -> kick the
    // ball" with words the duck already knows. No new action or trigger.
    val ruleProps get() = pick("Props", "道具")
    val questNotePrefix get() = pick("Goal: ", "今日目标：")
    val questNoteDonePrefix get() = pick("Goal met: ", "今日目标达成：")

    // Each game's start key says its own words: Play more stacks several
    // games, and a repeated 开始 made a tap land on the neighbour's start.
    val rallyGo get() = pick("Start the rally", "开弓")
    val charadeGo get() = pick("Start guessing", "开始猜")
    val freezeGo get() = pick("Play a round", "演一段")

    /** The four pads are the duck's own synth voices, named as onomatopoeia. */
    fun echoSound(tag: String): String = when (tag) {
        "chirp" -> pick("chirp", "叽")
        "coo" -> pick("coo", "咕咕")
        "peck" -> pick("tock", "嗒")
        else -> pick("huh?", "嗯?")
    }
    val viewfinder get() = pick("VIEWFINDER", "取景器")
    val couldNotStart get() = pick("MicroDuck could not start", "MicroDuck 无法启动")
    /** Startup failure in words a person can act on. The raw text is a log line. */
    fun humanError(raw: String): String {
        val lower = raw.lowercase()
        if (lower.contains("bundle") || lower.contains("resource") ||
            lower.contains("no such file") || lower.contains("not found")
        ) {
            return pick(
                "The app's files are incomplete. Reinstall the app.",
                "应用资源不完整，请重新安装",
            )
        }
        if (lower.contains("metal") || lower.contains("render") || lower.contains("shader") ||
            lower.contains("gpu") || lower.contains("opengl")
        ) {
            return pick(
                "The picture could not start on this phone. Open the app again.",
                "画面没能启动，请重新打开 App",
            )
        }
        return pick(
            "The duck could not wake up. Open the app again.",
            "鸭子没能醒来，请重新打开 App",
        )
    }
    val retry get() = pick("Try again", "重试")
    // First-launch hint: shown once above the bottom bar, then never again.
    val firstLaunchHint get() = pick(
        "Drag to walk · long-press for skills · tap the duck to pet",
        "拖动走路 · 长按出技能 · 点鸭子摸摸",
    )

    // Instrument sheet
    val thisDuck get() = pick("This duck", "这只鸭子")
    val duckFace get() = pick("Duck's face", "鸭子的脸")
    // The one More drawer (B4): four groups, at most four rows each.
    val more get() = pick("More", "更多")
    val playMore get() = pick("Play more", "玩一玩")
    val tools get() = pick("Tools", "工具")
    val groupPlay get() = pick("Play", "玩")
    val groupTogether get() = pick("Together", "一起")
    val groupRecord get() = pick("Record", "记录")
    val dailyQuests get() = pick("Daily quests", "每日任务")
    val stickModes get() = pick("Controls", "操控方式")
    val pathRowNote get() = pick("Draw a route, then walk it", "画一条路，让它走")
    val blocksRowNote get() = pick("When this, then that", "当……就……")
    val danceRowNote get() = pick("Record a move, then replay it", "录下来，再重演")
    val peersRowNote get() = pick("Chorus · gifts · nearby", "合唱 · 互送礼物 · 附近")
    val questsRowNote get() = pick("Three small goals a day", "每天三个小目标")
    val dexRowNote get() = pick("Moods you have met", "见过多少种心情")
    val languageRow get() = pick("Language", "语言")
    val nightRowNote get() = pick("Let it sleep", "让鸭子睡下")
    val morningRowNote get() = pick("Wake the duck", "叫醒鸭子")
    val tiltLook get() = pick("Tilt to look", "倾斜看")
    // Keys the iOS dictionary already had: the instrument, the face and the
    // phone's own sensors. Values copied verbatim so the two sides agree.
    val battery get() = pick("pack", "电池")
    val branches get() = pick("branches", "分叉数")
    val branchCompare get() = pick("Branch vs trunk", "分支对比")
    val branchThis get() = pick("this branch", "此分支")
    val branchTrunk get() = pick("the trunk", "主干")
    fun branchLine(metres: Double, falls: Int, rolls: Int, powered: Double) = pick(
        "%.1f m · %d falls · %d rolls · %.1f s".format(metres, falls, rolls, powered),
        "%.1f 米 · 摔 %d 次 · 翻滚 %d 次 · %.1f 秒".format(metres, falls, rolls, powered),
    )
    val bringup get() = pick("bring-up", "启动阶段")
    val camera get() = pick("camera", "相机")
    val cameraUnavailable get() = pick("NO CAMERA", "无相机")
    val danceSaved get() = pick("Saved on this phone", "已存在这台手机")
    val danceStepPet get() = pick("Pet", "摸摸")
    val depth get() = pick("depth", "深度")
    val fallen get() = pick("fallen", "已摔倒")
    val gain get() = pick("gain", "增益")
    val gauge get() = pick("gauge", "电量灯")
    val gravityZ get() = pick("gravity z", "重力 z")
    val heard get() = pick("heard", "听到")
    val imu get() = pick("IMU warm", "IMU 预热")
    val imuWarming get() = pick("IMU warming", "IMU 预热中")
    val ledStatus get() = pick("status", "状态灯")
    val menu get() = pick("Menu", "菜单")
    val mouth get() = pick("beak", "嘴")
    val no get() = pick("no", "否")
    val progress get() = pick("Daily", "每日")
    val provenance get() = pick("Provenance", "出处")
    val reload get() = pick("Reload AI", "重载 AI")
    val sensorNote get() = pick(
        "None of these is part of the duck's 61-D observation. The IMU is a shove, the rest is the room.",
        "这些都不在鸭子的 61 维观测里。IMU 是推力，其余是房间。",
    )
    val speechOff get() = pick("off", "未开启")
    val speechOnDeviceMissing get() = pick("no local model", "无本地模型")
    val state get() = pick("State", "状态")
    val tiltLookOn get() = pick("Tilt to look: on", "倾斜看：开")
    val trunkZ get() = pick("trunk z", "躯干高度")
    val voiceNote get() = pick(
        "Chinese speech is recognised on this phone and handed to the duck as text. The audio never leaves the phone.",
        "中文语音在本机识别成文字再交给鸭子，音频不会离开手机。",
    )
    val wakeFailed get() = pick("did not wake up", "没能醒来")
    val whatPhoneSenses get() = pick("What the phone senses", "手机感知到什么")
    val yes get() = pick("yes", "是")

    /** The battery gauge's own words, the same five the iOS face shows. */
    fun faceGauge(raw: String): String = when (raw) {
        "Unknown" -> pick("unknown", "未知")
        "Critical" -> pick("critical", "耗尽")
        "Low" -> pick("low", "偏低")
        "One" -> pick("one light", "一格")
        "Two" -> pick("two lights", "两格")
        "Three" -> pick("three lights", "三格")
        else -> raw
    }

    /** The idle look-around, said in words with the percentage the core publishes. */
    fun lookingAround(percent: Int): String = pick("looking around $percent%", "四处张望 $percent%")

    val close get() = pick("Close", "关闭")

    // D4: the stage's accessibility face — one label and four actions.
    val duckStage get() = pick("Duck stage", "鸭子舞台")
    val walkStep get() = pick("Walk forward a step", "向前走一步")
    val turnLeft get() = pick("Turn left", "左转")
    val turnRight get() = pick("Turn right", "右转")
    val petIt get() = pick("Pet the duck", "摸摸它")
    // The floor props, for a screen reader: the stage is one element, so
    // these are its named actions, not separate controls.
    val propPlayBall get() = pick("Kick the ball", "踢球")
    val propPlayHoop get() = pick("Roll through the hoop", "钻呼啦圈")
    val propPlayBlocks get() = pick("Pick up the blocks", "捡积木")
    val propPlayMirror get() = pick("Look in the mirror", "照镜子")
    val propPlayCushion get() = pick("Sit on the cushion", "坐垫子")
    // The self-play switch: the duck chooses a prop and walks to it when it
    // has been left alone. Off by default — a duck that moves on its own
    // must be asked for.
    val selfPlay get() = pick("Plays on its own", "自己玩")
    val selfPlayOn get() = pick("Plays on its own · On", "自己玩 · 开")
    val selfPlayAction get() = pick("Toggle playing on its own", "自己玩开关")
    val timeMachine get() = pick("Time machine", "时间机器")
    // Direction A: the wall clock and the brass barometer.
    val wallClock get() = pick("Wall clock", "挂钟")
    val readings get() = pick("Readings", "读数")
    val freeze get() = pick("Freeze", "冻结")
    val resume get() = pick("Resume", "继续")
    val step get() = pick("Step", "单步")
    val rewind get() = pick("Rewind", "倒回")
    val fork get() = pick("Fork", "分叉")
    val api get() = "AI API :8765 · MCP /mcp"
    val microphone get() = pick("microphone", "麦克风")
    val denied get() = pick("denied", "未授权")
    // Spoken commands: the platform recognizer as a second, opt-in channel.
    val voiceCommands get() = pick("Voice commands", "语音指令")
    val voiceEar get() = pick("Understand Chinese", "听懂中文")
    val speechListening get() = pick("listening", "聆听中")
    val speechUnavailable get() = pick("unavailable", "不可用")
    val behavior get() = pick("behaviour", "此刻")

    /**
     * The core's state machine, said in words a person would use.
     *
     * `/state.label` is the protocol's `char label[64]` copied verbatim:
     * `held`, `limp_fall`, `mode: walk`, `policy reloaded`, sometimes a
     * refused skill's error. None of that belongs on the stage. The
     * instrument keeps the raw string; the first screen reads this.
     */
    fun behaviourOf(raw: String): String = when (raw) {
        "held" -> pick("in a hand", "被拎着")
        "limp", "limp_fall" -> pick("fell over", "摔倒了")
        "homing" -> pick("steadying itself", "正在站稳")
        "mode: walk" -> pick("walk", "散步中")
        "mode: roller" -> pick("rolling", "滚轮中")
        "policy reloaded" -> pick("just woke up", "刚睡醒")
        "idle" -> pick("hanging out", "待着")
        "walk" -> pick("walk", "散步中")
        "stand" -> pick("stand", "站着")
        "sit" -> pick("sit", "坐着")
        "ready" -> pick("on its feet", "站稳了")
        "rest" -> pick("dozing", "打盹中")
        "off" -> pick("resting", "歇着")
        "pose" -> pick("posing", "摆姿势")
        "shutdown" -> pick("lying down", "趴下了")
        // A refused skill can write a whole error into the label. The label
        // is not a debug surface; anything unknown is a duck being a duck.
        else -> pick("hanging out", "待着")
    }
    // The companion layer: three numbers and a nap. "Fullness" is shown so a
    // full bar means fed, not starving.
    val care get() = pick("Companion", "陪伴")
    val fullness get() = pick("fullness", "饱腹")
    val mood get() = pick("mood", "心情")
    val bond get() = pick("bond", "亲密")
    val dozing get() = pick("dozing", "打盹中")
    fun careLine(hunger: Double, mood: Double, bond: Double, asleep: Boolean): String {
        // Same rounding as iOS: percentages are read, and 67.4999… must not
        // read one point lower on one platform than the other.
        val full = ((1.0 - hunger) * 100).roundToInt()
        val moodPercent = (((mood + 1) / 2) * 100).roundToInt()
        if (asleep) return "$dozing · $fullness $full%"
        if (hunger > 0.65) return pick("hungry · fullness $full%", "饿了 · 饱腹 $full%")
        if (mood < -0.2) return pick(
            "a little sad · bond ${(bond * 100).toInt()}%",
            "有点难过 · 亲密 ${(bond * 100).toInt()}%",
        )
        return pick("content · mood $moodPercent%", "心情不错 · 心情 $moodPercent%")
    }
    /**
     * The first screen's one-line mood: how it feels, with no numbers. The
     * percentages are readings for the instrument, not something a pet wears
     * on its face.
     */
    fun moodLine(hunger: Double, mood: Double, asleep: Boolean): String {
        if (asleep) return pick("fast asleep", "睡着了")
        if (hunger > 0.65) return pick("a little hungry", "有点饿了")
        if (mood < -0.2) return pick("a little sad", "有点难过")
        return pick("in a good mood", "心情不错")
    }
    // The chosen night: the child puts the duck to sleep on purpose, the row
    // says how long it has been quiet, and morning wakes it.
    val goodNight get() = pick("Good night", "晚安")
    val goodMorning get() = pick("Good morning", "早安")
    fun nightQuiet(minutes: Int) = pick("Quiet for $minutes min", "已经安静 $minutes 分钟")
    fun goodMorningLine(minutes: Int) = pick(
        "Good morning! Quiet for $minutes min",
        "早安！昨晚安静了 $minutes 分钟",
    )
    val trickBook get() = pick("Tricks", "把戏")
    /** The label for the API token: what a tool on another machine has to
     *  send, so the duck's own history cannot be rewritten from the network. */
    val apiToken get() = pick("API token (for other machines)", "API 令牌（给别的机器）")
    // Daily quests.
    val quests get() = pick("Today's quests", "今日小挑战")
    val questDone get() = pick("Done", "完成")
    fun questStreak(days: Int) = pick("$days-day streak", "连续 $days 天")
    fun visitStreakDays(days: Int) = pick("Visit streak: $days days", "来访连续 $days 天")
    fun questStreakDays(days: Int) = pick("Quest streak: $days days", "任务连续 $days 天")
    fun streakBest(days: Int) = pick("Best: $days days", "最长 $days 天")
    val questsOffline get() = pick("Today's board has not arrived yet", "还没收到今天的任务板")
    val goalsToday get() = pick("Today's goals", "今日目标")
    val questAllDone get() = pick("All done — the duck is proud of you!", "全部完成，鸭子为你骄傲！")
    // Dance Studio.
    val dance get() = pick("Dance Studio", "编舞铺")
    val danceHint get() = pick(
        "Press Record, then do anything: a skill, a quack, a treat. Press Play and the duck repeats it.",
        "按录制，然后做动作：技能、叫声、喂食。按播放，鸭子照着重演。",
    )
    val danceEmpty get() = pick("No steps yet", "还没有动作")
    val danceRecord get() = pick("Record", "录制")
    val danceStopRecord get() = pick("Stop recording", "停止录制")
    val dancePlay get() = pick("Play", "播放")
    val danceStop get() = pick("Stop", "停止")
    val danceTry get() = pick("Try these while recording:", "录制时点这些：")
    val danceStepSound get() = pick("Quack", "叫一声")
    // Morning postcard.
        val postcardKeep get() = pick("Keep", "收藏")
        val postcardQuiet get() = pick("A quiet night.", "安静的一夜。")
    val postcardShelf get() = pick("Postcards", "明信片")
    val postcardSaved get() = pick("Kept to the shelf", "已收藏")
    val postcardNone get() = pick("No postcards yet", "还没有明信片")
    /** D5 empty-state exits: every empty surface ends on a real action. */
    val emptyPlayAction get() = pick("Go play with the duck", "去陪它玩")
    val emptyPostcardAction get() = pick("Take a photo", "去拍一张")
    val emptyCollectionAction get() = pick("Give it a try", "去练一练")
    val emptyRetryAction get() = pick("Look again", "再找找")
    fun postcardMetres(m: Double) = pick("lifetime distance ${"%.1f".format(m)} m", "一生走了 ${"%.1f".format(m)} 米")
    // Mood dex.
    val dex get() = pick("Mood dex", "情绪图鉴")
    val dexMoves get() = pick("Moves", "招式")
    val dexMoods get() = pick("Moods", "情绪")
    val dexNever get() = pick("not yet", "还没见过")
    val dexFirst get() = pick("first", "初次")
    // The collection page (F3): the core's own lifetime record for every
    // official mood and trick, with the first day it was unlocked. A day the
    // core does not know stays empty and the page shows —; never a guess.
    val collectionTitle get() = pick("Mood book", "情绪图鉴")
    val collectionMoods get() = pick("Moods", "情绪")
    val collectionTricks get() = pick("Tricks", "把戏")
    val collectionFirst get() = pick("First unlocked", "首次解锁")
    val collectionLocked get() = pick("Not tried yet", "还没试过")
    val collectionEmpty get() = pick("Nothing in the mood book yet", "图鉴还是空的")
    // The badge shelf (G3): earned from the same /collection counts, never
    // from a separate ledger. The names are the ticket's, word for word with
    // iOS; a locked badge still shows its true progress.
    val badgeSection get() = pick("Badges", "徽章")
    val badgeFirstMood get() = pick("First feeling", "初次心动")
    val badgeAllMoods get() = pick("All 13 moods", "十三种心情")
    val badgeFirstTrick get() = pick("First lesson", "第一课")
    val badgeAllTricks get() = pick("Trick school", "把戏毕业")
    val badgeMoods10 get() = pick("10 moods", "十次心情")
    val badgeMoods100 get() = pick("100 moods", "百次心情")
    val badgeMoods1000 get() = pick("1000 moods", "千次心情")
    val badgeTricks10 get() = pick("10 tricks", "十次把戏")
    val badgeTricks100 get() = pick("100 tricks", "百次把戏")
    // Teaching the duck words (G3): a phrase -> wire target table that lives
    // on this phone and is replayed to the core once it is ready.
    val aliasTitle get() = pick("Teach your words", "教它说话")
    val aliasHint get() = pick("Say this", "说这个")
    val aliasDoes get() = pick("and the duck does", "然后鸭子做")
    val aliasAdd get() = pick("Add", "添加")
    val aliasEmpty get() = pick("No words yet", "还没有教过")
    val aliasLocalOnly get() = pick("Saved on this phone", "只存在这台手机")
    val aliasTooLong get() = pick("Too long", "太长了")
    // The vet book, and the file it exports.
    val lifeRecord get() = pick("Life record", "终身记录")
    val walked get() = pick("walked", "走过")
    val rolls get() = pick("rolls", "翻滚")
    val pickups get() = pick("picked up", "被抱起")
    // The record card's grid: the highlights the core's vetbook.json
    // publishes, named as its own Markdown names them. Keys and values
    // carried verbatim from the iOS ticket's set so the two cards agree.
    val vetbookCardShare get() = pick("Share card", "分享卡片")
    val vetbookCardNone get() = pick("No records yet", "还没有记录")
    val vetbookCardPowered get() = pick("time together", "陪伴时长")
    val vetbookFalls get() = pick("falls", "摔倒")
    val vetbookSoftLandings get() = pick("soft landings", "稳稳落地")
    val vetbookPets get() = pick("petted", "被摸")
    val vetbookFed get() = pick("fed", "被喂")
    val vetbookClaps get() = pick("claps", "拍手")
    val vetbookWhistles get() = pick("whistles", "口哨")
    val exportVetbook get() = pick("Export vet book", "导出记录")
    val shareVetbook get() = pick("Share vet book", "分享记录")
    // The Director photo.
    val photoTitle get() = pick("Your duck, in your room", "你的鸭子，在你房间")
    val photoTake get() = pick("Take photo", "拍照")
    val photoShort get() = pick("Photo", "拍照")
    val savePhoto get() = pick("Save", "保存")
    val saved get() = pick("Saved", "已保存")
    val saveFailed get() = pick("No photo access", "无相册权限")
    val share get() = pick("Share", "分享")
    fun heardSound(kind: String): String = when (kind) {
        "clap" -> pick("heard a clap!", "听到拍手！")
        "whistle" -> pick("heard a whistle!", "听到口哨！")
        "pet" -> pick("felt a gentle stroke", "感觉到一次抚摸")
        else -> kind
    }
    // The block rules a child programs.
    val blocks get() = pick("Blocks", "积木规则")
        val ruleWhen get() = pick("When", "当")
    val ruleThen get() = pick("then", "就")
    val addRule get() = pick("Add", "添加")
    val ruleChain get() = pick("then also", "然后再")
    val ruleChainAdd get() = pick("Add step", "加一步")
    fun ruleEvery(seconds: Int) = pick("every $seconds s", "每 $seconds 秒")
    val ruleJournal get() = pick("Recently ran", "最近触发")
    val ruleTestPet get() = pick("Try it: pet the duck", "试一下：摸摸鸭子")
    val ruleTestClap get() = pick("Try it: clap near the duck", "试一下：在鸭子旁拍手")
    val ruleTestWhistle get() = pick("Try it: whistle near the duck", "试一下：在鸭子旁吹口哨")
    val ruleTestTimer get() = pick("Runs on its own each period", "按周期自己运行")
    val creations get() = pick("Creation shelf", "创作架")
    val creationsExport get() = pick("Share everything", "分享全部创作")
    val creationsImport get() = pick("Paste creations", "粘贴创作")
    val creationsDone get() = pick("Creations kept", "已收进创作架")
    val creationsFailed get() = pick("That text is not a creation", "这段文字不是创作")
    val ruleGuide get() = pick("1 When · 2 Then · 3 What · 4 And again", "1 当 · 2 就 · 3 做什么 · 4 再然后")
    val ruleLimit get() = pick("Full (8/8)", "已满（8/8）")
    val deleteRule get() = pick("Delete", "删除")
    // Sharing a program between phones: the share sheet carries it as text,
    // the paste chip reads a program back.
    val rulesShare get() = pick("Share program", "分享程序")
    val rulesPaste get() = pick("Paste program", "粘贴程序")
    val rulesPasteFailed get() = pick(
        "That text is not a duck program",
        "这段文字不是鸭子程序",
    )
    fun rulesPasted(count: Int) = pick(
        "Imported $count block(s)",
        "导入了 $count 条积木",
    )
    /** The core refused the program: the editor puts the old one back. */
    val rulesRefusedText get() = pick(
        "The duck would not take that program, so nothing changed",
        "鸭子没有接受这份程序，所以什么都没变",
    )
    /** The core's own program has not been read yet, so there is nothing to merge onto. */
    val rulesNotReady get() = pick(
        "The duck has not finished starting; try again in a moment",
        "鸭子还没启动完，等一下再试",
    )
    /** An imported timer whose period the core would refuse (5..3600 s). */
    val rulesTimerPeriodBad get() = pick(
        "A timer needs 5 to 3600 seconds; that block was not imported",
        "定时需要 5 到 3600 秒，这一条没有导入",
    )
    val rulesEmpty get() = pick(
        "No rules yet. Build one: when I clap, roll over.",
        "还没有规则。拼一个：拍手，就翻滚。",
    )
    fun ruleTrigger(trigger: String): String = when (trigger) {
        "clap" -> pick("clap", "拍手")
        "whistle" -> pick("whistle", "吹口哨")
        "pet" -> pick("pet me", "摸摸我")
        "timer" -> pick("the timer", "定时")
        else -> trigger
    }
    fun ruleKind(action: String): String = when (action) {
        "skill" -> pick("move", "动作")
        "emotion" -> pick("mood", "心情")
        "sound" -> pick("sound", "声音")
        "light" -> pick("light", "灯")
        else -> action
    }

    /** The duck's own lamp, at the seven official colours (leds::COLORS). */
    fun lightColour(value: String): String = when (value) {
        "red" -> pick("red", "红")
        "green" -> pick("green", "绿")
        "blue" -> pick("blue", "蓝")
        "yellow" -> pick("yellow", "黄")
        "cyan" -> pick("cyan", "青")
        "magenta" -> pick("magenta", "紫")
        "white" -> pick("white", "白")
        "off" -> pick("off", "关灯")
        else -> value
    }
    // Other ducks on the same Wi-Fi.
    val peers get() = pick("Neighbours", "邻居")
    val peerSayHi get() = pick("Say hi", "打招呼")
    val peerSayAll get() = pick("Say hi to everyone", "向大家问好")
    val peerFind get() = pick("Find ducks on this Wi-Fi", "在 Wi-Fi 里找鸭子")
    val peersEmpty get() = pick("Looking for ducks on this Wi-Fi…", "正在同一 Wi-Fi 里找鸭子…")
    val peerRepliedLabel get() = pick("answered", "已回应")
    val peerNew get() = pick("new", "新朋友")
    fun peerGreeted(name: String) = pick("$name says hi!", "$name 向你问好！")
    fun peerReplied(name: String) = pick("$name answered!", "$name 回应了！")
    // Gifts between neighbours: a treat for the tummy, a cheer for the mood,
    // and the one-line pill the receiver shows.
    val giftTreat get() = pick("Treat a neighbour", "给邻居一颗")
    val giftEmotion get() = pick("Cheer a neighbour", "逗邻居笑")
    fun giftReceivedTreat(name: String) = pick("$name sent a treat", "$name 送来一颗零食")
    fun giftReceivedEmotion(name: String) = pick("$name cheered you up", "$name 逗你笑了")
    /// The mood arrived while the duck was busy: it was sent, it was not played.
    fun giftMissedEmotion(name: String) = pick("$name sent a cheer", "$name 送来一份心意")
    // The room's chorus: every duck performs the same moves together.
    val chorus get() = pick("Chorus", "合唱")
    val gifts get() = pick("Gifts", "互送礼物")

    // 成长手册（Android 立项，2026-11-16）：与 iOS ProgressKit 的成就同 id
    // 同条件；名称/说明走 Copy，语言切换即时生效。
    val achFirstTrickName get() = pick("First trick", "第一次把戏")
    val achFirstTrickDetail get() = pick("Make it perform a trick", "让它做一个技能动作")
    val achFirstFeedName get() = pick("First meal", "第一次喂食")
    val achFirstFeedDetail get() = pick("Feed it a meal", "喂它吃一顿饭")
    val achFirstPostcardName get() = pick("First postcard", "第一张明信片")
    val achFirstPostcardDetail get() = pick("Take a photo postcard", "拍一张照片明信片")
    val achFirstGiftName get() = pick("Neighbour gift", "邻居礼物")
    val achFirstGiftDetail get() = pick("A gift from a neighbour arrives", "和邻居互送一次礼物")
    val achStreak3Name get() = pick("3-day streak", "连续 3 天")
    val achStreak3Detail get() = pick("Come back 3 days in a row", "连续 3 天回来看它")
    val achStreak7Name get() = pick("7-day streak", "连续 7 天")
    val achStreak7Detail get() = pick("Come back 7 days in a row", "连续 7 天回来看它")
    val achWalk100Name get() = pick("100 m walked", "累计散步 100 米")
    val achWalk100Detail get() = pick("Walk 100 metres in total", "散步加起来走满 100 米")
    val achPet100Name get() = pick("100 pets", "累计摸 100 次")
    val achPet100Detail get() = pick("Pet it 100 times in total", "摸它加起来满 100 次")
    val achLateNightName get() = pick("Late-night company", "深夜陪伴")
    val achLateNightDetail get() = pick("Keep it company between midnight and 5 am", "在凌晨 0–5 点陪陪它")
    val achWalk30Name get() = pick("30 m in one walk", "一次散步 30 米")
    val achWalk30Detail get() = pick("Walk 30 metres in one go", "一口气散步走满 30 米")
    val achSoundPetFirstName get() = pick("A stroke of sound", "听见抚摸")
    val achSoundPetFirstDetail get() = pick("Let the microphone hear a gentle stroke", "让麦克风听见一次轻轻抚摸")
    val achSoundPet100Name get() = pick("A hundred strokes", "一百次听见抚摸")
    val achSoundPet100Detail get() = pick("The microphone has heard 100 strokes", "麦克风听见一百次抚摸")
    // The health gate's own words; an unknown wire word stays raw.
    val healthTitle get() = pick("Health", "健康")
    fun healthVerdict(raw: String) = when (raw) {
        "healthy" -> pick("healthy", "正常")
        "degraded" -> pick("degraded", "受限")
        "unhealthy" -> pick("unhealthy", "不健康")
        else -> raw
    }
    fun healthReason(raw: String) = when (raw) {
        "deadman" -> pick("no fresh command", "没有新的指令")
        "stale" -> pick("stale command", "指令过期")
        "policy_error" -> pick("policy error", "策略出错")
        "bus_errors" -> pick("motor bus errors", "电机总线错误")
        "fallen" -> pick("fallen", "摔倒了")
        "floor" -> pick("floor contact", "碰到地面")
        "tilt" -> pick("tilted", "倾斜过大")
        else -> raw
    }
    val limitedByTitle get() = pick("Limited by", "受限原因")
    val noticeTitle get() = pick("Notice", "提示")
    val tuckIn get() = pick("Tuck in", "掖被子")
    val tuckInDone get() = pick("tucked in", "掖好被子了")
    val sleepCooLine get() = pick("getting sleepy…", "有点困了…")
    val sleepChirpLine get() = pick("nearly asleep…", "快睡着了…")
    fun diaryRolls(n: Int) = pick("rolled over $n×", "翻滚 $n 次")
    fun diaryClaps(n: Int) = pick("heard $n claps", "听见 $n 次拍手")
    fun diaryWhistles(n: Int) = pick("heard $n whistles", "听见 $n 次口哨")
    fun diaryPicks(n: Int) = pick("picked up $n things", "捡起 $n 次东西")
    fun diarySits(n: Int) = pick("sat down $n×", "坐下 $n 次")
    val diaryArchive get() = pick("Earlier days", "往日")
    fun diaryArchiveLine(day: String, line: String) = "$day · $line"
    val danceUntitled get() = pick("Untitled dance", "未命名舞蹈")
    val danceShelf get() = pick("Kept dances", "舞架")
    val danceNameHint get() = pick("Name this dance", "给这支舞起个名")
    val danceKeep get() = pick("Keep", "收进舞架")
    val danceLoad get() = pick("Load", "载入")
    val danceDelete get() = pick("Delete", "删除")
    val danceShelfEmpty get() = pick("No kept dances yet", "舞架还是空的")
    val danceShare get() = pick("Share", "分享")
    val danceImport get() = pick("Paste a dance", "粘贴一支舞")
    val danceImported get() = pick("Dance kept", "已收进舞架")
    val danceImportFailed get() = pick("That text is not a dance", "这段文字不是一支舞")
    // The vet book's earned traits: a real lifetime counter earns its word.
    val traitExplorer get() = pick("explorer", "探险家")
    val traitPerformer get() = pick("performer", "小演员")
    val traitGatherer get() = pick("gatherer", "收藏家")
    val traitCuddler get() = pick("cuddler", "撒娇鬼")
    val traitBonded get() = pick("bonded", "黏人精")
    val traitNone get() = pick("still finding its ways", "还在慢慢变成自己")
    fun badgeEarnedOn(date: String) = pick("earned $date", "$date 获得")
    fun echoBest(n: Int) = pick("Echo best: $n sounds", "回声最佳：$n 声")
    fun rpsBest(n: Int) = pick("Rock-paper-scissors best: $n wins", "猜拳最佳：$n 胜")
    val routeShelf get() = pick("Remembered walks", "走过的路")
    fun routeSummary(points: Int, metres: Double, falls: Int) = pick(
        "%d pts · %.1f m · %d falls".format(points, metres, falls),
        "%d 点 · %.1f 米 · 摔 %d 次".format(points, metres, falls),
    )
    val routeWalkAgain get() = pick("Walk it again", "再走一次")
    val growthBook get() = pick("Growth book", "成长手册")
    val growthWeek get() = pick("Last 7 days", "最近 7 天")
    val growthEmpty get() = pick("No records yet - pet, feed or walk to start", "还没有记录——摸摸、喂喂或走一走就开始")
    val growthAchievements get() = pick("Achievements", "成就墙")
    fun growthStreak(n: Int) = pick("%d-day streak", "连续 %d 天").format(n)
    fun growthBest(n: Int) = pick("%d best", "最长 %d 天").format(n)
    fun growthTasks(done: Int, total: Int) = pick("Today %d/%d", "今日任务 %d/%d").format(done, total)
    fun growthUnlockedOn(day: String) = pick("Unlocked %s", "%s 解锁").format(day)
    fun weekday(index: Int): String = when (index) {
        0 -> pick("Sun", "日")
        1 -> pick("Mon", "一")
        2 -> pick("Tue", "二")
        3 -> pick("Wed", "三")
        4 -> pick("Thu", "四")
        5 -> pick("Fri", "五")
        else -> pick("Sat", "六")
    }
    fun chorusLine(peers: Int) = pick(
        "Singing together with $peers duck(s)",
        "和 $peers 只鸭子一起唱",
    )
    // Bring your own model.
    val ai get() = pick("AI companion", "AI 伙伴")
    val aiOn get() = pick("watching", "观察中")
    val aiOff get() = pick("off", "未开启")
    val aiThinking get() = pick("thinking…", "思考中…")
    val aiOffline get() = pick("no answer", "没有回应")
    // The model asked for a trick the duck refused: it was busy, and the
    // note says so instead of naming a move that never happened.
    val aiBusy get() = pick("the duck was busy", "鸭子这会儿忙")
    // A game round the duck never performed: the child's turn was right,
    // but the body stayed busy and the move did not happen.
    val gameMissed get() = pick("the duck didn't keep up", "鸭子没跟上")
    val aiNeedEndpoint get() = pick("Set an endpoint first", "请先填写接口地址")
    val aiEndpoint get() = pick("Endpoint", "接口地址")
    val aiModel get() = pick("Model", "模型")
    val aiKey get() = pick("API key", "密钥")
    val aiInterval get() = pick("Every (seconds)", "每隔（秒）")
    val aiPersona get() = pick("Persona", "性格")
    val aiThinkNow get() = pick("Think now", "现在想")
    val aiSave get() = pick("Save", "保存")
    val aiHint get() = pick(
        "Any OpenAI-compatible endpoint, including a local Ollama or LM Studio server.",
        "任何兼容 OpenAI 的接口，包括本机的 Ollama 或 LM Studio。",
    )
    // Voice chat: one plain sentence to the person's own model, answered in
    // the duck's voice and read aloud by this phone only.
    val chatTitle get() = pick("Voice chat", "语音闲聊")
    val chatHint get() = pick("Say something to the duck", "对鸭子说点什么")
    val chatSend get() = pick("Send", "发送")
    val chatThinking get() = pick("Thinking…", "思考中…")
    val chatNoModel get() = pick("Set up a model first", "先配置模型")
    val chatClear get() = pick("Clear chat", "清空对话")
    val chatGuard get() = pick(
        "The answer did not match the facts, so the duck stayed quiet",
        "回答和事实对不上，鸭子没有说出口",
    )
    val diaryGuard get() = pick(
        "The paragraph did not match today's facts, so it was not kept",
        "这段文字和今天的事实对不上，没有留下",
    )
    val chatLocalVoice get() = pick("The reply is spoken on this phone only", "回复只在手机朗读")
    val aiNote get() = pick(
        "The duck's state and the last words it heard go to the endpoint you choose. Your key stays on this phone.",
        "鸭子的状态和它最后听到的话会发给你填写的接口。密钥只保存在这台手机上。",
    )
    val showMore get() = pick("More", "更多")
    val showLess get() = pick("Less", "收起")

    // The face: the status LED, the four-light battery gauge and the
    // flashlight, all published on /state.leds.
    val face get() = pick("Face", "脸")
    val flashlight get() = pick("Flashlight", "手电筒")
        val flashlightOn get() = pick("on", "开")
    val flashlightOff get() = pick("off", "关")
    // The palm's heartbeat: the duck's care numbers as a haptic rhythm.
    // A reading of the real state, not a new fact; off until asked for.
    val formation get() = pick("Dance together", "家庭舞团")
    val roleDance get() = pick("Role dance", "角色编舞")
    val voiceChoir get() = pick("Voice choir", "多鸭合奏")
    val netPad get() = pick("UDP pad (4210)", "网控手柄 (4210)")
    val netPadNote get() = pick(
        "Set the pair code first. The official DKPD pad has no per-packet credential, so turn it on only on a Wi-Fi you trust.",
        "先设配对码。官方 DKPD 手柄不带逐包认证，只在信任的 Wi-Fi 上打开。",
    )
    val bigButtons get() = pick("Big buttons", "大按钮")
    val bigButtonsNote get() = pick("Four big taps, large type", "四个大按钮，大字")
    fun bigButtonAction(index: Int) = when (index) {
        0 -> pick("Pet it", "摸摸它")
        1 -> pick("Feed it", "喂食")
        2 -> pick("Quack", "叫一声")
        else -> pick("Sit down", "坐下")
    }
    val rewindPlay get() = pick("Rewind", "倒放")
    // A toggle's state, usable by ANY switch: the words "on/off" alone made
    // eight different toggles sound identical to TalkBack (B5, audit #4-8).
    // The screen reader hears "Heartbeat, on", "Compass, off" — object and
    // state in one breath.
    val stateOn get() = pick("on", "开")
    val stateOff get() = pick("off", "关")
    val pushCompare get() = pick("Push & compare", "推一把对比")
    val pushCompareDone get() = pick("B got the push - switch branches", "B 路挨了推——切分支看差异")
    val hud get() = pick("Observation HUD", "观测摘录")
    val twoPlayer get() = pick("Second player", "双人接机")
    fun photoFamily(names: List<String>) = pick(
        "In the room: ${names.joinToString(", ")}",
        "同框：${names.joinToString(", ")}",
    )
    val tof get() = pick("Head ToF", "头部 ToF")
    // J3 SENSORS: the two keys are word for word with the parallel iOS
    // ticket. A phone with no depth camera hides the obstacle and floor
    // capabilities and says this instead of drawing an invented room.
    val depthUnsupported get() = pick(
        "This device has no depth sensor",
        "这台设备没有深度传感器",
    )
    // The scan is one shot at launch; the furniture cannot follow the room.
    val depthScanNote get() = pick(
        "Furniture was scanned at launch; it does not follow the room",
        "启动时扫的家具,不会随房间变化",
    )
    val petSoundNote get() = pick(
        "Scratch sounds are detected by the official model, on this phone only",
        "摸摸声由官方模型识别,只在手机",
    )
    val padSender get() = pick("Be the pad", "当手柄")
    val padTarget get() = pick("Driving", "驾驶中")
    val abTry get() = pick("Policy A/B", "策略 AB 试穿")
    val abLoaded get() = pick("Loaded on branch B", "已载入分支 B")
    val abNote get() = pick("Fork, load a policy folder on B, watch both", "开分支，B 载入另一套策略，两边看")
    val backup get() = pick("Back up & move", "备份·搬家")
    val backupRowNote get() = pick("Carry this duck to another phone", "把这只鸭带到另一台手机")
    val backupNote get() = pick(
        "Care, quests and rules travel in one file; postcards stay here.",
        "养成、挑战与积木装进一个文件带走；明信片留在本机。",
    )
    val backupExport get() = pick("Export backup", "导出备份")
    val backupImport get() = pick("Import a backup", "导入备份")
    val backupWorking get() = pick("Working…", "进行中…")
    val backupReady get() = pick("Backup written - share it", "备份已生成——分享它")
    val backupDone get() = pick("Restored", "已恢复")
    val backupFailed get() = pick("The duck refused that file", "鸭子没有收下那个文件")
    val compass get() = pick("Home faces north", "家永远朝北")
    val roomLampNote get() = pick(
        "Manual or lux-driven; the duck cannot see it.",
        "手动或照度驱动；鸭子看不见它。",
    )
    val compassNote get() = pick(
        "Turn around - the room turns with you. Honest, not 1:1.",
        "转个身，房间跟着你转。诚实标注：非 1:1。",
    )
    val parentNote get() = pick(
        "When today's play is spent, the duck goes to bed on its own.",
        "今天的游玩时间用完，鸭子就自己睡觉。",
    )
    val roomLamp get() = pick("Room lamp", "房间灯")
    val parentTime get() = pick("Parent time", "家长时间")
    val parentOff get() = pick("off", "不限")
    fun parentLeft(minutes: Int, leftMinutes: Int) =
        pick("$minutes min · $leftMinutes left", "$minutes 分钟 · 剩 $leftMinutes 分钟")
    fun parentUsed(minutes: Int, used: Int, left: Int) =
        pick("$minutes min · used $used · left $left", "$minutes 分钟 · 已用 $used · 剩 $left")
    val parentPresets get() = pick("Tap to change: 15 / 30 / 60 / off", "点按切换：15 / 30 / 60 / 不限")
    val parentSleepReason get() = pick(
        "Today's play is used up — that is why it is asleep.",
        "今天的游玩时间用完了——所以它睡着了。",
    )
    val pairCode get() = pick("Pair code", "配对码")
    val pairNote get() = pick(
        "Both phones type the same six digits before gifts or songs.",
        "两台手机输入同一个 6 位数字，才能互送礼物或一起唱。",
    )
    // 日子 (K3): the parent's board of the duck's real days, from the core's
    // GET /days. The fourteen keys are carried verbatim from the iOS ticket's
    // set, word for word, so the two phones say the same things.
    val daysTitle get() = pick("Days", "日子")
    val daysWeek get() = pick("This week", "这一周")
    val daysMonths get() = pick("Months", "这一月")
    val daysToday get() = pick("Today", "今天")
    val daysEmpty get() = pick("No full days yet", "还没有一整天的记录")
    val daysShare get() = pick("Share", "分享")
    val daysPowered get() = pick("Time together", "陪伴")
    val daysMetres get() = pick("Metres", "米")
    val daysRolls get() = pick("Rolls", "翻滚")
    val daysPets get() = pick("Pets", "被摸")
    val daysPickups get() = pick("Picked up", "被抱起")
    val daysFalls get() = pick("Falls", "摔倒")
    val daysSoftLandings get() = pick("Soft landings", "稳稳落地")
    val daysFed get() = pick("Fed", "被喂")
    val daysClaps get() = pick("Claps", "拍手")
    val daysWhistles get() = pick("Whistles", "口哨")
    val heart get() = pick("Heartbeat", "手心心跳")
    val heartRowNote get() = pick("feel its heart — a reading of its mood", "感受它的心——由心情推出来的读数")

    /** The status LED's verdict, in the shell's language. */
    fun faceStatus(status: String): String = when (status) {
        "Starting" -> pick("Starting", "启动中")
        "Healthy" -> pick("Healthy", "正常")
        "Degraded" -> pick("Degraded", "降级")
        "Fault" -> pick("Fault", "故障")
        else -> status
    }

    /** The flashlight's colour, in the shell's language. */
    fun faceColor(color: String): String = when (color) {
        "white" -> pick("white", "白")
        "red" -> pick("red", "红")
        "green" -> pick("green", "绿")
        "blue" -> pick("blue", "蓝")
        "yellow" -> pick("yellow", "黄")
        "cyan" -> pick("cyan", "青")
        "magenta" -> pick("magenta", "品红")
        else -> color
    }

    fun bringupText(code: Int): String = when (code) {
        0 -> pick("Limp", "软瘫")
        1 -> pick("Homing", "归位中")
        2 -> pick("Ready", "就绪")
        else -> "?"
    }
}

/** A skill's display name; the wire name stays the protocol's. */
fun skillLabel(name: String): String {
    // English keeps the protocol word, but a wire name is `kick_left`, not a
    // label: the underscore is a protocol detail, not something a person
    // reads on the first screen.
    if (Copy.language != Copy.Language.Chinese) return name.replace('_', ' ')
    return when (name) {
        "stand" -> "站起"
        "roulade" -> "翻滚"
        "kick_left" -> "左踢"
        "kick_right" -> "右踢"
        "crouch" -> "蹲下"
        "sit" -> "坐下"
        "ground_pick" -> "贴地抓取"
        // The 13 official robotd emotions.
        "angry" -> "生气"
        "curious" -> "好奇"
        "defiant" -> "不服"
        "devastated" -> "崩溃"
        "excited" -> "兴奋"
        "impatient" -> "不耐烦"
        "laugh" -> "大笑"
        "mmh" -> "嗯哼"
        "mock" -> "嘲弄"
        "no" -> "摇头"
        "sad" -> "难过"
        "yes" -> "点头"
        "yes_fast" -> "快速点头"
        else -> name
    }
}
