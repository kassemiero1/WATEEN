import SwiftUI
import UIKit
import WateenCore

// MARK: - WHOOP's Achievements (15 Dec 2026 recording, 402 pt wide)
//
// List: Total | Unique, category chips, then each category's badges three to a row.
// A badge is Wateen's own enamel medal, one shape and colour per category: metal rim,
// rays and the badge's symbol, in grey with a small lock until earned. The number sits on
// its bottom edge. Detail: the badge 3.58x bigger under a glow in the category's
// colour, the name, what earns it, progress to the next milestone, Share, Milestones.

typealias AchievementBadge = Achievements.Badge

enum AchievementLook {
    /// How much bigger the detail page's badge is than the list's.
    static let detailScale: CGFloat = 3.4

    /// Rim, bar and art colour.
    static func accent(_ c: AchievementBadge.Category) -> Color {
        switch c {
        case .sleep: Palette.sleep
        case .recovery: Palette.recovery
        case .strain: Color(light: 0x0077CC, dark: 0x299CEE)
        case .healthspan: Color(light: 0x1E8C83, dark: 0x3FC1B5)
        case .activities: Color(light: 0x5F57D6, dark: 0x9A93F5)
        case .other: Color(light: 0xB8621F, dark: 0xF0A35A)
        }
    }

    /// The medal's metal and enamel: light rim, rim shade and enamel, deep enamel.
    static func medal(_ c: AchievementBadge.Category, lit: Bool) -> (light: Color, mid: Color, deep: Color) {
        guard lit else { return (Color(hex: 0x6A7078), Color(hex: 0x3A3F45), Color(hex: 0x17191C)) }
        switch c {
        case .sleep: return (Color(hex: 0x9FC3F2), Color(hex: 0x3E6FB5), Color(hex: 0x12284A))
        case .recovery: return (Color(hex: 0x8DF58A), Color(hex: 0x17A63C), Color(hex: 0x06351A))
        case .strain: return (Color(hex: 0x86CDFF), Color(hex: 0x1579D6), Color(hex: 0x062C57))
        case .healthspan: return (Color(hex: 0x86F0E2), Color(hex: 0x1C9C90), Color(hex: 0x05332F))
        case .activities: return (Color(hex: 0xB9B4FF), Color(hex: 0x5F57D6), Color(hex: 0x1D1950))
        case .other: return (Color(hex: 0xFFD08A), Color(hex: 0xE0803A), Color(hex: 0x472009))
        }
    }

    /// The glow at the top of the detail page, measured at the screen's top edge.
    static func glow(_ c: AchievementBadge.Category, active: Bool) -> Color {
        guard active else { return Color(light: 0xCDD0D4, dark: 0x5B5C5E) }
        switch c {
        case .sleep: return Color(light: 0xBACDDC, dark: 0x3C5A72)
        case .recovery: return Color(light: 0xB5E8AE, dark: 0x16930D)
        case .strain: return Color(light: 0xB3D6F0, dark: 0x075B94)
        case .other: return Color(light: 0xF3D5B8, dark: 0x7A4415)
        case .healthspan: return Color(light: 0xB5E3DE, dark: 0x1F6C66)
        case .activities: return Color(light: 0xCFCCF2, dark: 0x3B3590)
        }
    }

    static let pageBottom = Color(light: 0xF4F5F7, dark: 0x101315)
    static let cardFill = Color(light: 0xFFFFFF, dark: 0x191C20)
    static let buttonFill = Color(light: 0xE6E8EB, dark: 0x222529)
    static let track = Color(light: 0xD5D9DC, dark: 0x404347)
    static let name = Color(light: 0x1B1E21, dark: 0xDEE1E5)
    static let soft = Color(light: 0x5B6168, dark: 0xC5C8CC)
}

extension AchievementBadge.Outline {
    /// Size on the list (pt).
    var listSize: CGSize {
        switch self {
        case .hexagon: CGSize(width: 62, height: 68)
        case .shield: CGSize(width: 60, height: 68)
        case .diamond: CGSize(width: 70, height: 70)
        case .pebble: CGSize(width: 68, height: 68)
        case .seal: CGSize(width: 66, height: 66)
        case .clover: CGSize(width: 68, height: 68)
        }
    }
}

