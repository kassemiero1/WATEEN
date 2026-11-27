import Charts
import SwiftData
import SwiftUI
import WateenCore

// MARK: - Shared logging actions

struct IntakeLogger {
    let context: ModelContext

    func logCaffeine(_ mg: Double, label: String, at date: Date = .now) {
        context.insert(IntakeEntry(kind: .caffeine, amount: mg, date: date, label: label))
    }

    func logWater(_ ml: Double, at date: Date = .now) {
        context.insert(IntakeEntry(kind: .water, amount: ml, date: date, label: "Water"))
    }
}

// MARK: - Today summary tiles

/// Two compact tiles on Today: caffeine in body and water vs goal, each with one quick-add.
struct IntakeSummary: View {
    let now: Date
    @Environment(\.modelContext) private var context
    @Query(sort: \IntakeEntry.date) private var entries: [IntakeEntry]
    @AppStorage(SettingsKey.waterGoal) private var waterGoal = 2500.0
    @AppStorage(SettingsKey.caffeineHalfLife) private var halfLife = 5.0
    @State private var logged = 0

    var body: some View {
        let recent = entries.filter { $0.date > now.addingTimeInterval(-36 * 3600) }
        let caffeineNow = CaffeineModel(halfLifeHours: halfLife).amount(at: now, doses: recent.caffeineDoses)
        let water = Hydration.total(recent.waterEntries, on: now)

        VStack(alignment: .leading, spacing: Spacing.s) {
            Text("Intake").sectionTitle()
            HStack(spacing: Spacing.s) {
                Card {
                    VStack(alignment: .leading, spacing: Spacing.xs) {
                        Text("Caffeine").capsLabel()
                        HStack(alignment: .lastTextBaseline, spacing: 4) {
                            Text("\(Int(caffeineNow.rounded()))").metric(MetricSize.card).foregroundStyle(.wText)
                            Text("mg").capsLabel()
                        }
                        Text("in body now").font(.footnote).foregroundStyle(.wText2)
                        Button {
                            IntakeLogger(context: context).logCaffeine(95, label: "Coffee")
                            logged += 1
                        } label: {
                            Label("Coffee", systemImage: "plus").frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.wSecondary)
                        .accessibilityLabel("Log a coffee, 95 milligrams")
                    }
                }
                Card {
                    VStack(alignment: .leading, spacing: Spacing.xs) {
                        Text("Water").capsLabel()
                        HStack(alignment: .lastTextBaseline, spacing: 4) {
                            Text(String(format: "%.1f", water / 1000)).metric(MetricSize.card).foregroundStyle(.wText)
                            Text("/ \(String(format: "%.1f", waterGoal / 1000)) L").capsLabel()
                        }
                        Meter(value: water / max(waterGoal, 1), stops: CategoryGradient.water, height: 6)
                            .padding(.vertical, 5)
                        Button {
                            IntakeLogger(context: context).logWater(250)
                            logged += 1
                        } label: {
                            Label("250 ml", systemImage: "plus").frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.wSecondary)
                        .accessibilityLabel("Log 250 millilitres of water")
                    }
                }
            }
        }
        .sensoryFeedback(.success, trigger: logged)
    }
}

// MARK: - Nutrition tab

struct NutritionView: View {
    var body: some View {
        TimelineView(.periodic(from: .now, by: 60)) { context in
            Screen(title: "Nutrition") {
                CaffeineSection(now: context.date)
                WaterSection(now: context.date)
                Text("Meals and macros come later, with photo logging.")
                    .font(.footnote)
                    .foregroundStyle(.wText3)
            }
        }
    }
}

// MARK: Caffeine

private struct CaffeineSection: View {
    let now: Date
    @Environment(\.modelContext) private var context
    @Query(sort: \IntakeEntry.date, order: .reverse) private var entries: [IntakeEntry]
    @AppStorage(SettingsKey.caffeineHalfLife) private var halfLife = 5.0
    @AppStorage(SettingsKey.caffeineSleepThreshold) private var threshold = 50.0
    @Environment(\.colorScheme) private var scheme
    @State private var showCustom = false
    @State private var logged = 0

