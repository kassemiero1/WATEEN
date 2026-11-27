import SwiftData
import SwiftUI
import WateenCore

struct TodayView: View {
    @EnvironmentObject private var location: LocationStore
    @AppStorage(SettingsKey.hijriAdjustment) private var hijriAdjustment = 0
    @AppStorage(SettingsKey.hijriAtSunset) private var hijriAtSunset = true
    @State private var showSettings = false

    var body: some View {
        TimelineView(.periodic(from: .now, by: 30)) { context in
            Screen(title: "Today", glow: .today) {
                if let place = location.place {
                    let sky = SkySnapshot(now: context.date, coordinates: place.coordinates,
                                          hijriAdjustment: hijriAdjustment, hijriAtSunset: hijriAtSunset)
                    DateHeader(now: context.date, hijri: sky.hijri)
                    SunHero(sky: sky, placeName: place.name)
                    SunList(sky: sky)
                } else {
                    DateHeader(now: context.date, hijri: HijriDate(context.date, adjustmentDays: hijriAdjustment))
                    LocationSetupCard()
                }
                IntakeSummary(now: context.date)
                SectionHeader("Your body")
                VStack(spacing: Spacing.s) {
                    NavigationLink(value: HealthRoute.sleep) {
                        HealthLinkRow(title: "Sleep", detail: "Waiting for your band", symbol: "moon.fill",
                                      color: Palette.sleep, stops: CategoryGradient.sleep)
                    }
                    NavigationLink(value: HealthRoute.strain) {
                        HealthLinkRow(title: "Strain", detail: "Waiting for your band", symbol: "flame.fill",
                                      color: Palette.activity, stops: CategoryGradient.activity)
                    }
                }
                .buttonStyle(.plain)
            }
        }
        .navigationDestination(for: HealthRoute.self) { route in
            switch route {
            case .sleep: SleepView()
            case .strain: StrainView()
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
                Text("Hijri day began at sunset")
                    .font(.footnote)
                    .foregroundStyle(.wText3)
            }
        }
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Hero

private struct SunHero: View {
    let sky: SkySnapshot
    let placeName: String

    var body: some View {
        Card(hero: true, padding: Spacing.l) {
            VStack(alignment: .leading, spacing: Spacing.m) {
                if let next = sky.next {
                    let remaining = max(0, next.time.timeIntervalSince(sky.now))
                    Text(next.event == .sunset ? "Daylight left" : "Until sunrise").capsLabel()
                    Countdown(seconds: remaining)
                    Text("\(next.event.title) at \(next.time.formatted(date: .omitted, time: .shortened)) · \(placeName)")
                        .font(.subheadline)
                        .foregroundStyle(.wText2)
                } else {
                    Text("No sunrise or sunset today at \(placeName)").font(.headline).foregroundStyle(.wText)
                }
                SkyArc(sun: sky.sun, now: sky.now)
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
                Text("\(h):\(String(format: "%02d", m))").metric(MetricSize.hero).foregroundStyle(.wText)
                Text("hrs").capsLabel()
            } else {
                Text("\(m)").metric(MetricSize.hero).foregroundStyle(.wText)
                Text("min").capsLabel()
            }
        }
        .contentTransition(.numericText())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(h > 0 ? "In \(h) hours \(m) minutes" : "In \(m) minutes")
    }
}

// MARK: - Sun list

private struct SunList: View {
    let sky: SkySnapshot

    var body: some View {
        let upcoming = SunEvent.allCases.first { ($0.time(in: sky.sun) ?? .distantPast) > sky.now }
        VStack(alignment: .leading, spacing: Spacing.s) {
            Text("Light today").sectionTitle()
            VStack(spacing: 0) {
                ForEach(SunEvent.allCases) { event in
                    row(event, isNext: event == upcoming)
                    if event != .lastLight { Divider().overlay(.wSeparator) }
                }
            }
        }
    }

    private func row(_ event: SunEvent, isNext: Bool) -> some View {
        let time = event.time(in: sky.sun)
        let isPast = (time ?? .distantFuture) <= sky.now
        return HStack(spacing: Spacing.s) {
            Capsule()
                .fill(isNext ? AnyShapeStyle(CategoryGradient.diagonal(CategoryGradient.sun)) : AnyShapeStyle(Color.clear))
                .frame(width: 4, height: 22)
                .accessibilityHidden(true)
            Image(systemName: event.symbol)
                .font(.footnote)
                .foregroundStyle(isPast ? Palette.textTertiary : Palette.sun)
                .frame(width: 22)
                .accessibilityHidden(true)
            Text(event.title)
                .font(.body.weight(isNext ? .bold : .regular))
                .foregroundStyle(isPast ? Palette.textTertiary : Palette.textPrimary)
            Spacer()
            if isNext { Text("Next").capsLabel(Palette.sun) }
            Text(time?.formatted(date: .omitted, time: .shortened) ?? "—")
                .font(.body.weight(isNext ? .bold : .medium))
                .monospacedDigit()
                .foregroundStyle(isPast ? Palette.textTertiary : Palette.textPrimary)
        }
        .padding(.vertical, 12)
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Location setup

private struct LocationSetupCard: View {
    @EnvironmentObject private var location: LocationStore
    var body: some View {
        Card(hero: true, padding: Spacing.l) {
            VStack(alignment: .leading, spacing: Spacing.m) {
                Text("Set your location").font(.title2.weight(.bold).width(.condensed)).foregroundStyle(.wText)
                Text("Sunrise, sunset and daylight are calculated on this iPhone. Your location never leaves it.")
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
