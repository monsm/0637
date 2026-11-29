import XCTest
@testable import Duck

/// The feed gate: only a real rise in the core's life.fed counter credits a
/// meal. A refusal (no rise before the timeout), a restore (counter falls) or
/// a first read with no baseline credits nothing.
final class FeedGateTests: XCTestCase {
    private let t0 = Date(timeIntervalSince1970: 1_000)

    func testIdleGateNeverCredits() {
        var gate = FeedGate()
        XCTAssertEqual(gate.poll(fedNow: 9, now: t0), .idle)
        XCTAssertFalse(gate.isArmed)
    }

    func testARiseCreditsExactlyOnce() {
        var gate = FeedGate()
        gate.arm(fedNow: 4, now: t0)
        XCTAssertEqual(gate.poll(fedNow: 4, now: t0.addingTimeInterval(1)), .waiting)
        XCTAssertTrue(gate.isArmed)
        XCTAssertEqual(gate.poll(fedNow: 5, now: t0.addingTimeInterval(2)), .credited)
        XCTAssertFalse(gate.isArmed)
        XCTAssertEqual(gate.poll(fedNow: 5, now: t0.addingTimeInterval(3)), .idle)
    }

    func testAFeedThatNeverLandsIsRefusedAfterTheTimeout() {
        var gate = FeedGate()
        gate.arm(fedNow: 4, now: t0)
        XCTAssertEqual(gate.poll(fedNow: 4, now: t0.addingTimeInterval(5)), .waiting)
        XCTAssertEqual(gate.poll(fedNow: 4, now: t0.addingTimeInterval(7)), .refused)
        XCTAssertFalse(gate.isArmed)
    }

    func testACounterThatFallsIsARestoreNotAMeal() {
        var gate = FeedGate()
        gate.arm(fedNow: 7, now: t0)
        XCTAssertEqual(gate.poll(fedNow: 2, now: t0.addingTimeInterval(1)), .refused)
        XCTAssertFalse(gate.isArmed)
    }

    func testAnEarlyTapEstablishesTheBaselineWithoutCrediting() {
        var gate = FeedGate()
        gate.arm(fedNow: nil, now: t0)
        XCTAssertEqual(gate.poll(fedNow: 3, now: t0.addingTimeInterval(0.1)), .waiting)
        XCTAssertEqual(gate.armedFed, 3)
        XCTAssertEqual(gate.poll(fedNow: 4, now: t0.addingTimeInterval(1)), .credited)
    }

    func testArmWithAKnownBaselineKeepsIt() {
        var gate = FeedGate()
        gate.arm(fedNow: 11, now: t0)
        XCTAssertTrue(gate.isArmed)
        XCTAssertEqual(gate.armedFed, 11)
    }
}
