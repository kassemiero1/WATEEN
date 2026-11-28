import Foundation

// MARK: - Scoreboard
//
// Every recorded night is run through every version of every metric, and each
// version is scored against Whoop's number for that night: mean absolute miss
// and mean bias for numbers, epoch agreement and Cohen's kappa for stages.
// Workouts are matched to Whoop's by time and scored over Whoop's own window,
// so the algorithm is compared, not the detection (that has its own row).
// After 10+ paired nights the version with the smallest miss is picked
// automatically, unless the person chose one by hand.

/// Whoop's numbers for one wake-up day, from any source.
public struct ReferenceDay: Codable, Hashable, Sendable, Identifiable {
    public var id: Date { wakeDay }
    public var wakeDay: Date
    public var values: [BakeoffMetric: Double]
    public var stages: ReferenceStages?
    public var workouts: [WhoopWorkout]
    /// Where the numbers came from, e.g. "whoop-export", "apple-health", "screenshot".
    public var sources: [String]

    public init(wakeDay: Date, values: [BakeoffMetric: Double] = [:], stages: ReferenceStages? = nil,
                workouts: [WhoopWorkout] = [], sources: [String] = []) {
        self.wakeDay = wakeDay; self.values = values; self.stages = stages; self.workouts = workouts; self.sources = sources
    }

    public subscript(_ m: BakeoffMetric) -> Double? {
        get { values[m] }
        set { values[m] = newValue }
    }

    /// Fills missing values from another reference for the same day.
    public mutating func fill(from o: ReferenceDay) {
        for (k, v) in o.values where values[k] == nil { values[k] = v }
        if stages == nil || (stages?.checked == false && o.stages?.checked == true) { stages = o.stages ?? stages }
        if workouts.isEmpty { workouts = o.workouts }
        for s in o.sources where !sources.contains(s) { sources.append(s) }
    }

    public static func merge(_ lists: [[ReferenceDay]], calendar: Calendar = .current) -> [Date: ReferenceDay] {
        var out: [Date: ReferenceDay] = [:]
        for list in lists {
            for r in list {
                let d = calendar.startOfDay(for: r.wakeDay)
                if out[d] == nil { var x = r; x.wakeDay = d; out[d] = x } else { out[d]!.fill(from: r) }
            }
        }
        return out
    }

    public static func from(whoop imp: WhoopImport, calendar: Calendar = .current) -> [ReferenceDay] {
        var out: [Date: ReferenceDay] = [:]
        for w in imp.days {
            let day = calendar.startOfDay(for: w.wakeOnset ?? w.cycleStart.addingTimeInterval(86400))
            var r = ReferenceDay(wakeDay: day, sources: ["whoop-export"])
            r[.recovery] = w.recovery; r[.hrv] = w.hrv; r[.restingHR] = w.restingHR
            r[.respiratoryRate] = w.respiratoryRate; r[.skinTemp] = w.skinTemp; r[.spo2] = w.spo2
            r[.sleepTime] = w.asleepMin; r[.inBed] = w.inBedMin
            r[.efficiency] = w.efficiency.map { $0 <= 1 ? $0 * 100 : $0 }
            r[.lightMin] = w.lightMin; r[.deepMin] = w.deepMin; r[.remMin] = w.remMin; r[.awakeMin] = w.awakeMin
            r[.sleepPerformance] = w.sleepPerformance.map { $0 <= 1 ? $0 * 100 : $0 }
            r[.sleepNeed] = w.sleepNeedMin; r[.sleepDebt] = w.sleepDebtMin
            // A cycle runs wake to wake: its strain, calories and HR belong to the wake day.
            r[.strain] = w.strain; r[.calories] = w.kcal; r[.dayAvgHR] = w.avgHR; r[.dayMaxHR] = w.maxHR
            out[day] = r
        }
        for wo in imp.workouts {
            let day = calendar.startOfDay(for: wo.start)
            out[day, default: ReferenceDay(wakeDay: day, sources: ["whoop-export"])].workouts.append(wo)
        }
        return out.values.sorted { $0.wakeDay < $1.wakeDay }
    }
}

