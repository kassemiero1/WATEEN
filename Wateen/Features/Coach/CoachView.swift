import SwiftData
import SwiftUI
import WateenCore

/// Coach: chat with your own AI about your own data. Off until an AI is
/// connected; then every question carries the last 7 days of logs.
struct CoachView: View {
    @AppStorage(SettingsKey.aiConnected) private var connected = false
    @Query(sort: \IntakeEntry.date) private var entries: [IntakeEntry]
    @State private var messages: [AIMessage] = []
    @State private var draft = ""
    @State private var thinking = false
    @State private var error: String?
    @FocusState private var focused: Bool
    @State private var request: Task<Void, Never>?
    @StateObject private var dictation = Dictation()
    @ObservedObject private var insights = BandInsights.shared
    /// Text to start with (e.g. from a lab result).
    var prefill: String? = nil

    /// Free or busy models can hang; give up after this and say so.
    private static let timeout: UInt64 = 45

    private let suggestions = ["How was my week?", "Is my protein enough?", "When should I stop caffeine?", "What should I eat tonight?"]
    private let goals = ["Sleep better", "More energy", "Get fitter", "Lose weight", "Build muscle", "Feel less stressed"]

    private var isMorning: Bool { Fmt.calendar.component(.hour, from: .now) < 12 }

    private var openingQuestion: String {
        let name = (UserDefaults.standard.string(forKey: SettingsKey.name) ?? "").trimmingCharacters(in: .whitespaces)
        if isMorning {
            if let n = insights.night {
                return name.isEmpty ? tr("Good morning. You slept %@ last night. How did you feel when you woke up?", (n.asleepMinutes / 60).hoursMinutes)
                                    : tr("Good morning, %@. You slept %@ last night. How did you feel when you woke up?", name, (n.asleepMinutes / 60).hoursMinutes)
            }
            return name.isEmpty ? tr("Good morning. How did you feel when you woke up?") : tr("Good morning, %@. How did you feel when you woke up?", name)
        }
        return name.isEmpty ? tr("How is your day going so far?") : tr("Hi %@. How is your day going so far?", name)
    }

    private var openingChips: [String] {
        isMorning ? ["Rested", "Okay", "Groggy", "Sore", "Stressed"] : ["Great", "Busy", "Tired", "Stressed", "Hungry"]
    }

    private var openingSentence: String {
        isMorning ? "I woke up feeling %@. Look at last night and today's numbers and tell me what that means for my day, in a few short lines."
                  : "Today I'm feeling %@. Look at my numbers so far and tell me what would help most for the rest of the day, in a few short lines."
    }

    /// Questions that fit today's numbers.
    private var contextual: [String] {
        var out: [String] = []
        if let r = insights.recovery {
            out.append(r.score < 34 ? "Why is my recovery low today?" : r.score >= 67 ? "How hard should I train today?" : "What does my recovery mean today?")
        }
        if let s = insights.stress?.latest?.value, s >= 2 { out.append("How can I calm my body down?") }
        if let n = insights.night, n.asleepMinutes < 360 { out.append("I slept badly. What should I do today?") }
        return out
    }

    var body: some View { bodyCore.featureIntro(.co) }

