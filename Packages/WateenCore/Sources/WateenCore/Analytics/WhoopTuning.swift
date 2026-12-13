import Foundation

// MARK: - Tuning to the person's own Whoop export (approved by Mazen, 13 Dec 2026)
//
// Whoop doesn't publish its formulas, so Wateen's strain, recovery, sleep score
// and sleep need are shaped like Whoop's and then tuned to the person's own
// Whoop export each time one is imported:
//   Strain     the curve from TRIMP to 0-21, fitted to Whoop's day and activity
//              strain against the band's TRIMP for the same hours.
//   Recovery   the weights for HRV, resting HR and sleep performance, fitted to
//              Whoop's recovery from Whoop's own HRV, resting HR and sleep
//              performance (so the band's sensor doesn't bias the fit).
//   Sleep      the sleep score's floor and timing/efficiency penalties, fitted to
//              Whoop's sleep performance from Whoop's own hours vs. need,
//              consistency and efficiency.
//   Need       the baseline: Whoop's need minus its debt and strain parts plus
//              the naps it took off, the median over the export's nights.
// Every fit is pulled toward the standard values (fitted on Mazen's export,
// Dec 2026) and kept only when it reads closer to Whoop than they do, so a
// short or odd export can't make the numbers worse. A part with too little
// data keeps the standard values.

public struct WhoopTuning: Codable, Sendable, Equatable {
    // Strain = k × ln(1 + TRIMP / c) + slope × TRIMP, capped at 21.
    public var strainK = 2.55, strainC = 2.5, strainSlope = 0.0025
    // Recovery = 55 + hrv × Δln RMSSD + rhr × Δresting HR + sleep × (sleep performance − pivot).
    public var hrvWeight = 83.5, rhrWeight = -0.5, sleepWeight = 0.82, sleepPivot = 65.0
    // Sleep score = min(floor + (1 − floor/100) × hours, 100 − timing × (100 − regularity) − efficiency × (100 − efficiency %)).
    public var hoursFloor = 10.0, timingPenalty = 0.3, efficiencyPenalty = 0.4
    /// Baseline sleep need fitted from the export, in hours (nil: not fitted).
    public var sleepBaseHours: Double?

    /// How many Whoop days or activities each part was fitted on (0: standard values).
    public var strainPoints = 0, recoveryPoints = 0, sleepPoints = 0, needPoints = 0
    /// Average distance from Whoop before and after tuning, for the record.
    public var strainError: (before: Double, after: Double)? {
        get { strainErr.count == 2 ? (strainErr[0], strainErr[1]) : nil } set { strainErr = newValue.map { [$0.before, $0.after] } ?? [] }
    }
    public var recoveryError: (before: Double, after: Double)? {
        get { recoveryErr.count == 2 ? (recoveryErr[0], recoveryErr[1]) : nil } set { recoveryErr = newValue.map { [$0.before, $0.after] } ?? [] }
    }
    public var sleepError: (before: Double, after: Double)? {
        get { sleepErr.count == 2 ? (sleepErr[0], sleepErr[1]) : nil } set { sleepErr = newValue.map { [$0.before, $0.after] } ?? [] }
    }
    var strainErr: [Double] = [], recoveryErr: [Double] = [], sleepErr: [Double] = []
    public var fittedAt: Date?

    public init() {}

    public static let standard = WhoopTuning()

    public static func == (a: WhoopTuning, b: WhoopTuning) -> Bool {
        a.strainK == b.strainK && a.strainC == b.strainC && a.strainSlope == b.strainSlope
            && a.hrvWeight == b.hrvWeight && a.rhrWeight == b.rhrWeight && a.sleepWeight == b.sleepWeight && a.sleepPivot == b.sleepPivot
            && a.hoursFloor == b.hoursFloor && a.timingPenalty == b.timingPenalty && a.efficiencyPenalty == b.efficiencyPenalty
            && a.sleepBaseHours == b.sleepBaseHours
    }

    /// Short text that changes whenever the numbers do (for caches and "worked out again" checks).
    public var fingerprint: String {
        [strainK, strainC, strainSlope, hrvWeight, rhrWeight, sleepWeight, sleepPivot, hoursFloor, timingPenalty, efficiencyPenalty, sleepBaseHours ?? 0]
            .map { String(format: "%.4f", $0) }.joined(separator: ",")
    }

    private static let lock = NSLock()
    private static var active = WhoopTuning.standard
    /// The tuning every score uses (standard until the app sets the person's own).
    public static var current: WhoopTuning {
        get { lock.lock(); defer { lock.unlock() }; return active }
        set { lock.lock(); active = newValue; lock.unlock() }
    }

    // MARK: The formulas

    public func strain(trimp t: Double) -> Double {
        let t = max(0, t)
        return strainK * log(1 + t / strainC) + strainSlope * t
    }

    public func recovery(deltaLnRMSSD: Double, deltaRestingHR: Double, sleepPerformance: Double) -> Double {
        Double(RecoveryScore.neutral) + hrvWeight * deltaLnRMSSD + rhrWeight * deltaRestingHR + sleepWeight * (sleepPerformance - sleepPivot)
    }

