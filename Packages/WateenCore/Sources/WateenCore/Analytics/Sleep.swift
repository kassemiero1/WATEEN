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
    public let rmssd: Double?            // over deep + light epochs (log-mean of 5-min stretches)
    public let restingHR: Double?        // the calm part of the sleep (see SleepAnalyzer.calmHR)
    /// The middle value of the night (see SleepAnalyzer.skinTemp).
    public var skinTemp: Double?
    /// The night's average, which `skinTemp` was before 24 Dec 2026: kept for the record, and the
    /// mark that `skinTemp` is the middle value. nil in older files.
    public var skinTempMean: Double?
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
    /// The deep-sleep resting HR a night had before saved nights moved to the median
    /// (BandStore.migrateRestingHR), kept for the record. Nothing reads it now.
    public var effortHR: Double?
    /// Blood oxygen while asleep, percent (see BloodOxygen). nil without readings and in older files.
    public var oxygen: Double?
    /// The middle heart rate asleep, which `restingHR` was before 31 Dec 2026. Strain, zones, calories
    /// and activities were fitted against it and stay on it. Also the mark that `restingHR` is the
    /// calm part's. nil in older files and for imported nights.
    public var middleHR: Double?

    /// The resting HR that effort maths (strain, zones, calories, activities) is built on:
    /// the median while asleep. Strain's curve and the heart-rate zones were fitted against it
    /// (12 Dec 2026).
    public var effortRestHR: Double? { middleHR ?? restingHR }

    public var fellAsleep: Date { inBed.addingTimeInterval(latencyMinutes * 60) }
    public var isImported: Bool { source != nil }

    public init(inBed: Date, outOfBed: Date, stages: [SleepStage], asleepMinutes: Double, efficiency: Double,
                latencyMinutes: Double, wakeups: Int, minutes: [SleepStage: Double], rmssd: Double?,
                restingHR: Double?, skinTemp: Double?, source: String? = nil, liveOnly: Bool? = nil,
                coverage: Double? = nil, hrvCoverage: Double? = nil, respiratoryRate: Double? = nil,
                effortHR: Double? = nil, skinTempMean: Double? = nil, oxygen: Double? = nil,
                middleHR: Double? = nil) {
        self.inBed = inBed; self.outOfBed = outOfBed; self.stages = stages; self.asleepMinutes = asleepMinutes
        self.efficiency = efficiency; self.latencyMinutes = latencyMinutes; self.wakeups = wakeups
        self.minutes = minutes; self.rmssd = rmssd; self.restingHR = restingHR; self.skinTemp = skinTemp
        self.source = source; self.liveOnly = liveOnly
        self.coverage = coverage; self.hrvCoverage = hrvCoverage; self.respiratoryRate = respiratoryRate
        self.effortHR = effortHR; self.skinTempMean = skinTempMean; self.oxygen = oxygen; self.middleHR = middleHR
    }
}

public enum SleepAnalyzer {
    public static let movementThreshold = 0.03   // g, gravity removed; verify on real data
    static let epochsPerMinute = 2.0

