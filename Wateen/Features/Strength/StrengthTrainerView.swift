import Charts
import SwiftUI
import WateenCore

// MARK: - Strength Trainer (WHOOP-001)
//
// STRENGTH TRAINER with X and ⓘ, tabs PROGRESS | MY WORKOUTS | WATEEN WORKOUTS.
// My Workouts: QUICK START, then your workouts or the "Create your first workout" card
// with GENERATE WITH AI and BUILD MANUALLY. Logging never changes Strain.

struct StrengthTrainerView: View {
    enum Tab: String, CaseIterable { case progress = "Progress", mine = "My workouts", wateen = "Wateen workouts" }

    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var store = StrengthStore.shared
    @State private var tab: Tab = .mine
    @State private var building: StrengthTemplate?
    @State private var running: StrengthSession?
    @State private var generating = false
    @State private var info = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                tabs
                ScrollView {
                    Group {
                        switch tab {
                        case .progress: StrengthProgressTab()
                        case .mine: mine
                        case .wateen: wateen
                        }
                    }
                    .padding(.horizontal, 20).padding(.top, 22).padding(.bottom, 40)
                }
            }
            .whoopPage()
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button { dismiss() } label: { Image(systemName: "xmark").font(.system(size: 17, weight: .semibold)) }
                        .accessibilityLabel(tr("Close"))
                }
                ToolbarItem(placement: .principal) { Text("Strength Trainer").homeCaps(15) }
                ToolbarItem(placement: .topBarTrailing) {
                    Button { info = true } label: { Image(systemName: "info.circle").font(.system(size: 19)) }
                        .accessibilityLabel(tr("About Strength Trainer"))
                }
            }
            .tint(.wText)
            .sheet(item: $building) { t in StrengthBuilderView(template: t) }
            .sheet(isPresented: $generating) { StrengthGenerateSheet { t in DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { building = t } } }
            .sheet(isPresented: $info) { StrengthInfoSheet() }
            .fullScreenCover(item: $running) { s in StrengthSessionView(session: s) }
        }
    }

    private var tabs: some View {
        HStack(spacing: 0) {
            ForEach(Tab.allCases, id: \.self) { t in
                Button { withAnimation(.easeOut(duration: 0.2)) { tab = t } } label: {
                    VStack(spacing: 10) {
                        Text(tr(t.rawValue)).homeCaps(12.5, color: tab == t ? Palette.textPrimary : Palette.textSecondary)
                            .lineLimit(1).minimumScaleFactor(0.8)
                        Rectangle().fill(tab == t ? Color.wText : .clear).frame(height: 2.5)
                    }
                    .frame(maxWidth: .infinity, minHeight: 44)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(tab == t ? .isSelected : [])
            }
        }
        .padding(.horizontal, 14)
    }

    private var mine: some View {
        VStack(alignment: .leading, spacing: 0) {
            whitePill("Quick start") { running = StrengthSession(name: tr("Workout"), start: .now, exercises: []) }
            Rectangle().fill(.wSeparator).frame(height: 1).padding(.horizontal, 24).padding(.top, 30)
            Text("My Workouts").font(.system(size: 28, weight: .semibold)).foregroundStyle(.wText).padding(.top, 28)

            if store.templates.isEmpty {
                VStack(spacing: 14) {
                    Image(systemName: "dumbbell.fill").font(.system(size: 54)).foregroundStyle(Color(hex: 0x8C9BFF), Color(hex: 0x3A3F4A))
                        .symbolRenderingMode(.palette).rotationEffect(.degrees(-20)).padding(.top, 34).accessibilityHidden(true)
                    Text("Create your first workout").font(.system(size: 22, weight: .semibold)).foregroundStyle(.wText).padding(.top, 18)
                    Text("Build a workout in seconds with your AI. Type what you want to train and Wateen does the rest.")
                        .font(.system(size: 16)).foregroundStyle(.wText2).multilineTextAlignment(.center)
                    whitePill("Generate with AI") { generating = true }.padding(.horizontal, 22).padding(.top, 10).padding(.bottom, 28)
                }
                .frame(maxWidth: .infinity)
                .padding(.horizontal, 16)
                .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(.white.opacity(0.18), lineWidth: 1.5))
                .padding(.top, 18)
            } else {
                VStack(spacing: 12) {
                    ForEach(store.templates) { t in
                        StrengthTemplateCard(template: t, start: { running = session(from: t) }, edit: { building = t })
                            .contextMenu { Button(tr("Delete"), systemImage: "trash", role: .destructive) { store.delete(t) } }
                    }
                }
                .padding(.top, 18)
                whitePill("Generate with AI") { generating = true }.padding(.top, 18)
            }
            darkPill("Build manually") { building = StrengthTemplate(name: "", exercises: []) }.padding(.top, 14)
        }
    }

    private var wateen: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Ready-made plans. Start one as it is, or save a copy to My Workouts and change it.")
                .font(.system(size: 15)).foregroundStyle(.wText2).padding(.bottom, 6)
            ForEach(StrengthLibrary.workouts) { t in
                StrengthTemplateCard(template: t, start: { running = session(from: t) }, edit: {
                    var copy = t; copy.id = UUID(); copy.name = tr(t.name); building = copy
                }, editTitle: "Save a copy")
            }
        }
    }

    /// A session from a plan, with last time's weights filled in.
    private func session(from t: StrengthTemplate) -> StrengthSession {
        StrengthSession(name: tr(t.name), start: .now, exercises: t.exercises.map { e in
            guard let last = store.last(e.name) else { return StrengthExercise(name: e.name, sets: e.sets.map { StrengthSet(kg: $0.kg, reps: $0.reps) }) }
            return StrengthExercise(name: e.name, sets: e.sets.indices.map { i in
                StrengthSet(kg: e.sets[i].kg ?? last[safe: i]?.kg ?? last.last?.kg, reps: e.sets[i].reps ?? last[safe: i]?.reps)
            })
        })
    }
}

