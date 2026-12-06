import SwiftUI
import WateenCore

// MARK: - Settings, laid out like WHOOP's (WHOOP-130/131)
//
// SETTINGS with X: ACCOUNT & SETTINGS (My account, Device settings, App settings,
// Privacy settings), SUPPORT (Tutorials, About), then the app version. App settings
// lists WHOOP's rows first, then Wateen's own. There's no Logout: Wateen has no account.

struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                SettingsHeader(title: "Account & settings")
                VStack(spacing: 12) {
                    SettingsRow(title: "My account", symbol: "person.crop.circle") { SettingsForm(page: .account) }
                    SettingsRow(title: "Device settings", symbol: "applewatch.radiowaves.left.and.right") { BandView() }
                    SettingsRow(title: "App settings", symbol: "list.clipboard") { AppSettingsView() }
                    SettingsRow(title: "Privacy settings", symbol: "eye") { PrivacySettingsView() }
                }
                SettingsHeader(title: "Support").padding(.top, 36)
                VStack(spacing: 12) {
                    SettingsRow(title: "Tutorials", symbol: "graduationcap") { TutorialsView() }
                    SettingsRow(title: "About", detail: "Version, install and demo data", symbol: "info.circle") { SettingsForm(page: .about) }
                }
                Text(tr("App version: %@ (build %@)", Self.version, Self.build))
                    .homeCaps(12).frame(maxWidth: .infinity).padding(.top, 44)
            }
            .padding(.horizontal, 20).padding(.top, 20).padding(.bottom, 40)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) {
                Button { dismiss() } label: { Image(systemName: "xmark").font(.system(size: 17, weight: .semibold)) }
                    .accessibilityLabel(tr("Close"))
            }
            ToolbarItem(placement: .principal) { Text("Settings").homeCaps(15) }
        }
        .tint(.wText)
    }

    static var version: String { (Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "—") }
    static var build: String { (Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "—") }
}

struct AppSettingsView: View {
    @AppStorage(SettingsKey.aiConnected) private var aiConnected = false

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                SettingsRow(title: "Activity settings", detail: "Heart rate zones", symbol: "figure.run") { HeartZonesView() }
                SettingsRow(title: "AI settings", detail: aiConnected ? AIStore.provider.title : "Not connected", symbol: "sparkles") { AISettingsView() }
                SettingsRow(title: "Data export", symbol: "square.and.arrow.up") { SettingsForm(page: .export) }
                SettingsRow(title: "Integrations", detail: "WHOOP, Apple Health, Claude", symbol: "arrow.triangle.2.circlepath") { SettingsForm(page: .integrations) }
                SettingsRow(title: "Journal", symbol: "book.closed") { JournalSettingsView() }
                SettingsRow(title: "Notifications", symbol: "bell") { SettingsForm(page: .notifications) }
                SettingsRow(title: "Language preferences", symbol: "globe") { SettingsForm(page: .language) }
                SettingsRow(title: "Hormonal insights", symbol: "calendar") { SettingsForm(page: .hormonal) }
                SettingsRow(title: "Hide metrics", symbol: "eye.slash") { HideMetricsView() }
                SettingsRow(title: "Band alerts", symbol: "waveform") { BandAlertsView() }

                SettingsHeader(title: "More from Wateen").padding(.top, 24)
                SettingsRow(title: "Appearance and Today", symbol: "paintbrush") { SettingsForm(page: .personalise) }
                SettingsRow(title: "Sleep goal and wake times", symbol: "bed.double") { SleepGoalView() }
                SettingsRow(title: "Nutrition goals", symbol: "fork.knife") { SettingsForm(page: .nutrition) }
                SettingsRow(title: "Ramadan and Hijri", symbol: "moon.stars") { SettingsForm(page: .ramadan) }
            }
            .padding(.horizontal, 20).padding(.top, 20).padding(.bottom, 40)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .principal) { Text("App settings").homeCaps(15) } }
    }
}

