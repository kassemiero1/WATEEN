#if canImport(CryptoKit)
import CryptoKit
import Foundation

// Friends' bookkeeping: inviting, answering, sending and reading. The network, the saving and the clock
// are handed in, so all of it is tested without them. Ported to Kotlin in shared/friends/FriendsDesk.kt.

/// Who someone is, locked with the code they share.
struct FriendCard: Codable, Equatable {
    var v: Int = 1
    var id: String
    var key: String
    var name: String
}

public struct Friend: Codable, Equatable, Identifiable, Sendable {
    public let id: String
    let key: String
    /// As they wrote it, until their first pack brings a newer one.
    public var name: String
    /// They haven't said yes yet.
    public var waiting: Bool
    public var choice: ShareChoice
    public var pack: FriendPack?
    /// What was last sent, to send only what changed.
    var sentMark: String?
    var sentAt: Double?
    /// Their alerts you don't want.
    public var hushed: [HealthAlert] = []
    /// The ones already shown ("kind|day").
    var told: [String] = []
}

public struct FriendInvite: Codable, Equatable, Sendable {
    public let code: String
    public let expires: Double
    let lookup: String
    let key: Data
}

/// Someone who used this phone's code.
public struct FriendRequest: Codable, Equatable, Identifiable, Sendable {
    public let id: String
    let key: String
    public let name: String
}

/// Someone whose code was entered, before anything is sent to them.
public struct FriendFound: Equatable, Sendable {
    public let name: String
    let id: String
    let key: String
    let lookup: String
    let codeKey: Data
}

public struct FriendsState: Codable, Equatable, Sendable {
    public var friends: [Friend] = []
    public var invites: [FriendInvite] = []
    /// The server's time of the newest pack read.
    var since: Double = 0
    public init() {}
}

public enum FriendsError: Error, Equatable {
    case offline, notCode, noInvite, yourself, already, full, slowDown, server(Int), notSaved
}

@MainActor
public final class FriendsDesk {
    /// Method, path and body to the server's status and answer. Throws when it can't be reached.
    public typealias Send = (_ method: String, _ path: String, _ secret: String, _ body: Data?) async throws -> (Int, Data)

    public private(set) var state: FriendsState
    public private(set) var requests: [FriendRequest] = []
    private let me: FriendIdentity
    private let send: Send
    /// False when it couldn't be saved; the change is then not kept either.
    private let save: (FriendsState) -> Bool
    private let now: () -> Double
    /// Goes up with every change a person makes: an answer asked for before it is out of date.
    private var turn = 0

    public init(me: FriendIdentity, state: FriendsState, now: @escaping () -> Double = { (Date().timeIntervalSince1970 * 1000).rounded() },
                save: @escaping (FriendsState) -> Bool, send: @escaping Send) {
        self.me = me; self.state = state; self.now = now; self.save = save; self.send = send
    }

    private func change(_ edit: (inout FriendsState) -> Void) throws {
        var s = state
        edit(&s)
        guard s != state else { return }
        guard save(s) else { throw FriendsError.notSaved }
        state = s
    }

    @discardableResult
    private func ask(_ method: String, _ path: String, _ body: [String: String]? = nil) async throws -> Data {
        let data = try body.map { try JSONEncoder().encode($0) }
        let code: Int, answer: Data
        do { (code, answer) = try await send(method, path, me.secret, data) } catch { throw FriendsError.offline }
        guard !(200..<300).contains(code) else { return answer }
        struct Why: Decodable { let error: String }
        switch (try? JSONDecoder().decode(Why.self, from: answer))?.error {
        case "no-invite", "no-request": throw FriendsError.noInvite
        case "yourself": throw FriendsError.yourself
        case "already": throw FriendsError.already
        case "full": throw FriendsError.full
        case "slow-down": throw FriendsError.slowDown
        default: throw FriendsError.server(code)
        }
    }

    private func card(_ name: String) throws -> Data {
        try JSONEncoder().encode(FriendCard(id: me.id, key: me.publicKey, name: FriendText.clean(name)))
    }
    private static func read(_ box: String, _ key: Data, _ label: String) -> FriendCard? {
        guard let d = try? FriendLock.open(box, key, label), var c = try? JSONDecoder().decode(FriendCard.self, from: d) else { return nil }
        c.name = FriendText.clean(c.name)
        return c
    }

