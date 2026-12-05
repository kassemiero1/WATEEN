import SwiftUI
import WateenCore

/// Names you give detected workouts, and activities you add by hand.
enum ActivityStore {
    struct Manual: Codable, Hashable, Identifiable {
        var id = UUID()
        var name: String
        var start: Date
        var minutes: Double
        // Filled for typed and recorded activities (older entries have none).
        var type: String?
        var wear: WearLocation?
        var avgHR: Double?
        var maxHR: Double?
        var strain: Double?
        var kcal: Double?
        var zoneMinutes: [Double]?
        /// Heart rate every 10 seconds during a recorded workout.
        var hr: [Double]?
        /// GPS route as [latitude, longitude] pairs.
        var route: [[Double]]?
        var distanceKm: Double?
        var notes: String?
    }

    private static let d = UserDefaults.standard

    static func name(for w: DetectedWorkout) -> String? {
        (d.dictionary(forKey: "activities.names") as? [String: String])?[key(w.start)]
    }

    static func setName(_ name: String, for w: DetectedWorkout) {
        var all = (d.dictionary(forKey: "activities.names") as? [String: String]) ?? [:]
        all[key(w.start)] = name
        d.set(all, forKey: "activities.names")
    }

    static var manual: [Manual] {
        get { (d.data(forKey: "activities.manual")).flatMap { try? JSONDecoder().decode([Manual].self, from: $0) } ?? [] }
        set { d.set(try? JSONEncoder().encode(newValue), forKey: "activities.manual") }
    }

    private static func key(_ t: Date) -> String { String(Int(t.timeIntervalSince1970 / 60)) }
}

/// Strain > Activities: today's detected workouts (tap to name) and manual ones.
struct ActivitiesCard: View {
    let workouts: [DetectedWorkout]
    @State private var manual = ActivityStore.manual
    @State private var naming: DetectedWorkout?
    @State private var adding = false
    @State private var recording = false
    @State private var draftName = ""
    @State private var refresh = 0

    var body: some View {
        let _ = refresh
        let today = manual.filter { Fmt.calendar.isDateInToday($0.start) }
        Card {
            VStack(alignment: .leading, spacing: Spacing.s) {
                if workouts.isEmpty && today.isEmpty {
                    PendingNote(text: "Workouts are detected from heart rate and movement. You can name them, or add one yourself.")
                }
                ForEach(workouts) { w in
                    NavigationLink { WorkoutDetailView(detected: w) } label: {
                        row(title: WorkoutTypeGuess.title(for: w),
                            detail: tr("%@ · %@ · avg %@", w.start.wTime, Fmt.duration(minutes: w.minutes), Fmt.bpm(w.avgHR)),
                            trailing: Fmt.decimal(w.strain), symbol: WorkoutTypeGuess.type(for: w).symbol)
                    }
                    .buttonStyle(.plain)
                    .contextMenu {
                        Button(tr("Rename"), systemImage: "pencil") { draftName = WorkoutTypeGuess.title(for: w); naming = w }
                    }
                }
                ForEach(today) { m in
                    NavigationLink { WorkoutDetailView(manual: m) } label: {
                        row(title: m.name, detail: m.hr != nil
                                ? tr("%@ · %@ · recorded live", m.start.wTime, Fmt.duration(minutes: m.minutes))
                                : tr("%@ · %@ · added by you", m.start.wTime, Fmt.duration(minutes: m.minutes)),
                            trailing: m.strain.map { Fmt.decimal($0) }, symbol: ActivityType.find(m.type)?.symbol ?? "plus.circle")
                    }
                    .buttonStyle(.plain)
                        .contextMenu {
                            Button("Delete", role: .destructive) {
                                manual.removeAll { $0.id == m.id }; ActivityStore.manual = manual
                            }
                        }
                }
                HStack(spacing: Spacing.s) {
                    Button { recording = true } label: { Label("Start workout", systemImage: "record.circle") }
                        .buttonStyle(.wPrimary)
                    Button { adding = true } label: { Label("Add activity", systemImage: "plus") }
                        .buttonStyle(.wSecondary)
                }
            }
        }
        .alert("Name this workout", isPresented: Binding(get: { naming != nil }, set: { if !$0 { naming = nil } })) {
            TextField("e.g. Padel", text: $draftName)
            Button("Save") {
                if let w = naming, !draftName.trimmingCharacters(in: .whitespaces).isEmpty {
                    ActivityStore.setName(draftName.trimmingCharacters(in: .whitespaces), for: w); refresh += 1
                }
                naming = nil
            }
            Button("Cancel", role: .cancel) { naming = nil }
        }
        .fullScreenCover(isPresented: $recording, onDismiss: { manual = ActivityStore.manual }) { LiveWorkoutView() }
        .sheet(isPresented: $adding) {
            AddActivitySheet { m in manual.append(m); ActivityStore.manual = manual }
                .presentationDetents([.medium])
        }
    }

    /// Matches the approved Strain screen: tinted icon tile, title and detail,
    /// strain on the right with a small label.
    private func row(title: String, detail: String, trailing: String?, symbol: String) -> some View {
        HStack(spacing: Spacing.s) {
            Image(systemName: symbol)
                .font(.body.weight(.semibold))
                .foregroundStyle(Palette.activity)
                .frame(width: 40, height: 40)
                .background(Palette.raised, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(tr(title)).font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                Text(detail).font(.caption).foregroundStyle(.wText2)
            }
            Spacer()
            if let trailing {
                VStack(alignment: .trailing, spacing: 0) {
                    Text(trailing).font(.system(.title3, design: .rounded).weight(.bold)).monospacedDigit().foregroundStyle(.wText)
                    Text(tr("strain")).font(.caption2).foregroundStyle(.wText2)
                }
            }
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
    }
}

struct AddActivitySheet: View {
    var onAdd: (ActivityStore.Manual) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var type: String?
    @State private var wear = WearLocation.wrist
    @State private var start = Date.now.addingTimeInterval(-3600)
    @State private var minutes = 45.0

    var body: some View {
        NavigationStack {
            Form {
                NavigationLink {
                    ActivityTypePicker(selection: $type)
                } label: {
                    LabeledContent(tr("Activity"), value: ActivityType.find(type).map { tr($0.name) } ?? tr("Choose"))
                }
                TextField("Name (optional)", text: $name)
                WDatePicker("Started", selection: $start, maximum: Date.now, mode: .dateAndTime)
                Stepper(Fmt.duration(minutes: minutes), value: $minutes, in: 5...300, step: 5)
                Section {
                    Picker("Band worn on", selection: $wear) {
                        ForEach(WearLocation.allCases) { Text(tr($0.title)).tag($0) }
                    }
                } footer: { Text(tr(wear.note)) }
            }
            .navigationTitle("Add activity")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Add") {
                        let typed = name.trimmingCharacters(in: .whitespaces)
                        var m = ActivityStore.Manual(name: typed.isEmpty ? (ActivityType.find(type).map { tr($0.name) } ?? "") : typed,
                                                     start: start, minutes: minutes)
                        m.type = type; m.wear = wear
                        m.strain = WorkoutRecorder.strainFromBand(start: start, minutes: minutes)
                        onAdd(m)
                        dismiss()
                    }
                    .disabled(type == nil && name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
    }
}
