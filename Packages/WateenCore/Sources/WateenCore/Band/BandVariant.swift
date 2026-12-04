import Foundation

// MARK: - Whoop 5.0 or Whoop MG
//
// Both use the same fd4b0001 service, the same CLIENT_HELLO and the same
// Format 1 framing, so pairing, history and live heart rate are one code path.
// What differs is hardware: the MG has the ECG clasp (ECG records R16/R17).
//
// Signals, from the public research (NOOP docs/PROTOCOL_WHOOP5.md, OpenStrap
// protocol Gen5HelloInfo; firmware 50.41 to 50.42). None is verified on an MG
// by Wateen, because Mazen owns a 5.0:
//   Device Information model (0x2A24) "MG"             -> MG
//   Device Information serial (0x2A25) prefix "5AM"    -> MG, "5AG" -> 5.0
//   Device Information hardware (0x2A27) has "WG50"    -> 5.0
//   GET_HELLO revision 1, u32 at body 87 ("optical")   -> 0..<38 MG, 48..<86 5.0
// NOOP notes one MG seen with a different serial prefix and hardware revision,
// so a missing signal never proves "not MG", and conflicting signals leave the
// variant unknown. ECG is only offered when the variant is MG.

public enum BandVariant: String, Codable, Hashable, Sendable {
    case whoop5, mg, unknown

    public var displayName: String {
        switch self {
        case .whoop5: "Whoop 5.0"
        case .mg: "Whoop MG"
        case .unknown: "Whoop"
        }
    }

    /// The ECG clasp is MG only.
    public var hasECG: Bool { self == .mg }
}

public struct BandVariantDetector: Hashable, Sendable {
    public enum Vote: Hashable, Sendable { case whoop5, mg }

    public private(set) var model: Vote?
    public private(set) var serial: Vote?
    public private(set) var hardware: Vote?
    public private(set) var hello: Vote?

    public init() {}

    public mutating func modelNumber(_ s: String?) {
        guard let s = s?.trimmingCharacters(in: .whitespacesAndNewlines).uppercased(), !s.isEmpty else { return }
        // "MG" on the MG. A 5.0's model string isn't documented, so it never votes 5.0.
        if s == "MG" || s.hasSuffix(" MG") || s.hasPrefix("MG ") || s.contains("WHOOP MG") { model = .mg }
    }

    public mutating func serialNumber(_ s: String?) {
        guard let s = s?.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() else { return }
        if s.hasPrefix("5AM") { serial = .mg } else if s.hasPrefix("5AG") { serial = .whoop5 }
    }

    public mutating func hardwareRevision(_ s: String?) {
        // No MG hardware token is known, so this only ever votes 5.0.
        if let s, s.uppercased().contains("WG50") { hardware = .whoop5 }
    }

    public mutating func helloInfo(_ h: HelloInfo) {
        guard h.revision == 1, let o = h.opticalDiscriminator else { return }
        if (0..<38).contains(o) { hello = .mg } else if (48..<86).contains(o) { hello = .whoop5 }
    }

    public var votes: [Vote] { [model, serial, hardware, hello].compactMap { $0 } }

    /// MG or 5.0 only when every signal that spoke agrees.
    public var variant: BandVariant {
        let v = Set(votes)
        if v == [.mg] { return .mg }
        if v == [.whoop5] { return .whoop5 }
        return .unknown
    }

    /// Short, identifier-free reasons, for diagnostics.
    public var evidence: [String] {
        var out: [String] = []
        if let model { out.append("model: \(model == .mg ? "MG" : "5.0")") }
        if let serial { out.append("serial prefix: \(serial == .mg ? "5AM" : "5AG")") }
        if let hardware { out.append("hardware: \(hardware == .mg ? "MG" : "WG50")") }
        if let hello { out.append("hello optical id: \(hello == .mg ? "MG range" : "5.0 range")") }
        return out
    }
}
