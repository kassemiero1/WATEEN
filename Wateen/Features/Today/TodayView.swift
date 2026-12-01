import SwiftData
import SwiftUI
import WateenCore

/// Today, per the approved homepage: date header, Recovery ring, briefing,
/// quick log, Body, Fuel, and the day's timeline. No weather, no sun times.
/// Band metrics show honest empty states until the band is paired.
struct TodayView: View {
    @AppStorage(SettingsKey.hijriAdjustment) private var hijriAdjustment = 0
    // Scene storage: switching the language rebuilds the views, and Settings must stay open.
    @SceneStorage("today.showSettings") private var showSettings = false
    @State private var showProfile = false

    var body: some View {
        TimelineView(.everyMinute) { context in
            TodayContent(clock: context.date, hijri: HijriDate(context.date, adjustmentDays: hijriAdjustment))
        }
        .navigationDestination(for: HealthRoute.self) { $0.destination }
        .toolbar {
            ToolbarItem(placement: .topBarLeading) { DemoBadge() }
            ToolbarItem(placement: .topBarTrailing) {
                Button { showProfile = true } label: { Image(systemName: "person.crop.circle") }
                    .accessibilityLabel(tr("Profile"))
            }
            ToolbarItem(placement: .topBarTrailing) {
                Button { showSettings = true } label: { Image(systemName: "gearshape") }
                    .accessibilityLabel("Settings")
            }
        }
        .sheet(isPresented: $showSettings) {
            NavigationStack { SettingsView() }
        }
        .sheet(isPresented: $showProfile) {
            NavigationStack { ProfileView() }
        }
    }
}

private struct TodayContent: View {
    let clock: Date
    /// The timeline ticks once a minute; a drink logged since must still count.
    var now: Date { max(clock, Date.now) }
    let hijri: HijriDate
    @Environment(\.modelContext) private var context
    @Query(sort: \IntakeEntry.date) private var entries: [IntakeEntry]
    @AppStorage(SettingsKey.caffeineHalfLife) private var halfLife = 5.0
    @AppStorage(SettingsKey.caffeineSleepThreshold) private var threshold = 50.0
    @AppStorage(SettingsKey.waterGoal) private var waterGoal = 2500.0
    @AppStorage(SettingsKey.kcalGoal) private var kcalGoal = 2300.0
    @AppStorage(SettingsKey.proteinGoal) private var proteinGoal = 140.0
    @AppStorage(SettingsKey.featureHijri) private var showHijri = true
    @AppStorage(SettingsKey.featureCaffeine) private var showCaffeine_ = true
    @State private var showMeal = false
    @State private var showCaffeine = false
    @AppStorage(TodaySection.briefing.key) private var hideBriefing = false
    @AppStorage(TodaySection.responses.key) private var hideResponses = false
    @AppStorage(TodaySection.quickLog.key) private var hideQuickLog = false
    @AppStorage(TodaySection.body.key) private var hideBody = false
    @AppStorage(TodaySection.fuel.key) private var hideFuel = false
    @AppStorage(TodaySection.timeline.key) private var hideTimeline = false
    @State private var showJournal = false
    @State private var logged = 0
    @ObservedObject private var insights = BandInsights.shared
    @ObservedObject private var band = BandHub.ble
    @ObservedObject private var responses = ResponseCenter.shared

    private var recoveryHeadline: String {
        if let r = insights.recovery {
            switch r.level {
            case .high: return "Recovered, ready to push"
            case .medium: return "Steady, train with care"
            case .low: return "Low, take it easy"
            }
        }
        if let n = insights.night, n.lowQuality {
            return "Not scored: patchy data last night"
        }
        if insights.night != nil {
            let left = insights.calibrationNightsLeft
            if left == 0 { return "Not scored: no HRV or resting heart rate last night" }
            return left == 1 ? tr("Learning you: 1 more night") : tr("Learning you: %lld more nights", left)
        }
        return BandHub.ble.isPaired ? "Wear the band tonight" : "Waiting for your band"
    }

