package ai.duck.microduck

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * The duck's own lamp on the live stage, bound to `/state.leds.color`.
 *
 * The core already publishes the seven official colours; before this the
 * phone showed them only as words inside a tool sheet (iOS) or not at all
 * (Android), so a child programming "clap -> blue light" saw nothing happen.
 * The dot is scene: it never takes a touch and speaks the colour to TalkBack.
 */
fun ledTone(name: String?): Color = DuckTheme.led(name)

@Composable
fun StageLed(name: String?, modifier: Modifier = Modifier) {
    val color = name ?: return
    Box(
        modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(ledTone(color))
            .semantics { contentDescription = Copy.lightColour(color) }
            .testTag("stage-led"),
    )
}
