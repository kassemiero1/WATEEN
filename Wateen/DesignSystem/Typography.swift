import SwiftUI

// MARK: - Type scale
//
// All SF Pro. Big numbers use the compressed width, black weight and italic,
// which gives the athletic "race clock" feel. Section headings use the
// condensed width. Everything scales with Dynamic Type.

enum Spacing {
    static let xxs: CGFloat = 4
    static let xs: CGFloat = 8
    static let s: CGFloat = 12
    static let m: CGFloat = 16
    static let l: CGFloat = 24
    static let xl: CGFloat = 32
    static let xxl: CGFloat = 48
    /// Side margin of every screen.
    static let gutter: CGFloat = 20
}

enum Radius {
    // Concentric: hero 26, cards 22, controls inside cards 14.
    static let hero: CGFloat = 26
    static let card: CGFloat = 22
    static let control: CGFloat = 14
}

/// Hero numbers: "1:42", "142", "82%".
struct MetricText: ViewModifier {
    @ScaledMetric(relativeTo: .largeTitle) private var size: CGFloat
    init(size: CGFloat) { _size = ScaledMetric(wrappedValue: size, relativeTo: .largeTitle) }
    func body(content: Content) -> some View {
        content
            .font(.system(size: size, weight: .black).width(.compressed).italic())
            .monospacedDigit()
            .lineLimit(1)
            .minimumScaleFactor(0.6)
    }
}

/// Tracked uppercase labels: "NEXT PRAYER", "IN BODY".
struct CapsLabel: ViewModifier {
    var color: Color = Palette.textSecondary
    func body(content: Content) -> some View {
        content
            .font(.caption.weight(.semibold))
            .tracking(1.1)
            .textCase(.uppercase)
            .foregroundStyle(color)
    }
}

/// Condensed heavy section titles.
struct SectionTitle: ViewModifier {
    func body(content: Content) -> some View {
        content
            .font(.title3.weight(.heavy).width(.condensed))
            .textCase(.uppercase)
            .foregroundStyle(.wText)
            .accessibilityAddTraits(.isHeader)
    }
}

extension View {
    func metric(_ size: CGFloat) -> some View { modifier(MetricText(size: size)) }
    func capsLabel(_ color: Color = Palette.textSecondary) -> some View { modifier(CapsLabel(color: color)) }
    func sectionTitle() -> some View { modifier(SectionTitle()) }
}