    private func bandEvents(dayStart: Date) -> [Timeline.BandEvent] {
        var out: [Timeline.BandEvent] = []
        if let n = insights.night, n.outOfBed >= dayStart.addingTimeInterval(-6 * 3600) {
            if n.inBed >= dayStart {
                out.append(.init(date: n.inBed, title: tr("In bed"), detail: tr("Sleep started"), symbol: "moon.fill"))
            }
            out.append(.init(date: max(n.outOfBed, dayStart), title: tr("Woke up"),
                             detail: tr("%@ asleep", (n.asleepMinutes / 60).hoursMinutes) + (n.source == "whoop" ? " (Whoop)" : n.source == "apple" ? " (" + tr("Apple Health") + ")" : ""), symbol: "sun.max.fill"))
        }
        for w in insights.workouts {
            out.append(.init(date: w.start, title: ActivityStore.name(for: w) ?? w.guess,
                             detail: tr("%@ · strain %@", Fmt.duration(minutes: w.minutes), Fmt.decimal(w.strain)), symbol: "figure.run"))
        }
        return out
    }

    private func tempNote(_ r: RecoveryScore) -> String? {
        guard let d = r.tempDelta, abs(d) >= 0.5 else { return nil }
        return tr("Skin temperature is %@° from your normal.", Fmt.signed(d))
    }

    private var briefingLine: String {
        if insights.recovery != nil { return "Here's how your body is doing today." }
        if insights.night != nil { return "Sleep is recorded. Recovery starts once Wateen knows your baseline." }
        return "Your recovery, sleep and strain start after your first night with the band."
    }

