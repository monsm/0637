import SwiftUI

/// The stage props' real cues, published by the controller's /state poll:
/// the idle glance's yaw (the core's own idle head command), the vet book's
/// counters, and the emotion timeline the duck is in right now. A kick fired
/// by a rule, a neighbour or a skill counts exactly like one fired by a
/// hand — the prop moves only when the duck really moved.
struct PropCues: Equatable {
    var idleYaw: Double = 0
    var kickLeft = 0
    var kickRight = 0
    var groundPicks = 0
    var sitDowns = 0
    var rolls = 0
    /// The duck's own emotion timeline (`/state.emotion.name`), "" when none
    /// is playing. The props answer it: a curious duck makes the mirror
    /// glint, a laughing or sad one warms the cushion.
    var emotion = ""
    // The guards the self-play scheduler reads, from the same /state.
    var idleTakeover: Double = 0
    var paused = false
    var carrying = false
    var idleS: Double = 0
    var tick: Int = 0
    // The autonomy cues: the duck's own mood and hunger.
    var mood: Double = 0
    var hunger: Double = 0
    /// The care clock's speed. /state.care.idle_s is published unscaled;
    /// care.rs scales it for the doze, so the shell must scale it too or a
    /// fast clock dozes before its own settling sounds can fire.
    var careScale: Double = 1
}

/// A self-play beat no sooner than this many simulated ticks (25 s at 50 Hz).
let selfPlayCooldownTicks = 1250

/// The last little sounds before the duck dozes (`care.rs` DOZE_AFTER_S=720):
/// a settling coo at a derived idle of 600 s, a quieter chirp at 690 s. A
/// sound never touches care, so neither can postpone the doze it announces.
let sleepCueCooSeconds = 600.0
let sleepCueChirpSeconds = 690.0

/// The one-duck show: three real beats at its own props, in the order a
/// child would meet them. Each is a standing verb the duck already has, so a
/// refused beat is simply skipped and the next still runs.
let showBeats = ["roulade", "curious", "kick_left"]

/// The bell does not say the same chirp to every duck: a sleeping duck gets a
/// soft coo, a hungry one its own inquire, a sad one a low coo, a happy or
/// excited one a chirp. Every tag is one of the core's own sound words, so the
/// answer is a real voice, not a shell-side sound file.
func bellAnswer(
    asleep: Bool,
    hunger: Double,
    mood: Double,
    emotion: String
) -> String {
    if asleep { return "coo" }
    if hunger >= 0.8 { return "inquire" }
    if emotion == "sad" || mood < -0.3 { return "coo" }
    if emotion == "excited" || emotion == "laugh" || mood > 0.6 { return "chirp" }
    if emotion == "curious" { return "peck" }
    return "chirp"
}

/// The four bond stages the core's `care.bond` really distinguishes.
enum BondStage {
    case stranger, warming, close, bonded
}

func bondStage(_ bond: Double) -> BondStage {
    if bond >= 0.8 { return .bonded }
    if bond >= 0.5 { return .close }
    if bond >= 0.25 { return .warming }
    return .stranger
}

func bondStageName(_ stage: BondStage) -> String {
    switch stage {
    case .stranger: return Copy.bondStageStranger
    case .warming: return Copy.bondStageWarming
    case .close: return Copy.bondStageClose
    case .bonded: return Copy.bondStageBonded
    }
}

/// What the stage really changes in the core (care.rs): the mood target gets
/// a 0.25 × bond lift and the heart slows by up to 8 bpm.
func bondStageEffect(_ stage: BondStage) -> String {
    switch stage {
    case .stranger: return Copy.bondEffectStranger
    case .warming: return Copy.bondEffectWarming
    case .close: return Copy.bondEffectClose
    case .bonded: return Copy.bondEffectBonded
    }
}

/// After the show, the duck practises the loaded skill it has run least —
/// the one a child would call its weakest trick. Counts are the core's own
/// lifetime book; the three show beats are excluded so the practice adds a
/// fourth, real move rather than repeating the routine. Ties go by name so
/// the choice is deterministic.
func practiceSkill(
    _ counts: [String: Int],
    excluding: [String] = showBeats
) -> String? {
    counts
        .filter { !$0.key.isEmpty && !excluding.contains($0.key) }
        .min { a, b in
            a.value != b.value ? a.value < b.value : a.key < b.key
        }?
        .key
}

