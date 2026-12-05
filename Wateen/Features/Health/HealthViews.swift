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

            WateenAgeCard()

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

struct SleepView: View {
    @ObservedObject private var insights = BandInsights.shared
    @AppStorage(SettingsKey.sleepNeed) private var baseNeed = 8.0

    static let stageColors: [SleepStage: Color] = [
        .deep: StageColor.deep, .rem: StageColor.rem, .light: StageColor.light, .awake: StageColor.awake,
    ]
    private let order: [SleepStage] = [.deep, .rem, .light, .awake]

    /// Skin temperature against your normal (as on the approved Sleep screen),
    /// or the reading itself until there's a baseline.
    private var skinTempText: String? {
        // Live-only nights hear only the heart-rate stream; a temperature there
        // can't be trusted (night 1 showed 33.3°), so it's hidden.
        guard insights.night?.liveOnly != true, let t = insights.night?.skinTemp else { return nil }
        guard let base = insights.baseline.skinTemp else { return Fmt.decimal(t) + "°" }
        return Fmt.signed(t - base) + "°"
    }

    var body: some View {
        let night = insights.night
        let score = night.map { n in SleepScore(night: n, previous: Array(insights.recentNights.filter { $0.outOfBed < n.inBed }.suffix(4)),
                                                needHours: insights.sleepNeedHours ?? baseNeed) }
        // Rebuilt from WHOOP's Sleep page (IMG_6539-6556): centred TODAY, hero
        // ring with sleep performance, 4 rated contributors, then last night.
        ScrollView {
          VStack(alignment: .leading, spacing: 16) {
            HeroRing(progress: score?.score.map { Double($0) / 100 }, color: Palette.sleep,
                     value: score?.score.map { "\($0)" }, unit: "%", label: "Sleep performance")
                .padding(.top, 8)

            ContributorBlock(ratingKey: true) {
                RatingRow(symbol: "clock", label: "Hours vs. needed", pct: score?.hours)
                RowDivider()
                RatingRow(symbol: "calendar", label: "Sleep consistency", pct: score?.regularity)
                RowDivider()
                RatingRow(symbol: "bed.double", label: "Sleep efficiency", pct: score?.efficiency)
                RowDivider()
                let stressPct = sleepStressPercent
                RatingRow(symbol: "waveform.path", label: "High sleep stress", pct: stressPct,
                          rating: stressPct.map { $0 <= 5 ? .optimal : $0 <= 15 ? .sufficient : .poor })
            }

            HStack {
                Text(tr("Last night's sleep")).font(.system(size: 20, weight: .semibold)).foregroundStyle(.wText)
                    .accessibilityAddTraits(.isHeader)
                Spacer()
                if let night {
                    Text(tr("%@ asleep", (night.asleepMinutes / 60).hoursMinutes).displayDigits)
                        .font(.system(size: 13)).foregroundStyle(.wText2)
                }
            }
            .padding(.top, 8)

            HStack(spacing: Spacing.xs) {
                StatTile(value: night.map { Fmt.percent($0.efficiency * 100) }, label: "Efficiency")
                StatTile(value: night.map { Fmt.minutes($0.latencyMinutes) }, label: "Fell asleep in")
                StatTile(value: night.map { $0.outOfBed.wTime }, label: "Woke up")
            }

            CalibrationStrip(goal: 3, done: 3 - insights.calibrationNightsLeft,
                             text: "Wear the band to sleep for %lld more nights to learn your sleep need and regularity.")

            AICard {
                HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
                    ClaimChip(kind: night == nil ? .measured : .estimate)
                    Text(tr(night == nil
                         ? "Wear the band tonight. After the first night you'll see stages and time asleep. Patterns need about two weeks."
                         : night?.qualityNote != nil ? night!.localizedQualityNote!
                         : night?.liveOnly == true
                            ? "Measured from live heart rate only (the band's history isn't available), so sleep times and stages are rougher than usual."
                            : night?.source == "whoop" ? "Imported from Whoop: these are Whoop's numbers."
                            : night?.source == "apple" ? "Imported from Apple Health: these are its sleep stages."
                            : "Stages are estimated from heart rate, HRV and stillness, not brain waves. Treat them as a guide, and watch the trend."))
                }
            }

            Card {
                VStack(alignment: .leading, spacing: Spacing.s) {
                    CardTitle(title: "Stages", symbol: "moon.fill", color: Palette.sleep)
                    if let night {
                        Hypnogram(stages: night.stages).frame(height: 84)
                        // Bedtime at the start of the chart, wake-up at the end
                        // (right to left in Arabic, like the chart itself).
                        HStack {
                            Text(night.inBed.wTime)
                            Spacer()
                            Text(night.outOfBed.wTime)
                        }
                        .font(.caption2.weight(.medium)).monospacedDigit().foregroundStyle(.wText3)
                        .padding(.top, -Spacing.xs)
                    }
                    ForEach(order, id: \.self) { stage in
                        HStack {
                            Circle().fill(Self.stageColors[stage]!).frame(width: 8, height: 8).accessibilityHidden(true)
                            Text(tr(stage.title)).font(.subheadline).foregroundStyle(.wText)
                            Spacer()
                            Text(night.flatMap { $0.minutes[stage] }.map { ($0 / 60).hoursMinutes } ?? "—")
                                .font(.subheadline.weight(.semibold)).monospacedDigit()
                                .foregroundStyle(night == nil ? Palette.textTertiary : Palette.textPrimary)
                        }
                    }
                    if night == nil {
                        PendingNote(text: "A hypnogram of the night appears here, from the band's heart rate, HRV and movement.")
                    }
                }
            }

            HStack(spacing: Spacing.xs) {
                // As on the approved Sleep screen: breathing, lowest HR, skin temp vs your normal.
                StatTile(value: insights.respiratoryRate.map { Fmt.decimal($0) }, label: "Breaths / min")
                StatTile(value: night?.restingHR.map { Fmt.bpm($0) }, label: "Resting HR")
                StatTile(value: skinTempText, label: "Skin temp")
            }

            SleepScoreCard()

            SectionHeader("Tonight")
            SleepPlanCard(now: .now)

            SectionHeader("Sleep need from the band")
            Card {
                VStack(spacing: Spacing.xs) {
                    needRow("Your baseline", baseNeed.hoursMinutes)
                    needRow("Today's strain so far", insights.strain.map { Fmt.decimal($0.strain) })
                    needRow("Sleep debt, 3 nights", insights.recentNights.isEmpty ? nil : debt.hoursMinutes)
                    Divider().overlay(.wSeparator)
                    needRow("Tonight's need", insights.sleepNeedHours?.hoursMinutes, bold: true)
                    if insights.sleepNeedHours == nil {
                        PendingNote(text: "Once Wateen knows your baseline, it tells you when to be in bed.")
                    }
                }
            }

            SectionHeader("Last 7 nights")
            Card {
                if insights.recentNights.isEmpty {
                    PendingNote(text: "Nightly bars against your sleep need show up after the first night.")
                } else {
                    NightBars(nights: insights.recentNights, need: insights.sleepNeedHours ?? baseNeed).frame(height: 120)
                }
            }

            Text(tr("Weekly Trends")).font(.system(size: 20, weight: .semibold)).foregroundStyle(.wText)
                .accessibilityAddTraits(.isHeader).padding(.top, 8)
            WeeklyTrendCard(metric: .sleepScore, title: "Sleep performance", style: .bars, color: Color(light: 0x5F84A6, dark: 0x7A9BBD)) { Fmt.percent($0) }
            WeeklyTrendCard(metric: .sleepHours, title: "Hours of sleep", style: .bars, color: Color(light: 0x5F84A6, dark: 0x7A9BBD)) { ($0).hoursMinutes }
            WeeklyTrendCard(metric: .efficiency, title: "Sleep efficiency", style: .line, color: Color(light: 0x3E79B5, dark: 0x6E9FD0)) { Fmt.percent($0) }
            WeeklyTrendCard(metric: .respiratoryRate, title: "Respiratory rate", style: .line, color: Color(light: 0x3E79B5, dark: 0x6E9FD0)) { Fmt.decimal($0) }
          }
          .padding(.horizontal, 16)
          .padding(.bottom, 96)
        }
        .whoopPage()
        .detailNav("Today") { InfoButton(id: .sleep) }
        .pageCoach(.sleep)
        .onAppear { insights.refresh() }
    }

    /// Share of last night's stress readings at 2 or above (WHOOP's "high sleep stress").
    private var sleepStressPercent: Double? {
        guard let n = insights.night, let pts = insights.stress?.points else { return nil }
        let inNight = pts.filter { $0.time >= n.inBed && $0.time <= n.outOfBed }.compactMap(\.value)
        guard inNight.count >= 6 else { return nil }
        return Double(inNight.filter { $0 >= 2 }.count) / Double(inNight.count) * 100
    }

    private var debt: Double {
        insights.recentNights.suffix(3).map { max(0, baseNeed - $0.asleepMinutes / 60) }.reduce(0, +)
    }

    private func clock(_ minutes: Double) -> String {
        let m = Int(minutes.rounded())
        return "\(m / 60):\(String(format: "%02d", m % 60))".displayDigits
    }

    private func needRow(_ label: String, _ value: String?, bold: Bool = false) -> some View {
        HStack {
            Text(tr(label)).font(bold ? .subheadline.bold() : .subheadline).foregroundStyle(.wText)
            Spacer()
            Text(value?.displayDigits ?? "—").font(.subheadline.weight(bold ? .bold : .regular)).monospacedDigit()
                .foregroundStyle(value == nil ? Palette.textTertiary : Palette.textPrimary)
        }
    }
}

