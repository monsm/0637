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
        // The first observation only establishes which badges pre-date this
        // build; those stay undated. Only a badge crossing after the
        // baseline gets today's date.
        let seenKey = key + "_seen"
        guard let seenList = defaults.stringArray(forKey: seenKey) else {
            defaults.set(earnedIDs, forKey: seenKey)
            return
        }
        var seen = Set(seenList)
        var current = load(defaults: defaults)
        let today = DuckDate.dayKey()
        var changed = false
        for id in earnedIDs {
            if current[id] == nil && !seen.contains(id) {
                current[id] = today
                changed = true
            }
            seen.insert(id)
        }
        defaults.set(Array(seen), forKey: seenKey)
        if changed {
            defaults.set(current, forKey: key)
        }
    }
}
