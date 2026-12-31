import Foundation

// MARK: - Swappable methods for the bake-off
//
// Each metric has several versions: Wateen's own (v1), and re-implementations
// of the methods NOOP (ryanbr/noop, StrandAnalytics) and OpenStrap
// (OpenStrap/analytics) describe, plus a few published variants. These are
// written from their documented formulas and constants, not copied code, and
// simplified where they rely on signals Wateen doesn't have (respiration,
// raw 3-axis gravity, LF/HF); each version's `note` says what was simplified.

public enum BakeoffMetric: String, CaseIterable, Codable, Sendable, Identifiable {
    // Recovery
    case recovery, hrv, restingHR, respiratoryRate, skinTemp, spo2
    // Sleep
    case sleepTime, inBed, efficiency, lightMin, deepMin, remMin, awakeMin, stages
    case sleepPerformance, sleepNeed, sleepDebt
    // Day
    case strain, calories, dayAvgHR, dayMaxHR
    // Workouts
    case workoutFound, workoutStrain, workoutAvgHR, workoutMaxHR, workoutZones, workoutCalories

    public var id: Self { self }

    public enum Group: String, CaseIterable, Sendable { case recovery = "Recovery", sleep = "Sleep", day = "Strain", workouts = "Workouts" }

    public var group: Group {
        switch self {
        case .recovery, .hrv, .restingHR, .respiratoryRate, .skinTemp, .spo2: .recovery
        case .sleepTime, .inBed, .efficiency, .lightMin, .deepMin, .remMin, .awakeMin, .stages,
             .sleepPerformance, .sleepNeed, .sleepDebt: .sleep
        case .strain, .calories, .dayAvgHR, .dayMaxHR: .day
        default: .workouts
        }
    }

    public var title: String {
        switch self {
        case .recovery: "Recovery"
        case .hrv: "HRV"
        case .restingHR: "Resting HR"
        case .respiratoryRate: "Respiratory rate"
        case .skinTemp: "Skin temperature"
        case .spo2: "Blood oxygen"
        case .sleepTime: "Time asleep"
        case .inBed: "Time in bed"
        case .efficiency: "Sleep efficiency"
        case .lightMin: "Light sleep"
        case .deepMin: "Deep sleep"
        case .remMin: "REM sleep"
        case .awakeMin: "Awake in bed"
        case .stages: "Stage timeline"
        case .sleepPerformance: "Sleep performance"
        case .sleepNeed: "Sleep need"
        case .sleepDebt: "Sleep debt"
        case .strain: "Day strain"
        case .calories: "Calories"
        case .dayAvgHR: "Day average HR"
        case .dayMaxHR: "Day max HR"
        case .workoutFound: "Workouts found"
        case .workoutStrain: "Workout strain"
        case .workoutAvgHR: "Workout average HR"
        case .workoutMaxHR: "Workout max HR"
        case .workoutZones: "Workout HR zones"
        case .workoutCalories: "Workout calories"
        }
    }

    public var unit: String {
        switch self {
        case .hrv: "ms"
        case .restingHR, .dayAvgHR, .dayMaxHR, .workoutAvgHR, .workoutMaxHR: "bpm"
        case .respiratoryRate: "/min"
        case .skinTemp: "°C"
        case .recovery, .spo2, .efficiency, .sleepPerformance, .workoutFound: "%"
        case .stages: "% agree"
        case .calories, .workoutCalories: "kcal"
        case .strain, .workoutStrain: ""
        default: "min"
        }
    }
}

public struct MethodInfo: Hashable, Codable, Sendable, Identifiable {
    public let id: String
    public let name: String
    public let version: String
    public let note: String
}

// MARK: Shared helpers

enum BK {
    static func median(_ x: [Double]) -> Double? { Stats.percentile(x, 50) }

    /// Robust z helpers: median and MAD scaled to SD (x 1.4826).
    static func mad(_ x: [Double]) -> Double? {
        guard let m = median(x) else { return nil }
        return median(x.map { abs($0 - m) }).map { $0 * 1.4826 }
    }

    /// Malik local-median filter: keep 300-2000 ms, drop beats > 20 % from the
    /// median of their neighbours (radius beats each side).
    static func malik(_ rr: [Double], radius: Int = 2) -> [Double] {
        let r = rr.filter { (300...2000).contains($0) }
        guard r.count > 2 else { return r }
        var out: [Double] = []
        for i in r.indices {
            let lo = max(0, i - radius), hi = min(r.count - 1, i + radius)
            let nb = (lo...hi).filter { $0 != i }.map { r[$0] }
            guard let m = median(nb), m > 0 else { continue }
            if abs(r[i] - m) / m <= 0.2 { out.append(r[i]) }
        }
        return out
    }

