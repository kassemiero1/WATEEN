import SwiftData
import SwiftUI
import WateenCore

/// The main pages that carry a Coach bar and a first-visit tip.
enum CoachPage: String, CaseIterable, Identifiable {
    case today, recovery, sleep, strain, stress, vitals, trends, health, nutrition
    var id: Self { self }

    /// The pages whose Coach bar stays long, with a line about the page.
    var longBar: Bool { [.recovery, .sleep, .strain, .stress].contains(self) }

    var title: String {
        switch self {
        case .today: "Today"
        case .recovery: "Recovery"
        case .sleep: "Sleep"
        case .strain: "Strain"
        case .stress: "Stress"
        case .vitals: "Vitals"
        case .trends: "Trends"
        case .health: "Health"
        case .nutrition: "Nutrition"
        }
    }

    /// First-visit tip, in Wateen's own words.
    var tip: String {
        switch self {
        case .today: "Your day at a glance: how ready you are, how you slept and how hard you've pushed. Tap any card to see more."
        case .recovery: "How ready your body is today, from your HRV, resting heart rate and sleep, compared only with your own usual."
        case .sleep: "How long and how well you slept, and how much sleep you need tonight. Wear the band to bed to fill this page."
        case .strain: "How much load your heart has carried today, on a 0 to 21 scale. Your target comes from this morning's recovery."
        case .stress: "How hard your body is working while you're still, from heart rate and HRV. 0 is calm, 3 is high."
        case .vitals: "Your overnight vitals next to your own normal range, so a change stands out early."
        case .trends: "How your numbers move over weeks and months. Look for direction, not single days."
        case .health: "Everything the band measures, in one place. Each row opens its own page."
        case .nutrition: "Meals, water and caffeine you log, against the goals you set."
        }
    }

    /// What Coach should focus on when opened from this page.
    var focus: String {
        switch self {
        case .today: "their whole day so far (recovery, sleep, strain, food)"
        case .recovery: "today's recovery score and what moved it"
        case .sleep: "last night's sleep and tonight's sleep need"
        case .strain: "today's strain so far against today's target"
        case .stress: "today's stress readings"
        case .vitals: "their overnight vitals against their usual range"
        case .trends: "how their numbers have moved over recent weeks"
        case .health: "the overall picture from the band"
        case .nutrition: "what they ate and drank today against their goals"
        }
    }

    /// Questions offered when the Coach panel opens from this page.
    var suggestions: [String] {
        switch self {
        case .today: ["How should I plan my day?", "Why is my recovery where it is?"]
        case .recovery: ["What moved my recovery today?", "How can I recover better tonight?"]
        case .sleep: ["How can I sleep better tonight?", "When should I go to bed?"]
        case .strain: ["How hard should I train today?", "What counts toward my strain?"]
        case .stress: ["How can I bring my stress down?", "What raised my stress today?"]
        default: ["What stands out in my numbers?"]
        }
    }

    /// Explainer for a toolbar (i) button, on pages that don't have one inline.
    var toolbarInfo: MetricID? {
        switch self {
        case .health: .limits
        case .nutrition: .nutrition
        default: nil
        }
    }

    /// Whether the page has an (i) button at all.
    var hasInfo: Bool { self != .today }

    var tipKey: String { "coachmark.seen." + rawValue }

    static func resetTips() {
        for p in allCases { UserDefaults.standard.removeObject(forKey: p.tipKey) }
    }

