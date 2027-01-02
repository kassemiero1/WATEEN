import MessageUI
import Photos
import SwiftUI

// MARK: - The streak as a picture to send (approved 1 Jan 2027, StreakShare.kt)
//
// Always dark, as the picture is.

/// What stands under the number. Arabic counts change the word.
private func streakUnit(_ n: Int) -> String {
    guard AppLanguage.isArabic else { return "Day streak" }
    switch n % 100 {
    case _ where n == 1: return "يوم"
    case _ where n == 2: return "يومان متتاليان"
    case 3...10: return "أيام متتالية"
    case 11...99: return "يومًا متتاليًا"
    default: return "يوم متتالٍ"
    }
}

/// Wateen's flame, large (80 by 100 in its drawing).
private struct BigFlame: View {
    let height: CGFloat

    private static let outer = Path { p in
        p.move(to: .init(x: 42, y: 2))
        p.addCurve(to: .init(x: 72, y: 62), control1: .init(x: 46, y: 19), control2: .init(x: 72, y: 33))
        p.addCurve(to: .init(x: 40, y: 98), control1: .init(x: 72, y: 83), control2: .init(x: 58, y: 98))
        p.addCurve(to: .init(x: 8, y: 63), control1: .init(x: 22, y: 98), control2: .init(x: 8, y: 84))
        p.addCurve(to: .init(x: 20, y: 32), control1: .init(x: 8, y: 49), control2: .init(x: 15, y: 41))
        p.addCurve(to: .init(x: 29, y: 45), control1: .init(x: 22, y: 39), control2: .init(x: 25, y: 43))
        p.addCurve(to: .init(x: 42, y: 2), control1: .init(x: 27, y: 29), control2: .init(x: 31, y: 13))
        p.closeSubpath()
    }
    private static let inner = Path { p in
        p.move(to: .init(x: 42, y: 50))
        p.addCurve(to: .init(x: 57, y: 80), control1: .init(x: 44, y: 60), control2: .init(x: 57, y: 66))
        p.addCurve(to: .init(x: 40, y: 97), control1: .init(x: 57, y: 90), control2: .init(x: 50, y: 97))
        p.addCurve(to: .init(x: 23, y: 80), control1: .init(x: 30, y: 97), control2: .init(x: 23, y: 90))
        p.addCurve(to: .init(x: 31, y: 63), control1: .init(x: 23, y: 72), control2: .init(x: 28, y: 68))
        p.addCurve(to: .init(x: 36, y: 70), control1: .init(x: 32, y: 67), control2: .init(x: 34, y: 69))
        p.addCurve(to: .init(x: 42, y: 50), control1: .init(x: 36, y: 62), control2: .init(x: 37, y: 56))
        p.closeSubpath()
    }

    var body: some View {
        Canvas { c, size in
            c.scaleBy(x: size.width / 80, y: size.height / 100)
            func fade(_ a: UInt32, _ b: UInt32, _ top: CGFloat, _ end: CGFloat) -> GraphicsContext.Shading {
                .linearGradient(Gradient(colors: [Color(hex: a), Color(hex: b)]), startPoint: .init(x: 0, y: top), endPoint: .init(x: 0, y: end))
            }
            c.fill(Self.outer, with: fade(0xF59A5C, 0xE4602A, 2, 98))
            c.fill(Self.inner, with: fade(0xF7C08A, 0xFBDDB0, 50, 97))
        }
        .frame(width: height * 0.8, height: height)
    }
}

/// 276 by 372. `plain`: no ground, for putting over your own photo.
struct StreakCard: View {
    let days: Int
    let since: Date
    let plain: Bool

