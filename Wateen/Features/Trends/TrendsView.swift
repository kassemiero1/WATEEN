import Charts
import SwiftUI
import WateenCore

/// One place for every metric's history: week, month or six months, with
/// the period average and your usual range.
struct TrendsView: View {
    @State var metric: TrendMetric = .recovery
    @State private var period: Period = .month
    @State private var points: [TrendPoint] = []

    enum Period: Int, CaseIterable, Identifiable {
        case week = 7, month = 30, sixMonths = 182
        var id: Self { self }
        var title: String {
            switch self {
            case .week: "Week"
            case .month: "Month"
            case .sixMonths: "6 months"
            }
        }
    }

    var body: some View {
        Screen(title: "Trends") {
            HStack {
                Menu {
                    Picker(tr("Metric"), selection: $metric) {
                        ForEach(TrendMetric.allCases) { Text(tr($0.title)).tag($0) }
                    }
                } label: {
                    HStack(spacing: 4) {
                        Text(tr(metric.title)).font(.title3.weight(.semibold))
                        Image(systemName: "chevron.down").font(.footnote.weight(.semibold))
                    }
                    .foregroundStyle(.wText)
                    .frame(minHeight: 44)
                }
                .accessibilityLabel(tr("Metric: %@", tr(metric.title)))
                Spacer()
                InfoButton(id: metric.info)
            }

            Picker(tr("Period"), selection: $period) {
                ForEach(Period.allCases) { Text(tr($0.title)).tag($0) }
            }
            .pickerStyle(.segmented)

            TrendCard(metric: metric, points: points, period: period)

            if points.contains(where: \.imported) {
                Text("Faded points are from your Whoop export.").font(.caption).foregroundStyle(.wText3)
            }

            HighlightsSection()
        }
        .pageCoach(.trends)
        .task(id: "\(metric.rawValue)-\(period.rawValue)") {
            points = TrendData.series(metric, days: period.rawValue)
        }
    }
}

struct TrendCard: View {
    let metric: TrendMetric
    let points: [TrendPoint]
    let period: TrendsView.Period

    var body: some View {
        let values = points.map(\.value)
        let avg = Stats.mean(values)
        let sd = Stats.sd(values)
        Card {
            VStack(alignment: .leading, spacing: Spacing.s) {
                HStack(alignment: .firstTextBaseline) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Average").capsLabel()
                        Text(avg.map(metric.format) ?? "—").font(.title2.bold()).foregroundStyle(.wText)
                    }
                    Spacer()
                    stat("Lowest", values.min())
                    stat("Highest", values.max())
                }
                if points.count >= 2 {
                    Chart {
                        if let avg, let sd, points.count >= 7 {
                            RectangleMark(xStart: .value("From", points.first!.day), xEnd: .value("To", points.last!.day),
                                          yStart: .value("Low", avg - sd), yEnd: .value("High", avg + sd))
                                .foregroundStyle(Palette.ai.opacity(0.08))
                        }
                        ForEach(points) { p in
                            if period == .sixMonths {
                                LineMark(x: .value("Day", p.day, unit: .day), y: .value("Value", p.value))
                                    .foregroundStyle(Palette.ai)
                                    .interpolationMethod(.monotone)
                            } else {
                                BarMark(x: .value("Day", p.day, unit: .day), y: .value("Value", p.value))
                                    .foregroundStyle(CategoryGradient.diagonal(CategoryGradient.ai))
                                    .opacity(p.imported ? 0.45 : 1)
                                    .cornerRadius(4)
                            }
                        }
                        if let avg {
                            RuleMark(y: .value("Average", avg))
                                .foregroundStyle(.wText2)
                                .lineStyle(StrokeStyle(lineWidth: 1, dash: [4, 4]))
                        }
                    }
                    .frame(height: 190)
                    .chartXAxis {
                        AxisMarks(values: .stride(by: .day, count: period == .week ? 1 : period == .month ? 7 : 30)) { _ in
                            AxisValueLabel(format: period == .week ? .dateTime.weekday(.narrow) : .dateTime.day().month(.abbreviated))
                        }
                    }
                    .accessibilityRepresentation {
                        Text(tr("%@: average %@ over %lld days", tr(metric.title), avg.map(metric.format) ?? "—", points.count))
                    }
                    Text("The dashed line is the average. The shaded band is your usual range (average ± 1 SD).")
                        .font(.caption).foregroundStyle(.wText2)
                } else {
                    PendingNote(text: "Not enough days yet for this metric. Wear the band, or import your Whoop data in Settings.")
                }
            }
        }
    }

    private func stat(_ label: String, _ v: Double?) -> some View {
        VStack(alignment: .trailing, spacing: 2) {
            Text(tr(label)).capsLabel()
            Text(v.map(metric.format) ?? "—").font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
        }
        .padding(.leading, Spacing.s)
    }
}

