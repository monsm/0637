import Foundation

/// The model's answer is accepted only when it stays inside the facts it was
/// given: no URL, no runaway paragraph, and every number in the answer must
/// appear in the facts string. This is the trust boundary between the user's
/// own model and the duck's voice — an invented number is never spoken.
enum ModelGuard {
    static let maxChars = 400

    /// The accepted text, or nil when the answer must not be shown.
    static func check(_ reply: String, facts: String) -> String? {
        let text = reply.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty, text.count <= maxChars else { return nil }
        guard !text.contains("http://"), !text.contains("https://") else { return nil }
        let number = try? NSRegularExpression(pattern: "[0-9]+(?:\\.[0-9]+)?")
        let range = NSRange(text.startIndex..., in: text)
        let matches = number?.matches(in: text, range: range) ?? []
        for match in matches {
            guard let range = Range(match.range, in: text) else { return nil }
            let value = String(text[range])
            if !facts.contains(value) { return nil }
        }
        return text
    }
}
