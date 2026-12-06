import UserNotifications
import SwiftUI
import WateenCore

/// The controls behind each Settings row. They use the native grouped form: a utility
/// screen, where the system look is the most familiar and accessible.
struct SettingsForm: View {
    enum Page: String {
        case account = "My account", integrations = "Integrations", notifications = "Notifications", language = "Language preferences"
        case export = "Data export", personalise = "Appearance and Today", nutrition = "Nutrition goals", ramadan = "Ramadan and Hijri"
        case about = "About", hormonal = "Hormonal insights", backup = "Backup and restore"
    }
    let page: Page
    @Environment(\.dismiss) private var dismiss

    @AppStorage(SettingsKey.hijriAdjustment) private var hijriAdjustment = 0
    @AppStorage(SettingsKey.name) private var name = ""
    @State private var tipsReset = false
    @AppStorage(SettingsKey.appearance) private var appearance: Appearance = .automatic
    @AppStorage(MorningSummary.notifyKey) private var recoveryReady = false
    @State private var language = AppLanguage.current
    @State private var languageChanged = false
    @AppStorage(AppDigits.key) private var digitsRaw = AppDigits.western.rawValue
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
    @AppStorage(BandStore.importStampKey) private var whoopStamp = 0.0
    @State private var healthNote: String?

    private var target: EnergyTarget {
        EnergyTarget(sex: sex == .woman ? .female : .male, age: SettingsKey.age, heightCm: heightCm,
                     weightKg: weightKg, activity: activity, goal: goal)
    }

    private func timeBinding(_ value: Binding<Int>, fallback: @escaping () -> Int) -> Binding<Date> {
        Binding {
            let m = value.wrappedValue >= 0 ? value.wrappedValue : fallback()
            return Fmt.calendar.date(bySettingHour: m / 60, minute: m % 60, second: 0, of: .now) ?? .now
        } set: { date in
            let c = Fmt.calendar.dateComponents([.hour, .minute], from: date)
            value.wrappedValue = (c.hour ?? 0) * 60 + (c.minute ?? 0)
        }
    }

