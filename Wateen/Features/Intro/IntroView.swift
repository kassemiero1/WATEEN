import SwiftUI

/// Full-screen intro for a feature: one card per page, round Next button
/// with a progress ring, a check on the last card.
struct IntroView: View {
    let set: IntroSet
    @Environment(\.dismiss) private var dismiss
    @State private var index = 0

    var body: some View {
        let cards = set.cards
        let card = cards[index]
        let last = index == cards.count - 1
        let label = last ? set.lastLabel : index == 0 ? IntroSet.getStarted : IntroSet.next
        ZStack {
            Color.black.ignoresSafeArea()
            if set == .co {
                coachPage(card, label: label, last: last)
            } else {
                VStack(spacing: 0) {
                    if let img = card.image {
                        if card.photo {
                            Image(decorative: img).resizable().scaledToFill()
                                .frame(maxWidth: .infinity).frame(height: 430).clipped()
                                .overlay(LinearGradient(colors: [.clear, .black], startPoint: .center, endPoint: .bottom))
                                .ignoresSafeArea(edges: .top)
                        } else {
                            Spacer(minLength: 60)
                            Image(decorative: img).resizable().scaledToFit()
                                .frame(maxWidth: 340, maxHeight: 340)
                                .mask(card.fade ? AnyView(LinearGradient(colors: [.black, .black, .clear], startPoint: .top, endPoint: .bottom)) : AnyView(Rectangle()))
                        }
                    }
                    Spacer(minLength: 16)
                    VStack(alignment: .leading, spacing: 10) {
                        if let tag = card.tag { Text(tr(tag)).trackedCaps(11, color: Color(hex: 0xC98CFF)) }
                        Text(tr(card.title)).font(.system(size: 28, weight: .semibold)).foregroundStyle(.white)
                            .fixedSize(horizontal: false, vertical: true)
                        if let body = card.body {
                            Text(tr(body)).font(.system(size: 17)).foregroundStyle(.white.opacity(0.72))
                                .fixedSize(horizontal: false, vertical: true)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 24)
                    footer(label: label, last: last, count: cards.count)
                        .padding(.horizontal, 24).padding(.top, 24).padding(.bottom, 12)
                }
                .id(index)
                .transition(.opacity)
            }
            VStack {
                HStack {
                    Button { dismiss() } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 17, weight: .semibold)).foregroundStyle(.white)
                            .frame(width: 44, height: 44)
                    }
                    .accessibilityLabel(tr("Close"))
                    Spacer()
                }
                .padding(.horizontal, 10)
                Spacer()
            }
        }
        .environment(\.colorScheme, .dark)
        .gesture(DragGesture(minimumDistance: 30).onEnded { v in
            let forward = AppLanguage.isArabic ? v.translation.width > 0 : v.translation.width < 0
            withAnimation(.easeInOut(duration: 0.25)) {
                if forward, index < cards.count - 1 { index += 1 } else if !forward, index > 0 { index -= 1 }
            }
        })
    }

    private func back() { withAnimation(.easeInOut(duration: 0.25)) { if index > 0 { index -= 1 } } }

    /// Round Back button beside Next, from the second card on.
    private var backButton: some View {
        Button(action: back) {
            Image(systemName: "chevron.backward").font(.system(size: 17, weight: .bold)).foregroundStyle(.white)
                .flipsForRightToLeftLayoutDirection(true)
                .frame(width: 48, height: 48)
                .background(Circle().stroke(.white.opacity(0.3), lineWidth: 1.5))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(tr("Back"))
    }

    private func advance(last: Bool) {
        if last { dismiss() } else { withAnimation(.easeInOut(duration: 0.25)) { index += 1 } }
    }

    private func footer(label: String, last: Bool, count: Int) -> some View {
        HStack(spacing: 14) {
            if index > 0 { backButton }
            Text(tr(label)).trackedCaps(12, color: .white)
            Spacer()
            Button { advance(last: last) } label: {
                ZStack {
                    if last {
                        Circle().fill(Color(hex: 0x16EC06))
                        Image(systemName: "checkmark").font(.system(size: 22, weight: .bold)).foregroundStyle(.black)
                    } else if index == 0 {
                        Circle().fill(.white)
                        Image(systemName: "chevron.forward").font(.system(size: 20, weight: .bold)).foregroundStyle(.black)
                            .flipsForRightToLeftLayoutDirection(true)
                    } else {
                        Circle().stroke(.white.opacity(0.18), lineWidth: 3)
                        Circle().trim(from: 0, to: Double(index + 1) / Double(count))
                            .stroke(LinearGradient(colors: [Color(hex: 0xFF5ED9), Color(hex: 0x8A5CFF)], startPoint: .topLeading, endPoint: .bottomTrailing),
                                    style: StrokeStyle(lineWidth: 3, lineCap: .round))
                            .rotationEffect(.degrees(-90))
                        Image(systemName: "chevron.forward").font(.system(size: 20, weight: .bold)).foregroundStyle(.white)
                            .flipsForRightToLeftLayoutDirection(true)
                    }
                }
                .frame(width: 62, height: 62)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(tr(label))
        }
    }

    private func coachPage(_ card: IntroCard, label: String, last: Bool) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            Spacer()
            WateenMarkView(size: 34).foregroundStyle(.white)
            Text(tr(card.title)).font(.system(size: 22)).foregroundStyle(.white).fixedSize(horizontal: false, vertical: true)
                .id(index).transition(.opacity)
            Button { advance(last: last) } label: {
                Text(tr(label)).font(.system(size: 15, weight: .semibold)).foregroundStyle(.white)
                    .padding(.horizontal, 18).frame(height: 40)
                    .overlay(Capsule().stroke(.white.opacity(0.4)))
            }
            .buttonStyle(.plain)
            if index > 0 {
                Button(action: back) {
                    Text(tr("Back")).font(.system(size: 15, weight: .semibold)).foregroundStyle(.white.opacity(0.7))
                        .padding(.horizontal, 18).frame(height: 40)
                }
                .buttonStyle(.plain)
            }
            Spacer()
            HStack(spacing: 10) {
                Image(systemName: "plus").foregroundStyle(.white.opacity(0.6))
                Text(tr(IntroSet.askPlaceholder)).foregroundStyle(.white.opacity(0.5))
                Spacer()
            }
            .padding(.horizontal, 16).frame(height: 48)
            .background(.white.opacity(0.08), in: Capsule())
        }
        .padding(24)
    }
}

