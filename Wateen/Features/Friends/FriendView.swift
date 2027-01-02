import SwiftUI
import WateenCore

// MARK: - One friend's day, and one number of theirs over time (FriendPage.kt)

/// A number a friend shares, with its name, unit and look.
enum FriendMetric: String, CaseIterable {
    case sleep, recovery, strain, hrv, resting, steps, burned, stress
    static let tiles: [FriendMetric] = [.hrv, .resting, .steps, .burned, .stress]

    var title: String {
        switch self {
        case .sleep: "Sleep"
        case .recovery: "Recovery"
        case .strain: "Strain"
        case .hrv: "HRV"
        case .resting: "Resting HR"
        case .steps: "Steps"
        case .burned: "Calories"
        case .stress: "Stress"
        }
    }
    /// The unit's words; a percent sign is written onto the number.
    var unit: String { self == .hrv ? "ms" : self == .resting ? "bpm" : "" }
    var item: ShareItem {
        switch self {
        case .sleep: .sleep
        case .recovery: .recovery
        case .strain: .strain
        case .hrv, .resting: .heart
        case .steps, .burned: .steps
        case .stress: .stress
        }
    }
    var color: Color {
        switch self {
        case .sleep: Palette.sleep
        case .recovery: Palette.recoveryHigh
        case .strain, .steps, .burned: Palette.activity
        case .hrv, .stress: Palette.hrv
        case .resting: Palette.streak
        }
    }
    func of(_ d: FriendDay) -> Double? {
        switch self {
        case .sleep: d.sleepScore.map(Double.init)
        case .recovery: d.recovery.map(Double.init)
        case .strain: d.strain
        case .hrv: d.hrv.map(Double.init)
        case .resting: d.restingHR.map(Double.init)
        case .steps: d.steps.map(Double.init)
        case .burned: d.burned.map(Double.init)
        case .stress: d.stress
        }
    }
    func text(_ v: Double) -> String {
        switch self {
        case .sleep, .recovery: Fmt.percent(v)
        case .strain, .stress: Fmt.decimal(v)
        default: Fmt.number(v)
        }
    }
    func whole(_ v: Double) -> String { unit.isEmpty ? text(v) : text(v) + " " + tr(unit) }
}

/// A number with its unit, small, on the same line.
private struct BigNumber: View {
    let value: String
    var unit = ""
    let size: CGFloat
    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 5) {
            Text(value).font(.wNum(size, .bold)).monospacedDigit().foregroundStyle(.wText)
            if !unit.isEmpty { Text(tr(unit)).font(.w(13)).foregroundStyle(.wText2) }
        }
        .lineLimit(1).minimumScaleFactor(0.7)
    }
}

struct FriendView: View {
    let id: String
    @ObservedObject private var store = FriendsStore.shared
    @StateObject private var doing = Doing()
    @State private var back = 0
    @State private var removing = false
    @State private var choosing = false

    var body: some View {
        if let f = store.friend(id) { page(f) } else { FriendsPage(title: tr("Friends")) { EmptyView() } }
    }

