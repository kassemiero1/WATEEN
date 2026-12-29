import SwiftData
import SwiftUI
import WateenCore

// MARK: Pieces

/// Home's small ring: "3/7", or a percentage of a weekly time.
struct PlanRing: View {
    let share: Double
    let text: String

    var body: some View {
        ZStack {
            Circle().stroke(Palette.track, lineWidth: 3)
            Circle().trim(from: 0, to: share).stroke(PlanLook.green, style: StrokeStyle(lineWidth: 3, lineCap: .round)).rotationEffect(.degrees(-90))
            Text(text).font(.wNum(13.5, .bold)).foregroundStyle(.wText).lineLimit(1).minimumScaleFactor(0.6).padding(.horizontal, 5)
        }
        .frame(width: 42, height: 42)
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityHidden(true)
    }
}

/// The plan's seven days as one ring: each part fills by how much of that day's goals was met.
struct SevenRing<Middle: View>: View {
    let shares: [Double]
    /// Today's part has a dot under it.
    var today: Int?
    var size: CGFloat = 212
    @ViewBuilder let middle: Middle

    private struct Part: Shape {
        let index: Int
        var share: Double
        var animatableData: Double { get { share } set { share = newValue } }
        func path(in r: CGRect) -> Path {
            let gap = 10.0, step = 360.0 / 7, from = Double(index) * step + gap / 2 - 90
            return Path { p in
                p.addArc(center: CGPoint(x: r.midX, y: r.midY), radius: r.width / 2 - 7, startAngle: .degrees(from),
                         endAngle: .degrees(from + (step - gap) * share), clockwise: false)
            }
        }
    }

    var body: some View {
        ZStack {
            ForEach(0..<7, id: \.self) { i in
                Part(index: i, share: 1).stroke(Palette.track, style: StrokeStyle(lineWidth: 12, lineCap: .round))
                if shares.indices.contains(i), shares[i] > 0 {
                    Part(index: i, share: shares[i]).stroke(PlanLook.green, style: StrokeStyle(lineWidth: 12, lineCap: .round))
                }
            }
            if let today, today < 7 {
                let a = (Double(today) + 0.5) * 2 * .pi / 7, r = Double(size) / 2 - 23
                Circle().fill(Palette.textPrimary).frame(width: 5, height: 5).offset(x: sin(a) * r, y: -cos(a) * r)
            }
            middle
        }
        .frame(width: size, height: size)
        .environment(\.layoutDirection, .leftToRight)
        .animation(.easeOut(duration: 0.5), value: shares)
    }
}

/// A goal's seven days: a tick, a dash, or an empty circle.
struct PlanDayStrip: View {
    let start: Date
    let marks: [PlanMark]
    let today: Int

    private var letters: [String] {
        let cal = Fmt.calendar, first = cal.component(.weekday, from: start) - 1
        return (0..<7).map { cal.veryShortStandaloneWeekdaySymbols[(first + $0) % 7] }
    }

    var body: some View {
        HStack(spacing: 0) {
            ForEach(0..<7, id: \.self) { i in
                VStack(spacing: 7) {
                    Text(letters[i]).font(.w(11, .semibold)).foregroundStyle(i == today ? Palette.textPrimary : Palette.textTertiary)
                    ZStack {
                        switch marks[i] {
                        case .met: Circle().fill(PlanLook.green); Image(systemName: "checkmark").font(.w(11, .heavy)).foregroundStyle(Color(light: 0xFFFFFF, dark: 0x0B1A12))
                        case .missed: Circle().fill(Palette.track); Capsule().fill(Palette.textSecondary).frame(width: 9, height: 2)
                        case .open: Circle().strokeBorder(i == today ? Palette.textPrimary : Palette.track, lineWidth: 1.6)
                        }
                    }
                    .frame(width: 26, height: 26)
                }
                .frame(maxWidth: .infinity)
            }
        }
        .accessibilityHidden(true)
    }
}

// MARK: Home

/// My Plan on Home: how far the week is, or a way to start one.
struct PlanHomeSection: View {
    @ObservedObject private var store = PlanStore.shared
    @AppStorage(TodaySection.plan.key) private var hidden = false
    @AppStorage("plan.closed") private var closed = false
    let entries: [IntakeEntry]
    @ObservedObject private var insights = BandInsights.shared
    @ObservedObject private var journal = JournalStore.shared

