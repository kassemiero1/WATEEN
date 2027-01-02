#if canImport(CryptoKit)
import CryptoKit
import XCTest
@testable import WateenCore

/// friends-server/worker.js in short, for tests without a network. Its own tests check the real one.
@MainActor private final class SmallServer {
    struct Ask { let owner, from, lookup, box: String }
    struct Box { let from, to, box: String; let at: Int }
    var invites: [String: (owner: String, box: String)] = [:], asks: [Ask] = [], links = Set<[String]>(), boxes: [Box] = []
    var down = false, clock = 1000, puts = 0, seen = ""
    var during: (() async -> Void)?

    func answer(_ method: String, _ path: String, _ secret: String, _ body: Data?) async throws -> (Int, Data) {
        if down { throw URLError(.notConnectedToInternet) }
        seen += path + (body.map { String(decoding: $0, as: UTF8.self) } ?? "")
        let me = FriendLock.hex(Data(SHA256.hash(data: Data(secret.utf8))))
        let d = try body.map { try JSONDecoder().decode([String: String].self, from: $0) } ?? [:]
        let parts = path.split(separator: "?"), last = String(parts[0].split(separator: "/").last!)
        func ok(_ o: [String: Any] = [:]) -> (Int, Data) { (200, try! JSONSerialization.data(withJSONObject: o)) }
        func no(_ code: Int, _ why: String) -> (Int, Data) { (code, Data("{\"error\":\"\(why)\"}".utf8)) }
        func drop(_ other: String) {
            links.remove([me, other]); links.remove([other, me])
            boxes.removeAll { ($0.from == me && $0.to == other) || ($0.from == other && $0.to == me) }
        }
        switch String(parts[0]) {
        case "/v1/invite": invites[d["lookup"]!] = (me, d["box"]!); return ok(["expires": clock + 86_400_000])
        case let p where p.hasPrefix("/v1/invite/"): return invites[last].map { ok(["box": $0.box]) } ?? no(404, "no-invite")
        case "/v1/request":
            guard let i = invites[d["lookup"]!] else { return no(404, "no-invite") }
            if links.contains([me, i.owner]) { return no(409, "already") }
            invites[d["lookup"]!] = nil
            asks.append(Ask(owner: i.owner, from: me, lookup: d["lookup"]!, box: d["box"]!)); return ok()
        case "/v1/accept", "/v1/decline":
            let from = d["from"]!
            guard asks.contains(where: { $0.owner == me && $0.from == from }) else { return no(404, "no-request") }
            asks.removeAll { $0.owner == me && $0.from == from }
            if last == "accept" { links.insert([me, from]); links.insert([from, me]) }
            return ok()
        case "/v1/inbox":
            let since = Int(parts[1].dropFirst(6))!
            let out = ok(["requests": asks.filter { $0.owner == me }.map { ["from": $0.from, "lookup": $0.lookup, "box": $0.box] },
                          "sent": asks.filter { $0.from == me }.map(\.owner), "friends": links.filter { $0[0] == me }.map { $0[1] },
                          "boxes": boxes.filter { $0.to == me && $0.at > since }.map { ["from": $0.from, "box": $0.box, "updated": $0.at] as [String: Any] }, "more": false])
            if let run = during { during = nil; await run() }
            return out
        case let p where p.hasPrefix("/v1/box/"):
            guard links.contains([me, last]) else { return no(403, "not-friends") }
            puts += 1; clock += 1
            boxes.removeAll { $0.from == me && $0.to == last }
            boxes.append(Box(from: me, to: last, box: d["box"]!, at: clock)); return ok()
        case let p where p.hasPrefix("/v1/friend/"): drop(last); return ok()
        case "/v1/me":
            for l in links where l[0] == me { drop(l[1]) }
            asks.removeAll { $0.owner == me || $0.from == me }; invites = invites.filter { $0.value.owner != me }; return ok()
        default: return no(404, "no-route")
        }
    }
}

@MainActor private final class Phone {
    let server: SmallServer, name: String, me = FriendIdentity()
    var saved = FriendsState(), time = 1_800_000_000_000.0, canSave = true
    lazy var desk = open()
    init(_ server: SmallServer, _ name: String) { self.server = server; self.name = name }
    func open() -> FriendsDesk {
        FriendsDesk(me: me, state: saved, now: { self.time }, save: { s in
            if self.canSave { self.saved = try! JSONDecoder().decode(FriendsState.self, from: JSONEncoder().encode(s)) }
            return self.canSave
        }, send: { try await self.server.answer($0, $1, $2, $3) })
    }
}

