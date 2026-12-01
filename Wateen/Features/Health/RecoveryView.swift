import SwiftUI
import WateenCore

/// Health > Recovery: today's score, what moved it, your usual ranges and history.
struct RecoveryView: View {
    @ObservedObject private var insights = BandInsights.shared

    var body: some View {
        let r = insights.recovery
        Screen(title: "Recovery", glow: .today) {
            HStack {
                Text("Today").font(.footnote.weight(.semibold)).foregroundStyle(.wText2)
                Spacer()
                InfoButton(id: .recovery, personal: personal)
            }
            .padding(.top, -Spacing.xs)

            RingSummary(progress: r.map { Double($0.score) / 100 }, stops: CategoryGradient.recovery,
                        headline: r.map { level($0.level) } ?? "No score yet",
                        rows: [("HRV", insights.night?.rmssd.map { Fmt.ms($0) } ?? "—"),
                               ("Resting HR", insights.night?.restingHR.map { Fmt.bpm($0) } ?? "—"),
                               ("Asleep", insights.night.map { ($0.asleepMinutes / 60).hoursMinutes } ?? "—")]) {
                RingCenter(value: r.map { "\($0.score)%" }, label: "Recovery")
            }

            CalibrationStrip(goal: 3, done: min(insights.baseline.hrvNights, insights.baseline.rhrNights),
                             text: "Wear the band to sleep for %lld more nights to fully calibrate your recovery.")

            SectionHeader("What moved it")
            Card {
                if let r {
                    VStack(alignment: .leading, spacing: Spacing.s) {
                        ForEach(r.drivers) { d in DriverRow(driver: d) }
                        if let t = r.tempDelta, abs(t) >= 0.5 {
                            HStack(alignment: .top, spacing: Spacing.xs) {
                                Image(systemName: "thermometer.medium").foregroundStyle(Palette.caution).accessibilityHidden(true)
                                Text(tr("Skin temperature was %@° from your usual. It isn't part of the score, but a rise can come with illness.", Fmt.signed(t)))
                                    .font(.footnote).foregroundStyle(.wText2)
                            }
                        }
                        Divider().overlay(.wSeparator)
                        Text(r.isOwnMethod
                             ? tr("A normal day for you scores about %lld. The bars show how many points each part added or took away.", RecoveryScore.neutral)
                             : tr("The score shown comes from the method that matched Whoop best in Lab > Scores. The bars show Wateen's own method (%lld), which uses the same inputs.", r.ownScore))
                            .font(.caption).foregroundStyle(.wText2)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                } else {
                    PendingNote(text: insights.calibrationNightsLeft > 0
                                ? tr("Learning your baseline: %lld more nights before your first score.", insights.calibrationNightsLeft)
                                : "Your recovery score needs a few nights with the band to learn your baseline HRV and resting heart rate.")
                }
            }

            StrainRecoveryGuideLink()

            SectionHeader("Your usual")
            HStack(spacing: Spacing.xs) {
                StatTile(value: usualHRV, label: "HRV range")
                StatTile(value: usualRHR, label: "Resting HR range")
                StatTile(value: "\(insights.baseline.nights)", label: "Nights used")
            }

            SectionHeader(title: "Last 30 days") {
                NavigationLink { TrendsView(metric: .recovery) } label: {
                    Text("Trends").font(.footnote.weight(.semibold))
                }
            }
            Card {
                let points = TrendData.series(.recovery, days: 30)
                if points.count >= 2 {
                    TrendCardChartOnly(points: points)
                } else {
                    PendingNote(text: "Your daily recovery appears here after a few nights.")
                }
            }
        }
        .pageCoach(.recovery)
        .onAppear { insights.refresh() }
    }

    private var usualHRV: String? {
        insights.baseline.lnRMSSD.map { tr("%lld–%lld ms", Int(exp($0.mean - $0.sd).rounded()), Int(exp($0.mean + $0.sd).rounded())) }
    }

    private var usualRHR: String? {
        insights.baseline.restingHR.map { tr("%lld–%lld bpm", Int(($0.mean - $0.sd).rounded()), Int(($0.mean + $0.sd).rounded())) }
    }

    private func level(_ l: RecoveryScore.Level) -> String {
        switch l {
        case .high: "Ready for a hard day"
        case .medium: "Steady: a normal day"
        case .low: "Take it easier today"
        }
    }

    /// "Why yours changed" for the explainer, from today's drivers.
    private var personal: String? {
        guard let r = insights.recovery else { return nil }
        let top = r.drivers.max { abs($0.points) < abs($1.points) }!
        return tr("Today's biggest factor: %@ (%@ points).", tr(DriverRow.title(top.kind)), Fmt.signed(top.points, 0))
    }
}

/// One input to recovery as a bar pushing left (lower) or right (higher).
struct DriverRow: View {
    let driver: RecoveryScore.Driver

    static func title(_ k: RecoveryScore.Driver.Kind) -> String {
        switch k {
        case .hrv: "HRV"
        case .restingHR: "Resting HR"
        case .sleep: "Sleep vs need"
        }
    }

    private var detail: String {
        let z = driver.z
        switch driver.kind {
        case .hrv: return z >= 0.5 ? "Higher than usual" : z <= -0.5 ? "Lower than usual" : "About usual"
        case .restingHR: return z <= -0.5 ? "Lower than usual" : z >= 0.5 ? "Higher than usual" : "About usual"
        case .sleep: return z >= 0.5 ? "Enough sleep" : z <= -0.5 ? "Short of your need" : "A little short"
        }
    }

    var body: some View {
        let pts = driver.points
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .firstTextBaseline) {
                Text(tr(Self.title(driver.kind))).font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                Text(tr(detail)).font(.caption).foregroundStyle(.wText2)
                Spacer()
                Text(Fmt.signed(pts, 0)).font(.subheadline.weight(.semibold)).monospacedDigit()
                    .foregroundStyle(pts >= 0 ? Palette.recovery : Palette.alert)
            }
            GeometryReader { g in
                let half = g.size.width / 2
                let w = min(half, half * CGFloat(abs(pts)) / 25)
                ZStack(alignment: .leading) {
                    Capsule().fill(.wTrack)
                    Rectangle().fill(.wText3).frame(width: 1).offset(x: half)
                    Capsule().fill(pts >= 0 ? Palette.recovery : Palette.alert)
                        .frame(width: max(4, w))
                        .offset(x: pts >= 0 ? half : half - max(4, w))
                }
            }
            .frame(height: 8)
            .environment(\.layoutDirection, .leftToRight)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tr(Self.title(driver.kind)) + "، " + tr(detail))
        .accessibilityValue(tr("%@ points", Fmt.signed(pts, 0)))
    }
}

/// A compact bar chart of a series (no stats), for detail pages.
struct TrendCardChartOnly: View {
    let points: [TrendPoint]
    var body: some View {
        TrendMiniChart(points: points).frame(height: 120)
    }
}