/// Bests and lows over 1 month, 3 months or all time.
struct HighlightsSection: View {
    @State private var span = 30
    @State private var h: Highlights?

    var body: some View {
        VStack(alignment: .leading, spacing: Spacing.xs) {
            SectionHeader("Highlights")
            Picker(tr("Period"), selection: $span) {
                Text(tr("1 month")).tag(30)
                Text(tr("3 months")).tag(91)
                Text(tr("All time")).tag(3650)
            }
            .pickerStyle(.segmented)
            Card {
                if let h, !h.isEmpty {
                    VStack(spacing: Spacing.xs) {
                        row("Peak recovery", h.bestRecovery, .recovery)
                        row("Lowest recovery", h.lowestRecovery, .recovery)
                        row("Longest sleep", h.longestSleep, .sleepHours)
                        row("Highest strain", h.maxStrain, .strain)
                        row("Highest HRV", h.highestHRV, .hrv)
                        row("Lowest HRV", h.lowestHRV, .hrv)
                        row("Lowest resting HR", h.lowestRHR, .restingHR)
                        row("Highest resting HR", h.highestRHR, .restingHR)
                        Divider().overlay(.wSeparator)
                        count("Nights with 7 hours or more", h.sevenHourNights)
                        count("Days with high recovery (67+)", h.highRecoveryDays)
                        count("Hard days (strain 14+)", h.hardDays)
                    }
                } else {
                    PendingNote(text: "Your bests and lows appear after a few days with the band.")
                }
            }
        }
        .task(id: span) { h = Highlights(days: span) }
    }

    private func row(_ label: String, _ p: TrendPoint?, _ m: TrendMetric) -> some View {
        HStack(alignment: .firstTextBaseline) {
            Text(tr(label)).font(.footnote).foregroundStyle(.wText2)
            Spacer()
            if let p {
                Text(Fmt.date(p.day)).font(.caption).foregroundStyle(.wText3)
                Text(m.format(p.value)).font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
            } else {
                Text("—").foregroundStyle(.wText3)
            }
        }
        .accessibilityElement(children: .combine)
    }

    private func count(_ label: String, _ n: Int) -> some View {
        HStack {
            Text(tr(label)).font(.footnote).foregroundStyle(.wText2)
            Spacer()
            Text(Fmt.number(n)).font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
        }
        .accessibilityElement(children: .combine)
    }
}

struct TrendMiniChart: View {
    let points: [TrendPoint]
    var body: some View {
        Chart(points) { p in
            BarMark(x: .value("Day", p.day, unit: .day), y: .value("Value", p.value))
                .foregroundStyle(CategoryGradient.diagonal(CategoryGradient.recovery))
                .opacity(p.imported ? 0.45 : 1)
                .cornerRadius(3)
        }
        .chartXAxis { AxisMarks(values: .stride(by: .day, count: 7)) { _ in AxisValueLabel(format: .dateTime.day().month(.abbreviated)) } }
        .accessibilityHidden(true)
    }
}