/// A show waits for this much derived idle (care-seconds, scaled like the
/// doze clock). Long enough that it is a reward for being left alone.
let showIdleSeconds = 240.0

/// Whether the show is due: the self-play switch is on, this long idle has
/// not had its show yet, and the duck has really been alone that long.
func showDue(idleS: Double, enabled: Bool, done: Bool) -> Bool {
    enabled && !done && idleS >= showIdleSeconds
}

/// Which settling sound the idle clock calls for now, if any. If the clock
/// jumps past both marks while the app was away, the later sound is the
/// honest one; the moment for the earlier one has passed.
func sleepCue(idleS: Double, cooed: Bool, chirped: Bool) -> String? {
    if idleS >= sleepCueChirpSeconds && !chirped { return "chirp" }
    if idleS >= sleepCueCooSeconds && !cooed { return "coo" }
    return nil
}

/// The duck must have been left alone this long before it goes to play.
let selfPlayIdleSeconds = 10.0

/// Props on the duck's floor: a ball it can kick, blocks it can pick, a
/// cushion it can sit on, a hoop it can roll through, and a mirror it can
/// look into.
///
/// Every prop answers with the duck's own body — the kick is the official
/// ball_kick policy, the pick the ground_pick scheduler, the sit the loop's
/// own sit, the roll the official roulade. Nothing here invents a verb; the
/// prop is a target, not an animation. The duck also reaches for props on
/// its own: the idle look-around's real head command lights the prop it is
/// looking at, a kick/pick/sit/roll it actually started moves the matching
/// prop, and its own emotions reach them — a curious duck's mirror glints,
/// an excited one twirls the hoop. A sleeping duck answers nothing; the core
/// owns sleep.
///
/// The layer takes no touches: the stage gesture reads taps against the
/// same zones (`StagePropsLayout.hit`), so the first screen's seven-control
/// budget is untouched and TalkBack still hears one stage element.
final class StagePropsModel: ObservableObject {
    @Published private(set) var ballFlight: CGFloat = 0
    @Published private(set) var blockCarried = false
    @Published private(set) var warmGlow = false
    @Published private(set) var hoopSpin: CGFloat = 0
    @Published private(set) var lookedAt: PropSide?

    private var last = PropCues()

    /// The poll delivered new cues. Increments are the duck's real moves;
    /// equal values change nothing (the 1 Hz poll must not restart a beat).
    func apply(_ cues: PropCues, asleep: Bool) {
        defer { last = cues }
        guard !asleep else {
            lookedAt = nil
            return
        }
        if cues.idleYaw != last.idleYaw {
            lookedAt = StagePropsLayout.side(of: cues.idleYaw)
        }
        if cues.kickLeft > last.kickLeft { fly(-1) }
        if cues.kickRight > last.kickRight { fly(1) }
        if cues.groundPicks > last.groundPicks { carry() }
        if cues.sitDowns > last.sitDowns { warm() }
        if cues.rolls > last.rolls { spin() }
        // The duck's own excitement reaches the hoop even when the emotion
        // came from a rule, an achievement or a neighbour.
        if cues.emotion == "excited" && last.emotion != "excited" { spin() }
    }

    private func fly(_ direction: CGFloat) {
        ballFlight = direction
        beat(UIAccessibility.isReduceMotionEnabled ? 0.0 : 0.8) { [weak self] in
            guard let self, self.ballFlight == direction else { return }
            self.ballFlight = 0
        }
    }

    private func carry() {
        blockCarried = true
        beat(UIAccessibility.isReduceMotionEnabled ? 0.0 : 1.0) { [weak self] in
            self?.blockCarried = false
        }
    }

    private func warm() {
        warmGlow = true
        beat(UIAccessibility.isReduceMotionEnabled ? 0.0 : 2.0) { [weak self] in
            self?.warmGlow = false
        }
    }

    private func spin() {
        hoopSpin = 1
        beat(UIAccessibility.isReduceMotionEnabled ? 0.0 : 1.2) { [weak self] in
            self?.hoopSpin = 0
        }
    }

    private func beat(_ delay: TimeInterval, _ work: @escaping () -> Void) {
        DispatchQueue.main.asyncAfter(deadline: .now() + delay, execute: work)
    }
}

