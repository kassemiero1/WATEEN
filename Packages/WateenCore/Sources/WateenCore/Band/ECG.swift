import Foundation

// MARK: - Whoop MG ECG (records R16 raw and R17 filtered)
//
// Source: NOOP docs/PROTOCOL_ECG.md (firmware 50.42.1.0), cross-checked with
// OpenStrap protocol labrador.dart. Wateen has NOT seen these on a real MG
// (Mazen owns a 5.0). What is documented:
//   - Commands 123 wrist, 124 start/stop, 125/127 save raw/filtered to
//     history, 126/139 send raw/filtered live. All take revision 1 + one byte.
//   - Records arrive as type 43 (live) or 47 (history), layout byte 9 = 16 raw
//     or 17 filtered. Byte 10 is sensor flags, not a command number.
//   - R17: exactly 240 bytes, count u16 at 32 (max 100), i16 samples at 34.
//   - R16: exactly 1,584 bytes, count u16 at 32 (max 500), 3-byte slots at 34
//     (18-bit signed + two flags), lead-off count at 1534, 11 I and 11 Q
//     halfwords at 1535 and 1557.
// What is NOT known: sample rate, volts per count, what the quality and
// classifier codes mean. So Wateen shows sample index and raw amplitude only,
// and never labels a rhythm. Wateen is not a medical device.

public enum ECGWrist: UInt8, Codable, Hashable, Sendable {
    case right = 1, left = 2
}

public enum ECGOutput: Hashable, Sendable, CaseIterable {
    case saveRaw, liveRaw, saveFiltered, liveFiltered

    public var command: UInt8 {
        switch self {
        case .saveRaw: 125
        case .liveRaw: 126
        case .saveFiltered: 127
        case .liveFiltered: 139
        }
    }
}

public struct ECGStatus: Hashable, Sendable, Codable {
    /// Byte 21. Seen 0...3; meaning unknown, kept raw.
    public let quality: UInt8
    /// Byte 22. Bit 3 is the presence indication.
    public let stateBits: UInt8
    public let classifierResult: UInt8
    public let classifierState: UInt8
    /// Byte 25, percentage-like.
    public let progress: UInt8
    public let flags: UInt8
    public let hrValue: UInt8
    /// Byte 28; always 0 on R16.
    public let hrValue2: UInt8
    public let hrvValue: UInt16

    public var present: Bool { stateBits & 0x08 != 0 }
}

public struct ECGRecord: Hashable, Sendable {
    public enum Kind: UInt8, Sendable { case raw = 16, filtered = 17 }

    public let kind: Kind
    public let live: Bool
    public let sequence: UInt32
    /// Raw timestamp words; their units are not established.
    public let timeWord: UInt32
    public let timeWord2: UInt16
    public let status: ECGStatus
    /// Raw amplitude, uncalibrated. R17: i16. R16: 18-bit signed.
    public let samples: [Int32]
    /// R16 only: per-sample flag bit 6 and the slower lead-state bit 7.
    public let flag6: [Bool]
    public let flag7: [Bool]
    public let leadOffCount: UInt8?
    public let leadI: [Int16]
    public let leadQ: [Int16]

    public static let filteredLength = 240, rawLength = 1584
    public static let filteredCapacity = 100, rawCapacity = 500

    /// Nil for anything that isn't an exact, in-bounds R16/R17 frame.
    /// The assembler has already checked both CRCs.
    public init?(_ p: WhoopPacket) {
        guard p.type == 43 || p.type == 47, let kind = Kind(rawValue: p.seq) else { return nil }
        let r = p.raw
        // NOOP documents exact lengths (240 / 1,584); OpenStrap only requires
        // the counted samples to fit. Accept either, never read past the end.
        guard r.count >= 38 else { return nil }
        let count = Int(r.u16(at: 32))
        switch kind {
        case .filtered:
            guard count <= Self.filteredCapacity, r.count >= 34 + 2 * count + 4 else { return nil }
        case .raw:
            guard count <= Self.rawCapacity, r.count >= Self.rawLength else { return nil }
        }

        self.kind = kind
        live = p.type == 43
        sequence = r.u32(at: 11)
        timeWord = r.u32(at: 15)
        timeWord2 = r.u16(at: 19)
        status = ECGStatus(quality: r[21], stateBits: r[22], classifierResult: r[23], classifierState: r[24],
                           progress: r[25], flags: r[26], hrValue: r[27], hrValue2: r[28], hrvValue: r.u16(at: 29))

        switch kind {
        case .filtered:
            samples = (0..<count).map { Int32(Int16(bitPattern: r.u16(at: 34 + 2 * $0))) }
            flag6 = []; flag7 = []
            leadOffCount = nil; leadI = []; leadQ = []
        case .raw:
            var s: [Int32] = [], f6: [Bool] = [], f7: [Bool] = []
            s.reserveCapacity(count)
            for i in 0..<count {
                let o = 34 + 3 * i
                let (v, a, b) = Self.decode18(r[o], r[o + 1], r[o + 2])
                s.append(v); f6.append(a); f7.append(b)
            }
            samples = s; flag6 = f6; flag7 = f7
            leadOffCount = r[1534]
            leadI = (0..<11).map { Int16(bitPattern: r.u16(at: 1535 + 2 * $0)) }
            leadQ = (0..<11).map { Int16(bitPattern: r.u16(at: 1557 + 2 * $0)) }
        }
    }

    /// One R16 slot: raw18 = (b0 & 3) << 16 | b1 << 8 | b2, two's complement
    /// over 18 bits; bits 6 and 7 of b0 are flags, bits 2-5 reserved.
    public static func decode18(_ b0: UInt8, _ b1: UInt8, _ b2: UInt8) -> (Int32, Bool, Bool) {
        var v = Int32(b0 & 0x03) << 16 | Int32(b1) << 8 | Int32(b2)
        if v >= 131_072 { v -= 262_144 }
        return (v, (b0 >> 6) & 1 == 1, (b0 >> 7) & 1 == 1)
    }
}

/// The documented order for one ECG reading, and the cleanup. Serialize
/// sessions: never send a second start before the first is stopped, and never
/// resend start on reconnect.
public enum ECGSessionPlan {
    public static func start(wrist: ECGWrist, outputs: [ECGOutput] = [.liveFiltered, .saveRaw]) -> [BandCommand] {
        [.ecgWrist(wrist)] + outputs.map { .ecgOutput($0, on: true) } + [.ecgGeneration(on: true)]
    }

    public static func stop(outputs: [ECGOutput] = [.liveFiltered, .saveRaw]) -> [BandCommand] {
        [.ecgGeneration(on: false)] + outputs.map { .ecgOutput($0, on: false) }
    }
}

/// What actually happened in an ECG session, kept apart on purpose.
public enum ECGSessionOutcome: Equatable, Sendable {
    case notMG
    /// Not connected, listening-only (benchmark) mode, or no reply in time.
    case notReady
    case wristRefused
    case startRefused
    /// The band said OK but no valid ECG records came.
    case acknowledgedNoData
    case receiving(records: Int)
    case stopped(records: Int)
}
