import SwiftUI

// MARK: - Health tab
//
// The hub for band data. Sleep and Strain are pushed from here (and from the
// cards on Today) so the tab bar stays at five. Until the band is paired, each
// screen keeps its full shape but shows honest empty states: an empty ring
// track and a dash, never a fake zero.

enum HealthRoute: Hashable { case sleep, strain, alarm }

struct HealthView: View {
    @AppStorage(SettingsKey.featureCycle) private var cycle = false
    @AppStorage(SettingsKey.sex) private var sex: Sex = .unset

    var body: some View {
        Screen(title: "Health") {
            Text("Recovery, sleep and strain from your band.")
                .font(.footnote.weight(.semibold)).foregroundStyle(.wText2)
                .padding(.top, -Spacing.m)

            Card {
                VStack(alignment: .leading, spacing: Spacing.s) {
                    CardTitle(title: "Recovery", symbol: "heart.fill", color: Palette.recovery)
                    HStack(spacing: Spacing.m) {
                        GradientRing(progress: nil, stops: CategoryGradient.recovery, size: 72, lineWidth: 8) {
                            Text("—").font(.title2.bold()).foregroundStyle(.wText3)
                        }
                        Text("Your recovery score needs a few nights with the band to learn your baseline HRV and resting heart rate.")
                            .font(.footnote).foregroundStyle(.wText2)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }

            VStack(spacing: Spacing.s) {
                NavigationLink(value: HealthRoute.sleep) {
                    HealthLinkRow(title: "Sleep", detail: "Stages, need and 7-night trend", symbol: "moon.fill",
                                  color: Palette.sleep, stops: CategoryGradient.sleep)
                }
                NavigationLink(value: HealthRoute.strain) {
                    HealthLinkRow(title: "Strain", detail: "Day strain, heart-rate zones and activities", symbol: "flame.fill",
                                  color: Palette.activity, stops: CategoryGradient.activity)
                }
                NavigationLink(value: HealthRoute.alarm) {
                    AlarmLinkRow()
                }
            }
            .buttonStyle(.plain)

            if sex == .woman && cycle {
                Card {
                    VStack(alignment: .leading, spacing: Spacing.xs) {
                        CardTitle(title: "Cycle", symbol: "circle.circle", color: Palette.sleep)
                        Text("—").metric(MetricSize.card).foregroundStyle(.wText3)
                        PendingNote(text: "Cycle phases come from nightly skin temperature and resting heart rate, after about one full cycle with the band.")
                    }
                }
            }

            BandStatusRow()
        }
        .navigationDestination(for: HealthRoute.self) { route in
            switch route {
            case .sleep: SleepView()
            case .strain: StrainView()
            case .alarm: AlarmView()
            }
        }
    }
}

struct HealthLinkRow: View {
    let title: String
    let detail: String
    let symbol: String
    let color: Color
    let stops: [Color]

    var body: some View {
        HStack(spacing: Spacing.m) {
            Image(systemName: symbol)
                .font(.body.weight(.semibold))
                .foregroundStyle(color)
                .frame(width: 40, height: 40)
                .background(.wRaised, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.body.weight(.semibold)).foregroundStyle(.wText)
                Text(detail).font(.caption).foregroundStyle(.wText2)
            }
            Spacer()
            Text("No data yet").font(.caption).foregroundStyle(.wText3)
            Image(systemName: "chevron.right").font(.footnote.weight(.semibold)).foregroundStyle(.wText3)
        }
        .padding(Spacing.m)
        .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
        .accessibilityHint("Opens \(title)")
    }
}

/// Health row for the band alarm, showing the set time.
struct AlarmLinkRow: View {
    @AppStorage(SettingsKey.alarmOn) private var isOn = false
    @AppStorage(SettingsKey.alarmMinutes) private var minutesOfDay = 7 * 60

    var body: some View {
        HStack(spacing: Spacing.m) {
            Image(systemName: "alarm.fill")
                .font(.body.weight(.semibold))
                .foregroundStyle(Palette.sleep)
                .frame(width: 40, height: 40)
                .background(.wRaised, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text("Alarm").font(.body.weight(.semibold)).foregroundStyle(.wText)
                Text("Silent wake-up, the band vibrates").font(.caption).foregroundStyle(.wText2)
            }
            Spacer()
            Text(isOn ? String(format: "%02d:%02d", minutesOfDay / 60, minutesOfDay % 60) : "Off")
                .font(.subheadline.weight(.semibold)).monospacedDigit()
                .foregroundStyle(isOn ? Palette.textPrimary : Palette.textTertiary)
            Image(systemName: "chevron.right").font(.footnote.weight(.semibold)).foregroundStyle(.wText3)
        }
        .padding(Spacing.m)
        .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
        .accessibilityHint("Opens the alarm")
    }
}

/// Compact band status.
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

// MARK: - Sleep

struct SleepView: View {
    private let stages: [(name: String, color: Color)] = [
        ("Deep", Color(hex: 0xF06292)), ("REM", Color(hex: 0xFF8C7A)), ("Light", Color(hex: 0xFFC59E)), ("Awake", Palette.textTertiary),
    ]