/// One night of recorded band data, for replay.
public struct BakeoffNight: Sendable {
    public let wakeDay: Date
    /// 18:00 the evening before to 14:00 on the wake day.
    public let sleepWindow: [Epoch]
    /// The wake day itself (wake to midnight), for strain, calories and workouts.
    public let dayEpochs: [Epoch]

    public init(wakeDay: Date, sleepWindow: [Epoch], dayEpochs: [Epoch]) {
        self.wakeDay = wakeDay; self.sleepWindow = sleepWindow; self.dayEpochs = dayEpochs
    }
}

public struct VersionScore: Hashable, Sendable, Identifiable {
    public var id: String { info.id }
    public let info: MethodInfo
    public let pairs: Int
    /// Mean absolute miss (numbers) or mean disagreement in % (stages).
    public let miss: Double?
    /// Mean of (version - Whoop).
    public let bias: Double?
    public let kappa: Double?
}

/// One night (or one workout) with Whoop's value and each version's.
public struct NightValues: Hashable, Sendable, Identifiable {
    public var id: Date { day }
    public let day: Date
    public let label: String?
    public let reference: Double?
    public let values: [String: Double]

    public init(day: Date, label: String? = nil, reference: Double?, values: [String: Double]) {
        self.day = day; self.label = label; self.reference = reference; self.values = values
    }
}

public struct MetricBoard: Hashable, Sendable, Identifiable {
    public var id: BakeoffMetric { metric }
    public let metric: BakeoffMetric
    public let versions: [VersionScore]
    public let nights: [NightValues]

    public static let autoPickNights = 10

    public var pairedNights: Int { nights.filter { $0.reference != nil && !$0.values.isEmpty }.count }
    public var whoopNights: Int { nights.filter { $0.reference != nil }.count }

    /// The version with the smallest miss once it has enough pairs.
    public var winner: VersionScore? {
        versions.filter { $0.pairs >= Self.autoPickNights && $0.miss != nil }.min { $0.miss! < $1.miss! }
    }

    /// The version in use: a manual choice, else the winner, else Wateen's own.
    public func inUse(manual: String?) -> MethodInfo? {
        if let m = manual, let v = versions.first(where: { $0.info.id == m }) { return v.info }
        return winner?.info ?? versions.first?.info
    }
}

public enum Bakeoff {
    /// Wateen's own day-level measures that have a single version.
    static let ownNeed = MethodInfo(id: "need.wateen.1", name: "Wateen", version: "1",
                                    note: "Base need + 0.05 h per strain point over 10 + a third of the last 3 nights' shortfall (max 1.5 h).")
    static let ownDebt = MethodInfo(id: "debt.wateen.1", name: "Wateen", version: "1",
                                    note: "The part of need that comes from the last 3 nights' shortfall (a third of it, max 1.5 h).")
    static let ownDayHR = MethodInfo(id: "dayhr.wateen.1", name: "Wateen", version: "1", note: "Over every worn epoch of the wake day.")
    static let ownWorkoutHR = MethodInfo(id: "wohr.wateen.1", name: "Wateen", version: "1", note: "Over Whoop's workout window.")
    static let ownZones = MethodInfo(id: "zones.wateen.1", name: "Wateen", version: "1",
                                     note: "Minutes at 50-60 ... 90-100 % of HR max, compared zone by zone; the number is the total minutes apart, so lower is better.")
    static let ownDetect = MethodInfo(id: "detect.wateen.1", name: "Wateen", version: "1",
                                      note: "10+ min at 50 %+ of heart-rate reserve; a Whoop workout counts as found when they overlap by half.")

    public static func infos(_ m: BakeoffMetric) -> [MethodInfo] {
        switch m {
        case .hrv: HRVMethods.all.map(\.0)
        case .restingHR: RHRMethods.all.map(\.0)
        case .respiratoryRate: RespMethods.all.map(\.0)
        case .skinTemp: TempMethods.all.map(\.0)
        case .spo2: []
        case .recovery: RecoveryMethods.all.map(\.0)
        case .sleepTime, .inBed, .efficiency, .lightMin, .deepMin, .remMin, .awakeMin, .stages, .sleepPerformance:
            SleepMethods.all.map(\.0)
        case .sleepNeed: [ownNeed]
        case .sleepDebt: [ownDebt]
        case .strain, .workoutStrain: StrainMethods.all.map(\.0)
        case .calories, .workoutCalories: CalorieMethods.all.map(\.0)
        case .dayAvgHR, .dayMaxHR: [ownDayHR]
        case .workoutAvgHR, .workoutMaxHR: [ownWorkoutHR]
        case .workoutZones: [ownZones]
        case .workoutFound: [ownDetect]
        }
    }