    var body: some View {
        Form {
            switch page {
            case .account:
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
                    Stepper(value: $birthYear, in: 1930...2015) { LabeledContent("Born in", value: String(birthYear).displayDigits) }
                    Stepper(value: $heightCm, in: 120...230) { LabeledContent("Height", value: tr("%lld cm", Int(heightCm))) }
                    Stepper(value: $weightKg, in: 35...220) { LabeledContent("Weight", value: tr("%lld kg", Int(weightKg))) }
                    Picker("Activity", selection: $activity) {
                        ForEach(ActivityLevel.allCases) { Text(tr($0.title)).tag($0) }
                    }
                    Picker("Goal", selection: $goal) {
                        ForEach(WeightGoal.allCases) { Text(tr($0.title)).tag($0) }
                    }
                    Button(tr("Use %lld kcal · %lld g protein", Int(target.kcal), Int(target.proteinG))) {
                        // Keep within the steppers' ranges so the first tap doesn't jump.
                        kcalGoal = min(max(target.kcal, 1200), 4500); proteinGoal = min(max(target.proteinG, 40), 300)
                        carbsGoal = min(max(target.carbsG, 50), 500); fatGoal = min(max(target.fatG, 20), 200)
                    }
                    .disabled(sex == .unset)
                    if sex == .unset {
                        Text("Set Sex above for an accurate target.").font(.caption).foregroundStyle(.wText2)
                    }
                } header: {
                    Text("Body and calories")
                } footer: {
                    Text(tr(goal.detail) + " " + tr("Mifflin-St Jeor resting energy (%lld kcal) times your activity, then adjusted for your goal. Carbs %lld g and fat %lld g fill the rest.", Int(target.restingKcal), Int(target.carbsG), Int(target.fatG)))
                }

            case .integrations:
                ClaudeSection()

                Section {
                    NavigationLink { WhoopImportView() } label: {
                        HStack {
                            Label("Import from Whoop", systemImage: "square.and.arrow.down")
                            Spacer()
                            Text(whoopStamp >= 0 && BandStore.shared.savedImport() == nil ? "" : tr("Imported")).foregroundStyle(.secondary)
                        }
                    }
                    NavigationLink { AppleHealthImportView() } label: {
                        HStack {
                            Label("Import from Apple Health", systemImage: "heart.text.square")
                            Spacer()
                            Text(!BandStore.shared.hasAppleImport ? "" : tr("Imported")).foregroundStyle(.secondary)
                        }
                    }
                } footer: {
                    Text("Moving from the Whoop app, or have years of sleep in Apple Health? Bring your history over from their data exports.")
                }

                AppleHealthSection(note: $healthNote, weightKg: $weightKg, heightCm: $heightCm)

            case .notifications:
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

            case .language:
                Section {
                    Picker("Language", selection: Binding(get: { AppLanguage.resolved(raw: language.rawValue) },
                                                          set: { language = $0; AppLanguage.current = $0; languageChanged = true })) {
                        ForEach(AppLanguage.choices) { Text(verbatim: $0.nativeName).tag($0) }
                    }
                    // Arabic-Indic digits only make sense in Arabic; English always uses 123.
                    if AppLanguage.resolved(raw: language.rawValue) == .arabic {
                        Picker("Digits", selection: Binding(get: { AppDigits(rawValue: digitsRaw) ?? .western }, set: { digitsRaw = $0.rawValue })) {
                            // The samples are verbatim so they never get converted.
                            ForEach(AppDigits.allCases) { Text(verbatim: $0.sample).accessibilityLabel(tr($0 == .arabic ? "Arabic digits" : "Western digits")).tag($0) }
                        }
                    }
                } header: {
                    Text("Language")
                } footer: {
                    Text(tr(languageChanged ? "Done. A few system texts, like Siri and notifications, switch the next time you open Wateen." : "Arabic switches the whole app to right-to-left, and lets you pick how numbers look."))
                }

            case .export:
                Section {
                    CSVExportRow()
                } header: { Text("Export") } footer: {
                    Text("Sleep, days, activities and lab results as CSV files for a spreadsheet.")
                }
                BackupSection()
            case .backup:
                BackupSection()
            case .personalise:
                Section {
                    NavigationLink { TodayLayoutView() } label: { Label(tr("Customise Today"), systemImage: "rectangle.3.group") }
                    NavigationLink { SleepGoalView() } label: { Label(tr("Sleep goal and wake times"), systemImage: "bed.double") }
                    Button { CoachPage.resetTips(); tipsReset = true } label: {
                        Label { Text(tr(tipsReset ? "Page tips will show again" : "Show page tips again")) } icon: { Image(systemName: "lightbulb").accessibilityHidden(true) }
                    }
                    .disabled(tipsReset)
                } header: { Text("Personalise") }
                Section("Appearance") {
                    Picker("Theme", selection: $appearance) {
                        ForEach(Appearance.allCases) { Text(tr($0.title)).tag($0) }
                    }
                    .pickerStyle(.segmented)
                    .listRowBackground(Color.clear)
                    .listRowInsets(EdgeInsets())
                }

                Section {
                    HStack(spacing: Spacing.m) {
                        ForEach(AppIconChoice.allCases) { choice in
                            Button {
                                let previous = appIcon
                                appIcon = choice
                                Task {
                                    let ok = await AppIconChoice.apply(choice)
                                    iconError = !ok
                                    if !ok { appIcon = previous }   // don't keep a choice iOS refused
                                }
                            } label: {
                                VStack(spacing: 6) {
                                    Image(decorative: choice.preview)
                                        .resizable()
                                        .frame(width: 60, height: 60)
                                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                                        .overlay {
                                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                                .strokeBorder(appIcon == choice ? Palette.brand : Palette.separator, lineWidth: appIcon == choice ? 2.5 : 1)
                                        }
                                    Text(tr(choice.title)).font(.caption.weight(.semibold))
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
                    Text(tr(iconError ? "iOS didn't allow the icon change. Try again." : "Automatic follows your iPhone's light or dark icon style."))
                }

            case .nutrition:
                Section {
                    Stepper(value: $waterGoal, in: 1000...5000, step: 250) {
                        LabeledContent("Daily water goal", value: Fmt.water(waterGoal))
                    }
                    Stepper(value: $halfLife, in: 3...8, step: 0.5) {
                        LabeledContent("Caffeine half-life", value: Fmt.duration(hours: halfLife))
                    }
                    Stepper(value: $threshold, in: 20...150, step: 10) {
                        LabeledContent("Sleep-friendly level", value: Fmt.mg(threshold))
                    }
                    Stepper(value: $kcalGoal, in: 1200...4500, step: 50) {
                        LabeledContent("Daily calories", value: Fmt.kcal(kcalGoal))
                    }
                    Stepper(value: $proteinGoal, in: 40...300, step: 5) {
                        LabeledContent("Protein", value: Fmt.grams(proteinGoal))
                    }
                    Stepper(value: $carbsGoal, in: 50...500, step: 10) {
                        LabeledContent("Carbs", value: Fmt.grams(carbsGoal))
                    }
                    Stepper(value: $fatGoal, in: 20...200, step: 5) {
                        LabeledContent("Fat", value: Fmt.grams(fatGoal))
                    }
                } header: {
                    Text("Nutrition")
                } footer: {
                    Text(tr("Most adults clear half their caffeine in about 5 hours, but it ranges from 3 to 7. Once the band is paired, Wateen can learn yours from sleep data."))
                }

            case .ramadan:
                Section {
                    Picker("Ramadan mode", selection: $ramadanMode) {
                        ForEach(RamadanMode.allCases) { Text(tr($0.title)).tag($0) }
                    }
                    TimeField("Suhoor ends", date: timeBinding($suhoorEnd) { RamadanSchedule.suhoorEnd })
                    TimeField("Iftar", date: timeBinding($iftarTime) { RamadanSchedule.iftar() })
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
                        LabeledContent("Adjustment", value: hijriAdjustment == 0 ? tr("None") : (hijriAdjustment > 0 ? "+" : "−") + tr(abs(hijriAdjustment) == 1 ? "%lld day" : "%lld days", abs(hijriAdjustment)))
                    }
                } header: {
                    Text("Hijri date")
                } footer: {
                    Text("Based on the Umm al-Qura calendar. Adjust if your country follows a local moon sighting.")
                }

            case .about:
                Section("About") {
                    LabeledContent("Version", value: (Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "—").displayDigits)
                    if let expiry = SigningExpiry.expiry {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(tr("Reinstall with iloader-health by %@", expiry.wFormatted(.dateTime.weekday(.wide).day().month(.abbreviated).hour().minute())))
                                .foregroundStyle(expiry.timeIntervalSinceNow < 86_400 ? Palette.caution : Palette.textPrimary)
                            Text(tr("Free Apple ID installs stop opening after 7 days. You'll get a reminder a day before."))
                                .font(.footnote).foregroundStyle(.secondary)
                        }
                    }
                    Text("Wateen is open source. Everything is computed and stored on this iPhone.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
                DemoSection()

            case .hormonal:
                Section {
                    Picker("Sex", selection: $sex) {
                        Text("Not set").tag(Sex.unset)
                        Text("Male").tag(Sex.man)
                        Text("Female").tag(Sex.woman)
                    }
                    if sex == .woman { Toggle("Cycle tracking", isOn: $cycle) }
                } footer: {
                    Text(tr(sex == .woman ? "Cycle tracking adds a cycle card and calendar to Health, and lets Coach take your cycle into account. It stays on this iPhone."
                             : "Cycle tracking is for women. Set Sex to Female to turn it on."))
                }
            }
        }
        .navigationTitle(tr(page.rawValue))
        .navigationBarTitleDisplayMode(.inline)
    }
}
