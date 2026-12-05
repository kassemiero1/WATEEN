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

struct CoachMemoryView: View {
    @State private var items = CoachMemory.items
    @State private var draft = ""

    var body: some View { bodyCore.featureIntro(.cm) }

    @ViewBuilder private var bodyCore: some View {
        List {
            Section {
                HStack {
                    TextField(tr("Add something Coach should know"), text: $draft)
                    Button(tr("Add")) { CoachMemory.add(draft); draft = ""; items = CoachMemory.items }
                        .disabled(draft.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            } footer: {
                Text("Coach saves your goals and lasting facts you share in chat, and uses them in every answer. It stays on this iPhone and is sent only to your own AI.")
            }
            Section {
                if items.isEmpty {
                    Text("Nothing yet. Tell Coach your goals and it will remember them.").foregroundStyle(.secondary)
                }
                ForEach(items, id: \.self) { Text($0) }
                    .onDelete { idx in var all = items; all.remove(atOffsets: idx); CoachMemory.items = all; items = all }
            }
        }
        .navigationTitle(tr("My memory"))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { if !items.isEmpty { EditButton() } }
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