struct StageProps: View {
    @ObservedObject var model: StagePropsModel
    /// The duck's own emotion timeline, "" when none is playing.
    let emotion: String
    /// The duck is asleep — props go still, like the duck.
    let asleep: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// How often a glowing prop's pool re-evaluates its breath, as on Android.
    static let poolBreathStep: TimeInterval = 0.1
    /// Half a breath of a prop's pool, in seconds (the old 2.4 s animation).
    static let poolBreathHalf: Double = 2.4

    /// A glowing prop's pool opacity at `date`: a ping-pong between 0.9 and
    /// 0.55, the range the old `repeatForever` animation swung through, eased
    /// at both ends with a half-cosine (SwiftUI's `easeInOut` shape).
    static func poolBreath(at date: Date) -> Double {
        let seconds = date.timeIntervalSinceReferenceDate
        let cycle = seconds.truncatingRemainder(dividingBy: poolBreathHalf * 2) / poolBreathHalf
        let leg = cycle <= 1 ? cycle : 2 - cycle
        let eased = 0.5 - 0.5 * cos(Double.pi * leg)
        return 0.9 - 0.35 * eased
    }

    /// The rim-coloured pool a glowing prop casts on the floor, without its
    /// breath.
    private var propPool: some View {
        Circle()
            .fill(
                RadialGradient(
                    colors: [Color.duckLightRim.opacity(0.30), .clear],
                    center: .center, startRadius: 0, endRadius: 26
                )
            )
            .frame(width: 52, height: 52)
            .blur(radius: 6)
    }

