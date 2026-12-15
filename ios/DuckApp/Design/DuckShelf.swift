import SwiftUI

/// Direction A (design-demos/A-complete.html): the Live shell's verbs are
/// objects on the duck's bedside shelf, not floating buttons. One object per
/// verb, same identifiers as the old deck so every test and the focus return
/// keep working.
struct DuckShelfObject<Visual: View>: View {
    let id: String
    let label: String
    /// A real reading the object carries (the bowl's remaining food). Nil for
    /// objects whose label is the whole answer.
    var value: String? = nil
    var focus: DuckStageFocus?
    var focusActive = false
    let stageFocus: AccessibilityFocusState<DuckStageFocus?>.Binding
    var wheee: AnyGesture<Bool>? = nil
    let action: () -> Void
    @ViewBuilder let visual: () -> Visual

    var body: some View {
        Button(action: action) {
            VStack(spacing: DuckSpace.xs) {
                visual()
                    .frame(width: 54, height: 54, alignment: .bottom)
                Text(label)
                    .font(.duckCaption)
                    .foregroundStyle(Color.duckTextPrimary.opacity(0.85))
                    .lineLimit(2)
                    .multilineTextAlignment(.center)
                    .frame(width: 62)
            }
        }
        .buttonStyle(DuckPressStyle())
        .accessibilityLabel(label)
        .modifier(OptionalAccessibilityValue(value: value))
        .accessibilityIdentifier(id)
        .modifier(StageFocusModifier(focus: focus, active: focusActive, binding: stageFocus))
        .modifier(OptionalHoldGesture(gesture: wheee))
    }
}

/// Only the bowl carries a numeric reading; every other gesture keeps the
/// plain label VoiceOver already reads.
private struct OptionalAccessibilityValue: ViewModifier {
    let value: String?

    func body(content: Content) -> some View {
        if let value {
            content.accessibilityValue(value)
        } else {
            content
        }
    }
}

/// The quack object keeps the press-and-hold wheee ride; every other object
/// has no hold gesture, so the shelf stays one behaviour per verb.
private struct OptionalHoldGesture: ViewModifier {
    let gesture: AnyGesture<Bool>?

    func body(content: Content) -> some View {
        if let gesture {
            content.simultaneousGesture(gesture)
        } else {
            content
        }
    }
}

/// The ceramic bowl: the food level IS what is left in the bowl, so a fed
/// duck (hunger 0) shows a full bowl and a starving one shows the crumbs.
/// `hunger` is the core's wire meaning: 0 fed .. 1 starving.
struct DuckBowl: View {
    var hunger: Double

    private var remaining: Double {
        1 - min(max(hunger, 0), 1)
    }

    var body: some View {
        ZStack(alignment: .top) {
            RoundedRectangle(cornerRadius: DuckRadius.control)
                .fill(
                    LinearGradient(
                        colors: [Color.duckCeramic, Color.duckCeramicDeep],
                        startPoint: .top, endPoint: .bottom
                    )
                )
                .frame(width: 54, height: 30)
                .overlay(alignment: .topLeading) {
                    Capsule()
                        .fill(Color.duckCeramicHi)
                        .frame(width: 30, height: 2)
                        .padding(.top, DuckSpace.xs)
                        .padding(.leading, DuckSpace.xs)
                }
                .overlay(alignment: .top) {
                    Capsule()
                        .fill(Color.duckFoodHi)
                        .frame(width: 46, height: max(3, 3 + 9 * remaining))
                        .padding(.top, DuckSpace.xxs)
                }
                .overlay(
                    RoundedRectangle(cornerRadius: DuckRadius.control)
                        .stroke(Color.duckWoodEdge, lineWidth: 1)
                )
        }
        .frame(height: 34, alignment: .bottom)
        .shadow(color: .black.opacity(0.5), radius: 4, y: 3)
    }
}

/// The card box: the skill deck, one amber pip on top.
struct DuckCardBox: View {
    var body: some View {
        ZStack {
            card.rotationEffect(.degrees(-7)).offset(x: -4)
            card.rotationEffect(.degrees(4)).offset(x: 4)
            card
            Diamond().fill(Color.duckAction).frame(width: 8, height: 8)
        }
        .frame(width: 44, height: 54, alignment: .bottom)
        .shadow(color: .black.opacity(0.45), radius: 4, y: 3)
    }

