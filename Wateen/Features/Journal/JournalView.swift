import SwiftUI
import WateenCore

/// The daily journal: a week strip, AI quick log, yes/no cards with follow-ups, and notes.
struct JournalView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var store = JournalStore.shared
    @AppStorage(SettingsKey.sex) private var sex: Sex = .unset
    @State private var date = Fmt.calendar.startOfDay(for: .now)
    @State private var day = JournalDay(day: .now)
    @State private var quick = ""
    @State private var thinking = false
    @State private var aiNote: String?
    @State private var editing = false
    @State private var saved = false

    var body: some View { bodyCore.featureIntro(.jr) }

    @ViewBuilder private var bodyCore: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: Spacing.l) {
                    WeekStrip(selected: $date, filled: { !store.day($0).answers.isEmpty })

                    Text(tr("How was %@?", Fmt.calendar.isDateInToday(date) ? tr("today") : Fmt.date(date)))
                        .font(.title2.bold()).foregroundStyle(.wText)

                    quickLog

                    ForEach(store.active.filter { !$0.womenOnly || sex == .woman }) { h in
                        HabitCard(habit: h, answer: Binding(
                            get: { day.answers[h.id] },
                            set: { day.answers[h.id] = $0 }), date: date)
                    }

                    Button { editing = true } label: {
                        Label(tr("Choose habits"), systemImage: "slider.horizontal.3")
                    }
                    .buttonStyle(SecondaryButtonStyle())

                    VStack(alignment: .leading, spacing: Spacing.xs) {
                        Text("Notes").sectionTitle()
                        TextField(tr("Anything else about today?"), text: $day.notes, axis: .vertical)
                            .lineLimit(3...8)
                            .padding(Spacing.s)
                            .background(.wSurface, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }

                    Text("After about 2 weeks of answers, Lab > Patterns shows which habits go with better or worse nights for you.")
                        .font(.caption).foregroundStyle(.wText2)
                }
                .padding(Spacing.gutter)
            }
            .background(.wBackground)
            .navigationTitle(tr("Journal"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(tr("Cancel")) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(tr("Save")) {
                        store.save(day)
                        UINotificationFeedbackGenerator().notificationOccurred(.success)
                        withAnimation(.spring(response: 0.4)) { saved = true }
                        Task { try? await Task.sleep(nanoseconds: 1_100_000_000); dismiss() }
                    }
                    .fontWeight(.semibold)
                }
                ToolbarItem(placement: .topBarTrailing) { InfoButton(id: .journal) }
            }
            .overlay {
                if saved {
                    VStack(spacing: Spacing.s) {
                        Image(systemName: "checkmark.circle.fill").font(.system(size: 64)).foregroundStyle(Palette.recovery)
                        Text("Saved").font(.title2.bold())
                        if store.streak > 1 { Text(tr("%lld days in a row", store.streak)).foregroundStyle(.wText2) }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(.ultraThinMaterial)
                    .transition(.opacity)
                }
            }
            .sheet(isPresented: $editing) { HabitPicker() }
            .onAppear { day = store.day(date) }
            .onChange(of: date) { _, d in day = store.day(d) }
        }
    }

    private var quickLog: some View {
        AICard(title: "Quick log with AI") {
            VStack(alignment: .leading, spacing: Spacing.xs) {
                Text("Describe your day in a sentence, in English or Arabic. Wateen fills in the answers for you to check.")
                    .font(.footnote).foregroundStyle(.wText2)
                TextField(tr("e.g. two coffees, dinner at 11, phone in bed"), text: $quick, axis: .vertical)
                    .lineLimit(1...4)
                    .padding(Spacing.s)
                    .background(.wRaised, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                HStack {
                    Button {
                        Task { await runAI() }
                    } label: {
                        if thinking { WateenSpinner(size: 18) } else { Text("Fill in") }
                    }
                    .buttonStyle(SecondaryButtonStyle())
                    .disabled(quick.trimmingCharacters(in: .whitespaces).isEmpty || thinking)
                    if let aiNote { Text(aiNote).font(.caption).foregroundStyle(.wText2) }
                }
            }
        }
    }

    private func runAI() async {
        guard let client = AIStore.client else { aiNote = tr("Connect your AI in Settings to use quick log."); return }
        thinking = true; defer { thinking = false }
        do {
            let reply = try await client.complete(system: store.aiInstructions(), messages: [AIMessage(role: .user, text: quick)], maxTokens: 800, effort: "low")
            let n = JournalStore.apply(reply: reply, to: &day)
            aiNote = n == 0 ? tr("Nothing matched your habits.") : tr("Filled in %lld answers. Check them below.", n)
            if n > 0 { quick = "" }
        } catch {
            aiNote = aiErrorText(error)
        }
    }
}

/// Seven days ending today; tap to answer for an earlier day.
struct WeekStrip: View {
    @Binding var selected: Date
    let filled: (Date) -> Bool