    var body: some View {
        if !hidden {
            VStack(alignment: .leading, spacing: 0) {
                WSectionTitle(title: "My Plan") {
                    if store.plan == nil {
                        Button { withAnimation { hidden = true } } label: {
                            Image(systemName: "xmark").font(.w(14, .medium)).foregroundStyle(.wText2).frame(width: 44, height: 36, alignment: .trailing).contentShape(Rectangle())
                        }
                        .buttonStyle(.plain).accessibilityLabel(tr("Hide %@", tr("My Plan")))
                    }
                }
                .padding(.top, 26)
                Group {
                    if let plan = store.plan { if store.over { finished(plan) } else { card(plan) } } else { empty }
                }
                .newCard().padding(.top, 8)
            }
            .task(id: PlanKey(updated: insights.updated, meals: entries.count, journal: journal.revision, day: store.plan?.start)) { await refresh() }
        }
    }

    private func refresh() async {
        #if DEBUG
        if store.sample { return }
        #endif
        await store.refresh(entries: entries)
    }

    private func link(_ title: String) -> some View {
        NavigationLink(value: HealthRoute.plan) { Text(tr(title)).homeCaps(11) }.buttonStyle(HomeButtonStyle()).padding(.top, 14)
    }

    private var empty: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(tr("Set goals for your week")).font(.w(17, .semibold)).foregroundStyle(.wText)
            Text(tr("Small steps from your own last 30 days, for 7 days.")).font(.w(15)).foregroundStyle(.wBody).fixedSize(horizontal: false, vertical: true)
            link("Choose a plan")
        }
    }

    private func finished(_ plan: WeekPlan) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(tr(plan.kind.title)).homeCaps(12)
            Text(tr("Week %lld finished", plan.week)).font(.w(13.5)).foregroundStyle(.wText2).padding(.top, 3)
            done(store.progress?.percent, "of your plan")
            link("See your week")
        }
    }

    private func done(_ percent: Int?, _ words: String) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(percent.map { Fmt.percent(Double($0)) } ?? "—").font(.wNum(20, .bold)).monospacedDigit().foregroundStyle(.wText)
                Text(tr(words)).font(.w(13.5)).foregroundStyle(.wText2)
            }
            GeometryReader { g in
                Capsule().fill(Palette.track)
                Capsule().fill(PlanLook.green).frame(width: g.size.width * Double(percent ?? 0) / 100)
            }
            .frame(height: 4).accessibilityHidden(true)
        }
        .padding(.top, 14).accessibilityElement(children: .combine)
    }

    private func card(_ plan: WeekPlan) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Button { withAnimation(.snappy) { closed.toggle() } } label: {
                HStack {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(tr(plan.kind.title)).homeCaps(12)
                        Text(store.progress?.leftLine ?? " ").font(.w(13.5)).foregroundStyle(.wText2)
                    }
                    Spacer()
                    Image(systemName: closed ? "chevron.down" : "chevron.up").font(.w(14, .medium)).foregroundStyle(.wText2)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain).accessibilityValue(tr(closed ? "Collapsed" : "Expanded"))
            done(store.progress?.percent, "done so far")
            if !closed {
                VStack(spacing: 0) {
                    ForEach(store.progress?.goals ?? plan.progress([], today: 0).goals) { g in
                        HStack(spacing: 12) {
                            Text(g.goal.short).font(.w(16, .medium)).foregroundStyle(.wText).fixedSize(horizontal: false, vertical: true)
                            Spacer(minLength: 0)
                            PlanRing(share: store.progress == nil ? 0 : g.share, text: store.progress == nil ? "" : g.ring)
                        }
                        .frame(minHeight: 58)
                        .accessibilityElement(children: .ignore).accessibilityLabel(g.goal.short).accessibilityValue(g.line)
                    }
                }
                .padding(.top, 8)
            }
            link("View my plan")
        }
    }
}

// MARK: The page

/// My Plan: choose one, follow it, and see how the week went.
struct PlanView: View {
    @ObservedObject private var store = PlanStore.shared
    @ObservedObject private var insights = BandInsights.shared
    @ObservedObject private var journal = JournalStore.shared
    @Query(sort: \IntakeEntry.date) private var entries: [IntakeEntry]
    @State private var choosing = false
    @State private var setting: PlanKind?
    @State private var editing = false
    @State private var ending = false

    private var picking: Bool { store.plan == nil || choosing }

