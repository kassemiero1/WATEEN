import Foundation

// MARK: - Workout detection
//
// A workout is 10+ minutes with heart rate at or above 50 % of heart-rate
// reserve (Karvonen), allowing dips of up to 3 minutes. Walking vs running is
// guessed from step cadence when the band reports steps.
//
// 13 Dec 2026: looser rules (40 % of reserve, or 30 % with any movement, rests
// up to 5 minutes) were tried for a day and found activities on days Mazen sat
// still. These are the rules from before, which matched his days (approved).

public struct DetectedWorkout: Codable, Hashable, Sendable, Identifiable {
    public var id: Date { start }
    public let start: Date
    public let end: Date
    public let avgHR: Double
    public let maxHR: Double
    public let strain: Double
    public let stepsPerMinute: Double?

    public var minutes: Double { end.timeIntervalSince(start) / 60 }

    public var guess: String {
        guard let spm = stepsPerMinute else { return "Workout" }
        return spm >= 140 ? "Run" : spm >= 70 ? "Walk" : "Workout"
    }
}

public enum WorkoutDetector {
    public static func detect(_ epochs: [Epoch], restingHR: Double, age: Int, female: Bool,
                              minMinutes: Double = 10, zones: HeartZones? = nil) -> [DetectedWorkout] {
        let hrMax = zones?.maxHR ?? HeartZones.ageMax(age: age)
        let threshold = restingHR + 0.5 * (hrMax - restingHR)
        let e = epochs.sorted { $0.start < $1.start }
        var out: [DetectedWorkout] = []
        var i = 0
        while i < e.count {
            guard let hr = e[i].bpm, hr >= threshold else { i += 1; continue }
            var j = i, lastHigh = i, dip = 0
            while j + 1 < e.count {
                let next = e[j + 1]
                // A data gap over 3 minutes ends the bout.
                if next.start.timeIntervalSince(e[j].start) > 180 { break }
                if (next.bpm ?? 0) >= threshold { lastHigh = j + 1; dip = 0 } else { dip += 1; if dip > 6 { break } }
                j += 1
            }
            let bout = Array(e[i...lastHigh])
            let mins = Double(bout.count) * Epoch.length / 60
            let hrs = bout.compactMap(\.bpm)
            if mins >= minMinutes, !hrs.isEmpty {
                let steps = bout.reduce(0) { $0 + $1.steps }
                let s = StrainScore(epochs: bout, restingHR: restingHR, age: age, female: female, zones: zones)
                out.append(DetectedWorkout(start: bout.first!.start, end: bout.last!.start.addingTimeInterval(Epoch.length),
                                           avgHR: hrs.reduce(0, +) / Double(hrs.count), maxHR: hrs.max() ?? 0,
                                           strain: s.strain, stepsPerMinute: steps > 0 ? Double(steps) / mins : nil))
            }
            i = lastHigh + 1
        }
        return out
    }
}