    private var card: some View {
        RoundedRectangle(cornerRadius: DuckRadius.tiny)
            .fill(
                LinearGradient(colors: [Color.duckWoodHi, Color.duckWood, Color.duckWoodDeep],
                               startPoint: .top, endPoint: .bottom)
            )
            .overlay(alignment: .top) {
                Capsule().fill(Color.duckWoodGrain).frame(width: 26, height: 1).padding(.top, DuckSpace.xs)
            }
            .overlay(
                RoundedRectangle(cornerRadius: DuckRadius.tiny)
                    .stroke(Color.duckLightRim.opacity(0.35), lineWidth: 0.75)
            )
            .frame(width: 34, height: 48)
    }
}

struct Diamond: Shape {
    func path(in rect: CGRect) -> Path {
        var path = Path()
        path.move(to: CGPoint(x: rect.midX, y: rect.minY))
        path.addLine(to: CGPoint(x: rect.maxX, y: rect.midY))
        path.addLine(to: CGPoint(x: rect.midX, y: rect.maxY))
        path.addLine(to: CGPoint(x: rect.minX, y: rect.midY))
        path.closeSubpath()
        return path
    }
}

/// The brass bell: quack.
struct DuckBell: View {
    var body: some View {
        ZStack(alignment: .bottom) {
            RoundedRectangle(cornerRadius: DuckRadius.tiny)
                .fill(
                    LinearGradient(
                        colors: [Color.duckBrassHi, Color.duckBrass, Color.duckBrassDeep],
                        startPoint: .topLeading, endPoint: .bottomTrailing
                    )
                )
                .frame(width: 40, height: 34)
                .overlay(alignment: .topLeading) {
                    Capsule().fill(Color.duckBrassRim.opacity(0.5)).frame(width: 24, height: 1.5).padding(.top, DuckSpace.xs).padding(.leading, DuckSpace.xs)
                }
            Circle()
                .fill(
                    LinearGradient(
                        colors: [Color.duckBrassHi, Color.duckBrassDeep],
                        startPoint: .top, endPoint: .bottom
                    )
                )
                .frame(width: 10, height: 10)
                .offset(y: 4)
        }
        .frame(height: 40, alignment: .bottom)
        .shadow(color: .black.opacity(0.5), radius: 4, y: 3)
    }
}

/// The open hand: pick up / put down.
struct DuckHand: View {
    var held: Bool

    var body: some View {
        ZStack(alignment: .bottom) {
            HStack(spacing: DuckSpace.xxs) {
                finger(20); finger(24); finger(22); finger(16)
            }
            .offset(y: -18)
            RoundedRectangle(cornerRadius: DuckRadius.thumb)
                .fill(
                    LinearGradient(
                        colors: [Color.duckCeramic, Color.duckCeramicDeep],
                        startPoint: .top, endPoint: .bottom
                    )
                )
                .frame(width: 36, height: 24)
                .overlay(alignment: .topLeading) {
                    Capsule().fill(Color.duckCeramicHi).frame(width: 20, height: 2).padding(.top, DuckSpace.xxs).padding(.leading, DuckSpace.xxs)
                }
        }
        .frame(width: 44, height: 50, alignment: .bottom)
        .rotationEffect(.degrees(held ? -8 : 0))
        .animation(UIAccessibility.isReduceMotionEnabled ? nil : DuckMotion.quick, value: held)
        .shadow(color: .black.opacity(0.5), radius: 4, y: 3)
    }

    private func finger(_ height: CGFloat) -> some View {
        Capsule()
            .fill(LinearGradient(colors: [Color.duckCeramic, Color.duckCeramicDeep], startPoint: .top, endPoint: .bottom))
            .frame(width: 6, height: height)
            .overlay(alignment: .topLeading) {
                Capsule().fill(Color.duckCeramicHi).frame(width: 3, height: 1).offset(x: 1, y: 2)
            }
    }
}

/// The wooden shelf with the four objects; the cabinet's pull below them is
/// the More verb. Direction A keeps the Live screen at seven controls: four
/// objects, the pull, the wall clock and the brass gauge.
///
/// Two stacked bands, not a board with objects floating over it: the pull's
/// Button frame must not intersect the objects' frames — the XXXL UI test
/// and the Android overlap gate both fail bounds that touch, and a
/// board-wide button made its frame the whole shelf (run 45114023157:
/// duck-feed overlaps duck-more). The wood is the container's background;
/// the height follows the content, so the board can never stretch over the
/// duck the way the greedy minHeight fill did (frame-1.png, run 8ab84b7).
struct DuckShelf: View {
    static let pullHeight: CGFloat = 48

