import Foundation

// MARK: - 30-second epochs
//
// Per-second band records (or live beats) are folded into 30 s epochs, the
// unit sleep scoring has used since Rechtschaffen & Kales. Each epoch keeps
// mean HR, all clean R-R intervals, movement and skin temperature.

public struct Epoch: Hashable, Sendable, Codable {
    public var start: Date
    public var bpm: Double?
    public var rr: [Double]
    /// Mean gravity-removed acceleration (g), nil if unknown.
    public var movement: Double?
    public var steps: Int
    public var skinTemp: Double?
    /// The band's own still/sleep/wake flag (most common in the epoch).
    public var motion: MotionState?

    public init(start: Date, bpm: Double?, rr: [Double], movement: Double?, steps: Int, skinTemp: Double?, motion: MotionState?) {
        self.start = start; self.bpm = bpm; self.rr = rr; self.movement = movement
        self.steps = steps; self.skinTemp = skinTemp; self.motion = motion
    }

    public static let length: TimeInterval = 30

    public static func bucket(_ t: Date) -> Date {
        Date(timeIntervalSince1970: (t.timeIntervalSince1970 / length).rounded(.down) * length)
    }

    /// Folds records into epochs, sorted by time.
    public static func build(from records: [BandRecord]) -> [Epoch] {
        // Steps are a running counter: credit each increment to the epoch it lands in.
        var stepsIn: [Date: Int] = [:]
        let sorted = records.sorted { $0.time < $1.time }
        var last: Int?
        for r in sorted {
            guard let s = r.steps else { continue }
            if let l = last { stepsIn[bucket(r.time), default: 0] += max(0, min(5, s - l)) }
            last = s
        }
        let groups = Dictionary(grouping: sorted, by: { bucket($0.time) })
        return groups.keys.sorted().map { start in
            let g = groups[start]!
            let hrs = g.compactMap(\.bpm).map(Double.init)
            let acc = g.compactMap(\.accel)
            let temps = g.compactMap(\.skinTemp)
            let motions = g.compactMap(\.motion)
            let mode = Dictionary(grouping: motions, by: { $0 }).max { $0.value.count < $1.value.count }?.key
            let steps = stepsIn[start] ?? 0
            return Epoch(start: start,
                         bpm: hrs.isEmpty ? nil : hrs.reduce(0, +) / Double(hrs.count),
                         rr: g.flatMap(\.rr),
                         movement: acc.isEmpty ? nil : acc.reduce(0, +) / Double(acc.count),
                         steps: steps,
                         skinTemp: temps.isEmpty ? nil : temps.reduce(0, +) / Double(temps.count),
                         motion: mode)
        }
    }
}
