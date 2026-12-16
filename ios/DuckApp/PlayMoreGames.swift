import SwiftUI

/// The five small games (2026-11-25), inline on Play more like Echo and RPS.
///
/// Each one only asks the duck for verbs it actually has and reads only the
/// fields /state actually publishes: the kicks, the 13 official moods, the
/// today-vs-day_started deltas, and the room-sound classifier's events. No
/// game tallies a score the duck did not earn — the counters are the vet
/// book's own.

/// The 13 official robotd moods the core loads.
private let officialMoods = [
    "angry", "curious", "defiant", "devastated", "excited", "impatient",
    "laugh", "mmh", "mock", "no", "sad", "yes", "yes_fast",
]

/// Each mood's official timeline length, from upstream's keyframes.
private func moodDurationMs(_ name: String) -> Int {
    switch name {
    case "angry": return 2500
    case "curious": return 2900
    case "defiant": return 2100
    case "devastated": return 8500
    case "excited": return 3300
    case "impatient": return 2500
    case "laugh": return 2900
    case "mmh": return 1900
    case "mock": return 2500
    case "no": return 1700
    case "sad": return 7500
    case "yes": return 1400
    case "yes_fast": return 1400
    default: return 2500
    }
}

private func duckState() async -> [String: Any]? {
    guard let url = URL(string: "http://127.0.0.1:8765/state") else { return nil }
    var request = URLRequest(url: url)
    request.timeoutInterval = 2
    guard let (data, response) = try? await URLSession.shared.data(for: request),
          // A 503 with an empty body parses as an empty dictionary, which
          // is not a duck: the caller would read zeros and answer a fact
          // the core never published. Only 2xx carries a state worth
          // parsing.
          let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode),
          let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
    else { return nil }
    return json
}

private func duckEmotionPlaying() async -> Bool {
    (await duckState())?["emotion"] as? [String: Any] != nil
}

private func moodSeed(_ fingerprint: String, _ round: Int) -> UInt64 {
    var hash: UInt64 = 0xcbf29ce484222325
    for byte in fingerprint.utf8 {
        hash ^= UInt64(byte)
        hash = hash &* 0x100000001b3
    }
    return hash ^ UInt64(bitPattern: Int64(round &* 2_654_435_761))
}

private struct GameChip: View {
    let title: String
    let identifier: String
    var enabled = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.duckBody.weight(.semibold))
                .frame(maxWidth: .infinity, minHeight: 48)
        }
        .buttonStyle(DuckPressStyle())
        .disabled(!enabled)
        .opacity(enabled ? 1 : 0.4)
        .accessibilityIdentifier(identifier)
    }
}

/// The today-quest a game's real actions move, if any. The ids are the
/// core's own blueprint ids (`quests.rs` BLUEPRINTS); a game whose play does
/// not move one of those counters names nothing.
func gameQuestID(_ game: String) -> String? {
    switch game {
    case "kick-rally": return "skills"
    case "mood-charade": return "moods"
    case "sound-simon": return "clap"
    case "red-light": return "walk"
    default: return nil
    }
}

/// The one-line note a game card shows from the real board: the quest's own
/// title and done flag, straight from /state.quests. No board entry → no
/// note. Pure, so both ends can test it against a canned board.
func gameQuestNote(_ quests: [DuckController.QuestCard], game: String) -> String {
    guard let id = gameQuestID(game),
          let quest = quests.first(where: { $0.id == id }) else { return "" }
    return (quest.done ? Copy.questNoteDonePrefix : Copy.questNotePrefix) + quest.title
}

/// 左右开弓: alternate feet on the count; each correct tap is a real kick.
struct KickRally: View {
    @ObservedObject var controller: DuckController
    @State private var step = 0
    @State private var notice = ""
    /// The kick this round is still asking the core for. A reset has to drop
    /// it: a kick that takes a moment may land in the NEXT round.
    @State private var kickTask: Task<Void, Never>?

