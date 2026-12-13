import SwiftData
import SwiftUI
import WateenCore

/// WHOOP's Daily Outlook row under My Day (recordings 11-27-22, 11-43-05): a warm
/// gradient row with a sun for today, "Day In Review" with a moon for an earlier day.
struct OutlookRow: View {
    let review: Bool

    var body: some View {
        let first = (UserDefaults.standard.string(forKey: SettingsKey.name) ?? "").split(separator: " ").first.map(String.init)
        let title = review
            ? (first.map { tr("%@'s Day In Review", $0) } ?? tr("Day In Review"))
            : (first.map { tr("%@'s Daily Outlook", $0) } ?? tr("Daily Outlook"))
        HStack(spacing: 10) {
            Image(systemName: review ? "moon" : "sun.max").font(.w(17)).foregroundStyle(.wText)
            Text(verbatim: title).font(.w(15.5, .medium)).foregroundStyle(.wText).lineLimit(1)
            Spacer()
            Image(systemName: "chevron.forward").font(.w(15, .medium)).foregroundStyle(.wText2)
        }
        .padding(.horizontal, 16).frame(minHeight: 46)
        .background {
            RoundedRectangle(cornerRadius: 12, style: .continuous).fill(review
                ? AnyShapeStyle(WCardFill())
                : AnyShapeStyle(LinearGradient(colors: [Color(light: 0xE9DCC6, dark: 0x6E604E), Color(light: 0xD5DCE3, dark: 0x3A434B)],
                                               startPoint: .leading, endPoint: .trailing)))
        }
        .accessibilityElement(children: .combine)
    }
}

/// The outlook itself: written by the person's own AI from their numbers, once a
/// day, and kept. Without an AI connected it says so; nothing is made up on the phone.
struct DailyOutlookView: View {
    /// An earlier day for "Day In Review"; nil for today's outlook.
    var past: PastDay? = nil
    @Query(sort: \IntakeEntry.date) private var entries: [IntakeEntry]
    @AppStorage(SettingsKey.aiConnected) private var connected = false
    @State private var outlook: Outlook?
    @State private var working = false
    @State private var error: String?
    @State private var committed: Set<String> = []

    struct Outlook: Codable {
        var headline: String
        var summary: String
        var moves: [Item]
        var commits: [String]
        struct Item: Codable, Hashable { var title: String; var detail: String }
    }

