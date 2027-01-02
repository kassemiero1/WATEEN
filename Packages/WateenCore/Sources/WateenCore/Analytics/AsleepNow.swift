import Foundation

/// Asleep or awake at `at`, from the band's last minutes alone. Shown to friends only: no score reads it,
/// and the night itself is still found by SleepAnalyzer once it is over.
///
/// Asleep: the last 12 minutes mostly (80%) without movement and with the heart rate within 20 of the usual
/// resting rate. Awake again: less than half of the last 10. Chosen on 1-15 Dec 2026 against WHOOP's sleep
/// times and then scored once on 16-30 Dec: right 95% of the time, all 20 sleeps seen, sleep noticed
/// 12 minutes in and waking 5 minutes after (the middle of each). Ported to Kotlin in shared/health/AsleepNow.kt.
public struct AsleepNow: Equatable, Sendable, Codable {
    public let asleep: Bool
    /// When that began; nil when it was so from the first minute looked at.
    public let since: Date?
    /// The newest minute looked at.
    public let at: Date

    private static let into = 24, out = 20, gap = 40

    /// `resting`: the usual resting heart rate, when there is one. nil when the band wasn't worn for the last
    /// minutes, or sends heart rate only.
    public init?(epochs: [Epoch], resting: Double?) {
        let e = epochs.filter { $0.bpm != nil }.sorted { $0.start < $1.start }
        guard let a = e.first, let z = e.last else { return nil }
        func slot(_ x: Epoch) -> Int { Int(x.start.timeIntervalSince1970 / 30) }
        let first = slot(a), n = slot(z) - first + 1
        guard n <= 20_000 else { return nil }
        var worn = [Bool](repeating: false, count: n), calm = worn
        let limit = (resting ?? 62) + 20
        for x in e {
            let i = slot(x) - first
            worn[i] = true
            calm[i] = (x.motion == nil || x.motion == .still || x.motion == .sleep) && (x.movement ?? 1) < SleepAnalyzer.movementThreshold && x.bpm! <= limit
        }
        func count(_ of: [Bool], _ i: Int, _ last: Int) -> Double { Double(of[max(0, i - last + 1)...i].filter { $0 }.count) }
        var asleep = false, since: Int?, missing = 0
        for i in 0..<n {
            missing = worn[i] ? 0 : missing + 1
            if missing > Self.gap { if asleep { since = nil }; asleep = false; continue }
            if asleep {
                let w = count(worn, i, Self.out)
                if w >= 0.7 * Double(Self.out), count(calm, i, Self.out) <= 0.5 * w { asleep = false; since = i - Self.out / 2 }
            } else {
                let w = count(worn, i, Self.into)
                if w >= 0.7 * Double(Self.into), count(calm, i, Self.into) >= 0.8 * w { asleep = true; since = max(0, i - Self.into + 1) }
            }
        }
        // Too little to say: the band was only just put on, or sends no movement.
        if !asleep, count(worn, n - 1, Self.out) < 0.7 * Double(Self.out) { return nil }
        guard e.suffix(Self.out).contains(where: { $0.movement != nil }) else { return nil }
        func date(_ i: Int) -> Date { Date(timeIntervalSince1970: Double(first + i) * 30) }
        self.asleep = asleep; self.since = since.map(date); at = date(n - 1)
    }

    /// The middle resting heart rate of the last 14 nights, once there are 3.
    public static func resting(_ nights: [SleepNight]) -> Double? {
        let r = Array(nights.compactMap(\.restingHR).suffix(14))
        return r.count >= 3 ? Stats.percentile(r, 50) : nil
    }
}
