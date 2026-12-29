import Foundation

// MARK: - Wateen Age and Pace of Aging (estimates)
//
// WHOOP Age's method (WHOOP Healthspan white paper, 2025): each habit changes all-cause
// death risk by a hazard ratio, risk turns into years with years = 10 x ln(HR), because
// risk rises about 10 % for each year of age, and the age is your own plus the sum of the
// habits' years. A person meeting the health recommendations stays at their own age.
//
// Since 29 Dec 2026 the points where a habit adds nothing are WHOOP's published ones:
//  sleep 7 h, a little younger at 7-9 h, nothing above 9; consistency 70 %; zones 1-3
//  100 min a week and zones 4-5 10 min, falling to 70 and 7 with age, in activities;
//  strength 40 min, nothing more after 2 h; steps 8,000, 5,600 for older adults, the gain
//  ending at 10,000; VO2 max by age and sex (its figure 4); resting heart rate 60 for
//  men and 64 for women; lean mass 80 % and 67 %.
//
// WHOOP doesn't publish its weights. These are the hazard ratios of the studies it cites,
// each scaled so that the habit gives the years WHOOP's own page showed on 23 Dec 2026
// (one person, one point a habit). Held against four people in the white paper's table 2
// that had no part in it: docs/research/parity/DISCREPANCY_REPORT.md.
//  sleep hours   Cappuccio et al., Sleep 2010: 1.06 years for each hour under 7.
//  consistency   Windred et al., Sleep 2024: 0.3 years for each 10 points.
//  zones 1-3     Lee et al., Circulation 2022: -0.40 x (1 - e^(-min/250)), to 600 min, x 0.65.
//  zones 4-5     Lee et al. 2022: -0.36 x (1 - e^(-min/100)), to 150 min, x 0.30.
//  strength      Momma et al., Br J Sports Med 2022: most of the gain comes first.
//                None +1.5 years, 2 hours about -1.2 (the page drawn in the white paper).
//  steps         Banach et al. 2023 / Paluch et al. 2022: ~15 % for each 1,000 up to
//                8,000, then ~5 %, x 0.41.
//  VO2 max       Kodama et al., JAMA 2009: 13 % for each 3.5 mL/kg/min, x 0.84. Half when
//                VO2 is only the formula estimate, which is itself made from resting
//                heart rate and activity.
//  resting HR    Jensen et al., Heart 2013: 16 % for each 10 bpm, x 0.81.
//  lean mass     Jayedi et al. 2022: 11 % for each 10 points of fat, x 0.80, and a quarter
//                of that above the recommendation ("small reductions"). Skipped when unknown.
// The scaling already holds WHOOP's correction for habits that go together, so nothing is
// divided again.
//
// Pace of Aging: what Wateen Age would be in 6 months if the last 30 days
// were kept up, compared with now. 1.0x = one year per year. -1x to 3x.
// Not a medical test; links in these studies are associations, not proof.

public enum HealthspanInput: String, Codable, CaseIterable, Sendable {
    case sleepHours, sleepRegularity, zoneLow, zoneHigh, strength, steps, vo2max, restingHR, leanMass

    public var source: String {
        switch self {
        case .sleepHours: "Cappuccio et al., Sleep 2010"
        case .sleepRegularity: "Windred et al., Sleep 2024"
        case .zoneLow, .zoneHigh: "Lee et al., Circulation 2022"
        case .strength: "Momma et al., Br J Sports Med 2022"
        case .steps: "Paluch et al., Lancet Public Health 2022; Banach et al., Eur J Prev Cardiol 2023"
        case .vo2max: "Kodama et al., JAMA 2009"
        case .restingHR: "Jensen et al., Heart 2013"
        case .leanMass: "Jayedi et al., Int J Obes 2022"
        }
    }
}

/// Averages over a window; the what-if sliders change these.
public struct HealthspanAverages: Codable, Hashable, Sendable {
    public var values: [HealthspanInput: Double]
    public var vo2FromFormulaOnly: Bool
    public var days: Int
    public init(values: [HealthspanInput: Double], vo2FromFormulaOnly: Bool = true, days: Int = 0) {
        self.values = values; self.vo2FromFormulaOnly = vo2FromFormulaOnly; self.days = days
    }
}

public struct AgeContribution: Codable, Hashable, Sendable, Identifiable {
    public var id: HealthspanInput { input }
    public var input: HealthspanInput
    public var value: Double
    /// The habit's target (the comparison person's value).
    public var target: Double
    /// Years added (+) or taken off (-).
    public var years: Double
}

