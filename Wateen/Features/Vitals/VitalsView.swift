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

/// Health Monitor, laid out like WHOOP's (Mazen's screenshot, 6 Dec): live heart rate
/// over a grid with its zone, a calibration banner while ranges are still being
/// learned, then a two-column grid of vitals with a range chip. Wateen's own cards
/// (Worth a look, health report) follow below.
struct VitalsView: View {
    @ObservedObject private var band = BandHub.ble
    @ObservedObject private var insights = BandInsights.shared
    @State private var vitals: [Vital] = []
    @State private var spo2: Double?
    @State private var reportURL: URL?
    @State private var beats: [Double] = []
    @State private var nights = 0
    @State private var open: MonitorTile.Model?
    @State private var trend: TrendMetric?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                heartRate
                if vitals.contains(where: { $0.low == nil }) && nights < 7 {
                    calibration.padding(.horizontal, 16).padding(.top, 24)
                }
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                    // WHOOP (IMG_6472-6476): a tile opens a card that explains it, with Open trend view.
                    ForEach(tiles, id: \.metric) { t in
                        Button { withAnimation(.easeOut(duration: 0.2)) { open = t } } label: { MonitorTile(tile: t) }
                            .buttonStyle(.plain)
                            .accessibilityHint(tr("Explains this vital"))
                    }
                }
                .padding(.horizontal, 16).padding(.top, 24)

                // Wateen's own cards, below WHOOP's.
                // WHOOP: "Share your health report" row, with a line under it.
                VStack(alignment: .leading, spacing: 14) {
                    Group {
                        if let reportURL {
                            ShareLink(item: reportURL) { reportRow }
                        } else {
                            Button { reportURL = HealthReport.make(vitals: vitals) } label: { reportRow }
                        }
                    }
                    .buttonStyle(.plain)
                    Text("Printable one-page report of your last 30 days, for your doctor, coach or anyone you choose.")
                        .font(.system(size: 15)).foregroundStyle(.wText2)
                }
                .padding(.horizontal, 16).padding(.top, 24)

                // Wateen's own cards, below WHOOP's.
                VStack(alignment: .leading, spacing: 12) {
                    let flagged = vitals.filter { $0.status == .above || $0.status == .below }
                    if flagged.count >= 2 {
                        AICard(title: "Worth a look") {
                            HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
                                ClaimChip(kind: .pattern)
                                Text(tr("%lld of your vitals are outside your usual range. When several move together it can mean your body is fighting something: rest and drink more today.", flagged.count))
                            }
                        }
                    }
                    Text("Wateen is not a medical device. Blood oxygen shows only when it came from a Whoop export, because the band doesn't share it with Wateen.")
                        .font(.caption).foregroundStyle(.wText3)
                }
                .padding(.horizontal, 16).padding(.top, 24).padding(.bottom, 40)
            }
        }
        .overlay {
            if let t = open {
                VitalInfoCard(tile: t, close: { withAnimation(.easeOut(duration: 0.2)) { open = nil } }, openTrend: { m in
                    open = nil
                    trend = m
                })
                .transition(.opacity)
            }
        }
        .navigationDestination(item: $trend) { m in TrendsView(metric: m) }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .principal) {
                Text("Health monitor").homeCaps(14).accessibilityAddTraits(.isHeader)
            }
        }
        .pageCoach(.vitals)
        .task {
            vitals = [.respiratoryRate, .restingHR, .hrv, .skinTemp].map { Vital.make($0, measured: $0 != .respiratoryRate) }
            spo2 = BandStore.shared.savedImport()?.days.sorted { $0.cycleStart < $1.cycleStart }.last { $0.spo2 != nil }?.spo2
            nights = min(7, TrendData.series(.restingHR, days: 30).filter { !$0.imported }.count)
            if let b = band.liveBPM { beats = [Double(b)] }
        }
        .onChange(of: band.liveBPM) { _, b in
            guard let b else { return }
            beats.append(Double(b))
            if beats.count > 90 { beats.removeFirst(beats.count - 90) }
        }
    }

    // MARK: Heart rate

    private var zone: Int? { band.liveBPM.flatMap { b in insights.zones?.zone(for: Double(b)) } }

    private var heartRate: some View {
        HStack(alignment: .top, spacing: 0) {
            VStack(alignment: .leading, spacing: 0) {
                Text("Heart rate").homeCaps(12.5)
                Image(systemName: "heart.fill").font(.system(size: 19)).foregroundStyle(Color(hex: 0x3D8FE0))
                    .symbolEffect(.pulse, isActive: band.liveBPM != nil)
                    .padding(.top, 8).accessibilityHidden(true)
                Text((band.liveBPM.map { "\($0)" } ?? "—").displayDigits)
                    .font(.system(size: 34, weight: .bold)).monospacedDigit()
                    .foregroundStyle(band.liveBPM == nil ? Palette.textTertiary : Palette.textPrimary)
                    .padding(.top, 2)
                Text("bpm").homeCaps(11)
                Text(tr("Zone %lld", zone.map { $0 + 1 } ?? 0)).font(.system(size: 15)).foregroundStyle(.wText2)
                    .padding(.top, 8)
                HStack(spacing: 2) {
                    ForEach(0..<5, id: \.self) { i in
                        Capsule().fill(zone.map { i <= $0 } == true ? ZoneColor.all[i] : Palette.track)
                            .frame(width: 20, height: 2)
                    }
                }
                .padding(.top, 7)
            }
            .accessibilityElement(children: .combine)
            Spacer(minLength: 12)
            LiveLine(values: beats)
                .frame(maxWidth: .infinity, minHeight: 120, maxHeight: 120)
                .padding(.top, 8)
                .accessibilityHidden(true)
        }
        .padding(.horizontal, 24).padding(.top, 10).padding(.bottom, 16)
        .background { GridBackdrop() }
    }

    private var calibration: some View {
        let left = max(0, 7 - nights)
        return VStack(alignment: .leading, spacing: 16) {
            Text(tr("Wear your band to sleep %lld more nights to calibrate.", left))
                .font(.system(size: 15)).foregroundStyle(.wText)
            HStack(spacing: 4) {
                ForEach(0..<7, id: \.self) { i in
                    Capsule().fill(i < nights ? Color(hex: 0xC456D8) : Palette.textPrimary.opacity(0.18)).frame(height: 4)
                }
            }
            .accessibilityHidden(true)
        }
        .padding(.horizontal, 16).padding(.vertical, 18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(light: 0xF1E6F4, dark: 0x352A3B), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
    }

    private var reportRow: some View {
        HStack(spacing: 14) {
            Image(systemName: "square.and.arrow.up").font(.system(size: 18)).foregroundStyle(.wText2)
            Text("Share your health report").homeCaps(12)
            Spacer()
        }
        .padding(.horizontal, 16).frame(height: 54)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        .contentShape(Rectangle())
    }

    // MARK: Tiles

    private var tiles: [MonitorTile.Model] {
        func v(_ m: TrendMetric) -> Vital? { vitals.first { $0.metric == m } }
        return [
            .init(metric: "Respiratory rate", symbol: "lungs", vital: v(.respiratoryRate), number: v(.respiratoryRate)?.latest.map { Fmt.decimal($0) }, unit: tr("rpm")),
            .init(metric: "Blood oxygen (SpO₂)", symbol: "drop", vital: nil, number: spo2.map { "\(Int($0.rounded()))".displayDigits }, unit: "%"),
            .init(metric: "RHR", symbol: "heart", vital: v(.restingHR), number: v(.restingHR)?.latest.map { "\(Int($0.rounded()))".displayDigits }, unit: tr("bpm")),
            .init(metric: "HRV", symbol: "waveform.path.ecg", vital: v(.hrv), number: v(.hrv)?.latest.map { "\(Int($0.rounded()))".displayDigits }, unit: tr("ms")),
            .init(metric: "Skin temp (from baseline)", symbol: "thermometer.medium", vital: v(.skinTemp), number: v(.skinTemp)?.latest.map { Fmt.signed($0) }, unit: "°"),
        ]
    }
}

