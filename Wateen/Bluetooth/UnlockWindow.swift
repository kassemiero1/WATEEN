import Foundation
import UserNotifications

/// The Whoop membership month and the band's unlock window.
/// Firmware 50.43+ releases history only for about 45 days after the official
/// app writes its token; Wateen notes when the band was first and last seen
/// unlocked, and reminds on the membership's last day.
enum UnlockWindow {
    static let windowDays = 45.0
    static let membershipDays = 30

    private static let d = UserDefaults.standard

    static var firstUnlocked: Date? { d.object(forKey: "band.unlockStart") as? Date }
    static var lastUnlocked: Date? { d.object(forKey: "band.lastUnlocked") as? Date }

    static var membershipStart: Date? {
        get { d.object(forKey: "whoop.membershipStart") as? Date }
        set {
            d.set(newValue, forKey: "whoop.membershipStart")
            scheduleReminder()
        }
    }

    static var membershipEnd: Date? {
        membershipStart.flatMap { Calendar.current.date(byAdding: .day, value: membershipDays, to: $0) }
    }

    static func sawUnlocked(now: Date = .now) {
        // A new window starts if the last one is long gone.
        if firstUnlocked == nil || (lastUnlocked.map { now.timeIntervalSince($0) > 60 * 86400 } ?? true) {
            d.set(now, forKey: "band.unlockStart")
        }
        d.set(now, forKey: "band.lastUnlocked")
    }

    /// Estimated end of the unlock window, from the first unlocked day.
    static var windowEnd: Date? { firstUnlocked.map { $0.addingTimeInterval(windowDays * 86400) } }

    static func daysLeft(until end: Date?, now: Date = .now) -> Int? {
        guard let end else { return nil }
        return max(0, Calendar.current.dateComponents([.day], from: Calendar.current.startOfDay(for: now),
                                                       to: Calendar.current.startOfDay(for: end)).day ?? 0)
    }

    /// Weekly check-ins (days 7, 14 and 21, 20:00), a last-chance reminder two days
    /// before the end, and the last day itself (10:00).
    static func scheduleReminder() {
        let center = UNUserNotificationCenter.current()
        let weekly = ["whoop.membership.week1", "whoop.membership.week2", "whoop.membership.week3"]
        let ids = ["whoop.membership.last", "whoop.membership.eve"]
        center.removePendingNotificationRequests(withIdentifiers: ids + weekly)
        guard let start = membershipStart, let end = membershipEnd else { return }
        let cal = Calendar.current
        let lastDay = cal.date(byAdding: .day, value: -1, to: end)!
        var plans: [(String, Date, Int, String)] = [
            (ids[1], cal.date(byAdding: .day, value: -1, to: lastDay)!, 10, tr("Last chance: your Whoop membership ends in 2 days. Export your Whoop data, import it in Wateen and share results from Lab > Scores.")),
            (ids[0], lastDay, 10, tr("Last day of your Whoop membership. Open the Whoop app to sync, request the data export, and import it in Wateen.")),
        ]
        for (i, id) in weekly.enumerated() {
            let day = cal.date(byAdding: .day, value: 7 * (i + 1), to: start)!
            plans.append((id, day, 20, tr("Weekly Whoop check: export your Whoop data, import it in Wateen, then share results from Lab > Scores.")))
        }
        center.requestAuthorization(options: [.alert, .sound]) { ok, _ in
            guard ok else { return }
            for (id, day, hour, body) in plans {
                var c = cal.dateComponents([.year, .month, .day], from: day)
                c.hour = hour
                guard let fire = cal.date(from: c), fire > .now else { continue }
                let content = UNMutableNotificationContent()
                content.title = tr("Whoop membership")
                content.body = body
                content.sound = .default
                center.add(UNNotificationRequest(identifier: id, content: content,
                                                 trigger: UNCalendarNotificationTrigger(dateMatching: c, repeats: false)))
            }
        }
    }
}
