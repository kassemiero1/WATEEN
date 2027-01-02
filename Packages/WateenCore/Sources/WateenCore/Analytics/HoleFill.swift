import Foundation

// MARK: - Hours without records (approved for building 2 Jan 2027)
//
// The band's step counter keeps running while nothing reaches Wateen, so the steps through such
// hours are measured, not guessed. When a finished day misses 10 % or more of its records, the
// load and the active calories of the missing hours are estimated from those steps.
//
// The curves come from fully recorded hours; WHOOP's numbers weren't used. On Mazen's 7 days with
// 10 % or more missing, strain went from 1.07 to 0.50 from WHOOP and calories from 81 to 42; his
// 19 full days don't change. One wearer, one month, and the same month was used to find it
// (docs/ALGORITHM_CHANGES.md, 2 Jan 2027).
public enum HoleFill {
    /// A stretch with no records at all. Records without a heart rate are a band that was taken off: not a hole.
    public struct Hole: Sendable, Equatable {
        public let hours: Double
        /// What the band's counter rose by over it.
        public let steps: Double
        public init(hours: Double, steps: Double) { self.hours = hours; self.steps = steps }
    }

    static let shortest: TimeInterval = 120
    /// The share of a day that has to be missing before anything is added.
    public static let least = 0.1
    /// How far the records are read past a day's edges, so a hole there has its real ends and steps.
    public static let before: TimeInterval = 12 * 3600, after: TimeInterval = 24 * 3600

    /// The holes to fill in a day: none while it is still going, with fewer than 20 heart rates, or
    /// with less than 10 % missing.
    /// - Parameters:
    ///   - epochs: the day's own.
    ///   - around: epochs from `before` the day to `after` it, used only to find the holes. Built only
    ///     when the day's own epochs already show 10 % missing: more records can only shrink a hole.
    public static func toFill(_ epochs: [Epoch], day: TrackingDay.Span, now: Date, around: () -> [Epoch]) -> [Hole] {
        guard day.end != nil, epochs.filter({ $0.bpm != nil }).count >= 20 else { return [] }
        let end = day.until(now), long = least * end.timeIntervalSince(day.start)
        func enough(_ h: [Hole]) -> Bool { h.reduce(0) { $0 + $1.hours } * 3600 >= long }
        guard enough(holes(epochs, from: day.start, to: end)) else { return [] }
        let h = holes(around(), from: day.start, to: end)
        return enough(h) ? h : []
    }

    /// Holes between `from` and `to`. `epochs` may run past both: a hole across an edge counts for the
    /// part inside, with the same share of its steps.
    public static func holes(_ epochs: [Epoch], from: Date, to: Date) -> [Hole] {
        guard let first = epochs.first, let last = epochs.last else { return [] }
        var out: [Hole] = []
        func add(_ a: Date, _ b: Date, _ steps: Double) {
            let whole = b.timeIntervalSince(a), part = min(b, to).timeIntervalSince(max(a, from))
            if part >= shortest, whole > 0 { out.append(Hole(hours: part / 3600, steps: steps * part / whole)) }
        }
        if first.start > from { add(from, first.start, Double(first.steps)) }
        // The steps of a hole land in the first epoch after it (Epoch.build).
        for (a, b) in zip(epochs, epochs.dropFirst()) { add(a.start.addingTimeInterval(Epoch.length), b.start, Double(b.steps)) }
        let over = last.start.addingTimeInterval(Epoch.length)
        if over < to { add(over, to, 0) }
        return out
    }

    /// The strain load to add.
    public static func load(_ holes: [Hole]) -> Double {
        holes.reduce(0) { $0 + $1.hours * (0.777 + 0.0672 * pow($1.steps / $1.hours, 0.8)) }
    }

    /// The active calories to add, in minutes at the model's full effort (times BurnModel.perReserve).
    public static func effort(_ holes: [Hole]) -> Double {
        holes.reduce(0) { $0 + $1.hours * (0.1527 + 0.0005 * pow($1.steps / $1.hours, 1.2)) } * 1.72
    }
}

extension StrainScore {
    /// With the load of hours without records. TRIMP and zone minutes stay as measured.
    public func adding(_ holes: [HoleFill.Hole]) -> StrainScore { holes.isEmpty ? self : withLoad((load ?? 0) + HoleFill.load(holes)) }
}

extension EnergyBurn {
    /// With the active calories of hours without records. Resting calories already cover the whole day.
    public func adding(_ holes: [HoleFill.Hole], model: BurnModel) -> EnergyBurn {
        holes.isEmpty ? self : EnergyBurn(activeKcal: (activeKcal + model.perReserve * HoleFill.effort(holes)).rounded(), restingKcal: restingKcal)
    }
}