    var body: some View {
        let dayStart = Fmt.calendar.startOfDay(for: now)
        let today = entries.filter { $0.date >= dayStart && $0.date < dayStart.addingTimeInterval(86_400) }
        let meals = today.filter { $0.kind == .meal }
        let kcal = meals.reduce(0) { $0 + $1.amount }
        let protein = meals.reduce(0) { $0 + ($1.protein ?? 0) }
        let water = today.filter { $0.kind == .water }.reduce(0) { $0 + $1.amount }
        let model = CaffeineModel(halfLifeHours: halfLife)
        let doses = entries.filter { $0.kind == .caffeine && $0.date > now.addingTimeInterval(-model.lookback) }.caffeineDoses
        let caffeine = model.amount(at: now, doses: doses)
        let clearBy = model.timeBelow(threshold, after: now, doses: doses)
        let logger = IntakeLogger(context: context)

        Screen(title: greeting, glow: .today) {
            // Header: Gregorian and Hijri dates.
            VStack(alignment: .leading, spacing: 2) {
                // The Hijri date reads once, in the app's language, beside the Gregorian one.
                Text(showHijri ? now.wFormatted(.dateTime.weekday(.wide).day().month(.wide)) + " · " + (AppLanguage.isArabic ? hijri.arabicText : hijri.englishText).displayDigits
                               : now.wFormatted(.dateTime.weekday(.wide).day().month(.wide)))
                    .font(.footnote.weight(.semibold)).foregroundStyle(.wText2)
            }
            .padding(.top, -Spacing.xxs)
            .accessibilityElement(children: .combine)

            if RamadanSchedule.isActive(now: now) {
                // Water since the last iftar: the eating window runs past midnight.
                let rDay = RamadanSchedule.day(now: now)
                let windowStart = rDay.state == .eating ? rDay.iftar.addingTimeInterval(-86_400) : dayStart
                RamadanCard(now: now, waterToday: entries.filter { $0.kind == .water && $0.date >= windowStart && $0.date <= now }.reduce(0) { $0 + $1.amount })
            }

            // Recovery hero.
            NavigationLink(value: HealthRoute.sleep) {
                RingSummary(progress: insights.recovery.map { Double($0.score) / 100 }, stops: CategoryGradient.recovery,
                            headline: recoveryHeadline,
                            rows: [("HRV", insights.night?.rmssd.map { Fmt.ms($0) } ?? "—"),
                                   ("Resting HR", insights.night?.restingHR.map { Fmt.bpm($0) } ?? "—"),
                                   ("Sleep", insights.night.map { ($0.asleepMinutes / 60).hoursMinutes } ?? "—")]) {
                    RingCenter(value: insights.recovery.map { "\($0.score)%" }, label: "Recovery")
                }
            }
            .buttonStyle(.plain)

            if !hideBriefing {
                // Briefing: only things Wateen actually knows today.
                AICard(title: "Today's briefing") {
                    VStack(alignment: .leading, spacing: Spacing.s) {
                        Text(tr(briefingLine))
                            .font(.subheadline.weight(.semibold))
                        if let r = insights.recovery {
                            evidence(.estimate, tr("Recovery %lld%%.", r.score) + " " + tr(r.hrvZ >= 0 ? "HRV is above your baseline." : "HRV is below your baseline.") + " " + tr(r.rhrZ <= 0 ? "Resting heart rate is at or below it." : "Resting heart rate is above it."),
                                     note: tempNote(r))
                        }
                        if showCaffeine_ && caffeine >= 1 {
                            evidence(.estimate, tr("About %lld mg of caffeine is still active.", Int(caffeine.rounded())),
                                     note: clearBy.map { $0 <= now ? tr("Already below the %lld mg sleep-safe level.", Int(threshold))
                                           : $0.daysAfter(now) >= 2 ? tr("Stays above %lld mg for more than a day.", Int(threshold))
                                           : tr($0.daysAfter(now) == 0 ? "Below %lld mg from about %@." : "Below %lld mg from about %@ tomorrow.", Int(threshold), $0.wTime) })
                        }
                        if water > 0 || kcal > 0 {
                            evidence(.measured, tr("Logged so far: %@ of water, %lld kcal.", Fmt.water(water), Int(kcal)), note: nil)
                        }
                        let plan = SleepPlanner.plan(entries: entries, now: now)
                        let coffeeNote: String? = !showCaffeine_ ? nil
                            : (plan.coffeeCutoff.map { tr("Last coffee by %@.", $0.wTime) } ?? tr("No more coffee today if you want to sleep well."))
                        evidence(.estimate, tr("Bed by %@ for your sleep need.", plan.bedtime.wTime), note: coffeeNote)
                        if (!showCaffeine_ || caffeine < 1) && water == 0 && kcal == 0 {
                            evidence(.measured, tr("Nothing logged yet today."), note: tr("Use the buttons below to log a meal, water or caffeine."))
                        }
                    }
                }
            }

            // Instant responses to today's caffeine and meals.
            let reacted = today.filter { $0.kind != .water }.compactMap { e in responses.response(for: e.date).map { (e, $0) } }
            if !reacted.isEmpty && !hideResponses {
                Card {
                    VStack(alignment: .leading, spacing: Spacing.s) {
                        CardTitle(title: "How your body responded", symbol: "waveform.path.ecg", color: Palette.heartRate)
                        ForEach(reacted.indices, id: \.self) { i in
                            let pair = reacted[i]
                            HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
                                ClaimChip(kind: .measured)
                                Text(ResponseCenter.sentence(pair.1, label: pair.0.displayName))
                                    .font(.subheadline).foregroundStyle(.wText)
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                        }
                        Text("One event is a measurement, not a pattern. Lab looks for patterns over weeks.")
                            .font(.caption).foregroundStyle(.wText3)
                    }
                }
            }

            if !hideQuickLog {
                // Quick log.
                HStack(spacing: Spacing.xs) {
                    quickButton("Journal", symbol: "book.closed.fill", color: Palette.ai) { showJournal = true }
                    quickButton("Meal", symbol: "plus", color: Palette.nutrition) { showMeal = true }
                    quickButton("Water", symbol: "drop.fill", color: Palette.water) { logger.logWater(250); logged += 1 }
                        .accessibilityLabel(tr("Log 250 millilitres of water"))
                    if showCaffeine_ {
                        Menu {
                            ForEach(CaffeinePreset.all) { preset in
                                Button(tr("%@, %lld mg", tr(preset.name), Int(preset.milligrams))) {
                                    logger.logCaffeine(preset.milligrams, label: preset.name); logged += 1
                                }
                            }
                            Divider()
                            Button("Custom amount or time…") { showCaffeine = true }
                        } label: {
                            quickLabel("Caffeine", symbol: "cup.and.saucer.fill", color: Palette.nutrition)
                        }
                    }
                }
            }

            if !hideBody {
                // Body.
                SectionHeader("Body")
                HStack(alignment: .top, spacing: Spacing.s) {
                    NavigationLink(value: HealthRoute.sleep) {
                        bodyCard(title: "Sleep", symbol: "moon.fill", color: Palette.sleep,
                                 value: insights.night.map { ($0.asleepMinutes / 60).hoursMinutes }, unit: nil,
                                 note: insights.night.map { tr("%@ efficiency", Fmt.percent($0.efficiency * 100)) } ?? "No night yet")
                    }
                    NavigationLink(value: HealthRoute.strain) {
                        bodyCard(title: "Activity", symbol: "bolt.fill", color: Palette.activity,
                                 value: insights.strain.map { Fmt.decimal($0.strain) }, unit: "strain",
                                 note: insights.strain == nil ? "No band data" : "Day strain, estimate")
                    }
                }
                .buttonStyle(.plain)
                Card {
                    VStack(alignment: .leading, spacing: Spacing.xs) {
                        HStack(alignment: .top) {
                            VStack(alignment: .leading, spacing: 4) {
                                CardTitle(title: band.liveBPM == nil ? "Resting HR" : "Heart rate", symbol: "heart.fill", color: Palette.heartRate)
                                valueLine(band.liveBPM.map(String.init) ?? insights.night?.restingHR.map { "\(Int($0.rounded()))" }, unit: "bpm")
                            }
                            Spacer()
                            VStack(alignment: .trailing, spacing: 4) {
                                CardTitle(title: "HRV", symbol: "waveform.path.ecg", color: Palette.hrv)
                                valueLine(insights.night?.rmssd.map { "\(Int($0.rounded()))" }, unit: "ms")
                            }
                        }
                        if let b = insights.baseline.lnRMSSD, let r = insights.baseline.restingHR {
                            Text(tr("Your usual: HRV %lld–%lld ms, resting HR %lld–%lld bpm.", Int(exp(b.mean - b.sd)), Int(exp(b.mean + b.sd)), Int(r.mean - r.sd), Int(r.mean + r.sd)))
                                .font(.caption).foregroundStyle(.wText2)
                        } else {
                            PendingNote(text: tr(band.isPaired ? "Your usual range appears after 3 nights with the band." : "Live heart rate and your usual range appear once the band is paired."))
                        }
                    }
                }
            }

            if !hideFuel {
                // Fuel.
                SectionHeader(title: "Fuel") {
                    Button("Log") { showMeal = true }.font(.subheadline.weight(.semibold))
                }
                Card {
                    VStack(alignment: .leading, spacing: Spacing.s) {
                        CardTitle(title: "Nutrition", symbol: "fork.knife", color: Palette.nutrition)
                        HStack(alignment: .lastTextBaseline, spacing: 4) {
                            Text(Fmt.number(kcal)).metric(MetricSize.card).foregroundStyle(.wText)
                            Text(tr("of %lld kcal", Int(kcalGoal))).font(.caption).foregroundStyle(.wText2)
                        }
                        Meter(value: kcal / max(kcalGoal, 1), stops: CategoryGradient.nutrition)
                        Text(tr("%lld of %lld g protein", Int(protein.rounded()), Int(proteinGoal.rounded()))).font(.caption).foregroundStyle(.wText2)
                        Divider().overlay(.wSeparator)
                        HStack {
                            VStack(alignment: .leading, spacing: 4) {
                                CardTitle(title: "Water", symbol: "drop.fill", color: Palette.water)
                                Text(tr("%@ of %@", Fmt.water(water), Fmt.water(waterGoal)))
                                    .font(.subheadline.weight(.semibold)).monospacedDigit().foregroundStyle(.wText)
                                Drops(filled: Int((water / max(waterGoal, 1) * 10).rounded(.down)))
                            }
                            Spacer()
                            Button { logger.logWater(250); logged += 1 } label: { Label(Fmt.ml(250), systemImage: "plus") }
                                .buttonStyle(.wSecondary)
                        }
                    }
                }
            }

            // Timeline.
            if !hideTimeline {
                SectionHeader("Today")
                Timeline(entries: today, now: now, responses: responses.responses, bandEvents: bandEvents(dayStart: dayStart))
            }
        }
        .pageCoach(.today)
        .sensoryFeedback(.success, trigger: logged)
        .onAppear { responses.evaluate(entries.filter { $0.kind != .water && $0.date > now.addingTimeInterval(-86400) }.map(\.date)) }
        .onChange(of: now) { responses.evaluate(entries.filter { $0.kind != .water && $0.date > now.addingTimeInterval(-86400) }.map(\.date)) }
        .sheet(isPresented: $showMeal) {
            AddFoodSheet { name, kcal, p, c, f, date in
                logger.logMeal(name, kcal: kcal, protein: p, carbs: c, fat: f, at: date); logged += 1
            }
        }
        .sheet(isPresented: $showJournal) { JournalView() }
        .sheet(isPresented: $showCaffeine) {
            CustomCaffeineSheet { mg, date in
                logger.logCaffeine(mg, label: "Caffeine", at: date); logged += 1
            }
            .presentationDetents([.medium])
        }
    }

