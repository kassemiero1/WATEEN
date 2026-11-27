import SwiftUI

/// Placeholder for screens that need the Whoop band. It says what will live
/// here, so the empty tab still explains the app instead of looking broken.
struct BandPendingView: View {
    enum Feature {
        case sleep, strain, lab

        var title: String {
            switch self {
            case .sleep: "Sleep"
            case .strain: "Strain"
            case .lab: "Lab"
            }
        }
        var symbol: String {
            switch self {
            case .sleep: "moon.zzz.fill"
            case .strain: "flame.fill"
            case .lab: "flask.fill"
            }
        }
        var tint: Color {
            switch self {
            case .sleep: .wSleep
            case .strain: .wStrain
            case .lab: .wAccentInk
            }
        }
        var promise: String {
            switch self {
            case .sleep: "Sleep stages, efficiency, consistency and sleep need, scored against your own baseline."
            case .strain: "Day strain from heart rate, workouts detected automatically, and heart-rate zones."
            case .lab: "Experiments on your own data: does late caffeine change your HRV? Does an earlier Isha walk help deep sleep?"
            }
        }
    }

    let feature: Feature

    var body: some View {
        Screen(title: feature.title) {
            Card(hero: true, padding: Spacing.l) {
                VStack(alignment: .leading, spacing: Spacing.m) {
                    Image(systemName: feature.symbol)
                        .font(.title.weight(.semibold))
                        .foregroundStyle(feature.tint)
                        .accessibilityHidden(true)
                    Text("Waiting for your band")
                        .font(.title2.weight(.bold).width(.condensed))
                        .foregroundStyle(.wText)
                    Text(feature.promise)
                        .font(.body)
                        .foregroundStyle(.wText2)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            BandStatusRow()
        }
    }
}

/// Compact band status, shown on Today and the pending tabs.
struct BandStatusRow: View {
    var body: some View {
        HStack(spacing: Spacing.s) {
            Circle().fill(.wText3).frame(width: 8, height: 8).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text("Whoop 5.0 · not paired").font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                Text("Pairing arrives with the Bluetooth layer.").font(.footnote).foregroundStyle(.wText2)
            }
            Spacer()
        }
        .padding(Spacing.m)
        .background(.wRaised, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        .accessibilityElement(children: .combine)
    }
}
