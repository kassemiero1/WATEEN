import SwiftUI
import Charts
import WateenCore

// MARK: - WHOOP detail-page kit (stage 3, measured from IMG_6534-6538 / 6539)
//
// Centred caps nav title with an info button, a big hero ring, a darker
// contributor block with "today vs. your last 30 days" rows, and weekly trend
// cards (bars or a line with dots). Sizes are in docs/WATEEN_DESIGN_SPEC.md.

extension View {
    /// Small centred caps title ("TODAY") with an optional trailing control,
    /// like WHOOP's Recovery / Sleep / Strain pages. Back stays the system one.
    func detailNav<Trailing: View>(_ title: String, @ViewBuilder trailing: () -> Trailing) -> some View {
        self
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text(tr(title)).trackedCaps(13.5).accessibilityAddTraits(.isHeader)
                }
                ToolbarItem(placement: .topBarTrailing) { trailing() }
            }
            .toolbarBackground(.hidden, for: .navigationBar)
    }
}

/// The big score ring: ≈ 260 pt, 16 pt stroke, Wateen mark over the number.
struct HeroRing: View {
    let progress: Double?
    let color: Color
    let value: String?
    var unit: String? = nil
    let label: String
    var size: CGFloat = 260
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var shown: Double = 0

    var body: some View {
        ZStack {
            Circle().stroke(Color(light: 0xE6E8EA, dark: 0x34393C), lineWidth: 16)
            if let progress {
                Circle()
                    .trim(from: 0, to: max(0.004, min(shown, 1)))
                    .stroke(color, style: StrokeStyle(lineWidth: 16, lineCap: .butt))
                    .rotationEffect(.degrees(-90))
                    .onAppear {
                        if reduceMotion { shown = progress } else {
                            withAnimation(.spring(response: 1.1, dampingFraction: 0.9).delay(0.1)) { shown = progress }
                        }
                    }
                    .onChange(of: progress) { _, new in shown = new }
            }
            VStack(spacing: 6) {
                WateenMarkView(size: 22).opacity(0.75)
                HStack(alignment: .firstTextBaseline, spacing: 1) {
                    Text((value ?? "—").displayDigits)
                        .font(.system(size: 70, weight: .bold).width(.condensed))
                        .monospacedDigit()
                    if let unit, value != nil {
                        Text(unit).font(.system(size: 30, weight: .semibold).width(.condensed))
                    }
                }
                .foregroundStyle(value == nil ? Palette.textTertiary : Palette.textPrimary)
                .lineLimit(1).minimumScaleFactor(0.5)
                .environment(\.layoutDirection, .leftToRight)
                Text(tr(label)).trackedCaps(13)
            }
            .padding(.horizontal, 30)
        }
        .frame(width: size, height: size)
        .frame(maxWidth: .infinity)
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tr(label))
        .accessibilityValue(value.map { $0 + (unit ?? "") } ?? tr("No score yet"))
    }
}

/// One contributor: icon, caps label, today's value with your 30-day normal under it.
struct ContributorRow: View {
    let symbol: String
    let label: String
    let value: String?
    let usual: String?
    var dir: TrendArrow.Dir? = nil
    var good: Bool? = nil

    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: symbol).font(.system(size: 15, weight: .light)).foregroundStyle(.wText2)
                .frame(width: 22)
            Text(tr(label)).trackedCaps(11.5)
            Spacer(minLength: 8)
            VStack(alignment: .trailing, spacing: 1) {
                Text((value ?? "—").displayDigits)
                    .font(.system(size: 21, weight: .semibold).width(.condensed)).monospacedDigit()
                    .foregroundStyle(value == nil ? Palette.textTertiary : Palette.textPrimary)
                if let usual {
                    Text(usual.displayDigits).font(.system(size: 11, weight: .medium)).monospacedDigit().foregroundStyle(.wText2)
                }
            }
            if let dir { TrendArrow(dir: dir, good: good).frame(width: 10) } else { Color.clear.frame(width: 10) }
        }
        .frame(minHeight: 66)
        .accessibilityElement(children: .combine)
    }
}

