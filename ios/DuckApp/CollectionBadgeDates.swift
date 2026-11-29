import Foundation

/// The day each collection badge was first seen earned, kept on this phone.
/// The core counts the moods and tricks but has no concept of a badge; the
/// shell notices the crossing and writes the day it noticed. A badge already
/// earned before this build has no date — it stays empty rather than inventing
/// one.
enum CollectionBadgeDates {
    private static let key = "duck_collection_badges_v1"

    static func load(defaults: UserDefaults = .standard) -> [String: String] {
        defaults.dictionary(forKey: key) as? [String: String] ?? [:]
    }

    static func record(_ earnedIDs: [String], defaults: UserDefaults = .standard) {
        guard !earnedIDs.isEmpty else { return }
        var current = load(defaults: defaults)
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"
        let today = formatter.string(from: Date())
        var changed = false
        for id in earnedIDs where current[id] == nil {
            current[id] = today
            changed = true
        }
        if changed {
            defaults.set(current, forKey: key)
        }
    }
}
