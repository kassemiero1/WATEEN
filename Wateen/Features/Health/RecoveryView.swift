import SwiftUI
import WateenCore

/// Health > Recovery: today's score, what moved it, your usual ranges and history.
struct RecoveryView: View {
    @ObservedObject private var insights = BandInsights.shared

    var body: some View {
        let r = insights.recovery
        let hrv = TodayVsUsual(.hrv), rhr = TodayVsUsual(.restingHR)
        let resp = TodayVsUsual(.respiratoryRate), perf = TodayVsUsual(.sleepScore)
        // Rebuilt from WHOOP's Recovery page (IMG_6534-6538): centred TODAY,
        // hero ring, 4 contributor rows vs. the last 30 days, weekly trends.
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HeroRing(progress: r.map { Double($0.score) / 100 },
                         color: r.map { Palette.recovery(score: $0.score) } ?? Palette.recoveryHigh,
                         value: r.map { "\($0.score)" }, unit: "%", label: "Recovery")
                    .padding(.top, 8)

                ContributorBlock {
                    ContributorRow(symbol: "waveform.path.ecg", label: "Heart rate variability",
                                   value: (insights.night?.rmssd ?? hrv.today).map { Fmt.number($0) },
                                   usual: hrv.usual.map { Fmt.number($0) }, dir: hrv.dir, good: hrv.dir.map { $0 == .up })
                    RowDivider()
                    ContributorRow(symbol: "heart", label: "Resting heart rate",
                                   value: (insights.night?.restingHR ?? rhr.today).map { Fmt.number($0) },
                                   usual: rhr.usual.map { Fmt.number($0) }, dir: rhr.dir, good: rhr.dir.map { $0 == .down })
                    RowDivider()
                    ContributorRow(symbol: "lungs", label: "Respiratory rate",
                                   value: (insights.respiratoryRate ?? resp.today).map { Fmt.decimal($0) },
                                   usual: resp.usual.map { Fmt.decimal($0) }, dir: resp.dir, good: nil)
                    RowDivider()
                    ContributorRow(symbol: "moon", label: "Sleep performance",
                                   value: perf.today.map { Fmt.percent($0) },
                                   usual: perf.usual.map { Fmt.percent($0) }, dir: perf.dir, good: perf.dir.map { $0 == .up })
                }

                CalibrationStrip(goal: 3, done: min(insights.baseline.hrvNights, insights.baseline.rhrNights),
                                 text: "Wear the band to sleep for %lld more nights to fully calibrate your recovery.")

                // Wateen's own "what moved it", in WHOOP's insight-card style.
                WCard {
                    VStack(alignment: .leading, spacing: 12) {
                        HStack(spacing: 8) {
                            Image(systemName: "lightbulb").font(.system(size: 14, weight: .light)).foregroundStyle(.wText)
                            WCardHeader(title: "What moved it", chevron: false)
                        }
                        if let r {
                            Text(level(r.level)).font(.system(size: 14)).foregroundStyle(.wText2)
                            ForEach(r.drivers) { d in DriverRow(driver: d) }
                            if let t = r.tempDelta, abs(t) >= 0.5 {
                                HStack(alignment: .top, spacing: Spacing.xs) {
                                    Image(systemName: "thermometer.medium").foregroundStyle(Palette.caution).accessibilityHidden(true)
                                    Text(tr("Skin temperature was %@° from your usual. It isn't part of the score, but a rise can come with illness.", Fmt.signed(t)))
                                        .font(.system(size: 13)).foregroundStyle(.wText2)
                                }
                            }
                            Text(r.isOwnMethod
                                 ? tr("A normal day for you scores about %lld. The bars show how many points each part added or took away.", RecoveryScore.neutral)
                                 : tr("The score shown comes from the method that matched Whoop best in Lab > Scores. The bars show Wateen's own method (%lld), which uses the same inputs.", r.ownScore))
                                .font(.system(size: 12)).foregroundStyle(.wText2)
                                .fixedSize(horizontal: false, vertical: true)
                        } else {
                            PendingNote(text: insights.calibrationNightsLeft > 0
                                        ? tr("Learning your baseline: %lld more nights before your first score.", insights.calibrationNightsLeft)
                                        : "Your recovery score needs a few nights with the band to learn your baseline HRV and resting heart rate.")
                        }
                    }
                }

                Text(tr("Weekly Trends")).font(.system(size: 20, weight: .semibold)).foregroundStyle(.wText)
                    .accessibilityAddTraits(.isHeader).padding(.top, 8)
                WeeklyTrendCard(metric: .recovery, style: .bars, color: Color(light: 0xB9BDC1, dark: 0xDCDCDC),
                                todayColor: r.map { Palette.recovery(score: $0.score) } ?? Palette.recoveryHigh) { Fmt.percent($0) }
                WeeklyTrendCard(metric: .hrv, title: "Heart rate variability", style: .line, color: Color(light: 0x3E79B5, dark: 0x6E9FD0)) { Fmt.number($0) }
                WeeklyTrendCard(metric: .restingHR, title: "Resting heart rate", style: .line, color: Color(light: 0x3E79B5, dark: 0x6E9FD0)) { Fmt.number($0) }
                WeeklyTrendCard(metric: .respiratoryRate, title: "Respiratory rate", style: .line, color: Color(light: 0x3E79B5, dark: 0x6E9FD0)) { Fmt.decimal($0) }
                WeeklyTrendCard(metric: .sleepScore, title: "Sleep performance", style: .bars, color: Color(light: 0x5F84A6, dark: 0x7A9BBD)) { Fmt.percent($0) }

                // Wateen's usual ranges and the Strain & Recovery guide stay, at the end.
                WCard {
                    VStack(alignment: .leading, spacing: 12) {
                        WCardHeader(title: "Your usual", chevron: false)
                        HStack(alignment: .top) {
                            usualColumn(usualHRV, "HRV range")
                            usualColumn(usualRHR, "Resting HR range")
                            usualColumn("\(insights.baseline.nights)", "Nights used")
                        }
                    }
                }
                StrainRecoveryGuideLink()
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 96)
        }
        .whoopPage()
        .detailNav("Today") { InfoButton(id: .recovery, personal: personal) }
        .pageCoach(.recovery)
        .onAppear { insights.refresh() }
    }

    private func usualColumn(_ value: String?, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            Text((value ?? "—").displayDigits).font(.system(size: 15, weight: .semibold)).monospacedDigit().foregroundStyle(.wText)
            Text(tr(label)).font(.system(size: 11)).foregroundStyle(.wText2)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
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