    private func page(_ f: Friend) -> some View {
        let name = friendName(f.name)
        return FriendsPage(title: name) {
            if let p = f.pack, !p.paused, !p.items.isEmpty { day(p) } else { nothing(f, name) }
        }
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Menu {
                    Button { choosing = true } label: { Label(tr("What %@ sees", name), systemImage: "eye") }
                    Button {
                        var c = f.choice; c.paused.toggle()
                        doing { try await store.choose(f.id, c) }
                    } label: { Label(tr(f.choice.paused ? "Resume sharing" : "Pause sharing"), systemImage: f.choice.paused ? "play" : "pause") }
                    Divider()
                    Button(role: .destructive) { removing = true } label: { Label(tr("Remove %@", name), systemImage: "trash") }
                } label: { Image(systemName: "ellipsis").font(.w(17, .medium)) }
                .accessibilityLabel(tr("More"))
            }
        }
        .navigationDestination(isPresented: $choosing) { FriendShareView(who: f.id) }
        .confirmationDialog(tr("Remove %@?", name), isPresented: $removing, titleVisibility: .visible) {
            Button(tr("Remove"), role: .destructive) { doing { try await store.doing { try await $0.remove(f.id) }; AppRouter.shared.open(.friends) } }
        } message: { Text(tr("You stop seeing each other's numbers.")) }
    }

    private func nothing(_ f: Friend, _ name: String) -> some View {
        let paused = f.pack?.paused == true
        return VStack(spacing: 16) {
            FriendFace(name: f.name, id: f.id, size: 76)
            Text(tr(paused ? "Sharing is paused" : "Nothing shared yet")).font(.w(21, .semibold)).foregroundStyle(.wText)
            Text(tr(paused ? "New numbers show here when %@ resumes." : "Numbers show here once %@ opens Wateen.", name)).font(.w(16)).foregroundStyle(.wBody)
                .fixedSize(horizontal: false, vertical: true)
            TroubleText(text: doing.trouble)
        }
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity).padding(.top, 90)
    }

    @ViewBuilder private func day(_ p: FriendPack) -> some View {
        let noon = FriendNumbers.day(FriendNumbers.today(of: p))
        let date = Fmt.calendar.date(byAdding: .day, value: -back, to: noon) ?? noon
        let key = FriendNumbers.key(date)
        let d = p.days.first { $0.day == key }
        HStack(spacing: 4) {
            arrow("chevron.backward", "Previous day", p.days.first.map { key > $0.day } ?? false) { back += 1 }
            Text(back == 0 ? tr("Today") : date.wFormatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated)))
                .font(.w(15, .semibold)).foregroundStyle(.wText).lineLimit(1).frame(minWidth: 96)
            arrow("chevron.forward", "Next day", back > 0) { back -= 1 }
        }
        .padding(.bottom, 8)
        if back == 0, let n = p.nowAt(Date.now.timeIntervalSince1970 * 1000) { FriendNowLine(now: n, size: 14.5).padding(.bottom, 16) }
        FriendTrio(day: d, size: 98, line: 8, text: 29, id: id)
        TroubleText(text: doing.trouble).padding(.top, 12)
        FriendAlertCard(alerts: (p.alerts ?? []).filter { $0.day == key }).padding(.top, 18)
        if p.shares(.age), let age = p.age {
            HStack {
                Text(tr("Wateen Age")).homeCaps(12)
                Spacer()
                BigNumber(value: Fmt.decimal(age), unit: "years", size: 22)
            }
            .padding(.horizontal, 16).padding(.vertical, 13).friendCardBack().padding(.top, 22)
            .accessibilityElement(children: .combine)
        }
        if p.shares(.sleep) { night(d, back == 0 ? "Last night" : "Sleep").padding(.top, 12) }
        tiles(p, d, date)
        if p.shares(.strain) { moves(d?.activities ?? []) }
        if p.shares(.journal), let j = d?.journal { lines("Journal", j.map { (tr($0.title), tr($0.yes ? "Yes" : "No")) }) }
        if p.shares(.food), let d { lines("Food and water", food(d)) }
        if p.shares(.cycle), let n = d?.cycleDay { lines("Cycle", [(tr("Day %lld", n), d?.cyclePhase.map { tr(phase($0)) } ?? "")]) }
        if p.shares(.weight), let w = p.days.last(where: { $0.weight != nil && $0.day <= key })?.weight { lines("Weight", [(tr("Weight"), Fmt.decimal(w) + " " + tr("kg"))]) }
        if p.shares(.labs), let labs = p.labs {
            lines("Lab results", labs.map { (tr($0.id), "\u{2066}" + Fmt.decimal($0.value, $0.value == $0.value.rounded() ? 0 : 1) + " " + $0.unit + "\u{2069}") })
        }
        FriendSmall(text: tr("Updated %@", Fmt.relative(Date(timeIntervalSince1970: p.sent / 1000))), centred: true).padding(.top, 18)
    }

    private func arrow(_ symbol: String, _ label: String, _ on: Bool, _ tap: @escaping () -> Void) -> some View {
        Button(action: tap) { Image(systemName: symbol).font(.w(13, .bold)).foregroundStyle(on ? .wText : .wText3).frame(width: 44, height: 40).contentShape(Rectangle()) }
            .buttonStyle(.plain).disabled(!on).accessibilityLabel(tr(label))
    }

    private func phase(_ s: String) -> String {
        switch s { case "menstrual": "Menstrual"; case "follicular": "Follicular"; case "ovulation": "Ovulation"; default: "Luteal" }
    }

    private func food(_ d: FriendDay) -> [(String, String)] {
        func line(_ title: String, _ v: Int?, _ unit: String) -> (String, String)? { v.map { (tr(title), Fmt.number($0) + " " + tr(unit)) } }
        return [line("Food", d.eaten, "kcal"), line("Protein", d.protein, "g"), line("Carbs", d.carbs, "g"), line("Fat", d.fat, "g"),
                line("Water", d.water, "ml"), line("Caffeine", d.caffeine, "mg")].compactMap { $0 }
    }

    private func night(_ d: FriendDay?, _ title: String) -> some View {
        let parts: [(String, Int?, Color)] = [("Awake", d?.awake, Color(hex: 0x8B9297)), ("Light", d?.light, StageColor.light), ("Deep", d?.deep, StageColor.deep), ("REM", d?.rem, StageColor.rem)]
        let all = parts.compactMap { $0.1 }.reduce(0, +)
        return VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text(tr(title)).homeCaps(12)
                Spacer()
                Text(d?.asleep.map { Fmt.clock(minutes: Double($0)) } ?? "–").font(.wNum(22, .bold)).monospacedDigit().foregroundStyle(.wText)
            }
            if all > 0 {
                let shown = parts.filter { ($0.1 ?? 0) > 0 }
                GeometryReader { g in
                    HStack(spacing: 3) {
                        ForEach(shown.indices, id: \.self) { i in
                            RoundedRectangle(cornerRadius: 3, style: .continuous).fill(shown[i].2)
                                .frame(width: max(2, (g.size.width - 3 * CGFloat(shown.count - 1)) * CGFloat(shown[i].1 ?? 0) / CGFloat(all)))
                        }
                    }
                }
                .frame(height: 10).padding(.top, 13).padding(.bottom, 12).accessibilityHidden(true)
                HStack(alignment: .top, spacing: 0) {
                    ForEach(parts.indices, id: \.self) { i in
                        if i > 0 { Spacer(minLength: 4) }
                        VStack(alignment: .leading, spacing: 2) {
                            HStack(spacing: 5) {
                                Circle().fill(parts[i].2).frame(width: 7, height: 7)
                                Text(tr(parts[i].0)).font(.w(13)).foregroundStyle(.wText2).lineLimit(1)
                            }
                            Text(parts[i].1.map { Fmt.clock(minutes: Double($0)) } ?? "–").font(.wNum(17, .bold)).monospacedDigit().foregroundStyle(.wText)
                        }
                        .accessibilityElement(children: .combine)
                    }
                }
                if let bed = d?.bed, let wake = d?.wake { Text(tr("%@ to %@", hour(bed), hour(wake))).font(.w(13)).foregroundStyle(.wText2).padding(.top, 10) }
            }
        }
        .padding(.horizontal, 16).padding(.vertical, 15).friendCardBack()
    }

    /// "23:40" as this phone writes times.
    private func hour(_ s: String) -> String { FriendDay.minutes(s).map { Fmt.time(minutesOfDay: $0) } ?? s }

    @ViewBuilder private func tiles(_ p: FriendPack, _ d: FriendDay?, _ date: Date) -> some View {
        let all = FriendMetric.tiles.filter { p.shares($0.item) }
        if !all.isEmpty {
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible())], spacing: 12) {
                ForEach(all, id: \.self) { m in
                    NavigationLink(value: HealthRoute.friendTrend(id, m)) { tile(m, p, d, date) }.buttonStyle(.plain)
                }
            }
            .padding(.top, 12)
        }
    }

    private func tile(_ m: FriendMetric, _ p: FriendPack, _ d: FriendDay?, _ date: Date) -> some View {
        let v = d.flatMap(m.of)
        let week = (0...6).reversed().compactMap { b -> DashWeek.Point? in
            guard let k = Fmt.calendar.date(byAdding: .day, value: -b, to: date).map(FriendNumbers.key), let x = p.days.first(where: { $0.day == k }).flatMap(m.of) else { return nil }
            return DashWeek.Point(back: b, value: x)
        }
        return VStack(alignment: .leading, spacing: 3) {
            Text(tr(m.title)).font(.w(13.5, .medium)).foregroundStyle(.wText2).lineLimit(1).minimumScaleFactor(0.7)
            BigNumber(value: v.map(m.text) ?? "–", unit: v == nil ? "" : m.unit, size: 25)
            Group { if week.count > 1 { DashSpark(points: week, color: m.color) } else { Color.clear } }.frame(height: 37)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 14).padding(.vertical, 13).friendCardBack()
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private func moves(_ all: [FriendActivity]) -> some View {
        title("Activities")
        if all.isEmpty {
            Text(tr("No activities this day.")).font(.w(15)).foregroundStyle(.wText2).frame(maxWidth: .infinity, alignment: .leading).padding(.top, 10)
        }
        ForEach(all.indices, id: \.self) { i in
            let a = all[i], t = ActivityType.find(a.id)
            HStack(spacing: 12) {
                Image(systemName: t?.symbol ?? "figure.run").font(.w(18)).foregroundStyle(Palette.activity).frame(width: 24).accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    // A name of their own stays as written.
                    Text(a.name == t?.name || a.name == "Activity" ? tr(a.name) : a.name).font(.w(16, .medium)).foregroundStyle(.wText)
                    Text(hour(a.at) + " · " + Fmt.duration(minutes: Double(a.minutes))).font(.w(13)).foregroundStyle(.wText2)
                }
                Spacer(minLength: 8)
                if let s = a.strain { Text(Fmt.decimal(s)).font(.wNum(18, .bold)).monospacedDigit().foregroundStyle(.wText) }
            }
            .padding(.horizontal, 16).padding(.vertical, 13).friendCardBack().padding(.top, 10)
            .accessibilityElement(children: .combine)
        }
    }

    private func title(_ s: String) -> some View {
        Text(tr(s)).font(.w(21, .semibold)).foregroundStyle(.wText).accessibilityAddTraits(.isHeader)
            .frame(maxWidth: .infinity, alignment: .leading).padding(.top, 24)
    }
    @ViewBuilder private func lines(_ s: String, _ rows: [(String, String)]) -> some View { if !rows.isEmpty { title(s); FriendLines(rows: rows) } }
}

