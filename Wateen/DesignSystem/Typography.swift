import SwiftUI

// MARK: - Type scale (Atmosphere)
//
// SF Pro throughout, tabular numbers on every value, Dynamic Type everywhere.
// Hero metric: Display 46 bold, -3% tracking. Card metric: 28 bold.
// Section: 20 bold. Label: 13 semibold. Color comes from the data, not the type.

enum Spacing {
    static let xxs: CGFloat = 4
    static let xs: CGFloat = 8
    static let s: CGFloat = 10
    static let m: CGFloat = 16
    static let l: CGFloat = 22
    static let xl: CGFloat = 28
    static let xxl: CGFloat = 48
    /// Side margin of every screen.
    static let gutter: CGFloat = 16
}

enum Radius {
    static let hero: CGFloat = 16
    static let card: CGFloat = 14
    static let control: CGFloat = 10
}

enum MetricSize {
    static let hero: CGFloat = 46
    static let card: CGFloat = 28
}

/// Big numbers: "2:14", "142", "1.25 L".
struct MetricText: ViewModifier {
    @ScaledMetric private var size: CGFloat
    init(size: CGFloat) { _size = ScaledMetric(wrappedValue: size, relativeTo: .largeTitle) }
    func body(content: Content) -> some View {
        content
            .font(.system(size: size, weight: .bold))
            .tracking(-0.03 * size)
            .monospacedDigit()
            .lineLimit(1)
            .minimumScaleFactor(0.6)
    }
}

/// Small labels above values: "Daylight left", "In body".
struct CapsLabel: ViewModifier {
    var color: Color = Palette.textSecondary
    func body(content: Content) -> some View {
        content
            .font(.caption.weight(.bold))
            .tracking(1.1)
            // Arabic has no capitals; leave brand names inside it (Apple Health) as written.
            .textCase(AppLanguage.isArabic ? nil : .uppercase)
            .foregroundStyle(color)
    }
}

/// Section headings.
struct SectionTitle: ViewModifier {
    func body(content: Content) -> some View {
        content
            .font(.system(size: 22, weight: .semibold))
            .foregroundStyle(.wText)
            .accessibilityAddTraits(.isHeader)
    }
}

extension View {
    func metric(_ size: CGFloat) -> some View { modifier(MetricText(size: size)) }
    func capsLabel(_ color: Color = Palette.textSecondary) -> some View { modifier(CapsLabel(color: color)) }
    func sectionTitle() -> some View { modifier(SectionTitle()) }
}

/// Whoop-style tracked capital label ("SLEEP", "STRESS MONITOR"). Arabic has no
/// capitals, so it only gets the weight.
struct TrackedCaps: ViewModifier {
    var size: CGFloat = 12
    var color: Color = Palette.textPrimary
    func body(content: Content) -> some View {
        content
            .font(.system(size: AppLanguage.isArabic ? size + 1.5 : size, weight: .bold))
            .tracking(AppLanguage.isArabic ? 0 : size * 0.12)
            // Arabic has no capitals; leave brand names inside it (Apple Health) as written.
            .textCase(AppLanguage.isArabic ? nil : .uppercase)
            .foregroundStyle(color)
            .lineLimit(1)
            .minimumScaleFactor(0.7)
    }
}

extension View {
    func trackedCaps(_ size: CGFloat = 12, color: Color = Palette.textPrimary) -> some View {
        modifier(TrackedCaps(size: size, color: color))
    }
}
