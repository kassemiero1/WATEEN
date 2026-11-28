import SwiftUI
import WateenCore

/// Wateen's numbers next to Whoop's, day by day, for the membership month.
/// Whoop's side comes from a Whoop data export (Settings > Import from Whoop).
struct ComparisonView: View {
    @State private var rows: [CompareRow] = []
    @State private var agreement: [MetricAgreement] = []
    @State private var hasImport = false

    var body: some View {
        List {
            Section {
                Text("During your Whoop month both apps read the same nights. Export your data from Whoop, import it here, and see how close Wateen gets. Differences help tune the algorithms.")
                    .font(.footnote).foregroundStyle(.wText2)
                if !hasImport {
                    NavigationLink("Import from Whoop") { WhoopImportView() }
                }
            }
            if hasImport && rows.isEmpty {
                Section {
                    Text("No days to compare yet. You need nights that Wateen measured itself on the same days as the Whoop export. Export from Whoop again near the end of the month.")
                        .font(.footnote).foregroundStyle(.wText2)
                }
            }
            if !agreement.isEmpty {
                Section("How close") {
                    ForEach(agreement) { a in
                        VStack(alignment: .leading, spacing: 2) {
                            HStack {
                                Text(tr(a.metric)).font(.subheadline.weight(.semibold))
                                Spacer()
                                Text(tr(a.pairs == 1 ? "%lld day" : "%lld days", a.pairs)).font(.caption).foregroundStyle(.wText2)
                            }
                            Text(detail(a)).font(.caption).foregroundStyle(.wText2).monospacedDigit()
                        }
                        .accessibilityElement(children: .combine)
                    }
                }
            }
            if !rows.isEmpty {
                Section("Day by day (Whoop / Wateen)") {
                    ForEach(rows) { r in
                        VStack(alignment: .leading, spacing: 4) {
                            Text(r.day.formatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated)))
                                .font(.subheadline.weight(.semibold))
                            Grid(alignment: .leading, horizontalSpacing: Spacing.m, verticalSpacing: 2) {
                                pair("Recovery", r.whoop.recovery, r.wateen.recovery, "%.0f")
                                pair("HRV", r.whoop.hrv, r.wateen.hrv, "%.0f ms")
                                pair("Resting HR", r.whoop.restingHR, r.wateen.restingHR, "%.0f")
                                pair("Sleep", r.whoop.sleepHours, r.wateen.sleepHours, "%.1f h")
                                pair("Strain", r.whoop.strain, r.wateen.strain, "%.1f")
                            }
                            .font(.caption).monospacedDigit()
                        }
                        .accessibilityElement(children: .combine)
                    }
                }
            }
        }
        .navigationTitle("Wateen vs Whoop")
        .navigationBarTitleDisplayMode(.inline)
        .task { load() }
    }

    @ViewBuilder private func pair(_ name: String, _ a: Double?, _ b: Double?, _ fmt: String) -> some View {
        if a != nil || b != nil {
            GridRow {
                Text(LocalizedStringKey(name)).foregroundStyle(.wText2)
                Text(a.map { String(format: fmt, $0) } ?? "—").foregroundStyle(.wText)
                Text(b.map { String(format: fmt, $0) } ?? "—").foregroundStyle(Palette.ai)
            }
        }
    }

    private func detail(_ a: MetricAgreement) -> String {
        let unit = a.unit.isEmpty ? "" : " \(a.unit)"
        let sign = a.meanDiff >= 0 ? "+" : "−"
        var s = tr("Wateen reads %@ on average, typically %@ apart", sign + String(format: "%.1f", abs(a.meanDiff)) + unit, String(format: "%.1f", a.meanAbsDiff) + unit)
        if let r = a.correlation { s += String(format: " · r = %.2f", r) }
        return s
    }

    private func load() {
        let store = BandStore.shared
        guard let imported = store.savedImport() else { hasImport = false; return }
        hasImport = true
        let nights = store.nights()
        let need = UserDefaults.standard.object(forKey: SettingsKey.sleepNeed) as? Double ?? 8
        // Wateen's own recovery: scored only on nights it measured.
        let own = RecoveryHistory.scores(nights: nights, sleepNeedHours: need)
            .filter { $0.night.source == nil }
            .map { (day: $0.night.outOfBed, score: $0.score.score) }
        rows = WhoopComparison.rows(whoop: imported.days, nights: nights, recoveries: own, days: store.days())
        agreement = WhoopComparison.agreement(rows)
    }
}