/// WHOOP's darker contributor panel under the hero ring, with the
/// "today vs. last 30 days" key at the bottom.
struct ContributorBlock<Content: View>: View {
    /// Sleep's block shows the Poor / Sufficient / Optimal key instead (IMG_6539).
    var ratingKey = false
    @ViewBuilder var content: Content
    var body: some View {
        VStack(spacing: 0) {
            Triangle().fill(Color(light: 0xF2F3F4, dark: 0x1B1F22)).frame(width: 16, height: 8)
            VStack(spacing: 0) {
                content
                if ratingKey {
                    HStack(spacing: 14) {
                        ForEach(Rating.allCases, id: \.self) { r in
                            HStack(spacing: 6) {
                                Capsule().fill(r.color).frame(width: 12, height: 3)
                                Text(tr(r.title)).font(.system(size: 12)).foregroundStyle(.wText2)
                            }
                        }
                        Spacer()
                    }
                    .padding(.horizontal, 14).frame(height: 32)
                    .background(Color(light: 0xE9EBED, dark: 0x090A0B), in: RoundedRectangle(cornerRadius: 6, style: .continuous))
                    .padding(.top, 8).padding(.bottom, 14)
                } else {
                HStack(spacing: 6) {
                    HStack(spacing: 1) {
                        Image(systemName: "arrowtriangle.up.fill").foregroundStyle(Palette.recoveryHigh)
                        Image(systemName: "arrowtriangle.down.fill").foregroundStyle(Palette.caution)
                    }
                    .font(.system(size: 6))
                    Text(tr("Today")).font(.system(size: 12, weight: .semibold)).foregroundStyle(.wText)
                    + Text(" ") + Text(tr("vs. last 30 days")).font(.system(size: 12)).foregroundStyle(.wText2)
                    Spacer()
                }
                .padding(.horizontal, 14).frame(height: 32)
                .background(Color(light: 0xE9EBED, dark: 0x080A0B), in: RoundedRectangle(cornerRadius: 6, style: .continuous))
                .padding(.top, 8).padding(.bottom, 14)
                }
            }
            .padding(.horizontal, 16)
            .background(LinearGradient(colors: [Color(light: 0xF2F3F4, dark: 0x1B1F22), Color(light: 0xF7F8F9, dark: 0x111417)],
                                       startPoint: .top, endPoint: .bottom),
                        in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        }
    }
}

/// 1 pt line between contributor rows (#3A3E41, IMG_6534).
struct RowDivider: View {
    var body: some View { Rectangle().fill(Color(light: 0xDDE0E3, dark: 0x3A3E41)).frame(height: 1) }
}

private struct Triangle: Shape {
    func path(in r: CGRect) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: r.midX, y: r.minY))
        p.addLine(to: CGPoint(x: r.maxX, y: r.maxY))
        p.addLine(to: CGPoint(x: r.minX, y: r.maxY))
        p.closeSubpath()
        return p
    }
}

/// Today's value and the mean of the 30 days before it, for one trend metric.
struct TodayVsUsual {
    let today: Double?
    let usual: Double?

    init(_ metric: TrendMetric, now: Date = .now) {
        let pts = TrendData.series(metric, days: 31, now: now)
        let start = Fmt.calendar.startOfDay(for: now)
        today = pts.last(where: { $0.day == start })?.value
        let past = pts.filter { $0.day < start }.map(\.value)
        usual = past.isEmpty ? nil : past.reduce(0, +) / Double(past.count)
    }

    /// Up/down against the usual, flat inside 2 %.
    var dir: TrendArrow.Dir? {
        guard let today, let usual, usual != 0 else { return nil }
        let d = (today - usual) / abs(usual)
        return d > 0.02 ? .up : d < -0.02 ? .down : .flat
    }
}

/// WHOOP's weekly trend card: caps header with chevron, 7 days, today
/// highlighted. Bars for scores, a line with dots for vitals.
struct WeeklyTrendCard: View {
    enum Style { case bars, line }
    let metric: TrendMetric
    var title: String? = nil
    let style: Style
    let color: Color
    var todayColor: Color? = nil
    var label: (Double) -> String

