import Charts
import SwiftUI
import UserNotifications
import WateenCore

/// Health > Stress: the 0-3 gauge, today's line, time in each level and breathing sessions.
struct StressView: View {
    @ObservedObject private var insights = BandInsights.shared
    @AppStorage(StressSummary.key) private var eveningSummary = false

    var body: some View { bodyCore.featureIntro(.sm) }

    @ViewBuilder private var bodyCore: some View {
        let day = insights.stress
        // Rebuilt from WHOOP's Stress Monitor (STRESS-top, -totalday): centred
        // title, open gauge with a marker, full-width line coloured by level,
        // sleep shaded, total-day bar split by level.
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text(tr("Today")).trackedCaps(11).frame(maxWidth: .infinity)

                StressGauge(value: day?.latest?.value, time: day?.latest?.time)
                    .frame(maxWidth: .infinity)

                if day == nil {
                    WCard {
                        PendingNote(text: insights.calibrationNightsLeft > 0
                                    ? tr("Stress needs your sleeping baseline: %lld more nights with the band.", insights.calibrationNightsLeft)
                                    : "Stress appears while you wear the band. It's measured only when you are still.")
                    }
                }

                if let day, day.points.contains(where: { $0.value != nil }) {
                    StressChart(points: day.points, sleep: insights.night.map { $0.inBed...$0.outOfBed })
                        .frame(height: 190)
                } else {
                    WCard { PendingNote(text: "A point every 5 minutes while you're still and wearing the band.") }
                }

                TotalDayCard(high: day?.highMinutes, medium: day?.mediumMinutes, low: day?.lowMinutes)

                Text(tr("Breathing sessions")).font(.system(size: 20, weight: .semibold)).foregroundStyle(.wText)
                    .accessibilityAddTraits(.isHeader).padding(.top, 8)
                VStack(spacing: 10) {
                    ForEach(BreathKind.allCases) { k in
                        NavigationLink { BreathSessionView(kind: k) } label: { BreathRow(kind: k) }
                            .buttonStyle(.plain)
                    }
                }

                WCard {
                    Toggle(isOn: $eveningSummary) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(tr("Evening summary")).font(.system(size: 14, weight: .semibold))
                            Text(tr("A notification at 9 PM with today's time in high stress.")).font(.system(size: 12)).foregroundStyle(.wText2)
                        }
                    }
                    .tint(Color(light: 0x00B576, dark: 0x00F19F))
                    .onChange(of: eveningSummary) { _, on in
                        if on { Task { _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) } }
                        StressSummary.scheduleIfNeeded(insights.stress)
                    }
                }

                Text(tr("Stress shows your body's reaction (heart rate up, HRV down). Excitement, caffeine, heat or standing up can raise it too, so it isn't a measure of your feelings."))
                    .font(.system(size: 12)).foregroundStyle(.wText2)
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 96)
        }
        .whoopPage()
        .detailNav("Stress monitor") { InfoButton(id: .stress, personal: personal(day)) }
        .pageCoach(.stress)
        .onAppear { insights.refresh() }
    }

    private func personal(_ d: StressDay?) -> String? {
        guard let d, let avg = d.average else { return nil }
        return tr("Today so far: average %@, %@ in high stress.", Fmt.decimal(avg), Fmt.duration(minutes: d.highMinutes))
    }
}

/// WHOOP-style stress gauge (STRESS-top): a thin 240° arc open at the bottom,
/// blue -> green -> yellow -> orange, a white marker at the value, 0.0 and 3.0 at the ends.
struct StressGauge: View {
    let value: Double?
    let time: Date?
    static let colors = [Color(hex: 0x5B8FD6), Color(hex: 0x6EEDA5), Color(hex: 0xE9D25A), Color(hex: 0xF2AB45)]
    private let sweep = 0.6667   // 240 of 360 degrees

    var body: some View {
        VStack(spacing: 4) {
            ZStack {
                Circle().trim(from: 0, to: sweep)
                    .stroke(AngularGradient(colors: Self.colors, center: .center, startAngle: .degrees(0), endAngle: .degrees(240)),
                            style: StrokeStyle(lineWidth: 5, lineCap: .round))
                    .rotationEffect(.degrees(150))
                if let value {
                    // Marker: a short white bar across the arc at the value.
                    Capsule().fill(.white).frame(width: 4, height: 30)
                        .shadow(color: .black.opacity(0.4), radius: 2)
                        .offset(y: -100)
                        .rotationEffect(.degrees(-120 + 240 * min(1, max(0, value / 3))))
                }
                VStack(spacing: 6) {
                    Text(value.map { Fmt.decimal($0) } ?? "—")
                        .font(.system(size: 46, weight: .bold).width(.condensed)).monospacedDigit()
                        .foregroundStyle(value == nil ? Palette.textTertiary : Palette.textPrimary)
                    Text(tr(value.map { StressGauge.word(StressMonitor.level($0)) } ?? "No reading yet"))
                        .trackedCaps(12, color: value.map { Self.color(for: $0) } ?? Palette.textSecondary)
                    if let time { Text(time.wTime).font(.system(size: 11)).monospacedDigit().foregroundStyle(.wText2) }
                }
                .offset(y: 6)
            }
            .frame(width: 200, height: 200)
            .overlay(alignment: .bottom) {
                HStack {
                    Text(Fmt.decimal(0)); Spacer(); Text(Fmt.decimal(3))
                }
                .font(.system(size: 11)).monospacedDigit().foregroundStyle(.wText2)
                .padding(.horizontal, 14).offset(y: -4)
            }
            .environment(\.layoutDirection, .leftToRight)
        }
        .padding(.top, 4)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tr("Stress"))
        .accessibilityValue(value.map { Fmt.decimal($0) + "، " + tr(StressGauge.word(StressMonitor.level($0))) } ?? tr("No reading yet"))
    }

    static func color(for v: Double) -> Color { v < 1 ? colors[0] : v < 2 ? colors[1] : colors[3] }

    static func word(_ l: StressMonitor.Level) -> String {
        switch l {
        case .low: "Low"
        case .medium: "Medium"
        case .high: "High"
        }
    }
}

