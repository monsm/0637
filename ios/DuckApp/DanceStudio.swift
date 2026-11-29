import Foundation

/// A tiny choreography recorder. It records what the person actually did —
/// a skill, a sound, a treat, a pet — and replays the same intent route. It
/// never invents a motion: an action the core refuses is skipped, just as it
/// would be when a person pressed the button at that moment.

struct DanceStep: Codable, Equatable, Identifiable {
    var id = UUID()
    var kind: String
    var value: String = ""
    var label: String = ""

    enum CodingKeys: String, CodingKey { case kind, value, label }
}

/// A kept dance: the name a child chose and the real steps it recorded.
struct SavedDance: Codable, Identifiable, Equatable {
    let id: String
    var name: String
    var steps: [DanceStep]
}

final class DanceStudio: ObservableObject {
    @Published var recording = false
    @Published var playing = false
    @Published var steps: [DanceStep] = []
    @Published private(set) var shelf: [SavedDance] = []
    @Published var activeStep = -1
    @Published var saved = false
    private var playingGeneration = 0
    private let limit = 12
    private static let key = "duck_dance_v1"
    private static let shelfKey = "duck_dance_shelf_v1"

    init() {
        if let data = UserDefaults.standard.data(forKey: Self.key),
           let steps = try? JSONDecoder().decode([DanceStep].self, from: data) {
            self.steps = steps
            self.saved = !steps.isEmpty
        }
        if let data = UserDefaults.standard.data(forKey: Self.shelfKey),
           let shelf = try? JSONDecoder().decode([SavedDance].self, from: data) {
            self.shelf = shelf
        }
    }

    func toggleRecording() {
        if playing { stop() }
        recording.toggle()
        if !recording {
            save()
        }
    }

    /// Record one action. Only recognized verbs, and never one of our own
    /// playback calls, so pressing Play cannot record itself.
    func record(_ kind: String, value: String = "", label: String = "") {
        guard recording, !playing, steps.count < limit else { return }
        steps.append(DanceStep(kind: kind, value: value, label: label))
        if steps.count >= limit {
            recording = false
            save()
        }
    }

    func clear() {
        steps = []
        recording = false
        activeStep = -1
        saved = false
        UserDefaults.standard.removeObject(forKey: Self.key)
    }

    private func save() {
        saved = !steps.isEmpty
        if let data = try? JSONEncoder().encode(steps) {
            UserDefaults.standard.set(data, forKey: Self.key)
        }
    }

    /// Keep the current steps under a name the child typed.
    func keepCurrent(name: String) -> SavedDance? {
        guard !steps.isEmpty else { return nil }
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let dance = SavedDance(
            id: UUID().uuidString,
            name: trimmed.isEmpty ? Copy.danceUntitled : trimmed,
            steps: steps
        )
        shelf.insert(dance, at: 0)
        saveShelf()
        return dance
    }

    func loadFromShelf(id: String) -> Bool {
        guard let dance = shelf.first(where: { $0.id == id }) else { return false }
        steps = Array(dance.steps.prefix(limit))
        recording = false
        activeStep = -1
        save()
        return true
    }

    func deleteFromShelf(id: String) {
        shelf.removeAll { $0.id == id }
        saveShelf()
    }

    /// Add an already-decoded dance (from the combined creation shelf) to the
    /// top of the shelf without re-encoding it.
    func importSavedDance(_ dance: SavedDance) {
        shelf.insert(dance, at: 0)
        saveShelf()
    }

    /// The dance as the same text another phone can import.
    func exportDance(id: String) -> String? {
        guard let dance = shelf.first(where: { $0.id == id }) else { return nil }
        let steps = dance.steps.map { step in
            ["kind": step.kind, "value": step.value, "label": step.label]
        }
        let body: [String: Any] = [
            "format": "microduck-dance/1",
            "name": dance.name,
            "steps": steps,
        ]
        guard let data = try? JSONSerialization.data(withJSONObject: body),
              let text = String(data: data, encoding: .utf8)
        else { return nil }
        return text
    }

    func importDance(_ text: String) -> Bool {
        guard let data = text.data(using: .utf8),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              json["format"] as? String == "microduck-dance/1",
              let rawSteps = json["steps"] as? [[String: Any]]
        else { return false }
        let imported = rawSteps.prefix(limit).map { item in
            DanceStep(
                kind: item["kind"] as? String ?? "",
                value: item["value"] as? String ?? "",
                label: item["label"] as? String ?? ""
            )
        }
        guard !imported.isEmpty else { return false }
        let name = (json["name"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
        shelf.insert(
            SavedDance(
                id: UUID().uuidString,
                name: (name?.isEmpty == false ? name! : Copy.danceUntitled),
                steps: imported
            ),
            at: 0
        )
        saveShelf()
        return true
    }

    private func saveShelf() {
        if let data = try? JSONEncoder().encode(shelf) {
            UserDefaults.standard.set(data, forKey: Self.shelfKey)
        }
    }

    /// Play the same intents in order. The shell supplies the execution
    /// closure; this owns only pacing and the highlighted tile.
    func play(_ execute: @escaping (DanceStep) -> Void) {
        guard !steps.isEmpty else { return }
        recording = false
        playing = true
        playingGeneration &+= 1
        let generation = playingGeneration
        let steps = self.steps
        func step(_ index: Int) {
            guard generation == playingGeneration, playing else { return }
            guard index < steps.count else {
                playing = false
                activeStep = -1
                return
            }
            activeStep = index
            execute(steps[index])
            // Upstream skills last 0.5-1 s and the scheduler refuses a new
            // one while busy; 0.8 s is a deliberate child-friendly beat.
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) {
                step(index + 1)
            }
        }
        step(0)
    }

    func stop() {
        playingGeneration &+= 1
        playing = false
        activeStep = -1
    }
}