    /// `edges`: the sleep's ends, awake minutes and deep sleep from stillness (see stillSleep).
    public static func analyze(_ epochs: [Epoch], minHours: Double = 3, edges: Bool = true) -> SleepNight? {
        let e = acrossHoles(epochs.sorted { $0.start < $1.start })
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
        // The band's "up" flag with a still wrist and a sleeping heart rate. In Mazen's
        // sleep (19 Dec 2026, 8:45-9:45 PM, HR 61-63) the band gave it for an hour, which
        // ended the run and split a 6-hour sleep in two; Whoop counted it all as sleep.
        // Across his 18 nights the flag in sleep came with almost no movement (median
        // 0.007 g, as in sleep), awake with real movement (0.08 g). It keeps a run going
        // but can't make it longer at the end: after it, the run grows again only once
        // 10 minutes of sleep follow (else waking up, lying still, stretched the morning).
        func bridges(_ x: Epoch) -> Bool {
            x.motion == .up && (x.movement.map { $0 < movementThreshold } ?? false) && (x.bpm ?? medianHR) <= threshold
        }

        // Longest run of sleepy epochs, bridging gaps up to 20 min (40 epochs).
        var best: Range<Int>?, runStart: Int?, gap = 0, lastSleepy = -1
        var bridged = false, sleepyAfter = 0
        for i in e.indices {
            // More than 20 minutes without data (band off, or out of range) ends a run.
            if i > 0, e[i].start.timeIntervalSince(e[i - 1].start) > 20 * 60, let s = runStart, lastSleepy >= s {
                let r = s..<(lastSleepy + 1)
                if best == nil || r.count > best!.count { best = r }
                runStart = nil; gap = 0; bridged = false
            }
            if sleepy(e[i]) {
                if runStart == nil { runStart = i }
                gap = 0
                if bridged {
                    sleepyAfter += 1
                    if sleepyAfter >= 20 { bridged = false; lastSleepy = i }
                } else {
                    lastSleepy = i
                }
            } else if runStart != nil, bridges(e[i]) {
                gap = 0
                if !bridged { bridged = true; sleepyAfter = 0 }
            } else if let s = runStart {
                gap += 1
                // A gap in time (missing data) also counts.
                if gap > 40 {
                    let r = s..<(lastSleepy + 1)
                    if best == nil || r.count > best!.count { best = r }
                    runStart = nil; gap = 0; bridged = false
                }
            }
        }
        if let s = runStart, lastSleepy >= s {
            let r = s..<(lastSleepy + 1)
            if best == nil || r.count > best!.count { best = r }
        }
        guard var period = best, Double(period.filter { !inHole(e[$0]) }.count) / 120 >= minHours else { return nil }
        // A night's first sleep, cut off from the rest by a short wake-up, belongs to it. Not from
        // heart rate alone: a quiet evening reads as sleep there.
        let early = minHours >= 3 && !liveOnly ? firstSleep(e, before: period.lowerBound).map { period.lowerBound - $0 } ?? 0 : 0
        period = (period.lowerBound - early)..<period.upperBound
        var night = Array(e[period])

        let nightHR = night.compactMap(\.bpm)
        let earlyMedian = Stats.percentile(night.prefix(early).compactMap(\.bpm), 50)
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
            let usual = i < early ? earlyMedian ?? nightMedian : nightMedian
            if !(still(x) || bridges(x)) || hr > usual + 10 { return .awake }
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
        // The night ends at the last real wake-up, as WHOOP's does: under 15 minutes that
        // look like sleep after 15+ minutes awake in bed don't stretch it (13 Dec 2026:
        // awake at 11:07, lying still with the phone until 11:50, a few still minutes
        // after made the night end at 11:55; Whoop ended it at 11:07).
        let end = Self.lastWakeUp(stages)
        if end < stages.count {
            stages = Array(stages[..<end]); night = Array(night[..<end])
        }
        // The night starts 5 minutes before the first 10 minutes of unbroken sleep, as WHOOP's
        // does: lying still but awake before that isn't in bed. On Mazen's 15 nights (2-19 Dec
        // 2026) Wateen's start had been 9 min before WHOOP's on average, up to 45 (9 Dec), and
        // time in bed 10 min long; now start 6 min from WHOOP's (was 11), in bed 8 (was 15),
        // with time asleep unchanged.
        if let first = stages.indices.first(where: { i in
            i + 20 <= stages.count && stages[i..<(i + 20)].allSatisfy { $0 != .awake } }), first > 10 {
            stages = Array(stages[(first - 10)...]); night = Array(night[(first - 10)...])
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
        // What the app shows: WHOOP's split of the sleep (see whoopSplit). HRV, resting HR and
        // breathing below keep the band's own stages, which they were checked on.
        let shown = Self.whoopSplit(night, stages)
        var mins: [SleepStage: Double] = [:]
        for s in SleepStage.allCases { mins[s] = Double(shown.filter { $0 == s }.count) / epochsPerMinute }

        let sleepRR = zip(night, stages).filter { $0.1 == .deep || $0.1 == .light }.flatMap { $0.0.rr }
        // The night's HRV: RMSSD in each 5-minute stretch (10 epochs) that is mostly light or deep
        // sleep (8+ epochs), averaged on the log scale. Pooling every beat of the night into one
        // RMSSD was 1.7 ms from WHOOP on Mazen's 15 nights (2-19 Dec 2026), up to 8 ms on 19 Dec
        // (53 vs 61); 5-minute stretches, the standard short-term HRV window (Task Force 1996),
        // are 1.2 ms (19 Dec: 58), with no constant fitted. A night with under 3 such stretches
        // keeps the pooled RMSSD.
        var windowLn: [Double] = []
        var w = 0
        while w + 10 <= night.count {
            let idx = (w..<(w + 10)).filter { stages[$0] == .light || stages[$0] == .deep }
            if idx.count >= 8, let r = HRV.rmssd(idx.flatMap { night[$0].rr }), r > 0 { windowLn.append(log(r)) }
            w += 10
        }
        let nightRMSSD = windowLn.count >= 3 ? Stats.mean(windowLn).map { exp($0) } : HRV.rmssd(sleepRR)
        // Fallback for short nights (see below): mean heart rate during deep (slow-wave)
        // sleep, with the night's last deep stretch counted twice. The lowest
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
        // The calm part of the sleep (see calmHR). The deep-sleep mean read 2.4 low, the
        // lowest 5 minutes 4-5 low. Deep-sleep mean stays as the fallback for short nights.
        let asleepBPM = asleepHR.compactMap { $0 }
        let lowest: Double? = asleepBPM.count >= 120
            ? calmHR(asleepBPM)
            : deepHR.count >= 20 ? Stats.mean(deepHR + lastDeepHR)
            : (windows.isEmpty ? nil : Stats.mean(Array(calm)))
        let middle = asleepBPM.count >= 120 ? Stats.percentile(asleepBPM, 50) : lowest
        let temps = night.compactMap(\.skinTemp)

        // Data quality: time with on-wrist heart rate, and sleep with R-R data.
        let inBed = night.first!.start, outOfBed = night.last!.start.addingTimeInterval(Epoch.length)
        // It is about the time measured, not a hole the sleep ran through.
        let expected = max(1.0, outOfBed.timeIntervalSince(inBed) / Epoch.length - Double(night.filter(inHole).count))
        let covered = Double(night.filter { Wear.onWrist($0) }.count) / expected
        let sleepEpochs = zip(night, stages).filter { $0.1 != .awake && !inHole($0.0) }
        let withRR = sleepEpochs.filter { $0.0.rr.count >= 10 }.count
        let rrShare: Double? = sleepEpochs.isEmpty || !night.contains(where: { !$0.rr.isEmpty })
            ? nil : Double(withRR) / Double(sleepEpochs.count)

        let found = SleepNight(inBed: inBed, outOfBed: outOfBed,
                               stages: shown, asleepMinutes: Double(asleep) / epochsPerMinute,
                               efficiency: Double(asleep) / Double(stages.count),
                               latencyMinutes: Double(onset) / epochsPerMinute, wakeups: wakeups, minutes: mins,
                               rmssd: nightRMSSD, restingHR: lowest, skinTemp: skinTemp(night), liveOnly: liveOnly ? true : nil,
                               coverage: min(1, covered), hrvCoverage: rrShare,
                               respiratoryRate: respiratoryRate(night, stages: stages), skinTempMean: Stats.mean(temps),
                               oxygen: BloodOxygen.average(night), middleHR: middle)
        return edges && !liveOnly ? stillSleep(found, e) ?? found : found
    }

    // MARK: Holes in the records (29 Dec 2026, see docs/ALGORITHM_CHANGES.md)

    /// The longest hole in the records a sleep can run through, seconds.
    static let holeReach: Double = 6 * 3600
    /// More steps than this across the hole, and the person was up.
    static let holeSteps = 100

    /// A half-minute put into a hole by acrossHoles: nothing was measured.
    private static func inHole(_ x: Epoch) -> Bool {
        x.bpm == nil && x.movement == 0 && x.motion == .sleep && x.skinTemp == nil && x.rr.isEmpty
    }

    /// Holes in the records (the app wasn't running while the band sent its history) that the person slept
    /// through: the band says "sleep" for 2 minutes on both sides and its step counter stood still. On 28 Dec
    /// 2026 Wateen wasn't running from 11:03 to 14:12; WHOOP slept to 14:08, Wateen's night ended at 11:03.
    static func acrossHoles(_ e: [Epoch]) -> [Epoch] {
        func asleep(_ side: [Epoch]) -> Bool { let m = side.compactMap(\.motion); return m.count >= 2 && m.allSatisfy { $0 == .sleep } }
        var out: [Epoch] = []
        out.reserveCapacity(e.count)
        for i in e.indices {
            if i > 0 {
                let hole = e[i].start.timeIntervalSince(e[i - 1].start)
                if hole > 20 * 60, hole <= holeReach {
                    let before = e[max(0, i - 4)..<i].filter { e[i - 1].start.timeIntervalSince($0.start) < 120 }
                    let after = e[i..<min(e.count, i + 4)].filter { $0.start.timeIntervalSince(e[i].start) < 120 }
                    if asleep(before), asleep(after), after.reduce(0, { $0 + $1.steps }) <= holeSteps {
                        var t = e[i - 1].start.addingTimeInterval(Epoch.length)
                        while t < e[i].start {
                            out.append(Epoch(start: t, bpm: nil, rr: [], movement: 0, steps: 0, skinTemp: nil, motion: .sleep))
                            t += Epoch.length
                        }
                    }
                }
            }
            out.append(e[i])
        }
        return out
    }

    /// A saved night that ended or began at a hole it really ran through, whole again from its records
    /// (`epochs` 7 hours around it). nil when there is none.
    public static func throughHole(_ n: SleepNight, epochs: [Epoch]) -> SleepNight? {
        guard !n.isImported else { return nil }
        let e = epochs.sorted { $0.start < $1.start }, full = acrossHoles(e)
        guard full.count > e.count, let w = analyze(e) else { return nil }
        let holes = full.filter(inHole).map(\.start)
        func near(_ a: Date, _ b: Date) -> Bool { abs(a.timeIntervalSince(b)) <= 20 * 60 }
        let reaches = holes.contains { near($0, n.outOfBed) && w.outOfBed > n.outOfBed.addingTimeInterval(20 * 60) }
            || holes.contains { near($0, n.inBed) && w.inBed < n.inBed.addingTimeInterval(-20 * 60) }
        return reaches && w.inBed < n.outOfBed && n.inBed < w.outOfBed && w.asleepMinutes > n.asleepMinutes ? w : nil
    }

    // MARK: WHOOP's sleep, from stillness (28 Dec 2026, see docs/ALGORITHM_CHANGES.md)

    /// Movement under this is a wrist that doesn't move at all (the band at rest reads 0.007).
    static let stillLevel = 0.012
    /// A sleep opens and closes with this many half-minutes without any movement.
    static let stillRun = 10
    static let stillShare = 0.4
    /// How far the ends can move from the sleep first found, half-minutes.
    static let edgeReach = 120
    /// Awake: this much movement with the heart rate this far over the sleep's middle one.
    static let awakeMovement = 0.03, awakeRise = 2.0
    /// Deep sleep has a steady heart rate: its SD over 7.5 minutes.
    static let steadySD = 1.25, steadySide = 7

    /// The same sleep with WHOOP's ends, awake minutes and deep sleep. On 33 sleeps (2-27 Dec 2026) WHOOP's
    /// sleep started where the wrist stopped moving for 5 minutes and ended where the last such stretch did,
    /// however high the heart rate still was: start 9 -> 1 min off, wake 5 -> 2. HRV, resting heart rate,
    /// breathing, skin temperature and data quality stay as first measured. nil when nothing is that still.
    static func stillSleep(_ n: SleepNight, _ e: [Epoch]) -> SleepNight? {
        let still = e.map { ($0.movement ?? 1) < stillLevel }
        func apart(_ i: Int) -> Bool { e[i].start.timeIntervalSince(e[i - 1].start) > 60 }
        func share(_ from: Int, _ to: Int) -> Double { Double(still[from..<to].filter { $0 }.count) / Double(to - from) }
        guard let from = e.firstIndex(where: { $0.start >= n.fellAsleep }) else { return nil }
        let to = e.firstIndex { $0.start >= n.outOfBed } ?? e.count
        var lo = from
        while lo > 0, from - lo < edgeReach, !apart(lo), share(lo - 1, min(e.count, lo - 1 + stillRun)) >= stillShare { lo -= 1 }
        var hi = to
        while hi < e.count, hi - to < edgeReach, !apart(hi), share(max(0, hi - stillRun + 1), hi + 1) >= stillShare { hi += 1 }
        var first: Int?, end = 0, i = 0
        while i < hi {
            guard still[i] else { i += 1; continue }
            var j = i + 1
            while j < e.count, still[j], !apart(j) { j += 1 }
            if j > lo, j - i >= stillRun { first = first ?? i; end = j }
            i = j
        }
        guard let first else { return nil }
        let night = Array(e[first..<end])
        guard let usual = Stats.percentile(night.compactMap(\.bpm), 50) else { return nil }
        let awake = night.map { ($0.movement ?? 0) > awakeMovement && ($0.bpm ?? usual) > usual + awakeRise }
        let asleep = awake.filter { !$0 }.count
        guard asleep >= 20 else { return nil }
        let steady = night.indices.filter { k in
            !awake[k] && (Stats.sd(night[max(0, k - steadySide)...min(night.count - 1, k + steadySide)].compactMap(\.bpm)) ?? steadySD) < steadySD
        }.count
        // Hours without records: as steady as the rest of the sleep.
        let seen = night.indices.filter { !awake[$0] && !inHole(night[$0]) }.count
        let steadyMinutes = Double(steady) / epochsPerMinute
        let shown = whoopSplit(night, awake.map { $0 ? .awake : .light },
                               deep: deepMinutes(steady: seen > 0 ? steadyMinutes * Double(asleep) / Double(seen) : steadyMinutes))
        var mins: [SleepStage: Double] = [:]
        for s in SleepStage.allCases { mins[s] = Double(shown.filter { $0 == s }.count) / epochsPerMinute }
        return SleepNight(inBed: night.first!.start, outOfBed: night.last!.start.addingTimeInterval(Epoch.length), stages: shown,
                          asleepMinutes: Double(asleep) / epochsPerMinute, efficiency: Double(asleep) / Double(night.count),
                          latencyMinutes: 0, wakeups: awake.indices.filter { awake[$0] && ($0 == 0 || !awake[$0 - 1]) }.count, minutes: mins,
                          rmssd: n.rmssd, restingHR: n.restingHR, skinTemp: n.skinTemp, liveOnly: n.liveOnly, coverage: n.coverage,
                          hrvCoverage: n.hrvCoverage, respiratoryRate: n.respiratoryRate, skinTempMean: n.skinTempMean,
                          oxygen: BloodOxygen.average(night), middleHR: n.middleHR)
    }

    /// WHOOP's deep sleep from the minutes asleep with a steady heart rate. On those 33 sleeps the two move together
    /// (0.96), and the length of the sleep adds nothing once the steady minutes are known.
    static func deepMinutes(steady: Double) -> Double { 31.5 + 0.673 * steady }

    /// Where the sleep just before `i` began: 45+ minutes of it, over no more than 20 minutes
    /// earlier. The heart rate is higher in the first hours, so against the whole night's
    /// median that sleep looked awake. On 27 Dec 2026 Mazen slept from 4:04 (WHOOP), was up at
    /// 5:28 for 7 minutes and slept on to 1:14 PM; Wateen's night began at 5:34, and the first
    /// 81 minutes counted as a nap and came off the need. No other of 22 nights changes.
    static func firstSleep(_ e: [Epoch], before i: Int) -> Int? {
        let from = max(0, i - 480)
        guard i - from >= 90, let n = analyze(Array(e[from..<i]), minHours: 0.5, edges: false), n.asleepMinutes >= 45,
              e[i].start.timeIntervalSince(n.outOfBed) <= 20 * 60,
              i - (e[from..<i].firstIndex { $0.start >= n.outOfBed } ?? i) <= 40 else { return nil }
        return e[from..<i].firstIndex { $0.start >= n.inBed }
    }

    /// A saved night whose first sleep was cut off (see firstSleep), whole again from its records
    /// (`epochs` from 5 hours before it). nil when nothing was cut off.
    public static func rejoined(_ n: SleepNight, epochs: [Epoch]) -> SleepNight? {
        func joins(_ w: SleepNight) -> Bool { w.inBed <= n.inBed.addingTimeInterval(-45 * 60) && w.asleepMinutes > n.asleepMinutes }
        // Judged on the ends first found: moving them to the stillness alone must not touch a saved night.
        guard !n.isImported, let plain = analyze(epochs, edges: false), joins(plain),
              abs(plain.outOfBed.timeIntervalSince(n.outOfBed)) <= 10 * 60 else { return nil }
        return analyze(epochs).flatMap { joins($0) ? $0 : nil }
    }

    /// WHOOP's skin temperature: the middle value of the night. On Mazen's 19 nights with WHOOP
    /// (2-24 Dec 2026) it was 0.02° off on average and 0.08° at worst; the average, used
    /// before, was 0.13° and 0.48° off.
    public static func skinTemp(_ night: [Epoch]) -> Double? { Stats.percentile(night.compactMap(\.skinTemp), 50) }

    /// A night saved with the average, moved to the middle value from its own records. nil when
    /// it is already done, isn't the band's, or less than half of its records are there.
    public static func middleSkinTemp(of n: SleepNight, epochs: [Epoch]) -> SleepNight? {
        guard !n.isImported, n.skinTempMean == nil, let mean = n.skinTemp else { return nil }
        let night = epochs.filter { $0.start >= n.inBed && $0.start < n.outOfBed && $0.skinTemp != nil }
        guard Double(night.count) >= n.outOfBed.timeIntervalSince(n.inBed) / Epoch.length / 2, let middle = skinTemp(night) else { return nil }
        var m = n; m.skinTemp = middle; m.skinTempMean = mean
        return m
    }

    /// Deep and REM minutes as WHOOP gives them for a sleep of this length, placed on the
    /// band's signal. On Mazen's 18 WHOOP nights (2-19 Dec 2026) WHOOP's deep sleep was
    /// 47 + 0.235 × minutes asleep (short nights mostly deep, as slow-wave sleep comes first)
    /// and REM −28 + 0.319 × minutes asleep. Tested on Wateen's own nights, each with the two
    /// lines fitted on the other nights: deep 19 → 18 min a night from WHOOP, REM 11 → 8.5,
    /// light 24 → 16. Letting the band's own stage minutes pull on these made it worse, so the
    /// band decides only which minutes they are: deep goes to the calmest, most vagal and
    /// earliest stretches (high 5-minute HRV, low heart rate), REM to the liveliest later ones
    /// (heart rate and its swing above the night's usual, rarely in the first hour), the rest
    /// is light. Awake time is the band's and isn't touched. `deep`: its minutes from the steady heart rate instead.
    static func whoopSplit(_ night: [Epoch], _ stages: [SleepStage], deep: Double? = nil) -> [SleepStage] {
        let n = night.count
        let asleep = stages.indices.filter { stages[$0] != .awake }
        guard asleep.count >= 20 else { return stages }
        let a = Double(asleep.count) / epochsPerMinute
        let deepN = Int((epochsPerMinute * min(a, max(0, deep ?? (47 + 0.235 * a)))).rounded())
        let remN = Int((epochsPerMinute * min(a - Double(deepN) / epochsPerMinute, max(0, -28 + 0.319 * a))).rounded())
        let usual = Stats.percentile(night.compactMap(\.bpm), 50) ?? 60
        let epochRMSSD = night.map { HRV.rmssd($0.rr) }
        var smoothHR = [Double](repeating: usual, count: n), swing = [Double](repeating: 0, count: n)
        var smoothLn = [Double?](repeating: nil, count: n)
        for i in 0..<n {
            let lo = max(0, i - 5), hi = min(n - 1, i + 5)
            let w = night[lo...hi].compactMap(\.bpm)
            smoothHR[i] = Stats.mean(w) ?? usual
            swing[i] = Stats.sd(w) ?? 0
            smoothLn[i] = Stats.mean(epochRMSSD[lo...hi].compactMap { $0 }.filter { $0 > 0 }.map { log($0) })
        }
        func zScore(_ pop: [Double]) -> (Double) -> Double {
            let m = Stats.mean(pop) ?? 0, sd = max(1e-6, Stats.sd(pop) ?? 1)
            return { ($0 - m) / sd }
        }
        let zHR = zScore(asleep.map { smoothHR[$0] })
        let lnPop = asleep.compactMap { smoothLn[$0] }
        let zLn = zScore(lnPop)
        let zBeat = zScore(asleep.map { night[$0].bpm ?? usual })
        let zSwing = zScore(asleep.map { swing[$0] })
        func deepScore(_ i: Int) -> Double {
            var v = -zHR(smoothHR[i]) - Double(i) / Double(n)
            if lnPop.count > 10, let l = smoothLn[i] { v += zLn(l) }
            return v
        }
        func remScore(_ i: Int) -> Double {
            zBeat(night[i].bpm ?? usual) + zSwing(swing[i]) + Double(i) / Double(n) - (i <= 120 ? 3 : 0)
        }
        var out = stages.map { $0 == .awake ? SleepStage.awake : .light }
        for i in asleep.sorted(by: { deepScore($0) > deepScore($1) }).prefix(deepN) { out[i] = .deep }
        let rest = asleep.filter { out[$0] == .light }
        for i in rest.sorted(by: { remScore($0) > remScore($1) }).prefix(remN) { out[i] = .rem }
        // Smooth isolated epochs (never across awake time).
        for i in 1..<max(1, n - 1) where out[i - 1] == out[i + 1] && out[i] != out[i - 1] && out[i] != .awake && out[i - 1] != .awake {
            out[i] = out[i - 1]
        }
        return out
    }

    /// Breaths per minute while asleep. Breathing speeds the heart up on the
    /// in-breath and slows it on the out-breath (respiratory sinus
    /// arrhythmia), so each breath leaves one bump in the R-R intervals.
    /// Sleep epochs in blocks of 5 minutes; per block `breaths(_:)`; median of
    /// blocks in 6-30 /min, minus `breathingLevel`.
    public static func respiratoryRate(_ night: [Epoch], stages: [SleepStage]) -> Double? {
        let asleep = zip(night, stages).filter { $0.1 != .awake }.map(\.0)
        var rates: [Double] = []
        var k = 0
        while k + 10 <= asleep.count {
            let rr = HRV.clean(asleep[k..<(k + 10)].flatMap(\.rr))
            k += 10
            if let r = breaths(rr) { rates.append(r) }
        }
        return Stats.percentile(rates, 50).map { $0 - breathingLevel }
    }

    /// Breaths per minute in one block of Malik-cleaned R-R (nil under 120 beats or
    /// outside 6-30): R-R minus a 5-beat moving mean, bumps over 3 ms counted per minute
    /// of beats. Steadier than the 7-beat mean and 2 ms bumps used until 21 Dec 2026: on
    /// Mazen's 16 nights (2-20 Dec) it followed Whoop's night-to-night breathing within
    /// 0.13 a minute on nights it wasn't tuned on (the old way 0.28), and recovery from
    /// the band read 5.3 points from Whoop's instead of 6.1 (with the new sleep score).
    public static func breaths(_ rr: [Double]) -> Double? {
        guard rr.count >= 120 else { return nil }
        var d: [Double] = []
        for i in 2..<(rr.count - 2) { d.append(rr[i] - rr[(i - 2)...(i + 2)].reduce(0, +) / 5) }
        var count = 0
        for i in 1..<(d.count - 1) where d[i] > d[i - 1] && d[i] >= d[i + 1] && d[i] > 3 { count += 1 }
        let r = Double(count) / max(0.1, rr.reduce(0, +) / 60000)
        return (6...30).contains(r) ? r : nil
    }

    /// The bump count reads about half a breath a minute above Whoop's breathing rate
    /// (Mazen's 16 nights, Dec 2026: median 0.52), so it is taken off and the band's
    /// numbers sit on Whoop's scale, next to nights imported from Whoop.
    public static let breathingLevel = 0.5

    /// Where the night ends: at the start of the last awake stretch of `awake` epochs or
    /// more when under `tail` epochs come after it (sleep-looking minutes, awake blips),
    /// repeatedly. On Mazen's nights 2-12 Dec it changed nothing; 13 Dec ended at 11:10
    /// (Whoop 11:07) instead of 11:55. `tail` 40 (20 min; was 30): on 20 Dec 2026 he woke at
    /// 10:37 PM, was up and about from 10:44, then lay down again with 17 minutes of dozing
    /// spread over 11:02-11:19, and Wateen ended the night at 11:19 (WHOOP 10:37). Nothing
    /// else changed on his 16 nights (end now 5.5 min from WHOOP's, was 7.7).
    static func lastWakeUp(_ stages: [SleepStage], tail: Int = 40, awake: Int = 30) -> Int {
        var end = stages.count
        while end > 0 {
            var i = end
            var found: Range<Int>?
            while i > 0 {
                guard stages[i - 1] == .awake else { i -= 1; continue }
                var k = i
                while k > 0, stages[k - 1] == .awake { k -= 1 }
                if i - k >= awake { found = k..<i; break }
                i = k
            }
            guard let r = found, r.lowerBound > 0, end - r.upperBound < tail else { break }
            end = r.lowerBound
        }
        return end
    }

    /// A saved night's breathing rate worked out from its records, epochs matched to its
    /// stages by time (for nights saved before breathing was stored, 13 Dec 2026).
    public static func respiratoryRate(of n: SleepNight, epochs: [Epoch]) -> Double? {
        let pairs = BK.sleepEpochs(n, epochs)
        return respiratoryRate(pairs.map(\.0), stages: pairs.map(\.1))
    }

    /// A saved night's middle heart rate worked out again from its records, epochs matched to
    /// its stages by time (for recalculating nights saved before the median).
    public static func middleHR(of n: SleepNight, epochs: [Epoch]) -> Double? {
        let pairs = BK.sleepEpochs(n, epochs)
        return Stats.percentile(asleepHR(pairs.map(\.0), pairs.map(\.1)), 50)
    }

    /// The resting HR of a night: the calm part of it (see calmHR). nil with under 20 asleep readings.
    public static func restingHR(night: [Epoch], stages: [SleepStage]) -> Double? { calmHR(asleepHR(night, stages)) }

    /// Heart rates asleep; empty with under 20.
    private static func asleepHR(_ night: [Epoch], _ stages: [SleepStage]) -> [Double] {
        let hr = zip(night, stages).compactMap { $0.1 == .awake ? nil : $0.0.bpm }.filter { (30...220).contains($0) }
        return hr.count >= 20 ? hr : []
    }

    /// WHOOP's resting HR: the average of the calmest nine tenths of the sleep, which leaves out
    /// short rises. On Mazen's 24 nights with WHOOP (Dec 2026) it was 0.36 bpm off on average
    /// where the middle value, used before, was 0.56; on three nights kept aside until the rule
    /// was fixed, 0.36 against 0.49 (docs/ALGORITHM_CHANGES.md).
    static func calmHR(_ asleep: [Double]) -> Double? { Stats.mean(Array(asleep.sorted().prefix(asleep.count * 9 / 10))) }

    /// A night saved with the middle heart rate, moved to the calm part's from its own records, the
    /// old number kept as `middleHR`. nil when it is already done, isn't the band's, was too short
    /// for either, or less than half of its records are there.
    public static func calmResting(of n: SleepNight, epochs: [Epoch]) -> SleepNight? {
        guard !n.isImported, n.middleHR == nil, let old = n.restingHR else { return nil }
        let pairs = BK.sleepEpochs(n, epochs), hr = asleepHR(pairs.map(\.0), pairs.map(\.1))
        guard hr.count >= 120, hr.count >= n.stages.filter({ $0 != .awake }).count / 2, let new = calmHR(hr) else { return nil }
        var m = n.with(rmssd: n.rmssd, restingHR: new); m.middleHR = old
        return m
    }
}
