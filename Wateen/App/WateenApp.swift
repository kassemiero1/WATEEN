import SwiftData
import SwiftUI

@main
struct WateenApp: App {
    var body: some Scene {
        WindowGroup {
            RootView()
                .tint(.wBrand)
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
        .onChange(of: scenePhase) {
            // Deletes and goal changes reach the widget when you leave the app.
            if scenePhase != .active { WidgetSync.update(modelContext) }
        }
        .fullScreenCover(isPresented: Binding(get: { !onboarded }, set: { if !$0 { onboarded = true } })) {
            OnboardingView()
                .preferredColorScheme(appearance.colorScheme)
        }
    }
}
