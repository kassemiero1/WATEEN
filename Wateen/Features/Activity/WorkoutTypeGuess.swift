import SwiftUI
import WateenCore

/// Names the type of an auto-detected workout (running, cycling, gym...) from
/// what the band saw: step cadence from the band, average and peak heart rate,
/// and how long it lasted. A guess you can correct; the correction is kept.
enum WorkoutTypeGuess {
    private static let key = "activities.types"   // [minuteStamp: ActivityType.id]

    /// The type you confirmed, or Wateen's guess.
    static func type(for w: DetectedWorkout) -> ActivityType {
        if let id = confirmed(w), let t = ActivityType.find(id) { return t }
        return ActivityType.find(guess(w)) ?? ActivityType.find("other")!
    }

    static func isConfirmed(_ w: DetectedWorkout) -> Bool { confirmed(w) != nil }

    static func confirm(_ id: String, for w: DetectedWorkout) {
        var all = UserDefaults.standard.dictionary(forKey: key) as? [String: String] ?? [:]
        all[stamp(w.start)] = id
        UserDefaults.standard.set(all, forKey: key)
    }

    /// Display name: your own name first, then the type.
    static func title(for w: DetectedWorkout) -> String {
        if let own = ActivityStore.name(for: w) { return own }
        let t = type(for: w)
        // WHOOP names an activity it can't place "Activity" (IMG_6769), not "Other".
        return t.id == "other" && !isConfirmed(w) ? tr("Activity") : tr(t.name)
    }

    /// Rules, simplest first:
    /// - 140+ steps a minute: running (sprints when short and very hard).
    /// - 95-140: walking, or hiking when it's long.
    /// - 40-95 with a high heart rate: court sport or HIIT style (stop-start).
    /// - Under 40 steps a minute with a steady raised heart rate: cycling.
    /// - Under 40 with peaks well above the average: weightlifting / gym.
    static func guess(_ w: DetectedWorkout) -> String {
        let spm = w.stepsPerMinute ?? 0
        let swing = w.maxHR - w.avgHR
        switch spm {
        case 140...:
            return (w.minutes < 15 && swing > 30) ? "sprint" : "run"
        case 95..<140:
            return w.minutes >= 75 ? "hike" : "walk"
        case 40..<95:
            return swing >= 30 ? "padel" : "hiit"
        default:
            if w.stepsPerMinute == nil { return swing >= 25 ? "gym" : "other" }
            return swing < 22 && w.minutes >= 15 ? "cycle" : "gym"
        }
    }

    private static func confirmed(_ w: DetectedWorkout) -> String? {
        (UserDefaults.standard.dictionary(forKey: key) as? [String: String])?[stamp(w.start)]
    }

    private static func stamp(_ t: Date) -> String { String(Int(t.timeIntervalSince1970 / 60)) }
}

/// "Was this a run?" sheet for an auto-detected workout.
struct ConfirmWorkoutSheet: View {
    let workout: DetectedWorkout
    var onDone: () -> Void = {}
    @Environment(\.dismiss) private var dismiss
    @State private var picked: String?
    @State private var picking = false

    var body: some View {
        let guess = WorkoutTypeGuess.type(for: workout)
        NavigationStack {
            VStack(alignment: .leading, spacing: 18) {
                HStack(spacing: 14) {
                    Image(systemName: guess.symbol).font(.w(26, .semibold)).foregroundStyle(Palette.activity)
                        .frame(width: 52, height: 52)
                        .background(Palette.activity.opacity(0.15), in: Circle())
                    VStack(alignment: .leading, spacing: 3) {
                        Text("AUTO-DETECTED").trackedCaps(11, color: Palette.textSecondary)
                        Text(tr("Was this %@?", tr(guess.name))).font(.w(.title3, .semibold)).foregroundStyle(.wText)
                    }
                }
                Text(tr("%@ to %@ · %@ · avg %@ · strain %@",
                        workout.start.wTime, workout.end.wTime, Fmt.duration(minutes: workout.minutes),
                        Fmt.bpm(workout.avgHR), Fmt.decimal(workout.strain)))
                    .font(.w(.subheadline)).foregroundStyle(.wText2)
                Text("Wateen guesses the type from your steps per minute and how your heart rate moved. Confirming teaches it nothing yet, but keeps the right name on your history.")
                    .font(.w(.footnote)).foregroundStyle(.wText3)
                Spacer()
                Button {
                    WorkoutTypeGuess.confirm(guess.id, for: workout); onDone(); dismiss()
                } label: { Text(tr("Yes, %@", tr(guess.name))).frame(maxWidth: .infinity) }
                    .buttonStyle(.wSolid)
                Button { picking = true } label: { Text("Choose another type").frame(maxWidth: .infinity) }
                    .buttonStyle(.wWell)
            }
            .padding(20)
            .navigationDestination(isPresented: $picking) { ActivityTypePicker(selection: $picked) }
            .onChange(of: picked) { _, id in
                if let id { WorkoutTypeGuess.confirm(id, for: workout); onDone(); dismiss() }
            }
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
        }
        .presentationDetents([.medium, .large])
    }
}
