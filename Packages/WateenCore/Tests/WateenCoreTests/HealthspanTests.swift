import XCTest
@testable import WateenCore

final class HealthspanTests: XCTestCase {
    var cal: Calendar = { var c = Calendar(identifier: .gregorian); c.timeZone = TimeZone(identifier: "Asia/Riyadh")!; return c }()
    let today = Date(timeIntervalSince1970: 1_796_000_000)

    func days(_ n: Int, rhr: Double = 55, sleep: Double = 7.5, steps: Double = 9000, low: Double = 30, high: Double = 5,
              strength: Double? = 6, maxHR: Double? = nil) -> [HealthspanDay] {
        (0..<n).map { i in
            let d = cal.date(byAdding: .day, value: -i, to: today)!
            let onset = cal.date(bySettingHour: 23, minute: 30, second: 0, of: cal.date(byAdding: .day, value: -1, to: d)!)!
            return HealthspanDay(day: d, sleepHours: sleep, sleepOnset: onset, wake: onset.addingTimeInterval(sleep * 3600 + 1200),
                                 restingHR: rhr, steps: steps, zoneLowMin: low, zoneHighMin: high, strengthMin: strength,
                                 maxHR: i == 3 ? maxHR : nil)
        }
    }
    let man = HealthspanProfile(age: 30, sex: .male, heightCm: 178, weightKg: 75)

    func testNesWorkedExamples() {
        // Worked examples for Nes et al. 2011.
        XCTAssertEqual(VO2Max.nes(age: 24, sex: .male, bmi: 23.8, restingHR: 68, activityIndex: 8.5), 52.8, accuracy: 0.1)
        XCTAssertEqual(VO2Max.nes(age: 22, sex: .female, bmi: 22.0, restingHR: 58, activityIndex: 14.5), 45.8, accuracy: 0.1)
        XCTAssertEqual(VO2Max.nes(age: 55, sex: .male, bmi: 30.0, restingHR: 78, activityIndex: 1.0), 33.3, accuracy: 0.1)
        XCTAssertEqual(VO2Max.uth(maxHR: 190, restingHR: 50), 58.14, accuracy: 0.01)
    }

    func testActivityIndexFromZones() {
        XCTAssertEqual(VO2Max.activityIndex(days(28, low: 0, high: 0)), 1)              // never active
        XCTAssertEqual(VO2Max.activityIndex(days(28, low: 30, high: 5)), 3 + 10 + 1.5)  // daily, 35 min/wk hard
        XCTAssertEqual(VO2Max.activityIndex(days(28, low: 20, high: 0)), 3 + 5 + 1)
        XCTAssertNil(VO2Max.activityIndex(days(3)))
    }

    func testVO2BlendsUthOnlyAfterMaxEffort() {
        let noMax = VO2Max.estimate(profile: man, days: days(30), asOf: today, calendar: cal)!
        XCTAssertNil(noMax.uth)
        XCTAssertEqual(noMax.error, 5.8)
        let withMax = VO2Max.estimate(profile: man, days: days(30, maxHR: 192), asOf: today, calendar: cal)!
        XCTAssertNotNil(withMax.uth)
        XCTAssertLessThan(withMax.error, 5.8)
        XCTAssertNil(VO2Max.estimate(profile: man, days: days(5), asOf: today, calendar: cal))
    }

    func testCalibrationMovesTowardReference() {
        let base = VO2Max.estimate(profile: man, days: days(60), asOf: today, calendar: cal)!
        let ref = VO2Reference(date: cal.date(byAdding: .day, value: -10, to: today)!, value: base.value + 6, kind: .lab)
        let c = VO2Max.estimate(profile: man, days: days(60), asOf: today, refs: [ref], calendar: cal)!
        XCTAssertEqual(c.value - base.value, 3, accuracy: 0.01)  // 6 shrunk by 1/(1+1)
        XCTAssertEqual(c.error, 2.5)
    }

    func testNormInterpolates() {
        XCTAssertEqual(VO2Max.norm(age: 25, sex: .male), 48.0)
        XCTAssertEqual(VO2Max.norm(age: 30, sex: .male), 45.2, accuracy: 0.01)
        XCTAssertEqual(VO2Max.norm(age: 90, sex: .female), 18.3)
    }