// MARK: - Outlines

struct AchievementShape: Shape {
    let outline: AchievementBadge.Outline

    func path(in r: CGRect) -> Path {
        let w = r.width, h = r.height
        func pt(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: r.minX + x * w, y: r.minY + y * h) }
        switch outline {
        case .hexagon:
            return Self.rounded([pt(0.5, 0), pt(1, 0.25), pt(1, 0.75), pt(0.5, 1), pt(0, 0.75), pt(0, 0.25)], radius: w * 0.17)
        case .diamond:
            return Self.rounded([pt(0.5, 0), pt(1, 0.5), pt(0.5, 1), pt(0, 0.5)], radius: w * 0.14)
        case .shield:
            // A crest: a small peak in the middle of the top, sides that close to a point.
            var p = Path()
            p.move(to: pt(0.5, 0))
            p.addCurve(to: pt(0.95, 0.11), control1: pt(0.62, 0.09), control2: pt(0.8, 0.12))
            p.addQuadCurve(to: pt(1, 0.17), control: pt(1, 0.11))
            p.addLine(to: pt(1, 0.5))
            p.addCurve(to: pt(0.5, 1), control1: pt(1, 0.78), control2: pt(0.72, 0.92))
            p.addCurve(to: pt(0, 0.5), control1: pt(0.28, 0.92), control2: pt(0, 0.78))
            p.addLine(to: pt(0, 0.17))
            p.addQuadCurve(to: pt(0.05, 0.11), control: pt(0, 0.11))
            p.addCurve(to: pt(0.5, 0), control1: pt(0.2, 0.12), control2: pt(0.38, 0.09))
            p.closeSubpath()
            return p
        // Soft waves around a circle: eight, eighteen and six of them.
        case .pebble: return Self.waves(8, 0.045, in: r)
        case .seal: return Self.waves(18, 0.03, in: r)
        case .clover: return Self.waves(6, 0.07, in: r)
        }
    }

    /// A circle with `n` soft waves; one points straight up.
    private static func waves(_ n: CGFloat, _ depth: CGFloat, in r: CGRect) -> Path {
        polar(in: r, samples: 360) { (t: CGFloat) -> CGFloat in
            let a: CGFloat = n * (t + CGFloat.pi / 2)
            return 1 + depth * cos(a)
        }
    }

    /// A polygon with rounded corners.
    static func rounded(_ pts: [CGPoint], radius: CGFloat) -> Path {
        var p = Path()
        let n = pts.count
        let a = pts[n - 1], b = pts[0]
        p.move(to: CGPoint(x: (a.x + b.x) / 2, y: (a.y + b.y) / 2))
        for i in 0..<n { p.addArc(tangent1End: pts[i], tangent2End: pts[(i + 1) % n], radius: radius) }
        p.closeSubpath()
        return p
    }

    /// A closed curve r(θ), scaled to fill the rect.
    static func polar(in r: CGRect, samples: Int = 144, _ f: (CGFloat) -> CGFloat) -> Path {
        let n = CGFloat(samples)
        var ts: [CGFloat] = []
        for i in 0..<samples {
            let frac: CGFloat = CGFloat(i) / n
            ts.append(frac * 2 * CGFloat.pi - CGFloat.pi / 2)
        }
        let rs: [CGFloat] = ts.map(f)
        let top: CGFloat = rs.max() ?? 1
        let rx: CGFloat = r.width / 2, ry: CGFloat = r.height / 2
        var p = Path()
        for i in 0..<samples {
            let k: CGFloat = rs[i] / top
            let x: CGFloat = r.midX + cos(ts[i]) * k * rx
            let y: CGFloat = r.midY + sin(ts[i]) * k * ry
            if i == 0 { p.move(to: CGPoint(x: x, y: y)) } else { p.addLine(to: CGPoint(x: x, y: y)) }
        }
        p.closeSubpath()
        return p
    }
}