    // MARK: Inviting

    /// The code that still works, or a new one.
    public func invite(name: String) async throws -> FriendInvite {
        if let open = state.invites.last(where: { $0.expires > now() + 3_600_000 }) { return open }
        return try await newInvite(name: name)
    }
    public func newInvite(name: String) async throws -> FriendInvite {
        let code = FriendCode()
        let (lookup, key) = await Task.detached { code.opened() }.value
        struct Made: Decodable { let expires: Double }
        let made = try JSONDecoder().decode(Made.self, from: await ask("PUT", "/v1/invite", ["lookup": lookup, "box": FriendLock.seal(card(name), key, "invite|\(lookup)")]))
        let i = FriendInvite(code: code.text, expires: made.expires, lookup: lookup, key: key)
        // Kept a month past its day: someone may have answered it on the last one.
        try change { s in s.invites = s.invites.filter { $0.expires > now() - 31 * 86_400_000 } + [i] }
        return i
    }

    /// Who a code belongs to. Nothing is sent to them yet.
    public func find(_ typed: String) async throws -> FriendFound {
        guard let code = FriendCode(typed) else { throw FriendsError.notCode }
        let (lookup, key) = await Task.detached { code.opened() }.value
        struct Box: Decodable { let box: String }
        let b = try JSONDecoder().decode(Box.self, from: await ask("GET", "/v1/invite/\(lookup)"))
        guard let c = Self.read(b.box, key, "invite|\(lookup)") else { throw FriendsError.noInvite }
        if c.id == me.id { throw FriendsError.yourself }
        if let f = state.friends.first(where: { $0.id == c.id }), !f.waiting { throw FriendsError.already }
        return FriendFound(name: c.name, id: c.id, key: c.key, lookup: lookup, codeKey: key)
    }

    /// Asks them, with what they will see once they say yes.
    public func request(_ f: FriendFound, name: String, choice: ShareChoice) async throws {
        turn += 1
        let body = ["lookup": f.lookup, "box": try FriendLock.seal(card(name), f.codeKey, "request|\(f.lookup)")]
        do { try await ask("POST", "/v1/request", body) } catch FriendsError.already {
            // Friends on the server but not on this phone (the app was deleted): start again.
            try await ask("DELETE", "/v1/friend/\(f.id)")
            try await ask("POST", "/v1/request", body)
        }
        turn += 1
        try change { s in
            s.friends.removeAll { $0.id == f.id }
            s.friends.append(Friend(id: f.id, key: f.key, name: f.name, waiting: true, choice: choice, pack: nil, sentMark: nil, sentAt: nil))
        }
    }

    // MARK: Answering

    public func accept(_ r: FriendRequest, choice: ShareChoice) async throws {
        turn += 1
        try await ask("POST", "/v1/accept", ["from": r.id])
        turn += 1
        requests.removeAll { $0.id == r.id }
        try change { s in
            s.friends.removeAll { $0.id == r.id }
            s.friends.append(Friend(id: r.id, key: r.key, name: r.name, waiting: false, choice: choice, pack: nil, sentMark: nil, sentAt: nil))
        }
    }
    public func decline(_ r: FriendRequest) async throws {
        turn += 1
        try await ask("POST", "/v1/decline", ["from": r.id])
        turn += 1
        requests.removeAll { $0.id == r.id }
    }

    // MARK: Friends

    /// Saved at once; the next send carries it.
    public func choose(_ id: String, _ c: ShareChoice) throws {
        turn += 1
        try change { s in if let i = s.friends.firstIndex(where: { $0.id == id }) { s.friends[i].choice = c } }
    }
    public func remove(_ id: String) async throws {
        turn += 1
        try await ask("DELETE", "/v1/friend/\(id)")
        turn += 1
        try change { s in s.friends.removeAll { $0.id == id } }
    }
    /// Everything of this person's off the server, then off this phone.
    public func leave() async throws {
        turn += 1
        try await ask("DELETE", "/v1/me")
        turn += 1
        requests = []
        try change { $0 = FriendsState() }
    }

    // MARK: Reading

    private struct Inbox: Decodable {
        struct Ask: Decodable { let from: String, lookup: String, box: String }
        struct Box: Decodable { let from: String, box: String, updated: Double }
        let requests: [Ask], sent: [String], friends: [String], boxes: [Box], more: Bool
    }

