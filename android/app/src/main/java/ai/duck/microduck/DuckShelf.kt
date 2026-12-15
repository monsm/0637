@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package ai.duck.microduck

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawLine
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Direction A (design-demos/A-complete.html): the Live screen's verbs are
 * objects on the duck's bedside shelf. The board itself is the cabinet pull
 * (More); the wall carries a long wooden clock (time machine) and a brass
 * gauge (readings). Seven controls, the same budget the shipped shell had.
 */

@Composable
private fun ShelfObject(
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    stateDescription: String? = null,
    onClick: () -> Unit,
    visual: @Composable () -> Unit,
) {
    // Polish v2 (UIUX_POLISH_SPEC §4): the object sinks when pressed —
    // scale down and darken, back on a settle — instead of a fade. The
    // interaction source feeds a collectIsPressedAsState.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduce = readReduceMotion(LocalView.current)
    val sink by animateDpAsState(
        targetValue = if (pressed) DuckTheme.Space.xxs else 0.dp,
        animationSpec = DuckMotion.press(),
        label = "shelf-press-sink",
    )
    Column(
        modifier
            .width(64.dp)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            )
            .semantics {
                if (stateDescription != null) {
                    this.stateDescription = stateDescription
                }
            }
            .testTag(tag)
            .padding(vertical = DuckTheme.Space.xs)
            .offset(y = sink)
            .graphicsLayer {
                val down = pressed && !reduce
                scaleX = if (down) 0.94f else 1f
                scaleY = if (down) 0.94f else 1f
                alpha = if (down) 0.78f else 1f
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.xs),
    ) {
        Box(Modifier.size(width = 54.dp, height = 54.dp), contentAlignment = Alignment.BottomCenter) {
            visual()
        }
        Text(
            label,
            color = DuckTheme.TextPrimary.copy(alpha = 0.85f),
            fontSize = DuckTheme.Type.Caption,
            maxLines = 2,
        )
    }
}

@Composable
private fun Bowl(hunger: Double) {
    // hunger 0 means fed: the bowl holds what is left, not the hunger itself.
    val remaining = 1 - hunger.coerceIn(0.0, 1.0)
    Box(
        Modifier
            .width(52.dp)
            .height(30.dp)
            .background(
                Brush.verticalGradient(listOf(DuckTheme.Ceramic, DuckTheme.CeramicDeep)),
                RoundedCornerShape(DuckTheme.Radius.control),
            )
            .border(1.dp, DuckTheme.WoodEdge, RoundedCornerShape(DuckTheme.Radius.control)),
    ) {
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = DuckTheme.Space.xs, vertical = DuckTheme.Space.xxs)
                .width(30.dp)
                .height(2.dp)
                .background(DuckTheme.CeramicHi, CircleShape),
        )
        Box(
            Modifier
                .padding(horizontal = DuckTheme.Space.xs, vertical = DuckTheme.Space.xxs)
                .fillMaxWidth()
                .height((3 + 9 * remaining).dp)
                .background(DuckTheme.FoodHi, CircleShape),
        )
    }
}

@Composable
private fun CardBox() {
    Box(Modifier.size(44.dp)) {
        listOf(-7, 4, 0).forEach { degrees ->
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .size(width = 30.dp, height = 44.dp)
                    .rotate(degrees.toFloat())
                    .background(
                        Brush.verticalGradient(listOf(DuckTheme.WoodHi, DuckTheme.Wood, DuckTheme.WoodDeep)),
                        RoundedCornerShape(DuckTheme.Radius.tiny),
                    )
                    .border(0.75.dp, DuckTheme.LightRim.copy(alpha = 0.35f), RoundedCornerShape(DuckTheme.Radius.tiny)),
            )
        }
        Box(
            Modifier
                .align(Alignment.Center)
                .size(7.dp)
                .rotate(45f)
                .background(DuckTheme.AccentAction),
        )
    }
}

@Composable
private fun Bell() {
    Box(Modifier.size(width = 40.dp, height = 38.dp), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier
                .size(width = 36.dp, height = 32.dp)
                .background(
                    Brush.linearGradient(listOf(DuckTheme.BrassHi, DuckTheme.Brass, DuckTheme.BrassDeep)),
                    RoundedCornerShape(topStart = DuckTheme.Radius.card, topEnd = DuckTheme.Radius.card, bottomEnd = DuckTheme.Radius.tiny, bottomStart = DuckTheme.Radius.tiny),
                ),
        ) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = DuckTheme.Space.xs, vertical = DuckTheme.Space.xs)
                    .width(24.dp)
                    .height(1.5.dp)
                    .background(DuckTheme.BrassRim.copy(alpha = 0.5f), CircleShape),
            )
        }
        Box(
            Modifier
                .size(9.dp)
                .background(
                    Brush.verticalGradient(listOf(DuckTheme.BrassHi, DuckTheme.BrassDeep)),
                    CircleShape,
                ),
        )
    }
}

