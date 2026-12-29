import SwiftUI

/// WHOOP's AI button (recordings 11-27-22, 11-43-05): a soft light runs round its
/// edge. A gradient spins behind a thin outline of the button's shape, with a
/// faint blurred copy for the glow. Static with Reduce Motion.
struct AIGlow<S: Shape>: ViewModifier {
    let shape: S
    var lineWidth: CGFloat = 1.4
    /// Off: no light (WHOOP's bar glows only while the AI works).
    var active = true
    /// The light runs round only while the Coach thinks; otherwise it holds still
    /// (Mazen, 19 Dec 2026).
    var spinning = true

    func body(content: Content) -> some View {
        content
            .overlay {
                // Only there while on: a spin left running under a hidden light still
                // redrew the app every frame (found 15 Dec 2026 while chasing lag).
                ZStack {
                    if active {
                        AIGlowRing(shape: shape, lineWidth: lineWidth, spinning: spinning).transition(.opacity)
                    }
                }
                .animation(.easeOut(duration: 0.5), value: active)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
            }
    }
}

/// The light itself: a gradient spinning behind a thin outline, with a faint blurred copy.
private struct AIGlowRing<S: Shape>: View {
    let shape: S
    let lineWidth: CGFloat
    let spinning: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.colorScheme) private var scheme
    @State private var spin = 0.0

    private var colors: [Color] {
        let a = CoachTone.violet, b = CoachTone.sky
        return [a, b, b, Color.white.opacity(scheme == .dark ? 0.85 : 0.6), a.opacity(0.15), a.opacity(0.05), a]
    }

    private var ring: some View {
        GeometryReader { g in
            let side = max(g.size.width, g.size.height) * 1.6
            AngularGradient(colors: colors, center: .center)
                .frame(width: side, height: side)
                .rotationEffect(.degrees(spin))
                .position(x: g.size.width / 2, y: g.size.height / 2)
        }
    }

    var body: some View {
        ZStack {
            ring.mask(shape.stroke(lineWidth: lineWidth * 4)).blur(radius: 5).opacity(scheme == .dark ? 0.55 : 0.35)
            ring.mask(shape.stroke(lineWidth: lineWidth))
        }
        .onAppear { start() }
        .onChange(of: reduceMotion) { start() }
        .onChange(of: spinning) { start() }
    }

    private func start() {
        guard spinning, !reduceMotion else {
            var t = Transaction(); t.disablesAnimations = true
            withTransaction(t) { spin = 0 }
            return
        }
        spin = 0
        withAnimation(.linear(duration: 4.5).repeatForever(autoreverses: false)) { spin = 360 }
    }
}

extension View {
    func aiGlow<S: Shape>(_ shape: S, lineWidth: CGFloat = 1.4, active: Bool = true, spinning: Bool = true) -> some View {
        modifier(AIGlow(shape: shape, lineWidth: lineWidth, active: active, spinning: spinning))
    }
}

/// WHOOP's Coach circle and its ground (recording 29 Dec 2026, measured): a thin ring from violet to sky blue over
/// deep navy, the letter in white, on a dark indigo key with a faint violet rim and no light round it.
enum CoachTone {
    static let violet = Color(hex: 0x7D6DFF), sky = Color(hex: 0x66BCF8)
}

struct CoachCircle: View {
    var size: CGFloat = 32
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let dark = scheme == .dark
        ZStack {
            Circle().fill(LinearGradient(colors: dark ? [Color(hex: 0x2D3058), Color(hex: 0x1A2130)] : [Color(hex: 0xEBEAFF), Color(hex: 0xE4F2FE)],
                                         startPoint: .top, endPoint: .bottom))
            Circle().strokeBorder(LinearGradient(colors: [CoachTone.violet, CoachTone.sky], startPoint: .topLeading, endPoint: .bottomTrailing),
                                  lineWidth: max(1.2, size * 0.04))
            WateenMarkView(size: size * 0.55, ring: false)
                .foregroundStyle(Palette.textPrimary)
                .offset(x: size * 0.01, y: size * 0.03)
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

/// The ground of the Coach key and the long Coach bar.
struct CoachSurface: ViewModifier {
    /// Where the circle sits, from the leading edge (nil: the middle): a soft violet light comes from behind it.
    var light: CGFloat?
    @Environment(\.colorScheme) private var scheme
    @Environment(\.layoutDirection) private var direction

    func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: 22, style: .continuous), dark = scheme == .dark
        let x = light.map { direction == .rightToLeft ? 1 - $0 : $0 } ?? 0.5
        content
            .background {
                ZStack {
                    shape.fill(LinearGradient(colors: dark ? [Color(hex: 0x232335), Color(hex: 0x20262E)] : [Color(hex: 0xF6F5FF), Color(hex: 0xF2F7FC)],
                                              startPoint: .topLeading, endPoint: .bottomTrailing))
                    shape.fill(RadialGradient(colors: [CoachTone.violet.opacity(dark ? 0.08 : 0.07), .clear], center: UnitPoint(x: x, y: 0.5), startRadius: 6, endRadius: 40))
                }
            }
            .overlay(shape.strokeBorder(LinearGradient(colors: dark ? [Color(hex: 0x3A375C), Color(hex: 0x2B303A)] : [Color(hex: 0xCFCBF5), Color(hex: 0xD9E2EC)],
                                                       startPoint: .topLeading, endPoint: .bottomTrailing), lineWidth: 1))
            .contentShape(shape)
    }
}

/// The square Coach key used in the dock and on pages without the long bar.
struct CoachKey: View {
    var body: some View {
        CoachCircle()
            .frame(width: 64, height: 64)
            .modifier(CoachSurface())
    }
}