    private var leftTurn: Bool { step % 2 == 0 }
    private var status: String {
        step >= 6 ? Copy.rallyDone
            : Copy.rallyStep(step + 1) + " · " + (leftTurn ? Copy.rallyLeftTurn : Copy.rallyRightTurn)
    }

    private func tap(left: Bool) {
        guard left == leftTurn, step < 6 else {
            notice = Copy.rallyWrong
            return
        }
        // The child's foot is right; the kick itself may wait for the body to
        // be free. The round moves on, and the kick is asked for until taken —
        // a refusal is the duck finishing its last move, not a wrong foot.
        notice = ""
        step += 1
        let verb = left ? "kick_left" : "kick_right"
        let last = step >= 6
        kickTask?.cancel()
        kickTask = Task { @MainActor in
            guard !Task.isCancelled else { return }
            guard await kickWhenFree(verb) else {
                // The turn was right; the body never kicked. Say so instead
                // of letting the round look performed.
                if !Task.isCancelled { notice = Copy.gameMissed }
                return
            }
            if last, !Task.isCancelled { await controller.startWhenFree("excited") }
        }
    }

    /// The same "ask until the body takes it" retry as the controller's, but
    /// one this card can stop: its own sleep throws on cancel instead of
    /// swallowing it, so a reset ends the round instead of bursting through
    /// the remaining tries and landing the old kick in the next one.
    ///
    /// Main-actor bound like the controller's own retry: the core is ticked
    /// on the main thread and is not thread-safe.
    @MainActor
    private func kickWhenFree(_ verb: String) async -> Bool {
        for _ in 0..<24 {
            if Task.isCancelled { return false }
            if controller.trySilently(verb) { return true }
            do { try await Task.sleep(nanoseconds: 250 * 1_000_000) } catch { return false }
        }
        return false
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.rallyTitle).font(.duckLabel.weight(.semibold)).foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(notice.isEmpty ? status : notice)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.6))
                    .accessibilityIdentifier("rally-status")
            }
            let questNote = gameQuestNote(controller.quests, game: "kick-rally")
            if !questNote.isEmpty {
                Text(questNote)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.55))
                    .accessibilityIdentifier("quest-note-kick-rally")
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                GameChip(title: Copy.rallyLeftTurn, identifier: "rally-left",
                         enabled: step < 6) { tap(left: true) }
                GameChip(title: Copy.rallyRightTurn, identifier: "rally-right",
                         enabled: step < 6) { tap(left: false) }
            }
            GameChip(title: Copy.rallyGo, identifier: "rally-start") {
                // A reset ends the kick this round is still asking for, or a
                // late one from the last round would land in the new one.
                kickTask?.cancel()
                kickTask = nil
                step = 0
                notice = ""
            }
        }
        .onDisappear {
            // A kick asked for by a card that is gone is nobody's.
            kickTask?.cancel()
            kickTask = nil
        }
    }
}

/// 情绪哑剧: the duck performs a real mood; the child names it.
struct MoodCharade: View {
    @ObservedObject var controller: DuckController
    @State private var answer = ""
    @State private var choices: [String] = []
    @State private var phase = 0 // 0 idle, 1 performing, 2 guessing, 3 answered
    @State private var outcome = ""
    @State private var round = 0
    /// The mood this round is still asking the core to perform. A new round
    /// or a closed sheet must end the wait: the mood belongs to its card.
    @State private var performTask: Task<Void, Never>?
    /// The verdict nod, so a closed sheet ends it too.
    @State private var verdictTask: Task<Void, Never>?

    private var status: String {
        switch phase {
        case 1: return "…"
        case 2: return Copy.charadesPrompt
        default: return outcome
        }
    }

