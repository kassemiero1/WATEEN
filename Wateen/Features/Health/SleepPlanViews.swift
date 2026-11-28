import SwiftData
import SwiftUI
import UserNotifications
import WateenCore

// MARK: - Sleep planner
//
// Works now from your wake time, sleep need and logged caffeine. Once the band
// is paired, the need adapts to measured sleep debt and strain.

enum SleepPlanner {
    /// Minutes after midnight of the next wake: the alarm if one is on and
    /// rings within a day, otherwise the usual wake time.
    static func wakeMinutes(now: Date = .now) -> Int {
        let d = UserDefaults.standard
        let usual = d.object(forKey: SettingsKey.usualWake) as? Int ?? 7 * 60
        guard d.bool(forKey: SettingsKey.alarmOn) || d.bool(forKey: SettingsKey.phoneAlarmOn) else { return usual }
        let minutes = d.object(forKey: SettingsKey.alarmMinutes) as? Int ?? 7 * 60
        let mask = d.integer(forKey: SettingsKey.alarmDays)
        let alarm = WakeAlarm(hour: minutes / 60, minute: minutes % 60, weekdays: Set((1...7).filter { mask & (1 << $0) != 0 }))
        if let next = alarm.nextOccurrence(after: now), next.timeIntervalSince(now) < 26 * 3600 { return minutes }
        return usual
    }

    static func plan(entries: [IntakeEntry], now: Date = .now) -> SleepPlan {
        let d = UserDefaults.standard
        let need = d.object(forKey: SettingsKey.sleepNeed) as? Double ?? 8
        let halfLife = d.object(forKey: SettingsKey.caffeineHalfLife) as? Double ?? 5
        let threshold = d.object(forKey: SettingsKey.caffeineSleepThreshold) as? Double ?? 50
        let doses = entries.filter { $0.kind == .caffeine && $0.date > now.addingTimeInterval(-36 * 3600) }.caffeineDoses
        return SleepPlan(now: now, wakeMinutes: wakeMinutes(now: now), needHours: need,
                         caffeine: CaffeineModel(halfLifeHours: halfLife), doses: doses, threshold: threshold)
    }

    /// Daily "time to wind down" notification at bedtime - 30 min.
    static func syncReminder() {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: ["wateen.winddown"])
        let d = UserDefaults.standard
        guard d.bool(forKey: SettingsKey.windDownReminder) else { return }
        let need = d.object(forKey: SettingsKey.sleepNeed) as? Double ?? 8
        let wake = d.object(forKey: SettingsKey.usualWake) as? Int ?? 7 * 60
        var minutes = (wake - Int(need * 60) - 15 - 30) % 1440
        if minutes < 0 { minutes += 1440 }
        let content = UNMutableNotificationContent()
        content.title = "Time to wind down"
        content.body = tr("Lights low, screens away. Bed in 30 minutes for %@ hours before you wake.", need.formatted())
        content.sound = .default
        let trigger = UNCalendarNotificationTrigger(dateMatching: DateComponents(hour: minutes / 60, minute: minutes % 60), repeats: true)
        center.add(UNNotificationRequest(identifier: "wateen.winddown", content: content, trigger: trigger))
    }
}

struct SleepPlanCard: View {
    let now: Date
    @Query(sort: \IntakeEntry.date) private var entries: [IntakeEntry]
    @AppStorage(SettingsKey.caffeineSleepThreshold) private var threshold = 50.0
    @AppStorage(SettingsKey.sleepNeed) private var need = 8.0
    @AppStorage(SettingsKey.usualWake) private var usualWake = 7 * 60
    @AppStorage(SettingsKey.windDownReminder) private var reminder = false
    @AppStorage(SettingsKey.featureCaffeine) private var caffeineOn = true
    var showControls = true

    var body: some View {
        let plan = SleepPlanner.plan(entries: entries, now: now)
        Card {
            VStack(alignment: .leading, spacing: Spacing.s) {
                HStack {
                    CardTitle(title: "Tonight's plan", symbol: "bed.double.fill", color: Palette.sleep)
                    Spacer()
                    ClaimChip(kind: .estimate)
                }
                HStack(alignment: .lastTextBaseline, spacing: 6) {
                    Text(plan.bedtime.formatted(date: .omitted, time: .shortened)).metric(MetricSize.card).foregroundStyle(.wText)
                    Text("in bed").font(.subheadline).foregroundStyle(.wText2)
                }
                Text("For \(need.formatted()) h of sleep before \(plan.wake.formatted(date: .omitted, time: .shortened)).")
                    .font(.footnote).foregroundStyle(.wText2)
                Divider().overlay(.wSeparator)
                row("moon.zzz.fill", "Wind down", plan.windDown.formatted(date: .omitted, time: .shortened))
                row("fork.knife", "Last big meal", plan.lastMeal.formatted(date: .omitted, time: .shortened))
                if caffeineOn {
                    row("cup.and.saucer.fill", "Last coffee",
                        plan.coffeeCutoff.map { $0 <= now.addingTimeInterval(300) ? "Now at the latest" : $0.formatted(date: .omitted, time: .shortened) } ?? "None today")
                    if plan.caffeineAtBedtime >= 1 {
                        Text(plan.caffeineAtBedtime > threshold
                         ? tr("About %lld mg of caffeine will still be active at bedtime, above your %lld mg sleep-safe level.", Int(plan.caffeineAtBedtime), Int(threshold))
                         : tr("About %lld mg of caffeine will still be active at bedtime.", Int(plan.caffeineAtBedtime)))
                            .font(.caption).foregroundStyle(plan.caffeineAtBedtime > threshold ? Palette.caution : Palette.textSecondary)
                    }
                }
                if showControls {
                    Divider().overlay(.wSeparator)
                    Stepper(value: $need, in: 6...10, step: 0.25) {
                        LabeledContent("Sleep need", value: "\(need.formatted()) h")
                    }
                    .font(.subheadline)
                    DatePicker("Usual wake time", selection: Binding {
                        Calendar.current.date(bySettingHour: usualWake / 60, minute: usualWake % 60, second: 0, of: .now) ?? .now
                    } set: { d in
                        let c = Calendar.current.dateComponents([.hour, .minute], from: d)
                        usualWake = (c.hour ?? 7) * 60 + (c.minute ?? 0)
                    }, displayedComponents: .hourAndMinute)
                    .font(.subheadline)
                    Toggle("Wind-down reminder", isOn: $reminder).font(.subheadline).tint(Palette.sleep)
                    Text("Uses your alarm time when an alarm is on. Once the band is paired, your need adapts to last night's sleep and today's strain.")
                        .font(.caption).foregroundStyle(.wText3)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
        .onChange(of: reminder) {
            if reminder {
                Task {
                    let ok = (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound])) ?? false
                    if !ok { reminder = false }
                    SleepPlanner.syncReminder()
                }
            } else { SleepPlanner.syncReminder() }
        }
        .onChange(of: need) { SleepPlanner.syncReminder() }
        .onChange(of: usualWake) { SleepPlanner.syncReminder() }
    }

    private func row(_ symbol: String, _ title: String, _ value: String) -> some View {
        HStack {
            Label(tr(title), systemImage: symbol).font(.subheadline).foregroundStyle(.wText)
            Spacer()
            Text(value).font(.subheadline.weight(.semibold)).monospacedDigit().foregroundStyle(.wText)
        }
    }
}