/// Names and values, with lines between.
private struct FriendLines: View {
    let rows: [(String, String)]
    var body: some View {
        VStack(spacing: 0) {
            ForEach(rows.indices, id: \.self) { i in
                if i > 0 { Rectangle().fill(Palette.separator).frame(height: 1) }
                HStack(spacing: 12) {
                    Text(rows[i].0).font(.w(16)).foregroundStyle(.wText)
                    Spacer(minLength: 8)
                    Text(rows[i].1).font(.w(16, .semibold)).monospacedDigit().foregroundStyle(.wText)
                }
                .frame(minHeight: 46)
                .accessibilityElement(children: .combine)
            }
        }
        .padding(.horizontal, 16).padding(.vertical, 4).friendCardBack().padding(.top, 10)
    }
}

/// One number over the days a friend shares.
struct FriendTrendView: View {
    let id: String
    let metric: FriendMetric
    @ObservedObject private var store = FriendsStore.shared
    @State private var span = 0
    @State private var x: CGFloat?
    @State private var width: CGFloat = 1

    var body: some View {
        if let f = store.friend(id) { page(f) } else { FriendsPage(title: tr(metric.title)) { EmptyView() } }
    }

    private func page(_ f: Friend) -> some View {
        let p = f.pack, most = p?.span ?? 0, span = self.span > 0 ? self.span : most >= 30 ? 30 : 7
        let choices = [(7, "7 days"), (30, "30 days"), (180, "6 months")].filter { $0.0 <= max(7, most) }
        let noon = FriendNumbers.day(FriendNumbers.today(of: p))
        let first = Fmt.calendar.date(byAdding: .day, value: 1 - span, to: noon) ?? noon
        let points: [(at: Int, value: Double)] = (p?.days ?? []).compactMap { d in
            let b = FriendNumbers.day(d.day).daysAfter(first, calendar: Fmt.calendar)
            return (0..<span).contains(b) ? metric.of(d).map { (at: b, value: $0) } : nil
        }
        return FriendsPage(title: tr(metric.title)) {
            HStack(spacing: 10) {
                FriendFace(name: f.name, id: f.id, size: 30)
                Text(friendName(f.name)).font(.w(17, .semibold)).foregroundStyle(.wText)
                Spacer()
            }
            .padding(.top, 4)
            if choices.count > 1 {
                Picker("", selection: Binding(get: { span }, set: { self.span = $0; x = nil })) { ForEach(choices, id: \.0) { Text(tr($0.1)).tag($0.0) } }
                    .pickerStyle(.segmented).labelsHidden().padding(.top, 16)
            }
            if points.isEmpty {
                Text(tr("Nothing shared yet")).font(.w(16)).foregroundStyle(.wText2).padding(.top, 40)
            } else { chart(points, span, first, noon) }
        }
    }

