import SwiftUI
import WateenCore

/// A workout in progress: the clock, live heart rate from the band, each exercise's sets
/// (tick a set when it's done), a rest timer, and Finish. Strain isn't touched.
struct StrengthSessionView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var band = BandHub.ble
    @State var session: StrengthSession
    @State private var picking = false
    @State private var restUntil: Date?
    @State private var confirmDiscard = false
    @State private var summary: [StrengthRecord]?
    @AppStorage("strength.rest") private var restSeconds = 90

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    header
                    if session.exercises.isEmpty {
                        Text("Add your first exercise to start logging sets.")
                            .font(.system(size: 16)).foregroundStyle(.wText2).padding(.top, 10)
                    }
                    ForEach($session.exercises) { $e in
                        exerciseCard($e)
                    }
                    darkPill("Add exercise") { picking = true }
                    whitePill("Finish workout") { finish() }
                        .disabled(session.doneSets.isEmpty)
                        .opacity(session.doneSets.isEmpty ? 0.5 : 1)
                    if session.doneSets.isEmpty {
                        Text("Tick at least one set to finish.").font(.footnote).foregroundStyle(.wText2).frame(maxWidth: .infinity)
                    }
                }
                .padding(.horizontal, 20).padding(.bottom, restUntil == nil ? 30 : 110)
            }
            .scrollDismissesKeyboard(.interactively)
            .whoopPage()
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button { if session.doneSets.isEmpty { dismiss() } else { confirmDiscard = true } } label: {
                        Image(systemName: "xmark").font(.system(size: 17, weight: .semibold))
                    }
                    .accessibilityLabel(tr("Close"))
                }
                ToolbarItem(placement: .principal) { Text(session.name).homeCaps(15).lineLimit(1) }
            }
            .tint(.wText)
            .safeAreaInset(edge: .bottom) { if let restUntil { restBar(restUntil) } }
            .confirmationDialog(tr("Leave without saving?"), isPresented: $confirmDiscard, titleVisibility: .visible) {
                Button(tr("Discard workout"), role: .destructive) { dismiss() }
                Button(tr("Keep going"), role: .cancel) {}
            }
            .sheet(isPresented: $picking) {
                ExercisePicker { name in
                    session.exercises.append(StrengthExercise(name: name, sets: StrengthStore.shared.last(name) ?? [StrengthSet(reps: 10)]))
                }
            }
            .sheet(isPresented: Binding(get: { summary != nil }, set: { if !$0 { summary = nil; dismiss() } })) {
                StrengthSummarySheet(session: session, records: summary ?? [])
            }
        }
        .onAppear { UIApplication.shared.isIdleTimerDisabled = true }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
    }

    private var header: some View {
        HStack(alignment: .firstTextBaseline) {
            TimelineView(.periodic(from: session.start, by: 1)) { ctx in
                Text(clock(ctx.date.timeIntervalSince(session.start))).font(.system(size: 44, weight: .bold)).monospacedDigit().foregroundStyle(.wText)
            }
            Spacer()
            if let bpm = band.liveBPM {
                HStack(spacing: 6) {
                    Image(systemName: "heart.fill").foregroundStyle(Palette.recoveryLow).accessibilityHidden(true)
                    Text(verbatim: "\(bpm)").font(.system(size: 22, weight: .bold)).monospacedDigit().foregroundStyle(.wText)
                    Text("bpm").font(.system(size: 13)).foregroundStyle(.wText2)
                }
                .accessibilityElement(children: .combine)
            }
        }
        .padding(.top, 8)
    }

    private func exerciseCard(_ e: Binding<StrengthExercise>) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text(tr(e.wrappedValue.name)).font(.system(size: 19, weight: .semibold)).foregroundStyle(.wText)
                Spacer()
                Menu {
                    Button(tr("Remove exercise"), systemImage: "trash", role: .destructive) {
                        session.exercises.removeAll { $0.id == e.wrappedValue.id }
                    }
                } label: {
                    Image(systemName: "ellipsis").font(.system(size: 17, weight: .semibold)).frame(width: 44, height: 36)
                }
                .accessibilityLabel(tr("More for %@", tr(e.wrappedValue.name)))
            }
            ForEach(e.sets) { $set in
                SetEditRow(index: (e.wrappedValue.sets.firstIndex { $0.id == set.id } ?? 0) + 1, set: $set) {
                    restUntil = .now.addingTimeInterval(TimeInterval(restSeconds))
                }
            }
            HStack {
                Button {
                    let last = e.wrappedValue.sets.last
                    e.wrappedValue.sets.append(StrengthSet(kg: last?.kg, reps: last?.reps))
                } label: {
                    Label(tr("Add set"), systemImage: "plus").font(.system(size: 15, weight: .medium)).frame(minHeight: 40)
                }
                .buttonStyle(.plain).foregroundStyle(.wText)
                Spacer()
                if e.wrappedValue.sets.count > 1 {
                    Button { e.wrappedValue.sets.removeLast() } label: {
                        Label(tr("Remove set"), systemImage: "minus").font(.system(size: 15)).frame(minHeight: 40)
                    }
                    .buttonStyle(.plain).foregroundStyle(.wText2)
                }
            }
        }
        .padding(18)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }

    private func restBar(_ until: Date) -> some View {
        TimelineView(.periodic(from: .now, by: 1)) { ctx in
            let left = max(0, until.timeIntervalSince(ctx.date))
            HStack(spacing: 14) {
                Image(systemName: "timer").font(.system(size: 18)).accessibilityHidden(true)
                Text(left > 0 ? tr("Rest %@", clock(left)) : tr("Rest over. Next set.")).font(.system(size: 17, weight: .semibold)).monospacedDigit()
                Spacer()
                Button { restUntil = until.addingTimeInterval(30) } label: { Text(verbatim: "+30s").font(.system(size: 15, weight: .semibold)).frame(minWidth: 44, minHeight: 40) }
                    .accessibilityLabel(tr("Add 30 seconds"))
                Button { restUntil = nil } label: { Text("Skip").homeCaps(12).frame(minWidth: 44, minHeight: 40) }
            }
            .buttonStyle(.plain)
            .foregroundStyle(.black)
            .padding(.horizontal, 20).padding(.vertical, 8)
            .background(left > 0 ? Color.white : Palette.recoveryHigh, in: Capsule())
            .padding(.horizontal, 16).padding(.bottom, 6)
            .onChange(of: left == 0) { _, over in if over { UINotificationFeedbackGenerator().notificationOccurred(.warning) } }
        }
    }

    private func clock(_ t: TimeInterval) -> String {
        let s = Int(t)
        return s >= 3600 ? String(format: "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String(format: "%d:%02d", s / 60, s % 60)
    }

    private func finish() {
        session.minutes = Date.now.timeIntervalSince(session.start) / 60
        summary = StrengthStore.shared.finish(session)
    }
}

