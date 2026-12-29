import XCTest
@testable import WateenCore

/// The same checks as WeekPlanTest.kt on Android.
final class WeekPlanTests: XCTestCase {
    private let levels = PlanLevels(proteinGoal: 140, sleepNeedMin: 480)
    private var cal: Calendar { var c = Calendar(identifier: .gregorian); c.timeZone = TimeZone(identifier: "Asia/Riyadh")!; return c }
    private func date(_ d: Int, _ h: Int = 0) -> Date { cal.date(from: DateComponents(year: 2026, month: 12, day: d, hour: h))! }

    func testStepsAreSmallAndStopAtTheGoodLevel() {
        XCTAssertEqual(levels.step(.sleepConsistency, from: 42), 50); XCTAssertEqual(levels.step(.sleepConsistency, from: 50), 56)
        XCTAssertEqual(levels.step(.sleepPerformance, from: 66), 71); XCTAssertEqual(levels.step(.sleepPerformance, from: 71), 75)
        XCTAssertEqual(levels.step(.sleepTime, from: 357), 380); XCTAssertEqual(levels.step(.strength, from: 0), 25)
        XCTAssertEqual(levels.step(.steps, from: 4000), 5200); XCTAssertEqual(levels.step(.steps, from: 9800), 10_000)
        XCTAssertEqual(levels.step(.steps, from: 14_000), 10_000); XCTAssertEqual(levels.step(.steps, from: nil), 6000)
        XCTAssertEqual(levels.step(.protein, from: nil), 110)
        for m in PlanMetric.allCases { for v in stride(from: 0.0, through: 200, by: 7) { XCTAssertLessThanOrEqual(levels.step(m, from: v), max(m.range.lowerBound, levels.good(m))) } }
    }

    func testEveryPlanStartsWithGoals() {
        for k in PlanKind.allCases where k != .own && k != .youngerAge { XCTAssertFalse(WeekPlan.goals(k, before: [:], levels: levels).isEmpty) }
        XCTAssertTrue(WeekPlan.goals(.own, before: [:], levels: levels).isEmpty)
        let top = WeekPlan.younger([.strength: 1.5, .sleepHours: 1.2, .sleepRegularity: 0.9, .steps: -0.2, .zoneLow: 0.1, .vo2max: 1.0])
        XCTAssertEqual(top.map(\.metric), [.strength, .sleepTime, .sleepConsistency])
        XCTAssertEqual(WeekPlan.goals(.youngerAge, before: [.strength: 10], levels: levels, younger: top.map(\.metric)).map(\.target), [30, 420, 60])
        XCTAssertTrue(WeekPlan.younger([.strength: -1, .steps: 0.01]).isEmpty)
    }

    /// The week in the approved drawing.
    private var drawn: (WeekPlan, [PlanDay]) {
        let p = WeekPlan(kind: .steadySleep, start: date(28), goals: [.metric(.sleepConsistency, 50, before: 42), .metric(.sleepPerformance, 71, before: 66), .habit(PlanHabit.find("late-meal")!)])
        return (p, [PlanDay(values: [.sleepConsistency: 55, .sleepPerformance: 74], habits: ["late-meal": false]),
                    PlanDay(values: [.sleepConsistency: 51, .sleepPerformance: 60], habits: ["late-meal": true]),
                    PlanDay(values: [.sleepConsistency: 50, .sleepPerformance: 71], habits: ["late-meal": false])])
    }

    func testProgressCountsDaysMet() {
        let (p, days) = drawn, r = p.progress(days, today: 3)
        XCTAssertEqual(r.goals.map(\.got), [3, 2, 2]); XCTAssertEqual(r.goals.map(\.need), [7, 7, 3])
        XCTAssertEqual(r.percent, 41); XCTAssertEqual(r.left, 4); XCTAssertEqual(r.mood, .onTrack)
        XCTAssertEqual(r.goals[1].marks, [.met, .missed, .met, .open, .open, .open, .open])
        XCTAssertEqual(r.dayShares[0], 1); XCTAssertEqual(r.dayShares[1], 1.0 / 3, accuracy: 1e-9); XCTAssertEqual(r.dayShares[3], 0)
        XCTAssertEqual(r.goals[0].average!, 52, accuracy: 1e-9)
        XCTAssertEqual(p.progress([], today: 0).mood, .starting); XCTAssertEqual(p.progress([], today: 3).mood, .behind)
    }

