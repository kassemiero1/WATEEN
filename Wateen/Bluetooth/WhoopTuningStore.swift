import Foundation
import WateenCore

/// Wateen's numbers tuned to the person's own Whoop export (see WhoopTuning in
/// WateenCore; approved by Mazen, 13 Dec 2026). Tuned again after every import,
/// then every saved band day is worked out again with the new numbers.
/// Demo mode always uses the standard numbers.
enum WhoopTuningStore {
    /// Bump when the fitting changes, so every phone tunes again.
    /// 4 (14 Dec 2026): breathing offset fitted; day strain back to Wateen's own, so saved days are worked out again.
    /// 5 (19 Dec 2026): strain leaves out minutes under 25 % of reserve and its standard curve is
    /// 3.1 ln(1 + TRIMP / 3), so the strain fit runs again and saved days are worked out again.
    /// 6 (20 Dec 2026): recovery on an S-curve, sleep need without the floor an hour under the
    /// baseline and with 0.8 of each shortfall as debt, every nap counted: tuned and worked out again.
    /// 7 (21 Dec 2026): breathing the steadier way on Whoop's scale (saved nights redone, so the
    /// breathing offset is fitted again) and the sleep score's S-curve: tuned and worked out again.
    /// 8: a long sleep close to a longer one counts as a nap (MainSleep), and naps need 45
    /// minutes and the band's movement: sleep need changes, so days are worked out again.
    /// 9 (23 Dec 2026): sleep need counts WHOOP's own naps and strain from before the band was
    /// worn: days are worked out again.
    /// 10 (27 Dec 2026): strain from the usual resting HR on a new curve, WHOOP's sleep debt and
    /// strain part, the baseline need from the last 5 nights, naps by their minutes asleep, and
    /// nights cut in two joined: tuned and worked out again.
    /// 11 (27 Dec 2026): sleep consistency as WHOOP counts it, a normal day's recovery fitted too,
    /// debt and naps carried up to 36 hours, and calories on WHOOP's scale: tuned and worked out again.
    /// 12 (31 Dec 2026): recovery uses the sleep score without its consistency part, and the calm
    /// part's resting HR: tuned and worked out again.
    static let method = 12
    /// Raised when saved days need working out again without a new fit.
    /// 1 (29 Dec 2026): sleep that ran through hours without records is whole again (SleepAnalyzer.throughHole).
    /// 12.1 (2 Jan 2027): finished days with 10 % or more of their records missing (HoleFill).
    static let days = "\(method).1"
    private static let key = "calibration.v2"
    private static let importSeenKey = "calibration.v2.import"
    private static let daysKey = "calibration.v2.days"
    /// The sleep need setting before the first tuning set it.
    static let sleepNeedBeforeKey = "calibration.sleepNeedBefore"

    /// The saved calibration, or the standard one (cheap: call at launch and when demo mode changes).
    static func activate() {
        guard !DemoMode.isOn, let d = UserDefaults.standard.data(forKey: key),
              let c = try? JSONDecoder().decode(WhoopTuning.self, from: d) else { WhoopTuning.current = .standard; return }
        WhoopTuning.current = c
    }

    /// Off the main thread: tunes when there's an import it hasn't tuned to yet, then
    /// works saved days out again when the numbers changed. True when anything changed.
    @discardableResult
    static func update(age: Int, female: Bool) -> Bool {
        guard !DemoMode.isOn else { WhoopTuning.current = .standard; return false }
        activate()
        var changed = false
        let d = UserDefaults.standard
        if let imp = BandStore.shared.savedImport() {
            let seen = "\(method)|\(d.double(forKey: BandStore.importStampKey))"
            if d.string(forKey: importSeenKey) != seen {
                var c = WhoopTuningFit.fit(days: imp.days, naps: imp.naps ?? [], strain: strainPoints(imp, age: age, female: female))
                c.fittedAt = .now
                let pairs = breathingPairs(imp)
                c.breathingFit = WhoopTuningFit.breathingOffset(band: pairs.map(\.band), whoop: pairs.map(\.whoop))
                c.breathingPairs = c.breathingFit == nil ? nil : pairs.count
                if let data = try? JSONEncoder().encode(c) { d.set(data, forKey: key) }
                WhoopTuning.current = c
                // The baseline sleep need is Whoop's for this person, as Whoop sets its own.
                // The value it replaces is kept.
                if let base = c.sleepBaseHours, c.needPoints >= 3 {
                    if d.object(forKey: sleepNeedBeforeKey) == nil {
                        d.set(d.object(forKey: SettingsKey.sleepNeed) as? Double ?? 8, forKey: sleepNeedBeforeKey)
                    }
                    d.set(base, forKey: SettingsKey.sleepNeed)
                }
                d.set(seen, forKey: importSeenKey)
                changed = true
            }
        }
        if recalculateDays() > 0 { changed = true }
        return changed
    }

