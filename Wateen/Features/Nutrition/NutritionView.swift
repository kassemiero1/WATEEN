import Charts
import SwiftData
import SwiftUI
import WateenCore

/// Nutrition tab: calories ring and macros, quick actions, caffeine, water and the day's log.
struct NutritionView: View {
    var body: some View {
        TimelineView(.periodic(from: .now, by: 60)) { context in
            NutritionContent(now: context.date)
        }
    }
}

private struct NutritionContent: View {
    let now: Date
    @Environment(\.modelContext) private var context
    @Query(sort: \IntakeEntry.date) private var entries: [IntakeEntry]
    @AppStorage(SettingsKey.kcalGoal) private var kcalGoal = 2300.0
    @AppStorage(SettingsKey.proteinGoal) private var proteinGoal = 140.0
    @AppStorage(SettingsKey.carbsGoal) private var carbsGoal = 260.0
    @AppStorage(SettingsKey.fatGoal) private var fatGoal = 75.0
    @AppStorage(SettingsKey.waterGoal) private var waterGoal = 2500.0
    @AppStorage(SettingsKey.featureCaffeine) private var caffeineOn = true
    @State private var showMeal = false
    @State private var showCaffeine = false
    @State private var logged = 0

    var body: some View {
        let dayStart = Calendar.current.startOfDay(for: now)
        let today = entries.filter { $0.date >= dayStart && $0.date < dayStart.addingTimeInterval(86_400) }
        let meals = today.filter { $0.kind == .meal }
        let kcal = meals.reduce(0) { $0 + $1.amount }
        let protein = meals.reduce(0) { $0 + ($1.protein ?? 0) }
        let carbs = meals.reduce(0) { $0 + ($1.carbs ?? 0) }
        let fat = meals.reduce(0) { $0 + ($1.fat ?? 0) }
        let water = today.filter { $0.kind == .water }.reduce(0) { $0 + $1.amount }
        let logger = IntakeLogger(context: context)

        Screen(title: "Nutrition", glow: .nutrition) {
            Text(now.wFormatted(.dateTime.weekday(.wide).day().month(.wide)))
                .font(.footnote.weight(.semibold)).foregroundStyle(.wText2)
                .padding(.top, -Spacing.xxs)

            let over = kcal > kcalGoal
            RingSummary(progress: kcal / max(kcalGoal, 1), stops: over ? CategoryGradient.heartRate : CategoryGradient.nutrition,
                        headline: tr("%@ of %@ kcal", Fmt.number(kcal), Fmt.number(kcalGoal)),
                        rows: [("Protein", tr("%lld / %lld g", Int(protein), Int(proteinGoal))),
                               ("Carbs", tr("%lld / %lld g", Int(carbs), Int(carbsGoal))),
                               ("Fat", tr("%lld / %lld g", Int(fat), Int(fatGoal)))]) {
                // Over the goal shows the real overage ("+15 سعرة زيادة"), never 0.
                RingCenter(value: (over ? "+" : "") + Fmt.number(abs(kcalGoal - kcal)),
                           label: over ? "kcal over" : "kcal left")
            }

            HStack(spacing: Spacing.s) {
                Button { showMeal = true } label: {
                    Label("Log a meal", systemImage: "plus").frame(maxWidth: .infinity)
                }
                .buttonStyle(.wPrimary)
                Button { logger.logWater(250); logged += 1 } label: {
                    Label("250 ml", systemImage: "drop.fill")
                }
                .buttonStyle(.wSecondary)
                .accessibilityLabel(tr("Log 250 millilitres of water"))
                if caffeineOn { Menu {
                    ForEach(CaffeinePreset.all) { preset in
                        Button(tr("%@, %lld mg", tr(preset.name), Int(preset.milligrams))) {
                            logger.logCaffeine(preset.milligrams, label: preset.name); logged += 1
                        }
                    }
                    Divider()
                    Button("Custom amount or time…") { showCaffeine = true }
                } label: {
                    Image(systemName: "cup.and.saucer.fill")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.wText)
                        .frame(width: 44, height: 44)
                        .modifier(GlassCapsule())
                }
                .accessibilityLabel(tr("Log caffeine"))
                }
            }

            if caffeineOn {
                SectionHeader("Caffeine")
                CaffeineCard(now: now, entries: entries)
            }

            SectionHeader("Water")
            Card {
                HStack(alignment: .center) {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(alignment: .lastTextBaseline, spacing: 4) {
                            let parts = Fmt.water(water).split(separator: " ")
                            Text(String(parts.first ?? "0"))
                                .metric(MetricSize.card).foregroundStyle(.wText)
                            Text(tr("%@ of %@", String(parts.last ?? ""), Fmt.water(waterGoal)))
                                .font(.caption).foregroundStyle(.wText2)
                        }
                        Drops(filled: Int((water / max(waterGoal, 1) * 10).rounded(.down)))
                    }
                    Spacer()
                    Button { logger.logWater(250); logged += 1 } label: {
                        Label(Fmt.ml(250), systemImage: "plus")
                    }
                    .buttonStyle(.wSecondary)
                }
                .contextMenu {
                    if let last = today.last(where: { $0.kind == .water }) {
                        Button(tr("Undo last %lld ml", Int(last.amount)), role: .destructive) { logger.delete(last) }
                    }
                }
            }

