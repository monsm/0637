package ai.duck.microduck

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * The choreography sheet: big tiles, Record and Play. The child authors by
 * doing; the replay goes through the same shell buttons the tiles came from.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DanceSheet(
    studio: DanceStudio,
    onSkill: (String) -> Unit,
    onSound: (String) -> Unit,
    onFeed: () -> Unit,
    onLight: (String) -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var recording by remember { mutableStateOf(studio.recording) }
    var playing by remember { mutableStateOf(studio.playing) }
    var activeStep by remember { mutableStateOf(studio.activeStep) }
    var revision by remember { mutableStateOf(0) }
    var danceName by remember { mutableStateOf("") }
    var shelfRevision by remember { mutableStateOf(0) }
    var shelfNote by remember { mutableStateOf("") }

    fun refresh() {
        recording = studio.recording
        playing = studio.playing
        activeStep = studio.activeStep
        revision += 1
    }

    LaunchedEffect(Unit) {
        // Keep the sheet's record/playback labels in sync with the studio.
        while (true) {
            activeStep = if (studio.playing) activeStep else studio.activeStep
            playing = studio.playing
            delay(120)
        }
    }

    // Replay the recorded steps through the same intents their tiles came
    // from. One coroutine for the whole strip; cancellation via studio.stop().
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        val steps = studio.steps.toList()
        steps.forEachIndexed { index, step ->
            activeStep = index
            when (step.kind) {
                "skill" -> onSkill(step.value)
                "sound" -> onSound(step.value)
                "feed" -> onFeed()
                "light" -> onLight(step.value)
            }
            delay(800)
        }
        studio.finished()
        activeStep = -1
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = CabinetTray,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(DuckTheme.Space.xl),
            verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.md),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    Copy.dance,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = DuckTheme.Type.Title,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dance-title").duckSheetFirstFocus(),
                )
                CloseChip("dance-close", onClose)
            }
            Text(
                Copy.danceHint,
                color = Color.White.copy(alpha = 0.6f),
                fontSize = DuckTheme.Type.Caption,
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (duckLargeText()) 220.dp else 88.dp),
                verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
                horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .testTag("dance-tiles"),
            ) {
                if (studio.steps.isEmpty()) {
                    item {
                        Text(
                            Copy.danceEmpty,
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = DuckTheme.Type.Caption,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp),
                        )
                    }
                }
                itemsIndexed(studio.steps) { index, step ->
                    // The playing tile is yellow, so its text is black: white
                    // on #FFD54F is 1.36:1. Bold + a dark rim also carry the
                    // "this one" state without relying on colour alone.
                    val active = playing && activeStep == index
                    val ink = if (active) {
                        Color(DanceContrast.ACTIVE_TEXT)
                    } else {
                        Color.White.copy(alpha = 0.9f)
                    }
                    Column(
                        Modifier
                            .background(
                                if (active) Color(DanceContrast.ACTIVE_BACKGROUND)
                                else Color.White.copy(alpha = 0.08f),
                                RoundedCornerShape(DuckTheme.Radius.thumb),
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (active) Color.Black.copy(alpha = 0.55f)
                                else Color.Transparent,
                                shape = RoundedCornerShape(DuckTheme.Radius.thumb),
                            )
                            .padding(DuckTheme.Space.sm),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.xxs),
                    ) {
                        Text(
                            "${index + 1}",
                            color = ink.copy(alpha = if (active) 1f else 0.55f),
                            fontSize = DuckTheme.Type.Micro,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        )
                        Text(
                            step.label.ifEmpty { step.value },
                            color = ink,
                            fontSize = DuckTheme.Type.Caption,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = if (duckLargeText()) 3 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Text(
                Copy.danceTry,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = DuckTheme.Type.Micro,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.xs),
            ) {
                listOf("roulade", "kick_left", "laugh", "yes").forEach { name ->
                    ButtonChip(skillLabel(name), "dance-try-$name") {
                        onSkill(name)
                        refresh()
                    }
                }
                ButtonChip(Copy.danceStepSound, "dance-try-chirp") {
                    onSound("chirp")
                    refresh()
                }
                // The duck's own lamp as a choreography step: one official
                // colour and its honest off.
                listOf("yellow", "off").forEach { color ->
                    ButtonChip(color, "dance-try-light-$color") {
                        onLight(color)
                        refresh()
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
                ButtonChip(
                    if (recording) Copy.danceStopRecord else Copy.danceRecord,
                    "dance-record",
                ) {
                    studio.toggleRecording()
                    refresh()
                }
                ButtonChip(
                    if (playing) Copy.danceStop else Copy.dancePlay,
                    "dance-play",
                ) {
                    if (playing) {
                        studio.stop()
                        refresh()
                    } else {
                        val steps = studio.beginPlay()
                        if (steps != null) {
                            refresh()
                        }
                    }
                }
                ButtonChip(Copy.deleteRule, "dance-clear") {
                    studio.clear()
                    refresh()
                }
            }
            // The shelf: name it, keep it, load it, share it, paste one in.
            Text(
                Copy.danceShelf,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = DuckTheme.Type.Caption,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("dance-shelf-title"),
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm),
            ) {
                OutlinedTextField(
                    value = danceName,
                    onValueChange = { danceName = it.take(24) },
                    placeholder = { Text(Copy.danceNameHint) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("dance-name"),
                )
                ButtonChip(Copy.danceKeep, "dance-keep") {
                    if (studio.keepCurrent(danceName) != null) {
                        danceName = ""
                        shelfRevision += 1
                        shelfNote = Copy.danceImported
                    }
                }
            }
            if (shelfNote.isNotEmpty()) {
                Text(
                    shelfNote,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = DuckTheme.Type.Micro,
                    modifier = Modifier.testTag("dance-shelf-note"),
                )
            }
            @Suppress("UNUSED_EXPRESSION")
            shelfRevision
            if (studio.shelf.isEmpty()) {
                Text(
                    Copy.danceShelfEmpty,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = DuckTheme.Type.Caption,
                    modifier = Modifier.testTag("dance-shelf-empty"),
                )
            } else {
                studio.shelf.forEach { dance ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.xs),
                    ) {
                        Text(
                            "${dance.name} · ${dance.steps.size}",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = DuckTheme.Type.Caption,
                            modifier = Modifier.weight(1f).testTag("dance-shelf-${dance.id}"),
                        )
                        ButtonChip(Copy.danceLoad, "dance-load-${dance.id}") {
                            studio.loadFromShelf(dance.id)
                            refresh()
                            shelfRevision += 1
                        }
                        ButtonChip(Copy.danceShare, "dance-share-${dance.id}") {
                            studio.exportDance(dance.id)?.let { text ->
                                val send = Intent(Intent.ACTION_SEND)
                                    .setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, text)
                                context.startActivity(
                                    Intent.createChooser(send, Copy.danceShare),
                                )
                            }
                        }
                        ButtonChip(Copy.danceDelete, "dance-delete-${dance.id}") {
                            studio.deleteFromShelf(dance.id)
                            shelfRevision += 1
                        }
                    }
                }
            }
            ButtonChip(Copy.danceImport, "dance-import") {
                val text = clipboard.getText()?.text.orEmpty()
                shelfNote = if (studio.importDance(text)) {
                    shelfRevision += 1
                    Copy.danceImported
                } else {
                    Copy.danceImportFailed
                }
            }
        }
    }
}
