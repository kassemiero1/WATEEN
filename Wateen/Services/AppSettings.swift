import SwiftUI
import WateenCore

/// User preferences, stored locally with @AppStorage keys.
enum SettingsKey {
    static let method = "prayer.method"
    static let asr = "prayer.asr"
    static let highLatitude = "prayer.highLatitude"
    static let hijriAdjustment = "hijri.adjustment"
    static let hijriAtMaghrib = "hijri.rollsAtMaghrib"
    static let waterGoal = "water.goalML"
    static let caffeineHalfLife = "caffeine.halfLifeHours"
    static let caffeineSleepThreshold = "caffeine.sleepThresholdMG"
}

/// Reads the prayer settings out of @AppStorage in one go.
struct PrayerPreferences: DynamicProperty {
    @AppStorage(SettingsKey.method) var method: CalculationMethod = .muslimWorldLeague
    @AppStorage(SettingsKey.asr) var asr: AsrMethod = .standard
    @AppStorage(SettingsKey.highLatitude) var highLatitude: HighLatitudeRule = .angleBased
    @AppStorage(SettingsKey.hijriAdjustment) var hijriAdjustment = 0
    @AppStorage(SettingsKey.hijriAtMaghrib) var hijriAtMaghrib = true

    var settings: PrayerSettings { .init(method: method, asr: asr, highLatitudeRule: highLatitude) }
}

/// Everything the sky and calendar UI needs for one moment, computed on device.
struct SkySnapshot {
    let now: Date
    let prayers: PrayerTimes
    let sun: SunTimes
    let hijri: HijriDate
    /// Next entry today, or tomorrow's Fajr after Isha.
    let next: (prayer: Prayer, time: Date)?

    init(now: Date, coordinates: Coordinates, prefs: PrayerPreferences) {
        self.now = now
        // Hijri first (without Maghrib rollover) to know if it's Ramadan for Umm al-Qura's Isha.
        let plainHijri = HijriDate(now, adjustmentDays: prefs.hijriAdjustment)
        let today = PrayerTimes.day(containing: now, at: coordinates, settings: prefs.settings, isRamadan: plainHijri.isRamadan)
        prayers = today
        sun = SunTimes.day(containing: now, at: coordinates)
        hijri = HijriDate(now, adjustmentDays: prefs.hijriAdjustment, maghrib: prefs.hijriAtMaghrib ? today.maghrib : nil)

        if let p = today.next(after: now), let t = today.time(for: p) {
            next = (prayer: p, time: t)
        } else {
            let tomorrow = PrayerTimes.day(containing: now.addingTimeInterval(86_400), at: coordinates,
                                           settings: prefs.settings, isRamadan: plainHijri.isRamadan)
            next = tomorrow.fajr.map { (prayer: Prayer.fajr, time: $0) }
        }
    }
}