    var body: some View {
        let soft = Color.black.opacity(plain ? 0.7 : 0)
        ZStack(alignment: .top) {
            if !plain {
                // An ellipse from the top: 110% as wide as the card and 75% as high.
                let across: CGFloat = 276 * 1.1, flat = 372 * 0.75 / across
                RadialGradient(stops: [.init(color: Color(hex: 0xC65F26), location: 0), .init(color: Color(hex: 0x5A3019), location: 0.52), .init(color: Color(hex: 0x14181B), location: 1)],
                               center: .top, startRadius: 0, endRadius: across)
                    .frame(width: 276, height: 372 / flat).scaleEffect(x: 1, y: flat, anchor: .top)
                    .frame(width: 276, height: 372, alignment: .top)
            }
            VStack(spacing: 0) {
                BigFlame(height: 128)
                Text(Fmt.number(days)).font(.wNum(82, .heavy)).monospacedDigit().foregroundStyle(.white).lineLimit(1).fixedSize()
                    .shadow(color: .black.opacity(0.7), radius: 17, y: 8)
                    .frame(height: 82).padding(.top, -34)
                VStack(spacing: 5) {
                    Text(streakUnit(days)).font(.w(22, .semibold)).foregroundStyle(.white)
                    Text(tr("Since %@", since.wDate)).font(.w(13.5)).foregroundStyle(plain ? .white : Color(hex: 0xC9CED1))
                }
                .lineLimit(1).shadow(color: soft, radius: 17, y: 8)
                .padding(.top, 10)
            }
            .padding(.top, 54)
            HStack(spacing: 7) {
                if !AppLanguage.isArabic { WateenMarkView(size: 17, ring: false).foregroundStyle(.white) }
                Text(verbatim: AppLanguage.isArabic ? "وتين" : "Wateen").font(.w(13, .semibold)).foregroundStyle(.white)
            }
            .shadow(color: soft, radius: 17, y: 8)
            .environment(\.layoutDirection, .leftToRight)
            .frame(maxHeight: .infinity, alignment: .bottom).padding(.bottom, 18)
        }
        .frame(width: 276, height: 372)
        .clipShape(RoundedRectangle(cornerRadius: plain ? 0 : 26, style: .continuous))
        .environment(\.colorScheme, .dark)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tr("%lld day streak", days))
    }

    /// The picture, four times as sharp as the card; see-through around it.
    @MainActor static func png(_ days: Int, _ since: Date, plain: Bool) -> Data? {
        let r = ImageRenderer(content: StreakCard(days: days, since: since, plain: plain)
            .environment(\.locale, Fmt.locale)
            .environment(\.layoutDirection, AppLanguage.isArabic ? .rightToLeft : .leftToRight))
        r.scale = 4
        return r.uiImage?.pngData()
    }
}

