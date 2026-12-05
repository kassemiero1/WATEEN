import SwiftData
import SwiftUI
import UIKit

/// Settings > Claude: send a summary of your data to the Claude app, and set up
/// your own connector so Claude can read Wateen in any chat.
struct ClaudeSection: View {
    @Environment(\.modelContext) private var context
    @AppStorage(ClaudeConnector.lastSyncKey) private var lastSync = 0.0
    @AppStorage(ClaudeConnector.serverKey) private var server = ""
    @State private var range = 7
    @State private var summary = ""
    @State private var copied = false

    private var status: String {
        guard ClaudeConnector.isSetUp else { return tr("Not set up") }
        guard lastSync > 0 else { return tr("Not synced yet") }
        return tr("Synced %@", Fmt.relative(Date(timeIntervalSince1970: lastSync)))
    }

    var body: some View {
        Section {
            Picker("Summary length", selection: $range) {
                Text("Last 7 days").tag(7)
                Text("Last 30 days").tag(30)
            }
            .pickerStyle(.segmented)
            ShareLink(item: summary, preview: SharePreview(tr("My Wateen data"))) {
                Label("Ask Claude about my data", systemImage: "bubble.left.and.text.bubble.right")
            }
            .disabled(summary.isEmpty)
            Button {
                UIPasteboard.general.string = summary
                copied = true
            } label: {
                Label(tr(copied ? "Copied" : "Copy summary"), systemImage: copied ? "checkmark" : "doc.on.doc")
            }
            .disabled(summary.isEmpty)
            NavigationLink { ClaudeConnectorView() } label: {
                HStack {
                    Label("Claude connector", systemImage: "point.3.connected.trianglepath.dotted")
                    Spacer()
                    Text(status).foregroundStyle(.secondary)
                }
            }
        } header: {
            Text("Claude")
        } footer: {
            Text("Ask Claude opens the share sheet: pick the Claude app and your summary starts a new chat on your Claude subscription. The connector lets Claude read your data in any chat.")
        }
        .task(id: range) {
            summary = ClaudeExport.text(context: context, days: range)
            copied = false
        }
    }
}

/// Setting up your own Claude connector, step by step.
struct ClaudeConnectorView: View {
    @Environment(\.modelContext) private var context
    @AppStorage(ClaudeConnector.serverKey) private var server = ""
    @AppStorage(ClaudeConnector.autoKey) private var autoSync = true
    @AppStorage(ClaudeConnector.lastSyncKey) private var lastSync = 0.0
    @State private var key = ClaudeConnector.key
    @State private var working = false
    @State private var message: String?
    @State private var failed = false
    @State private var copiedKey = false
    @State private var copiedLink = false
    @State private var confirmNewKey = false
    @State private var confirmDelete = false

    var body: some View {
        Form {
            Section {
                step(1, "Make a free Cloudflare account and create the Wateen worker. The guide walks you through it on your iPhone.")
                step(2, "Copy your private key below into the worker as WATEEN_KEY, then paste the worker's address here.")
                step(3, "Tap Sync now, then add the connector link in Claude.")
                Link(destination: ClaudeConnector.guideURL) {
                    Label("Open the setup guide", systemImage: "book")
                }
            } header: {
                Text("How it works")
            }

            Section {
                Text(verbatim: key)
                    .font(.footnote.monospaced())
                    .textSelection(.enabled)
                    .environment(\.layoutDirection, .leftToRight)
                Button {
                    UIPasteboard.general.string = key
                    copiedKey = true
                } label: {
                    Label(tr(copiedKey ? "Copied" : "Copy key"), systemImage: copiedKey ? "checkmark" : "doc.on.doc")
                }
                Button("Make a new key", role: .destructive) { confirmNewKey = true }
            } header: {
                Text("Your private key")
            } footer: {
                Text("Anyone with this key can read your data, so keep it to yourself. It stays in this iPhone's Keychain and isn't in backups.")
            }

            Section {
                TextField("https://wateen.yourname.workers.dev", text: $server)
                    .keyboardType(.URL)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .environment(\.layoutDirection, .leftToRight)
                Toggle("Sync automatically", isOn: $autoSync)
                Button {
                    Task { await run { try await ClaudeConnector.sync(context: context) } success: { tr("Synced the last %lld days.", ClaudeConnector.syncDays) } }
                } label: {
                    HStack { if working { ProgressView() }; Text("Sync now") }
                }
                .disabled(working || server.isEmpty)
                if let message {
                    Text(message).font(.footnote).foregroundStyle(failed ? Palette.alert : Color.secondary)
                } else if lastSync > 0 {
                    Text(tr("Last synced %@", Fmt.relative(Date(timeIntervalSince1970: lastSync)))).font(.footnote).foregroundStyle(.secondary)
                }
            } header: {
                Text("Your server")
            } footer: {
                Text("Wateen sends the last 90 days of sleep, recovery, strain, food, workouts and journal when you open or leave the app, at most every 30 minutes.")
            }

            if let link = ClaudeConnector.connectorLink.flatMap({ server.isEmpty ? nil : $0 }) {
                Section {
                    Text(verbatim: link)
                        .font(.footnote.monospaced())
                        .textSelection(.enabled)
                        .environment(\.layoutDirection, .leftToRight)
                    Button {
                        UIPasteboard.general.string = link
                        copiedLink = true
                    } label: {
                        Label(tr(copiedLink ? "Copied" : "Copy connector link"), systemImage: copiedLink ? "checkmark" : "doc.on.doc")
                    }
                } header: {
                    Text("Add to Claude")
                } footer: {
                    Text("In Claude, open Settings, then Connectors, then Add custom connector. Name it Wateen and paste this link. The key is part of the link, so keep it private.")
                }

                Section {
                    Button("Delete my data from the server", role: .destructive) { confirmDelete = true }
                        .disabled(working)
                }
            }
        }
        .navigationTitle("Claude connector")
        .navigationBarTitleDisplayMode(.inline)
        .confirmationDialog("Make a new key?", isPresented: $confirmNewKey, titleVisibility: .visible) {
            Button("Make a new key", role: .destructive) {
                ClaudeConnector.replaceKey()
                key = ClaudeConnector.key
                copiedKey = false; copiedLink = false
                message = tr("New key made. Put it in WATEEN_KEY on Cloudflare, sync again and update the link in Claude.")
                failed = false
            }
        } message: {
            Text("The old key and connector link stop working.")
        }
        .confirmationDialog("Delete your data from the server?", isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("Delete", role: .destructive) {
                autoSync = false
                Task { await run { try await ClaudeConnector.deleteFromServer() } success: { tr("Deleted. Automatic sync is off until you turn it back on.") } }
            }
        } message: {
            Text("Claude can't read your Wateen data until you sync again. Your data on this iPhone stays.")
        }
    }

    private func step(_ n: Int, _ text: LocalizedStringKey) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 10) {
            Text(verbatim: Fmt.number(n)).font(.subheadline.weight(.semibold)).foregroundStyle(Palette.brand)
            Text(text).font(.subheadline)
        }
    }

    private func run(_ action: () async throws -> Void, success: () -> String) async {
        working = true; message = nil
        do { try await action(); message = success(); failed = false }
        catch { message = error.localizedDescription; failed = true }
        working = false
    }
}
