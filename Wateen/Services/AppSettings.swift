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
    static let name = "profile.name"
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
    static let aiProvider = "ai.provider"
    static let aiModel = "ai.model"
    static let aiBaseURL = "ai.baseURL"
    static let aiConnected = "ai.connected"
    static let activity = "profile.activity"
    static let weightGoal = "profile.weightGoal"
    static let cycleStarts = "cycle.starts"
    static let periodLength = "cycle.periodLength"
    static let ramadanMode = "ramadan.mode"
    static let suhoorEnd = "ramadan.suhoorEndMinutes"
    static let iftarTime = "ramadan.iftarMinutes"
    static let sleepNeed = "sleep.needHours"
    static let usualWake = "sleep.usualWakeMinutes"
    static let windDownReminder = "sleep.windDownReminder"
    static let phoneAlarmOn = "alarm.phoneOn"
    static let breathCheck = "alarm.breathCheck"
    static let pendingBreathCheck = "alarm.pendingBreathCheck"
    static let healthSync = "health.sync"
}

enum RamadanMode: String, CaseIterable, Identifiable {
    case automatic, on, off
    var id: Self { self }
    var title: String { rawValue.capitalized }
}

extension SettingsKey {
    /// Age from the stored birth year.
    static var age: Int {
        let year = UserDefaults.standard.object(forKey: birthYear) as? Int ?? 1995
        return max(14, Calendar.current.component(.year, from: .now) - year)
    }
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
    /// "Light (appearance)" keeps it apart from light sleep (خفيف) in the catalog.
    var title: String { self == .light ? "Light (appearance)" : rawValue.capitalized }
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
    /// "Light (appearance)" keeps it apart from light sleep (خفيف) in the catalog.
    var title: String { self == .light ? "Light (appearance)" : rawValue.capitalized }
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
