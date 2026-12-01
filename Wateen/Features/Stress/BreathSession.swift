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
    @State private var task: Task<Void, Never>?

    var body: some View {
        Screen(title: kind.title) {
            Text(tr(kind.about)).font(.subheadline).foregroundStyle(.wText)
                .fixedSize(horizontal: false, vertical: true)

            ZStack {
                Circle().fill(CategoryGradient.diagonal(CategoryGradient.ai)).opacity(0.18)
                Circle().fill(CategoryGradient.diagonal(CategoryGradient.ai))
                    .scaleEffect(reduceMotion ? 0.7 : scale)
                    .opacity(0.85)
                VStack(spacing: 4) {
                    Text(running ? tr(label) : tr(finished ? "Done" : "Ready"))
                        .font(.title2.weight(.semibold)).foregroundStyle(.white)
                    if running {
                        Text(Fmt.duration(minutes: max(0, kind.seconds - elapsed) / 60 + 0.99))
                            .font(.footnote).foregroundStyle(.white.opacity(0.85))
                    }
                }
            }
            .frame(width: 240, height: 240)
            .frame(maxWidth: .infinity)
            .accessibilityElement(children: .combine)

            if let s = startHR {
                HStack(spacing: Spacing.xs) {
                    StatTile(value: Fmt.bpm(s), label: "Heart rate before")
                    StatTile(value: endHR.map { Fmt.bpm($0) }, label: "Heart rate after")
                }
            }

            Button {
                running ? stop() : start()
            } label: {
                Text(tr(running ? "Stop" : finished ? "Start again" : "Start"))
            }
            .buttonStyle(PrimaryButtonStyle())
        }
        .onDisappear { stop() }
    }

    private func start() {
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
