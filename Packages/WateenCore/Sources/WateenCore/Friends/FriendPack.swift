import Foundation

// What one friend gets, and the rule that decides it. Everything here is worked out on this phone
// before anything is locked and sent, so what is switched off never leaves it.
// Ported to Kotlin in shared/friends/FriendPack.kt; both read each other's packs.

/// What can be shared, one switch each.
public enum ShareItem: String, Codable, CaseIterable, Sendable {
    case sleep, recovery, strain, asleep, heart, stress, steps, age
    case journal, food, cycle, labs, weight

    /// Off until the person turns it on for that friend.
    public var isPrivate: Bool {
        switch self {
        case .journal, .food, .cycle, .labs, .weight: true
        default: false
        }
    }
    public static let daily: [ShareItem] = [.sleep, .recovery, .strain, .asleep]
    public static let body: [ShareItem] = [.heart, .stress, .steps, .age]
    public static let personal: [ShareItem] = allCases.filter(\.isPrivate)
}

/// How many days back a friend sees, today included.
public enum ShareSpan: Int, Codable, CaseIterable, Sendable {
    case today = 1, week = 7, month = 30, all = 730
}

/// What a friend can be alerted about, one switch each: what the Health Monitor calls outside your usual range.
public enum HealthAlert: String, Codable, CaseIterable, Sendable {
    case restingHR, hrv, breathing, skinTemp, oxygen, recovery

    /// On when alerts are turned on. A low recovery is common, so it waits for its own switch.
    public static let usual: [HealthAlert] = allCases.filter { $0 != .recovery }
}

/// What one friend may see.
public struct ShareChoice: Codable, Equatable, Sendable {
    public var on: [ShareItem]
    public var span: ShareSpan
    public var paused: Bool
    /// Whether they are alerted at all: off until turned on.
    public var alert: Bool
    /// About what.
    public var alerts: [HealthAlert]
    /// Also when it is only a little outside the usual.
    public var small: Bool

    public init(on: [ShareItem] = ShareItem.allCases.filter { !$0.isPrivate }, span: ShareSpan = .month, paused: Bool = false,
                alert: Bool = false, alerts: [HealthAlert] = HealthAlert.usual, small: Bool = false) {
        self.on = ShareItem.allCases.filter(on.contains); self.span = span; self.paused = paused
        self.alert = alert; self.alerts = HealthAlert.allCases.filter(alerts.contains); self.small = small
    }
    public mutating func alerting(_ a: HealthAlert, _ yes: Bool) { alerts = HealthAlert.allCases.filter { $0 == a ? yes : alerts.contains($0) } }
    public func has(_ i: ShareItem) -> Bool { on.contains(i) }
    public mutating func turn(_ i: ShareItem, _ yes: Bool) { on = ShareItem.allCases.filter { $0 == i ? yes : on.contains($0) } }
}

public struct FriendActivity: Codable, Equatable, Sendable {
    /// The activity type's id, for its name in the reader's language and its picture.
    public var id: String
    /// Its English name, for a type the reader's app doesn't know.
    public var name: String
    /// "HH:mm" where the friend was.
    public var at: String
    public var minutes: Int
    public var strain: Double?
    public init(id: String, name: String, at: String, minutes: Int, strain: Double?) {
        self.id = id; self.name = name; self.at = at; self.minutes = minutes; self.strain = strain
    }
}

public struct FriendAnswer: Codable, Equatable, Sendable {
    public var title: String
    public var yes: Bool
    public init(title: String, yes: Bool) { self.title = title; self.yes = yes }
}

public struct FriendLab: Codable, Equatable, Sendable {
    public var id: String
    public var value: Double
    public var unit: String
    public var day: String
    public init(id: String, value: Double, unit: String, day: String) { self.id = id; self.value = value; self.unit = unit; self.day = day }
}

/// Asleep or awake (see AsleepNow), in milliseconds since 1970.
public struct FriendNow: Codable, Equatable, Sendable {
    public var asleep: Bool
    public var since: Double?
    /// The band's newest minute when it was sent.
    public var at: Double
    public init(asleep: Bool, since: Double?, at: Double) { self.asleep = asleep; self.since = since; self.at = at }
}

/// One thing off on `day`'s night.
public struct FriendAlert: Codable, Equatable, Sendable {
    /// A HealthAlert's word.
    public var kind: String
    public var day: String
    /// Over the usual, or under it.
    public var high: Bool
    /// Far outside the usual.
    public var big: Bool
    public var value: Double
    /// The usual range, where there is one.
    public var low: Double?, top: Double?
    public init(kind: HealthAlert, day: String, high: Bool, big: Bool, value: Double, low: Double? = nil, top: Double? = nil) {
        self.kind = kind.rawValue; self.day = day; self.high = high; self.big = big; self.value = value; self.low = low; self.top = top
    }
    public var about: HealthAlert? { HealthAlert(rawValue: kind) }
}

