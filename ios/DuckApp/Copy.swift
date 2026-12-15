import Foundation

/// Every word the shell says, in both languages.
///
/// The duck is the same in either; only the labels change. Chinese is the
/// default when the system language is Chinese, English otherwise, and the
/// instrument sheet can switch it at any time.
enum Copy {
    enum Language: String, CaseIterable {
        case english = "EN"
        case chinese = "中文"
    }

    static var language: Language {
        get {
            if let saved = UserDefaults.standard.string(forKey: "duck.language"),
               let value = Language(rawValue: saved) {
                return value
            }
            let preferred = Locale.preferredLanguages.first ?? "en"
            return preferred.hasPrefix("zh") ? .chinese : .english
        }
        set { UserDefaults.standard.set(newValue.rawValue, forKey: "duck.language") }
    }

    private static func pick(_ en: String, _ zh: String) -> String {
        language == .chinese ? zh : en
    }

    // Live view
    static var name: String { "MicroDuck" }
    static var fell: String { pick("it fell", "摔倒了") }
    static var waking: String { pick("waking the duck…", "正在唤醒鸭子…") }
    /// 核没起来时状态行就显示这句；下面的卡片负责解释原因。
    static var wakeFailed: String { pick("did not wake up", "没能醒来") }
    static var tapHint: String {
        // The gesture is a drag from wherever the thumb lands; "tap ahead"
        // described a walk-to-point the app never had.
        pick("drag to walk · long-press for skills · tap the duck to pet",
             "拖动走路 · 长按出技能 · 点鸭子摸摸")
    }
    /// Shown once, above the bottom bar, then never again. Distinct from the
    /// persistent `tapHint`: this one teaches the two gestures on first launch.
    static var firstLaunchHint: String {
        pick(
            "Drag to walk · long-press for skills · tap the duck to pet",
            "拖动走路 · 长按出技能 · 点鸭子摸摸"
        )
    }
    static var live: String { pick("Live", "实时") }
    static var director: String { pick("Director", "取景") }
    static var time: String { pick("Time", "时间") }
    static var skills: String { pick("Skills", "技能") }
    /// The skill picker's two groups: the duck's moves and its moods.
    static var actions: String { pick("Actions", "动作") }
    static var emotions: String { pick("Emotions", "情绪") }
    static var close: String { pick("Close", "关闭") }

    // D4: the stage's accessibility face — one label and four actions.
    static var duckStage: String { pick("Duck stage", "鸭子舞台") }
    static var walkStep: String { pick("Walk forward a step", "向前走一步") }
    static var turnLeft: String { pick("Turn left", "左转") }
    static var turnRight: String { pick("Turn right", "右转") }
    static var petIt: String { pick("Pet the duck", "摸摸它") }
    // The floor props, for a screen reader: the stage is one element, so
    // these are its named actions, not separate controls.
    static var propPlayBall: String { pick("Kick the ball", "踢球") }
    static var propPlayHoop: String { pick("Roll through the hoop", "钻呼啦圈") }
    static var propPlayBlocks: String { pick("Pick up the blocks", "捡积木") }
    static var propPlayMirror: String { pick("Look in the mirror", "照镜子") }
    static var propPlayCushion: String { pick("Sit on the cushion", "坐垫子") }
    // The self-play switch: the duck chooses a prop and walks to it when it
    // has been left alone. Off by default — a duck that moves on its own
    // must be asked for.
    static var selfPlay: String { pick("Plays on its own", "自己玩") }
    static var selfPlayOn: String { pick("Plays on its own · On", "自己玩 · 开") }
    static var selfPlayAction: String { pick("Toggle playing on its own", "自己玩开关") }
    static var couldNotStart: String { pick("MicroDuck could not start", "MicroDuck 无法启动") }
    /// The failure card's one action. Android's core loader can retry; the
    /// key lives on both sides so the dictionaries stay aligned.
    static var retry: String { pick("Try again", "重试") }
    /// 启动失败翻成人话。日志里那句 "Bundle resources not found" 和 Metal
    /// 报错是给工程师看的，不是给站在屏幕前的人看的。
    static func humanError(raw: String) -> String {
        let lower = raw.lowercased()
        if lower.contains("bundle") || lower.contains("resource")
            || lower.contains("no such file") || lower.contains("not found") {
            return pick(
                "The app's files are incomplete. Reinstall the app.",
                "应用资源不完整，请重新安装"
            )
        }
        if lower.contains("metal") || lower.contains("render") || lower.contains("shader")
            || lower.contains("gpu") {
            return pick(
                "The picture could not start on this phone. Open the app again.",
                "画面没能启动，请重新打开 App"
            )
        }
        return pick(
            "The duck could not wake up. Open the app again.",
            "鸭子没能醒来，请重新打开 App"
        )
    }
    static var viewfinder: String { pick("VIEWFINDER", "取景器") }
    static var sit: String { pick("sit", "坐下") }
    static var pickUp: String { pick("pick", "抓取") }
    static var grab: String { pick("Hold", "拎起") }
    static var putDown: String { pick("Drop", "放下") }
    static var held: String { pick("in a hand", "在手里") }
    static var quack: String { pick("Quack", "叫一声") }