    /// Saved band days worked out again with the current numbers (once per change of
    /// numbers), oldest first so each night's need sees the day before's new strain.
    /// Strain, recovery and calories change; steps, imported days and days without
    /// band records stay as they were. Returns how many days changed.
    @discardableResult
    static func recalculateDays() -> Int {
        let d = UserDefaults.standard
        let stamp = "\(days)|" + WhoopTuning.current.fingerprint
        guard d.string(forKey: daysKey) != stamp else { return 0 }
        let store = BandStore.shared
        let cal = Fmt.calendar
        let today = cal.startOfDay(for: .now)
        // The days as they were are kept once, aside.
        guard store.keepDaysBeforeUpdate() else { return 0 }
        // Nights cut in two by a short wake-up, whole again from their records (SleepAnalyzer.firstSleep).
        for n in store.nights() where !n.isImported {
            let records = store.records(from: n.inBed.addingTimeInterval(-5 * 3600), to: n.outOfBed.addingTimeInterval(1800))
            if let whole = SleepAnalyzer.rejoined(n, epochs: Epoch.build(from: records)) { store.upsert(whole); continue }
            // ... and nights cut off by hours the app has no records for.
            let around = store.records(from: n.inBed.addingTimeInterval(-7 * 3600), to: n.outOfBed.addingTimeInterval(7 * 3600))
            let epochs = Epoch.build(from: around)
            // ... and resting HR from the calm part of the sleep, before the days that use it.
            if let whole = SleepAnalyzer.throughHole(n, epochs: epochs) ?? SleepAnalyzer.calmResting(of: n, epochs: epochs) { store.upsert(whole) }
        }
        var changed = 0
        for saved in store.days().sorted(by: { $0.day < $1.day }) where saved.source == nil && saved.day < today {
            guard let past = DayHistory.load(label: saved.day), past.measured else { continue }
            var day = saved
            day.strain = past.strain?.strain ?? saved.strain
            day.recovery = past.recovery?.score ?? saved.recovery
            if saved.kcal != nil { day.kcal = past.kcal ?? saved.kcal }
            if day != saved {
                store.upsert(day: day)
                changed += 1
            }
        }
        d.set(stamp, forKey: daysKey)
        return changed
    }

    // MARK: Finished days

    private static let marksKey = "days.finished.v1"