public struct WateenAgeResult: Codable, Hashable, Sendable {
    public var chronological: Double
    public var age: Double
    public var range: Double
    public var contributions: [AgeContribution]
    public var days: Int
    public var pace: Double?
    public var gap: Double { age - chronological }
}

public enum PaceBand: String, Sendable { case reversing, slowing, steady, accelerated
    public init(_ pace: Double) {
        self = pace < 0 ? .reversing : pace < 0.9 ? .slowing : pace <= 1.1 ? .steady : .accelerated
    }
}

public enum WateenAge {
    public static let minDays = 21
    public static let minInputs = 4
    /// The pace shows with the age, as WHOOP does, and is marked as calibrating until here:
    /// in the first month the last 30 days are the whole history, so it sits at 1.0x.
    public static let paceSettledDays = 60

    /// Where a habit neither adds nor takes off years (the white paper's table 1).
    public static func target(_ i: HealthspanInput, sex: BiologicalSex, age: Double) -> Double {
        // 0 for a young adult, 1 at 80: how far the zone minutes asked for have fallen.
        let old = min(1, max(0, (age - 20) / 60))
        switch i {
        case .sleepHours: return 7
        case .sleepRegularity: return 70
        case .zoneLow: return 100 - 30 * old
        case .zoneHigh: return 10 - 3 * old
        case .strength: return 40
        case .steps: return 8000 - 2400 * min(1, max(0, (age - 55) / 10))
        case .vo2max: return VO2Max.recommended(age: age, sex: sex)
        case .restingHR: return sex == .male ? 60 : 64
        case .leanMass: return sex == .male ? 80 : 67
        }
    }

    /// Years one habit adds (+) or takes off (-).
    public static func years(_ i: HealthspanInput, _ v: Double, sex: BiologicalSex, age: Double, vo2Half: Bool = false) -> Double {
        let t = target(i, sex: sex, age: age)
        func gain(_ top: Double, _ m: Double, cap: Double, pace: Double) -> Double { -10 * top * (1 - exp(-min(m, cap) / pace)) }
        switch i {
        case .sleepHours:
            if v < 7 { return 1.06 * (7 - max(4, v)) }
            return v < 9 ? -0.25 * (1 - (v - 8) * (v - 8)) : 0
        case .sleepRegularity:
            return 0.03 * (70 - min(100, max(40, v)))
        case .zoneLow:
            return 0.65 * (gain(0.40, max(0, v), cap: 600, pace: 250) - gain(0.40, t, cap: 600, pace: 250))
        case .zoneHigh:
            return 0.30 * (gain(0.36, max(0, v), cap: 150, pace: 100) - gain(0.36, t, cap: 150, pace: 100))
        case .strength:
            return 3.16 * (exp(-min(120, max(0, v)) / 62) - exp(-t / 62))
        case .steps:
            let below = max(0, t - max(2000, v)) / 1000 * -log(0.85)
            let above = (min(t + 2000, max(t, v)) - t) / 1000 * log(0.95)
            return 4.1 * (below + above)
        case .vo2max:
            return 8.4 * log(0.87) * min(5, max(-5, (v - t) / 3.5)) * (vo2Half ? 0.5 : 1)
        case .restingHR:
            return 8.1 * log(1.16) * (min(100, max(35, v)) - t) / 10
        case .leanMass:
            let short = min(15, max(-15, t - v))
            return 8 * log(1.11) * short / 10 * (short > 0 ? 1 : 0.25)
        }
    }

    /// Wateen Age from window averages. nil if fewer than `minInputs` inputs.
    public static func score(_ a: HealthspanAverages, profile p: HealthspanProfile, vo2Error: Double = 5) -> WateenAgeResult? {
        guard a.values.count >= minInputs else { return nil }
        var out: [AgeContribution] = []
        var variance = 1.5 * 1.5
        for i in HealthspanInput.allCases {
            guard let v = a.values[i] else { continue }
            let y = years(i, v, sex: p.sex, age: p.years, vo2Half: a.vo2FromFormulaOnly)
            out.append(AgeContribution(input: i, value: v, target: target(i, sex: p.sex, age: p.years), years: y))
            variance += pow(0.35 * y, 2)
            if i == .vo2max { variance += pow(8.4 * log(0.87) / 3.5 * vo2Error * (a.vo2FromFormulaOnly ? 0.5 : 1), 2) }
        }
        let gap = min(20, max(-15, out.reduce(0) { $0 + $1.years }))
        return WateenAgeResult(chronological: p.years, age: p.years + gap, range: variance.squareRoot(),
                               contributions: out.sorted { abs($0.years) > abs($1.years) }, days: a.days, pace: nil)
    }