    var body: some View {
        Group {
            if picking { PlanChoices { setting = $0 } } else if let plan = store.plan { if store.over { PlanFinished(plan: plan) { choosing = true } } else { week(plan) } }
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .principal) { Text(tr(picking ? "Choose a plan" : "My Plan")).homeCaps(14) }
            if store.plan != nil {
                ToolbarItem(placement: .topBarTrailing) {
                    if choosing {
                        Button { choosing = false } label: { Image(systemName: "xmark").foregroundStyle(.wText2) }.accessibilityLabel(tr("Close"))
                    } else {
                        Menu {
                            if !store.over { Button(tr("Edit goals"), systemImage: "pencil") { editing = true } }
                            Button(tr("Choose another plan"), systemImage: "arrow.triangle.2.circlepath") { choosing = true }
                            Button(tr("End this plan"), systemImage: "stop.circle", role: .destructive) { ending = true }
                        } label: { Image(systemName: "ellipsis").foregroundStyle(.wText).frame(width: 34, height: 34).contentShape(Rectangle()) }
                            .accessibilityLabel(tr("More"))
                    }
                }
            }
        }
        .navigationDestination(item: $setting) { kind in
            PlanSetupView(kind: kind) { goals in setting = nil; choosing = false; store.start(kind, goals); reload() }
        }
        .navigationDestination(isPresented: $editing) {
            if let plan = store.plan {
                PlanSetupView(kind: plan.kind, goals: plan.goals) { goals in
                    var p = plan; p.goals = goals
                    editing = false; store.save(p); reload()
                }
            }
        }
        .confirmationDialog(tr("End this plan?"), isPresented: $ending, titleVisibility: .visible) {
            Button(tr("End this plan"), role: .destructive) { store.save(nil) }
        } message: { Text(tr("Your goals go away. Your data stays as it is.")) }
        .task(id: PlanKey(updated: insights.updated, meals: entries.count, journal: journal.revision, picking: picking, day: store.plan?.start)) { await refresh() }
        .pageCoach(.plan, bar: !picking && !store.over, text: coach)
    }

    private func refresh() async {
        #if DEBUG
        if store.sample { return }
        #endif
        // The last 30 days too: changing a running plan can add a goal.
        await store.refresh(entries: entries, choosing: true)
    }
    private func reload() { Task { await refresh() } }

    private var coach: String? {
        guard let p = store.progress else { return nil }
        return tr("Your plan is %@ done. Ask how to reach your goals.", Fmt.percent(Double(p.percent)))
    }

    private func week(_ plan: WeekPlan) -> some View {
        let p = store.progress ?? plan.progress([], today: plan.dayIndex(.now, calendar: Fmt.calendar)), read = store.progress != nil
        let end = Fmt.calendar.date(byAdding: .day, value: 6, to: plan.start) ?? plan.start
        let evening = Fmt.calendar.component(.hour, from: .now) >= 18
        let tip = read ? plan.tip(p, days: store.days, evening: evening).line(bed: SleepPlanner.plan(entries: entries).bedtime) : nil
        return ScrollView {
            VStack(spacing: 0) {
                Text(tr(plan.kind.title)).font(.w(25, .semibold)).foregroundStyle(.wText).accessibilityAddTraits(.isHeader)
                // Verbatim: as a key its parts are kept apart, and Arabic then runs left to right.
                Text(verbatim: "\(WateenAgeDetailView.day(plan.start)) - \(WateenAgeDetailView.day(end)) · \(p.leftLine)").font(.w(15)).foregroundStyle(.wText2).padding(.top, 5)
                SevenRing(shares: p.dayShares, today: p.today) {
                    VStack(spacing: 0) {
                        Text(read ? Fmt.percent(Double(p.percent)) : "—").font(.wNum(54, .bold)).monospacedDigit().foregroundStyle(.wText)
                        Text(tr("done")).font(.w(15)).foregroundStyle(.wText2)
                    }
                }
                .padding(.top, 18).accessibilityElement(children: .combine)
                VStack(spacing: 3) {
                    Text(read ? p.moodLine : " ").font(.w(16.5, .medium)).foregroundStyle(.wText)
                    if let tip { Text(tip).font(.w(14.5)).foregroundStyle(.wText2) }
                }
                .multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true).padding(.top, 14).padding(.bottom, 6)
                ForEach(p.goals) { g in
                    VStack(alignment: .leading, spacing: 12) {
                        ViewThatFits(in: .horizontal) {
                            HStack(alignment: .firstTextBaseline, spacing: 10) { name(g); Spacer(minLength: 0); line(g) }
                            VStack(alignment: .leading, spacing: 2) { name(g); line(g) }
                        }
                        PlanDayStrip(start: plan.start, marks: g.marks, today: p.today)
                    }
                    .newCard()
                    .accessibilityElement(children: .ignore).accessibilityLabel(g.goal.title).accessibilityValue(g.line)
                    .padding(.top, 12)
                }
            }
            .padding(.horizontal, 16).padding(.top, 4).padding(.bottom, 24)
        }
        .refreshable { await refresh() }
    }
    private func name(_ g: GoalProgress) -> some View { Text(g.goal.title).font(.w(16.5, .semibold)).foregroundStyle(.wText).lineLimit(1) }
    private func line(_ g: GoalProgress) -> some View { Text(g.line).font(.w(14)).foregroundStyle(.wText2).lineLimit(1) }
}

