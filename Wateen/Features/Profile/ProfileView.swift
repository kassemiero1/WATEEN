import SwiftUI
import WateenCore

/// Profile, laid out like WHOOP's (WHOOP-102…106): avatar, name and Edit, "With Wateen
/// since", Level and Wateen Age cards, Day streak, My memory, Achievements, Data highlights.
struct ProfileView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var a = Achievements.shared
    @ObservedObject private var age = HealthspanModel.shared
    @AppStorage(SettingsKey.name) private var name = ""
    @AppStorage(HiddenMetrics.ageKey) private var hideAge = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(String((name.isEmpty ? "و" : name).prefix(1)))
                    .font(.system(size: 54, weight: .semibold)).foregroundStyle(.white.opacity(0.85))
                    .frame(width: 140, height: 140)
                    .background(Color(hex: 0x050505), in: Circle())
                    .accessibilityHidden(true)
                    .padding(.top, 12)

                HStack(alignment: .center) {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(name.isEmpty ? tr("You") : name).font(.system(size: 32, weight: .semibold)).foregroundStyle(.wText)
                        Text(tr("%lld years", SettingsKey.age)).font(.system(size: 17)).foregroundStyle(.wText2)
                    }
                    Spacer()
                    NavigationLink { SettingsForm(page: .account) } label: {
                        HStack(spacing: 10) {
                            Image(systemName: "pencil").font(.system(size: 17))
                            Text("Edit").homeCaps(13)
                        }
                        .padding(.horizontal, 20).frame(minHeight: 48)
                        .background(Color(light: 0xE8EAED, dark: 0x2E3237), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    }
                    .buttonStyle(.plain)
                }
                .padding(.top, 22)

                if let f = a.firstNight {
                    HStack(spacing: 14) {
                        WateenMarkView(size: 22)
                        Text("With Wateen since").font(.system(size: 16)).foregroundStyle(.wText2)
                        Text(Fmt.format(f, .dateTime.month(.wide).year())).font(.system(size: 16, weight: .semibold)).foregroundStyle(.wText)
                        Spacer()
                    }
                    .padding(.horizontal, 16).frame(minHeight: 50)
                    .background(Color(light: 0xF0F1F3, dark: 0x1D2125), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .accessibilityElement(children: .combine)
                    .padding(.top, 18)
                }

                HStack(spacing: 12) {
                    NavigationLink { LevelsView() } label: {
                        bigCard {
                            LevelPlate(number: a.level.number, size: 40)
                        } title: { tr("Level %lld", a.level.number) } detail: { tr(a.nightsWorn == 1 ? "%lld night" : "%lld nights", a.nightsWorn) }
                    }
                    if !hideAge {
                        NavigationLink { WateenAgeDetailView() } label: {
                            bigCard {
                                Circle().fill(RadialGradient(colors: [Color(hex: 0x6D6E74), Color(hex: 0x3A3B40)], center: .center, startRadius: 2, endRadius: 46))
                                    .overlay(Circle().stroke(Color(hex: 0xC85BE0), lineWidth: 2.5)).frame(width: 84, height: 84)
                            } title: { tr("Wateen Age") } detail: {
                                if let r = age.age { return tr("%@ years", Fmt.decimal(r.age)) }
                                return tr("%lld more days to unlock your Wateen Age.", max(0, WateenAge.minDays - age.dataDays))
                            }
                        }
                    }
                }
                .buttonStyle(.plain)
                .padding(.top, 34)

                NavigationLink { StreakView() } label: {
                    HStack {
                        Text("Day streak").homeCaps(14)
                        Spacer()
                        Image(systemName: "flame.fill").foregroundStyle(.orange).accessibilityHidden(true)
                        Text(tr(a.streak == 1 ? "%lld day" : "%lld days", a.streak)).font(.system(size: 18)).foregroundStyle(.wText)
                        Image(systemName: "chevron.forward").font(.system(size: 15, weight: .medium)).foregroundStyle(.wText2).padding(.leading, 8)
                    }
                    .padding(.horizontal, 22).frame(minHeight: 72)
                    .background(WCardFill(), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                    .accessibilityElement(children: .combine)
                }
                .buttonStyle(.plain)
                .padding(.top, 18)

                NavigationLink { CoachMemoryView() } label: {
                    HStack(spacing: 18) {
                        Image(systemName: "lightbulb").font(.system(size: 22)).foregroundStyle(Color(hex: 0x6F7BFF)).accessibilityHidden(true)
                        Text("My memory").homeCaps(14, color: .white)
                        Spacer()
                        Image(systemName: "chevron.forward").font(.system(size: 15, weight: .medium)).foregroundStyle(.white.opacity(0.7))
                    }
                    .padding(.horizontal, 22).frame(minHeight: 72)
                    .background(LinearGradient(colors: [Color(hex: 0x2B2A48), Color(hex: 0x1F3640)], startPoint: .leading, endPoint: .trailing),
                                in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                }
                .buttonStyle(.plain)
                .padding(.top, 18)

                HStack {
                    Text("Achievements").font(.system(size: 28, weight: .semibold)).foregroundStyle(.wText).accessibilityAddTraits(.isHeader)
                    Spacer()
                    NavigationLink { AchievementsView() } label: {
                        HStack(spacing: 8) {
                            Text("View all").homeCaps(13)
                            Image(systemName: "arrow.forward").font(.system(size: 15, weight: .semibold)).foregroundStyle(.wText)
                        }
                        .frame(minHeight: 44)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.top, 40)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 22) {
                        ForEach(a.badges.sorted { $0.count > $1.count }.prefix(6)) { b in BadgeView(badge: b, size: 96) }
                    }
                    .padding(.vertical, 6)
                }
                .padding(.top, 12)

                HighlightsSection().padding(.top, 34)
            }
            .padding(.horizontal, 20).padding(.bottom, 40)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) {
                Button { dismiss() } label: { Image(systemName: "xmark").font(.system(size: 17, weight: .semibold)) }
                    .accessibilityLabel(tr("Close"))
            }
            ToolbarItem(placement: .principal) { Text("Profile").homeCaps(15) }
            ToolbarItem(placement: .topBarTrailing) {
                NavigationLink { SettingsView() } label: { Image(systemName: "gearshape").font(.system(size: 19)) }
                    .accessibilityLabel(tr("Settings"))
            }
        }
        .tint(.wText)
        .onAppear { a.refresh() }
        .task { await age.refresh() }
    }

    private func bigCard<Art: View>(@ViewBuilder art: () -> Art, title: () -> String, detail: () -> String) -> some View {
        VStack(spacing: 12) {
            HStack { Spacer(); Image(systemName: "chevron.forward").font(.system(size: 15, weight: .medium)).foregroundStyle(.wText2) }
            art().frame(height: 90)
            Text(title()).homeCaps(14).padding(.top, 12)
            Text(detail()).font(.system(size: 16)).foregroundStyle(.wText2).multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
        }
        .padding(18)
        .frame(maxWidth: .infinity, minHeight: 250)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .accessibilityElement(children: .combine)
    }
}