    static func rmssd(clean c: [Double], minDiffs: Int) -> Double? {
        guard c.count - 1 >= minDiffs else { return nil }
        var s = 0.0
        for i in 1..<c.count { let d = c[i] - c[i - 1]; s += d * d }
        return (s / Double(c.count - 1)).squareRoot()
    }

    /// Splits epochs into consecutive windows of `seconds`.
    static func windows(_ e: [Epoch], seconds: Double) -> [[Epoch]] {
        guard let first = e.first?.start else { return [] }
        let g = Dictionary(grouping: e) { Int($0.start.timeIntervalSince(first) / seconds) }
        return g.keys.sorted().map { g[$0]! }
    }

    static func sleepEpochs(_ night: SleepNight, _ epochs: [Epoch]) -> [(Epoch, SleepStage)] {
        let byStart = Dictionary(epochs.map { ($0.start, $0) }, uniquingKeysWith: { a, _ in a })
        return night.stages.enumerated().compactMap { i, s in
            byStart[night.inBed.addingTimeInterval(Double(i) * Epoch.length)].map { ($0, s) }
        }
    }

    static func modeFilter(_ s: [SleepStage], width: Int) -> [SleepStage] {
        let half = width / 2
        return s.indices.map { i in
            let w = s[max(0, i - half)...min(s.count - 1, i + half)]
            let counts = Dictionary(grouping: w, by: { $0 }).mapValues(\.count)
            let best = counts.values.max() ?? 0
            return counts[s[i]] == best ? s[i] : (counts.first { $0.value == best }?.key ?? s[i])
        }
    }

    static func night(from e: [Epoch], stages: [SleepStage], liveOnly: Bool) -> SleepNight? {
        guard let first = e.first, let last = e.last, stages.count == e.count else { return nil }
        var mins: [SleepStage: Double] = [:]
        for s in SleepStage.allCases { mins[s] = Double(stages.filter { $0 == s }.count) / 2 }
        let asleep = Double(stages.filter { $0 != .awake }.count) / 2
        let onset = stages.firstIndex { $0 != .awake } ?? 0
        var wakeups = 0, run = 0
        for s in stages[onset...] { if s == .awake { run += 1 } else { if run >= 4 { wakeups += 1 }; run = 0 } }
        let rr = zip(e, stages).filter { $0.1 == .light || $0.1 == .deep }.flatMap { $0.0.rr }
        let lowest = RHRMethods.lowestRolling(zip(e, stages).map { $0.1 == .awake ? nil : $0.0.bpm }, epochs: 10, minValid: 8)
        let covered = Double(e.filter { Wear.onWrist($0) }.count) / max(1, last.start.timeIntervalSince(first.start) / 30 + 1)
        return SleepNight(inBed: first.start, outOfBed: last.start.addingTimeInterval(Epoch.length), stages: stages,
                          asleepMinutes: asleep, efficiency: asleep * 2 / Double(max(1, stages.count)),
                          latencyMinutes: Double(onset) / 2, wakeups: wakeups, minutes: mins, rmssd: HRV.rmssd(rr),
                          restingHR: SleepAnalyzer.restingHR(night: e, stages: stages) ?? lowest, skinTemp: SleepAnalyzer.skinTemp(e),
                          liveOnly: liveOnly ? true : nil, coverage: min(1, covered), hrvCoverage: nil, oxygen: BloodOxygen.average(e))
    }
}

// MARK: HRV

public enum HRVMethods {
    public typealias Fn = @Sendable (_ night: SleepNight, _ epochs: [Epoch]) -> Double?

    public static let core: [(MethodInfo, Fn)] = [
        (MethodInfo(id: "hrv.wateen.1", name: "Wateen", version: "1",
                    note: "RMSSD over all light and deep sleep beats pooled, 20 % step filter."),
         { n, _ in n.rmssd }),
        (MethodInfo(id: "hrv.noop.1", name: "NOOP", version: "1",
                    note: "Mean of 5-min RMSSDs across the sleep session; Malik 20 % local-median filter (5 beats), 20+ beats per window."),
         { n, e in windowed(n, e, minDiffs: 19, combine: Stats.mean, onlySleep: true) }),
        (MethodInfo(id: "hrv.openstrap.1", name: "OpenStrap", version: "1",
                    note: "Mean of 300 s window RMSSDs, 20+ clean differences each, 20 % vs neighbour median. Jitter and coverage gates left out."),
         { n, e in windowed(n, e, minDiffs: 20, combine: Stats.mean, onlySleep: false) }),
        (MethodInfo(id: "hrv.median5.1", name: "5-min median", version: "1",
                    note: "Median of 5-min RMSSDs over sleep (Task Force 1996 short-term windows), 5+ differences each."),
         { n, e in windowed(n, e, minDiffs: 5, combine: BK.median, onlySleep: true) }),
        (MethodInfo(id: "hrv.lastsws.1", name: "Last deep sleep", version: "1",
                    note: "RMSSD of the last 5 minutes of deep sleep of the night, the window Whoop has said it weights."),
         { n, e in lastDeep(n, e) }),
    ]