/// One day. `day` is "yyyy-MM-dd"; times are "HH:mm" where the friend was; sleep is in minutes.
public struct FriendDay: Codable, Equatable, Sendable {
    public var day: String
    public var sleepScore: Int?, asleep: Int?, awake: Int?, light: Int?, deep: Int?, rem: Int?, bed: String?, wake: String?
    public var recovery: Int?
    public var strain: Double?
    public var activities: [FriendActivity]?
    public var hrv: Int?, restingHR: Int?
    public var stress: Double?
    public var steps: Int?, burned: Int?
    public var journal: [FriendAnswer]?
    public var eaten: Int?, protein: Int?, carbs: Int?, fat: Int?, water: Int?, caffeine: Int?
    public var cycleDay: Int?, cyclePhase: String?
    public var weight: Double?

    public init(day: String) { self.day = day }

    var isEmpty: Bool { self == FriendDay(day: day) }

    /// Only what `choice` allows.
    func allowed(_ c: ShareChoice) -> FriendDay {
        var d = FriendDay(day: day)
        if c.has(.sleep) { d.sleepScore = sleepScore; d.asleep = asleep; d.awake = awake; d.light = light; d.deep = deep; d.rem = rem; d.bed = bed; d.wake = wake }
        if c.has(.recovery) { d.recovery = recovery }
        if c.has(.strain) { d.strain = strain; d.activities = activities }
        if c.has(.heart) { d.hrv = hrv; d.restingHR = restingHR }
        if c.has(.stress) { d.stress = stress }
        if c.has(.steps) { d.steps = steps; d.burned = burned }
        if c.has(.journal) { d.journal = journal }
        if c.has(.food) { d.eaten = eaten; d.protein = protein; d.carbs = carbs; d.fat = fat; d.water = water; d.caffeine = caffeine }
        if c.has(.cycle) { d.cycleDay = cycleDay; d.cyclePhase = cyclePhase }
        if c.has(.weight) { d.weight = weight }
        return d
    }

    /// Numbers that can't be true and overlong text are left out: a pack comes from someone else's phone.
    func checked() -> FriendDay {
        func int(_ v: Int?, _ r: ClosedRange<Int>) -> Int? { v.flatMap { r.contains($0) ? $0 : nil } }
        func num(_ v: Double?, _ r: ClosedRange<Double>) -> Double? { v.flatMap { r.contains($0) ? $0 : nil } }
        func clock(_ s: String?) -> String? { s.flatMap { FriendDay.minutes($0) == nil ? nil : $0 } }
        var d = self
        d.sleepScore = int(sleepScore, 0...100); d.asleep = int(asleep, 0...1440); d.awake = int(awake, 0...1440)
        d.light = int(light, 0...1440); d.deep = int(deep, 0...1440); d.rem = int(rem, 0...1440); d.bed = clock(bed); d.wake = clock(wake)
        d.recovery = int(recovery, 0...100); d.strain = num(strain, 0...21)
        d.activities = activities.map { $0.prefix(30).compactMap { a in
            guard FriendDay.minutes(a.at) != nil, (0...1440).contains(a.minutes) else { return nil }
            return FriendActivity(id: FriendText.clean(a.id), name: FriendText.clean(a.name), at: a.at, minutes: a.minutes, strain: num(a.strain, 0...21))
        } }
        d.hrv = int(hrv, 1...400); d.restingHR = int(restingHR, 20...220); d.stress = num(stress, 0...3)
        d.steps = int(steps, 0...200_000); d.burned = int(burned, 0...20_000)
        d.journal = journal.map { $0.prefix(80).map { FriendAnswer(title: FriendText.clean($0.title, 80), yes: $0.yes) } }
        d.eaten = int(eaten, 0...30_000); d.protein = int(protein, 0...3_000); d.carbs = int(carbs, 0...5_000); d.fat = int(fat, 0...3_000)
        d.water = int(water, 0...50_000); d.caffeine = int(caffeine, 0...5_000)
        d.cycleDay = int(cycleDay, 1...200); d.cyclePhase = cyclePhase.map { FriendText.clean($0) }; d.weight = num(weight, 20...400)
        return d
    }

    /// Minutes since midnight of "HH:mm".
    public static func minutes(_ s: String) -> Int? {
        let b = Array(s.utf8)
        guard b.count == 5, b[2] == 58, [0, 1, 3, 4].allSatisfy({ (48...57).contains(b[$0]) }) else { return nil }
        let h = Int(b[0] - 48) * 10 + Int(b[1] - 48), m = Int(b[3] - 48) * 10 + Int(b[4] - 48)
        return h < 24 && m < 60 ? h * 60 + m : nil
    }

