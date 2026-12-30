import Foundation

/// Blood oxygen from the band's own bytes (30 Dec 2026, approved by Mazen; docs/ALGORITHM_CHANGES.md).
/// Asleep, the band takes it in short bursts. A byte from 70 to 100 is a percentage; the others are its
/// status codes. The night's number is their plain average: on 24 nights 0.60 from WHOOP's on average,
/// and 0.45 on the last 12, which played no part in choosing it. An estimate, not a medical reading.
public enum BloodOxygen {
    public static let valid = 70...100
    /// Fewer readings than this say too little about a night.
    public static let fewest = 30

    /// The average of a night's readings; anything that isn't a percentage is left out.
    public static func average(_ readings: [Int]) -> Double? {
        let r = readings.filter(valid.contains)
        return r.count >= fewest ? Double(r.reduce(0, +)) / Double(r.count) : nil
    }

    static func average(_ night: [Epoch]) -> Double? { average(night.flatMap { $0.oxygen ?? [] }) }

    /// A night saved before Wateen worked this out, with its number from its own readings by unix second.
    /// nil when it has one, isn't the band's, or there are too few readings.
    public static func filled(_ n: SleepNight, readings: [UInt32: Int]) -> SleepNight? {
        guard !n.isImported, n.oxygen == nil else { return nil }
        let from = n.inBed.timeIntervalSince1970, to = n.outOfBed.timeIntervalSince1970
        guard let v = average(readings.filter { Double($0.key) >= from && Double($0.key) < to }.map(\.value)) else { return nil }
        var m = n; m.oxygen = v
        return m
    }

    public struct Morning: Equatable, Sendable {
        public let value: Double
        /// WHOOP's own number, from an export.
        public let imported: Bool
        public init(value: Double, imported: Bool) { self.value = value; self.imported = imported }
    }

    /// Each morning's number: the band's (the longest sleep that ended that day), else WHOOP's.
    public static func mornings(_ nights: [SleepNight], whoop: [WhoopDay], calendar cal: Calendar) -> [Date: Morning] {
        var out: [Date: Morning] = [:]
        for d in whoop { if let v = d.spo2 { out[cal.startOfDay(for: d.wakeOnset ?? d.cycleStart.addingTimeInterval(86400))] = Morning(value: v, imported: true) } }
        var longest: [Date: Double] = [:]
        for n in nights where !n.isImported {
            guard let v = n.oxygen else { continue }
            let day = cal.startOfDay(for: n.outOfBed)
            if n.asleepMinutes > longest[day] ?? 0 { longest[day] = n.asleepMinutes; out[day] = Morning(value: v, imported: false) }
        }
        return out
    }
}
