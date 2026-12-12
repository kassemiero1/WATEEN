import Foundation

// MARK: - Sleep detection and staging (estimate)
//
// Open heuristic, not a clinical hypnogram:
// 1. Sleep period: the longest run of epochs that are still (band flag
//    still/sleep, or movement below a threshold) with HR under the day's
//    median, allowing breaks up to 20 minutes. At least 3 hours.
// 2. Stages, per epoch inside the period, from heart rate and HRV relative
//    to that night (the autonomic signature of each stage: deep sleep has the
//    lowest, steadiest HR and highest parasympathetic HRV; REM has higher,
//    more variable HR with stillness; see Herzig et al. 2017, Fonseca et al.
//    2018 on cardiorespiratory sleep staging):
//      wake  = movement, or HR well above the night median
//      deep  = 5-min smoothed ln RMSSD at or above the night's 60th percentile
//              with 5-min smoothed HR under the night's median (strong vagal
//              tone with a calm heart); nights without beat-to-beat data use
//              the HR rule (smoothed HR under the 40th / 30th percentile)
//      REM   = still, HR above the night median and HR swinging (5-min SD high),
//              not in the first 60 minutes
//      light = everything else
//    Stages are smoothed (isolated single epochs take their neighbours' stage).

public enum SleepStage: Int, Codable, Sendable, CaseIterable {
    case awake = 0, light = 1, deep = 2, rem = 3
    public var title: String {
        switch self {
        case .awake: "Awake"
        case .light: "Light"
        case .deep: "Deep"
        case .rem: "REM"
        }
    }
}

public struct SleepNight: Sendable, Equatable, Codable {
    public let inBed: Date
    public let outOfBed: Date
    public let stages: [SleepStage]      // one per 30 s epoch from inBed
    public let asleepMinutes: Double
    public let efficiency: Double        // asleep / in bed
    public let latencyMinutes: Double    // in bed -> first 10 min of sleep
    public let wakeups: Int              // wake bouts >= 2 min after sleep onset
    public let minutes: [SleepStage: Double]
    public let rmssd: Double?            // over deep + light epochs
    public let restingHR: Double?        // median HR while asleep (see analyze)
    public let skinTemp: Double?
    /// Breaths per minute while asleep, from breathing's rhythm in the R-R
    /// intervals (see SleepAnalyzer.respiratoryRate). nil in older files.
    public var respiratoryRate: Double?
    /// nil for nights Wateen measured, "whoop" for nights from a Whoop export.
    public var source: String?
    /// Measured from live heart rate only (no motion), so less certain.
    public var liveOnly: Bool?
    /// Share of the night with on-wrist heart rate (0-1). nil for imported nights.
    public var coverage: Double?
    /// Share of sleep epochs with usable beat-to-beat intervals (0-1).
    public var hrvCoverage: Double?

    public var fellAsleep: Date { inBed.addingTimeInterval(latencyMinutes * 60) }
    public var isImported: Bool { source != nil }

    public init(inBed: Date, outOfBed: Date, stages: [SleepStage], asleepMinutes: Double, efficiency: Double,
                latencyMinutes: Double, wakeups: Int, minutes: [SleepStage: Double], rmssd: Double?,
                restingHR: Double?, skinTemp: Double?, source: String? = nil, liveOnly: Bool? = nil,
                coverage: Double? = nil, hrvCoverage: Double? = nil, respiratoryRate: Double? = nil) {
        self.inBed = inBed; self.outOfBed = outOfBed; self.stages = stages; self.asleepMinutes = asleepMinutes
        self.efficiency = efficiency; self.latencyMinutes = latencyMinutes; self.wakeups = wakeups
        self.minutes = minutes; self.rmssd = rmssd; self.restingHR = restingHR; self.skinTemp = skinTemp
        self.source = source; self.liveOnly = liveOnly
        self.coverage = coverage; self.hrvCoverage = hrvCoverage; self.respiratoryRate = respiratoryRate
    }
}

public enum SleepAnalyzer {
    public static let movementThreshold = 0.03   // g, gravity removed; verify on real data
    static let epochsPerMinute = 2.0

