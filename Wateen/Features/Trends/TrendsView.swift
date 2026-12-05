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
        var short: String {
            switch self {
            case .week: "W"
            case .month: "M"
            case .sixMonths: "6M"
            }
        }
    }

    @State private var page = 0   // 0 = the period ending today, -1 the one before…

    var body: some View {
        let end = Fmt.calendar.date(byAdding: .day, value: page * period.rawValue, to: .now)!
        let values = points.map(\.value)
        let avg = Stats.mean(values)
        // Rebuilt from WHOOP's Trend view (IMG_6386, 6444): centred title, metric
        // dropdown, average headline with W/M/6M, date pager, one bar chart with AVG line.
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                Menu {
                    Picker(tr("Metric"), selection: $metric) {
                        ForEach(TrendMetric.allCases) { Text(tr($0.title)).tag($0) }
                    }
                } label: {
                    HStack(spacing: 10) {
                        Image(systemName: "chart.bar").font(.system(size: 15, weight: .light))
                        Text(tr(metric.title)).trackedCaps(12)
                        Spacer()
                        Image(systemName: "chevron.down").font(.system(size: 14, weight: .semibold))
                    }
                    .foregroundStyle(.wText)
                    .padding(.horizontal, 16).frame(height: 56)
                    .background(Color(light: 0xE6E8EA, dark: 0x383F43), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                }
                .accessibilityLabel(tr("Metric: %@", tr(metric.title)))

                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(tr("Average")).trackedCaps(11, color: Palette.textSecondary)
                        Text((avg.map(metric.format) ?? "—").displayDigits)
                            .font(.system(size: 33, weight: .bold).width(.condensed)).monospacedDigit().foregroundStyle(.wText)
                            .lineLimit(1).minimumScaleFactor(0.6)
                    }
                    Spacer()
                    VStack(alignment: .trailing, spacing: 10) {
                        PeriodSwitch(period: $period).onChange(of: period) { page = 0 }
                        HStack(spacing: 12) {
                            Button { page -= 1 } label: { Image(systemName: "chevron.backward") }
                                .accessibilityLabel(tr("Earlier"))
                            Text(rangeText(end: end)).trackedCaps(10.5)
                            Button { page += 1 } label: { Image(systemName: "chevron.forward") }
                                .disabled(page >= 0).accessibilityLabel(tr("Later"))
                        }
                        .font(.system(size: 13, weight: .semibold)).foregroundStyle(.wText)
                        .environment(\.layoutDirection, .leftToRight)
                    }
                }

                if let avg {
                    Text(tr("Your average %@ over these %lld days was %@.", tr(metric.title).lowercased(), period.rawValue, metric.format(avg)).displayDigits)
                        .font(.system(size: 14)).foregroundStyle(.wText)
                        .fixedSize(horizontal: false, vertical: true)
                }

                TrendCard(metric: metric, points: points, period: period)

                if points.contains(where: \.imported) {
                    Text(tr("Faded points are from your Whoop export.")).font(.system(size: 12)).foregroundStyle(.wText3)
                }

                HighlightsSection()
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 96)
        }
        .whoopPage()
        .detailNav("Trend view") { InfoButton(id: metric.info) }
        .pageCoach(.trends)
        .task(id: "\(metric.rawValue)-\(period.rawValue)-\(page)") {
            points = TrendData.series(metric, days: period.rawValue, now: end)
        }
    }

    private func rangeText(end: Date) -> String {
        let start = Fmt.calendar.date(byAdding: .day, value: -(period.rawValue - 1), to: end)!
        return start.wFormatted(.dateTime.month(.abbreviated).day()) + " - " + end.wFormatted(.dateTime.month(.abbreviated).day().year(.twoDigits))
    }
}

/// WHOOP's W / M / 6M switch (IMG_6386): 42 pt tall, dark track, lighter selected segment.
struct PeriodSwitch: View {
    @Binding var period: TrendsView.Period
    var body: some View {
        HStack(spacing: 0) {
            ForEach(TrendsView.Period.allCases) { p in
                Button { withAnimation(.snappy) { period = p } } label: {
                    Text(tr(p.short)).trackedCaps(11)
                        .frame(width: 58, height: 34)
                        .background(period == p ? Color(light: 0xFFFFFF, dark: 0x2C3033) : .clear,
                                    in: RoundedRectangle(cornerRadius: 8, style: .continuous))
                }
                .buttonStyle(.plain)
                .accessibilityLabel(tr(p.title))
                .accessibilityAddTraits(period == p ? .isSelected : [])
            }
        }
        .padding(4)
        .background(Color(light: 0xE6E8EA, dark: 0x15191D), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
        .environment(\.layoutDirection, .leftToRight)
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
        VStack(alignment: .leading, spacing: Spacing.s) {
                HStack {
                    stat("Lowest", values.min())
                    stat("Highest", values.max())
                    Spacer()
                }
                if points.count >= 2 {
                    Chart {
                        if let avg, let sd, points.count >= 7 {
                            RectangleMark(xStart: .value("From", points.first!.day), xEnd: .value("To", points.last!.day),
                                          yStart: .value("Low", avg - sd), yEnd: .value("High", avg + sd))
                                .foregroundStyle(Palette.textPrimary.opacity(0.05))
                        }
                        ForEach(points) { p in
                            if period == .sixMonths {
                                LineMark(x: .value("Day", p.day, unit: .day), y: .value("Value", p.value))
                                    .foregroundStyle(Color(light: 0x5F84A6, dark: 0xAFC4D6))
                                    .interpolationMethod(.monotone)
                            } else {
                                BarMark(x: .value("Day", p.day, unit: .day), y: .value("Value", p.value))
                                    .foregroundStyle(Color(light: 0x5F84A6, dark: 0xAFC4D6))
                                    .opacity(p.imported ? 0.45 : 1)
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

    private func stat(_ label: String, _ v: Double?) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(tr(label)).trackedCaps(10, color: Palette.textSecondary)
            Text(v.map(metric.format) ?? "—").font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
        }
        .padding(.trailing, Spacing.m)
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
