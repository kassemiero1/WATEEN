import SwiftUI
import WateenCore

/// Settings for heart-rate zones: max heart rate (automatic or yours) and
/// optional manual zones. Reached from Strain > Heart rate zones > Edit.
struct HeartZonesView: View {
    @AppStorage(SettingsKey.hrMaxUser) private var maxUser = 0.0
    @AppStorage(SettingsKey.hrHighestSeen) private var highestSeen = 0.0
    @AppStorage(SettingsKey.hrManualZones) private var manualRaw = ""
    @ObservedObject private var insights = BandInsights.shared
    @State private var bounds: [Double] = []

    private var resting: Double { (insights.baseline.restingHR?.mean ?? insights.night?.restingHR ?? 60).rounded() }
    private var formulaMax: Double { HeartZones.ageMax(age: SettingsKey.age) }
    private var zones: HeartZones { ZoneSettings.zones(restingHR: resting) }

    var body: some View {
        Form {
            Section {
                Toggle(tr("Set my own max heart rate"), isOn: Binding(
                    get: { maxUser > 0 },
                    set: { maxUser = $0 ? ZoneSettings.maxHR() : 0 }))
                if maxUser > 0 {
                    Stepper(value: $maxUser, in: 120...230, step: 1) {
                        row("Max heart rate", Fmt.bpm(maxUser))
                    }
                } else {
                    row("Max heart rate", Fmt.bpm(ZoneSettings.maxHR()))
                }
                row("Resting heart rate", Fmt.bpm(resting))
            } footer: {
                Text(maxUser > 0
                     ? tr("Your own number is used for zones, strain and calories.")
                     : highestSeen > formulaMax
                        ? tr("Automatic: the highest heart rate your band has seen (%@), because it's above the age formula (%@).", Fmt.bpm(highestSeen), Fmt.bpm(formulaMax))
                        : tr("Automatic: the age formula 208 − 0.7 × age (%@), until the band sees a higher heart rate. A max from a hard test is more accurate.", Fmt.bpm(formulaMax)))
            }

            Section {
                Toggle(tr("Set zones by hand"), isOn: Binding(
                    get: { !manualRaw.isEmpty },
                    set: { on in
                        if on {
                            bounds = zones.lowerBounds
                            save()
                        } else {
                            manualRaw = ""
                        }
                    }))
                ForEach(0..<5, id: \.self) { i in
                    if !manualRaw.isEmpty, bounds.count == 5 {
                        Stepper(value: Binding(get: { bounds[i] }, set: { bounds[i] = $0; save() }),
                                in: stepRange(i), step: 1) {
                            zoneRow(i)
                        }
                    } else {
                        zoneRow(i)
                    }
                }
            } header: {
                Text("Zones")
            } footer: {
                Text(manualRaw.isEmpty
                     ? tr("Karvonen method: each zone is a share of your heart-rate reserve (max minus resting), from 50 % for zone 1 to 90 % for zone 5. Zones follow your resting heart rate as it changes.")
                     : tr("Manual zones stay as you set them. Each zone starts at the bpm shown."))
            }
        }
        .navigationTitle(tr("Heart rate zones"))
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { bounds = ZoneSettings.manualBounds ?? zones.lowerBounds }
        .onDisappear { insights.refresh() }
    }

    private func save() {
        manualRaw = bounds.map { String(Int($0)) }.joined(separator: ",")
    }

    private func stepRange(_ i: Int) -> ClosedRange<Double> {
        let low: Double = i == 0 ? resting + 1 : bounds[i - 1] + 1
        let high: Double = i == 4 ? zones.maxHR - 1 : bounds[i + 1] - 1
        return low...max(low, high)
    }

    private func zoneRow(_ i: Int) -> some View {
        let z = zones
        return HStack {
            Circle().fill(ZoneColor.all[i]).frame(width: 10, height: 10).accessibilityHidden(true)
            Text(tr("Zone %lld", i + 1))
            Spacer()
            Text(tr("%lld–%lld bpm", Int(z.lowerBounds[i]), Int(z.upperBounds[i]))).foregroundStyle(.secondary).monospacedDigit()
        }
        .accessibilityElement(children: .combine)
    }

    private func row(_ label: String, _ value: String) -> some View {
        HStack {
            Text(tr(label))
            Spacer()
            Text(value).foregroundStyle(.secondary).monospacedDigit()
        }
    }
}
