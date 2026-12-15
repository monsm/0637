import SwiftUI

/// The one colour table both phones share (UI_TOKENS §7). Every value is a
/// decision from docs/UI_TOKENS.md, not a taste: the warm black of the room,
/// the duck's beak orange as the ONE action accent, a cool blue for data,
/// and three state colours. ProgressKit's old private extension carried
/// these same values since 11-13; this file is where they live now, under
/// the names the whole app already calls.
extension Color {
    /// bg.root #161513 — panels, warm black, not cold blue-black.
    static let duckBgRoot = Color(red: 0.086, green: 0.082, blue: 0.075)
    /// bg.surface #221F1D — cards, overlays, sheets.
    static let duckBgSurface = Color(red: 0.133, green: 0.122, blue: 0.114)
    /// text.primary #F6F1E8 — warm white, never pure white.
    static let duckTextPrimary = Color(red: 0.965, green: 0.945, blue: 0.910)
    /// text.secondary — text.primary at 70% (UI_TOKENS §2.2).
    static var duckTextSecondary: Color { duckTextPrimary.opacity(0.70) }
    /// text.tertiary — text.primary at 50%, the documented floor.
    static var duckTextTertiary: Color { duckTextPrimary.opacity(0.50) }
    /// text.onAccent #1A1208 — the word on a beak-orange chip.
    static let duckOnAccent = Color(red: 0.102, green: 0.071, blue: 0.031)
    /// accent.action #FF8A3D — the ONE action accent (beak-orange, one up
    /// from the 3D material's #FF671F). Selection, checks, primary buttons.
    static let duckAction = Color(red: 1.0, green: 0.541, blue: 0.239)
    /// The duck's own lamp: the seven official colours (core `leds::COLORS`).
    /// One token table, so the stage dot, the palette and the sheet agree.
    static func duckLed(_ name: String) -> Color {
        switch name {
        case "red": return Color(red: 0.918, green: 0.263, blue: 0.208)
        case "green": return Color(red: 0.204, green: 0.780, blue: 0.349)
        case "blue": return Color(red: 0.184, green: 0.482, blue: 1.0)
        case "yellow": return Color(red: 0.961, green: 0.773, blue: 0.259)
        case "cyan": return Color(red: 0.196, green: 0.831, blue: 0.831)
        case "magenta": return Color(red: 0.831, green: 0.357, blue: 0.831)
        case "white": return Color(red: 0.965, green: 0.945, blue: 0.910)
        default: return .clear
        }
    }
    /// accent.data #7FB2D9 — numbers, gauges, the instrument's cool voice.
    static let duckData = Color(red: 0.498, green: 0.698, blue: 0.851)
    /// accent.info #B08FD9 — the time machine and playback.
    static let duckInfo = Color(red: 0.690, green: 0.561, blue: 0.851)
    /// state.good #86D6A4.
    static let duckGood = Color(red: 0.525, green: 0.839, blue: 0.643)
    /// state.warn #E8B45E.
    static let duckWarn = Color(red: 0.910, green: 0.706, blue: 0.369)
    /// state.bad #E8836B.
    static let duckBad = Color(red: 0.910, green: 0.514, blue: 0.420)
    // Direction A (design-demos/A-complete.html): the bedtime shelf's
    // materials — the objects on it are the stage's verbs.
    /// #4E3E2B — the shelf board's light wood.
    static let duckWoodHi = Color(red: 0.306, green: 0.243, blue: 0.169)
    /// #3A2E21 — the board's mid wood.
    static let duckWood = Color(red: 0.227, green: 0.180, blue: 0.129)
    /// #1D1610 — the board's shadow wood (case edges, dark recesses).
    static let duckWoodDeep = Color(red: 0.114, green: 0.086, blue: 0.063)
    /// #EDE6D9 — the ceramic bowl and hand.
    static let duckCeramic = Color(red: 0.929, green: 0.902, blue: 0.851)
    /// #E9B45E — the food in the bowl.
    static let duckFood = Color(red: 0.914, green: 0.706, blue: 0.369)
    /// #C9A45C — brass: bell, clock bob, gauge rim.
    static let duckBrass = Color(red: 0.788, green: 0.643, blue: 0.361)
    /// #8A6A2C — brass in shadow.
    static let duckBrassDeep = Color(red: 0.541, green: 0.416, blue: 0.173)
    // Polish v2 (docs/UIUX_POLISH_SPEC_2026-12-08 §2–3): the light system and
    // the material surfaces every object sits in. One warm key light from
    // upper-left; every highlight, shadow and pool is its consequence.
    /// light.key #FFC98A — the warm key light (morn–dusk). The lit face of
    /// every object and the warm source of the floor pool.
    static let duckLightKey = Color(red: 1.0, green: 0.788, blue: 0.541)
    /// light.key.night #6E8FB8 — the same lamp at night, cold. The one place
    /// colour follows state (sleep / lights out).
    static let duckLightKeyNight = Color(red: 0.431, green: 0.561, blue: 0.722)
    /// light.fill #3A2E22 — the warm-brown fill from below. An object's dark
    /// side is this, never pure black.
    static let duckLightFill = Color(red: 0.227, green: 0.180, blue: 0.133)
    /// light.rim #FFD9A8 — the rim light on an object's edge, lifting it off
    /// the background without an outline.
    static let duckLightRim = Color(red: 1.0, green: 0.851, blue: 0.659)
    /// light.sky #1B1612 — the wall/sky base, warmer and a touch lighter than
    /// bg.root, giving the room a "up".
    static let duckLightSky = Color(red: 0.106, green: 0.086, blue: 0.071)
    /// wood.grain — the wood grain line, a horizontal hairline.
    static let duckWoodGrain = Color.black.opacity(0.16)
    /// wood.edge — the board's outer dark edge, 1 pt, lifting it from bg.
    static let duckWoodEdge = Color.black.opacity(0.40)
    /// brass.hi #E8C98A — brass lit face.
    static let duckBrassHi = Color(red: 0.910, green: 0.788, blue: 0.541)
    /// brass.rim #F0DCA8 — brass rim light, fine, on the outer edge.
    static let duckBrassRim = Color(red: 0.941, green: 0.863, blue: 0.659)
    /// ceramic.hi — the ceramic highlight, a narrow left-upper ellipse.
    static let duckCeramicHi = Color.white.opacity(0.70)
    /// ceramic.deep #B9AE9B — ceramic dark side, the bowl's inner wall.
    static let duckCeramicDeep = Color(red: 0.725, green: 0.682, blue: 0.608)
    /// food.hi #FFD98A — the food grain highlight.
    static let duckFoodHi = Color(red: 1.0, green: 0.851, blue: 0.541)
    /// food.deep #C98A3A — the food grain shadow.
    static let duckFoodDeep = Color(red: 0.788, green: 0.541, blue: 0.227)
    /// fabric.hi #F2E8D8 — fabric lit face, soft top highlight.
    static let duckFabricHi = Color(red: 0.949, green: 0.910, blue: 0.847)
    /// fabric #D8C9B4 — fabric mid (the cushion body).
    static let duckFabric = Color(red: 0.847, green: 0.788, blue: 0.706)
    /// fabric.deep #A89478 — fabric dark, the cushion's edge fold.
    static let duckFabricDeep = Color(red: 0.659, green: 0.580, blue: 0.467)
    /// mirror.hi — the mirror's diagonal highlight band.
    static let duckMirrorHi = Color.white.opacity(0.90)
    /// mirror #C9D6DE — the mirror's cool mid face.
    static let duckMirror = Color(red: 0.788, green: 0.839, blue: 0.871)
    /// mirror.rim #B08FD9 — the mirror frame, the info violet, distinct from brass.
    static let duckMirrorRim = Color(red: 0.690, green: 0.561, blue: 0.851)
    /// The Instrument stage's cold clear colour (STAGE_LOOK §3 look 2):
    /// a stage value, mirrored here so the UI layers behind the 3D view
    /// never invent a second cold black. Renderer keeps its own copy.
    static let duckStageInstrument = Color(red: 0.055, green: 0.075, blue: 0.10)
}

