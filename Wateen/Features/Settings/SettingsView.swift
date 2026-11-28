import UserNotifications
import SwiftUI
import WateenCore

/// Settings use the native grouped form: it's a utility screen, and the system
/// look is the most familiar and accessible choice here.
struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss

    @AppStorage(SettingsKey.hijriAdjustment) private var hijriAdjustment = 0
    @AppStorage(SettingsKey.name) private var name = ""
    @AppStorage(SettingsKey.appearance) private var appearance: Appearance = .automatic
    @AppStorage(AppLanguage.digitsKey) private var arabicIndic = false
    @AppStorage(MorningSummary.notifyKey) private var recoveryReady = false
    @State private var language = AppLanguage.current
    @State private var languageChanged = false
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
    @AppStorage(SettingsKey.aiConnected) private var aiConnected = false
    @AppStorage(SettingsKey.birthYear) private var birthYear = 1995
    @AppStorage(SettingsKey.heightCm) private var heightCm = 175.0
    @AppStorage(SettingsKey.weightKg) private var weightKg = 75.0
    @AppStorage(SettingsKey.activity) private var activity: ActivityLevel = .moderate
    @AppStorage(SettingsKey.weightGoal) private var goal: WeightGoal = .maintain
    @AppStorage(SettingsKey.ramadanMode) private var ramadanMode: RamadanMode = .automatic
    @AppStorage(SettingsKey.suhoorEnd) private var suhoorEnd = -1
    @AppStorage(SettingsKey.iftarTime) private var iftarTime = -1
    @AppStorage(SettingsKey.healthSync) private var healthSync = false
    @State private var healthNote: String?

    private var target: EnergyTarget {
        EnergyTarget(sex: sex == .woman ? .female : .male, age: SettingsKey.age, heightCm: heightCm,
                     weightKg: weightKg, activity: activity, goal: goal)
    }

    private func timeBinding(_ value: Binding<Int>, fallback: @escaping () -> Int) -> Binding<Date> {
        Binding {
            let m = value.wrappedValue >= 0 ? value.wrappedValue : fallback()
            return Calendar.current.date(bySettingHour: m / 60, minute: m % 60, second: 0, of: .now) ?? .now
        } set: { date in
            let c = Calendar.current.dateComponents([.hour, .minute], from: date)
            value.wrappedValue = (c.hour ?? 0) * 60 + (c.minute ?? 0)
        }
    }

    var body: some View {
        Form {
            Section {
                NavigationLink { AISettingsView() } label: {
                    HStack {
                        Label("AI", systemImage: "sparkles")
                        Spacer()
                        Text(aiConnected ? AIStore.provider.title : "Not connected").foregroundStyle(.secondary)
                    }
                }
            } footer: {
                Text("Connect your own Claude, ChatGPT or Gemini to switch on Coach and AI meal logging.")
            }

            Section {
                NavigationLink { WhoopImportView() } label: {
                    HStack {
                        Label("Import from Whoop", systemImage: "square.and.arrow.down")
                        Spacer()
                        Text(BandStore.shared.savedImport() == nil ? "" : "Imported").foregroundStyle(.secondary)
                    }
                }
                NavigationLink { AppleHealthImportView() } label: {
                    HStack {
                        Label("Import from Apple Health", systemImage: "heart.text.square")
                        Spacer()
                        Text(!BandStore.shared.hasAppleImport ? "" : "Imported").foregroundStyle(.secondary)
                    }
                }
            } footer: {
                Text("Moving from the Whoop app, or have years of sleep in Apple Health? Bring your history over from their data exports.")
            }

            Section {
                Toggle("Save logs to Apple Health", isOn: $healthSync)
                    .disabled(!HealthSync.isAvailable)
                    .onChange(of: healthSync) {
                        guard healthSync else { return }
                        Task { if !(await HealthSync.requestAccess()) { healthSync = false; healthNote = HealthSync.lastProblem ?? "Apple Health didn't allow access." } }
                    }
                Button("Use weight and height from Apple Health") {
                    Task {
                        _ = await HealthSync.requestAccess()
                        let body = await HealthSync.latestBody()
                        if let w = body.weightKg { weightKg = w.rounded() }
                        if let h = body.heightCm { heightCm = h.rounded() }
                        healthNote = body.weightKg == nil && body.heightCm == nil ? "No weight or height found in Apple Health."
                            : "Updated from Apple Health."
                    }
                }
                .disabled(!HealthSync.isAvailable)
            } header: {
                Text("Apple Health")
            } footer: {
                Text(healthNote ?? (HealthSync.isAvailable
                     ? "Water, caffeine and meal calories and macros go to Health as you log them. Deleting an entry here removes it there."
                     : (HealthSync.signingBlocked ? HealthSync.signingMessage : "This install has no Apple Health access. Use the main IPA to turn it on.")))
            }

            Section {
                Toggle("Recovery ready", isOn: $recoveryReady)
                    .onChange(of: recoveryReady) {
                        if recoveryReady {
                            UNUserNotificationCenter.current().requestAuthorization(options: [.alert]) { _, _ in }
                        }
                    }
            } header: {
                Text("Morning notification")
            } footer: {
                Text("One quiet notification when last night has synced and your recovery is scored.")
            }

            Section {
                Picker("Language", selection: Binding(get: { AppLanguage.resolved(raw: language.rawValue) },
                                                      set: { language = $0; AppLanguage.current = $0; languageChanged = true })) {
                    ForEach(AppLanguage.choices) { Text(verbatim: $0.nativeName).tag($0) }
                }
                Picker("Digits", selection: $arabicIndic) {
                    Text("Western (123)").tag(false)
                    Text("Arabic-Indic (١٢٣)").tag(true)
                }
            } header: {
                Text("Language and digits")
            } footer: {
                Text(languageChanged ? "Done. A few system texts, like Siri and notifications, switch the next time you open Wateen." : "Arabic switches the whole app to right-to-left. Digits stay Western unless you pick Arabic-Indic.")
            }

            BackupSection()
            DemoSection()

            Section("Appearance") {
                Picker("Theme", selection: $appearance) {
                    ForEach(Appearance.allCases) { Text(LocalizedStringKey($0.title)).tag($0) }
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
                                Text(LocalizedStringKey(choice.title)).font(.caption.weight(.semibold))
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
                TextField("Your first name", text: $name)
                    .textContentType(.givenName)
                Picker("Sex", selection: $sex) {
                    Text("Not set").tag(Sex.unset)
                    Text("Male").tag(Sex.man)
                    Text("Female").tag(Sex.woman)
                }
                if sex == .woman { Toggle("Cycle tracking", isOn: $cycle) }
                Toggle("Caffeine", isOn: $caffeine)
                Toggle("Hijri date", isOn: $hijri)
                Button("Run setup again") { onboarded = false; dismiss() }
            }

            Section {
                Stepper(value: $birthYear, in: 1930...2015) { LabeledContent("Born in", value: String(birthYear)) }
                Stepper(value: $heightCm, in: 120...230) { LabeledContent("Height", value: "\(Int(heightCm)) cm") }
                Stepper(value: $weightKg, in: 35...220) { LabeledContent("Weight", value: "\(Int(weightKg)) kg") }
                Picker("Activity", selection: $activity) {
                    ForEach(ActivityLevel.allCases) { Text(LocalizedStringKey($0.title)).tag($0) }
                }
                Picker("Goal", selection: $goal) {
                    ForEach(WeightGoal.allCases) { Text(LocalizedStringKey($0.title)).tag($0) }
                }
                Button("Use \(Int(target.kcal)) kcal · \(Int(target.proteinG)) g protein") {
                    kcalGoal = target.kcal; proteinGoal = target.proteinG
                    carbsGoal = target.carbsG; fatGoal = target.fatG
                }
            } header: {
                Text("Body and calories")
            } footer: {
                Text(tr("Mifflin-St Jeor resting energy (%lld kcal) times your activity, then adjusted for your goal. Carbs %lld g and fat %lld g fill the rest.", Int(target.restingKcal), Int(target.carbsG), Int(target.fatG)))
            }

            Section {
                Picker("Ramadan mode", selection: $ramadanMode) {
                    ForEach(RamadanMode.allCases) { Text(LocalizedStringKey($0.title)).tag($0) }
                }
                DatePicker("Suhoor ends", selection: timeBinding($suhoorEnd) { RamadanSchedule.suhoorEnd }, displayedComponents: .hourAndMinute)
                DatePicker("Iftar", selection: timeBinding($iftarTime) { RamadanSchedule.iftar() }, displayedComponents: .hourAndMinute)
                if iftarTime >= 0 {
                    Button("Use sunset in Riyadh for iftar") { iftarTime = -1 }
                }
            } header: {
                Text("Ramadan")
            } footer: {
                Text("Automatic turns on with the Hijri month. Set the times from your local mosque; iftar follows Riyadh sunset until you change it.")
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
