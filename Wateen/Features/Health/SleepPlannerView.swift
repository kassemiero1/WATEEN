import SwiftData
import SwiftUI
import WateenCore

// MARK: - Sleep planner (approved 5 Dec 2026). The alarm lives here.
//
// Tonight's bedtime for tomorrow's goal, time in bed, the band alarm with its
// mode (Exact time / Sleep goal / In the green) and wake-by time, and a
// Schedule with a wake time for each weekday.

struct SleepPlannerView: View {
    @Query(sort: \IntakeEntry.date) private var entries: [IntakeEntry]
    @AppStorage(SleepGoal.key) private var goalRaw = SleepGoal.perform.rawValue
    @AppStorage(SettingsKey.alarmOn) private var alarmOn = false
    @AppStorage(SettingsKey.alarmMinutes) private var alarmMinutes = 7 * 60
    @AppStorage(SettingsKey.alarmDays) private var dayMask = 0
    @AppStorage(SettingsKey.usualWake) private var usualWake = 7 * 60
    @AppStorage(AlarmMode.key) private var modeRaw = AlarmMode.exact.rawValue
    @State private var pickGoal = false
    @State private var pickMode = false
    @State private var pickTime = false
    @State private var showSchedule = false
    @State private var status: String?
    @State private var buzzing = false

    private var goal: SleepGoal { SleepGoal(rawValue: goalRaw) ?? .perform }
    private var mode: AlarmMode { AlarmMode(rawValue: modeRaw) ?? .exact }

    var body: some View { bodyCore.featureIntro(.sp) }