    public func sleepScore(hours h: Double, regularity r: Double?, efficiency e: Double) -> Double {
        let ceiling = 100 - timingPenalty * (100 - (r ?? 100)) - efficiencyPenalty * (100 - e)
        return max(0, min(100, min(hoursFloor + (1 - hoursFloor / 100) * h, ceiling)))
    }
}

// MARK: - Fitting

public enum WhoopTuningFit {
    /// A Whoop day or activity next to the band's TRIMP for the same hours.
    public struct StrainPoint: Sendable { public let trimp: Double, whoop: Double
        public init(trimp: Double, whoop: Double) { self.trimp = trimp; self.whoop = whoop } }

    /// Everything that can be fitted: `strain` comes from the band's records (the app
    /// works it out); the rest is in the export.
    public static func fit(days: [WhoopDay], naps: [WhoopNap], strain: [StrainPoint], from start: WhoopTuning = .standard) -> WhoopTuning {
        var c = start
        fitStrain(strain, into: &c)
        fitRecovery(days, into: &c)
        fitSleepScore(days, into: &c)
        fitNeed(days, naps: naps, into: &c)
        return c
    }

    static func mean(_ x: [Double]) -> Double { x.isEmpty ? 0 : x.reduce(0, +) / Double(x.count) }

    // Strain: a grid over k and c (the straight part stays), at least 6 points.
    static func fitStrain(_ pts: [StrainPoint], into c: inout WhoopTuning) {
        let pts = pts.filter { $0.trimp > 0 && $0.whoop > 0 }
        guard pts.count >= 6 else { return }
        let start = c
        func err(_ k: Double, _ cc: Double) -> Double {
            var m = start; m.strainK = k; m.strainC = cc
            return mean(pts.map { abs(min(21, m.strain(trimp: $0.trimp)) - $0.whoop) })
        }
        let before = err(c.strainK, c.strainC)
        var best = (e: Double.infinity, k: c.strainK, c: c.strainC)
        for k in stride(from: 1.5, through: 4.5, by: 0.05) {
            for cc in stride(from: 0.5, through: 12, by: 0.25) {
                // A gentle pull toward the standard curve.
                let e = err(k, cc) + 0.05 * (abs(k - WhoopTuning.standard.strainK) / WhoopTuning.standard.strainK
                                             + abs(cc - WhoopTuning.standard.strainC) / WhoopTuning.standard.strainC)
                if e < best.e { best = (e, k, cc) }
            }
        }
        let after = err(best.k, best.c)
        guard after < before - 0.05 else { c.strainError = (before, before); return }
        c.strainK = best.k; c.strainC = best.c
        c.strainPoints = pts.count; c.strainError = (before, after)
    }

    /// Rows for recovery: Whoop's own ln HRV and resting HR against the 30 days before (3+), and its sleep performance.
    static func recoveryRows(_ days: [WhoopDay]) -> [(x: [Double], y: Double)] {
        let d = days.sorted { $0.cycleStart < $1.cycleStart }
        var rows: [(x: [Double], y: Double)] = []
        for i in d.indices {
            guard let y = d[i].recovery, let hrv = d[i].hrv, hrv > 0, let rhr = d[i].restingHR, let perf = d[i].sleepPerformance else { continue }
            let prior = d[max(0, i - 30)..<i]
            let ln = prior.compactMap(\.hrv).filter { $0 > 0 }.map { log($0) }
            let rh = prior.compactMap(\.restingHR)
            guard ln.count >= 3, rh.count >= 3 else { continue }
            rows.append(([log(hrv) - mean(ln), rhr - mean(rh), perf], y))
        }
        return rows
    }

    // Recovery: least squares pulled toward the standard weights (ridge), at least 8 mornings.
    static func fitRecovery(_ days: [WhoopDay], into c: inout WhoopTuning) {
        let rows = recoveryRows(days)
        guard rows.count >= 8 else { return }
        func err(_ m: WhoopTuning) -> Double {
            mean(rows.map { abs(min(99, max(1, m.recovery(deltaLnRMSSD: $0.x[0], deltaRestingHR: $0.x[1], sleepPerformance: $0.x[2]))) - $0.y) })
        }
        let before = err(c)
        // y - 55 = a + h x0 + r x1 + s x2, with a = -s × pivot.
        let s0 = WhoopTuning.standard
        let prior = [-s0.sleepWeight * s0.sleepPivot, s0.hrvWeight, s0.rhrWeight, s0.sleepWeight]
        let scale = [10.0, 20, 1, 0.2]
        let lambda = 2.0
        var ata = [[Double]](repeating: [Double](repeating: 0, count: 4), count: 4)
        var atb = [Double](repeating: 0, count: 4)
        for r in rows {
            let v = [1, r.x[0], r.x[1], r.x[2]], t = r.y - Double(RecoveryScore.neutral)
            for i in 0..<4 { atb[i] += v[i] * t; for j in 0..<4 { ata[i][j] += v[i] * v[j] } }
        }
        for i in 0..<4 { let w = lambda / (scale[i] * scale[i]); ata[i][i] += w; atb[i] += w * prior[i] }
        guard let th = solve(ata, atb) else { return }
        var m = c
        m.hrvWeight = min(150, max(30, th[1]))
        m.rhrWeight = min(0, max(-3, th[2]))
        m.sleepWeight = min(1.2, max(0.3, th[3]))
        m.sleepPivot = min(90, max(40, -th[0] / m.sleepWeight))
        let after = err(m)
        guard after < before - 0.1 else { c.recoveryError = (before, before); return }
        m.recoveryPoints = rows.count; m.recoveryError = (before, after)
        c = m
    }

