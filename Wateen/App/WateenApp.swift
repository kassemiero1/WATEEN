import SwiftData
import SwiftUI
import UserNotifications

@main
struct WateenApp: App {
    /// Read so a change in setup or Settings re-renders the whole app at once.
    @AppStorage(AppLanguage.key) private var languageRaw = ""
    @AppStorage(AppDigits.key) private var digitsRaw = ""

    init() {
        UNUserNotificationCenter.current().delegate = NotificationRouter.shared
        // Create the Bluetooth central at launch, not when the first screen
        // appears: when iOS relaunches Wateen in the background overnight for
        // the band, the restored connection is lost unless it exists by then.
        BandHub.ble.resume()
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
                .environment(\.locale, AppLanguage.formattingLocale(raw: languageRaw, digits: digitsRaw))
                // Date pickers follow the environment calendar, not the locale's:
                // on a Saudi-region iPhone that is Hijri, so pin Gregorian.
                .environment(\.calendar, AppLanguage.formattingCalendar(raw: languageRaw, digits: digitsRaw))
                .environment(\.layoutDirection, AppLanguage.resolved(raw: languageRaw) == .arabic ? .rightToLeft : .leftToRight)
                .id(languageRaw + digitsRaw)
                .onAppear { KeyboardDismissTap.shared.install() }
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
            SigningExpiry.reschedule()
        }
        .onChange(of: scenePhase) {
            if scenePhase == .active {
                BandInsights.shared.refresh()
                BandHub.ble.checkConnection()
                ClaudeConnector.syncIfDue(context: modelContext)
            }
            // Deletes and goal changes reach the widget when you leave the app.
            if scenePhase != .active { WidgetSync.update(modelContext) }
            // What you just logged reaches your Claude connector too.
            if scenePhase == .background { ClaudeConnector.syncIfDue(context: modelContext, minutes: 5) }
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

/// In-app language. The language is applied by iOS at the next launch
/// (AppleLanguages), which also turns on right-to-left layout. Digits follow
/// AppDigits: Western (0-9) by default, Arabic-Indic (٠-٩) by choice in Arabic.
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

    /// Text, number and date formatting: Saudi Arabic with the chosen digits and
    /// the Gregorian calendar (ar_SA defaults to Hijri and Arabic-Indic digits);
    /// English with Saudi region (metric).
    static func formattingLocale(raw: String, digits: String = UserDefaults.standard.string(forKey: AppDigits.key) ?? "") -> Locale {
        guard resolved(raw: raw) == .arabic else { return Locale(identifier: "en_SA") }
        let numbers = AppDigits(rawValue: digits) == .arabic ? "arab" : "latn"
        return Locale(identifier: "ar_SA@calendar=gregorian;numbers=\(numbers)")
    }

    /// Gregorian, in the app language, first day Sunday (Saudi week).
    static func formattingCalendar(raw: String, digits: String = UserDefaults.standard.string(forKey: AppDigits.key) ?? "") -> Calendar {
        var c = Calendar(identifier: .gregorian)
        c.locale = formattingLocale(raw: raw, digits: digits)
        c.timeZone = .current
        c.firstWeekday = 1
        return c
    }
}

/// Which digits numbers use: Western (123, the default) or Arabic-Indic (١٢٣).
/// Arabic-Indic only applies while the app is in Arabic; English always uses
/// Western digits. Chosen in setup and Settings.
enum AppDigits: String, CaseIterable, Identifiable {
    case western, arabic
    var id: Self { self }
    static let key = "app.digits"

    static var current: AppDigits {
        get { AppDigits(rawValue: UserDefaults.standard.string(forKey: key) ?? "") ?? .western }
        set { UserDefaults.standard.set(newValue.rawValue, forKey: key) }
    }

    /// True when numbers should show as ١٢٣.
    static var useArabic: Bool { AppLanguage.isArabic && current == .arabic }

    /// The choice shown in its own digits, so it's clear at a glance.
    var sample: String { self == .arabic ? "١٢٣" : "123" }
    var title: String { self == .arabic ? "Arabic" : "Western" }
}

/// Looks up text in the language chosen in Wateen (not the iPhone's), for
/// strings built in code. Keys are the English format strings in
/// Localizable.xcstrings; %@ for text, %lld for whole numbers.
func tr(_ key: String, _ args: CVarArg...) -> String {
    let format = L10n.bundle.localizedString(forKey: key, value: key, table: nil)
    // POSIX formats numbers Western (15.2) first; ArabicCount works on those,
    // then displayDigits turns them into ١٥٫٢ if Arabic digits are chosen.
    let text = (args.isEmpty ? format : String(format: format, locale: Locale(identifier: "en_US_POSIX"), arguments: args)).latinDigits
    return (AppLanguage.isArabic && !args.isEmpty ? ArabicCount.fix(text) : text).displayDigits
}

/// Arabic counted nouns: 1 يوم, يومين, 3–10 أيام, 11+ يوم. The catalog has one
/// form per key (tr() can't do Arabic plural rules), so fix them after formatting.
enum ArabicCount {
    /// singular, dual, plural (3–10)
    static let nouns: [(String, String, String)] = [
        ("يوم", "يومين", "أيام"), ("ليلة", "ليلتين", "ليالي"), ("ساعة", "ساعتين", "ساعات"),
        ("دقيقة", "دقيقتين", "دقائق"), ("أسبوع", "أسبوعين", "أسابيع"), ("شهر", "شهرين", "أشهر"),
        ("تمرين", "تمرينين", "تمارين"), ("مرة", "مرتين", "مرات"),
    ]

    static func fix(_ text: String) -> String {
        var out = text
        for (one, two, few) in nouns {
            let pattern = "(?<![0-9.,])([0-9]+) (\(one)|\(few))(?![\\p{L}])"
            guard let regex = try? NSRegularExpression(pattern: pattern) else { continue }
            let ns = out as NSString
            var result = ""
            var last = 0
            for m in regex.matches(in: out, range: NSRange(location: 0, length: ns.length)) {
                result += ns.substring(with: NSRange(location: last, length: m.range.location - last))
                let n = Int(ns.substring(with: m.range(at: 1))) ?? 0
                switch n {
                case 2: result += two
                case 3...10: result += "\(n) \(few)"
                default: result += "\(n) \(one)"
                }
                last = m.range.location + m.range.length
            }
            result += ns.substring(from: last)
            out = result
        }
        return out
    }
}

enum L10n {
    static var bundle: Bundle {
        let code = AppLanguage.isArabic ? "ar" : "en"
        return Bundle.main.path(forResource: code, ofType: "lproj").flatMap(Bundle.init(path:)) ?? .main
    }
    static var locale: Locale {
        AppLanguage.formattingLocale(raw: UserDefaults.standard.string(forKey: AppLanguage.key) ?? "")
    }
}