@MainActor final class FriendsTests: XCTestCase {
    private static let today = "2027-01-02"
    private static func day(_ d: String) -> FriendDay {
        var f = FriendDay(day: d)
        f.sleepScore = 88; f.asleep = 438; f.awake = 28; f.light = 224; f.deep = 93; f.rem = 121; f.bed = "23:42"; f.wake = "07:28"; f.recovery = 81; f.strain = 9.4
        f.activities = [FriendActivity(id: "running", name: "Running", at: "17:10", minutes: 42, strain: 8.1)]
        f.hrv = 68; f.restingHR = 54; f.stress = 1.2; f.steps = 6120; f.burned = 1480; f.journal = [FriendAnswer(title: "Caffeine", yes: true)]
        f.eaten = 2100; f.protein = 130; f.carbs = 210; f.fat = 70; f.water = 2250; f.caffeine = 120; f.cycleDay = 12; f.cyclePhase = "follicular"; f.weight = 71.5
        return f
    }
    private let whole = FriendPack(name: "Sara", age: 26.4, labs: [FriendLab(id: "ferritin", value: 44, unit: "ng/mL", day: "2026-12-01")],
                                   days: (1...40).map { day($0 <= 31 ? String(format: "2026-12-%02d", $0) : String(format: "2027-01-%02d", $0 - 31)) },
                                   now: FriendNow(asleep: true, since: 1_798_850_000_000, at: 1_798_860_000_000),
                                   alerts: [FriendAlert(kind: .skinTemp, day: "2027-01-02", high: true, big: true, value: 1.2, low: -0.3, top: 0.3),
                                            FriendAlert(kind: .hrv, day: "2027-01-02", high: false, big: false, value: 41, low: 48, top: 60),
                                            FriendAlert(kind: .recovery, day: "2027-01-02", high: false, big: true, value: 21)])

    private func pair(_ server: SmallServer, gives: ShareChoice = ShareChoice()) async throws -> (Phone, Phone) {
        let a = Phone(server, "Sara"), b = Phone(server, "Omar")
        let code = try await a.desk.invite(name: a.name).code
        let f = try await b.desk.find(" \(code.lowercased().prefix(4))-\(code.lowercased().suffix(4)) ")
        XCTAssertEqual(f.name, "Sara")
        try await b.desk.request(f, name: b.name, choice: ShareChoice())
        XCTAssertEqual(b.desk.state.friends.map(\.waiting), [true])
        try await a.desk.refresh()
        XCTAssertEqual(a.desk.requests.map(\.name), ["Omar"])
        try await a.desk.accept(a.desk.requests[0], choice: gives)
        try await b.desk.refresh()
        XCTAssertEqual(a.desk.state.friends.map(\.name), ["Omar"]); XCTAssertEqual(b.desk.state.friends.map(\.waiting), [false])
        return (a, b)
    }
    private func trouble(_ why: FriendsError, line: UInt = #line, _ run: () async throws -> Void) async {
        do { try await run(); XCTFail("went through", line: line) } catch { XCTAssertEqual(error as? FriendsError, why, line: line) }
    }
    private func keys(_ v: some Encodable) throws -> [String: Any] { try JSONSerialization.jsonObject(with: JSONEncoder().encode(v)) as! [String: Any] }

    func testEverySwitchDecidesItsOwnNumbersAndNothingElse() throws {
        // What each switch may let through. A new field must be put in one of them.
        let fields: [ShareItem: Set<String>] = [
            .sleep: ["sleepScore", "asleep", "awake", "light", "deep", "rem", "bed", "wake"], .recovery: ["recovery"], .strain: ["strain", "activities"], .asleep: [],
            .heart: ["hrv", "restingHR"], .stress: ["stress"], .steps: ["steps", "burned"], .age: [], .journal: ["journal"],
            .food: ["eaten", "protein", "carbs", "fat", "water", "caffeine"], .cycle: ["cycleDay", "cyclePhase"], .labs: [], .weight: ["weight"]]
        for i in ShareItem.allCases {
            let p = try keys(whole.allowed(ShareChoice(on: [i], span: .today), today: Self.today, sent: 5))
            let days = p["days"] as! [[String: Any]]
            XCTAssertEqual(Set(days.first.map { Array($0.keys) } ?? []).subtracting(["day"]), fields[i], i.rawValue)
            XCTAssertEqual(p["age"] != nil, i == .age); XCTAssertEqual(p["labs"] != nil, i == .labs); XCTAssertEqual(p["now"] != nil, i == .asleep); XCTAssertNil(p["alerts"]); XCTAssertEqual(p["items"] as? [String], [i.rawValue])
        }
        XCTAssertEqual(Set(try keys(whole.days[0]).keys).subtracting(["day"]), fields.values.reduce(into: Set()) { $0.formUnion($1) })
        XCTAssertEqual(ShareItem.allCases.filter { !ShareChoice().has($0) }, [.journal, .food, .cycle, .labs, .weight])
        XCTAssertEqual(ShareItem.daily + ShareItem.body + ShareItem.personal, ShareItem.allCases)
    }

