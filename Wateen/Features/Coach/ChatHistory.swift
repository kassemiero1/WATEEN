import SwiftUI
import WateenCore

// MARK: - Coach chat history (WHOOP-121 "Chat History")
//
// Every Coach conversation is kept on this iPhone (Application Support/coach-chats.json,
// included in backups). Photos aren't kept, only the words. Nothing is sent anywhere:
// a chat goes to your own AI only when you send a message in it, as before.

struct ChatSession: Codable, Identifiable, Hashable {
    var id = UUID()
    var started = Date.now
    var updated = Date.now
    var messages: [AIMessage] = []

    /// The first thing you asked, as the chat's name.
    var title: String {
        let first = messages.first { $0.role == .user }?.text ?? ""
        let line = first.split(separator: "\n").first.map(String.init) ?? first
        return line.isEmpty ? tr("Photo") : line
    }

    static func == (a: ChatSession, b: ChatSession) -> Bool { a.id == b.id && a.updated == b.updated }
    func hash(into h: inout Hasher) { h.combine(id) }
}

@MainActor
final class ChatStore: ObservableObject {
    static let shared = ChatStore()
    static let fileName = "coach-chats.json"
    private static let keep = 100

    @Published private(set) var sessions: [ChatSession] = []

    private var url: URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: base, withIntermediateDirectories: true)
        return base.appendingPathComponent(Self.fileName)
    }

    private init() { load() }

    func load() {
        let dec = JSONDecoder(); dec.dateDecodingStrategy = .iso8601
        sessions = (try? Data(contentsOf: url)).flatMap { try? dec.decode([ChatSession].self, from: $0) } ?? []
    }

    /// Saves a chat's messages under its id (newest chat first). Empty chats aren't kept.
    func save(id: UUID, messages: [AIMessage]) {
        guard !messages.isEmpty, !DemoMode.isOn else { return }
        let words = messages.map { m -> AIMessage in
            var c = AIMessage(role: m.role, text: m.text)
            c.id = m.id
            return c
        }
        var s = sessions.first { $0.id == id } ?? ChatSession(id: id)
        s.messages = words
        s.updated = .now
        sessions.removeAll { $0.id == id }
        sessions.insert(s, at: 0)
        sessions = Array(sessions.prefix(Self.keep))
        write()
    }

    func delete(_ id: UUID) {
        sessions.removeAll { $0.id == id }
        write()
    }

    func deleteAll() {
        sessions = []
        write()
    }

    private func write() {
        let enc = JSONEncoder(); enc.dateEncodingStrategy = .iso8601
        if let data = try? enc.encode(sessions) {
            try? data.write(to: url, options: [.atomic, .completeFileProtection])
        }
    }
}

/// My memory > Chat History: past chats, newest first. Tap one to read it and carry on.
struct ChatHistoryView: View {
    @ObservedObject private var store = ChatStore.shared
    @State private var confirmClear = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                if store.sessions.isEmpty {
                    Text("Your chats with Coach will show here.")
                        .font(.system(size: 16)).foregroundStyle(.wText2).padding(.top, 8)
                }
                ForEach(groups, id: \.0) { title, items in
                    Text(title).homeCaps(12, color: Palette.textSecondary).padding(.top, 14)
                    ForEach(items) { s in
                        NavigationLink { CoachView(resume: s) } label: { row(s) }
                            .buttonStyle(.plain)
                            .contextMenu {
                                Button(tr("Delete"), systemImage: "trash", role: .destructive) { store.delete(s.id) }
                            }
                    }
                }
                if !store.sessions.isEmpty {
                    Text("Chats stay on this iPhone and are included in backups. Long-press a chat to delete it.")
                        .font(.footnote).foregroundStyle(.wText2).padding(.top, 16)
                    WOutlinedPill(title: "Delete all chats", color: Palette.alert) { confirmClear = true }
                        .padding(.top, 6)
                }
            }
            .padding(.horizontal, 20).padding(.top, 12).padding(.bottom, 40)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .principal) { Text("Chat history").homeCaps(15) } }
        .confirmationDialog(tr("Delete all chats?"), isPresented: $confirmClear, titleVisibility: .visible) {
            Button(tr("Delete all chats"), role: .destructive) { store.deleteAll() }
        } message: {
            Text("What Coach remembers about you stays.")
        }
    }

    /// Today, Yesterday, then by date.
    private var groups: [(String, [ChatSession])] {
        let cal = Fmt.calendar
        var out: [(String, [ChatSession])] = []
        for s in store.sessions {
            let title = cal.isDateInToday(s.updated) ? tr("Today")
                : cal.isDateInYesterday(s.updated) ? tr("Yesterday")
                : Fmt.format(s.updated, .dateTime.weekday(.wide).day().month(.wide))
            if let i = out.firstIndex(where: { $0.0 == title }) { out[i].1.append(s) } else { out.append((title, [s])) }
        }
        return out
    }

    private func row(_ s: ChatSession) -> some View {
        HStack(spacing: 14) {
            VStack(alignment: .leading, spacing: 5) {
                Text(s.title).font(.system(size: 17, weight: .medium)).foregroundStyle(.wText).lineLimit(2)
                    .multilineTextAlignment(.leading)
                Text(tr(s.messages.count == 1 ? "%lld message" : "%lld messages", s.messages.count) + " · " + Fmt.time(s.updated))
                    .font(.system(size: 14)).foregroundStyle(.wText2)
            }
            Spacer(minLength: 8)
            Image(systemName: "chevron.forward").font(.system(size: 14, weight: .semibold)).foregroundStyle(.wText2)
                .flipsForRightToLeftLayoutDirection(true)
        }
        .padding(.horizontal, 20).padding(.vertical, 16)
        .background(MemoryStyle.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        .contentShape(Rectangle())
    }
}
