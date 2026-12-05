import SwiftUI
import WateenCore

/// What unlocks after how many nights with the band.
enum CalibrationPlan {
    struct Milestone: Identifiable {
        let nights: Int
        let title: String
        let detail: String
        let symbol: String
        var id: String { title }
    }

    static let milestones: [Milestone] = [
        Milestone(nights: 1, title: "Sleep stages and sleep score", detail: "From your first night.", symbol: "moon.fill"),
        Milestone(nights: 3, title: "Recovery, stress and strain target", detail: "Your baseline HRV and resting heart rate.", symbol: "heart.fill"),
        Milestone(nights: 3, title: "Sleep regularity", detail: "Bed and wake times compared with earlier nights.", symbol: "clock.fill"),
        Milestone(nights: 7, title: "VO2 max estimate", detail: "A rough fitness estimate from your heart rates.", symbol: "lungs.fill"),
        Milestone(nights: 7, title: "Vitals ranges and highlights", detail: "Your normal range for each vital.", symbol: "waveform.path.ecg"),
        Milestone(nights: 14, title: "Journal patterns", detail: "Links between your habits and your nights.", symbol: "book.closed.fill"),
        Milestone(nights: 21, title: "Wateen Age", detail: "How old your habits make your body look.", symbol: "infinity"),
        Milestone(nights: 60, title: "Pace of aging", detail: "Whether your Wateen Age is speeding up or slowing down.", symbol: "speedometer"),
    ]

    /// Nights Wateen has measured with good data.
    static var nights: Int { BandStore.shared.nights().filter { !$0.isImported && !$0.lowQuality }.count }
}

struct CalibrationCard: View {
    let nights: Int
    var body: some View {
        // One countdown everywhere: the next thing that unlocks (night 1 showed
        // "3 more nights", "2 more nights" and "1 of 60" side by side).
        let next = CalibrationPlan.milestones.first { $0.nights > nights }
        let goal = next?.nights ?? 60
        HStack(spacing: Spacing.m) {
            GradientRing(progress: min(1, Double(nights) / Double(goal)), stops: CategoryGradient.ai, size: 54, lineWidth: 6) {
                Text("\(min(nights, goal))".displayDigits).font(.subheadline.bold())
            }
            VStack(alignment: .leading, spacing: 2) {
                Text("Getting to know you").font(.body.weight(.semibold)).foregroundStyle(.wText)
                Text(next.map { tr("%lld of %lld nights to %@.", min(nights, goal), goal, tr($0.title)) } ?? tr("Fully calibrated."))
                    .font(.caption).foregroundStyle(.wText2)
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

struct CalibrationView: View {
    @State private var nights = 0

    var body: some View {
        Screen(title: "Getting to know you", glow: .coach) {
            Text("Wateen compares you only with yourself, so it needs a few nights to learn your normal. Wear the band to sleep: every night counts.")
                .font(.subheadline).foregroundStyle(.wText2)
                .fixedSize(horizontal: false, vertical: true)

            HStack {
                Spacer()
                GradientRing(progress: min(1, Double(nights) / 60), stops: CategoryGradient.ai, size: 140, lineWidth: 12) {
                    VStack(spacing: 0) {
                        Text("\(nights)".displayDigits).font(.system(size: 40, weight: .bold))
                        Text("nights").font(.caption).foregroundStyle(.wText2)
                    }
                }
                Spacer()
            }

            VStack(spacing: 0) {
                ForEach(CalibrationPlan.milestones) { m in
                    let done = nights >= m.nights
                    HStack(alignment: .top, spacing: Spacing.m) {
                        Image(systemName: done ? "checkmark.circle.fill" : m.symbol)
                            .font(.title3)
                            .foregroundStyle(done ? Palette.recovery : Palette.textTertiary)
                            .frame(width: 30)
                            .accessibilityHidden(true)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(tr(m.title)).font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                            Text(tr(m.detail)).font(.caption).foregroundStyle(.wText2)
                            Meter(value: min(1, Double(nights) / Double(m.nights)), stops: done ? CategoryGradient.recovery : CategoryGradient.ai, height: 5)
                        }
                        Text(done ? tr("Ready") : tr("%lld nights", m.nights - nights))
                            .font(.caption.weight(.semibold)).foregroundStyle(done ? Palette.recovery : Palette.textSecondary)
                    }
                    .padding(Spacing.m)
                    .accessibilityElement(children: .combine)
                    Divider().overlay(.wSeparator)
                }
            }
            .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))

            Text("Nights imported from Whoop don't count here: they help baselines, but Wateen learns your band's signals from its own nights.")
                .font(.caption).foregroundStyle(.wText3)
        }
        .task { nights = CalibrationPlan.nights }
    }
}

/// "Wear the band to sleep for N more nights…" with one segment per night.
/// Hidden once the page has what it needs.
struct CalibrationStrip: View {
    let goal: Int
    let done: Int
    let text: String

    var body: some View {
        if done < goal {
            let left = goal - done
            VStack(alignment: .leading, spacing: Spacing.s) {
                HStack(alignment: .top, spacing: Spacing.s) {
                    Image(systemName: "moon.stars.fill").foregroundStyle(Palette.ai).accessibilityHidden(true)
                    Text(tr(text, left))
                        .font(.footnote.weight(.semibold)).foregroundStyle(.wText)
                        .fixedSize(horizontal: false, vertical: true)
                }
                HStack(spacing: 4) {
                    ForEach(0..<goal, id: \.self) { i in
                        Capsule()
                            .fill(i < done ? AnyShapeStyle(CategoryGradient.diagonal(CategoryGradient.ai)) : AnyShapeStyle(.wTrack))
                            .frame(height: 6)
                    }
                }
                .accessibilityHidden(true)
            }
            .padding(Spacing.m)
            .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
            .accessibilityElement(children: .combine)
            .accessibilityValue(tr("%lld of %lld nights", done, goal))
        }
    }
}
