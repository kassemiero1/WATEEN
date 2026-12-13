import Foundation

// MARK: - Baselines, recovery and strain (estimates)
//
// Baseline: mean and SD of the last up to 30 nights (needs 3+). HRV is
// compared on ln(RMSSD), the usual way to normalise it (Plews et al. 2013).
//
// Recovery (1-99), shaped like WHOOP's (13 Dec 2026, approved by Mazen): fitted on
// his Whoop export, where recovery follows HRV against your normal and sleep
// performance; resting HR moves it only a little.
//   recovery = clamp(55 + 83.5 * (ln RMSSD - usual ln RMSSD)
//                       - 0.5 * (resting HR - usual)
//                       + 0.82 * (sleep performance % - 65), 1, 99)
//   sleep performance = asleep / that night's own need (SleepNeed), at most 100 %
// Replayed on his band nights 6-13 Dec it missed Whoop by 6.5 points on average
// (9 against a flat 8 h need);
// the old z-score blend (0.55 HRV, 0.25 RHR, 0.20 sleep) missed by 14 and read
// low most days, because it barely counted sleep.
// Strain (0-21): Banister TRIMP (1991) per minute,
//   TRIMP = sum(minutes * HRr * a * e^(b * HRr)), HRr = (HR - rest)/(max - rest)
//   a, b = 0.64, 1.92 for men; 0.86, 1.67 for women
// mapped to 0-21 on a log curve fitted to Whoop's numbers; see
// StrainScore.fromTrimp. Max HR and
// zones come from HeartZones (Karvonen; the user's max HR, else Tanaka).

public struct Baseline: Sendable, Equatable {
    public let nights: Int
    /// Good nights with HRV, and with resting heart rate (each needs 3).
    public let hrvNights: Int
    public let rhrNights: Int
    public let lnRMSSD: (mean: Double, sd: Double)?
    public let restingHR: (mean: Double, sd: Double)?
    /// Usual deep-sleep floor, for strain, zones, calories, stress and activities
    /// (see SleepNight.effortHR). Falls back to the resting HR mean.
    public let effortRestingHR: Double?
    public let skinTemp: Double?

    public static func == (a: Baseline, b: Baseline) -> Bool { a.nights == b.nights }

    public init(history: [SleepNight]) {
        let recent = Array(history.filter { !$0.lowQuality }.suffix(30))
        nights = recent.count
        let ln = recent.compactMap(\.rmssd).filter { $0 > 0 }.map { log($0) }
        let rhr = recent.compactMap(\.restingHR)
        hrvNights = ln.count
        rhrNights = rhr.count
        func pair(_ x: [Double]) -> (Double, Double)? {
            guard x.count >= 3, let m = Stats.mean(x), let s = Stats.sd(x) else { return nil }
            return (m, max(s, 0.01))
        }
        lnRMSSD = pair(ln).map { (mean: $0.0, sd: max($0.1, 0.05)) }
        restingHR = pair(rhr).map { (mean: $0.0, sd: max($0.1, 1)) }
        let effort = recent.compactMap(\.effortRestHR)
        effortRestingHR = effort.count >= 3 ? Stats.mean(effort) : nil
        // Like HRV and resting HR, a temperature baseline needs 3 nights: with
        // one night the change read 0.0° (5-6 Dec 2026). Live-only nights
        // carry no band temperature, so they don't count.
        let temps = recent.filter { $0.liveOnly != true }.compactMap(\.skinTemp)
        skinTemp = temps.count >= 3 ? Stats.mean(temps) : nil
    }

    public var isReady: Bool { lnRMSSD != nil && restingHR != nil }
}

public struct RecoveryScore: Sendable, Equatable {
    public private(set) var score: Int
    public let hrvZ: Double
    public let rhrZ: Double
    public let sleepScore: Double
    /// Asleep / need, 0-100 %.
    public let sleepPerformance: Double
    /// Skin temperature vs baseline, °C.
    public let tempDelta: Double?
    let hrvPoints: Double, rhrPoints: Double, sleepPoints: Double
    /// Points per unit: ln RMSSD above your usual, bpm above your usual, sleep performance %.
    public static let hrvWeight = 83.5, rhrWeight = -0.5, sleepWeight = 0.82
    /// Sleep performance that adds nothing (55 at your usual HRV and resting HR).
    public static let sleepPivot = 65.0
    /// Wateen's own score, before any bake-off method replaced it.
    public let ownScore: Int