    // Instrument sheet
    static var thisDuck: String { pick("This duck", "这只鸭子") }
    static var duckFace: String { pick("Duck's face", "鸭子的脸") }
    static var timeMachine: String { pick("Time machine", "时间机器") }
    /// Direction A: the wall clock and the brass barometer.
    static var wallClock: String { pick("Wall clock", "挂钟") }
    static var readings: String { pick("Readings", "读数") }
    static var freeze: String { pick("Freeze", "冻结") }
    static var resume: String { pick("Resume", "继续") }
    static var step: String { pick("Step", "单步") }
    static var rewind: String { pick("Rewind", "倒回") }
    static var fork: String { pick("Fork", "分叉") }
    static var state: String { pick("State", "状态") }
    static var bringup: String { pick("bring-up", "启动阶段") }
    static var gain: String { pick("gain", "增益") }
    static var fallen: String { pick("fallen", "已摔倒") }
    static var trunkZ: String { pick("trunk z", "躯干高度") }
    static var gravityZ: String { pick("gravity z", "重力 z") }
    static var imu: String { pick("IMU warm", "IMU 预热") }
    static var drive: String { pick("drive", "驱动") }
    static func stick(_ mode: String) -> String {
        switch mode {
        case "head": return pick("look", "看")
        case "body": return pick("pose", "姿态")
        case "path": return pathMode
        default: return pick("drive", "驱动")
        }
    }
    static var walk: String { pick("walk", "走") }
    static var roller: String { pick("roller", "轮") }
    static var mouth: String { pick("beak", "嘴") }
    static var battery: String { pick("pack", "电池") }
    static var branches: String { pick("branches", "分叉数") }
    static var branchCompare: String { pick("Branch vs trunk", "分支对比") }
    static var branchThis: String { pick("this branch", "此分支") }
    static var branchTrunk: String { pick("the trunk", "主干") }
    static func branchLine(
        _ metres: Double, _ falls: Int, _ rolls: Int, _ powered: Double
    ) -> String {
        String(format: pick("%.1f m · %d falls · %d rolls · %.1f s",
                            "%.1f 米 · 摔 %d 次 · 翻滚 %d 次 · %.1f 秒"),
               metres, falls, rolls, powered)
    }
    // The face: the virtual status LED, the four-light battery gauge and the
    // flashlight, as /state.leds publishes them. The wire names (Starting,
    // Two, white…) stay the protocol's; only these labels translate.
    static var face: String { pick("Face", "脸") }
    static var ledStatus: String { pick("status", "状态灯") }
    static var gauge: String { pick("gauge", "电量灯") }
    static var flashlight: String { pick("Flashlight", "手电筒") }
    static var flashlightOn: String { pick("on", "开") }
    static var flashlightOff: String { pick("off", "关") }
    /// The Director shutter's short name, mirrored by Android's photoShort.
    static var photoShort: String { pick("Photo", "拍照") }
    /// The core has not finished starting, so there is nothing to merge onto.
    static var rulesNotReady: String {
        pick(
            "The duck has not finished starting; try again in a moment",
            "鸭子还没启动完，等一下再试"
        )
    }
    /// The IMU warming-up state, beside the warm reading.
    static var imuWarming: String { pick("IMU warming", "IMU 预热中") }
    /// The idle look-around, said in words with the core's own percentage.
    static func lookingAround(_ percent: Int) -> String {
        String(format: pick("looking around %d%%", "四处张望 %d%%"), percent)
    }
    /// The flashlight's colour, in the shell's language.
    static func faceColor(_ raw: String) -> String {
        switch raw {
        case "white": return pick("white", "白")
        case "red": return pick("red", "红")
        case "green": return pick("green", "绿")
        case "blue": return pick("blue", "蓝")
        case "yellow": return pick("yellow", "黄")
        case "cyan": return pick("cyan", "青")
        case "magenta": return pick("magenta", "品红")
        default: return raw
        }
    }
    /// The status LED's verdict. An unknown wire name passes through, the
    /// way a user-manifest skill's name does.
    static func faceStatus(_ raw: String) -> String {
        switch raw {
        case "Starting": return pick("Starting", "启动中")
        case "Healthy": return pick("Healthy", "正常")
        case "Degraded": return pick("Degraded", "降级")
        case "Fault": return pick("Fault", "故障")
        default: return raw
        }
    }
    /// The battery gauge's level: the same five words the upstream LED
    /// order implies, from empty to full.
    static func faceGauge(_ raw: String) -> String {
        switch raw {
        case "Unknown": return pick("unknown", "未知")
        case "Critical": return pick("critical", "耗尽")
        case "Low": return pick("low", "偏低")
        case "One": return pick("one light", "一格")
        case "Two": return pick("two lights", "两格")
        case "Three": return pick("three lights", "三格")
        default: return raw
        }
    }
    static var yes: String { pick("yes", "是") }
    static var no: String { pick("no", "否") }
    static var whatPhoneSenses: String { pick("What the phone senses", "手机感知到什么") }
    static var sensorNote: String {
        pick(
            "None of these is part of the duck's 61-D observation. The IMU is a shove, the rest is the room.",
            "这些都不在鸭子的 61 维观测里。IMU 是推力，其余是房间。"
        )
    }
    static var camera: String { pick("camera", "相机") }
    static var microphone: String { pick("microphone", "麦克风") }
    /// A refused permission is a real state: "—" would claim no sensor exists.
    static var denied: String { pick("denied", "未授权") }
    /// The duck's ear. The words a person says are the duck's own input, so
    /// this has its own section rather than living with the room's sensors.
    static var voiceCommands: String { pick("Voice commands", "语音指令") }
    /// The toggle's own label: the duck understands spoken Chinese.
    static var voiceEar: String { pick("Understand Chinese", "听懂中文") }
    /// What the ear is doing, in the row's value column.
    static var speechOff: String { pick("off", "未开启") }
    static var speechListening: String { pick("listening", "聆听中") }
    /// No recogniser here: the simulator, or a locale this device does not
    /// know.
    static var speechUnavailable: String { pick("unavailable", "不可用") }
    /// The recogniser works, but only in the cloud: the on-device model is
    /// not installed, and the audio would have to leave the phone.
    static var speechOnDeviceMissing: String { pick("no local model", "无本地模型") }
    /// The last thing the duck heard.
    static var heard: String { pick("heard", "听到") }
    /// The privacy note under the toggle: the audio stays on the phone and
    /// only the words travel.
    static var voiceNote: String {
        pick(
            "Chinese speech is recognised on this phone and handed to the duck as text. The audio never leaves the phone.",
            "中文语音在本机识别成文字再交给鸭子，音频不会离开手机。"
        )
    }
    static var behavior: String { pick("behaviour", "此刻") }

    /// 核的状态机，翻成一个人会说的话。
    ///
    /// `controller.label` 是协议里的 `char label[64]` 原文：`held`、
    /// `limp_fall`、`mode: walk`、`policy reloaded`，有时还留着一条被拒绝
    /// 技能的错误。这些都不是该摆到舞台上的句子。仪表盘留给想知道原话的
    /// 人，首屏读这一层。
    ///
    /// 英文里 `walk` 和 `stand` 照旧：它们本来就是英文，而且 UI 测试盯着
    /// 这一行找这两个词。
    static func behaviourOf(raw: String) -> String {
        switch raw {
        case "held": return pick("in a hand", "被拎着")
        case "limp", "limp_fall": return pick("fell over", "摔倒了")
        case "homing": return pick("steadying itself", "正在站稳")
        case "mode: walk": return pick("walk", "散步中")
        case "mode: roller": return pick("rolling", "滚轮中")
        case "policy reloaded": return pick("just woke up", "刚睡醒")
        case "idle": return pick("hanging out", "待着")
        // 步态的动词：和手柄给驾驶员看的字一样。
        case "walk": return pick("walk", "散步中")
        case "stand": return pick("stand", "站着")
        case "sit": return pick("sit", "坐着")
        case "ready": return pick("on its feet", "站稳了")
        case "rest": return pick("dozing", "打盹中")
        case "off": return pick("resting", "歇着")
        case "pose": return pick("posing", "摆姿势")
        case "shutdown": return pick("lying down", "趴下了")
        // 被拒绝的技能会把整条错误写进 label。label 不是调试的地方，
        // 认不出来的一律当成一只正在做鸭子的鸭子。
        default: return pick("hanging out", "待着")
        }
    }
    // The companion layer: three numbers and a nap. "Fullness" is shown
    // because a full bar should mean "fed", not "starving".
    static var care: String { pick("Companion", "陪伴") }
    static var fullness: String { pick("fullness", "饱腹") }
    static var mood: String { pick("mood", "心情") }
    static var bond: String { pick("bond", "亲密") }
    static var dozing: String { pick("dozing", "打盹中") }
    static func careLine(hunger: Double, mood: Double, bond: Double, asleep: Bool) -> String {
        let full = Int(((1.0 - hunger) * 100).rounded())
        let moodPercent = Int((((mood + 1) / 2) * 100).rounded())
        if asleep { return "\(dozing) · \(fullness) \(full)%" }
        if hunger > 0.65 { return pick("hungry · fullness \(full)%", "饿了 · 饱腹 \(full)%") }
        if mood < -0.2 { return pick("a little sad · bond \(Int(bond * 100))%", "有点难过 · 亲密 \(Int(bond * 100))%") }
        return pick("content · mood \(moodPercent)%", "心情不错 · 心情 \(moodPercent)%")
    }
    /// 首屏心情胶囊的一行话：只说感觉，不带数字。百分比是仪表盘上的读数，
    /// 不是宠物该挂在脸上的东西。
    static func moodLine(hunger: Double, mood: Double, asleep: Bool) -> String {
        if asleep { return pick("fast asleep", "睡着了") }
        if hunger > 0.65 { return pick("a little hungry", "有点饿了") }
        if mood < -0.2 { return pick("a little sad", "有点难过") }
        return pick("in a good mood", "心情不错")
    }
    // Sleep mode: the chosen night, and the morning that wakes it. The quiet
    // numbers are the core's own simulated seconds; the shells only divide
    // them into minutes for the person reading.
    static var goodNight: String { pick("Good night", "晚安") }
    static var goodMorning: String { pick("Good morning", "早安") }
    static func nightQuiet(_ minutes: Int) -> String {
        String(format: pick("Quiet for %d min", "已经安静 %d 分钟"), minutes)
    }
    static func goodMorningLine(_ minutes: Int) -> String {
        String(format: pick(
            "Good morning! Quiet for %d min",
            "早安！昨晚安静了 %d 分钟"
        ), minutes)
    }
    static var menu: String { pick("Menu", "菜单") }
    // The one "More" drawer (B4): four groups, at most four rows each.
    static var more: String { pick("More", "更多") }
    static var playMore: String { pick("Play more", "玩一玩") }
    static var tools: String { pick("Tools", "工具") }
    static var groupPlay: String { pick("Play", "玩") }
    static var groupTogether: String { pick("Together", "一起") }
    static var groupRecord: String { pick("Record", "记录") }
    static var dailyQuests: String { pick("Daily quests", "每日任务") }
    static var stickModes: String { pick("Controls", "操控方式") }
    static var pathRowNote: String { pick("Draw a route, then walk it", "画一条路，让它走") }
    static var blocksRowNote: String { pick("When this, then that", "当……就……") }
    static var danceRowNote: String { pick("Record a move, then replay it", "录下来，再重演") }
    /// The neighbours row carries its own actions in the subtitle; the
    /// chorus and the gifts are actions inside that page, not pages.
    static var peersRowNote: String { pick("Chorus · gifts · nearby", "合唱 · 互送礼物 · 附近") }
    static var questsRowNote: String { pick("Three small goals a day", "每天三个小目标") }
    static var dexRowNote: String { pick("Moods you have met", "见过多少种心情") }
    static var languageRow: String { pick("Language", "语言") }
    static var nightRowNote: String { pick("Let it sleep", "让鸭子睡下") }
    static var morningRowNote: String { pick("Wake the duck", "叫醒鸭子") }
    static var cameraUnavailable: String { pick("NO CAMERA", "无相机") }
    static var feed: String { pick("Feed", "喂食") }
    static func bowlRemaining(_ percent: Int) -> String {
        pick("Food left: \(percent)%", "剩余食物：\(percent)%")
    }
    /// 每日任务与成就墙（成长系统）的入口。
    static var progress: String { pick("Daily", "每日") }
    static var awayTitle: String { pick("While you were away", "你不在时") }
    static func awayRituals(_ n: Int) -> String {
        String(format: pick("played by itself ×%d", "自己演了 %d 出"), n)
    }
    static func awayFalls(_ n: Int) -> String {
        String(format: pick("fell ×%d", "摔了 %d 次"), n)
    }
    static func awayFeeds(_ n: Int) -> String {
        String(format: pick("ate ×%d", "吃了 %d 次"), n)
    }
    static func awayPets(_ n: Int) -> String {
        String(format: pick("petted ×%d", "被摸 %d 次"), n)
    }
    static func awayMoods(_ n: Int) -> String {
        String(format: pick("%d moods", "%d 种心情"), n)
    }
    static var tiltLook: String { pick("Tilt to look", "倾斜看") }
    static var tiltLookOn: String { pick("Tilt to look: on", "倾斜看：开") }
    static var trickBook: String { pick("Tricks", "把戏") }
    // The vet book, and the file it exports.
    static var lifeRecord: String { pick("Life record", "终身记录") }
    // Dance Studio: record actions and replay them.
    static var dance: String { pick("Dance Studio", "编舞铺") }
    static var danceHint: String {
        pick("Press Record, then do anything: a skill, a quack, a treat. Press Play and the duck repeats it.",
             "按录制，然后做动作：技能、叫声、喂食。按播放，鸭子照着重演。")
    }
    static var danceEmpty: String { pick("No steps yet", "还没有动作") }
    static var danceRecord: String { pick("Record", "录制") }
    static var danceStopRecord: String { pick("Stop recording", "停止录制") }
    static var dancePlay: String { pick("Play", "播放") }
    static var danceStop: String { pick("Stop", "停止") }
    static var danceSaved: String { pick("Saved on this phone", "已存在这台手机") }
    static var danceTry: String { pick("Try these while recording:", "录制时点这些：") }
    static var danceStepPet: String { pick("Pet", "摸摸") }
    static var danceStepSound: String { pick("Quack", "叫一声") }
    // Path Painter: draw a route on the stage and the duck walks it.
    static var pathMode: String { pick("Path", "画路走") }
    static var pathGo: String { pick("Walk it", "走这条路") }
    static var pathClear: String { pick("Clear", "清掉") }
    static var pathCancel: String { pick("Stop", "不走了") }
    /// The waypoint the duck is walking, one-based for the child.
    static func pathStep(_ step: Int, _ total: Int) -> String {
        String(format: pick("Step %d of %d", "第 %d 步，共 %d 步"), step, total)
    }
    static var pathDone: String { pick("Walked the whole path", "走完全程啦") }
    static var pathPostcard: String { pick("Keep it", "存成明信片") }