/// Rays from a point a little above the middle, every other wedge.
private struct RaysShape: Shape {
    func path(in r: CGRect) -> Path {
        var p = Path()
        let c = CGPoint(x: r.midX, y: r.minY + r.height * 0.45), reach = max(r.width, r.height)
        for i in 0..<24 {
            let a: CGFloat = CGFloat(i) / 24 * 2 * .pi
            let b: CGFloat = a + .pi / 24
            p.move(to: c)
            p.addLine(to: CGPoint(x: c.x + cos(a) * reach, y: c.y + sin(a) * reach))
            p.addLine(to: CGPoint(x: c.x + cos(b) * reach, y: c.y + sin(b) * reach))
            p.closeSubpath()
        }
        return p
    }
}

// MARK: - The badge

/// The medal: metal rim, enamel with rays and a sheen, and the badge's symbol (with its
/// tag, when it has one). Locked, it is grey with a small lock on its shoulder.
struct AchievementArt: View {
    let badge: AchievementBadge
    var scale: CGFloat = 1
    /// Drawn locked whatever the count (the next milestone).
    var locked = false

    var body: some View {
        let size = badge.outline.listSize
        let w = size.width * scale, h = size.height * scale, u = scale
        let shape = AchievementShape(outline: badge.outline)
        let inset = { (d: CGFloat) in shape.scale(x: (w - 2 * d * u) / w, y: (h - 2 * d * u) / h) }
        let lit = badge.earned && !locked
        let m = AchievementLook.medal(badge.category, lit: lit)
        let rim = LinearGradient(stops: [.init(color: .white.opacity(lit ? 1 : 0.35), location: 0), .init(color: m.light, location: 0.22),
                                         .init(color: m.mid, location: 0.55), .init(color: m.light, location: 0.8), .init(color: m.mid, location: 1)],
                                 startPoint: .topLeading, endPoint: .bottomTrailing)
        return ZStack {
            shape.fill(m.mid).shadow(color: (lit ? m.mid : .black).opacity(0.55), radius: 3 * u, y: 2 * u)
            shape.fill(rim)
            inset(3.6).fill(m.deep)
            ZStack {
                RadialGradient(colors: [m.mid, m.deep], center: UnitPoint(x: 0.5, y: 0.36), startRadius: 0, endRadius: h * 0.75)
                RaysShape().fill(.white.opacity(lit ? 0.07 : 0.02))
                Ellipse()
                    .fill(LinearGradient(colors: [.white.opacity(lit ? 0.32 : 0.08), .clear], startPoint: .top, endPoint: .center))
                    .frame(width: w * 1.24, height: h * 0.68)
                    .offset(y: -h * 0.38)
            }
            .frame(width: w, height: h)
            .clipShape(inset(5))
            inset(5).stroke(m.light.opacity(0.55), lineWidth: max(0.5, 0.7 * u))
            emblem(u: u, lit: lit)
                .frame(width: w * 0.72)
                .offset(y: -h * 0.06)
            if !lit { lock(u).offset(x: w * 0.5 - 6 * u, y: -h * 0.5 + 9 * u) }
        }
        .frame(width: w, height: h)
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityHidden(true)
    }

    private func emblem(u: CGFloat, lit: Bool) -> some View {
        VStack(spacing: 1 * u) {
            Image(systemName: badge.symbol).font(.system(size: (badge.tag == nil ? 23 : 12) * u, weight: .semibold))
                .accessibilityLabel(badge.shownTitle)
            if let tag = badge.tag {
                Text(verbatim: tag).font(.wNum(18 * u, .heavy)).lineLimit(1).minimumScaleFactor(0.4)
            }
        }
        .foregroundStyle(lit ? Color.white : Color(hex: 0x8B9198).opacity(0.6))
        .shadow(color: .black.opacity(lit ? 0.35 : 0), radius: 1.2 * u, y: 0.8 * u)
    }

    private func lock(_ u: CGFloat) -> some View {
        Image(systemName: "lock.fill").font(.system(size: 7.5 * u, weight: .bold)).foregroundStyle(Color(hex: 0xD5D9DD))
            .accessibilityLabel(tr("Locked"))
            .frame(width: 16 * u, height: 16 * u)
            .background(Color(hex: 0x23272B), in: Circle())
            .overlay(Circle().stroke(Color(hex: 0x6A7078), lineWidth: 0.9 * u))
    }
}

