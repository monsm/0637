import XCTest
@testable import Duck

/// Rock-paper-scissors: the table and the duck's answer are pure rules, and a
/// round only counts once the duck's body really took the verb. These tests
/// pin the table (so a hand cannot silently learn to beat two things) and the
/// duck's own determinism, which the card's honesty now depends on.
final class RPSGameTests: XCTestCase {
    func testEachHandBeatsExactlyOneAndLosesToTheOther() {
        for hand in RPSMove.allCases {
            let wins = RPSMove.allCases.filter { hand.outcome(against: $0) == .win }
            let losses = RPSMove.allCases.filter { hand.outcome(against: $0) == .lose }
            let draws = RPSMove.allCases.filter { hand.outcome(against: $0) == .draw }
            XCTAssertEqual(wins, [hand.beats], "\(hand) must beat exactly \(hand.beats)")
            XCTAssertEqual(losses.count, 1, "\(hand) must lose to exactly one hand")
            XCTAssertEqual(draws, [hand], "\(hand) draws only against itself")
        }
        XCTAssertEqual(RPSMove.rock.beats, .scissors)
        XCTAssertEqual(RPSMove.paper.beats, .rock)
        XCTAssertEqual(RPSMove.scissors.beats, .paper)
    }

    func testEveryHandAnswersWithTheDucksOwnBody() {
        XCTAssertEqual(RPSMove.rock.skill, "sit")
        XCTAssertEqual(RPSMove.paper.skill, "stand")
        XCTAssertEqual(RPSMove.scissors.skill, "kick_left")
    }

    func testTheSameDuckAnswersTheSameRoundTheSameWay() {
        let fingerprint = "duck-7c1e"
        for round in 1...40 {
            XCTAssertEqual(
                RPSMove.duckAnswer(fingerprint: fingerprint, round: round),
                RPSMove.duckAnswer(fingerprint: fingerprint, round: round)
            )
        }
    }

    func testTheFingerprintChangesThePlay() {
        // Two ducks should not answer every round alike; over many rounds the
        // two fingerprints must disagree at least once (a personality, not a
        // global coin).
        let one = (1...40).map { RPSMove.duckAnswer(fingerprint: "duck-a", round: $0) }
        let two = (1...40).map { RPSMove.duckAnswer(fingerprint: "duck-b", round: $0) }
        XCTAssertNotEqual(one, two)
    }

    func testTheRoundChangesTheAnswer() {
        // A duck that answered the same hand every round would make the game
        // unplayable; the mixed round must move the choice within 40 rounds.
        let answers = Set((1...40).map { RPSMove.duckAnswer(fingerprint: "duck-a", round: $0) })
        XCTAssertEqual(answers.count, 3, "the duck must not repeat one hand forever")
    }
}
