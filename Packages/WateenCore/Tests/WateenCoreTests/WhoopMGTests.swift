import XCTest
@testable import WateenCore

/// Constructed frames only: no real MG capture exists in this project.
final class BandVariantTests: XCTestCase {
    private func hello(revision: UInt8 = 1, optical: UInt32) -> HelloInfo {
        var b = [UInt8](repeating: 0, count: 104)
        b[0] = revision
        withUnsafeBytes(of: optical.littleEndian) { for (i, x) in $0.enumerated() { b[87 + i] = x } }
        b[91] = 50; b[92] = 42; b[93] = 1; b[94] = 0
        return HelloInfo(body: b)
    }

    func testHelloOpticalRanges() {
        var d = BandVariantDetector(); d.helloInfo(hello(optical: 0)); XCTAssertEqual(d.variant, .mg)
        d = BandVariantDetector(); d.helloInfo(hello(optical: 37)); XCTAssertEqual(d.variant, .mg)
        d = BandVariantDetector(); d.helloInfo(hello(optical: 38)); XCTAssertEqual(d.variant, .unknown)
        d = BandVariantDetector(); d.helloInfo(hello(optical: 82)); XCTAssertEqual(d.variant, .whoop5)
        d = BandVariantDetector(); d.helloInfo(hello(revision: 3, optical: 0)); XCTAssertEqual(d.variant, .unknown)
        XCTAssertEqual(hello(optical: 0).firmware, "50.42.1.0")
    }

    func testDeviceInformation() {
        var d = BandVariantDetector()
        d.serialNumber("5AG1234567"); d.hardwareRevision("WG50-B")
        XCTAssertEqual(d.variant, .whoop5)
        d = BandVariantDetector(); d.modelNumber("MG"); d.serialNumber("5AM0000000")
        XCTAssertEqual(d.variant, .mg)
        XCTAssertTrue(d.variant.hasECG)
    }

    func testConflictIsUnknown() {
        var d = BandVariantDetector()
        d.serialNumber("5AM0000000"); d.hardwareRevision("WG50")
        XCTAssertEqual(d.variant, .unknown)
        XCTAssertFalse(d.variant.hasECG)
        XCTAssertEqual(BandVariantDetector().variant, .unknown)
    }
}

final class ECGTests: XCTestCase {
    /// Wraps an inner record (from byte 8) in a Format 1 frame and runs it
    /// through the assembler, so both CRCs are real.
    private func frame(type: UInt8, layout: UInt8, totalLength: Int, fill: (inout [UInt8]) -> Void) -> WhoopPacket? {
        var f = [UInt8](repeating: 0, count: totalLength)
        f[0] = 0xAA; f[1] = 0x01
        let declared = UInt16(totalLength - 8)
        f[2] = UInt8(declared & 0xFF); f[3] = UInt8(declared >> 8)
        f[4] = 0x01; f[5] = 0x00
        let c16 = WhoopFrame.crc16Modbus(Array(f[0..<6]))
        f[6] = UInt8(c16 & 0xFF); f[7] = UInt8(c16 >> 8)
        f[8] = type; f[9] = layout
        fill(&f)
        let c32 = WhoopFrame.crc32(Array(f[8..<(totalLength - 4)]))
        for i in 0..<4 { f[totalLength - 4 + i] = UInt8((c32 >> (8 * UInt32(i))) & 0xFF) }
        var a = FrameAssembler()
        return a.feed(f).first
    }

    func testDecode18() {
        XCTAssertEqual(ECGRecord.decode18(0x01, 0xFF, 0xFF).0, 131_071)
        XCTAssertEqual(ECGRecord.decode18(0x02, 0x00, 0x00).0, -131_072)
        XCTAssertEqual(ECGRecord.decode18(0x03, 0xFF, 0xFF).0, -1)
        let (v, f6, f7) = ECGRecord.decode18(0xC0, 0x00, 0x05)
        XCTAssertEqual(v, 5); XCTAssertTrue(f6); XCTAssertTrue(f7)
        // Reserved bits 2-5 don't change the value.
        XCTAssertEqual(ECGRecord.decode18(0x3C, 0x00, 0x05).0, 5)
    }

    func testFilteredR17() throws {
        let p = try XCTUnwrap(frame(type: 43, layout: 17, totalLength: 240) { f in
            f[21] = 2; f[22] = 0x08
            f[32] = 3; f[33] = 0
            let s: [Int16] = [-2, 0, 300]
            for (i, v) in s.enumerated() {
                let u = UInt16(bitPattern: v); f[34 + 2 * i] = UInt8(u & 0xFF); f[35 + 2 * i] = UInt8(u >> 8)
            }
        })
        let e = try XCTUnwrap(ECGRecord(p))
        XCTAssertEqual(e.kind, .filtered)
        XCTAssertTrue(e.live)
        XCTAssertEqual(e.samples, [-2, 0, 300])
        XCTAssertEqual(e.status.quality, 2)
        XCTAssertTrue(e.status.present)
    }

    func testCountsOverCapacityAreRejected() throws {
        let p = try XCTUnwrap(frame(type: 47, layout: 17, totalLength: 240) { f in f[32] = 101 })
        XCTAssertNil(ECGRecord(p))
        let r = try XCTUnwrap(frame(type: 47, layout: 16, totalLength: 1584) { f in f[32] = 0xF5; f[33] = 0x01 })  // 501
        XCTAssertNil(ECGRecord(r))
    }

    func testRawR16() throws {
        let p = try XCTUnwrap(frame(type: 47, layout: 16, totalLength: 1584) { f in
            f[32] = 2
            f[34] = 0x02; f[35] = 0x00; f[36] = 0x00        // -131072
            f[37] = 0x40; f[38] = 0x00; f[39] = 0x07        // 7, flag6
            f[1534] = 10
            f[1535] = 0xFF; f[1536] = 0xFF                  // I[0] = -1
        })
        let e = try XCTUnwrap(ECGRecord(p))
        XCTAssertEqual(e.kind, .raw)
        XCTAssertFalse(e.live)
        XCTAssertEqual(e.samples, [-131_072, 7])
        XCTAssertEqual(e.flag6, [false, true])
        XCTAssertEqual(e.leadOffCount, 10)
        XCTAssertEqual(e.leadI.first, -1)
        XCTAssertEqual(e.leadI.count, 11)
        XCTAssertEqual(e.leadQ.count, 11)
    }

    func testOtherType43IsNotECG() throws {
        let p = try XCTUnwrap(frame(type: 43, layout: 21, totalLength: 240) { _ in })
        XCTAssertNil(ECGRecord(p))
    }

    func testSessionPlan() {
        let start = ECGSessionPlan.start(wrist: .left)
        XCTAssertEqual(start.map(\.number), [123, 139, 125, 124])
        XCTAssertEqual(start.map(\.body), [[1, 2], [1, 1], [1, 1], [1, 2]])
        let stop = ECGSessionPlan.stop()
        XCTAssertEqual(stop.map(\.number), [124, 139, 125])
        XCTAssertEqual(stop.map(\.body), [[1, 1], [1, 0], [1, 0]])
    }
}
