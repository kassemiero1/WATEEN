import Foundation

// MARK: - Finished days, brought up to date
//
// A day's record was written only while the day was still going, so whatever the band sent after
// the next sleep began never reached it: over Mazen's 14 best recorded days (7-26 Dec 2026) the
// records stopped up to 12 hours early, strain read 1.5 low and steps 16 % low. A finished day is
// now worked out again, with the same formulas, whenever more of its hours have arrived.
public enum SavedDays {
    /// What a day was last worked out from, and when.
    public struct Mark: Codable, Sendable, Equatable {
        public var stamp: String
        public var at: Date
        public init(stamp: String, at: Date) { self.stamp = stamp; self.at = at }
    }

    /// Days worked out in one pass, so opening the app never waits for a month of them.
    public static let perPass = 3
    /// A day that ended today shares its last file with today, which keeps growing.
    public static let growingGap: TimeInterval = 1800
    /// Older days are looked at once; the band doesn't hold more than this.
    public static let recent: TimeInterval = 30 * 86400

    /// The finished band days whose records changed since they were worked out, oldest first.
    /// `stamp`: the day's records now, and whether they can still grow because of today.
    public static func due(_ days: [DaySummary], before today: Date, marks: [Date: Mark], now: Date,
                           stamp: (DaySummary) -> (stamp: String, growing: Bool)?) -> [(day: DaySummary, stamp: String)] {
        var out: [(day: DaySummary, stamp: String)] = []
        for d in days.sorted(by: { $0.day < $1.day }) where d.source == nil && d.day < today {
            let mark = marks[d.day]
            if mark != nil, now.timeIntervalSince(d.day) > recent { continue }
            guard let s = stamp(d) else { continue }
            if let mark, mark.stamp == s.stamp || (s.growing && now.timeIntervalSince(mark.at) < growingGap) { continue }
            out.append((d, s.stamp))
            if out.count == perPass { break }
        }
        return out
    }

    /// The saved day with its whole day's numbers. Recovery is the morning's, so one that was
    /// saved stays; anything that can't be worked out keeps what was saved.
    public static func finished(_ saved: DaySummary, strain: Double?, recovery: Int?, steps: Int?, kcal: Double?) -> DaySummary {
        var d = saved
        d.strain = strain ?? saved.strain
        d.recovery = saved.recovery ?? recovery
        d.steps = steps ?? saved.steps
        d.kcal = kcal ?? saved.kcal
        return d
    }
}