    var hunger: Double
    /// The core's own lamp colour while lit, nil when off. The shelf shows it
    /// as a stage dot; a rule or a dance changes it without any tap here.
    var ledColor: String? = nil
    var carrying: Bool
    var sheetClosed: Bool
    var lastOpener: DuckStageFocus
    let stageFocus: AccessibilityFocusState<DuckStageFocus?>.Binding
    let onFeed: () -> Void
    let onSkills: () -> Void
    let onQuack: () -> Void
    let onGrab: () -> Void
    let onMore: () -> Void
    var wheee: AnyGesture<Bool>? = nil

    private func active(_ focus: DuckStageFocus) -> Bool {
        sheetClosed && focus == lastOpener
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                Spacer(minLength: 0)
                DuckShelfObject(id: "duck-feed", label: Copy.feed,
                                value: Copy.bowlRemaining(
                                    Int(((1 - min(max(hunger, 0), 1)) * 100).rounded())
                                ),
                                focus: .feed,
                                focusActive: active(.feed), stageFocus: stageFocus,
                                action: onFeed) { DuckBowl(hunger: hunger) }
                Spacer(minLength: 0)
                DuckShelfObject(id: "duck-skills", label: Copy.skills, focus: .skills,
                                focusActive: active(.skills), stageFocus: stageFocus,
                                action: onSkills) { DuckCardBox() }
                Spacer(minLength: 0)
                DuckShelfObject(id: "duck-quack", label: Copy.quack, focus: .quack,
                                focusActive: active(.quack), stageFocus: stageFocus,
                                wheee: wheee, action: onQuack) { DuckBell() }
                Spacer(minLength: 0)
                DuckShelfObject(id: "duck-grab",
                                label: carrying ? Copy.putDown : Copy.grab,
                                focus: .grab, focusActive: active(.grab),
                                stageFocus: stageFocus, action: onGrab) {
                    DuckHand(held: carrying)
                }
                Spacer(minLength: 0)
            }
            .padding(.top, DuckSpace.sm)
            .padding(.horizontal, DuckSpace.sm)

            // The cabinet pull: one full-width strip, its own word and dots.
            Button(action: onMore) {
                VStack(spacing: DuckSpace.xxs) {
                    Text(Copy.more)
                        .font(.duckMicro)
                        .foregroundStyle(Color.duckTextPrimary.opacity(0.55))
                    HStack(spacing: DuckSpace.sm) {
                        ForEach(0..<3, id: \.self) { _ in
                            Circle()
                                .fill(Color.duckTextPrimary.opacity(0.4))
                                .frame(width: 3, height: 3)
                        }
                    }
                }
                .frame(maxWidth: .infinity)
                .frame(height: Self.pullHeight)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(Copy.more)
            .accessibilityIdentifier("duck-more")
            .modifier(StageFocusModifier(focus: .more, active: active(.more), binding: stageFocus))
        }
        .frame(maxWidth: .infinity)
        .background(
            LinearGradient(
                colors: [Color.duckWoodHi, Color.duckWood, Color.duckWoodDeep],
                startPoint: .top, endPoint: .bottom
            ),
            in: RoundedRectangle(cornerRadius: DuckRadius.panel)
        )
        .overlay(
            RoundedRectangle(cornerRadius: DuckRadius.panel)
                .stroke(Color.duckWoodEdge, lineWidth: 1)
        )
        .overlay(
            RoundedRectangle(cornerRadius: DuckRadius.panel)
                .stroke(Color.duckLightRim.opacity(0.18), lineWidth: 0.75)
        )
        .overlay(alignment: .top) {
            Capsule()
                .fill(Color.duckLightRim.opacity(0.18))
                .frame(height: 1)
                .padding(.horizontal, DuckSpace.lg)
                .padding(.top, DuckSpace.sm)
        }
        .overlay(alignment: .top) {
            Capsule()
                .fill(Color.duckWoodGrain)
                .frame(height: 1)
                .padding(.horizontal, DuckSpace.xl)
                .padding(.top, DuckSpace.xxxl)
        }
        .overlay(alignment: .topTrailing) {
            if let ledColor {
                Circle()
                    .fill(Color.duckLed(ledColor))
                    .frame(width: 10, height: 10)
                    .overlay(Circle().stroke(Color.black.opacity(0.4), lineWidth: 1))
                    .shadow(color: Color.duckLed(ledColor).opacity(0.8), radius: 6)
                    .padding(DuckSpace.sm)
                    .allowsHitTesting(false)
                    .accessibilityElement()
                    .accessibilityLabel(Copy.lightColour(ledColor))
                    .accessibilityIdentifier("stage-led")
            }
        }
    }
}