    var body: some View {
        let model = CaffeineModel(halfLifeHours: halfLife)
        let cal = Calendar.current
        let dayStart = cal.startOfDay(for: now)
        let dayEnd = cal.date(byAdding: .day, value: 1, to: dayStart)!
        let relevant = entries.filter { $0.kind == .caffeine && $0.date > dayStart.addingTimeInterval(-24 * 3600) }
        let doses = relevant.caffeineDoses
        let level = model.amount(at: now, doses: doses)
        let curve = model.curve(from: dayStart, to: dayEnd, step: 900, doses: doses)
        let clearBy = model.timeBelow(threshold, after: now, doses: doses)
        let today = relevant.filter { $0.date >= dayStart }

        VStack(alignment: .leading, spacing: Spacing.m) {
            Card(hero: true, padding: Spacing.l) {
                VStack(alignment: .leading, spacing: Spacing.m) {
                    HStack {
                        Text("Caffeine in body").capsLabel()
                        Spacer()
                        ClaimTag(kind: .estimated)
                    }
                    HStack(alignment: .lastTextBaseline, spacing: Spacing.xs) {
                        Text("\(Int(level.rounded()))").metric(MetricSize.hero).foregroundStyle(.wText)
                        Text("mg").capsLabel()
                    }
                    .accessibilityElement(children: .combine)
                    Text(clearText(level: level, clearBy: clearBy))
                        .font(.subheadline)
                        .foregroundStyle(.wText2)

                    Chart {
                        ForEach(curve) { point in
                            AreaMark(x: .value("Time", point.time), y: .value("mg", point.milligrams))
                                .foregroundStyle(LinearGradient(colors: [CategoryGradient.caffeine[1].opacity(scheme == .dark ? 0.32 : 0.22), CategoryGradient.caffeine[1].opacity(0)], startPoint: .top, endPoint: .bottom))
                                .interpolationMethod(.monotone)
                            LineMark(x: .value("Time", point.time), y: .value("mg", point.milligrams))
                                .foregroundStyle(CategoryGradient.horizontal(CategoryGradient.caffeine))
                                .lineStyle(StrokeStyle(lineWidth: 2, lineCap: .round))
                                .interpolationMethod(.monotone)
                        }
                        RuleMark(y: .value("Sleep-friendly", threshold))
                            .foregroundStyle(Palette.textTertiary)
                            .lineStyle(StrokeStyle(lineWidth: 1.5, dash: [4, 4]))
                            .annotation(position: .top, alignment: .leading) {
                                Text("\(Int(threshold)) mg").font(.caption2).foregroundStyle(.wText3)
                            }
                        RuleMark(x: .value("Now", now))
                            .foregroundStyle(Palette.textSecondary)
                            .lineStyle(StrokeStyle(lineWidth: 2))
                    }
                    .chartYAxis(.hidden)
                    .chartXAxis {
                        AxisMarks(values: .stride(by: .hour, count: 6)) { _ in
                            AxisValueLabel(format: .dateTime.hour())
                        }
                    }
                    .frame(height: 140)
                    .accessibilityLabel("Caffeine curve for today")
                }
            }

            Text("Log a drink").sectionTitle()
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 100), spacing: Spacing.s)], spacing: Spacing.s) {
                ForEach(CaffeinePreset.all) { preset in
                    Button {
                        IntakeLogger(context: context).logCaffeine(preset.milligrams, label: preset.name)
                        logged += 1
                    } label: {
                        VStack(alignment: .leading, spacing: 4) {
                            Image(systemName: preset.symbol).foregroundStyle(.wCaffeine)
                            Text(preset.name).lineLimit(1).minimumScaleFactor(0.8)
                            Text("\(Int(preset.milligrams)) mg").font(.caption).foregroundStyle(.wText2)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .buttonStyle(.wSecondary)
                    .accessibilityLabel("Log \(preset.name), \(Int(preset.milligrams)) milligrams")
                }
            }
            Button { showCustom = true } label: {
                Label("Custom amount or earlier time", systemImage: "slider.horizontal.3")
            }
            .buttonStyle(.wSecondary)

            if !today.isEmpty {
                EntryList(title: "Today's caffeine", entries: today, unit: "mg")
            }
        }
        .sensoryFeedback(.success, trigger: logged)
        .sheet(isPresented: $showCustom) {
            CustomCaffeineSheet { mg, date in
                IntakeLogger(context: context).logCaffeine(mg, label: "Custom", at: date)
                logged += 1
            }
            .presentationDetents([.medium])
        }
    }

    private func clearText(level: Double, clearBy: Date?) -> String {
        if level < threshold, clearBy == now { return "Below the \(Int(threshold)) mg sleep-friendly line." }
        guard let clearBy else { return "Stays above \(Int(threshold)) mg for more than a day." }
        return "Below \(Int(threshold)) mg at \(clearBy.formatted(date: .omitted, time: .shortened))."
    }
}

private struct CustomCaffeineSheet: View {
    let onSave: (Double, Date) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var mg = 80.0
    @State private var date = Date.now

    var body: some View {
        NavigationStack {
            Form {
                Stepper(value: $mg, in: 5...500, step: 5) {
                    LabeledContent("Amount", value: "\(Int(mg)) mg")
                }
                DatePicker("Time", selection: $date, in: ...Date.now.addingTimeInterval(60), displayedComponents: [.date, .hourAndMinute])
            }
            .navigationTitle("Log caffeine")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Log") { onSave(mg, date); dismiss() }.bold()
                }
            }
        }
    }
}