    @ViewBuilder private func chart(_ points: [(at: Int, value: Double)], _ span: Int, _ first: Date, _ noon: Date) -> some View {
        let values = points.map(\.value), lo = values.min() ?? 0, hi = values.max() ?? 1, mean = values.reduce(0, +) / Double(values.count)
        let at = x.map { Double(($0 - 5) / max(1, width - 10)) * Double(span - 1) }
        let picked = at.flatMap { a in points.min { abs(Double($0.at) - a) < abs(Double($1.at) - a) } }
        VStack(alignment: .leading, spacing: 2) {
            Text(picked.flatMap { Fmt.calendar.date(byAdding: .day, value: $0.at, to: first) }?.wFormatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated)) ?? tr("Average"))
                .font(.w(14)).foregroundStyle(.wText2)
            BigNumber(value: metric.text(picked?.value ?? mean), unit: metric.unit, size: 40)
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(.top, 20)
        Canvas { c, size in
            func place(_ p: (at: Int, value: Double)) -> CGPoint {
                CGPoint(x: 5 + (size.width - 10) * CGFloat(p.at) / CGFloat(max(1, span - 1)), y: hi > lo ? size.height * CGFloat(1 - (p.value - lo) / (hi - lo)) : size.height / 2)
            }
            for i in 0...2 {
                let y = size.height * CGFloat(i) / 2
                c.stroke(Path { $0.move(to: CGPoint(x: 0, y: y)); $0.addLine(to: CGPoint(x: size.width, y: y)) }, with: .color(Palette.separator), lineWidth: 1)
            }
            var line = Path()
            line.addLines(points.map(place))
            c.stroke(line, with: .color(metric.color), style: StrokeStyle(lineWidth: 2.2, lineCap: .round, lineJoin: .round))
            if let end = picked ?? points.last {
                let o = place(end)
                c.fill(Path(ellipseIn: CGRect(x: o.x - 4.5, y: o.y - 4.5, width: 9, height: 9)), with: .color(metric.color))
            }
        }
        .background { GeometryReader { g in Color.clear.onAppear { width = g.size.width }.onChange(of: g.size.width) { width = $1 } } }
        .scrubbing($x)
        .padding(.horizontal, 16).padding(.vertical, 20)
        .frame(height: 220)
        .friendCardBack().padding(.top, 14)
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tr(metric.title) + ", " + tr("Average") + " " + metric.whole(mean))
        HStack {
            Text(first.wFormatted(.dateTime.day().month(.abbreviated)))
            Spacer()
            Text(noon.wFormatted(.dateTime.day().month(.abbreviated)))
        }
        .font(.w(12.5)).foregroundStyle(.wText2).padding(.top, 8)
        .environment(\.layoutDirection, .leftToRight)
        Text(tr("Over this time")).font(.w(21, .semibold)).foregroundStyle(.wText).accessibilityAddTraits(.isHeader)
            .frame(maxWidth: .infinity, alignment: .leading).padding(.top, 24)
        FriendLines(rows: [(tr("Highest"), metric.whole(hi)), (tr("Average"), metric.whole(mean)), (tr("Lowest"), metric.whole(lo))])
    }
}
