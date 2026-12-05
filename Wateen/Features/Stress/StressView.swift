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
        Screen(title: "Stress", glow: .coach) {
            HStack {
                Text("Today").font(.footnote.weight(.semibold)).foregroundStyle(.wText2)
                Spacer()
                InfoButton(id: .stress, personal: personal(day))
            }
            .padding(.top, -Spacing.xs)

            StressGauge(value: day?.latest?.value, time: day?.latest?.time)
                .frame(maxWidth: .infinity)

            if day == nil {
                Card {
                    PendingNote(text: insights.calibrationNightsLeft > 0
                                ? tr("Stress needs your sleeping baseline: %lld more nights with the band.", insights.calibrationNightsLeft)
                                : "Stress appears while you wear the band. It's measured only when you are still.")
                }
            }

            SectionHeader("Today's line")
            Card {
                if let day, day.points.contains(where: { $0.value != nil }) {
                    VStack(alignment: .leading, spacing: Spacing.xs) {
                        StressChart(points: day.points).frame(height: 160)
                        HStack(spacing: Spacing.m) {
                            Label(tr("Still"), systemImage: "circle.fill").foregroundStyle(Palette.ai)
                            Label(tr("Moving"), systemImage: "square.fill").foregroundStyle(.wText3)
                        }
                        .font(.caption2)
                    }
                } else {
                    PendingNote(text: "A point every 5 minutes while you're still and wearing the band.")
                }
            }

            HStack(spacing: Spacing.xs) {
                StatTile(value: day.map { Fmt.duration(minutes: $0.highMinutes) }, label: "High")
                StatTile(value: day.map { Fmt.duration(minutes: $0.mediumMinutes) }, label: "Medium")
                StatTile(value: day.map { Fmt.duration(minutes: $0.lowMinutes) }, label: "Low")
            }

            SectionHeader("Breathing sessions")
            VStack(spacing: Spacing.s) {
                ForEach(BreathKind.allCases) { k in
                    NavigationLink { BreathSessionView(kind: k) } label: { BreathRow(kind: k) }
                        .buttonStyle(.plain)
                }
            }

            Card {
                Toggle(isOn: $eveningSummary) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Evening summary").font(.subheadline.weight(.semibold))
                        Text("A notification at 9 PM with today's time in high stress.").font(.caption).foregroundStyle(.wText2)
                    }
                }
                .tint(Palette.ai)
                .onChange(of: eveningSummary) { _, on in
                    if on { Task { _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) } }
                    StressSummary.scheduleIfNeeded(insights.stress)
                }
            }

            Text("Stress shows your body's reaction (heart rate up, HRV down). Excitement, caffeine, heat or standing up can raise it too, so it isn't a measure of your feelings.")
                .font(.caption).foregroundStyle(.wText2)
        }
        .pageCoach(.stress)
        .onAppear { insights.refresh() }
    }

    private func personal(_ d: StressDay?) -> String? {
        guard let d, let avg = d.average else { return nil }
        return tr("Today so far: average %@, %@ in high stress.", Fmt.decimal(avg), Fmt.duration(minutes: d.highMinutes))
    }
}

/// Half-circle gauge from 0 to 3.
struct StressGauge: View {
    let value: Double?
    let time: Date?

    var body: some View {
        VStack(spacing: Spacing.xs) {
            ZStack {
                Circle().trim(from: 0.5, to: 1).stroke(.wTrack, style: StrokeStyle(lineWidth: 16, lineCap: .round))
                if let value {
                    Circle().trim(from: 0.5, to: 0.5 + 0.5 * min(1, max(0.01, value / 3)))
                        .stroke(AngularGradient(colors: [Palette.recovery, Palette.caution, Palette.alert], center: .center,
                                                startAngle: .degrees(180), endAngle: .degrees(360)),
                                style: StrokeStyle(lineWidth: 16, lineCap: .round))
                }
                VStack(spacing: 0) {
                    Text(value.map { Fmt.decimal($0) } ?? "—").font(.system(size: 44, weight: .bold)).monospacedDigit()
                        .foregroundStyle(value == nil ? Palette.textTertiary : Palette.textPrimary)
                    Text(tr(value.map { StressGauge.word(StressMonitor.level($0)) } ?? "No reading yet"))
                        .font(.subheadline.weight(.semibold)).foregroundStyle(.wText2)
                }
                .offset(y: -18)
            }
            .frame(width: 220, height: 220)
            .frame(height: 140, alignment: .top)
            .clipped()
            .environment(\.layoutDirection, .leftToRight)
            if let time { Text(tr("At %@", time.wTime)).font(.caption).foregroundStyle(.wText3) }
        }
        .padding(.top, Spacing.m)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tr("Stress"))
        .accessibilityValue(value.map { Fmt.decimal($0) + "، " + tr(StressGauge.word(StressMonitor.level($0))) } ?? tr("No reading yet"))
    }

    static func word(_ l: StressMonitor.Level) -> String {
        switch l {
        case .low: "Low"
        case .medium: "Medium"
        case .high: "High"
        }
    }
}

struct StressChart: View {
    let points: [StressPoint]
    var body: some View {
        Chart {
            ForEach(points) { p in
                if let v = p.value {
                    LineMark(x: .value("Time", p.time), y: .value("Stress", v))
                        .foregroundStyle(Palette.ai)
                        .interpolationMethod(.monotone)
                } else if p.active {
                    RuleMark(x: .value("Time", p.time), yStart: .value("Low", 0), yEnd: .value("High", 0.25))
                        .foregroundStyle(.wText3)
                }
            }
            RuleMark(y: .value("High", 2)).foregroundStyle(Palette.alert.opacity(0.35)).lineStyle(StrokeStyle(lineWidth: 1, dash: [3, 3]))
            RuleMark(y: .value("Medium", 1)).foregroundStyle(Palette.caution.opacity(0.35)).lineStyle(StrokeStyle(lineWidth: 1, dash: [3, 3]))
        }
        .chartYScale(domain: 0...3)
        .chartYAxis { AxisMarks(position: .leading, values: [0, 1, 2, 3]) }
        .chartXAxis { AxisMarks(values: .stride(by: .hour, count: 4)) { _ in AxisValueLabel(format: .dateTime.hour()) } }
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityRepresentation { Text(tr("Stress during the day")) }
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