/// One Health Monitor tile: icon and caps title, big value with a small unit, range chip.
struct MonitorTile: View {
    struct Model: Identifiable {
        var id: String { metric }
        let metric: String
        let symbol: String
        let vital: Vital?
        let number: String?
        let unit: String
    }
    let tile: Model

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .top, spacing: 12) {
                Image(systemName: tile.symbol).font(.system(size: 15)).foregroundStyle(.wText2).frame(width: 20)
                Text(tr(tile.metric)).homeCaps(10.3).fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 10)
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(tile.number ?? "--").font(.system(size: 34, weight: .bold)).monospacedDigit()
                    .foregroundStyle(.wText)
                if tile.number != nil { Text(tile.unit).font(.system(size: 17)).foregroundStyle(.wText) }
                if tile.vital?.measured == false { ClaimChip(kind: .estimate) }
            }
            .lineLimit(1).minimumScaleFactor(0.6)
            .environment(\.layoutDirection, .leftToRight)
            Spacer(minLength: 8)
            HStack(spacing: 8) {
                Circle().fill(dot).frame(width: 7, height: 7)
                Text(tr(chip)).font(.system(size: 12, weight: .semibold)).foregroundStyle(.wText)
            }
            .padding(.horizontal, 8).frame(height: 22)
            .background(Palette.textPrimary.opacity(0.08), in: RoundedRectangle(cornerRadius: 5, style: .continuous))
        }
        .padding(.horizontal, 12).padding(.top, 16).padding(.bottom, 12)
        .frame(maxWidth: .infinity, minHeight: 127, alignment: .topLeading)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .accessibilityElement(children: .combine)
        .accessibilityValue(range)
    }

    private var chip: String { tile.chip }
    private var dot: Color { tile.dot }
    private var range: String { tile.range }
}

