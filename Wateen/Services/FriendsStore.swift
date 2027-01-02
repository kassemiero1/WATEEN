import CryptoKit
import Foundation
import SwiftData
import UIKit
import WateenCore

/// Where the locked boxes wait for a friend's phone (friends-server/README.md). Empty until the
/// server is made: the page then says Friends isn't ready.
enum FriendsServer { static let address = "https://wateen-friends.kassemiero-a2d.workers.dev" }

/// Friends on this iPhone: who you are, your friends and what they sent (FriendsStore.kt). In a
/// folder of its own, locked with a key that stays in this iPhone's Keychain, and in no backup:
/// whoever had the files could be you. Nothing is made or sent until you ask for a code or enter one.
@MainActor
final class FriendsStore: ObservableObject {
    static let shared = FriendsStore()

    @Published private(set) var state = FriendsState()
    @Published private(set) var requests: [FriendRequest] = []
    /// What was read from the phone is here.
    @Published private(set) var loaded = false
    @Published private(set) var checked: Date?
    /// For meals and water, which the page's own database holds.
    var context: ModelContext?

    private var desk: FriendsDesk?
    /// Made-up friends for screen checks.
    private(set) var isPretend = false

    /// Ready to use: the server exists, and the numbers shown are real.
    var ready: Bool { isPretend || (!FriendsServer.address.isEmpty && !DemoMode.isOn) }
    func friend(_ id: String) -> Friend? { state.friends.first { $0.id == id } }
    func request(_ id: String) -> FriendRequest? { requests.first { $0.id == id } }

    #if DEBUG
    func pretend(_ friends: FriendsState, asking: [FriendRequest] = []) { isPretend = true; state = friends; requests = asking; loaded = true }
    #endif

    private func show(_ d: FriendsDesk) {
        if state != d.state { state = d.state }
        if requests != d.requests { requests = d.requests }
    }

    private func desk(make: Bool) throws -> FriendsDesk? {
        if let desk { return desk }
        let me: FriendIdentity
        switch FriendsFile.me.read(FriendIdentity.self) {
        case .here(let mine): me = mine
        // The file is there but can't be opened now: never make a second you over it.
        case .closed: throw FriendsError.notSaved
        case .none:
            guard make else { return nil }
            me = FriendIdentity()
            guard FriendsFile.me.write(me) else { throw FriendsError.notSaved }
        }
        let saved: FriendsState
        switch FriendsFile.friends.read(FriendsState.self) {
        case .here(let s): saved = s
        // Friends that can't be read now must not look like no friends.
        case .closed: throw FriendsError.notSaved
        case .none: saved = FriendsState()
        }
        let d = FriendsDesk(me: me, state: saved, save: { FriendsFile.friends.write($0) }, send: FriendsWire.send)
        desk = d
        show(d)
        return d
    }

    /// Reads what is saved, for the first page.
    func load() {
        guard !loaded else { return }
        if ready { _ = try? desk(make: false) }
        loaded = true
    }

    /// One thing done with the server; what was changed shows even if the rest of it failed.
    @discardableResult
    func doing<T>(_ block: @MainActor (FriendsDesk) async throws -> T) async throws -> T {
        guard ready, !isPretend, let d = try desk(make: true) else { throw FriendsError.server(0) }
        defer { show(d) }
        return try await block(d)
    }

    // MARK: Sending and reading

    private var going: Task<Void, Error>?

    /// Reads what came in, then sends each friend what is new for them. Runs once at a time, and to
    /// its end even when the page that asked is left.
    func sync() async throws {
        if let going { return try await going.value }
        let t = Task { @MainActor in try await self.round() }
        going = t
        defer { going = nil }
        try await t.value
    }

    private func round() async throws {
        guard ready, !isPretend, let d = try desk(make: false), !(d.state.friends.isEmpty && d.state.invites.isEmpty) else { return }
        defer { show(d) }
        try await d.refresh()
        show(d)
        checked = .now
        let new = try d.newAlerts()
        if !new.isEmpty { FriendAlerts.tell(new) }
        guard let days = d.state.friends.filter({ !$0.waiting }).map(\.choice.span.rawValue).max(),
              let n = await FriendNumbers.now(days: days, friends: d.state.friends, context: context) else { return }
        try await d.share(n.pack, today: n.today)
    }

    private var last = Date.distantPast, tried = Date.distantPast

    /// When the app is opened or left and when new numbers arrive, at most every 15 minutes, and a
    /// minute apart while it isn't working. What goes wrong shows on the page's own look.
    func syncIfDue(every: TimeInterval = 15 * 60) {
        let now = Date.now
        guard ready, !isPretend, going == nil, abs(now.timeIntervalSince(last)) >= every, abs(now.timeIntervalSince(tried)) >= 60 else { return }
        tried = now
        // Finish even if you leave the app right away.
        let task = UIApplication.shared.beginBackgroundTask(withName: "Friends")
        Task { @MainActor in
            if (try? await sync()) != nil { last = now }
            if task != .invalid { UIApplication.shared.endBackgroundTask(task) }
        }
    }

    private var slept: Bool?
    /// New numbers are here. Falling asleep and waking up go out within two minutes, the rest at the usual pace.
    func news(_ asleep: Bool?) {
        let turned = asleep != nil && asleep != slept
        if let asleep { slept = asleep }
        syncIfDue(every: turned ? 2 * 60 : 15 * 60)
    }

