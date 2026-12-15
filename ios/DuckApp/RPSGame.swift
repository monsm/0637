import SwiftUI

/// Rock-paper-scissors, played with the duck's body.
///
/// The child throws; the duck answers with a real move — sit is the rock,
/// stand the paper, a kick the scissors. Its choice is drawn from the duck's
/// own provenance fingerprint (the same bytes its voice seed is derived
/// from) mixed with the round, so the same duck plays the same way on the
/// same round and two ducks differ: a personality, not a coin. The outcome
/// is spoken, felt and shown. The tally is this page's own, and only a round
/// the duck really performed counts: its best is kept, the session resets
/// when the page reopens.

/// One hand of the game, and the duck's own body for it. File-level so the
/// unit tests can check the table without a view: rock sits, paper stands,
/// scissors kicks, and each beats exactly one other.
enum RPSMove: String, CaseIterable {
    case rock, paper, scissors
    var word: String {
        switch self {
        case .rock: return Copy.rpsRock
        case .paper: return Copy.rpsPaper
        case .scissors: return Copy.rpsScissors
        }
    }
    /// The move this one beats.
    var beats: RPSMove {
        switch self {
        case .rock: return .scissors
        case .paper: return .rock
        case .scissors: return .paper
        }
    }
    /// The body the duck answers with — its own skills, no new verbs.
    var skill: String {
        switch self {
        case .rock: return "sit"
        case .paper: return "stand"
        case .scissors: return "kick_left"
        }
    }

    /// The duck's answer to `round`: its own fingerprint (the bytes its voice
    /// seed comes from) mixed with the round. A personality that repeats, not
    /// a fresh coin every throw. One function so the view and the tests read
    /// the same rule.
    static func duckAnswer(fingerprint: String, round: Int) -> RPSMove {
        var hash: UInt64 = 0xcbf29ce484222325
        for byte in fingerprint.utf8 {
            hash ^= UInt64(byte)
            hash = hash &* 0x100000001b3
        }
        hash ^= UInt64(round &* 2_654_435_761)
        return allCases[Int(hash % 3)]
    }

    /// The outcome of one throw, from the child's side. Pure: a refused or
    /// absent answer is the caller's to name, never this table's.
    func outcome(against theirs: RPSMove) -> Outcome {
        if theirs == self { return .draw }
        return beats == theirs ? .win : .lose
    }

    enum Outcome { case win, lose, draw }
}

struct RPSGame: View {
    @ObservedObject var controller: DuckController

    private typealias Move = RPSMove

    @State private var round = 0
    @State private var outcome = ""
    @State private var duckWord = ""
    // A throw is over when the duck has really answered it: a second tap
    // while the body is busy must not open a round of its own.
    @State private var busy = false
    // This page's own tally: the child's wins against the duck's. Session
    // only — a reopened page starts honest at zero, and only a round the
    // duck really performed is counted.
    @State private var youScore = 0
    @State private var duckScore = 0

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.rpsTitle)
                    .font(.duckLabel.weight(.semibold))
                    .foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(outcome.isEmpty ? Copy.echoStart : outcome)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.6))
                    .accessibilityIdentifier("rps-status")
                Text("\(Copy.rpsYou) \(youScore) · \(Copy.rpsDuck) \(duckScore)")
                    .font(.duckCaption.weight(.semibold))
                    .foregroundStyle(Color.duckBrass)
                    .accessibilityIdentifier("rps-score")
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                ForEach(Move.allCases, id: \.self) { move in
                    Button {
                        throwMove(move)
                    } label: {
                        Text(move.word)
                            .font(.duckBody.weight(.semibold))
                            .frame(maxWidth: .infinity, minHeight: 48)
                    }
                    .buttonStyle(DuckPressStyle())
                    .disabled(busy)
                    .accessibilityIdentifier("rps-\(move.rawValue)")
                }
            }
            if let best = GameBook.best("rps") {
                Text(Copy.rpsBest(best))
                    .font(.duckMicro)
                    .foregroundStyle(.white.opacity(0.55))
                    .accessibilityIdentifier("rps-best")
            }
            if !duckWord.isEmpty {
                Text(duckWord)
                    .font(.duckCaption)
                    .foregroundStyle(Color.duckBrass)
                    .accessibilityIdentifier("rps-duck")
            }
        }
    }

    private func throwMove(_ mine: Move) {
        guard !busy else { return }
        busy = true
        round += 1
        let theirs = Move.duckAnswer(fingerprint: controller.fingerprint, round: round)
        Task { @MainActor in
            // The card may only name a hand the duck really threw: a busy
            // body or a frozen clock refuses the verb, and a refusal is not
            // a move. Wait for a free body, as every other game does; only
            // the hand buttons wait with it, so a slow answer costs a throw,
            // not the board.
            guard await controller.startWhenFree(theirs.skill) else {
                busy = false
                outcome = Copy.gameMissed
                UIAccessibility.post(notification: .announcement, argument: outcome)
                return
            }
            duckWord = "\(Copy.rpsDuckThrew) \(theirs.word)"
            switch mine.outcome(against: theirs) {
            case .draw:
                outcome = Copy.rpsResult("draw")
                DuckHaptics.selection()
            case .win:
                outcome = Copy.rpsResult("win")
                youScore += 1
                DuckHaptics.success()
                controller.trigger("laugh")
                GameBook.recordBest("rps", youScore)
            case .lose:
                outcome = Copy.rpsResult("lose")
                duckScore += 1
                DuckHaptics.medium()
            }
            busy = false
            UIAccessibility.post(notification: .announcement, argument: outcome)
            DispatchQueue.main.asyncAfter(deadline: .now() + 4) {
                duckWord = ""
            }
        }
    }
}
