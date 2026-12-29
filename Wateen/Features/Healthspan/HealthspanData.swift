import Foundation
import SwiftUI
import WateenCore

// MARK: - Wateen Age data
//
// Builds one HealthspanDay per calendar day from everything Wateen has, best
// source first: the band (nights, daily steps, heart-rate zones worked out
// from stored heart rate), then a Whoop export, then an Apple Health export.
// Zone minutes for finished days are cached in the band folder, so the
// heavy pass over stored heart rate runs once per day.

enum HealthspanKey {
    static let leanMassPct = "profile.leanMassPct"
    static let vo2Refs = "vo2.references"
}

enum HealthspanSettings {
    static var refs: [VO2Reference] {
        get { SafeDefaults.list(of: VO2Reference.self, forKey: HealthspanKey.vo2Refs) }
        set { UserDefaults.standard.set(try? JSONEncoder().encode(newValue), forKey: HealthspanKey.vo2Refs) }
    }

    static var profile: HealthspanProfile {
        let d = UserDefaults.standard
        let female = (d.string(forKey: SettingsKey.sex) ?? "") == Sex.woman.rawValue
        let w = d.double(forKey: SettingsKey.weightKg), h = d.double(forKey: SettingsKey.heightCm), lean = d.double(forKey: HealthspanKey.leanMassPct)
        return HealthspanProfile(age: SettingsKey.age, sex: female ? .female : .male,
                                 heightCm: h > 0 ? h : (female ? 162 : 175), weightKg: w > 0 ? w : (female ? 62 : 75),
                                 leanMassPct: lean > 0 ? lean : nil, birth: SettingsKey.birth)
    }
}

/// VO₂ max estimates, one per day (the latest of the day wins), for the Trend view.
enum VO2History {
    private static let key = "vo2.history"
    private static let keepDays = 400

    private static var dayFormat: DateFormatter {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX"); f.calendar = Calendar(identifier: .gregorian); f.dateFormat = "yyyy-MM-dd"
        return f
    }

    static func record(_ value: Double, on day: Date = .now) {
        guard value.isFinite, value > 0 else { return }
        var all = (UserDefaults.standard.dictionary(forKey: key) as? [String: Double]) ?? [:]
        let f = dayFormat
        all[f.string(from: day)] = (value * 10).rounded() / 10
        if all.count > keepDays {
            for k in all.keys.sorted().prefix(all.count - keepDays) { all[k] = nil }
        }
        UserDefaults.standard.set(all, forKey: key)
    }

    /// Every kept day, oldest first, at the start of that day in the app's calendar.
    static func all() -> [(day: Date, value: Double)] {
        let all = (UserDefaults.standard.dictionary(forKey: key) as? [String: Double]) ?? [:]
        let f = dayFormat
        return all.compactMap { k, v in f.date(from: k).map { (day: Fmt.calendar.startOfDay(for: $0), value: v) } }
        .sorted { $0.day < $1.day }
    }
}

// WHOOP's list of what counts as strength activity (white paper, table 1), its Strength Trainer and other names for the same.
private let strengthWords = ["weightlifting", "powerlifting", "strength", "functional", "crossfit", "calisthenics",
                             "resistance", "gym", "olympic", "kettlebell", "bodybuilding",
                             "barre", "pilates", "yoga", "barry", "f45", "box fitness", "hiit", "baby wearing", "toddler wearing", "babywearing", "ruck", "solidcore",
                             "رفع", "قوة", "حديد", "مقاومة", "جيم", "يوغا", "بيلاتس"]
private let strengthTypes: Set<String> = ["gym", "powerlifting", "functional", "crossfit", "calisthenics", "core", "pilates", "yoga", "hiit"]

/// `type`: Wateen's own activity type, so a renamed session still counts.
func isStrength(_ name: String, type: String? = nil) -> Bool {
    if let type, strengthTypes.contains(type) { return true }
    let n = name.lowercased()
    return strengthWords.contains { n.contains($0) }
}

/// Wateen Age as it stood at the end of one week. It shows for the week after.
struct AgeWeek: Identifiable, Sendable {
    let end: Date
    let age: WateenAgeResult
    /// The last 30 days' averages at that point, and the six months'.
    let recent: HealthspanAverages
    let average: HealthspanAverages
    var id: Date { end }
    /// The Sunday it shows from.
    var shownFrom: Date { WateenAge.lastUpdate(end.addingTimeInterval(1), calendar: Fmt.calendar).addingTimeInterval(1) }
}

