import SwiftUI
import UIKit

/// Guided breathing: calm (slow, long exhales), cyclic sighing, and wake-up (fast breaths with holds).
enum BreathKind: String, CaseIterable, Identifiable {
    case calm, sigh, energise
    var id: Self { self }

    var title: String {
        switch self {
        case .calm: "Slow down"
        case .sigh: "Sighing breath"
        case .energise: "Wake up"
        }
    }

    var subtitle: String {
        switch self {
        case .calm: "Relax · 6 breaths a minute · 3 min"
        case .sigh: "Relax · two inhales, long exhale · 5 min"
        case .energise: "Alert · 3 rounds of 30 fast breaths"
        }
    }

    var about: String {
        switch self {
        case .calm: "Breathe in through the nose for 4 seconds, out slowly for 6. Slow breathing with longer exhales raises HRV and calms the nervous system."
        case .sigh: "Two inhales through the nose (a full one, then a short top-up), then a long, slow exhale through the mouth. Studied as 'cyclic sighing' for daily stress."
        case .energise: "Take 30 quick, full breaths, then breathe out and hold for 15 seconds. Repeat 3 times. Sit down: it can make you dizzy. Never do it in water, while driving or standing."
        }
    }

    var symbol: String {
        switch self {
        case .calm: "wind"
        case .sigh: "lungs.fill"
        case .energise: "bolt.heart.fill"
        }
    }

    /// The steps of one cycle: (label, seconds, target circle size 0-1).
    var cycle: [(String, Double, Double)] {
        switch self {
        case .calm: [("Breathe in", 4, 1), ("Breathe out", 6, 0.35)]
        case .sigh: [("Breathe in", 2, 0.8), ("In a little more", 1, 1), ("Long breath out", 6, 0.35)]
        case .energise: [("In", 0.9, 1), ("Out", 0.9, 0.45)]
        }
    }

    /// The settings rows on its details page: (label, value, symbol).
    var rows: [(String, String, String)] {
        switch self {
        case .calm: [("Breathing rate", tr("4s | 6s"), "lungs"), ("Duration", tr("%lld min", 3), "stopwatch")]
        case .sigh: [("Breathing rate", tr("2s+1s | 6s"), "lungs"), ("Duration", tr("%lld min", 5), "stopwatch")]
        case .energise: [("Breathing reps", "30", "lungs"), ("Rounds", "3", "arrow.triangle.2.circlepath")]
        }
    }

    var steps: [String] {
        switch self {
        case .calm: ["Sit or lie comfortably and relax your shoulders.", "Breathe in through your nose as the circle grows, for 4 seconds.", "Breathe out slowly as it shrinks, for 6 seconds."]
        case .sigh: ["Breathe in fully through your nose.", "Top up with a short second breath in.", "Let it all out slowly through your mouth."]
        case .energise: ["Take 30 quick, full breaths with the circle.", "Breathe out and hold for 15 seconds.", "Repeat for 3 rounds, then breathe normally."]
        }
    }

    var benefits: String {
        switch self {
        case .calm: "Slow breathing with longer exhales lowers your heart rate and raises HRV, which helps your body switch from stress to rest."
        case .sigh: "A few minutes of cyclic sighing a day has been shown to improve mood and lower breathing rate at rest more than meditation alone."
        case .energise: "Fast breathing with holds raises your heart rate and adrenaline for a short time, which can make you feel more alert and focused."
        }
    }

    /// Total seconds for the session.
    var seconds: Double {
        switch self {
        case .calm: 180
        case .sigh: 300
        case .energise: 3 * (30 * 1.8 + 15)
        }
    }
}

struct BreathRow: View {
    let kind: BreathKind
    var body: some View {
        HStack(spacing: Spacing.m) {
            Image(systemName: kind.symbol)
                .font(.body.weight(.semibold)).foregroundStyle(Palette.ai)
                .frame(width: 40, height: 40)
                .background(.wRaised, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(tr(kind.title)).font(.body.weight(.semibold)).foregroundStyle(.wText)
                Text(tr(kind.subtitle)).font(.caption).foregroundStyle(.wText2)
            }
            Spacer()
            Image(systemName: "chevron.forward").font(.footnote.weight(.semibold)).foregroundStyle(.wText3)
        }
        .padding(Spacing.m)
        .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
    }
}

