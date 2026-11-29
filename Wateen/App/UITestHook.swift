import SwiftUI

#if DEBUG
/// Debug-only hook for the Arabic audit UI tests (WateenUITests). Launch
/// arguments like `-wateen.ui.screen sleep` open one screen directly, with
/// demo data, so every screen can be rendered and checked in both languages.
/// Never active in the release IPA.
enum UITestHook {
    static func arg(_ name: String) -> String? { UserDefaults.standard.string(forKey: "wateen.ui." + name) }
    static var screen: String? { arg("screen") }
}

struct UITestScreen: View {
    let name: String
    @State private var ready = UITestHook.arg("demo") != "1"
    @AppStorage(SettingsKey.appearance) private var appearance: Appearance = .automatic

    var body: some View {
        Group {
            if ready { content } else { ProgressView() }
        }
        .preferredColorScheme(appearance.colorScheme)
        .task {
            guard !ready else { return }
            if !DemoMode.isOn { await DemoMode.turnOn() } else { BandInsights.shared.refresh() }
            ready = true
        }
    }

    @ViewBuilder private var content: some View {
        switch name {
        case "tabs": RootView()
        case "onboarding": OnboardingView()
        case "pairing": PairingFlow(onBack: {}, onSkip: {}, onFinish: {})
        case "breathing": BreathingCheckView {}
        case "addFood": AddFoodSheet { _, _, _, _, _, _ in }
        case "meal": MealSheet { _, _, _, _, _, _ in }
        case "caffeine": CustomCaffeineSheet { _, _ in }
        case "cycleLog": CycleLogSheet()
        case "experiment": NewExperimentSheet { _ in }
        case "activity": AddActivitySheet { _ in }
        case "screenshotImport": ScreenshotImportView()
        default:
            NavigationStack {
                switch name {
                case "today": TodayView()
                case "nutrition": NutritionView()
                case "health": HealthView()
                case "lab": LabView()
                case "coach": CoachView()
                case "sleep": SleepView()
                case "strain": StrainView()
                case "band": BandView()
                case "alarm": AlarmView()
                case "settings": SettingsView()
                case "ai": AISettingsView()
                case "comparison": ComparisonView()
                case "whoopImport": WhoopImportView()
                case "healthImport": AppleHealthImportView()
                case "replay": ReplayView()
                default: Text(verbatim: "Unknown screen \(name)")
                }
            }
        }
    }
}
#endif
