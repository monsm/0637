import Foundation

/// One day's diary, kept under its date.
struct DiaryEntry: Codable, Equatable {
    var facts: [String]
    var model: String
}

/// The diary archive: one entry per calendar day, capped at 30 days. The
/// facts are the core's /days today row; the model paragraph is written once
/// for its day and cached, so reopening the page does not rewrite yesterday.
enum DiaryArchiveStore {
    static let key = "duck_diary_v1"

    static func load(defaults: UserDefaults = .standard) -> [String: DiaryEntry] {
        guard let data = defaults.data(forKey: key),
              let entries = try? JSONDecoder().decode([String: DiaryEntry].self, from: data)
        else { return [:] }
        return entries
    }

    static func save(
        _ day: String,
        _ entry: DiaryEntry,
        defaults: UserDefaults = .standard
    ) {
        var entries = load(defaults: defaults)
        entries[day] = entry
        // Keep the newest 30 calendar days (dictionary order is not a date
        // order; sort the keys, which are ISO dates).
        let kept = entries.sorted { $0.key > $1.key }.prefix(30)
        let trimmed = Dictionary(uniqueKeysWithValues: kept.map { ($0.key, $0.value) })
        if let data = try? JSONEncoder().encode(trimmed) {
            defaults.set(data, forKey: key)
        }
    }

    static func previous(
        _ today: String,
        defaults: UserDefaults = .standard
    ) -> [(day: String, entry: DiaryEntry)] {
        load(defaults: defaults)
            .filter { $0.key != today }
            .sorted { $0.key > $1.key }
            .prefix(7)
            .map { ($0.key, $0.value) }
    }
}