    var body: some View {
        let cal = Fmt.calendar
        let today = cal.startOfDay(for: .now)
        HStack(spacing: 6) {
            ForEach((0..<7).reversed(), id: \.self) { i in
                let d = cal.date(byAdding: .day, value: -i, to: today)!
                let on = cal.isDate(d, inSameDayAs: selected)
                Button { selected = d } label: {
                    VStack(spacing: 4) {
                        Text(Fmt.format(d, .dateTime.weekday(.narrow))).font(.caption2).foregroundStyle(.wText2)
                        Text(Fmt.format(d, .dateTime.day())).font(.subheadline.weight(.semibold))
                            .foregroundStyle(on ? Palette.onInk : Palette.textPrimary)
                            .frame(width: 34, height: 34)
                            .background(on ? AnyShapeStyle(Palette.ink) : AnyShapeStyle(.clear), in: Circle())
                        Circle().fill(filled(d) ? Palette.ai : .clear).frame(width: 5, height: 5)
                    }
                    .frame(maxWidth: .infinity, minHeight: 44)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Fmt.date(d))
                .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
    }
}

struct HabitCard: View {
    let habit: Habit
    @Binding var answer: JournalDay.Answer?
    let date: Date

    var body: some View {
        VStack(alignment: .leading, spacing: Spacing.s) {
            HStack(alignment: .center, spacing: Spacing.s) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(tr(habit.title)).font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                    Text(tr(habit.question)).font(.caption).foregroundStyle(.wText2)
                }
                Spacer()
                choice(false, "xmark")
                choice(true, "checkmark")
            }
            if answer?.yes == true {
                switch habit.followUp {
                case .none: EmptyView()
                case .time:
                    TimeField(title: "What time?", minutes: Binding(
                        get: {
                            guard let t = answer?.time else { return 21 * 60 }
                            let c = Fmt.calendar.dateComponents([.hour, .minute], from: t)
                            return (c.hour ?? 0) * 60 + (c.minute ?? 0)
                        },
                        set: { m in answer?.time = Fmt.calendar.date(bySettingHour: m / 60, minute: m % 60, second: 0, of: date) }))
                case .count:
                    Stepper(value: Binding(get: { answer?.count ?? 1 }, set: { answer?.count = $0 }), in: 1...20) {
                        Text(tr("How many: %lld", answer?.count ?? 1)).font(.footnote)
                    }
                }
            }
        }
        .padding(Spacing.m)
        .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
    }

    private func choice(_ yes: Bool, _ symbol: String) -> some View {
        let on = answer?.yes == yes
        return Button {
            UISelectionFeedbackGenerator().selectionChanged()
            answer = on ? nil : JournalDay.Answer(yes: yes, time: answer?.time, count: answer?.count)
        } label: {
            Image(systemName: symbol)
                .font(.body.weight(.bold))
                .foregroundStyle(on ? Palette.onInk : Palette.textSecondary)
                .frame(width: 44, height: 44)
                .background(on ? AnyShapeStyle(yes ? Palette.recovery : Palette.textSecondary) : AnyShapeStyle(Palette.raised), in: Circle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(tr(yes ? "Yes" : "No"))
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// Choose which habits to answer, or add your own.
struct HabitPicker: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var store = JournalStore.shared
    @AppStorage(SettingsKey.sex) private var sex: Sex = .unset
    @State private var query = ""
    @State private var newHabit = ""

    var body: some View {
        NavigationStack {
            List {
                Section {
                    HStack {
                        TextField(tr("Add your own habit"), text: $newHabit)
                        Button(tr("Add")) { store.addCustom(newHabit); newHabit = "" }
                            .disabled(newHabit.trimmingCharacters(in: .whitespaces).isEmpty)
                    }
                }
                ForEach(Habit.Group.allCases, id: \.self) { g in
                    let items = store.allHabits.filter { $0.group == g && (!$0.womenOnly || sex == .woman) && matches($0) }
                    if !items.isEmpty {
                        Section(tr(g.rawValue)) {
                            ForEach(items) { h in
                                Button {
                                    if let i = store.selected.firstIndex(of: h.id) { store.selected.remove(at: i) } else { store.selected.append(h.id) }
                                } label: {
                                    HStack {
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(tr(h.title)).foregroundStyle(.wText)
                                            Text(tr(h.question)).font(.caption).foregroundStyle(.wText2)
                                        }
                                        Spacer()
                                        Image(systemName: store.selected.contains(h.id) ? "checkmark.circle.fill" : "circle")
                                            .foregroundStyle(store.selected.contains(h.id) ? Palette.ai : Palette.textTertiary)
                                    }
                                }
                                .accessibilityAddTraits(store.selected.contains(h.id) ? .isSelected : [])
                            }
                        }
                    }
                }
            }
            .searchable(text: $query, prompt: tr("Search habits"))
            .navigationTitle(tr("Choose habits"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button(tr("Done")) { dismiss() } } }
        }
    }

    private func matches(_ h: Habit) -> Bool {
        let q = query.lowercased()
        return q.isEmpty || tr(h.title).lowercased().contains(q) || h.title.lowercased().contains(q)
    }
}
