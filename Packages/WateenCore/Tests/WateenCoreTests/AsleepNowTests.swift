import XCTest
@testable import WateenCore

/// AsleepNowTest.kt checks the same nights.
final class AsleepNowTests: XCTestCase {
    private let t0 = 1_798_840_000.0 - 1_798_840_000.0.truncatingRemainder(dividingBy: 30)
    /// Minutes of calm (true) or moving (false), or no band (nil), one after the other.
    private func run(_ parts: (Int, Bool?)..., bpm: Double = 55, movement: Bool = true) -> [Epoch] {
        var i = 0, out: [Epoch] = []
        for (m, calm) in parts {
            for _ in 0..<(m * 2) {
                let at = Date(timeIntervalSince1970: t0 + Double(i) * 30)
                i += 1
                guard let calm else { continue }
                out.append(Epoch(start: at, bpm: calm ? bpm : 85, rr: [], movement: movement ? (calm ? 0.007 : 0.09) : nil, steps: 0, skinTemp: nil,
                                 motion: movement ? (calm ? .sleep : .up) : nil))
            }
        }
        return out
    }
    private func at(_ minute: Double) -> Date { Date(timeIntervalSince1970: t0 + minute * 60) }

    func testFallsAsleepWakesAndSaysSinceWhen() throws {
        let awake = try XCTUnwrap(AsleepNow(epochs: run((60, false)), resting: 55))
        XCTAssertFalse(awake.asleep); XCTAssertNil(awake.since); XCTAssertEqual(awake.at, at(59.5))
        XCTAssertEqual(AsleepNow(epochs: run((60, false), (9, true)), resting: 55)?.asleep, false)
        let asleep = try XCTUnwrap(AsleepNow(epochs: run((60, false), (90, true)), resting: 55))
        XCTAssertTrue(asleep.asleep); XCTAssertEqual(asleep.at, at(149.5)); XCTAssertEqual(asleep.since!.timeIntervalSince(at(60)), 0, accuracy: 180)
        // Turning over for 4 minutes isn't waking; getting up is.
        XCTAssertEqual(AsleepNow(epochs: run((60, false), (90, true), (4, false), (20, true)), resting: 55)?.since, asleep.since)
        let up = try XCTUnwrap(AsleepNow(epochs: run((60, false), (90, true), (30, false)), resting: 55))
        XCTAssertFalse(up.asleep); XCTAssertEqual(up.since!.timeIntervalSince(at(150)), 0, accuracy: 60)
    }

    func testLyingStillWithAFastHeartIsAwake() {
        XCTAssertEqual(AsleepNow(epochs: run((60, true), bpm: 80), resting: 55)?.asleep, false)
        XCTAssertEqual(AsleepNow(epochs: run((60, true), bpm: 80), resting: 62)?.asleep, true)
    }

    func testSaysNothingWithoutEnoughToGoOn() {
        XCTAssertNil(AsleepNow(epochs: [], resting: nil)); XCTAssertNil(AsleepNow(epochs: run((5, false)), resting: nil))
        // Heart rate alone can't tell, and a band taken off for half an hour starts over.
        XCTAssertNil(AsleepNow(epochs: run((120, true), movement: false), resting: 55))
        XCTAssertNil(AsleepNow(epochs: run((120, true), (30, nil), (3, true)), resting: 55))
        XCTAssertNil(AsleepNow(epochs: run((120, true), (30, nil), (60, false)), resting: 55)?.since)
    }
}
