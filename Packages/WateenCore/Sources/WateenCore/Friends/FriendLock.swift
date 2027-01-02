#if canImport(CryptoKit)
import CommonCrypto
import CryptoKit
import Foundation
import Security

// How Friends locks things. Only standard parts, from the phone's own libraries:
// - An invitation code (8 letters and digits, 40 bits) is stretched with PBKDF2-SHA256, 200,000 rounds,
//   into a name the server can look up and a key it never sees.
// - Each person has a P-256 key. Two friends' keys give one secret (ECDH), and HKDF-SHA256 makes one
//   key for each direction from it.
// - Everything is locked with AES-256-GCM, tied to who it is from and for, so the server can neither
//   read it nor pass it off as something else.
// Ported to Kotlin in shared/friends/FriendLock.kt; the tests of both hold the same examples.

public enum FriendLockError: Error { case badKey, cannotOpen }

/// The code two people pass between them: shown as "K7RM 4XPD".
public struct FriendCode: Equatable, Sendable {
    static let letters = Array("0123456789ABCDEFGHJKMNPQRSTVWXYZ")
    public let text: String

    public init() {
        var g = SystemRandomNumberGenerator()
        text = String((0..<8).map { _ in Self.letters[Int(g.next(upperBound: UInt32(32)))] })
    }

    /// From what was typed, pasted or scanned. O, I and L are read as 0, 1 and 1; nil if it isn't a code.
    public init?(_ typed: String) {
        var s = typed.trimmingCharacters(in: .whitespacesAndNewlines)
        if let r = s.range(of: Self.link, options: [.caseInsensitive, .anchored]) { s = String(s[r.upperBound...]) }
        var out = ""
        for c in s.uppercased() where c != " " && c != "-" && c != "\u{00A0}" {
            switch c {
            case "O": out.append("0")
            case "I", "L": out.append("1")
            default:
                let plain = c.wholeNumberValue.map { Character(String($0 % 10)) } ?? c
                guard Self.letters.contains(plain) else { return nil }
                out.append(plain)
            }
        }
        guard out.count == 8 else { return nil }
        text = out
    }

    public var shown: String { "\(text.prefix(4)) \(text.suffix(4))" }
    /// What the QR code holds.
    static let link = "wateen://friend/"
    public var scanned: String { Self.link + text }

    /// Slow on purpose (about a third of a second): call it off the main thread.
    public func opened() -> (lookup: String, key: Data) {
        var out = [UInt8](repeating: 0, count: 32)
        let salt = Array("wateen-friends-invite-1".utf8), word = text.utf8.map { CChar(bitPattern: $0) }
        let r = CCKeyDerivationPBKDF(CCPBKDFAlgorithm(kCCPBKDF2), word, word.count, salt, salt.count,
                                     CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256), 200_000, &out, out.count)
        precondition(r == kCCSuccess)
        let root = SymmetricKey(data: out)
        return (FriendLock.hex(FriendLock.derive(root, "lookup", 16)), FriendLock.derive(root, "key", 32))
    }
}

/// This phone's own keys. Made once, kept in the Keychain, never sent.
public struct FriendIdentity: Codable, Equatable, Sendable {
    /// Proves to the server who is asking; the id is its SHA-256.
    public let secret: String
    let scalar: Data

    public init() {
        var b = [UInt8](repeating: 0, count: 32)
        precondition(SecRandomCopyBytes(kSecRandomDefault, b.count, &b) == errSecSuccess)
        secret = Data(b).base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
        scalar = P256.KeyAgreement.PrivateKey().rawRepresentation
    }
    init(secret: String, scalar: Data) { self.secret = secret; self.scalar = scalar }

    public var id: String { FriendLock.hex(Data(SHA256.hash(data: Data(secret.utf8)))) }
    public var publicKey: String { get throws { try key().publicKey.x963Representation.base64EncodedString() } }
    private func key() throws -> P256.KeyAgreement.PrivateKey { try P256.KeyAgreement.PrivateKey(rawRepresentation: scalar) }

    /// The secret shared with a friend. `theirs` is checked to be a real point on the curve.
    private func shared(_ theirs: String) throws -> SymmetricKey {
        guard let d = Data(base64Encoded: theirs), d.count == 65, let p = try? P256.KeyAgreement.PublicKey(x963Representation: d) else { throw FriendLockError.badKey }
        return try key().sharedSecretFromKeyAgreement(with: p).withUnsafeBytes { SymmetricKey(data: Data($0)) }
    }
    public func lock(_ plain: Data, to friend: String, key theirs: String) throws -> String {
        try FriendLock.seal(plain, FriendLock.derive(shared(theirs), "\(id)|\(friend)", 32), "box|\(id)|\(friend)")
    }
    public func open(_ box: String, from friend: String, key theirs: String) throws -> Data {
        try FriendLock.open(box, FriendLock.derive(shared(theirs), "\(friend)|\(id)", 32), "box|\(friend)|\(id)")
    }
}

enum FriendLock {
    static func hex(_ d: Data) -> String { d.map { String(format: "%02x", $0) }.joined() }

    static func derive(_ root: SymmetricKey, _ use: String, _ size: Int) -> Data {
        HKDF<SHA256>.deriveKey(inputKeyMaterial: root, salt: Data("wateen-friends-1".utf8), info: Data(use.utf8), outputByteCount: size)
            .withUnsafeBytes { Data($0) }
    }

    /// Base64 of a fresh 12-byte nonce, the locked bytes and the 16-byte tag.
    static func seal(_ plain: Data, _ key: Data, _ label: String) throws -> String {
        try AES.GCM.seal(plain, using: SymmetricKey(data: key), authenticating: Data(label.utf8)).combined!.base64EncodedString()
    }
    static func open(_ box: String, _ key: Data, _ label: String) throws -> Data {
        guard let d = Data(base64Encoded: box), let s = try? AES.GCM.SealedBox(combined: d),
              let plain = try? AES.GCM.open(s, using: SymmetricKey(data: key), authenticating: Data(label.utf8)) else { throw FriendLockError.cannotOpen }
        return plain
    }
}
#endif
