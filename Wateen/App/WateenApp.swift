import SwiftData
import SwiftUI

@main
struct WateenApp: App {
    @StateObject private var location = LocationStore()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(location)
                .tint(.wAccentInk)
        }
        .modelContainer(for: IntakeEntry.self)
    }
}

/// Five tabs from the roadmap: Today, Sleep, Strain, Nutrition, Lab.
/// Sleep, Strain and Lab need the band and show what will appear there.
struct RootView: View {
    @SceneStorage("tab") private var tab = Tab.today

    enum Tab: String { case today, sleep, strain, nutrition, lab }

    var body: some View {
        TabView(selection: $tab) {
            NavigationStack { TodayView() }
                .tabItem { Label("Today", systemImage: "sun.horizon.fill") }
                .tag(Tab.today)
            NavigationStack { BandPendingView(feature: .sleep) }
                .tabItem { Label("Sleep", systemImage: "moon.zzz.fill") }
                .tag(Tab.sleep)
            NavigationStack { BandPendingView(feature: .strain) }
                .tabItem { Label("Strain", systemImage: "flame.fill") }
                .tag(Tab.strain)
            NavigationStack { NutritionView() }
                .tabItem { Label("Nutrition", systemImage: "drop.fill") }
                .tag(Tab.nutrition)
            NavigationStack { BandPendingView(feature: .lab) }
                .tabItem { Label("Lab", systemImage: "flask.fill") }
                .tag(Tab.lab)
        }
    }
}
