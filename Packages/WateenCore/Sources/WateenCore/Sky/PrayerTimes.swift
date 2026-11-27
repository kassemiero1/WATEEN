import Foundation

public enum Prayer: String, CaseIterable, Codable, Sendable, Identifiable {
    case fajr, sunrise, dhuhr, asr, maghrib, isha
    public var id: String { rawValue }

    public var englishName: String {
        switch self {
        case .fajr: "Fajr"
        case .sunrise: "Sunrise"
        case .dhuhr: "Dhuhr"
        case .asr: "Asr"
        case .maghrib: "Maghrib"
        case .isha: "Isha"
        }
    }

    public var arabicName: String {
        switch self {
        case .fajr: "الفجر"
        case .sunrise: "الشروق"
        case .dhuhr: "الظهر"
        case .asr: "العصر"
        case .maghrib: "المغرب"
        case .isha: "العشاء"
        }
    }

    /// Sunrise is shown in the list but is not a prayer.
    public var isPrayer: Bool { self != .sunrise }
}

/// Isha is either an angle below the horizon or a fixed interval after Maghrib.
public enum IshaRule: Hashable, Sendable {
    case angle(Double)
    case minutesAfterMaghrib(Double)
}

/// Minute offsets applied after the astronomy, per prayer.
public struct PrayerAdjustments: Codable, Hashable, Sendable {
    public var fajr = 0.0, sunrise = 0.0, dhuhr = 0.0, asr = 0.0, maghrib = 0.0, isha = 0.0
    public init(fajr: Double = 0, sunrise: Double = 0, dhuhr: Double = 0, asr: Double = 0, maghrib: Double = 0, isha: Double = 0) {
        self.fajr = fajr; self.sunrise = sunrise; self.dhuhr = dhuhr
        self.asr = asr; self.maghrib = maghrib; self.isha = isha
    }
    subscript(_ p: Prayer) -> Double {
        switch p {
        case .fajr: fajr
        case .sunrise: sunrise
        case .dhuhr: dhuhr
        case .asr: asr
        case .maghrib: maghrib
        case .isha: isha
        }
    }
    static func + (a: Self, b: Self) -> Self {
        .init(fajr: a.fajr + b.fajr, sunrise: a.sunrise + b.sunrise, dhuhr: a.dhuhr + b.dhuhr,
              asr: a.asr + b.asr, maghrib: a.maghrib + b.maghrib, isha: a.isha + b.isha)
    }
}

/// Published calculation conventions. Angles follow the Adhan library's definitions.
public enum CalculationMethod: String, CaseIterable, Codable, Sendable, Identifiable {
    case muslimWorldLeague, ummAlQura, egyptian, karachi, northAmerica, dubai, kuwait, qatar, turkey, singapore
    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .muslimWorldLeague: "Muslim World League"
        case .ummAlQura: "Umm al-Qura, Makkah"
        case .egyptian: "Egyptian General Authority"
        case .karachi: "University of Islamic Sciences, Karachi"
        case .northAmerica: "ISNA, North America"
        case .dubai: "Dubai"
        case .kuwait: "Kuwait"
        case .qatar: "Qatar"
        case .turkey: "Diyanet, Turkey"
        case .singapore: "MUIS, Singapore"
        }
    }

    public var fajrAngle: Double {
        switch self {
        case .muslimWorldLeague, .karachi, .kuwait, .qatar, .turkey: 18
        case .ummAlQura: 18.5
        case .egyptian: 19.5
        case .northAmerica: 15
        case .dubai: 18.2
        case .singapore: 20
        }
    }

    public var isha: IshaRule {
        switch self {
        case .muslimWorldLeague, .turkey: .angle(17)
        case .ummAlQura, .qatar: .minutesAfterMaghrib(90)
        case .egyptian, .kuwait: .angle(17.5)
        case .karachi: .angle(18)
        case .northAmerica: .angle(15)
        case .dubai: .angle(18.2)
        case .singapore: .angle(18)
        }
    }

    /// Small built-in offsets some authorities publish (for example Dhuhr a minute after zenith).
    public var builtInAdjustments: PrayerAdjustments {
        switch self {
        case .muslimWorldLeague, .egyptian, .karachi, .northAmerica, .singapore: .init(dhuhr: 1)
        case .dubai: .init(sunrise: -3, dhuhr: 3, asr: 3, maghrib: 3)
        case .turkey: .init(sunrise: -7, dhuhr: 5, asr: 4, maghrib: 7)
        case .ummAlQura, .kuwait, .qatar: .init()
        }
    }
}

public enum AsrMethod: String, CaseIterable, Codable, Sendable, Identifiable {
    /// Shafi'i, Maliki, Hanbali: shadow equals object length.
    case standard
    /// Hanafi: shadow twice the object length.
    case hanafi
    public var id: String { rawValue }
    public var shadowFactor: Double { self == .standard ? 1 : 2 }
    public var displayName: String { self == .standard ? "Standard (Shafi'i, Maliki, Hanbali)" : "Hanafi" }
}

/// How to bound Fajr and Isha where twilight never fully ends (summer at high latitude).
public enum HighLatitudeRule: String, CaseIterable, Codable, Sendable, Identifiable {
    case none, angleBased, oneSeventh, middleOfNight
    public var id: String { rawValue }
    public var displayName: String {
        switch self {
        case .none: "None"
        case .angleBased: "Angle-based"
        case .oneSeventh: "One-seventh of the night"
        case .middleOfNight: "Middle of the night"
        }
    }
}

