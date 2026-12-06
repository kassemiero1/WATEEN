import SwiftUI
import WateenCore

// MARK: - Health tab
//
// The hub for band data. Sleep and Strain are pushed from here (and from the
// cards on Today) so the tab bar stays at five. Until the band is paired, each
// screen keeps its full shape but shows honest empty states: an empty ring
// track and a dash, never a fake zero.

enum HealthRoute: Hashable {
    case recovery, sleep, strain, alarm, band, trends, stress, vitals, calibration

    @MainActor @ViewBuilder var destination: some View {
        switch self {
        case .recovery: RecoveryView()
        case .stress: StressView()
        case .vitals: VitalsView()
        case .calibration: CalibrationView()
        case .trends: TrendsView()
        case .sleep: SleepView()
        case .strain: StrainView()
        case .alarm: SleepPlannerView()
        case .band: BandView()
        }
    }
}

struct HealthView: View {
    @AppStorage(SettingsKey.featureCycle) private var cycle = false
    @AppStorage(SettingsKey.sex) private var sex: Sex = .unset
    @AppStorage(HiddenMetrics.ageKey) private var hideAge = false
    @ObservedObject private var insights = BandInsights.shared
    @State private var calibrationNights = 21

    private var recoveryNote: String {
        if let r = insights.recovery {
            return tr(r.hrvZ >= 0 ? "HRV is above your baseline." : "HRV is below your baseline.") + " " + tr(r.rhrZ <= 0 ? "Resting heart rate is at or below it." : "Resting heart rate is above it.") + " " + (insights.cycleMatched ? tr("From %lld nights in the same cycle phase.", insights.baseline.nights) : tr("From %lld nights.", insights.baseline.nights))
        }
        if insights.night != nil {
            if insights.calibrationNightsLeft == 0 { return tr("Last night didn't have enough heart-rate data for a score.") }
            return insights.calibrationNightsLeft == 1 ? tr("Learning your baseline: 1 more night before your first score.") : tr("Learning your baseline: %lld more nights before your first score.", insights.calibrationNightsLeft)
        }
        return "Your recovery score needs a few nights with the band to learn your baseline HRV and resting heart rate."
    }

    var body: some View {
        Screen(title: "Health") {
            Text("Recovery, sleep and strain from your band.")
                .font(.footnote.weight(.semibold)).foregroundStyle(.wText2)
                .padding(.top, -Spacing.xs)

            NavigationLink(value: HealthRoute.recovery) {
            Card {
                VStack(alignment: .leading, spacing: Spacing.s) {
                    HStack {
                        CardTitle(title: "Recovery", symbol: "heart.fill", color: Palette.recovery)
                        Spacer()
                        Image(systemName: "chevron.forward").font(.footnote.weight(.semibold)).foregroundStyle(.wText3)
                    }
                    HStack(spacing: Spacing.m) {
                        GradientRing(progress: insights.recovery.map { Double($0.score) / 100 }, stops: CategoryGradient.recovery, size: 72, lineWidth: 8) {
                            Text(insights.recovery.map { "\($0.score)".displayDigits } ?? "—").font(.title2.bold())
                                .foregroundStyle(insights.recovery == nil ? Palette.textTertiary : Palette.textPrimary)
                        }
                        VStack(alignment: .leading, spacing: 4) {
                            if insights.recovery != nil { ClaimChip(kind: .estimate) }
                            Text(tr(recoveryNote))
                                .font(.footnote).foregroundStyle(.wText2)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                    }
                }
            }
            }
            .buttonStyle(.plain)

            if calibrationNights < 60 {
                NavigationLink(value: HealthRoute.calibration) { CalibrationCard(nights: calibrationNights) }
                    .buttonStyle(.plain)
            }

            VStack(spacing: Spacing.s) {
                NavigationLink(value: HealthRoute.sleep) {
                    HealthLinkRow(title: "Sleep", detail: "Stages, need and 7-night trend", symbol: "moon.fill",
                                  color: Palette.sleep, stops: CategoryGradient.sleep, value: insights.night.map { ($0.asleepMinutes / 60).hoursMinutes })
                }
                NavigationLink(value: HealthRoute.strain) {
                    HealthLinkRow(title: "Strain", detail: "Day strain, heart-rate zones and activities", symbol: "flame.fill",
                                  color: Palette.activity, stops: CategoryGradient.activity, value: insights.strain.map { Fmt.decimal($0.strain) })
                }
                NavigationLink(value: HealthRoute.stress) {
                    HealthLinkRow(title: "Stress", detail: "Your body's stress today, and breathing sessions", symbol: "waveform.path",
                                  color: Palette.hrv, stops: CategoryGradient.hrv, value: insights.stress?.latest?.value.map { Fmt.decimal($0) })
                }
                NavigationLink(value: HealthRoute.vitals) {
                    HealthLinkRow(title: "Vitals", detail: "Heart, breathing and temperature against your normal", symbol: "waveform.path.ecg",
                                  color: Palette.heartRate, stops: CategoryGradient.heartRate, value: insights.night?.restingHR.map { Fmt.bpm($0) })
                }
                NavigationLink(value: HealthRoute.trends) {
                    HealthLinkRow(title: "Trends", detail: "Every metric by week, month or 6 months", symbol: "chart.xyaxis.line",
                                  color: Palette.ai, stops: CategoryGradient.ai, value: "")
                }
                NavigationLink { LabResultsView() } label: {
                    HealthLinkRow(title: "Lab results", detail: "Blood tests from a photo or PDF, with your lab's ranges", symbol: "cross.vial.fill",
                                  color: Palette.ai, stops: CategoryGradient.ai, value: "")
                }
                NavigationLink(value: HealthRoute.alarm) {
                    AlarmLinkRow()
                }
            }
            .buttonStyle(.plain)

            if sex == .woman && cycle {
                CycleCard()
                NavigationLink { CycleDetailView() } label: {
                    HealthLinkRow(title: "Cycle calendar", detail: "Phases, symptoms and settings", symbol: "calendar", color: Palette.sleep, stops: CategoryGradient.sleep)
                }
                .buttonStyle(.plain)
            }

            if !hideAge { WateenAgeCard() }

            NavigationLink(value: HealthRoute.band) { BandStatusRow() }
                .buttonStyle(.plain)
        }
        .pageCoach(.health)
        .onAppear { insights.refresh(); calibrationNights = CalibrationPlan.nights }
        .navigationDestination(for: HealthRoute.self) { $0.destination }
    }
}

struct HealthLinkRow: View {
    let title: String
    let detail: String
    let symbol: String
    let color: Color
    let stops: [Color]
    var value: String? = nil

