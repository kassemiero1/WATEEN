import SwiftUI
import UIKit

// MARK: - Semantic color tokens
//
// Views never use raw colors. They use these roles, so the palette can be
// swapped in one place once it is chosen. Values below are the "Mix" reference
// (dark-first near-black, electric lime accent) and are placeholders.
//
// Rules carried over from the reference:
// - Lime is never text on a light background (1.3:1). In light mode it is only
//   a fill behind dark text; text and icons use `accentInk` instead.
// - Data colors (strain, sleep, recovery, water, caffeine) keep one meaning
//   everywhere and always come with a word or number, never color alone.

extension Color {
    /// A color that resolves per appearance.
    init(light: UInt32, dark: UInt32, alpha: CGFloat = 1) {
        self.init(uiColor: UIColor { traits in
            let hex = traits.userInterfaceStyle == .dark ? dark : light
            return UIColor(
                red: CGFloat((hex >> 16) & 0xFF) / 255,
                green: CGFloat((hex >> 8) & 0xFF) / 255,
                blue: CGFloat(hex & 0xFF) / 255,
                alpha: alpha)
        })
    }

    init(lightRGBA: (UInt32, CGFloat), darkRGBA: (UInt32, CGFloat)) {
        self.init(uiColor: UIColor { traits in
            let (hex, a) = traits.userInterfaceStyle == .dark ? darkRGBA : lightRGBA
            return UIColor(
                red: CGFloat((hex >> 16) & 0xFF) / 255,
                green: CGFloat((hex >> 8) & 0xFF) / 255,
                blue: CGFloat(hex & 0xFF) / 255,
                alpha: a)
        })
    }
}

enum Palette {
    // Surfaces: hierarchy comes from the step base → surface → raised, not shadows.
    static let background = Color(light: 0xF3F4F0, dark: 0x0A0B0C)
    static let surface = Color(light: 0xFFFFFF, dark: 0x141618)
    static let raised = Color(light: 0xECEEE8, dark: 0x1D2023)
    static let separator = Color(lightRGBA: (0x0D0E0F, 0.08), darkRGBA: (0xFFFFFF, 0.07))
    static let track = Color(lightRGBA: (0x0D0E0F, 0.07), darkRGBA: (0xFFFFFF, 0.08))

    // Text
    static let textPrimary = Color(light: 0x0D0E0F, dark: 0xF4F5F2)
    static let textSecondary = Color(light: 0x5C6268, dark: 0x9CA1A6)
    static let textTertiary = Color(light: 0x6A7076, dark: 0x8E949A)

    // Accent
    /// Fill only (buttons, "now" bars, active marks). Same in both modes.
    static let accentFill = Color(light: 0xC8F031, dark: 0xC8F031)
    /// Text, icons and lines that must read on the background.
    static let accentInk = Color(light: 0x4A6300, dark: 0xC8F031)
    /// Label color on top of `accentFill`.
    static let onAccent = Color(light: 0x0D0E0F, dark: 0x0D0E0F)

    // Data colors
    static let strain = Color(light: 0x1F7FD6, dark: 0x4AA8FF)
    static let sleep = Color(light: 0x6A5BE0, dark: 0x9E92FF)
    static let recoveryHigh = Color(light: 0x1E9E5A, dark: 0x34D17A)
    static let recoveryMid = Color(light: 0xB07A12, dark: 0xF6B73C)
    static let recoveryLow = Color(light: 0xD63A2F, dark: 0xFF5A4E)
    static let water = Color(light: 0x0A7FB5, dark: 0x4CC3F2)
    static let caffeine = Color(light: 0x9A5B16, dark: 0xE0A458)
    static let sun = Color(light: 0xB07A12, dark: 0xF6C453)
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
    static var wAccentFill: Color { Palette.accentFill }
    static var wAccentInk: Color { Palette.accentInk }
    static var wOnAccent: Color { Palette.onAccent }
    static var wStrain: Color { Palette.strain }
    static var wSleep: Color { Palette.sleep }
    static var wWater: Color { Palette.water }
    static var wCaffeine: Color { Palette.caffeine }
    static var wSun: Color { Palette.sun }
}