/// A list cell: badge in a 70 pt box (centred), number on its bottom edge, name, progress.
struct AchievementCell: View {
    let badge: AchievementBadge
    var showText = true
    /// Shown instead of the badge's own number (milestone rows, the next milestone).
    var number: Int? = nil
    var locked = false
    /// A line under the badge in place of the name (a milestone's date).
    var caption: String? = nil

    var body: some View {
        let lit = badge.earned && !locked
        let shown: Int? = number ?? (badge.kind == .state ? nil : badge.reached)
        VStack(spacing: 0) {
            AchievementArt(badge: badge, locked: locked)
                .frame(height: 70)
                .overlay(alignment: .top) {
                    if let shown {
                        Text(Fmt.number(shown))
                            .font(.wNum(34, .bold))
                            .foregroundStyle(lit || number != nil ? Palette.textPrimary : Color(light: 0x6E7277, dark: 0x8E9093))
                            .shadow(color: Color(light: 0xFFFFFF, dark: 0x000000).opacity(0.85), radius: 1.5)
                            .shadow(color: Color(light: 0xFFFFFF, dark: 0x000000).opacity(0.45), radius: 4)
                            .fixedSize()
                            .padding(.top, 51)
                    }
                }
            if let caption {
                Text(caption).font(.w(11.8)).foregroundStyle(Color(light: 0x5B6168, dark: 0xBEC1C3))
                    .fixedSize().padding(.top, 27)
            }
            if showText {
                Text(badge.shownTitle)
                    .font(.w(12.5, .semibold)).foregroundStyle(AchievementLook.name)
                    .multilineTextAlignment(.center).lineSpacing(2.8)
                    .frame(maxWidth: 102)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, 24.9)
                if badge.kind == .milestones, badge.count > badge.reached {
                    (Text(Fmt.number(badge.count)).font(.w(11.5, .bold))
                     + Text(verbatim: " " + tr("of %lld", badge.next)).font(.w(11.5)))
                        .foregroundStyle(Palette.textPrimary)
                        .padding(.top, 3)
                }
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(showText ? badge.shownTitle : (caption ?? ""))
        .accessibilityValue(shown.map { Fmt.number($0) } ?? (badge.earned ? tr("Earned") : tr("Locked")))
    }
}

// MARK: - List

struct AchievementsView: View {
    @ObservedObject private var a = Achievements.shared
    @State private var category: AchievementBadge.Category?

    /// WHOOP's page: charcoal at the top to near black (sampled down the recording).
    static let background = LinearGradient(stops: [
        .init(color: Color(light: 0xEEF0F2, dark: 0x20292D), location: 0),
        .init(color: Color(light: 0xEFF1F3, dark: 0x1D262A), location: 0.16),
        .init(color: Color(light: 0xF2F4F5, dark: 0x1A1D23), location: 0.33),
        .init(color: Color(light: 0xF6F7F8, dark: 0x13161C), location: 0.55),
        .init(color: Color(light: 0xF8F9FA, dark: 0x101319), location: 0.78),
        .init(color: Color(light: 0xF9FAFB, dark: 0x0E1113), location: 1),
    ], startPoint: .top, endPoint: .bottom)

    private var categories: [AchievementBadge.Category] {
        AchievementBadge.Category.allCases.filter { c in a.badges.contains { $0.category == c } }
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                // WHOOP's spacing less the 9 pt that iOS 26's taller bar adds (CI screenshots).
                stats.padding(.top, 12.7)
                chips.padding(.top, 24.9).padding(.bottom, 8)
                ForEach(categories.filter { category == nil || $0 == category }, id: \.self) { c in
                    section(c)
                }
            }
            .padding(.bottom, 40)
        }
        .scrollIndicators(.hidden)
        .background(Self.background.ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(Color(light: 0xEEF0F2, dark: 0x1F282C), for: .navigationBar)
        .toolbarBackground(.visible, for: .navigationBar)
        .toolbar { ToolbarItem(placement: .principal) { Text("Achievements").homeCaps(13) } }
        .tint(.wText)
        .onAppear { a.refresh() }
        .task { await HealthspanModel.shared.refresh(); a.refresh() }
    }

    private var stats: some View {
        HStack(spacing: 0) {
            stat(a.totalEarned, "Total")
            Rectangle().fill(Color(light: 0xD5D9DC, dark: 0x2F363B)).frame(width: 1, height: 50)
            stat(a.uniqueEarned, "Unique")
        }
        .padding(.horizontal, 16)
    }