extension Array {
    subscript(safe i: Int) -> Element? { indices.contains(i) ? self[i] : nil }
}

func whitePill(_ title: String, action: @escaping () -> Void) -> some View {
    Button(action: action) {
        Text(tr(title)).homeCaps(14, color: .black)
            .frame(maxWidth: .infinity, minHeight: 56)
            .background(.white, in: Capsule())
    }
    .buttonStyle(.plain)
}

func darkPill(_ title: String, action: @escaping () -> Void) -> some View {
    Button(action: action) {
        Text(tr(title)).homeCaps(14)
            .frame(maxWidth: .infinity, minHeight: 56)
            .background(Color(light: 0xE4E6E9, dark: 0x2B2F34), in: Capsule())
    }
    .buttonStyle(.plain)
}

struct StrengthTemplateCard: View {
    let template: StrengthTemplate
    let start: () -> Void
    let edit: () -> Void
    var editTitle = "Edit"

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(template.name.isEmpty ? tr("Workout") : tr(template.name)).font(.system(size: 19, weight: .semibold)).foregroundStyle(.wText)
            Text(template.exercises.map { tr($0.name) }.joined(separator: " · "))
                .font(.system(size: 14)).foregroundStyle(.wText2).lineLimit(2)
            Text(tr("%lld exercises · %lld sets", template.exercises.count, template.exercises.reduce(0) { $0 + $1.sets.count }))
                .homeCaps(11, color: Palette.textSecondary)
            HStack(spacing: 10) {
                Button(action: start) {
                    Text("Start").homeCaps(12, color: .black).frame(maxWidth: .infinity, minHeight: 40).background(.white, in: Capsule())
                }
                Button(action: edit) {
                    Text(tr(editTitle)).homeCaps(12).frame(maxWidth: .infinity, minHeight: 40)
                        .background(Color(light: 0xE4E6E9, dark: 0x343940), in: Capsule())
                }
            }
            .buttonStyle(.plain)
        }
        .padding(18)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}

// MARK: - Progress