    private var day: Date { past?.label ?? BandInsights.shared.dayLabel }
    private var key: String { "outlook.\(past == nil ? "today" : "review").\(Int(day.timeIntervalSince1970))" }
    private var commitKey: String { "outlook.commits.\(Int(day.timeIntervalSince1970))" }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                if let o = outlook {
                    Text(verbatim: o.headline.displayDigits).font(.w(26, .semibold)).foregroundStyle(.wText)
                        .fixedSize(horizontal: false, vertical: true)
                    Text(verbatim: o.summary.displayDigits).font(.w(16)).foregroundStyle(.wBody)
                        .fixedSize(horizontal: false, vertical: true)
                    if !o.moves.isEmpty {
                        Text(past == nil ? "Movement for today" : "How you moved").homeCaps(12).padding(.top, 8)
                        ForEach(o.moves, id: \.self) { m in
                            VStack(alignment: .leading, spacing: 6) {
                                Text(verbatim: m.title.displayDigits).font(.w(16, .semibold)).foregroundStyle(.wText)
                                Text(verbatim: m.detail.displayDigits).font(.w(14.5)).foregroundStyle(.wBody)
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                            .padding(16).frame(maxWidth: .infinity, alignment: .leading)
                            .background(WCardFill(), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                    }
                    if past == nil && !o.commits.isEmpty {
                        Text("Commit to today").homeCaps(12).padding(.top, 8)
                        ForEach(o.commits, id: \.self) { c in commitCard(c) }
                    }
                    HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
                        ClaimChip(kind: .estimate)
                        Text("Written by your AI from your own numbers. It isn't medical advice.")
                            .font(.w(.caption)).foregroundStyle(.wText3)
                    }
                    .padding(.top, 8)
                } else if !connected {
                    Text("Connect your AI and it will write your outlook each morning from your recovery, sleep and plans.")
                        .font(.w(16)).foregroundStyle(.wBody).fixedSize(horizontal: false, vertical: true)
                    NavigationLink { AISettingsView() } label: { Text("Connect AI").frame(maxWidth: .infinity) }
                        .buttonStyle(.wPrimary)
                } else if let error {
                    Text(error).font(.w(.footnote)).foregroundStyle(Palette.alert)
                    Button(tr("Try again")) { Task { await generate() } }.buttonStyle(.wPrimary)
                } else {
                    HStack(spacing: 10) { ProgressView(); Text("Writing…").font(.w(15)).foregroundStyle(.wText2) }
                        .frame(maxWidth: .infinity, minHeight: 120)
                }
            }
            .padding(.horizontal, 16).padding(.top, 12).padding(.bottom, 40)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .principal) {
                Text(past == nil ? tr("Daily Outlook") : tr("Day In Review")).homeCaps(14).accessibilityAddTraits(.isHeader)
            }
        }
        .task {
            committed = Set(UserDefaults.standard.stringArray(forKey: commitKey) ?? [])
            if let d = UserDefaults.standard.data(forKey: key), let o = try? JSONDecoder().decode(Outlook.self, from: d) {
                outlook = o
            } else if connected {
                await generate()
            }
        }
    }

    private func commitCard(_ text: String) -> some View {
        let on = committed.contains(text)
        return HStack(spacing: 12) {
            Text(verbatim: text.displayDigits).font(.w(15)).foregroundStyle(.wText)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 8)
            Button {
                if on { committed.remove(text) } else { committed.insert(text) }
                UserDefaults.standard.set(Array(committed), forKey: commitKey)
            } label: {
                Text(on ? tr("Committed") : tr("Commit")).homeCaps(10.5, color: on ? Palette.onInk : Palette.textPrimary)
                    .padding(.horizontal, 12).frame(height: 32)
                    .background(on ? AnyShapeStyle(Palette.recoveryHigh) : AnyShapeStyle(Palette.textPrimary.opacity(0.1)), in: Capsule())
            }
            .buttonStyle(.plain)
            .sensoryFeedback(.success, trigger: on)
        }
        .padding(16)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    /// Facts about an earlier day, from what was stored, for the review.
    private var pastFacts: String {
        guard let p = past else { return "" }
        var lines = ["Day: \(p.label.formatted(date: .complete, time: .omitted))"]
        if let r = p.recoveryValue { lines.append("Recovery: \(r)%") }
        if let s = p.sleepPercent { lines.append("Sleep performance: \(s)%") }
        if let n = p.night { lines.append("Slept \(Int(n.asleepMinutes)) minutes, \(n.inBed.formatted(date: .omitted, time: .shortened)) to \(n.outOfBed.formatted(date: .omitted, time: .shortened))") }
        if let s = p.strainValue { lines.append("Day strain: \(String(format: "%.1f", s)) of 21") }
        for w in p.workouts {
            lines.append("Activity \(w.start.formatted(date: .omitted, time: .shortened))-\(w.end.formatted(date: .omitted, time: .shortened)): strain \(String(format: "%.1f", w.strain)), avg HR \(Int(w.avgHR))")
        }
        if let k = p.kcal { lines.append("Calories burned: \(Int(k))") }
        if let st = p.steps { lines.append("Steps: \(st)") }
        return lines.joined(separator: "\n")
    }

    private func generate() async {
        guard let client = AIStore.client, !working else { return }
        working = true; error = nil
        defer { working = false }
        let lang = AppLanguage.isArabic ? "Saudi Arabic, with Western digits (0-9)" : "English"
        let ask = past == nil ? """
            Write today's Daily Outlook for this person from their numbers in your context: how ready they are, \
            what kind of day their body is set up for, and how to move today. Reply in \(lang), in exactly this form:
            HEADLINE: one short line
            SUMMARY: two or three sentences
            MOVE: title | one or two sentences (two or three of these, matched to today's recovery and strain target)
            COMMIT: one small thing to commit to today (two of these)
            """ : """
            Write a short Day In Review of this earlier day, using only these stored numbers:
            \(pastFacts)
            Reply in \(lang), in exactly this form:
            HEADLINE: one short line
            SUMMARY: two or three sentences on how the day went
            MOVE: title | one sentence on an activity or the day's load (one per activity, at most three)
            """
        do {
            let system = CoachContext.systemPrompt(entries: entries) + "\n\n" + CoachMemory.promptLines
            let reply = try await client.complete(system: system, messages: [AIMessage(role: .user, text: ask)], maxTokens: 1500)
            let o = Self.parse(reply.latinDigits)
            guard !o.headline.isEmpty || !o.summary.isEmpty else { error = tr("The AI's answer couldn't be read. Try again."); return }
            outlook = o
            if let d = try? JSONEncoder().encode(o) { UserDefaults.standard.set(d, forKey: key) }
        } catch {
            self.error = aiErrorText(error)
        }
    }

    static func parse(_ reply: String) -> Outlook {
        var o = Outlook(headline: "", summary: "", moves: [], commits: [])
        for raw in reply.components(separatedBy: "\n") {
            let line = raw.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: "**", with: "")
            func value(_ tag: String) -> String? {
                guard line.uppercased().hasPrefix(tag + ":") else { return nil }
                return String(line.dropFirst(tag.count + 1)).trimmingCharacters(in: .whitespaces)
            }
            if let v = value("HEADLINE") { o.headline = v }
            else if let v = value("SUMMARY") { o.summary = v }
            else if let v = value("MOVE") {
                let parts = v.split(separator: "|", maxSplits: 1).map { $0.trimmingCharacters(in: .whitespaces) }
                o.moves.append(.init(title: parts.first ?? v, detail: parts.count > 1 ? parts[1] : ""))
            } else if let v = value("COMMIT") { o.commits.append(v) }
            else if !line.isEmpty, o.summary.isEmpty == false, o.moves.isEmpty { o.summary += " " + line }
        }
        return o
    }
}