    private func stat(_ n: Int, _ label: LocalizedStringKey) -> some View {
        VStack(spacing: 2.4) {
            Text(Fmt.number(n)).font(.wNum(27.5, .bold)).foregroundStyle(.wText)
            Text(label).font(.w(12)).foregroundStyle(Color(light: 0x5B6168, dark: 0xBDC4C9))
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .combine)
    }

    private var chips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 9) {
                chip(nil, "All")
                ForEach(categories, id: \.self) { chip($0, $0.rawValue) }
            }
            .padding(.horizontal, 16)
        }
    }

    private func chip(_ c: AchievementBadge.Category?, _ title: String) -> some View {
        let on = category == c
        return Button { withAnimation(.easeOut(duration: 0.2)) { category = c } } label: {
            Text(tr(title)).font(.w(14.5, .medium))
                .foregroundStyle(on ? Color.black : Palette.textPrimary)
                .padding(.horizontal, 12).frame(height: 33.5)
                .background(on ? Color.white : Color(light: 0xE4E7EA, dark: 0x2E3338), in: RoundedRectangle(cornerRadius: 9.5, style: .continuous))
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }

    private func section(_ c: AchievementBadge.Category) -> some View {
        let items = a.badges.filter { $0.category == c }
        let rows = stride(from: 0, to: items.count, by: 3).map { Array(items[$0..<min($0 + 3, items.count)]) }
        return VStack(spacing: 0) {
            HStack(spacing: 9) {
                Text(tr(c.rawValue)).homeCaps(10.5, color: Color(light: 0x6B7076, dark: 0x8C8F94)).accessibilityAddTraits(.isHeader)
                Rectangle().fill(Color(light: 0xDADDE0, dark: 0x262A2E)).frame(height: 1)
            }
            .padding(.horizontal, 16)
            VStack(spacing: 0) {
                ForEach(rows.indices, id: \.self) { i in
                    HStack(alignment: .top, spacing: 0) {
                        ForEach(rows[i]) { b in
                            NavigationLink { AchievementDetailView(id: b.id) } label: { AchievementCell(badge: b) }
                                .buttonStyle(.plain)
                                .frame(maxWidth: .infinity)
                        }
                        ForEach(0..<(3 - rows[i].count), id: \.self) { _ in Color.clear.frame(maxWidth: .infinity, maxHeight: 1) }
                    }
                    // WHOOP: rows 156 pt apart, whatever the names' length.
                    .frame(height: i < rows.count - 1 ? 156 : nil, alignment: .top)
                }
            }
            .padding(.horizontal, 15)
            .padding(.top, 30)
        }
        .padding(.top, 33)
    }
}

// MARK: - Detail

struct AchievementDetailView: View {
    let id: String
    /// Shown instead of the stored badge (UI tests).
    var preview: AchievementBadge? = nil
    @ObservedObject private var a = Achievements.shared
    @State private var cheer = 0
    @State private var fill = 0.0
    @State private var shareImage: Image?

    var body: some View {
        if let b = preview ?? a.badges.first(where: { $0.id == id }) {
            page(b)
        } else {
            AchievementLook.pageBottom.ignoresSafeArea()
        }
    }