@MainActor
final class HealthspanModel: ObservableObject {
    static let shared = HealthspanModel()

    @Published private(set) var age: WateenAgeResult?
    @Published private(set) var vo2: VO2Estimate?
    @Published private(set) var averages: HealthspanAverages?
    @Published private(set) var days: [HealthspanDay] = []
    /// This week and the ones before it, newest first: the same sum as `age`, worked out as
    /// it stood on the last day of each week. Nothing extra is stored.
    @Published private(set) var weeks: [AgeWeek] = []
    @Published private(set) var loading = false
    private var lastRun: Date?

    /// As of the day the shown age stands for.
    var profile: HealthspanProfile { HealthspanSettings.profile.on(weeks.first?.end ?? .now) }

    /// Days of data so far (for "unlocks in N days").
    var dataDays: Int { averages?.days ?? 0 }

    /// Worked out once a week, on Sunday, as WHOOP Age is: this week and up to eight before it, stopping
    /// where there wasn't enough data yet. An age that has only just unlocked doesn't wait for Sunday.
    nonisolated private static func weeks(_ d: [HealthspanDay], profile p: HealthspanProfile, refs: [VO2Reference], now: Date = .now) -> [AgeWeek] {
        func at(_ end: Date, _ refs: [VO2Reference]) -> AgeWeek? {
            let r = WateenAge.compute(days: d, profile: p, asOf: end, refs: refs, calendar: Fmt.calendar)
            func mean(_ window: Int) -> HealthspanAverages { WateenAge.averages(d, asOf: end, window: window, profile: p, vo2: r.vo2, calendar: Fmt.calendar) }
            return r.age.map { AgeWeek(end: end, age: $0, recent: mean(30), average: mean(180)) }
        }
        let sunday = WateenAge.lastUpdate(now, calendar: Fmt.calendar)
        // A number typed in this week counts straight away.
        let held = refs.map { r -> VO2Reference in var r = r; r.date = min(r.date, sunday); return r }
        guard let first = at(sunday, held) ?? at(now, refs) else { return [] }
        var weeks = [first]
        for back in 1...8 {
            guard let end = Fmt.calendar.date(byAdding: .day, value: -7 * back, to: sunday), let w = at(end, refs.filter { $0.date <= end }) else { break }
            weeks.append(w)
        }
        return weeks
    }

    #if DEBUG
    /// Six months of made-up days, slowly getting worse, for the screenshot check.
    func showSample() {
        let today = Fmt.calendar.startOfDay(for: .now)
        let d = (0..<180).map { back -> HealthspanDay in
            let worse = 1 - Double(back) / 180, turn = sin(Double(back) * 1.7)
            return HealthspanDay(day: Fmt.calendar.date(byAdding: .day, value: -back, to: today)!, sleepHours: 7.4 - 1.5 * worse + 0.5 * turn, whoopConsistency: 78 - 18 * worse,
                                 restingHR: 56 + 6 * worse, steps: 9000 - 4500 * worse + 900 * turn, zoneLowMin: 22 - 14 * worse, zoneHighMin: 3 - 2 * worse, strengthMin: 2)
        }
        let p = HealthspanSettings.profile, r = WateenAge.compute(days: d, profile: p, asOf: .now, refs: [], calendar: Fmt.calendar)
        weeks = Self.weeks(d, profile: p, refs: [])
        days = d; age = weeks.first?.age; vo2 = r.vo2
        averages = weeks.first?.average ?? WateenAge.averages(d, asOf: .now, window: 180, profile: p, vo2: r.vo2, calendar: Fmt.calendar)
        lastRun = .now
    }
    #endif