            SectionHeader("Meals")
            let log = today.filter { $0.kind != .water }
            if log.isEmpty {
                Card { PendingNote(text: "Nothing logged today. Meals and caffeine you log show up here.") }
            } else {
                VStack(spacing: 0) {
                    ForEach(log) { entry in
                        MealRow(entry: entry)
                            .contextMenu {
                                Button("Delete", systemImage: "trash", role: .destructive) { logger.delete(entry) }
                            }
                        if entry.id != log.last?.id { Divider().overlay(.wSeparator) }
                    }
                }
                .padding(.horizontal, Spacing.m)
                .padding(.vertical, 4)
                .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
                Text("Touch and hold an entry to delete it.").font(.caption).foregroundStyle(.wText3)
            }
        }
        .sensoryFeedback(.success, trigger: logged)
        .sheet(isPresented: $showMeal) {
            AddFoodSheet { name, kcal, p, c, f, date in
                logger.logMeal(name, kcal: kcal, protein: p, carbs: c, fat: f, at: date); logged += 1
            }
        }
        .sheet(isPresented: $showCaffeine) {
            CustomCaffeineSheet { mg, date in
                logger.logCaffeine(mg, label: "Caffeine", at: date); logged += 1
            }
            .presentationDetents([.medium])
        }
    }
}

// MARK: - Caffeine card

private struct CaffeineCard: View {
    let now: Date
    let entries: [IntakeEntry]
    @AppStorage(SettingsKey.caffeineHalfLife) private var halfLife = 5.0
    @AppStorage(SettingsKey.caffeineSleepThreshold) private var threshold = 50.0
    @Environment(\.colorScheme) private var scheme
    @State private var onLockScreen = LiveActivities.isRunning(.caffeine)

    var body: some View {
        let model = CaffeineModel(halfLifeHours: halfLife)
        let cal = Calendar.current
        let dayStart = cal.startOfDay(for: now)
        let start = cal.date(byAdding: .hour, value: 6, to: dayStart)!
        let end = cal.date(byAdding: .day, value: 1, to: dayStart)!
        let doses = entries.filter { $0.kind == .caffeine && $0.date > now.addingTimeInterval(-36 * 3600) }.caffeineDoses
        let level = model.amount(at: now, doses: doses)
        let curve = model.curve(from: start, to: end, step: 600, doses: doses)
        let past = curve.filter { $0.time <= now }
        let future = curve.filter { $0.time >= now }
        let clearBy = model.timeBelow(threshold, after: now, doses: doses)
        let top = max(threshold * 2, (curve.map(\.milligrams).max() ?? 0) * 1.1)

        Card {
            VStack(alignment: .leading, spacing: Spacing.s) {
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 2) {
                        CardTitle(title: "Active now", symbol: "cup.and.saucer.fill", color: Palette.nutrition)
                        HStack(alignment: .lastTextBaseline, spacing: 4) {
                            Text(verbatim: String(Int(level.rounded()))).metric(MetricSize.card).foregroundStyle(.wText)
                            Text(tr("mg")).font(.caption).foregroundStyle(.wText2)
                        }
                    }
                    Spacer()
                    ClaimChip(kind: .estimate)
                }
                Chart {
                    RuleMark(y: .value("Sleep-safe", threshold))
                        .foregroundStyle(Palette.textTertiary)
                        .lineStyle(StrokeStyle(lineWidth: 1, dash: [3, 4]))
                    ForEach(past) { p in
                        AreaMark(x: .value("Time", p.time), y: .value("mg", p.milligrams))
                            .foregroundStyle(LinearGradient(colors: [CategoryGradient.nutrition[1].opacity(scheme == .dark ? 0.32 : 0.22),
                                                                     CategoryGradient.nutrition[1].opacity(0)],
                                                            startPoint: .top, endPoint: .bottom))
                            .interpolationMethod(.monotone)
                        LineMark(x: .value("Time", p.time), y: .value("mg", p.milligrams), series: .value("Part", "Past"))
                            .foregroundStyle(CategoryGradient.horizontal(CategoryGradient.nutrition))
                            .lineStyle(StrokeStyle(lineWidth: 2, lineCap: .round))
                            .interpolationMethod(.monotone)
                    }
                    ForEach(future) { p in
                        LineMark(x: .value("Time", p.time), y: .value("mg", p.milligrams), series: .value("Part", "Projection"))
                            .foregroundStyle(Palette.textTertiary)
                            .lineStyle(StrokeStyle(lineWidth: 1.6, dash: [3, 3]))
                            .interpolationMethod(.monotone)
                    }
                    if now >= start && now <= end {
                        PointMark(x: .value("Now", now), y: .value("mg", level))
                            .foregroundStyle(CategoryGradient.nutrition[2])
                            .symbolSize(70)
                    }
                }
                .chartYScale(domain: 0...top)
                .chartYAxis(.hidden)
                .chartXScale(domain: start...end)
                .chartXAxis {
                    AxisMarks(values: .stride(by: .hour, count: 6)) { _ in
                        AxisValueLabel(format: .dateTime.hour(.twoDigits(amPM: .omitted)).minute())
                    }
                }
                .frame(height: 100)
                .accessibilityLabel(tr("Estimated caffeine in your body today. Dashed part is a projection."))

                Text(summary(level: level, clearBy: clearBy))
                    .font(.footnote).foregroundStyle(.wText2)
                    .fixedSize(horizontal: false, vertical: true)
                if let clearBy, clearBy > now.addingTimeInterval(600) {
                    Button {
                        Task {
                            if onLockScreen { await LiveActivities.stop(.caffeine); onLockScreen = false }
                            else { onLockScreen = await LiveActivities.startCaffeine(level: level, clearBy: clearBy, threshold: threshold) }
                        }
                    } label: {
                        Label(tr(onLockScreen ? "Remove from Lock Screen" : "Count down on Lock Screen"),
                              systemImage: onLockScreen ? "xmark" : "lock.iphone")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.wSecondary)
                }
            }
        }
    }

    private func summary(level: Double, clearBy: Date?) -> String {
        let t = Int(threshold)
        if level < 1 { return tr("No caffeine logged in the last day. The dashed line is the %lld mg sleep-safe level.", t) }
        if clearBy == now { return tr("Below %lld mg, the dashed line. You're clear for sleep.", t) }
        guard let clearBy else { return tr("Stays above %lld mg for more than a day.", t) }
        return tr("Below %lld mg, the dashed line, from about %@.", t, clearBy.wTime)
    }
}