    static func windowed(_ n: SleepNight, _ e: [Epoch], minDiffs: Int,
                         combine: ([Double]) -> Double?, onlySleep: Bool) -> Double? {
        let pairs = BK.sleepEpochs(n, e)
        let kept = pairs.filter { !onlySleep || $0.1 != .awake }.map(\.0)
        let values = BK.windows(kept, seconds: 300).compactMap { w in
            BK.rmssd(clean: BK.malik(w.flatMap(\.rr)), minDiffs: minDiffs)
        }
        return combine(values)
    }

    static func lastDeep(_ n: SleepNight, _ e: [Epoch]) -> Double? {
        let pairs = BK.sleepEpochs(n, e)
        guard let lastIdx = pairs.lastIndex(where: { $0.1 == .deep }) else { return nil }
        var i = lastIdx
        while i > 0 && pairs[i - 1].1 == .deep && lastIdx - i < 9 { i -= 1 }
        return BK.rmssd(clean: BK.malik(pairs[i...lastIdx].flatMap { $0.0.rr }), minDiffs: 19)
    }
}

// MARK: Resting HR

public enum RHRMethods {
    public typealias Fn = @Sendable (_ night: SleepNight, _ epochs: [Epoch]) -> Double?

    public static let core: [(MethodInfo, Fn)] = [
        (MethodInfo(id: "rhr.wateen.1", name: "Wateen", version: "3",
                    note: "Average of the calmest nine tenths of the sleep (31 Dec 2026; was the median, before 13 Dec the deep-sleep mean, before that the lowest 5-minute mean, which NOOP ships)."),
         { n, _ in n.restingHR }),
        (MethodInfo(id: "rhr.noop.mean", name: "NOOP session mean", version: "1",
                    note: "Mean of all valid HR (30-220) over the sleep session; NOOP's shadow metric, which tracked Whoop more closely in its own test."),
         { n, e in Stats.mean(BK.sleepEpochs(n, e).compactMap { $0.0.bpm }.filter { (30...220).contains($0) }) }),
        (MethodInfo(id: "rhr.openstrap.1", name: "OpenStrap", version: "1",
                    note: "Lowest rolling 30-minute mean over the night, windows need 90 % of samples on the wrist."),
         { n, e in lowestRolling(BK.sleepEpochs(n, e).map { $0.0.bpm }, epochs: 60, minValid: 54) }),
    ]

    static func lowestRolling(_ hr: [Double?], epochs w: Int, minValid: Int) -> Double? {
        guard hr.count >= w else { return nil }
        var best: Double?
        for i in 0...(hr.count - w) {
            let v = hr[i..<(i + w)].compactMap { $0 }
            if v.count >= minValid, let m = Stats.mean(v) { best = min(best ?? m, m) }
        }
        return best
    }
}

// MARK: Sleep detection and staging

public enum SleepMethods {
    public typealias Fn = @Sendable (_ epochs: [Epoch]) -> SleepNight?

    public static let core: [(MethodInfo, Fn)] = [
        (MethodInfo(id: "sleep.wateen.1", name: "Wateen", version: "1",
                    note: "Longest still, low-HR run (gaps up to 20 min bridged); stages from HR, HRV and stillness."),
         { SleepAnalyzer.analyze($0) }),
        (MethodInfo(id: "sleep.noop.1", name: "NOOP", version: "1",
                    note: "15-min stillness window (70 % still), 20-min gap breaks, 60-min minimum; percentile bands (HR p25/p70, RMSSD p70, HR variability p65), 5-epoch smoothing, no REM in the first 15 min, deep kept to the first third. No respiration."),
         { noop($0) }),
        (MethodInfo(id: "sleep.openstrap.1", name: "OpenStrap", version: "1",
                    note: "Longest immobile block (gaps under 30 min bridged); wake from local arousal HR; REM and deep from weighted robust z of beat-to-beat change, SDNN and HR spread. LF/HF left out."),
         { openstrap($0) }),
    ]

    static func still(_ x: Epoch) -> Bool {
        if let m = x.motion { return m == .sleep || m == .still }
        if let mv = x.movement { return mv < 0.01 }
        return x.steps == 0
    }

