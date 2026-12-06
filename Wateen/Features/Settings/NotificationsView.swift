import SwiftUI
import UserNotifications

// MARK: - Notifications (WHOOP-SCR-43)
//
// WHOOP's toggle page: caps title, switch, one line under it. Each row is a notification
// Wateen already sends; this page only turns them on or off.

struct NotificationsView: View {
    @ObservedObject private var insights = BandInsights.shared
    @AppStorage(MorningSummary.notifyKey) private var recoveryReady = false
    @AppStorage(StressSummary.key) private var stressSummary = false
    @AppStorage(SettingsKey.windDownReminder) private var windDown = false
    @State private var offWrist = OffWristReminder.isOn

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 34) {
                row("Recovery ready", $recoveryReady,
                    "One quiet notification when last night has synced and your recovery is scored.")
                row("Daily stress summary", $stressSummary,
                    "A notification at 9 PM with today's time in high stress.")
                row("Time to wind down", $windDown,
                    "A reminder 30 minutes before the bedtime in your Sleep planner.")
                row("Band off your wrist", $offWrist,
                    "A silent notification when the band is connected but hasn't felt your pulse for 30 minutes.")
            }
            .padding(.horizontal, 20).padding(.top, 26).padding(.bottom, 40)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .principal) { Text("Notifications").homeCaps(15) } }
        .onChange(of: recoveryReady) { _, on in if on { ask() } }
        .onChange(of: stressSummary) { _, on in
            if on { ask() }
            StressSummary.scheduleIfNeeded(insights.stress)
        }
        .onChange(of: windDown) { _, on in
            if on { ask() }
            SleepPlanner.syncReminder()
        }
        .onChange(of: offWrist) { _, on in
            OffWristReminder.isOn = on
            if on { ask() } else { OffWristReminder.shared.cancel() }
        }
    }

    private func ask() {
        Task { _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) }
    }

    private func row(_ title: String, _ isOn: Binding<Bool>, _ note: String) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            Toggle(isOn: isOn) { Text(tr(title)).homeCaps(14) }
                .tint(Palette.recoveryHigh)
            Text(tr(note)).font(.system(size: 15)).foregroundStyle(.wText2)
                .fixedSize(horizontal: false, vertical: true)
        }
    }
}