    var body: some View {
        HStack(spacing: Spacing.m) {
            Image(systemName: symbol)
                .font(.body.weight(.semibold))
                .foregroundStyle(color)
                .frame(width: 40, height: 40)
                .background(.wRaised, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(tr(title)).font(.body.weight(.semibold)).foregroundStyle(.wText)
                Text(tr(detail)).font(.caption).foregroundStyle(.wText2)
            }
            Spacer()
            Text(value?.displayDigits ?? tr("No data yet")).font(value == nil ? .caption : .subheadline.weight(.semibold)).monospacedDigit()
                .foregroundStyle(value == nil ? Palette.textTertiary : Palette.textPrimary)
            Image(systemName: "chevron.forward").font(.footnote.weight(.semibold)).foregroundStyle(.wText3)
        }
        .padding(Spacing.m)
        .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
        .accessibilityHint(tr("Opens %@", tr(title)))
    }
}

/// Health row for the band alarm, showing the set time.
struct AlarmLinkRow: View {
    @AppStorage(SettingsKey.alarmOn) private var bandOn = false
    @AppStorage(SettingsKey.phoneAlarmOn) private var phoneOn = false
    @AppStorage(SettingsKey.alarmMinutes) private var minutesOfDay = 7 * 60
    private var isOn: Bool { bandOn || phoneOn }

    var body: some View {
        HStack(spacing: Spacing.m) {
            Image(systemName: "alarm.fill")
                .font(.body.weight(.semibold))
                .foregroundStyle(Palette.sleep)
                .frame(width: 40, height: 40)
                .background(.wRaised, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text("Alarm").font(.body.weight(.semibold)).foregroundStyle(.wText)
                Text("Band vibration, iPhone alarm, breathing check").font(.caption).foregroundStyle(.wText2)
            }
            Spacer()
            Text(isOn ? Fmt.time(minutesOfDay: minutesOfDay) : tr("Off"))
                .font(.subheadline.weight(.semibold)).monospacedDigit()
                .foregroundStyle(isOn ? Palette.textPrimary : Palette.textTertiary)
            Image(systemName: "chevron.forward").font(.footnote.weight(.semibold)).foregroundStyle(.wText3)
        }
        .padding(Spacing.m)
        .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
        .accessibilityHint(tr("Opens the alarm"))
    }
}

/// Compact band status; opens the Band screen.
struct BandStatusRow: View {
    @ObservedObject private var band = BandHub.ble