/// Stage per 30 s across the night: awake on top, deep at the bottom.
struct Hypnogram: View {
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
                ctx.fill(Path(roundedRect: rect, cornerRadius: 3), with: .color(SleepView.stageColors[stages[i]]!))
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

// MARK: - Strain

struct StrainView: View {
    @ScaledMetric(relativeTo: .footnote) private var zoneLabelWidth: CGFloat = 62
    @ScaledMetric(relativeTo: .footnote) private var zoneValueWidth: CGFloat = 52
    @ObservedObject private var insights = BandInsights.shared
    @State private var showPlan = false
    private let zones: [(name: String, range: String, color: Color)] = [
        ("Zone 1", "50–60%", ZoneColor.all[0]), ("Zone 2", "60–70%", ZoneColor.all[1]),
        ("Zone 3", "70–80%", ZoneColor.all[2]), ("Zone 4", "80–90%", ZoneColor.all[3]),
        ("Zone 5", "90–100%", ZoneColor.all[4]),
    ]

    var body: some View { bodyCore.featureIntro(.sv) }

    @ViewBuilder private var bodyCore: some View {
        let strain = insights.strain
        let maxZone = max(1, strain?.zoneMinutes.max() ?? 1)
        let z13 = strain.map { $0.zoneMinutes.prefix(3).reduce(0, +) }, z45 = strain.map { $0.zoneMinutes.suffix(2).reduce(0, +) }
        let u13 = ZoneLog.usual([0, 1, 2]), u45 = ZoneLog.usual([3, 4])
        let steps = TodayVsUsual(.steps)
        // Rebuilt from WHOOP's Strain page (Night 3 recording 0:47-0:56): centred
        // TODAY, hero ring, contributor rows vs. last 30 days, activities, weekly trends.
        ScrollView {
          VStack(alignment: .leading, spacing: 16) {
            HeroRing(progress: strain.map { $0.strain / 21 }, color: Palette.activity,
                     value: strain.map { Fmt.decimal($0.strain) }, label: "Strain")
                .padding(.top, 8)

            ContributorBlock {
                ContributorRow(symbol: "heart", label: "Heart rate zones 1-3",
                               value: z13.map { Fmt.clockMinutes($0) }, usual: u13.map { Fmt.clockMinutes($0) },
                               dir: dir(z13, u13), good: dir(z13, u13).map { $0 == .up })
                RowDivider()
                ContributorRow(symbol: "heart.fill", label: "Heart rate zones 4-5",
                               value: z45.map { Fmt.clockMinutes($0) }, usual: u45.map { Fmt.clockMinutes($0) },
                               dir: dir(z45, u45), good: nil)
                RowDivider()
                ContributorRow(symbol: "figure.walk", label: "Steps",
                               value: (insights.steps.map(Double.init) ?? steps.today).map { Fmt.number($0) },
                               usual: steps.usual.map { Fmt.number($0) }, dir: steps.dir, good: steps.dir.map { $0 == .up })
            }

            CalibrationStrip(goal: 3, done: min(insights.baseline.hrvNights, insights.baseline.rhrNights),
                             text: "Wear the band to sleep for %lld more nights to get your personal daily strain target.")

            AICard(title: "Today's target") {
                HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
                    ClaimChip(kind: .estimate)
                    Text(target.map { tr("Aim for about %@ today, from your recovery. Strain is worked out from heart rate (Banister TRIMP), so it's an estimate.", "\($0)") }
                         ?? tr("Your daily strain target will come from your recovery and your recent training, once the band is on."))
                }
                if let r = insights.recovery {
                    TargetBar(strain: strain?.strain ?? 0, target: StrainPlanner.target(recovery: r.score))
                        .padding(.top, Spacing.xs)
                }
                Button { showPlan = true } label: {
                    Label(tr("Plan a workout"), systemImage: "slider.horizontal.3").font(.subheadline.weight(.semibold))
                }
                .buttonStyle(SecondaryButtonStyle())
                .padding(.top, Spacing.xs)
            }
            .sheet(isPresented: $showPlan) { StrainPlanSheet() }

            StrainRecoveryGuideLink()

            MovementSection()

            SectionHeader(title: "Heart rate zones") {
                NavigationLink { HeartZonesView() } label: {
                    Text("Edit").font(.footnote.weight(.semibold))
                }
            }
            Card {
                VStack(alignment: .leading, spacing: Spacing.xs) {
                    ForEach(zones.indices, id: \.self) { i in
                        let zone = zones[i]
                        let minutes = strain?.zoneMinutes[i]
                        HStack(spacing: Spacing.s) {
                            VStack(alignment: .leading, spacing: 0) {
                                Text(tr(zone.name)).font(.footnote).foregroundStyle(.wText)
                                Text(zoneRange(i, fallback: zone.range)).font(.caption2).foregroundStyle(.wText2)
                            }
                            .frame(width: zoneLabelWidth, alignment: .leading)
                            GeometryReader { g in
                                Capsule().fill(.wTrack)
                                    .overlay(alignment: .leading) {
                                        Capsule().fill(zone.color).frame(width: max(8, g.size.width * CGFloat((minutes ?? 0) / maxZone)))
                                    }
                            }
                            .frame(height: 8)
                            Text(minutes.map { Fmt.minutes($0) } ?? "—").font(.footnote.weight(.semibold)).monospacedDigit()
                                .foregroundStyle(minutes == nil ? Palette.textTertiary : Palette.textPrimary).frame(width: zoneValueWidth, alignment: .trailing)
                        }
                        .accessibilityElement(children: .ignore)
                        .accessibilityLabel(tr(zone.name) + "، " + zoneRange(i, fallback: zone.range))
                        .accessibilityValue(minutes.map { Fmt.minutes($0) } ?? "—")
                    }
                    if strain == nil { PendingNote(text: "Minutes in each zone, from your heart-rate reserve (max minus resting).") }
                }
            }

            SectionHeader("Activities")
            ActivitiesCard(workouts: insights.workouts)

            SectionHeader("Strain and recovery, 7 days")
            Card {
                if insights.week.contains(where: { $0.strain != nil || $0.recovery != nil }) {
                    VStack(alignment: .leading, spacing: Spacing.xs) {
                        WeekStrainChart(week: insights.week).frame(height: 150)
                        HStack(spacing: Spacing.m) {
                            Label(tr("Strain"), systemImage: "square.fill").foregroundStyle(Palette.activity)
                            Label(tr("Recovery"), systemImage: "circle.fill").foregroundStyle(Palette.recovery)
                            if insights.week.contains(where: { $0.source != nil }) {
                                Text("Faded bars are from Whoop").foregroundStyle(.wText3)
                            }
                        }
                        .font(.caption2)
                    }
                } else {
                    PendingNote(text: "Daily strain bars with your recovery line, after a few days with the band.")
                }
            }

            Text(tr("Weekly Trends")).font(.system(size: 20, weight: .semibold)).foregroundStyle(.wText)
                .accessibilityAddTraits(.isHeader).padding(.top, 8)
            WeeklyTrendCard(metric: .strain, style: .bars, color: Color(light: 0x0A7BC4, dark: 0x1F8BE6)) { Fmt.decimal($0) }
            WeeklyTrendCard(metric: .steps, style: .bars, color: Color(light: 0x0A7BC4, dark: 0x1F8BE6)) { Fmt.number($0) }
            WeeklyTrendCard(metric: .calories, title: "Calories", style: .bars, color: Color(light: 0x0A7BC4, dark: 0x1F8BE6)) { Fmt.number($0) }
          }
          .padding(.horizontal, 16)
          .padding(.bottom, 96)
        }
        .whoopPage()
        .detailNav("Today") { InfoButton(id: .strain) }
        .pageCoach(.strain)
        .onAppear { insights.refresh() }
    }

    /// "122–134 bpm" once zones are known, else the share of heart-rate reserve.
    private func zoneRange(_ i: Int, fallback: String) -> String {
        guard let z = insights.zones else { return fallback.displayDigits }
        return tr("%lld–%lld bpm", Int(z.lowerBounds[i]), Int(z.upperBounds[i]))
    }

    private var target: String? {
        guard let r = insights.recovery else { return nil }
        let t = StrainPlanner.target(recovery: r.score)
        return Fmt.decimal(t.lowerBound, 0) + "–" + Fmt.decimal(t.upperBound, 0)
    }

    private func dir(_ today: Double?, _ usual: Double?) -> TrendArrow.Dir? {
        guard let today, let usual else { return nil }
        return today > usual + 1 ? .up : today < usual - 1 ? .down : .flat
    }

    private func strainWord(_ s: Double) -> String {
        s < 7 ? "Light day" : s < 12 ? "Moderate day" : s < 17 ? "Hard day" : "All out"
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
