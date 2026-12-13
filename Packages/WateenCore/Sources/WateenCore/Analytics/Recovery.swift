import Foundation

// MARK: - Baselines, recovery and strain (estimates)
//
// Baseline: mean and SD of the last up to 30 nights (needs 3+). HRV is
// compared on ln(RMSSD), the usual way to normalise it (Plews et al. 2013).
//
// Recovery (1-99): a weighted z-score blend, in the spirit of the published
// HRV-guided training literature (Kiviniemi 2007, Plews 2013):
//   z = 0.55 * z(lnRMSSD) - 0.25 * z(resting HR) + 0.20 * sleepScore
//   sleepScore = clamp((asleep / need - 0.85) / 0.15, -2, 1)
//   recovery = clamp(55 + 20 z, 1, 99)
// Strain (0-21): Banister TRIMP (1991) per minute,
//   TRIMP = sum(minutes * HRr * a * e^(b * HRr)), HRr = (HR - rest)/(max - rest)
//   a, b = 0.64, 1.92 for men; 0.86, 1.67 for women
// mapped to 0-21 on a log curve, strain = 4.6 * ln(1 + TRIMP / 10) (21 at
// TRIMP ~950); see StrainScore.fromTrimp. Max HR and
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
    /// Skin temperature vs baseline, °C.
    public let tempDelta: Double?
    /// Wateen's own score, before any bake-off method replaced it.
    public let ownScore: Int

    public init?(night: SleepNight, baseline: Baseline, sleepNeedHours: Double) {
        guard !night.lowQuality, let h = baseline.lnRMSSD, let r = baseline.restingHR,
              let rmssd = night.rmssd, rmssd > 0, let rhr = night.restingHR else { return nil }
        hrvZ = (log(rmssd) - h.mean) / h.sd
        rhrZ = (rhr - r.mean) / r.sd
        sleepScore = min(1, max(-2, (night.asleepMinutes / 60 / sleepNeedHours - 0.85) / 0.15))
        let z = 0.55 * hrvZ - 0.25 * rhrZ + 0.20 * sleepScore
        score = Int(min(99, max(1, (55 + 20 * z).rounded())))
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
        [Driver(kind: .hrv, points: 20 * 0.55 * hrvZ, z: hrvZ),
         Driver(kind: .restingHR, points: -20 * 0.25 * rhrZ, z: rhrZ),
         Driver(kind: .sleep, points: 20 * 0.20 * sleepScore, z: sleepScore)]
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
    /// Strain from Banister TRIMP: 4.6 × ln(1 + TRIMP / 10), capped at 21.
    ///
    /// Whoop describes strain as logarithmic: light days still reach 4-5 and
    /// every extra point takes more load. The old saturating curve
    /// 21 × (1 − e^(−TRIMP/k)) is nearly linear at low load, so Wateen read
    /// about half of Whoop's morning strain on Mazen's band (Dec 2026: 1.5 vs
    /// 4.5, 4.8 vs 9.1, 2.7 vs 4.7). This curve gives 4.2, 4.8 and 9.3 for
    /// those same loads, an hour at 80 % of reserve about 12.5, two hours about
    /// 15.6, and 21 only near TRIMP 950 (a very long, hard day).
    public static func fromTrimp(_ t: Double) -> Double {
        (min(21, 4.6 * log(1 + max(0, t) / 10)) * 10).rounded() / 10
    }

    /// TRIMP needed for a strain (inverse of fromTrimp).
    public static func trimp(forStrain s: Double) -> Double {
        10 * (exp(min(21, max(0, s)) / 4.6) - 1)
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

/// Tonight's need: base + strain + part of the recent debt (estimate).
public enum SleepNeed {
    public static func hours(base: Double, strain: Double?, recentNights: [SleepNight]) -> Double {
        let p = parts(base: base, strain: strain, recentNights: recentNights)
        return ((base + p.strain + p.debt) * 4).rounded() / 4
    }

    /// What the need adds to your baseline, before rounding to the quarter hour
    /// (shown on the Sleep page's Hours vs. Needed breakdown).
    public static func parts(base: Double, strain: Double?, recentNights: [SleepNight]) -> (strain: Double, debt: Double) {
        let s = strain.map { $0 > 10 ? ($0 - 10) * 0.05 : 0 } ?? 0          // up to ~33 min at 21
        let debt = recentNights.suffix(3).map { max(0, base - $0.asleepMinutes / 60) }.reduce(0, +)
        return (s, min(1.5, debt * 0.33))
    }
}

/// Recovery for each night against the nights before it (needs 3 earlier nights).
public enum RecoveryHistory {
    public static func scores(nights: [SleepNight], sleepNeedHours: Double) -> [(night: SleepNight, score: RecoveryScore)] {
        let sorted = nights.sorted { $0.outOfBed < $1.outOfBed }
        var out: [(SleepNight, RecoveryScore)] = []
        for i in sorted.indices {
            let base = Baseline(history: Array(sorted[..<i]))
            if let s = RecoveryScore(night: sorted[i], baseline: base, sleepNeedHours: sleepNeedHours) { out.append((sorted[i], s)) }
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
