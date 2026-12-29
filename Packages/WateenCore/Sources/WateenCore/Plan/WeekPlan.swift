import Foundation

// MARK: - My Plan: small goals for seven days (WeekPlan.kt on Android)
//
// One plan at a time. Each goal starts from the last 30 days and asks for a small step:
// a fifth of the way to a good level. Nothing here is saved but the plan itself; what was
// reached is read from the days every time, so a late sync or a changed answer counts.
//
// A plan's day is that date's activity and the night after it, so tonight's sleep belongs
// to today and the seventh day is settled the next morning.

public enum PlanKind: String, Codable, CaseIterable, Sendable { case youngerAge, steadySleep, stronger, fitterHeart, moveMore, own }

/// What a goal can measure. Sleep and the weekly times are in minutes.
public enum PlanMetric: String, Codable, CaseIterable, Sendable {
    case sleepConsistency, sleepPerformance, sleepTime, steps, protein, zonesLow, zonesHigh, strength

    /// Added up over the week instead of met day by day.
    public var weekly: Bool { [.zonesLow, .zonesHigh, .strength].contains(self) }
    public var sleep: Bool { [.sleepConsistency, .sleepPerformance, .sleepTime].contains(self) }

    /// The size of a tap on - or +, and how far it goes.
    public var nudge: Double {
        switch self {
        case .sleepConsistency, .sleepPerformance: 1
        case .sleepTime, .protein, .zonesHigh, .strength: 5
        case .steps: 500
        case .zonesLow: 10
        }
    }
    public var range: ClosedRange<Double> {
        switch self {
        case .sleepConsistency, .sleepPerformance: 20...100
        case .sleepTime: 240...600
        case .steps: 1000...30_000
        case .protein: 20...300
        case .zonesLow: 10...600
        case .zonesHigh: 5...300
        case .strength: 5...600
        }
    }
    /// Suggested numbers are rounded to this.
    var grain: Double {
        switch self {
        case .sleepConsistency, .sleepPerformance: 1
        case .steps: 100
        default: 5
        }
    }
    /// The smallest step worth asking for.
    var least: Double {
        switch self {
        case .sleepConsistency: 3
        case .sleepPerformance: 2
        case .sleepTime: 10
        case .steps: 500
        case .protein, .zonesHigh: 5
        case .zonesLow: 15
        case .strength: 20
        }
    }
    /// Where to start with nothing to go by.
    func first(_ good: Double) -> Double {
        switch self {
        case .sleepConsistency: 60
        case .sleepPerformance: 70
        case .sleepTime: min(good, 420)
        case .steps: 6000
        case .protein: 0.8 * good
        case .zonesLow: 60
        case .zonesHigh: 10
        case .strength: 30
        }
    }
}

/// The good level each metric works towards; two of them are the person's own.
public struct PlanLevels: Equatable, Sendable {
    public var proteinGoal: Double, sleepNeedMin: Double
    public init(proteinGoal: Double = 140, sleepNeedMin: Double = 480) { self.proteinGoal = proteinGoal; self.sleepNeedMin = sleepNeedMin }

    public func good(_ m: PlanMetric) -> Double {
        switch m {
        case .sleepConsistency: 80
        case .sleepPerformance: 90
        case .sleepTime: min(540, max(420, sleepNeedMin))
        case .steps: 10_000
        case .protein: max(40, proteinGoal)
        case .zonesLow: 180
        case .zonesHigh: 45
        case .strength: 120
        }
    }
    /// A fifth of the way from `now` to the good level. At or above it, the good level holds.
    public func step(_ m: PlanMetric, from now: Double?) -> Double {
        let top = good(m)
        let to = now.map { $0 >= top ? top : min(top, $0 + max(m.least, 0.2 * (top - $0))) } ?? m.first(top)
        let r = m.range
        return min(r.upperBound, max(r.lowerBound, (to / m.grain + 0.5).rounded(.down) * m.grain))
    }
}

