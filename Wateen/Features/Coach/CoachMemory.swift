import AVFoundation
import Speech
import SwiftUI

/// What Coach remembers about you: short facts and goals, kept only on this iPhone.
enum CoachMemory {
    static let key = "coach.memory"

    static var items: [String] {
        get { UserDefaults.standard.stringArray(forKey: key) ?? [] }
        set { UserDefaults.standard.set(Array(newValue.suffix(40)), forKey: key) }
    }

    static func add(_ fact: String) {
        let f = fact.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !f.isEmpty, !items.contains(where: { $0.caseInsensitiveCompare(f) == .orderedSame }) else { return }
        items.append(f)
    }

    /// Lines for the system prompt.
    static var promptLines: String {
        let list = items
        let memory = list.isEmpty ? "Nothing yet." : list.map { "- " + $0 }.joined(separator: "\n")
        return """
        What you remember about this person (from earlier chats; they can edit it in Profile > My memory):
        \(memory)
        Memory rule: when the person tells you a lasting goal, preference or fact about themselves (not a one-off), end your reply with one line per fact in the form [remember: short fact]. Never repeat facts already listed.
        """
    }

    /// Saves [remember: …] lines and returns the reply without them.
    static func extract(_ reply: String) -> String {
        var kept: [String] = []
        for line in reply.components(separatedBy: "\n") {
            let t = line.trimmingCharacters(in: .whitespaces)
            if t.lowercased().hasPrefix("[remember:"), t.hasSuffix("]") {
                add(String(t.dropFirst("[remember:".count).dropLast()))
            } else {
                kept.append(line)
            }
        }
        return kept.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

/// My memory, laid out like WHOOP's (WHOOP-121/122): a short intro, "Share something new"
/// by typing or talking, then what Coach remembers as cards. Long-press a card to delete it.
struct CoachMemoryView: View {
    @State private var items = CoachMemory.items
    @State private var draft = ""
    @State private var typing = false
    @StateObject private var dictation = Dictation()
    @FocusState private var focused: Bool

    var body: some View { bodyCore.featureIntro(.cm) }

    @ViewBuilder private var bodyCore: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text("Shape your Wateen experience.").font(.system(size: 26, weight: .semibold)).foregroundStyle(.wText)
                Text("Help Coach understand you better.").font(.system(size: 17)).foregroundStyle(.wText2).padding(.top, 6)

                VStack(alignment: .leading, spacing: 16) {
                    HStack(spacing: 12) {
                        Image(systemName: "sparkles").font(.system(size: 19)).foregroundStyle(Palette.ai).accessibilityHidden(true)
                        Text("Share something new").font(.system(size: 18, weight: .medium)).foregroundStyle(.white)
                    }
                    if typing || !draft.isEmpty {
                        HStack(spacing: 10) {
                            TextField(tr("Add something Coach should know"), text: $draft, axis: .vertical)
                                .lineLimit(1...4).focused($focused)
                                .padding(12)
                                .background(.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                            Button { add(draft) } label: { Text("Add").homeCaps(12, color: .black).padding(.horizontal, 14).frame(minHeight: 40).background(.white, in: Capsule()) }
                                .buttonStyle(.plain)
                                .disabled(draft.trimmingCharacters(in: .whitespaces).isEmpty)
                        }
                    }
                    if dictation.listening {
                        Text(dictation.text.isEmpty ? tr("Listening…") : dictation.text).font(.system(size: 15)).foregroundStyle(.white.opacity(0.75))
                    }
                    if let f = dictation.failed { Text(f).font(.footnote).foregroundStyle(.white.opacity(0.75)) }
                    HStack(spacing: 12) {
                        pill(typing ? "Hide" : "Text", "keyboard", lit: false) { typing.toggle(); focused = typing }
                        pill(dictation.listening ? "Stop" : "Talk", dictation.listening ? "stop.fill" : "mic", lit: true) {
                            if dictation.listening { dictation.stop() } else { dictation.text = ""; dictation.start() }
                        }
                    }
                }
                .padding(20)
                .background(LinearGradient(colors: [Color(hex: 0x2A2A48), Color(hex: 0x273544)], startPoint: .leading, endPoint: .trailing),
                            in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(Color(hex: 0x4A47A0).opacity(0.7), lineWidth: 1.5))
                .padding(.top, 24)

                HStack(spacing: 14) {
                    Text("Timeline").font(.system(size: 17, weight: .medium)).foregroundStyle(.black)
                        .padding(.horizontal, 18).frame(minHeight: 40).background(.white, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    Spacer()
                    Text(tr(items.count == 1 ? "%lld memory" : "%lld memories", items.count)).font(.system(size: 15)).foregroundStyle(.wText2)
                }
                .padding(.top, 30)

                if items.isEmpty {
                    Text("Nothing yet. Tell Coach your goals and it will remember them.")
                        .font(.system(size: 16)).foregroundStyle(.wText2).padding(.top, 18)
                }
                VStack(spacing: 12) {
                    ForEach(items.reversed(), id: \.self) { item in
                        Text(item).font(.system(size: 17)).foregroundStyle(.white)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(20)
                            .background(LinearGradient(colors: [Color(hex: 0x252A4A), Color(hex: 0x1C2638)], startPoint: .topLeading, endPoint: .bottomTrailing),
                                        in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                            .contextMenu {
                                Button(tr("Delete"), systemImage: "trash", role: .destructive) {
                                    var all = items; all.removeAll { $0 == item }; CoachMemory.items = all; items = all
                                }
                            }
                    }
                }
                .padding(.top, 16)

                Text("Coach saves your goals and lasting facts you share in chat, and uses them in every answer. It stays on this iPhone and is sent only to your own AI. Long-press a memory to delete it.")
                    .font(.footnote).foregroundStyle(.wText2).padding(.top, 20)
            }
            .padding(.horizontal, 20).padding(.top, 16).padding(.bottom, 40)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .principal) { Text("My memory").homeCaps(15) } }
        .onChange(of: dictation.listening) { was, now in
            if was && !now { add(dictation.text) }
        }
        .onDisappear { dictation.stop() }
    }

    private func add(_ text: String) {
        CoachMemory.add(text); draft = ""; items = CoachMemory.items
        typing = false; focused = false
    }

    private func pill(_ title: String, _ symbol: String, lit: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: symbol).font(.system(size: 17)).foregroundStyle(lit ? Color(hex: 0x8C9BFF) : .white)
                Text(tr(title)).homeCaps(14, color: .white)
            }
            .frame(maxWidth: .infinity, minHeight: 52)
            .background(lit ? AnyShapeStyle(LinearGradient(colors: [Color(hex: 0x3B3D6E), Color(hex: 0x34506A)], startPoint: .leading, endPoint: .trailing))
                            : AnyShapeStyle(Color(hex: 0x3F4452)), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(lit ? Color(hex: 0x5B57C8) : .white.opacity(0.12), lineWidth: 1))
        }
        .buttonStyle(.plain)
    }
}

