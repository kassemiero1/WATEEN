import SwiftUI
import WateenCore

/// Profile: level, streak, achievements and highlights.
struct ProfileView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var a = Achievements.shared
    @AppStorage(SettingsKey.name) private var name = ""

    var body: some View {
        Screen(title: "Profile", glow: .coach) {
            HStack(spacing: Spacing.m) {
                Text(String((name.isEmpty ? "و" : name).prefix(1)))
                    .font(.title.bold()).foregroundStyle(.white)
                    .frame(width: 64, height: 64)
                    .background(CategoryGradient.diagonal(CategoryGradient.ai), in: Circle())
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    Text(name.isEmpty ? tr("You") : name).font(.title3.bold()).foregroundStyle(.wText)
                    Text(tr("%lld years", SettingsKey.age)).font(.footnote).foregroundStyle(.wText2)
                    if let f = a.firstNight {
                        Text(tr("With Wateen since %@", Fmt.format(f, .dateTime.month(.wide).year()))).font(.caption).foregroundStyle(.wText3)
                    }
                }
            }

            HStack(spacing: Spacing.xs) {
                NavigationLink { LevelsView() } label: {
                    ProfileTile(title: tr("Level %lld", a.level.number), subtitle: tr(a.level.tier), detail: levelDetail, symbol: "seal.fill")
                }
                NavigationLink { StreakView() } label: {
                    ProfileTile(title: tr("%lld days", a.streak), subtitle: tr("Day streak"), detail: tr("Best %lld", a.bestStreak), symbol: "flame.fill")
                }
            }
            .buttonStyle(.plain)

            SectionHeader(title: "Achievements") {
                NavigationLink { AchievementsView() } label: { Text("See all").font(.footnote.weight(.semibold)) }
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: Spacing.s) {
                    ForEach(a.badges.sorted { $0.count > $1.count }.prefix(6)) { b in BadgeView(badge: b, size: 74) }
                }
            }

            NavigationLink { CoachMemoryView() } label: {
                HealthLinkRow(title: "My memory", detail: "What Coach remembers about you", symbol: "brain.head.profile",
                              color: Palette.ai, stops: CategoryGradient.ai, value: "")
            }
            .buttonStyle(.plain)

            HighlightsSection()
        }
        .toolbar { ToolbarItem(placement: .confirmationAction) { Button(tr("Done")) { dismiss() } } }
        .onAppear { a.refresh() }
    }

    private var levelDetail: String {
        guard let next = a.level.nextNeeded else { return tr("Top level") }
        return tr("%lld more nights to level %lld", next - a.nightsWorn, a.level.number + 1)
    }
}

struct ProfileTile: View {
    let title: String
    let subtitle: String
    let detail: String
    let symbol: String
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Image(systemName: symbol).font(.title3).foregroundStyle(CategoryGradient.diagonal(CategoryGradient.ai)).accessibilityHidden(true)
            Text(title).font(.title3.bold()).foregroundStyle(.wText)
            Text(subtitle).font(.footnote.weight(.semibold)).foregroundStyle(.wText2)
            Text(detail).font(.caption).foregroundStyle(.wText3)
        }
        .padding(Spacing.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
        .accessibilityElement(children: .combine)
    }
}

/// A badge: category-shaped, coloured when reached, with its count.
struct BadgeView: View {
    let badge: Achievements.Badge
    var size: CGFloat = 84

    private var stops: [Color] {
        switch badge.category {
        case .sleep: CategoryGradient.sleep
        case .recovery: CategoryGradient.recovery
        case .strain: CategoryGradient.activity
        case .habits: CategoryGradient.ai
        }
    }

    var body: some View {
        let on = badge.count > 0
        VStack(spacing: 6) {
            ZStack {
                shape.fill(on ? AnyShapeStyle(CategoryGradient.diagonal(stops)) : AnyShapeStyle(Palette.raised))
                Image(systemName: on ? badge.symbol : "lock.fill")
                    .font(.system(size: size * 0.3, weight: .semibold))
                    .foregroundStyle(on ? .white : Palette.textTertiary)
                if on {
                    Text(Fmt.number(badge.count)).font(.caption2.bold()).foregroundStyle(.white)
                        .padding(.horizontal, 6).padding(.vertical, 2)
                        .background(.black.opacity(0.35), in: Capsule())
                        .offset(y: size * 0.36)
                }
            }
            .frame(width: size, height: size)
            Text(tr(badge.title)).font(.caption2.weight(.semibold)).foregroundStyle(.wText).lineLimit(2)
                .multilineTextAlignment(.center).frame(width: size + 10)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tr(badge.title))
        .accessibilityValue(tr("%lld times", badge.count))
    }

    private var shape: AnyShape {
        switch badge.category {
        case .sleep: AnyShape(Circle())
        case .recovery: AnyShape(RoundedRectangle(cornerRadius: size * 0.28, style: .continuous))
        case .strain: AnyShape(Capsule().rotation(.degrees(0)))
        case .habits: AnyShape(RoundedRectangle(cornerRadius: size * 0.12, style: .continuous).rotation(.degrees(45)).scale(0.82))
        }
    }
}

struct AchievementsView: View {
    @ObservedObject private var a = Achievements.shared
    @State private var category: Achievements.Badge.Category?

