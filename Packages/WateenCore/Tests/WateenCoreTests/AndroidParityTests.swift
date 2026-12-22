import XCTest
@testable import WateenCore

/// Runs the made-up days of wateen-android/parity through the Swift core and writes
/// every number to swift.json. ParityTest.kt does the same steps under the same names;
/// parity/compare.py checks them. Does nothing unless parity/run.sh starts it.
final class AndroidParityTests: XCTestCase {
    struct E: Decodable { let t: Double, bpm: Double?, rr: [Double], movement: Double?, steps: Int, temp: Double?, motion: Int?, peak: Double? }
    struct R: Decodable { let t: Double, bpm: Int?, rr: [Double], steps: Int?, temp: Double?, motion: Int?, accel: Double? }
    struct P: Decodable { let trimp: Double, whoop: Double }
    struct Input: Decodable {
        let restingHR: Double, age: Int, weightKg: Double, heightCm: Double, days: Int, t0: Double
        let epochs: [E], records: [R], whoop: [WhoopDay], whoopNaps: [WhoopNap], strain: [P]
    }

    private var out: [String: Double?] = [:]
    private func put(_ k: String, _ v: Double?) { XCTAssertNil(out[k], "twice: \(k)"); out.updateValue(v, forKey: k) }
    private func put(_ k: String, _ v: Int?) { put(k, v.map(Double.init)) }
    private func put(_ k: String, _ v: Bool) { put(k, v ? 1.0 : 0.0) }
    private func put(_ k: String, _ v: Date?) { put(k, v?.timeIntervalSince1970) }

    private func putNight(_ k: String, _ n: SleepNight) {
        put("\(k).inBed", n.inBed); put("\(k).outOfBed", n.outOfBed); put("\(k).asleep", n.asleepMinutes)
        put("\(k).efficiency", n.efficiency); put("\(k).latency", n.latencyMinutes); put("\(k).wakeups", n.wakeups)
        put("\(k).rmssd", n.rmssd); put("\(k).rhr", n.restingHR); put("\(k).temp", n.skinTemp); put("\(k).breathing", n.respiratoryRate)
        put("\(k).coverage", n.coverage); put("\(k).hrvCoverage", n.hrvCoverage); put("\(k).liveOnly", n.liveOnly == true); put("\(k).lowQuality", n.lowQuality)
        for (i, s) in n.stages.enumerated() { put("\(k).stage.\(i)", s.rawValue) }
        for s in SleepStage.allCases { put("\(k).minutes.\(s.rawValue)", n.minutes[s]) }
    }