    public static func run(nights: [BakeoffNight], references: [Date: ReferenceDay], profile: BakeoffProfile,
                           needHours: Double, calendar: Calendar = .current) -> [MetricBoard] {
        var rows: [BakeoffMetric: [NightValues]] = [:]
        var stageScores: [String: [StageAgreement]] = [:]
        var recInputs: [RecoveryInput] = []
        var pastNights: [SleepNight] = []
        var lastStrain: Double?
        func add(_ m: BakeoffMetric, _ day: Date, _ ref: Double?, _ v: [String: Double], label: String? = nil) {
            if !v.isEmpty || ref != nil { rows[m, default: []].append(NightValues(day: day, label: label, reference: ref, values: v)) }
        }

        for n in nights.sorted(by: { $0.wakeDay < $1.wakeDay }) {
            let day = calendar.startOfDay(for: n.wakeDay)
            let ref = references[day]
            func r(_ m: BakeoffMetric) -> Double? { ref?.values[m] }

            // Sleep need and debt (Wateen's), from the nights and strain before tonight.
            let debtHours = min(1.5, 0.33 * pastNights.suffix(3).map { max(0, needHours - $0.asleepMinutes / 60) }.reduce(0, +))
            let need = SleepNeed.hours(base: needHours, strain: lastStrain, recentNights: pastNights)
            add(.sleepNeed, day, r(.sleepNeed), [ownNeed.id: need * 60])
            add(.sleepDebt, day, r(.sleepDebt), [ownDebt.id: debtHours * 60])

            // Sleep detection and staging: every version.
            var v: [BakeoffMetric: [String: Double]] = [:]
            var base: SleepNight?
            for (info, fn) in SleepMethods.all {
                guard let night = fn(n.sleepWindow) else { continue }
                if info.id == SleepMethods.all[0].0.id { base = night }
                let inBedMin = night.outOfBed.timeIntervalSince(night.inBed) / 60
                v[.sleepTime, default: [:]][info.id] = night.asleepMinutes
                v[.inBed, default: [:]][info.id] = inBedMin
                v[.efficiency, default: [:]][info.id] = night.efficiency * 100
                v[.lightMin, default: [:]][info.id] = night.minutes[.light] ?? 0
                v[.deepMin, default: [:]][info.id] = night.minutes[.deep] ?? 0
                v[.remMin, default: [:]][info.id] = night.minutes[.rem] ?? 0
                v[.awakeMin, default: [:]][info.id] = night.minutes[.awake] ?? 0
                v[.sleepPerformance, default: [:]][info.id] = min(100, night.asleepMinutes / (need * 60) * 100)
                if let st = ref?.stages, let a = StageAgreement.score(night: night, reference: st) {
                    v[.stages, default: [:]][info.id] = a.agreement * 100
                    stageScores[info.id, default: []].append(a)
                }
            }
            for m in [BakeoffMetric.sleepTime, .inBed, .efficiency, .lightMin, .deepMin, .remMin, .awakeMin, .sleepPerformance] {
                let refValue = r(m) ?? (m == .sleepTime ? ref?.stages?.asleepMinutes : nil)
                add(m, day, refValue, v[m] ?? [:])
            }
            if ref?.stages != nil { add(.stages, day, 100, v[.stages] ?? [:]) }

            // HRV, resting HR, breathing and temperature on Wateen's sleep window, so every version sees the same night.
            if let b = base, !b.lowQuality {
                func each(_ list: [(MethodInfo, @Sendable (SleepNight, [Epoch]) -> Double?)]) -> [String: Double] {
                    var out: [String: Double] = [:]
                    for (info, fn) in list { if let x = fn(b, n.sleepWindow) { out[info.id] = x } }
                    return out
                }
                add(.hrv, day, r(.hrv), each(HRVMethods.all))
                add(.restingHR, day, r(.restingHR), each(RHRMethods.all))
                add(.respiratoryRate, day, r(.respiratoryRate), each(RespMethods.all))
                add(.skinTemp, day, r(.skinTemp), each(TempMethods.all))

                if let hrv = b.rmssd, let rhr = b.restingHR {
                    let input = RecoveryInput(hrv: hrv, restingHR: rhr, asleepHours: b.asleepMinutes / 60,
                                              efficiency: b.efficiency, skinTemp: b.skinTemp)
                    var rec: [String: Double] = [:]
                    for (info, fn) in RecoveryMethods.all { if let x = fn(input, recInputs, needHours) { rec[info.id] = x } }
                    add(.recovery, day, r(.recovery), rec)
                    recInputs.append(input)
                }
                pastNights.append(b)
            }
            add(.spo2, day, r(.spo2), [:])

            // The wake day: strain, calories, heart rate.
            let rest = base?.restingHR ?? recInputs.last?.restingHR ?? 60
            let worn = n.dayEpochs.filter { $0.bpm != nil }
            let wornMinutes = Double(worn.count) / 2
            var st: [String: Double] = [:], kc: [String: Double] = [:]
            for (info, fn) in StrainMethods.all { if let x = fn(n.dayEpochs, rest, profile.age, profile.female) { st[info.id] = x } }
            let dayMinutes = 1440.0   // a Whoop cycle is a full day, resting burn included
            for (info, fn) in CalorieMethods.all { if let x = fn(n.dayEpochs, dayMinutes, rest, profile) { kc[info.id] = x } }
            add(.strain, day, r(.strain), st)
            add(.calories, day, r(.calories), kc)
            let bpms = worn.compactMap(\.bpm)
            add(.dayAvgHR, day, r(.dayAvgHR), Stats.mean(bpms).map { [ownDayHR.id: $0] } ?? [:])
            add(.dayMaxHR, day, r(.dayMaxHR), bpms.max().map { [ownDayHR.id: $0] } ?? [:])
            lastStrain = st[StrainMethods.all[0].0.id]

            // Workouts: Whoop's list for the day, each scored over its own window.
            let found = WorkoutDetector.detect(n.dayEpochs, restingHR: rest, age: profile.age, female: profile.female)
            for wo in ref?.workouts ?? [] {
                let end = wo.end ?? wo.start.addingTimeInterval((wo.durationMin ?? 30) * 60)
                let ep = n.dayEpochs.filter { $0.start >= wo.start && $0.start < end }
                let label = wo.name
                let overlap = found.map { f in max(0, min(f.end, end).timeIntervalSince(max(f.start, wo.start))) }.max() ?? 0
                add(.workoutFound, wo.start, 100, [ownDetect.id: overlap >= end.timeIntervalSince(wo.start) / 2 ? 100 : 0], label: label)
                guard ep.compactMap(\.bpm).count >= 10 else { continue }
                var s: [String: Double] = [:], k: [String: Double] = [:]
                for (info, fn) in StrainMethods.all { if let x = fn(ep, rest, profile.age, profile.female) { s[info.id] = x } }
                let mins = end.timeIntervalSince(wo.start) / 60
                for (info, fn) in CalorieMethods.all {
                    // Workout calories: the activity part only plus its share of resting burn, as Whoop shows.
                    if let x = fn(ep, mins, rest, profile) { k[info.id] = x }
                }
                add(.workoutStrain, wo.start, wo.strain, s, label: label)
                add(.workoutCalories, wo.start, wo.kcal, k, label: label)
                let hr = ep.compactMap(\.bpm)
                add(.workoutAvgHR, wo.start, wo.avgHR, Stats.mean(hr).map { [ownWorkoutHR.id: $0] } ?? [:], label: label)
                add(.workoutMaxHR, wo.start, wo.maxHR, hr.max().map { [ownWorkoutHR.id: $0] } ?? [:], label: label)
                if let z = wo.zoneMinutes {
                    let ours = StrainScore(epochs: ep, restingHR: rest, age: profile.age, female: profile.female).zoneMinutes
                    let apart = zip(ours, z).map { abs($0 - $1) }.reduce(0, +)
                    add(.workoutZones, wo.start, 0, [ownZones.id: apart], label: label)
                }
            }
        }

        return BakeoffMetric.allCases.map { m in
            let list = (rows[m] ?? []).sorted { $0.day > $1.day }
            let versions: [VersionScore] = infos(m).map { info in
                if m == .stages {
                    let a = stageScores[info.id] ?? []
                    let agreeMean = Stats.mean(a.map(\.agreement))
                    return VersionScore(info: info, pairs: a.count, miss: agreeMean.map { (1 - $0) * 100 },
                                        bias: nil, kappa: Stats.mean(a.compactMap(\.kappa)))
                }
                let diffs: [Double] = list.compactMap { row in
                    guard let r = row.reference, let v = row.values[info.id] else { return nil }
                    return v - r
                }
                return VersionScore(info: info, pairs: diffs.count, miss: Stats.mean(diffs.map(abs)),
                                    bias: Stats.mean(diffs), kappa: nil)
            }
            return MetricBoard(metric: m, versions: versions, nights: list)
        }
    }
}