    var body: some View {
        Screen(title: "Achievements") {
            Picker(tr("Category"), selection: $category) {
                Text(tr("All")).tag(Achievements.Badge.Category?.none)
                ForEach(Achievements.Badge.Category.allCases, id: \.self) { Text(tr($0.rawValue)).tag(Optional($0)) }
            }
            .pickerStyle(.segmented)

            ForEach(a.badges.filter { category == nil || $0.category == category }) { b in
                HStack(spacing: Spacing.m) {
                    BadgeView(badge: b, size: 64)
                    VStack(alignment: .leading, spacing: 4) {
                        Text(tr(b.detail)).font(.footnote).foregroundStyle(.wText2)
                        Meter(value: Double(b.count - b.reached) / Double(max(1, b.next - b.reached)), stops: CategoryGradient.ai, height: 6)
                        Text(tr("%lld more for the next milestone (%lld)", b.next - b.count, b.next)).font(.caption).foregroundStyle(.wText3)
                    }
                }
                .padding(Spacing.m)
                .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
            }
        }
    }
}

struct LevelsView: View {
    @ObservedObject private var a = Achievements.shared

    var body: some View {
        let lv = a.level
        Screen(title: "Levels") {
            VStack(spacing: Spacing.xs) {
                Text(tr("Level %lld", lv.number)).font(.largeTitle.bold()).foregroundStyle(.wText)
                Text(tr(lv.tier)).font(.headline).foregroundStyle(Palette.ai)
                if let next = lv.nextNeeded {
                    Meter(value: Double(a.nightsWorn - lv.needed) / Double(max(1, next - lv.needed)), stops: CategoryGradient.ai)
                    Text(tr("%lld more nights to level %lld", next - a.nightsWorn, lv.number + 1)).font(.footnote).foregroundStyle(.wText2)
                }
            }
            .frame(maxWidth: .infinity)

            Text("Levels go up with every night you sleep with the band. They reward wearing it, not hard training.")
                .font(.footnote).foregroundStyle(.wText2)

            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: Spacing.xs), count: 3), spacing: Spacing.xs) {
                ForEach(1...30, id: \.self) { n in
                    let l = Achievements.Level(number: n)
                    let done = n <= lv.number
                    VStack(spacing: 4) {
                        Image(systemName: done ? "seal.fill" : "lock.fill")
                            .font(.title2)
                            .foregroundStyle(done ? AnyShapeStyle(CategoryGradient.diagonal(CategoryGradient.ai)) : AnyShapeStyle(Palette.textTertiary))
                        Text(tr("Level %lld", n)).font(.caption.weight(.semibold)).foregroundStyle(.wText)
                        Text(tr(l.tier)).font(.caption2).foregroundStyle(.wText2)
                        Text(tr("%lld nights", l.needed)).font(.caption2).foregroundStyle(.wText3)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, Spacing.s)
                    .background(n == lv.number ? AnyShapeStyle(Palette.ai.opacity(0.12)) : AnyShapeStyle(Palette.surface),
                                in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .accessibilityElement(children: .combine)
                }
            }
        }
    }
}

struct StreakView: View {
    @ObservedObject private var a = Achievements.shared

    var body: some View {
        let cal = Fmt.calendar
        let today = cal.startOfDay(for: .now)
        let next = Achievements.streakMilestones.first { $0 > a.streak } ?? (a.streak + 100)
        Screen(title: "Day streak") {
            VStack(spacing: 4) {
                Image(systemName: "flame.fill").font(.system(size: 54)).foregroundStyle(CategoryGradient.diagonal(CategoryGradient.heartRate))
                Text(Fmt.number(a.streak)).font(.system(size: 56, weight: .bold)).foregroundStyle(.wText)
                Text(tr("days in a row wearing the band")).font(.footnote).foregroundStyle(.wText2)
            }
            .frame(maxWidth: .infinity)
            .accessibilityElement(children: .combine)

            HStack(spacing: 6) {
                ForEach((0..<7).reversed(), id: \.self) { i in
                    let d = cal.date(byAdding: .day, value: -i, to: today)!
                    VStack(spacing: 4) {
                        Image(systemName: a.wornDays.contains(d) ? "flame.fill" : "circle.dotted")
                            .foregroundStyle(a.wornDays.contains(d) ? Palette.heartRate : Palette.textTertiary)
                        Text(Fmt.format(d, .dateTime.weekday(.narrow))).font(.caption2).foregroundStyle(.wText2)
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .padding(Spacing.m)
            .background(.wSurface, in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))

            Card {
                VStack(alignment: .leading, spacing: Spacing.xs) {
                    Text(tr("Next milestone: %lld days", next)).font(.subheadline.weight(.semibold))
                    Meter(value: Double(a.streak) / Double(next), stops: CategoryGradient.heartRate)
                    Text(tr("Best so far: %lld days", a.bestStreak)).font(.caption).foregroundStyle(.wText2)
                }
            }

            Text("A day counts when the band recorded your night or your day. Charge it while you shower so you don't break the run.")
                .font(.footnote).foregroundStyle(.wText2)

            ShareLink(item: tr("I've worn my band %lld days in a row with Wateen.", a.streak)) {
                Label(tr("Share streak"), systemImage: "square.and.arrow.up")
            }
            .buttonStyle(SecondaryButtonStyle())
        }
    }
}