    /// Finished days the band has sent more of since they were saved, worked out again (see SavedDays).
    /// A few in one pass; the next refresh carries on. The days as they were are kept once, aside.
    @discardableResult
    static func finishDays(before today: Date, now: Date) -> Int {
        guard !DemoMode.isOn else { return 0 }
        let store = BandStore.shared, cal = Fmt.calendar, d = UserDefaults.standard
        let nights = store.nights().sorted { $0.outOfBed < $1.outOfBed }
        let midnight = cal.startOfDay(for: now)
        var marks = d.data(forKey: marksKey).flatMap { try? JSONDecoder().decode([Date: SavedDays.Mark].self, from: $0) } ?? [:]
        let due = SavedDays.due(store.days(), before: today, marks: marks, now: now) { saved in
            guard let s = TrackingDay.span(label: saved.day, nights: nights, calendar: cal, now: now) else { return nil }
            let end = s.until(now)
            return ("\(store.recordsStamp(from: s.start, to: end))|\(Int(s.start.timeIntervalSince1970))|\(Int(end.timeIntervalSince1970))", end >= midnight)
        }
        guard !due.isEmpty, store.keepDaysBeforeUpdate() else { return 0 }
        var changed = 0
        for (saved, stamp) in due {
            if let past = DayHistory.load(label: saved.day, now: now), past.measured {
                let day = SavedDays.finished(saved, strain: past.strain?.strain, recovery: past.recovery?.score, steps: past.steps, kcal: past.kcal)
                if day != saved {
                    store.upsert(day: day)
                    // Not saved (no space, say): tried again next time.
                    guard store.days().contains(day) else { continue }
                    changed += 1
                }
            }
            marks[saved.day] = SavedDays.Mark(stamp: stamp, at: now)
        }
        if marks.count > 400 { marks = Dictionary(uniqueKeysWithValues: marks.sorted { $0.key > $1.key }.prefix(400).map { ($0.key, $0.value) }) }
        if let data = try? JSONEncoder().encode(marks) { d.set(data, forKey: marksKey) }
        return changed
    }

    /// The band's breathing rate next to Whoop's for the same night (woke within an hour
    /// of each other), last 90 days.
    static func breathingPairs(_ imp: WhoopImport) -> [(band: Double, whoop: Double)] {
        let recent = Date.now.addingTimeInterval(-90 * 86400)
        return BandStore.shared.nights().compactMap { n in
            guard !n.isImported, n.outOfBed > recent, let band = n.respiratoryRate,
                  let whoop = imp.days.first(where: { d in d.wakeOnset.map { abs($0.timeIntervalSince(n.outOfBed)) < 3600 } ?? false })?.respiratoryRate
            else { return nil }
            return (band, whoop)
        }
    }

    /// Whoop's day strain (each full cycle) and activity strain next to the band's load
    /// for the same hours, where the band recorded at least 80 % of them (last 90 days).
    static func strainPoints(_ imp: WhoopImport, age: Int, female: Bool) -> [WhoopTuningFit.StrainPoint] {
        let store = BandStore.shared
        let nights = store.nights().filter { !$0.isImported }.sorted { $0.outOfBed < $1.outOfBed }
        let all = store.nights()
        let baseline = Baseline(history: all)
        let recent = Date.now.addingTimeInterval(-90 * 86400)

        func load(_ from: Date, _ to: Date) -> Double? {
            guard to > from else { return nil }
            let epochs = Epoch.build(from: store.records(from: from, to: to)).filter { $0.start >= from && $0.start < to }
            let beats = epochs.filter { $0.bpm != nil }.count
            guard Double(beats) >= 0.8 * to.timeIntervalSince(from) / Epoch.length else { return nil }
            // Rest as the app uses for strain: the usual before the night that ended in, or just before, these hours.
            let night = nights.last { $0.outOfBed <= to && to.timeIntervalSince($0.outOfBed) < 30 * 3600 }
            let rest = night.flatMap { n in Baseline(history: all.filter { $0.outOfBed < n.outOfBed }).effortRestingHR }
                ?? night?.effortRestHR ?? baseline.effortRestingHR ?? 60
            let zones = ZoneSettings.zones(restingHR: (baseline.effortRestingHR ?? rest).rounded(), age: age)
            return StrainScore(epochs: epochs, restingHR: rest, age: age, female: female, zones: zones).load
        }

        var out: [WhoopTuningFit.StrainPoint] = []
        let days = imp.days.sorted { $0.cycleStart < $1.cycleStart }
        for (i, day) in days.enumerated() where day.cycleStart > recent && i + 1 < days.count {
            // A cycle runs to the next one's start; the last one may still be open.
            let end = days[i + 1].cycleStart
            guard let s = day.strain, end.timeIntervalSince(day.cycleStart) < 36 * 3600, let l = load(day.cycleStart, end) else { continue }
            out.append(.init(load: l, whoop: s))
        }
        for w in imp.workouts where w.start > recent {
            guard let s = w.strain, let end = w.end, let l = load(w.start, end) else { continue }
            out.append(.init(load: l, whoop: s))
        }
        return out
    }
}