    func refresh(force: Bool = false) async {
        if !force, let l = lastRun, Date.now.timeIntervalSince(l) < 600 { return }
        loading = true
        let p = HealthspanSettings.profile, refs = HealthspanSettings.refs
        let out = await Task.detached(priority: .utility) { () -> ([HealthspanDay], VO2Estimate?, HealthspanAverages, [AgeWeek]) in
            let d = HealthspanBuilder.build(profile: p)
            let vo2 = WateenAge.compute(days: d, profile: p, asOf: .now, refs: refs, calendar: Fmt.calendar).vo2
            let weeks = Self.weeks(d, profile: p, refs: refs)
            return (d, vo2, weeks.first?.average ?? WateenAge.averages(d, asOf: .now, window: 180, profile: p, vo2: vo2, calendar: Fmt.calendar), weeks)
        }.value
        days = out.0; vo2 = out.1; averages = out.2; weeks = out.3; age = weeks.first?.age
        // Keep today's estimate so VO₂ max has a trend (demo numbers aren't kept).
        if let v = out.1?.value, !DemoMode.isOn { VO2History.record(v) }
        loading = false; lastRun = .now
    }
}

enum HealthspanBuilder {
    /// `stamp`: the records it was worked out from. It was missing until 28 Dec 2026, so a day saved
    /// before all of it had arrived stayed short.
    private struct ZoneDay: Codable { var low: Double; var high: Double; var maxHR: Double?; var stamp: String? }

    private static var cacheURL: URL { BandStore.shared.folder.appendingPathComponent("healthspan-zones.json") }

    static func build(profile p: HealthspanProfile, now: Date = .now) -> [HealthspanDay] {
        let cal = Fmt.calendar
        let store = BandStore.shared
        let start = cal.date(byAdding: .day, value: -181, to: cal.startOfDay(for: now))!
        var map: [Date: HealthspanDay] = [:]
        func add(_ d: HealthspanDay) {
            let k = cal.startOfDay(for: d.day)
            var row = d; row.day = k
            map[k] = map[k].map { $0.merged(with: row) } ?? row
        }

        // 1. Band: nights, daily steps, zones from stored heart rate.
        let saved = store.nights().sorted { $0.outOfBed < $1.outOfBed }
        let nights = saved.filter { $0.outOfBed >= start }
        for n in nights {
            let earlier = Array(saved.filter { $0.outOfBed <= n.inBed }.suffix(8))
            add(HealthspanDay(day: n.outOfBed, sleepHours: n.asleepMinutes / 60, sleepOnset: n.fellAsleep, wake: n.outOfBed,
                              consistency: SleepConsistency.percent(of: n, previous: earlier, naps: NightNeed.recentNaps(before: n, nights: saved, store: store)),
                              restingHR: n.restingHR))
        }
        for d in store.days() where d.day >= start {
            add(HealthspanDay(day: d.day, steps: d.steps.map(Double.init)))
        }
        // Zone minutes keep the deep-sleep floor the zones were built on (SleepNight.effortHR).
        let rhrByDay = Dictionary(nights.compactMap { n in n.effortRestHR.map { (cal.startOfDay(for: n.outOfBed), $0) } }, uniquingKeysWith: { a, _ in a })
        for (day, z) in zoneDays(from: start, now: now, rhr: rhrByDay, profile: p) {
            // Minutes saved before the rule covered the whole day: not used, only that day's highest heart rate.
            let counted = z.stamp?.hasPrefix(zoneRule) ?? false
            add(HealthspanDay(day: day, zoneLowMin: counted ? z.low : nil, zoneHighMin: counted ? z.high : nil, maxHR: z.maxHR))
        }

        // Strength: Wateen's own logged activities.
        let manual = ActivityStore.manual
        var strengthByDay: [Date: Double] = [:]
        for m in manual where isStrength(m.name, type: m.type) { strengthByDay[cal.startOfDay(for: m.start), default: 0] += m.minutes }

        // 2. Whoop export.
        if let w = store.savedImport() {
            var zones: [Date: (Double, Double, Double?)] = [:]
            for wo in w.workouts {
                let k = cal.startOfDay(for: wo.start)
                let z = wo.zoneMinutes ?? []
                let low = z.prefix(3).reduce(0, +), high = z.dropFirst(3).reduce(0, +)
                let prev = zones[k] ?? (0, 0, nil)
                zones[k] = (prev.0 + low, prev.1 + high, [prev.2, wo.maxHR].compactMap { $0 }.max())
                if isStrength(wo.name) { strengthByDay[k, default: 0] += wo.durationMin ?? 0 }
            }
            for d in w.days where d.cycleStart >= start {
                let k = cal.startOfDay(for: d.wakeOnset ?? d.cycleStart)
                let z = zones[cal.startOfDay(for: d.cycleStart)] ?? (0, 0, nil)
                add(HealthspanDay(day: k, sleepHours: d.asleepMin.map { $0 / 60 }, sleepOnset: d.sleepOnset, wake: d.wakeOnset,
                                  whoopConsistency: d.sleepConsistency, restingHR: d.restingHR,
                                  zoneLowMin: z.0, zoneHighMin: z.1, maxHR: [d.maxHR, z.2].compactMap { $0 }.max()))
            }
        }

        // 3. Apple Health export.
        if let a = store.savedAppleImport() {
            for d in a.days where d.day >= start { add(HealthspanDay(day: d.day, restingHR: d.restingHR, steps: d.steps)) }
        }

        // A recorded day without any strength training counts as 0, as WHOOP has it.
        for k in map.keys { map[k]?.strengthMin = strengthByDay[k] ?? 0 }
        return map.values.sorted { $0.day < $1.day }
    }