    /// Runs where a centred window is mostly still, merged across short wake
    /// stretches; data gaps over `gapMin` always break. Returns the longest.
    static func spine(_ e: [Epoch], windowEpochs: Int, stillFrac: Double, gapMin: Double,
                      mergeMin: Double, minMin: Double) -> Range<Int>? {
        guard !e.isEmpty else { return nil }
        let s = e.map(still)
        let half = windowEpochs / 2
        var sleepy: [Bool] = []
        for i in e.indices {
            let lo = max(0, i - half), hi = min(e.count - 1, i + half)
            let n = Double(s[lo...hi].filter { $0 }.count)
            sleepy.append(n / Double(hi - lo + 1) >= stillFrac)
        }
        var runs: [Range<Int>] = []
        var start: Int?
        for i in 0...e.count {
            let gap = i > 0 && i < e.count && e[i].start.timeIntervalSince(e[i - 1].start) > gapMin * 60
            let on = i < e.count && sleepy[i]
            if let st = start, !on || gap { runs.append(st..<i); start = nil }
            if on && start == nil { start = i }
        }
        var merged: [Range<Int>] = []
        for r in runs {
            if let last = merged.last {
                let between = e[r.lowerBound].start.timeIntervalSince(e[last.upperBound - 1].start)
                let dataGap = (last.upperBound...r.lowerBound).contains { (j: Int) -> Bool in
                    e[j].start.timeIntervalSince(e[j - 1].start) > gapMin * 60
                }
                if between <= mergeMin * 60 && !dataGap {
                    merged[merged.count - 1] = last.lowerBound..<r.upperBound
                    continue
                }
            }
            merged.append(r)
        }
        guard let b = merged.max(by: { $0.count < $1.count }), Double(b.count) / 2 >= minMin else { return nil }
        return b
    }

    static func noop(_ all: [Epoch]) -> SleepNight? {
        let e = all.sorted { $0.start < $1.start }
        guard let r = spine(e, windowEpochs: 30, stillFrac: 0.70, gapMin: 20, mergeMin: 15, minMin: 60) else { return nil }
        let n = Array(e[r])
        // Features over a rolling 5-minute window (±5 epochs).
        struct F { var hr: Double?; var rmssd: Double?; var hrVar: Double?; var moveFrac: Double; var clock: Double }
        let f: [F] = n.indices.map { (i: Int) -> F in
            let lo = max(0, i - 5), hi = min(n.count - 1, i + 5)
            let w = Array(n[lo...hi])
            let hrs = w.compactMap(\.bpm)
            return F(hr: n[i].bpm ?? Stats.mean(hrs), rmssd: BK.rmssd(clean: BK.malik(w.flatMap(\.rr)), minDiffs: 10),
                     hrVar: Stats.sd(hrs), moveFrac: Double(w.filter { !still($0) }.count) / Double(w.count),
                     clock: Double(i) / Double(max(1, n.count - 1)))
        }
        let hrLo = Stats.percentile(f.compactMap(\.hr), 25), hrHi = Stats.percentile(f.compactMap(\.hr), 70)
        let rmHi = Stats.percentile(f.compactMap(\.rmssd), 70), varHi = Stats.percentile(f.compactMap(\.hrVar), 65)
        var labels: [SleepStage] = f.map { (x: F) -> SleepStage in
            let hrLow = x.hr.map { h in hrLo.map { h <= $0 } ?? false } ?? false
            let hrHigh = x.hr.map { h in hrHi.map { h >= $0 } ?? false } ?? false
            let parasymp = x.rmssd.map { v in rmHi.map { v >= $0 } ?? false } ?? true
            let varHigh = x.hrVar.map { v in varHi.map { v >= $0 } ?? false } ?? false
            let isStill = x.moveFrac <= 0.10, moving = x.moveFrac >= 0.15
            if moving && (hrHigh || varHigh || x.hr == nil) { return .awake }
            if isStill && parasymp && hrLow { return .deep }
            if isStill && hrHigh && varHigh { return .rem }
            return .light
        }
        labels = BK.modeFilter(labels, width: 5)
        let onset = labels.firstIndex { $0 != .awake } ?? 0
        let hasEarlyDeep = zip(labels, f).contains { $0.0 == .deep && $0.1.clock <= 1.0 / 3 }
        for i in labels.indices where i >= onset {
            if labels[i] == .rem && i - onset < 30 { labels[i] = .light }
            if labels[i] == .deep && f[i].clock > 1.0 / 3 && hasEarlyDeep { labels[i] = .light }
        }
        let liveOnly = !n.contains { $0.motion != nil || $0.movement != nil }
        return BK.night(from: n, stages: labels, liveOnly: liveOnly)
    }