/// What a plan's numbers are read from: when any of it changes, they are read again.
struct PlanKey: Equatable {
    var updated: Date?
    var meals: Int
    var journal: Int
    var picking = false
    var day: Date?
}

// MARK: The end of the week

private struct PlanFinished: View {
    let plan: WeekPlan
    let another: () -> Void
    @ObservedObject private var store = PlanStore.shared

    private func title(_ percent: Int) -> String { percent >= 75 ? "Strong week." : percent >= 50 ? "Good week." : "A start to build on." }

    var body: some View {
        if let p = store.progress {
            ScrollView {
                VStack(spacing: 0) {
                    Text(tr("Week %lld finished", plan.week)).homeCaps(12, color: Palette.textSecondary).padding(.top, 10)
                    Text(tr(title(p.percent))).font(.w(28, .semibold)).foregroundStyle(.wText).padding(.top, 8).accessibilityAddTraits(.isHeader)
                    SevenRing(shares: p.dayShares, size: 220) {
                        VStack(spacing: 0) {
                            Text(Fmt.percent(Double(p.percent))).font(.wNum(60, .bold)).monospacedDigit().foregroundStyle(.wText)
                            Text(tr("of your plan")).font(.w(15)).foregroundStyle(.wText2)
                        }
                    }
                    .padding(.top, 16).accessibilityElement(children: .combine)
                    VStack(spacing: 0) {
                        ForEach(p.goals) { g in
                            row(g)
                            if g.id != p.goals.last?.id { Divider().overlay(.wSeparator) }
                        }
                    }
                    .padding(.horizontal, 16).padding(.vertical, 4)
                    .background(WCardFill(), in: RoundedRectangle(cornerRadius: 18, style: .continuous)).padding(.top, 20)
                    next(p).font(.w(16)).foregroundStyle(.wBody).multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true).padding(.top, 14)
                }
                .padding(.horizontal, 16).padding(.bottom, 24)
            }
            .safeAreaInset(edge: .bottom) {
                VStack(spacing: 10) {
                    Button { withAnimation { store.again() } } label: { Text(tr("Keep going with this plan")) }.buttonStyle(SetupButtonStyle())
                    Button(action: another) { Text(tr("Choose another plan")) }.buttonStyle(SetupButtonStyle(filled: false))
                }
                .padding(.horizontal, 16).padding(.top, 20).padding(.bottom, 8)
                .background(LinearGradient(colors: [Palette.pageBottom.opacity(0), Palette.pageBottom, Palette.pageBottom], startPoint: .top, endPoint: .bottom).ignoresSafeArea())
            }
        } else {
            ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    private func row(_ g: GoalProgress) -> some View {
        let old = g.goal.metric.flatMap { m in g.goal.before.map { m.text($0) } } ?? (g.goal.kind == .metric ? nil : tr("goal %lld", g.goal.days))
        return HStack(spacing: 8) {
            Text(g.goal.title).font(.w(16)).foregroundStyle(.wText).fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 4)
            if let old {
                Text(old).font(.wNum(17, .bold)).foregroundStyle(.wText2)
                Image(systemName: "arrow.forward").font(.w(12, .medium)).foregroundStyle(.wText3).accessibilityHidden(true)
            }
            Text(g.result).font(.wNum(19, .bold)).foregroundStyle(g.share >= 5.0 / 7 ? PlanLook.green : Palette.textPrimary)
        }
        .monospacedDigit().frame(minHeight: 52).accessibilityElement(children: .combine)
    }

    /// The goals that go up, with their new numbers.
    private func next(_ p: PlanProgress) -> Text {
        let up = zip(p.goals.map(\.goal), plan.next(p, start: plan.start, levels: PlanStore.levels).goals).compactMap { old, new -> String? in
            if let m = new.metric, new.target > old.target { return "\(new.title) \(m.text(new.target))" }
            return new.kind == .habit && new.days > old.days ? "\(new.title) \(tr("%lld days", new.days))" : nil
        }
        return up.isEmpty ? Text(tr("Next week keeps the same goals.")) : Text(tr("Next week, a small step up:") + "\n" + up.joined(separator: AppLanguage.isArabic ? "، " : ", "))
    }
}
