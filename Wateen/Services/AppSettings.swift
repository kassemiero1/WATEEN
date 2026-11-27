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
