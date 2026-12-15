import Foundation
import WateenCore

/// Levels, the daily streak and achievements, all worked out from your own data on the phone.
@MainActor
final class Achievements: ObservableObject {
    static let shared = Achievements()

    struct Badge: Identifiable, Hashable {
        enum Category: String, CaseIterable { case sleep = "Sleep", recovery = "Recovery", strain = "Strain", habits = "Habits" }
        let id: String
        let title: String
        let detail: String
        let symbol: String
        let category: Category
        var count = 0

        static let steps = [1, 5, 10, 25, 50, 100, 250, 500]
        /// The next milestone above the count.
        var next: Int { Self.steps.first { $0 > count } ?? (count + 100) }
        var reached: Int { Self.steps.last { $0 <= count } ?? 0 }
    }

    /// WHOOP's 30 levels (15 Dec 2026 recording), by Recoveries: nights slept with the band.
    /// Carbon, Iron, Steel, Gunmetal and Titanium are one level each; Bronze, Silver, Gold,
    /// Platinum and Diamond five each.
    struct Level {
        static let tiers = ["Carbon", "Iron", "Steel", "Gunmetal", "Titanium", "Bronze", "Silver", "Gold", "Platinum", "Diamond"]
        static let thresholds = [0, 4, 7, 14, 21, 30, 40, 50, 65, 80, 100, 125, 150, 200, 250,
                                 300, 400, 500, 650, 800, 1000, 1200, 1400, 1600, 1800, 2000, 2250, 2500, 2750, 3000]

        let number: Int   // 1-30
        var tier: String { Self.tiers[Self.tierIndex(number)] }
        /// 0-4 for levels 1-5, then 5 (Bronze) to 9 (Diamond).
        static func tierIndex(_ n: Int) -> Int { n <= 5 ? n - 1 : 5 + (n - 6) / 5 }
        var needed: Int { Self.thresholds[number - 1] }
        var nextNeeded: Int? { number < 30 ? Self.thresholds[number] : nil }

        static func at(nights: Int) -> Level {
            Level(number: (thresholds.lastIndex { $0 <= nights } ?? 0) + 1)
        }
    }

    @Published private(set) var badges: [Badge] = []
    @Published private(set) var nightsWorn = 0
    @Published private(set) var streak = 0
    @Published private(set) var bestStreak = 0
    @Published private(set) var wornDays: Set<Date> = []
    @Published private(set) var firstNight: Date?

    static let streakMilestones = [3, 7, 14, 30, 60, 100, 200, 365]
    static let breathKey = "achievements.breathSessions"

    var level: Level { Level.at(nights: nightsWorn) }

    private init() { refresh() }

    func refresh() {
        let cal = Fmt.calendar
        let store = BandStore.shared
        let nights = store.nights().filter { !$0.isImported && !$0.lowQuality }
        let days = store.days().filter { $0.source == nil }
        let need = UserDefaults.standard.object(forKey: SettingsKey.sleepNeed) as? Double ?? 8
        nightsWorn = nights.count
        firstNight = nights.first?.inBed

        // Worn days: a measured night ending that day, or a day with strain.
        var worn = Set(nights.map { cal.startOfDay(for: $0.outOfBed) })
        for d in days where d.strain != nil { worn.insert(cal.startOfDay(for: d.day)) }
        wornDays = worn
        let today = cal.startOfDay(for: .now)
        var d = worn.contains(today) ? today : cal.date(byAdding: .day, value: -1, to: today)!
        var run = 0
        while worn.contains(d) { run += 1; d = cal.date(byAdding: .day, value: -1, to: d)! }
        streak = run
        var best = 0, cur = 0, prev: Date?
        for day in worn.sorted() {
            cur = (prev.map { cal.dateComponents([.day], from: $0, to: day).day == 1 } ?? false) ? cur + 1 : 1
            best = max(best, cur); prev = day
        }
        bestStreak = max(best, run)

        // Badge counts.
        let scores = nights.enumerated().map { i, n in SleepScore(night: n, previous: Array(nights[..<i].suffix(4)), needHours: need) }
        let recs = days.compactMap(\.recovery)
        var greenWeeks = 0, greenRun = 0
        for r in days.sorted(by: { $0.day < $1.day }).map(\.recovery) {
            if let r, r >= 67 { greenRun += 1; if greenRun == 7 { greenWeeks += 1; greenRun = 0 } } else { greenRun = 0 }
        }
        let journal = JournalStore.shared.days.values.filter { !$0.answers.isEmpty }.count

        func b(_ id: String, _ title: String, _ detail: String, _ symbol: String, _ c: Badge.Category, _ count: Int) -> Badge {
            Badge(id: id, title: title, detail: detail, symbol: symbol, category: c, count: count)
        }
        badges = [
            b("full-tank", "Full tank", "Nights with all the sleep you needed", "battery.100", .sleep, nights.filter { $0.asleepMinutes / 60 >= need }.count),
            b("seven-plus", "Seven plus", "Nights with 7 hours of sleep or more", "moon.zzz.fill", .sleep, nights.filter { $0.asleepMinutes >= 420 }.count),
            b("clockwork", "Like clockwork", "Nights within 20 minutes of your usual times", "clock.badge.checkmark", .sleep, scores.filter { ($0.regularity ?? 0) >= 83 }.count),
            b("good-sleep", "Sound sleeper", "Nights with a sleep score of 85 or more", "sparkles", .sleep, scores.filter { ($0.score ?? 0) >= 85 }.count),
            b("in-the-green", "In the green", "Days with recovery of 67 % or more", "leaf.fill", .recovery, recs.filter { $0 >= 67 }.count),
            b("green-week", "Green week", "7 green days in a row", "calendar.badge.checkmark", .recovery, greenWeeks),
            b("peak-day", "Peak day", "Days with recovery of 90 % or more", "mountain.2.fill", .recovery, recs.filter { $0 >= 90 }.count),
            b("big-day", "Big day", "Days with strain of 14 or more", "flame.fill", .strain, days.filter { ($0.strain ?? 0) >= 14 }.count),
            b("all-out", "All out", "Days with strain of 18 or more", "bolt.fill", .strain, days.filter { ($0.strain ?? 0) >= 18 }.count),
            b("ten-k", "10,000 steps", "Days with 10,000 steps or more", "figure.walk", .strain, days.filter { ($0.steps ?? 0) >= 10_000 }.count),
            b("journal", "Journal keeper", "Days you filled in the journal", "book.closed.fill", .habits, journal),
            b("breath", "Deep breather", "Breathing sessions finished", "wind", .habits, UserDefaults.standard.integer(forKey: Self.breathKey)),
            b("streak", "Never off", "Your longest run of days wearing the band", "flame", .habits, bestStreak),
        ]
    }
}
