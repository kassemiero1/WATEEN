import XCTest
@testable import WateenCore

/// Finished days worked out again when more of their hours arrive. Same cases as SavedDaysTest.kt. Made-up days.
final class SavedDaysTests: XCTestCase {
    private let t0 = Date(timeIntervalSince1970: 1_800_000_000)
    private func at(_ d: Double) -> Date { t0.addingTimeInterval(d * 86400) }
    private func day(_ d: Double, source: String? = nil) -> DaySummary {
        DaySummary(day: at(d), strain: 8, recovery: 60, source: source, steps: 3000, kcal: 2000)
    }
    private func due(_ days: [DaySummary], _ marks: [Date: SavedDays.Mark], now: Double, _ stamp: String = "a", growing: Bool = false) -> [Date] {
        SavedDays.due(days, before: at(10), marks: marks, now: at(now)) { _ in (stamp, growing) }.map(\.day.day)
    }

    func testOnlyFinishedBandDaysOldestFirstAFewAtATime() {
        let days = [day(10), day(8), day(5, source: "whoop"), day(9), day(6), day(7)]
        XCTAssertEqual(due(days, [:], now: 10.5), [at(6), at(7), at(8)])
        let marks = Dictionary(uniqueKeysWithValues: [6.0, 7, 8].map { (at($0), SavedDays.Mark(stamp: "a", at: at(10.5))) })
        XCTAssertEqual(due(days, marks, now: 10.5), [at(9)])
    }

    func testADayComesBackWhenMoreOfItArrives() {
        let marks = [at(9): SavedDays.Mark(stamp: "a", at: at(10.1))]
        XCTAssertEqual(due([day(9)], marks, now: 10.2), [])
        XCTAssertEqual(due([day(9)], marks, now: 10.2, "b"), [at(9)])
    }

    func testADayThatSharesTodaysFileWaitsHalfAnHour() {
        let marks = [at(9): SavedDays.Mark(stamp: "a", at: at(10.1))]
        let minute = 1.0 / 1440
        XCTAssertEqual(due([day(9)], marks, now: 10.1 + 29 * minute, "b", growing: true), [])
        XCTAssertEqual(due([day(9)], marks, now: 10.1 + 31 * minute, "b", growing: true), [at(9)])
        XCTAssertEqual(due([day(9)], marks, now: 10.1 + minute, "b"), [at(9)])
    }

    func testAnOldDayIsLookedAtOnce() {
        let old = day(-40)
        XCTAssertEqual(due([old], [:], now: 10), [old.day])
        XCTAssertEqual(due([old], [old.day: SavedDays.Mark(stamp: "a", at: at(1))], now: 10, "b"), [])
    }

    func testTheMorningsRecoveryAndWhatCantBeWorkedOutStay() {
        let d = SavedDays.finished(day(9), strain: 12.5, recovery: 40, steps: 9000, kcal: nil)
        XCTAssertEqual(d, DaySummary(day: at(9), strain: 12.5, recovery: 60, steps: 9000, kcal: 2000))
        let none = SavedDays.finished(DaySummary(day: at(9), strain: nil, recovery: nil), strain: nil, recovery: 40, steps: nil, kcal: 2100)
        XCTAssertEqual(none, DaySummary(day: at(9), strain: nil, recovery: 40, kcal: 2100))
    }
}