// MARK: - Using the chosen versions live

/// The version id in use per metric. Missing ids mean Wateen's own.
public struct BakeoffChoice: Codable, Hashable, Sendable {
    public var ids: [BakeoffMetric: String]
    public init(ids: [BakeoffMetric: String] = [:]) { self.ids = ids }

    public static func isOwn(_ id: String?) -> Bool { id == nil || id!.contains(".wateen.") }

    /// Tonight's night with the chosen sleep, HRV and resting HR methods.
    public func night(from epochs: [Epoch]) -> SleepNight? {
        let sleepFn = SleepMethods.all.first { $0.0.id == ids[.sleepTime] }?.1 ?? SleepMethods.all[0].1
        guard var n = sleepFn(epochs) else { return nil }
        let h = HRVMethods.all.first { $0.0.id == ids[.hrv] }
        let r = RHRMethods.all.first { $0.0.id == ids[.restingHR] }
        if h != nil || r != nil {
            n = n.with(rmssd: h.map { $0.1(n, epochs) } ?? n.rmssd, restingHR: r.map { $0.1(n, epochs) } ?? n.restingHR)
        }
        return n
    }

    /// Breaths per minute in sleep, with the chosen method (Wateen peaks by default).
    public func respiratoryRate(night: SleepNight, epochs: [Epoch]) -> Double? {
        let fn = RespMethods.all.first { $0.0.id == ids[.respiratoryRate] }?.1 ?? RespMethods.all[0].1
        return fn(night, epochs)
    }

