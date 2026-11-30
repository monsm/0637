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
        let pattern = "[0-9]+(?:\\.[0-9]+)?"
        let number = try? NSRegularExpression(pattern: pattern)
        let range = NSRange(text.startIndex..., in: text)
        let matches = number?.matches(in: text, range: range) ?? []
        // Compare whole number tokens, not substrings: "3" must not pass
        // because the state happens to contain "0.3" or "73". Values also
        // match when the same number is written with different trailing
        // zeros (3 == 3.0).
        let factsTokens = Set(
            (try? NSRegularExpression(pattern: pattern)).map { regex in
                regex.matches(in: facts, range: NSRange(facts.startIndex..., in: facts))
                    .compactMap { Range($0.range, in: facts).map { r in String(facts[r]) } }
            } ?? []
        )
        let factsValues = factsTokens.compactMap { Double($0) }
        for match in matches {
            guard let range = Range(match.range, in: text) else { return nil }
            let token = String(text[range])
            let value = Double(token)
            let known = factsTokens.contains(token) ||
                (value != nil && factsValues.contains { abs($0 - value!) < 1e-9 })
            if !known { return nil }
        }
        return text
    }
}