    static func openstrap(_ all: [Epoch]) -> SleepNight? {
        let e = all.sorted { $0.start < $1.start }
        guard let r = spine(e, windowEpochs: 10, stillFrac: 1.0, gapMin: 30, mergeMin: 30, minMin: 60) else { return nil }
        let n = Array(e[r])
        // Per-epoch features over ±150 s (SDNN) and ±90 s (Rk, beat-to-beat HR change).
        func rr(_ i: Int, _ k: Int) -> [Double] {
            Array(n[max(0, i - k)...min(n.count - 1, i + k)]).flatMap(\.rr).filter { (300...2000).contains($0) }
        }
        let rk: [Double?] = n.indices.map { (i: Int) -> Double? in
            let ihr = rr(i, 3).map { 60000 / $0 }
            guard ihr.count >= 16 else { return nil }
            return Stats.mean(zip(ihr, ihr.dropFirst()).map { abs($1 - $0) })
        }
        let sdnn: [Double?] = n.indices.map { (i: Int) -> Double? in
            let x = rr(i, 5)
            return x.count >= 5 ? Stats.sd(x) : nil
        }
        let hrSd: [Double?] = n.indices.map { (i: Int) -> Double? in
            Stats.sd(Array(n[max(0, i - 3)...min(n.count - 1, i + 3)]).compactMap(\.bpm))
        }
        func z(_ x: [Double?]) -> [Double?] {
            let v = x.compactMap { $0 }
            guard let m = BK.median(v), let s = BK.mad(v), s > 0 else { return x.map { _ in nil } }
            return x.map { $0.map { ($0 - m) / s } }
        }
        let zRk = z(rk), zSd = z(sdnn), zHs = z(hrSd)
        func score(_ i: Int, _ w: (Double, Double, Double)) -> Double? {
            var s = 0.0, t = 0.0
            if let a = zRk[i] { s += w.0 * a; t += abs(w.0) }
            if let b = zSd[i] { s += w.1 * b; t += abs(w.1) }
            if let c = zHs[i] { s += w.2 * c; t += abs(w.2) }
            return t > 0 ? s / t * (abs(w.0) + abs(w.1) + abs(w.2)) : nil
        }
        let hrs = n.map(\.bpm)
        var labels: [SleepStage] = n.indices.map { (i: Int) -> SleepStage in
            // Local arousal threshold: sleep-HR median over ±90 min + max(6, SD).
            let lo = max(0, i - 180), hi = min(n.count - 1, i + 180)
            let local = hrs[lo...hi].compactMap { $0 }
            guard let h = hrs[i], let med = BK.median(local) else { return .light }
            if h >= med + max(6, Stats.sd(local) ?? 0) { return .awake }
            if !still(n[i]), h >= med { return .awake }
            let p25 = Stats.percentile(local, 25) ?? med
            if let s = score(i, (0.43, 0.32, 0.27)), s > 0.5, h >= p25 { return .rem }
            if let s = score(i, (-0.53, -0.41, -0.43)), s > 0.3 { return .deep }
            return .light
        }
        labels = BK.modeFilter(labels, width: 3)
        // Deep bouts under 3 minutes go back to light.
        var i = 0
        while i < labels.count {
            guard labels[i] == .deep else { i += 1; continue }
            var j = i
            while j < labels.count && labels[j] == .deep { j += 1 }
            if j - i < 6 { for k in i..<j { labels[k] = .light } }
            i = j
        }
        let liveOnly = !n.contains { $0.motion != nil || $0.movement != nil }
        return BK.night(from: n, stages: labels, liveOnly: liveOnly)
    }
}

// MARK: Recovery

public struct RecoveryInput: Sendable {
    public let hrv: Double
    public let restingHR: Double
    public let asleepHours: Double
    public let efficiency: Double
    public let skinTemp: Double?
    public let respiratoryRate: Double?
    /// Wateen's sleep performance (0-100), when known.
    public let sleepPerformance: Double?
    public init(hrv: Double, restingHR: Double, asleepHours: Double, efficiency: Double, skinTemp: Double?,
                respiratoryRate: Double? = nil, sleepPerformance: Double? = nil) {
        self.hrv = hrv; self.restingHR = restingHR; self.asleepHours = asleepHours
        self.efficiency = efficiency; self.skinTemp = skinTemp
        self.respiratoryRate = respiratoryRate; self.sleepPerformance = sleepPerformance
    }
}

public enum RecoveryMethods {
    public typealias Fn = @Sendable (_ tonight: RecoveryInput, _ history: [RecoveryInput], _ needHours: Double) -> Double?

    public static let core: [(MethodInfo, Fn)] = [
        (MethodInfo(id: "rec.wateen.1", name: "Wateen", version: "1",
                    note: "Whoop's four inputs as z-scores: ln RMSSD 0.30, resting HR 0.30, breathing 0.30, sleep performance 0.50 ((perf - 70) / 15); S-curve 100 / (1 + e^-(0.35 + 0.9 z))."),
         { t, h, need in wateen(t, h, need) }),
        (MethodInfo(id: "rec.noop.1", name: "NOOP", version: "1",
                    note: "HRV 0.55, resting HR 0.20, sleep 0.15 (centre 85 %, scale 0.12), skin temp 0.05; z with spread x 1.253; logistic k 1.6, offset -0.2 (z 0 is about 58 %). 4+ nights. Respiration left out."),
         { t, h, need in noop(t, h, need) }),
        (MethodInfo(id: "rec.openstrap.1", name: "OpenStrap", version: "1",
                    note: "Robust z (median, MAD); HRV and resting HR averaged as one autonomic input (0.70), skin temp 0.10; logistic 100/(1+e^-z), calibrated after 14 prior scores. 14+ nights. Respiration left out."),
         { t, h, need in openstrap(t, h, need) }),
    ]