    func testHowFarBackAndPaused() {
        func days(_ s: ShareSpan) -> [String] { whole.allowed(ShareChoice(span: s), today: Self.today, sent: 1).days.map(\.day) }
        XCTAssertEqual(days(.today), ["2027-01-02"]); XCTAssertEqual(days(.week).count, 7); XCTAssertEqual(days(.week).first, "2026-12-27")
        XCTAssertEqual(days(.month).count, 30); XCTAssertEqual(days(.all).count, 33)   // nothing from later days
        var none = FriendPack(name: "Sara", days: []); none.sent = 1; none.paused = true
        XCTAssertEqual(whole.allowed(ShareChoice(paused: true), today: Self.today, sent: 1), none)
        XCTAssertTrue(whole.allowed(ShareChoice(), today: "nonsense", sent: 1).days.isEmpty)
    }

    func testAlertsGoOnlyToWhomTheyAreTurnedOnForAndOnlyForWhatIsOn() async throws {
        func kinds(_ c: ShareChoice) -> [String]? { whole.allowed(c, today: Self.today, sent: 1).alerts?.map(\.kind) }
        XCTAssertNil(kinds(ShareChoice())); XCTAssertEqual(kinds(ShareChoice(alert: true)), ["skinTemp"]); XCTAssertEqual(kinds(ShareChoice(alert: true, small: true)), ["skinTemp", "hrv"])
        XCTAssertFalse(whole.allowed(ShareChoice(), today: Self.today, sent: 1).alerting); XCTAssertTrue(whole.allowed(ShareChoice(alert: true), today: Self.today, sent: 1).alerting); XCTAssertFalse(whole.allowed(ShareChoice(paused: true, alert: true), today: Self.today, sent: 1).alerting)
        var c = ShareChoice(on: [], alert: true, small: true)
        c.alerting(.skinTemp, false); c.alerting(.recovery, true)
        XCTAssertEqual(kinds(c), ["hrv", "recovery"])
        c.paused = true; XCTAssertNil(kinds(c))

        let server = SmallServer(), (a, b) = try await pair(server, gives: ShareChoice(alert: true, alerts: HealthAlert.allCases, small: true))
        b.time = 1_798_880_000_000   // 2 Jan 2027
        try await a.desk.share(whole, today: Self.today); try await b.desk.refresh()
        try b.desk.hush(a.me.id, [.hrv])
        let got = try b.desk.newAlerts()
        XCTAssertEqual(got.map(\.alert.kind), ["skinTemp", "recovery"]); XCTAssertEqual(got.map(\.friend.name), ["Sara", "Sara"])
        // Once each, also after the app is opened again; what was hushed doesn't come back later.
        XCTAssertTrue(try b.desk.newAlerts().isEmpty); b.desk = b.open(); try b.desk.hush(a.me.id, []); XCTAssertTrue(try b.desk.newAlerts().isEmpty)
        // The next night is news again; a week later it isn't.
        var next = whole; next.alerts = [FriendAlert(kind: .skinTemp, day: "2027-01-03", high: true, big: true, value: 1.1)]
        try await a.desk.share(next, today: "2027-01-03"); try await b.desk.refresh(); b.time += 7 * 86_400_000
        XCTAssertTrue(try b.desk.newAlerts().isEmpty)
    }

    func testAsleepIsNeverShownFromAnOldAnswer() {
        XCTAssertEqual(whole.nowAt(1_798_860_000_000 + 40 * 60_000)?.asleep, true)
        XCTAssertNil(whole.nowAt(1_798_860_000_000 + 46 * 60_000)); XCTAssertNil(whole.nowAt(1_798_860_000_000 - 6 * 60_000))
    }