struct StrengthProgressTab: View {
    @ObservedObject private var store = StrengthStore.shared

    var body: some View {
        let cal = Fmt.calendar
        let weekStart = cal.dateInterval(of: .weekOfYear, for: .now)?.start ?? cal.startOfDay(for: .now)
        let week = store.sessions.filter { $0.start >= weekStart }
        let weeks = store.weeklyVolume()
        let records = store.records().values.sorted { $0.date > $1.date }
        VStack(alignment: .leading, spacing: 26) {
            HStack(spacing: 10) {
                tile(tr("%lld", week.count), "Workouts this week")
                tile(Fmt.number(week.reduce(0) { $0 + $1.volume }), "kg lifted this week")
                tile(Fmt.clock(minutes: week.reduce(0) { $0 + $1.minutes }), "Time this week")
            }

            VStack(alignment: .leading, spacing: 14) {
                Text("Weekly volume").homeCaps(13, color: Palette.textSecondary).accessibilityAddTraits(.isHeader)
                if weeks.allSatisfy({ $0.kg == 0 }) {
                    Text("Finish a workout with weights and reps to see your weekly volume (weight × reps).")
                        .font(.system(size: 15)).foregroundStyle(.wText2)
                } else {
                    Chart(weeks, id: \.week) { w in
                        BarMark(x: .value("Week", w.week, unit: .weekOfYear), y: .value("kg", w.kg), width: .ratio(0.55))
                            .foregroundStyle(Palette.activity).cornerRadius(3)
                    }
                    .chartXAxis { AxisMarks(values: .stride(by: .weekOfYear, count: 2)) { _ in AxisValueLabel(format: .dateTime.day().month(.abbreviated)) } }
                    .frame(height: 170)
                    .accessibilityLabel(tr("Weekly volume"))
                }
            }
            .padding(18)
            .background(WCardFill(), in: RoundedRectangle(cornerRadius: 18, style: .continuous))

            VStack(alignment: .leading, spacing: 12) {
                Text("Personal records").homeCaps(13, color: Palette.textSecondary).accessibilityAddTraits(.isHeader)
                if records.isEmpty {
                    Text("Your heaviest set of each exercise shows here.").font(.system(size: 15)).foregroundStyle(.wText2)
                }
                ForEach(records, id: \.exercise) { r in
                    HStack {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(tr(r.exercise)).font(.system(size: 16, weight: .medium)).foregroundStyle(.wText)
                            Text(Fmt.date(r.date)).font(.system(size: 13)).foregroundStyle(.wText2)
                        }
                        Spacer()
                        Text(tr("%@ kg × %lld", Fmt.decimal(r.kg), r.reps)).font(.system(size: 16, weight: .semibold)).monospacedDigit().foregroundStyle(.wText)
                    }
                    .accessibilityElement(children: .combine)
                }
            }

            VStack(alignment: .leading, spacing: 12) {
                Text("Recent workouts").homeCaps(13, color: Palette.textSecondary).accessibilityAddTraits(.isHeader)
                if store.sessions.isEmpty {
                    Text("Workouts you finish show here. They count towards Strength activity time; Strain stays based on your heart rate.")
                        .font(.system(size: 15)).foregroundStyle(.wText2)
                }
                ForEach(store.sessions.suffix(12).reversed()) { s in
                    HStack {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(s.name).font(.system(size: 16, weight: .medium)).foregroundStyle(.wText)
                            Text(Fmt.date(s.start) + " · " + Fmt.clock(minutes: s.minutes)).font(.system(size: 13)).foregroundStyle(.wText2)
                        }
                        Spacer()
                        Text(tr("%@ kg", Fmt.number(s.volume))).font(.system(size: 15, weight: .semibold)).monospacedDigit().foregroundStyle(.wText)
                    }
                    .padding(14)
                    .background(WCardFill(), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .contextMenu { Button(tr("Delete"), systemImage: "trash", role: .destructive) { store.delete(s) } }
                    .accessibilityElement(children: .combine)
                }
            }
        }
    }

    private func tile(_ value: String, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(value.displayDigits).font(.system(size: 22, weight: .bold)).monospacedDigit().foregroundStyle(.wText)
                .lineLimit(1).minimumScaleFactor(0.6)
            Text(tr(label)).font(.system(size: 12)).foregroundStyle(.wText2).fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Info

struct StrengthInfoSheet: View {
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text("Log your sets as you lift: weight, reps and a rest timer between sets. Wateen fills in last time's weights so you can see if you're getting stronger.")
                    Text("Progress shows your weekly volume (weight × reps added up) and the heaviest set of each exercise.")
                    Text("A finished workout is saved as a Weightlifting activity, so it counts towards Strength activity time. It doesn't change Strain: Strain stays based on your heart rate from the band.")
                    Text("Generate with AI uses the AI you connected in Settings. Only your request is sent, nothing else.")
                }
                .font(.system(size: 16)).foregroundStyle(.wText)
                .padding(20)
            }
            .whoopPage()
            .navigationTitle(tr("Strength Trainer"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button(tr("Done")) { dismiss() } } }
        }
        .presentationDetents([.medium, .large])
    }
}

