import SwiftUI
import WateenCore

// MARK: - My Plan's data (approved by Mazen, 29 Dec 2026)
//
// Only the plan itself is saved. What was reached is read each time from the nights, steps,
// activities, meals and journal that are already there.

@MainActor
final class PlanStore: ObservableObject {
    static let shared = PlanStore()

    @Published private(set) var plan: WeekPlan?
    /// Nil until the days are read.
    @Published private(set) var progress: PlanProgress?
    @Published private(set) var days: [PlanDay] = []
    /// The last 30 days, for choosing a plan (weekly times: per week). Nil until read.
    @Published private(set) var before: [PlanMetric: Double]?
    /// The seventh night is in, or can't be waited for any longer.
    @Published private(set) var over = false

    static var key: String { DemoMode.isOn ? "plan.week.demo" : "plan.week" }

    private init() { load() }

    /// Read again on every refresh: a restored backup or demo mode can change it.
    private func load() {
        let saved = SafeDefaults.value(WeekPlan.self, forKey: Self.key)
        if saved != plan { plan = saved; progress = nil; days = []; over = false }
    }

    func save(_ p: WeekPlan?) {
        UserDefaults.standard.set(p.flatMap { try? JSONEncoder().encode($0) }, forKey: Self.key)
        plan = p; over = false
        progress = p.map { $0.progress(days, today: $0.dayIndex(.now, calendar: Fmt.calendar)) }
    }

    /// Starts today.
    func start(_ kind: PlanKind, _ goals: [PlanGoal]) {
        days = []
        save(WeekPlan(kind: kind, start: Fmt.calendar.startOfDay(for: .now), goals: goals))
    }

    /// The same plan for another week, a step up where it was met.
    func again() {
        guard let plan, let progress else { return }
        let next = plan.next(progress, start: Fmt.calendar.startOfDay(for: .now), levels: Self.levels)
        days = []
        save(next)
    }

    static var levels: PlanLevels {
        let d = UserDefaults.standard
        return PlanLevels(proteinGoal: d.object(forKey: SettingsKey.proteinGoal) as? Double ?? 140, sleepNeedMin: SleepPlanner.usualNeed * 60)
    }

    /// The journal asks about these while the plan runs, chosen there or not. The seventh day is asked about the morning after.
    var journalHabits: [String] {
        guard let plan, plan.dayIndex(.now, calendar: Fmt.calendar) <= WeekPlan.length else { return [] }
        return plan.goals.filter { $0.kind == .habit }.map(\.key)
    }

    // MARK: Reading the days

    /// `choosing`: the last 30 days too, for a plan's first numbers.
    func refresh(entries: [IntakeEntry], choosing: Bool = false, now: Date = .now) async {
        load()
        let cal = Fmt.calendar, today = cal.startOfDay(for: now), plan = plan
        guard plan != nil || choosing else { return }
        let needsLife = choosing || plan!.goals.contains { $0.metric?.weekly ?? false }
        if needsLife { await HealthspanModel.shared.refresh() }
        let life = HealthspanModel.shared.days
        let from = min(plan?.start ?? today, cal.date(byAdding: .day, value: -30, to: today) ?? today)
        var protein: [Date: Double] = [:]
        for e in entries where e.kind == .meal && e.date >= from { protein[cal.startOfDay(for: e.date), default: 0] += e.protein ?? 0 }
        let journal = JournalStore.shared.answersForPatterns
        let steps = BandInsights.shared.steps.map(Double.init)
        let read = await Task.detached(priority: .utility) { () -> ([PlanDay], [PlanMetric: Double]?) in
            let source = PlanSource(life: life, protein: protein, journal: journal, stepsToday: steps, today: today)
            return (plan.map { source.days($0) } ?? [], choosing ? source.before() : nil)
        }.value
        // Another plan was started meanwhile: its own refresh follows.
        guard plan == self.plan else { return }
        if let b = read.1 { before = b }
        guard let plan else { return }
        let index = plan.dayIndex(now, calendar: cal)
        let p = plan.progress(read.0, today: index)
        let sleep = plan.goals.contains { $0.metric?.sleep ?? false }
        let night = !sleep || BandInsights.shared.night.map { cal.isDate($0.outOfBed, inSameDayAs: now) } ?? false
        if days != read.0 { days = read.0 }
        if progress != p { progress = p }
        let done = plan.isOver(now, lastNightIn: night, calendar: cal)
        if over != done { over = done }
    }