    func testAPackThatCannotBeTrueIsCleaned() {
        var d = Self.day(Self.today), again = d
        d.recovery = 400; d.strain = -1; d.bed = "99:99"; d.hrv = 0; again.steps = 1
        d.activities = [FriendActivity(id: "a", name: "b", at: "bad", minutes: 4, strain: nil), FriendActivity(id: "run", name: "Run", at: "08:00", minutes: 9, strain: 50)]
        var p = FriendPack(name: "x", age: 900, labs: [FriendLab(id: "x", value: 1e12, unit: "", day: "2026-12-01"), FriendLab(id: "y", value: 2, unit: "u", day: "nope")],
                           days: [d, again, FriendDay(day: "2027-13-40"), FriendDay(day: "2027-01-01")])
        p.name = "  Sa\u{202E}ra\n" + String(repeating: "x", count: 90)
        p = p.checked()
        XCTAssertEqual(p.name, "Sara" + String(repeating: "x", count: 34)); XCTAssertNil(p.age); XCTAssertEqual(p.labs, []); XCTAssertEqual(p.days.map(\.day), ["2027-01-01", "2027-01-02"])
        XCTAssertNil(p.days[1].recovery); XCTAssertNil(p.days[1].strain); XCTAssertNil(p.days[1].bed); XCTAssertNil(p.days[1].hrv); XCTAssertEqual(p.days[1].sleepScore, 88)
        XCTAssertEqual(p.days[1].activities, [FriendActivity(id: "run", name: "Run", at: "08:00", minutes: 9, strain: nil)])
        XCTAssertEqual(FriendText.clean("سارة "), "سارة"); XCTAssertEqual(FriendDay.number("2027-01-03"), 20455 + 365 + 1); XCTAssertNil(FriendDay.number("2027-1-3"))
    }

    func testCodes() {
        let c = FriendCode(" k7rm-4xpd ")!
        XCTAssertEqual(c.shown, "K7RM 4XPD"); XCTAssertEqual(FriendCode(c.scanned), c); XCTAssertEqual(FriendCode("oIl1 0abc")?.text, "01110ABC"); XCTAssertEqual(FriendCode("١٢٣٤ ٥٦٧٨")?.text, "12345678")
        for s in ["", "K7RM4XP", "K7RM4XPDA", "K7RM4XP!", "https://x.y/K7RM4XPD", "UUUUUUUU"] { XCTAssertNil(FriendCode(s), s) }
        XCTAssertEqual(Set((0..<50).map { _ in FriendCode().text }).filter { FriendCode($0)?.text == $0 }.count, 50)
    }

