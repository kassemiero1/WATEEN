import Combine
import Foundation
import UserNotifications

// MARK: - Off-wrist reminder (WHOOP's "band is off your body" notification)
//
// While the band is connected, every real heartbeat (25-230 bpm) pushes a pending
// phone notification 10 minutes into the future (WHOOP's off-body time). If beats stop because the band is
// off the wrist, nothing pushes it again and it shows once. It's taken back when the
// band starts charging or disconnects (out of range isn't off the wrist), and it
// can't repeat until a heartbeat is seen again. Silent, so it never wakes anyone.
// On by default; Settings > Band alerts turns it off.

@MainActor
final class OffWristReminder {
    static let shared = OffWristReminder()
    static let key = "offWrist.reminder"
    static let id = "band.offWrist"
    static let delay: TimeInterval = 10 * 60

    static var isOn: Bool {
        get { UserDefaults.standard.object(forKey: key) as? Bool ?? true }
        set { UserDefaults.standard.set(newValue, forKey: key) }
    }

    private var bag: Set<AnyCancellable> = []
    private var lastPush: Date?
    private var asked = false

    func start() {
        guard bag.isEmpty else { return }
        let ble = BandHub.ble
        ble.$liveAt.compactMap { $0 }
            .sink { [weak self] _ in self?.beat(bpm: ble.liveBPM, charging: ble.charging) }
            .store(in: &bag)
        ble.$charging.removeDuplicates().filter { $0 }
            .sink { [weak self] _ in self?.cancel() }
            .store(in: &bag)
        ble.$phase.removeDuplicates()
            .sink { [weak self] p in if p != .connected { self?.cancel() } }
            .store(in: &bag)
    }

    private func beat(bpm: Int?, charging: Bool, now: Date = .now) {
        guard Self.isOn, !charging, let bpm, (25...230).contains(bpm) else { return }
        // Once a minute is plenty: the reminder lands 10 minutes after the last beat, give or take one.
        if let last = lastPush, now.timeIntervalSince(last) < 60 { return }
        lastPush = now
        let center = UNUserNotificationCenter.current()
        if !asked {
            asked = true
            center.requestAuthorization(options: [.alert]) { _, _ in }
        }
        let c = UNMutableNotificationContent()
        c.title = tr("Your band is off your wrist")
        c.body = tr("Put it back on so tonight's sleep and tomorrow's recovery stay complete.")
        c.sound = nil
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: Self.delay, repeats: false)
        center.add(UNNotificationRequest(identifier: Self.id, content: c, trigger: trigger))
    }

    func cancel() {
        lastPush = nil
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: [Self.id])
    }
}