public struct PlanGoal: Codable, Hashable, Identifiable, Sendable {
    public enum Kind: String, Codable, Sendable { case metric, habit, activity }
    public var kind: Kind
    /// The PlanMetric, the journal's habit or the activity's type.
    public var key: String
    /// A metric's number.
    public var target: Double
    /// Days a daily goal or a habit should be met on, or how many times an activity should be done.
    public var days: Int
    /// A habit to leave out: met by answering no.
    public var avoid: Bool
    /// The last 30 days when the plan started.
    public var before: Double?

    public var id: String { kind.rawValue + "." + key }
    public var metric: PlanMetric? { kind == .metric ? PlanMetric(rawValue: key) : nil }

    public init(kind: Kind, key: String, target: Double = 0, days: Int = 7, avoid: Bool = false, before: Double? = nil) {
        self.kind = kind; self.key = key; self.target = target; self.days = days; self.avoid = avoid; self.before = before
    }
    public static func metric(_ m: PlanMetric, _ target: Double, before: Double? = nil) -> PlanGoal {
        .init(kind: .metric, key: m.rawValue, target: target, before: before)
    }
    public static func habit(_ h: PlanHabit, days: Int = 3) -> PlanGoal { .init(kind: .habit, key: h.id, days: days, avoid: h.avoid) }
    public static func activity(_ type: String, times: Int = 2) -> PlanGoal { .init(kind: .activity, key: type, days: times) }
}

/// A journal habit that makes sense as a goal, with the goal's own words.
public struct PlanHabit: Hashable, Identifiable, Sendable {
    public let id: String, title: String, avoid: Bool

    public static let all: [PlanHabit] = [
        .init(id: "late-meal", title: "No late meals", avoid: true),
        .init(id: "screens-bed", title: "No phone in bed", avoid: true),
        .init(id: "late-sleep", title: "In bed by 1 AM", avoid: true),
        .init(id: "sweets-late", title: "No sweets at night", avoid: true),
        .init(id: "heavy-dinner", title: "No heavy dinner", avoid: true),
        .init(id: "late-workout", title: "No late workouts", avoid: true),
        .init(id: "work-late", title: "No late work", avoid: true),
        .init(id: "gaming", title: "No late gaming", avoid: true),
        .init(id: "smoking", title: "No smoking", avoid: true),
        .init(id: "shisha", title: "No shisha", avoid: true),
        .init(id: "alcohol", title: "No alcohol", avoid: true),
        .init(id: "water-goal", title: "Drink enough water", avoid: false),
        .init(id: "outdoors", title: "Time outdoors", avoid: false),
        .init(id: "stretching", title: "Stretching", avoid: false),
        .init(id: "meditation", title: "Breathing or meditation", avoid: false),
        .init(id: "read-bed", title: "Read in bed", avoid: false),
        .init(id: "dark-room", title: "Dark, cool room", avoid: false),
        .init(id: "social", title: "Time with people", avoid: false),
    ]
    /// Offered only to someone who already tracks them.
    public static let askedOnly: Set<String> = ["smoking", "shisha", "alcohol"]
    public static func find(_ id: String) -> PlanHabit? { all.first { $0.id == id } }
}

/// One date of the plan: its activity and the night after it.
public struct PlanDay: Equatable, Sendable {
    public var values: [PlanMetric: Double]
    /// Journal answers.
    public var habits: [String: Bool]
    /// Sessions of each activity type.
    public var sessions: [String: Int]
    public init(values: [PlanMetric: Double] = [:], habits: [String: Bool] = [:], sessions: [String: Int] = [:]) {
        self.values = values; self.habits = habits; self.sessions = sessions
    }
}

public enum PlanMark: String, Codable, Sendable { case open, met, missed }

public struct GoalProgress: Equatable, Identifiable, Sendable {
    public var goal: PlanGoal
    /// One mark a day.
    public var marks: [PlanMark]
    /// Days met, times done, or the week's total.
    public var got: Double
    public var need: Double
    /// This week's average, or the week's total.
    public var average: Double?
    public var id: String { goal.id }
    public var share: Double { need > 0 ? min(1, got / need) : 0 }
}

/// What would help most now.
public enum PlanTip: Equatable, Sendable {
    /// Tonight's sleep helps this many goals.
    case sleep(goals: Int)
    /// Left today (steps, protein) or this week (the weekly times).
    case left(PlanMetric, Double)
    case habit(String), activity(String, times: Int)
    case none
}

