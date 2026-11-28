import SwiftData
import SwiftUI
import UserNotifications

@main
struct WateenApp: App {
    @AppStorage(AppLanguage.digitsKey) private var arabicIndic = false
    /// Read so a change in setup or Settings re-renders the whole app at once.
    @AppStorage(AppLanguage.key) private var languageRaw = ""

    init() {
        UNUserNotificationCenter.current().delegate = NotificationRouter.shared
    }

    var body: some Scene {
        WindowGroup {
            Group {
                #if DEBUG
                if let screen = UITestHook.screen { UITestScreen(name: screen) } else { RootView() }
                #else
                RootView()
                #endif
            }
                .tint(.wBrand)
                // Live switch: SwiftUI text, layout direction and formats follow the
                // in-app choice right away; iOS-level strings follow on next launch.
                .environment(\.locale, AppLanguage.formattingLocale(arabicIndic: arabicIndic, raw: languageRaw))
                .environment(\.layoutDirection, AppLanguage.resolved(raw: languageRaw) == .arabic ? .rightToLeft : .leftToRight)
                .id(languageRaw)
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

    /// The two real choices. "System" (never picked yet) follows the iPhone.
    static let choices: [AppLanguage] = [.english, .arabic]
    /// Each language named in itself, so it's findable whatever is showing.
    var nativeName: String { self == .arabic ? "العربية" : "English" }

    static func resolved(raw: String) -> AppLanguage {
        switch AppLanguage(rawValue: raw) ?? .system {
        case .english: .english
        case .arabic: .arabic
        case .system: Locale.preferredLanguages.first?.hasPrefix("ar") == true ? .arabic : .english
        }
    }

    static var isArabic: Bool { resolved(raw: UserDefaults.standard.string(forKey: key) ?? "") == .arabic }

    /// Text, number and date formatting: Saudi Arabic with Western digits
    /// unless asked; English with Saudi region (24-hour time, metric).
    static func formattingLocale(arabicIndic: Bool, raw: String) -> Locale {
        guard resolved(raw: raw) == .arabic else { return Locale(identifier: "en_SA") }
        return Locale(identifier: arabicIndic ? "ar_SA" : "ar_SA@numbers=latn")
    }
}

/// Looks up text in the language chosen in Wateen (not the iPhone's), for
/// strings built in code. Keys are the English format strings in
/// Localizable.xcstrings; %@ for text, %lld for whole numbers.
func tr(_ key: String, _ args: CVarArg...) -> String {
    let format = L10n.bundle.localizedString(forKey: key, value: key, table: nil)
    return args.isEmpty ? format : String(format: format, locale: L10n.locale, arguments: args)
}

enum L10n {
    static var bundle: Bundle {
        let code = AppLanguage.isArabic ? "ar" : "en"
        return Bundle.main.path(forResource: code, ofType: "lproj").flatMap(Bundle.init(path:)) ?? .main
    }
    static var locale: Locale {
        AppLanguage.formattingLocale(arabicIndic: UserDefaults.standard.bool(forKey: AppLanguage.digitsKey),
                                     raw: UserDefaults.standard.string(forKey: AppLanguage.key) ?? "")
    }
}