extension MonitorTile.Model {
    var chip: String {
        guard let v = vital else { return number == nil ? "Not from the band" : "From Whoop" }
        switch v.status {
        case .inRange: return "Within range"
        case .above: return "Above range"
        case .below: return "Below range"
        case .calibrating, .none: return "Calibrating range"
        }
    }

    var dot: Color {
        switch vital?.status {
        case .some(.inRange): Palette.recoveryHigh
        case .some(.above), .some(.below): Palette.caution
        default: Palette.textPrimary
        }
    }

    var range: String {
        guard let v = vital, let lo = v.low, let hi = v.high else { return "" }
        return v.metric.format(lo) + " – " + v.metric.format(hi)
    }
}

/// The card a Health Monitor tile opens (layout from WHOOP IMG_6472-6476, Wateen's own words):
/// icon, status square with name and range state, what the vital is, how its range is
/// learned or where last night sat, a not-a-medical-device line, and Open trend view.
private struct VitalInfoCard: View {
    let tile: MonitorTile.Model
    let close: () -> Void
    let openTrend: (TrendMetric) -> Void

    var body: some View {
        ZStack {
            Color.black.opacity(0.6).ignoresSafeArea().onTapGesture(perform: close)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 0) {
                HStack(alignment: .top) {
                    Image(systemName: tile.symbol).font(.system(size: 28, weight: .light)).foregroundStyle(.wText2)
                        .padding(.top, 24)
                    Spacer()
                    Button(action: close) {
                        Image(systemName: "xmark").font(.system(size: 16, weight: .semibold)).foregroundStyle(.wText)
                            .frame(width: 44, height: 44)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(tr("Close"))
                    .padding(.trailing, -12)
                }
                HStack(alignment: .top, spacing: 10) {
                    Circle().fill(tile.dot).frame(width: 6, height: 6)
                        .frame(width: 22, height: 22)
                        .background(Palette.textPrimary.opacity(0.1), in: RoundedRectangle(cornerRadius: 5))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(tr(tile.metric)).homeCaps(12)
                        Text(tr(tile.chip)).homeCaps(12, color: Palette.textSecondary)
                    }
                }
                .padding(.top, 14)
                .accessibilityElement(children: .combine)
                VStack(alignment: .leading, spacing: 16) {
                    Text(tr(about)).font(.system(size: 15.5)).foregroundStyle(.wText)
                    Text(status).font(.system(size: 15.5)).foregroundStyle(.wText)
                }
                .lineSpacing(3)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.top, 10)
                Text("This is not a medical device. Talk to a doctor before making medical decisions.")
                    .font(.system(size: 12)).foregroundStyle(.wText2)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, 14)
                if let m = tile.vital?.metric {
                    Button { openTrend(m) } label: {
                        Text("Open trend view").homeCaps(12)
                            .frame(maxWidth: .infinity, minHeight: 42)
                            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(Palette.textPrimary.opacity(0.35), lineWidth: 1.5))
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .padding(.top, 20)
                }
            }
            .padding(.horizontal, 20).padding(.bottom, 24)
            .frame(maxWidth: 340)
            .background(WCardFill(), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .padding(.horizontal, 26)
            .accessibilityAddTraits(.isModal)
        }
    }

    private var about: String {
        switch tile.metric {
        case "Respiratory rate": "Breaths per minute while you sleep, worked out from the rhythm in your heartbeats. It stays very steady from night to night, so even a small rise is worth noticing."
        case "Blood oxygen (SpO₂)": "How much of your blood is carrying oxygen. Your band doesn't send this to Wateen, so it shows only from a Whoop data export."
        case "RHR": "Your lowest steady heart rate while you sleep. A few beats above your normal can follow a hard day, a late meal, alcohol, stress or the start of an illness."
        case "HRV": "The tiny changes in time between heartbeats during sleep. Above your normal usually means your body has recovered well; below it means it's still under load."
        default: "Your wrist skin temperature during sleep, shown as the change from your own normal. A warm room, illness or your cycle can move it."
        }
    }

    private var status: String {
        guard let v = tile.vital else { return "" }
        switch v.status {
        case .calibrating, .none: return tr("Your range is learned after 7 nights with the band in the last 30 days. Then each morning shows whether last night was below, within or above it.")
        case .inRange: return tr("Last night was within your usual range (%@).", tile.range)
        case .above: return tr("Last night was above your usual range (%@).", tile.range)
        case .below: return tr("Last night was below your usual range (%@).", tile.range)
        }
    }
}

