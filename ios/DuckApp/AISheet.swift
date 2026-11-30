import SwiftUI
import UIKit

/// The chat input's pure state machine: `take()` hands the trimmed question
/// to the model and clears the field, so one sentence is not sent twice.
struct ChatComposer: Equatable {
    var draft = ""

    mutating func take() -> String? {
        let trimmed = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        draft = ""
        return trimmed
    }
}

/// One plain-text exchange with the user's own model. The store lives beside
/// the sheet instead of on DuckController: a conversation is page state, and
/// the controller's published surface stays what the stage observes.
///
/// The last ten turns are kept on this phone and sent back with the next
/// question, so a follow-up has the previous exchange. Only a turn that got a
/// real answer is stored; with the model off nothing is requested or saved.
final class ChatStore: ObservableObject {
    @Published private(set) var lines: [ChatLine]
    @Published private(set) var error: String?
    @Published private(set) var busy = false
    private let brain: ChatBrain
    private let defaults: UserDefaults
    /// Clear bumps this; an answer that arrives after a Clear belongs to a
    /// conversation that no longer exists and must not be appended or saved.
    private var generation = 0

    init(
        speak: @escaping (String) -> Void,
        defaults: UserDefaults = .standard
    ) {
        brain = ChatBrain(speak: speak)
        self.defaults = defaults
        lines = ChatHistoryStore.load(defaults: defaults)
    }

    /// Fetch the duck's real state, let the model answer in plain words,
    /// then let ChatBrain read the reply aloud. Nothing here reaches the
    /// core beyond the same /state numbers the companion already sends.
    func ask(
        config: AIConfig,
        question: String,
        language: Copy.Language,
        portrait: String = ""
    ) {
        guard !busy else { return }
        let trimmed = question.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        guard ChatRules.canAsk(enabled: config.enabled, endpoint: config.endpoint) else {
            error = Copy.chatNoModel
            return
        }
        busy = true
        error = nil
        // The transcript before this question is the model's memory; the new
        // sentence reaches it with the fresh state in the current user turn.
        let history = ChatHistoryStore.trimmed(lines)
        let gen = generation
        lines.append(ChatLine(fromDuck: false, text: trimmed))
        guard let url = URL(string: "http://127.0.0.1:8765/state") else {
            busy = false
            return
        }
        var request = URLRequest(url: url)
        request.timeoutInterval = 2.0
        URLSession.shared.dataTask(with: request) { [weak self] data, _, _ in
            guard let self else { return }
            let state = data.flatMap {
                try? JSONSerialization.jsonObject(with: $0) as? [String: Any]
            } ?? [:]
            let stateFacts = (try? JSONSerialization.data(withJSONObject: state))
                .flatMap { String(data: $0, encoding: .utf8) } ?? ""
            DispatchQueue.main.async {
                self.brain.ask(
                    config: config,
                    question: trimmed,
                    state: state,
                    language: language,
                    history: history,
                    portrait: portrait,
                    validate: { reply in
                        // The answer may only quote the facts it was given;
                        // an invented number is never spoken or stored.
                        ModelGuard.check(reply, facts: stateFacts + "\n" + trimmed)
                    }
                ) { [weak self] reply, error in
                    guard let self else { return }
                    self.busy = false
                    // A Clear during the request empties the transcript; the
                    // old answer must not reappear in it or on disk.
                    guard gen == self.generation else { return }
                    if let error {
                        self.error = error
                        return
                    }
                    if let reply {
                        self.lines.append(ChatLine(fromDuck: true, text: reply))
                        self.lines = ChatHistoryStore.trimmed(self.lines)
                        ChatHistoryStore.save(self.lines, defaults: self.defaults)
                    }
                }
            }
        }.resume()
    }

    /// Empty both the transcript and its local copy.
    func clear() {
        generation &+= 1
        lines = []
        error = nil
        ChatHistoryStore.clear(defaults: defaults)
    }
}

/// The user's own model. The sheet edits a config the shell executes; the
/// endpoint is only contacted while the toggle is on, and only the duck's
/// state and last heard words are sent.
struct AISheet: View {
    @ObservedObject var controller: DuckController
    @Environment(\.dismiss) private var dismiss
    @Environment(\.dynamicTypeSize) private var typeSize
    @State private var enabled = false
    @State private var endpoint = ""
    @State private var model = ""
    @State private var key = ""
    @State private var interval = 30.0
    @State private var persona = ""
    @State private var loaded = false
    /// The question being typed. Local so a keystroke does not republish the
    /// whole controller (and the stage) 50 times while someone types.
    @State private var composer = ChatComposer()
    @StateObject private var chat: ChatStore

