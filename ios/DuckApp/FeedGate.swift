import Foundation

/// What one /state poll says about an armed feed.
enum FeedPoll: Equatable {
    case idle
    case waiting
    case credited
    case refused
}

/// The truth gate for feeding: a tap only arms the gate, and the meal is
/// credited when the core's own `life.fed` counter rises afterwards.
///
/// This exists because the old shells recorded the meal (and a choreography
/// step) before POSTing /feed. The core refuses a peck from a sitting or busy
/// duck and leaves `life.fed` untouched, so the child was told about a meal
/// that never happened. The gate reads only the core's counter; a refusal, a
/// timeout or a restore credits nothing.
///
/// If the first poll has not happened yet the gate arms with no baseline and
/// the first poll only establishes it, so a tap before the first read can
/// still feed the duck but is never falsely credited.
struct FeedGate: Equatable {
    private(set) var armedFed: Int?
    private(set) var armedAt: Date?

    var isArmed: Bool { armedAt != nil }

    /// Arm one feed against the last known real counter. A nil baseline means
    /// the next poll establishes it without crediting anything.
    mutating func arm(fedNow: Int?, now: Date) {
        armedFed = fedNow
        armedAt = now
    }

    /// Poll the core's counter. A rise credits exactly once; a fall, or a
    /// timeout with no rise, clears the gate as refused. The gate is never
    /// left half-armed.
    mutating func poll(
        fedNow: Int,
        now: Date,
        timeout: TimeInterval = 6
    ) -> FeedPoll {
        guard let started = armedAt else { return .idle }
        guard let baseline = armedFed else {
            armedFed = fedNow
            return .waiting
        }
        if fedNow > baseline {
            armedFed = nil
            armedAt = nil
            return .credited
        }
        if fedNow < baseline || now.timeIntervalSince(started) >= timeout {
            armedFed = nil
            armedAt = nil
            return .refused
        }
        return .waiting
    }

    /// Establish the baseline on the first poll after an early tap.
    mutating func establish(fedNow: Int) {
        guard armedAt != nil, armedFed == nil else { return }
        armedFed = fedNow
    }

    mutating func cancel() {
        armedFed = nil
        armedAt = nil
    }
}