    // Sleep score: a grid over the floor and the two penalties, at least 7 nights.
    static func fitSleepScore(_ days: [WhoopDay], into c: inout WhoopTuning) {
        let rows: [(h: Double, r: Double?, e: Double, y: Double)] = days.compactMap { d in
            guard let y = d.sleepPerformance, let asleep = d.asleepMin, let need = d.sleepNeedMin, need > 0, let eff = d.efficiency else { return nil }
            return (min(100, asleep / need * 100), d.sleepConsistency, eff <= 1 ? eff * 100 : eff, y)
        }
        guard rows.count >= 7 else { return }
        func err(_ m: WhoopTuning) -> Double { mean(rows.map { abs(m.sleepScore(hours: $0.h, regularity: $0.r, efficiency: $0.e) - $0.y) }) }
        let before = err(c)
        var best = (e: Double.infinity, m: c)
        for f in stride(from: 0.0, through: 25, by: 1) {
            for t in stride(from: 0.1, through: 0.6, by: 0.05) {
                for e in stride(from: 0.0, through: 1.0, by: 0.1) {
                    var m = c; m.hoursFloor = f; m.timingPenalty = t; m.efficiencyPenalty = e
                    let s = WhoopTuning.standard
                    let v = err(m) + 0.05 * (abs(f - s.hoursFloor) / 10 + abs(t - s.timingPenalty) / 0.3 + abs(e - s.efficiencyPenalty) / 0.4)
                    if v < best.e { best = (v, m) }
                }
            }
        }
        let after = err(best.m)
        guard after < before - 0.1 else { c.sleepError = (before, before); return }
        c.hoursFloor = best.m.hoursFloor; c.timingPenalty = best.m.timingPenalty; c.efficiencyPenalty = best.m.efficiencyPenalty
        c.sleepPoints = rows.count; c.sleepError = (before, after)
    }

    // Need: baseline = need − debt − strain part + naps since the night before, median of 3+ nights.
    static func fitNeed(_ days: [WhoopDay], naps: [WhoopNap], into c: inout WhoopTuning) {
        let d = days.sorted { $0.cycleStart < $1.cycleStart }
        var bases: [Double] = []
        for i in d.indices.dropFirst() {
            guard let need = d[i].sleepNeedMin, let debt = d[i].sleepDebtMin, let onset = d[i].sleepOnset,
                  d[i].cycleStart.timeIntervalSince(d[i - 1].cycleStart) < 36 * 3600 else { continue }
            let strainPart = d[i - 1].strain.map { 1.6 * exp(min(21, max(0, $0)) / 4.6) } ?? 0
            let since = d[i - 1].wakeOnset ?? onset.addingTimeInterval(-16 * 3600)
            let napped = naps.filter { $0.onset > since && $0.onset < onset }.compactMap(\.asleepMin).reduce(0, +)
            bases.append(need - debt - strainPart + napped)
        }
        guard bases.count >= 3 else { return }
        let sorted = bases.sorted()
        let median = sorted.count % 2 == 1 ? sorted[sorted.count / 2] : (sorted[sorted.count / 2 - 1] + sorted[sorted.count / 2]) / 2
        c.sleepBaseHours = (min(10, max(6, median / 60)) * 60).rounded() / 60
        c.needPoints = bases.count
    }

    /// Gaussian elimination with partial pivoting.
    static func solve(_ a: [[Double]], _ b: [Double]) -> [Double]? {
        var m = a, v = b
        let n = v.count
        for col in 0..<n {
            guard let p = (col..<n).max(by: { abs(m[$0][col]) < abs(m[$1][col]) }), abs(m[p][col]) > 1e-12 else { return nil }
            m.swapAt(col, p); v.swapAt(col, p)
            for r in (col + 1)..<n {
                let f = m[r][col] / m[col][col]
                for k in col..<n { m[r][k] -= f * m[col][k] }
                v[r] -= f * v[col]
            }
        }
        var x = [Double](repeating: 0, count: n)
        for r in stride(from: n - 1, through: 0, by: -1) {
            x[r] = (v[r] - ((r + 1)..<n).reduce(0) { $0 + m[r][$1] * x[$1] }) / m[r][r]
        }
        return x
    }
}