    /// One line built on the phone, no AI needed.
    @MainActor var teaser: String {
        let i = BandInsights.shared
        let first = (UserDefaults.standard.string(forKey: SettingsKey.name) ?? "")
            .split(separator: " ").first.map(String.init) ?? ""
        let hello = first.isEmpty ? "" : first + (AppLanguage.isArabic ? "، " : ", ")
        let line: String? = {
            switch self {
            case .recovery:
                return i.recovery.map { tr("Recovery is %@ today. Ask what moved it.", "\($0.score)%") }
            case .strain:
                guard let s = i.strain else { return nil }
                if let r = i.recovery {
                    let t = StrainPlanner.target(recovery: r.score)
                    return tr("Strain is %@ so far, aiming for about %@. Ask how to get there.",
                              Fmt.decimal(s.strain), Fmt.decimal((t.lowerBound + t.upperBound) / 2))
                }
                return tr("Strain is %@ so far. Ask what it means for today.", Fmt.decimal(s.strain))
            case .sleep:
                return i.night.map { tr("You slept %@. Ask how to sleep better tonight.", ($0.asleepMinutes / 60).hoursMinutes) }
            case .stress:
                return i.stress?.latest?.value.map { tr("Stress is %@ of 3 right now. Ask how to bring it down.", Fmt.decimal($0)) }
            case .today:
                if let r = i.recovery { return tr("Recovery %@ today. Ask how to plan your day.", "\(r.score)%") }
                return nil
            default:
                return nil
            }
        }()
        let fallback = self == .today ? tr("Ask Coach how to plan your day") : tr("Ask Coach about your %@", tr(title).lowercased())
        var text = line ?? fallback
        // "Sara, strain is…": lower-case the first letter after the name in English.
        if !hello.isEmpty && !AppLanguage.isArabic, let f = text.first {
            text = f.lowercased() + text.dropFirst()
        }
        return hello + text
    }
}

extension View {
    /// Adds the Coach bar at the bottom and the first-visit tip.
    /// `bar: false` keeps the first-visit tip, sheet and toolbar but leaves out the floating Coach bar
    /// (Today has its own Coach bar in the page).
    /// `past`: an earlier day on show (the bar and Coach talk about that day). `text`: the page's own line.
    func pageCoach(_ page: CoachPage, bar: Bool = true, past: PastDay? = nil, text: String? = nil) -> some View {
        modifier(PageCoachModifier(page: page, bar: bar, past: past, text: text))
    }
}

private struct PageCoachModifier: ViewModifier {
    let page: CoachPage
    var bar = true
    var past: PastDay? = nil
    var text: String? = nil
    @State private var open = false
    @State private var showTip = false
    @ObservedObject private var insights = BandInsights.shared
    @Environment(\.dockTab) private var dockTab

    func body(content: Content) -> some View {
        content
            .safeAreaInset(edge: .bottom) {
                if bar {
                    // Recordings: the detail pages (Sleep, Recovery, Strain, Stress) keep the long bar with
                    // a line about the page; Home and Trends show only the round button.
                    CoachPill(text: text ?? past.map { tr("Ask Coach about %@", $0.label.wFormatted(.dateTime.weekday(.abbreviated).month(.abbreviated).day())) } ?? page.teaser,
                              compact: !page.longBar) { open = true }
                        .padding(.horizontal, Spacing.gutter)
                        .padding(.bottom, Spacing.xs)
                        // The page brings its own Coach button: the dock steps aside on deeper pages.
                        .onAppear { DockState.shared.bar(dockTab, 1) }
                        .onDisappear { DockState.shared.bar(dockTab, -1) }
                }
            }
            .overlay {
                if showTip {
                    CoachMark(page: page) {
                        UserDefaults.standard.set(true, forKey: page.tipKey)
                        withAnimation(.easeOut(duration: 0.2)) { showTip = false }
                    }
                    .transition(.opacity)
                }
            }
            .sheet(isPresented: $open) { CoachSheet(page: page, past: past) }
            .toolbar {
                if let id = page.toolbarInfo {
                    ToolbarItem(placement: .topBarTrailing) { InfoButton(id: id) }
                }
            }
            .task {
                guard !UserDefaults.standard.bool(forKey: page.tipKey) else { return }
                #if DEBUG
                // UI tests and screenshots: no tips unless asked for (-wateen.ui.tips 1).
                if UITestHook.screen != nil && UITestHook.arg("tips") != "1" { return }
                #endif
                try? await Task.sleep(nanoseconds: 450_000_000)
                withAnimation(.easeOut(duration: 0.25)) { showTip = true }
            }
    }
}

/// Floating glass bar with a page-aware line. Opens the Coach sheet.
struct CoachPill: View {
    let text: String
    var compact = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            if compact {
                // WHOOP's round button in the corner, with Wateen's ring.
                CoachKey()
                    .frame(maxWidth: .infinity, alignment: .trailing)
                    .transition(.scale(scale: 0.6, anchor: .bottomTrailing).combined(with: .opacity))
            } else {
                HStack(spacing: Spacing.s) {
                    WateenMarkView(size: 22)
                    Text(verbatim: text.displayDigits)
                        .font(.w(.footnote, .semibold))
                        .foregroundStyle(.wText)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    Image(systemName: "chevron.up")
                        .font(.w(.caption, .bold))
                        .foregroundStyle(.wText3)
                        .accessibilityHidden(true)
                }
                .padding(.horizontal, Spacing.m)
                .padding(.vertical, 10)
                .frame(minHeight: 48)
                .modifier(GlassCapsule())
                .aiGlow(Capsule())
                .contentShape(Capsule())
                .transition(.opacity)
            }
        }
        .buttonStyle(.plain)
        .animation(.spring(response: 0.35, dampingFraction: 0.85), value: compact)
        .accessibilityLabel(tr("Ask Coach"))
        .accessibilityValue(text)
    }
}