@Composable
private fun Hand(held: Boolean) {
    Row(
        Modifier
            .size(width = 42.dp, height = 48.dp)
            .rotate(if (held) -8f else 0f),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.xxs),
    ) {
        listOf(16, 20, 18, 13).forEach { h ->
            Box(
                Modifier
                    .width(6.dp)
                    .height(h.dp)
                    .background(
                        Brush.verticalGradient(listOf(DuckTheme.Ceramic, DuckTheme.CeramicDeep)),
                        CircleShape,
                    ),
            ) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(DuckTheme.Space.xxs / 2)
                        .width(3.dp)
                        .height(1.dp)
                        .background(DuckTheme.CeramicHi, CircleShape),
                )
            }
        }
    }
}

@Composable
fun DuckShelf(
    hunger: Double,
    carrying: Boolean,
    onFeed: () -> Unit,
    onSkills: () -> Unit,
    onQuack: () -> Unit,
    onGrab: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The board has the prototype's fixed-height strip (design-demos/
    // A-complete.html `.shelf-board { height: 132px }`): heightIn(min) is a
    // floor, not a ceiling, and the greedy fill let the wood swallow the
    // duck on iOS (identical smoke frames). Here the Column sizes itself to
    // its content, so the board can never stretch over the stage.
    //
    // Two horizontal bands, stacked: the objects above, the cabinet pull
    // below. A centre-placed pull would collide with the skills column at
    // AX3 (font-scale-2.0 dump: 更多 [139,491][163,539] inside the skills
    // object [93,494][157,608]) — the overlap gate fails bounds that touch.
    // Stacking makes the two bands' text rows disjoint by construction.
    val pullHeight = 48.dp
    Column(
        modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(DuckTheme.WoodHi, DuckTheme.Wood, DuckTheme.WoodDeep)),
                RoundedCornerShape(DuckTheme.Radius.panel),
            )
            .border(1.dp, DuckTheme.WoodEdge, RoundedCornerShape(DuckTheme.Radius.panel))
            .drawWithContent {
                drawContent()
                // The board's grain: two hairlines across the top face, the
                // light catching the front edge.
                drawLine(
                    color = DuckTheme.WoodGrain,
                    start = Offset(0f, size.height * 0.12f),
                    end = Offset(size.width, size.height * 0.12f),
                    strokeWidth = 1f,
                )
                drawLine(
                    color = DuckTheme.WoodGrain,
                    start = Offset(0f, size.height * 0.88f),
                    end = Offset(size.width, size.height * 0.88f),
                    strokeWidth = 1f,
                )
                drawLine(
                    color = DuckTheme.LightRim.copy(alpha = 0.18f),
                    start = Offset(0f, 1f),
                    end = Offset(size.width, 1f),
                    strokeWidth = 1f,
                )
            },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = DuckTheme.Space.sm, start = DuckTheme.Space.sm, end = DuckTheme.Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            ShelfObject(
                Copy.feed,
                "duck-feed",
                stateDescription = Copy.bowlRemaining(
                    ((1 - hunger.coerceIn(0.0, 1.0)) * 100).toInt(),
                ),
                onClick = onFeed,
            ) { Bowl(hunger) }
            ShelfObject(Copy.skills, "duck-skills", onClick = onSkills) { CardBox() }
            ShelfObject(Copy.quack, "duck-quack", onClick = onQuack) { Bell() }
            ShelfObject(
                if (carrying) Copy.putDown else Copy.grab,
                "duck-grab",
                onClick = onGrab,
            ) { Hand(carrying) }
        }
        // The cabinet pull: the whole strip is the More target, word and
        // dots centred in it. LocalIndication — the press must ripple.
        Column(
            Modifier
                .fillMaxWidth()
                .height(pullHeight)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClickLabel = Copy.more,
                    onClick = onMore,
                )
                // uiautomator only reports the tag on nodes that carry their
                // own semantics: without the merge, Compose folds this pull
                // into its children and the smoke taps a label with no
                // clickable behind it.
                .semantics(mergeDescendants = true) {}
                .testTag("duck-more"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DuckTheme.Space.xxs, Alignment.CenterVertically),
        ) {
            Text(Copy.more, color = DuckTheme.TextPrimary.copy(alpha = 0.55f), fontSize = DuckTheme.Type.Micro)
            Row(horizontalArrangement = Arrangement.spacedBy(DuckTheme.Space.sm)) {
                repeat(3) {
                    Box(Modifier.size(3.dp).background(DuckTheme.TextPrimary.copy(alpha = 0.4f), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun WallObject(
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = label,
                onLongClickLabel = if (onLongClick != null) Copy.freeze else null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            // uiautomator only reports testTag on nodes that carry their own
            // semantics: without the merge, Compose folds this clickable Box
            // into its children and the smoke's tap_tag finds nothing.
            .semantics(mergeDescendants = true) {}
            .testTag(tag)
            ,
    ) {
        content()
    }
}

/// The long wooden clock: tap = time machine, hold = freeze.
@Composable
fun DuckWallClock(
    onOpen: () -> Unit,
    onHold: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WallObject(Copy.time, "duck-time", modifier, onLongClick = onHold, onClick = onOpen) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .width(30.dp)
                    .height(64.dp)
                    .background(
                        Brush.verticalGradient(listOf(DuckTheme.WoodHi, DuckTheme.Wood, DuckTheme.WoodDeep)),
                        RoundedCornerShape(DuckTheme.Radius.tiny),
                    )
                    .border(1.dp, DuckTheme.WoodEdge, RoundedCornerShape(DuckTheme.Radius.tiny))
                    .border(0.75.dp, DuckTheme.LightRim.copy(alpha = 0.35f), RoundedCornerShape(DuckTheme.Radius.tiny)),
            ) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .width(22.dp)
                        .height(1.dp)
                        .background(DuckTheme.WoodGrain)
                        .offset(y = DuckTheme.Space.xs / 2),
                )
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .width(18.dp)
                        .height(1.dp)
                        .background(DuckTheme.WoodGrain)
                        .offset(y = DuckTheme.Space.sm / 2 + DuckTheme.Space.xxs),
                )
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .width(18.dp)
                        .height(46.dp)
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(DuckTheme.Radius.tiny)),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    repeat(12) { index ->
                        Box(
                            Modifier
                                .width(if (index % 3 == 0) 20.dp else 18.dp)
                                .height(if (index % 3 == 0) 1.5.dp else 1.dp)
                                .background(
                                    DuckTheme.TextPrimary.copy(alpha = if (index % 3 == 0) 0.45f else 0.26f),
                                ),
                        )
                    }
                }
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = 30.dp)
                        .width(24.dp)
                        .height(3.dp)
                        .background(
                            Brush.horizontalGradient(listOf(DuckTheme.AccentAction, DuckTheme.FoodDeep)),
                            RoundedCornerShape(DuckTheme.Radius.tiny),
                        ),
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = DuckTheme.Space.xs)
                        .size(7.dp)
                        .background(
                            Brush.verticalGradient(listOf(DuckTheme.BrassHi, DuckTheme.BrassDeep)),
                            CircleShape,
                        ),
                )
            }
            Text(
                Copy.wallClock,
                color = DuckTheme.TextPrimary.copy(alpha = 0.5f),
                fontSize = DuckTheme.Type.Micro,
                maxLines = 1,
            )
        }
    }
}