    public static func analyze(_ epochs: [Epoch], minHours: Double = 3) -> SleepNight? {
        let e = epochs.sorted { $0.start < $1.start }
        guard e.count >= Int(minHours * 120) else { return nil }
        let hrs = e.compactMap(\.bpm)
        guard let medianHR = Stats.percentile(hrs, 50) else { return nil }

        func still(_ x: Epoch) -> Bool {
            if let m = x.motion { return m == .sleep || m == .still }
            if let mv = x.movement { return mv < movementThreshold }
            return x.steps == 0
        }
        // Live-only data (locked firmware, standard heart-rate stream): no
        // motion at all, so sleep is found from heart rate alone, with a
        // stricter threshold.
        let liveOnly = !e.contains { $0.motion != nil || $0.movement != nil }
        let threshold = liveOnly ? (Stats.percentile(hrs, 60) ?? medianHR) : medianHR + 2
        func sleepy(_ x: Epoch) -> Bool { still(x) && (x.bpm ?? medianHR) <= threshold }

        // Longest run of sleepy epochs, bridging gaps up to 20 min (40 epochs).
        var best: Range<Int>?, runStart: Int?, gap = 0, lastSleepy = -1
        for i in e.indices {
            // More than 20 minutes without data (band off, or out of range) ends a run.
            if i > 0, e[i].start.timeIntervalSince(e[i - 1].start) > 20 * 60, let s = runStart, lastSleepy >= s {
                let r = s..<(lastSleepy + 1)
                if best == nil || r.count > best!.count { best = r }
                runStart = nil; gap = 0
            }
            if sleepy(e[i]) {
                if runStart == nil { runStart = i }
                gap = 0; lastSleepy = i
            } else if let s = runStart {
                gap += 1
                // A gap in time (missing data) also counts.
                if gap > 40 {
                    let r = s..<(lastSleepy + 1)
                    if best == nil || r.count > best!.count { best = r }
                    runStart = nil; gap = 0
                }
            }
        }
        if let s = runStart, lastSleepy >= s {
            let r = s..<(lastSleepy + 1)
            if best == nil || r.count > best!.count { best = r }
        }
        guard let period = best, Double(period.count) / 120 >= minHours else { return nil }
        let night = Array(e[period])

        let nightHR = night.compactMap(\.bpm)
        let p30 = Stats.percentile(nightHR, 30) ?? medianHR
        let nightMedian = Stats.percentile(nightHR, 50) ?? medianHR
        let epochRMSSD = night.map { HRV.rmssd($0.rr) }
        let rmssdMedian = Stats.percentile(epochRMSSD.compactMap { $0 }, 50)

        // Heart rate smoothed over 5 minutes (11 epochs), so deep sleep is found
        // as calm stretches rather than single low beats.
        let smoothHR: [Double] = night.indices.map { i in
            let lo = max(0, i - 5), hi = min(night.count - 1, i + 5)
            return Stats.mean(night[lo...hi].compactMap(\.bpm)) ?? nightMedian
        }
        // Deep (slow-wave) sleep: the calmest stretches of the night. Whoop gave
        // 36-47 % deep on Mazen's first nights (Dec 2026) while the old rule
        // (HR <= 30th percentile AND RMSSD above median AND first 70 % of the
        // night) found 13-24 %, so most deep sleep was counted as light. Now:
        // smoothed HR under the 40th percentile in the first 60 % of the night,
        // under the 30th later (slow-wave sleep is front-loaded), steady HR,
        // and only clearly low HRV (under 60 % of the night's median) vetoes it.
        // Fitted 12 Dec 2026 on Mazen's backup (9 nights of band history with
        // Whoop's stages from his Whoop export): 40th / 30th percentile, swing
        // under 6 and REM swing from 1.5 bpm leave no average bias in deep,
        // light or REM (REM had been 17 min short every night). Per-night
        // error is still about 20 min per stage.
        let deepEarly = Stats.percentile(smoothHR, 40) ?? p30
        let deepLate = Stats.percentile(smoothHR, 30) ?? p30
        // Pass 4 (12 Dec 2026): deep sleep from HRV first. Slow-wave sleep is
        // the night's strongest vagal (parasympathetic) state: RMSSD highest,
        // heart rate low and steady (Trinder et al. 2001; Herzig et al. 2017;
        // Whoop stages from HR, HRV, breathing and motion). 5-minute smoothed
        // ln RMSSD at or above the night's 60th percentile, with smoothed HR
        // under the night's median, cut the per-night deep error on Mazen's 9
        // nights from 21 to 16 min (light 30 -> 22), leave-one-night-out
        // total stage error 78 -> 50 min. The HR rule stays for epochs with
        // no beat-to-beat data around them.
        let smoothLnRMSSD: [Double?] = night.indices.map { i in
            let lo = max(0, i - 5), hi = min(night.count - 1, i + 5)
            return Stats.mean(epochRMSSD[lo...hi].compactMap { $0 }.filter { $0 > 0 }.map { log($0) })
        }
        let vagalCut = Stats.percentile(smoothLnRMSSD.compactMap { $0 }, 60)
        let calmCut = Stats.percentile(smoothHR, 50) ?? nightMedian
        var stages: [SleepStage] = night.indices.map { i in
            let x = night[i]
            let hr = x.bpm ?? nightMedian
            if !still(x) || hr > nightMedian + 10 { return .awake }
            // Rolling 5-minute HR swing.
            let lo = max(0, i - 5), hi = min(night.count - 1, i + 5)
            let window = night[lo...hi].compactMap(\.bpm)
            let swing = Stats.sd(window) ?? 0
            let fraction = Double(i) / Double(night.count)
            if let v = smoothLnRMSSD[i], let cut = vagalCut {
                if v >= cut, smoothHR[i] < calmCut { return .deep }
            } else {
                let lowHRV = epochRMSSD[i].map { r in rmssdMedian.map { r < 0.6 * $0 } ?? false } ?? false
                if smoothHR[i] < (fraction < 0.6 ? deepEarly : deepLate), swing < 6, !lowHRV { return .deep }
            }
            if hr > nightMedian, swing >= 1.5, i > 120 { return .rem }
            return .light
        }
        // Smooth isolated epochs.
        for i in 1..<max(1, stages.count - 1) where stages[i - 1] == stages[i + 1] && stages[i] != stages[i - 1] {
            stages[i] = stages[i - 1]
        }

        let asleep = stages.filter { $0 != .awake }.count
        // Latency: first epoch that starts 10 minutes (20 epochs) of sleep.
        var onset = 0
        for i in stages.indices {
            let end = min(stages.count, i + 20)
            if stages[i..<end].allSatisfy({ $0 != .awake }) { onset = i; break }
        }
        // Wake events: every awake bout after falling asleep (not the final
        // wake-up). Whoop counts short ones: 5 events in 3 min awake on 2 Dec,
        // 7 in 21 min on 7 Dec, when Wateen's 2-minute minimum gave 0.
        var wakeups = 0, run = 0
        for s in stages[onset...] {
            if s == .awake { run += 1 } else { if run >= 1 { wakeups += 1 }; run = 0 }
        }
        var mins: [SleepStage: Double] = [:]
        for s in SleepStage.allCases { mins[s] = Double(stages.filter { $0 == s }.count) / epochsPerMinute }

        let sleepRR = zip(night, stages).filter { $0.1 == .deep || $0.1 == .light }.flatMap { $0.0.rr }
        // Resting HR, Whoop-style: mean heart rate during deep (slow-wave)
        // sleep, with the night's last deep stretch counted twice (Whoop takes
        // its recovery reading in the last slow-wave period). The lowest
        // 5-minute window read 4-5 bpm under Whoop; the calmest third of
        // windows still 2 under (Dec 2026). Falls back to that calmest third
        // when there's no deep sleep with heart rate.
        let deepHR: [Double] = zip(night, stages).compactMap { $0.1 == .deep ? $0.0.bpm : nil }
        var lastDeepHR: [Double] = []
        if let end = stages.lastIndex(of: .deep) {
            var i = end
            while i > 0, stages[i - 1] == .deep { i -= 1 }
            if end - i + 1 >= 10 { lastDeepHR = night[i...end].compactMap(\.bpm) }
        }
        let asleepHR: [Double?] = zip(night, stages).map { $0.1 == .awake ? nil : $0.0.bpm }
        var windows: [Double] = []
        if asleepHR.count >= 10 {
            for i in 0...(asleepHR.count - 10) {
                let w = asleepHR[i..<(i + 10)].compactMap { $0 }
                if w.count >= 8, let m = Stats.mean(w) { windows.append(m) }
            }
        }
        let calm = windows.sorted().prefix(max(1, windows.count / 3))
        // Median heart rate while asleep matched Whoop best on Mazen's 9 nights
        // with band history (12 Dec 2026): 0.3 bpm high on average, never more
        // than 1.5 off. The deep-sleep mean read 2.4 low, the lowest 5 minutes
        // 4-5 low. Deep-sleep mean stays as the fallback for short nights.
        let asleepBPM = asleepHR.compactMap { $0 }
        let lowest: Double? = asleepBPM.count >= 120
            ? Stats.percentile(asleepBPM, 50)
            : deepHR.count >= 20 ? Stats.mean(deepHR + lastDeepHR)
            : (windows.isEmpty ? nil : Stats.mean(Array(calm)))
        let temps = night.compactMap(\.skinTemp)

        // Data quality: time with on-wrist heart rate, and sleep with R-R data.
        let inBed = night.first!.start, outOfBed = night.last!.start.addingTimeInterval(Epoch.length)
        let expected = max(1.0, outOfBed.timeIntervalSince(inBed) / Epoch.length)
        let covered = Double(night.filter { Wear.onWrist($0) }.count) / expected
        let sleepEpochs = zip(night, stages).filter { $0.1 != .awake }
        let withRR = sleepEpochs.filter { $0.0.rr.count >= 10 }.count
        let rrShare: Double? = sleepEpochs.isEmpty || !night.contains(where: { !$0.rr.isEmpty })
            ? nil : Double(withRR) / Double(sleepEpochs.count)

        return SleepNight(inBed: inBed, outOfBed: outOfBed,
                          stages: stages, asleepMinutes: Double(asleep) / epochsPerMinute,
                          efficiency: Double(asleep) / Double(stages.count),
                          latencyMinutes: Double(onset) / epochsPerMinute, wakeups: wakeups, minutes: mins,
                          rmssd: HRV.rmssd(sleepRR), restingHR: lowest, skinTemp: Stats.mean(temps), liveOnly: liveOnly ? true : nil,
                          coverage: min(1, covered), hrvCoverage: rrShare,
                          respiratoryRate: respiratoryRate(night, stages: stages))
    }

