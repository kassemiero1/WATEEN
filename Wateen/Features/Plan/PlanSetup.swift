import SwiftUI
import WateenCore

// MARK: Choosing

struct PlanChoices: View {
    let pick: (PlanKind) -> Void
    @ObservedObject private var model = HealthspanModel.shared
    @AppStorage(HiddenMetrics.ageKey) private var hideAge = false
    @AppStorage(AgeReveal.key) private var revealed = false

    /// The habits adding the most years; only once Wateen Age has been opened.
    static func younger(_ age: WateenAgeResult?) -> [(metric: PlanMetric, years: Double)] {
        WeekPlan.younger(Dictionary((age?.contributions ?? []).map { ($0.input, $0.years) }, uniquingKeysWith: { a, _ in a }))
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(tr("One plan at a time, for 7 days.")).font(.w(15)).foregroundStyle(.wText2).frame(maxWidth: .infinity).multilineTextAlignment(.center)
                let top = Self.younger(model.age)
                if let age = model.age, !top.isEmpty, !hideAge, revealed {
                    Button { pick(.youngerAge) } label: { best(age, top) }.buttonStyle(.plain).padding(.top, 18)
                }
                Text(tr("All plans")).font(.w(21, .medium)).foregroundStyle(.wText).accessibilityAddTraits(.isHeader).padding(.top, 26)
                ForEach([PlanKind.steadySleep, .stronger, .fitterHeart, .moveMore, .own], id: \.self) { k in
                    Button { pick(k) } label: { row(k) }.buttonStyle(.plain).padding(.top, 10)
                }
            }
            .padding(.horizontal, 16).padding(.top, 6).padding(.bottom, 40)
        }
    }

    private func best(_ age: WateenAgeResult, _ top: [(metric: PlanMetric, years: Double)]) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(tr("Best for you now")).homeCaps(10.5, color: PlanLook.green)
                .padding(.horizontal, 8).padding(.vertical, 5).background(PlanLook.green.opacity(0.14), in: RoundedRectangle(cornerRadius: 7, style: .continuous))
            HStack(alignment: .top, spacing: 12) {
                VStack(alignment: .leading, spacing: 6) {
                    Text(tr(PlanKind.youngerAge.title)).font(.w(23, .semibold)).foregroundStyle(.wText)
                    Text(tr(PlanKind.youngerAge.line)).font(.w(15)).foregroundStyle(.wBody)
                }
                .fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 0)
                AgeOrb(size: 74, look: OrbLook.of(gap: age.gap), pace: age.pace ?? 1).accessibilityHidden(true)
            }
            .padding(.top, 12)
            VStack(spacing: 9) {
                ForEach(top.indices, id: \.self) { i in
                    let t = top[i]
                    HStack(alignment: .firstTextBaseline, spacing: 5) {
                        Text(tr(t.metric.title)).font(.w(15.5)).foregroundStyle(.wText)
                        Spacer(minLength: 8)
                        Text(Fmt.signed(t.years)).font(.wNum(17, .bold)).monospacedDigit().foregroundStyle(PlanLook.orange)
                        Text(tr("years")).font(.w(13)).foregroundStyle(.wText2)
                    }
                    .accessibilityElement(children: .combine)
                }
            }
            .padding(.top, 14)
        }
        .padding(18)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LinearGradient(colors: [Color(light: 0xD5F2E3, dark: 0x16483A), Color(light: 0xFFFFFF, dark: 0x1E2B2C)], startPoint: .topLeading, endPoint: .bottomTrailing),
                    in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        .contentShape(Rectangle())
    }

    private func row(_ k: PlanKind) -> some View {
        HStack(spacing: 13) {
            Image(systemName: k.symbol).font(.w(19, .medium)).foregroundStyle(k.tint).frame(width: 44, height: 44)
                .background(k.tint.opacity(0.18), in: RoundedRectangle(cornerRadius: 12, style: .continuous)).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 1) {
                Text(tr(k == .own ? "Make your own" : k.title)).font(.w(16.5, .semibold)).foregroundStyle(.wText)
                Text(tr(k.line)).font(.w(14)).foregroundStyle(.wText2)
            }
            .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 4)
            Image(systemName: "chevron.forward").font(.w(14, .medium)).foregroundStyle(.wText2)
        }
        .newCard(14).contentShape(Rectangle())
    }
}

// MARK: Setting it up

struct PlanSetupView: View {
    let kind: PlanKind
    /// The running plan's goals, when changing it.
    var goals: [PlanGoal]?
    let done: ([PlanGoal]) -> Void
    @ObservedObject private var store = PlanStore.shared
    @AppStorage(TodaySection.journalKey) private var journalOff = false
    /// Nil until changed: then the plan's own first numbers stand.
    @State private var changed: [PlanGoal]?
    @State private var editGoals = false
    @State private var editHabits = false
    @State private var editActivities = false
    @State private var pickingActivity = false
    @State private var activity: String?