    var body: some View {
        GeometryReader { geo in
            let w = geo.size.width
            let h = geo.size.height
            ZStack {
                propVisual(.ball, zone: StagePropsLayout.ball, w: w, h: h) {
                    ball
                        .offset(
                            x: model.ballFlight * w * 0.16,
                            y: -abs(model.ballFlight) * h * 0.09
                        )
                        .opacity(1 - abs(model.ballFlight) * 0.40)
                }
                propVisual(.hoop, zone: StagePropsLayout.hoop, w: w, h: h) {
                    hoop
                        .rotationEffect(.degrees(Double(model.hoopSpin) * 140))
                        .scaleEffect(1 + model.hoopSpin * 0.12)
                }
                propVisual(.block, zone: StagePropsLayout.block, w: w, h: h) {
                    block
                        .offset(y: model.blockCarried ? -h * 0.06 : 0)
                        .opacity(model.blockCarried ? 0.35 : 1)
                }
                propVisual(.mirror, zone: StagePropsLayout.mirror, w: w, h: h) {
                    mirror
                }
                propVisual(.cushion, zone: StagePropsLayout.cushion, w: w, h: h) {
                    cushion
                        .overlay(
                            Capsule()
                                .fill(Color.duckAction.opacity(cushionWarm ? 0.35 : 0))
                        )
                }
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
        .animation(UIAccessibility.isReduceMotionEnabled ? nil : DuckMotion.slow, value: model.ballFlight)
        .animation(UIAccessibility.isReduceMotionEnabled ? nil : DuckMotion.slow, value: model.blockCarried)
        .animation(UIAccessibility.isReduceMotionEnabled ? nil : DuckMotion.slow, value: model.hoopSpin)
        .animation(UIAccessibility.isReduceMotionEnabled ? nil : DuckMotion.slow, value: model.warmGlow)
        .animation(UIAccessibility.isReduceMotionEnabled ? nil : DuckMotion.base, value: model.lookedAt)
    }

    /// The cushion warms for a real sit, and for the duck's own laugh or
    /// sadness (its emotion timeline, not a guess).
    private var cushionWarm: Bool {
        model.warmGlow || emotion == "laugh" || emotion == "sad"
    }

    /// One prop's visual, positioned at its zone's centre and glowing when
    /// the duck is looking at it, just touched it, or is feeling it.
    private func propVisual(
        _ kind: PropKind, zone: StagePropsLayout.Zone, w: CGFloat, h: CGFloat,
        @ViewBuilder visual: () -> some View
    ) -> some View {
        let glow = !asleep && (model.lookedAt == zone.side
            || StagePropsLayout.hitCue(zone: zone, model: model, emotion: emotion, asleep: asleep))
        return visual()
            .position(x: zone.x * w, y: zone.y * h)
            .scaleEffect(glow ? 1.12 : 1)
            .brightness(glow ? 0.25 : 0)
            .background {
                // The look's light spills onto the floor around the prop: a
                // soft rim-coloured pool, breathing on the idle gear. This is
                // the prop being *seen*, not selected.
                // The breath is stepped on the wall clock ten times a second
                // instead of a `repeatForever` animation, which redrew the
                // blurred pool on every display frame for as long as the prop
                // glowed; Android's twin (`StageProps.kt`) was rewritten the
                // same way. The range and the 2.4 s half-breath are unchanged.
                if glow {
                    if reduceMotion {
                        propPool.opacity(0.9)
                    } else {
                        TimelineView(.periodic(from: .now, by: Self.poolBreathStep)) { context in
                            propPool.opacity(Self.poolBreath(at: context.date))
                        }
                    }
                }
            }
    }

    // MARK: - the props themselves

    /// The ball: a food-coloured sphere at the floor line, left of the duck.
    /// Polish v2: a food material (lit face, rim, grain highlight) and a
    /// contact shadow, so it sits on the floor instead of floating.
    private var ball: some View {
        ZStack {
            Circle()
                .fill(
                    RadialGradient(
                        colors: [Color.duckFoodHi, Color.duckFood, Color.duckFoodDeep],
                        center: .topLeading,
                        startRadius: 1, endRadius: 15
                    )
                )
                .frame(width: 30, height: 30)
                .shadow(color: .black.opacity(0.55), radius: 2, y: 2)
            Circle()
                .strokeBorder(Color.duckLightRim.opacity(0.45), lineWidth: 1.5)
                .frame(width: 30, height: 30)
            Circle()
                .fill(Color.duckFoodHi.opacity(0.9))
                .frame(width: 9, height: 5)
                .offset(x: -6, y: -7)
                .rotationEffect(.degrees(-24))
        }
    }

    /// The hoop: a brass ring the duck rolls through, under the ball. Polish
    /// v2: brass material (hi→deep) with a rim, and a contact shadow.
    private var hoop: some View {
        Circle()
            .strokeBorder(
                LinearGradient(
                    colors: [Color.duckBrassHi, Color.duckBrass, Color.duckBrassDeep],
                    startPoint: .topLeading, endPoint: .bottomTrailing
                ),
                lineWidth: 3.5
            )
            .frame(width: 30, height: 30)
            .shadow(color: .black.opacity(0.5), radius: 2, y: 2)
    }

    /// The block: a wooden cube at the floor line, right of the duck. Polish
    /// v2: wood material (hi face, deep side, grain line) and a contact shadow.
    private var block: some View {
        ZStack {
            RoundedRectangle(cornerRadius: DuckRadius.tiny)
                .fill(
                    LinearGradient(
                        colors: [Color.duckWoodHi, Color.duckWood, Color.duckWoodDeep],
                        startPoint: .top, endPoint: .bottom
                    )
                )
                .frame(width: 24, height: 24)
                .shadow(color: .black.opacity(0.55), radius: 2, y: 2)
            Rectangle()
                .fill(Color.duckWoodGrain)
                .frame(width: 18, height: 1)
                .offset(y: -4)
            Circle()
                .fill(Color.duckLightRim.opacity(0.5))
                .frame(width: 4, height: 4)
                .offset(x: -5, y: -5)
        }
    }

    /// The mirror: a small silver disc under the block, for the duck's own
    /// curious glances. Polish v2: a cool mirror face with a diagonal highlight
    /// band and a violet frame, plus a contact shadow.
    private var mirror: some View {
        ZStack {
            Circle()
                .fill(
                    RadialGradient(
                        colors: [Color.duckMirrorHi, Color.duckMirror],
                        center: .topLeading, startRadius: 1, endRadius: 13
                    )
                )
                .frame(width: 26, height: 26)
                .shadow(color: .black.opacity(0.5), radius: 2, y: 2)
            Circle()
                .strokeBorder(Color.duckMirrorRim, lineWidth: 2)
                .frame(width: 26, height: 26)
            Rectangle()
                .fill(Color.duckMirrorHi)
                .frame(width: 9, height: 2.5)
                .rotationEffect(.degrees(-38))
                .offset(x: -3, y: -5)
        }
    }

    /// The cushion: a soft fabric pad under the duck's feet, centre. Polish
    /// v2: fabric material (soft top highlight, edge fold, contact shadow).
    private var cushion: some View {
        Capsule()
            .fill(
                LinearGradient(
                    colors: [Color.duckFabricHi, Color.duckFabric, Color.duckFabricDeep],
                    startPoint: .top, endPoint: .bottom
                )
            )
            .frame(width: 74, height: 16)
            .shadow(color: .black.opacity(0.5), radius: 2, y: 2)
            .overlay(alignment: .bottom) {
                Capsule()
                    .fill(Color.duckFabricDeep.opacity(0.4))
                    .frame(height: 3)
                    .offset(y: 1)
            }
    }
}

/// Which prop a tap lands on, if any.
enum StagePropHit {
    case ball
    case hoop
    case block
    case mirror
    case cushion
}

/// Which side of the stage a prop sits on.
enum PropSide: Equatable {
    case left
    case right
    case centre
}

enum StagePropsLayout {
    /// A prop zone: its centre as stage fractions, and which side it is on.
    struct Zone {
        let x: CGFloat
        let y: CGFloat
        let side: PropSide
        let cueHit: StagePropHit
    }

    static let ball = Zone(x: 0.14, y: 0.62, side: .left, cueHit: .ball)
    static let hoop = Zone(x: 0.14, y: 0.76, side: .left, cueHit: .hoop)
    static let block = Zone(x: 0.86, y: 0.62, side: .right, cueHit: .block)
    static let mirror = Zone(x: 0.86, y: 0.76, side: .right, cueHit: .mirror)
    static let cushion = Zone(x: 0.50, y: 0.76, side: .centre, cueHit: .cushion)

    /// Whether a prop is the one a real move (or the duck's own mood) just
    /// touched. The mirror and cushion also answer the emotion timeline.
    static func hitCue(
        zone: Zone, model: StagePropsModel, emotion: String, asleep: Bool
    ) -> Bool {
        guard !asleep else { return false }
        switch zone.cueHit {
        case .ball: return model.ballFlight != 0 || emotion == "excited"
        case .hoop: return model.hoopSpin != 0 || emotion == "excited"
        case .block: return model.blockCarried
        case .mirror: return emotion == "curious"
        case .cushion:
            return model.warmGlow || emotion == "laugh" || emotion == "sad"
        }
    }

    /// Which side an idle glance at `yaw` (radians, +right) lights. The
    /// threshold is generous: a glance, not a stare.
    static func side(of yaw: Double) -> PropSide? {
        if yaw > 0.25 { return .right }
        if yaw < -0.25 { return .left }
        return nil
    }

    /// Which prop a tap at these stage fractions lands on, if any. The
    /// zones sit beside and under the duck body (x 0.25–0.75, y 0.33–0.68),
    /// so the body keeps its own taps and the props keep the floor.
    static func hit(x: CGFloat, y: CGFloat) -> StagePropHit? {
        if x < 0.25 && y >= 0.50 && y < 0.70 { return .ball }
        if x < 0.25 && y >= 0.70 { return .hoop }
        if x > 0.75 && y >= 0.50 && y < 0.70 { return .block }
        if x > 0.75 && y >= 0.70 { return .mirror }
        if x > 0.34 && x < 0.66 && y >= 0.70 { return .cushion }
        return nil
    }
}

/// The faces the duck makes at the mirror, in the order a child meets them.
/// Official emotions only; the timeline plays its own voice. Session-only.
private let mirrorFaces = ["curious", "laugh", "excited", "sad", "yes"]
private var mirrorTaps = 0

/// The face the next accepted mirror tap will make.
func mirrorFace() -> String { mirrorFaces[mirrorTaps % mirrorFaces.count] }

/// The duck finished a face; the next tap meets the next one.
func mirrorFaceDone() { mirrorTaps += 1 }

/// A prop was tapped: the duck does its real verb toward it. The prop's
/// response comes from the vet book's counter (or the emotion timeline) a
/// beat later, so the screen cannot claim a move the core refused. Returns
/// whether the core accepted the verb — a refusal changes nothing.
///
/// Each prop also gives the duck its real synth voice (the core's own tags);
/// the mirror needs none — an emotion timeline carries its own voice.
///
/// Main-actor bound: the prop verbs go straight to the core (`trigger` /
/// `groundPick`), and the core is ticked on the main thread and is not
/// thread-safe.
@MainActor
@discardableResult
func propagate(_ prop: StagePropHit, controller: DuckController) -> Bool {
    let face = prop == .mirror ? mirrorFace() : ""
    let accepted: Bool
    switch prop {
    case .ball: accepted = controller.trigger("kick_left")
    case .hoop: accepted = controller.trigger("roulade")
    case .block: accepted = controller.groundPick()
    case .mirror:
        accepted = controller.trigger(face)
        if accepted { mirrorFaceDone() }
    case .cushion: accepted = controller.trigger("sit")
    }
    if accepted {
        switch prop {
        case .ball: controller.queueSound("peck")
        case .hoop: controller.queueSound("chirp")
        case .block: controller.queueSound("greet")
        case .cushion: controller.queueSound("coo")
        case .mirror: break
        }
    }
    DuckHaptics.selection()
    return accepted
}

/// Whether the duck may go off to play now. Every input is a real /state
/// field: awake, unfrozen, not carried, not in an emotion, genuinely idle
/// (the core's own look-around owns the head), left alone long enough, and
/// past the cooldown. The caller adds its own window guard (no sheet).
func selfPlayDue(_ cues: PropCues, asleep: Bool, enabled: Bool, lastTick: Int) -> Bool {
    guard enabled, !asleep, !cues.paused, !cues.carrying, cues.emotion.isEmpty
    else { return false }
    guard cues.idleTakeover > 0.1, cues.idleS >= selfPlayIdleSeconds
    else { return false }
    return lastTick <= 0 || cues.tick - lastTick >= selfPlayCooldownTicks
}

/// The prop the duck chooses this beat: a pure function of its own
/// fingerprint and the simulated tick, so two ducks differ and the same duck
/// is stable within a beat — a personality, not a coin.
func selfPlayProp(fingerprint: String, tick: Int) -> StagePropHit {
    var hash: UInt64 = 0xcbf29ce484222325
    for byte in fingerprint.utf8 {
        hash ^= UInt64(byte)
        hash = hash &* 0x100000001b3
    }
    hash ^= UInt64(bitPattern: Int64(tick / selfPlayCooldownTicks))
    let list: [StagePropHit] = [.ball, .hoop, .block, .mirror, .cushion]
    return list[Int(hash % UInt64(list.count))]
}

/// The prop the duck practises when left alone: the one it has really used
/// least. Counts are the core's lifetime books (life.skills + the curious
/// emotion); a tie goes to the fingerprint/tick hash so two ducks differ.
func selfPlayPropByPractice(
    skills: [String: Int],
    emotions: [String: Int],
    fingerprint: String,
    tick: Int
) -> StagePropHit {
    func count(_ names: String...) -> Int {
        names.reduce(0) { $0 + (skills[$1] ?? 0) }
    }
    let practice: [StagePropHit: Int] = [
        .ball: count("kick_left", "kick_right"),
        .hoop: count("roulade"),
        .block: count("ground_pick"),
        .cushion: count("sit"),
        .mirror: emotions["curious"] ?? 0,
    ]
    let least = practice.values.min() ?? 0
    let candidates = [StagePropHit.ball, .hoop, .block, .mirror, .cushion]
        .filter { practice[$0] == least }
    var hash: UInt64 = 0xcbf29ce484222325
    for byte in fingerprint.utf8 {
        hash ^= UInt64(byte)
        hash = hash &* 0x100000001b3
    }
    hash ^= UInt64(bitPattern: Int64(tick / selfPlayCooldownTicks))
    return candidates[Int(hash % UInt64(candidates.count))]
}

/// The chip that asks for self-play. Off by default; the choice persists so
/// a child's duck keeps its habit across launches.
struct SelfPlayChip: View {
    @AppStorage("duck_self_play") private var on = false

    var body: some View {
        VStack(spacing: DuckSpace.xxs) {
            Circle()
                .fill(on ? Color.duckAction : Color.duckBrass)
                .frame(width: 20, height: 20)
                .overlay(
                    Circle()
                        .fill(Color.black.opacity(0.35))
                        .frame(width: 7, height: 7)
                )
            Text(on ? Copy.selfPlayOn : Copy.selfPlay)
                .font(.duckCaption)
                .foregroundStyle(.white.opacity(0.7))
                .lineLimit(1)
        }
        .padding(DuckSpace.xs)
        .contentShape(Rectangle())
        .onTapGesture {
            on.toggle()
            DuckHaptics.selection()
        }
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("stage-self-play")
        .accessibilityLabel(Copy.selfPlay)
        .accessibilityValue(on ? "on" : "off")
        // Deliberately NOT a button trait: the first screen's seven-control
        // budget is the shelf/wall set, and the switch is scene like the
        // props. A screen reader toggles it through the stage's named action
        // (the same split Android uses).
    }
}

enum PropKind {
    case ball, hoop, block, mirror, cushion
}
