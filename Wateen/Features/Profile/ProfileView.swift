import SwiftUI
import WateenCore

/// Profile, laid out like WHOOP's (Mazen's recording, 15 Dec 2026, measured): a page pushed
/// from Home's picture, with a back arrow and a gear that opens Settings over everything.
/// Picture, name and Edit, "Member since", Level and Wateen Age cards, Day streak, My memory,
/// Achievements, Data Highlights and Activity Summary. WHOOP's Referrals have no Wateen
/// equivalent and are left out.
struct ProfileView: View {
    @ObservedObject private var a = Achievements.shared
    @ObservedObject private var age = HealthspanModel.shared
    @AppStorage(SettingsKey.name) private var name = ""
    @AppStorage(HiddenMetrics.ageKey) private var hideAge = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                ProfilePhotoButton(size: 100).padding(.top, 14)

                HStack(alignment: .center) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(name.isEmpty ? tr("You") : name).font(.w(28, .semibold)).foregroundStyle(.wText)
                            .lineLimit(1).minimumScaleFactor(0.7)
                        Text(subtitle).font(.w(14.5)).foregroundStyle(.wText2)
                    }
                    Spacer()
                    NavigationLink { SettingsForm(page: .account) } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "pencil").font(.w(15))
                            Text("Edit").homeCaps(12.5)
                        }
                        .padding(.horizontal, 16).frame(minHeight: 38)
                        .background(Color(light: 0xE8EAED, dark: 0x2B3035), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                    }
                    .buttonStyle(.plain)
                }
                .padding(.top, 20)

                if let f = a.firstNight {
                    HStack(spacing: 10) {
                        WateenMarkView(size: 16)
                        Text("Member since").font(.w(14)).foregroundStyle(.wText2)
                        Text(Fmt.format(f, .dateTime.month(.wide).year())).font(.w(14, .semibold)).foregroundStyle(.wText)
                        Spacer()
                        Text(tr(a.level.tier)).homeCaps(11.5, color: Palette.textSecondary)
                            .tracking(2)
                            .padding(.horizontal, 8).frame(minHeight: 22)
                            .background(Color(light: 0xE6E9EB, dark: 0x252A2E), in: RoundedRectangle(cornerRadius: 5, style: .continuous))
                    }
                    .padding(.leading, 12).padding(.trailing, 6).frame(minHeight: 36)
                    .background(Color(light: 0xF0F1F3, dark: 0x16191D), in: RoundedRectangle(cornerRadius: 8, style: .continuous))
                    .accessibilityElement(children: .combine)
                    .padding(.top, 10)
                }

                HStack(spacing: 12) {
                    NavigationLink { LevelsView() } label: {
                        bigCard {
                            LevelPlate(number: a.level.number, size: 23)
                        } title: { tr("Level %lld", a.level.number) } detail: { tr(a.nightsWorn == 1 ? "%lld Recovery" : "%lld Recoveries", a.nightsWorn) }
                    }
                    if !hideAge {
                        NavigationLink { WateenAgeDetailView() } label: {
                            bigCard {
                                AgeOrb(size: 60)
                            } title: { tr("Wateen Age") } detail: {
                                if let r = age.age { return tr("%@ years", Fmt.decimal(r.age)) }
                                return tr("%lld more days to unlock your personal Wateen Age.", max(0, WateenAge.minDays - age.dataDays))
                            }
                        }
                    }
                }
                .buttonStyle(.plain)
                .padding(.top, 34)

                NavigationLink { StreakInfoView() } label: {
                    HStack(spacing: 8) {
                        Text("Day streak").homeCaps(13)
                        Spacer()
                        Flame(size: 16, lit: a.streak > 0)
                        Text(tr(a.streak == 1 ? "%lld Day" : "%lld Days", a.streak)).font(.w(16)).foregroundStyle(.wText)
                        Image(systemName: "chevron.forward").font(.w(14, .medium)).foregroundStyle(.wText2).padding(.leading, 6)
                    }
                    .padding(.horizontal, 16).frame(minHeight: 50)
                    .background(WCardFill(), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .accessibilityElement(children: .combine)
                }
                .buttonStyle(.plain)
                .padding(.top, 13)

                NavigationLink { CoachMemoryView() } label: {
                    HStack(spacing: 14) {
                        Image(systemName: "lightbulb").font(.w(19)).foregroundStyle(Color(hex: 0x7B86FF)).accessibilityHidden(true)
                        Text("My memory").homeCaps(13, color: .white)
                        Spacer()
                        Image(systemName: "chevron.forward").font(.w(14, .medium)).foregroundStyle(.white.opacity(0.7))
                    }
                    .padding(.horizontal, 16).frame(minHeight: 55)
                    .background(LinearGradient(colors: [Color(hex: 0x262746), Color(hex: 0x1E2D3D)], startPoint: .leading, endPoint: .trailing),
                                in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                }
                .buttonStyle(.plain)
                .padding(.top, 13)

                HStack(alignment: .firstTextBaseline) {
                    (Text("Achievements").foregroundStyle(.wText)
                     + Text(verbatim: " (" + Fmt.number(a.badges.filter { $0.count > 0 }.count) + ")").foregroundStyle(.wText2))
                        .font(.w(24, .semibold)).accessibilityAddTraits(.isHeader)
                    Spacer()
                    NavigationLink { AchievementsView() } label: {
                        HStack(spacing: 8) {
                            Text("View all").homeCaps(12)
                            Image(systemName: "arrow.forward").font(.w(14, .semibold)).foregroundStyle(.wText)
                        }
                        .frame(minHeight: 44)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.top, 34)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(alignment: .top, spacing: 12) {
                        ForEach(a.badges.sorted { $0.count > $1.count }.prefix(6)) { b in BadgeView(badge: b, size: 74) }
                    }
                    .padding(.vertical, 6)
                }
                .padding(.top, 6)

                DataHighlightsCard().padding(.top, 34)
                ActivitySummaryCard().padding(.top, 40)
            }
            .padding(.horizontal, 16).padding(.bottom, 40)
        }
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .principal) { Text("Profile").homeCaps(13) }
            // WHOOP: a bare gear, no bubble behind it.
            ToolbarItem(placement: .topBarTrailing) {
                Button { SettingsPresenter.shared.isOpen = true } label: { Image(systemName: "gearshape").font(.w(22, .light)) }
                    .accessibilityLabel(tr("Settings"))
            }
            .sharedBackgroundVisibility(.hidden)
        }
        .tint(.wText)
        .onAppear { a.refresh() }
        .task { await age.refresh() }
    }

    /// WHOOP: "@handle • 18 • SA". Wateen has no handle: age and the iPhone's region.
    private var subtitle: String {
        [Fmt.number(SettingsKey.age), region].compactMap { $0 }.joined(separator: " • ")
    }

    /// WHOOP shows the country code (SA); Arabic has no Latin letters, so it gets the name.
    private var region: String? {
        guard let id = Locale.current.region?.identifier else { return nil }
        return AppLanguage.isArabic ? Locale(identifier: "ar").localizedString(forRegionCode: id) : id
    }

    private func bigCard<Art: View>(@ViewBuilder art: () -> Art, title: () -> String, detail: () -> String) -> some View {
        VStack(spacing: 0) {
            HStack { Spacer(); Image(systemName: "chevron.forward").font(.w(14, .medium)).foregroundStyle(.wText2) }
            art().frame(height: 64).padding(.top, 2)
            Text(title()).homeCaps(13).padding(.top, 18)
            Text(detail()).font(.w(14.5)).foregroundStyle(.wText2).multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true).padding(.top, 4)
            Spacer(minLength: 0)
        }
        .padding(14)
        .frame(maxWidth: .infinity, minHeight: 205)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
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
                Image(systemName: "lock").font(.w(size * 0.42, .light)).foregroundStyle(.white.opacity(0.85))
            } else {
                Text(verbatim: "\(number)").font(.w(size * 0.62, .bold)).foregroundStyle(.white).offset(y: -size * 0.1)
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
                        .font(.w(size * 0.26, .semibold))
                        .foregroundStyle(on ? .white : Color(hex: 0x6B6F74))
                }
                .frame(width: size * 0.8, height: size * 0.8)
                Text(Fmt.number(badge.count)).font(.wNum(size * 0.32, .bold)).monospacedDigit()
                    .foregroundStyle(on ? Palette.textPrimary : Color(hex: 0x8B8F94))
                    .offset(y: size * 0.16)
            }
            .frame(width: size, height: size)
            if showTitle {
                VStack(spacing: 2) {
                    Text(tr(badge.title)).font(.w(15, .medium)).foregroundStyle(.wText)
                        .lineLimit(2).multilineTextAlignment(.center)
                    if on { Text(tr("%lld of %lld", badge.count, badge.next)).font(.w(14)).foregroundStyle(.wText2) }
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
            Text(tr(title)).font(.w(18, .medium))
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
                            .font(.w(16)).foregroundStyle(.wText2).padding(.top, 12)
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
                            Text(n == 1 ? tr("First night") : tr("%lld nights", l.needed)).font(.w(15)).foregroundStyle(.wText2)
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
                    Button { info = true } label: { Image(systemName: "questionmark.circle").font(.w(17)) }
                        .accessibilityLabel(tr("About levels"))
                }
            }
        }
        .alert(tr("Levels"), isPresented: $info) { Button(tr("OK")) {} } message: {
            Text("Levels go up with every night you sleep with the band. They reward wearing it, not hard training.")
        }
    }
}
