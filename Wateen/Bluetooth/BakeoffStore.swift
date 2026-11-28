import Foundation
import WateenCore

/// Reference numbers (Whoop's), the versions in use, and the scoreboard run
/// over every recorded night in the band store.
enum BakeoffStore {
    private static let d = UserDefaults.standard
    private static var folder: URL { BandStore.shared.folder }
    /// Demo mode keeps its own picks, so it never changes the real ones.
    private static var prefix: String { DemoMode.isOn ? "demo.bakeoff." : "bakeoff." }
    private static var screenshotsURL: URL { folder.appendingPathComponent("reference-stages.json") }

    // MARK: Versions in use

    /// Manual picks per metric; "auto" or missing means the scoreboard decides.
    static func manual(_ m: BakeoffMetric) -> String? {
        let v = d.string(forKey: prefix + "manual." + m.rawValue)
        return v == "auto" ? nil : v
    }
    static func setManual(_ id: String?, for m: BakeoffMetric) {
        d.set(id ?? "auto", forKey: prefix + "manual." + m.rawValue)
    }

    /// What the live analytics use. Written after each scoreboard run.
    static var choice: BakeoffChoice {
        get { d.data(forKey: prefix + "choice").flatMap { try? JSONDecoder().decode(BakeoffChoice.self, from: $0) } ?? BakeoffChoice() }
        set { d.set(try? JSONEncoder().encode(newValue), forKey: prefix + "choice") }
    }

    // MARK: Screenshot stages

    static func screenshots() -> [ReferenceStages] {
        (try? Data(contentsOf: screenshotsURL)).flatMap { try? JSONDecoder().decode([ReferenceStages].self, from: $0) } ?? []
    }

    static func save(_ r: ReferenceStages) {
        var all = screenshots().filter { !Calendar.current.isDate($0.wakeDay, inSameDayAs: r.wakeDay) }
        all.append(r)
        all.sort { $0.wakeDay < $1.wakeDay }
        if let data = try? JSONEncoder().encode(all) { try? data.write(to: screenshotsURL, options: .atomic) }
    }

    static func remove(_ day: Date) {
        let all = screenshots().filter { !Calendar.current.isDate($0.wakeDay, inSameDayAs: day) }
        if let data = try? JSONEncoder().encode(all) { try? data.write(to: screenshotsURL, options: .atomic) }
    }

    // MARK: References and replay

    static func references() -> [Date: ReferenceDay] {
        let store = BandStore.shared
        let shots = screenshots().map { s in
            ReferenceDay(wakeDay: s.wakeDay, values: [.sleepTime: s.asleepMinutes], stages: s, sources: ["screenshot"])
        }
        let whoop = store.savedImport().map { ReferenceDay.from(whoop: $0) } ?? []
        let apple = store.savedAppleImport()?.whoopReference ?? []
        // Screenshots first: the person checked them.
        return ReferenceDay.merge([shots, whoop, apple])
    }

    /// Recorded nights in the store, from the earliest record to today.
    static func recordedNights(days: Int = 60) -> [BakeoffNight] {
        let store = BandStore.shared
        let cal = Calendar.current
        let today = cal.startOfDay(for: .now)
        var out: [BakeoffNight] = []
        for i in (0..<days).reversed() {
            guard let day = cal.date(byAdding: .day, value: -i, to: today) else { continue }
            let from = day.addingTimeInterval(-6 * 3600), to = day.addingTimeInterval(14 * 3600)
            let window = Epoch.build(from: store.records(from: from, to: to))
            guard window.count >= 360 else { continue }
            let dayEpochs = Epoch.build(from: store.records(from: day, to: day.addingTimeInterval(86400)))
            out.append(BakeoffNight(wakeDay: day, sleepWindow: window, dayEpochs: dayEpochs))
        }
        return out
    }

    /// Runs the whole bake-off and updates the versions in use.
    static func run() -> [MetricBoard] {
        let profile = BakeoffProfile(age: SettingsKey.age,
                                     female: (d.string(forKey: SettingsKey.sex) ?? "") == Sex.woman.rawValue,
                                     weightKg: d.object(forKey: SettingsKey.weightKg) as? Double,
                                     heightCm: d.object(forKey: SettingsKey.heightCm) as? Double)
        let need = d.object(forKey: SettingsKey.sleepNeed) as? Double ?? 8
        let boards = Bakeoff.run(nights: recordedNights(), references: references(), profile: profile, needHours: need)
        var ids: [BakeoffMetric: String] = [:]
        var cal: [BakeoffMetric: [Double]] = [:]
        for b in boards {
            let id = b.inUse(manual: manual(b.metric))?.id
            ids[b.metric] = id
            if let id, let c = b.calibration[id] { cal[b.metric] = c }
        }
        // Sleep time and stages come from one detector: stages lead when scored.
        if let st = boards.first(where: { $0.metric == .stages }), st.winner != nil || manual(.stages) != nil {
            ids[.sleepTime] = st.inUse(manual: manual(.stages))?.id
        }
        choice = BakeoffChoice(ids: ids, cal: cal)
        return boards
    }
}