    private func start() {
        round += 1
        let seed = moodSeed(controller.fingerprint, round)
        let index = Int(seed % UInt64(officialMoods.count))
        answer = officialMoods[index]
        let others = officialMoods.filter { $0 != answer }.shuffled()
        choices = (Array(others.prefix(3)) + [answer]).shuffled()
        outcome = ""
        phase = 1
        performTask?.cancel()
        // A duck still finishing its last move is not a wrong guess: wait
        // for a free body instead of reporting Copy.charadesWrong, which
        // would be a lie about the child. The round opens only when the
        // core really took the mood; if it never does, the round stays
        // closed rather than claiming an answer that was never given.
        performTask = Task { @MainActor in
            var started = false
            for _ in 0..<24 {
                if Task.isCancelled { return }
                // A refused try must not leave a step in an open recording.
                if controller.trySilently(answer) { started = true; break }
                do { try await Task.sleep(nanoseconds: 250 * 1_000_000) } catch { return }
            }
            guard started else {
                phase = 0
                return
            }
            // The guess opens when the mood's own timeline ends; the
            // published durations are the honest clock (polling /state can
            // lag under load and leave the chips disabled after the player
            // already saw idle).
            do { try await Task.sleep(nanoseconds: UInt64(moodDurationMs(answer) + 300) * 1_000_000) }
            catch { return }
            guard !Task.isCancelled else { return }
            phase = 2
        }
    }

    private func guess(_ mood: String) {
        guard phase == 2 else { return }
        let right = mood == answer
        outcome = right ? Copy.charadesRight : Copy.charadesWrong
        phase = 3
        // The nod is the duck's own verdict and a busy body may refuse it for
        // a moment; ask again until it really plays.
        let verdict = right ? "yes" : "no"
        verdictTask?.cancel()
        verdictTask = Task { @MainActor in await controller.startWhenFree(verdict) }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.charadesTitle).font(.duckLabel.weight(.semibold)).foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(status)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.6))
                    .accessibilityIdentifier("charade-status")
            }
            let questNote = gameQuestNote(controller.quests, game: "mood-charade")
            if !questNote.isEmpty {
                Text(questNote)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.55))
                    .accessibilityIdentifier("quest-note-mood-charade")
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                ForEach(Array(choices.prefix(2)), id: \.self) { mood in
                    GameChip(title: SkillLabel.of(mood), identifier: "charade-\(mood)",
                             enabled: phase == 2) { guess(mood) }
                }
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                ForEach(Array(choices.dropFirst(2)), id: \.self) { mood in
                    GameChip(title: SkillLabel.of(mood), identifier: "charade-\(mood)",
                             enabled: phase == 2) { guess(mood) }
                }
            }
            GameChip(
                title: Copy.charadeGo,
                identifier: "charade-start",
                enabled: phase == 0 || phase == 3
            ) { start() }
        }
        .onDisappear {
            // The mood and the nod a closed card is still asking for are
            // nobody's.
            performTask?.cancel()
            performTask = nil
            verdictTask?.cancel()
            verdictTask = nil
        }
    }
}

/// 表情木头人: the duck calls the round with its own timelines.
struct MoodFreeze: View {
    @ObservedObject var controller: DuckController
    @State private var playing = false
    @State private var banner = ""
    /// The round this card is calling. Closing the sheet ends it: a mood
    /// asked for by a card that is gone would move the duck with nothing on
    /// screen to explain it.
    @State private var roundTask: Task<Void, Never>?

    private let sequence = ["excited", "angry", "excited", "yes"]

    private func start() {
        guard !playing else { return }
        playing = true
        roundTask?.cancel()
        roundTask = Task { @MainActor in
            // The round clock is each mood's own timeline length (excited
            // 3.3 s, angry 2.5 s, yes 1.7 s) plus a breath. Polling /state
            // would let a slow fetch skip a mood and let other games'
            // emotions bleed in; the published durations are the honest
            // schedule.
            for mood in sequence {
                if Task.isCancelled { return }
                banner = mood == "excited" ? Copy.freezeMove : Copy.freezeStop
                // Each mood really plays before its clock runs: the banner
                // must not call a round the duck never performed.
                guard await moodWhenFree(mood) else {
                    if Task.isCancelled { return }
                    banner = Copy.gameMissed
                    do { try await Task.sleep(nanoseconds: 800 * 1_000_000) } catch { return }
                    continue
                }
                let ms: UInt64 = mood == "excited" ? 3600 : (mood == "angry" ? 2800 : 2000)
                do { try await Task.sleep(nanoseconds: ms * 1_000_000) } catch { return }
            }
            banner = Copy.freezeDone
            playing = false
        }
    }

