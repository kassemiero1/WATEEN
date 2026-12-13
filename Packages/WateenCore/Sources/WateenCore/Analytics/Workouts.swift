import Foundation

// MARK: - Workout detection
//
// A workout is heart rate at or above 50 % of heart-rate reserve (Karvonen),
// allowing dips of up to 3 minutes; bouts up to 8 minutes apart are one session,
// and a session counts from 12 minutes. Walking vs running is guessed from step
// cadence when the band reports steps.
//
// 13 Dec 2026: looser rules (40 % of reserve, or 30 % with any movement, rests
// up to 5 minutes) found 96 activities over Mazen's 1-13 Dec where WHOOP found 13,
// 13 of them on a day he sat still. Replayed on the same days, these rules find
// WHOOP's activities with 2 extra and none on the still days (approved).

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
    /// Bouts this close together are one session (WHOOP's 12:48-13:48 on 12 Dec 2026 was
    /// two bouts 8 minutes apart in the band's data).
    public static let joinGap: TimeInterval = 8 * 60

    public static func detect(_ epochs: [Epoch], restingHR: Double, age: Int, female: Bool,
                              minMinutes: Double = 12, zones: HeartZones? = nil) -> [DetectedWorkout] {
        let hrMax = zones?.maxHR ?? HeartZones.ageMax(age: age)
        let threshold = restingHR + 0.5 * (hrMax - restingHR)
        let e = epochs.sorted { $0.start < $1.start }
        var bouts: [ClosedRange<Int>] = []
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
            if let prev = bouts.last,
               e[i].start.timeIntervalSince(e[prev.upperBound].start.addingTimeInterval(Epoch.length)) <= joinGap {
                bouts[bouts.count - 1] = prev.lowerBound...lastHigh
            } else {
                bouts.append(i...lastHigh)
            }
            i = lastHigh + 1
        }
        return bouts.compactMap { r in
            let bout = Array(e[r])
            let start = bout[0].start, end = bout[bout.count - 1].start.addingTimeInterval(Epoch.length)
            let mins = end.timeIntervalSince(start) / 60
            let hrs = bout.compactMap(\.bpm)
            guard mins >= minMinutes, !hrs.isEmpty else { return nil }
            let steps = bout.reduce(0) { $0 + $1.steps }
            let s = StrainScore(epochs: bout, restingHR: restingHR, age: age, female: female, zones: zones)
            return DetectedWorkout(start: start, end: end, avgHR: Epoch.averageHR(bout) ?? hrs.reduce(0, +) / Double(hrs.count),
                                   maxHR: bout.compactMap(\.topBPM).max() ?? hrs.max() ?? 0,
                                   strain: s.strain, stepsPerMinute: steps > 0 ? Double(steps) / mins : nil)
        }
    }
}
