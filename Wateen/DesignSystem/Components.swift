import SwiftUI

// MARK: - Surfaces

/// Opaque card. No border, no shadow: it separates from the page by surface step.
struct Card<Content: View>: View {
    var hero = false
    var padding: CGFloat = Spacing.m
    @ViewBuilder var content: Content

    var body: some View {
        content
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(WCardFill(), in: RoundedRectangle(cornerRadius: hero ? Radius.hero : Radius.card, style: .continuous))
    }
}

/// Whoop-style card fill: a soft top-to-bottom charcoal gradient in dark mode, white in light.
struct WCardFill: ShapeStyle {
    func resolve(in environment: EnvironmentValues) -> LinearGradient {
        LinearGradient(colors: [Palette.cardTop, Palette.cardBottom], startPoint: .top, endPoint: .bottom)
    }
}

/// The page ground: Whoop's charcoal gradient, top to bottom.
struct PageBackground: View {
    var body: some View {
        // Measured stops (pt of 874): 57 #272F34, 357 #181D21, 657 #111517, 850 #0F1213.
        LinearGradient(stops: [.init(color: Palette.pageTop, location: 0.06),
                               .init(color: Palette.pageMid, location: 0.41),
                               .init(color: Palette.pageBottom, location: 0.97)],
                       startPoint: .top, endPoint: .bottom)
            .ignoresSafeArea()
    }
}

/// Labels a number as measured, estimated or calculated, so the user always
/// knows how much to trust it.
struct ClaimTag: View {
    enum Kind: String { case measured = "Measured", estimated = "Estimated", calculated = "Calculated" }
    let kind: Kind
    var body: some View {
        Text(tr(kind.rawValue))
            .font(.caption2.weight(.semibold))
            .foregroundStyle(.wText2)
            .padding(.horizontal, 7)
            .padding(.vertical, 3)
            .background(.wRaised, in: Capsule())
            .accessibilityLabel(tr(kind.rawValue))
    }
}

/// Horizontal progress bar: the gradient fills only the done part.
struct Meter: View {
    let value: Double
    let stops: [Color]
    var height: CGFloat = 8
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(.wTrack)
                Capsule().fill(CategoryGradient.horizontal(stops))
                    .frame(width: max(height, geo.size.width * min(max(value, 0), 1)))
                    .animation(reduceMotion ? .none : .spring(response: 0.5, dampingFraction: 0.8), value: value)
            }
        }
        .frame(height: height)
        .accessibilityHidden(true)
    }
}

// MARK: - Buttons (never gradients)

/// Solid ink with an inverted label. At most one per section.
struct PrimaryButtonStyle: ButtonStyle {
    @Environment(\.isEnabled) private var isEnabled
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(.wOnInk)
            .padding(.vertical, 12)
            .padding(.horizontal, Spacing.m)
            .frame(minHeight: 44)
            .background(.wInk, in: Capsule())
            .opacity(isEnabled ? 1 : 0.4)
            .modifier(PressSquash(isPressed: configuration.isPressed))
    }
}

/// Neutral glass capsule: Liquid Glass on iOS 26, material with a top highlight before that.
struct SecondaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(.wText)
            .padding(.vertical, 10)
            .padding(.horizontal, Spacing.m)
            .frame(minHeight: 44)
            .modifier(GlassCapsule())
            .modifier(PressSquash(isPressed: configuration.isPressed))
    }
}

struct GlassCapsule: ViewModifier {
    @ViewBuilder
    func body(content: Content) -> some View {
        if #available(iOS 26.0, *) {
            content.glassEffect(.regular.interactive(), in: Capsule())
        } else {
            content
                .background(.ultraThinMaterial, in: Capsule())
                .overlay(alignment: .top) {
                    Capsule().stroke(Color.white.opacity(0.35), lineWidth: 1).mask(alignment: .top) {
                        Rectangle().frame(height: 2)
                    }
                }
        }
    }
}

/// Buttons squash to 96% on press with a spring; Reduce Motion turns it off.
struct PressSquash: ViewModifier {
    let isPressed: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    func body(content: Content) -> some View {
        content
            .scaleEffect(isPressed && !reduceMotion ? 0.96 : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.7), value: isPressed)
    }
}

extension ButtonStyle where Self == PrimaryButtonStyle { static var wPrimary: PrimaryButtonStyle { .init() } }
extension ButtonStyle where Self == SecondaryButtonStyle { static var wSecondary: SecondaryButtonStyle { .init() } }

// MARK: - Screen scaffold

/// Standard scrolling screen: page background, gutters, large title.
/// Standard scrolling screen. `glow` puts that screen's one atmosphere behind the top summary.
struct Screen<Content: View>: View {
    let title: String
    var glow: GlowStyle? = nil
    @ViewBuilder var content: Content
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: Spacing.l) { content }
                .padding(.horizontal, Spacing.gutter)
                .padding(.bottom, Spacing.xxl)
        }
        .background { PageBackground() }
        .navigationTitle(tr(title))
    }
}