    func testTargetsAreNeutral() {
        for i in HealthspanInput.allCases { for sex in [BiologicalSex.male, .female] { for age in [18.0, 42.5, 71] {
            XCTAssertEqual(WateenAge.years(i, WateenAge.target(i, sex: sex, age: age), sex: sex, age: age), 0, accuracy: 1e-9, "\(i) \(age)")
        } } }
        // WHOOP's white paper, table 1 and figure 4.
        XCTAssertEqual(WateenAge.target(.zoneLow, sex: .male, age: 20), 100); XCTAssertEqual(WateenAge.target(.zoneLow, sex: .male, age: 80), 70)
        XCTAssertEqual(WateenAge.target(.zoneHigh, sex: .male, age: 20), 10); XCTAssertEqual(WateenAge.target(.zoneHigh, sex: .male, age: 85), 7)
        XCTAssertEqual(WateenAge.target(.steps, sex: .male, age: 40), 8000); XCTAssertEqual(WateenAge.target(.steps, sex: .male, age: 66), 5600)
        XCTAssertEqual(VO2Max.recommended(age: 18, sex: .male), 46); XCTAssertEqual(VO2Max.recommended(age: 32.5, sex: .female), 37)
        XCTAssertEqual(VO2Max.recommended(age: 100, sex: .male), 21)
    }

    func testYearsForEachHabit() {
        func y(_ i: HealthspanInput, _ v: Double) -> Double { WateenAge.years(i, v, sex: .male, age: 30) }
        XCTAssertEqual(y(.sleepHours, 6), 1.06, accuracy: 1e-9); XCTAssertEqual(y(.sleepHours, 8), -0.25, accuracy: 1e-9); XCTAssertEqual(y(.sleepHours, 9.5), 0)
        XCTAssertEqual(y(.sleepRegularity, 40), 0.9, accuracy: 1e-9); XCTAssertEqual(y(.sleepRegularity, 30), 0.9, accuracy: 1e-9)
        XCTAssertEqual(y(.strength, 0), 1.5, accuracy: 0.01); XCTAssertEqual(y(.strength, 200), y(.strength, 120))
        XCTAssertEqual(y(.steps, 3000), 20.5 * -log(0.85), accuracy: 1e-9); XCTAssertEqual(y(.steps, 10_000), y(.steps, 16_000)); XCTAssertLessThan(y(.steps, 10_000), -0.4)
        XCTAssertGreaterThan(y(.zoneLow, 100), y(.zoneLow, 600)); XCTAssertEqual(y(.zoneLow, 600), y(.zoneLow, 900))
        XCTAssertEqual(y(.restingHR, 70), 1.2, accuracy: 0.01); XCTAssertEqual(y(.vo2max, 40.5), 1.17, accuracy: 0.01)
        XCTAssertEqual(y(.leanMass, 70), 0.835, accuracy: 0.01); XCTAssertEqual(y(.leanMass, 90), -0.835 / 4, accuracy: 0.01)
    }

    /// The four people in the white paper's table 2, none of whom the weights were set from.
    func testPublishedPeople() {
        let i: [HealthspanInput] = [.sleepHours, .sleepRegularity, .steps, .zoneLow, .strength, .vo2max, .restingHR, .leanMass, .zoneHigh]
        let people: [(BiologicalSex, [Double], Double)] = [(.male, [6.35, 65, 5200, 69, 0, 42.4, 67, 73.9], 6.0), (.male, [7.0, 67, 10_900, 141, 46, 46.8, 58, 81, 6], -1.6),
                                                           (.female, [6.35, 65, 5000, 46, 0, 30.2, 72, 62.2], 7.5), (.female, [7.3, 68, 11_500, 124, 56, 40, 63, 73, 7], -1.6)]
        let miss = people.map { sex, v, theirs in
            abs(WateenAge.score(HealthspanAverages(values: Dictionary(uniqueKeysWithValues: zip(i, v)), vo2FromFormulaOnly: false, days: 180),
                                profile: HealthspanProfile(age: 30, sex: sex, heightCm: 175, weightKg: 75))!.gap - theirs)
        }
        XCTAssertLessThan(miss.reduce(0, +) / 4, 0.6); XCTAssertLessThan(miss.max()!, 1.3)
    }

