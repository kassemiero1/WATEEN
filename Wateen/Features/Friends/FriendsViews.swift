import AVFoundation
import CoreImage.CIFilterBuiltins
import SwiftUI
import VisionKit
import WateenCore

// MARK: - Friends (approved 1 Jan 2027)
//
// The list, adding someone, and what each friend sees (FriendPages.kt). A friend's own page is
// in FriendView.swift. Nothing leaves the phone unlocked: see FriendsStore.

// MARK: Shared pieces

/// A page of Friends: its title in the bar, and no Coach button over its own keys.
struct FriendsPage<Content: View>: View {
    let title: String
    @ViewBuilder let content: () -> Content
    @Environment(\.dockTab) private var dockTab

    var body: some View {
        ScrollView {
            VStack(spacing: 0) { content() }
                .frame(maxWidth: .infinity)
                .padding(.horizontal, 16).padding(.top, 8).padding(.bottom, 40)
        }
        .scrollDismissesKeyboard(.interactively)
        .whoopPage()
        .navigationBarTitleDisplayMode(.inline)
        .toolbar { ToolbarItem(placement: .principal) { Text(title).homeCaps(15).lineLimit(1) } }
        .onAppear { DockState.shared.bar(dockTab, 1) }
        .onDisappear { DockState.shared.bar(dockTab, -1) }
    }
}

private func friendCard() -> RoundedRectangle { RoundedRectangle(cornerRadius: 14, style: .continuous) }
extension View {
    func friendCardBack() -> some View { background(WCardFill(), in: friendCard()) }
}

/// A friend's first letter on their own colour; grey until you are connected.
struct FriendFace: View {
    let name: String
    /// nil: not connected yet.
    let id: String?
    let size: CGFloat
    private static let faces: [(UInt32, UInt32)] = [(0x6D7BE0, 0x4A4FA8), (0x3E9C8F, 0x1F5F66), (0xC7795B, 0x8A4350), (0x4E8FD0, 0x2C5A94), (0xC9A04E, 0x8A5F26)]

    var body: some View {
        let pair = id.map { Self.faces[(Int($0.prefix(6), radix: 16) ?? 0) % Self.faces.count] } ?? (0x7E8A94, 0x4B555D)
        Circle().fill(LinearGradient(colors: [Color(hex: pair.0), Color(hex: pair.1)], startPoint: .topLeading, endPoint: .bottomTrailing))
            .frame(width: size, height: size)
            .overlay { Text(name.first.map { String($0).uppercased() } ?? "?").font(.w(size * 0.42, .semibold)).foregroundStyle(.white) }
            .accessibilityHidden(true)
    }
}

@MainActor func friendName(_ name: String) -> String { name.isEmpty ? tr("Friend") : name }

/// One thing asked of the server at a time, and what went wrong.
@MainActor
final class Doing: ObservableObject {
    @Published private(set) var busy = false
    @Published private(set) var trouble: String?

    func callAsFunction(_ block: @escaping @MainActor () async throws -> Void) {
        guard !busy else { return }
        busy = true; trouble = nil
        Task { @MainActor in
            do { try await block() } catch { trouble = FriendsStore.words(error) }
            busy = false
        }
    }
}

struct TroubleText: View {
    let text: String?
    var body: some View {
        if let text {
            Text(text).font(.w(14.5)).foregroundStyle(Palette.alert).multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity)
        }
    }
}

private let quietFill = Color(light: 0xE6E9EB, dark: 0x31383D)

/// A wide key: solid, quiet or outlined.
struct WideKey: View {
    enum Look { case solid, quiet, outlined }
    let title: String
    var look = Look.solid
    var color: Color? = nil
    var symbol: String? = nil
    @Environment(\.isEnabled) private var enabled

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 14, style: .continuous)
        let ink = color ?? (look == .solid ? Palette.onInk : Palette.textPrimary)
        HStack(spacing: 9) {
            if let symbol { Image(systemName: symbol).font(.w(17, .medium)).foregroundStyle(ink).accessibilityHidden(true) }
            Text(title).homeCaps(13, color: ink).multilineTextAlignment(.center)
        }
        .padding(.horizontal, 14).padding(.vertical, 8)
        .frame(maxWidth: .infinity, minHeight: 50)
        .background(look == .solid ? Palette.ink : look == .quiet ? quietFill : .clear, in: shape)
        .overlay { if look == .outlined { shape.strokeBorder(Palette.textPrimary.opacity(0.22), lineWidth: 1) } }
        .contentShape(shape)
        .opacity(enabled ? 1 : 0.4)
        .accessibilityElement(children: .ignore).accessibilityLabel(title)   // not the picture's own name
    }
}

/// WideKey dims itself while it can't be pressed; the plain style would fade its words once more.
struct WideKeyStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View { configuration.label.opacity(configuration.isPressed ? 0.7 : 1) }
}