    private var greeting: String {
        let name = (UserDefaults.standard.string(forKey: SettingsKey.name) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        switch Fmt.calendar.component(.hour, from: now) {
        case 5..<12: return name.isEmpty ? tr("Good morning") : tr("Good morning, %@", name)
        case 12..<17: return name.isEmpty ? tr("Good afternoon") : tr("Good afternoon, %@", name)
        default: return name.isEmpty ? tr("Good evening") : tr("Good evening, %@", name)
        }
    }

    private func evidence(_ kind: ClaimChip.Kind, _ text: String, note: String?) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
            ClaimChip(kind: kind)
            VStack(alignment: .leading, spacing: 2) {
                Text(tr(text))
                if let note { Text(tr(note)).font(.caption).foregroundStyle(.wText2) }
            }
        }
    }

    private func quickLabel(_ title: String, symbol: String, color: Color) -> some View {
        HStack(spacing: 6) {
            Image(systemName: symbol).foregroundStyle(color)
            Text(tr(title)).foregroundStyle(.wText)
        }
        .font(.subheadline.weight(.semibold))
        .frame(maxWidth: .infinity, minHeight: 44)
        .modifier(GlassCapsule())
    }

    private func quickButton(_ title: String, symbol: String, color: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) { quickLabel(title, symbol: symbol, color: color) }
            .buttonStyle(.plain)
    }

    private func valueLine(_ value: String?, unit: String?) -> some View {
        HStack(alignment: .lastTextBaseline, spacing: 4) {
            Text(value?.displayDigits ?? "—").metric(MetricSize.card)
                .foregroundStyle(value == nil ? Palette.textTertiary : Palette.textPrimary)
            if let unit { Text(tr(unit)).font(.caption).foregroundStyle(.wText2) }
        }
    }

    private func bodyCard(title: String, symbol: String, color: Color, value: String?, unit: String?, note: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            CardTitle(title: title, symbol: symbol, color: color)
            valueLine(value, unit: unit)
            Text(tr(note)).font(.caption).foregroundStyle(.wText2)
        }
        .padding(Spacing.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
        .accessibilityHint(tr("Opens %@", tr(title)))
    }
}

