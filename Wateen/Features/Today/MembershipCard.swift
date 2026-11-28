import SwiftUI
import WateenCore

/// Today: the one Whoop month, counted down, with the weekly to-do that makes
/// the bake-off work (import the export, share results). Shown from the start
/// of the membership until a few days after it ends.
struct MembershipCard: View {
    let now: Date

    static func isVisible(now: Date) -> Bool {
        guard let end = UnlockWindow.membershipEnd, BakeoffStore.lockedOn == nil || now < end else { return false }
        return now < end.addingTimeInterval(4 * 86_400)
    }

    var body: some View {
        let start = UnlockWindow.membershipStart ?? now
        let end = UnlockWindow.membershipEnd ?? now
        let left = UnlockWindow.daysLeft(until: end, now: now) ?? 0
        let total = Double(UnlockWindow.membershipDays)
        let progress = min(1, max(0, now.timeIntervalSince(start) / (total * 86_400)))
        let lastImport = BandStore.shared.importDate
        let ended = now >= end
        Card {
            VStack(alignment: .leading, spacing: Spacing.s) {
                CardTitle(title: "Whoop month", symbol: "calendar", color: Palette.ai)
                HStack(alignment: .lastTextBaseline, spacing: 6) {
                    Text(ended ? tr("Ended") : "\(left)").metric(MetricSize.card).foregroundStyle(.wText)
                        .contentTransition(.numericText())
                    if !ended {
                        Text(left == 1 ? tr("day left") : tr("days left")).font(.subheadline).foregroundStyle(.wText2)
                    }
                }
                Meter(value: progress, stops: CategoryGradient.ai, height: 8)
                Text(ended ? tr("Import your final Whoop export now. The picks lock in 3 days after the end.")
                     : left <= 2 ? tr("Last chance: export your Whoop data, import it here and share results from Lab > Scores.")
                     : tr("Once a week: export your Whoop data, import it here, then share results from Lab > Scores."))
                    .font(.footnote).foregroundStyle(.wText2)
                    .fixedSize(horizontal: false, vertical: true)
                Text(lastImport.map { tr("Last Whoop import: %@.", $0.formatted(.relative(presentation: .named))) } ?? tr("No Whoop import yet."))
                    .font(.caption).foregroundStyle(.wText3)
                NavigationLink { WhoopImportView() } label: {
                    Label("Import from Whoop", systemImage: "square.and.arrow.down").frame(maxWidth: .infinity)
                }
                .buttonStyle(.wSecondary)
            }
        }
        .accessibilityElement(children: .contain)
    }
}
