import XCTest
@testable import Duck

/// The phone-side walk session. The core's own lifetime metres are exact
/// (an f64 that only rises); this accumulator exists only to turn the shell's
/// 1 Hz polls into "one walk" for the daily goal and the growth book.
///
/// The bug these pin: the accumulator used to be an Int that rounded every
/// poll's delta before adding it, while the baseline advanced by the full
/// unrounded value. A duck walking at its real pace (~0.15-0.4 m/s) moves
/// under half a metre per poll, so every delta rounded to zero, the session
/// never settled and `.walk` never advanced on iOS. Android's
/// `ProgressStore.settleWalk` accumulates a Double and rounds at settle; the
/// two shells must agree on that shape.
final class WalkSessionTests: XCTestCase {

    func testFirstReadOnlySetsTheBaseline() {
        var session = WalkSession()
        XCTAssertEqual(session.poll(12.5), 0, "a first read credits nothing")
        XCTAssertEqual(session.poll(12.5), 0, "still still: no walk to settle")
    }

    func testSubMetrePollsAccumulateInsteadOfRoundingAway() {
        var session = WalkSession()
        XCTAssertEqual(session.poll(10.0), 0)
        // Four slow polls of 0.3 m each: 1.2 m of real walking. Rounding
        // each delta would have credited 0 every time.
        XCTAssertEqual(session.poll(10.3), 0)
        XCTAssertEqual(session.poll(10.6), 0)
        XCTAssertEqual(session.poll(10.9), 0)
        XCTAssertEqual(session.poll(11.2), 0)
        // The first quiet poll settles the whole session, rounded once.
        XCTAssertEqual(session.poll(11.2), 1)
    }

    func testASessionLongerThanOneMetreSettlesInFull() {
        var session = WalkSession()
        XCTAssertEqual(session.poll(0.0), 0)
        XCTAssertEqual(session.poll(0.4), 0)
        XCTAssertEqual(session.poll(0.8), 0)
        XCTAssertEqual(session.poll(1.2), 0)
        XCTAssertEqual(session.poll(1.6), 0)
        XCTAssertEqual(session.poll(2.0), 0)
        XCTAssertEqual(session.poll(3.9), 0)
        XCTAssertEqual(session.poll(3.9), 4, "3.9 m of walking is four whole metres")
    }

    func testASettledSessionStartsFresh() {
        var session = WalkSession()
        XCTAssertEqual(session.poll(0.0), 0)
        XCTAssertEqual(session.poll(2.0), 0)
        XCTAssertEqual(session.poll(2.0), 2)
        // A second walk after the settle must not carry the first one's
        // metres: the next quiet poll with nothing new credits nothing.
        XCTAssertEqual(session.poll(2.0), 0)
        XCTAssertEqual(session.poll(2.5), 0)
        XCTAssertEqual(session.poll(2.5), 1)
    }

    func testAJitterBelowTheThresholdDoesNotOpenASession() {
        var session = WalkSession()
        XCTAssertEqual(session.poll(5.0), 0)
        // A 4 cm nudge is noise, not walking; it must not be banked.
        XCTAssertEqual(session.poll(5.04), 0)
        XCTAssertEqual(session.poll(5.04), 0)
    }
}