    @ViewBuilder private var bodyCore: some View {
        ScrollViewReader { proxy in
            Screen(title: "Coach", glow: .coach) {
                HStack(spacing: Spacing.s) {
                    WateenMarkView(size: 34)
                    Text(connected ? tr("Talking to %@ about your own data", assistantName) : tr("Explains your own data, with evidence"))
                        .font(.footnote.weight(.semibold)).foregroundStyle(.wText2)
                }
                .padding(.top, -Spacing.xs)

                WeeklySummaryCard(entries: entries, busy: thinking) {
                    send(tr(CoachContext.weeklyReportPrompt))
                }

                if connected {
                    if messages.isEmpty {
                        // Opening question, like a coach checking in (approved 5 Dec 2026).
                        CoachBubble(message: AIMessage(role: .assistant, text: openingQuestion))
                        FlowRow(items: openingChips) { chip in
                            Button { send(tr(openingSentence, tr(chip).lowercased())) } label: {
                                Text(tr(chip)).font(.footnote.weight(.semibold)).foregroundStyle(.wText)
                                    .padding(.horizontal, 14).padding(.vertical, 9)
                                    .overlay(Capsule().stroke(Palette.textPrimary.opacity(0.35), lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    if messages.isEmpty && CoachMemory.items.isEmpty {
                        SectionHeader("What's your main goal?")
                        Text("Tell Coach once and it will keep it in mind in every answer.").font(.footnote).foregroundStyle(.wText2)
                        FlowRow(items: goals) { text in
                            Button { send(tr("My main goal is: %@. Remember it, and ask me one short question about what's driving it.", tr(text))) } label: {
                                Text(tr(text)).font(.footnote.weight(.semibold)).foregroundStyle(.wText)
                                    .padding(.horizontal, 12).padding(.vertical, 8)
                                    .background(CategoryGradient.ai[1].opacity(0.16), in: Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    if messages.isEmpty {
                        SectionHeader("Try asking")
                        FlowRow(items: contextual + suggestions) { text in
                            Button { send(tr(text)) } label: {
                                Text(tr(text)).font(.footnote.weight(.semibold)).foregroundStyle(.wText)
                                    .padding(.horizontal, 12).padding(.vertical, 8)
                                    .background(.wRaised, in: Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    ForEach(messages) { m in
                        CoachBubble(message: m).id(m.id)
                    }
                    if thinking {
                        ThinkingRow().id("thinking")
                    }
                    if let error {
                        Text(error).font(.footnote).foregroundStyle(Palette.alert)
                    }
                    Color.clear.frame(height: 1).id("bottom")
                } else {
                    AICard(title: "How Coach answers") {
                        VStack(alignment: .leading, spacing: Spacing.s) {
                            Text("Every answer is built from numbers Wateen computed on your iPhone, and each claim carries a tag:")
                            claim(.measured, "straight from the band or your logs.")
                            claim(.estimate, "a model's best guess, like caffeine in your body.")
                            claim(.pattern, "something that repeated in your data. Likely related, not proven.")
                        }
                    }
                    Card {
                        VStack(alignment: .leading, spacing: Spacing.s) {
                            Text("Connect your AI to switch Coach on").font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                            Text("Use your own Claude, ChatGPT or Gemini key. It stays on this iPhone.")
                                .font(.footnote).foregroundStyle(.wText2)
                                .fixedSize(horizontal: false, vertical: true)
                            NavigationLink { AISettingsView() } label: {
                                Text("Connect AI").frame(maxWidth: .infinity)
                            }
                            .buttonStyle(.wPrimary)
                        }
                    }
                }
            }
            .scrollDismissesKeyboard(.interactively)
            // No tap gesture on the whole page: it competed with the buttons
            // inside (the weekly report button could miss taps). The app-wide
            // KeyboardDismissTap already closes the keyboard on a tap outside.
            .safeAreaInset(edge: .bottom) {
                if connected { inputBar.padding(.horizontal, Spacing.gutter).padding(.bottom, Spacing.xs) }
            }
            .onChange(of: messages.count) { withAnimation { proxy.scrollTo("bottom") } }
            .onAppear { if let prefill, draft.isEmpty, messages.isEmpty { draft = prefill } }
            .onChange(of: dictation.text) { _, t in if dictation.listening || !t.isEmpty { draft = t } }
            .onChange(of: dictation.listening) { _, on in if !on && !dictation.text.isEmpty { draft = dictation.text } }
            // Show the "Thinking…" line as soon as a question is sent.
            .onChange(of: thinking) { if thinking { withAnimation { proxy.scrollTo("thinking", anchor: .bottom) } } }
            .toolbar {
                if connected && !messages.isEmpty {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button { request?.cancel(); request = nil; messages = []; error = nil } label: { Image(systemName: "square.and.pencil") }
                            .accessibilityLabel(tr("New conversation"))
                    }
                }
            }
        }
    }

    private var inputBar: some View {
        HStack(spacing: Spacing.xs) {
            TextField("Ask about your health", text: $draft, axis: .vertical)
                .lineLimit(1...4)
                .focused($focused)
                .padding(.horizontal, Spacing.m)
                .padding(.vertical, 10)
                .frame(minHeight: 44)
                .modifier(GlassCapsule())
            if !thinking && draft.isEmpty {
                Button {
                    if dictation.listening { dictation.stop() } else { dictation.text = ""; dictation.start() }
                } label: {
                    Image(systemName: dictation.listening ? "waveform" : "mic.fill")
                        .font(.body.weight(.bold))
                        .foregroundStyle(dictation.listening ? Palette.onInk : Palette.textPrimary)
                        .frame(width: 44, height: 44)
                        .background(dictation.listening ? Palette.ai : Palette.raised, in: Circle())
                        .symbolEffect(.variableColor, isActive: dictation.listening)
                }
                .accessibilityLabel(tr(dictation.listening ? "Stop listening" : "Talk"))
            }
            if thinking {
                Button { request?.cancel() } label: {
                    Image(systemName: "stop.fill")
                        .font(.body.weight(.bold))
                        .foregroundStyle(Palette.onInk)
                        .frame(width: 44, height: 44)
                        .background(Palette.ink, in: Circle())
                }
                .accessibilityLabel(tr("Stop"))
            } else {
                Button { send(draft) } label: {
                    Image(systemName: "arrow.up")
                        .font(.body.weight(.bold))
                        .foregroundStyle(canSend ? Palette.onInk : Palette.textTertiary)
                        .frame(width: 44, height: 44)
                        .background(canSend ? Palette.ink : Palette.raised, in: Circle())
                }
                .disabled(!canSend)
                .accessibilityLabel(tr("Send"))
            }
        }
    }

    /// Claude, ChatGPT or Gemini by name; for "Other", a friendly name from the
    /// model id ("nvidia/nemotron-3.5-super-vl:free" → Nemotron).
    private var assistantName: String {
        let p = AIStore.provider
        guard p == .compatible else { return p.title }
        return Self.friendlyName(AIStore.model(for: p)) ?? tr(p.title)
    }

    static func friendlyName(_ id: String) -> String? {
        let tail = id.split(separator: "/").last.map(String.init) ?? id
        let base = tail.split(separator: ":").first.map(String.init) ?? tail
        guard var word = base.split(whereSeparator: { $0 == "-" || $0 == "_" || $0 == "." || $0 == " " }).first.map(String.init),
              !word.isEmpty else { return nil }
        while let last = word.last, last.isNumber, word.count > 2 { word.removeLast() }
        let known: [String: String] = ["gpt": "ChatGPT", "chatgpt": "ChatGPT", "o": "ChatGPT", "claude": "Claude", "gemini": "Gemini",
                                       "gemma": "Gemma", "deepseek": "DeepSeek", "llama": "Llama", "qwen": "Qwen", "glm": "GLM",
                                       "mistral": "Mistral", "kimi": "Kimi", "grok": "Grok", "phi": "Phi", "nemotron": "Nemotron"]
        let key = word.lowercased()
        return known[key] ?? (key.prefix(1).uppercased() + key.dropFirst())
    }

    private var canSend: Bool { !thinking && !draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    private func send(_ text: String) {
        let text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty, !thinking else { return }
        guard let client = AIStore.client else { error = aiErrorText(AIError.notConfigured); return }
        focused = false
        draft = ""
        error = nil
        messages.append(AIMessage(role: .user, text: text))
        thinking = true
        let history = messages
        let system = CoachContext.systemPrompt(entries: entries) + "\n\n" + CoachMemory.promptLines
        request = Task {
            defer { thinking = false; request = nil }
            do {
                let reply = try await withThrowingTaskGroup(of: String.self) { group -> String in
                    group.addTask { try await client.complete(system: system, messages: history, maxTokens: 2500) }
                    group.addTask {
                        try await Task.sleep(nanoseconds: Self.timeout * 1_000_000_000)
                        throw CancellationError()
                    }
                    defer { group.cancelAll() }
                    guard let first = try await group.next() else { throw CancellationError() }
                    return first
                }
                messages.append(AIMessage(role: .assistant, text: CoachMemory.extract(reply).latinDigits))
            } catch {
                if Task.isCancelled { if !messages.isEmpty { self.error = tr("Stopped.") } }
                else if error is CancellationError || (error as? URLError)?.code == .timedOut {
                    self.error = tr("No answer after %lld seconds. The model may be busy or slow; try again, or pick another model in Settings > AI.", Int(Self.timeout))
                } else { self.error = aiErrorText(error) }
            }
        }
    }

    private func claim(_ kind: ClaimChip.Kind, _ text: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
            ClaimChip(kind: kind)
            Text(tr(text))
        }
    }
}

struct CoachBubble: View {
    let message: AIMessage
    var body: some View {
        let mine = message.role == .user
        HStack {
            if mine { Spacer(minLength: 48) }
            VStack(alignment: .leading, spacing: 4) {
            Text(verbatim: message.text.displayDigits)
                .font(.subheadline)
                .foregroundStyle(mine ? Palette.onInk : Palette.textPrimary)
                .textSelection(.enabled)
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(mine ? Palette.ink : Palette.surface,
                            in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                if !mine {
                    HStack(spacing: Spacing.m) {
                        Button { UIPasteboard.general.string = message.text } label: { Image(systemName: "doc.on.doc") }
                            .accessibilityLabel(tr("Copy"))
                        Button { CoachFeedback.rate(message, good: true) } label: { Image(systemName: "hand.thumbsup") }
                            .accessibilityLabel(tr("Good answer"))
                        Button { CoachFeedback.rate(message, good: false) } label: { Image(systemName: "hand.thumbsdown") }
                            .accessibilityLabel(tr("Bad answer"))
                    }
                    .font(.caption)
                    .foregroundStyle(.wText3)
                    .buttonStyle(.plain)
                    .padding(.leading, 6)
                }
                if !mine && message.text.hasForeignScript {
                    Label("This model mixed in another language. For better Arabic, pick another model in Settings > AI.", systemImage: "character.bubble")
                        .font(.caption).foregroundStyle(Palette.caution)
                }
            }
            if !mine { Spacer(minLength: 24) }
        }
    }
}

/// Seven-day numbers, computed locally. Works without any AI.
struct WeeklySummaryCard: View {
    let entries: [IntakeEntry]
    /// True while Coach is answering: the button shows that it's working.
    var busy = false
    let onAskCoach: () -> Void
    @AppStorage(SettingsKey.aiConnected) private var connected = false
    @AppStorage(SettingsKey.kcalGoal) private var kcalGoal = 2300.0
    @AppStorage(SettingsKey.proteinGoal) private var proteinGoal = 140.0
    @AppStorage(SettingsKey.waterGoal) private var waterGoal = 2500.0

    var body: some View {
        let cal = Fmt.calendar
        let start = cal.date(byAdding: .day, value: -6, to: cal.startOfDay(for: .now))!
        let week = entries.filter { $0.date >= start }
        let loggedDays = Set(week.filter { $0.kind == .meal }.map { cal.startOfDay(for: $0.date) }).count
        let meals = week.filter { $0.kind == .meal }
        let kcal = loggedDays > 0 ? meals.reduce(0) { $0 + $1.amount } / Double(loggedDays) : 0
        let protein = loggedDays > 0 ? meals.reduce(0) { $0 + ($1.protein ?? 0) } / Double(loggedDays) : 0
        let water = week.filter { $0.kind == .water }.reduce(0) { $0 + $1.amount } / 7
        let caffeine = week.filter { $0.kind == .caffeine }.reduce(0) { $0 + $1.amount } / 7

        Card {
            VStack(alignment: .leading, spacing: Spacing.s) {
                HStack {
                    CardTitle(title: "This week", symbol: "calendar", color: Palette.ai)
                    Spacer()
                    ClaimChip(kind: .measured)
                }
                if week.isEmpty {
                    PendingNote(text: "Log meals, water and caffeine and your weekly averages show up here.")
                } else {
                    HStack(spacing: Spacing.xs) {
                        StatTile(value: loggedDays > 0 ? Fmt.number(kcal) : nil, label: "kcal / day")
                        StatTile(value: loggedDays > 0 ? Fmt.grams(protein) : nil, label: "protein / day")
                        StatTile(value: Fmt.water(water), label: "water / day")
                    }
                    Text(summary(kcal: kcal, protein: protein, water: water, caffeine: caffeine, days: loggedDays))
                        .font(.footnote).foregroundStyle(.wText2)
                        .fixedSize(horizontal: false, vertical: true)
                }
                if connected && !week.isEmpty {
                    Button(action: onAskCoach) {
                        HStack(spacing: Spacing.xs) {
                            if busy { WateenSpinner(size: 18) } else { Image(systemName: "sparkles") }
                            Text(tr(busy ? "Writing your report…" : "Write my weekly report"))
                        }
                        .frame(maxWidth: .infinity)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.wSecondary)
                    .disabled(busy)
                    .padding(.top, Spacing.xxs)
                }
            }
        }
    }

    private func summary(kcal: Double, protein: Double, water: Double, caffeine: Double, days: Int) -> String {
        var parts: [String] = []
        if days > 0 {
            parts.append(tr("Meals logged on %lld of 7 days.", days))
            let diff = Int(kcal - kcalGoal)
            parts.append(abs(diff) < 100 ? tr("Calories on target.") : diff > 0 ? tr("Calories %lld over your goal on average.", abs(diff)) : tr("Calories %lld under your goal on average.", abs(diff)))
            if protein < proteinGoal * 0.85 { parts.append(tr("Protein below goal.")) }
        }
        parts.append(water >= waterGoal * 0.9 ? tr("Water on track.") : tr("Water %lld%% of goal.", Int(water / max(waterGoal, 1) * 100)))
        if caffeine > 0 { parts.append(tr("Caffeine about %lld mg a day.", Int(caffeine))) }
        return parts.joined(separator: " ")
    }
}

/// Simple wrapping row for chips.
struct FlowRow<Item: Hashable, Content: View>: View {
    let items: [Item]
    @ViewBuilder var content: (Item) -> Content

    var body: some View {
        FlowLayout(spacing: 8) {
            ForEach(items, id: \.self) { content($0) }
        }
    }
}

struct FlowLayout: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, rowH: CGFloat = 0, maxX: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > 0 && x + s.width > width { x = 0; y += rowH + spacing; rowH = 0 }
            x += s.width + spacing
            rowH = max(rowH, s.height)
            maxX = max(maxX, x - spacing)
        }
        return CGSize(width: min(maxX, width), height: y + rowH)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, rowH: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > bounds.minX && x + s.width > bounds.maxX { x = bounds.minX; y += rowH + spacing; rowH = 0 }
            v.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(s))
            x += s.width + spacing
            rowH = max(rowH, s.height)
        }
    }
}

extension String {
    /// Chinese, Japanese, Korean, Hebrew or Cyrillic letters: signs a weak model drifted.
    var hasForeignScript: Bool {
        unicodeScalars.contains { u in
            switch u.value {
            case 0x0400...0x04FF, 0x0590...0x05FF, 0x3040...0x30FF, 0x3400...0x4DBF, 0x4E00...0x9FFF, 0xAC00...0xD7AF: true
            default: false
            }
        }
    }
}


/// Thumbs up/down on answers, kept locally to tell which model works best for you.
enum CoachFeedback {
    static func rate(_ m: AIMessage, good: Bool) {
        UISelectionFeedbackGenerator().selectionChanged()
        let key = good ? "coach.feedback.good" : "coach.feedback.bad"
        UserDefaults.standard.set(UserDefaults.standard.integer(forKey: key) + 1, forKey: key)
        if !good { CoachMemory.add(tr("Prefers shorter, more specific answers")) }
    }
}

/// "Thinking… 12 s" with a note once the model is slow, so a long wait never
/// looks frozen (night 3: Coach sat on "Thinking…" for a minute).
struct ThinkingRow: View {
    @State private var start = Date.now
    var body: some View {
        TimelineView(.periodic(from: .now, by: 1)) { ctx in
            let secs = Int(ctx.date.timeIntervalSince(start))
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: Spacing.xs) {
                    WateenSpinner(size: 22)
                    Text(secs < 3 ? tr("Thinking…") : tr("Thinking… %lld s", secs)).font(.footnote).foregroundStyle(.wText2)
                        .monospacedDigit()
                }
                if secs >= 15 {
                    Text("The model is slow right now. It stops by itself after 45 seconds, or tap stop and try a faster model in Settings > AI.")
                        .font(.caption).foregroundStyle(.wText3).fixedSize(horizontal: false, vertical: true)
                }
            }
        }
        .accessibilityElement(children: .combine)
    }
}