    private func page(_ b: AchievementBadge) -> some View {
        ScrollView {
            VStack(spacing: 0) {
                AchievementArt(badge: b, scale: AchievementLook.detailScale)
                    .phaseAnimator([1.0, 1.12, 1.0], trigger: cheer) { v, s in v.scaleEffect(s) } animation: { _ in .spring(response: 0.3, dampingFraction: 0.5) }
                    .frame(height: 245)
                    .overlay(alignment: .top) {
                        if b.kind != .state {
                            Text(Fmt.number(b.reached))
                                .font(.wNum(88, .bold)).foregroundStyle(Palette.textPrimary)
                                .shadow(color: Color(light: 0xFFFFFF, dark: 0x000000).opacity(0.6), radius: 6, y: 2)
                                .fixedSize()
                                .padding(.top, 173.4)
                        }
                    }
                    .padding(.top, 29.6)
                Text(b.shownTitle).font(.w(23.3, .semibold)).foregroundStyle(Palette.textPrimary)
                    .multilineTextAlignment(.center)
                    .padding(.top, 42.9)
                Text(b.shownDetail).font(.w(12.5)).foregroundStyle(AchievementLook.soft)
                    .multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
                    .padding(.top, 5.5)
                if b.kind == .state, b.earned, let y = b.years {
                    Text(tr("Takes %@ years off your Wateen Age", Fmt.decimal(abs(y))))
                        .font(.w(12.5, .semibold)).foregroundStyle(AchievementLook.accent(b.category))
                        .multilineTextAlignment(.center)
                        .padding(.top, 8)
                }
                if b.kind == .milestones { progress(b).padding(.top, 25.6) }
                if b.active {
                    ShareLink(item: shareImage ?? Image(systemName: "rosette"),
                              preview: SharePreview(b.shownTitle, image: shareImage ?? Image(systemName: "rosette"))) {
                        HStack(spacing: 9.5) {
                            Image(systemName: "square.and.arrow.up").font(.w(13))
                            Text("Share achievement").homeCaps(10.5)
                        }
                        .foregroundStyle(Palette.textPrimary)
                        .frame(maxWidth: .infinity).frame(height: 39.5)
                        .background(AchievementLook.buttonFill, in: RoundedRectangle(cornerRadius: 8, style: .continuous))
                    }
                    .buttonStyle(.plain)
                    .disabled(shareImage == nil)
                    .padding(.top, 32)
                }
                if b.kind != .state, b.earned { milestones(b).padding(.top, 32.7) }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 40)
        }
        .scrollIndicators(.hidden)
        .background {
            ZStack(alignment: .top) {
                AchievementLook.pageBottom
                AchievementGlow(color: AchievementLook.glow(b.category, active: b.active))
            }
            .ignoresSafeArea()
        }
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(.hidden, for: .navigationBar)
        .toolbar { ToolbarItem(placement: .principal) { Text("Achievement").homeCaps(13) } }
        .bareToolbarItem(.topBarTrailing) {
            if b.active {
                HStack(spacing: 20) {
                    if b.earned {
                        Button { cheer += 1 } label: { Image(systemName: "sparkles").font(.w(20)) }
                            .accessibilityLabel(tr("Celebrate"))
                    }
                    ShareLink(item: shareImage ?? Image(systemName: "rosette"),
                              preview: SharePreview(b.shownTitle, image: shareImage ?? Image(systemName: "rosette"))) {
                        Image(systemName: "square.and.arrow.up").font(.w(20))
                    }
                    .disabled(shareImage == nil)
                    .accessibilityLabel(tr("Share achievement"))
                }
            }
        }
        .tint(.wText)
        .task(id: b) {
            shareImage = AchievementShareCard.render(b)
            fill = 0
            withAnimation(.easeOut(duration: 0.9).delay(0.15)) { fill = 1 }
        }
    }

    /// WHOOP: "N more / bar / until your next milestone."; once one is earned, the last and
    /// next milestone badges either side.
    private func progress(_ b: AchievementBadge) -> some View {
        let span = Double(b.next - b.reached)
        let share = span > 0 ? Double(b.count - b.reached) / span : 0
        let middle = VStack(spacing: 0) {
            Text(tr("%lld more", b.next - b.count)).font(.w(11.5, .semibold)).foregroundStyle(Palette.textPrimary)
            GeometryReader { g in
                ZStack(alignment: .leading) {
                    Capsule().fill(AchievementLook.track)
                    Capsule().fill(AchievementLook.accent(b.category)).frame(width: g.size.width * share * fill)
                }
            }
            .frame(height: 4)
            .padding(.top, 9)
            Text("until your next milestone.").font(.w(11.7)).foregroundStyle(AchievementLook.soft).padding(.top, 8)
        }
        return Group {
            if b.reached > 0 {
                HStack(alignment: .top, spacing: 0) {
                    AchievementCell(badge: b, showText: false, number: b.reached).frame(width: 81).padding(.top, 22.4)
                    middle.padding(.horizontal, 7).padding(.top, 37.4)
                    AchievementCell(badge: b, showText: false, number: b.next, locked: true).frame(width: 81).padding(.top, 22.4)
                }
                .padding(.horizontal, 16)
                .frame(maxWidth: .infinity, minHeight: 127.8, maxHeight: 127.8, alignment: .top)
            } else {
                middle.padding(.top, 15.6).padding(.bottom, 20.4).padding(.horizontal, 16)
            }
        }
        .frame(maxWidth: .infinity)
        .background(AchievementLook.cardFill, in: RoundedRectangle(cornerRadius: 11, style: .continuous))
        .accessibilityElement(children: .combine)
    }