    init(controller: DuckController) {
        _controller = ObservedObject(wrappedValue: controller)
        _chat = StateObject(wrappedValue: ChatStore(speak: { [weak controller] text in
            guard let controller else { return }
            controller.speakChat(text)
        }))
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DuckSpace.md) {
            HStack {
                Text(Copy.ai)
                    .font(.duckTitle.weight(.semibold))
                    .accessibilityIdentifier("ai-title")
                    .duckSheetFirstFocus()
                Spacer()
                Button {
                    dismiss()
                } label: {
                    DuckCloseGlyph()
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Copy.close)
                .accessibilityIdentifier("ai-close")
            }

            ScrollView {
                VStack(alignment: .leading, spacing: DuckSpace.md) {
                    Toggle(Copy.ai, isOn: $enabled)
                        .font(.duckLabel.weight(.semibold))
                        .accessibilityIdentifier("ai-enable")

                    field(Copy.aiEndpoint, text: $endpoint, id: "ai-endpoint", url: true)
                    field(Copy.aiModel, text: $model, id: "ai-model", url: false)
                    SecureField(Copy.aiKey, text: $key)
                        .textFieldStyle(.roundedBorder)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                        .accessibilityIdentifier("ai-key")
                    field(Copy.aiPersona, text: $persona, id: "ai-persona", url: false)

                    Stepper(
                        "\(Copy.aiInterval): \(Int(interval))",
                        value: $interval,
                        in: 10...300,
                        step: 5
                    )
                    .font(.duckLabel)
                    .accessibilityIdentifier("ai-interval")

                    HStack(spacing: DuckSpace.sm) {
                        Button(Copy.aiSave) {
                            controller.saveAIConfig(config())
                        }
                        .buttonStyle(.borderedProminent)
                        .frame(minHeight: 48)
                        .accessibilityIdentifier("ai-save")

                        Button(Copy.aiThinkNow) {
                            controller.saveAIConfig(config())
                            controller.aiThinkNow()
                        }
                        .buttonStyle(.bordered)
                        .frame(minHeight: 48)
                        .accessibilityIdentifier("ai-think")
                    }

                    if !controller.aiStatus.isEmpty {
                        Text(controller.aiStatus)
                            .font(.duckCaption)
                            .foregroundStyle(.secondary)
                            .accessibilityIdentifier("ai-status")
                    }
                    if let error = controller.aiError {
                        Text(error)
                            .font(.duckCaption)
                            .foregroundStyle(.orange)
                    }
                    if !controller.aiDecision.isEmpty {
                        Text(controller.aiDecision)
                            .font(.duckCaption.weight(.medium))
                            .foregroundStyle(.cyan)
                            .accessibilityIdentifier("ai-decision")
                    }

                    Text(Copy.aiHint)
                        .font(.duckCaption)
                        .foregroundStyle(.secondary)
                    Text(Copy.aiNote)
                        .font(.duckCaption)
                        .foregroundStyle(.tertiary)
                    Divider().overlay(Color.white.opacity(0.12))
                    chatSection
                }
            }
        }
        .padding(DuckSpace.xl)
        .onAppear {
            guard !loaded else { return }
            loaded = true
            let config = controller.aiConfig
            enabled = config.enabled
            endpoint = config.endpoint
            model = config.model
            key = config.key
            interval = max(10, config.interval)
            persona = config.persona
        }
    }

    @ViewBuilder
    private func chatBubble(_ text: String, fromDuck: Bool) -> some View {
        Text(text)
            .font(.duckLabel)
            .foregroundStyle(.white)
            .padding(DuckSpace.sm)
            .background(
                fromDuck ? Color.white.opacity(0.10) : Color.duckAction.opacity(0.30),
                in: RoundedRectangle(cornerRadius: DuckRadius.thumb)
            )
            .fixedSize(horizontal: false, vertical: true)
    }

    /// The chat half of the sheet: the last ten turns, read aloud on this
    /// phone. Send stays disabled until an endpoint is entered, and the hint
    /// says why instead of failing silently.
    private var chatSection: some View {
        VStack(alignment: .leading, spacing: DuckSpace.sm) {
            HStack(spacing: DuckSpace.sm) {
                Text(Copy.chatTitle)
                    .font(.duckBody.weight(.semibold))
                    .accessibilityIdentifier("chat-title")
                Spacer()
                if !chat.lines.isEmpty {
                    Button(Copy.chatClear) { chat.clear() }
                        .font(.duckCaption)
                        .buttonStyle(.bordered)
                        .frame(minHeight: 44)
                        .accessibilityIdentifier("chat-clear")
                }
            }

            if typeSize.duckIsAccessibility {
                VStack(alignment: .leading, spacing: DuckSpace.sm) {
                    chatInput
                    chatSendButton
                }
            } else {
                HStack(spacing: DuckSpace.sm) {
                    chatInput
                    chatSendButton
                }
            }

            if !controller.heardText.isEmpty {
                Button(controller.heardText) {
                    composer.draft = controller.heardText
                }
                .font(.duckCaption)
                .buttonStyle(.bordered)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityIdentifier("chat-heard")
            }

            if !configured {
                Text(Copy.chatNoModel)
                    .font(.duckCaption)
                    .foregroundStyle(.orange)
                    .accessibilityIdentifier("chat-no-model")
            }
            if chat.busy {
                Text(Copy.chatThinking)
                    .font(.duckCaption)
                    .foregroundStyle(.secondary)
                    .accessibilityIdentifier("chat-thinking")
            }
            if !chat.lines.isEmpty {
                VStack(alignment: .leading, spacing: DuckSpace.xs) {
                    ForEach(Array(chat.lines.enumerated()), id: \.offset) { index, line in
                        HStack {
                            if line.fromDuck {
                                chatBubble(line.text, fromDuck: true)
                                Spacer(minLength: DuckSpace.lg)
                            } else {
                                Spacer(minLength: DuckSpace.lg)
                                chatBubble(line.text, fromDuck: false)
                            }
                        }
                        .accessibilityIdentifier("chat-line-\(index)")
                    }
                }
            }
            if let error = chat.error, !error.isEmpty {
                Text(error)
                    .font(.duckCaption)
                    .foregroundStyle(.orange)
                    .accessibilityIdentifier("chat-error")
            }
            Text(Copy.chatLocalVoice)
                .font(.duckCaption)
                .foregroundStyle(.secondary)
        }
    }

    private var configured: Bool {
        ChatRules.canAsk(enabled: enabled, endpoint: endpoint)
    }

    private var canSend: Bool {
        configured
            && !chat.busy
            && !composer.draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    /// Save what is on screen, take the draft (which clears the field), then
    /// ask. Saving first means a typed endpoint works without a separate tap
    /// on Save, exactly like "Think now".
    /// One question, one plain-text answer. Extracted so the input and its
    /// send can stack at accessibility sizes without duplicating behaviour.
    private var chatInput: some View {
        TextField(Copy.chatHint, text: $composer.draft)
            .textFieldStyle(.roundedBorder)
            .autocorrectionDisabled()
            .submitLabel(.send)
            .onSubmit { sendChat() }
            .accessibilityIdentifier("chat-input")
    }

    private var chatSendButton: some View {
        Button(Copy.chatSend) {
            sendChat()
        }
        .buttonStyle(.borderedProminent)
        .frame(minHeight: 44)
        .disabled(!canSend)
        .accessibilityIdentifier("chat-send")
    }

    private func sendChat() {
        guard canSend, let question = composer.take() else { return }
        controller.saveAIConfig(config())
        chat.ask(
            config: controller.aiConfig,
            question: question,
            language: Copy.language,
            portrait: controller.aiPortrait
        )
    }

    private func field(
        _ label: String,
        text: Binding<String>,
        id: String,
        url: Bool
    ) -> some View {
        VStack(alignment: .leading, spacing: DuckSpace.xs) {
            Text(label)
                .font(.duckCaption.weight(.medium))
                .foregroundStyle(.secondary)
            TextField(label, text: text)
                .textFieldStyle(.roundedBorder)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
                .keyboardType(url ? .URL : .default)
                .accessibilityIdentifier(id)
        }
    }

    private func config() -> AIConfig {
        var config = AIConfig()
        config.enabled = enabled
        config.endpoint = endpoint
        config.model = model
        config.key = key
        config.interval = interval
        config.persona = persona
        return config
    }
}