    func testWriteResults() throws {
        guard let dir = ProcessInfo.processInfo.environment["WATEEN_PARITY_DIR"] else { throw XCTSkip("only from parity/run.sh") }
        let folder = URL(fileURLWithPath: dir)
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .secondsSince1970
        let x = try decoder.decode(Input.self, from: Data(contentsOf: folder.appendingPathComponent("input.json")))
        func at(_ t: Double) -> Date { Date(timeIntervalSince1970: t) }
        let epochs = x.epochs.map {
            Epoch(start: at($0.t), bpm: $0.bpm, rr: $0.rr, movement: $0.movement, steps: $0.steps, skinTemp: $0.temp,
                  motion: $0.motion.flatMap(MotionState.init(rawValue:)), peakBPM: $0.peak)
        }
        let cal = Calendar.current

        // Seconds into 30-second blocks.
        let records = x.records.map {
            BandRecord(time: at($0.t), bpm: $0.bpm, rr: $0.rr, steps: $0.steps, activity: nil, skinTemp: $0.temp,
                       motion: $0.motion.flatMap(MotionState.init(rawValue:)), accel: $0.accel)
        }
        for (i, e) in Epoch.build(from: records).enumerated() {
            put("build.\(i).start", e.start); put("build.\(i).bpm", e.bpm); put("build.\(i).rr", e.rr.reduce(0, +)); put("build.\(i).movement", e.movement)
            put("build.\(i).steps", e.steps); put("build.\(i).temp", e.skinTemp); put("build.\(i).motion", e.motion?.rawValue); put("build.\(i).peak", e.peakBPM)
        }

        // Nights and naps, day by day.
        var nights: [SleepNight] = [], naps: [Nap] = []
        for d in 0..<x.days {
            let from = at(x.t0 + Double(d) * 86400 + 12 * 3600), to = from.addingTimeInterval(86400)
            let day = epochs.filter { $0.start >= from && $0.start < to }
            let n = SleepAnalyzer.analyze(day)
            put("day\(d).hasNight", n != nil)
            if let n {
                putNight("day\(d).night", n); nights.append(n)
                put("day\(d).again.rhr", SleepAnalyzer.restingHR(of: n, epochs: day))
                put("day\(d).again.breathing", SleepAnalyzer.respiratoryRate(of: n, epochs: day))
            }
            let rest = day.filter { e in
                guard let n else { return true }
                return e.start < n.inBed.addingTimeInterval(-1800) || e.start > n.outOfBed.addingTimeInterval(1800)
            }
            let all = NapDetector.all(rest)
            put("day\(d).naps", all.count); put("day\(d).napsFinished", NapDetector.finished(rest).count)
            for (i, p) in all.enumerated() { put("day\(d).nap\(i).start", p.start); put("day\(d).nap\(i).end", p.end) }
            naps += all
            for (i, g) in Wear.gaps(day, from: from, to: to).enumerated() { put("day\(d).gap\(i).start", g.start); put("day\(d).gap\(i).end", g.end) }
            put("day\(d).worn", Wear.wornMinutes(day, from: from, to: to))
        }
        let f = nights[0]
        let extra = SleepNight(inBed: f.inBed.addingTimeInterval(30000), outOfBed: f.outOfBed.addingTimeInterval(30000), stages: f.stages,
                               asleepMinutes: 60, efficiency: f.efficiency, latencyMinutes: f.latencyMinutes, wakeups: f.wakeups,
                               minutes: f.minutes, rmssd: f.rmssd, restingHR: f.restingHR, skinTemp: f.skinTemp)
        let split = MainSleep.split(nights + [extra])
        put("split.mains", split.mains.count); put("split.naps", split.naps.count)

        // Strain, activities, stress and calories for each tracking day.
        let zones = HeartZones(restingHR: x.restingHR, maxHR: HeartZones.maxHR(age: x.age, userSet: nil, highestSeen: 189))
        for (i, z) in zones.lowerBounds.enumerated() { put("zones.\(i)", z) }
        var strainOf: [Date: Double] = [:]
        for d in 0..<x.days {
            let now = at(x.t0 + Double(x.days) * 86400 + 12 * 3600)
            guard let s = TrackingDay.span(label: at(x.t0 + Double(d + 1) * 86400 + 6 * 3600), nights: nights, calendar: cal, now: now) else { continue }
            put("day\(d).span.label", s.label); put("day\(d).span.start", s.start); put("day\(d).span.end", s.end)
            let end = s.until(now)
            let day = epochs.filter { $0.start >= s.start && $0.start < end }
            for female in [false, true] {
                let st = StrainScore(epochs: day, restingHR: x.restingHR, age: x.age, female: female, zones: zones)
                put("day\(d).strain.\(female)", st.strain); put("day\(d).trimp.\(female)", st.trimp)
                for (i, m) in st.zoneMinutes.enumerated() { put("day\(d).zone\(i).\(female)", m) }
                if !female { strainOf[s.label] = st.strain }
                let burn = EnergyBurn(epochs: day, elapsed: end.timeIntervalSince(s.start), restingHR: x.restingHR, age: x.age, female: female,
                                      weightKg: x.weightKg, heightCm: x.heightCm, maxHR: zones.maxHR)
                put("day\(d).kcal.active.\(female)", burn.activeKcal); put("day\(d).kcal.resting.\(female)", burn.restingKcal)
            }
            for (i, w) in WorkoutDetector.detect(day, restingHR: x.restingHR, age: x.age, female: false, zones: zones).enumerated() {
                let k = "day\(d).workout\(i)"
                put("\(k).start", w.start); put("\(k).end", w.end); put("\(k).avg", w.avgHR); put("\(k).max", w.maxHR); put("\(k).strain", w.strain); put("\(k).spm", w.stepsPerMinute)
            }
            let t = StressMonitor.day(day, restingHR: x.restingHR, baselineLnRMSSD: 3.7)
            put("day\(d).stress.points", t.points.count); put("day\(d).stress.average", t.average); put("day\(d).stress.high", t.highMinutes)
            put("day\(d).stress.medium", t.mediumMinutes); put("day\(d).stress.low", t.lowMinutes)
            for (i, p) in t.points.enumerated() { put("day\(d).stress.\(i)", p.value); put("day\(d).moving.\(i)", p.active) }
        }

        // Need, sleep score and recovery, with the standard tuning and a fitted one.
        let fitted = WhoopTuningFit.fit(days: x.whoop, naps: x.whoopNaps, strain: x.strain.map { .init(trimp: $0.trimp, whoop: $0.whoop) })
        put("fit.strainK", fitted.strainK); put("fit.strainC", fitted.strainC); put("fit.hrv", fitted.wHRV); put("fit.rhr", fitted.wRHR)
        put("fit.sleep", fitted.wSleep); put("fit.breathing", fitted.wBreathing); put("fit.base", fitted.sleepBaseHours)
        put("fit.points", fitted.strainPoints + 100 * fitted.recoveryPoints + 10000 * fitted.sleepPoints + 1000000 * fitted.needPoints)
        put("fit.err", (fitted.strainErr + fitted.recoveryErr + fitted.sleepErr).reduce(0, +))
        defer { WhoopTuning.current = .standard }
        for (name, tuning) in [("standard", WhoopTuning.standard), ("fitted", fitted)] {
            WhoopTuning.current = tuning
            for (i, n) in nights.enumerated() {
                let before = Array(nights[..<i])
                let need = SleepNeed.hours(base: 7.75, strain: 11.3, recentNights: before, strainOfDay: { strainOf[$0] }, naps: naps)
                put("\(name).\(i).need", need)
                put("\(name).\(i).debt", SleepDebt.hours(nights: before, needHours: 7.75, naps: naps, strainOfDay: { strainOf[$0] }))
                let s = SleepScore(night: n, previous: before, needHours: need, naps: naps)
                put("\(name).\(i).sleep", s.score); put("\(name).\(i).hours", s.hours); put("\(name).\(i).regularity", s.regularity)
                guard let r = RecoveryScore(night: n, baseline: Baseline(history: before), sleepNeedHours: need, previous: before, naps: naps) else { continue }
                put("\(name).\(i).recovery", r.score); put("\(name).\(i).hrvZ", r.hrvZ); put("\(name).\(i).rhrZ", r.rhrZ); put("\(name).\(i).breathingZ", r.breathingZ)
                put("\(name).\(i).tempDelta", r.tempDelta); put("\(name).\(i).breathingPoints", r.breathingPoints)
                for (j, v) in r.drivers.enumerated() { put("\(name).\(i).driver\(j)", v.points) }
            }
            for t in [0, 3, 20, 90, 300, 5000] { put("\(name).strainOf.\(t)", StrainScore.fromTrimp(Double(t))) }
            for z in 0...4 {
                put("\(name).projected.\(z)", StrainPlanner.projected(currentTrimp: 20, minutes: 35, zone: z, restingHR: x.restingHR, maxHR: 190, female: false))
                put("\(name).toReach.\(z)", StrainPlanner.minutesToReach(12, currentTrimp: 20, zone: z, female: true))
            }
        }
        WhoopTuning.current = .standard
        for (i, s) in RecoveryHistory.scores(nights: nights, sleepNeedHours: 8).enumerated() { put("history.\(i)", s.score.score) }

        // Cycle, calories against WHOOP's.
        let cycle = CycleModel(periodStarts: [0, 27, 57, 84].map { at(x.t0 + ($0 - 80) * 86400) }, calendar: cal)
        put("cycle.length", cycle.averageLength)
        let phases: [CycleModel.Phase] = [.menstrual, .follicular, .ovulation, .luteal]
        for d in stride(from: -90, through: 40, by: 3) {
            let m = at(x.t0 + Double(d) * 86400 + 5000)
            put("cycle.\(d).day", cycle.day(on: m)); put("cycle.\(d).phase", cycle.phase(on: m).flatMap { phases.firstIndex(of: $0) })
            put("cycle.\(d).next", cycle.nextPeriod(after: m))
        }
        let runs = [(120.0, 400.0), (135.0, 610.0), (150.0, 600.0)].map { hr, kcal in
            WhoopWorkout(start: at(x.t0), end: nil, name: "Run", strain: nil, kcal: kcal, avgHR: hr, maxHR: nil, durationMin: 50, zoneMinutes: nil)
        }
        let burn = BurnModel(restingHR: x.restingHR, maxHR: nil, age: x.age, female: false, weightKg: x.weightKg, heightCm: x.heightCm).calibrated(to: runs)
        put("burn.scale", burn.scale); put("burn.kcal", burn.kcal(avgHR: 140, minutes: 45))

        try JSONEncoder().encode(out).write(to: folder.appendingPathComponent("swift.json"))
    }
}