    static func wateen(_ t: RecoveryInput, _ h: [RecoveryInput], _ need: Double) -> Double? {
        let hist = Array(h.suffix(30))
        guard hist.count >= 3 else { return nil }
        let ln = hist.map { log($0.hrv) }, rhr = hist.map(\.restingHR)
        guard let lm = Stats.mean(ln), let ls = Stats.sd(ln), let rm = Stats.mean(rhr), let rs = Stats.sd(rhr) else { return nil }
        let hz = (log(t.hrv) - lm) / max(ls, RecoveryScore.floorLnRMSSD)
        let rz = (t.restingHR - rm) / max(rs, RecoveryScore.floorRHR)
        let perf = t.sleepPerformance ?? min(100, t.asleepHours / need * 100)
        let sleep = (perf - 70) / 15
        let rrs = hist.compactMap(\.respiratoryRate)
        var bz = 0.0
        if let v = t.respiratoryRate, rrs.count >= 3, let m = Stats.mean(rrs), let sd = Stats.sd(rrs) {
            bz = (v - m) / max(sd, RecoveryScore.floorBreathing)
        }
        let z = RecoveryScore.wHRV * hz - RecoveryScore.wRHR * rz + RecoveryScore.wSleep * sleep - RecoveryScore.wBreathing * bz
        return min(99, max(1, RecoveryScore.curve(z)))
    }

    static func noop(_ t: RecoveryInput, _ h: [RecoveryInput], _ need: Double) -> Double? {
        let hist = Array(h.suffix(30))
        guard hist.count >= 4 else { return nil }
        func zs(_ x: Double, _ v: [Double]) -> Double? {
            guard let m = Stats.mean(v) else { return nil }
            let spread = v.map { abs($0 - m) }.reduce(0, +) / Double(v.count)
            return (x - m) / max(1.253 * spread, 1e-9)
        }
        var terms: [(Double, Double)] = []
        if let z = zs(t.hrv, hist.map(\.hrv)) { terms.append((z, 0.55)) }
        if let z = zs(t.restingHR, hist.map(\.restingHR)) { terms.append((-z, 0.20)) }
        let perf = min(1, t.asleepHours / need)
        terms.append(((perf - 0.85) / 0.12, 0.15))
        let temps = hist.compactMap(\.skinTemp)
        if let st = t.skinTemp, let m = Stats.mean(temps), temps.count >= 4 { terms.append((-abs(st - m) / 1.0, 0.05)) }
        let w = terms.reduce(0) { $0 + $1.1 }
        guard w > 0 else { return nil }
        let z = terms.reduce(0) { $0 + $1.0 * $1.1 } / w
        return 100 / (1 + exp(-1.6 * (z + 0.20)))
    }

    static func openstrapZ(_ t: RecoveryInput, _ hist: [RecoveryInput]) -> Double? {
        func rz(_ x: Double, _ v: [Double]) -> Double? {
            guard let m = BK.median(v), let s = BK.mad(v), s > 0 else { return nil }
            return (x - m) / s
        }
        guard let hz = rz(t.hrv, hist.map(\.hrv)), let rr = rz(t.restingHR, hist.map(\.restingHR)) else { return nil }
        var terms: [(Double, Double)] = [((hz - rr) / 2, 0.70)]
        let temps = hist.compactMap(\.skinTemp)
        if let st = t.skinTemp, temps.count >= 14, let z = rz(st, temps) { terms.append((-z, 0.10)) }
        let w = terms.reduce(0) { $0 + $1.1 }
        return terms.reduce(0) { $0 + $1.0 * $1.1 } / w
    }

    static func openstrap(_ t: RecoveryInput, _ h: [RecoveryInput], _ need: Double) -> Double? {
        guard h.count >= 14, let z = openstrapZ(t, Array(h.suffix(60))) else { return nil }
        // Prior composite z's, each against its own trailing baseline.
        var prior: [Double] = []
        for i in 14..<h.count { if let p = openstrapZ(h[i], Array(h[max(0, i - 60)..<i])) { prior.append(p) } }
        if prior.count >= 14, let m = BK.median(prior) {
            let sigma = max(0.3, BK.mad(prior) ?? 0.3)
            let centre = min(0.5, max(-0.5, m))
            return 100 / (1 + exp(-0.65 * (z - centre) / sigma))
        }
        return 100 / (1 + exp(-z))
    }
}

// MARK: Strain

public enum StrainMethods {
    public typealias Fn = @Sendable (_ epochs: [Epoch], _ restingHR: Double, _ age: Int, _ female: Bool) -> Double?

