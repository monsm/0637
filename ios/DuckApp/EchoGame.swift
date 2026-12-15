import SwiftUI

/// A turn-taking memory game with the duck's own voice.
///
/// The duck sings a short sequence of its synth sounds (queue_sound tags),
/// the child answers by tapping the same pads in the same order. Each cleared
/// round adds one sound, up to five. Every note is the duck's real voice —
/// the same PCM a quack plays — and a win lets it celebrate with its own
/// excited mood. Nothing here is scored or timed; it is play, not a test.
struct EchoGame: View {
    @ObservedObject var controller: DuckController

    private static let pads = ["chirp", "coo", "peck", "inquire"]
    private static let topRounds = 5

    private enum Phase { case idle, singing, listening, won, lost }

    @State private var phase: Phase = .idle
    @State private var sequence: [String] = []
    @State private var answer = 0
    /// The song this card is currently playing. Starting again or leaving
    /// the page must end it: two songs at once would overlap, and the shorter
    /// one would reopen the floor while the other is still sounding.
    @State private var singTask: Task<Void, Never>?

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack {
                Text(Copy.echoTitle)
                    .font(.duckLabel.weight(.semibold))
                    .foregroundStyle(.white)
                Spacer(minLength: DuckSpace.sm)
                Text(statusWord)
                    .font(.duckCaption)
                    .foregroundStyle(.white.opacity(0.6))
                    .accessibilityIdentifier("echo-status")
                if let best = GameBook.best("echo") {
                    Text(Copy.echoBest(best))
                        .font(.duckMicro)
                        .foregroundStyle(.white.opacity(0.55))
                        .accessibilityIdentifier("echo-best")
                }
            }
            DuckAdaptiveRow(spacing: DuckSpace.sm) {
                ForEach(Self.pads, id: \.self) { tag in
                    Button {
                        tap(tag)
                    } label: {
                        Text(Copy.echoSound(tag))
                            .font(.duckBody.weight(.semibold))
                            .frame(maxWidth: .infinity, minHeight: 48)
                    }
                    .buttonStyle(DuckPressStyle())
                    .disabled(phase != .listening)
                    .accessibilityIdentifier("echo-pad-\(tag)")
                }
            }
            Button(sequence.isEmpty ? Copy.echoStart : Copy.echoAgain) {
                start()
            }
            // While the duck is singing the floor is its own: a second press
            // would start a second song over the first.
            .disabled(phase == .singing)
            .font(.duckLabel.weight(.semibold))
            .frame(maxWidth: .infinity, minHeight: 48)
            .buttonStyle(.bordered)
            .accessibilityIdentifier("echo-start")
        }
        .onDisappear {
            // Closing Play more silences the card: its song belongs to it.
            singTask?.cancel()
        }
    }

    private var statusWord: String {
        switch phase {
        case .idle: return Copy.echoStart
        case .singing: return "…"
        case .listening: return Copy.echoRound(sequence.count)
        case .won: return Copy.echoWon
        case .lost: return Copy.echoAgain
        }
    }

    private func start() {
        sequence = [Self.pads.randomElement() ?? "chirp"]
        answer = 0
        sing()
    }

    /// Play the whole sequence, then open the floor. The gap is the duck's
    /// own phrasing, not a metronome.
    private func sing() {
        singTask?.cancel()
        phase = .singing
        let current = sequence
        singTask = Task { @MainActor in
            for tag in current {
                guard !Task.isCancelled else { return }
                play(tag)
                do { try await Task.sleep(nanoseconds: 550_000_000) } catch { return }
            }
            // The floor opens only for the song that just ended: a replaced
            // song must not reopen an answer the child is already giving.
            guard !Task.isCancelled else { return }
            answer = 0
            phase = .listening
            // A screen reader must know whose turn it is: the same word the
            // pill shows, posted as an announcement.
            UIAccessibility.post(notification: .announcement, argument: Copy.echoRound(current.count))
        }
    }

    private func tap(_ tag: String) {
        guard phase == .listening, answer < sequence.count else { return }
        play(tag)
        if tag == sequence[answer] {
            answer += 1
            guard answer == sequence.count else { return }
            if sequence.count >= Self.topRounds {
                phase = .won
                DuckHaptics.success()
                UIAccessibility.post(notification: .announcement, argument: Copy.echoWon)
                controller.trigger("excited")
                // A real win is the only thing that raises the best; a
                // replay that gets stuck lower never lowers it.
                GameBook.recordBest("echo", sequence.count)
            } else {
                sequence.append(Self.pads.randomElement() ?? "chirp")
                sing()
            }
        } else {
            phase = .lost
            DuckHaptics.error()
            UIAccessibility.post(notification: .announcement, argument: Copy.echoAgain)
            play("alarm")
        }
    }

    private func play(_ tag: String) {
        if let core = controller.core {
            controller.voice.play(core: core, tag: tag)
        }
    }
}
