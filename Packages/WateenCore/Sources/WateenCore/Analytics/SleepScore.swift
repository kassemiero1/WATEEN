import Foundation

// MARK: - Sleep score (estimate)
//
// Three parts, each 0-100, shown separately so the score is never a black box:
//   Hours:       asleep / need, capped at 100.
//   Regularity:  how close bedtime and wake time were to the previous 4 nights
//                (mean distance of both; 0 min = 100, every 1.2 min off costs 1).
//                A simplified timing measure in the spirit of the Sleep
//                Regularity Index (Phillips et al. 2017), not the SRI itself.
//   Efficiency:  asleep / in bed.
// Score = 0.5 hours + 0.25 regularity + 0.25 efficiency (hours 2/3 and
// efficiency 1/3 when there are fewer than 2 earlier nights).

public struct SleepScore: Sendable, Equatable {
    public let hours: Double
    public let regularity: Double?
    public let efficiency: Double
    public let score: Int?

    public enum Band: String, Sendable { case good, fair, low }

    public init(night: SleepNight, previous: [SleepNight], needHours: Double) {
        guard needHours > 0, night.asleepMinutes > 0 else {
            hours = 0; regularity = nil; efficiency = 0; score = nil; return
        }
        hours = min(100, night.asleepMinutes / 60 / needHours * 100)
        efficiency = min(100, max(0, night.efficiency * 100))
        let prev = previous.suffix(4)
        if prev.count >= 2 {
            let bed = Self.distance(night.fellAsleep, prev.map(\.fellAsleep))
            let wake = Self.distance(night.outOfBed, prev.map(\.outOfBed))
            regularity = max(0, 100 - (bed + wake) / 2 / 1.2)
        } else {
            regularity = nil
        }
        let h = hours, e = efficiency
        let s: Double
        if let r = regularity { s = 0.5 * h + 0.25 * r + 0.25 * e } else { s = (2 * h + e) / 3 }
        score = Int(s.rounded())
    }

    public var band: Band? {
        guard let score else { return nil }
        return score >= 85 ? .good : score >= 70 ? .fair : .low
    }

    /// Mean distance in minutes between a clock time and earlier clock times (wrapping at midnight).
    static func distance(_ t: Date, _ others: [Date], calendar: Calendar = .current) -> Double {
        func m(_ d: Date) -> Double {
            let c = calendar.dateComponents([.hour, .minute], from: d)
            return Double((c.hour ?? 0) * 60 + (c.minute ?? 0))
        }
        let x = m(t)
        let diffs = others.map { o -> Double in
            let d = abs(x - m(o)).truncatingRemainder(dividingBy: 1440)
            return min(d, 1440 - d)
        }
        return diffs.reduce(0, +) / Double(max(1, diffs.count))
    }
}

// MARK: - Sleep debt

public enum SleepDebt {
    /// Hours short of need over the last `nights` nights (0 if none), counting naps.
    public static func hours(nights: [SleepNight], needHours: Double, naps: [Nap] = [], count: Int = 7) -> Double {
        let recent = nights.suffix(count)
        return recent.map { n in
            let napHours = naps.filter { Calendar.current.isDate($0.start, inSameDayAs: n.inBed) }.map(\.minutes).reduce(0, +) / 60
            return max(0, needHours - n.asleepMinutes / 60 - napHours)
        }.reduce(0, +)
    }

    /// Nights of an extra hour needed to pay it back (rounded up).
    public static func nightsToRepay(_ debt: Double, extraPerNight: Double = 1) -> Int {
        debt <= 0.25 ? 0 : Int((debt / extraPerNight).rounded(.up))
    }
}

// MARK: - Naps

public struct Nap: Codable, Hashable, Sendable {
    public let start: Date
    public let end: Date
    public var minutes: Double { end.timeIntervalSince(start) / 60 }
    public init(start: Date, end: Date) { self.start = start; self.end = end }
}

public enum NapDetector {
    /// A daytime sleep of 20 minutes to 3 hours in `epochs` (after the main night), if any.
    public static func detect(_ epochs: [Epoch]) -> Nap? {
        guard let n = SleepAnalyzer.analyze(epochs, minHours: 1.0 / 3) else { return nil }
        let asleep = n.asleepMinutes
        guard asleep >= 20, n.outOfBed.timeIntervalSince(n.inBed) <= 3 * 3600 else { return nil }
        return Nap(start: n.fellAsleep, end: n.outOfBed)
    }
}
