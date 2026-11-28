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

    func testHoldoutAndSimplerWinner() {
        let start: Date = Date(timeIntervalSince1970: 1_800_000_000)
        let rows: [NightValues] = (0..<20).map { (i: Int) -> NightValues in
            let ref: Double = 50 + Double(i % 5)
            return NightValues(day: start.addingTimeInterval(Double(i) * 86_400), reference: ref,
                               values: ["hrv.wateen.1": ref + 2, "hrv.sweep.x": ref + 1.9])
        }
        let test: Set<Date> = Holdout.testDays(rows)
        XCTAssertEqual(test.count, 5)
        func score(_ id: String) -> VersionScore {
            let d: [Double] = rows.filter { !test.contains($0.day) }.map { $0.values[id]! - $0.reference! }
            var v = VersionScore(info: MethodInfo(id: id, name: id, version: "1", note: ""), pairs: d.count,
                                 miss: Stats.mean(d.map(abs)), bias: Stats.mean(d), kappa: nil)
            v.missSE = 0.2
            v.testPairs = 5
            return v
        }
        let board = MetricBoard(metric: .hrv, versions: [score("hrv.sweep.x"), score("hrv.wateen.1")], nights: rows)
        // The sweep is 0.1 closer, inside the noise, so the hand-written version wins.
        XCTAssertEqual(board.winner?.info.id, "hrv.wateen.1")
    }

    func testScoresExportHasHeaderAndRows() {
        let day: Date = Date(timeIntervalSince1970: 1_800_000_000)
        let rows: [NightValues] = [NightValues(day: day, reference: 55, values: ["hrv.wateen.1": 57])]
        let v = VersionScore(info: MethodInfo(id: "hrv.wateen.1", name: "Wateen, v1", version: "1", note: ""),
                             pairs: 1, miss: 2, bias: 2, kappa: nil)
        let csv: String = ScoresExport.csv(boards: [MetricBoard(metric: .hrv, versions: [v], nights: rows)],
                                           inUse: [.hrv: "hrv.wateen.1"], timeZone: TimeZone(identifier: "Asia/Riyadh")!)
        let lines: [String] = csv.split(separator: "\n").map(String.init)
        XCTAssertEqual(lines.count, 3)
        XCTAssertTrue(lines[1].hasPrefix("version,hrv,"))
        XCTAssertTrue(lines[1].contains("\"Wateen, v1\""))
        XCTAssertTrue(lines[2].hasPrefix("night,hrv,"))
        XCTAssertTrue(lines[2].contains(",57,55,"))
    }
}
