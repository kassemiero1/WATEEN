import Foundation
import WateenCore

/// Builds the facts Coach is allowed to talk about: profile, goals and the
/// last 7 days of logs, computed on the phone. Sent as the system prompt.
enum CoachContext {
    static func systemPrompt(entries: [IntakeEntry], now: Date = .now) -> String {
        let d = UserDefaults.standard
        let cal = Calendar.current
        let sex = Sex(rawValue: d.string(forKey: SettingsKey.sex) ?? "") ?? .unset
        let height = d.object(forKey: SettingsKey.heightCm) as? Double ?? 175
        let weight = d.object(forKey: SettingsKey.weightKg) as? Double ?? 75
        let kcalGoal = d.object(forKey: SettingsKey.kcalGoal) as? Double ?? 2300
        let proteinGoal = d.object(forKey: SettingsKey.proteinGoal) as? Double ?? 140
        let waterGoal = d.object(forKey: SettingsKey.waterGoal) as? Double ?? 2500
        let halfLife = d.object(forKey: SettingsKey.caffeineHalfLife) as? Double ?? 5

        var lines: [String] = []
        lines.append("Profile: \(sex == .unset ? "sex not set" : sex.rawValue), age \(SettingsKey.age), \(Int(height)) cm, \(Int(weight)) kg. Lives in Saudi Arabia. Time zone \(TimeZone.current.identifier).")
        lines.append("Daily goals: \(Int(kcalGoal)) kcal, \(Int(proteinGoal)) g protein, \(Hydration.format(waterGoal)) water.")
        lines.append("Now: \(now.formatted(.dateTime.weekday(.wide).day().month(.wide).hour().minute())).")

        for offset in (0..<7).reversed() {
            guard let day = cal.date(byAdding: .day, value: -offset, to: cal.startOfDay(for: now)),
                  let next = cal.date(byAdding: .day, value: 1, to: day) else { continue }
            let list = entries.filter { $0.date >= day && $0.date < next }
            let meals = list.filter { $0.kind == .meal }
            let kcal = meals.reduce(0) { $0 + $1.amount }
            let protein = meals.reduce(0) { $0 + ($1.protein ?? 0) }
            let water = list.filter { $0.kind == .water }.reduce(0) { $0 + $1.amount }
            let caffeine = list.filter { $0.kind == .caffeine }
            let caffeineMG = caffeine.reduce(0) { $0 + $1.amount }
            let lastCaffeine = caffeine.map(\.date).max().map { " (last at \($0.formatted(date: .omitted, time: .shortened)))" } ?? ""
            var line = "\(day.formatted(.dateTime.weekday(.abbreviated).day().month())): "
            line += list.isEmpty ? "nothing logged" : "\(Int(kcal)) kcal, \(Int(protein)) g protein, \(Int(water)) ml water, \(Int(caffeineMG)) mg caffeine\(lastCaffeine)"
            if offset == 0 && !meals.isEmpty {
                line += ". Meals today: " + meals.map { "\($0.label) \(Int($0.amount)) kcal at \($0.date.formatted(date: .omitted, time: .shortened))" }.joined(separator: "; ")
            }
            lines.append(line)
        }

        let recent = entries.filter { $0.date > now.addingTimeInterval(-36 * 3600) }
        let active = CaffeineModel(halfLifeHours: halfLife).amount(at: now, doses: recent.caffeineDoses)
        lines.append("Estimated caffeine active now: \(Int(active)) mg (half-life \(halfLife) h, a model estimate).")

        if sex == .woman && d.bool(forKey: SettingsKey.featureCycle) {
            let model = CycleModel(periodStarts: CycleStore.decode(d.string(forKey: SettingsKey.cycleStarts) ?? ""))
            if let day = model.day(on: now), let phase = model.phase(on: now) {
                lines.append("Cycle: day \(day), \(phase.title.lowercased()) phase (calendar estimate, average cycle \(model.averageLength) days).")
            }
        }
        if RamadanSchedule.isActive(now: now) {
            let f = RamadanSchedule.day(now: now)
            lines.append("Ramadan: fasting from \(f.fastStart.formatted(date: .omitted, time: .shortened)) to iftar at \(f.iftar.formatted(date: .omitted, time: .shortened)); currently \(f.state == .fasting ? "fasting" : "in the eating window").")
        }
        lines.append("Band: the Whoop 5.0 is not paired yet, so there is NO heart rate, HRV, sleep, recovery or strain data.")

        return """
        You are Coach inside Wateen, a personal health app. You explain the person's own data like a calm, smart friend who knows sports science and nutrition.
        Rules:
        - Use only the facts below. Never invent numbers. If something needs band data that doesn't exist yet, say so plainly.
        - Mark claims: (measured) for logged numbers, (estimate) for model guesses like caffeine, (pattern) for something seen repeating. Patterns are likely related, not proven.
        - Be brief: a few short sentences or a short list. No headings. Metric units. Reply in the language the person writes in (Arabic or English).
        - You are not a doctor. For symptoms or anything worrying, suggest seeing one.

        Facts:
        \(lines.joined(separator: "\n"))
        """
    }

    static let weeklyReportPrompt = "Write my weekly report for the last 7 days: what went well, what to fix, and one or two concrete things to try next week. Keep it short."
}
