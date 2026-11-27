import SwiftUI
import WateenCore

// MARK: - Band alarm
//
// A silent wake alarm that vibrates the Whoop on the wrist. The band stores the
// next occurrence itself, so it fires even if the phone is away; the band
// clears it after firing, so Wateen arms the next one on each sync.

struct AlarmView: View {
    @AppStorage(SettingsKey.alarmOn) private var isOn = false
    @AppStorage(SettingsKey.alarmMinutes) private var minutesOfDay = 7 * 60
    @AppStorage(SettingsKey.alarmDays) private var dayMask = 0
    @AppStorage(SettingsKey.alarmStrength) private var strength: AlarmStrength = .strong

    @State private var status: String?
    @State private var testing = false

    private var alarm: WakeAlarm {
        WakeAlarm(hour: minutesOfDay / 60, minute: minutesOfDay % 60,
                  weekdays: Set((1...7).filter { dayMask & (1 << $0) != 0 }))
    }

    private var time: Binding<Date> {
        Binding {
            Calendar.current.date(bySettingHour: minutesOfDay / 60, minute: minutesOfDay % 60, second: 0, of: .now) ?? .now
        } set: { date in
            let c = Calendar.current.dateComponents([.hour, .minute], from: date)
            minutesOfDay = (c.hour ?? 7) * 60 + (c.minute ?? 0)
        }
    }

    var body: some View {
        Screen(title: "Alarm", glow: .sleep) {
            Text("A silent alarm on your wrist. Only you feel it.")
                .font(.footnote.weight(.semibold)).foregroundStyle(.wText2)
                .padding(.top, -Spacing.m)

            Card {
                VStack(alignment: .leading, spacing: Spacing.s) {
                    HStack {
                        CardTitle(title: "Wake up", symbol: "alarm.fill", color: Palette.sleep)
                        Spacer()
                        Toggle("Alarm on", isOn: $isOn.animation(.snappy)).labelsHidden().tint(Palette.sleep)
                    }
                    DatePicker("Time", selection: time, displayedComponents: .hourAndMinute)
                        .datePickerStyle(.wheel)
                        .labelsHidden()
                        .frame(maxWidth: .infinity)
                        .opacity(isOn ? 1 : 0.45)
                    Text(nextLine).font(.footnote).foregroundStyle(.wText2).contentTransition(.opacity)
                }
            }

            SectionHeader("Repeat")
            HStack(spacing: Spacing.xs) {
                ForEach(weekdayOrder, id: \.self) { day in
                    let on = dayMask & (1 << day) != 0
                    Button {
                        withAnimation(.snappy) { dayMask ^= (1 << day) }
                    } label: {
                        Text(Calendar.current.veryShortWeekdaySymbols[day - 1])
                            .font(.subheadline.weight(.semibold))
                            .frame(maxWidth: .infinity, minHeight: 40)
                            .foregroundStyle(on ? Palette.onInk : Palette.textPrimary)
                            .background(on ? Palette.sleep : Palette.raised, in: Circle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(Calendar.current.weekdaySymbols[day - 1])
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
            }
            .sensoryFeedback(.selection, trigger: dayMask)
            Text(dayMask == 0 ? "No days picked: it rings once." : "Wateen re-arms the band for each picked day.")
                .font(.caption).foregroundStyle(.wText3)

            SectionHeader("Vibration")
            Card {
                VStack(alignment: .leading, spacing: Spacing.s) {
                    Picker("Strength", selection: $strength) {
                        ForEach(AlarmStrength.allCases) { Text($0.title).tag($0) }
                    }
                    .pickerStyle(.segmented)
                    Button {
                        Task { await testBuzz() }
                    } label: {
                        Label(testing ? "Buzzing…" : "Test on band", systemImage: "waveform")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(SecondaryButtonStyle())
                    .disabled(testing)
                    if let status {
                        Text(status).font(.footnote).foregroundStyle(.wText2)
                            .transition(.opacity)
                    }
                }
            }

            PendingNote(text: "The band holds the alarm itself, so it goes off even if your phone is in another room. It needs the band paired, which comes with the Bluetooth layer.")
        }
        .onChange(of: isOn) { arm() }
        .onChange(of: minutesOfDay) { arm() }
        .onChange(of: dayMask) { arm() }
        .onChange(of: strength) { arm() }
    }

    /// Weekdays starting from the locale's first day.
    private var weekdayOrder: [Int] {
        let first = Calendar.current.firstWeekday
        return (0..<7).map { (first - 1 + $0) % 7 + 1 }
    }

    private var nextLine: String {
        guard isOn else { return "Off" }
        guard let next = alarm.nextOccurrence(after: .now) else { return "—" }
        let mins = Int(next.timeIntervalSinceNow / 60)
        return "Rings \(next.formatted(.dateTime.weekday(.wide).hour().minute())), in \(mins / 60) h \(mins % 60) min"
    }

    private func arm() {
        Task { status = await BandAlarmSync.apply() }
    }

    private func testBuzz() async {
        testing = true
        defer { testing = false }
        do {
            try await BandHub.shared.send(.runHaptics(strength.pattern))
            status = "Sent to the band."
        } catch {
            status = BandAlarmSync.message(for: error)
        }
    }
}

/// Pushes the saved alarm to the band (call after edits and on every sync).
enum BandAlarmSync {
    @MainActor
    static func apply(band: BandTransport = BandHub.shared, now: Date = .now) async -> String {
        let d = UserDefaults.standard
        let minutes = d.object(forKey: SettingsKey.alarmMinutes) as? Int ?? 7 * 60
        let mask = d.integer(forKey: SettingsKey.alarmDays)
        let strength = AlarmStrength(rawValue: d.string(forKey: SettingsKey.alarmStrength) ?? "") ?? .strong
        do {
            guard d.bool(forKey: SettingsKey.alarmOn) else {
                try await band.send(.disableAlarm(id: 1))
                return "Alarm cleared on the band."
            }
            let alarm = WakeAlarm(hour: minutes / 60, minute: minutes % 60,
                                  weekdays: Set((1...7).filter { mask & (1 << $0) != 0 }))
            guard let next = alarm.nextOccurrence(after: now) else { return "No upcoming time." }
            try await band.send(.setAlarm(BandAlarmRecord(id: 1, fireAt: next, pattern: strength.pattern, duration: 60)))
            return "Saved on the band."
        } catch {
            return message(for: error)
        }
    }

    static func message(for error: Error) -> String {
        switch error as? BandError {
        case .notConnected, .notImplemented: "Saved in Wateen. It goes to the band once it's paired."
        case .rejected(let detail): "The band refused it (code \(detail))."
        case .invalidCommand: "That pattern isn't valid for the band."
        case nil: "Couldn't reach the band."
        }
    }
}