    private var soon: Task<Void, Never>?
    /// Saves what a friend may see at once, and sends it once the taps settle.
    func choose(_ id: String, _ c: ShareChoice) async throws {
        if isPretend { return }
        try await doing { try $0.choose(id, c) }
        soon?.cancel()
        soon = Task { @MainActor in
            try? await Task.sleep(nanoseconds: 1_500_000_000)
            guard !Task.isCancelled else { return }
            // One already on its way may carry the old choice.
            if let going { _ = try? await going.value }
            last = .distantPast; tried = .distantPast
            syncIfDue()
        }
    }

    /// Everything of yours off the server, then off this iPhone.
    func leave() async throws {
        try await doing { try await $0.leave() }
        for f in [FriendsFile.me, .friends, .stress] { f.delete() }
        desk = nil
    }

    /// What went wrong, in words.
    static func words(_ e: Error) -> String {
        switch e as? FriendsError {
        case .offline: tr("Couldn't reach the Friends server. Check your internet and try again.")
        case .notCode: tr("That isn't a Wateen friend code.")
        case .noInvite: tr("This code has expired or was already used. Ask for a new one.")
        case .yourself: tr("That's your own code.")
        case .already: tr("You're already connected.")
        case .full: tr("One of you already has the most friends Wateen allows.")
        case .slowDown: tr("Too many tries. Wait a few minutes and try again.")
        case .notSaved: tr("It couldn't be saved. Free some space and try again.")
        case .server, nil: tr("The Friends server answered with an error. Try again later.")
        }
    }
}

/// A file only this iPhone can open: its key never leaves the Keychain, so a copy of it says nothing.
/// Deleting Wateen deletes the files; a key left in the Keychain then opens nothing.
struct FriendsFile {
    static let me = FriendsFile(name: "me"), friends = FriendsFile(name: "friends"), stress = FriendsFile(name: "stress")
    let name: String

    enum Found<T> { case none, here(T), closed }

    private static let account = "friends-files"
    private static func key(make: Bool) -> SymmetricKey? {
        if let d = Keychain.get(account).flatMap({ Data(base64Encoded: $0) }), d.count == 32 { return SymmetricKey(data: d) }
        guard make else { return nil }
        let k = SymmetricKey(size: .bits256)
        let text = k.withUnsafeBytes { Data($0) }.base64EncodedString()
        Keychain.set(text, for: account)
        // Only one that was really kept: files locked with a lost key are lost too.
        return Keychain.get(account) == text ? k : nil
    }

    private static var folder: URL {
        var f = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("friends", isDirectory: true)
        try? FileManager.default.createDirectory(at: f, withIntermediateDirectories: true)
        // The whole folder stays out of iCloud and computer backups.
        var v = URLResourceValues(); v.isExcludedFromBackup = true
        try? f.setResourceValues(v)
        return f
    }
    private var url: URL { Self.folder.appendingPathComponent(name + ".sealed") }

    func read<T: Decodable>(_ type: T.Type) -> Found<T> {
        guard FileManager.default.fileExists(atPath: url.path) else { return .none }
        guard let key = Self.key(make: false), let box = try? AES.GCM.SealedBox(combined: Data(contentsOf: url)),
              let plain = try? AES.GCM.open(box, using: key, authenticating: Data(name.utf8)), let v = try? JSONDecoder().decode(T.self, from: plain) else { return .closed }
        return .here(v)
    }

    func write<T: Encodable>(_ v: T) -> Bool {
        // A key is made only while there is no file that another one locked.
        let first = ((try? FileManager.default.contentsOfDirectory(atPath: Self.folder.path)) ?? []).isEmpty
        guard let key = Self.key(make: first), let plain = try? JSONEncoder().encode(v),
              let box = try? AES.GCM.seal(plain, using: key, authenticating: Data(name.utf8)).combined else { return false }
        // Readable while the phone is locked: news from friends arrives then too.
        return (try? box.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])) != nil
    }

    func delete() { try? FileManager.default.removeItem(at: url) }
}

/// The way to the server: nothing is kept on the phone, and a redirect, which would carry the key
/// to another place, isn't followed.
private enum FriendsWire {
    private final class Straight: NSObject, URLSessionTaskDelegate {
        func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                        newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) { completionHandler(nil) }
    }
    private static let session: URLSession = {
        let c = URLSessionConfiguration.ephemeral
        c.urlCache = nil; c.httpCookieStorage = nil; c.timeoutIntervalForRequest = 30
        return URLSession(configuration: c, delegate: Straight(), delegateQueue: nil)
    }()

    static func send(_ method: String, _ path: String, _ secret: String, _ body: Data?) async throws -> (Int, Data) {
        guard let url = URL(string: FriendsServer.address + path) else { throw URLError(.badURL) }
        var r = URLRequest(url: url)
        r.httpMethod = method
        r.setValue("Bearer " + secret, forHTTPHeaderField: "Authorization")
        if let body { r.httpBody = body; r.setValue("application/json", forHTTPHeaderField: "Content-Type") }
        let (data, answer) = try await session.data(for: r)
        return ((answer as? HTTPURLResponse)?.statusCode ?? 0, data)
    }
}
