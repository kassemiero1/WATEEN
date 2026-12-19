import Charts
import SwiftUI
import WateenCore

/// Home: today's stress line (0-3) with the latest reading on the right.
struct StressHomeCard: View {
    @ObservedObject private var insights = BandInsights.shared
    @State private var scrub: Date?

    var body: some View {
        let pts = (insights.stress?.points ?? []).filter { $0.value != nil }
        // While you press and slide on the line, the header reads the minute under your finger.
        let picked = nearest(pts, to: scrub) { $0.time }
        let latest = picked ?? insights.stress?.latest
        WCard {
            VStack(alignment: .leading, spacing: 10) {
                WCardHeader(title: "Stress monitor")
                HStack(alignment: .firstTextBaseline) {
                    if let t = latest?.readAt() {
                        Text(picked == nil ? tr("Last updated %@", t.wTime) : t.wTime).font(.w(14)).foregroundStyle(.wText2)
                    } else {
                        Text(tr("No reading yet")).font(.w(14)).foregroundStyle(.wText2)
                    }
                    Spacer()
                    if let v = latest?.value {
                        Text(tr(StressGauge.word(StressMonitor.level(v)))).trackedCaps(12, color: StressHomeCard.color(v))
                        Text(Fmt.decimal(v)).font(.wNum(22, .bold)).monospacedDigit().foregroundStyle(.wText)
                    }
                }
                if pts.count >= 2 {
                    // Drawn from 5-minute means: a minute-by-minute line (about 1,000 points by
                    // evening) took up to 1.5 s to draw and stuttered Today's scrolling (found
                    // 19 Dec 2026). The header still reads the minute under your finger.
                    StressLine(points: StressLine.thinned(pts), picked: picked, scrub: $scrub)
                        .equatable()
                } else {
                    PendingNote(text: "Stress shows here once the band has a few minutes of still heart rate today.")
                }
                if !insights.baseline.isReady {
                    CalibrationBar(done: max(0, 3 - insights.calibrationNightsLeft), total: 3,
                                   text: tr("Wear the band to sleep tonight to calibrate"))
                }
            }
        }
    }

    static func color(_ v: Double) -> Color {
        // Same as the Stress Monitor page, as on WHOOP: low blue, medium green, high orange.
        StressColors.of(v)
    }
}

/// The Home stress line. Redrawn only when its points or the pressed minute change, not
/// each time something else on the page does.
private struct StressLine: View, Equatable {
    let points: [StressPoint]
    let picked: StressPoint?
    @Binding var scrub: Date?

    static func == (a: StressLine, b: StressLine) -> Bool { a.points == b.points && a.picked == b.picked }

    /// One point per 5 minutes (the mean of its readings), at the block's last reading.
    static func thinned(_ pts: [StressPoint]) -> [StressPoint] {
        guard pts.count > 300 else { return pts }
        var out: [StressPoint] = []
        var block: [StressPoint] = []
        var key = -1
        func flush() {
            guard let last = block.last else { return }
            let vals = block.compactMap(\.value)
            out.append(StressPoint(time: last.time, value: vals.isEmpty ? nil : vals.reduce(0, +) / Double(vals.count),
                                   active: block.contains(where: \.active)))
        }
        for p in pts {
            let k = Int(p.time.timeIntervalSince1970 / 300)
            if k != key { flush(); block = []; key = k }
            block.append(p)
        }
        flush()
        return out
    }

    var body: some View {
        Chart {
            ForEach(points) { p in
                AreaMark(x: .value("Time", p.time), y: .value("Stress", p.value ?? 0))
                    .foregroundStyle(LinearGradient(colors: [Palette.recoveryHigh.opacity(0.35), Palette.recoveryHigh.opacity(0)], startPoint: .top, endPoint: .bottom))
                    .interpolationMethod(.monotone)
                LineMark(x: .value("Time", p.time), y: .value("Stress", p.value ?? 0))
                    .foregroundStyle(Palette.recoveryHigh)
                    .lineStyle(StrokeStyle(lineWidth: 1.4))
                    .interpolationMethod(.monotone)
            }
            // The dot sits on the drawn line (its nearest 5-minute point); its colour is the minute's.
            if let picked, let v = picked.value, let on = nearest(points, to: picked.time, by: { $0.time }), let y = on.value {
                ScrubMark(x: on.time, y: y, color: StressHomeCard.color(v))
            }
        }
        .chartScrub($scrub)
        .chartYScale(domain: 0...3)
        .chartYAxis { AxisMarks(values: [0, 1, 2, 3]) { _ in AxisGridLine().foregroundStyle(Palette.separator); AxisValueLabel() } }
        .chartXAxis { AxisMarks(values: .automatic(desiredCount: 4)) { _ in AxisValueLabel(format: .dateTime.hour()) } }
        .frame(height: 130)
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityLabel(tr("Stress through the day"))
    }
}

/// Purple progress segments under a calibrating card.
struct CalibrationBar: View {
    let done: Int
    let total: Int
    let text: String
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(text).font(.w(15)).foregroundStyle(.wText)
            HStack(spacing: 5) {
                ForEach(0..<total, id: \.self) { i in
                    Capsule().fill(i < done ? Palette.ai : Palette.textPrimary.opacity(0.18)).frame(height: 4)
                }
            }
            .frame(maxWidth: 220)
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Palette.raised, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
    }
}

