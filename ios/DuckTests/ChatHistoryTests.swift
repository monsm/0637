import XCTest
@testable import Duck

/// The chat's memory: ten turns kept on this phone, sent back with the next
/// question, and cleared on demand. No network is touched here.
final class ChatHistoryTests: XCTestCase {
    private var suiteName = ""
    private var defaults: UserDefaults!

    override func setUp() {
        super.setUp()
        suiteName = "ChatHistoryTests-\(UUID().uuidString)"
        defaults = UserDefaults(suiteName: suiteName)
        defaults.removePersistentDomain(forName: suiteName)
    }

    override func tearDown() {
        defaults.removePersistentDomain(forName: suiteName)
        super.tearDown()
    }

    func testHistoryRoundTripsLocally() {
        let lines = [
            ChatLine(fromDuck: false, text: "你好"),
            ChatLine(fromDuck: true, text: "嘎？"),
        ]
        ChatHistoryStore.save(lines, defaults: defaults)
        XCTAssertEqual(ChatHistoryStore.load(defaults: defaults), lines)
    }

    func testHistoryKeepsTheNewestTenTurns() {
        var lines: [ChatLine] = []
        for turn in 0..<15 {
            lines.append(ChatLine(fromDuck: false, text: "q\(turn)"))
            lines.append(ChatLine(fromDuck: true, text: "a\(turn)"))
        }
        ChatHistoryStore.save(lines, defaults: defaults)
        let loaded = ChatHistoryStore.load(defaults: defaults)
        XCTAssertEqual(loaded.count, ChatHistoryStore.maxLines)
        XCTAssertEqual(loaded.last?.text, "a14")
        XCTAssertEqual(loaded.first?.text, "q5")
    }

    func testClearEmptiesTheTranscript() {
        ChatHistoryStore.save([ChatLine(fromDuck: false, text: "hi")], defaults: defaults)
        ChatHistoryStore.clear(defaults: defaults)
        XCTAssertTrue(ChatHistoryStore.load(defaults: defaults).isEmpty)
    }

    func testASecondQuestionCarriesTheFirstExchange() throws {
        var config = AIConfig()
        config.enabled = true
        config.endpoint = "http://example.test/v1"
        config.model = "test-model"
        let history = [
            ChatLine(fromDuck: false, text: "how are you?"),
            ChatLine(fromDuck: true, text: "Peep!"),
        ]
        let request = try XCTUnwrap(AIBrain.chatRequest(
            config: config,
            question: "and then?",
            state: ["tick": 42],
            language: .english,
            history: history
        ))
        let body = try XCTUnwrap(request.httpBody)
        let json = try XCTUnwrap(
            JSONSerialization.jsonObject(with: body) as? [String: Any]
        )
        let messages = try XCTUnwrap(json["messages"] as? [[String: String]])
        XCTAssertEqual(messages.count, 4)
        XCTAssertEqual(messages[0]["role"], "system")
        XCTAssertEqual(messages[1]["role"], "user")
        XCTAssertEqual(messages[1]["content"], "how are you?")
        XCTAssertEqual(messages[2]["role"], "assistant")
        XCTAssertEqual(messages[2]["content"], "Peep!")
        XCTAssertEqual(messages[3]["role"], "user")
        XCTAssertTrue(messages[3]["content"]?.contains("and then?") == true)
        XCTAssertTrue(messages[3]["content"]?.contains("\"tick\":42") == true)
    }

    func testTheEleventhTurnDropsTheOldestPair() throws {
        var config = AIConfig()
        config.enabled = true
        config.endpoint = "http://example.test/v1"
        var history: [ChatLine] = []
        for turn in 0..<15 {
            history.append(ChatLine(fromDuck: false, text: "q\(turn)"))
            history.append(ChatLine(fromDuck: true, text: "a\(turn)"))
        }
        let request = try XCTUnwrap(AIBrain.chatRequest(
            config: config,
            question: "latest",
            state: [:],
            language: .english,
            history: history
        ))
        let body = try XCTUnwrap(request.httpBody)
        let json = try XCTUnwrap(
            JSONSerialization.jsonObject(with: body) as? [String: Any]
        )
        let messages = try XCTUnwrap(json["messages"] as? [[String: String]])
        XCTAssertEqual(messages.count, 1 + ChatHistoryStore.maxLines + 1)
        XCTAssertEqual(messages[1]["content"], "q5")
    }
}