// MARK: - Pieces

struct Drops: View {
    let filled: Int
    var body: some View {
        HStack(spacing: 4) {
            ForEach(0..<10, id: \.self) { i in
                Capsule()
                    .fill(i < filled ? AnyShapeStyle(CategoryGradient.horizontal(CategoryGradient.water)) : AnyShapeStyle(Palette.track))
                    .frame(width: 14, height: 6)
            }
        }
        .accessibilityHidden(true)
    }
}

private struct MealRow: View {
    let entry: IntakeEntry

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: Spacing.s) {
            Text(entry.date.wTime)
                .font(.footnote).monospacedDigit().foregroundStyle(.wText2)
                .frame(width: 64, alignment: .leading)
            VStack(alignment: .leading, spacing: 2) {
                Text(tr(entry.label)).font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                Text(tr(detail)).font(.caption).foregroundStyle(.wText2)
            }
            Spacer()
            if entry.kind == .meal {
                Text(Fmt.kcal(entry.amount)).font(.subheadline.weight(.bold)).monospacedDigit().foregroundStyle(.wText)
            }
        }
        .padding(.vertical, 10)
        .accessibilityElement(children: .combine)
    }

    private var detail: String {
        switch entry.kind {
        case .caffeine: return tr("%lld mg caffeine", Int(entry.amount))
        case .water: return tr("%lld ml water", Int(entry.amount))
        case .meal:
            let parts = [entry.protein.map { tr("%lld g protein", Int($0)) }, entry.carbs.map { tr("%lld g carbs", Int($0)) }, entry.fat.map { tr("%lld g fat", Int($0)) }]
                .compactMap { $0 }
            return parts.isEmpty ? tr("kcal") : parts.joined(separator: " · ")
        }
    }
}

/// Manual meal entry. Photo logging comes later.
struct MealSheet: View {
    let onSave: (String, Double, Double?, Double?, Double?, Date) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var kcal: Double?
    @State private var protein: Double?
    @State private var carbs: Double?
    @State private var fat: Double?
    @State private var date = Date.now

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("What did you eat?", text: $name)
                    numberField("Calories", value: $kcal, unit: "kcal")
                }
                Section("Macros (optional)") {
                    numberField("Protein", value: $protein, unit: "g")
                    numberField("Carbs", value: $carbs, unit: "g")
                    numberField("Fat", value: $fat, unit: "g")
                }
                DatePicker("Time", selection: $date, in: ...Date.now.addingTimeInterval(60), displayedComponents: [.date, .hourAndMinute])
            }
            .navigationTitle("Log a meal")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Log") {
                        onSave(name.trimmingCharacters(in: .whitespaces).isEmpty ? "Meal" : name, kcal ?? 0, protein, carbs, fat, date)
                        dismiss()
                    }
                    .bold()
                    .disabled(kcal == nil)
                }
            }
        }
    }

    private func numberField(_ title: String, value: Binding<Double?>, unit: String) -> some View {
        HStack {
            Text(tr(title))
            Spacer()
            TextField("0", value: value, format: .number)
                .keyboardType(.decimalPad)
                .multilineTextAlignment(.trailing)
                .frame(maxWidth: 100)
            Text(tr(unit)).foregroundStyle(.secondary)
        }
    }
}
