import UIKit
import SwiftUI
import WateenCore

/// User preferences, stored locally with @AppStorage keys.
enum SettingsKey {
    static let hijriAdjustment = "hijri.adjustment"
    static let waterGoal = "water.goalML"
    static let caffeineHalfLife = "caffeine.halfLifeHours"
    static let caffeineSleepThreshold = "caffeine.sleepThresholdMG"
    static let kcalGoal = "nutrition.kcalGoal"
    static let proteinGoal = "nutrition.proteinGoal"
    static let carbsGoal = "nutrition.carbsGoal"
    static let fatGoal = "nutrition.fatGoal"
}

extension SettingsKey {
    static let appearance = "ui.appearance"
    static let appIcon = "ui.appIcon"
    static let onboarded = "onboarding.done"
    static let sex = "profile.sex"
    static let birthYear = "profile.birthYear"
    static let heightCm = "profile.heightCm"
    static let weightKg = "profile.weightKg"
    static let featureCycle = "feature.cycle"
    static let featureCaffeine = "feature.caffeine"
    static let featureHijri = "feature.hijri"
    static let alarmOn = "alarm.on"
    static let alarmMinutes = "alarm.minutesOfDay"
    static let alarmDays = "alarm.weekdayMask"
    static let alarmStrength = "alarm.strength"
}

/// How hard the band buzzes for the wake alarm.
enum AlarmStrength: String, CaseIterable, Identifiable {
    case gentle, strong
    var id: Self { self }
    var title: String { rawValue.capitalized }
    var pattern: HapticPattern { self == .gentle ? .gentle : .strong }
}

enum Appearance: String, CaseIterable, Identifiable {
    case automatic, light, dark
    var id: Self { self }
    var title: String { rawValue.capitalized }
    var colorScheme: ColorScheme? {
        switch self {
        case .automatic: nil
        case .light: .light
        case .dark: .dark
        }
    }
}

enum Sex: String, CaseIterable, Identifiable {
    case unset, man, woman
    var id: Self { self }
}

/// Home-screen icon. Automatic follows the system's light or dark icon style.
enum AppIconChoice: String, CaseIterable, Identifiable {
    case automatic, light, dark
    var id: Self { self }
    var title: String { rawValue.capitalized }
    /// Name of the alternate icon set in the asset catalog (nil = primary).
    var iconName: String? {
        switch self {
        case .automatic: nil
        case .light: "AppIconLight"
        case .dark: "AppIconDark"
        }
    }
    var preview: String {
        switch self {
        case .automatic, .light: "IconPreviewLight"
        case .dark: "IconPreviewDark"
        }
    }

    @MainActor
    static func apply(_ choice: AppIconChoice) async -> Bool {
        guard UIApplication.shared.supportsAlternateIcons else { return false }
        guard UIApplication.shared.alternateIconName != choice.iconName else { return true }
        do {
            try await UIApplication.shared.setAlternateIconName(choice.iconName)
            return true
        } catch {
            return false
        }
    }
}