/// Hold-to-talk dictation for Coach (on-device when the iPhone supports it).
@MainActor
final class Dictation: ObservableObject {
    @Published private(set) var listening = false
    @Published var text = ""
    @Published private(set) var failed: String?

    private let engine = AVAudioEngine()
    private var request: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?

    func start() {
        failed = nil
        SFSpeechRecognizer.requestAuthorization { status in
            Task { @MainActor in
                guard status == .authorized else { self.failed = tr("Allow speech recognition in iPhone Settings to talk to Coach."); return }
                self.begin()
            }
        }
    }

    private func begin() {
        let locale = Locale(identifier: AppLanguage.isArabic ? "ar-SA" : "en-US")
        guard let recognizer = SFSpeechRecognizer(locale: locale), recognizer.isAvailable else {
            failed = tr("Speech recognition isn't available right now."); return
        }
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.record, mode: .measurement, options: .duckOthers)
            try session.setActive(true, options: .notifyOthersOnDeactivation)
            let req = SFSpeechAudioBufferRecognitionRequest()
            req.shouldReportPartialResults = true
            if recognizer.supportsOnDeviceRecognition { req.requiresOnDeviceRecognition = true }
            request = req
            let input = engine.inputNode
            input.removeTap(onBus: 0)
            input.installTap(onBus: 0, bufferSize: 1024, format: input.outputFormat(forBus: 0)) { buffer, _ in req.append(buffer) }
            engine.prepare()
            try engine.start()
            listening = true
            task = recognizer.recognitionTask(with: req) { result, error in
                Task { @MainActor in
                    if let result { self.text = result.bestTranscription.formattedString }
                    if error != nil || (result?.isFinal ?? false) { self.stop() }
                }
            }
        } catch {
            failed = tr("The microphone couldn't start.")
            stop()
        }
    }

    func stop() {
        guard listening || task != nil else { return }
        engine.stop()
        engine.inputNode.removeTap(onBus: 0)
        request?.endAudio()
        task?.cancel()
        task = nil; request = nil
        listening = false
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }
}