    /// A number read off WHOOP moves the estimate all the way.
    func testWhoopReferenceCountsInFull() {
        let base = VO2Max.estimate(profile: man, days: days(60), asOf: today, calendar: cal)!
        let day = cal.date(byAdding: .day, value: -3, to: today)!
        let refs = [VO2Reference(date: day, value: base.value - 6, kind: .whoop), VO2Reference(date: day, value: 70, kind: .lab)]
        XCTAssertEqual(VO2Max.estimate(profile: man, days: days(60), asOf: today, refs: refs, calendar: cal)!.value, base.value - 6, accuracy: 0.01)
    }

    func testExactAgeAndSunday() {
        var p = man; p.birth = cal.date(from: DateComponents(year: 1996, month: 6, day: 15))
        let r = WateenAge.compute(days: days(60), profile: p, asOf: today, calendar: cal).age!
        XCTAssertEqual(r.chronological, today.timeIntervalSince(p.birth!) / 86_400 / 365.25, accuracy: 1e-9)
        XCTAssertEqual(WateenAge.compute(days: days(60), profile: man, asOf: today, calendar: cal).age!.chronological, 30)
        // The age holds from Sunday to Saturday.
        let end = WateenAge.lastUpdate(today, calendar: cal)
        XCTAssertEqual(cal.component(.weekday, from: end), 7); XCTAssertEqual(cal.component(.weekday, from: end.addingTimeInterval(1)), 1)
        XCTAssertLessThan(end, today); XCTAssertLessThan(today.timeIntervalSince(end), 7 * 86_400)
        XCTAssertEqual(WateenAge.lastUpdate(end.addingTimeInterval(1), calendar: cal), end)
    }

    func testHealthyHabitsGiveYoungerAgeAndBadHabitsOlder() {
        let good = WateenAge.compute(days: days(90, rhr: 50, sleep: 7.8, steps: 11000, low: 40, high: 10, strength: 9),
                                     profile: man, asOf: today, calendar: cal)
        let bad = WateenAge.compute(days: days(90, rhr: 72, sleep: 5.5, steps: 3500, low: 2, high: 0, strength: 0),
                                    profile: man, asOf: today, calendar: cal)
        XCTAssertLessThan(good.age!.age, 30)
        XCTAssertGreaterThan(bad.age!.age, 33)
        XCTAssertEqual(good.age!.pace!, 1, accuracy: 0.01)   // same habits all along: steady
        let sum = good.age!.contributions.reduce(0) { $0 + $1.years }
        XCTAssertEqual(good.age!.gap, sum, accuracy: 1e-9)
    }

    func testPaceFollowsRecentChange() {
        // 150 days of poor habits, then the last 30 good: slowing or reversing.
        var d = days(30, rhr: 52, steps: 11000, low: 40, high: 10)
        d += days(180, rhr: 70, sleep: 6, steps: 4000, low: 5, high: 0).dropFirst(30)
        let r = WateenAge.compute(days: d, profile: man, asOf: today, calendar: cal).age!
        XCTAssertLessThan(r.pace!, 0.9)
        XCTAssertNotEqual(PaceBand(r.pace!), .accelerated)
    }

    func testNeedsEnoughDays() {
        XCTAssertNil(WateenAge.compute(days: days(10), profile: man, asOf: today, calendar: cal).age)
        let r = WateenAge.compute(days: days(30), profile: man, asOf: today, calendar: cal).age
        XCTAssertEqual(r!.pace!, 1, accuracy: 1e-9)   // opens with the age; the last 30 days are all there is
        // Six weeks in, a worse last month already moves it.
        let six = days(20, rhr: 75, sleep: 5) + days(45).dropFirst(20)
        XCTAssertGreaterThan(WateenAge.compute(days: six, profile: man, asOf: today, calendar: cal).age!.pace!, 1.1)
        // Enough history but the band left off lately: no pace.
        let off = WateenAge.compute(days: Array(days(90).dropFirst(15)), profile: man, asOf: today, calendar: cal).age
        XCTAssertNotNil(off); XCTAssertNil(off!.pace)
    }

    func testRegularity() {
        XCTAssertEqual(WateenAge.regularity(days(14))!, 100, accuracy: 0.01)
    }
}
