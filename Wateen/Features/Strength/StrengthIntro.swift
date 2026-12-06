import SwiftUI

// MARK: - Strength Trainer first open (REC-13)
//
// WHOOP's five pages: title and text at the bottom, a caps label beside a round
// gradient arrow. WHOOP's pages say lifting adds Muscular Load to Strain; in Wateen
// logged lifting never changes Strain, so page two says that plainly instead.

struct StrengthIntroView: View {
    let done: () -> Void
    @State private var page = 0

    private let pages: [(symbol: String, title: String, text: String)] = [
        ("dumbbell.fill", "Welcome to Strength Trainer",
         "Log every set as you lift and see your strength grow, workout by workout."),
        ("heart.text.square.fill", "Strain stays heart-based",
         "Wateen's Strain comes from your heart rate on the band. Logging sets doesn't change it, so Strain means the same thing every day."),
        ("list.bullet.clipboard.fill", "Track every set",
         "Weight, reps and a rest timer between sets. Wateen fills in last time's weights so you know what to beat."),
        ("chart.bar.fill", "Visualize your training journey",
         "Weekly volume, personal records and every workout you finish, kept on this iPhone."),
        ("figure.strengthtraining.traditional", "Let's start lifting!",
         "Open Strength Trainer while you train so every set is logged."),
    ]

    var body: some View {
        let p = pages[page]
        ZStack(alignment: .bottomLeading) {
            LinearGradient(colors: [Color(hex: 0x23303A), Color(hex: 0x0B0D10)], startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea()
            Image(systemName: p.symbol)
                .font(.system(size: 150, weight: .light))
                .foregroundStyle(LinearGradient(colors: [Color(hex: 0x8C9BFF), Color(hex: 0x3A3F4A)], startPoint: .top, endPoint: .bottom))
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .padding(.bottom, 200)
                .id(page)
                .transition(.opacity)
                .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: 14) {
                Text(tr(p.title)).font(.system(size: 30, weight: .semibold)).foregroundStyle(.white)
                    .fixedSize(horizontal: false, vertical: true)
                Text(tr(p.text)).font(.system(size: 17)).foregroundStyle(.white.opacity(0.72)).lineSpacing(3)
                    .fixedSize(horizontal: false, vertical: true)
                HStack(spacing: 22) {
                    Spacer()
                    Text(tr(page == 0 ? "Get started" : page == pages.count - 1 ? "Done" : "Next")).homeCaps(14, color: .white)
                    Button(action: next) {
                        Image(systemName: page == pages.count - 1 ? "checkmark" : "arrow.forward")
                            .font(.system(size: 24, weight: .semibold)).foregroundStyle(.white)
                            .flipsForRightToLeftLayoutDirection(page != pages.count - 1)
                            .frame(width: 80, height: 80)
                            .background(LinearGradient(colors: CategoryGradient.ai, startPoint: .topLeading, endPoint: .bottomTrailing), in: Circle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(tr(page == pages.count - 1 ? "Done" : "Next"))
                }
                .padding(.top, 20)
            }
            .padding(.horizontal, 28).padding(.bottom, 24)
        }
        .overlay(alignment: .topLeading) {
            Button(action: done) {
                Image(systemName: "xmark").font(.system(size: 20, weight: .semibold)).foregroundStyle(.white)
                    .frame(width: 44, height: 44)
            }
            .buttonStyle(.plain)
            .padding(.leading, 16).padding(.top, 6)
            .accessibilityLabel(tr("Close"))
        }
        .environment(\.colorScheme, .dark)
    }

    private func next() {
        if page == pages.count - 1 { done() } else { withAnimation(.easeInOut(duration: 0.25)) { page += 1 } }
    }
}

/// WHOOP's full-screen blue 3, 2, 1 before a workout starts.
struct StrengthCountdown: View {
    let finished: () -> Void
    @State private var n = 3

    var body: some View {
        ZStack {
            LinearGradient(colors: [Color(hex: 0x62A6E6), Color(hex: 0x0088E6), Color(hex: 0x12285C)], startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea()
            Text(verbatim: "\(n)".displayDigits).font(.system(size: 120, weight: .bold)).foregroundStyle(.white)
                .contentTransition(.numericText(countsDown: true))
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel(tr("Starting in %lld", n))
        .task {
            for _ in 0..<3 {
                try? await Task.sleep(for: .seconds(1))
                if n > 1 { withAnimation { n -= 1 } } else { break }
            }
            finished()
        }
    }
}