    // Echo game (玩法: the duck sings, the child answers in the same order).
    static var echoTitle: String { pick("Echo game", "回声游戏") }
    static var echoStart: String { pick("Start", "开始") }
    static var echoAgain: String { pick("Again", "再来") }
    static func echoRound(_ n: Int) -> String { String(format: pick("Round %d", "第 %d 关"), n) }
    static var echoWon: String { pick("You learned it!", "你学会啦！") }
    /// The four pads are the duck's own synth voices, named as onomatopoeia.
    // RPS: the duck answers with its body — sit is the rock, stand the
    // paper, a kick the scissors.
    /// A bond milestone, said once when it first crosses (real care.bond).
    static func bondMilestone(_ percent: Int) -> String {
        percent >= 80
            ? pick("It treats you as family", "它把你当自己人了")
            : pick("It trusts you more", "它更信任你了")
    }
    static var bondStageStranger: String { pick("Stranger", "陌生") }
    static var bondStageWarming: String { pick("Getting used to you", "开始熟悉") }
    static var bondStageClose: String { pick("Close", "亲近") }
    static var bondStageBonded: String { pick("Bonded", "黏你") }
    static var bondEffectStranger: String { pick("Every touch still feels new", "每次接触都还新鲜") }
    static var bondEffectWarming: String {
        pick("It settles faster when you are near", "你在旁边时它平静得更快")
    }
    static var bondEffectClose: String {
        pick("Its heart is calmer around you", "有你在，心跳更稳")
    }
    static var bondEffectBonded: String {
        pick("A full bond lifts its mood and slows its heart the most",
             "满羁绊最提心情、最稳心跳")
    }
    static func bondStageLine(_ name: String, _ effect: String) -> String {
        pick("Bond: \(name) · \(effect)", "羁绊：\(name) · \(effect)")
    }
    static func bondMilestoneDate(_ percent: Int, _ date: String) -> String {
        pick("Bond \(percent) · \(date)", "羁绊 \(percent) · \(date)")
    }
    static var autoPostcard: String { pick("Auto postcard", "自动存明信片") }
    static var autoPostcardNote: String { pick("When a walk ends", "走完路自动存一张") }
    static var rpsTitle: String { pick("Rock paper scissors", "猜拳") }
    static var rpsDuckThrew: String { pick("The duck threw", "鸭子出了") }
    static var rpsYou: String { pick("You", "你") }
    static var rpsDuck: String { pick("Duck", "鸭") }
    static var rpsRock: String { pick("rock", "石头") }
    static var rpsPaper: String { pick("paper", "布") }
    static var rpsScissors: String { pick("scissors", "剪刀") }
    static func rpsResult(_ outcome: String) -> String {
        switch outcome {
        case "win": return pick("You win!", "你赢了！")
        case "lose": return pick("The duck wins!", "鸭子赢了！")
        default: return pick("Again!", "再来！")
        }
    }