// MARK: - Generate with AI

struct StrengthGenerateSheet: View {
    let onDone: (StrengthTemplate) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var request = ""
    @State private var thinking = false
    @State private var note: String?

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 16) {
                Text("What do you want to train?").font(.system(size: 22, weight: .semibold)).foregroundStyle(.wText)
                TextField(tr("e.g. 45 minutes, chest and triceps, dumbbells only"), text: $request, axis: .vertical)
                    .lineLimit(2...5).padding(14)
                    .background(WCardFill(), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                if let note { Text(note).font(.footnote).foregroundStyle(.wText2) }
                whitePill(thinking ? "Building…" : "Generate with AI") { Task { await run() } }
                    .disabled(thinking || request.trimmingCharacters(in: .whitespaces).isEmpty)
                    .opacity(request.trimmingCharacters(in: .whitespaces).isEmpty ? 0.5 : 1)
                Text("Uses the AI you connected in Settings. You can change everything before saving.")
                    .font(.footnote).foregroundStyle(.wText2)
                Spacer()
            }
            .padding(20)
            .whoopPage()
            .navigationTitle(tr("Generate with AI"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(tr("Cancel")) { dismiss() } } }
        }
        .presentationDetents([.medium, .large])
    }

    private func run() async {
        guard let client = AIStore.client else { note = tr("Connect your AI in Settings to generate workouts."); return }
        thinking = true; defer { thinking = false }
        do {
            let reply = try await client.complete(system: StrengthLibrary.aiInstructions(), messages: [AIMessage(role: .user, text: request)], maxTokens: 1200, effort: "low")
            guard let t = StrengthLibrary.parse(reply) else { note = tr("The AI's answer couldn't be read. Try again."); return }
            dismiss()
            onDone(t)
        } catch {
            note = aiErrorText(error)
        }
    }
}

// MARK: - Build a workout

struct StrengthBuilderView: View {
    @Environment(\.dismiss) private var dismiss
    @State var template: StrengthTemplate
    @State private var picking = false

    var body: some View {
        NavigationStack {
            List {
                Section {
                    TextField(tr("Workout name"), text: $template.name)
                }
                ForEach($template.exercises) { $e in
                    Section {
                        ForEach($e.sets) { $set in
                            SetEditRow(index: (e.sets.firstIndex { $0.id == set.id } ?? 0) + 1, set: $set, showDone: false)
                        }
                        .onDelete { e.sets.remove(atOffsets: $0) }
                        Button { e.sets.append(StrengthSet(kg: e.sets.last?.kg, reps: e.sets.last?.reps)) } label: {
                            Label(tr("Add set"), systemImage: "plus")
                        }
                    } header: {
                        HStack {
                            Text(tr(e.name))
                            Spacer()
                            Button(role: .destructive) { template.exercises.removeAll { $0.id == e.id } } label: { Image(systemName: "trash") }
                                .accessibilityLabel(tr("Remove %@", tr(e.name)))
                        }
                    }
                }
                Section {
                    Button { picking = true } label: { Label(tr("Add exercise"), systemImage: "plus.circle") }
                }
            }
            .scrollContentBackground(.hidden)
            .whoopPage()
            .navigationTitle(tr(template.name.isEmpty ? "New workout" : template.name))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(tr("Cancel")) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(tr("Save")) {
                        if template.name.trimmingCharacters(in: .whitespaces).isEmpty { template.name = tr("Workout") }
                        StrengthStore.shared.save(template)
                        dismiss()
                    }
                    .disabled(template.exercises.isEmpty)
                }
            }
            .sheet(isPresented: $picking) { ExercisePicker { template.exercises.append(.plain($0)) } }
        }
    }
}