    /// Opens the stamp of minutes counted in activities only (29 Dec 2026).
    private static let zoneRule = "activity"

    /// Minutes in zones 1-3 and 4-5 per day during activities, as WHOOP Age counts them: found by Wateen
    /// or added by hand. From stored band heart rate (finished days are cached).
    private static func zoneDays(from start: Date, now: Date, rhr: [Date: Double], profile p: HealthspanProfile) -> [Date: ZoneDay] {
        let cal = Fmt.calendar
        var cache = (try? Data(contentsOf: cacheURL)).flatMap { try? JSONDecoder().decode([String: ZoneDay].self, from: $0) } ?? [:]
        let key = { (d: Date) in String(Int(d.timeIntervalSince1970)) }
        let today = cal.startOfDay(for: now)
        let manual = ActivityStore.manual
        var out: [Date: ZoneDay] = [:]
        var day = start, changed = false
        let fallbackRHR = rhr.values.sorted().dropFirst(rhr.count / 2).first ?? 60
        while day <= today {
            let next = cal.date(byAdding: .day, value: 1, to: day)!
            let logged = manual.filter { $0.start >= day && $0.start < next }.map { $0.start...$0.start.addingTimeInterval(max(0, $0.minutes) * 60) }
            let stamp = zoneRule + BandStore.shared.recordsStamp(from: day, to: next.addingTimeInterval(-1))
                + logged.map { "|\(Int($0.lowerBound.timeIntervalSince1970))-\(Int($0.upperBound.timeIntervalSince1970))" }.joined()
            if let c = cache[key(day)], day < today, c.stamp == stamp {
                out[day] = c
            } else {
                let recs = BandStore.shared.records(from: day, to: next).filter { $0.bpm != nil }.sorted { $0.time < $1.time }
                if recs.count >= 600 {
                    let zones = ZoneSettings.zones(restingHR: rhr[day] ?? fallbackRHR, age: p.age)
                    let active = WorkoutDetector.detect(Epoch.build(from: recs), restingHR: zones.restingHR, age: p.age, female: p.sex == .female, zones: zones)
                        .map { $0.start...$0.end } + logged
                    var low = 0.0, high = 0.0
                    for (a, b) in zip(recs, recs.dropFirst()) {
                        let dt = min(10, b.time.timeIntervalSince(a.time))
                        guard dt > 0, active.contains(where: { $0.contains(a.time) }), let z = zones.zone(for: Double(a.bpm!)) else { continue }
                        if z <= 2 { low += dt } else { high += dt }
                    }
                    // Highest heart rate held for 5 samples (one-off spikes ignored).
                    let bpms = recs.map { Double($0.bpm!) }
                    let top = bpms.count >= 5 ? (0...(bpms.count - 5)).map { bpms[$0..<$0 + 5].min()! }.max() : nil
                    let z = ZoneDay(low: low / 60, high: high / 60, maxHR: top, stamp: stamp)
                    out[day] = z
                    if day < today { cache[key(day)] = z; changed = true }
                } else if let c = cache[key(day)], day < today {
                    // Its records are gone (a backup without them): the saved minutes stay.
                    out[day] = c
                }
            }
            day = next
        }
        if changed, let data = try? JSONEncoder().encode(cache) { try? data.write(to: cacheURL, options: .atomic) }
        return out
    }
}
