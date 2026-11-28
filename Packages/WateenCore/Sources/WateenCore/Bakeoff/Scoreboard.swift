import Foundation

// MARK: - Scoreboard
//
// Every recorded night is run through every version of every metric, and each
// version is scored against Whoop's number for that night: mean absolute miss
// and mean bias for numbers, epoch agreement and Cohen's kappa for stages.
// After 10+ paired nights the version with the smallest miss is picked
// automatically, unless the person chose one by hand.

/// Whoop's numbers for one wake-up day, from any source.
public struct ReferenceDay: Codable, Hashable, Sendable, Identifiable {
    public var id: Date { wakeDay }
    public var wakeDay: Date
    public var recovery: Double?
    public var hrv: Double?
    public var restingHR: Double?
    public var asleepMinutes: Double?
    public var strain: Double?
    public var stages: ReferenceStages?
    /// Where the numbers came from, e.g. "whoop-export", "apple-health", "screenshot".
    public var sources: [String]

    public init(wakeDay: Date, recovery: Double? = nil, hrv: Double? = nil, restingHR: Double? = nil,
                asleepMinutes: Double? = nil, strain: Double? = nil, stages: ReferenceStages? = nil, sources: [String] = []) {
        self.wakeDay = wakeDay; self.recovery = recovery; self.hrv = hrv; self.restingHR = restingHR
        self.asleepMinutes = asleepMinutes; self.strain = strain; self.stages = stages; self.sources = sources
    }

    /// Fills missing values from another reference for the same day.
    public mutating func fill(from o: ReferenceDay) {
        recovery = recovery ?? o.recovery; hrv = hrv ?? o.hrv; restingHR = restingHR ?? o.restingHR
        asleepMinutes = asleepMinutes ?? o.asleepMinutes; strain = strain ?? o.strain
        if stages == nil || (stages?.checked == false && o.stages?.checked == true) { stages = o.stages ?? stages }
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

    public static func from(whoop days: [WhoopDay], calendar: Calendar = .current) -> [ReferenceDay] {
        days.map { w in
            ReferenceDay(wakeDay: calendar.startOfDay(for: w.wakeOnset ?? w.cycleStart.addingTimeInterval(86400)),
                         recovery: w.recovery, hrv: w.hrv, restingHR: w.restingHR, asleepMinutes: w.asleepMin,
                         strain: w.strain, sources: ["whoop-export"])
        }
    }
}

/// One night of recorded band data, for replay.
public struct BakeoffNight: Sendable {
    public let wakeDay: Date
    /// 18:00 the evening before to 14:00 on the wake day.
    public let sleepWindow: [Epoch]
    /// The wake day itself, for strain.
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

public struct NightValues: Hashable, Sendable, Identifiable {
    public var id: Date { day }
    public let day: Date
    public let reference: Double?
    public let values: [String: Double]
}

public struct MetricBoard: Hashable, Sendable, Identifiable {
    public var id: BakeoffMetric { metric }
    public let metric: BakeoffMetric
    public let versions: [VersionScore]
    public let nights: [NightValues]

    public static let autoPickNights = 10

    /// The version with the smallest miss once it has enough pairs.
    public var winner: VersionScore? {
        versions.filter { $0.pairs >= Self.autoPickNights && $0.miss != nil }.min { $0.miss! < $1.miss! }
    }

    /// The version in use: a manual choice, else the winner, else Wateen's own.
    public func inUse(manual: String?) -> MethodInfo {
        if let m = manual, let v = versions.first(where: { $0.info.id == m }) { return v.info }
        return winner?.info ?? versions.first!.info
    }
}

public enum Bakeoff {
    public static func run(nights: [BakeoffNight], references: [Date: ReferenceDay], age: Int, female: Bool,
                           needHours: Double, calendar: Calendar = .current) -> [MetricBoard] {
        var rows: [BakeoffMetric: [NightValues]] = [:]
        var stageScores: [String: [StageAgreement]] = [:]
        var recInputs: [(day: Date, input: RecoveryInput)] = []

        for n in nights.sorted(by: { $0.wakeDay < $1.wakeDay }) {
            let day = calendar.startOfDay(for: n.wakeDay)
            let ref = references[day]
            // Sleep detection and staging: every version.
            var asleep: [String: Double] = [:], agree: [String: Double] = [:]
            var base: SleepNight?
            for (info, fn) in SleepMethods.all {
                guard let night = fn(n.sleepWindow) else { continue }
                if info.id == SleepMethods.all[0].0.id { base = night }
                asleep[info.id] = night.asleepMinutes
                if let st = ref?.stages, let a = StageAgreement.score(night: night, reference: st) {
                    agree[info.id] = a.agreement * 100
                    stageScores[info.id, default: []].append(a)
                }
            }
            rows[.sleepTime, default: []].append(NightValues(day: day, reference: ref?.asleepMinutes ?? ref?.stages?.asleepMinutes, values: asleep))
            if ref?.stages != nil { rows[.stages, default: []].append(NightValues(day: day, reference: 100, values: agree)) }

            // HRV and resting HR on Wateen's sleep window, so every version sees the same night.
            if let b = base, !b.lowQuality {
                var h: [String: Double] = [:], r: [String: Double] = [:]
                for (info, fn) in HRVMethods.all { if let v = fn(b, n.sleepWindow) { h[info.id] = v } }
                for (info, fn) in RHRMethods.all { if let v = fn(b, n.sleepWindow) { r[info.id] = v } }
                rows[.hrv, default: []].append(NightValues(day: day, reference: ref?.hrv, values: h))
                rows[.restingHR, default: []].append(NightValues(day: day, reference: ref?.restingHR, values: r))

                if let hrv = b.rmssd, let rhr = b.restingHR {
                    let input = RecoveryInput(hrv: hrv, restingHR: rhr, asleepHours: b.asleepMinutes / 60,
                                              efficiency: b.efficiency, skinTemp: b.skinTemp)
                    var rec: [String: Double] = [:]
                    let history = recInputs.map(\.input)
                    for (info, fn) in RecoveryMethods.all { if let v = fn(input, history, needHours) { rec[info.id] = v } }
                    rows[.recovery, default: []].append(NightValues(day: day, reference: ref?.recovery, values: rec))
                    recInputs.append((day: day, input: input))
                }
            }

            // Strain over the wake day.
            let rest = base?.restingHR ?? recInputs.last?.input.restingHR ?? 60
            var s: [String: Double] = [:]
            for (info, fn) in StrainMethods.all { if let v = fn(n.dayEpochs, rest, age, female) { s[info.id] = v } }
            if !s.isEmpty { rows[.strain, default: []].append(NightValues(day: day, reference: ref?.strain, values: s)) }
        }

        func infos(_ m: BakeoffMetric) -> [MethodInfo] {
            switch m {
            case .hrv: HRVMethods.all.map(\.0)
            case .restingHR: RHRMethods.all.map(\.0)
            case .sleepTime, .stages: SleepMethods.all.map(\.0)
            case .recovery: RecoveryMethods.all.map(\.0)
            case .strain: StrainMethods.all.map(\.0)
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
