import Foundation
import UserNotifications
import WateenCore

/// Alerts about a friend's health (FriendAlerts.kt): what is off this morning, and how it is said.
@MainActor
enum FriendAlerts {
    private static let vitals: [(HealthAlert, TrendMetric)] = [(.breathing, .respiratoryRate), (.restingHR, .restingHR), (.hrv, .hrv), (.skinTemp, .skinTemp)]

    /// What is off this morning, by the Health monitor's own ranges. Only from a night the band
    /// measured, and only once it is over: half a night reads differently.
    static func mine(_ i: BandInsights, now: Date, _ cal: Calendar) -> [FriendAlert] {
        guard let n = i.night, !n.isImported, !n.lowQuality, cal.isDate(n.outOfBed, inSameDayAs: now), now.timeIntervalSince(n.outOfBed) >= 30 * 60,
              i.asleepNow?.asleep != true else { return [] }
        let day = FriendNumbers.key(n.outOfBed)
        var out: [FriendAlert] = []
        for (kind, metric) in vitals {
            let has: Double? = switch kind {
            case .breathing: i.respiratoryRate
            case .restingHR: n.restingHR
            case .hrv: n.rmssd
            default: n.skinTemp
            }
            guard has != nil else { continue }
            let v = Vital.make(metric), high = v.status == .above
            // A higher HRV, and a lower resting or breathing rate, are nothing to alert about. Skin temperature counts both ways.
            guard let value = v.latest, high || v.status == .below, v.concern || kind == .skinTemp else { continue }
            let farBelow = kind == .skinTemp && v.wideLow.map { (value * 10).rounded() < ($0 * 10).rounded() } == true
            out.append(FriendAlert(kind: kind, day: day, high: high, big: v.unusual || farBelow, value: value, low: v.low, top: v.high))
        }
        if let o = BandStore.shared.oxygenMornings()[cal.startOfDay(for: n.outOfBed)], !o.imported, o.value < 90 {
            out.append(FriendAlert(kind: .oxygen, day: day, high: false, big: true, value: o.value))
        }
        if let r = i.recovery?.score, r < 34, !HiddenMetrics.recoverySleep {
            out.append(FriendAlert(kind: .recovery, day: day, high: false, big: true, value: Double(r)))
        }
        return out
    }

    static func title(_ a: HealthAlert) -> String {
        switch a {
        case .restingHR: "Resting heart rate"
        case .hrv: "HRV"
        case .breathing: "Respiratory rate"
        case .skinTemp: "Skin temperature"
        case .oxygen: "Blood oxygen"
        case .recovery: "Recovery"
        }
    }

    /// "Resting heart rate 68 bpm, above the usual 52–58".
    static func says(_ a: FriendAlert) -> String? {
        guard let kind = a.about else { return nil }
        let name = tr(title(kind))
        func apart(_ s: String) -> String { "\u{2066}" + s + "\u{2069}" }
        func number(_ v: Double) -> String { kind == .skinTemp ? Fmt.signed(v) : kind == .breathing ? Fmt.decimal(v) : Fmt.decimal(v, 0) }
        let value: String
        switch kind {
        case .oxygen, .recovery: return tr("%@ %@, low", name, Fmt.percent(a.value))
        case .skinTemp: value = apart(number(a.value) + " °C")
        case .breathing: value = number(a.value) + " " + tr("rpm")
        case .hrv: value = number(a.value) + " " + tr("ms")
        case .restingHR: value = number(a.value) + " " + tr("bpm")
        }
        guard let low = a.low, let top = a.top else { return tr(a.high ? "%@ %@, higher than usual" : "%@ %@, lower than usual", name, value) }
        // Each signed number apart, so Arabic keeps its sign in front; never split over two lines.
        let range = kind != .skinTemp ? apart(number(low) + "–" + number(top))
            : apart(number(low)) + (AppLanguage.isArabic ? "\u{a0}إلى\u{a0}" : "\u{a0}to\u{a0}") + apart(number(top))
        return tr(a.high ? "%@ %@, above the usual %@" : "%@ %@, below the usual %@", name, value, range)
    }

    /// One notification for each friend, with everything new about them.
    static func tell(_ all: [(friend: Friend, alert: FriendAlert)]) {
        var seen = Set<String>()
        for f in all.map(\.friend) where seen.insert(f.id).inserted {
            let lines = all.filter { $0.friend.id == f.id }.compactMap { says($0.alert) }
            guard !lines.isEmpty else { continue }
            let c = UNMutableNotificationContent()
            c.title = tr("Health alert: %@", f.name.isEmpty ? tr("Friend") : f.name)
            c.body = lines.joined(separator: "\n")
            c.sound = .default
            UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: "friend/" + f.id, content: c, trigger: nil))
        }
    }

    /// A friend's alerts need this phone's leave to show.
    static func askLeave() async { _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) }
}