/// type.* — the seven text roles (UI_TOKENS §3) expressed as semantic
/// fonts, so Dynamic Type scales every one of them. The semantic ramp lines
/// up with the token sizes: .title 28, .title3 20, .subheadline 15,
/// .footnote 13, .caption2 11. Chinese keeps the system glyphs (the boss
/// ruled no bundled rounded-CJK face); `rounded` still applies to Latin.
extension Font {
    static let duckDisplay = Font.system(.title, design: .rounded, weight: .semibold)
    static let duckTitle = Font.system(.title3, design: .rounded, weight: .semibold)
    static let duckBody = Font.system(.subheadline, design: .rounded, weight: .regular)
    static let duckLabel = Font.system(.footnote, design: .rounded, weight: .medium)
    static let duckCaption = Font.system(.caption2, design: .rounded, weight: .medium)
    static let duckData = Font.system(.caption2, design: .monospaced, weight: .regular)
    /// Ten-point instrument ticks follow .caption2 so they scale too; the
    /// one-point difference is the price of a working Dynamic Type.
    static let duckMicro = Font.system(.caption2, design: .monospaced, weight: .regular)
}

/// Icon glyphs are geometry, not text: they keep their point size while the
/// words beside them grow. Four sizes, no literals outside this file.
enum DuckIcon {
    static let xs = Font.system(size: 12, weight: .medium)
    static let sm = Font.system(size: 15, weight: .medium)
    static let md = Font.system(size: 18, weight: .medium)
    static let lg = Font.system(size: 22, weight: .medium)
}

/// space.* — the 4-point grid (UI_TOKENS §4). Hand-tuned 1/3/5/9/18 values
/// snap to the nearest step; 0 stays 0.
enum DuckSpace {
    static let xxs: CGFloat = 2
    static let xs: CGFloat = 4
    static let sm: CGFloat = 8
    static let md: CGFloat = 12
    static let lg: CGFloat = 16
    static let xl: CGFloat = 20
    static let xxl: CGFloat = 24
    static let xxxl: CGFloat = 32
}

/// radius.* — one gear per role (UI_TOKENS §4); `tiny` is the 4 pt optical
/// exception for tags and hairlines, so a 3 pt literal never comes back.
enum DuckRadius {
    static let tiny: CGFloat = 4
    static let thumb: CGFloat = 12
    static let control: CGFloat = 14
    static let card: CGFloat = 18
    static let panel: CGFloat = 24
}
