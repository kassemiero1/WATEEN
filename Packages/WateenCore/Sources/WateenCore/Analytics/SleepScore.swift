import Foundation

// MARK: - Sleep score (estimate)
//
// Three parts, each 0-100, shown separately so the score is never a black box:
//   Hours:       asleep / need, capped at 100.
//   Regularity:  how much tonight's sleep window (fell asleep to woke) overlaps
//                each of the previous 4 nights by clock time: overlap / union,
//                averaged. Whoop's "sleep consistency" compares sleep and wake
//                times over 4 days; this overlap read 23-26 % on Mazen's night
//                of 3-4 Dec where Whoop said 25 %, while the old bed/wake
//                distance rule gave 0 % whenever times moved by 2 h or more.
//                In the spirit of the Sleep Regularity Index (Phillips et al.
//                2017), not the SRI itself. Needs 1 earlier night.
//   Efficiency:  asleep / in bed.
// Score (Whoop's shape, fitted Dec 2026): the hours part sets the score, and
// timing and efficiency set how high it can go:
//   score = min(10 + 0.9 hours, 100 - 0.3 (100 - regularity) - 0.4 (100 - efficiency))
// Whoop's sleep performance on Mazen's short nights sat close to hours vs.
// need (43 % -> 42, 45 % -> 46), but full nights stopped near 76-80 with
// irregular timing. The old blend (0.5 hours + 0.25 regularity + 0.25
// efficiency) padded short nights by 13-16 points; over 10 nights this reads
// within about 3.4 of Whoop (it was 6.3). With no earlier night only
// efficiency sets the ceiling.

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
        if !prev.isEmpty {
            let tonight = Self.clockMask(from: night.fellAsleep, to: night.outOfBed)
            let overlaps = prev.map { Self.overlap(tonight, Self.clockMask(from: $0.fellAsleep, to: $0.outOfBed)) }
            regularity = 100 * overlaps.reduce(0, +) / Double(overlaps.count)
        } else {
            regularity = nil
        }
        score = Int(Self.combine(hours: hours, regularity: regularity, efficiency: efficiency).rounded())
    }

    /// The score from its three parts (see the note at the top).
    /// The floor and penalties are WhoopTuning.current's (retuned to each Whoop export).
    public static func combine(hours h: Double, regularity r: Double?, efficiency e: Double) -> Double {
        WhoopTuning.current.sleepScore(hours: h, regularity: r, efficiency: e)
    }

    public var band: Band? {
        guard let score else { return nil }
        return score >= 85 ? .good : score >= 70 ? .fair : .low
    }

    /// Minutes of the clock day (0-1439) spent asleep between two times.
    static func clockMask(from start: Date, to end: Date, calendar: Calendar = .current) -> [Bool] {
        var mask = [Bool](repeating: false, count: 1440)
        let length = Int((end.timeIntervalSince(start) / 60).rounded())
        guard length > 0 else { return mask }
        if length >= 1440 { return [Bool](repeating: true, count: 1440) }
        let c = calendar.dateComponents([.hour, .minute], from: start)
        let first = (c.hour ?? 0) * 60 + (c.minute ?? 0)
        for k in 0..<length { mask[(first + k) % 1440] = true }
        return mask
    }

    /// Overlap / union of two clock masks, 0-1 (0 if both empty).
    static func overlap(_ a: [Bool], _ b: [Bool]) -> Double {
        var both = 0, either = 0
        for i in 0..<min(a.count, b.count) {
            if a[i] && b[i] { both += 1 }
            if a[i] || b[i] { either += 1 }
        }
        return either == 0 ? 0 : Double(both) / Double(either)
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
    /// Sleep debt carried into tonight, in hours, counting naps.
    ///
    /// Whoop-like decay: half of last night's shortfall, a quarter of the night
    /// before, an eighth of the one before that, and so on over the last
    /// `count` nights. Debt fades as the body recovers, so it isn't a plain sum.
    /// On Mazen's night of 5-6 Dec Whoop showed 2:02 after a 3:56 night against
    /// an 8:01 need (half the shortfall is 2:02); the plain 3-night sum read
    /// 7h 25m and barely moved after a long night.
    public static func hours(nights: [SleepNight], needHours: Double, naps: [Nap] = [], count: Int = 7) -> Double {
        let recent = Array(nights.suffix(count).reversed())   // last night first
        return recent.enumerated().map { k, n -> Double in
            let napHours = naps.filter { Calendar.current.isDate($0.start, inSameDayAs: n.inBed) }.map(\.minutes).reduce(0, +) / 60
            let short = max(0, needHours - n.asleepMinutes / 60 - napHours)
            return short * pow(0.5, Double(k + 1))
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
