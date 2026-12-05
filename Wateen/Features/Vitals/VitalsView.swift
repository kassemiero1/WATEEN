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
        // Rebuilt from WHOOP's Health Monitor (HEALTH-MONITOR-top): centred title,
        // live heart-rate panel on a grid with zone bars, calibration banner,
        // two-column vital tiles with a range pill.
        ScrollView {
          VStack(alignment: .leading, spacing: 16) {
            LiveHeartPanel(bpm: band.liveBPM, zone: band.liveBPM.flatMap { insights.zones?.zone(for: Double($0)) })
                .padding(.horizontal, -16)

            CalibrationStrip(goal: 7, done: min(7, insights.baseline.nights),
                             text: "Wear the band to sleep for %lld more nights to learn your normal ranges.")

            let flagged = vitals.filter { $0.status == .above || $0.status == .below }
            if flagged.count >= 2 {
                AICard(title: "Worth a look") {
                    HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
                        ClaimChip(kind: .pattern)
                        Text(tr("%lld of your vitals are outside your usual range. When several move together it can mean your body is fighting something: rest and drink more today.", flagged.count))
                    }
                }
            }

            LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                // WHOOP's order: respiratory rate, blood oxygen, RHR, HRV, skin temp.
                ForEach(vitals.filter { $0.metric == .respiratoryRate }) { v in
                    NavigationLink { TrendsView(metric: v.metric) } label: { VitalTile(vital: v) }.buttonStyle(.plain)
                }
                if let spo2 {
                    VitalTile(vital: Vital(metric: .recovery, latest: nil, low: nil, high: nil, measured: true), spo2: spo2)
                }
                ForEach(vitals.filter { $0.metric != .respiratoryRate }) { v in
                    NavigationLink { TrendsView(metric: v.metric) } label: { VitalTile(vital: v) }.buttonStyle(.plain)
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

            Text(tr("Wateen is not a medical device. Blood oxygen shows only when it came from a Whoop export, because the band doesn't share it with Wateen."))
                .font(.system(size: 12)).foregroundStyle(.wText3)
          }
          .padding(.horizontal, 16)
          .padding(.bottom, 96)
        }
        .whoopPage()
        .detailNav("Health monitor") { InfoButton(id: .vitals, personal: personal) }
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

    private var symbol: String {
        if spo2 != nil { return "drop" }
        switch vital.metric {
        case .respiratoryRate: return "lungs"
        case .restingHR: return "heart"
        case .hrv: return "waveform.path.ecg"
        case .skinTemp: return "thermometer.medium"
        default: return "circle"
        }
    }
    private var title: String {
        if spo2 != nil { return "Blood oxygen (SpO₂)" }
        switch vital.metric {
        case .restingHR: return "RHR"
        case .hrv: return "HRV"
        case .skinTemp: return "Skin temp (from baseline)"
        default: return vital.metric.title
        }
    }
    private var parts: (String, String?) {
        if let spo2 { return (Fmt.decimal(spo2, 0), "%") }
        guard let v = vital.latest else { return ("--", nil) }
        switch vital.metric {
        case .respiratoryRate: return (Fmt.decimal(v), tr("rpm"))
        case .restingHR: return (Fmt.decimal(v, 0), tr("bpm"))
        case .hrv: return (Fmt.decimal(v, 0), tr("ms"))
        case .skinTemp: return (Fmt.signed(v), "°")
        default: return (vital.metric.format(v), nil)
        }
    }

    var body: some View {
        let (value, unit) = parts
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .top, spacing: 10) {
                Image(systemName: symbol).font(.system(size: 16, weight: .light)).foregroundStyle(.wText2).frame(width: 22)
                Text(tr(title)).trackedCaps(11.5, color: Palette.textSecondary).lineLimit(2).multilineTextAlignment(.leading)
            }
            .frame(minHeight: 36, alignment: .top)
            Spacer(minLength: 14)
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(value.displayDigits).font(.system(size: 40, weight: .bold).width(.condensed)).monospacedDigit()
                    .foregroundStyle(vital.latest == nil && spo2 == nil ? Palette.textPrimary.opacity(0.9) : Palette.textPrimary)
                if let unit { Text(unit).font(.system(size: 17)).foregroundStyle(.wText) }
            }
            .lineLimit(1).minimumScaleFactor(0.6)
            .environment(\.layoutDirection, .leftToRight)
            Spacer(minLength: 14)
            HStack(spacing: 6) {
                Circle().fill(color).frame(width: 7, height: 7).accessibilityHidden(true)
                Text(tr(statusText)).font(.system(size: 13, weight: .semibold).width(.condensed)).foregroundStyle(.wText)
            }
            .padding(.horizontal, 8).frame(height: 26)
            .background(Palette.textPrimary.opacity(0.07), in: RoundedRectangle(cornerRadius: 5, style: .continuous))
            if let lo = vital.low, let hi = vital.high {
                Text((vital.metric.format(lo) + " – " + vital.metric.format(hi)).displayDigits).font(.system(size: 11)).foregroundStyle(.wText3)
                    .padding(.top, 6)
            }
            if !vital.measured { ClaimChip(kind: .estimate).padding(.top, 6) }
        }
        .padding(14)
        .frame(maxWidth: .infinity, minHeight: 188, alignment: .topLeading)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .accessibilityElement(children: .combine)
    }

    private var statusText: String {
        if spo2 != nil { return "From Whoop" }
        switch vital.status {
        case .inRange: return "In your range"
        case .above: return "Above your range"
        case .below: return "Below your range"
        case .calibrating: return "Calibrating range"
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

/// WHOOP's live heart-rate panel: grid backdrop, HEART RATE, heart, big BPM,
/// zone name and five zone bars, a dashed "now" line with a dot at the right.
struct LiveHeartPanel: View {
    let bpm: Int?
    let zone: Int?

    var body: some View {
        HStack(alignment: .top) {
            VStack(alignment: .leading, spacing: 10) {
                Text(tr("Heart rate")).trackedCaps(14)
                Image(systemName: "heart.fill").font(.system(size: 26)).foregroundStyle(Color(hex: 0x3E9BEA))
                    .symbolEffect(.pulse, isActive: bpm != nil)
                Text((bpm.map(String.init) ?? "--").displayDigits)
                    .font(.system(size: 40, weight: .bold).width(.condensed)).monospacedDigit().foregroundStyle(.wText)
                Text(tr("BPM")).trackedCaps(11.5, color: Palette.textSecondary)
                Text(tr("Zone %lld", (zone ?? -1) + 1).displayDigits).font(.system(size: 15)).foregroundStyle(.wText2)
                HStack(spacing: 3) {
                    ForEach(0..<5, id: \.self) { i in
                        Capsule().fill(zone.map { i <= $0 } == true ? ZoneColor.all[i] : Palette.textPrimary.opacity(0.18))
                            .frame(width: 20, height: 2.5)
                    }
                }
                .environment(\.layoutDirection, .leftToRight)
            }
            Spacer()
            ZStack {
                Line().stroke(Palette.textSecondary.opacity(0.7), style: StrokeStyle(lineWidth: 1, dash: [3, 3])).frame(width: 1)
                Circle().fill(.white).frame(width: 9, height: 9)
                    .background(Circle().fill(.black.opacity(0.6)).frame(width: 15, height: 15))
                    .offset(y: -36)
            }
            .frame(width: 16, height: 120)
            .padding(.top, 4)
        }
        .padding(.horizontal, 24).padding(.vertical, 14)
        .background {
            Canvas { ctx, size in
                let step: CGFloat = 16
                var p = Path()
                var x: CGFloat = 0
                while x <= size.width { p.move(to: CGPoint(x: x, y: 0)); p.addLine(to: CGPoint(x: x, y: size.height)); x += step }
                var y: CGFloat = 0
                while y <= size.height { p.move(to: CGPoint(x: 0, y: y)); p.addLine(to: CGPoint(x: size.width, y: y)); y += step }
                ctx.stroke(p, with: .color(.white.opacity(0.045)), lineWidth: 1)
            }
            .mask(LinearGradient(colors: [.clear, .black, .black, .clear], startPoint: .top, endPoint: .bottom))
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tr("Heart rate"))
        .accessibilityValue(bpm.map { Fmt.bpm(Double($0)) } ?? tr("No reading yet"))
    }

    private struct Line: Shape {
        func path(in r: CGRect) -> Path { var p = Path(); p.move(to: CGPoint(x: r.midX, y: r.minY)); p.addLine(to: CGPoint(x: r.midX, y: r.maxY)); return p }
    }
}