    /// Ask for the mood until the core takes it, stopping (not bursting
    /// through the rest of the tries) when the card goes away; main-actor
    /// bound for the same reason the controller's own retry is.
    @MainActor
    private func moodWhenFree(_ mood: String) async -> Bool {
        for _ in 0..<24 {
            if Task.isCancelled { return false }
            if controller.trySilently(mood) { return true }
            do { try await Task.sleep(nanoseconds: 250 * 1_000_000) } catch { return false }
        }
        return false
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.freezeTitle).font(.duckLabel.weight(.semibold)).foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(banner)
                    .font(.duckCaption.weight(.semibold))
                    .foregroundStyle(.white.opacity(0.75))
                    .accessibilityIdentifier("freeze-banner")
            }
            GameChip(title: Copy.freezeGo, identifier: "freeze-start", enabled: !playing) {
                start()
            }
        }
        .onDisappear {
            // Leaving the page ends the round it was calling; the duck may
            // finish the mood already taken, but no new one is asked for.
            roundTask?.cancel()
            roundTask = nil
        }
    }
}

/// 它今天有没有: the duck answers from its own day facts, with the number.
struct DidItHappenToday: View {
    @ObservedObject var controller: DuckController
    @State private var fact = ""

    private func ask(field: String) {
        Task { @MainActor in
            // The fact is the answer; the duck's nod is a bonus. The answer
            // goes on the screen as soon as the record is read: a duck that is
            // busy with a move must not hide what the card already knows, and
            // a card that cannot reach the duck says so instead of staying
            // blank. The read is retried: one lost request must not read as
            // a duck without a day.
            var life: [String: Any]? = nil
            for _ in 0..<3 {
                if let json = await duckState(),
                   let parsed = json["life"] as? [String: Any] {
                    life = parsed
                    break
                }
                do {
                    try await Task.sleep(nanoseconds: 300 * 1_000_000)
                } catch { return }
            }
            guard let life else {
                fact = Copy.todayNoAnswer
                return
            }
            let started = life["day_started"] as? [String: Any]
            let today = life[field] as? Double ?? 0
            let base = started?[field] as? Double ?? 0
            let delta = max(today - base, 0)
            // The verdict must match the number the child reads: a delta
            // that rounds to 0.0 m would otherwise answer "yes" beside
            // "今天走了 0.0 米".
            let shown = field == "metres" ? (delta * 10).rounded() / 10 : delta.rounded()
            let yes = shown > 0
            let word = yes ? Copy.todayYes : Copy.todayNo
            fact = word + " · " +
                (field == "metres" ? Copy.todayMetres(delta) : Copy.todayCount(Int(delta)))
            // The duck nods after the answer is on the screen: the body may
            // be busy with a move of its own, and the fact does not wait for
            // it.
            await controller.startWhenFree(yes ? "yes" : "no")
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.todayTitle).font(.duckLabel.weight(.semibold)).foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(fact)
                    .font(.duckCaption)
                    .foregroundStyle(Color.duckBrass)
                    .accessibilityIdentifier("today-fact")
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                GameChip(title: Copy.todayWalk, identifier: "today-walk") { ask(field: "metres") }
                GameChip(title: Copy.todayPets, identifier: "today-pets") { ask(field: "pets") }
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                GameChip(title: Copy.todayFalls, identifier: "today-falls") { ask(field: "falls") }
                GameChip(title: Copy.todayFed, identifier: "today-fed") { ask(field: "fed") }
            }
        }
    }
}