    #if DEBUG
    /// The week in the approved drawing, for the screenshot check. Nothing is saved.
    func showSample(_ part: String) {
        let cal = Fmt.calendar, today = cal.startOfDay(for: .now), ended = part == "over"
        let goals: [PlanGoal] = [.metric(.sleepConsistency, 50, before: 42), .metric(.sleepPerformance, 71, before: 66), .habit(PlanHabit.find("late-meal")!)]
        let all: [(Double, Double, Bool)] = [(55, 74, false), (51, 60, true), (50, 71, false), (56, 78, false), (44, 73, false), (52, 81, true), (49, 72, false)]
        plan = WeekPlan(kind: .steadySleep, start: cal.date(byAdding: .day, value: ended ? -7 : -3, to: today)!, goals: goals)
        days = all.prefix(ended ? 7 : 3).map { PlanDay(values: [.sleepConsistency: $0.0, .sleepPerformance: $0.1], habits: ["late-meal": $0.2]) }
        progress = plan!.progress(days, today: ended ? 7 : 3)
        over = ended; sample = true
        before = [.sleepConsistency: 42, .sleepPerformance: 66, .sleepTime: 357, .steps: 5200, .strength: 14, .zonesLow: 70, .zonesHigh: 9, .protein: 92]
    }
    private(set) var sample = false
    /// Nobody has a plan yet, but the last 30 days are there.
    func showNoPlan() { showSample("week"); plan = nil; progress = nil; days = [] }
    #endif
}

/// Reads a plan's days from what is stored. Off the main thread: the series read files.
private struct PlanSource {
    let life: [HealthspanDay], protein: [Date: Double], journal: [Date: [String: Bool]], stepsToday: Double?, today: Date
    private var cal: Calendar { Fmt.calendar }

    /// By the day it counts for: a night belongs to the day before it.
    private func values(_ m: PlanMetric, days: Int) -> [Date: Double] {
        func series(_ t: TrendMetric, night: Bool) -> [Date: Double] {
            Dictionary(TrendData.series(t, days: days).compactMap { p in
                (night ? cal.date(byAdding: .day, value: -1, to: p.day) : p.day).map { (cal.startOfDay(for: $0), p.value) }
            }, uniquingKeysWith: { _, b in b })
        }
        func each(_ v: (HealthspanDay) -> Double?) -> [Date: Double] {
            Dictionary(life.compactMap { d in v(d).map { (cal.startOfDay(for: d.day), $0) } }, uniquingKeysWith: { _, b in b })
        }
        switch m {
        case .sleepConsistency: return series(.sleepConsistency, night: true)
        case .sleepPerformance: return series(.sleepScore, night: true)
        case .sleepTime: return series(.sleepHours, night: true).mapValues { $0 * 60 }
        case .steps:
            var s = series(.steps, night: false)
            if let now = stepsToday { s[today] = max(now, s[today] ?? 0) }
            return s
        case .protein: return protein
        case .zonesLow: return each(\.zoneLowMin)
        case .zonesHigh: return each(\.zoneHighMin)
        case .strength: return each(\.strengthMin)
        }
    }

    func days(_ plan: WeekPlan) -> [PlanDay] {
        let length = max(1, (cal.dateComponents([.day], from: plan.start, to: today).day ?? 0) + 2)
        let read = Dictionary(uniqueKeysWithValues: Set(plan.goals.compactMap(\.metric)).map { ($0, values($0, days: length)) })
        let sessions = sessions(since: plan.start)
        return (0..<WeekPlan.length).compactMap { cal.date(byAdding: .day, value: $0, to: cal.startOfDay(for: plan.start)) }.map { d in
            PlanDay(values: read.compactMapValues { $0[d] }, habits: journal[d] ?? [:], sessions: sessions[d] ?? [:])
        }
    }