    // The five small games (2026-11-25). Every word below is a prompt for a
    // real verb; nothing here is a score the duck did not earn.
    static var rallyTitle: String { pick("Kick rally", "左右开弓") }
    static func rallyStep(_ n: Int) -> String {
        String(format: pick("Step %d of 6", "第 %d 步，共 6 步"), n)
    }
    static var rallyLeftTurn: String { pick("Left foot", "轮到左踢") }
    static var rallyRightTurn: String { pick("Right foot", "轮到右踢") }
    static var rallyWrong: String { pick("Not that foot", "换一只脚") }
    static var rallyDone: String { pick("Rally done!", "开弓完成！") }
    static var charadesTitle: String { pick("Mood charade", "情绪哑剧") }
    static var charadesPrompt: String { pick("Which mood is it?", "它在演什么？") }
    static var charadesRight: String { pick("Right!", "猜对了！") }
    static var charadesWrong: String { pick("Not that one", "猜错了") }
    static var freezeTitle: String { pick("Mood freeze", "表情木头人") }
    static var freezeMove: String { pick("Dance!", "动起来！") }
    static var freezeStop: String { pick("Freeze!", "定住！") }
    static var freezeDone: String { pick("That's the round", "演完了") }
    static var todayTitle: String { pick("Did it happen today?", "它今天有没有") }
    static var todayWalk: String { pick("Did we walk today?", "今天走过吗") }
    static var todayPets: String { pick("Was it petted today?", "今天被摸过吗") }
    static var todayFalls: String { pick("Did it fall today?", "今天摔过吗") }
    static var todayFed: String { pick("Did it eat today?", "今天吃过吗") }
    static var todayYes: String { pick("Yes", "是") }
    /// The card could not reach the duck's own record. It says so
    /// instead of staying blank: a card that does nothing looks broken.
    static var todayNoAnswer: String {
        pick("The duck's day has not arrived yet", "还没收到鸭子今天的记录")
    }
    static var todayNo: String { pick("No", "不是") }
    static func todayMetres(_ m: Double) -> String {
        String(format: pick("Today: %.1f m", "今天走了 %.1f 米"), m)
    }
    static func todayCount(_ n: Int) -> String {
        String(format: pick("Today: %d times", "今天 %d 次"), n)
    }
    static var soundTitle: String { pick("Sound Simon", "声音指挥官") }
    static var soundPromptLaugh: String { pick("Clap to make it laugh", "拍手让它笑") }
    static var soundPromptCurious: String { pick("Whistle to make it curious", "吹口哨让它好奇") }
    static var soundHeard: String { pick("Heard it!", "听到了！") }
    static var soundMissed: String { pick("Nothing heard", "没听到") }
    /// The room microphone is off, so the duck cannot hear the clap or the
    /// whistle at all. The game says so and offers the switch.
    static var soundNeedMic: String {
        pick("Turn the room microphone on first", "先打开房间麦克风")
    }
    static var soundMicOn: String { pick("Microphone on", "麦克风已开") }
    // The seven remaining games (2026-11-26): reverse command / follow the
    // pose / red light / fast-forward day / find it / little ledger / whisper.
    // Pose and mood words come from SkillLabel, so only prompts are here.
    static var reverseTitle: String { pick("Do the opposite", "反向指令") }
    static var reverseWrong: String { pick("The other way", "要反过来") }
    static var postureTitle: String { pick("Follow the pose", "照我做") }
    static var posturePrompt: String { pick("Do the same one", "做同一个") }
    static var lightTitle: String { pick("Red light, green light", "红灯停绿灯行") }
    static var lightGreen: String { pick("Green!", "绿灯！") }
    static var lightRed: String { pick("Red!", "红灯！") }
    static var fastTitle: String { pick("Fast-forward the clock", "快进照护时钟") }
    static var fastOn: String { pick("60× running", "60× 运行中") }
    static var fastStart: String { pick("Start 60×", "开始 60×") }
    static var fastOff: String { pick("Fast-forward off", "快进 · 关") }
    static var fastNote: String { pick("60× · stops itself after 20 s", "60× · 20 秒后自动停") }
    static func fastResult(_ h0: Double, _ h1: Double, _ m0: Double, _ m1: Double) -> String {
        pick(
            String(format: "hunger %.2f → %.2f · mood %.2f → %.2f", h0, h1, m0, m1),
            String(format: "饥饿 %.2f → %.2f · 心情 %.2f → %.2f", h0, h1, m0, m1)
        )
    }
    static var findTitle: String { pick("Find it", "找一找") }
    static var findPrompt: String { pick("Touch where it says", "摸它说的那里") }
    static var findHead: String { pick("Head", "摸头") }
    static var findBelly: String { pick("Belly", "摸肚子") }
    static var findFeet: String { pick("Feet", "摸脚") }
    static var ledgerTitle: String { pick("Little ledger", "小账本") }
    static var ledgerRefresh: String { pick("Read it", "读一读") }
    static var ledgerWalk: String { pick("Walked", "走了") }
    static var ledgerPets: String { pick("Petted", "被摸") }
    static var ledgerFalls: String { pick("Fell", "摔倒") }
    static var ledgerFed: String { pick("Ate", "吃饭") }
    static var ledgerSkills: String { pick("Tricks", "把戏") }
    static var whisperTitle: String { pick("Pass a whisper", "传悄悄话") }
    static var whisperListen: String { pick("Whisper to me", "悄悄说给我听") }
    static var whisperPrompt: String { pick("What did it say?", "它刚才说了什么？") }
    static var whisperAgain: String { pick("Again", "再听一次") }
    // A game card names the today-quest its real actions move. The title and
    // done flag come from /state.quests; the prefix is the only fixed words.
    // The block editor's prop group: one tap writes "when I clap -> kick the
    // ball" with words the duck already knows. No new action or trigger.
    static var ruleProps: String { pick("Props", "道具") }
    static var questNotePrefix: String { pick("Goal: ", "今日目标：") }
    static var questNoteDonePrefix: String { pick("Goal met: ", "今日目标达成：") }

    // Each game's start key says its own words: Play more stacks several
    // games, and a repeated 开始 made a tap land on the neighbour's start.
    static var rallyGo: String { pick("Start the rally", "开弓") }
    static var charadeGo: String { pick("Start guessing", "开始猜") }
    static var freezeGo: String { pick("Play a round", "演一段") }

