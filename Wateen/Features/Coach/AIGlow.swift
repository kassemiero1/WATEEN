import SwiftUI

/// WHOOP's AI button (recordings 11-27-22, 11-43-05): a soft light runs round its
/// edge. A gradient spins behind a thin outline of the button's shape, with a
/// faint blurred copy for the glow. Static with Reduce Motion.
struct AIGlow<S: Shape>: ViewModifier {
    let shape: S
    var lineWidth: CGFloat = 1.4
    /// Off: no light (WHOOP's bar glows only while the AI works).
    var active = true

    func body(content: Content) -> some View {
        content
            .overlay {
                // Only there while on: a spin left running under a hidden light still
                // redrew the app every frame (found 15 Dec 2026 while chasing lag).
                ZStack {
                    if active {
                        AIGlowRing(shape: shape, lineWidth: lineWidth).transition(.opacity)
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
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.colorScheme) private var scheme
    @State private var spin = 0.0

    private var colors: [Color] {
        let a = CategoryGradient.ai
        return [a[2], a[1], a[0], Color.white.opacity(scheme == .dark ? 0.85 : 0.6), a[2].opacity(0.15), a[2].opacity(0.05), a[2]]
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
    }

    private func start() {
        guard !reduceMotion else {
            var t = Transaction(); t.disablesAnimations = true
            withTransaction(t) { spin = 0 }
            return
        }
        spin = 0
        withAnimation(.linear(duration: 4.5).repeatForever(autoreverses: false)) { spin = 360 }
    }
}

extension View {
    func aiGlow<S: Shape>(_ shape: S, lineWidth: CGFloat = 1.4, active: Bool = true) -> some View {
        modifier(AIGlow(shape: shape, lineWidth: lineWidth, active: active))
    }
}

/// The square Coach key used in the dock and on pages without the long bar.
struct CoachKey: View {
    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
        WateenMarkView(size: 38, gradient: true)
            .foregroundStyle(Palette.textPrimary)
            .frame(width: 64, height: 64)
            .background(.ultraThinMaterial, in: shape)
            .overlay(shape.stroke(Color.white.opacity(0.12), lineWidth: 1))
            .aiGlow(shape)
            .contentShape(shape)
    }
}