    public static let core: [(MethodInfo, Fn)] = [
        (MethodInfo(id: "strain.wateen.1", name: "Wateen", version: "2",
                    note: "Load per minute above 31 % of heart-rate reserve, e^(4 x (share - 0.5)), from the usual resting heart rate; 3.39 + 5.46 x ln(1 + 0.027 x load), capped at 21 (fitted to Whoop, 27 Dec 2026)."),
         { e, r, a, f in e.compactMap(\.bpm).count >= 20 ? StrainScore(epochs: e, restingHR: r, age: a, female: f).strain : nil }),
        (MethodInfo(id: "strain.noop.1", name: "NOOP", version: "1",
                    note: "Edwards-style zones on % heart-rate reserve (50/60/70/80/90 % weigh 1-5) x minutes; 21 x ln(TRIMP+1) / ln 7201."),
         { e, r, a, _ in noop(e, r, a) }),
        (MethodInfo(id: "strain.openstrap.1", name: "OpenStrap", version: "1",
                    note: "Banister per minute, minus the day's quiet-waking load (median HRR); exercise minutes (40 %+ HRR) count in full; 21 x ln(1 + 14u) / ln 15, u = net/400."),
         { e, r, a, f in openstrap(e, r, a, f) }),
    ]

    static func minutes(_ e: [Epoch], _ rest: Double, _ age: Int) -> [Double] {
        let hrMax = 208 - 0.7 * Double(age)
        let byMin = Dictionary(grouping: e.filter { $0.bpm != nil }) { Int($0.start.timeIntervalSince1970 / 60) }
        return byMin.keys.sorted().compactMap { k in
            Stats.mean(byMin[k]!.compactMap(\.bpm)).map { min(1, max(0, ($0 - rest) / max(1, hrMax - rest))) }
        }
    }

    static func noop(_ e: [Epoch], _ rest: Double, _ age: Int) -> Double? {
        let x = minutes(e, rest, age)
        guard x.count >= 10 else { return nil }
        func zone(_ v: Double) -> Double {
            if v >= 0.9 { return 5 }
            if v >= 0.8 { return 4 }
            if v >= 0.7 { return 3 }
            if v >= 0.6 { return 2 }
            if v >= 0.5 { return 1 }
            return 0
        }
        let trimp: Double = x.map(zone).reduce(0, +)
        return min(21, 21 * log(trimp + 1) / log(7201))
    }

    static func openstrap(_ e: [Epoch], _ rest: Double, _ age: Int, _ female: Bool) -> Double? {
        let x = minutes(e, rest, age)
        guard x.count >= 10 else { return nil }
        let (c, b) = female ? (0.86, 1.67) : (0.64, 1.92)
        func load(_ v: Double) -> Double { v * c * exp(b * v) }
        let living = x.filter { $0 < 0.40 }
        let q: Double = living.count >= 60 ? min(0.40, BK.median(living) ?? 0) : 0
        let exercise = x.filter { $0 >= 0.40 }.reduce(0) { $0 + load($1) - load(q) }
        let livingNet = max(0, living.reduce(0) { $0 + load($1) - load(q) })
        let u = min(1, max(0, exercise + livingNet) / 400)
        return 21 * log(1 + u * 14) / log(15)
    }
}

// MARK: Respiratory rate (from breathing's effect on heart rate)

public enum RespMethods {
    public typealias Fn = @Sendable (_ night: SleepNight, _ epochs: [Epoch]) -> Double?

    public static let core: [(MethodInfo, Fn)] = [
        (MethodInfo(id: "resp.wateen.peaks", name: "Wateen peaks", version: "2",
                    note: "Breathing speeds and slows the heart (RSA). R-R detrended by a 5-beat mean; bumps over 3 ms counted per 5-min sleep window; median of windows, put on Whoop's scale (21 Dec 2026; was a 7-beat mean and 2 ms)."),
         // The night's own number, from the stages it was checked on (see SleepAnalyzer.stillSleep).
         { n, e in n.isImported ? SleepAnalyzer.respiratoryRate(of: n, epochs: e) : n.respiratoryRate ?? SleepAnalyzer.respiratoryRate(of: n, epochs: e) }),
        (MethodInfo(id: "resp.wateen.zc", name: "Wateen crossings", version: "1",
                    note: "Same RSA signal, counting zero crossings (two per breath) instead of peaks."),
         { n, e in crossings(n, e) }),
    ]