/// WHOOP-136: Journal on or off, then Customize journal.
struct JournalSettingsView: View {
    @AppStorage(TodaySection.journalKey) private var hidden = false
    @State private var editing = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Toggle(isOn: Binding(get: { !hidden }, set: { hidden = !$0 })) { Text("Journal").homeCaps(14) }
                    .tint(Palette.recoveryHigh)
                Text("Track how your habits and choices affect your sleep, recovery and stress. Off hides My Journal from Today; your answers stay.")
                    .font(.system(size: 15)).foregroundStyle(.wText2).fixedSize(horizontal: false, vertical: true)
                darkPill("Customize journal") { editing = true }.padding(.top, 12)
            }
            .padding(20)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .principal) { Text("Journal").homeCaps(15) } }
        .sheet(isPresented: $editing) { HabitPicker() }
    }
}

struct PrivacySettingsView: View {
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                Text("Your data stays on this iPhone")
                    .font(.system(size: 22, weight: .semibold)).foregroundStyle(.wText)
                Text("Wateen has no account and no server. Your band's data, scores, journal and workouts are worked out and stored on this iPhone. Backups and exports go only where you send them.")
                    .font(.system(size: 15)).foregroundStyle(.wText2).fixedSize(horizontal: false, vertical: true)
                Text("When you use Coach, smart log or Generate with AI, the question goes to the AI you connected with your own key, and nothing else.")
                    .font(.system(size: 15)).foregroundStyle(.wText2).fixedSize(horizontal: false, vertical: true)
                SettingsRow(title: "What Coach remembers", symbol: "brain") { CoachMemoryView() }.padding(.top, 8)
                SettingsRow(title: "AI settings", symbol: "sparkles") { AISettingsView() }
                SettingsRow(title: "Data export", symbol: "square.and.arrow.up") { SettingsForm(page: .export) }
            }
            .padding(20)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .principal) { Text("Privacy settings").homeCaps(15) } }
    }
}

/// Support > Tutorials: replay page tips and read the guides.
struct TutorialsView: View {
    @State private var tipsReset = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                Button { CoachPage.resetTips(); tipsReset = true } label: {
                    HStack(spacing: 14) {
                        Image(systemName: "lightbulb").font(.system(size: 20)).foregroundStyle(.wText2).frame(width: 28).accessibilityHidden(true)
                        Text(tr(tipsReset ? "Page tips will show again" : "Show page tips again")).homeCaps(13.5)
                        Spacer()
                    }
                    .padding(.horizontal, 18).frame(minHeight: 56)
                    .background(WCardFill(), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                }
                .buttonStyle(.plain)
                .disabled(tipsReset)
                LearnSection()
            }
            .padding(20)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .principal) { Text("Tutorials").homeCaps(15) } }
    }
}

struct SettingsHeader: View {
    let title: String
    var body: some View {
        Text(tr(title)).homeCaps(14, color: Palette.textSecondary).padding(.bottom, 14).padding(.leading, 2)
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityAddTraits(.isHeader)
    }
}

/// WHOOP's settings row: a filled rounded bar, a line icon and a caps label.
struct SettingsRow<Destination: View>: View {
    let title: String
    var detail: String? = nil
    let symbol: String
    @ViewBuilder let destination: () -> Destination

    var body: some View {
        NavigationLink { destination() } label: {
            HStack(spacing: 18) {
                Image(systemName: symbol).font(.system(size: 22, weight: .light)).foregroundStyle(.wText2)
                    .frame(width: 32).accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 4) {
                    Text(tr(title)).homeCaps(14)
                    if let detail { Text(tr(detail)).font(.system(size: 15)).foregroundStyle(.wText2) }
                }
                Spacer()
            }
            .padding(.horizontal, 20).frame(minHeight: 64)
            .background(Color(light: 0xF0F1F3, dark: 0x2E3237), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
