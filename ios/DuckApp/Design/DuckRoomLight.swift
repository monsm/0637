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
struct DuckRoomLight: View {
    var night = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var key: Color { night ? .duckLightKeyNight : .duckLightKey }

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
                    .opacity(reduceMotion ? 1 : poolOpacity)
                    .animation(
                        reduceMotion ? nil : .easeInOut(duration: 4.8).repeatForever(autoreverses: true),
                        value: poolOpacity
                    )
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
        .onAppear {
            guard !reduceMotion else { return }
            poolOpacity = 1.0
        }
    }

    @State private var poolOpacity: Double = 0.80
}