    var body: some View {
        let cal = Fmt.calendar
        let today = cal.startOfDay(for: .now)
        let days = (0..<7).map { cal.date(byAdding: .day, value: $0 - 6, to: today)! }
        let pts = TrendData.series(metric, days: 7)
        let byDay = Dictionary(pts.map { ($0.day, $0.value) }, uniquingKeysWith: { a, _ in a })
        let values = pts.map(\.value)
        let lo = style == .bars ? 0 : (values.min() ?? 0) * 0.85
        let hi = max((values.max() ?? 1) * (style == .bars ? 1.12 : 1.12), lo + 1)

        NavigationLink { TrendsView(metric: metric) } label: {
            VStack(alignment: .leading, spacing: 14) {
                WCardHeader(title: title ?? metric.title)
                Chart {
                    RectangleMark(x: .value("Day", today, unit: .day), yStart: .value("lo", lo), yEnd: .value("hi", hi))
                        .foregroundStyle(Palette.textPrimary.opacity(0.10))
                    ForEach(days, id: \.self) { d in
                        if let v = byDay[d] {
                            switch style {
                            case .bars:
                                BarMark(x: .value("Day", d, unit: .day), yStart: .value("lo", lo), yEnd: .value("v", v), width: .fixed(15))
                                    .foregroundStyle(d == today ? (todayColor ?? color) : color)
                                    .annotation(position: .top, spacing: 4) {
                                        Text(label(v).displayDigits).font(.system(size: 12, weight: .semibold).width(.condensed))
                                            .foregroundStyle(d == today ? (todayColor ?? Palette.textPrimary) : Palette.textPrimary)
                                    }
                            case .line:
                                AreaMark(x: .value("Day", d, unit: .day), yStart: .value("lo", lo), yEnd: .value("v", v))
                                    .foregroundStyle(color.opacity(0.10))
                                LineMark(x: .value("Day", d, unit: .day), y: .value("v", v))
                                    .foregroundStyle(color).lineStyle(StrokeStyle(lineWidth: 1.5))
                                PointMark(x: .value("Day", d, unit: .day), y: .value("v", v))
                                    .symbol { Circle().strokeBorder(color, lineWidth: 1.5).background(Circle().fill(Palette.cardBottom)).frame(width: 8, height: 8) }
                                    .annotation(position: .top, spacing: 4) {
                                        Text(label(v).displayDigits).font(.system(size: 12, weight: .semibold).width(.condensed)).foregroundStyle(color)
                                    }
                            }
                        }
                    }
                }
                .chartYScale(domain: lo...hi)
                .chartYAxis {
                    AxisMarks(values: .automatic(desiredCount: 4)) { _ in
                        AxisGridLine(stroke: StrokeStyle(lineWidth: 1)).foregroundStyle(Palette.textPrimary.opacity(0.12))
                    }
                }
                .chartXScale(domain: days.first!...cal.date(byAdding: .day, value: 1, to: today)!)
                .chartXAxis {
                    AxisMarks(values: days) { v in
                        AxisValueLabel(centered: true) {
                            if let d = v.as(Date.self) {
                                VStack(spacing: 1) {
                                    Text(d.wFormatted(.dateTime.weekday(.abbreviated)))
                                    Text(d.wFormatted(.dateTime.day()))
                                }
                                .font(.system(size: 10, weight: d == today ? .semibold : .regular))
                                .foregroundStyle(d == today ? Palette.textPrimary : Palette.textSecondary)
                            }
                        }
                    }
                }
                .frame(height: 200)
                .overlay {
                    if pts.isEmpty {
                        Text(tr("No days yet this week")).font(.system(size: 13)).foregroundStyle(.wText2)
                    }
                }
            }
            .padding(16)
            .background(WCardFill(), in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        }
        .buttonStyle(.plain)
        .environment(\.layoutDirection, .leftToRight)
    }
}

/// WHOOP's three-step rating for sleep contributors (IMG_6539): 3 bars of
/// 20 pt, 2 pt apart; only the earned one is lit.
enum Rating: CaseIterable {
    case poor, sufficient, optimal
    var title: String {
        switch self { case .poor: "Poor"; case .sufficient: "Sufficient"; case .optimal: "Optimal" }
    }
    /// Measured: poor #F2AB45, optimal #6EEDA5. Sufficient is an estimate.
    var color: Color {
        switch self {
        case .poor: Color(light: 0xD98A1F, dark: 0xF2AB45)
        case .sufficient: Color(light: 0xB9A200, dark: 0xE8D25A)
        case .optimal: Color(light: 0x14A86A, dark: 0x6EEDA5)
        }
    }
    /// Higher is better: 85+ optimal, 70+ sufficient.
    static func of(_ pct: Double) -> Rating { pct >= 85 ? .optimal : pct >= 70 ? .sufficient : .poor }
}

struct RatingRow: View {
    let symbol: String
    let label: String
    let pct: Double?
    var rating: Rating? = nil

    var body: some View {
        let r = rating ?? pct.map(Rating.of)
        HStack(spacing: 10) {
            Image(systemName: symbol).font(.system(size: 15, weight: .light)).foregroundStyle(.wText2).frame(width: 22)
            Text(tr(label)).trackedCaps(11.5)
            Spacer(minLength: 8)
            HStack(spacing: 2) {
                ForEach(Rating.allCases, id: \.self) { c in
                    Capsule().fill(c == r ? c.color : Palette.textPrimary.opacity(0.12)).frame(width: 20, height: 3)
                }
            }
            .environment(\.layoutDirection, .leftToRight)
            Text((pct.map { Fmt.percent($0) } ?? "—").displayDigits)
                .font(.system(size: 19, weight: .semibold).width(.condensed)).monospacedDigit()
                .foregroundStyle(pct == nil ? Palette.textTertiary : Palette.textPrimary)
                .frame(minWidth: 50, alignment: .trailing)
        }
        .frame(minHeight: 66)
        .accessibilityElement(children: .combine)
        .accessibilityValue(r.map { tr($0.title) } ?? "")
    }
}