    /// Days since 1 Jan 1970 of "yyyy-MM-dd", nil if it isn't one.
    public static func number(_ s: String) -> Int? {
        let b = Array(s.utf8)
        guard b.count == 10, b[4] == 45, b[7] == 45, [0, 1, 2, 3, 5, 6, 8, 9].allSatisfy({ (48...57).contains(b[$0]) }) else { return nil }
        func n(_ r: Range<Int>) -> Int { r.reduce(0) { $0 * 10 + Int(b[$1] - 48) } }
        let y = n(0..<4), m = n(5..<7), d = n(8..<10)
        guard y >= 2000, (1...12).contains(m), (1...31).contains(d) else { return nil }
        let yy = m <= 2 ? y - 1 : y, era = yy / 400, yoe = yy - era * 400
        let doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1
        return era * 146_097 + yoe * 365 + yoe / 4 - yoe / 100 + doy - 719_468
    }
}

public enum FriendText {
    /// One line, no hidden characters, not too long.
    public static func clean(_ s: String, _ most: Int = 40) -> String {
        let hidden = CharacterSet.controlCharacters.union(.newlines)
        // The marks that turn the writing direction around could make a name look like another's.
        let turned: Set<UInt32> = Set(0x202A...0x202E).union(0x2066...0x2069)
        let kept = String(String.UnicodeScalarView(s.unicodeScalars.filter { !hidden.contains($0) && !turned.contains($0.value) }.prefix(most)))
        return kept.trimmingCharacters(in: .whitespaces)
    }
}

/// Everything one friend gets in one send. It replaces the one before it.
public struct FriendPack: Codable, Equatable, Sendable {
    public var v: Int
    /// When it was made, in milliseconds since 1970. An older one never replaces a newer one.
    public var sent: Double
    public var name: String
    /// What is shared, as ShareItem's words, so the reader can tell "not shared" from "nothing yet".
    public var items: [String]
    public var span: Int
    public var paused: Bool
    public var age: Double?
    public var labs: [FriendLab]?
    public var days: [FriendDay]
    public var now: FriendNow?
    public var alerts: [FriendAlert]?

    /// The whole pack, before any choice.
    public init(name: String, age: Double? = nil, labs: [FriendLab]? = nil, days: [FriendDay], now: FriendNow? = nil, alerts: [FriendAlert]? = nil) {
        v = 1; sent = 0; self.name = FriendText.clean(name); items = []; span = 0; paused = false
        self.age = age; self.labs = labs; self.days = days; self.now = now; self.alerts = alerts
    }

    public func shares(_ i: ShareItem) -> Bool { items.contains(i.rawValue) }
    /// They turned health alerts on for you, whether or not there was one yet.
    public var alerting: Bool { items.contains("alerts") }

    /// Asleep or awake, while that is still news at `time`: an old answer must never look like now.
    public func nowAt(_ time: Double) -> FriendNow? { now.flatMap { (-5 * 60_000...45 * 60_000).contains(time - $0.at) ? $0 : nil } }

    /// What a friend with this choice gets. `today` is "yyyy-MM-dd".
    public func allowed(_ c: ShareChoice, today: String, sent: Double) -> FriendPack {
        var p = FriendPack(name: name, days: [])
        p.sent = sent; p.paused = c.paused
        guard !c.paused, let last = FriendDay.number(today) else { return p }
        p.items = c.on.map(\.rawValue) + (c.alert ? ["alerts"] : []); p.span = c.span.rawValue
        if c.has(.age) { p.age = age }
        if c.has(.labs) { p.labs = labs }
        if c.has(.asleep) { p.now = now }
        let told = (alerts ?? []).filter { a in c.alert && (a.big || c.small) && a.about.map(c.alerts.contains) == true }
        if !told.isEmpty { p.alerts = told }
        p.days = days.filter { d in FriendDay.number(d.day).map { $0 > last - c.span.rawValue && $0 <= last } ?? false }
            .map { $0.allowed(c) }.filter { !$0.isEmpty }
        return p
    }

    /// A pack from someone else, with only what can be true.
    public func checked() -> FriendPack {
        var p = self
        p.name = FriendText.clean(name); p.items = Array(items.prefix(40))
        p.age = age.flatMap { (10...120).contains($0) ? $0 : nil }
        p.labs = labs.map { $0.prefix(300).compactMap { l in
            guard FriendDay.number(l.day) != nil, l.value.isFinite, abs(l.value) < 1e9 else { return nil }
            return FriendLab(id: FriendText.clean(l.id), value: l.value, unit: FriendText.clean(l.unit, 20), day: l.day)
        } }
        p.now = now.flatMap { n in
            guard (0...1e14).contains(n.at) else { return nil }
            return FriendNow(asleep: n.asleep, since: n.since.flatMap { (0...n.at).contains($0) ? $0 : nil }, at: n.at)
        }
        func fair(_ v: Double?) -> Bool { v.map { abs($0) < 1000 } ?? true }
        p.alerts = alerts.map { $0.prefix(20).filter { $0.about != nil && FriendDay.number($0.day) != nil && fair($0.value) && fair($0.low) && fair($0.top) } }
        var seen = Set<String>()
        p.days = days.filter { FriendDay.number($0.day) != nil && seen.insert($0.day).inserted }.map { $0.checked() }.sorted { $0.day < $1.day }.suffix(ShareSpan.all.rawValue + 2)
        return p
    }
}