/// WHOOP's level plate: a little band-shaped block with the level number.
struct LevelPlate: View {
    let number: Int
    var size: CGFloat = 40
    var locked = false

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: size * 0.18, style: .continuous)
                .fill(LinearGradient(colors: locked ? [Color(hex: 0x3A3F46), Color(hex: 0x2C3035)] : Self.metal(number), startPoint: .top, endPoint: .bottom))
                .overlay(alignment: .bottom) {
                    if !locked {
                        Rectangle().fill(.white.opacity(0.25)).frame(height: size * 0.22)
                            .clipShape(UnevenRoundedRectangle(bottomLeadingRadius: size * 0.18, bottomTrailingRadius: size * 0.18, style: .continuous))
                    }
                }
            if locked {
                Image(systemName: "lock").font(.system(size: size * 0.42, weight: .light)).foregroundStyle(.white.opacity(0.85))
            } else {
                Text(verbatim: "\(number)").font(.system(size: size * 0.62, weight: .bold)).foregroundStyle(.white).offset(y: -size * 0.1)
            }
        }
        .frame(width: size * 1.1, height: size * 1.45)
        .shadow(color: .black.opacity(0.35), radius: 4, y: 3)
        .accessibilityHidden(true)
    }

    /// Colour of each tier of three levels (Wateen's tiers, WHOOP's look).
    static func metal(_ n: Int) -> [Color] {
        switch (n - 1) / 3 {
        case 0: [Color(hex: 0x2B2D30), Color(hex: 0x141517)]
        case 1: [Color(hex: 0x5A5E63), Color(hex: 0x33363A)]
        case 2: [Color(hex: 0x8A8F95), Color(hex: 0x55595E)]
        case 3: [Color(hex: 0xB0703F), Color(hex: 0x6E4122)]
        case 4: [Color(hex: 0x9C6A3E), Color(hex: 0x5A3A20)]
        case 5: [Color(hex: 0xC9CDD2), Color(hex: 0x80858B)]
        case 6: [Color(hex: 0xE2BC5C), Color(hex: 0x9A7728)]
        case 7: [Color(hex: 0xE9E3D6), Color(hex: 0xA69E8E)]
        case 8: [Color(hex: 0x3CC48A), Color(hex: 0x1D7A52)]
        default: [Color(hex: 0x7FE3F0), Color(hex: 0x2E9AAE)]
        }
    }
}