/// The brass gauge: the readings surface. Polish v2: a wood edge, a brass
/// rim, a denser tick ring and a lit needle.
@Composable
fun DuckWallGauge(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    WallObject(Copy.readings, "duck-readings", modifier, onClick = onOpen) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(44.dp)
                    .background(
                        Brush.radialGradient(listOf(DuckTheme.WoodDeep, Color.Black.copy(alpha = 0.9f))),
                        CircleShape,
                    )
                    .border(1.5.dp, DuckTheme.WoodEdge, CircleShape)
                    .border(2.dp, DuckTheme.BrassRim, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .drawWithContent {
                            val radius = size.minDimension / 2f - 4.dp.toPx()
                            for (i in 0 until 24) {
                                val rad = (i * 15f * Math.PI / 180f).toFloat()
                                val len = if (i % 6 == 0) 4.dp.toPx() else 2.dp.toPx()
                                drawLine(
                                    color = DuckTheme.TextPrimary.copy(alpha = if (i % 6 == 0) 0.45f else 0.24f),
                                    start = Offset(center.x + kotlin.math.cos(rad) * (radius - len), center.y + kotlin.math.sin(rad) * (radius - len)),
                                    end = Offset(center.x + kotlin.math.cos(rad) * radius, center.y + kotlin.math.sin(rad) * radius),
                                    strokeWidth = 1f,
                                )
                            }
                        },
                )
                // Two needles: brass for pressure, amber for the room.
                Box(Modifier.width(1.5.dp).height(13.dp).rotate(24f).background(DuckTheme.BrassHi))
                Box(Modifier.width(1.dp).height(10.dp).rotate(-38f).background(DuckTheme.AccentAction.copy(alpha = 0.85f)))
                Box(
                    Modifier
                        .size(5.dp)
                        .background(Brush.verticalGradient(listOf(DuckTheme.BrassHi, DuckTheme.BrassDeep)), CircleShape),
                )
            }
            Text(
                Copy.readings,
                color = DuckTheme.TextPrimary.copy(alpha = 0.5f),
                fontSize = DuckTheme.Type.Micro,
                maxLines = 1,
            )
        }
    }
}