    /// WHOOP Age moves once a week: the end of last Saturday.
    public static func lastUpdate(_ now: Date, calendar: Calendar = .current) -> Date {
        let day = calendar.startOfDay(for: now)
        let sunday = calendar.date(byAdding: .day, value: 1 - calendar.component(.weekday, from: day), to: day)!
        return calendar.startOfDay(for: sunday).addingTimeInterval(-1)
    }

    /// Averages over the `window` days before `asOf`.
    public static func averages(_ days: [HealthspanDay], asOf: Date, window: Int, profile p: HealthspanProfile,
                                vo2: VO2Estimate?, calendar: Calendar = .current) -> HealthspanAverages {
        let from = calendar.date(byAdding: .day, value: -window, to: asOf)!
        let rows = days.filter { $0.day > from && $0.day <= asOf }
        func mean(_ v: [Double], min n: Int = 5) -> Double? { v.count >= n ? v.reduce(0, +) / Double(v.count) : nil }
        var v: [HealthspanInput: Double] = [:]
        v[.sleepHours] = mean(rows.compactMap(\.sleepHours))
        v[.sleepRegularity] = mean(rows.compactMap { $0.whoopConsistency ?? $0.consistency }) ?? regularity(rows)
        let zoneRows = rows.filter { $0.zoneLowMin != nil || $0.zoneHighMin != nil }
        if zoneRows.count >= 7 {
            v[.zoneLow] = zoneRows.reduce(0) { $0 + ($1.zoneLowMin ?? 0) } / Double(zoneRows.count) * 7
            v[.zoneHigh] = zoneRows.reduce(0) { $0 + ($1.zoneHighMin ?? 0) } / Double(zoneRows.count) * 7
        }
        let strengthRows = rows.compactMap(\.strengthMin)
        if strengthRows.count >= 7 { v[.strength] = strengthRows.reduce(0, +) / Double(strengthRows.count) * 7 }
        v[.steps] = mean(rows.compactMap(\.steps))
        v[.restingHR] = mean(rows.compactMap(\.restingHR))
        if let e = vo2 { v[.vo2max] = e.value }
        if let l = p.leanMassPct { v[.leanMass] = l }
        let withData = Set(rows.filter { $0.sleepHours != nil || $0.restingHR != nil || $0.steps != nil || $0.zoneLowMin != nil }.map { calendar.startOfDay(for: $0.day) })
        return HealthspanAverages(values: v, vo2FromFormulaOnly: vo2.map { $0.uth == nil && !$0.calibrated } ?? true, days: withData.count)
    }

    /// Sleep consistency from bed and wake times alone (no naps), averaged: for rows that carry none.
    public static func regularity(_ rows: [HealthspanDay]) -> Double? {
        let sleeps = rows.compactMap { r in r.sleepOnset.flatMap { o in r.wake.map { (from: o, to: $0) } } }.sorted { $0.to < $1.to }
        guard sleeps.count >= 5 else { return nil }
        let each = sleeps.indices.compactMap { i in SleepConsistency.percent(sleeps: Array(sleeps[max(0, i - 6)...i]), wake: sleeps[i].to) }
        return each.count >= 4 ? each.reduce(0, +) / Double(each.count) : nil
    }

    /// Full result: 6-month Wateen Age plus Pace of Aging once the last 30 days hold `minDays`.
    public static func compute(days: [HealthspanDay], profile: HealthspanProfile, asOf: Date,
                               refs: [VO2Reference] = [], calendar: Calendar = .current) -> (age: WateenAgeResult?, vo2: VO2Estimate?) {
        let p = profile.on(asOf)
        let vo2 = VO2Max.estimate(profile: p, days: days, asOf: asOf, refs: refs, calendar: calendar)
        let long = averages(days, asOf: asOf, window: 180, profile: p, vo2: vo2, calendar: calendar)
        guard long.days >= minDays, var res = score(long, profile: p, vo2Error: vo2?.error ?? 5) else { return (nil, vo2) }
        let short = averages(days, asOf: asOf, window: 30, profile: p, vo2: vo2, calendar: calendar)
        if short.days >= minDays, let s = score(short, profile: p, vo2Error: vo2?.error ?? 5) {
            res.pace = min(3, max(-1, 1 + (s.gap - res.gap) / 0.5))
        }
        return (res, vo2)
    }
}