/// 声音指挥官: the room answers with a clap or a whistle; the duck reacts.
struct SoundSimon: View {
    @ObservedObject var controller: DuckController
    @State private var status = ""
    @State private var listening = false
    /// The listen window this card is polling. Closing the sheet ends it:
    /// a card that is gone has no floor to open.
    @State private var listenTask: Task<Void, Never>?

    private func listen(kind: String) {
        guard !listening else { return }
        // The duck can only hear the room through its microphone, and that
        // one is off by default. Saying so is the difference between a game
        // that explains itself and one that waits in silence for a clap
        // nothing can hear.
        guard controller.micEnabled else {
            status = Copy.soundNeedMic
            return
        }
        listening = true
        status = kind == "clap" ? Copy.soundPromptLaugh : Copy.soundPromptCurious
        listenTask?.cancel()
        listenTask = Task { @MainActor in
            let start = (await duckState())?["tick"] as? Int ?? 0
            var heard = false
            let deadline = Date().addingTimeInterval(25)
            while Date() < deadline {
                do { try await Task.sleep(nanoseconds: 300_000_000) } catch { return }
                if Task.isCancelled { return }
                guard let json = await duckState(),
                      let event = json["sound_event"] as? [String: Any] else { continue }
                if (event["kind"] as? String) == kind,
                   (event["tick"] as? Int ?? 0) > start {
                    heard = true
                    break
                }
            }
            guard !Task.isCancelled else { return }
            status = heard ? Copy.soundHeard : Copy.soundMissed
            listening = false
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.soundTitle).font(.duckLabel.weight(.semibold)).foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(status)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.6))
                    .accessibilityIdentifier("soundgame-status")
            }
            let questNote = gameQuestNote(controller.quests, game: "sound-simon")
            if !questNote.isEmpty {
                Text(questNote)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.55))
                    .accessibilityIdentifier("quest-note-sound-simon")
            }
            if !controller.micEnabled {
                GameChip(title: Copy.soundMicOn, identifier: "sound-mic-on") {
                    controller.setMicEnabled(true)
                    status = Copy.soundNeedMic
                }
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                GameChip(title: Copy.soundPromptLaugh, identifier: "sound-clap",
                         enabled: !listening) { listen(kind: "clap") }
                GameChip(title: Copy.soundPromptCurious, identifier: "sound-whistle",
                         enabled: !listening) { listen(kind: "whistle") }
            }
        }
        .onDisappear {
            // Closing the sheet ends the listen window: the poll belongs to
            // this card, and nobody is on screen to hear its verdict.
            listenTask?.cancel()
            listenTask = nil
        }
    }
}

/// 反向指令: the prompt names a mood; the child must perform its opposite.
/// Emotions always start fresh (no idempotent already-in-state answer like
/// sit/stand), so every correct press is a real mood with a real counter.
struct ReverseCommand: View {
    @ObservedObject var controller: DuckController
    private let pairs: [(String, String)] = [
        ("laugh", "sad"), ("sad", "laugh"), ("excited", "curious"), ("curious", "excited"),
    ]
    private let faces = ["laugh", "sad", "excited", "curious"]
    @State private var round = 0
    @State private var notice = ""
    /// The last requested mood never reached the body: the round finished,
    /// but the duck did not perform it, and the status says so.
    @State private var missed = false

    private var answer: String { pairs[round % pairs.count].1 }
    private var prompt: String { pairs[round % pairs.count].0 }