/// Weight and reps for one set; with a check button during a session.
struct SetEditRow: View {
    let index: Int
    @Binding var set: StrengthSet
    var showDone = true
    var onDone: () -> Void = {}

    private static let kgFormat = FloatingPointFormatStyle<Double>.number.locale(Locale(identifier: "en_US")).precision(.fractionLength(0...2))
    private static let repFormat = IntegerFormatStyle<Int>.number.locale(Locale(identifier: "en_US"))

    var body: some View {
        HStack(spacing: 12) {
            Text(tr("Set %lld", index)).font(.system(size: 15)).foregroundStyle(.wText2).frame(width: 58, alignment: .leading)
            field(TextField(tr("kg"), value: $set.kg, format: Self.kgFormat).keyboardType(.decimalPad), unit: "kg")
            field(TextField(tr("reps"), value: $set.reps, format: Self.repFormat).keyboardType(.numberPad), unit: "reps")
            if showDone {
                Button {
                    set.done.toggle()
                    if set.done { UINotificationFeedbackGenerator().notificationOccurred(.success); onDone() }
                } label: {
                    Image(systemName: "checkmark").font(.system(size: 15, weight: .bold))
                        .foregroundStyle(set.done ? .black : Palette.textPrimary)
                        .frame(width: 44, height: 44)
                        .background(set.done ? AnyShapeStyle(Palette.recoveryHigh) : AnyShapeStyle(Color.wRaised), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                }
                .buttonStyle(.plain)
                .accessibilityLabel(tr("Set %lld done", index))
                .accessibilityAddTraits(set.done ? .isSelected : [])
            }
        }
    }

    private func field<F: View>(_ f: F, unit: String) -> some View {
        HStack(spacing: 4) {
            f.font(.system(size: 17, weight: .semibold)).monospacedDigit().multilineTextAlignment(.trailing)
            Text(tr(unit)).font(.system(size: 13)).foregroundStyle(.wText2)
        }
        .padding(.horizontal, 10).frame(minHeight: 44)
        .background(Color.wRaised.opacity(0.6), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
    }
}

struct ExercisePicker: View {
    let pick: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var query = ""

    var body: some View {
        NavigationStack {
            List {
                let q = query.trimmingCharacters(in: .whitespaces)
                if !q.isEmpty, !StrengthLibrary.all.contains(where: { $0.localizedCaseInsensitiveCompare(q) == .orderedSame }) {
                    Button { pick(q); dismiss() } label: { Label(tr("Add “%@”", q), systemImage: "plus") }
                }
                ForEach(StrengthLibrary.groups) { g in
                    let list = g.exercises.filter { q.isEmpty || $0.localizedCaseInsensitiveContains(q) || tr($0).localizedCaseInsensitiveContains(q) }
                    if !list.isEmpty {
                        Section(tr(g.id)) {
                            ForEach(list, id: \.self) { name in
                                Button { pick(name); dismiss() } label: { Text(tr(name)).foregroundStyle(.wText) }
                            }
                        }
                    }
                }
            }
            .searchable(text: $query, prompt: tr("Search or type a new exercise"))
            .navigationTitle(tr("Add exercise"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(tr("Cancel")) { dismiss() } } }
        }
    }
}
