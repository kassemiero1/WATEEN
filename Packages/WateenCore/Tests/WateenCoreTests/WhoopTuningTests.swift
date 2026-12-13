import XCTest
@testable import WateenCore

final class WhoopTuningTests: XCTestCase {
    let t0 = Date(timeIntervalSince1970: 1_800_000_000)

    func testStandardIsTheDecemberFit() {
        let s = WhoopTuning.standard
        XCTAssertEqual(min(21, s.strain(trimp: 355)), 13.5, accuracy: 0.05)
        XCTAssertEqual(s.sleepScore(hours: 100, regularity: 26, efficiency: 91), 74.2, accuracy: 0.1)
        XCTAssertEqual(s.recovery(deltaLnRMSSD: 0, deltaRestingHR: 0, sleepPerformance: 65), 55, accuracy: 0.001)
        XCTAssertEqual(s, WhoopTuning())
        let back = try! JSONDecoder().decode(WhoopTuning.self, from: JSONEncoder().encode(s))
        XCTAssertEqual(back.fingerprint, s.fingerprint)
    }

    func testStrainFitsTheExportAndNeedsSixPoints() {
        var truth = WhoopTuning.standard
        truth.strainK = 3.0; truth.strainC = 4.0
        let loads: [Double] = [10, 20, 35, 60, 150, 260, 320, 360, 570]
        let pts = loads.map { WhoopTuningFit.StrainPoint(trimp: $0, whoop: truth.strain(trimp: $0)) }
        let fitted = WhoopTuningFit.fit(days: [], naps: [], strain: pts)
        for t in loads { XCTAssertEqual(fitted.strain(trimp: t), truth.strain(trimp: t), accuracy: 0.35) }
        XCTAssertEqual(fitted.strainPoints, loads.count)
        let after = try! XCTUnwrap(fitted.strainError)
        XCTAssertLessThan(after.after, after.before)
        // Too few points: the standard curve stays.
        XCTAssertEqual(WhoopTuningFit.fit(days: [], naps: [], strain: Array(pts.prefix(5))), .standard)
    }

    func testNeedBaselineFromTheExport() {
        // Mazen's export: need − debt − strain part (+ naps) is 7:43 night after night.
        var days: [WhoopDay] = []
        let strains: [Double] = [10.3, 9.7, 12.7, 11.2, 8.0, 13.3]
        for i in 0..<6 {
            var d = WhoopDay(cycleStart: t0.addingTimeInterval(Double(i) * 86400))
            d.sleepOnset = d.cycleStart
            d.wakeOnset = d.cycleStart.addingTimeInterval(8 * 3600)
            d.strain = strains[i]
            if i > 0 {
                let debt = i.isMultiple(of: 2) ? 0.0 : 120
                d.sleepDebtMin = debt
                d.sleepNeedMin = 463 + debt + 1.6 * exp(strains[i - 1] / 4.6)
            }
            days.append(d)
        }
        // A 90-minute nap before night 3 took 90 minutes off its need.
        days[3].sleepNeedMin! -= 90
        let nap = WhoopNap(onset: days[2].wakeOnset!.addingTimeInterval(6 * 3600), wake: nil, asleepMin: 90,
                           inBedMin: nil, lightMin: nil, deepMin: nil, remMin: nil, awakeMin: nil)
        let c = WhoopTuningFit.fit(days: days, naps: [nap], strain: [])
        XCTAssertEqual(try XCTUnwrap(c.sleepBaseHours) * 60, 463, accuracy: 1)
        XCTAssertEqual(c.needPoints, 5)
    }

    func testRecoveryKeepsTheStandardWithoutBetterEvidence() {
        // Whoop recovery that the standard weights already explain: nothing to gain, nothing changes.
        var days: [WhoopDay] = []
        let hrv: [Double] = [50, 55, 48, 60, 45, 52, 58, 41, 63, 49, 54, 47]
        let rhr: [Double] = [62, 61, 64, 60, 66, 63, 61, 67, 59, 64, 62, 65]
        let perf: [Double] = [70, 80, 60, 90, 50, 75, 85, 45, 95, 65, 78, 55]
        for i in hrv.indices {
            var d = WhoopDay(cycleStart: t0.addingTimeInterval(Double(i) * 86400))
            d.hrv = hrv[i]; d.restingHR = rhr[i]; d.sleepPerformance = perf[i]
            if i >= 3 {
                let ln = hrv[max(0, i - 30)..<i].map { log($0) }
                let rh = rhr[max(0, i - 30)..<i]
                d.recovery = min(99, max(1, WhoopTuning.standard.recovery(
                    deltaLnRMSSD: log(hrv[i]) - ln.reduce(0, +) / Double(ln.count),
                    deltaRestingHR: rhr[i] - rh.reduce(0, +) / Double(rh.count), sleepPerformance: perf[i])))
            }
            days.append(d)
        }
        let c = WhoopTuningFit.fit(days: days, naps: [], strain: [])
        XCTAssertEqual(c.hrvWeight, WhoopTuning.standard.hrvWeight)
        XCTAssertEqual(c.recoveryPoints, 0)
    }

    func testSolve() {
        let x = try! XCTUnwrap(WhoopTuningFit.solve([[2, 1], [1, 3]], [5, 10]))
        XCTAssertEqual(x[0], 1, accuracy: 1e-9)
        XCTAssertEqual(x[1], 3, accuracy: 1e-9)
        XCTAssertNil(WhoopTuningFit.solve([[1, 2], [2, 4]], [1, 2]))
    }
}
