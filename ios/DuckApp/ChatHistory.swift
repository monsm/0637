import Foundation

/// One line of the voice chat: the person's sentence or the duck's answer.
struct ChatLine: Codable, Equatable {
    let fromDuck: Bool
    let text: String
}

/// The chat transcript, kept only on this phone and only after a real answer.
///
/// The model is the user's own endpoint. The transcript is sent back with the
/// next question so a follow-up ("and then?") has the previous turn; nothing
/// is uploaded anywhere else and the core never sees it. Ten turns (twenty
/// lines) is the whole memory, and Clear empties both the screen and disk.
enum ChatHistoryStore {
    static let key = "duck_chat_history_v1"
    static let maxLines = 20

    static func load(defaults: UserDefaults = .standard) -> [ChatLine] {
        guard let data = defaults.data(forKey: key),
              let lines = try? JSONDecoder().decode([ChatLine].self, from: data)
        else { return [] }
        return trimmed(lines)
    }

    static func save(_ lines: [ChatLine], defaults: UserDefaults = .standard) {
        guard !lines.isEmpty else {
            defaults.removeObject(forKey: key)
            return
        }
        if let data = try? JSONEncoder().encode(trimmed(lines)) {
            defaults.set(data, forKey: key)
        }
    }

    static func clear(defaults: UserDefaults = .standard) {
        defaults.removeObject(forKey: key)
    }

    static func trimmed(_ lines: [ChatLine]) -> [ChatLine] {
        Array(lines.suffix(maxLines))
    }
}
