import Foundation
import SwiftData
import UIKit
import WateenCore

/// Everything a pack could hold, before each friend's choice is applied (FriendNumbers.kt). The
/// numbers are the ones your own pages show.
@MainActor
enum FriendNumbers {
    /// What the pack is made of: the whole of your last days, and the day it is now for you.
    struct Now { let pack: FriendPack, today: String }

    /// Each finished night's score against its own need, worked out once while the app is open.
    private static var scores: [Date: Double] = [:]
    private static var scored = 0
    /// Lab results can't be read while the phone is locked.
    private static var labs: [LabReport]?

    /// nil while there are no numbers yet, or while something a friend may see can't be read.
    static func now(days: Int, friends: [Friend], context: ModelContext?) async -> Now? {
        let i = BandInsights.shared
        guard i.settled else { return nil }
        if UIApplication.shared.isProtectedDataAvailable { labs = LabStore.reports }
        let journal = JournalStore.shared
        func shared(_ item: ShareItem) -> Bool { friends.contains { !$0.waiting && $0.choice.has(item) } }
        if labs == nil && shared(.labs) || !journal.readable && shared(.journal) { return nil }
        let eaten: [IntakeEntry]
        let cal = Fmt.calendar, now = Date.now, d = UserDefaults.standard
        let label = cal.startOfDay(for: i.dayLabel), first = cal.date(byAdding: .day, value: 1 - days, to: label) ?? label
        if shared(.food) {
            guard let c = context ?? IntentStore.container?.mainContext,
                  let all = try? c.fetch(FetchDescriptor<IntakeEntry>(predicate: #Predicate { $0.date >= first })) else { return nil }
            eaten = all
        } else { eaten = [] }

        let hide = HiddenMetrics.recoverySleep
        let usual = StressLoader.inputs()
        let fresh = scored >= days ? 3 : days + 1
        // Long reads, away from the screen.
        let (by, score, means) = await Task.detached(priority: .utility) { () -> ([TrendMetric: [Date: Double]], [Date: Double], [String: Double]) in
            func of(_ m: TrendMetric, _ n: Int, ownNeed: Bool = false) -> [Date: Double] {
                Dictionary(TrendData.series(m, days: n, now: now, ownNeed: ownNeed).map { (cal.startOfDay(for: $0.day), $0.value) }, uniquingKeysWith: { a, _ in a })
            }
            var by: [TrendMetric: [Date: Double]] = [:]
            for m in [TrendMetric.recovery, .strain, .hrv, .restingHR, .steps, .calories] where !(hide && m == .recovery) { by[m] = of(m, days + 1) }
            return (by, hide ? [:] : of(.sleepScore, fresh, ownNeed: true), Self.stress(before: label, usual, cal))
        }.value
        scores.merge(score) { _, new in new }
        scored = hide ? 0 : max(scored, days)
        let sleepScores = hide ? [:] : scores

        let nights = Dictionary(BandStore.shared.nights().filter { $0.outOfBed >= first }.map { (cal.startOfDay(for: $0.outOfBed), $0) }, uniquingKeysWith: { _, b in b })
        let moves = Dictionary(grouping: activities(since: first, live: i.workouts, cal), by: \.day)
        let intake = Dictionary(grouping: eaten) { cal.startOfDay(for: $0.date) }
        let cycle = self.cycle()
        let weight = HiddenMetrics.weight ? nil : d.object(forKey: SettingsKey.weightKg) as? Double
        // The night that ended this morning is calendar today's, even before the day's label moves on.
        let end = max(label, cal.startOfDay(for: i.night?.outOfBed ?? label))

        func whole(_ v: Double?) -> Int? { v.flatMap { $0.isFinite ? Int($0.rounded()) : nil } }
        func tenth(_ v: Double?) -> Double? { v.map { ($0 * 10).rounded() / 10 } }
        func sum(_ list: [IntakeEntry], _ of: (IntakeEntry) -> Double?) -> Int? { list.isEmpty ? nil : whole(list.reduce(0) { $0 + (of($1) ?? 0) }) }
        var out: [FriendDay] = []
        var day = first
        while day <= end {
            var x = FriendDay(day: key(day))
            let n = nights[day], live = day == label
            x.sleepScore = whole(sleepScores[day]).map { min(100, max(0, $0)) }
            x.asleep = whole(n?.asleepMinutes); x.awake = whole(n?.minutes[.awake]); x.light = whole(n?.minutes[.light])
            x.deep = whole(n?.minutes[.deep]); x.rem = whole(n?.minutes[.rem]); x.bed = n.map { clock($0.inBed) }; x.wake = n.map { clock($0.outOfBed) }
            x.recovery = (live && !hide ? i.recovery?.score : nil) ?? whole(by[.recovery]?[day])
            x.strain = tenth((live ? i.strain?.strain : nil) ?? by[.strain]?[day])
            x.activities = moves[day].map { $0.sorted { $0.activity.at < $1.activity.at }.map(\.activity) }
            x.hrv = whole(by[.hrv]?[day]); x.restingHR = whole(by[.restingHR]?[day])
            x.stress = tenth(live ? Stats.mean((i.stress?.points ?? []).compactMap(\.value)) : means[key(day)])
            x.steps = (live ? i.steps : nil) ?? whole(by[.steps]?[day])
            x.burned = (live ? whole(i.burn?.totalKcal) : nil) ?? whole(by[.calories]?[day])
            if let a = journal.days[day]?.answers, !a.isEmpty {
                x.journal = a.keys.sorted().map { FriendAnswer(title: journal.habit($0)?.title ?? $0, yes: a[$0]!.yes) }
            }
            let ate = intake[day] ?? [], meals = ate.filter { $0.kind == .meal }
            x.eaten = sum(meals) { $0.amount }; x.protein = sum(meals) { $0.protein }; x.carbs = sum(meals) { $0.carbs }; x.fat = sum(meals) { $0.fat }
            x.water = sum(ate.filter { $0.kind == .water }) { $0.amount }; x.caffeine = sum(ate.filter { $0.kind == .caffeine }) { $0.amount }
            x.cycleDay = cycle?.day(on: day); x.cyclePhase = cycle?.phase(on: day)?.rawValue
            if live { x.weight = weight }
            out.append(x)
            guard let next = cal.date(byAdding: .day, value: 1, to: day) else { break }
            day = next
        }

        // The newest of each result.
        var newest: [String: FriendLab] = [:]
        for r in (labs ?? []).sorted(by: { $0.date < $1.date }) { for m in r.markers { newest[m.name] = FriendLab(id: m.name, value: m.value, unit: m.unit, day: key(r.date)) } }
        let asleep = i.asleepNow.map { FriendNow(asleep: $0.asleep, since: $0.since.map { $0.timeIntervalSince1970 * 1000 }, at: $0.at.timeIntervalSince1970 * 1000) }
        var age: Double?
        if shared(.age), !HiddenMetrics.age, d.bool(forKey: AgeReveal.key) {
            await HealthspanModel.shared.refresh()
            age = HealthspanModel.shared.age?.age
        }
        let alerts = FriendAlerts.mine(i, now: now, cal)
        let pack = FriendPack(name: d.string(forKey: SettingsKey.name) ?? "", age: age, labs: newest.isEmpty ? nil : newest.values.sorted { $0.id < $1.id },
                              days: out, now: asleep, alerts: alerts.isEmpty ? nil : alerts)
        return Now(pack: pack, today: key(end))
    }

    private static func cycle() -> CycleModel? {
        let d = UserDefaults.standard
        guard (d.string(forKey: SettingsKey.sex) ?? "") == Sex.woman.rawValue, d.bool(forKey: SettingsKey.featureCycle) else { return nil }
        let starts = CycleStore.decode(d.string(forKey: SettingsKey.cycleStarts) ?? "")
        return starts.isEmpty ? nil : CycleModel(periodStarts: starts, typicalLength: CycleStore.typicalLength)
    }

    /// Average stress by day. A week of finished days is worked out once each; yesterday again,
    /// since the band may still have sent more of it. Call off the main thread.
    nonisolated private static func stress(before label: Date, _ x: StressLoader.Inputs?, _ cal: Calendar) -> [String: Double] {
        var kept: [String: Double] = [:]
        if case .here(let k) = FriendsFile.stress.read([String: Double].self) { kept = k }
        guard let x else { return kept }
        let was = kept
        for back in 1...7 {
            guard let d = cal.date(byAdding: .day, value: -back, to: label), let e = cal.date(byAdding: .day, value: 1, to: d), back == 1 || kept[key(d)] == nil,
                  let v = StressLoader.span(d, e, x).average else { continue }
            kept[key(d)] = v
        }
        if kept.count > 740 { for k in kept.keys.sorted().prefix(kept.count - 740) { kept[k] = nil } }
        if kept != was { _ = FriendsFile.stress.write(kept) }
        return kept
    }

    private struct Move { let day: Date, activity: FriendActivity }
    /// What you added, and what the band found without it.
    private static func activities(since first: Date, live: [DetectedWorkout], _ cal: Calendar) -> [Move] {
        func of(_ type: ActivityType?, _ name: String?, _ at: Date, _ minutes: Double, _ strain: Double?) -> Move {
            Move(day: cal.startOfDay(for: at), activity: FriendActivity(id: type?.id ?? "other", name: name.flatMap { $0.isEmpty ? nil : $0 } ?? type?.name ?? "Activity", at: clock(at),
                                                                        minutes: Int(minutes.rounded()), strain: strain.map { ($0 * 10).rounded() / 10 }))
        }
        // A type's own name goes in English, so each reader sees it in their language.
        func own(_ name: String, _ type: ActivityType?) -> String? { type.map { name == $0.name || name == tr($0.name) } == true ? nil : name }
        let added = ActivityStore.manual.filter { $0.start >= first }
        func covered(_ from: Date, _ to: Date) -> Bool {
            added.contains { a in a.minutes > 0 && min(a.start.addingTimeInterval(a.minutes * 60), to).timeIntervalSince(max(a.start, from)) > to.timeIntervalSince(from) / 2 }
        }
        return added.map { a in let t = ActivityType.find(a.type); return of(t, own(a.name, t), a.start, a.minutes, a.strain) }
            + ActivityLog.all().filter { $0.start >= first && !covered($0.start, $0.start.addingTimeInterval($0.minutes * 60)) }.map { l in
                let minute = Int(l.start.timeIntervalSince1970 / 60)
                let guess = live.first { Int($0.start.timeIntervalSince1970 / 60) == minute }.map(WorkoutTypeGuess.guess).flatMap { $0 == "other" ? nil : ActivityType.find($0) }
                let t = WorkoutTypeGuess.confirmed(startingAt: l.start) ?? guess
                return of(t, ActivityStore.name(startingAt: l.start), l.start, l.minutes, l.strain)
            }
    }

    // MARK: Days and times as they travel

    nonisolated private static func text(_ d: Date, _ form: String) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX"); f.calendar = Calendar(identifier: .gregorian); f.dateFormat = form
        return f.string(from: d)
    }
    /// "yyyy-MM-dd" here.
    nonisolated static func key(_ d: Date) -> String { text(d, "yyyy-MM-dd") }
    nonisolated static func clock(_ d: Date) -> String { text(d, "HH:mm") }

    /// "yyyy-MM-dd" as a day here, at noon so no clock change moves it.
    static func day(_ key: String) -> Date {
        let p = key.split(separator: "-").compactMap { Int($0) }
        guard p.count == 3 else { return .now }
        return Fmt.calendar.date(from: DateComponents(year: p[0], month: p[1], day: p[2], hour: 12)) ?? .now
    }

    /// The day a friend's "today" is: after midnight, theirs is still yesterday until they have slept.
    static func today(of p: FriendPack?, now: Date = .now) -> String {
        let k = key(now), start = Fmt.calendar.startOfDay(for: now)
        guard let p, !p.days.contains(where: { $0.day == k }), now.timeIntervalSince(start) < 4 * 3600 else { return k }
        return key(start.addingTimeInterval(-12 * 3600))
    }
}