    /// Wateen's recovery, with the chosen method's score when it isn't Wateen's own.
    public func recovery(base: RecoveryScore?, night: SleepNight, history: [SleepNight], needHours: Double) -> RecoveryScore? {
        guard let base, !Self.isOwn(ids[.recovery]),
              let fn = RecoveryMethods.all.first(where: { $0.0.id == ids[.recovery] })?.1,
              let hrv = night.rmssd, let rhr = night.restingHR else { return base }
        let inputs: [RecoveryInput] = history.compactMap { h in
            guard let v = h.rmssd, let r = h.restingHR, !h.lowQuality else { return nil }
            return RecoveryInput(hrv: v, restingHR: r, asleepHours: h.asleepMinutes / 60, efficiency: h.efficiency, skinTemp: h.skinTemp)
        }
        let t = RecoveryInput(hrv: hrv, restingHR: rhr, asleepHours: night.asleepMinutes / 60, efficiency: night.efficiency, skinTemp: night.skinTemp)
        guard let s = fn(t, inputs, needHours) else { return base }
        return base.overriding(score: Int(s.rounded()))
    }

    public func strain(base: StrainScore?, epochs: [Epoch], restingHR: Double, age: Int, female: Bool) -> StrainScore? {
        guard let base, !Self.isOwn(ids[.strain]),
              let fn = StrainMethods.all.first(where: { $0.0.id == ids[.strain] })?.1,
              let s = fn(epochs, restingHR, age, female) else { return base }
        return base.overriding(strain: s)
    }
}