/// WHOOP-036…040: SESSION DETAILS. A hero in the session's colour, the big caps title,
/// what it does, its breathing and length rows, how to do it, benefits, and a sticky
/// outlined START EXERCISE. Starting runs the guided breathing on the same page.
struct BreathSessionView: View {
    let kind: BreathKind
    @ObservedObject private var band = BandHub.ble
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var running = false
    @State private var label = ""
    @State private var scale = 0.35
    @State private var elapsed = 0.0
    @State private var startHR: Int?
    @State private var endHR: Int?
    @State private var finished = false
    @State private var started = false
    @State private var task: Task<Void, Never>?

    private static let blue = Color(hex: 0x5AA9E6)

    var body: some View {
        ZStack(alignment: .top) {
            hero.ignoresSafeArea()
            ScrollView {
                if started { runner } else { details }
            }
            .scrollIndicators(.hidden)
        }
        .background(Color(light: 0xF2F3F5, dark: 0x101418).ignoresSafeArea())
        .safeAreaInset(edge: .bottom) {
            Button { running ? stop() : start() } label: {
                Text(tr(running ? "Stop" : finished ? "Start again" : "Start exercise"))
                    .homeCaps(15, color: Self.blue)
                    .frame(maxWidth: .infinity, minHeight: 58)
                    .background(Color(light: 0xF2F3F5, dark: 0x101418), in: Capsule())
                    .overlay(Capsule().stroke(Self.blue, lineWidth: 2.5))
            }
            .buttonStyle(.plain)
            .padding(.horizontal, 40).padding(.bottom, 8)
        }
        .toolbarBackground(.hidden, for: .navigationBar)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .principal) { Text("Session details").homeCaps(15) } }
        .onDisappear { stop() }
    }

    private var hero: some View {
        let tint: [Color] = switch kind {
        case .calm: [Color(hex: 0x4E6A82), Color(hex: 0x2C3E4E)]
        case .sigh: [Color(hex: 0x5D6F7E), Color(hex: 0x33424F)]
        case .energise: [Color(hex: 0xB8323A), Color(hex: 0x5A1A22)]
        }
        return LinearGradient(colors: tint + [Color(light: 0xF2F3F5, dark: 0x101418)], startPoint: .top, endPoint: .bottom)
            .frame(height: 520)
            .opacity(0.9)
            .accessibilityHidden(true)
    }

    private var details: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(tr(kind.title)).font(.system(size: 30, weight: .bold)).tracking(2.4).textCase(.uppercase)
                .foregroundStyle(.white).padding(.top, 70)
                .accessibilityAddTraits(.isHeader)
            Text(tr(kind.about)).font(.system(size: 17)).foregroundStyle(.white.opacity(0.72))
                .fixedSize(horizontal: false, vertical: true).padding(.top, 22)
            VStack(spacing: 12) {
                ForEach(kind.rows, id: \.0) { r in
                    HStack(spacing: 18) {
                        Image(systemName: r.2).font(.system(size: 22, weight: .light)).foregroundStyle(.white.opacity(0.7))
                            .frame(width: 34).accessibilityHidden(true)
                        Text(tr(r.0)).homeCaps(14, color: .white)
                        Spacer()
                        Text(r.1.displayDigits).font(.system(size: 22, weight: .bold)).monospacedDigit().foregroundStyle(.white)
                    }
                    .padding(.horizontal, 22).frame(minHeight: 70)
                    .background(Color.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .accessibilityElement(children: .combine)
                }
            }
            .padding(.top, 34)
            Text("How to do it").font(.system(size: 21, weight: .medium)).foregroundStyle(.wText).padding(.top, 40)
            ForEach(Array(kind.steps.enumerated()), id: \.offset) { i, step in
                HStack(alignment: .firstTextBaseline, spacing: 12) {
                    Text(verbatim: "\(i + 1)".displayDigits).font(.system(size: 15, weight: .bold)).foregroundStyle(.wText2).frame(width: 18)
                    Text(tr(step)).font(.system(size: 17)).foregroundStyle(.wText2).fixedSize(horizontal: false, vertical: true)
                }
                .padding(.top, 12)
            }
            Text("Benefits").font(.system(size: 21, weight: .medium)).foregroundStyle(.wText).padding(.top, 34)
            Text(tr(kind.benefits)).font(.system(size: 17)).foregroundStyle(.wText2)
                .fixedSize(horizontal: false, vertical: true).padding(.top, 12)
            if kind == .energise {
                Label { Text("Sit or lie down. Never do it in water, while driving or standing.") } icon: { Image(systemName: "exclamationmark.triangle").foregroundStyle(Palette.caution) }
                    .font(.system(size: 15)).foregroundStyle(.wText).padding(.top, 20)
            }
        }
        .padding(.horizontal, 24).padding(.bottom, 30)
    }

    private var runner: some View {
        VStack(spacing: 30) {
            Text(tr(kind.title)).homeCaps(18, color: .white).padding(.top, 40)
            ZStack {
                Circle().fill(Color.white.opacity(0.10))
                Circle().stroke(Color.white.opacity(0.35), lineWidth: 1.5)
                Circle().fill(Self.blue.opacity(0.75))
                    .scaleEffect(reduceMotion ? 0.7 : scale)
                VStack(spacing: 6) {
                    Text(running ? tr(label) : tr(finished ? "Done" : "Ready"))
                        .font(.system(size: 24, weight: .semibold)).foregroundStyle(.white)
                    if running {
                        Text(Fmt.duration(minutes: max(0, kind.seconds - elapsed) / 60 + 0.99).displayDigits)
                            .font(.system(size: 15)).foregroundStyle(.white.opacity(0.85))
                    }
                }
            }
            .frame(width: 260, height: 260)
            .accessibilityElement(children: .combine)

            if let s = startHR {
                HStack(spacing: 12) {
                    hrTile(Fmt.bpm(s), "Heart rate before")
                    hrTile(endHR.map { Fmt.bpm($0) } ?? "—", "Heart rate after")
                }
            } else if running {
                Text("Wear your band to see your heart rate before and after.").font(.footnote).foregroundStyle(.wText2)
                    .multilineTextAlignment(.center)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 24).padding(.bottom, 30)
    }

    private func hrTile(_ value: String, _ label: String) -> some View {
        VStack(spacing: 6) {
            Text(value.displayDigits).font(.system(size: 24, weight: .bold)).monospacedDigit().foregroundStyle(.wText)
            Text(tr(label)).homeCaps(11, color: Palette.textSecondary)
        }
        .frame(maxWidth: .infinity).padding(.vertical, 16)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .accessibilityElement(children: .combine)
    }

    private func start() {
        started = true
        finished = false; endHR = nil; elapsed = 0
        startHR = band.liveBPM
        running = true
        UIApplication.shared.isIdleTimerDisabled = true
        task = Task { @MainActor in
            let haptic = UIImpactFeedbackGenerator(style: .soft)
            var round = 0
            while running && elapsed < kind.seconds {
                if kind == .energise {
                    for _ in 0..<30 where running {
                        for (l, sec, size) in kind.cycle where running {
                            await step(l, sec, size, haptic)
                        }
                    }
                    guard running else { break }
                    await step("Breathe out and hold", 15, 0.35, haptic)
                    round += 1
                    if round >= 3 { break }
                } else {
                    for (l, sec, size) in kind.cycle where running {
                        await step(l, sec, size, haptic)
                    }
                }
            }
            if running { finish() }
        }
    }

    private func step(_ l: String, _ sec: Double, _ size: Double, _ haptic: UIImpactFeedbackGenerator) async {
        label = l
        haptic.impactOccurred()
        withAnimation(.easeInOut(duration: sec)) { scale = size }
        try? await Task.sleep(nanoseconds: UInt64(sec * 1_000_000_000))
        elapsed += sec
    }

    private func finish() {
        running = false
        finished = true
        endHR = band.liveBPM
        UIApplication.shared.isIdleTimerDisabled = false
        UINotificationFeedbackGenerator().notificationOccurred(.success)
        UserDefaults.standard.set(UserDefaults.standard.integer(forKey: Achievements.breathKey) + 1, forKey: Achievements.breathKey)
        Achievements.shared.refresh()
    }

    private func stop() {
        task?.cancel()
        if running { running = false; endHR = band.liveBPM }
        UIApplication.shared.isIdleTimerDisabled = false
    }
}