/// A section's name, with a quiet note at its end.
struct FriendHead: View {
    let title: String
    var note: String? = nil
    var body: some View {
        HStack {
            Text(title).font(.w(19, .semibold)).foregroundStyle(.wText).accessibilityAddTraits(.isHeader)
            Spacer(minLength: 8)
            if let note { Text(note).font(.w(13.5)).foregroundStyle(.wText2) }
        }
        .padding(.top, 24)
    }
}

/// Small grey words under something.
struct FriendSmall: View {
    let text: String
    var centred = false
    var body: some View {
        Text(text).font(.w(13)).foregroundStyle(.wText2).multilineTextAlignment(centred ? .center : .leading)
            .fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: centred ? .center : .leading)
    }
}

/// People at the top of Home, with a dot when someone wants to connect.
struct FriendsKey: View {
    @ObservedObject private var store = FriendsStore.shared
    var body: some View {
        let waiting = !store.requests.isEmpty
        NavigationLink(value: HealthRoute.friends) {
            Image(systemName: "person.2").font(.w(16.5, .regular)).foregroundStyle(.wText2)
                .frame(width: 30, height: 32)
                .overlay(alignment: .topTrailing) {
                    if waiting {
                        Circle().fill(Palette.activity).frame(width: 8.5, height: 8.5)
                            .overlay(Circle().stroke(Palette.background, lineWidth: 1.2)).offset(x: 1, y: 4)
                    }
                }
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(tr("Friends") + (waiting ? ", " + tr("Someone wants to connect") : ""))
    }
}

/// Profile's row.
struct FriendsRow: View {
    @ObservedObject private var store = FriendsStore.shared
    var body: some View {
        let n = store.state.friends.filter { !$0.waiting }.count
        NavigationLink(value: HealthRoute.friends) {
            HStack(spacing: 8) {
                Text(tr("Friends")).homeCaps(13)
                Spacer()
                Image(systemName: "person.2").font(.w(15)).foregroundStyle(.wText2).accessibilityHidden(true)
                if n > 0 { Text(Fmt.number(n)).font(.w(16)).foregroundStyle(.wText) }
                Image(systemName: "chevron.forward").font(.w(14, .medium)).foregroundStyle(.wText2).padding(.leading, 6)
            }
            .padding(.horizontal, 16).frame(minHeight: 50)
            .background(WCardFill(), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            .accessibilityElement(children: .combine)
        }
        .buttonStyle(.plain)
        .task { store.load() }
    }
}

// MARK: The list

struct FriendsView: View {
    @ObservedObject private var store = FriendsStore.shared
    @StateObject private var doing = Doing()

    var body: some View {
        let friends = store.state.friends
        let here = friends.filter { !$0.waiting }
        FriendsPage(title: tr("Friends")) {
            if !store.ready {
                let demo = DemoMode.isOn
                empty(demo ? "Friends is off in demo mode" : "Friends isn't ready yet",
                      demo ? "Turn off demo mode in Settings to use it." : "It opens once Wateen's Friends server is on.", add: false)
            } else if store.loaded {
                ForEach(store.requests) { r in request(r) }
                TroubleText(text: doing.trouble).padding(.top, doing.trouble == nil ? 0 : 14)
                if friends.isEmpty {
                    if store.requests.isEmpty {
                        empty("See how your friends are doing", "Add a friend to see each other's sleep, recovery and strain. You choose what each one sees.", add: true)
                    }
                } else {
                    if !here.isEmpty {
                        HStack {
                            Text(tr("Today")).font(.w(21, .semibold)).foregroundStyle(.wText).accessibilityAddTraits(.isHeader)
                            Spacer()
                            Text(tr(here.count == 1 ? "%lld friend" : "%lld friends", here.count)).font(.w(14)).foregroundStyle(.wText2)
                        }
                        .padding(.top, 18)
                    }
                    ForEach(here) { f in
                        NavigationLink(value: HealthRoute.friend(f.id)) { FriendCardView(friend: f) }.buttonStyle(.plain).padding(.top, 12)
                    }
                    ForEach(friends.filter(\.waiting)) { f in
                        NavigationLink(value: HealthRoute.friendShare(f.id)) {
                            row(f.name, tr("Waiting for an answer"), face: 38, title: friendName(f.name), size: 17).padding(14).friendCardBack()
                        }
                        .buttonStyle(.plain).padding(.top, 12)
                    }
                }
            }
        }
        .toolbar {
            if store.ready {
                ToolbarItem(placement: .topBarTrailing) {
                    NavigationLink(value: HealthRoute.friendAdd) { Image(systemName: "plus").font(.w(18, .medium)) }
                        .accessibilityLabel(tr("Add a friend"))
                }
            }
        }
        .task(id: store.ready) {
            store.load()
            while store.ready, !Task.isCancelled {
                doing { try await store.sync() }
                try? await Task.sleep(nanoseconds: 60_000_000_000)
            }
        }
        // A friend's alerts need this phone's leave to show.
        .task(id: friends.contains { $0.pack?.alerting == true }) {
            if friends.contains(where: { $0.pack?.alerting == true }), !store.isPretend { await FriendAlerts.askLeave() }
        }
    }

