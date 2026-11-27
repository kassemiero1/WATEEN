import SwiftUI
import WateenCore

/// Settings use the native grouped form: it's a utility screen, and the system
/// look is the most familiar and accessible choice here.
struct SettingsView: View {
    @EnvironmentObject private var location: LocationStore
    @Environment(\.dismiss) private var dismiss

    @AppStorage(SettingsKey.method) private var method: CalculationMethod = .muslimWorldLeague
    @AppStorage(SettingsKey.asr) private var asr: AsrMethod = .standard
    @AppStorage(SettingsKey.highLatitude) private var highLatitude: HighLatitudeRule = .angleBased
    @AppStorage(SettingsKey.hijriAdjustment) private var hijriAdjustment = 0
    @AppStorage(SettingsKey.hijriAtMaghrib) private var hijriAtMaghrib = true
    @AppStorage(SettingsKey.waterGoal) private var waterGoal = 2500.0
    @AppStorage(SettingsKey.caffeineHalfLife) private var halfLife = 5.0
    @AppStorage(SettingsKey.caffeineSleepThreshold) private var threshold = 50.0

    var body: some View {
        Form {
            Section {
                LabeledContent("Place", value: location.place?.name ?? "Not set")
                Button {
                    location.useCurrentLocation()
                } label: {
                    Label(location.isLocating ? "Locating…" : "Use my location", systemImage: "location.fill")
                }
                .disabled(location.isLocating)
                Picker("City", selection: Binding(
                    get: { location.place?.name ?? "" },
                    set: { name in
                        guard let city = CityPreset.all.first(where: { $0.name == name }) else { return }
                        location.set(.init(name: city.name, latitude: city.latitude, longitude: city.longitude))
                        method = city.suggestedMethod
                    })
                ) {
                    if let place = location.place, !CityPreset.all.contains(where: { $0.name == place.name }) {
                        Text(place.name).tag(place.name)
                    }
                    ForEach(CityPreset.all) { Text($0.name).tag($0.name) }
                }
                if let error = location.errorMessage {
                    Text(error).font(.footnote).foregroundStyle(.secondary)
                }
            } header: {
                Text("Location")
            } footer: {
                Text("Used only on this iPhone to calculate prayer times and the sun. Picking a city also picks its usual calculation method.")
            }

            Section("Prayer times") {
                Picker("Method", selection: $method) {
                    ForEach(CalculationMethod.allCases) { Text($0.displayName).tag($0) }
                }
                Picker("Asr", selection: $asr) {
                    ForEach(AsrMethod.allCases) { Text($0.displayName).tag($0) }
                }
                Picker("High latitudes", selection: $highLatitude) {
                    ForEach(HighLatitudeRule.allCases) { Text($0.displayName).tag($0) }
                }
            }

            Section {
                Stepper(value: $hijriAdjustment, in: -2...2) {
                    LabeledContent("Adjustment", value: hijriAdjustment == 0 ? "None" : String(format: "%+d day%@", hijriAdjustment, abs(hijriAdjustment) == 1 ? "" : "s"))
                }
                Toggle("New day starts at Maghrib", isOn: $hijriAtMaghrib)
            } header: {
                Text("Hijri date")
            } footer: {
                Text("Based on the Umm al-Qura calendar. Adjust if your country follows a local moon sighting.")
            }

            Section {
                Stepper(value: $waterGoal, in: 1000...5000, step: 250) {
                    LabeledContent("Daily water goal", value: Hydration.format(waterGoal))
                }
                Stepper(value: $halfLife, in: 3...8, step: 0.5) {
                    LabeledContent("Caffeine half-life", value: String(format: "%.1f h", halfLife))
                }
                Stepper(value: $threshold, in: 20...150, step: 10) {
                    LabeledContent("Sleep-friendly level", value: "\(Int(threshold)) mg")
                }
            } header: {
                Text("Intake")
            } footer: {
                Text("Most adults clear half their caffeine in about 5 hours, but it ranges from 3 to 7. Once the band is paired, Wateen can learn yours from sleep data.")
            }

            Section("About") {
                LabeledContent("Version", value: Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "—")
                Text("Wateen is open source. Everything is computed and stored on this iPhone.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Settings")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } }
        }
    }
}