public enum PlanMood: String, Sendable { case starting, onTrack, behind }

public struct PlanProgress: Equatable, Sendable {
    /// Which day of the plan it is, from 0. 7 or more: the week is behind you.
    public var today: Int
    public var goals: [GoalProgress]
    public var percent: Int
    /// How much of each day's goals was met.
    public var dayShares: [Double]
    public var mood: PlanMood
    /// Days left, today included.
    public var left: Int { max(0, WeekPlan.length - today) }
}

public struct WeekPlan: Codable, Equatable, Sendable {
    public static let length = 7

    public var kind: PlanKind
    /// The start of its first day.
    public var start: Date
    public var week: Int
    public var goals: [PlanGoal]

    public init(kind: PlanKind, start: Date, week: Int = 1, goals: [PlanGoal]) {
        self.kind = kind; self.start = start; self.week = week; self.goals = goals
    }

    // MARK: Making one

    /// The goals a plan starts with. `before`: the last 30 days (weekly times: per week).
    public static func goals(_ kind: PlanKind, before: [PlanMetric: Double], levels: PlanLevels, younger: [PlanMetric] = []) -> [PlanGoal] {
        func g(_ m: PlanMetric...) -> [PlanGoal] { m.map { .metric($0, levels.step($0, from: before[$0]), before: before[$0]) } }
        func h(_ id: String) -> [PlanGoal] { PlanHabit.find(id).map { [.habit($0)] } ?? [] }
        switch kind {
        case .steadySleep: return g(.sleepConsistency, .sleepPerformance) + h("late-meal")
        case .stronger: return g(.strength, .protein)
        case .fitterHeart: return g(.zonesLow, .zonesHigh)
        case .moveMore: return g(.steps, .zonesLow) + h("outdoors")
        case .youngerAge: return younger.flatMap { g($0) }
        case .own: return []
        }
    }

    /// The habits adding the most years to Wateen Age that a week can work on, three at most.
    public static func younger(_ parts: [HealthspanInput: Double]) -> [(metric: PlanMetric, years: Double)] {
        let map: [(HealthspanInput, PlanMetric)] = [(.strength, .strength), (.sleepHours, .sleepTime), (.sleepRegularity, .sleepConsistency),
                                                    (.steps, .steps), (.zoneLow, .zonesLow), (.zoneHigh, .zonesHigh)]
        let found = map.enumerated().compactMap { i, m -> (Int, PlanMetric, Double)? in parts[m.0].flatMap { $0 >= 0.05 ? (i, m.1, $0) : nil } }
        return found.sorted { $0.2 != $1.2 ? $0.2 > $1.2 : $0.0 < $1.0 }.prefix(3).map { ($0.1, $0.2) }
    }

    // MARK: Following it

    /// 0 on its first day.
    public func dayIndex(_ now: Date, calendar cal: Calendar) -> Int {
        max(0, cal.dateComponents([.day], from: cal.startOfDay(for: start), to: cal.startOfDay(for: now)).day ?? 0)
    }

    /// Over once the seventh night is in, or at noon after it.
    public func isOver(_ now: Date, lastNightIn: Bool, calendar cal: Calendar) -> Bool {
        let i = dayIndex(now, calendar: cal)
        return i > Self.length || (i == Self.length && (lastNightIn || !goals.contains { $0.metric?.sleep ?? false } || cal.component(.hour, from: now) >= 12))
    }