struct StreakShareSheet: View {
    let days: Int
    let since: Date
    private enum Key { case copy, save }
    @State private var plain = false
    @State private var done: Key?
    @State private var file: URL?
    @State private var writing = false
    @State private var refused = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(tr("Share your streak")).font(.w(23, .semibold)).foregroundStyle(.wText).accessibilityAddTraits(.isHeader)
                StreakCard(days: days, since: since, plain: plain).frame(maxWidth: .infinity).padding(.top, 20)
                Toggle(isOn: $plain) { Text(tr("Without the background")).font(.w(16)).foregroundStyle(.wText) }
                    .tint(Palette.brand).padding(.top, 22)
                HStack(alignment: .top, spacing: 0) {
                    Button { if let d = picture { UIPasteboard.general.setData(d, forPasteboardType: "public.png"); done = .copy } } label: {
                        key(done == .copy ? "Copied" : "Copy", done == .copy ? "checkmark" : "doc.on.doc", 0xFFFFFF, 0x101214)
                    }
                    Button { save() } label: { key(done == .save ? "Saved" : "Save", done == .save ? "checkmark" : "square.and.arrow.down", 0xFFFFFF, 0x101214) }
                    if MFMessageComposeViewController.canSendText(), MFMessageComposeViewController.canSendAttachments() {
                        Button { writing = true } label: { key("Message", "message", 0x2FC75A, 0xFFFFFF) }
                    } else { more { key("Message", "message", 0x2FC75A, 0xFFFFFF) } }
                    more { key("More", "square.and.arrow.up", 0x34393C, 0xFFFFFF) }
                }
                .buttonStyle(.plain)
                .disabled(file == nil)
                .padding(.top, 26)
                if refused {
                    Text(tr("Photos didn't let Wateen save it. Allow it in Settings, or use Copy.")).font(.w(13.5)).foregroundStyle(Palette.alert)
                        .fixedSize(horizontal: false, vertical: true).padding(.top, 14)
                }
            }
            .padding(.horizontal, 16).padding(.top, 34).padding(.bottom, 24)
        }
        .scrollBounceBehavior(.basedOnSize)
        .environment(\.colorScheme, .dark)
        .presentationDetents([.fraction(0.88), .large])
        .presentationDragIndicator(.visible)
        .presentationCornerRadius(26)
        .presentationBackground {
            LinearGradient(stops: [.init(color: Color(hex: 0x2B3237), location: 0), .init(color: Color(hex: 0x171C20), location: 0.38), .init(color: Color(hex: 0x0E1214), location: 1)],
                           startPoint: .top, endPoint: .bottom)
        }
        .task(id: plain) { done = nil; file = keep() }
        .sheet(isPresented: $writing) {
            if let d = picture { StreakMessage(text: tr("I'm on a %lld day streak with Wateen.", days), png: d).ignoresSafeArea() }
        }
    }

    private var picture: Data? { file.flatMap { try? Data(contentsOf: $0) } }

    /// The picture as a file the share list can take.
    private func keep() -> URL? {
        guard let d = StreakCard.png(days, since, plain: plain) else { return nil }
        let at = FileManager.default.temporaryDirectory.appendingPathComponent("Wateen streak.png")
        return (try? d.write(to: at, options: .atomic)) == nil ? nil : at
    }

    private func save() {
        guard let d = picture else { return }
        Task { @MainActor in
            // Only leave to add: Wateen can't see the photos.
            guard [.authorized, .limited].contains(await PHPhotoLibrary.requestAuthorization(for: .addOnly)) else { refused = true; return }
            do {
                try await PHPhotoLibrary.shared().performChanges { PHAssetCreationRequest.forAsset().addResource(with: .photo, data: d, options: nil) }
                done = .save; refused = false
            } catch { refused = true }
        }
    }

    @ViewBuilder private func more<L: View>(@ViewBuilder _ label: () -> L) -> some View {
        if let file {
            ShareLink(item: file, preview: SharePreview(tr("%lld day streak", days))) { label() }
        } else { label() }
    }

    private func key(_ title: String, _ symbol: String, _ fill: UInt32, _ ink: UInt32) -> some View {
        VStack(spacing: 8) {
            Image(systemName: symbol).font(.w(20, .medium)).foregroundStyle(Color(hex: ink))
                .frame(width: 54, height: 54).background(Color(hex: fill), in: RoundedRectangle(cornerRadius: 15, style: .continuous)).accessibilityHidden(true)
            Text(tr(title)).font(.w(13.5)).foregroundStyle(.wText).lineLimit(1).minimumScaleFactor(0.7)
        }
        .frame(maxWidth: .infinity).contentShape(Rectangle())
    }
}

/// A new message with the picture in it.
private struct StreakMessage: UIViewControllerRepresentable {
    let text: String
    let png: Data
    @Environment(\.dismiss) private var dismiss

    func makeUIViewController(context: Context) -> MFMessageComposeViewController {
        let c = MFMessageComposeViewController()
        c.body = text
        c.addAttachmentData(png, typeIdentifier: "public.png", filename: "Wateen streak.png")
        c.messageComposeDelegate = context.coordinator
        return c
    }
    func updateUIViewController(_ c: MFMessageComposeViewController, context: Context) {}
    func makeCoordinator() -> Coordinator { Coordinator { dismiss() } }

    final class Coordinator: NSObject, MFMessageComposeViewControllerDelegate {
        let close: () -> Void
        init(_ close: @escaping () -> Void) { self.close = close }
        func messageComposeViewController(_ controller: MFMessageComposeViewController, didFinishWith result: MessageComposeResult) { close() }
    }
}