/// Full-width stress line coloured by level, with last night shaded (STRESS-top).
struct StressChart: View {
    let points: [StressPoint]
    var sleep: ClosedRange<Date>? = nil
    var body: some View {
        Chart {
            if let sleep {
                RectangleMark(xStart: .value("Bed", sleep.lowerBound), xEnd: .value("Wake", sleep.upperBound),
                              yStart: .value("lo", 0), yEnd: .value("hi", 3))
                    .foregroundStyle(Palette.textPrimary.opacity(0.06))
            }
            ForEach(points) { p in
                if let v = p.value {
                    LineMark(x: .value("Time", p.time), y: .value("Stress", v))
                        .interpolationMethod(.linear)
                        .lineStyle(StrokeStyle(lineWidth: 1.5))
                } else if p.active {
                    RuleMark(x: .value("Time", p.time), yStart: .value("Low", 0), yEnd: .value("High", 0.2))
                        .foregroundStyle(.wText3)
                }
            }
        }
        .foregroundStyle(LinearGradient(colors: StressGauge.colors.reversed(), startPoint: .top, endPoint: .bottom))
        .chartYScale(domain: 0...3)
        .chartYAxis {
            AxisMarks(position: .leading, values: [0, 1, 2, 3]) { v in
                AxisGridLine().foregroundStyle(Palette.textPrimary.opacity(0.10))
                AxisValueLabel { if let d = v.as(Double.self) { Text(Fmt.decimal(d)).font(.system(size: 9)).foregroundStyle(.wText2) } }
            }
        }
        .chartXAxis {
            AxisMarks(values: .stride(by: .hour, count: 6)) { _ in
                AxisGridLine().foregroundStyle(Palette.textPrimary.opacity(0.08))
                AxisValueLabel(format: .dateTime.hour().minute()).font(.system(size: 9))
            }
        }
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityRepresentation { Text(tr("Stress during the day")) }
    }
}

/// "TOTAL DAY": one bar split low / medium / high with the time in each (STRESS-totalday).
struct TotalDayCard: View {
    let high: Double?, medium: Double?, low: Double?
    var body: some View {
        let parts: [(Double, Color, String)] = [(low ?? 0, StressGauge.colors[0], "Low"), (medium ?? 0, StressGauge.colors[1], "Medium"), (high ?? 0, StressGauge.colors[3], "High")]
        let total = max(1, parts.map(\.0).reduce(0, +))
        WCard {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 8) {
                    Image(systemName: "circle.dashed").font(.system(size: 12, weight: .light)).foregroundStyle(.wText)
                    WCardHeader(title: "Total day", chevron: false)
                }
                GeometryReader { g in
                    HStack(spacing: 2) {
                        ForEach(parts.indices, id: \.self) { i in
                            Rectangle().fill(parts[i].1).frame(width: max(0, (g.size.width - 4) * parts[i].0 / total))
                        }
                    }
                }
                .frame(height: 12)
                .opacity(high == nil ? 0.25 : 1)
                HStack(alignment: .top) {
                    ForEach(parts.indices, id: \.self) { i in
                        VStack(alignment: .leading, spacing: 2) {
                            Text(high == nil ? "—" : Fmt.clockMinutes(parts[i].0))
                                .font(.system(size: 17, weight: .semibold).width(.condensed)).monospacedDigit().foregroundStyle(.wText)
                            Text(tr(parts[i].2)).trackedCaps(10, color: parts[i].1)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
            }
        }
        .environment(\.layoutDirection, .leftToRight)
    }
}

/// Evening stress summary: a local notification at 21:00 with the day so far.
enum StressSummary {
    static let key = "stress.eveningSummary"
    static let id = "wateen.stress.evening"

    static func scheduleIfNeeded(_ day: StressDay?) {
        let center = UNUserNotificationCenter.current()
        guard UserDefaults.standard.bool(forKey: key) else {
            center.removePendingNotificationRequests(withIdentifiers: [id]); return
        }
        var comps = DateComponents(); comps.hour = 21; comps.minute = 0
        let content = UNMutableNotificationContent()
        content.title = tr("Today's stress")
        if let d = day, let avg = d.average {
            content.body = tr("Average %@ while still, %@ in high stress. A 3-minute breathing session can help you wind down.",
                              Fmt.decimal(avg), Fmt.duration(minutes: d.highMinutes))
        } else {
            content.body = tr("Open Wateen to see today's stress and try a short breathing session.")
        }
        center.add(UNNotificationRequest(identifier: id, content: content,
                                         trigger: UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)))
    }
}