    public func refresh() async throws {
        for _ in 0..<20 {
            let t = turn
            let inbox = try JSONDecoder().decode(Inbox.self, from: await ask("GET", "/v1/inbox?since=\(Int(state.since))"))
            // Something was changed here meanwhile: this answer no longer fits.
            guard t == turn else { continue }
            requests = inbox.requests.compactMap { r in
                guard let i = state.invites.first(where: { $0.lookup == r.lookup }),
                      let c = Self.read(r.box, i.key, "request|\(r.lookup)"), c.id == r.from else { return nil }
                return FriendRequest(id: c.id, key: c.key, name: c.name)
            }
            try change { s in
                // Not friends any more, or a request they turned down.
                s.friends.removeAll { f in !inbox.friends.contains(f.id) && !(f.waiting && inbox.sent.contains(f.id)) }
                for i in s.friends.indices where inbox.friends.contains(s.friends[i].id) { s.friends[i].waiting = false }
                for b in inbox.boxes {
                    s.since = max(s.since, b.updated)
                    guard let i = s.friends.firstIndex(where: { $0.id == b.from }),
                          let d = try? me.open(b.box, from: b.from, key: s.friends[i].key),
                          let p = (try? JSONDecoder().decode(FriendPack.self, from: d))?.checked(),
                          p.sent > s.friends[i].pack?.sent ?? 0 else { continue }
                    s.friends[i].pack = p
                    if !p.name.isEmpty { s.friends[i].name = p.name }
                }
            }
            if !inbox.more { return }
        }
    }

    // MARK: Alerts

    /// Which of a friend's alerts show on this phone. Nothing is sent: they aren't told.
    public func hush(_ id: String, _ kinds: [HealthAlert]) throws {
        try change { s in if let i = s.friends.firstIndex(where: { $0.id == id }) { s.friends[i].hushed = HealthAlert.allCases.filter(kinds.contains) } }
    }

    /// The alerts that came in and weren't shown yet, each only once. Ones you don't want, and ones older than
    /// two days, pass by silently.
    public func newAlerts() throws -> [(friend: Friend, alert: FriendAlert)] {
        var out: [(friend: Friend, alert: FriendAlert)] = []
        let day = Int(now() / 86_400_000)
        // Saved first: one that can't be marked as shown would come back every few minutes.
        try change { s in
            for i in s.friends.indices {
                let f = s.friends[i]
                for a in f.pack?.alerts ?? [] where !s.friends[i].told.contains("\(a.kind)|\(a.day)") {
                    s.friends[i].told.append("\(a.kind)|\(a.day)")
                    if let k = a.about, !f.hushed.contains(k), let d = FriendDay.number(a.day), d >= day - 1 { out.append((f, a)) }
                }
                if s.friends[i].told.count > 100 { s.friends[i].told.removeFirst(s.friends[i].told.count - 100) }
            }
        }
        return out
    }

    // MARK: Sending

    /// Sends each friend what they may see, if it changed or is a week old (the server forgets what nobody renews).
    /// True when every friend is up to date.
    @discardableResult
    public func share(_ whole: FriendPack, today: String) async throws -> Bool {
        let encoder = JSONEncoder()
        encoder.outputFormatting = .sortedKeys
        var failed: Error?
        for id in state.friends.filter({ !$0.waiting }).map(\.id) {
            guard let f = state.friends.first(where: { $0.id == id }), !f.waiting else { continue }
            let mark = FriendLock.hex(Data(SHA256.hash(data: try encoder.encode(whole.allowed(f.choice, today: today, sent: 0)))))
            if mark == f.sentMark, let at = f.sentAt, now() - at < 7 * 86_400_000, at <= now() { continue }
            let at = max(now(), (f.sentAt ?? 0) + 1)
            do {
                let box = try me.lock(encoder.encode(whole.allowed(f.choice, today: today, sent: at)), to: id, key: f.key)
                try await ask("PUT", "/v1/box/\(id)", ["box": box])
                // If the choice changed while it was on its way, the mark no longer fits and it goes again.
                try change { s in if let i = s.friends.firstIndex(where: { $0.id == id }) { s.friends[i].sentMark = mark; s.friends[i].sentAt = at } }
            } catch { failed = error }
        }
        if let failed { throw failed }
        return true
    }
}
#endif
