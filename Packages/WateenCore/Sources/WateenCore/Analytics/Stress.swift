import Foundation

// MARK: - Stress (0-3, estimate)
//
// Wateen's own open method. Every minute, over the 5 minutes before it
// (WHOOP's line has a reading every minute; 13 Dec 2026 recording):
//   A = heart rate above your resting heart rate, in steps of 21 bpm
//       (times 0.8 while you move: exercise raises heart rate on purpose)
//   B = how far ln RMSSD sits below your usual AWAKE level, in steps of 0.5;
//       the awake level is your sleeping baseline minus 0.5 (HRV is lower
//       awake than asleep for everyone, so that alone is not stress)
//   stress = min(3, A + 0.5 B)
// Direction from the literature (stress raises HR and lowers HRV: Kim et al.
// 2018); the scaling is Wateen's, fitted on 14 Dec 2026 to WHOOP's readings
// in Mazen's 13 Dec recording (12 points, mean miss 0.3) and its day split
// (about half low, 40 % medium, 9 % high). The first version compared awake
// HRV with sleeping HRV and read high most of the day (14 Dec: 2:26 high
// against WHOOP's 1:19). Every minute with heart rate is scored, moving or
// not; moving minutes are marked active so alerts and notices can leave them out.
// Bands: 0-0.9 low, 1-1.9 medium, 2-3 high.

public struct StressPoint: Hashable, Sendable, Identifiable {
    /// The minute this reading belongs to (scored over the 5 minutes ending with it).
    public let time: Date
    /// nil without enough heart-rate data.
    public let value: Double?
    /// You were moving (walking, exercise) in this window.
    public let active: Bool
    public var id: Date { time }
    public init(time: Date, value: Double?, active: Bool) { self.time = time; self.value = value; self.active = active }
    /// When the reading was taken: the minute's end, or now while it is still filling.
    public func readAt(now: Date = .now) -> Date { min(now, time.addingTimeInterval(StressMonitor.step)) }
}

public struct StressDay: Sendable, Equatable {
    public let points: [StressPoint]
    public init(points: [StressPoint]) { self.points = points }
    public var latest: StressPoint? { points.last { $0.value != nil } }
    /// Minutes with stress 2 or more.
    public var highMinutes: Double { Double(points.filter { ($0.value ?? 0) >= 2 }.count) * StressMonitor.step / 60 }
    public var mediumMinutes: Double { Double(points.filter { ($0.value ?? 0) >= 1 && ($0.value ?? 0) < 2 }.count) * StressMonitor.step / 60 }
    public var lowMinutes: Double { Double(points.filter { ($0.value.map { $0 < 1 } ?? false) }.count) * StressMonitor.step / 60 }
    public var average: Double? { Stats.mean(points.compactMap(\.value)) }
}

public enum StressMonitor {
    /// Each reading looks back this far.
    public static let window: TimeInterval = 300
    /// A reading every minute.
    public static let step: TimeInterval = 60

    public enum Level: String, Sendable { case low, medium, high }
    public static func level(_ v: Double) -> Level { v >= 2 ? .high : v >= 1 ? .medium : .low }

    /// Heart rate this far above resting is one point.
    public static let hrStep = 21.0
    /// Awake HRV sits about this much (ln RMSSD) below the sleeping baseline without any stress.
    public static let awakeAllowance = 0.5

    public static func value(hr: Double, rmssd: Double?, restingHR: Double, baselineLnRMSSD: Double, moving: Bool = false) -> Double {
        let a = max(0, hr - restingHR) / hrStep * (moving ? 0.8 : 1)
        // Without beat-to-beat data, heart rate alone.
        let b = rmssd.map { max(0, baselineLnRMSSD - awakeAllowance - log(max(1, $0))) / 0.5 } ?? 0
        return min(3, a + 0.5 * b)
    }

    /// Points for every minute with data in `epochs` (skip sleep: pass waking epochs only).
    /// Each minute is scored over the 5 minutes ending with it.
    public static func day(_ epochs: [Epoch], restingHR: Double, baselineLnRMSSD: Double) -> StressDay {
        let sorted = epochs.sorted { $0.start < $1.start }
        let minutes = Set(sorted.map { ($0.start.timeIntervalSince1970 / step).rounded(.down) * step }).sorted()
        var lo = 0, hi = 0
        let points = minutes.map { m -> StressPoint in
            let end = m + step, start = end - window
            while lo < sorted.count, sorted[lo].start.timeIntervalSince1970 < start { lo += 1 }
            while hi < sorted.count, sorted[hi].start.timeIntervalSince1970 < end { hi += 1 }
            let g = sorted[lo..<max(lo, hi)]
            let t = Date(timeIntervalSince1970: m)
            let moving = g.contains { ($0.movement ?? 0) > SleepAnalyzer.movementThreshold * 3 } || g.map(\.steps).reduce(0, +) > 30
            let hrs = g.compactMap(\.bpm)
            guard hrs.count >= 4, let hr = Stats.mean(hrs) else { return StressPoint(time: t, value: nil, active: moving) }
            let v = value(hr: hr, rmssd: HRV.rmssd(g.flatMap(\.rr)), restingHR: restingHR, baselineLnRMSSD: baselineLnRMSSD, moving: moving)
            return StressPoint(time: t, value: (v * 10).rounded() / 10, active: moving)
        }
        return StressDay(points: points)
    }
}
