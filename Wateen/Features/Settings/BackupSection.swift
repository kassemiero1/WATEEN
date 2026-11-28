import SwiftUI
import UniformTypeIdentifiers

/// Settings > Backup: everything in one file in Files, and restore from it.
struct BackupSection: View {
    @Environment(\.modelContext) private var context
    @State private var includeRaw = false
    @State private var file: URL?
    @State private var working = false
    @State private var picking = false
    @State private var pendingRestore: URL?
    @State private var message: String?

    var body: some View {
        Section {
            Toggle("Include raw frame logs", isOn: $includeRaw)
            Button {
                working = true; message = nil
                do { file = try Backup.export(context: context, includeRaw: includeRaw) }
                catch { message = error.localizedDescription }
                working = false
            } label: {
                HStack { if working { ProgressView() }; Text("Make a backup") }
            }
            .disabled(working)
            if let file {
                ShareLink(item: file) { Label("Save \(file.lastPathComponent)", systemImage: "square.and.arrow.up") }
            }
            Button("Restore from a backup") { picking = true }
            if let message { Text(tr(message)).font(.footnote).foregroundStyle(.wText2) }
        } header: {
            Text("Backup")
        } footer: {
            Text("Your logs, saved foods, band data, imports and settings in one file. Save it to Files so a reinstall never loses anything. AI keys stay in the Keychain and aren't included.")
        }
        .fileImporter(isPresented: $picking, allowedContentTypes: [.zip]) { r in
            if case .success(let url) = r { pendingRestore = url }
        }
        .confirmationDialog("Replace everything on this iPhone with the backup?",
                            isPresented: Binding(get: { pendingRestore != nil }, set: { if !$0 { pendingRestore = nil } }),
                            titleVisibility: .visible) {
            Button("Restore", role: .destructive) {
                guard let url = pendingRestore else { return }
                do {
                    let m = try Backup.restore(from: url, context: context)
                    message = String(localized: "Restored the backup from \(m.created.formatted(date: .abbreviated, time: .shortened)).")
                    BandInsights.shared.refresh()
                } catch {
                    message = error.localizedDescription
                }
                pendingRestore = nil
            }
        } message: {
            Text("Logs, foods, band data and settings are replaced. This can't be undone.")
        }
    }
}