    var body: some View {
        HStack(spacing: Spacing.s) {
            StatusDot(phase: band.phase)
            VStack(alignment: .leading, spacing: 2) {
                Text(tr(title)).font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                Text(tr(detail)).font(.footnote).foregroundStyle(.wText2)
            }
            Spacer()
            Image(systemName: "chevron.forward").font(.footnote.weight(.semibold)).foregroundStyle(.wText3)
        }
        .padding(Spacing.m)
        .background(.wRaised, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
        .accessibilityHint(tr("Opens band settings"))
    }

    private var title: String {
        guard band.isPaired else { return "Whoop 5.0 · not paired" }
        switch band.phase {
        case .connected: return tr("Whoop 5.0 · connected") + (band.battery.map { " · \(Int($0.rounded()))%" } ?? "")
        case .connecting: return "Whoop 5.0 · waiting for the band"
        default: return "Whoop 5.0 · not connected"
        }
    }

    private var detail: String {
        if !band.isPaired { return "Tap to pair your band." }
        if let bpm = band.liveBPM { return tr("Live %lld bpm", bpm) + (band.lastSync.map { " · " + tr("synced %@", $0.wRelative) } ?? "") }
        return band.lastSync.map { tr("Last sync %@", $0.wRelative) } ?? tr("Not synced yet")
    }
}

// MARK: - Sleep

/// Stage per 30 s across the night: awake on top, deep at the bottom.
struct Hypnogram: View {
    static let stageColors: [SleepStage: Color] = [
        .deep: StageColor.deep, .rem: StageColor.rem, .light: StageColor.light, .awake: StageColor.awake,
    ]
    let stages: [SleepStage]

    private func level(_ s: SleepStage) -> CGFloat {
        switch s { case .awake: 0; case .rem: 1; case .light: 2; case .deep: 3 }
    }

    var body: some View {
        Canvas { ctx, size in
            guard !stages.isEmpty else { return }
            let w = size.width / CGFloat(stages.count)
            let rowH = size.height / 4
            var i = 0
            while i < stages.count {
                var j = i
                while j < stages.count && stages[j] == stages[i] { j += 1 }
                let rect = CGRect(x: CGFloat(i) * w, y: level(stages[i]) * rowH + 2, width: max(1, CGFloat(j - i) * w), height: rowH - 4)
                ctx.fill(Path(roundedRect: rect, cornerRadius: 3), with: .color(Hypnogram.stageColors[stages[i]]!))
                i = j
            }
        }
        // Time runs from the leading edge: left to right in English, right to left in Arabic.
        .flipsForRightToLeftLayoutDirection(true)
        .accessibilityLabel(tr("Hypnogram of last night"))
        .accessibilityValue(summary)
    }

    private var summary: String {
        SleepStage.allCases.map { s in
            let m = stages.filter { $0 == s }.count / 2
            return tr(s.title) + " " + Fmt.spokenDuration(minutes: Double(m))
        }.joined(separator: ", ")
    }
}

/// Hours asleep per night against the need line.
struct NightBars: View {
    let nights: [SleepNight]
    let need: Double

    var body: some View {
        GeometryReader { geo in
            let top = max(need, nights.map { $0.asleepMinutes / 60 }.max() ?? need) + 0.5
            let barW = min(28, geo.size.width / CGFloat(max(nights.count, 1)) - 10)
            ZStack(alignment: .bottomLeading) {
                Rectangle().fill(Palette.textTertiary.opacity(0.6)).frame(height: 1)
                    .offset(y: -geo.size.height * 0.82 * need / top)
                HStack(alignment: .bottom, spacing: 0) {
                    ForEach(nights.indices, id: \.self) { i in
                        let h = nights[i].asleepMinutes / 60
                        VStack(spacing: 4) {
                            RoundedRectangle(cornerRadius: 6, style: .continuous)
                                .fill(CategoryGradient.diagonal(CategoryGradient.sleep))
                                .frame(width: barW, height: geo.size.height * 0.82 * h / top)
                            Text(nights[i].outOfBed.wFormatted(.dateTime.weekday(.narrow)))
                                .font(.caption2).foregroundStyle(.wText3)
                        }
                        .frame(maxWidth: .infinity)
                        .accessibilityElement()
                        .accessibilityLabel(nights[i].outOfBed.wFormatted(.dateTime.weekday(.wide)) + "، " + Fmt.spokenDuration(minutes: h * 60))
                    }
                }
            }
        }
    }
}

/// 0-21 scale with today's target band and where you are now.
struct TargetBar: View {
    let strain: Double
    let target: ClosedRange<Double>

    var body: some View {
        GeometryReader { g in
            let w = g.size.width
            ZStack(alignment: .leading) {
                Capsule().fill(.wTrack).frame(height: 8)
                Capsule().fill(Palette.activity.opacity(0.35))
                    .frame(width: w * (target.upperBound - target.lowerBound) / 21, height: 8)
                    .offset(x: w * target.lowerBound / 21)
                Circle().fill(Palette.activity).frame(width: 14, height: 14)
                    .overlay(Circle().stroke(Palette.surface, lineWidth: 2))
                    .offset(x: max(0, min(w - 14, w * strain / 21 - 7)))
            }
            .frame(maxHeight: .infinity)
        }
        .frame(height: 16)
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityElement()
        .accessibilityLabel(tr("Strain %@, target %@", Fmt.decimal(strain), Fmt.decimal(target.lowerBound, 0) + "–" + Fmt.decimal(target.upperBound, 0)))
    }
}