/// The day as a list of what happened, with a "Now" marker.
private struct Timeline: View {
    @ScaledMetric(relativeTo: .caption) private var timeWidth: CGFloat = 62
    let entries: [IntakeEntry]
    let now: Date
    var responses: [TimeInterval: InstantResponse] = [:]
    var bandEvents: [BandEvent] = []

    struct BandEvent: Hashable {
        let date: Date
        let title: String
        let detail: String
        let symbol: String
    }

    private enum Item: Identifiable {
        case entry(IntakeEntry)
        case band(BandEvent)
        case now(Date)
        var id: String {
            switch self {
            case .entry(let e): String(describing: e.persistentModelID)
            case .band(let b): "band-\(b.date.timeIntervalSince1970)-\(b.title)"
            case .now: "now"
            }
        }
        var date: Date {
            switch self {
            case .entry(let e): e.date
            case .band(let b): b.date
            case .now(let d): d
            }
        }
    }

    var body: some View {
        let items = (entries.map(Item.entry) + bandEvents.map(Item.band) + [.now(now)]).sorted { $0.date < $1.date }
        VStack(spacing: 0) {
            ForEach(items) { item in
                row(item)
            }
        }
        .padding(.horizontal, Spacing.m)
        .padding(.vertical, 6)
        .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
    }

