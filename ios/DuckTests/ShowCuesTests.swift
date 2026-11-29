import XCTest
@testable import Duck

/// The one-duck show: a long idle earns one three-beat routine, and every
/// beat is a verb the duck already has.
final class ShowCuesTests: XCTestCase {
    func testTheShowHoldsUntilTheLongIdle() {
        XCTAssertFalse(showDue(idleS: 239.9, enabled: true, done: false))
    }

    func testALongIdleEarnsOneShow() {
        XCTAssertTrue(showDue(idleS: 240, enabled: true, done: false))
        XCTAssertFalse(showDue(idleS: 300, enabled: true, done: true), "a second show needs a new long idle")
    }

    func testTheSwitchMustBeOn() {
        XCTAssertFalse(showDue(idleS: 300, enabled: false, done: false))
    }

    func testTheBeatsAreTheDucksOwnStandingVerbs() {
        XCTAssertEqual(showBeats, ["roulade", "curious", "kick_left"])
    }

    func testThePracticePicksTheLeastUsedOtherSkill() {
        let counts = [
            "roulade": 4, "curious": 2, "kick_left": 5,
            "sit": 3, "ground_pick": 1,
        ]
        XCTAssertEqual(practiceSkill(counts), "ground_pick")
    }

    func testThePracticeSkipsShowBeatsAndTiesByName() {
        XCTAssertNil(practiceSkill(["roulade": 1]))
        XCTAssertEqual(practiceSkill(["peck": 2, "coo": 2]), "coo")
    }

    func testAnEmptyBookHasNoPractice() {
        XCTAssertNil(practiceSkill([:]))
    }

    func testTheBellAnswersTheDucksRealState() {
        XCTAssertEqual(bellAnswer(asleep: true, hunger: 0.99, mood: 0.9, emotion: "excited"), "coo")
        XCTAssertEqual(bellAnswer(asleep: false, hunger: 0.8, mood: 0.9, emotion: ""), "inquire")
        XCTAssertEqual(bellAnswer(asleep: false, hunger: 0.2, mood: -0.5, emotion: ""), "coo")
        XCTAssertEqual(bellAnswer(asleep: false, hunger: 0.2, mood: 0.7, emotion: ""), "chirp")
        XCTAssertEqual(bellAnswer(asleep: false, hunger: 0.2, mood: 0, emotion: "curious"), "peck")
        XCTAssertEqual(bellAnswer(asleep: false, hunger: 0.2, mood: 0, emotion: ""), "chirp")
    }
}