    /// Breaths per minute while asleep. Breathing speeds the heart up on the
    /// in-breath and slows it on the out-breath (respiratory sinus
    /// arrhythmia), so each breath leaves one bump in the R-R intervals.
    /// Sleep epochs in blocks of 5 minutes; per block: Malik-cleaned R-R
    /// (120+ beats), minus a 7-beat moving mean, bumps over 2 ms counted per
    /// minute of beats; median of blocks in 6-30 /min. No fitted constants.
    /// Whoop's respiratory rate on Mazen's 9 nights (Dec 2026): 0.4 /min
    /// average miss, never more than 0.6.
    public static func respiratoryRate(_ night: [Epoch], stages: [SleepStage]) -> Double? {
        let asleep = zip(night, stages).filter { $0.1 != .awake }.map(\.0)
        var rates: [Double] = []
        var k = 0
        while k + 10 <= asleep.count {
            let rr = HRV.clean(asleep[k..<(k + 10)].flatMap(\.rr))
            k += 10
            guard rr.count >= 120 else { continue }
            var d: [Double] = []
            for i in 3..<(rr.count - 3) { d.append(rr[i] - rr[(i - 3)...(i + 3)].reduce(0, +) / 7) }
            var count = 0
            for i in 1..<(d.count - 1) where d[i] > d[i - 1] && d[i] >= d[i + 1] && d[i] > 2 { count += 1 }
            let minutes = rr.reduce(0, +) / 60000
            let r = Double(count) / max(0.1, minutes)
            if (6...30).contains(r) { rates.append(r) }
        }
        return Stats.percentile(rates, 50)
    }
}