    static func echoSound(_ tag: String) -> String {
        switch tag {
        case "chirp": return pick("chirp", "叽")
        case "coo": return pick("coo", "咕咕")
        case "peck": return pick("tock", "嗒")
        default: return pick("huh?", "嗯?")
        }
    }
    // Morning postcard.
    static var postcardKeep: String { pick("Keep", "收藏") }
    static var postcardQuiet: String { pick("A quiet night.", "安静的一夜。") }
    static var postcardShelf: String { pick("Postcards", "明信片") }
    static var postcardSaved: String { pick("Kept to the shelf", "已收藏") }
    static var postcardNone: String { pick("No postcards yet", "还没有明信片") }
    /// D5 empty-state exits: every empty surface ends on a real action.
    static var emptyPlayAction: String { pick("Go play with the duck", "去陪它玩") }
    static var emptyPostcardAction: String { pick("Take a photo", "去拍一张") }
    static var emptyCollectionAction: String { pick("Give it a try", "去练一练") }
    static var emptyRetryAction: String { pick("Look again", "再找找") }
    static func postcardMetres(_ m: Double) -> String {
        pick(String(format: "lifetime distance %.1f m", m), String(format: "一生走了 %.1f 米", m))
    }
    // Mood dex.
    static var dex: String { pick("Mood dex", "情绪图鉴") }
    static var dexMoves: String { pick("Moves", "招式") }
    static var dexMoods: String { pick("Moods", "情绪") }
    static var dexNever: String { pick("not yet", "还没见过") }
    static var dexFirst: String { pick("first", "初次") }
    // The collection book (F2): the core's /collection page. These keys are
    // byte-for-byte the same as Android's parallel ticket.
    static var collectionTitle: String { pick("Mood book", "情绪图鉴") }
    static var collectionMoods: String { pick("Moods", "情绪") }
    static var collectionTricks: String { pick("Tricks", "把戏") }
    static var collectionFirst: String { pick("First unlocked", "首次解锁") }
    static var collectionLocked: String { pick("Not tried yet", "还没试过") }
    static var collectionEmpty: String { pick("Nothing in the mood book yet", "图鉴还是空的") }
    // The collection's badges (G2): thresholds over the core's own counts.
    // These keys are byte-for-byte the same as Android's parallel ticket.
    static var badgeSection: String { pick("Badges", "徽章") }
    static var badgeFirstMood: String { pick("First feeling", "初次心动") }
    static var badgeAllMoods: String { pick("All 13 moods", "十三种心情") }
    static var badgeFirstTrick: String { pick("First lesson", "第一课") }
    static var badgeAllTricks: String { pick("Trick school", "把戏毕业") }
    static var badgeMoods10: String { pick("10 moods", "十次心情") }
    static var badgeMoods100: String { pick("100 moods", "百次心情") }
    static var badgeMoods1000: String { pick("1000 moods", "千次心情") }
    static var badgeTricks10: String { pick("10 tricks", "十次把戏") }
    static var badgeTricks100: String { pick("100 tricks", "百次把戏") }
    // Teaching the duck words (G2). Byte-for-byte with Android's ticket.
    static var aliasTitle: String { pick("Teach your words", "教它说话") }
    static var aliasHint: String { pick("Say this", "说这个") }
    static var aliasDoes: String { pick("and the duck does", "然后鸭子做") }
    static var aliasAdd: String { pick("Add", "添加") }
    static var aliasEmpty: String { pick("No words yet", "还没有教过") }
    static var aliasLocalOnly: String { pick("Saved on this phone", "只存在这台手机") }
    static var aliasTooLong: String { pick("Too long", "太长了") }
    // Daily quests.
    static var quests: String { pick("Today's quests", "今日小挑战") }
    static var questDone: String { pick("Done", "完成") }
    static func questStreak(_ days: Int) -> String {
        pick("\(days)-day streak", "连续 \(days) 天")
    }
    /// The two streaks are different facts and must never share a sentence:
    /// this one counts visits to the app, the quest one counts days whose
    /// three core goals were all finished.
    static func visitStreakDays(_ days: Int) -> String {
        pick("Visit streak: \(days) days", "来访连续 \(days) 天")
    }
    static func questStreakDays(_ days: Int) -> String {
        pick("Quest streak: \(days) days", "任务连续 \(days) 天")
    }
    static func streakBest(_ days: Int) -> String {
        pick("Best: \(days) days", "最长 \(days) 天")
    }
    static var questsOffline: String {
        pick("Today's board has not arrived yet", "还没收到今天的任务板")
    }
    static var goalsToday: String { pick("Today's goals", "今日目标") }
    static var questAllDone: String {
        pick("All done — the duck is proud of you!", "全部完成，鸭子为你骄傲！")
    }
    static var walked: String { pick("walked", "走过") }
    static var rolls: String { pick("rolls", "翻滚") }
    static var pickups: String { pick("picked up", "被抱起") }
    static var exportVetbook: String { pick("Export vet book", "导出记录") }
    static var shareVetbook: String { pick("Share vet book", "分享记录") }
    // The vet book card: one locally rendered image of the duck's real
    // numbers (boss ruling 2026-11-17 — drawn here, never posted anywhere).
    static var vetbookCardShare: String { pick("Share card", "分享卡片") }
    static var vetbookCardNone: String { pick("No records yet", "还没有记录") }
    static var vetbookCardPowered: String { pick("time together", "陪伴时长") }
    static var vetbookFalls: String { pick("falls", "摔倒") }
    static var vetbookSoftLandings: String { pick("soft landings", "稳稳落地") }
    static var vetbookPets: String { pick("petted", "被摸") }
    static var vetbookFed: String { pick("fed", "被喂") }
    static var vetbookClaps: String { pick("claps", "拍手") }
    static var vetbookWhistles: String { pick("whistles", "口哨") }
    // The Director photo.
    static var photoTitle: String { pick("Your duck, in your room", "你的鸭子，在你房间") }
    static var photoTake: String { pick("Take photo", "拍照") }
    static var savePhoto: String { pick("Save", "保存") }
    static var saved: String { pick("Saved", "已保存") }
    static var saveFailed: String { pick("No photo access", "无相册权限") }
    static var share: String { pick("Share", "分享") }
    // What the room said, from the microphone channel.
    static func heardSound(_ kind: String) -> String {
        switch kind {
        case "clap": return pick("heard a clap!", "听到拍手！")
        case "whistle": return pick("heard a whistle!", "听到口哨！")
        case "pet": return pick("felt a gentle stroke", "感觉到一次抚摸")
        default: return kind
        }
    }
    // The block rules a child programs.
    static var blocks: String { pick("Blocks", "积木规则") }
    static var ruleWhen: String { pick("When", "当") }
    static var ruleThen: String { pick("then", "就") }
    static var addRule: String { pick("Add", "添加") }
    static var ruleChain: String { pick("then also", "然后再") }
    static var ruleChainAdd: String { pick("Add step", "加一步") }
    static func ruleEvery(_ seconds: Int) -> String {
        pick("every \(seconds) s", "每 \(seconds) 秒")
    }
    static var ruleJournal: String { pick("Recently ran", "最近触发") }
    static var ruleTestPet: String { pick("Try it: pet the duck", "试一下：摸摸鸭子") }
    static var ruleTestClap: String { pick("Try it: clap near the duck", "试一下：在鸭子旁拍手") }
    static var ruleTestWhistle: String { pick("Try it: whistle near the duck", "试一下：在鸭子旁吹口哨") }
    static var ruleTestTimer: String { pick("Runs on its own each period", "按周期自己运行") }
    static var creations: String { pick("Creation shelf", "创作架") }
    static var creationsExport: String { pick("Share everything", "分享全部创作") }
    static var creationsImport: String { pick("Paste creations", "粘贴创作") }
    static var creationsDone: String { pick("Creations kept", "已收进创作架") }
    static var creationsFailed: String { pick("That text is not a creation", "这段文字不是创作") }
    static var ruleGuide: String {
        pick("1 When · 2 Then · 3 What · 4 And again",
             "1 当 · 2 就 · 3 做什么 · 4 再然后")
    }
    static var ruleLimit: String { pick("Full (8/8)", "已满（8/8）") }
    static var deleteRule: String { pick("Delete", "删除") }
    // Sharing a program between phones: the share sheet carries it as text,
    // the paste chip reads a program back.
    static var rulesShare: String { pick("Share program", "分享程序") }
    static var rulesPaste: String { pick("Paste program", "粘贴程序") }
    static var rulesPasteFailed: String { pick("That text is not a duck program", "这段文字不是鸭子程序") }
    /// An imported timer whose period the core would refuse (5..3600 s).
    /// The wording is shared byte-for-byte with Android's Copy key of the
    /// same name, so the two phones say the same thing.
    static var rulesTimerPeriodBad: String {
        pick(
            "A timer needs 5 to 3600 seconds; that block was not imported",
            "定时需要 5 到 3600 秒，这一条没有导入"
        )
    }
    static func rulesPasted(_ count: Int) -> String {
        String(format: pick("Imported %d block(s)", "导入了 %d 条积木"), count)
    }
    // The duck's diary: today's real record, and the paragraph the person's
    // own model writes from it. Without a model the facts stand alone.
    static var diary: String { pick("Ducky diary", "鸭子日记") }
    static var diaryFactsTitle: String { pick("Today, for real", "今天的真实记录") }
    static var diaryModelTitle: String { pick("Your model wrote", "你的模型写道") }
    static var diaryBusy: String { pick("Writing…", "正在写…") }
    static var diaryEmpty: String { pick("Nothing happened yet today.", "今天还什么都没发生。") }
    static var diaryNeedModel: String {
        pick(
            "Set a model endpoint in AI companion to hear the day in the duck's own words.",
            "在 AI 伙伴里配置接口，就能听鸭子用自己的话讲这一天。"
        )
    }
    static func diaryGifts(_ n: Int) -> String {
        String(format: pick("%d gift(s) from neighbours", "收到邻居 %d 份礼物"), n)
    }
    // The speak button on the diary: the system voice reading the real facts
    // (or the model's paragraph) aloud. Honest about the stand-in: this is
    // the phone speaking FOR the duck, not the duck's own formant voice.
    static var speak: String { pick("Let it speak", "让它说") }
    static var stopSpeaking: String { pick("Stop", "停下") }
    static var speakNote: String {
        pick(
            "The system voice speaks for it — not the duck's own synth.",
            "系统声音替它说——不是鸭子自己的合成嗓。"
        )
    }
    // The palm's heartbeat: the duck's care numbers as a haptic rhythm.
    // A reading of the real state, not a new fact; off until asked for.
    static var heart: String { pick("Heartbeat", "手心心跳") }
    static var formation: String { pick("Dance together", "家庭舞团") }
    static var roleDance: String { pick("Role dance", "角色编舞") }
    static var voiceChoir: String { pick("Voice choir", "多鸭合奏") }
    static var netPad: String { pick("UDP pad (port 4210)", "网控手柄 (4210)") }
    static var netPadNote: String {
        pick(
            "Set the pair code first. The official DKPD pad has no per-packet credential, so turn it on only on a Wi-Fi you trust.",
            "先设配对码。官方 DKPD 手柄不带逐包认证，只在信任的 Wi-Fi 上打开。"
        )
    }
    // The parent's daily allowance: when the duck's own powered time for
    // the day is spent, it goes to the same real sleep the switch puts it in.
    // The room's lamp: a render-layer multiplier. iOS has no ambient-light
    // sensor API, so this is the person's hand — the label says so and never
    // claims the duck can see.
    // The big-button page: four verbs a grandparent can hit without
    // hunting. The words are the shell's own; the buttons are 72 pt tall
    // and VoiceOver reads the whole sentence.
    static var bigButtons: String { pick("Big buttons", "大按钮") }
    static var bigButtonsNote: String { pick("Four big taps, large type", "四个大按钮，大字") }
    static func bigButtonAction(_ index: Int) -> String {
        [pick("Pet it", "摸摸它"), pick("Feed it", "喂食"),
         pick("Quack", "叫一声"), pick("Sit down", "坐下")][index]
    }
    // The compass: the home keeps one real-world bearing. Off by default;
    // a device without attitude hides the row instead of pretending.
    // The move-out page: one file carries care, quests and rules. The
    // postcards are the phone's own files and are said not to travel.
    static var backup: String { pick("Back up & move", "备份·搬家") }
    static var backupRowNote: String { pick("Carry this duck to another phone", "把这只鸭带到另一台手机") }
    static var backupNote: String {
        pick(
            "Care, quests and rules travel in one file; postcards stay here.",
            "养成、挑战与积木装进一个文件带走；明信片留在本机。"
        )
    }
    static var backupExport: String { pick("Export backup", "导出备份") }
    static var backupImport: String { pick("Import a backup", "导入备份") }
    static var backupWorking: String { pick("Working…", "进行中…") }
    static var backupReady: String { pick("Backup written - share it", "备份已生成——分享它") }
    static var backupDone: String { pick("Restored", "已恢复") }
    static var backupFailed: String { pick("The duck refused that file", "鸭子没有收下那个文件") }
    static var rewindPlay: String { pick("Rewind play", "倒放") }
    /// A toggle's state, usable by ANY switch: the words "on/off" alone made
    /// eight different toggles sound identical to TalkBack (B5, audit #4-8).
    /// The screen reader hears "Heartbeat, on", "Compass, off" — object and
    /// state in one breath.
    static var stateOn: String { pick("on", "开") }
    static var stateOff: String { pick("off", "关") }
    static var pushCompare: String { pick("Push & compare", "推一把对比") }
    static var abTry: String { pick("Policy A/B", "策略 AB 试穿") }
    static var abNote: String {
        pick(
            "Fork, load a policy folder on B, watch both",
            "开分支，B 载入另一套策略，两边看"
        )
    }
    static var abLoaded: String { pick("Loaded on branch B", "已载入分支 B") }
    static func photoFamily(_ names: [String]) -> String {
        String(format: pick("In the room: %@", "同框：%@"), names.joined(separator: ", "))
    }
    static var tof: String { pick("Head ToF", "头部 ToF") }
    static var padSender: String { pick("Be the pad", "当手柄") }
    static var padTarget: String { pick("Driving", "驾驶中") }
    static var pushCompareDone: String {
        pick("B got the push - switch branches", "B 路挨了推——切分支看差异")
    }
    static var hud: String { pick("Observation HUD", "观测摘录") }
    static var twoPlayer: String { pick("Second player", "双人接机") }
    static var compass: String { pick("Home faces north", "家永远朝北") }
    static var compassNote: String {
        pick(
            "Turn around - the room turns with you. Honest, not 1:1.",
            "转个身，房间跟着你转。诚实标注：非 1:1。"
        )
    }
    static var roomLamp: String { pick("Room lamp", "房间灯") }
    static var roomLampNote: String {
        pick(
            "Manual — iOS has no lux sensor; the duck cannot see it.",
            "手动——iOS 没有照度 API；鸭子看不见它。"
        )
    }
    static var parentTime: String { pick("Parent time", "家长时间") }
    static var parentOff: String { pick("off", "不限") }
    static func parentLeft(_ minutes: Int, _ leftMinutes: Int) -> String {
        String(format: pick("%d min · %d left", "%d 分钟 · 剩 %d 分钟"), minutes, leftMinutes)
    }
    static func parentUsed(_ minutes: Int, _ used: Int, _ left: Int) -> String {
        String(format: pick("%d min · used %d · left %d", "%d 分钟 · 已用 %d · 剩 %d"),
               minutes, used, left)
    }
    static var parentPresets: String {
        pick("Tap to change: 15 / 30 / 60 / off", "点按切换：15 / 30 / 60 / 不限")
    }
    static var parentSleepReason: String {
        pick("Today's play is used up — that is why it is asleep.",
             "今天的游玩时间用完了——所以它睡着了。")
    }
    static var parentNote: String {
        pick(
            "When today's play is spent, the duck goes to bed on its own.",
            "今天的游玩时间用完，鸭子就自己睡觉。"
        )
    }
    // The days board (K2, 2026-11-19): the parent's real day record from
    // GET /days. These are labels only; every number on the page is the
    // core's. Key parity with Android is checked by check-copy-keys.py.
    static var daysTitle: String { pick("Days", "日子") }
    static var daysWeek: String { pick("This week", "这一周") }
    static var daysMonths: String { pick("Months", "这一月") }
    static var daysToday: String { pick("Today", "今天") }
    static var daysEmpty: String { pick("No full days yet", "还没有一整天的记录") }
    static var daysShare: String { pick("Share", "分享") }
    static var daysPowered: String { pick("Time together", "陪伴") }
    static var daysMetres: String { pick("Metres", "米") }
    static var daysRolls: String { pick("Rolls", "翻滚") }
    static var daysPets: String { pick("Pets", "被摸") }
    static var daysPickups: String { pick("Picked up", "被抱起") }
    static var daysFalls: String { pick("Falls", "摔倒") }
    static var daysSoftLandings: String { pick("Soft landings", "稳稳落地") }
    static var daysFed: String { pick("Fed", "被喂") }
    static var daysClaps: String { pick("Claps", "拍手") }
    static var daysWhistles: String { pick("Whistles", "口哨") }
    static var pairCode: String { pick("Pair code", "配对码") }
    static var pairNote: String {
        pick(
            "Both phones type the same six digits before gifts or songs.",
            "两台手机输入同一个 6 位数字，才能互送礼物或一起唱。"
        )
    }
    static var heartRowNote: String {
        pick(
            "feel its heart — a reading of its mood",
            "感受它的心——由心情推出来的读数"
        )
    }
    static var rulesEmpty: String {
        pick("No rules yet. Build one: when I clap, roll over.",
             "还没有规则。拼一个：拍手，就翻滚。")
    }
    static func ruleTrigger(_ trigger: String) -> String {
        switch trigger {
        case "clap": return pick("clap", "拍手")
        case "whistle": return pick("whistle", "吹口哨")
        case "pet": return pick("pet me", "摸摸我")
        case "timer": return pick("the timer", "定时")
        default: return trigger
        }
    }
    static func ruleKind(_ action: String) -> String {
        switch action {
        case "skill": return pick("move", "动作")
        case "emotion": return pick("mood", "心情")
        case "sound": return pick("sound", "声音")
        case "light": return pick("light", "灯")
        default: return action
        }
    }