// MARK: Water

private struct WaterSection: View {
    let now: Date
    @Environment(\.modelContext) private var context
    @Query(sort: \IntakeEntry.date, order: .reverse) private var entries: [IntakeEntry]
    @AppStorage(SettingsKey.waterGoal) private var goal = 2500.0
    @State private var logged = 0

    var body: some View {
        let water = entries.filter { $0.kind == .water }
        let week = Hydration.dailyTotals(water.waterEntries, endingOn: now, days: 7)
        let todayTotal = week.last?.milliliters ?? 0
        let dayStart = Calendar.current.startOfDay(for: now)
        let today = water.filter { $0.date >= dayStart }

        VStack(alignment: .leading, spacing: Spacing.m) {
            Text("Water").sectionTitle().padding(.top, Spacing.s)
            Card(padding: Spacing.l) {
                VStack(alignment: .leading, spacing: Spacing.m) {
                    HStack(alignment: .lastTextBaseline, spacing: Spacing.xs) {
                        Text(Hydration.format(todayTotal)).metric(MetricSize.card).foregroundStyle(.wText)
                        Text("of \(Hydration.format(goal))").capsLabel()
                    }
                    Meter(value: todayTotal / max(goal, 1), stops: CategoryGradient.water)

                    // History in neutral grey, today in the data color: the eye lands on now.
                    Chart {
                        ForEach(Array(week.enumerated()), id: \.offset) { index, day in
                            BarMark(x: .value("Day", day.day, unit: .day), y: .value("ml", day.milliliters))
                                .foregroundStyle(index == week.count - 1 ? AnyShapeStyle(CategoryGradient.diagonal(CategoryGradient.water)) : AnyShapeStyle(Palette.textTertiary.opacity(0.45)))
                                .cornerRadius(5)
                        }
                        RuleMark(y: .value("Goal", goal))
                            .foregroundStyle(Palette.textTertiary)
                            .lineStyle(StrokeStyle(lineWidth: 1.5, dash: [4, 4]))
                    }
                    .chartYAxis(.hidden)
                    .chartXAxis {
                        AxisMarks(values: .stride(by: .day)) { _ in
                            AxisValueLabel(format: .dateTime.weekday(.narrow))
                        }
                    }
                    .frame(height: 110)
                    .accessibilityLabel("Water for the last 7 days")

                    HStack(spacing: Spacing.s) {
                        ForEach(Hydration.presets, id: \.self) { ml in
                            Button {
                                IntakeLogger(context: context).logWater(ml)
                                logged += 1
                            } label: {
                                Text("+\(Int(ml))").frame(maxWidth: .infinity)
                            }
                            .buttonStyle(ml == 250 ? AnyButtonStyle(PrimaryButtonStyle()) : AnyButtonStyle(SecondaryButtonStyle()))
                            .accessibilityLabel("Log \(Int(ml)) millilitres")
                        }
                    }
                }
            }
            if !today.isEmpty {
                EntryList(title: "Today's water", entries: today, unit: "ml")
            }
        }
        .sensoryFeedback(.success, trigger: logged)
    }
}

/// Type-erased button style so one button can switch between primary and secondary.
struct AnyButtonStyle: ButtonStyle {
    private let make: (Configuration) -> AnyView
    init<S: ButtonStyle>(_ style: S) { make = { AnyView(style.makeBody(configuration: $0)) } }
    func makeBody(configuration: Configuration) -> some View { make(configuration) }
}

// MARK: Entries

private struct EntryList: View {
    let title: String
    let entries: [IntakeEntry]
    let unit: String
    @Environment(\.modelContext) private var context

    var body: some View {
        VStack(alignment: .leading, spacing: Spacing.xs) {
            Text(title).capsLabel()
            VStack(spacing: 0) {
                ForEach(entries) { entry in
                    HStack {
                        Text(entry.label).foregroundStyle(.wText)
                        Spacer()
                        Text("\(Int(entry.amount)) \(unit)").monospacedDigit().foregroundStyle(.wText)
                        Text(entry.date.formatted(date: .omitted, time: .shortened))
                            .monospacedDigit()
                            .foregroundStyle(.wText3)
                            .frame(minWidth: 70, alignment: .trailing)
                        Button(role: .destructive) {
                            withAnimation { context.delete(entry) }
                        } label: {
                            Image(systemName: "xmark.circle.fill").foregroundStyle(.wText3)
                        }
                        .buttonStyle(.plain)
                        .frame(minWidth: 44, minHeight: 44)
                        .accessibilityLabel("Delete \(entry.label) at \(entry.date.formatted(date: .omitted, time: .shortened))")
                    }
                    .font(.subheadline)
                    if entry.id != entries.last?.id { Divider().overlay(.wSeparator) }
                }
            }
            .padding(.horizontal, Spacing.m)
            .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        }
    }
}