/// A badge in WHOOP's shapes: sleep hexagon, recovery shield, strain diamond, habits round.
/// Locked badges are dark with a padlock; the count sits on the bottom edge.
struct BadgeView: View {
    let badge: Achievements.Badge
    var size: CGFloat = 84
    var showTitle = true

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
        VStack(spacing: 10) {
            ZStack(alignment: .bottom) {
                ZStack {
                    BadgeShape(kind: badge.category)
                        .fill(on ? AnyShapeStyle(CategoryGradient.diagonal(stops)) : AnyShapeStyle(Color(hex: 0x0B0C0D)))
                    BadgeShape(kind: badge.category).stroke(.white.opacity(on ? 0.5 : 0.35), lineWidth: 1.2)
                    Image(systemName: on ? badge.symbol : "lock.fill")
                        .font(.system(size: size * 0.26, weight: .semibold))
                        .foregroundStyle(on ? .white : Color(hex: 0x6B6F74))
                }
                .frame(width: size * 0.8, height: size * 0.8)
                Text(Fmt.number(badge.count)).font(.system(size: size * 0.32, weight: .bold)).monospacedDigit()
                    .foregroundStyle(on ? Palette.textPrimary : Color(hex: 0x8B8F94))
                    .offset(y: size * 0.16)
            }
            .frame(width: size, height: size)
            if showTitle {
                VStack(spacing: 2) {
                    Text(tr(badge.title)).font(.system(size: 15, weight: .medium)).foregroundStyle(.wText)
                        .lineLimit(2).multilineTextAlignment(.center)
                    if on { Text(tr("%lld of %lld", badge.count, badge.next)).font(.system(size: 14)).foregroundStyle(.wText2) }
                }
                .frame(width: size + 30)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tr(badge.title))
        .accessibilityValue(tr("%lld times", badge.count))
    }
}

struct BadgeShape: Shape {
    let kind: Achievements.Badge.Category
    func path(in r: CGRect) -> Path {
        var p = Path()
        let w = r.width, h = r.height
        switch kind {
        case .sleep:   // hexagon, point up
            let pts = (0..<6).map { i -> CGPoint in
                let a = Double(i) * .pi / 3 - .pi / 2
                return CGPoint(x: r.midX + w / 2 * cos(a), y: r.midY + h / 2 * sin(a))
            }
            p.addLines(pts); p.closeSubpath()
        case .recovery:   // shield
            p.move(to: CGPoint(x: r.minX + w * 0.12, y: r.minY))
            p.addLine(to: CGPoint(x: r.maxX - w * 0.12, y: r.minY))
            p.addQuadCurve(to: CGPoint(x: r.maxX, y: r.minY + h * 0.12), control: CGPoint(x: r.maxX, y: r.minY))
            p.addLine(to: CGPoint(x: r.maxX, y: r.minY + h * 0.55))
            p.addQuadCurve(to: CGPoint(x: r.midX, y: r.maxY), control: CGPoint(x: r.maxX, y: r.maxY * 0.92))
            p.addQuadCurve(to: CGPoint(x: r.minX, y: r.minY + h * 0.55), control: CGPoint(x: r.minX, y: r.maxY * 0.92))
            p.addLine(to: CGPoint(x: r.minX, y: r.minY + h * 0.12))
            p.addQuadCurve(to: CGPoint(x: r.minX + w * 0.12, y: r.minY), control: CGPoint(x: r.minX, y: r.minY))
            p.closeSubpath()
        case .strain:   // diamond
            p.addLines([CGPoint(x: r.midX, y: r.minY), CGPoint(x: r.maxX, y: r.midY), CGPoint(x: r.midX, y: r.maxY), CGPoint(x: r.minX, y: r.midY)])
            p.closeSubpath()
        case .habits:   // soft blob
            p.addEllipse(in: r.insetBy(dx: w * 0.04, dy: 0))
        }
        return p
    }
}