    /// Zero crossings of the 7-beat-detrended R-R, two per breath, per 5-min sleep window.
    static func crossings(_ n: SleepNight, _ e: [Epoch]) -> Double? {
        let sleep = BK.sleepEpochs(n, e).filter { $0.1 != .awake }.map(\.0)
        let rates: [Double] = BK.windows(sleep, seconds: 300).compactMap { w in
            let rr = BK.malik(w.flatMap(\.rr))
            guard rr.count >= 120 else { return nil }
            var d: [Double] = []
            for i in 3..<(rr.count - 3) { d.append(rr[i] - rr[(i - 3)...(i + 3)].reduce(0, +) / 7) }
            var count = 0
            for i in 1..<d.count where (d[i - 1] < 0) != (d[i] < 0) { count += 1 }
            count /= 2
            let minutes = rr.reduce(0, +) / 60000
            let r = Double(count) / max(0.1, minutes)
            return (6...30).contains(r) ? r : nil
        }
        return BK.median(rates)
    }
}

// MARK: Skin temperature

public enum TempMethods {
    public typealias Fn = @Sendable (_ night: SleepNight, _ epochs: [Epoch]) -> Double?

    public static let core: [(MethodInfo, Fn)] = [
        (MethodInfo(id: "temp.wateen.1", name: "Whole night", version: "2", note: "Middle skin temperature over the sleep window, as WHOOP."),
         { n, _ in n.skinTemp }),
        (MethodInfo(id: "temp.settled.1", name: "Settled sleep", version: "1",
                    note: "Mean over sleep only, skipping the first hour while the band warms up."),
         { n, e in
             let s = BK.sleepEpochs(n, e).filter { $0.1 != .awake && $0.0.start > n.inBed.addingTimeInterval(3600) }
             return Stats.mean(s.compactMap { $0.0.skinTemp }.filter { $0 >= Wear.offWristTemp })
         }),
    ]
}

// MARK: Calories and day heart rate

public struct BakeoffProfile: Sendable {
    public let age: Int
    public let female: Bool
    public let weightKg: Double?
    public let heightCm: Double?
    public init(age: Int, female: Bool, weightKg: Double?, heightCm: Double?) {
        self.age = age; self.female = female; self.weightKg = weightKg; self.heightCm = heightCm
    }

    /// Mifflin-St Jeor (1990), kcal per day.
    public var bmr: Double? {
        guard let w = weightKg, let h = heightCm else { return nil }
        return 10 * w + 6.25 * h - 5 * Double(age) + (female ? -161 : 5)
    }

    /// Keytel et al. (2005) energy from heart rate, kcal per minute.
    public func keytel(_ hr: Double) -> Double? {
        guard let w = weightKg else { return nil }
        let a = Double(age)
        let kj = female ? (-20.4022 + 0.4472 * hr - 0.1263 * w + 0.074 * a) : (-55.0969 + 0.6309 * hr + 0.1988 * w + 0.2017 * a)
        return max(0, kj / 4.184)
    }
}

public enum CalorieMethods {
    public typealias Fn = @Sendable (_ epochs: [Epoch], _ minutes: Double, _ rest: Double, _ p: BakeoffProfile) -> Double?

    public static let core: [(MethodInfo, Fn)] = [
        (MethodInfo(id: "kcal.keytel.1", name: "Keytel + BMR", version: "1",
                    note: "Resting burn from Mifflin-St Jeor; minutes at 30 %+ of heart-rate reserve use Keytel 2005's heart-rate formula instead."),
         { e, mins, rest, p in total(e, mins, rest, p, activeFrom: 0.30) }),
        (MethodInfo(id: "kcal.keytel.40", name: "Keytel from 40 %", version: "1",
                    note: "Same, but only minutes at 40 %+ of heart-rate reserve count as active."),
         { e, mins, rest, p in total(e, mins, rest, p, activeFrom: 0.40) }),
        (MethodInfo(id: "kcal.hrr.1", name: "Heart-rate reserve", version: "1",
                    note: "Wateen's model (27 Dec 2026): resting calories by Harris-Benedict, and above 30-40 % of heart-rate reserve 1.72 × reserve^2.5 of the most the body can burn (ACSM norm for age and sex)."),
         { e, mins, rest, p in
             guard let w = p.weightKg, let h = p.heightCm, e.compactMap(\.bpm).count >= 120 else { return nil }
             let m = BurnModel(restingHR: rest, maxHR: nil, age: p.age, female: p.female, weightKg: w, heightCm: h)
             return EnergyBurn(epochs: e, elapsed: mins * 60, model: m).totalKcal }),
    ]

    static func total(_ e: [Epoch], _ minutes: Double, _ rest: Double, _ p: BakeoffProfile, activeFrom: Double) -> Double? {
        guard let bmr = p.bmr, e.compactMap(\.bpm).count >= 120 else { return nil }
        let perMin = bmr / 1440
        let hrr = StrainMethods.minutes(e, rest, p.age)
        let hrMax = 208 - 0.7 * Double(p.age)
        var kcal = minutes * perMin
        for x in hrr where x >= activeFrom {
            let hr = rest + x * (hrMax - rest)
            if let k = p.keytel(hr), k > perMin { kcal += k - perMin }
        }
        return kcal
    }
}
