package ai.duck.microduck

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
 *
 * Only the pool moves (motion.idle: 光池微荡), so only the pool may cost
 * anything per frame. Drawn as one `Canvas` that read the breathing value,
 * the whole light re-recorded on every vsync — five full-surface gradient
 * fills, four of them under Screen — and a draw invalidation here re-records
 * the whole Compose window with it, GL surface or not. That is a tax on every
 * frame the app draws, not a stall, which is exactly the shape the
 * frame-pacing gate measured: jank 61% → 76% → 96% across three runs while the
 * 99th percentile *fell* (250 → 200 ms).
 *
 * So the picture is drawn once, and the breath is the alpha of the pool's own
 * layer, sampled from the wall clock at [BREATH_STEP_MS] instead of following
 * the vsync. A 4.8 s half-cycle needs nothing faster — 20 Hz steps 1% of the
 * range at a time — and a frame now costs one cached-layer composite rather
 * than a display-list rebuild. The phase is `time × …` like [HeartRipple]'s
 * thump, so a dropped frame lands on the right value instead of drifting.
 *
 * One visible consequence, deliberately taken: the pool composites onto the
 * washes source-over instead of Screen. A near-white warm orange over a dark
 * room is `dst·(1 − α·src)` against `dst·(1 − α)` — a few percent at these
 * alphas, and the pool keeps its Screen stacking *inside* the layer, so the
 * three ovals still add up the way they did.
 */
@Composable
fun RoomLight(night: Boolean, modifier: Modifier = Modifier) {
    val reduceMotion = readReduceMotion(LocalView.current)
    val key = if (night) DuckTheme.LightKeyNight else DuckTheme.LightKey

    // The pool breathes slowly, the way a room's light does. Reduce Motion
    // holds it still.
    var breath by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            breath = 1f
            return@LaunchedEffect
        }
        val start = System.nanoTime()
        while (true) {
            val seconds = (System.nanoTime() - start) / 1_000_000_000.0
            // One ping-pong of the 4.8 s breath, then back: 0 → 1 → 0.
            val cycle = (seconds % BREATH_CYCLE_S) / BREATH_HALF_S
            val leg = if (cycle <= 1.0) cycle else 2.0 - cycle
            breath = 0.80f + 0.20f * FastOutSlowInEasing.transform(leg.toFloat())
            kotlinx.coroutines.delay(BREATH_STEP_MS)
        }
    }

    Box(modifier) {
        // The key light and the fill — the room's two washes. Drawn once; only
        // a night/day change re-records them.
        Canvas(Modifier.fillMaxSize()) {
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
        }

        // The pool under the duck: the contact point the whole stage hangs
        // from, breathing with the room. The drawing never changes; the breath
        // is the layer's alpha, read in the layer block so a tick invalidates
        // the layer and nothing else.
        // The pool's soft edge: three stacked ovals stand in for the iOS
        // blur — the drawscope has no cheap gaussian, and a hard ellipse
        // would read as a shape, not light.
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = breath },
        ) {
            val w = size.width
            val h = size.height
            val poolAlpha = if (night) 0.14f else 0.22f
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
        }

        // The vignette: the corners fall away, so the chrome reads as objects
        // in a lit room rather than a flat panel. Above the pool, so it
        // darkens the pool too.
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val reach = maxOf(w, h)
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
}

/** The pool's breath: 4.8 s each way, the period iOS animates. */
private const val BREATH_HALF_S = 4.8
private const val BREATH_CYCLE_S = BREATH_HALF_S * 2.0

/** Ten samples a second: a 0.2 Hz oscillation is smooth at this rate (twenty
 *  samples per half-cycle, each a 1% step), and every tick is one window
 *  frame, so the rate is the whole cost. The green run already carried a 30 Hz
 *  full-surface redraw ([HeartRipple]); the light must not add a second one at
 *  the vsync rate on top of it. */
private const val BREATH_STEP_MS = 100L
