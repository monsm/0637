package ai.duck.microduck

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.util.Locale

/** One line of the chat: the person's sentence, or the duck's answer. */
data class ChatLine(val fromDuck: Boolean, val text: String)

/**
 * The chat transcript, kept only on this phone and only after a real answer.
 * The last ten turns are sent back with the next question; Clear empties both
 * the screen and the local copy. Nothing here reaches the core.
 */
internal object ChatHistoryStore {
    const val MAX_LINES = 20
    private const val PREFS = "duck"
    private const val KEY = "duck_chat_history_v1"

    fun load(context: Context): List<ChatLine> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        return decode(raw)
    }

    fun save(context: Context, lines: List<ChatLine>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val trimmed = lines.takeLast(MAX_LINES)
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY).apply()
        } else {
            prefs.edit().putString(KEY, encode(trimmed)).apply()
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY).apply()
    }

    internal fun encode(lines: List<ChatLine>): String {
        val array = JSONArray()
        for (line in lines.takeLast(MAX_LINES)) {
            array.put(
                JSONObject()
                    .put("fromDuck", line.fromDuck)
                    .put("text", line.text),
            )
        }
        return array.toString()
    }

    internal fun decode(raw: String): List<ChatLine> = try {
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val text = item.optString("text", "")
            if (text.isBlank()) null
            else ChatLine(item.optBoolean("fromDuck", false), text)
        }.takeLast(MAX_LINES)
    } catch (_: Throwable) {
        emptyList()
    }
}

/** Everything the voice-chat section shows; the machine below only edits this. */
internal data class ChatState(
    val lines: List<ChatLine> = emptyList(),
    val draft: String = "",
    val sending: Boolean = false,
    val error: String? = null,
)

/** Why a send tap did or did not become a model call. */
internal sealed interface ChatVerdict {
    data class Ready(val prompt: String) : ChatVerdict
    data object Blank : ChatVerdict
    data object NoModel : ChatVerdict
    data object Busy : ChatVerdict
}

/**
 * The voice-chat state machine, pure so the JVM tests can pin the three
 * refusals the UI must honour: empty input, a model that is not configured
 * yet, and a send that is already in flight. Nothing here invents a reply.
 *
 * "Configured" matches the iOS ticket's meaning: the AI switch is on AND the
 * endpoint is a parseable http(s) URL with a host. A half-typed address is
 * not a model.
 */
internal object ChatMachine {
    fun configured(config: AIConfig): Boolean {
        if (!config.enabled) return false
        return usableEndpoint(config.endpoint)
    }

    private fun usableEndpoint(raw: String): Boolean {
        val text = raw.trim()
        if (text.isEmpty()) return false
        return try {
            val url = URL(text)
            (url.protocol == "http" || url.protocol == "https") &&
                !url.host.isNullOrBlank()
        } catch (_: Throwable) {
            false
        }
    }

    fun ready(config: AIConfig, draft: String, sending: Boolean): ChatVerdict {
        if (sending) return ChatVerdict.Busy
        val prompt = draft.trim()
        if (prompt.isEmpty()) return ChatVerdict.Blank
        if (!configured(config)) return ChatVerdict.NoModel
        return ChatVerdict.Ready(prompt)
    }

    /** The person's sentence is on the wire; the draft is spent. */
    fun sent(state: ChatState, prompt: String): ChatState = state.copy(
        lines = state.lines + ChatLine(fromDuck = false, text = prompt),
        draft = "",
        sending = true,
        error = null,
    )

    /** The model's answer, or its error; a failed answer leaves no duck line. */
    fun delivered(state: ChatState, reply: String?, error: String?): ChatState {
        val text = reply?.trim().orEmpty()
        return if (text.isNotEmpty()) {
            state.copy(
                lines = state.lines + ChatLine(fromDuck = true, text = text),
                sending = false,
                error = null,
            )
        } else {
            state.copy(
                sending = false,
                error = error ?: "The model's answer was empty",
            )
        }
    }
}

/**
 * The phone's speech synthesizer for the chat replies. It belongs to the
 * activity (init in onCreate, shutdown in onDestroy), not to the sheet, and a
 * phone with no engine simply stays silent — the bubbles still show the text.
 * The concrete language is chosen by the caller from the shell's language.
 */
internal object ChatVoice {
    @Volatile private var engine: TextToSpeech? = null
    @Volatile private var ready = false
    private var utterance = 0

    fun init(context: Context) {
        if (engine != null) return
        try {
            engine = TextToSpeech(context.applicationContext) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (!ready) {
                    try {
                        engine?.shutdown()
                    } catch (_: Throwable) {
                    }
                    engine = null
                }
            }
        } catch (_: Throwable) {
            engine = null
            ready = false
        }
    }

    /** Speak one reply. No engine, no init, or a failed engine: silence. */
    fun speak(text: String, locale: Locale) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || !ready) return
        val voice = engine ?: return
        try {
            voice.language = locale
            utterance += 1
            voice.speak(trimmed, TextToSpeech.QUEUE_FLUSH, null, "duck-chat-$utterance")
        } catch (_: Throwable) {
            // A missing language pack or a busy engine is not a crash.
        }
    }

    fun shutdown() {
        ready = false
        try {
            engine?.stop()
            engine?.shutdown()
        } catch (_: Throwable) {
        }
        engine = null
    }
}

/**
 * Voice chat on the AI companion page: type one sentence (or reuse the last
 * words the duck heard), the person's own model answers as plain text, and
 * this phone reads the answer aloud. The core never talks to the network and
 * the audio never leaves the phone.
 */