    /// The duck's own lamp, at the seven official colours (leds::COLORS).
    static func lightColour(_ value: String) -> String {
        switch value {
        case "red": return pick("red", "红")
        case "green": return pick("green", "绿")
        case "blue": return pick("blue", "蓝")
        case "yellow": return pick("yellow", "黄")
        case "cyan": return pick("cyan", "青")
        case "magenta": return pick("magenta", "紫")
        case "white": return pick("white", "白")
        case "off": return pick("off", "关灯")
        default: return value
        }
    }
    // Other ducks on the same Wi-Fi.
    static var peers: String { pick("Neighbours", "邻居") }
    static var peerSayHi: String { pick("Say hi", "打招呼") }
    static var peerSayAll: String { pick("Say hi to everyone", "向大家问好") }
    static var peersEmpty: String {
        pick("Looking for ducks on this Wi-Fi…", "正在同一 Wi-Fi 里找鸭子…")
    }
    static var peerFind: String { pick("Find ducks on this Wi-Fi", "在 Wi-Fi 里找鸭子") }
    static var peerNew: String { pick("new", "新朋友") }
    static var peerRepliedLabel: String { pick("answered", "已回应") }
    static func peerGreeted(_ name: String) -> String {
        pick("\(name) says hi!", "\(name) 向你问好！")
    }
    static func peerReplied(_ name: String) -> String {
        pick("\(name) answered!", "\(name) 回应了！")
    }
    // Gifts between neighbours: a treat on the floor, or a cheer.
    static var giftTreat: String { pick("Treat a neighbour", "给邻居一颗") }
    static var giftEmotion: String { pick("Cheer a neighbour", "逗邻居笑") }
    static func giftReceivedTreat(_ name: String) -> String {
        pick("\(name) sent a treat", "\(name) 送来一颗零食")
    }
    static func giftReceivedEmotion(_ name: String) -> String {
        pick("\(name) cheered you up", "\(name) 逗你笑了")
    }
    /// The mood arrived while the duck was busy: it was sent, it was not
    /// played.
    static func giftMissedEmotion(_ name: String) -> String {
        pick("\(name) sent a cheer", "\(name) 送来一份心意")
    }
    // A chorus between neighbours: one duck starts it, the room joins the
    // same moods 1.5 s later.
    static var chorus: String { pick("Chorus", "合唱") }
    static var gifts: String { pick("Gifts", "互送礼物") }

