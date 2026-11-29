import Foundation

/// The games' best results, kept on this phone. The core counts the duck's
/// life, not a game; these are the child's own play achievements — a real
/// round reached or a real win, never a scripted score.
enum GameBook {
    private static let key = "duck_ibmuskfqxk_j4"

    static func load(defaults: UserDefaults = .standard) -> [String: Int] {
        defaults.dictionary(forKey: key) as? [String: Int] ?? [:]
    }

    static func best(_ id: String, defaults: UserDefaults = .standard) -> Int? {
        load(defaults: defaults)[id]
    }

    static func recordBest(_ id: String, _ value: Int, defaults: UserDefaults = .standard) {
        guard value > 0 else { return }
        var current = load(defaults: defaults)
        guard (current[id] ?? 0) < value else { return }
        current[id] = value
        defaults.set(current, forKey: key)
    }
}