    /// Logged activities, and found ones whose type was confirmed or named.
    private func sessions(since start: Date) -> [Date: [String: Int]] {
        var out: [Date: [String: Int]] = [:]
        func add(_ type: ActivityType?, _ at: Date) {
            guard at >= start, let type else { return }
            out[cal.startOfDay(for: at), default: [:]][type.id, default: 0] += 1
        }
        for m in ActivityStore.manual { add(ActivityType.find(m.type) ?? ActivityType.named(m.name), m.start) }
        for e in ActivityLog.all() {
            add(WorkoutTypeGuess.confirmed(startingAt: e.start) ?? ActivityStore.name(startingAt: e.start).flatMap(ActivityType.named), e.start)
        }
        return out
    }

    func before() -> [PlanMetric: Double] {
        let from = cal.date(byAdding: .day, value: -30, to: today) ?? today
        return Dictionary(uniqueKeysWithValues: PlanMetric.allCases.compactMap { m in
            // Today is still going.
            let v = values(m, days: 32).filter { $0.key >= from && $0.key < today && (m != .protein || $0.value > 0) }.values
            guard v.count >= 3 else { return nil }
            return (m, v.reduce(0, +) / Double(v.count) * (m.weekly ? 7 : 1))
        })
    }
}

// MARK: Words

extension PlanKind {
    var title: String {
        switch self {
        case .youngerAge: "Younger Wateen Age"
        case .steadySleep: "Steady Sleep"
        case .stronger: "Stronger"
        case .fitterHeart: "Fitter Heart"
        case .moveMore: "Move More"
        case .own: "Your own plan"
        }
    }
    var line: String {
        switch self {
        case .youngerAge: "Works on the habits adding the most years to yours."
        case .steadySleep: "Same bedtime, better nights"
        case .stronger: "Strength time and enough protein"
        case .fitterHeart: "Minutes in your heart rate zones"
        case .moveMore: "More steps and light activity"
        case .own: "Pick any goals you like"
        }
    }
    var detail: String {
        switch self {
        case .youngerAge: "Works on the habits adding the most years to yours. Small steps from where you are now."
        case .steadySleep: "Go to bed and wake up at about the same time. Small steps from where you are now."
        case .stronger: "Build strength a little at a time, with enough protein to back it up."
        case .fitterHeart: "Spend a little more of your week with your heart rate up."
        case .moveMore: "Add more steps and some light activity to your days."
        case .own: "Choose the goals that matter to you this week."
        }
    }
    var symbol: String {
        switch self {
        case .youngerAge: "sparkles"
        case .steadySleep: "moon"
        case .stronger: "dumbbell"
        case .fitterHeart: "heart"
        case .moveMore: "figure.walk"
        case .own: "sparkles"
        }
    }
    var tint: Color {
        switch self {
        case .steadySleep: Palette.sleep
        case .stronger: Color(light: 0x8A4FD0, dark: 0xC58BFF)
        case .fitterHeart: Color(light: 0xD93A50, dark: 0xFF6B7A)
        case .moveMore: Palette.activity
        case .youngerAge, .own: PlanLook.green
        }
    }
}

enum PlanLook {
    static let green = Color(light: 0x0B9A5E, dark: 0x19EC8A)
    static let orange = Color(light: 0xC46A00, dark: 0xFFA640)
}