    var body: some View {
        Screen(title: "Sleep", glow: .sleep) {
            Text("Last night").font(.footnote.weight(.semibold)).foregroundStyle(.wText2).padding(.top, -Spacing.m)

            RingSummary(progress: nil, stops: CategoryGradient.sleep, headline: "No night recorded yet",
                        rows: [("Efficiency", "—"), ("Fell asleep in", "—"), ("Woke up", "—")]) {
                RingCenter(value: nil, label: "asleep")
            }

            AICard {
                HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
                    ClaimChip(kind: .measured)
                    Text("Wear the band tonight. After the first night you'll see stages and time asleep. Patterns need about two weeks.")
                }
            }

            Card {
                VStack(alignment: .leading, spacing: Spacing.s) {
                    CardTitle(title: "Stages", symbol: "moon.fill", color: Palette.sleep)
                    ForEach(stages, id: \.name) { stage in
                        HStack {
                            Circle().fill(stage.color).frame(width: 8, height: 8).accessibilityHidden(true)
                            Text(stage.name).font(.subheadline).foregroundStyle(.wText)
                            Spacer()
                            Text("—").font(.subheadline.weight(.semibold)).foregroundStyle(.wText3)
                        }
                    }
                    PendingNote(text: "A hypnogram of the night appears here, from the band's heart rate, HRV and movement.")
                }
            }

            HStack(spacing: Spacing.xs) {
                StatTile(value: nil, label: "Breaths / min")
                StatTile(value: nil, label: "Lowest HR")
                StatTile(value: nil, label: "Skin temp")
            }

            SectionHeader("Sleep need")
            Card {
                VStack(spacing: Spacing.xs) {
                    needRow("Your baseline", nil)
                    needRow("Yesterday's strain", nil)
                    needRow("Sleep debt", nil)
                    Divider().overlay(.wSeparator)
                    needRow("Tonight's need", nil, bold: true)
                    PendingNote(text: "Once Wateen knows your baseline, it tells you when to be in bed.")
                }
            }

            SectionHeader("Last 7 nights")
            Card { PendingNote(text: "Nightly bars against your sleep need show up after the first night.") }
        }
    }

    private func needRow(_ label: String, _ value: String?, bold: Bool = false) -> some View {
        HStack {
            Text(label).font(bold ? .subheadline.bold() : .subheadline).foregroundStyle(.wText)
            Spacer()
            Text(value ?? "—").font(.subheadline.weight(bold ? .bold : .regular)).monospacedDigit()
                .foregroundStyle(value == nil ? Palette.textTertiary : Palette.textPrimary)
        }
    }
}

// MARK: - Strain

struct StrainView: View {
    private let zones: [(name: String, range: String, color: Color)] = [
        ("Zone 1", "50–60%", Color(hex: 0xFFE2A3)), ("Zone 2", "60–70%", Color(hex: 0xFFD27A)),
        ("Zone 3", "70–80%", Color(hex: 0xFF9A4D)), ("Zone 4", "80–90%", Color(hex: 0xFF7A55)),
        ("Zone 5", "90–100%", Color(hex: 0xFF5A5A)),
    ]

    var body: some View {
        Screen(title: "Strain", glow: .strain) {
            Text("Today").font(.footnote.weight(.semibold)).foregroundStyle(.wText2).padding(.top, -Spacing.m)

            RingSummary(progress: nil, stops: CategoryGradient.activity, headline: "No band data yet",
                        rows: [("Target today", "—"), ("Steps", "—"), ("Active energy", "—")]) {
                RingCenter(value: nil, label: "of 21")
            }

            AICard(title: "Today's target") {
                HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
                    ClaimChip(kind: .estimate)
                    Text("Your daily strain target will come from your recovery and your recent training, once the band is on.")
                }
            }

            SectionHeader("Heart rate zones")
            Card {
                VStack(alignment: .leading, spacing: Spacing.xs) {
                    ForEach(zones, id: \.name) { zone in
                        HStack(spacing: Spacing.s) {
                            VStack(alignment: .leading, spacing: 0) {
                                Text(zone.name).font(.footnote).foregroundStyle(.wText)
                                Text(zone.range).font(.caption2).foregroundStyle(.wText2)
                            }
                            .frame(width: 62, alignment: .leading)
                            Capsule().fill(.wTrack).frame(height: 8)
                                .overlay(alignment: .leading) { Capsule().fill(zone.color).frame(width: 8) }
                            Text("—").font(.footnote.weight(.semibold)).foregroundStyle(.wText3).frame(width: 52, alignment: .trailing)
                        }
                    }
                    PendingNote(text: "Minutes in each zone, from your max heart rate.")
                }
            }

            SectionHeader("Activities")
            Card { PendingNote(text: "Workouts are detected from heart rate and movement. You'll be able to add or name them.") }

            SectionHeader("Strain and recovery, 7 days")
            Card { PendingNote(text: "Daily strain bars with your recovery line, after a few days with the band.") }
        }
    }
}
