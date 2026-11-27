import Foundation

public struct CaffeineDose: Hashable, Sendable, Codable {
    public var milligrams: Double
    public var time: Date
    public init(milligrams: Double, time: Date) {
        self.milligrams = milligrams
        self.time = time
    }
}

/// Estimates how much caffeine is still in the body with a one-compartment
/// model: first-order absorption (peak about 45 minutes after a drink) and
/// first-order elimination with the user's half-life (average adult about 5 h,
/// commonly 3 to 7 h). This is an estimate, and the UI labels it that way.
public struct CaffeineModel: Sendable {
    public var halfLifeHours: Double
    /// Absorption rate constant per hour. 5/h puts the peak near 45 minutes.
    public var absorptionRate: Double = 5

    public init(halfLifeHours: Double = 5) {
        self.halfLifeHours = halfLifeHours
    }

    var eliminationRate: Double { log(2) / halfLifeHours }

    /// Milligrams of caffeine in the body at `date` from all doses taken before it.
    public func amount(at date: Date, doses: [CaffeineDose]) -> Double {
        let ka = absorptionRate, ke = eliminationRate
        return doses.reduce(0) { sum, dose in
            let t = date.timeIntervalSince(dose.time) / 3600
            guard t > 0 else { return sum }
            let bateman = ka / (ka - ke) * (exp(-ke * t) - exp(-ka * t))
            return sum + dose.milligrams * bateman
        }
    }

    /// Sampled curve for charts.
    public func curve(from start: Date, to end: Date, step: TimeInterval = 600, doses: [CaffeineDose]) -> [CaffeinePoint] {
        guard end > start else { return [] }
        return stride(from: start.timeIntervalSinceReferenceDate, through: end.timeIntervalSinceReferenceDate, by: step).map {
            let t = Date(timeIntervalSinceReferenceDate: $0)
            return CaffeinePoint(time: t, milligrams: amount(at: t, doses: doses))
        }
    }

    /// First time at or after `date` when the level is below `threshold` and no longer rising.
    /// Returns `date` itself if it is already below and recent drinks won't push it back over.
    public func timeBelow(_ threshold: Double, after date: Date, doses: [CaffeineDose], horizonHours: Double = 36) -> Date? {
        let peakCheck = [0.0, 1800, 3600].map { amount(at: date.addingTimeInterval($0), doses: doses) }
        if peakCheck.allSatisfy({ $0 < threshold }) { return date }
        // Start after the most recent drink has peaked so we don't stop on the way up.
        let lastDose = doses.map(\.time).filter { $0 <= date }.max() ?? date
        var t = max(date, lastDose.addingTimeInterval(3600))
        let end = date.addingTimeInterval(horizonHours * 3600)
        while t <= end {
            if amount(at: t, doses: doses) < threshold { return t }
            t = t.addingTimeInterval(300)
        }
        return nil
    }
}

public struct CaffeinePoint: Hashable, Sendable, Identifiable {
    public let time: Date
    public let milligrams: Double
    public var id: Date { time }
}

/// Common drinks with typical caffeine content (milligrams per serving).
public struct CaffeinePreset: Hashable, Sendable, Identifiable {
    public let id: String
    public let name: String
    public let milligrams: Double
    public let symbol: String

    public static let all: [CaffeinePreset] = [
        .init(id: "espresso", name: "Espresso", milligrams: 63, symbol: "cup.and.saucer.fill"),
        .init(id: "coffee", name: "Coffee", milligrams: 95, symbol: "mug.fill"),
        .init(id: "arabic", name: "Arabic coffee", milligrams: 30, symbol: "cup.and.saucer"),
        .init(id: "tea", name: "Tea", milligrams: 47, symbol: "leaf.fill"),
        .init(id: "energy", name: "Energy drink", milligrams: 80, symbol: "bolt.fill"),
        .init(id: "cola", name: "Cola", milligrams: 34, symbol: "takeoutbag.and.cup.and.straw.fill"),
    ]
}