    private func request(_ r: FriendRequest) -> some View {
        NavigationLink(value: HealthRoute.friendShare(r.id)) {
            row(r.name, tr("Choose what %@ can see", friendName(r.name)), face: 42, title: tr("%@ wants to connect", friendName(r.name)), size: 16)
                .padding(.horizontal, 14).padding(.vertical, 13)
                .friendCardBack()
                .overlay(friendCard().strokeBorder(Palette.activity.opacity(0.45), lineWidth: 1))
        }
        .buttonStyle(.plain).padding(.top, 14)
    }

    private func row(_ name: String, _ line: String, face: CGFloat, title: String, size: CGFloat) -> some View {
        HStack(spacing: 12) {
            FriendFace(name: name, id: nil, size: face)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.w(size, .semibold)).foregroundStyle(.wText)
                Text(line).font(.w(13.5)).foregroundStyle(.wText2)
            }
            .multilineTextAlignment(.leading)
            Spacer(minLength: 4)
            Image(systemName: "chevron.forward").font(.w(14, .medium)).foregroundStyle(.wText2)
        }
        .accessibilityElement(children: .combine)
    }

    private func empty(_ title: String, _ text: String, add: Bool) -> some View {
        VStack(spacing: 10) {
            Image(systemName: "person.2").font(.w(44, .light)).foregroundStyle(.wText2).accessibilityHidden(true)
            Text(tr(title)).font(.w(21, .semibold)).foregroundStyle(.wText).padding(.top, 10).accessibilityAddTraits(.isHeader)
            Text(tr(text)).font(.w(16)).foregroundStyle(.wBody)
            if add {
                NavigationLink(value: HealthRoute.friendAdd) { WideKey(title: tr("Add a friend")) }.buttonStyle(WideKeyStyle()).padding(.top, 22)
                HStack(spacing: 8) {
                    Image(systemName: "lock").font(.w(14)).foregroundStyle(.wText2).accessibilityHidden(true)
                    Text(tr("Your data is locked on this phone before it is sent. Only your friend's phone can open it.")).font(.w(13.5)).foregroundStyle(.wText2)
                        .multilineTextAlignment(.leading)
                }
                .padding(.top, 12)
            }
        }
        .multilineTextAlignment(.center)
        .fixedSize(horizontal: false, vertical: true)
        .frame(maxWidth: .infinity)
        .padding(.top, 90).padding(.horizontal, 12)
    }
}

private struct FriendCardView: View {
    let friend: Friend
    var body: some View {
        let p = friend.pack, today = FriendNumbers.today(of: p)
        VStack(spacing: 14) {
            HStack(spacing: 12) {
                FriendFace(name: friend.name, id: friend.id, size: 38)
                VStack(alignment: .leading, spacing: 2) {
                    Text(friendName(friend.name)).font(.w(17, .semibold)).foregroundStyle(.wText).lineLimit(1).minimumScaleFactor(0.7)
                    if let n = p?.nowAt(Date.now.timeIntervalSince1970 * 1000) { FriendNowLine(now: n, size: 13) }
                    else { Text(line(p)).font(.w(13)).foregroundStyle(.wText2) }
                }
                Spacer(minLength: 4)
                Image(systemName: "chevron.forward").font(.w(14, .medium)).foregroundStyle(.wText2)
            }
            FriendTrio(day: p?.days.first { $0.day == today }, size: 66, line: 5.5, text: 19)
        }
        .padding(.horizontal, 14).padding(.top, 14).padding(.bottom, 15)
        .friendCardBack()
    }

    /// What the line under a friend's name says.
    private func line(_ p: FriendPack?) -> String {
        guard let p else { return tr("Nothing shared yet") }
        if p.paused { return tr("Sharing is paused") }
        let daily = ShareItem.daily.filter { $0 != .asleep && p.shares($0) }.map { tr($0 == .strain ? "Strain" : $0.title) }
        switch daily.count {
        case 2: return tr("Shares %@ and %@", daily[0], daily[1])
        case 1: return tr("Shares %@", daily[0])
        default: return tr("Updated %@", Fmt.relative(Date(timeIntervalSince1970: p.sent / 1000)))
        }
    }
}

/// Sleep, Recovery and Strain as rings; a dash for what isn't there. `id`: the friend whose trends a tap opens.
struct FriendTrio: View {
    let day: FriendDay?
    let size: CGFloat
    let line: CGFloat
    let text: CGFloat
    var id: String? = nil

    var body: some View {
        HStack(alignment: .top, spacing: 0) {
            cell(.sleep, day?.sleepScore.map { Double($0) / 100 }, Palette.sleep, day?.sleepScore.map { Fmt.percent(Double($0)) })
            cell(.recovery, day?.recovery.map { Double($0) / 100 }, day?.recovery.map { Palette.recovery(score: $0) } ?? Palette.recoveryHigh,
                 day?.recovery.map { Fmt.percent(Double($0)) })
            cell(.strain, day?.strain.map { $0 / 21 }, Palette.activity, day?.strain.map { Fmt.decimal($0) })
        }
    }

