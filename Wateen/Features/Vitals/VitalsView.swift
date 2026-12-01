import SwiftUI
import WateenCore

/// One vital with its personal range (mean ± 2 SD of the last 30 good nights, 7+ needed).
struct Vital: Identifiable {
    let metric: TrendMetric
    let latest: Double?
    let low: Double?
    let high: Double?
    let measured: Bool
    var id: String { metric.rawValue }

    enum Status { case inRange, above, below, calibrating, none }
    var status: Status {
        guard let latest else { return .none }
        guard let low, let high else { return .calibrating }
        return latest > high ? .above : latest < low ? .below : .inRange
    }

    static func make(_ m: TrendMetric, measured: Bool = true) -> Vital {
        let s = TrendData.series(m, days: 30).filter { !$0.imported }
        let values = s.map(\.value)
        let latest = s.last.flatMap { Fmt.calendar.isDate($0.day, inSameDayAs: .now) || Fmt.calendar.isDateInYesterday($0.day) ? $0.value : nil }
        guard values.count >= 7, let mean = Stats.mean(values), let sd = Stats.sd(values) else {
            return Vital(metric: m, latest: latest, low: nil, high: nil, measured: measured)
        }
        let spread = max(2 * sd, m == .skinTemp ? 0.3 : m == .respiratoryRate ? 0.8 : 0)
        return Vital(metric: m, latest: latest, low: mean - spread, high: mean + spread, measured: measured)
    }
}

/// Health > Vitals: live heart rate, then each night-time vital against your own range.
struct VitalsView: View {
    @ObservedObject private var band = BandHub.ble
    @ObservedObject private var insights = BandInsights.shared
    @State private var vitals: [Vital] = []
    @State private var spo2: Double?
    @State private var reportURL: URL?

    var body: some View {
        Screen(title: "Vitals", glow: .today) {
            HStack {
                Text("Last night against your normal range").font(.footnote.weight(.semibold)).foregroundStyle(.wText2)
                Spacer()
                InfoButton(id: .vitals, personal: personal)
            }
            .padding(.top, -Spacing.xs)

            Card {
                HStack(spacing: Spacing.m) {
                    Image(systemName: "heart.fill").font(.title2).foregroundStyle(Palette.heartRate).symbolEffect(.pulse, isActive: band.liveBPM != nil)
                        .accessibilityHidden(true)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Heart rate now").capsLabel()
                        Text(band.liveBPM.map { Fmt.bpm($0) } ?? "—").font(.title2.bold()).foregroundStyle(.wText)
                    }
                    Spacer()
                    if let bpm = band.liveBPM, let z = insights.zones?.zone(for: Double(bpm)) {
                        Text(tr("Zone %lld", z + 1)).font(.footnote.weight(.semibold))
                            .padding(.horizontal, 10).padding(.vertical, 4)
                            .background(ZoneColor.all[z].opacity(0.2), in: Capsule())
                    }
                }
                .accessibilityElement(children: .combine)
            }

            let flagged = vitals.filter { $0.status == .above || $0.status == .below }
            if flagged.count >= 2 {
                AICard(title: "Worth a look") {
                    HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
                        ClaimChip(kind: .pattern)
                        Text(tr("%lld of your vitals are outside your usual range. When several move together it can mean your body is fighting something: rest and drink more today.", flagged.count))
                    }
                }
            }

            LazyVGrid(columns: [GridItem(.flexible(), spacing: Spacing.xs), GridItem(.flexible(), spacing: Spacing.xs)], spacing: Spacing.xs) {
                ForEach(vitals) { v in
                    NavigationLink { TrendsView(metric: v.metric) } label: { VitalTile(vital: v) }
                        .buttonStyle(.plain)
                }
                if let spo2 {
                    VitalTile(vital: Vital(metric: .recovery, latest: nil, low: nil, high: nil, measured: true), spo2: spo2)
                }
            }

            if vitals.allSatisfy({ $0.low == nil }) {
                Card { PendingNote(text: "Your normal ranges appear after 7 nights with the band.") }
            }

            SectionHeader("Share")
            Card {
                VStack(alignment: .leading, spacing: Spacing.s) {
                    Text("A one-page PDF of the last 30 days (vitals, sleep, recovery) to share with a doctor or coach.")
                        .font(.footnote).foregroundStyle(.wText2)
                    if let reportURL {
                        ShareLink(item: reportURL) { Label(tr("Share health report"), systemImage: "square.and.arrow.up") }
                            .buttonStyle(SecondaryButtonStyle())
                    } else {
                        Button(tr("Make health report")) { reportURL = HealthReport.make(vitals: vitals) }
                            .buttonStyle(SecondaryButtonStyle())
                    }
                }
            }

