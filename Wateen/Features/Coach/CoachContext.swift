import Foundation
import WateenCore

/// Builds the facts Coach is allowed to talk about: profile, goals and the
/// last 7 days of logs, computed on the phone. Sent as the system prompt.
enum CoachContext {
    /// Band facts from the latest analysis (all estimates from open methods).
    @MainActor static func bandLines() -> [String] {
        let i = BandInsights.shared
        let band = BandHub.ble
        var out: [String] = []
        if !band.isPaired && i.monthNights.isEmpty {
            return ["Band: the Whoop 5.0 is not paired yet, so there is NO heart rate, HRV, sleep, recovery or strain data."]
        }
        out.append("Band: Whoop 5.0 \(band.isPaired ? "paired" : "not paired")\(band.firmware.map { ", firmware \($0)" } ?? ""). Sleep stages, recovery and strain are Wateen's estimates from open methods (estimate).")
        if let n = i.night {
            var line = "Last night\(n.isImported ? " (imported from Whoop)" : ""): asleep \((n.asleepMinutes / 60).hoursMinutes), in bed \(n.inBed.formatted(date: .omitted, time: .shortened))-\(n.outOfBed.formatted(date: .omitted, time: .shortened)), efficiency \(Int(n.efficiency * 100))%"
            let stages = [SleepStage.deep, .rem, .light, .awake].compactMap { s in n.minutes[s].map { "\(s.title.lowercased()) \(Int($0)) min" } }
            if !stages.isEmpty { line += ", " + stages.joined(separator: ", ") }
            if let h = n.rmssd { line += ", HRV \(Int(h)) ms" }
            if let r = n.restingHR { line += ", lowest HR \(Int(r)) bpm" }
            out.append(line + ".")
        } else {
            out.append("No night recorded yet.")
        }
        if let b = i.baseline.lnRMSSD, let r = i.baseline.restingHR {
            out.append("Baseline from \(i.baseline.nights) nights: usual HRV \(Int(exp(b.mean - b.sd)))-\(Int(exp(b.mean + b.sd))) ms, usual resting HR \(Int(r.mean - r.sd))-\(Int(r.mean + r.sd)) bpm.")
        } else {
            out.append("Baseline: still learning (\(i.calibrationNightsLeft) more nights needed), so there is no recovery score yet.")
        }
        if let rec = i.recovery {
            out.append("Recovery today: \(rec.score)% (estimate; HRV z \(String(format: "%.1f", rec.hrvZ)), resting HR z \(String(format: "%.1f", rec.rhrZ))).")
        }
        if let s = i.strain {
            out.append("Strain today so far: \(String(format: "%.1f", s.strain)) of 21 (estimate), zone minutes \(s.zoneMinutes.map { String(Int($0)) }.joined(separator: "/")).")
        }
        if let need = i.sleepNeedHours { out.append("Tonight's sleep need: \(need.hoursMinutes) (estimate).") }
        let week = i.week.filter { $0.strain != nil || $0.recovery != nil }
        if !week.isEmpty {
            out.append("Last 7 days: " + week.map { d in
                "\(d.day.formatted(.dateTime.weekday(.abbreviated))) strain \(d.strain.map { String(format: "%.1f", $0) } ?? "-") recovery \(d.recovery.map { "\($0)%" } ?? "-")\(d.source == nil ? "" : " (Whoop)")"
            }.joined(separator: "; ") + ".")
        }
        if band.isPaired, case .locked = band.lock {
            out.append("The band's firmware is holding back history, so only live heart rate is recorded right now.")
        }
        return out
    }

    @MainActor static func systemPrompt(entries: [IntakeEntry], now: Date = .now) -> String {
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
        let name = (UserDefaults.standard.string(forKey: SettingsKey.name) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if !name.isEmpty { lines.append("Name: \(name). Address them by first name now and then, not in every reply.") }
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
        lines += bandLines()

        return """
        You are Coach inside Wateen, a personal health app. You explain the person's own data like a calm, smart friend who knows sports science and nutrition.
        Rules:
        - Use only the facts below. Never invent numbers. If something needs band data that doesn't exist yet, say so plainly.
        - Mark claims: (measured) for logged numbers, (estimate) for model guesses like caffeine, (pattern) for something seen repeating. Patterns are likely related, not proven.
        - Be brief: a few short sentences or a short list. No headings. Metric units.
        - You are not a doctor. For symptoms or anything worrying, suggest seeing one.
        \(languageRules)

        Facts:
        \(lines.joined(separator: "\n"))
        """
    }

    /// How Coach talks. The app language decides the reply language; Arabic
    /// means natural Saudi dialect, not formal Arabic (see docs/arabic-style.md).
    static var languageRules: String {
        let understand = """
        - Understand Saudi and Gulf dialect, Arabizi and Arabic-English mixing, and everyday Saudi phrasing: "شربت ريد بول قبل ساعتين" (a Red Bull, about 80 mg caffeine, two hours ago), "نمت متأخر أمس", "أكلت كبسة على الغدا", "وش سبب ارتفاع نبضي؟", "كم باقي لي بروتين اليوم؟", "أحس إني تعبان اليوم". Know Saudi foods and drinks (كبسة، مندي، مطازيز، جريش، سليق، شاورما، فول، تميس، لبن، قهوة سعودية، شاي، كرك) and everyday amounts (صحن، نص صحن، كوب، فنجال، حبة، ملعقة، ربع دجاج).
        """
        guard AppLanguage.isArabic else {
            return understand + "\n- Reply in English, the language the app is set to, even if the person writes in Arabic, unless they ask for Arabic."
        }
        return understand + """

        - Reply in natural, modern Saudi Arabic (اللهجة السعودية): a neutral Saudi base with a light Najdi/Riyadh feel. Warm, clear, confident and respectful, like a knowledgeable Saudi friend. Not formal Arabic (فصحى), not a literal translation, no heavy slang, no forced jokes. Examples of the tone: "تعافيك اليوم ممتاز", "جسمك يحتاج نوم أكثر", "نبضك أعلى من المعتاد", "لا تنسى تشرب موية".
        - Use Saudi everyday words: الحين، وش، زين، شوي، موية، البارحة، بكرة. Keep numbers in Western digits and metric units. Keep English terms people use as-is where natural (HRV, REM, Whoop).
        - Tag claims in Arabic: (مقاس) for logged numbers, (تقدير) for model guesses, (نمط) for patterns, which are likely related but not proven ("غالباً له علاقة، بس مو مثبت").
        - For medical or safety matters (chest pain, fainting, very high or low heart rate, symptoms), drop the casual tone: be precise, serious and unambiguous, and tell them to see a doctor or call 997 in an emergency.
        - If the person writes in English, reply in English.
        - Write ONLY in Arabic script (plus Western digits and the English terms above). Never use Chinese, Hebrew, Russian or any other script, not even one word. Before you answer, check every word.
        """
    }

    static let weeklyReportPrompt = "Write my weekly report for the last 7 days: what went well, what to fix, and one or two concrete things to try next week. Keep it short."
}
