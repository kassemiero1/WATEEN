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

    /// 10:00 on the membership's last day, and the day before.
    static func scheduleReminder() {
        let center = UNUserNotificationCenter.current()
        let ids = ["whoop.membership.last", "whoop.membership.eve"]
        center.removePendingNotificationRequests(withIdentifiers: ids)
        guard let end = membershipEnd else { return }
        let cal = Calendar.current
        let lastDay = cal.date(byAdding: .day, value: -1, to: end)!
        let plans: [(String, Date, String)] = [
            (ids[1], cal.date(byAdding: .day, value: -1, to: lastDay)!, "Your Whoop membership ends tomorrow. Open the Whoop app and let it sync so every night is scored, and export your Whoop data."),
            (ids[0], lastDay, "Last day of your Whoop membership. Open the Whoop app to sync, request the data export, and import it in Wateen."),
        ]
        center.requestAuthorization(options: [.alert, .sound]) { ok, _ in
            guard ok else { return }
            for (id, day, body) in plans {
                var c = cal.dateComponents([.year, .month, .day], from: day)
                c.hour = 10
                guard let fire = cal.date(from: c), fire > .now else { continue }
                let content = UNMutableNotificationContent()
                content.title = "Whoop membership"
                content.body = body
                content.sound = .default
                center.add(UNNotificationRequest(identifier: id, content: content,
                                                 trigger: UNCalendarNotificationTrigger(dateMatching: c, repeats: false)))
            }
        }
    }
}