    func testTodaysStepsStayOpenAndWeeklyTimesAddUp() {
        let p = WeekPlan(kind: .own, start: date(28), goals: [.metric(.steps, 6000), .metric(.strength, 60), .activity("run", times: 3)])
        let days = [PlanDay(values: [.steps: 5000, .strength: 25], sessions: ["run": 2]), PlanDay(values: [.steps: 2000, .strength: 0])]
        let r = p.progress(days, today: 1)
        XCTAssertEqual(r.goals[0].marks.prefix(2), [.missed, .open]); XCTAssertEqual(r.goals[0].average, 5000)
        XCTAssertEqual(r.goals[1].got, 25); XCTAssertEqual(r.goals[1].marks.prefix(2), [.met, .open])
        XCTAssertEqual(r.goals[2].share, 2.0 / 3, accuracy: 1e-9)
        XCTAssertEqual(p.tip(r, days: days, evening: false), .left(.steps, 4000))
        XCTAssertEqual(p.tip(p.progress([PlanDay(values: [.steps: 7000])], today: 0), days: [PlanDay(values: [.steps: 7000])], evening: false), .left(.strength, 60))
        // More than asked doesn't lift the other goals.
        XCTAssertEqual(p.progress([PlanDay(values: [.strength: 600])], today: 1).percent, 41)
    }

    func testTipsPutTonightFirstInTheEvening() {
        let (p, days) = drawn, r = p.progress(days, today: 3)
        XCTAssertEqual(p.tip(r, days: days, evening: true), .sleep(goals: 2)); XCTAssertEqual(p.tip(r, days: days, evening: false), .habit("late-meal"))
        XCTAssertEqual(p.tip(p.progress(days, today: 7), days: days, evening: true), .none)
    }

    func testTheWeekEndsWithItsLastNight() {
        let (p, _) = drawn
        XCTAssertEqual(p.dayIndex(date(28, 23), calendar: cal), 0); XCTAssertEqual(p.dayIndex(date(31, 1), calendar: cal), 3)
        func over(_ d: Date, _ night: Bool) -> Bool { p.isOver(d, lastNightIn: night, calendar: cal) }
        XCTAssertFalse(over(date(34, 23), true)); XCTAssertFalse(over(date(35, 8), false))
        XCTAssertTrue(over(date(35, 8), true)); XCTAssertTrue(over(date(35, 12), false)); XCTAssertTrue(over(date(40), false))
        XCTAssertTrue(WeekPlan(kind: .moveMore, start: date(28), goals: [.metric(.steps, 6000)]).isOver(date(35), lastNightIn: false, calendar: cal))
    }

    func testNextWeekStepsUpOnlyWhatWasMet() {
        let (p, _) = drawn
        let week = (0..<7).map { PlanDay(values: [.sleepConsistency: 52, .sleepPerformance: $0 < 4 ? 80 : 50], habits: ["late-meal": $0 > 2]) }
        let n = p.next(p.progress(week, today: 7), start: date(35), levels: levels)
        XCTAssertEqual(n.week, 2); XCTAssertEqual(n.goals.map(\.target), [56, 71, 0]); XCTAssertEqual(n.goals[0].before, 52); XCTAssertEqual(n.goals[2].days, 4)
        // A target set above the good level isn't pulled down.
        let high = WeekPlan(kind: .own, start: date(28), goals: [.metric(.steps, 14_000)])
        XCTAssertEqual(high.next(high.progress((0..<7).map { _ in PlanDay(values: [.steps: 15_000]) }, today: 7), start: date(35), levels: levels).goals[0].target, 14_000)
    }

    func testSavedPlanReadsBack() throws {
        let (p, _) = drawn
        XCTAssertEqual(try JSONDecoder().decode(WeekPlan.self, from: JSONEncoder().encode(p)), p)
        // A goal from a later version is passed over.
        var q = p; q.goals.append(PlanGoal(kind: .metric, key: "something-new", target: 3))
        XCTAssertEqual(q.progress([], today: 0).goals.count, 3)
    }
}