    /// Each milestone (or each time) earned, with its day, three to a row.
    private func milestones(_ b: AchievementBadge) -> some View {
        let numbers = b.kind == .milestones ? b.stepsReached : Array(1...max(1, b.count))
        let marks = numbers.map { Mark(n: $0, date: b.date($0)) }
        let rows = stride(from: 0, to: marks.count, by: 3).map { Array(marks[$0..<min($0 + 3, marks.count)]) }
        return VStack(alignment: .leading, spacing: 0) {
            Text("Milestones").font(.w(23.3, .semibold)).foregroundStyle(Palette.textPrimary).accessibilityAddTraits(.isHeader)
            VStack(spacing: 22) {
                ForEach(rows.indices, id: \.self) { i in
                    HStack(alignment: .top, spacing: 0) {
                        ForEach(rows[i]) { m in
                            AchievementCell(badge: b, showText: false, number: m.n, caption: m.date.map { Fmt.date($0) } ?? "")
                                .frame(maxWidth: .infinity)
                        }
                        ForEach(0..<(3 - rows[i].count), id: \.self) { _ in Color.clear.frame(maxWidth: .infinity, maxHeight: 1) }
                    }
                }
            }
            .padding(.horizontal, -1)
            .padding(.top, 49.9)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private struct Mark: Identifiable {
    let n: Int
    let date: Date?
    var id: Int { n }
}

/// WHOOP's glow: an ellipse from the top centre, 400 pt across and 320 pt down, fading linearly.
struct AchievementGlow: View {
    let color: Color

    var body: some View {
        GeometryReader { g in
            EllipticalGradient(colors: [color, color.opacity(0)], center: .top, startRadiusFraction: 0, endRadiusFraction: 0.5)
                .frame(width: max(800, g.size.width * 2), height: 640)
                .position(x: g.size.width / 2, y: 320)
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// The picture Share sends: the badge under its glow, the number, name and the Wateen mark.
struct AchievementShareCard: View {
    let badge: AchievementBadge

    var body: some View {
        ZStack(alignment: .top) {
            Color(hex: 0x101315)
            AchievementGlow(color: AchievementLook.glow(badge.category, active: true))
            VStack(spacing: 0) {
                AchievementArt(badge: badge, scale: 3)
                    .frame(height: 210)
                    .overlay(alignment: .top) {
                        if badge.kind != .state {
                            Text(Fmt.number(badge.reached)).font(.wNum(74, .bold)).foregroundStyle(.white)
                                .shadow(color: .black.opacity(0.6), radius: 6, y: 2).fixedSize().padding(.top, 146)
                        }
                    }
                    .padding(.top, 48)
                Text(badge.shownTitle).font(.w(24, .semibold)).foregroundStyle(.white).padding(.top, 40)
                Text(badge.shownDetail).font(.w(13)).foregroundStyle(Color(hex: 0xC7CACC))
                    .multilineTextAlignment(.center).padding(.horizontal, 28).padding(.top, 6)
                Spacer(minLength: 0)
                HStack(spacing: 8) {
                    WateenMarkView(size: 18)
                    Text("وتين").font(.custom("ElMessiri-Bold", size: 18)).foregroundStyle(.white)
                }
                .environment(\.layoutDirection, .leftToRight)
                .padding(.bottom, 28)
            }
        }
        .frame(width: 360, height: 480)
        .environment(\.colorScheme, .dark)
    }

    @MainActor static func render(_ b: AchievementBadge) -> Image? {
        let r = ImageRenderer(content: AchievementShareCard(badge: b))
        r.scale = 3
        return r.uiImage.map { Image(uiImage: $0) }
    }
}
