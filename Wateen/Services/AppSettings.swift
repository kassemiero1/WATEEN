import SwiftUI
import WateenCore

/// User preferences, stored locally with @AppStorage keys.
enum SettingsKey {
    static let hijriAdjustment = "hijri.adjustment"
    static let hijriAtSunset = "hijri.rollsAtSunset"
    static let waterGoal = "water.goalML"
    static let caffeineHalfLife = "caffeine.halfLifeHours"
    static let caffeineSleepThreshold = "caffeine.sleepThresholdMG"
    static let kcalGoal = "nutrition.kcalGoal"
    static let proteinGoal = "nutrition.proteinGoal"
    static let carbsGoal = "nutrition.carbsGoal"
    static let fatGoal = "nutrition.fatGoal"
}

/// Sun events shown on Today, in order.
enum SunEvent: CaseIterable, Identifiable {
    case firstLight, sunrise, solarNoon, goldenHour, sunset, lastLight
    var id: Self { self }

    var title: String {
        switch self {
        case .firstLight: "First light"
        case .sunrise: "Sunrise"
        case .solarNoon: "Solar noon"
        case .goldenHour: "Golden hour"
        case .sunset: "Sunset"
        case .lastLight: "Last light"
        }
    }

    var symbol: String {
        switch self {
        case .firstLight: "sun.haze"
        case .sunrise: "sunrise.fill"
        case .solarNoon: "sun.max.fill"
        case .goldenHour: "sun.horizon.fill"
        case .sunset: "sunset.fill"
        case .lastLight: "moon.haze"
        }
    }

    func time(in sun: SunTimes) -> Date? {
        switch self {
        case .firstLight: sun.firstLight
        case .sunrise: sun.sunrise
        case .solarNoon: sun.solarNoon
        case .goldenHour: sun.eveningGoldenHourStart
        case .sunset: sun.sunset
        case .lastLight: sun.lastLight
        }
    }
}

/// Everything the sky and calendar UI needs for one moment, computed on device.
struct SkySnapshot {
    let now: Date
    let sun: SunTimes
    let hijri: HijriDate
    /// The next sunrise or sunset (tomorrow's sunrise after dark).
    let next: (event: SunEvent, time: Date)?

    init(now: Date, coordinates: Coordinates, hijriAdjustment: Int, hijriAtSunset: Bool) {
        self.now = now
        sun = SunTimes.day(containing: now, at: coordinates)
        hijri = HijriDate(now, adjustmentDays: hijriAdjustment, sunset: hijriAtSunset ? sun.sunset : nil)

        if let r = sun.sunrise, r > now {
            next = (event: .sunrise, time: r)
        } else if let s = sun.sunset, s > now {
            next = (event: .sunset, time: s)
        } else {
            let tomorrow = SunTimes.day(containing: now.addingTimeInterval(86_400), at: coordinates)
            next = tomorrow.sunrise.map { (event: SunEvent.sunrise, time: $0) }
        }
    }
}
