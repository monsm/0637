import XCTest
@testable import Duck

final class ModelGuardTests: XCTestCase {
    private let facts = #"{"tick":42,"care":{"hunger":0.2},"metres":3.5}"#

    func testATruthfulShortAnswerPasses() {
        XCTAssertEqual(
            ModelGuard.check("  The duck walked 3.5 metres.  ", facts: facts),
            "The duck walked 3.5 metres."
        )
    }

    func testAnInventedNumberIsRejected() {
        XCTAssertNil(ModelGuard.check("It walked 9 metres.", facts: facts))
    }

    func testAURLIsRejected() {
        XCTAssertNil(ModelGuard.check("See https://example.test", facts: facts))
    }

    func testANumberInsideAnotherNumberIsRejected() {
        XCTAssertNil(ModelGuard.check("you did 3 tricks", facts: #"{"bond":0.3,"battery":73}"#))
    }

    func testAnExactValuePassesWithADifferentTrailingZero() {
        XCTAssertEqual(ModelGuard.check("73%", facts: #"{"battery":73}"#), "73%")
    }

    func testEmptyOrRunawayIsRejected() {
        XCTAssertNil(ModelGuard.check("   ", facts: facts))
        XCTAssertNil(ModelGuard.check(String(repeating: "x", count: ModelGuard.maxChars + 1), facts: facts))
    }
}
