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
//                2017), not the SRI itself. Needs 1 earlier night. Naps count
//                as sleep in each day's window (pass 4: on Mazen's 9 nights
//                Whoop's consistency was matched within 5.2 points, 7.0
//                without naps, and the +6 bias went away; no fitted constant).
//   Efficiency:  asleep / in bed.
// Score = 0.78 x min(100, hours / 0.76): Whoop's sleep % follows hours against
// need and stops near 78 % once about three quarters of the need is slept
// (14 Dec 2026, Mazen's 11 nights: 2.1 points from Whoop, where the earlier
// 0.55 hours + 0.30 regularity + 0.15 efficiency was 4.1). Regularity and
// efficiency are still shown as parts; by default they don't move the score.
// The shape and weights are WhoopTuning.current's: these by default, retuned
// to each Whoop export the person imports.

public struct SleepScore: Sendable, Equatable {
    public let hours: Double
    public let regularity: Double?
    public let efficiency: Double
    public let score: Int?

    public enum Band: String, Sendable { case good, fair, low }

    /// - Parameter naps: recent naps; each counts toward the night that follows it.
    public init(night: SleepNight, previous: [SleepNight], needHours: Double, naps: [Nap] = []) {
        guard needHours > 0, night.asleepMinutes > 0 else {
            hours = 0; regularity = nil; efficiency = 0; score = nil; return
        }
        hours = min(100, night.asleepMinutes / 60 / needHours * 100)
        efficiency = min(100, max(0, night.efficiency * 100))
        let prev = Array(previous.suffix(4))
        if !prev.isEmpty {
            // A day's sleep: the night plus naps since the night before it.
            let all = previous + [night]
            func dayMask(_ n: SleepNight) -> [Bool] {
                var m = Self.clockMask(from: n.fellAsleep, to: n.outOfBed)
                let before = all.last { $0.outOfBed <= n.inBed }?.outOfBed ?? n.inBed.addingTimeInterval(-86400)
                for nap in naps where nap.start >= before && nap.end <= n.inBed {
                    for (i, on) in Self.clockMask(from: nap.start, to: nap.end).enumerated() where on { m[i] = true }
                }
                return m
            }
            let tonight = dayMask(night)
            let overlaps = prev.map { Self.overlap(tonight, dayMask($0)) }
            regularity = 100 * overlaps.reduce(0, +) / Double(overlaps.count)
        } else {
            regularity = nil
        }
        score = Int(Self.combine(hours: hours, regularity: regularity, efficiency: efficiency).rounded())
    }

    /// The score from its three parts (see the note at the top).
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
    /// Whoop's rule, checked on Mazen's days (1-12 Dec 2026): part (`share`) of last
    /// night's shortfall against last night's FULL need (baseline + strain +
    /// the debt carried into it - naps). It doesn't pile up nights directly,
    /// but a short night raises the next night's need, so it carries a little.
    /// Exact on 8 of 10 nights with Whoop's own need; 2 nights came out 20-22
    /// min under for a reason not found yet. Pass 4 chains the need through
    /// the last 4 nights (pass 3 measured the shortfall from the baseline
    /// alone, up to 51 min under Whoop). `strainOfDay` (start of day -> that
    /// day's strain) adds the strain part when known. `count` is kept for callers.
    public static func hours(nights: [SleepNight], needHours: Double, naps: [Nap] = [], count: Int = 7,
                             strainOfDay: ((Date) -> Double?)? = nil) -> Double {
        guard count > 0, !nights.isEmpty else { return 0 }
        let sorted = nights.sorted { $0.outOfBed < $1.outOfBed }
        let chain = sorted.suffix(4)
        var prevWake: Date? = sorted.dropLast(chain.count).last?.outOfBed
        var debt = 0.0
        for n in chain {
            let strainDay = Calendar.current.startOfDay(for: prevWake ?? n.inBed.addingTimeInterval(-12 * 3600))
            let strain = strainOfDay?(strainDay).map(SleepNeed.strainHours) ?? 0
            let from = prevWake ?? n.inBed.addingTimeInterval(-86400)
            let napHours = naps.filter { $0.start >= from && $0.end <= n.inBed }.map(\.minutes).reduce(0, +) / 60
            // Naps come off each night's need in full (as NightNeed.lessNap).
            let need = max(minNeedHours, needHours + strain + debt - napHours)
            debt = min(maxHours, share * max(0, need - n.asleepMinutes / 60))
            prevWake = n.outOfBed
        }
        return debt
    }

    /// Nights of an extra hour needed to pay it back (rounded up).
    /// Whoop never carries more than 2 h 07 m: in Mazen's export (2-13 Dec 2026) it read
    /// 126-127 min after every short night, even when half the shortfall was 2 h 45 m.
    public static let maxHours = 127.0 / 60

