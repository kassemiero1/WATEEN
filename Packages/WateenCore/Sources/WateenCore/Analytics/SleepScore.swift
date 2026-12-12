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
// Score = 0.55 hours + 0.30 regularity + 0.15 efficiency (hours 0.8 and
// efficiency 0.2 when there is no earlier night). Weights fitted to Whoop's
// sleep performance on Mazen's nights of 4-7 Dec 2026 (76/80/53/59 %, now
// within about 3 points; 0.5/0.25/0.25 read 4-8 points high).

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
        let h = hours, e = efficiency
        let s: Double
        if let r = regularity { s = 0.55 * h + 0.30 * r + 0.15 * e } else { s = 0.8 * h + 0.2 * e }
        score = Int(s.rounded())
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
    /// Whoop's rule, checked on 6 of Mazen's days (1-7 Dec 2026): half of last
    /// night's shortfall, and it does not pile up from earlier nights (two short
    /// nights in a row gave 2:06 then 2:07; full nights gave 0:00). The old
    /// 3-night sum read 7h 25m where Whoop said 2:02. `count` is kept for
    /// callers; only the last night counts.
    public static func hours(nights: [SleepNight], needHours: Double, naps: [Nap] = [], count: Int = 7) -> Double {
        guard count > 0, let n = nights.last else { return 0 }
        let napHours = naps.filter { Calendar.current.isDate($0.start, inSameDayAs: n.inBed) }.map(\.minutes).reduce(0, +) / 60
        return 0.5 * max(0, needHours - n.asleepMinutes / 60 - napHours)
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
    /// A daytime sleep of 20 minutes to 4 hours in `epochs` (after the main night), if any.
    public static func detect(_ epochs: [Epoch]) -> Nap? {
        guard let n = SleepAnalyzer.analyze(epochs, minHours: 1.0 / 3) else { return nil }
        let asleep = n.asleepMinutes
        // Up to 4 h in bed: Mazen's 2:39 nap on 8 Dec spanned 3 h 03 min of
        // still time and was dropped by the old 3-hour limit.
        guard asleep >= 20, n.outOfBed.timeIntervalSince(n.inBed) <= 4 * 3600 else { return nil }
        return Nap(start: n.fellAsleep, end: n.outOfBed)
    }
}
