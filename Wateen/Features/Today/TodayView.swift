import SwiftData
import SwiftUI
import WateenCore

struct TodayView: View {
    @EnvironmentObject private var location: LocationStore
    private var prefs = PrayerPreferences()
    @State private var showSettings = false

    var body: some View {
        TimelineView(.periodic(from: .now, by: 30)) { context in
            Screen(title: "Today") {
                if let place = location.place {
                    let sky = SkySnapshot(now: context.date, coordinates: place.coordinates, prefs: prefs)
                    DateHeader(now: context.date, hijri: sky.hijri)
                    NextPrayerHero(sky: sky, placeName: place.name)
                    PrayerList(sky: sky)
                } else {
                    DateHeader(now: context.date, hijri: HijriDate(context.date, adjustmentDays: prefs.hijriAdjustment))
                    LocationSetupCard()
                }
                IntakeSummary(now: context.date)
                BandStatusRow()
            }
        }
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button { showSettings = true } label: { Image(systemName: "gearshape") }
                    .accessibilityLabel("Settings")
            }
        }
        .sheet(isPresented: $showSettings) {
            NavigationStack { SettingsView() }
                .environmentObject(location)
        }
    }
}

// MARK: - Header

private struct DateHeader: View {
    let now: Date
    let hijri: HijriDate

    var body: some View {
        VStack(alignment: .leading, spacing: Spacing.xxs) {
            Text(now, format: .dateTime.weekday(.wide).day().month(.wide))
                .capsLabel()
            HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
                Text(hijri.englishText)
                    .font(.headline)
                    .foregroundStyle(.wText)
                Text(hijri.arabicText)
                    .font(.subheadline)
                    .foregroundStyle(.wText2)
                    .environment(\.layoutDirection, .rightToLeft)
            }
            if hijri.isEvening {
                Text("Hijri day began at Maghrib")
                    .font(.footnote)
                    .foregroundStyle(.wText3)
            }
        }
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Hero

private struct NextPrayerHero: View {
    let sky: SkySnapshot
    let placeName: String

    var body: some View {
        Card(hero: true, padding: Spacing.l) {
            VStack(alignment: .leading, spacing: Spacing.m) {
                if let next = sky.next {
                    let remaining = max(0, next.time.timeIntervalSince(sky.now))
                    HStack {
                        Text("Next · \(next.prayer.englishName)").capsLabel()
                        Spacer()
                        Text(next.prayer.arabicName)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.wText2)
                    }
                    Countdown(seconds: remaining)
                    Text("at \(next.time.formatted(date: .omitted, time: .shortened)) · \(placeName)")
                        .font(.subheadline)
                        .foregroundStyle(.wText2)
                }
                SkyArc(sun: sky.sun, prayers: sky.prayers, now: sky.now)
                    .frame(height: 120)
                    .padding(.top, Spacing.xs)
            }
        }
        .accessibilityElement(children: .contain)
    }
}

private struct Countdown: View {
    let seconds: TimeInterval

    var body: some View {
        let totalMinutes = Int((seconds / 60).rounded(.up))
        let h = totalMinutes / 60, m = totalMinutes % 60
        HStack(alignment: .lastTextBaseline, spacing: Spacing.xs) {
            if h > 0 {
                Text("\(h):\(String(format: "%02d", m))").metric(88).foregroundStyle(.wText)
                Text("hrs").capsLabel()
            } else {
                Text("\(m)").metric(88).foregroundStyle(.wText)
                Text("min").capsLabel()
            }
        }
        .contentTransition(.numericText())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(h > 0 ? "In \(h) hours \(m) minutes" : "In \(m) minutes")
    }
}

// MARK: - Prayer list

private struct PrayerList: View {
    let sky: SkySnapshot

    var body: some View {
        VStack(alignment: .leading, spacing: Spacing.s) {
            Text("Prayer times").sectionTitle()
            VStack(spacing: 0) {
                ForEach(Prayer.allCases) { prayer in
                    row(prayer)
                    if prayer != .isha { Divider().overlay(.wSeparator) }
                }
            }
            HStack(spacing: Spacing.l) {
                if let mid = sky.prayers.midnight { footnote("Midnight", mid) }
                if let third = sky.prayers.lastThird { footnote("Last third", third) }
            }
            .padding(.top, Spacing.xxs)
        }
    }

    private func row(_ prayer: Prayer) -> some View {
        let time = sky.prayers.time(for: prayer)
        let isNext = sky.next?.prayer == prayer && Calendar.current.isDate(sky.next!.time, inSameDayAs: sky.now)
        let isPast = (time ?? .distantFuture) <= sky.now
        return HStack(spacing: Spacing.s) {
            Capsule()
                .fill(isNext ? Palette.accentFill : Color.clear)
                .frame(width: 4, height: 22)
                .accessibilityHidden(true)
            Text(prayer.englishName)
                .font(.body.weight(isNext ? .bold : .regular))
                .foregroundStyle(isPast ? Palette.textTertiary : Palette.textPrimary)
            if !prayer.isPrayer {
                Image(systemName: "sunrise.fill").font(.footnote).foregroundStyle(.wSun).accessibilityHidden(true)
            }
            Spacer()
            if isNext { Text("Next").capsLabel(Palette.accentInk) }
            Text(time?.formatted(date: .omitted, time: .shortened) ?? "—")
                .font(.body.weight(isNext ? .bold : .medium))
                .monospacedDigit()
                .foregroundStyle(isPast ? Palette.textTertiary : Palette.textPrimary)
        }
        .padding(.vertical, 12)
        .accessibilityElement(children: .combine)
    }

    private func footnote(_ label: String, _ date: Date) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).capsLabel()
            Text(date.formatted(date: .omitted, time: .shortened)).font(.subheadline.weight(.medium)).monospacedDigit().foregroundStyle(.wText)
        }
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Location setup

private struct LocationSetupCard: View {
    @EnvironmentObject private var location: LocationStore
    @AppStorage(SettingsKey.method) private var method: CalculationMethod = .muslimWorldLeague

    var body: some View {
        Card(hero: true, padding: Spacing.l) {
            VStack(alignment: .leading, spacing: Spacing.m) {
                Text("Set your location").font(.title2.weight(.bold).width(.condensed)).foregroundStyle(.wText)
                Text("Prayer times, sunrise and sunset are calculated on this iPhone. Your location never leaves it.")
                    .font(.subheadline).foregroundStyle(.wText2)
                    .fixedSize(horizontal: false, vertical: true)
                HStack(spacing: Spacing.s) {
                    Button {
                        location.useCurrentLocation()
                    } label: {
                        Label(location.isLocating ? "Locating…" : "Use my location", systemImage: "location.fill")
                    }
                    .buttonStyle(.wPrimary)
                    .disabled(location.isLocating)

                    Menu {
                        ForEach(CityPreset.all) { city in
                            Button(city.name) {
                                location.set(.init(name: city.name, latitude: city.latitude, longitude: city.longitude))
                                method = city.suggestedMethod
                            }
                        }
                    } label: {
                        Label("Pick a city", systemImage: "list.bullet")
                    }
                    .buttonStyle(.wSecondary)
                }
                if let error = location.errorMessage {
                    Text(error).font(.footnote).foregroundStyle(.wText2)
                }
            }
        }
    }
}