/// Shows a feature's intro the first time its screen opens.
/// False for the dock tabs that are kept alive but hidden. Their pages still
/// get onAppear at launch, so intros wait until the tab is really on screen.
private struct TabVisibleKey: EnvironmentKey { static let defaultValue = true }
extension EnvironmentValues {
    var tabVisible: Bool {
        get { self[TabVisibleKey.self] }
        set { self[TabVisibleKey.self] = newValue }
    }
}

struct FeatureIntro: ViewModifier {
    let set: IntroSet
    @AppStorage private var seen: Bool
    @State private var show = false
    @Environment(\.tabVisible) private var visible
    init(set: IntroSet) {
        self.set = set
        _seen = AppStorage(wrappedValue: false, "intro.seen." + set.rawValue)
    }
    func body(content: Content) -> some View {
        content
            .onAppear { showIfDue() }
            .onChange(of: visible) { showIfDue() }
            .fullScreenCover(isPresented: $show, onDismiss: { seen = true }) { IntroView(set: set) }
    }

    private func showIfDue() {
        if visible && !seen && UserDefaults.standard.string(forKey: "wateen.ui.screen") == nil { show = true }
    }
}

extension View {
    func featureIntro(_ set: IntroSet) -> some View { modifier(FeatureIntro(set: set)) }
}

/// The (i) that replays a feature's intro.
struct IntroReplayButton: View {
    let set: IntroSet
    @State private var show = false
    var body: some View {
        Button { show = true } label: { Image(systemName: "info.circle") }
            .accessibilityLabel(tr("About %@", tr(set.title)))
            .fullScreenCover(isPresented: $show) { IntroView(set: set) }
    }
}