    public init?(night: SleepNight, baseline: Baseline, sleepNeedHours: Double) {
        guard !night.lowQuality, let h = baseline.lnRMSSD, let r = baseline.restingHR,
              let rmssd = night.rmssd, rmssd > 0, let rhr = night.restingHR else { return nil }
        hrvZ = (log(rmssd) - h.mean) / h.sd
        rhrZ = (rhr - r.mean) / r.sd
        sleepScore = min(1, max(-2, (night.asleepMinutes / 60 / sleepNeedHours - 0.85) / 0.15))
        sleepPerformance = min(100, night.asleepMinutes / 60 / max(1, sleepNeedHours) * 100)
        hrvPoints = Self.hrvWeight * (log(rmssd) - h.mean)
        rhrPoints = Self.rhrWeight * (rhr - r.mean)
        sleepPoints = Self.sleepWeight * (sleepPerformance - Self.sleepPivot)
        score = Int(min(99, max(1, (Double(Self.neutral) + hrvPoints + rhrPoints + sleepPoints).rounded())))
        ownScore = score
        tempDelta = night.skinTemp.flatMap { t in baseline.skinTemp.map { t - $0 } }
    }

    /// The same drivers with another method's score (bake-off).
    public func overriding(score s: Int) -> RecoveryScore {
        var c = self; c.score = min(99, max(1, s)); return c
    }

    /// What moved the score, in points around the neutral 55 (Wateen's own method).
    /// The points add up to ownScore - 55 (before the 1-99 limits).
    public struct Driver: Sendable, Equatable, Identifiable {
        public enum Kind: String, Sendable { case hrv, restingHR, sleep }
        public let kind: Kind
        /// Points added to (or taken from) the score.
        public let points: Double
        /// Standard deviations from the personal baseline (sleep: the 0.85-of-need scale).
        public let z: Double
        public var id: String { kind.rawValue }
    }

    public static let neutral = 55

    public var drivers: [Driver] {
        [Driver(kind: .hrv, points: hrvPoints, z: hrvZ),
         Driver(kind: .restingHR, points: rhrPoints, z: rhrZ),
         Driver(kind: .sleep, points: sleepPoints, z: sleepScore)]
    }

    /// True when the shown score is Wateen's own method (so the drivers explain it exactly).
    public var isOwnMethod: Bool { score == ownScore }

    public enum Level: String, Sendable { case low, medium, high }
    public var level: Level { score >= 67 ? .high : score >= 34 ? .medium : .low }
}

public struct StrainScore: Sendable, Equatable {
    public private(set) var strain: Double
    public let trimp: Double
    /// Minutes in zones 1-5 (50-60 ... 90-100 % of heart-rate reserve, or the user's manual zones).
    public let zoneMinutes: [Double]
    public let maxHR: Double
    public let zones: HeartZones
    /// Strain from Banister TRIMP: 2.55 × ln(1 + TRIMP / 2.5) + 0.0025 × TRIMP, capped at 21.
    ///
    /// Whoop describes strain as logarithmic: light days still reach 4-5 and
    /// every extra point takes more load. The earlier curve, 4.6 × ln(1 + TRIMP / 10),
    /// matched Whoop's morning strain but read whole days about 2.6 high on
    /// Mazen's band (Dec 2026, 6 days: 16.5 vs 13.3, 16.0 vs 13.1, 15.3 vs 12.1)
    /// and single activities about 0.6 low. This curve was fitted to Whoop's own
    /// numbers for those 6 days, 12 activities and 3 mornings: days now read
    /// within about 0.8 (one very long day, 12 Dec, 2.6 low), activities within
    /// 0.3, mornings within 0.6. The small straight part keeps very long, hard
    /// days climbing toward 21 (about 18.7 at TRIMP 1200).
    static let k = 2.55, c = 2.5, slope = 0.0025

    public static func fromTrimp(_ t: Double) -> Double {
        let t = max(0, t)
        return (min(21, k * log(1 + t / c) + slope * t) * 10).rounded() / 10
    }

    /// TRIMP needed for a strain (inverse of fromTrimp, by bisection).
    public static func trimp(forStrain s: Double) -> Double {
        let s = min(21, max(0, s))
        var lo = 0.0, hi = 20_000.0
        for _ in 0..<60 {
            let mid = (lo + hi) / 2
            if k * log(1 + mid / c) + slope * mid < s { lo = mid } else { hi = mid }
        }
        return (lo + hi) / 2
    }

    /// - Parameter zones: the user's zones; nil uses resting HR and the age formula.
    public init(epochs: [Epoch], restingHR: Double, age: Int, female: Bool, zones: HeartZones? = nil) {
        let z = zones ?? HeartZones(restingHR: restingHR, maxHR: HeartZones.ageMax(age: age))
        let hrMax = z.maxHR
        maxHR = hrMax
        self.zones = z
        let a = female ? 0.86 : 0.64, b = female ? 1.67 : 1.92
        var t = 0.0
        var mins = [Double](repeating: 0, count: 5)
        for e in epochs {
            guard let hr = e.bpm else { continue }
            let minutes = Epoch.length / 60
            let hrr = max(0, min(1, (hr - restingHR) / max(1, hrMax - restingHR)))
            t += minutes * hrr * a * exp(b * hrr)
            if let i = z.zone(for: hr) { mins[i] += minutes }
        }
        trimp = t
        strain = StrainScore.fromTrimp(t)
        zoneMinutes = mins
    }