    // 成长手册（Android 立项，2026-11-16）：与 iOS ProgressKit 的成就同 id
    // 同条件；名称/说明走 Copy，语言切换即时生效。
    static var achFirstTrickName: String { pick("First trick", "第一次把戏") }
    static var achFirstTrickDetail: String { pick("Make it perform a trick", "让它做一个技能动作") }
    static var achFirstFeedName: String { pick("First meal", "第一次喂食") }
    static var achFirstFeedDetail: String { pick("Feed it a meal", "喂它吃一顿饭") }
    static var achFirstPostcardName: String { pick("First postcard", "第一张明信片") }
    static var achFirstPostcardDetail: String { pick("Take a photo postcard", "拍一张照片明信片") }
    static var achFirstGiftName: String { pick("Neighbour gift", "邻居礼物") }
    static var achFirstGiftDetail: String { pick("A gift from a neighbour arrives", "和邻居互送一次礼物") }
    static var achStreak3Name: String { pick("3-day streak", "连续 3 天") }
    static var achStreak3Detail: String { pick("Come back 3 days in a row", "连续 3 天回来看它") }
    static var achStreak7Name: String { pick("7-day streak", "连续 7 天") }
    static var achStreak7Detail: String { pick("Come back 7 days in a row", "连续 7 天回来看它") }
    static var achWalk100Name: String { pick("100 m walked", "累计散步 100 米") }
    static var achWalk100Detail: String { pick("Walk 100 metres in total", "散步加起来走满 100 米") }
    static var achPet100Name: String { pick("100 pets", "累计摸 100 次") }
    static var achPet100Detail: String { pick("Pet it 100 times in total", "摸它加起来满 100 次") }
    static var achLateNightName: String { pick("Late-night company", "深夜陪伴") }
    static var achLateNightDetail: String { pick("Keep it company between midnight and 5 am", "在凌晨 0–5 点陪陪它") }
    static var achWalk30Name: String { pick("30 m in one walk", "一次散步 30 米") }
    static var achWalk30Detail: String { pick("Walk 30 metres in one go", "一口气散步走满 30 米") }
    static var achSoundPetFirstName: String { pick("A stroke of sound", "听见抚摸") }
    static var achSoundPetFirstDetail: String {
        pick("Let the microphone hear a gentle stroke", "让麦克风听见一次轻轻抚摸")
    }
    static var achSoundPet100Name: String { pick("A hundred strokes", "一百次听见抚摸") }
    static var achSoundPet100Detail: String {
        pick("The microphone has heard 100 strokes", "麦克风听见一百次抚摸")
    }
    /// The health gate's own words, mapped to what a parent can act on. An
    /// unknown wire word is shown raw rather than invented into a nicer lie.
    static var healthTitle: String { pick("Health", "健康") }
    static func healthVerdict(_ raw: String) -> String {
        switch raw {
        case "healthy": return pick("healthy", "正常")
        case "degraded": return pick("degraded", "受限")
        case "unhealthy": return pick("unhealthy", "不健康")
        default: return raw
        }
    }
    static func healthReason(_ raw: String) -> String {
        switch raw {
        case "deadman": return pick("no fresh command", "没有新的指令")
        case "stale": return pick("stale command", "指令过期")
        case "policy_error": return pick("policy error", "策略出错")
        case "bus_errors": return pick("motor bus errors", "电机总线错误")
        case "fallen": return pick("fallen", "摔倒了")
        case "floor": return pick("floor contact", "碰到地面")
        case "tilt": return pick("tilted", "倾斜过大")
        default: return raw
        }
    }
    static var limitedByTitle: String { pick("Limited by", "受限原因") }
    static var noticeTitle: String { pick("Notice", "提示") }
    static var tuckIn: String { pick("Tuck in", "掖被子") }
    static var tuckInDone: String { pick("tucked in", "掖好被子了") }
    static var sleepCooLine: String { pick("getting sleepy…", "有点困了…") }
    static var sleepChirpLine: String { pick("nearly asleep…", "快睡着了…") }
    static func diaryRolls(_ n: Int) -> String { pick("rolled over \(n)×", "翻滚 \(n) 次") }
    static func diaryClaps(_ n: Int) -> String { pick("heard \(n) claps", "听见 \(n) 次拍手") }
    static func diaryWhistles(_ n: Int) -> String { pick("heard \(n) whistles", "听见 \(n) 次口哨") }
    static func diaryPicks(_ n: Int) -> String { pick("picked up \(n) things", "捡起 \(n) 次东西") }
    static func diarySits(_ n: Int) -> String { pick("sat down \(n)×", "坐下 \(n) 次") }
    static var diaryArchive: String { pick("Earlier days", "往日") }
    static func diaryArchiveLine(_ day: String, _ line: String) -> String {
        "\(day) · \(line)"
    }
    static var danceUntitled: String { pick("Untitled dance", "未命名舞蹈") }
    static var danceShelf: String { pick("Kept dances", "舞架") }
    static var danceNameHint: String { pick("Name this dance", "给这支舞起个名") }
    static var danceKeep: String { pick("Keep", "收进舞架") }
    static var danceLoad: String { pick("Load", "载入") }
    static var danceDelete: String { pick("Delete", "删除") }
    static var danceShelfEmpty: String { pick("No kept dances yet", "舞架还是空的") }
    static var danceShare: String { pick("Share", "分享") }
    static var danceImport: String { pick("Paste a dance", "粘贴一支舞") }
    static var danceImported: String { pick("Dance kept", "已收进舞架") }
    static var danceImportFailed: String { pick("That text is not a dance", "这段文字不是一支舞") }
    // The vet book's earned traits: a real lifetime counter earns its word.
    static var traitExplorer: String { pick("explorer", "探险家") }
    static var traitPerformer: String { pick("performer", "小演员") }
    static var traitGatherer: String { pick("gatherer", "收藏家") }
    static var traitCuddler: String { pick("cuddler", "撒娇鬼") }
    static var traitBonded: String { pick("bonded", "黏人精") }
    static var traitNone: String { pick("still finding its ways", "还在慢慢变成自己") }
    static func badgeEarnedOn(_ date: String) -> String {
        pick("earned \(date)", "\(date) 获得")
    }
    static func echoBest(_ n: Int) -> String {
        pick("Echo best: \(n) sounds", "回声最佳：\(n) 声")
    }
    static func rpsBest(_ n: Int) -> String {
        pick("Rock-paper-scissors best: \(n) wins", "猜拳最佳：\(n) 胜")
    }
    static var routeShelf: String { pick("Remembered walks", "走过的路") }
    static func routeSummary(_ points: Int, _ metres: Double, _ falls: Int) -> String {
        String(format: pick("%d pts · %.1f m · %d falls", "%d 点 · %.1f 米 · 摔 %d 次"),
               points, metres, falls)
    }
    static var routeWalkAgain: String { pick("Walk it again", "再走一次") }
    static var growthBook: String { pick("Growth book", "成长手册") }
    static var growthWeek: String { pick("Last 7 days", "最近 7 天") }
    static var growthEmpty: String { pick("No records yet - pet, feed or walk to start", "还没有记录——摸摸、喂喂或走一走就开始") }
    static var growthAchievements: String { pick("Achievements", "成就墙") }
    static func growthStreak(_ n: Int) -> String { String(format: pick("%d-day streak", "连续 %d 天"), n) }
    static func growthBest(_ n: Int) -> String { String(format: pick("%d best", "最长 %d 天"), n) }
    static func growthTasks(_ done: Int, _ total: Int) -> String { String(format: pick("Today %d/%d", "今日任务 %d/%d"), done, total) }
    static func growthUnlockedOn(_ day: String) -> String { String(format: pick("Unlocked %s", "%s 解锁"), day) }
    static func weekday(_ index: Int) -> String {
        switch index {
        case 0: return pick("Sun", "日")
        case 1: return pick("Mon", "一")
        case 2: return pick("Tue", "二")
        case 3: return pick("Wed", "三")
        case 4: return pick("Thu", "四")
        case 5: return pick("Fri", "五")
        default: return pick("Sat", "六")
        }
    }
    static func chorusLine(_ peers: Int) -> String {
        String(format: pick("Singing together with %d duck(s)", "和 %d 只鸭子一起唱"), peers)
    }
    // Bring your own model.
    static var ai: String { pick("AI companion", "AI 伙伴") }
    static var aiOn: String { pick("watching", "观察中") }
    static var aiOff: String { pick("off", "未开启") }
    static var aiThinking: String { pick("thinking…", "思考中…") }
    static var aiOffline: String { pick("no answer", "没有回应") }
    /// The model asked for a trick the duck refused: it was busy, and the
    /// note says so instead of naming a move that never happened.
    static var aiBusy: String { pick("the duck was busy", "鸭子这会儿忙") }
    /// A game round the duck never performed: the child's turn was right,
    /// but the body stayed busy and the move did not happen.
    static var gameMissed: String { pick("the duck didn't keep up", "鸭子没跟上") }
    static var aiNeedEndpoint: String { pick("Set an endpoint first", "请先填写接口地址") }
    static var aiEndpoint: String { pick("Endpoint", "接口地址") }
    static var aiModel: String { pick("Model", "模型") }
    static var aiKey: String { pick("API key", "密钥") }
    static var aiInterval: String { pick("Every (seconds)", "每隔（秒）") }
    static var aiPersona: String { pick("Persona", "性格") }
    static var aiThinkNow: String { pick("Think now", "现在想") }
    static var aiSave: String { pick("Save", "保存") }
    static var aiNote: String {
        pick(
            "The duck's state and the last words it heard go to the endpoint you choose. Your key stays on this phone.",
            "鸭子的状态和它最后听到的话会发给你填写的接口。密钥只保存在这台手机上。"
        )
    }
    static var aiHint: String {        pick(
            "Any OpenAI-compatible endpoint, including a local Ollama or LM Studio server.",
            "任何兼容 OpenAI 的接口，包括本机的 Ollama 或 LM Studio。"
        )
    }
    // Voice chat (F2): the same endpoint answers in plain words, and this
    // phone speaks the reply. Shared byte-for-byte with Android.
    static var chatTitle: String { pick("Voice chat", "语音闲聊") }
    static var chatHint: String { pick("Say something to the duck", "对鸭子说点什么") }
    static var chatSend: String { pick("Send", "发送") }
    static var chatThinking: String { pick("Thinking…", "思考中…") }
    static var chatNoModel: String { pick("Set up a model first", "先配置模型") }
    static var chatClear: String { pick("Clear chat", "清空对话") }
    static var chatGuard: String {
        pick("The answer did not match the facts, so the duck stayed quiet",
             "回答和事实对不上，鸭子没有说出口")
    }
    static var diaryGuard: String {
        pick("The paragraph did not match today's facts, so it was not kept",
             "这段文字和今天的事实对不上，没有留下")
    }
    static var chatLocalVoice: String { pick("The reply is spoken on this phone only", "回复只在手机朗读") }
    static var showMore: String { pick("More", "更多") }
    static var showLess: String { pick("Less", "收起") }
    static var depth: String { pick("depth", "深度") }
    /// A phone without LiDAR (or the simulator) has no depth sensor at all;
    /// "—" or "denied" would blame the user for hardware that is not there.
    /// Shared byte-for-byte with Android.
    static var depthUnsupported: String {
        pick("This device has no depth sensor", "这台设备没有深度传感器")
    }
    /// The obstacle scan is a one-shot at launch. Saying otherwise would
    /// claim the furniture follows the room during play.
    static var depthScanNote: String {
        pick(
            "Furniture was scanned at launch; it does not follow the room",
            "启动时扫的家具,不会随房间变化"
        )
    }
    /// The official pet-detect model hears head scratches in the phone's
    /// microphone; the audio never leaves the phone. Shared byte-for-byte
    /// with Android.
    static var petSoundNote: String {
        pick(
            "Scratch sounds are detected by the official model, on this phone only",
            "摸摸声由官方模型识别,只在手机"
        )
    }
    static var provenance: String { pick("Provenance", "出处") }
    /// The label for the API token: what a tool on another machine has to
    /// send, so the duck's own history cannot be rewritten from the network.
    static var apiToken: String { pick("API token (for other machines)", "API 令牌（给别的机器）") }
    /// The core refused the program: the editor puts the old one back.
    static var rulesRefusedText: String {
        pick(
            "The duck would not take that program, so nothing changed",
            "鸭子没有接受这份程序，所以什么都没变"
        )
    }
    static var reload: String { pick("Reload AI", "重载 AI") }
    static var api: String { "AI API :8765 · MCP /mcp" }