/// Home: the last 7 days of strain (blue, 0-21) and recovery (%, 0-100) on one chart.
struct StrainRecoveryHomeCard: View {
    @ObservedObject private var insights = BandInsights.shared
    @State private var scrubDay: Date?

    private struct Pt: Identifiable { let day: Date; let v: Double; let kind: String; var id: String { kind + "\(day.timeIntervalSince1970)" } }

    var body: some View {
        let cal = Fmt.calendar
        let today = cal.startOfDay(for: .now)
        let days = (0..<7).reversed().map { cal.date(byAdding: .day, value: -$0, to: today)! }
        let byDay = Dictionary(insights.week.map { (cal.startOfDay(for: $0.day), $0) }, uniquingKeysWith: { a, _ in a })
        // Strain plotted on the recovery scale: 21 strain = 100%.
        let strain = days.compactMap { d -> Pt? in
            let s = cal.isDate(d, inSameDayAs: today) ? nil : byDay[d]?.strain
            return s.map { Pt(day: d, v: $0 / 21 * 100, kind: "s") }
        }
        let rec = days.compactMap { d -> Pt? in
            let r = cal.isDate(d, inSameDayAs: today) ? insights.recovery?.score : byDay[d]?.recovery
            return r.map { Pt(day: d, v: Double($0), kind: "r") }
        }
        let pickedDay = scrubDay.map { cal.startOfDay(for: $0) }
        let pickedStrain = strain.first { $0.day == pickedDay }, pickedRec = rec.first { $0.day == pickedDay }
        WCard {
            VStack(alignment: .leading, spacing: 10) {
                WCardHeader(title: "Strain & recovery", chevron: false,
                            trailing: AnyView(Image(systemName: "info.circle").foregroundStyle(.wText2)))
                if strain.isEmpty && rec.isEmpty {
                    PendingNote(text: "Your week of strain and recovery fills in as you wear the band.")
                } else {
                    Chart {
                        RectangleMark(x: .value("Day", today, unit: .day), yStart: .value("", 0.0), yEnd: .value("", 100.0))
                            .foregroundStyle(Palette.textPrimary.opacity(0.07))
                        ForEach(strain) { p in
                            LineMark(x: .value("Day", p.day, unit: .day), y: .value("Strain", p.v), series: .value("k", "Strain"))
                                .foregroundStyle(Palette.activity)
                            PointMark(x: .value("Day", p.day, unit: .day), y: .value("Strain", p.v))
                                .foregroundStyle(Palette.activity)
                                .annotation(position: .top, spacing: 4) {
                                    Text(Fmt.decimal(p.v / 100 * 21)).font(.w(11, .bold)).foregroundStyle(Palette.activity)
                                }
                        }
                        ForEach(rec) { p in
                            LineMark(x: .value("Day", p.day, unit: .day), y: .value("Recovery", p.v), series: .value("k", "Recovery"))
                                .foregroundStyle(Palette.textTertiary)
                            PointMark(x: .value("Day", p.day, unit: .day), y: .value("Recovery", p.v))
                                .foregroundStyle(Palette.recovery(score: Int(p.v)))
                                .annotation(position: .bottom, spacing: 4) {
                                    Text("\(Int(p.v))%".displayDigits).font(.w(11, .bold)).foregroundStyle(.wText)
                                }
                        }
                        if let pickedDay, pickedStrain != nil || pickedRec != nil {
                            DayScrubMark(day: pickedDay,
                                         value: [pickedStrain.map { tr("Strain") + " " + Fmt.decimal($0.v / 100 * 21) },
                                                 pickedRec.map { tr("Recovery") + " " + "\(Int($0.v))%".displayDigits }]
                                             .compactMap { $0 }.joined(separator: " · "),
                                         detail: pickedDay.scrubDay)
                        }
                    }
                    .chartScrub($scrubDay)
                    .chartYScale(domain: 0...100)
                    .chartYAxis {
                        AxisMarks(position: .leading, values: [0, 33.3, 66.6, 100]) { v in
                            AxisGridLine().foregroundStyle(Palette.separator)
                            AxisValueLabel {
                                let i = Int(((v.as(Double.self) ?? 0) / 100 * 21).rounded())
                                Text("\(i)".displayDigits).font(.w(10, .bold)).foregroundStyle(Palette.activity)
                            }
                        }
                        AxisMarks(position: .trailing, values: [0, 33.3, 66.6, 100]) { v in
                            AxisValueLabel {
                                let p = Int((v.as(Double.self) ?? 0).rounded())
                                Text("\(p)%".displayDigits).font(.w(10, .bold))
                                    .foregroundStyle(p >= 67 ? Palette.recoveryHigh : p >= 34 ? Palette.recoveryMid : Palette.recoveryLow)
                            }
                        }
                    }
                    .chartXAxis {
                        AxisMarks(values: days) { v in
                            AxisValueLabel {
                                if let d = v.as(Date.self) {
                                    VStack(spacing: 0) {
                                        Text(d.wFormatted(.dateTime.weekday(.abbreviated)))
                                        Text(d.wFormatted(.dateTime.day()))
                                    }
                                    .font(.w(10, cal.isDate(d, inSameDayAs: today) ? .bold : .regular))
                                    .foregroundStyle(cal.isDate(d, inSameDayAs: today) ? Palette.textPrimary : Palette.textTertiary)
                                }
                            }
                        }
                    }
                    .frame(height: 210)
                    .environment(\.layoutDirection, .leftToRight)
                    .accessibilityLabel(tr("Strain and recovery for the last 7 days"))
                }
            }
        }
    }
}
