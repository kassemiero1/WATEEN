import SwiftUI
import WateenCore

/// Settings use the native grouped form: it's a utility screen, and the system
/// look is the most familiar and accessible choice here.
struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss

    @AppStorage(SettingsKey.hijriAdjustment) private var hijriAdjustment = 0
    @AppStorage(SettingsKey.appearance) private var appearance: Appearance = .automatic
    @AppStorage(SettingsKey.appIcon) private var appIcon: AppIconChoice = .automatic
    @AppStorage(SettingsKey.onboarded) private var onboarded = false
    @AppStorage(SettingsKey.sex) private var sex: Sex = .unset
    @AppStorage(SettingsKey.featureCycle) private var cycle = false
    @AppStorage(SettingsKey.featureCaffeine) private var caffeine = true
    @AppStorage(SettingsKey.featureHijri) private var hijri = true
    @State private var iconError = false
    @AppStorage(SettingsKey.waterGoal) private var waterGoal = 2500.0
    @AppStorage(SettingsKey.caffeineHalfLife) private var halfLife = 5.0
    @AppStorage(SettingsKey.caffeineSleepThreshold) private var threshold = 50.0
    @AppStorage(SettingsKey.kcalGoal) private var kcalGoal = 2300.0
    @AppStorage(SettingsKey.proteinGoal) private var proteinGoal = 140.0
    @AppStorage(SettingsKey.carbsGoal) private var carbsGoal = 260.0
    @AppStorage(SettingsKey.fatGoal) private var fatGoal = 75.0

    var body: some View {
        Form {
            Section("Appearance") {
                Picker("Theme", selection: $appearance) {
                    ForEach(Appearance.allCases) { Text($0.title).tag($0) }
                }
                .pickerStyle(.segmented)
                .listRowBackground(Color.clear)
                .listRowInsets(EdgeInsets())
            }

            Section {
                HStack(spacing: Spacing.m) {
                    ForEach(AppIconChoice.allCases) { choice in
                        Button {
                            appIcon = choice
                            Task { iconError = !(await AppIconChoice.apply(choice)) }
                        } label: {
                            VStack(spacing: 6) {
                                Image(choice.preview)
                                    .resizable()
                                    .frame(width: 60, height: 60)
                                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                                    .overlay {
                                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                                            .strokeBorder(appIcon == choice ? Palette.brand : Palette.separator, lineWidth: appIcon == choice ? 2.5 : 1)
                                    }
                                Text(choice.title).font(.caption.weight(.semibold))
                                    .foregroundStyle(appIcon == choice ? Palette.brand : Palette.textSecondary)
                            }
                            .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(appIcon == choice ? .isSelected : [])
                    }
                }
                .padding(.vertical, 6)
            } header: {
                Text("App icon")
            } footer: {
                Text(iconError ? "iOS didn't allow the icon change. Try again." : "Automatic follows your iPhone's light or dark icon style.")
            }

            Section("You") {
                Picker("Sex", selection: $sex) {
                    Text("Not set").tag(Sex.unset)
                    Text("Man").tag(Sex.man)
                    Text("Woman").tag(Sex.woman)
                }
                if sex == .woman { Toggle("Cycle tracking", isOn: $cycle) }
                Toggle("Caffeine", isOn: $caffeine)
                Toggle("Hijri date", isOn: $hijri)
                Button("Run setup again") { onboarded = false; dismiss() }
            }

            Section {
                Stepper(value: $hijriAdjustment, in: -2...2) {
                    LabeledContent("Adjustment", value: hijriAdjustment == 0 ? "None" : String(format: "%+d day%@", hijriAdjustment, abs(hijriAdjustment) == 1 ? "" : "s"))
                }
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
                Stepper(value: $kcalGoal, in: 1200...4500, step: 50) {
                    LabeledContent("Daily calories", value: "\(Int(kcalGoal)) kcal")
                }
                Stepper(value: $proteinGoal, in: 40...300, step: 5) {
                    LabeledContent("Protein", value: "\(Int(proteinGoal)) g")
                }
                Stepper(value: $carbsGoal, in: 50...500, step: 10) {
                    LabeledContent("Carbs", value: "\(Int(carbsGoal)) g")
                }
                Stepper(value: $fatGoal, in: 20...200, step: 5) {
                    LabeledContent("Fat", value: "\(Int(fatGoal)) g")
                }
            } header: {
                Text("Nutrition")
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