    private func press(_ mood: String) {
        guard round < 4 else { return }
        guard mood == answer else {
            notice = Copy.reverseWrong
            return
        }
        // The right mood may wait for the body to be free; the round still
        // moves on and the mood is asked for until taken.
        notice = ""
        round += 1
        missed = false
        Task { @MainActor in
            if !(await controller.startWhenFree(mood)) { missed = true }
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.reverseTitle).font(.duckLabel.weight(.semibold)).foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(notice.isEmpty
                     ? (round >= 4 ? (missed ? Copy.gameMissed : Copy.rallyDone)
                        : SkillLabel.of(prompt))
                     : notice)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.6))
                    .accessibilityIdentifier("reverse-status")
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                ForEach(Array(faces.prefix(2)), id: \.self) { mood in
                    GameChip(title: SkillLabel.of(mood), identifier: "reverse-\(mood)") { press(mood) }
                }
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                ForEach(Array(faces.dropFirst(2)), id: \.self) { mood in
                    GameChip(title: SkillLabel.of(mood), identifier: "reverse-\(mood)") { press(mood) }
                }
                GameChip(title: Copy.echoStart, identifier: "reverse-start") {
                    round = 0
                    notice = ""
                }
            }
        }
    }
}

/// 照我做: show one real pose at a time; the child makes the duck do it.
struct PostureMirror: View {
    @ObservedObject var controller: DuckController
    private let poses = ["sit", "stand", "ground_pick", "roulade"]
    @State private var round = 0
    @State private var notice = ""
    /// The last requested pose never reached the body.
    @State private var missed = false

    private func press(_ name: String) {
        guard round < poses.count else { return }
        guard name == poses[round] else {
            notice = Copy.reverseWrong
            return
        }
        // The right pose may wait for the body to settle; the round moves on
        // and the pose is asked for until the core takes it.
        notice = ""
        round += 1
        missed = false
        Task { @MainActor in
            let landed: Bool
            if name == "ground_pick" {
                landed = await controller.pickWhenFree()
            } else {
                landed = await controller.startWhenFree(name)
            }
            if !landed { missed = true }
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.postureTitle).font(.duckLabel.weight(.semibold)).foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(notice.isEmpty
                     ? (round >= poses.count
                        ? (missed ? Copy.gameMissed : Copy.rallyDone)
                        : Copy.posturePrompt + " · " + SkillLabel.of(poses[round]))
                     : notice)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.6))
                    .accessibilityIdentifier("posture-status")
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                GameChip(title: SkillLabel.of("sit"), identifier: "posture-sit") { press("sit") }
                GameChip(title: SkillLabel.of("stand"), identifier: "posture-stand") { press("stand") }
                GameChip(title: SkillLabel.of("ground_pick"), identifier: "posture-pick") {
                    press("ground_pick")
                }
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                GameChip(title: SkillLabel.of("roulade"), identifier: "posture-roll") { press("roulade") }
                GameChip(title: Copy.echoStart, identifier: "posture-start") {
                    round = 0
                    notice = ""
                }
            }
        }
    }
}

/// 红灯停绿灯行: green keeps a real forward command going; red stops dead.
struct RedLightGreenLight: View {
    @ObservedObject var controller: DuckController
    @State private var green = false

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.lightTitle).font(.duckLabel.weight(.semibold)).foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(green ? Copy.lightGreen : Copy.lightRed)
                    .font(.duckCaption)
                    .foregroundStyle(green ? Color.duckGood : .white.opacity(0.7))
                    .accessibilityIdentifier("light-status")
            }
            let questNote = gameQuestNote(controller.quests, game: "red-light")
            if !questNote.isEmpty {
                Text(questNote)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.55))
                    .accessibilityIdentifier("quest-note-red-light")
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                GameChip(title: Copy.lightGreen, identifier: "light-green") {
                    green = true
                    drive()
                }
                GameChip(title: Copy.lightRed, identifier: "light-red") {
                    green = false
                    controller.joystick = .zero
                }
            }
        }
        .onChange(of: green) { _, on in
            if on { drive() } else { controller.joystick = .zero }
        }
        .onDisappear {
            // Closing the sheet while the light is green must stop the walk:
            // the drive loop lives with this card, and a green light left
            // behind would keep pushing the stick with no one watching.
            green = false
            controller.joystick = .zero
        }
    }

    /// The real velocity channel, one tick at a time, while the light is green.
    private func drive() {
        Task { @MainActor in
            while green {
                controller.joystick = CGPoint(x: 0, y: 0.4)
                try? await Task.sleep(nanoseconds: 100_000_000)
            }
            controller.joystick = .zero
        }
    }
}