            Text("Wateen is not a medical device. Blood oxygen shows only when it came from a Whoop export, because the band doesn't share it with Wateen.")
                .font(.caption).foregroundStyle(.wText3)
        }
        .pageCoach(.vitals)
        .task {
            vitals = [.restingHR, .hrv, .respiratoryRate, .skinTemp].map { Vital.make($0, measured: $0 != .respiratoryRate) }
            spo2 = BandStore.shared.savedImport()?.days.sorted { $0.cycleStart < $1.cycleStart }.last { $0.spo2 != nil }?.spo2
        }
    }

    private var personal: String? {
        let out = vitals.filter { $0.status == .above || $0.status == .below }
        guard !vitals.isEmpty else { return nil }
        return out.isEmpty ? tr("Everything last night was inside your usual range.")
            : tr("Outside your range last night: %@.", out.map { tr($0.metric.title) }.joined(separator: Fmt.arabic ? "، " : ", "))
    }
}

struct VitalTile: View {
    let vital: Vital
    var spo2: Double? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(tr(spo2 != nil ? "Blood oxygen" : vital.metric.title)).font(.caption.weight(.semibold)).foregroundStyle(.wText2)
            Text(spo2.map { Fmt.percent($0) } ?? vital.latest.map(vital.metric.format) ?? "—")
                .font(.title3.bold()).foregroundStyle(vital.latest == nil && spo2 == nil ? Palette.textTertiary : Palette.textPrimary)
            HStack(spacing: 4) {
                Circle().fill(color).frame(width: 7, height: 7).accessibilityHidden(true)
                Text(tr(statusText)).font(.caption2).foregroundStyle(.wText2)
            }
            if let lo = vital.low, let hi = vital.high {
                Text(vital.metric.format(lo) + " – " + vital.metric.format(hi)).font(.caption2).foregroundStyle(.wText3)
            }
            if !vital.measured { ClaimChip(kind: .estimate) }
        }
        .padding(12)
        .frame(maxWidth: .infinity, minHeight: 118, alignment: .topLeading)
        .background(.wSurface, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .accessibilityElement(children: .combine)
    }

    private var statusText: String {
        if spo2 != nil { return "From Whoop" }
        switch vital.status {
        case .inRange: return "In your range"
        case .above: return "Above your range"
        case .below: return "Below your range"
        case .calibrating: return "Learning your range"
        case .none: return "No data last night"
        }
    }

    private var color: Color {
        if spo2 != nil { return Palette.textTertiary }
        switch vital.status {
        case .inRange: return Palette.recovery
        case .above, .below: return Palette.caution
        case .calibrating, .none: return Palette.textTertiary
        }
    }
}

/// A one-page PDF summary of the last 30 days.
enum HealthReport {
    @MainActor
    static func make(vitals: [Vital]) -> URL? {
        let page = ReportPage(vitals: vitals)
            .environment(\.layoutDirection, AppLanguage.isArabic ? .rightToLeft : .leftToRight)
        let renderer = ImageRenderer(content: page.frame(width: 595, height: 842))
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(tr("Wateen health report") + ".pdf")
        var ok = false
        renderer.render { size, draw in
            var box = CGRect(origin: .zero, size: size)
            guard let ctx = CGContext(url as CFURL, mediaBox: &box, nil) else { return }
            ctx.beginPDFPage(nil); draw(ctx); ctx.endPDFPage(); ctx.closePDF()
            ok = true
        }
        return ok ? url : nil
    }
}

private struct ReportPage: View {
    let vitals: [Vital]

    var body: some View {
        let sleep = TrendData.series(.sleepHours, days: 30).map(\.value)
        let rec = TrendData.series(.recovery, days: 30).map(\.value)
        let strain = TrendData.series(.strain, days: 30).map(\.value)
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text("Wateen health report").font(.title2.bold())
                Spacer()
                Text(Fmt.longDate(.now)).font(.footnote)
            }
            Text("Last 30 days, measured on the wrist with a Whoop 5.0 band and worked out by Wateen's open methods. Not a medical device.")
                .font(.caption).foregroundColor(.gray)
            Divider()
            Text("Night-time vitals").font(.headline)
            ForEach(vitals) { v in
                HStack {
                    Text(tr(v.metric.title)).frame(width: 180, alignment: .leading)
                    Text(v.latest.map(v.metric.format) ?? "—").frame(width: 110, alignment: .leading)
                    Text(v.low.flatMap { lo in v.high.map { v.metric.format(lo) + " – " + v.metric.format($0) } } ?? tr("Learning your range"))
                }
                .font(.footnote)
            }
            Divider()
            Text("Averages").font(.headline)
            line("Hours asleep", Stats.mean(sleep).map { Fmt.duration(hours: $0) }, sleep.count)
            line("Recovery", Stats.mean(rec).map { Fmt.percent($0) }, rec.count)
            line("Strain", Stats.mean(strain).map { Fmt.decimal($0) }, strain.count)
            Spacer()
            Text("Ranges are this person's own average ± 2 standard deviations over the last 30 nights, not clinical reference ranges.")
                .font(.caption2).foregroundColor(.gray)
        }
        .padding(40)
        .foregroundColor(.black)
        .background(Color.white)
    }

    private func line(_ label: String, _ value: String?, _ n: Int) -> some View {
        HStack {
            Text(tr(label)).frame(width: 180, alignment: .leading)
            Text(value ?? "—").frame(width: 110, alignment: .leading)
            Text(tr("%lld days", n))
        }
        .font(.footnote)
    }
}