    func testTheSameExamplesAsAndroid() throws {
        // FriendsTest.kt holds the same numbers; they were made by a third program.
        let (lookup, key) = FriendCode("K7RM4XPD")!.opened()
        XCTAssertEqual(lookup, "b76f601b546f7bb8a80f0f27aa26ae39"); XCTAssertEqual(FriendLock.hex(key), "bdc80b3d70edcbd27ae8ca79a862ca00e83ade35868f6679faac37ebd50f76d6")
        let a = FriendIdentity(secret: String(repeating: "A", count: 43), scalar: Data((1...32).map { UInt8($0) })), b = FriendIdentity(secret: String(repeating: "B", count: 43), scalar: Data((65...96).map { UInt8($0) }))
        XCTAssertEqual(try a.publicKey, "BFFcPW6545a5BNP+yn9U/c0MwemXvzddylFa0KbDtANfRTa+OlDzGPv5pUdZAqIhUCvvDVfgjFOyzApW8X2fk1Q="); XCTAssertEqual(try b.publicKey, "BCYe+9NVDPBo7wE+1zZroy9db+VXtLKrzoreWMuhaKVeF4igsppWpqvsQITAyWvT3LymtQfzXb6p6YVwhHnYvck=")
        XCTAssertEqual(try b.open("AAECAwQFBgcICQoLmswMwkv1J/QEyrrjfDboDxru5Ep+", from: a.id, key: a.publicKey), Data("hello".utf8))
        // As Android writes it.
        let p = try JSONDecoder().decode(FriendPack.self, from: Data(#"{"v":1,"sent":1.8E12,"name":"Omar","items":["sleep"],"span":30,"paused":false,"age":30.0,"days":[{"day":"2027-01-02","sleepScore":88,"strain":9.4,"activities":[{"id":"running","name":"Running","at":"17:10","minutes":42}]}]}"#.utf8))
        XCTAssertEqual(p.sent, 1_800_000_000_000); XCTAssertEqual(p.days[0].activities?[0].minutes, 42); XCTAssertNil(p.labs)
    }

    func testOnlyTheRightPhoneOpensABox() throws {
        let a = FriendIdentity(), b = FriendIdentity(), c = FriendIdentity(), x = Data("x".utf8), box = try a.lock(x, to: b.id, key: b.publicKey)
        XCTAssertEqual(try b.open(box, from: a.id, key: a.publicKey), x)
        XCTAssertThrowsError(try c.open(box, from: a.id, key: a.publicKey)); XCTAssertThrowsError(try b.open(box, from: c.id, key: a.publicKey)); XCTAssertThrowsError(try a.open(box, from: b.id, key: b.publicKey))
        var d = Data(base64Encoded: box)!; d[14] ^= 1; XCTAssertThrowsError(try b.open(d.base64EncodedString(), from: a.id, key: a.publicKey))
        var off = Data(base64Encoded: try a.publicKey)!; off[40] ^= 1; XCTAssertThrowsError(try b.lock(x, to: a.id, key: off.base64EncodedString()))
        XCTAssertNotEqual(box, try a.lock(x, to: b.id, key: b.publicKey))
        XCTAssertEqual(a.secret.count, 43); XCTAssertEqual(a.id.count, 64)
    }

    func testTwoPeopleShareWhatTheyChose() async throws {
        let server = SmallServer(), (a, b) = try await pair(server, gives: ShareChoice(on: [.sleep, .recovery]))
        try await a.desk.share(whole, today: Self.today); try await b.desk.refresh()
        let got = try XCTUnwrap(b.desk.state.friends[0].pack)
        XCTAssertEqual(got.days.count, 30); XCTAssertEqual(got.days.last?.recovery, 81); XCTAssertNil(got.days.last?.strain); XCTAssertTrue(got.shares(.sleep)); XCTAssertFalse(got.shares(.strain))
        for w in ["Sara", "Omar", "recovery", "Caffeine"] { XCTAssertFalse(server.seen.contains(w)) }
        // Nothing new, nothing sent; a changed choice goes out; a week later it is renewed.
        let n = server.puts
        try await a.desk.share(whole, today: Self.today); XCTAssertEqual(server.puts, n)
        try a.desk.choose(b.me.id, ShareChoice(on: [.sleep], span: .today)); try await a.desk.share(whole, today: Self.today); try await b.desk.refresh()
        XCTAssertEqual(b.desk.state.friends[0].pack?.days.count, 1); XCTAssertNil(b.desk.state.friends[0].pack?.days[0].recovery); XCTAssertEqual(server.puts, n + 1)
        a.time += 8 * 86_400_000; try await a.desk.share(whole, today: Self.today); XCTAssertEqual(server.puts, n + 2)
        XCTAssertEqual(b.open().state.friends.map(\.name), ["Sara"])
    }

    func testPausedRemovedDeclinedAndLeft() async throws {
        let server = SmallServer(), (a, b) = try await pair(server)
        try await a.desk.share(whole, today: Self.today); try a.desk.choose(b.me.id, ShareChoice(paused: true)); try await a.desk.share(whole, today: Self.today); try await b.desk.refresh()
        XCTAssertEqual(b.desk.state.friends[0].pack?.paused, true); XCTAssertEqual(b.desk.state.friends[0].pack?.days, [])
        try await b.desk.remove(a.me.id); try await a.desk.refresh()
        XCTAssertTrue(a.desk.state.friends.isEmpty && b.desk.state.friends.isEmpty && server.boxes.isEmpty)
        let code = try await a.desk.newInvite(name: "Sara").code
        try await b.desk.request(b.desk.find(code), name: "Omar", choice: ShareChoice()); try await a.desk.refresh(); try await a.desk.decline(a.desk.requests[0]); try await b.desk.refresh()
        XCTAssertTrue(b.desk.state.friends.isEmpty && a.desk.requests.isEmpty)
        let (c, d) = try await pair(server)
        try await c.desk.share(whole, today: Self.today); try await c.desk.leave(); try await d.desk.refresh()
        XCTAssertEqual(c.saved, FriendsState()); XCTAssertTrue(d.desk.state.friends.isEmpty)
    }

    /// Against the real worker on this computer: WATEEN_FRIENDS_URL, set by friends-server/test/iphone.sh.
    func testAgainstTheRealServer() async throws {
        guard let base = ProcessInfo.processInfo.environment["WATEEN_FRIENDS_URL"] else { throw XCTSkip("no server here") }
        func phone() -> (FriendIdentity, FriendsDesk) {
            let me = FriendIdentity()
            return (me, FriendsDesk(me: me, state: FriendsState(), save: { _ in true }, send: { method, path, secret, body in
                var r = URLRequest(url: URL(string: base + path)!)
                r.httpMethod = method; r.httpBody = body; r.setValue("Bearer " + secret, forHTTPHeaderField: "Authorization")
                if body != nil { r.setValue("application/json", forHTTPHeaderField: "Content-Type") }
                let (data, answer) = try await URLSession.shared.data(for: r)
                return ((answer as? HTTPURLResponse)?.statusCode ?? 0, data)
            }))
        }
        let (aMe, a) = phone(), (_, b) = phone(), all = ShareChoice(on: ShareItem.allCases, span: .all)
        let code = try await a.invite(name: "Sara").code
        try await b.request(b.find(code), name: "Omar", choice: ShareChoice())
        try await a.refresh(); try await a.accept(a.requests[0], choice: all)
        try await a.share(whole, today: Self.today); try await b.refresh()
        XCTAssertEqual(b.state.friends.first?.pack?.days, whole.allowed(all, today: Self.today, sent: 0).days)
        var back = whole; back.name = "Omar"
        try await b.share(back, today: Self.today); try await a.refresh()
        XCTAssertNotNil(a.state.friends.first?.pack)
        try await b.remove(aMe.id); try await a.refresh()
        XCTAssertTrue(a.state.friends.isEmpty)
        try await a.leave()
    }

    func testAnOldPackNeverReplacesANewerOne() async throws {
        let server = SmallServer(), (a, b) = try await pair(server)
        try await a.desk.share(whole, today: Self.today); let old = server.boxes[0]; try await b.desk.refresh()
        var newer = whole; newer.age = 30; a.time += 1000
        try await a.desk.share(newer, today: Self.today); try await b.desk.refresh()
        server.boxes = [.init(from: old.from, to: old.to, box: old.box, at: 9_999_999)]; try await b.desk.refresh()
        XCTAssertEqual(b.desk.state.friends[0].pack?.age, 30)
    }

    func testAnAppDeletedAndPutBackCanAddTheSameFriend() async throws {
        let server = SmallServer(), (a, b) = try await pair(server)
        b.saved = FriendsState(); b.desk = b.open()
        let code = try await a.desk.newInvite(name: "Sara").code
        try await b.desk.request(b.desk.find(code), name: "Omar", choice: ShareChoice()); try await a.desk.refresh(); try await a.desk.accept(a.desk.requests[0], choice: ShareChoice())
        try await a.desk.share(whole, today: Self.today); try await b.desk.refresh()
        XCTAssertNotNil(b.desk.state.friends[0].pack); XCTAssertEqual(a.desk.state.friends.count, 1)
    }

    func testWhenThingsGoWrong() async throws {
        let server = SmallServer(), (a, b) = try await pair(server)
        await trouble(.notCode) { _ = try await a.desk.find("hello") }
        await trouble(.noInvite) { _ = try await a.desk.find("AAAA AAAA") }
        let code = try await a.desk.newInvite(name: "Sara").code
        await trouble(.yourself) { _ = try await a.desk.find(code) }
        await trouble(.already) { _ = try await b.desk.find(code) }
        server.down = true
        await trouble(.offline) { try await a.desk.refresh() }
        await trouble(.offline) { try await a.desk.remove(b.me.id) }
        XCTAssertEqual(a.desk.state.friends.count, 1); server.down = false
        a.canSave = false
        await trouble(.notSaved) { try a.desk.choose(b.me.id, ShareChoice(on: [])) }
        XCTAssertEqual(a.desk.state.friends[0].choice, ShareChoice()); a.canSave = true
        // A choice made while an answer was on its way isn't undone by it.
        let c = Phone(server, "Lina")
        try await c.desk.request(c.desk.find(code), name: "Lina", choice: ShareChoice()); try await a.desk.refresh()
        let r = a.desk.requests[0]
        server.during = { try? await a.desk.accept(r, choice: ShareChoice()) }
        try await a.desk.refresh()
        XCTAssertEqual(a.desk.state.friends.count, 2)
    }
}
#endif
