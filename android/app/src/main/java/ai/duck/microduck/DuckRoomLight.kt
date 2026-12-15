package ai.duck.microduck

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView

/**
 * The room's light, laid over the rendered stage (docs/UIUX_POLISH_SPEC_2026-12-08
 * §1 principle 1 (light before object), §2 the light system). The renderer paints the room's clear
 * colour; this layer adds what a clear colour cannot — a warm key wash from
 * the upper left, a pool of light on the floor under the duck, and a vignette
 * that keeps the eye on the stage. It sits above the GL surface and never
 * takes a touch.
 *
 * The washes blend with Screen, so they lift the scene instead of veiling it;
 * the vignette blends normally, darkening only the corners.
 *
 * In sleep mode (the night the person put the duck to bed) the key light turns cold.
 */
@Composable
fun RoomLight(night: Boolean, modifier: Modifier = Modifier) {
    val reduceMotion = readReduceMotion(LocalView.current)
    val key = if (night) DuckTheme.LightKeyNight else DuckTheme.LightKey

    // The pool breathes slowly, the way a room's light does. Reduce Motion
    // holds it still.
    val breath by rememberInfiniteTransition(label = "room-pool").animateFloat(
        initialValue = if (reduceMotion) 1f else 0.80f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "room-pool-opacity",
    )

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val reach = maxOf(w, h)

        // The key light: a wide warm wash from the upper left, the lamp the
        // room is lit by.
        drawRect(
            brush = Brush.radialGradient(
                listOf(key.copy(alpha = if (night) 0.22f else 0.30f), Color.Transparent),
                center = Offset(w * 0.16f, h * 0.06f),
                radius = reach * 0.92f,
            ),
            size = size,
            blendMode = BlendMode.Screen,
        )
        // The fill from below: the floor catching the lamp.
        drawRect(
            brush = Brush.radialGradient(
                listOf(DuckTheme.LightFill.copy(alpha = 0.42f), Color.Transparent),
                center = Offset(w * 0.5f, h * 1.02f),
                radius = reach * 0.55f,
            ),
            size = size,
            blendMode = BlendMode.Screen,
        )
        // The pool under the duck: the contact point the whole stage hangs
        // from, breathing with the room.
        // The pool's soft edge: three stacked ovals stand in for the iOS
        // blur — the drawscope has no cheap gaussian, and a hard ellipse
        // would read as a shape, not light.
        val poolAlpha = (if (night) 0.14f else 0.22f) * (if (reduceMotion) 1f else breath)
        listOf(1.00f, 0.55f, 0.28f).forEach { falloff ->
            val grow = 1f + (1f - falloff) * 0.9f
            drawOval(
                brush = Brush.radialGradient(
                    listOf(key.copy(alpha = poolAlpha * falloff), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.72f),
                    radius = w * 0.30f * grow,
                ),
                topLeft = Offset(w * (0.5f - 0.34f * grow), h * (0.72f - 0.085f * grow)),
                size = Size(w * 0.68f * grow, h * 0.17f * grow),
                blendMode = BlendMode.Screen,
            )
        }
        // The vignette: the corners fall away, so the chrome reads as objects
        // in a lit room rather than a flat panel.
        drawRect(
            brush = Brush.radialGradient(
                listOf(Color.Transparent, Color.Black.copy(alpha = if (night) 0.62f else 0.50f)),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = reach * 0.80f,
            ),
            size = size,
        )
    }
}
