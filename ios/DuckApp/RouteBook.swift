import Foundation

/// A finished walk, remembered in body-frame waypoints the duck really ran.
struct RouteCard: Codable, Identifiable, Equatable {
    let id: String
    let day: String
    let points: [[Double]]
}

/// The postcard shelf's remembered walks. `walk it again` posts exactly these
/// waypoints through /path — a stored card is a route the duck took.
enum RouteBook {
    private static let key = "duck_routes_v1"

    static func load(defaults: UserDefaults = .standard) -> [RouteCard] {
        guard let data = defaults.data(forKey: key),
              let cards = try? JSONDecoder().decode([RouteCard].self, from: data)
        else { return [] }
        return cards
    }

    static func add(_ points: [[Double]], defaults: UserDefaults = .standard) {
        guard points.count >= 2 else { return }
        let card = RouteCard(
            id: UUID().uuidString,
            day: DuckDate.dayKey(),
            // The core caps an accepted route at 64 points and omits the
            // origin, so this is the whole route, not a truncated tail.
            points: Array(points.suffix(64))
        )
        let cards = ([card] + load(defaults: defaults).filter { $0.id != card.id }).prefix(10)
        save(Array(cards), defaults: defaults)
    }

    static func remove(_ id: String, defaults: UserDefaults = .standard) {
        save(load(defaults: defaults).filter { $0.id != id }, defaults: defaults)
    }

    private static func save(_ cards: [RouteCard], defaults: UserDefaults) {
        if let data = try? JSONEncoder().encode(cards) {
            defaults.set(data, forKey: key)
        }
    }
}