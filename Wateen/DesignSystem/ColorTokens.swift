import SwiftUI
import UIKit

// MARK: - Atmosphere color system (approved 27 Nov 2026)
//
// A neutral foundation (warm off-white / deep charcoal) with one color family
// per health category. Color always means the same category on every screen,
// and gradients only appear where they carry data: rings, chart lines,
// progress fills, and one atmospheric glow behind the top summary.
// Buttons and ordinary text stay neutral. Views never use raw hex values.

extension Color {
    /// A color that resolves per appearance.
    init(light: UInt32, dark: UInt32, lightAlpha: CGFloat = 1, darkAlpha: CGFloat = 1) {
        self.init(uiColor: UIColor { traits in
            let dark_ = traits.userInterfaceStyle == .dark
            let hex = dark_ ? dark : light
            return UIColor(
                red: CGFloat((hex >> 16) & 0xFF) / 255,
                green: CGFloat((hex >> 8) & 0xFF) / 255,
                blue: CGFloat(hex & 0xFF) / 255,
                alpha: dark_ ? darkAlpha : lightAlpha)
        })
    }

    init(hex: UInt32) { self.init(light: hex, dark: hex) }
}

enum Palette {
    // Foundation
    static let background = Color(light: 0xF6F4F0, dark: 0x0F1012)
    static let surface = Color(light: 0xFFFFFF, dark: 0x1A1B1F)
    static let raised = Color(light: 0xF0EDE8, dark: 0x24252A)
    static let separator = Color(light: 0x17171A, dark: 0xF4F1EC, lightAlpha: 0.08, darkAlpha: 0.07)
    static let track = Color(light: 0x17171A, dark: 0xF4F1EC, lightAlpha: 0.07, darkAlpha: 0.09)

    // Text
    static let textPrimary = Color(light: 0x17171A, dark: 0xF4F1EC)
    static let textSecondary = Color(light: 0x5F5E66, dark: 0xA9A7AE)
    static let textTertiary = Color(light: 0x8C8A93, dark: 0x85838B)

    /// Neutral primary action: ink fill with an inverted label.
    static let ink = textPrimary
    static let onInk = Color(light: 0xFFFFFF, dark: 0x0F1012)

    /// Brand tint (tab bar, links): the AI violet, readable in both modes.
    static let brand = Color(light: 0x5A45D6, dark: 0xB4A2FF)

    // Category text colors: readable on the background (WCAG AA).
    static let recovery = Color(light: 0x0B7F86, dark: 0x5FE0CF)
    static let sleep = Color(light: 0xC2414F, dark: 0xFF9C8A)
    static let hrv = Color(light: 0x5A45D6, dark: 0xB4A2FF)
    static let heartRate = Color(light: 0xB9531A, dark: 0xFFB066)
    static let activity = Color(light: 0x1F62D6, dark: 0x7DBBFF)
    static let nutrition = Color(light: 0x8C6400, dark: 0xFFD36B)
    static let ai = Color(light: 0x5A45D6, dark: 0xB4A2FF)
    static let water = Color(light: 0x0A7AAF, dark: 0x7FD4F5)

    static let caution = Color(light: 0xA86F00, dark: 0xE8B04A)
    static let alert = Color(light: 0xC8373D, dark: 0xFF6B6E)

    // Aliases used by features.
    static let strain = activity
    static let caffeine = nutrition
    /// Sun and daylight share the warm heart-rate family.
    static let sun = heartRate
}

/// Three-stop category gradients, soft to deep. Same in light and dark.
enum CategoryGradient {
    static let recovery = [Color(hex: 0x9BF0D4), Color(hex: 0x3CCFC4), Color(hex: 0x1F9AAE)]
    static let sleep = [Color(hex: 0xFFC59E), Color(hex: 0xFF8C7A), Color(hex: 0xF06292)]
    static let hrv = [Color(hex: 0xC9B8FF), Color(hex: 0x9278FF), Color(hex: 0x5B4BDB)]
    static let heartRate = [Color(hex: 0xFFD27A), Color(hex: 0xFF9A4D), Color(hex: 0xFF6A5C)]
    static let activity = [Color(hex: 0x9EDCFF), Color(hex: 0x4AA8FF), Color(hex: 0x2F6BFF)]
    static let nutrition = [Color(hex: 0xFFE9A0), Color(hex: 0xFFCB57), Color(hex: 0xE9A23B)]
    static let ai = [Color(hex: 0xA98BFF), Color(hex: 0x7C7CFF), Color(hex: 0x4A9BFF)]
    static let water = [Color(hex: 0xB5ECFF), Color(hex: 0x4FC3F7)]

    static let sun = heartRate
    static let caffeine = nutrition

    /// Horizontal, for progress fills and chart lines.
    static func horizontal(_ stops: [Color]) -> LinearGradient {
        LinearGradient(colors: stops, startPoint: .leading, endPoint: .trailing)
    }

    /// Diagonal, for rings and swatches.
    static func diagonal(_ stops: [Color]) -> LinearGradient {
        LinearGradient(colors: stops, startPoint: .topLeading, endPoint: .bottomTrailing)
    }
}

/// The one atmospheric glow per screen: recovery, HRV and sleep colors,
/// blurred behind the top summary. Softer in light mode, where glows go muddy.
struct AtmosphereGlow: View {
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        GeometryReader { geo in
            let w = geo.size.width, h = geo.size.height
            ZStack {
                blob(CategoryGradient.recovery[1], x: 0.22, y: 0.48, rx: 0.40, ry: 0.45, w: w, h: h)
                blob(CategoryGradient.hrv[1], x: 0.78, y: 0.38, rx: 0.38, ry: 0.40, w: w, h: h)
                blob(CategoryGradient.sleep[1], x: 0.55, y: 0.70, rx: 0.30, ry: 0.30, w: w, h: h)
            }
            .blur(radius: 30)
            .opacity(scheme == .dark ? 0.55 : 0.28)
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    private func blob(_ color: Color, x: CGFloat, y: CGFloat, rx: CGFloat, ry: CGFloat, w: CGFloat, h: CGFloat) -> some View {
        Ellipse()
            .fill(RadialGradient(colors: [color, color.opacity(0)], center: .center, startRadius: 0, endRadius: max(rx * w, ry * h) * 0.7))
            .frame(width: rx * w * 2, height: ry * h * 2)
            .position(x: x * w, y: y * h)
    }
}

extension ShapeStyle where Self == Color {
    static var wBackground: Color { Palette.background }
    static var wSurface: Color { Palette.surface }
    static var wRaised: Color { Palette.raised }
    static var wSeparator: Color { Palette.separator }
    static var wTrack: Color { Palette.track }
    static var wText: Color { Palette.textPrimary }
    static var wText2: Color { Palette.textSecondary }
    static var wText3: Color { Palette.textTertiary }
    static var wBrand: Color { Palette.brand }
    static var wInk: Color { Palette.ink }
    static var wOnInk: Color { Palette.onInk }
    static var wStrain: Color { Palette.strain }
    static var wSleep: Color { Palette.sleep }
    static var wWater: Color { Palette.water }
    static var wCaffeine: Color { Palette.caffeine }
    static var wSun: Color { Palette.sun }
    static var wAI: Color { Palette.ai }
}
