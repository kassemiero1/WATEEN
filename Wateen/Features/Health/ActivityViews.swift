import SwiftUI
import WateenCore

/// Names you give detected workouts, and activities you add by hand.
enum ActivityStore {
    struct Manual: Codable, Hashable, Identifiable {
        var id = UUID()
        var name: String
        var start: Date
        var minutes: Double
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
    @State private var draftName = ""
    @State private var refresh = 0

    var body: some View {
        let _ = refresh
        let today = manual.filter { Calendar.current.isDateInToday($0.start) }
        Card {
            VStack(alignment: .leading, spacing: Spacing.s) {
                if workouts.isEmpty && today.isEmpty {
                    PendingNote(text: "Workouts are detected from heart rate and movement. You can name them, or add one yourself.")
                }
                ForEach(workouts) { w in
                    Button {
                        draftName = ActivityStore.name(for: w) ?? w.guess
                        naming = w
                    } label: {
                        row(title: ActivityStore.name(for: w) ?? w.guess,
                            detail: tr("%@ · %lld min · avg %lld bpm", w.start.formatted(date: .omitted, time: .shortened), Int(w.minutes.rounded()), Int(w.avgHR)),
                            trailing: String(format: "%.1f", w.strain), symbol: "figure.run")
                    }
                    .buttonStyle(.plain)
                }
                ForEach(today) { m in
                    row(title: m.name, detail: tr("%@ · %lld min · added by you", m.start.formatted(date: .omitted, time: .shortened), Int(m.minutes)),
                        trailing: nil, symbol: "plus.circle")
                        .contextMenu {
                            Button("Delete", role: .destructive) {
                                manual.removeAll { $0.id == m.id }; ActivityStore.manual = manual
                            }
                        }
                }
                Button { adding = true } label: { Label("Add activity", systemImage: "plus") }
                    .buttonStyle(.wSecondary)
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
                Text(LocalizedStringKey(title)).font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                Text(detail).font(.caption).foregroundStyle(.wText2)
            }
            Spacer()
            if let trailing {
                VStack(alignment: .trailing, spacing: 0) {
                    Text(trailing).font(.system(.title3, design: .rounded).weight(.bold)).monospacedDigit().foregroundStyle(.wText)
                    Text("strain").font(.caption2).foregroundStyle(.wText2)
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
    @State private var start = Date.now.addingTimeInterval(-3600)
    @State private var minutes = 45.0

    var body: some View {
        NavigationStack {
            Form {
                TextField("Activity, e.g. Padel", text: $name)
                DatePicker("Started", selection: $start, in: ...Date.now)
                Stepper("\(Int(minutes)) min", value: $minutes, in: 5...300, step: 5)
            }
            .navigationTitle("Add activity")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Add") {
                        onAdd(ActivityStore.Manual(name: name.trimmingCharacters(in: .whitespaces), start: start, minutes: minutes))
                        dismiss()
                    }
                    .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
    }
}