    @ViewBuilder private var bodyCore: some View {
        let plan = SleepPlanner.plan(entries: entries, now: .now)
        let inBed = plan.wake.timeIntervalSince(plan.bedtime) / 3600
        ScrollView {
            VStack(spacing: 22) {
                WateenMarkView(size: 36).padding(.top, 6)
                Text(headline(plan))
                    .font(.system(size: 21, weight: .regular)).foregroundStyle(.wText)
                    .multilineTextAlignment(.center).padding(.horizontal, 12)

                VStack(spacing: 10) {
                    Text("Tomorrow I want to").trackedCaps(12, color: Palette.textSecondary)
                    Button { pickGoal = true } label: {
                        Text(tr(goal.title)).trackedCaps(13)
                            .padding(.horizontal, 20).frame(height: 40)
                            .overlay(Capsule().stroke(Palette.textPrimary, lineWidth: 1.5))
                    }
                    .buttonStyle(.plain)
                }

                HStack(alignment: .top) {
                    bigTime(plan.bedtime, "Suggested time to bed")
                    Spacer()
                    bigTime(plan.wake, "Your wake time")
                }
                .padding(.horizontal, 6)

                VStack(spacing: 8) {
                    Text("Time in bed").trackedCaps(12)
                    ZStack {
                        HatchBar().frame(height: 26)
                        Text(Fmt.duration(hours: inBed)).font(.system(size: 15, weight: .bold)).foregroundStyle(.wText)
                            .padding(.horizontal, 14).frame(height: 30)
                            .background(Palette.background, in: Capsule())
                            .overlay(Capsule().stroke(Palette.textPrimary, lineWidth: 1.5))
                    }
                    Text("Optimal").trackedCaps(11, color: Palette.sleep)
                    Text("\(plan.bedtime.wTime) – \(plan.wake.wTime)".displayDigits).font(.system(size: 13, weight: .semibold)).foregroundStyle(Palette.sleep)
                }

                alarmCard(plan)
                if let status { Text(tr(status)).font(.footnote).foregroundStyle(.wText2) }

                NavigationLink { AlarmView() } label: {
                    HStack {
                        Text("Alarm settings").font(.system(size: 15, weight: .medium)).foregroundStyle(.wText)
                        Spacer()
                        Text("Strength, repeat, iPhone alarm").font(.system(size: 13)).foregroundStyle(.wText2)
                        Image(systemName: "chevron.forward").font(.system(size: 12, weight: .semibold)).foregroundStyle(.wText3)
                    }
                    .padding(14)
                    .background(WCardFill(), in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 16).padding(.bottom, 30)
        }
        .whoopPage()
        .navigationTitle(tr("Sleep planner"))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) { IntroReplayButton(set: .sp) }
            ToolbarItem(placement: .topBarTrailing) {
                Button { showSchedule = true } label: { Image(systemName: "calendar.badge.clock") }
                    .accessibilityLabel(tr("Schedule"))
            }
        }
        .sheet(isPresented: $pickGoal) { goalSheet }
        .sheet(isPresented: $pickMode) { modeSheet }
        .sheet(isPresented: $pickTime) {
            NavigationStack {
                VStack(spacing: 16) {
                    TimeWheelPicker(minutes: $alarmMinutes).frame(maxWidth: .infinity)
                    Text("The latest the alarm goes off. Days on your Schedule use their own time.").font(.footnote).foregroundStyle(.wText2)
                        .multilineTextAlignment(.center)
                    Spacer()
                }
                .padding(20)
                .navigationTitle(tr("Wake by")).navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { pickTime = false; arm() } } }
            }
            .presentationDetents([.medium])
        }
        .sheet(isPresented: $showSchedule) { NavigationStack { SleepScheduleView() } }
        .onChange(of: alarmOn) { _, on in
            if on && dayMask == 0 { dayMask = (1...7).reduce(0) { $0 | (1 << $1) } }
            arm()
        }
        .onChange(of: modeRaw) { arm() }
        .onChange(of: goalRaw) { SleepPlanner.syncReminder() }
    }

    private func headline(_ plan: SleepPlan) -> String {
        let bed = plan.bedtime.wTime
        switch goal {
        case .peak: return tr("Go to bed at %@ tonight to get all the sleep you need.", bed)
        case .perform: return tr("Go to bed at %@ tonight to get 85%% of your sleep need.", bed)
        case .getBy: return tr("Go to bed at %@ tonight to get by tomorrow.", bed)
        case .consistency: return tr("Go to bed at %@ tonight to keep your schedule steady.", bed)
        case .improve: return tr("Go to bed at %@ tonight to sleep a little more than last week.", bed)
        }
    }

    private func bigTime(_ d: Date, _ label: String) -> some View {
        VStack(spacing: 4) {
            Text(d.wTime.displayDigits).font(.system(size: 34, weight: .bold)).monospacedDigit().foregroundStyle(.wText)
                .lineLimit(1).minimumScaleFactor(0.7)
            Text(tr(label)).trackedCaps(11, color: Palette.textSecondary)
        }
    }

    private func alarmCard(_ plan: SleepPlan) -> some View {
        let wakeBy = BandAlarmSync.wakeBy()
        let wakeByText = Fmt.time(minutesOfDay: wakeBy)
        let early = Fmt.time(minutesOfDay: (wakeBy - 30 + 1440) % 1440)
        return WCard(padding: 16) {
            VStack(spacing: 14) {
                HStack {
                    Image(systemName: "alarm.waves.left.and.right").foregroundStyle(.wText2)
                    Spacer()
                    Text("Alarm").trackedCaps(12)
                    Spacer()
                    Toggle(tr("Alarm"), isOn: $alarmOn).labelsHidden().tint(Palette.recoveryHigh)
                }
                HStack(spacing: 10) {
                    alarmBox("Alarm set to", tr(mode.title)) { pickMode = true }
                    alarmBox("Wake by", wakeByText) { pickTime = true }
                }
                .opacity(alarmOn ? 1 : 0.5)
                Text(mode == .exact ? tr("Wakes you at %@.", wakeByText)
                     : mode == .sleepGoal ? tr("Wakes you between %@ and %@ once you've slept your goal, or at %@ at the latest.", early, wakeByText, wakeByText)
                     : tr("Wakes you between %@ and %@ once your recovery is in the green, or at %@ at the latest.", early, wakeByText, wakeByText))
                    .font(.system(size: 13)).foregroundStyle(.wText2).multilineTextAlignment(.center)
                HStack(spacing: 10) {
                    Button { Task { buzzing = true; status = await testBuzz(); buzzing = false } } label: { Label { Text("Test buzz") } icon: { Image(systemName: "waveform").accessibilityHidden(true) } }
                        .buttonStyle(.wWell).disabled(buzzing)
                    Button { Task { status = await BandBuzz.stop() } } label: { Label("Stop buzz", systemImage: "stop.fill") }
                        .buttonStyle(.wWell)
                }
            }
        }
    }

    private func alarmBox(_ label: String, _ value: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 4) {
                Text(tr(label)).trackedCaps(10, color: Palette.textSecondary)
                Text(value.displayDigits).trackedCaps(14)
            }
            .frame(maxWidth: .infinity, minHeight: 60)
            .background(Palette.textPrimary.opacity(0.06), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).stroke(Palette.separator))
        }
        .buttonStyle(.plain)
        .disabled(!alarmOn)
    }

    private var goalSheet: some View {
        NavigationStack {
            List {
                ForEach(SleepGoal.allCases) { g in
                    Button { goalRaw = g.rawValue; pickGoal = false } label: {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(tr(g.title)).font(.body.weight(.semibold)).foregroundStyle(.wText)
                                Text(tr(g.detail)).font(.footnote).foregroundStyle(.wText2)
                            }
                            Spacer()
                            if g == goal { Image(systemName: "checkmark").foregroundStyle(Palette.brand) }
                        }
                    }
                }
            }
            .navigationTitle(tr("Tomorrow I want to")).navigationBarTitleDisplayMode(.inline)
        }
        .presentationDetents([.medium, .large])
    }

    private var modeSheet: some View {
        let nights = BandStore.shared.nights().count
        return NavigationStack {
            List {
                ForEach(AlarmMode.allCases) { m in
                    let locked = nights < m.nightsNeeded
                    Button { if !locked { modeRaw = m.rawValue; pickMode = false } } label: {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(tr(m.title)).font(.body.weight(.semibold)).foregroundStyle(locked ? Palette.textTertiary : Palette.textPrimary)
                                Text(locked ? tr("Unlocks after %lld nights with the band.", m.nightsNeeded) : tr(m.detail))
                                    .font(.footnote).foregroundStyle(.wText2)
                            }
                            Spacer()
                            if locked { Image(systemName: "lock.fill").foregroundStyle(.wText3) }
                            else if m == mode { Image(systemName: "checkmark").foregroundStyle(Palette.brand) }
                        }
                    }
                    .disabled(locked)
                }
                Section {
                    Text("Smart modes move the buzz earlier, never later, using what the band records tonight. The band must stay connected overnight; if it can't sync, it wakes you at your wake-by time.")
                        .font(.footnote).foregroundStyle(.wText2)
                }
            }
            .navigationTitle(tr("Alarm set to")).navigationBarTitleDisplayMode(.inline)
        }
        .presentationDetents([.medium, .large])
    }

    private func arm() { Task { status = await BandAlarmSync.apply(); SleepPlanner.syncReminder() } }

    private func testBuzz() async -> String {
        let strength = AlarmStrength(rawValue: UserDefaults.standard.string(forKey: SettingsKey.alarmStrength) ?? "") ?? .strong
        do {
            try await BandHub.shared.send(.runHaptics(strength.pattern))
            try? await Task.sleep(for: .seconds(4))
            try? await BandHub.shared.send(.stopHaptics)
            return "Sent to the band."
        } catch {
            return BandAlarmSync.message(for: error)
        }
    }
}