    @ViewBuilder private func cell(_ m: FriendMetric, _ share: Double?, _ color: Color, _ value: String?) -> some View {
        let ring = VStack(spacing: 8) {
            WDial(progress: share, color: color, size: size, lineWidth: line) {
                Text(value ?? "–").font(.wNum(text, .bold)).monospacedDigit().foregroundStyle(value == nil ? .wText2 : .wText).lineLimit(1).minimumScaleFactor(0.6)
            }
            // A new day draws its rings anew.
            .id("\(day?.day ?? "")\(share ?? -1)")
            Text(tr(m.title)).homeCaps(10.5, color: Palette.textSecondary).lineLimit(1).minimumScaleFactor(0.7)
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tr(m.title) + ", " + (value ?? tr("Nothing shared yet")))
        if let id, value != nil {
            NavigationLink(value: HealthRoute.friendTrend(id, m)) { ring.contentShape(Rectangle()) }.buttonStyle(.plain)
        } else { ring }
    }
}

// MARK: Adding

struct AddFriendView: View {
    @ObservedObject private var store = FriendsStore.shared
    @StateObject private var doing = Doing()
    @AppStorage(SettingsKey.name) private var name = ""
    @State private var typed = ""
    @State var code: FriendCode?
    @State private var copied = false

    var body: some View {
        FriendsPage(title: tr("Add a friend")) {
            if name.trimmingCharacters(in: .whitespaces).isEmpty { asksName } else { shows }
        }
        .safeAreaInset(edge: .bottom) { if !name.trimmingCharacters(in: .whitespaces).isEmpty { keys } }
        .task(id: name) {
            guard !name.trimmingCharacters(in: .whitespaces).isEmpty, code == nil else { return }
            doing { code = FriendCode(try await store.doing { try await $0.invite(name: name) }.code) }
        }
    }

    private var asksName: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(tr("What should your friends call you?")).font(.w(21, .semibold)).foregroundStyle(.wText)
            TextField(tr("Your name"), text: $typed).font(.w(17)).foregroundStyle(.wText)
                .textContentType(.name)
                .padding(.horizontal, 16).frame(minHeight: 52)
                .background(wSettingsFill, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            Button { name = FriendText.clean(typed) } label: { WideKey(title: tr("Continue")) }
                .buttonStyle(WideKeyStyle()).disabled(FriendText.clean(typed).isEmpty)
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(.top, 22)
    }

    private var shows: some View {
        VStack(spacing: 0) {
            Text(tr("Your friend scans this with Wateen. You both choose what to share.")).font(.w(16)).foregroundStyle(.wBody)
                .multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
                .padding(.horizontal, 20).padding(.top, 4).padding(.bottom, 22)
            ZStack {
                RoundedRectangle(cornerRadius: 26, style: .continuous).fill(.white)
                if let code { FriendQR(text: code.scanned).frame(width: 214, height: 214) } else if doing.busy { ProgressView().tint(.gray) }
            }
            .frame(width: 262, height: 262)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(tr("Your friend code as a picture to scan"))
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(tr("Or send this code")).font(.w(13)).foregroundStyle(.wText2)
                    Text(code?.shown ?? "···· ····").font(.wNum(25, .bold)).tracking(2).foregroundStyle(.wText).lineLimit(1).minimumScaleFactor(0.7)
                        .environment(\.layoutDirection, .leftToRight)
                        .accessibilityLabel(code.map { $0.text.map(String.init).joined(separator: " ") } ?? "")
                }
                Spacer()
                if let code {
                    Button { UIPasteboard.general.string = code.shown; copied = true } label: {
                        Image(systemName: copied ? "checkmark" : "doc.on.doc").font(.w(19)).foregroundStyle(.wText).frame(width: 44, height: 44)
                    }
                    .accessibilityLabel(tr(copied ? "Copied" : "Copy"))
                }
            }
            .padding(.horizontal, 16).padding(.vertical, 14)
            .friendCardBack().padding(.top, 22)
            FriendSmall(text: tr("Works once, for 24 hours."), centred: true).padding(.top, 9)
            TroubleText(text: doing.trouble).padding(.top, 12)
        }
    }

    private var keys: some View {
        VStack(spacing: 10) {
            ShareLink(item: code.map { tr("Add me as a friend in Wateen with this code: %@", $0.shown) + "\n" + $0.scanned } ?? "") { WideKey(title: tr("Send the code")) }
                .buttonStyle(WideKeyStyle()).disabled(code == nil)
            NavigationLink(value: HealthRoute.friendEnter("")) {
                WideKey(title: tr("Scan or enter a code"), look: .outlined, symbol: "qrcode.viewfinder")
                    .background(Palette.background, in: friendCard())
            }
            .buttonStyle(WideKeyStyle())
        }
        .padding(.horizontal, 16).padding(.bottom, 12)
    }
}

/// The code as rounded squares with the mark in the middle; the strongest error correction leaves room for it.
struct FriendQR: View {
    let text: String