@Composable
internal fun VoiceChatSection(config: AIConfig) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember {
        mutableStateOf(ChatState(lines = ChatHistoryStore.load(context)))
    }
    // Clear bumps this; an answer that arrives after a Clear belongs to a
    // conversation that no longer exists and must not be shown, spoken or
    // saved.
    var clearToken by remember { mutableStateOf(0) }
    val configured = ChatMachine.configured(config)
    val send: () -> Unit = {
        when (val verdict = ChatMachine.ready(config, state.draft, state.sending)) {
            is ChatVerdict.Ready -> {
                // The transcript before this question is the model's memory;
                // the new sentence arrives with the fresh state.
                val history = state.lines.takeLast(ChatHistoryStore.MAX_LINES)
                val token = clearToken
                state = ChatMachine.sent(state, verdict.prompt)
                // Copy.language is Compose state; read it here, on the main
                // thread, and hand both the prompt language and the TTS
                // locale down explicitly.
                val chinese = Copy.language == Copy.Language.Chinese
                scope.launch {
                    val (stateJson, heard, answer) = withContext(Dispatchers.IO) {
                        val snapshot = fetchRawState() ?: ""
                        val lastHeard = fetchLastHeard() ?: ""
                        val reply = AIBrain.chat(
                            config = config,
                            stateJson = snapshot,
                            heard = lastHeard,
                            message = verdict.prompt,
                            chinese = chinese,
                            history = history,
                            portrait = aiPortrait(fetchCare(), fetchLifeRecord()),
                        )
                        Triple(snapshot, lastHeard, reply)
                    }
                    val (reply, error) = answer
                    // The answer may only quote the facts it was given; an
                    // invented number is never spoken or stored.
                    val safe = reply?.let {
                        ModelGuard.check(it, stateJson + "\n" + heard)
                    }
                    if (token != clearToken) {
                        // The conversation was cleared while this answer was
                        // in flight: drop it, including its voice and disk.
                        return@launch
                    }
                    state = ChatMachine.delivered(
                        state,
                        safe,
                        if (reply != null && safe == null) Copy.chatGuard else error,
                    )
                    if (safe != null) {
                        ChatHistoryStore.save(context, state.lines)
                        ChatVoice.speak(
                            safe,
                            if (chinese) Locale.SIMPLIFIED_CHINESE else Locale.US,
                        )
                    }
                }
            }
            ChatVerdict.NoModel, ChatVerdict.Blank, ChatVerdict.Busy -> Unit
        }
    }
    Column(
        Modifier.fillMaxWidth().testTag("chat-section"),
        verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                Copy.chatTitle,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).testTag("chat-title").duckSheetFirstFocus(),
            )
            ButtonChip(Copy.heard, "chat-heard") {
                scope.launch {
                    val heard = withContext(Dispatchers.IO) { fetchLastHeard() }
                        ?.trim().orEmpty()
                    if (heard.isNotEmpty()) state = state.copy(draft = heard)
                }
            }
            if (state.lines.isNotEmpty()) {
                ButtonChip(Copy.chatClear, "chat-clear") {
                    clearToken += 1
                    state = ChatState()
                    ChatHistoryStore.clear(context)
                }
            }
        }
        Text(
            Copy.chatLocalVoice,
            color = Color.White.copy(alpha = 0.5f),
            style = MaterialTheme.typography.labelSmall,
        )
        state.lines.forEachIndexed { index, line ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = if (line.fromDuck) Arrangement.Start else Arrangement.End,
            ) {
                Text(
                    line.text,
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .background(
                            if (line.fromDuck) Color.White.copy(alpha = 0.10f)
                            else DuckTheme.AccentAction.copy(alpha = 0.30f),
                            RoundedCornerShape(DuckTheme.Radius.thumb),
                        )
                        .padding(horizontal = DuckTheme.Space.sm, vertical = DuckTheme.Space.sm)
                        .testTag("chat-line-$index"),
                )
            }
        }
        if (state.sending) {
            Text(
                Copy.chatThinking,
                color = Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.testTag("chat-thinking"),
            )
        }
        if (state.error != null) {
            Text(
                state.error.orEmpty(),
                color = DuckTheme.StateWarn,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.testTag("chat-error"),
            )
        }
        OutlinedTextField(
            value = state.draft,
            onValueChange = { state = state.copy(draft = it.take(500)) },
            placeholder = { Text(Copy.chatHint) },
            enabled = configured && !state.sending,
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("chat-input"),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
        ) {
            ChatSendChip(
                label = Copy.chatSend,
                enabled = configured && !state.sending && state.draft.isNotBlank(),
                testTag = "chat-send",
                onClick = send,
            )
            if (!configured) {
                Text(
                    Copy.chatNoModel,
                    color = DuckTheme.StateWarn,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.testTag("chat-no-model"),
                )
            }
        }
    }
}

/** The send chip with an honest disabled face; the click stays named for
 *  TalkBack so the control is never silently gone. */
@Composable
private fun ChatSendChip(
    label: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .background(
                Color.White.copy(alpha = if (enabled) 0.10f else 0.05f),
                RoundedCornerShape(DuckTheme.Radius.thumb),
            )
            .clickable(enabled = enabled, onClickLabel = label) { onClick() }
            .testTag(testTag)
            .padding(horizontal = DuckTheme.Space.md, vertical = DuckTheme.Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = Color.White.copy(alpha = if (enabled) 1f else 0.4f),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