/// Diagonal hatching between two end ticks (time-in-bed bar).
private struct HatchBar: View {
    var body: some View {
        Canvas { ctx, size in
            var p = Path()
            var x: CGFloat = -size.height
            while x < size.width {
                p.move(to: CGPoint(x: x, y: size.height)); p.addLine(to: CGPoint(x: x + size.height, y: 0))
                x += 7
            }
            ctx.clip(to: Path(CGRect(origin: .zero, size: size)))
            ctx.stroke(p, with: .color(Palette.textSecondary.opacity(0.7)), lineWidth: 1.2)
            ctx.fill(Path(CGRect(x: 0, y: 0, width: 2, height: size.height)), with: .color(Palette.textPrimary))
            ctx.fill(Path(CGRect(x: size.width - 2, y: 0, width: 2, height: size.height)), with: .color(Palette.textPrimary))
        }
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityHidden(true)
    }
}

/// Schedule: a wake time per weekday. The band alarm uses it automatically.
struct SleepScheduleView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var schedule = WakeSchedule.minutes
    @AppStorage(SettingsKey.usualWake) private var usualWake = 7 * 60
    @State private var editing: Int?

    var body: some View {
        List {
            Section {
                ForEach(weekdays, id: \.self) { day in
                    let on = schedule[day] != nil
                    HStack {
                        Text(Fmt.calendar.weekdaySymbols[day - 1]).foregroundStyle(.wText)
                        Spacer()
                        if on {
                            Button(Fmt.time(minutesOfDay: schedule[day] ?? usualWake)) { editing = day }
                                .font(.body.weight(.semibold)).monospacedDigit()
                        }
                        Toggle(tr("Use a wake time"), isOn: Binding(get: { on }, set: { schedule[day] = $0 ? usualWake : nil }))
                            .labelsHidden().tint(Palette.recoveryHigh)
                    }
                }
            } footer: {
                Text(tr("Days that are off use your usual wake time (%@). The alarm and tonight's bedtime follow the next day's time.", Fmt.time(minutesOfDay: usualWake)))
            }
        }
        .navigationTitle(tr("Schedule")).navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                Button("Save") {
                    WakeSchedule.minutes = schedule
                    Task { _ = await BandAlarmSync.apply(); SleepPlanner.syncReminder() }
                    dismiss()
                }
            }
        }
        .sheet(item: Binding(get: { editing.map { Day(id: $0) } }, set: { editing = $0?.id })) { d in
            NavigationStack {
                TimeWheelPicker(minutes: Binding(get: { schedule[d.id] ?? usualWake }, set: { schedule[d.id] = $0 }))
                    .padding(20)
                    .navigationTitle(Fmt.calendar.weekdaySymbols[d.id - 1]).navigationBarTitleDisplayMode(.inline)
                    .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { editing = nil } } }
            }
            .presentationDetents([.medium])
        }
    }

    private struct Day: Identifiable { let id: Int }

    /// Locale order (Sunday-first in KSA).
    private var weekdays: [Int] {
        let first = Fmt.calendar.firstWeekday
        return (0..<7).map { (first - 1 + $0) % 7 + 1 }
    }
}