/// Faint square grid behind the live heart rate.
private struct GridBackdrop: View {
    var body: some View {
        Canvas { ctx, size in
            var p = Path()
            let step: CGFloat = 20
            stride(from: 0, through: size.width, by: step).forEach { x in p.move(to: CGPoint(x: x, y: 0)); p.addLine(to: CGPoint(x: x, y: size.height)) }
            stride(from: 0, through: size.height, by: step).forEach { y in p.move(to: CGPoint(x: 0, y: y)); p.addLine(to: CGPoint(x: size.width, y: y)) }
            ctx.stroke(p, with: .color(Palette.textPrimary.opacity(0.05)), lineWidth: 1)
        }
        .mask(LinearGradient(colors: [.clear, .black, .black, .clear], startPoint: .top, endPoint: .bottom))
    }
}

/// The live heart-rate line: beats received while this page is open, newest at the right
/// with a white dot on a dashed "now" line.
private struct LiveLine: View {
    let values: [Double]
    private let blue = Color(hex: 0x3D8FE0)

    var body: some View {
        GeometryReader { g in
            let w = g.size.width - 10, h = g.size.height
            let lo = (values.min() ?? 60) - 10, hi = (values.max() ?? 100) + 10
            let pts: [CGPoint] = values.isEmpty ? [] : values.enumerated().map { i, v in
                let x = values.count == 1 ? 0 : w * CGFloat(i) / CGFloat(values.count - 1)
                return CGPoint(x: values.count == 1 ? w : x, y: h * (1 - CGFloat((v - lo) / max(1, hi - lo))))
            }
            ZStack(alignment: .topLeading) {
                Path { p in p.move(to: CGPoint(x: w, y: 0)); p.addLine(to: CGPoint(x: w, y: h)) }
                    .stroke(Palette.textSecondary, style: StrokeStyle(lineWidth: 1, dash: [3, 4]))
                if pts.count > 1 {
                    Path { p in
                        p.move(to: CGPoint(x: pts[0].x, y: h))
                        pts.forEach { p.addLine(to: $0) }
                        p.addLine(to: CGPoint(x: pts.last!.x, y: h)); p.closeSubpath()
                    }
                    .fill(LinearGradient(colors: [blue.opacity(0.35), blue.opacity(0)], startPoint: .top, endPoint: .bottom))
                    Path { p in p.addLines(pts) }.stroke(blue, style: StrokeStyle(lineWidth: 2.5, lineJoin: .round))
                }
                if let last = pts.last {
                    Circle().fill(.white).frame(width: 12, height: 12).position(last)
                }
            }
        }
        .environment(\.layoutDirection, .leftToRight)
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