/// Reports whether the page's scroll view has moved down from the top (iOS 18 and later;
/// on iOS 17 the bar simply stays full).
/// Dimmed first-visit card explaining the page.
struct CoachMark: View {
    let page: CoachPage
    let done: () -> Void

    var body: some View {
        ZStack(alignment: .top) {
            Color.black.opacity(0.55).ignoresSafeArea()
                .onTapGesture(perform: done)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: Spacing.s) {
                HStack(spacing: Spacing.xs) {
                    Image(systemName: "info.circle.fill").foregroundStyle(Palette.ai)
                    Text(tr(page.title)).font(.w(.headline)).foregroundStyle(.wText)
                }
                Text(tr(page.tip))
                    .font(.w(.subheadline)).foregroundStyle(.wText2)
                    .fixedSize(horizontal: false, vertical: true)
                if page.hasInfo {
                    Text("Tap the (i) button on this page any time to read more, with sources.")
                        .font(.w(.caption)).foregroundStyle(.wText3)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Button(action: done) {
                    Text("Got it").frame(maxWidth: .infinity)
                }
                .buttonStyle(.wPrimary)
                .padding(.top, Spacing.xxs)
            }
            .padding(Spacing.l)
            .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
            .padding(.horizontal, Spacing.gutter)
            .padding(.top, 120)
            .accessibilityElement(children: .contain)
            .accessibilityAddTraits(.isModal)
        }
    }
}

/// Coach in a sheet, opened from any page: a personal opening about that
/// page, a follow-up question and quick replies.
struct CoachSheet: View {
    let page: CoachPage
    /// An earlier day the page shows: Coach talks about that day, not today.
    var past: PastDay? = nil
    @Environment(\.dismiss) private var dismiss
    @AppStorage(SettingsKey.aiConnected) private var connected = false
    @Query(sort: \IntakeEntry.date) private var entries: [IntakeEntry]
    @State private var messages: [AIMessage] = []
    @State private var replies: [String] = []
    @State private var draft = ""
    @State private var thinking = false
    @State private var error: String?
    @State private var request: Task<Void, Never>?
    @State private var showMemory = false
    @State private var showFull = false
    @StateObject private var dictation = Dictation()
    @FocusState private var focused: Bool

    private static let timeout: UInt64 = 45