/// Fast-forward: the duck's own care clock at 60× for twenty seconds, then it
/// stops itself. The label says exactly that (a real minute is an hour of care,
/// not a day), and the card shows the real before → after of hunger and mood.
struct FastForwardDay: View {
    @ObservedObject var controller: DuckController
    @State private var fast = false
    @State private var baseline: (hunger: Double, mood: Double)?
    @State private var result = ""
    @State private var autoStop: Task<Void, Never>?

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.fastTitle).font(.duckLabel.weight(.semibold)).foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(fast ? Copy.fastOn : Copy.fastNote)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.6))
                    .accessibilityIdentifier("fast-status")
            }
            if !result.isEmpty {
                Text(result)
                    .font(.duckMicro)
                    .foregroundStyle(.white.opacity(0.65))
                    .accessibilityIdentifier("fast-result")
            }
            GameChip(title: fast ? Copy.fastOff : Copy.fastStart, identifier: "fast-toggle") {
                setFast(!fast)
            }
        }
        .onDisappear { stop() }
    }

    private func setFast(_ on: Bool) {
        autoStop?.cancel()
        autoStop = nil
        if on {
            baseline = (controller.careHunger, controller.careMood)
            result = ""
            fast = true
            controller.setCareTimeScale(60)
            autoStop = Task { @MainActor in
                try? await Task.sleep(nanoseconds: 20_000_000_000)
                guard !Task.isCancelled else { return }
                finish()
            }
        } else {
            finish()
        }
    }

    @MainActor
    private func finish() {
        guard fast else { return }
        fast = false
        controller.setCareTimeScale(1)
        autoStop = nil
        guard let baseline else { return }
        // The after-values are read at the stopping instant, not from the
        // last 1 Hz poll: a second of 60× care is a real minute of hunger.
        Task { @MainActor in
            let state = await duckState()
            let care = state?["care"] as? [String: Any]
            let hunger = care?["hunger"] as? Double ?? controller.careHunger
            let mood = care?["mood"] as? Double ?? controller.careMood
            result = Copy.fastResult(baseline.hunger, hunger, baseline.mood, mood)
        }
    }

    /// Leaving the page never leaves the care clock at 60×.
    private func stop() {
        autoStop?.cancel()
        autoStop = nil
        guard fast else { return }
        fast = false
        controller.setCareTimeScale(1)
    }
}

/// 找一找: the prompt names a body part; the touch is the real reaction.
struct FindIt: View {
    @ObservedObject var controller: DuckController
    private let parts = ["head", "belly", "feet"]
    @State private var round = 0
    @State private var notice = ""

    private func title(_ part: String) -> String {
        switch part {
        case "head": return Copy.findHead
        case "belly": return Copy.findBelly
        default: return Copy.findFeet
        }
    }

    private func press(_ part: String) {
        guard round < parts.count, part == parts[round] else {
            notice = Copy.reverseWrong
            return
        }
        notice = ""
        round += 1
        switch part {
        case "head": Task { @MainActor in await controller.startWhenFree("curious") }
        case "belly": controller.pet()
        default: Task { @MainActor in await controller.startWhenFree("kick_left") }
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.findTitle).font(.duckLabel.weight(.semibold)).foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(notice.isEmpty
                     ? (round >= parts.count ? Copy.rallyDone
                        : Copy.findPrompt + " · " + title(parts[round]))
                     : notice)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.6))
                    .accessibilityIdentifier("find-status")
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                ForEach(parts, id: \.self) { part in
                    GameChip(title: title(part), identifier: "find-\(part)") { press(part) }
                }
            }
            GameChip(title: Copy.echoStart, identifier: "find-start") {
                round = 0
                notice = ""
            }
        }
    }
}

