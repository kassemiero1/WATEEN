import XCTest
@testable import WateenCore

/// Hours without records, filled in from the steps counted through them. HoleFillTest.kt has the same cases. Made-up days.
final class HoleFillTests: XCTestCase {
    private let t0 = Date(timeIntervalSince1970: 1_800_000_000)
    private func at(_ h: Double) -> Date { t0.addingTimeInterval(h * 3600) }
    /// A day from hour 0 to 24, still going when `open`.
    private func day(open: Bool = false) -> TrackingDay.Span { .init(label: t0, start: t0, end: open ? nil : at(24)) }
    /// Half minutes from `from` to `to` without the `missing` hours; the first one after a hole holds its steps.
    private func epochs(_ from: Double = -12, _ to: Double = 48, bpm: Double? = 70, missing: [(Double, Double, Int)] = []) -> [Epoch] {
        stride(from: from * 120, to: to * 120, by: 1).compactMap { k in
            let h = k / 120
            if missing.contains(where: { h >= $0.0 && h < $0.1 }) { return nil }
            return Epoch(start: at(h), bpm: bpm, rr: [], movement: nil, steps: missing.first { h == $0.1 }?.2 ?? 0, skinTemp: nil, motion: nil)
        }
    }
    private func fill(_ missing: [(Double, Double, Int)], open: Bool = false, bpm: Double? = 70) -> [HoleFill.Hole] {
        let all = epochs(bpm: bpm, missing: missing)
        return HoleFill.toFill(all.filter { $0.start >= t0 && $0.start < at(24) }, day: day(open: open), now: at(open ? 24 : 60)) { all }
    }

    private func same(_ got: [HoleFill.Hole], _ want: [HoleFill.Hole], _ why: String = "", line: UInt = #line) {
        XCTAssertEqual(got.count, want.count, why, line: line)
        for (a, b) in zip(got, want) { XCTAssertEqual(a.hours, b.hours, accuracy: 1e-9, why, line: line); XCTAssertEqual(a.steps, b.steps, accuracy: 1e-6, why, line: line) }
    }

    func testCheckNumbers() {
        for (hours, steps, load, effort) in [(6.0, 0.0, 4.662000, 1.575864), (5, 1000, 27.174667, 3.794664), (2, 3000, 48.249204, 11.664077)] {
            let h = [HoleFill.Hole(hours: hours, steps: steps)]
            XCTAssertEqual(HoleFill.load(h), load, accuracy: 1e-6)
            XCTAssertEqual(HoleFill.effort(h), effort, accuracy: 1e-6)
        }
    }

    func testAFinishedDayWithATenthMissingIsFilled() {
        same(fill([(10, 15, 1000)]), [.init(hours: 5, steps: 1000)])
        same(fill([(10, 12.4, 50)]), [.init(hours: 2.4, steps: 50)], "10 % exactly")
        same(fill([(3, 4.5, 30), (10, 11, 20)]), [.init(hours: 1.5, steps: 30), .init(hours: 1, steps: 20)], "two that add up")
    }

    func testWhatChangesNothing() {
        same(fill([(10, 10 + 0.099 * 24, 900)]), [], "9.9 % missing")
        same(fill([]), [], "a full day")
        same(fill([(10, 15, 1000)], open: true), [], "the day still going")
        same(fill([(0.1, 24, 1000)]), [], "fewer than 20 heart rates")
        // Off the wrist: records without a heart rate.
        let off = epochs().map { e -> Epoch in var c = e; if e.start >= at(8), e.start < at(18) { c.bpm = nil }; return c }
        same(HoleFill.toFill(off.filter { $0.start >= t0 && $0.start < at(24) }, day: day(), now: at(60)) { off }, [])
        // Breaks under two minutes, however many.
        let gappy = epochs(0, 24).enumerated().filter { $0.offset % 5 < 2 }.map(\.element)
        same(HoleFill.toFill(gappy, day: day(), now: at(60)) { gappy }, [])
        let burn = BurnModel(restingHR: 60, maxHR: 190, age: 30, female: false, weightKg: 75, heightCm: 175)
        let e = epochs(0, 24, bpm: 130), s = StrainScore(epochs: e, restingHR: 60, age: 30, female: false), k = EnergyBurn(epochs: e, elapsed: 86400, model: burn)
        XCTAssertEqual(s.adding([]), s); XCTAssertEqual(k.adding([], model: burn), k)
    }

    func testAHoleAcrossTheEdgeIsSplit() {
        // Four of six hours before the next sleep, with the same share of the steps.
        same(fill([(20, 26, 600)]), [.init(hours: 4, steps: 400)])
        same(fill([(-2, 4, 600)]), [.init(hours: 4, steps: 400)])
        // Nothing came after it: no steps known.
        same(fill([(20, 48, 600)]), [.init(hours: 4, steps: 0)])
    }

    func testLoadStrainAndActiveCaloriesRiseTheRestStays() {
        let e = epochs(0, 24, bpm: 130), model = BurnModel(restingHR: 60, maxHR: 190, age: 30, female: false, weightKg: 75, heightCm: 175)
        let s = StrainScore(epochs: Array(e.prefix(60)), restingHR: 60, age: 30, female: false), h = [HoleFill.Hole(hours: 5, steps: 1000)], f = s.adding(h)
        XCTAssertEqual(f.load!, s.load! + 27.174667, accuracy: 1e-6)
        XCTAssertEqual(f.strain, StrainScore.fromLoad(f.load!)); XCTAssertGreaterThan(f.strain, s.strain)
        XCTAssertEqual(f.trimp, s.trimp); XCTAssertEqual(f.zoneMinutes, s.zoneMinutes)
        let k = EnergyBurn(epochs: Array(e.prefix(60)), elapsed: 86400, model: model), g = k.adding(h, model: model)
        XCTAssertEqual(g.activeKcal, (k.activeKcal + model.perReserve * 3.794664).rounded()); XCTAssertEqual(g.restingKcal, k.restingKcal)
    }
}