    var body: some View {
        NavigationStack {
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(alignment: .leading, spacing: Spacing.m) {
                        if connected {
                            if messages.isEmpty { greeting }
                            ForEach(messages) { m in CoachBubble(message: m).id(m.id) }
                            if thinking {
                                ThinkingRow().id("thinking")
                            }
                            if let error { Text(error).font(.w(.footnote)).foregroundStyle(Palette.alert) }
                            if !thinking && !replies.isEmpty {
                                FlowRow(items: replies) { text in
                                    Button { send(text) } label: {
                                        Text(verbatim: text.displayDigits).font(.w(.footnote, .semibold)).foregroundStyle(.wText)
                                            .padding(.horizontal, 12).padding(.vertical, 8)
                                            .background(CategoryGradient.ai[1].opacity(0.16), in: Capsule())
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        } else {
                            Text(verbatim: page.teaser.displayDigits).font(.w(.subheadline)).foregroundStyle(.wText)
                            Text("Connect your AI and Coach will talk you through this page using your own numbers.")
                                .font(.w(.footnote)).foregroundStyle(.wText2)
                                .fixedSize(horizontal: false, vertical: true)
                            NavigationLink { AISettingsView() } label: { Text("Connect AI").frame(maxWidth: .infinity) }
                                .buttonStyle(.wPrimary)
                        }
                        Color.clear.frame(height: 1).id("bottom")
                    }
                    .padding(Spacing.gutter)
                }
                .scrollDismissesKeyboard(.interactively)
                .onChange(of: messages.count) { withAnimation { proxy.scrollTo("bottom") } }
            }
            .safeAreaInset(edge: .bottom) {
                if connected { inputBar.padding(.horizontal, Spacing.gutter).padding(.bottom, Spacing.xs) }
            }
            .background(.wBackground)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    HStack(spacing: 6) {
                        WateenMarkView(size: 20)
                        Text("Coach").font(.w(.headline))
                    }
                }
                ToolbarItem(placement: .topBarLeading) {
                    Button { showMemory = true } label: { Label { Text(tr("Memory")) } icon: { Image(systemName: "brain").accessibilityHidden(true) } }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button { request?.cancel(); dismiss() } label: { Image(systemName: "xmark") }
                        .accessibilityLabel(tr("Close"))
                }
            }
            .navigationBarTitleDisplayMode(.inline)
            .navigationDestination(isPresented: $showMemory) { CoachMemoryView() }
            .navigationDestination(isPresented: $showFull) { CoachView() }
            .onAppear(perform: start)
            .onChange(of: dictation.text) { _, t in if dictation.listening || !t.isEmpty { draft = t } }
        }
        // WHOOP: opens part way up (about 60 %), drag or ask for the full height.
        .presentationDetents([.fraction(0.62), .large])
        .presentationDragIndicator(.visible)
        .presentationCornerRadius(28)
    }

    /// WHOOP's panel opening: a greeting by name, and questions to tap while the
    /// first answer is on its way.
    private var greeting: some View {
        let first = (UserDefaults.standard.string(forKey: SettingsKey.name) ?? "").split(separator: " ").first.map(String.init)
        let h = Fmt.calendar.component(.hour, from: .now)
        let part = h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening"
        return VStack(alignment: .leading, spacing: 14) {
            Text(first.map { tr(part + ", %@", $0) } ?? tr(part))
                .font(.w(26, .semibold)).foregroundStyle(.wText)
            Text(verbatim: page.teaser.displayDigits).font(.w(15)).foregroundStyle(.wText2)
                .fixedSize(horizontal: false, vertical: true)
            if !thinking || replies.isEmpty {
                VStack(alignment: .leading, spacing: 8) {
                    ForEach(page.suggestions, id: \.self) { q in
                        Button { send(tr(q)) } label: {
                            Text(tr(q)).font(.w(14, .medium)).foregroundStyle(.wText)
                                .padding(.horizontal, 14).padding(.vertical, 10)
                                .background(Color(light: 0xE9EBED, dark: 0x2A2E31), in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(.top, 4)
    }

    private var inputBar: some View {
        HStack(spacing: Spacing.xs) {
            Menu {
                Button { showFull = true } label: { Label(tr("Open full Coach"), systemImage: "bubble.left.and.bubble.right") }
                Button { showMemory = true } label: { Label { Text(tr("What Coach remembers")) } icon: { Image(systemName: "brain").accessibilityHidden(true) } }
                Button { request?.cancel(); messages = []; replies = []; Self.clearOpening(page); start() } label: {
                    Label(tr("New conversation"), systemImage: "square.and.pencil")
                }
            } label: {
                Image(systemName: "plus").font(.w(.body, .bold)).foregroundStyle(.wText)
                    .frame(width: 44, height: 44).background(.wRaised, in: Circle())
            }
            .accessibilityLabel(tr("More"))
            TextField("Ask Coach anything", text: $draft, axis: .vertical)
                .lineLimit(1...4)
                .focused($focused)
                .padding(.horizontal, Spacing.m).padding(.vertical, 10)
                .frame(minHeight: 44)
                .modifier(GlassCapsule())
            if draft.isEmpty && !thinking {
                Button {
                    if dictation.listening { dictation.stop() } else { dictation.text = ""; dictation.start() }
                } label: {
                    Image(systemName: dictation.listening ? "waveform" : "mic.fill")
                        .font(.w(.body, .bold))
                        .foregroundStyle(dictation.listening ? Palette.onInk : Palette.textPrimary)
                        .frame(width: 44, height: 44)
                        .background(dictation.listening ? Palette.ai : Palette.raised, in: Circle())
                }
                .accessibilityLabel(tr(dictation.listening ? "Stop listening" : "Talk"))
            } else {
                Button { if thinking { request?.cancel() } else { send(draft) } } label: {
                    Image(systemName: thinking ? "stop.fill" : "arrow.up")
                        .font(.w(.body, .bold)).foregroundStyle(Palette.onInk)
                        .frame(width: 44, height: 44).background(Palette.ink, in: Circle())
                }
                .accessibilityLabel(tr(thinking ? "Stop" : "Send"))
            }
        }
    }

    // MARK: Opening

    private static func openingKey(_ p: CoachPage, past: PastDay? = nil) -> String {
        "coach.opening.\(p.rawValue).\(Fmt.calendar.startOfDay(for: .now).timeIntervalSince1970)"
            + (past.map { ".day\($0.label.timeIntervalSince1970)" } ?? "")
    }
    private static func clearOpening(_ p: CoachPage) { UserDefaults.standard.removeObject(forKey: openingKey(p)) }

    private func start() {
        guard connected, messages.isEmpty, !thinking else { return }
        // One opening per page per day: free models are slow, and the numbers rarely change much.
        if let saved = UserDefaults.standard.string(forKey: Self.openingKey(page, past: past)) {
            apply(saved)
            return
        }
        let ask = past != nil ? """
        The person opened you from the \(page.title) page of an earlier day (in your instructions), not today, \
        so focus on that day's \(page.title.lowercased()). Write a short, warm opening (two or three sentences) \
        about how that day went, tied to their main goal if your memory has one. End with one short follow-up question. \
        Then, on separate lines, give two short answers they might tap, each as [reply: text], \
        written as the person speaking.
        """ : """
        The person opened you from the \(page.title) page, so focus on \(page.focus). \
        Write a short, warm opening (two or three sentences) about their numbers for this today, \
        tied to their main goal if your memory has one. End with one short follow-up question. \
        Then, on separate lines, give two short answers they might tap, each as [reply: text], \
        written as the person speaking.
        """
        run(history: [AIMessage(role: .user, text: ask)], hidden: true)
    }

    private func apply(_ reply: String) {
        var text: [String] = []
        var chips: [String] = []
        for line in reply.components(separatedBy: "\n") {
            let t = line.trimmingCharacters(in: .whitespaces)
            if t.lowercased().hasPrefix("[reply:"), t.hasSuffix("]") {
                chips.append(String(t.dropFirst("[reply:".count).dropLast()).trimmingCharacters(in: .whitespaces))
            } else { text.append(line) }
        }
        let body = text.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
        if !body.isEmpty { messages.append(AIMessage(role: .assistant, text: body)) }
        replies = Array(chips.prefix(3))
    }

    private func send(_ text: String) {
        let text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty, !thinking else { return }
        draft = ""
        focused = false
        messages.append(AIMessage(role: .user, text: text))
        run(history: messages, hidden: false)
    }

    private func run(history: [AIMessage], hidden: Bool) {
        guard let client = AIStore.client else { error = aiErrorText(AIError.notConfigured); return }
        error = nil
        replies = []
        thinking = true
        let system = CoachContext.systemPrompt(entries: entries) + "\n\n" + CoachMemory.promptLines
            + "\n\nWhen it helps, end with up to two lines [reply: text] the person might tap next."
            + (past.map { "\n\nThe person is looking at an earlier day, not today. That day, from the band:\n\($0.facts)\nAnswer about that day unless they ask about today." } ?? "")
        let page = page
        let key = Self.openingKey(page, past: past)
        request = Task {
            defer { thinking = false; request = nil }
            do {
                let reply = try await withThrowingTaskGroup(of: String.self) { group -> String in
                    group.addTask { try await client.complete(system: system, messages: history, maxTokens: 1500) }
                    group.addTask {
                        try await Task.sleep(nanoseconds: Self.timeout * 1_000_000_000)
                        throw CancellationError()
                    }
                    defer { group.cancelAll() }
                    guard let first = try await group.next() else { throw CancellationError() }
                    return first
                }
                let clean = CoachMemory.extract(reply).latinDigits
                if hidden { UserDefaults.standard.set(clean, forKey: key) }
                apply(clean)
            } catch {
                if Task.isCancelled { self.error = tr("Stopped.") }
                else if error is CancellationError {
                    self.error = tr("No answer after %lld seconds. The model may be busy or slow; try again, or pick another model in Settings > AI.", Int(Self.timeout))
                } else { self.error = aiErrorText(error) }
            }
        }
    }
}