/// After Finish: time, sets, volume and any new records.
struct StrengthSummarySheet: View {
    let session: StrengthSession
    let records: [StrengthRecord]
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 22) {
                    Image(systemName: "checkmark.circle.fill").font(.system(size: 54)).foregroundStyle(Palette.recoveryHigh)
                        .frame(maxWidth: .infinity).accessibilityHidden(true)
                    Text("Workout saved").font(.system(size: 26, weight: .semibold)).foregroundStyle(.wText).frame(maxWidth: .infinity)
                    HStack(spacing: 10) {
                        stat(Fmt.clock(minutes: session.minutes), "Time")
                        stat("\(session.doneSets.count)", "Sets")
                        stat(Fmt.number(session.volume), "kg lifted")
                    }
                    if !records.isEmpty {
                        VStack(alignment: .leading, spacing: 10) {
                            Text("New personal records").homeCaps(13, color: Palette.textSecondary)
                            ForEach(records, id: \.exercise) { r in
                                HStack {
                                    Image(systemName: "trophy.fill").foregroundStyle(Palette.caution).accessibilityHidden(true)
                                    Text(tr(r.exercise)).foregroundStyle(.wText)
                                    Spacer()
                                    Text(tr("%@ kg × %lld", Fmt.decimal(r.kg), r.reps)).fontWeight(.semibold).monospacedDigit().foregroundStyle(.wText)
                                }
                                .accessibilityElement(children: .combine)
                            }
                        }
                        .padding(18)
                        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                    }
                    Text("Saved as a Weightlifting activity: it counts towards Strength activity time. Strain stays based on your heart rate.")
                        .font(.footnote).foregroundStyle(.wText2)
                    whitePill("Done") { dismiss() }
                }
                .padding(20)
            }
            .whoopPage()
        }
        .interactiveDismissDisabled()
    }

    private func stat(_ value: String, _ label: String) -> some View {
        VStack(spacing: 6) {
            Text(value.displayDigits).font(.system(size: 22, weight: .bold)).monospacedDigit().foregroundStyle(.wText).lineLimit(1).minimumScaleFactor(0.6)
            Text(tr(label)).font(.system(size: 12)).foregroundStyle(.wText2)
        }
        .frame(maxWidth: .infinity)
        .padding(14)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .accessibilityElement(children: .combine)
    }
}
