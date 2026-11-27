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
            .background(.wSurface, in: RoundedRectangle(cornerRadius: hero ? Radius.hero : Radius.card, style: .continuous))
    }
}

/// Labels a number as measured, estimated or calculated, so the user always
/// knows how much to trust it.
struct ClaimTag: View {
    enum Kind: String { case measured = "Measured", estimated = "Estimated", calculated = "Calculated" }
    let kind: Kind
    var body: some View {
        Text(kind.rawValue)
            .font(.caption2.weight(.semibold))
            .foregroundStyle(.wText2)
            .padding(.horizontal, 7)
            .padding(.vertical, 3)
            .background(.wRaised, in: Capsule())
            .accessibilityLabel("\(kind.rawValue) value")
    }
}

/// Thin horizontal progress meter with a target tick.
struct Meter: View {
    let value: Double
    let tint: Color
    var height: CGFloat = 8
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(.wTrack)
                Capsule().fill(tint)
                    .frame(width: max(height, geo.size.width * min(max(value, 0), 1)))
                    .animation(reduceMotion ? .none : .spring(response: 0.5, dampingFraction: 0.8), value: value)
            }
        }
        .frame(height: height)
        .accessibilityHidden(true)
    }
}

// MARK: - Buttons

/// Lime fill, black label. At most one per section.
struct PrimaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.body.weight(.semibold))
            .foregroundStyle(.wOnAccent)
            .padding(.vertical, 12)
            .padding(.horizontal, Spacing.m)
            .frame(minHeight: 44)
            .background(.wAccentFill, in: RoundedRectangle(cornerRadius: Radius.control, style: .continuous))
            .modifier(PressSquash(isPressed: configuration.isPressed))
    }
}

/// Raised grey. For everything that isn't the one main action.
struct SecondaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(.wText)
            .padding(.vertical, 10)
            .padding(.horizontal, Spacing.s)
            .frame(minHeight: 44)
            .background(.wRaised, in: RoundedRectangle(cornerRadius: Radius.control, style: .continuous))
            .modifier(PressSquash(isPressed: configuration.isPressed))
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
struct Screen<Content: View>: View {
    let title: String
    @ViewBuilder var content: Content
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: Spacing.l) { content }
                .padding(.horizontal, Spacing.gutter)
                .padding(.bottom, Spacing.xxl)
        }
        .background(.wBackground)
        .navigationTitle(title)
    }
}
