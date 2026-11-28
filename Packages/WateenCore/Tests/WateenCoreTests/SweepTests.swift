import XCTest
@testable import WateenCore

final class SweepTests: XCTestCase {
    func testBigBatchHasUniqueIDs() {
        let lists: [[String]] = [
            HRVMethods.all.map { $0.0.id }, RHRMethods.all.map { $0.0.id }, SleepMethods.all.map { $0.0.id },
            RecoveryMethods.all.map { $0.0.id }, StrainMethods.all.map { $0.0.id }, RespMethods.all.map { $0.0.id },
            TempMethods.all.map { $0.0.id }, CalorieMethods.all.map { $0.0.id }
        ]
        for ids in lists {
            XCTAssertEqual(Set(ids).count, ids.count, "duplicate id in \(ids.first ?? "")")
            XCTAssertFalse(ids.contains { $0.hasSuffix(Calibration.suffix) })
        }
        XCTAssertGreaterThan(HRVMethods.all.count, 60)
        XCTAssertGreaterThan(RecoveryMethods.all.count, 60)
        XCTAssertGreaterThan(lists.reduce(0) { $0 + $1.count }, 250)
    }

    func testCalibrationFitsLine() {
        let x: [Double] = [40, 50, 60, 70, 80]
        let y: [Double] = x.map { (v: Double) -> Double in 5 + 1.2 * v }
        let f = Calibration.fit(x, y)
        XCTAssertNotNil(f)
        XCTAssertEqual(f?.a ?? 0, 5, accuracy: 0.001)
        XCTAssertEqual(f?.b ?? 0, 1.2, accuracy: 0.001)
    }
}
