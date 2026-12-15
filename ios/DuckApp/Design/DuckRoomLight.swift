import SwiftUI

/// The room's light, laid over the rendered stage (docs/UIUX_POLISH_SPEC_2026-12-08
/// §1 principle 1 (light before object), §2 the light system). The renderer paints the room's clear
/// colour; this layer adds what a clear colour cannot — a warm key wash from
/// the upper left, a pool of light on the floor under the duck, and a vignette
/// that keeps the eye on the stage. It sits above the Metal view and never
/// takes a touch.
///
/// The washes blend with `.screen`, so they lift the scene instead of veiling
/// it; the vignette blends normally, darkening only the corners.
///
/// In sleep mode (the night the person put the duck to bed) the key light turns cold.
///
/// The pool's breath is the only part that moves. It used to be a
/// `repeatForever` animation, which redraws the blurred, screen-blended pool
/// on every display frame for as long as the stage is up — the same always-on
/// redraw that pushed Android's frame pacing to 95.75% jank before its twin
/// (`DuckRoomLight.kt`) was rewritten. Both shells now step the breath on the
/// wall clock ten times a second: a 0.20 swing over 4.8 s moves the opacity by
/// well under 0.01 per step, which the eye reads as the same slow breath, and
/// the washes and the vignette are never redrawn by it at all.
struct DuckRoomLight: View {
    var night = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    /// Half a breath, in seconds: dim to bright, as on Android (`BREATH_HALF_S`).
    static let breathHalf: Double = 4.8
    /// How often the breath is re-evaluated, as on Android (`BREATH_STEP_MS`).
    static let breathStep: TimeInterval = 0.1

    /// When this light came up, so the breath starts dim and rises, the way
    /// the old animation did from its 0.80 starting value.
    @State private var start = Date()

    private var key: Color { night ? .duckLightKeyNight : .duckLightKey }

    /// The pool's opacity at `date`: a ping-pong between 0.80 and 1.00 over
    /// [`breathHalf`] each way, eased at both ends. Android eases with
    /// `FastOutSlowInEasing`; a half-cosine is the symmetric ease SwiftUI's
    /// `easeInOut` approximated here before, and both read as one breath.
    static func breath(since start: Date, at date: Date) -> Double {
        let seconds = max(0, date.timeIntervalSince(start))
        let cycle = seconds.truncatingRemainder(dividingBy: breathHalf * 2) / breathHalf
        let leg = cycle <= 1 ? cycle : 2 - cycle
        let eased = 0.5 - 0.5 * cos(Double.pi * leg)
        return 0.80 + 0.20 * eased
    }

    var body: some View {
        GeometryReader { geo in
            let w = geo.size.width
            let h = geo.size.height
            ZStack {
                // The key light: a wide warm wash from the upper left, the
                // lamp the room is lit by.
                RadialGradient(
                    colors: [key.opacity(night ? 0.22 : 0.30), .clear],
                    center: UnitPoint(x: 0.16, y: 0.06),
                    startRadius: 0, endRadius: max(w, h) * 0.92
                )
                .blendMode(.screen)
                // The fill from below: the floor catching the lamp.
                RadialGradient(
                    colors: [Color.duckLightFill.opacity(0.42), .clear],
                    center: UnitPoint(x: 0.5, y: 1.02),
                    startRadius: 0, endRadius: max(w, h) * 0.55
                )
                .blendMode(.screen)
                // The pool under the duck: the contact point the whole stage
                // hangs from, breathing slowly the way a room's light does.
                // Reduce Motion holds it at full strength and never starts
                // the clock.
                if reduceMotion {
                    pool(w: w, h: h)
                } else {
                    TimelineView(.periodic(from: start, by: Self.breathStep)) { context in
                        pool(w: w, h: h)
                            .opacity(Self.breath(since: start, at: context.date))
                    }
                }
                // The vignette: the corners fall away, so the chrome reads as
                // objects in a lit room rather than a flat panel.
                RadialGradient(
                    colors: [.clear, Color.black.opacity(night ? 0.62 : 0.50)],
                    center: .center, startRadius: min(w, h) * 0.28, endRadius: max(w, h) * 0.80
                )
            }
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    /// The pool of light on the floor, without its breath.
    private func pool(w: CGFloat, h: CGFloat) -> some View {
        Ellipse()
            .fill(
                RadialGradient(
                    colors: [key.opacity(night ? 0.14 : 0.22), .clear],
                    center: .center, startRadius: 0, endRadius: w * 0.30
                )
            )
            .frame(width: w * 0.68, height: h * 0.17)
            .position(x: w * 0.5, y: h * 0.72)
            .blur(radius: 14)
            .blendMode(.screen)
    }
}