public struct PrayerSettings: Codable, Hashable, Sendable {
    public var method: CalculationMethod
    public var asr: AsrMethod
    public var highLatitudeRule: HighLatitudeRule
    public var adjustments: PrayerAdjustments

    public init(method: CalculationMethod = .muslimWorldLeague, asr: AsrMethod = .standard,
                highLatitudeRule: HighLatitudeRule = .angleBased, adjustments: PrayerAdjustments = .init()) {
        self.method = method; self.asr = asr
        self.highLatitudeRule = highLatitudeRule; self.adjustments = adjustments
    }
}

/// Prayer times for one civil date at one place, computed entirely on device.
public struct PrayerTimes: Sendable, Equatable {
    public let fajr: Date?
    public let sunrise: Date?
    public let dhuhr: Date
    public let asr: Date?
    public let maghrib: Date?
    public let isha: Date?
    /// Halfway between Maghrib and the next Fajr.
    public let midnight: Date?
    /// Start of the last third of the night (Maghrib to next Fajr).
    public let lastThird: Date?

    /// - Parameters:
    ///   - date: civil year, month and day (in the user's own time zone).
    ///   - isRamadan: Umm al-Qura extends the Isha interval to 120 minutes during Ramadan.
    public init(coordinates: Coordinates, date: DateComponents, settings: PrayerSettings = .init(), isRamadan: Bool = false) {
        let day = SolarDay(coordinates: coordinates, year: date.year!, month: date.month!, day: date.day!)
        let method = settings.method
        let horizon = day.horizonDepression

        // Two passes: the first uses rough guesses, the second refines with the
        // sun's position at the first estimate.
        var fajrH: Double? = 5, sunriseH: Double? = 6, dhuhrH = 12.0
        var asrH: Double? = 13, sunsetH: Double? = 18, ishaH: Double? = 18
        for _ in 0..<2 {
            fajrH = day.time(depression: method.fajrAngle, guess: fajrH ?? 5, beforeNoon: true)
            sunriseH = day.time(depression: horizon, guess: sunriseH ?? 6, beforeNoon: true)
            dhuhrH = day.noon(guess: dhuhrH)
            asrH = day.asr(shadowFactor: settings.asr.shadowFactor, guess: asrH ?? 13)
            sunsetH = day.time(depression: horizon, guess: sunsetH ?? 18, beforeNoon: false)
            if case .angle(let a) = method.isha {
                ishaH = day.time(depression: a, guess: ishaH ?? 18, beforeNoon: false)
            }
        }

        if case .minutesAfterMaghrib(var minutes) = method.isha {
            if isRamadan && method == .ummAlQura { minutes = 120 }
            ishaH = sunsetH.map { $0 + minutes / 60 }
        }

        // High-latitude bounding of Fajr and Isha.
        if let sr = sunriseH, let ss = sunsetH, settings.highLatitudeRule != .none {
            let night = 24 - (ss - sr)
            func portion(_ angle: Double) -> Double {
                switch settings.highLatitudeRule {
                case .angleBased: angle / 60 * night
                case .oneSeventh: night / 7
                case .middleOfNight: night / 2
                case .none: .infinity
                }
            }
            let fajrLimit = portion(method.fajrAngle)
            if fajrH == nil || sr - fajrH! > fajrLimit { fajrH = sr - fajrLimit }
            if case .angle(let a) = method.isha {
                let ishaLimit = portion(a)
                if ishaH == nil || ishaH! - ss > ishaLimit { ishaH = ss + ishaLimit }
            }
        }

        let adj = method.builtInAdjustments + settings.adjustments
        func make(_ h: Double?, _ p: Prayer) -> Date? {
            h.map { day.date(fromLocalMeanHours: $0 + adj[p] / 60).roundedToMinute() }
        }
        fajr = make(fajrH, .fajr)
        sunrise = make(sunriseH, .sunrise)
        dhuhr = make(dhuhrH, .dhuhr)!
        asr = make(asrH, .asr)
        maghrib = make(sunsetH, .maghrib)
        isha = make(ishaH, .isha)

        if let m = maghrib, let f = fajr {
            let night = f.addingTimeInterval(86_400).timeIntervalSince(m)
            midnight = m.addingTimeInterval(night / 2).roundedToMinute()
            lastThird = m.addingTimeInterval(night * 2 / 3).roundedToMinute()
        } else {
            midnight = nil; lastThird = nil
        }
    }

    public func time(for prayer: Prayer) -> Date? {
        switch prayer {
        case .fajr: fajr
        case .sunrise: sunrise
        case .dhuhr: dhuhr
        case .asr: asr
        case .maghrib: maghrib
        case .isha: isha
        }
    }

    /// The first entry (prayer or sunrise) strictly after `date`, if it is still today.
    public func next(after date: Date) -> Prayer? {
        Prayer.allCases.first { (time(for: $0) ?? .distantPast) > date }
    }

    /// The entry whose time window `date` sits in.
    public func current(at date: Date) -> Prayer? {
        Prayer.allCases.last { (time(for: $0) ?? .distantFuture) <= date }
    }
}

public extension PrayerTimes {
    /// Convenience: the civil day that contains `date` in `timeZone`.
    static func day(containing date: Date, in timeZone: TimeZone = .current, at coordinates: Coordinates,
                    settings: PrayerSettings = .init(), isRamadan: Bool = false) -> PrayerTimes {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = timeZone
        let comps = cal.dateComponents([.year, .month, .day], from: date)
        return PrayerTimes(coordinates: coordinates, date: comps, settings: settings, isRamadan: isRamadan)
    }
}