    /// The code's squares, dark is true. The picture Apple draws has a light edge, which is cut off.
    private static func squares(_ text: String) -> [[Bool]] {
        let f = CIFilter.qrCodeGenerator()
        f.message = Data(text.utf8); f.correctionLevel = "H"
        guard let out = f.outputImage, let image = CIContext().createCGImage(out, from: out.extent) else { return [] }
        let w = image.width, h = image.height
        var px = [UInt8](repeating: 255, count: w * h)
        let drawn = px.withUnsafeMutableBytes { b -> Bool in
            guard let c = CGContext(data: b.baseAddress, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w, space: CGColorSpaceCreateDeviceGray(),
                                    bitmapInfo: CGImageAlphaInfo.none.rawValue) else { return false }
            c.interpolationQuality = .none
            c.draw(image, in: CGRect(x: 0, y: 0, width: w, height: h))
            return true
        }
        guard drawn else { return [] }
        let dark = (0..<h).map { r in (0..<w).map { px[r * w + $0] < 128 } }
        guard let top = dark.firstIndex(where: { $0.contains(true) }), let bottom = dark.lastIndex(where: { $0.contains(true) }),
              let left = (0..<w).first(where: { c in dark.contains { $0[c] } }), let right = (0..<w).last(where: { c in dark.contains { $0[c] } }) else { return [] }
        return dark[top...bottom].map { Array($0[left...right]) }
    }

    var body: some View {
        let m = Self.squares(text)
        ZStack {
            Canvas { c, size in
                let n = m.count
                guard n > 20 else { return }
                let u = size.width / CGFloat(n), mid = CGFloat(n - 1) / 2, ink = GraphicsContext.Shading.color(Color(hex: 0x101214))
                func eye(_ r: Int, _ k: Int) -> Bool { (r < 7 || r >= n - 7) && k < 7 || r < 7 && k >= n - 7 }
                for r in 0..<n {
                    for k in 0..<n where m[r][k] && !eye(r, k) && pow(CGFloat(r) - mid, 2) + pow(CGFloat(k) - mid, 2) > 9.6 {
                        c.fill(Path(roundedRect: CGRect(x: CGFloat(k) * u, y: CGFloat(r) * u, width: u * 0.94, height: u * 0.94), cornerRadius: u * 0.3), with: ink)
                    }
                }
                for (r, k) in [(0, 0), (0, n - 7), (n - 7, 0)] {
                    let x = CGFloat(k) * u, y = CGFloat(r) * u
                    c.stroke(Path(roundedRect: CGRect(x: x + u / 2, y: y + u / 2, width: 6 * u, height: 6 * u), cornerRadius: 1.6 * u), with: ink, lineWidth: u)
                    c.fill(Path(roundedRect: CGRect(x: x + 2 * u, y: y + 2 * u, width: 3 * u, height: 3 * u), cornerRadius: 0.8 * u), with: ink)
                }
            }
            Circle().fill(Color(hex: 0x1B2140)).overlay(Circle().strokeBorder(Color(hex: 0x6E7BFF), lineWidth: 2)).frame(width: 40, height: 40)
                .overlay { WateenMarkView(size: 22, ring: false).foregroundStyle(.white).environment(\.colorScheme, .dark) }
        }
        .environment(\.layoutDirection, .leftToRight)
    }
}

/// Someone's code, by camera or by hand; then what they will see.
struct EnterCodeView: View {
    /// From a tapped link.
    let given: String
    @ObservedObject private var store = FriendsStore.shared
    @StateObject private var doing = Doing()
    @AppStorage(SettingsKey.name) private var name = ""
    @State private var typed = ""
    @State private var asked = false
    @State private var found: FriendFound?

    var body: some View {
        if let found { FriendShareView(who: "", found: found) }
        // Your own name goes with the request.
        else if name.trimmingCharacters(in: .whitespaces).isEmpty { AddFriendView() }
        else { page }
    }