/// WHOOP-124…126: filter chips, then each category's badges in a 3-column grid.
struct AchievementsView: View {
    @ObservedObject private var a = Achievements.shared
    @State private var category: Achievements.Badge.Category?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 10) {
                        chip(nil, "All")
                        ForEach(Achievements.Badge.Category.allCases, id: \.self) { chip($0, $0.rawValue) }
                    }
                    .padding(.horizontal, 20)
                }
                ForEach(Achievements.Badge.Category.allCases.filter { category == nil || $0 == category }, id: \.self) { c in
                    HStack(spacing: 14) {
                        Text(tr(c.rawValue)).homeCaps(13, color: Palette.textSecondary).accessibilityAddTraits(.isHeader)
                        Rectangle().fill(.wSeparator).frame(height: 1)
                    }
                    .padding(.horizontal, 20).padding(.top, 40)
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 3), alignment: .center, spacing: 30) {
                        ForEach(a.badges.filter { $0.category == c }) { b in
                            BadgeView(badge: b, size: 96)
                                .accessibilityHint(tr(b.detail))
                        }
                    }
                    .padding(.horizontal, 12).padding(.top, 28)
                }
            }
            .padding(.top, 14).padding(.bottom, 40)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .principal) { Text("Achievements").homeCaps(15) } }
        .onAppear { a.refresh() }
    }

    private func chip(_ c: Achievements.Badge.Category?, _ title: String) -> some View {
        let on = category == c
        return Button { withAnimation(.easeOut(duration: 0.2)) { category = c } } label: {
            Text(tr(title)).font(.system(size: 18, weight: .medium))
                .foregroundStyle(on ? Color.black : Palette.textPrimary)
                .padding(.horizontal, 18).frame(minHeight: 46)
                .background(on ? Color.white : Color(light: 0xE8EAED, dark: 0x2E3237), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// WHOOP-107…110: the current level big, progress to the next, then every level in a grid.
/// Wateen's levels go up with nights worn (each night gives a recovery).
struct LevelsView: View {
    @ObservedObject private var a = Achievements.shared
    @State private var info = false

    var body: some View {
        let lv = a.level
        ScrollView {
            VStack(spacing: 0) {
                VStack(spacing: 0) {
                    LevelPlate(number: lv.number, size: 120).padding(.top, 40)
                    Text(tr(lv.tier)).homeCaps(15, color: Palette.textSecondary).padding(.top, 56)
                    Text(tr("Level %lld", lv.number)).homeCaps(24).padding(.top, 8)
                    if let next = lv.nextNeeded {
                        HStack(spacing: 14) {
                            LevelPlate(number: lv.number, size: 16)
                            GeometryReader { g in
                                Capsule().fill(Color.black.opacity(0.6)).overlay(Capsule().stroke(.white.opacity(0.08)))
                                    .overlay(alignment: .leading) {
                                        Capsule().fill(.white)
                                            .frame(width: g.size.width * min(1, Double(a.nightsWorn - lv.needed) / Double(max(1, next - lv.needed))))
                                    }
                            }
                            .frame(height: 10)
                            LevelPlate(number: lv.number + 1, size: 16)
                        }
                        .padding(.horizontal, 30).padding(.top, 18)
                        Text(tr(next - a.nightsWorn == 1 ? "%lld more night to level %lld" : "%lld more nights to level %lld", next - a.nightsWorn, lv.number + 1))
                            .font(.system(size: 16)).foregroundStyle(.wText2).padding(.top, 12)
                    }
                }
                .frame(maxWidth: .infinity).padding(.bottom, 26)
                .background(Color(light: 0xF3F4F6, dark: 0x1A1F24))

                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 3), spacing: 34) {
                    ForEach(1...30, id: \.self) { n in
                        let l = Achievements.Level(number: n)
                        let done = n <= lv.number
                        VStack(spacing: 6) {
                            LevelPlate(number: n, size: 36, locked: !done).frame(height: 70)
                            Text(tr(l.tier)).homeCaps(12, color: Palette.textSecondary).padding(.top, 14)
                            Text(tr("Level %lld", n)).homeCaps(14, color: done ? Palette.textPrimary : Palette.textSecondary)
                            Text(n == 1 ? tr("First night") : tr("%lld nights", l.needed)).font(.system(size: 15)).foregroundStyle(.wText2)
                        }
                        .opacity(done ? 1 : 0.75)
                        .accessibilityElement(children: .combine)
                    }
                }
                .padding(.horizontal, 12).padding(.top, 30).padding(.bottom, 40)
            }
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .principal) {
                HStack(spacing: 10) {
                    Text("Levels").homeCaps(15)
                    Button { info = true } label: { Image(systemName: "questionmark.circle").font(.system(size: 17)) }
                        .accessibilityLabel(tr("About levels"))
                }
            }
        }
        .alert(tr("Levels"), isPresented: $info) { Button(tr("OK")) {} } message: {
            Text("Levels go up with every night you sleep with the band. They reward wearing it, not hard training.")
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