/// 小账本: today's real deltas, read straight from the duck's own book.
struct LittleLedger: View {
    @ObservedObject var controller: DuckController
    @State private var lines: [String] = []

    private func read() {
        Task { @MainActor in
            guard let json = await duckState(),
                  let life = json["life"] as? [String: Any] else { return }
            let day = life["day_started"] as? [String: Any]
            func delta(_ name: String) -> Double {
                max((life[name] as? Double ?? 0) - (day?[name] as? Double ?? 0), 0)
            }
            var tricks = 0
            if let skills = life["skills"] as? [String: Any] {
                for key in skills.keys { tricks += skills[key] as? Int ?? 0 }
            }
            // `skills` is a lifetime map; the day baseline is the only honest
            // way to call part of it today's.
            tricks = max(tricks - (day?["skills_total"] as? Int ?? 0), 0)
            lines = [
                Copy.ledgerWalk + " " + Copy.todayMetres(delta("metres")),
                Copy.ledgerPets + " " + Copy.todayCount(Int(delta("pets"))),
                Copy.ledgerFalls + " " + Copy.todayCount(Int(delta("falls"))),
                Copy.ledgerFed + " " + Copy.todayCount(Int(delta("fed"))),
                Copy.ledgerSkills + " " + Copy.todayCount(tricks),
            ]
            await controller.startWhenFree("yes")
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.ledgerTitle).font(.duckLabel.weight(.semibold)).foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                GameChip(title: Copy.ledgerRefresh, identifier: "ledger-read") { read() }
            }
            ForEach(lines, id: \.self) { line in
                Text(line)
                    .font(.duckCaption)
                    .foregroundStyle(Color.duckBrass)
                    .accessibilityIdentifier("ledger-line")
            }
        }
    }
}

/// 传悄悄话: the duck whispers one of its voices; the child names it.
struct WhisperGame: View {
    @ObservedObject var controller: DuckController
    private let tags = ["chirp", "coo", "inquire", "peck"]
    @State private var target = ""
    @State private var phase = 0 // 0 idle, 1 guessing, 2 answered
    @State private var notice = ""

    private func listen() {
        let second = Int(Date().timeIntervalSince1970)
        target = tags[second % tags.count]
        notice = ""
        phase = 1
        controller.queueSound(target)
    }

    private func guess(_ tag: String) {
        guard phase == 1 else { return }
        let right = tag == target
        notice = right ? Copy.charadesRight : Copy.charadesWrong
        phase = 2
        // The verdict is a real yes or no: the duck nods or shakes its head
        // with it. A busy body refuses for a moment — a move finishing, or a
        // mood of its own still playing — and that refusal is not the child's
        // answer, so retry until the core really performs the verdict. The
        // retries go through the non-recording door: a refused try is not a
        // dance step. A mood of the duck's own can run for several seconds;
        // the verdict waits it out rather than being dropped.
        let verdict = right ? "yes" : "no"
        Task { @MainActor in await controller.startWhenFree(verdict, tries: 40) }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.whisperTitle).font(.duckLabel.weight(.semibold)).foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(phase == 1 ? Copy.whisperPrompt : (phase == 2 ? notice : ""))
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.6))
                    .accessibilityIdentifier("whisper-status")
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                ForEach(Array(tags.prefix(2)), id: \.self) { tag in
                    GameChip(title: Copy.echoSound(tag), identifier: "whisper-\(tag)",
                             enabled: phase == 1) { guess(tag) }
                }
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                ForEach(Array(tags.dropFirst(2)), id: \.self) { tag in
                    GameChip(title: Copy.echoSound(tag), identifier: "whisper-\(tag)",
                             enabled: phase == 1) { guess(tag) }
                }
                GameChip(title: phase == 0 ? Copy.whisperListen : Copy.whisperAgain,
                         identifier: "whisper-start") { listen() }
            }
        }
    }
}
