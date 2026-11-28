import SwiftUI
import WateenCore

// MARK: - Ramadan mode
//
// On automatically during Ramadan (from the Hijri date), or forced on/off in
// Settings. The person sets when suhoor ends and when iftar is; iftar defaults
// to sunset in Riyadh. Today shows the fast, and the hours left to drink.

enum RamadanSchedule {
    static let riyadh = Coordinates(latitude: 24.7136, longitude: 46.6753)

    static func isActive(now: Date = .now) -> Bool {
        let d = UserDefaults.standard
        let mode = RamadanMode(rawValue: d.string(forKey: SettingsKey.ramadanMode) ?? "") ?? .automatic
        switch mode {
        case .on: return true
        case .off: return false
        case .automatic:
            let adj = d.integer(forKey: SettingsKey.hijriAdjustment)
            return HijriDate(now, adjustmentDays: adj).isRamadan
        }
    }

    static var suhoorEnd: Int {
        let v = UserDefaults.standard.object(forKey: SettingsKey.suhoorEnd) as? Int ?? -1
        return v >= 0 ? v : 4 * 60 + 50
    }

    /// Saved iftar, or sunset in Riyadh today.
    static func iftar(on date: Date = .now) -> Int {
        let v = UserDefaults.standard.object(forKey: SettingsKey.iftarTime) as? Int ?? -1
        if v >= 0 { return v }
        let comps = Calendar.current.dateComponents([.year, .month, .day], from: date)
        if let sunset = SunTimes(coordinates: riyadh, date: comps).sunset {
            let c = Calendar.current.dateComponents([.hour, .minute], from: sunset)
            return (c.hour ?? 17) * 60 + (c.minute ?? 45)
        }
        return 17 * 60 + 45
    }

    static func day(now: Date = .now) -> FastingDay {
        FastingDay(now: now, suhoorEndMinutes: suhoorEnd, iftarMinutes: iftar(on: now))
    }
}

struct RamadanCard: View {
    let now: Date
    let waterToday: Double
    @AppStorage(SettingsKey.waterGoal) private var waterGoal = 2500.0
    @State private var onLockScreen = LiveActivities.isRunning(.fasting)

    var body: some View {
        let day = RamadanSchedule.day(now: now)
        let left = max(0, day.nextChange.timeIntervalSince(now))
        let h = Int(left) / 3600, m = Int(left) % 3600 / 60
        Card {
            VStack(alignment: .leading, spacing: Spacing.s) {
                CardTitle(title: day.state == .fasting ? "Fasting" : "Ramadan · eating window", symbol: "moon.stars.fill", color: Palette.ai)
                HStack(alignment: .lastTextBaseline, spacing: 6) {
                    Text("\(h) h \(m) min").metric(MetricSize.card).foregroundStyle(.wText)
                        .contentTransition(.numericText())
                    Text(day.state == .fasting ? "to iftar" : "until suhoor ends")
                        .font(.subheadline).foregroundStyle(.wText2)
                }
                if let p = day.progress {
                    Meter(value: p, stops: CategoryGradient.ai, height: 8)
                    Text("Iftar at \(day.iftar.formatted(date: .omitted, time: .shortened)).")
                        .font(.footnote).foregroundStyle(.wText2)
                } else {
                    let need = max(0, waterGoal - waterToday)
                    Text(need > 0
                         ? tr("Suhoor ends at %@. About %@ of water to go, spread across the evening.", day.fastStart.formatted(date: .omitted, time: .shortened), Hydration.format(need))
                         : tr("Suhoor ends at %@. Water goal reached.", day.fastStart.formatted(date: .omitted, time: .shortened)))
                        .font(.footnote).foregroundStyle(.wText2)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Button {
                    Task {
                        if onLockScreen { await LiveActivities.stop(.fasting); onLockScreen = false }
                        else { onLockScreen = await LiveActivities.startFasting(day) }
                    }
                } label: {
                    Label(onLockScreen ? "Remove from Lock Screen" : "Show on Lock Screen",
                          systemImage: onLockScreen ? "xmark" : "lock.iphone")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.wSecondary)
            }
        }
    }
}