    private var list: [PlanGoal] {
        changed ?? goals ?? WeekPlan.goals(kind, before: store.before ?? [:], levels: PlanStore.levels, younger: PlanChoices.younger(HealthspanModel.shared.age).map { $0.metric })
            .filter { !journalOff || $0.kind != .habit }
    }
    private func change(_ edit: (inout [PlanGoal]) -> Void) {
        var l = list; edit(&l)
        withAnimation(.snappy) { changed = l }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(tr(kind.title)).font(.w(28, .semibold)).foregroundStyle(.wText).accessibilityAddTraits(.isHeader).padding(.top, 12)
                Text(tr(kind.detail)).font(.w(16)).foregroundStyle(.wBody).fixedSize(horizontal: false, vertical: true).padding(.top, 8)
                if goals == nil && store.before == nil {
                    ProgressView().frame(maxWidth: .infinity, minHeight: 200)
                } else {
                    section("Goals", $editGoals, .metric, metrics)
                    if !journalOff { section("Habits", $editHabits, .habit, habits, note: "Answered in your morning journal.") }
                    section("Activities", $editActivities, .activity, activities)
                }
            }
            .padding(.horizontal, 16).padding(.bottom, 24)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .principal) { Text(tr(goals == nil ? "Set up your plan" : "Edit goals")).homeCaps(14) } }
        .safeAreaInset(edge: .bottom) {
            Button { done(list) } label: { Text(tr(goals == nil ? "Start 7 days" : "Save")) }
                .buttonStyle(SetupButtonStyle()).disabled(list.isEmpty || (goals == nil && store.before == nil))
                .padding(.horizontal, 16).padding(.top, 20).padding(.bottom, 8)
                .background(LinearGradient(colors: [Palette.pageBottom.opacity(0), Palette.pageBottom, Palette.pageBottom], startPoint: .top, endPoint: .bottom).ignoresSafeArea())
        }
        .sheet(isPresented: $pickingActivity) { NavigationStack { ActivityTypePicker(selection: $activity) } }
        .onChange(of: activity) { _, id in
            guard let id else { return }
            if !list.contains(where: { $0.kind == .activity && $0.key == id }) { change { $0.append(.activity(id)) } }
            activity = nil
        }
    }

    private func section(_ title: String, _ editing: Binding<Bool>, _ kind: PlanGoal.Kind, _ rows: some View, note: String? = nil) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text(tr(title)).font(.w(21, .medium)).foregroundStyle(.wText).accessibilityAddTraits(.isHeader)
                Spacer()
                if list.contains(where: { $0.kind == kind }) {
                    Button { withAnimation(.snappy) { editing.wrappedValue.toggle() } } label: {
                        HStack(spacing: 6) {
                            Text(tr(editing.wrappedValue ? "Done" : "Edit")).homeCaps(11.5)
                            if !editing.wrappedValue { Image(systemName: "pencil").font(.w(14)).foregroundStyle(.wText) }
                        }
                        .frame(minHeight: 44).contentShape(Rectangle())
                    }
                    .buttonStyle(.plain).accessibilityLabel(tr(editing.wrappedValue ? "Done" : "Edit") + " " + tr(title))
                }
            }
            .frame(minHeight: 44)
            rows
            if let note, list.contains(where: { $0.kind == kind }) { Text(tr(note)).font(.w(13)).foregroundStyle(.wText2).padding(.top, 9) }
        }
        .padding(.top, 14)
    }

    private func add(_ title: String) -> some View {
        HStack(spacing: 8) { Image(systemName: "plus").font(.w(15, .medium)); Text(tr(title)).homeCaps(11.5) }
            .foregroundStyle(.wText)
            .frame(maxWidth: .infinity, minHeight: 54)
            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Palette.textTertiary.opacity(0.7), style: StrokeStyle(lineWidth: 1, dash: [4, 4])))
            .contentShape(Rectangle())
    }
    private func remove(_ g: PlanGoal) -> some View {
        Button { change { $0.removeAll { $0.id == g.id } } } label: {
            Image(systemName: "minus.circle.fill").font(.w(20)).foregroundStyle(.white, Palette.recoveryLow).frame(width: 40, height: 44).contentShape(Rectangle())
        }
        .buttonStyle(.plain).accessibilityLabel(tr("Remove %@", g.title))
    }
    private func tap(_ symbol: String, _ label: String, _ name: String, on: Bool, _ go: @escaping () -> Void) -> some View {
        Button(action: go) {
            Image(systemName: symbol).font(.w(14, .bold)).foregroundStyle(on ? Palette.textPrimary : Palette.textTertiary).frame(width: 44, height: 44)
                .background(Palette.track, in: Circle().inset(by: 5)).contentShape(Rectangle())
        }
        .buttonStyle(.plain).disabled(!on).accessibilityLabel("\(name): \(tr(label))")
    }

    // MARK: Goals

    private var metrics: some View {
        let mine = list.filter { $0.kind == .metric }, rest = PlanMetric.allCases.filter { m in !mine.contains { $0.key == m.rawValue } }
        return VStack(spacing: 12) {
            ForEach(mine) { g in if let m = g.metric { goal(g, m) } }
            if (editGoals || mine.isEmpty) && !rest.isEmpty {
                Menu {
                    ForEach(rest, id: \.self) { m in
                        Button(tr(m.title), systemImage: m.symbol) { change { $0.append(.metric(m, PlanStore.levels.step(m, from: store.before?[m]), before: store.before?[m])) } }
                    }
                } label: { add("Add a goal") }
                    .buttonStyle(.plain)
            }
        }
        .padding(.top, 4)
    }

    private func set(_ g: PlanGoal, _ edit: (inout PlanGoal) -> Void) {
        change { l in if let i = l.firstIndex(where: { $0.id == g.id }) { edit(&l[i]) } }
    }

    private func goal(_ g: PlanGoal, _ m: PlanMetric) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 9) {
                Image(systemName: m.symbol).font(.w(15)).foregroundStyle(.wText2).frame(width: 20).accessibilityHidden(true)
                Text(g.title).homeCaps(12).lineLimit(1).minimumScaleFactor(0.8)
                Spacer(minLength: 0)
                if editGoals { remove(g).padding(.vertical, -10) }
            }
            HStack(spacing: 6) {
                figure(g.before.map { m.text($0) } ?? "—", "Your last 30 days", g.before == nil ? Palette.textTertiary : g.before! < g.target ? PlanLook.orange : PlanLook.green)
                Image(systemName: "arrow.forward").font(.w(17, .medium)).foregroundStyle(.wText3).accessibilityHidden(true)
                if editGoals { tap("minus", "Less", g.title, on: g.target > m.range.lowerBound) { set(g) { $0.target = max(m.range.lowerBound, $0.target - m.nudge) } } }
                figure(m.text(g.target), m.weekly ? "This week" : "Each day", Palette.textPrimary)
                if editGoals { tap("plus", "More", g.title, on: g.target < m.range.upperBound) { set(g) { $0.target = min(m.range.upperBound, $0.target + m.nudge) } } }
            }
        }
        .newCard()
    }
    private func figure(_ value: String, _ name: String, _ color: Color) -> some View {
        VStack(spacing: 3) {
            Text(value).font(.wNum(25, .bold)).monospacedDigit().foregroundStyle(color).lineLimit(1).minimumScaleFactor(0.6)
            Text(tr(name)).font(.w(12.5)).foregroundStyle(.wText2).multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity).accessibilityElement(children: .combine)
    }

    // MARK: Habits and activities

    private func rows(_ kind: PlanGoal.Kind, editing: Bool) -> some View {
        let mine = list.filter { $0.kind == kind }
        return VStack(spacing: 0) {
            ForEach(mine) { g in
                HStack(spacing: 11) {
                    if editing { remove(g).padding(.leading, -10) } else {
                        Image(systemName: g.symbol).font(.w(17)).foregroundStyle(.wText2).frame(width: 22).accessibilityHidden(true)
                    }
                    Text(g.title).font(.w(16)).foregroundStyle(.wText).fixedSize(horizontal: false, vertical: true)
                    Spacer(minLength: 0)
                    if editing { tap("minus", "Less", g.title, on: g.days > 1) { set(g) { $0.days -= 1 } } }
                    Text(tr(kind == .habit ? "%lld days" : "%lld times", g.days)).font(.w(15)).foregroundStyle(.wText2).lineLimit(1).fixedSize()
                    if editing { tap("plus", "More", g.title, on: g.days < WeekPlan.length) { set(g) { $0.days += 1 } } }
                }
                .frame(minHeight: 56)
                if g.id != mine.last?.id { Divider().overlay(.wSeparator) }
            }
        }
        .padding(.horizontal, 16)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }

    private var habits: some View {
        let mine = list.filter { $0.kind == .habit }, asked = JournalStore.shared.selected
        let rest = PlanHabit.all.filter { h in !mine.contains { $0.key == h.id } && (!PlanHabit.askedOnly.contains(h.id) || asked.contains(h.id)) }
        let own = JournalStore.shared.custom.filter { c in asked.contains(c.id) && !mine.contains { $0.key == c.id } }
        return VStack(spacing: 12) {
            if !mine.isEmpty { rows(.habit, editing: editHabits) }
            if editHabits || mine.isEmpty {
                Menu {
                    ForEach(rest) { h in Button(tr(h.title)) { change { $0.append(.habit(h)) } } }
                    ForEach(own) { h in Button(h.title) { change { $0.append(PlanGoal(kind: .habit, key: h.id, days: 3)) } } }
                } label: { add("Add a habit") }
                    .buttonStyle(.plain)
            }
        }
        .padding(.top, 4)
    }

    private var activities: some View {
        VStack(spacing: 12) {
            if list.contains(where: { $0.kind == .activity }) { rows(.activity, editing: editActivities) }
            if editActivities || !list.contains(where: { $0.kind == .activity }) {
                Button { pickingActivity = true } label: { add("Add an activity") }.buttonStyle(.plain)
            }
        }
        .padding(.top, 4)
    }
}