    /// Share of a night's shortfall carried as debt. Was 0.5 with the need never more than an
    /// hour under the baseline. On Mazen's 16 nights (2-20 Dec 2026) WHOOP's need went as low
    /// as 4:19 after a long nap (19 Dec) and its debt ran above half the shortfall: with no
    /// such floor and 0.8, need came 17 min from WHOOP's on nights held out (31 before).
    public static let share = 0.8
    /// The lowest a night's need goes, however long the naps before it.
    public static let minNeedHours = 1.0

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
    /// A daytime sleep of `minMinutes` to 4.5 hours in bed in `epochs` (after the main night), if any.
    ///
    /// 45 minutes (was 20 for the day's longest): shorter still spells were never naps in the
    /// WHOOP export this was checked against.
    public static func detect(_ epochs: [Epoch], minMinutes: Double = 45) -> Nap? {
        guard let n = SleepAnalyzer.analyze(epochs, minHours: 1.0 / 3) else { return nil }
        let asleep = n.asleepMinutes
        // Up to 4.5 h in bed: Mazen's 2:39 nap on 8 Dec spanned 3 h 03 min of
        // still time and was dropped by the old 3-hour limit; WHOOP's nap on
        // 19 Dec 2026 ran 3:43-7:55 AM, past the old 4 hours.
        guard asleep >= minMinutes, n.outOfBed.timeIntervalSince(n.inBed) <= 4.5 * 3600 else { return nil }
        return Nap(start: n.fellAsleep, end: n.outOfBed)
    }

    /// Epochs the band sent movement for. Each second reaches the phone twice: at once as a
    /// live beat with no movement, and later in the band's history, with it. Until the history
    /// came, "no movement known" read as lying still, so sitting awake could show as a nap.
    static func measured(_ epochs: [Epoch]) -> [Epoch] {
        epochs.filter { $0.motion != nil || $0.movement != nil }
    }

    /// Every nap in `epochs`, oldest first: the longest, then more before and after it
    /// (half an hour clear of it). Only where the band sent movement (see `measured`).
    public static func all(_ epochs: [Epoch]) -> [Nap] { search(measured(epochs), depth: 0) }

    private static func search(_ epochs: [Epoch], depth: Int) -> [Nap] {
        guard depth <= 3, epochs.count >= 40, let n = detect(epochs) else { return [] }
        let before = epochs.filter { $0.start < n.start.addingTimeInterval(-1800) }
        let after = epochs.filter { $0.start > n.end.addingTimeInterval(1800) }
        return search(before, depth: depth + 1) + [n] + search(after, depth: depth + 1)
    }

    /// Minutes of band history needed after a nap before it is shown.
    public static let settleMinutes = 15.0

    /// The naps that are over: a nap shows once you're up, never while it may still be going.
    /// Checked by replaying records in the order they reached the phone.
    public static func finished(_ epochs: [Epoch]) -> [Nap] {
        let known = measured(epochs)
        guard let last = known.map(\.start).max()?.addingTimeInterval(Epoch.length) else { return [] }
        return search(known, depth: 0).filter { last.timeIntervalSince($0.end) >= settleMinutes * 60 }
    }
}

// MARK: - Main sleep or nap

/// Which saved sleeps are nights and which are long naps, for the sleep need.
///
/// WHOOP goes back and calls a long sleep a nap when a longer one comes soon before or after
/// it: its minutes come off the next need and it leaves no debt. Of two sleeps under 12 hours
/// apart, the shorter is the nap; any limit from 9.6 to 14 hours gave WHOOP's own labels in the
/// export it was checked against. Saved nights aren't changed and each day still shows its sleep.
public enum MainSleep {
    public static let apartHours = 12.0

    /// `mains` oldest first; `naps` the sleeps that count as naps instead.
    public static func split(_ nights: [SleepNight]) -> (mains: [SleepNight], naps: [SleepNight]) {
        var mains = nights.sorted { $0.outOfBed < $1.outOfBed }
        var naps: [SleepNight] = []
        while true {
            var shortest: Int?
            for i in mains.indices.dropFirst()
            where mains[i].inBed.timeIntervalSince(mains[i - 1].outOfBed) < apartHours * 3600 {
                for k in [i - 1, i] where shortest.map({ mains[k].asleepMinutes < mains[$0].asleepMinutes }) ?? true {
                    shortest = k
                }
            }
            guard let s = shortest else { break }
            naps.append(mains.remove(at: s))
        }
        return (mains, naps.sorted { $0.outOfBed < $1.outOfBed })
    }
}

extension SleepNight {
    /// This sleep as a nap: its minutes asleep, as WHOOP takes a nap off the need.
    public var asNap: Nap { Nap(start: fellAsleep, end: fellAsleep.addingTimeInterval(asleepMinutes * 60)) }
}