    /// The same zones with another method's strain (bake-off).
    public func overriding(strain s: Double) -> StrainScore {
        var c = self; c.strain = (min(21, max(0, s)) * 10).rounded() / 10; return c
    }
}

/// A night's sleep need (estimate), shaped like Whoop's:
///   need = baseline + debt + strain part - naps
/// Fitted to Mazen's Whoop export (Dec 2026, 11 nights; within about a minute):
///   strain part = 1.6 × e^(strain / 4.6) minutes for the day before the night
///                 (about 14 min at strain 10, 33 at 14, 80 at 18),
///   debt        = last night's shortfall against the baseline, at most 2 h 7 m
///                 (Whoop showed 93-127 min after short nights, 0 after full ones),
///   naps        = every minute napped that day comes off.
/// e.g. 13 Dec: 7:43 baseline + 2:07 debt + 1:18 for strain 17.9 = 11:08 (Whoop 11:08).
/// The need never drops more than an hour under the baseline.
public enum SleepNeed {
    /// - Parameters:
    ///   - strain: strain of the day before the night.
    ///   - recentNights: nights before this one, oldest first; only the last counts for debt.
    ///   - napMinutes: minutes napped on the day before the night.
    public static func hours(base: Double, strain: Double?, recentNights: [SleepNight], napMinutes: Double = 0) -> Double {
        let p = parts(base: base, strain: strain, recentNights: recentNights)
        return max(base - 1, base + p.strain + p.debt - max(0, napMinutes) / 60)
    }

    /// What the need adds to your baseline, in hours (shown on the Sleep page's Hours vs. Needed breakdown).
    public static func parts(base: Double, strain: Double?, recentNights: [SleepNight]) -> (strain: Double, debt: Double) {
        let s = strain.map { 1.6 * exp(min(21, max(0, $0)) / 4.6) / 60 } ?? 0
        let debt = recentNights.last.map { min(maxDebtHours, max(0, base - $0.asleepMinutes / 60)) } ?? 0
        return (s, debt)
    }

    public static let maxDebtHours = 127.0 / 60
}

/// Recovery for each night against the nights before it (needs 3 earlier nights).
public enum RecoveryHistory {
    public static func scores(nights: [SleepNight], sleepNeedHours: Double) -> [(night: SleepNight, score: RecoveryScore)] {
        scores(nights: nights) { _ in sleepNeedHours }
    }

    /// With each night's own sleep need (see SleepNeed), as Whoop scores it.
    public static func scores(nights: [SleepNight], need: (SleepNight) -> Double) -> [(night: SleepNight, score: RecoveryScore)] {
        let sorted = nights.sorted { $0.outOfBed < $1.outOfBed }
        var out: [(SleepNight, RecoveryScore)] = []
        for i in sorted.indices {
            let base = Baseline(history: Array(sorted[..<i]))
            if let s = RecoveryScore(night: sorted[i], baseline: base, sleepNeedHours: need(sorted[i])) { out.append((sorted[i], s)) }
        }
        return out.map { (night: $0.0, score: $0.1) }
    }
}

/// One day's summary, kept for 7-day charts.
public struct DaySummary: Codable, Hashable, Sendable {
    public var day: Date
    public var strain: Double?
    public var recovery: Int?
    public var source: String?
    /// Steps and calories burned that day (band, estimate). Older files don't have them.
    public var steps: Int?
    public var kcal: Double?
    public init(day: Date, strain: Double?, recovery: Int?, source: String? = nil, steps: Int? = nil, kcal: Double? = nil) {
        self.day = day; self.strain = strain; self.recovery = recovery; self.source = source
        self.steps = steps; self.kcal = kcal
    }
}

// MARK: - Cycle-aware baseline
//
// HRV tends to dip and resting HR to rise in the luteal phase. When cycle data
// exists, tonight is compared with nights from the same half of the cycle
// (luteal vs the rest), so a normal luteal dip isn't read as poor recovery.
// Falls back to the full baseline until the matching half has 3+ nights.
extension Baseline {
    public static func cycleAware(history: [SleepNight], cycle: CycleModel, tonight: Date) -> (baseline: Baseline, matched: Bool) {
        guard let phase = cycle.phase(on: tonight) else { return (Baseline(history: history), false) }
        let luteal = phase == .luteal
        let same = history.filter { n in cycle.phase(on: n.inBed).map { ($0 == .luteal) == luteal } ?? false }
        let b = Baseline(history: same)
        return b.isReady ? (b, true) : (Baseline(history: history), false)
    }
}
