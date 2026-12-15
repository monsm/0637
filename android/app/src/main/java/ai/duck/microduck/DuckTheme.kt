package ai.duck.microduck

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/// The one colour table both phones share (UI_TOKENS §7). Every value here
/// is a decision from docs/UI_TOKENS.md, not a taste: the warm black of the
/// room, the duck's beak orange as the one action accent, a cool blue for
/// data, and three state colours. A composable that needs colour names one
/// of these; one that invents a value breaks the cross-platform promise
/// the ratchet (scripts/check-ui-baseline.py) now counts.
object DuckTheme {
    /// bg.root #161513 — panels, warm black, not cold blue-black.
    val BgRoot = Color(0xFF161513)
    /// bg.surface #221F1D — cards, overlays, sheets.
    val BgSurface = Color(0xFF221F1D)
    /// text.primary #F6F1E8 — warm white, never pure white.
    val TextPrimary = Color(0xFFF6F1E8)
    /// text.onAccent #1A1208 — the word on a beak-orange chip.
    val TextOnAccent = Color(0xFF1A1208)
    /// accent.action #FF8A3D — the ONE action accent (beak-orange, one up
    /// from the 3D material's #FF671F). Selection, checks, primary buttons.
    val AccentAction = Color(0xFFFF8A3D)
    /// accent.data #7FB2D9 — numbers, gauges, the instrument's cool voice.
    val AccentData = Color(0xFF7FB2D9)
    /// accent.info #B08FD9 — the time machine and playback.
    val AccentInfo = Color(0xFFB08FD9)
    /// state.good #86D6A4.
    val StateGood = Color(0xFF86D6A4)
    /// state.warn #E8B45E.
    val StateWarn = Color(0xFFE8B45E)
    /// state.bad #E8836B.
    val StateBad = Color(0xFFE8836B)

    /// The duck's own lamp: the seven official colours (core `leds::COLORS`).
    /// Tokens live here so the stage dot, the palette and the sheet all name
    /// the same value; an unknown/off name is transparent.
    fun led(name: String?): Color = when (name) {
        "red" -> Color(0xFFEA4335)
        "green" -> Color(0xFF34C759)
        "blue" -> Color(0xFF2F7BFF)
        "yellow" -> Color(0xFFF5C542)
        "cyan" -> Color(0xFF32D4D4)
        "magenta" -> Color(0xFFD45BD4)
        "white" -> Color(0xFFF6F1E8)
        else -> Color.Transparent
    }

    // Direction A: the bedtime shelf's materials (design-demos/A-complete.html).
    val WoodHi = Color(0xFF4E3E2B)
    val Wood = Color(0xFF3A2E21)
    val WoodDeep = Color(0xFF1D1610)
    val Ceramic = Color(0xFFEDE6D9)
    val Food = Color(0xFFE9B45E)
    val Brass = Color(0xFFC9A45C)
    val BrassDeep = Color(0xFF8A6A2C)

    // Polish v2 (docs/UIUX_POLISH_SPEC_2026-12-08 §2–3): the light system and
    // the material surfaces every object sits in. One warm key light from
    // upper-left; every highlight, shadow and pool is its consequence.
    /// light.key #FFC98A — the warm key light (morn–dusk).
    val LightKey = Color(0xFFFFC98A)
    /// light.key.night #6E8FB8 — the same lamp at night, cold.
    val LightKeyNight = Color(0xFF6E8FB8)
    /// light.fill #3A2E22 — warm-brown fill from below.
    val LightFill = Color(0xFF3A2E22)
    /// light.rim #FFD9A8 — rim light on an object's edge.
    val LightRim = Color(0xFFFFD9A8)
    /// light.sky #1B1612 — the wall/sky base.
    val LightSky = Color(0xFF1B1612)
    /// wood.grain — the wood grain line.
    val WoodGrain = Color(0x29000000)
    /// wood.edge — the board's outer dark edge.
    val WoodEdge = Color(0x66000000)
    /// brass.hi #E8C98A — brass lit face.
    val BrassHi = Color(0xFFE8C98A)
    /// brass.rim #F0DCA8 — brass rim light.
    val BrassRim = Color(0xFFF0DCA8)
    /// ceramic.hi — the ceramic highlight.
    val CeramicHi = Color(0xB3FFFFFF)
    /// ceramic.deep #B9AE9B — ceramic dark side.
    val CeramicDeep = Color(0xFFB9AE9B)
    /// food.hi #FFD98A — the food grain highlight.
    val FoodHi = Color(0xFFFFD98A)
    /// food.deep #C98A3A — the food grain shadow.
    val FoodDeep = Color(0xFFC98A3A)
    /// fabric.hi #F2E8D8 — fabric lit face.
    val FabricHi = Color(0xFFF2E8D8)
    /// fabric #D8C9B4 — fabric mid.
    val Fabric = Color(0xFFD8C9B4)
    /// fabric.deep #A89478 — fabric dark.
    val FabricDeep = Color(0xFFA89478)
    /// mirror.hi — the mirror's diagonal highlight.
    val MirrorHi = Color(0xE6FFFFFF)
    /// mirror #C9D6DE — the mirror's cool mid face.
    val Mirror = Color(0xFFC9D6DE)
    /// mirror.rim #B08FD9 — the mirror frame.
    val MirrorRim = Color(0xFFB08FD9)

    /// type.* — the seven text roles (UI_TOKENS §3). sp already scales with
    /// the system font scale; fixed dp containers must use heightIn(min).
    object Type {
        val Micro = 10.sp
        val Caption = 11.sp
        val Label = 13.sp
        val Body = 15.sp
        val Title = 20.sp
        val Display = 28.sp
    }

    /// space.* — the 4-point grid (UI_TOKENS §4). Hand-tuned 1/3/5/9/18
    /// values snap to the nearest step; 0 stays 0.
    object Space {
        val xxs = 2.dp
        val xs = 4.dp
        val sm = 8.dp
        val md = 12.dp
        val lg = 16.dp
        val xl = 20.dp
        val xxl = 24.dp
        val xxxl = 32.dp
    }

    /// radius.* — one gear per role (UI_TOKENS §4); tiny is the 4 dp optical
    /// exception for tags and hairlines, so a 3 dp literal never comes back.
    object Radius {
        val tiny = 4.dp
        val thumb = 12.dp
        val control = 14.dp
        val card = 18.dp
        val panel = 24.dp
    }

    /// Icon glyphs are geometry, not text: fixed dp sizes that do not follow
    /// the font scale, so a 52 dp circle never bursts under large type.
    object Icon {
        val xs = 12.dp
        val sm = 15.dp
        val md = 18.dp
        val lg = 22.dp
    }
}