    /// `days`: the plan's seven days in order. Days that haven't come are empty.
    public func progress(_ days: [PlanDay], today: Int) -> PlanProgress {
        let days = (0..<Self.length).map { $0 < days.count ? days[$0] : PlanDay() }
        let rows = goals.compactMap { g -> GoalProgress? in
            switch g.kind {
            case .metric:
                guard let m = g.metric else { return nil }
                let v = days.map { $0.values[m] }, known = v.compactMap { $0 }
                if m.weekly {
                    let sum = known.reduce(0, +)
                    return GoalProgress(goal: g, marks: v.map { ($0 ?? 0) >= 1 ? .met : .open }, got: sum, need: g.target, average: known.isEmpty ? nil : sum)
                }
                // A night is settled as soon as it is in; a day's steps and protein when the day is over.
                let marks = v.enumerated().map { i, x -> PlanMark in
                    guard let x else { return .open }
                    return x >= g.target ? .met : m.sleep || i < today ? .missed : .open
                }
                // The day that is still going would pull the average down.
                let whole = m.sleep ? known : v.enumerated().compactMap { i, x in i < today ? x : nil }
                return GoalProgress(goal: g, marks: marks, got: Double(marks.filter { $0 == .met }.count), need: Double(g.days),
                                    average: whole.isEmpty ? nil : whole.reduce(0, +) / Double(whole.count))
            case .habit:
                let marks = days.map { d -> PlanMark in d.habits[g.key].map { $0 != g.avoid ? .met : .missed } ?? .open }
                return GoalProgress(goal: g, marks: marks, got: Double(marks.filter { $0 == .met }.count), need: Double(g.days))
            case .activity:
                let n = days.map { $0.sessions[g.key] ?? 0 }
                return GoalProgress(goal: g, marks: n.map { $0 > 0 ? .met : .open }, got: Double(n.reduce(0, +)), need: Double(g.days))
            }
        }
        // A daily goal counts seven days, a weekly time as much as one, a habit the days it asks for.
        func weight(_ g: PlanGoal) -> Double { g.metric?.weekly ?? false ? 7 : Double(g.days) }
        let all = rows.reduce(0) { $0 + weight($1.goal) }
        let share = all > 0 ? rows.reduce(0) { $0 + weight($1.goal) * $1.share } / all : 0
        let shares = (0..<Self.length).map { d -> Double in
            let met = rows.filter { $0.marks[d] == .met }.count, missed = rows.filter { $0.marks[d] == .missed }.count
            return met + missed == 0 ? 0 : Double(met) / Double(met + missed)
        }
        let mood: PlanMood = today == 0 ? .starting : share >= 0.75 * Double(min(today, Self.length)) / Double(Self.length) ? .onTrack : .behind
        return PlanProgress(today: today, goals: rows, percent: Int(share * 100 + 0.5), dayShares: shares, mood: mood)
    }

    /// In the evening tonight's sleep comes first; before that, whatever is furthest behind.
    public func tip(_ p: PlanProgress, days: [PlanDay], evening: Bool) -> PlanTip {
        guard p.today < Self.length else { return .none }
        let nights = p.goals.filter { $0.goal.metric?.sleep ?? false }.count
        if evening && nights > 0 { return .sleep(goals: nights) }
        let now = p.today < days.count ? days[p.today] : PlanDay()
        let open = p.goals.filter { g in
            guard g.share < 1 else { return false }
            if let m = g.goal.metric { return !m.sleep && (m.weekly || (now.values[m] ?? 0) < g.goal.target) }
            return g.marks[p.today] == .open
        }
        guard let worst = open.enumerated().min(by: { ($0.element.share, $0.offset) < ($1.element.share, $1.offset) })?.element else {
            return nights > 0 ? .sleep(goals: nights) : .none
        }
        switch worst.goal.kind {
        case .metric:
            guard let m = worst.goal.metric else { return .none }
            return .left(m, max(1, (worst.goal.target - (m.weekly ? worst.got : now.values[m] ?? 0)).rounded(.up)))
        case .habit: return .habit(worst.goal.key)
        case .activity: return .activity(worst.goal.key, times: max(1, worst.goal.days - Int(worst.got)))
        }
    }

    /// The week after: a step up where the goal was mostly met, the same again where it wasn't.
    public func next(_ p: PlanProgress, start: Date, levels: PlanLevels) -> WeekPlan {
        let goals = p.goals.map { r -> PlanGoal in
            var g = r.goal
            switch g.kind {
            case .metric:
                guard let m = g.metric else { break }
                if r.share >= (m.weekly ? 1 : 5.0 / 7) { g.target = max(g.target, levels.step(m, from: g.target)) }
                g.before = r.average ?? g.before
            case .habit: if r.share >= 1 { g.days = min(Self.length, g.days + 1) }
            case .activity: break
            }
            return g
        }
        return WeekPlan(kind: kind, start: start, week: week + 1, goals: goals)
    }
}
