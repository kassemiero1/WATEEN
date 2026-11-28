import SwiftData
import SwiftUI
import UserNotifications

@main
struct WateenApp: App {
    @AppStorage(AppLanguage.digitsKey) private var arabicIndic = false

    init() {
        UNUserNotificationCenter.current().delegate = NotificationRouter.shared
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .tint(.wBrand)
                .environment(\.locale, AppLanguage.formattingLocale(arabicIndic: arabicIndic))
        }
        .modelContainer(for: [IntakeEntry.self, SavedFood.self])
    }
}

/// Five tabs: Today, Nutrition, Health, Lab, Coach. Sleep and Strain are pushed
/// from Health and from the cards on Today.
struct RootView: View {
    @SceneStorage("tab") private var tab = Tab.today
    @AppStorage(SettingsKey.onboarded) private var onboarded = false
    @AppStorage(SettingsKey.appearance) private var appearance: Appearance = .automatic
    @Environment(\.scenePhase) private var scenePhase
    @AppStorage(SettingsKey.pendingBreathCheck) private var pendingBreathCheck = false
    @Environment(\.modelContext) private var modelContext

    enum Tab: String { case today, nutrition, health, lab, coach }

    var body: some View {
        TabView(selection: $tab) {
            NavigationStack { TodayView() }
                .tabItem { Label("Today", systemImage: "sun.horizon.fill") }
                .tag(Tab.today)
            NavigationStack { NutritionView() }
                .tabItem { Label("Nutrition", systemImage: "fork.knife") }
                .tag(Tab.nutrition)
            NavigationStack { HealthView() }
                .tabItem { Label("Health", systemImage: "heart.fill") }
                .tag(Tab.health)
            NavigationStack { LabView() }
                .tabItem { Label("Lab", systemImage: "chart.bar.xaxis") }
                .tag(Tab.lab)
            NavigationStack { CoachView() }
                .tabItem { Label { Text("Coach") } icon: { Image("WateenMark") } }
                .tag(Tab.coach)
        }
        .preferredColorScheme(appearance.colorScheme)
        .task {
            // Reconnect to a paired band and work out the latest scores.
            BandHub.ble.resume()
            BandInsights.shared.refresh()
        }
        .onChange(of: scenePhase) {
            if scenePhase == .active { BandInsights.shared.refresh() }
            // Deletes and goal changes reach the widget when you leave the app.
            if scenePhase != .active { WidgetSync.update(modelContext) }
        }
        .fullScreenCover(isPresented: $pendingBreathCheck) {
            BreathingCheckView { pendingBreathCheck = false }
                .preferredColorScheme(appearance.colorScheme)
        }
        .fullScreenCover(isPresented: Binding(get: { !onboarded }, set: { if !$0 { onboarded = true } })) {
            OnboardingView()
                .preferredColorScheme(appearance.colorScheme)
        }
    }
}

/// In-app language and digit choice. The language is applied by iOS at the
/// next launch (AppleLanguages), which also turns on right-to-left layout.
/// Digits: Western by default, Arabic-Indic as an option.
enum AppLanguage: String, CaseIterable, Identifiable {
    case system, english, arabic
    var id: Self { self }
    var title: String {
        switch self {
        case .system: "System"
        case .english: "English"
        case .arabic: "Arabic"
        }
    }

    static let key = "app.language"
    static let digitsKey = "app.digits.arabicIndic"

    static var current: AppLanguage {
        get { AppLanguage(rawValue: UserDefaults.standard.string(forKey: key) ?? "") ?? .system }
        set {
            UserDefaults.standard.set(newValue.rawValue, forKey: key)
            switch newValue {
            case .system: UserDefaults.standard.removeObject(forKey: "AppleLanguages")
            case .english: UserDefaults.standard.set(["en"], forKey: "AppleLanguages")
            case .arabic: UserDefaults.standard.set(["ar"], forKey: "AppleLanguages")
            }
        }
    }

    static var isArabic: Bool { Bundle.main.preferredLocalizations.first == "ar" }

    /// Number and date formatting: Arabic with Western digits unless asked.
    static func formattingLocale(arabicIndic: Bool) -> Locale {
        guard isArabic else { return .current }
        return Locale(identifier: arabicIndic ? "ar_SA" : "ar_SA@numbers=latn")
    }
}