    private var page: some View {
        FriendsPage(title: tr("Scan or enter a code")) {
            VStack(spacing: 16) {
                if given.isEmpty {
                    if asked && DataScannerViewController.isSupported && DataScannerViewController.isAvailable {
                        BarcodeScanner(symbologies: [.qr]) { find($0) }
                            .frame(height: 360).clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                    } else if asked {
                        PendingNote(text: tr("The camera isn't available. Allow it for Wateen in Settings, or type the code."))
                    }
                }
                TextField("K7RM 4XPD", text: $typed).font(.w(22)).foregroundStyle(.wText)
                    .textInputAutocapitalization(.characters).autocorrectionDisabled()
                    .padding(.horizontal, 16).frame(minHeight: 56)
                    .background(wSettingsFill, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .environment(\.layoutDirection, .leftToRight)
                Button { find(typed) } label: { WideKey(title: tr(doing.busy ? "Looking…" : "Continue")) }
                    .buttonStyle(WideKeyStyle()).disabled(doing.busy || typed.trimmingCharacters(in: .whitespaces).isEmpty)
                TroubleText(text: doing.trouble)
            }
            .padding(.top, 6)
        }
        .task {
            if !given.isEmpty {
                if typed.isEmpty { typed = FriendCode(given)?.shown ?? "" }
                find(given)
            } else if !store.isPretend {
                _ = await AVCaptureDevice.requestAccess(for: .video)
                asked = true
            }
        }
    }

    private func find(_ text: String) {
        doing { found = try await store.doing { try await $0.find(text) } }
    }
}

// MARK: What one friend sees

extension ShareItem {
    var title: String {
        switch self {
        case .sleep: "Sleep"
        case .recovery: "Recovery"
        case .strain: "Strain and activities"
        case .asleep: "Asleep or awake"
        case .heart: "HRV and resting heart rate"
        case .stress: "Stress"
        case .steps: "Steps and calories"
        case .age: "Wateen Age"
        case .journal: "Journal"
        case .food: "Food and water"
        case .cycle: "Cycle"
        case .labs: "Lab results"
        case .weight: "Weight"
        }
    }
    /// nil: Recovery's open ring.
    fileprivate var symbol: String? {
        switch self {
        case .sleep: "bed.double"
        case .recovery: nil
        case .strain: "flame"
        case .asleep: "moon"
        case .heart: "heart"
        case .stress: "waveform.path.ecg"
        case .steps: "figure.walk"
        case .age: "clock"
        case .journal: "book.closed"
        case .food: "fork.knife"
        case .cycle: "drop"
        case .labs: "testtube.2"
        case .weight: "scalemass"
        }
    }
}

/// Someone whose code was entered (`found`), or who asked, or a friend.
struct FriendShareView: View {
    let who: String
    var found: FriendFound? = nil
    @ObservedObject private var store = FriendsStore.shared
    @StateObject private var doing = Doing()
    @AppStorage(SettingsKey.name) private var me = ""
    @AppStorage(HiddenMetrics.recoveryKey) private var hideRecovery = false
    @State private var fresh = ShareChoice()
    @State private var removing = false

    var body: some View {
        let request = found == nil ? store.request(who) : nil
        let friend = found == nil && request == nil ? store.friend(who) : nil
        let name = friendName(found?.name ?? request?.name ?? friend?.name ?? "")
        if found == nil && request == nil && friend == nil {
            FriendsPage(title: tr("Friends")) { EmptyView() }
        } else {
            FriendsPage(title: tr("What %@ sees", name)) {
                page(name, request, friend, Binding(get: { friend?.choice ?? fresh }, set: { c in
                    if let friend { doing { try await store.choose(friend.id, c) } } else { fresh = c }
                }))
            }
            .confirmationDialog(tr(friend?.waiting == true ? "Cancel the request?" : "Remove %@?", name), isPresented: $removing, titleVisibility: .visible) {
                Button(tr(friend?.waiting == true ? "Cancel the request" : "Remove"), role: .destructive) {
                    guard let id = friend?.id else { return }
                    doing { try await store.doing { try await $0.remove(id) }; AppRouter.shared.open(.friends) }
                }
            } message: { Text(tr(friend?.waiting == true ? "Your request is taken back." : "You stop seeing each other's numbers.")) }
        }
    }

    @ViewBuilder private func page(_ name: String, _ request: FriendRequest?, _ friend: Friend?, _ choice: Binding<ShareChoice>) -> some View {
        Text(tr(friend == nil ? "%@ sees this once you are both connected. You can change it any time." : "Only %@. Change it any time.", name))
            .font(.w(14.5)).foregroundStyle(.wText2).multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
        group("Daily scores", nil, ShareItem.daily, choice)
        if hideRecovery { FriendSmall(text: tr("Your sleep and recovery scores are hidden in Wateen, so they aren't sent.")).padding(.top, 8) }
        group("Body", nil, ShareItem.body, choice)
        group("Private", "Off until you turn it on", ShareItem.personal, choice)
        FriendHead(title: tr("How far back"))
        spans(choice).padding(.top, 9)
        SendAlertsCard(name: name, choice: choice)
        if let friend {
            if !friend.waiting {
                FriendHead(title: tr("%@ shares with you", name))
                Text(shared(friend.pack)).font(.w(16)).foregroundStyle(.wBody).fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading).padding(.top, 6)
            }
            if friend.pack?.alerting == true {
                GetAlertsCard(name: name, friend: friend) { kinds in doing { try await store.doing { try $0.hush(friend.id, kinds) } } }
            }
            TroubleText(text: doing.trouble).padding(.top, 20)
            if !friend.waiting {
                Button { choice.wrappedValue.paused.toggle() } label: { WideKey(title: tr(choice.wrappedValue.paused ? "Resume sharing" : "Pause sharing"), look: .quiet) }
                    .buttonStyle(WideKeyStyle()).padding(.top, 26)
            }
            Button { removing = true } label: { WideKey(title: friend.waiting ? tr("Cancel the request") : tr("Remove %@", name), look: .outlined, color: Palette.alert) }
                .buttonStyle(WideKeyStyle()).disabled(doing.busy).padding(.top, friend.waiting ? 26 : 10)
            if !friend.waiting { FriendSmall(text: tr("%@ gets nothing new after this, but may keep what was already shown.", name), centred: true).padding(.top, 10) }
        } else {
            TroubleText(text: doing.trouble).padding(.top, 20)
            Button {
                doing {
                    if let request { try await store.doing { try await $0.accept(request, choice: fresh) } }
                    else if let found { try await store.doing { try await $0.request(found, name: me, choice: fresh) } }
                    AppRouter.shared.open(.friends)
                    store.syncIfDue(every: 0)
                }
            } label: { WideKey(title: tr(doing.busy ? "Connecting…" : request != nil ? "Accept" : "Ask to connect")) }
                .buttonStyle(WideKeyStyle()).disabled(doing.busy).padding(.top, 26)
            if let request {
                Button { doing { try await store.doing { try await $0.decline(request) }; AppRouter.shared.open(.friends) } } label: {
                    WideKey(title: tr("Decline"), look: .outlined, color: Palette.alert)
                }
                .buttonStyle(WideKeyStyle()).disabled(doing.busy).padding(.top, 10)
                FriendSmall(text: tr("Only accept someone you know."), centred: true).padding(.top, 10)
            }
        }
    }

