import SwiftData
import SwiftUI
import WateenCore

/// WHOOP's Daily Outlook row under My Day (screenshot 13 Dec, 8:41): a plain card with a
/// sun, glowing warm only while today's outlook is new (not yet opened). Tapping opens the
/// Coach panel, which writes the outlook there with WHOOP's thinking lines. An earlier day
/// shows "Day In Review" with a moon.
struct OutlookRow: View {
    let review: Bool
    @AppStorage("outlook.seenDay") private var seenDay = 0.0
    @ObservedObject private var insights = BandInsights.shared

    /// Today's outlook has been opened.
    static func markSeen() {
        UserDefaults.standard.set(BandInsights.shared.dayLabel.timeIntervalSince1970, forKey: "outlook.seenDay")
    }

    var body: some View {
        let first = (UserDefaults.standard.string(forKey: SettingsKey.name) ?? "").split(separator: " ").first.map(String.init)
        let title = review
            ? (first.map { tr("%@'s Day In Review", $0) } ?? tr("Day In Review"))
            : (first.map { tr("%@'s Daily Outlook", $0) } ?? tr("Daily Outlook"))
        let fresh = !review && seenDay != insights.dayLabel.timeIntervalSince1970
        HStack(spacing: 10) {
            Image(systemName: review ? "moon" : "sun.max").font(.w(17)).foregroundStyle(.wText)
            Text(verbatim: title).font(.w(15.5, .medium)).foregroundStyle(.wText).lineLimit(1)
            Spacer()
            Image(systemName: "chevron.forward").font(.w(15, .medium)).foregroundStyle(.wText2)
        }
        .padding(.horizontal, 16).frame(minHeight: 46)
        .background {
            RoundedRectangle(cornerRadius: 12, style: .continuous).fill(fresh
                ? AnyShapeStyle(LinearGradient(colors: [Color(light: 0xE9DCC6, dark: 0x6E604E), Color(light: 0xD5DCE3, dark: 0x3A434B)],
                                               startPoint: .leading, endPoint: .trailing))
                : AnyShapeStyle(WCardFill()))
        }
        .animation(.easeOut(duration: 0.3), value: fresh)
        .accessibilityElement(children: .combine)
    }
}

/// The row as a button that opens the outlook (or the day's review) in the Coach panel.
struct OutlookButton: View {
    /// An earlier day for "Day In Review"; nil for today's outlook.
    var past: PastDay? = nil
    @State private var open = false

    var body: some View {
        Button { open = true } label: { OutlookRow(review: past != nil) }
            .buttonStyle(.plain)
            // WHOOP (recording 12-13 20-41-35): the outlook slides up over the whole screen,
            // with a handle at the top; pulled down, it closes.
            .fullScreenCover(isPresented: $open) {
                PullDownPanel {
                    CoachSheet(page: .today, past: past, opening: past == nil ? .outlook : .review)
                }
            }
    }
}

/// A full-screen panel with a handle at the top: drag it down to close (VoiceOver: escape).
struct PullDownPanel<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dismiss) private var dismiss
    @State private var drag: CGFloat = 0

    var body: some View {
        content
            .overlay(alignment: .top) {
                Capsule().fill(Palette.textPrimary.opacity(0.3))
                    .frame(width: 40, height: 5)
                    .padding(.top, 5)
                    .frame(width: 140, height: 30, alignment: .top)
                    .contentShape(Rectangle())
                    .gesture(DragGesture()
                        .onChanged { drag = max(0, $0.translation.height) }
                        .onEnded { v in
                            if v.translation.height > 110 || v.predictedEndTranslation.height > 280 {
                                dismiss()
                            } else {
                                withAnimation(.spring(response: 0.35, dampingFraction: 0.85)) { drag = 0 }
                            }
                        })
                    .accessibilityHidden(true)
            }
            .clipShape(RoundedRectangle(cornerRadius: drag > 0 ? 28 : 0, style: .continuous))
            .offset(y: drag)
            .accessibilityAction(.escape) { dismiss() }
    }
}