    @ViewBuilder private func row(_ item: Item) -> some View {
        HStack(alignment: .top, spacing: Spacing.s) {
            Text(item.date.wTime)
                .font(.caption).monospacedDigit().foregroundStyle(.wText2)
                .frame(width: timeWidth, alignment: .leading)
            Circle()
                .fill(dotColor(item))
                .frame(width: 10, height: 10)
                .padding(.top, 3)
            VStack(alignment: .leading, spacing: 1) {
                switch item {
                case .now:
                    Text("Now").font(.subheadline.weight(.bold)).foregroundStyle(.wText)
                    if entries.isEmpty { Text("Logs you add today appear on this line.").font(.caption).foregroundStyle(.wText2) }
                case .band(let b):
                    Label(tr(b.title), systemImage: b.symbol).font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                    Text(tr(b.detail)).font(.caption).foregroundStyle(.wText2)
                case .entry(let e):
                    Text(e.displayName).font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                    Text(detail(e)).font(.caption).foregroundStyle(.wText2)
                    if let r = responses[e.date.timeIntervalSince1970], r.isNotable {
                        HStack(spacing: 4) {
                            ClaimChip(kind: .measured)
                            Text(tr("HR %@%lld bpm after", r.deltaBPM > 0 ? "+" : "−", Int(abs(r.deltaBPM).rounded())))
                                .font(.caption.weight(.semibold)).foregroundStyle(Palette.heartRate)
                        }
                    }
                }
            }
            Spacer()
        }
        .padding(.vertical, 9)
        .accessibilityElement(children: .combine)
    }

    private func dotColor(_ item: Item) -> Color {
        switch item {
        case .now: Palette.textPrimary
        case .band(let b): b.symbol == "moon.fill" || b.symbol == "sun.max.fill" ? Palette.sleep : Palette.activity
        case .entry(let e):
            switch e.kind {
            case .water: CategoryGradient.water[1]
            case .caffeine, .meal: CategoryGradient.nutrition[2]
            }
        }
    }

    private func detail(_ e: IntakeEntry) -> String {
        switch e.kind {
        case .water: Fmt.ml(e.amount)
        case .caffeine: tr("%lld mg caffeine", Int(e.amount))
        case .meal: e.protein.map { tr("%@, %@", Fmt.kcal(e.amount), tr("%lld g protein", Int($0))) } ?? Fmt.kcal(e.amount)
        }
    }
}