    private func shared(_ p: FriendPack?) -> String {
        guard let p else { return tr("Nothing shared yet") }
        if p.paused { return tr("Sharing is paused") }
        let all = ShareItem.allCases.filter(p.shares).map { tr($0.title) }
        return all.isEmpty ? tr("Nothing shared yet") : all.joined(separator: AppLanguage.isArabic ? "، " : ", ")
    }

    @ViewBuilder private func group(_ title: String, _ note: String?, _ items: [ShareItem], _ c: Binding<ShareChoice>) -> some View {
        FriendHead(title: tr(title), note: note.map { tr($0) })
        VStack(spacing: 0) {
            ForEach(items, id: \.self) { i in
                if i != items.first { Rectangle().fill(Palette.separator).frame(height: 1) }
                SwitchLine(text: tr(i.title), mark: .of(i.symbol), on: Binding(get: { c.wrappedValue.has(i) }, set: { c.wrappedValue.turn(i, $0) }))
            }
        }
        .padding(.horizontal, 16).padding(.vertical, 2)
        .friendCardBack().padding(.top, 9)
    }

    private func spans(_ c: Binding<ShareChoice>) -> some View {
        HStack(spacing: 0) {
            ForEach([(ShareSpan.today, "Today"), (.week, "7 days"), (.month, "30 days"), (.all, "All")], id: \.0) { s, title in
                let on = c.wrappedValue.span == s
                Button { c.wrappedValue.span = s } label: {
                    Text(tr(title)).font(.w(14, on ? .semibold : .medium)).foregroundStyle(on ? .wText : .wText2).lineLimit(1).minimumScaleFactor(0.7)
                        .frame(maxWidth: .infinity, minHeight: 36)
                        .background(on ? Color(light: 0xFFFFFF, dark: 0x59616A) : .clear, in: RoundedRectangle(cornerRadius: 9, style: .continuous))
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
        .padding(3)
        .background(quietFill, in: RoundedRectangle(cornerRadius: 11, style: .continuous))
    }
}

/// A switch with its symbol.
struct SwitchLine: View {
    enum Mark {
        case none, ring, symbol(String)
        static func of(_ s: String?) -> Mark { s.map { .symbol($0) } ?? .ring }
    }
    let text: String
    var mark = Mark.none
    @Binding var on: Bool

    var body: some View {
        Toggle(isOn: $on) {
            HStack(spacing: 12) {
                switch mark {
                case .none: EmptyView()
                case .ring:
                    Circle().trim(from: 0, to: 0.8).stroke(Palette.textSecondary, style: StrokeStyle(lineWidth: 1.7, lineCap: .round))
                        .rotationEffect(.degrees(-90)).frame(width: 14, height: 14).frame(width: 22)
                case .symbol(let s): Image(systemName: s).font(.w(16)).foregroundStyle(.wText2).frame(width: 22).accessibilityHidden(true)
                }
                Text(text).font(.w(16)).foregroundStyle(.wText).fixedSize(horizontal: false, vertical: true)
            }
        }
        .tint(Palette.brand)
        .padding(.vertical, 6).frame(minHeight: 50)
    }
}

// MARK: Health alerts

/// "Asleep since 11:40 PM", while that is still news.
struct FriendNowLine: View {
    let now: FriendNow
    let size: CGFloat
    var body: some View {
        let time = now.since.map { Date(timeIntervalSince1970: $0 / 1000).wTime }
        let color = now.asleep ? Palette.sleep : Palette.textSecondary
        HStack(spacing: 5) {
            Image(systemName: now.asleep ? "moon" : "sun.max").font(.w(size - 1, .medium)).foregroundStyle(color).accessibilityHidden(true)
            Text(time.map { tr(now.asleep ? "Asleep since %@" : "Awake since %@", $0) } ?? tr(now.asleep ? "Asleep now" : "Awake now"))
                .font(.w(size, now.asleep ? .medium : .regular)).foregroundStyle(color).lineLimit(1).minimumScaleFactor(0.7)
        }
    }
}

/// What was off on the day shown.
struct FriendAlertCard: View {
    let alerts: [FriendAlert]
    var body: some View {
        let lines = alerts.compactMap { a in FriendAlerts.says(a).map { (a, $0) } }
        if !lines.isEmpty {
            VStack(alignment: .leading, spacing: 10) {
                Text(tr("Outside the usual")).homeCaps(12)
                ForEach(lines.indices, id: \.self) { i in
                    HStack(alignment: .firstTextBaseline, spacing: 10) {
                        Image(systemName: "exclamationmark.triangle.fill").font(.w(14, .medium)).foregroundStyle(lines[i].0.big ? Palette.alert : Palette.caution).accessibilityHidden(true)
                        Text(lines[i].1).font(.w(15)).foregroundStyle(.wText).fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16).padding(.vertical, 14)
            .friendCardBack()
        }
    }
}

private struct AlertKinds: View {
    let on: (HealthAlert) -> Bool
    let turn: (HealthAlert, Bool) -> Void

    private func symbol(_ a: HealthAlert) -> String? {
        switch a {
        case .restingHR: "heart"
        case .hrv: "waveform.path.ecg"
        case .breathing: "lungs"
        case .skinTemp: "thermometer.medium"
        case .oxygen: "drop"
        case .recovery: nil
        }
    }

    var body: some View {
        ForEach(HealthAlert.allCases, id: \.self) { a in
            if a != HealthAlert.allCases.first { Rectangle().fill(Palette.separator).frame(height: 1) }
            SwitchLine(text: tr(FriendAlerts.title(a)), mark: .of(symbol(a)), on: Binding(get: { on(a) }, set: { turn(a, $0) }))
        }
    }
}

/// Alerts this friend gets about you.
private struct SendAlertsCard: View {
    let name: String
    @Binding var choice: ShareChoice
    var body: some View {
        FriendHead(title: tr("Health alerts"), note: choice.alert ? nil : tr("Off until you turn it on"))
        VStack(spacing: 0) {
            SwitchLine(text: tr("Send alerts to %@", name), mark: .symbol("bell"), on: $choice.alert)
            if choice.alert {
                Rectangle().fill(Palette.separator).frame(height: 1)
                AlertKinds(on: { choice.alerts.contains($0) }, turn: { choice.alerting($0, $1) })
                Rectangle().fill(Palette.separator).frame(height: 1)
                SwitchLine(text: tr("Small changes too"), on: $choice.small)
            }
        }
        .padding(.horizontal, 16).padding(.vertical, 2)
        .friendCardBack().padding(.top, 9)
        FriendSmall(text: tr("Wateen compares each night with your usual range. Alerts can arrive late, so never count on them in an emergency.")).padding(.top, 8)
    }
}

/// Alerts you get about this friend, once they turned them on for you.
private struct GetAlertsCard: View {
    let name: String
    let friend: Friend
    let hush: ([HealthAlert]) -> Void
    var body: some View {
        FriendHead(title: tr("Alerts about %@", name))
        VStack(spacing: 0) {
            AlertKinds(on: { !friend.hushed.contains($0) }, turn: { a, yes in hush(yes ? friend.hushed.filter { $0 != a } : friend.hushed + [a]) })
        }
        .padding(.horizontal, 16).padding(.vertical, 2)
        .friendCardBack().padding(.top, 9)
        FriendSmall(text: tr("Turn off the ones you don't want on this phone. %@ isn't told.", name)).padding(.top, 8)
    }
}

// MARK: Settings > Friends

struct FriendsSettingsView: View {
    @ObservedObject private var store = FriendsStore.shared
    @StateObject private var doing = Doing()
    @State private var asking = false

    var body: some View {
        WSettingsPage(title: "Friends") {
            WOutlinedPill(title: "Open Friends") { SettingsPresenter.shared.isOpen = false; AppRouter.shared.open(.friends) }
            WSettingsNote(text: "Your data is locked on this phone before it is sent. Only your friend's phone can open it, and the server can't read it. Friends isn't in backups: on a new phone, add your friends again.")
            if store.ready {
                WOutlinedPill(title: doing.busy ? "Turning off…" : "Turn off Friends", color: Palette.alert) { asking = true }.disabled(doing.busy)
                WSettingsNote(text: "Removes all your friends and deletes everything of yours from the server.")
            }
            TroubleText(text: doing.trouble)
        }
        .task { store.load() }
        .confirmationDialog(tr("Turn off Friends?"), isPresented: $asking, titleVisibility: .visible) {
            Button(tr("Turn off"), role: .destructive) { doing { try await store.leave() } }
        } message: { Text(tr("All your friends are removed, and everything of yours is deleted from the server.")) }
    }
}