extension PlanMetric {
    var title: String {
        switch self {
        case .sleepConsistency: "Sleep consistency"
        case .sleepPerformance: "Sleep performance"
        case .sleepTime: "Hours of sleep"
        case .steps: "Steps"
        case .protein: "Protein"
        case .zonesLow: "HR zones 1-3"
        case .zonesHigh: "HR zones 4-5"
        case .strength: "Strength time"
        }
    }
    var symbol: String {
        switch self {
        case .sleepConsistency: "clock"
        case .sleepPerformance: "moon"
        case .sleepTime: "bed.double"
        case .steps: "shoeprints.fill"
        case .protein: "fork.knife"
        case .zonesLow, .zonesHigh: "heart.text.square"
        case .strength: "dumbbell"
        }
    }
    func text(_ v: Double) -> String {
        switch self {
        case .sleepConsistency, .sleepPerformance: Fmt.percent(v)
        case .steps: Fmt.number(v)
        case .protein: Fmt.grams(v)
        case .sleepTime, .zonesLow, .zonesHigh, .strength: Fmt.duration(minutes: v)
        }
    }
}

@MainActor extension PlanGoal {
    /// Ready to show.
    var title: String {
        switch kind {
        case .metric: tr(metric?.title ?? "")
        case .habit: PlanHabit.find(key).map { tr($0.title) } ?? JournalStore.shared.habit(key).map { tr($0.title) } ?? key
        case .activity: tr(ActivityType.find(key)?.name ?? "Activity")
        }
    }
    var symbol: String {
        switch kind {
        case .metric: metric?.symbol ?? "circle"
        case .habit: avoid ? "nosign" : "checkmark.circle"
        case .activity: ActivityType.find(key)?.symbol ?? "figure.mixed.cardio"
        }
    }
    /// "Sleep consistency 50%+", for Home.
    var short: String {
        guard let m = metric else { return title }
        return tr("%@ %@+", title, m.text(target))
    }
}

@MainActor extension GoalProgress {
    /// "50% or more · 3 of 7", "35m of 1h", "2 of 3 days".
    var line: String {
        switch goal.kind {
        case .metric:
            guard let m = goal.metric else { return "" }
            return m.weekly ? tr("%@ of %@", m.text(got), m.text(need)) : tr("%@ or more", m.text(goal.target)) + " · " + tr("%lld of %lld", Int(got), Int(need))
        case .habit: return tr("%lld of %lld days", Int(got), Int(need))
        case .activity: return tr("%lld of %lld times", Int(got), Int(need))
        }
    }
    /// Inside Home's small ring.
    var ring: String { goal.metric?.weekly ?? false ? Fmt.percent(share * 100) : "\(Int(got))/\(Int(need))".displayDigits }
    /// How it went, for the finished week.
    var result: String {
        switch goal.kind {
        case .metric: average.map { goal.metric?.text($0) ?? "" } ?? "—"
        case .habit: tr("%lld days", Int(got))
        case .activity: tr("%lld times", Int(got))
        }
    }
}

extension PlanProgress {
    var moodLine: String {
        if today >= WeekPlan.length { return tr("Last night still counts.") }
        return switch mood {
        case .starting: tr("Your week starts now.")
        case .onTrack: tr("You're on track.")
        case .behind: tr("A little behind, and there's still time.")
        }
    }
    var leftLine: String {
        left == 0 ? tr("Waiting for last night") : left == 1 ? tr("Last day") : tr("%lld days left", left)
    }
}

@MainActor extension PlanTip {
    /// `bed`: tonight's bedtime.
    func line(bed: Date) -> String? {
        switch self {
        case .none: nil
        case .sleep(let n): tr(n == 1 ? "Be in bed by %@ tonight to help your sleep goal." : "Be in bed by %@ tonight to help your sleep goals.", Fmt.time(bed))
        case .left(.steps, let v): tr("Walk %@ more steps to meet today's goal.", Fmt.number(v))
        case .left(.protein, let v): tr("Eat %@ more protein to meet today's goal.", Fmt.grams(v))
        case .left(let m, let v): tr("%@: %@ left this week.", tr(m.title), m.text(v))
        case .habit(let id): tr("Today: %@.", PlanGoal(kind: .habit, key: id).title)
        case .activity(let id, let n): tr("%@: %lld times left this week.", PlanGoal(kind: .activity, key: id).title, n)
        }
    }
}