    static var bringupText: (Int) -> String = { code in
        switch code {
        case 0: return pick("Limp", "软瘫")
        case 1: return pick("Homing", "归位中")
        case 2: return pick("Ready", "就绪")
        default: return "?"
        }
    }
}

/// The words the core writes into the duck's life record.
///
/// The core says "fell", not "fall": the diary counted the prefix "fall",
/// which matched nothing, so the fall count was always zero — and a zero
/// in the facts is a claim about the duck that is not true. The names live
/// here so every screen reads them the same way.
enum LifeEvent {
    /// A fall. The core's word is "fell"; the prefix form is accepted too,
    /// so a future "fall:hard" would still be counted.
    static func isFall(_ event: String) -> Bool {
        event == "fell" || event.hasPrefix("fall")
    }
}

/// A skill's display name. The wire name is the protocol's; the label is the
/// shell's, so a Chinese interface can say 翻滚 while the API still says
/// `roulade`. English intentionally reuses the wire name — it is already the
/// protocol's human-readable verb, and the picker's accessibility id stays that
/// same wire name in either language.
enum SkillLabel {
    static func of(_ name: String) -> String {
        of(name, language: Copy.language)
    }

    /// The same mapping with the language handed in, so a unit test can pin
    /// it without touching the app-wide preference.
    static func of(_ name: String, language: Copy.Language) -> String {
        // English keeps the protocol word, but a wire name is `kick_left`,
        // not a label. The underscore is a protocol detail; the first screen
        // must not show one.
        guard language == .chinese else {
            return name.replacingOccurrences(of: "_", with: " ")
        }
        switch name {
        case "sit": return "坐下"
        case "stand": return "站起"
        case "ground_pick": return "贴地抓取"
        case "roulade": return "翻滚"
        case "kick_left": return "左踢"
        case "kick_right": return "右踢"
        case "crouch": return "蹲下"
        // `robotd`'s thirteen emotions, published by `/skills` as skills of
        // their own. Each is a scripted timeline with its own voice.
        case "angry": return "生气"
        case "curious": return "好奇"
        case "defiant": return "不服"
        case "devastated": return "崩溃"
        case "excited": return "兴奋"
        case "impatient": return "不耐烦"
        case "laugh": return "大笑"
        case "mmh": return "嗯哼"
        case "mock": return "嘲弄"
        case "no": return "摇头"
        case "sad": return "难过"
        case "yes": return "点头"
        case "yes_fast": return "快速点头"
        // A user-supplied manifest can name any skill. Showing its wire name
        // is honest: inventing a translation would mislabel the policy.
        default: return name
        }
    }
}
