import SwiftUI
import LinkPresentation
import UniformTypeIdentifiers

// MARK: - "Learn more" row, laid out like WHOOP's Trend View
//
// LEARN MORE with VIEW ALL (opens the WHOOP Locker), then a row of cards: the
// article's own preview photo, its type (article, video, podcast) and title. The
// content is WHOOP's and stays on whoop.com: each card opens it there. The photo is
// the page's link preview, fetched on the phone the way Messages shows a link; with
// no connection the card shows a plain tile instead.

extension WhoopLinks {
    static let locker = URL(string: "https://www.whoop.com/sa/en/thelocker/")!
}

extension WhoopLinks.Item {
    enum Kind { case article, video, podcast }
    var kind: Kind { video ? .video : title.hasPrefix("Podcast") ? .podcast : .article }
    var badge: String {
        switch kind {
        case .article: "Article"
        case .video: "Video"
        case .podcast: "Podcast"
        }
    }
}

/// Link preview photos, fetched once per launch.
@MainActor final class LinkPreviewImages: ObservableObject {
    static let shared = LinkPreviewImages()
    @Published private(set) var images: [URL: UIImage] = [:]
    private var asked: Set<URL> = []

    func load(_ url: URL) {
        guard !asked.contains(url) else { return }
        asked.insert(url)
        Task {
            let provider = LPMetadataProvider()
            provider.timeout = 10
            guard let meta = try? await provider.startFetchingMetadata(for: url),
                  let item = meta.imageProvider else { return }
            let data: Data? = await withCheckedContinuation { c in
                item.loadDataRepresentation(forTypeIdentifier: UTType.image.identifier) { d, _ in c.resume(returning: d) }
            }
            if let data, let img = UIImage(data: data) { images[url] = img }
        }
    }
}

struct LearnMoreRow: View {
    let items: [WhoopLinks.Item]
    @Environment(\.openURL) private var openURL
    @ObservedObject private var previews = LinkPreviewImages.shared

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text("Learn more").homeCaps(12, color: Palette.textSecondary).accessibilityAddTraits(.isHeader)
                Spacer()
                Button { openURL(WhoopLinks.locker) } label: {
                    HStack(spacing: 6) {
                        Text("View all").homeCaps(12)
                        Image(systemName: "arrow.forward").font(.system(size: 13, weight: .semibold)).foregroundStyle(.wText)
                    }
                    .frame(minHeight: 36)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityHint(tr("Opens on whoop.com"))
            }
            .padding(.horizontal, 4)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(items, id: \.self) { item in
                        Button { openURL(item.url) } label: { card(item) }
                            .buttonStyle(.plain)
                            .accessibilityElement(children: .combine)
                            .accessibilityHint(tr("Opens on whoop.com"))
                    }
                }
            }
        }
    }

    private func card(_ item: WhoopLinks.Item) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            ZStack(alignment: .topTrailing) {
                Group {
                    if let img = previews.images[item.url] {
                        Image(uiImage: img).resizable().scaledToFill()
                    } else {
                        Rectangle().fill(RadialGradient(colors: [Color(hex: 0x3A4047), Color(hex: 0x121417)],
                                                        center: .topLeading, startRadius: 4, endRadius: 200))
                    }
                }
                .frame(width: 168, height: 112).clipped()
                .overlay(alignment: .bottomLeading) {
                    if item.kind != .article {
                        Image(systemName: item.kind == .video ? "play.fill" : "headphones").font(.system(size: 12))
                            .foregroundStyle(.black).frame(width: 30, height: 30).background(.white.opacity(0.92), in: Circle())
                            .padding(10).accessibilityHidden(true)
                    }
                }
                Text(tr(item.badge)).font(.system(size: 10.5, weight: .bold)).textCase(.uppercase).kerning(0.6)
                    .foregroundStyle(.white).padding(.horizontal, 7).padding(.vertical, 4)
                    .background(.black.opacity(0.55), in: RoundedRectangle(cornerRadius: 4))
                    .padding(8)
            }
            Text(tr(item.title)).font(.system(size: 14.5, weight: .semibold)).foregroundStyle(.wText)
                .lineLimit(3).multilineTextAlignment(.leading).fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity, minHeight: 60, alignment: .topLeading)
                .padding(.horizontal, 12).padding(.top, 12).padding(.bottom, 14)
        }
        .frame(width: 168)
        .background(WCardFill(), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        .onAppear { previews.load(item.url) }
    }
}
