import Foundation

// MARK: - Stress (0-3, estimate)
//
// Wateen's own open method. Every 5 minutes:
//   A = heart rate above your resting heart rate, in steps of 15 bpm
//   B = drop of ln RMSSD below your sleeping baseline, in steps of 0.5
//       (0.5 on the log scale is about 40 % lower RMSSD)
//   stress = min(3, 0.75 A + 0.75 B)
// Direction from the literature (stress raises HR and lowers HRV: Kim et al.
// 2018); the scaling is Wateen's choice, so this is an estimate, not a
// validated scale. Every window with heart rate is scored, moving or not, as
// WHOOP's line runs through the whole day (13 Dec 2026: its line peaked near 3
// during the 12:52 walk, where Wateen showed a gap); moving windows are marked
// active so alerts and notices can leave them out.
// Bands: 0-0.9 low, 1-1.9 medium, 2-3 high.

public struct StressPoint: Hashable, Sendable, Identifiable {
    /// Start of the 5-minute window.
    public let time: Date
    /// nil without enough heart-rate data.
    public let value: Double?
    /// You were moving (walking, exercise) in this window.
    public let active: Bool
    public var id: Date { time }
    public init(time: Date, value: Double?, active: Bool) { self.time = time; self.value = value; self.active = active }
    /// When the reading was taken: the window's end, or now while it is still filling.
    public func readAt(now: Date = .now) -> Date { min(now, time.addingTimeInterval(StressMonitor.window)) }
}

public struct StressDay: Sendable, Equatable {
    public let points: [StressPoint]
    public init(points: [StressPoint]) { self.points = points }
    public var latest: StressPoint? { points.last { $0.value != nil } }
    /// Minutes with stress 2 or more.
    public var highMinutes: Double { Double(points.filter { ($0.value ?? 0) >= 2 }.count) * StressMonitor.window / 60 }
    public var mediumMinutes: Double { Double(points.filter { ($0.value ?? 0) >= 1 && ($0.value ?? 0) < 2 }.count) * StressMonitor.window / 60 }
    public var lowMinutes: Double { Double(points.filter { ($0.value.map { $0 < 1 } ?? false) }.count) * StressMonitor.window / 60 }
    public var average: Double? { Stats.mean(points.compactMap(\.value)) }
}

public enum StressMonitor {
    public static let window: TimeInterval = 300

    public enum Level: String, Sendable { case low, medium, high }
    public static func level(_ v: Double) -> Level { v >= 2 ? .high : v >= 1 ? .medium : .low }

    public static func value(hr: Double, rmssd: Double?, restingHR: Double, baselineLnRMSSD: Double) -> Double {
        let a = max(0, hr - restingHR) / 15
        let b = rmssd.map { max(0, baselineLnRMSSD - log(max(1, $0))) / 0.5 } ?? a
        return min(3, 0.75 * a + 0.75 * b)
    }

    /// Points for every 5-minute window in `epochs` (skip sleep: pass waking epochs only).
    public static func day(_ epochs: [Epoch], restingHR: Double, baselineLnRMSSD: Double) -> StressDay {
        let sorted = epochs.sorted { $0.start < $1.start }
        let groups = Dictionary(grouping: sorted) { Date(timeIntervalSince1970: ($0.start.timeIntervalSince1970 / window).rounded(.down) * window) }
        let points = groups.keys.sorted().map { t -> StressPoint in
            let g = groups[t]!
            let moving = g.contains { ($0.movement ?? 0) > SleepAnalyzer.movementThreshold * 3 } || g.map(\.steps).reduce(0, +) > 30
            let hrs = g.compactMap(\.bpm)
            guard hrs.count >= 4, let hr = Stats.mean(hrs) else { return StressPoint(time: t, value: nil, active: moving) }
            let v = value(hr: hr, rmssd: HRV.rmssd(g.flatMap(\.rr)), restingHR: restingHR, baselineLnRMSSD: baselineLnRMSSD)
            return StressPoint(time: t, value: (v * 10).rounded() / 10, active: moving)
        }
        return StressDay(points: points)
    }
}
