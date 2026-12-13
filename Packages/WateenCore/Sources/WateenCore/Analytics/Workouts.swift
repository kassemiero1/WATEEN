import Foundation

// MARK: - Workout detection
//
// WHOOP finds activities from moderate effort, through short rests, and counts
// housework and brisk walks. An epoch is active when its heart rate (median of
// three neighbours) is at 40 % of heart-rate reserve or more, or at 30 % or more
// while the band sees steps or movement. A bout runs through rests of up to 5
// minutes, and bouts less than 5 minutes apart join. It counts when it lasts 10+
// minutes and either averages 45 %+ of reserve or was moving for at least half of
// it, so sitting with a raised heart rate (stress, heat, caffeine) isn't a
// workout. Walking vs running is guessed from step cadence when the band reports
// steps. Before 13 Dec 2026: 50 % of reserve, rests up to 3 minutes, no movement.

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
        let reserve = max(20, hrMax - restingHR)
        let e = epochs.sorted { $0.start < $1.start }
        guard !e.isEmpty else { return [] }
        let shares: [Double?] = e.indices.map { i in
            let near = e[max(0, i - 1)...min(e.count - 1, i + 1)]
                .filter { abs($0.start.timeIntervalSince(e[i].start)) <= 60 }.compactMap(\.bpm).sorted()
            guard e[i].bpm != nil, !near.isEmpty else { return nil }
            return (near[near.count / 2] - restingHR) / reserve
        }
        let moving = e.map { $0.steps >= 10 || ($0.movement ?? 0) >= 0.05 }
        func active(_ i: Int) -> Bool {
            guard let f = shares[i] else { return false }
            return f >= 0.4 || (f >= 0.3 && moving[i])
        }
        let maxRest = 10        // epochs (5 minutes)
        var bouts: [ClosedRange<Int>] = []
        var i = 0
        while i < e.count {
            guard active(i) else { i += 1; continue }
            var j = i, lastActive = i, rest = 0
            while j + 1 < e.count {
                // A data gap over 5 minutes ends the bout.
                if e[j + 1].start.timeIntervalSince(e[j].start) > 300 { break }
                j += 1
                if active(j) { lastActive = j; rest = 0 } else { rest += 1; if rest > maxRest { break } }
            }
            if let prev = bouts.last, e[i].start.timeIntervalSince(e[prev.upperBound].start) <= 300 {
                bouts[bouts.count - 1] = prev.lowerBound...lastActive
            } else {
                bouts.append(i...lastActive)
            }
            i = lastActive + 1
        }
        return bouts.compactMap { r in
            let bout = Array(e[r])
            let mins = bout.last!.start.addingTimeInterval(Epoch.length).timeIntervalSince(bout.first!.start) / 60
            guard mins >= minMinutes else { return nil }
            let hrs = bout.compactMap(\.bpm)
            guard !hrs.isEmpty else { return nil }
            let avg = hrs.reduce(0, +) / Double(hrs.count)
            let movingShare = Double(r.filter { moving[$0] }.count) / Double(r.count)
            guard (avg - restingHR) / reserve >= 0.45 || movingShare >= 0.5 else { return nil }
            let steps = bout.reduce(0) { $0 + $1.steps }
            let s = StrainScore(epochs: bout, restingHR: restingHR, age: age, female: female, zones: zones)
            return DetectedWorkout(start: bout.first!.start, end: bout.last!.start.addingTimeInterval(Epoch.length),
                                   avgHR: Epoch.averageHR(bout) ?? avg, maxHR: bout.compactMap(\.topBPM).max() ?? 0,
                                   strain: s.strain, stepsPerMinute: steps > 0 ? Double(steps) / mins : nil)
        }
    }
}
