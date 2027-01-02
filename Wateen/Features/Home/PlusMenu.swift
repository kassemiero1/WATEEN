import SwiftUI
import WateenCore

// MARK: - The + by My Day (approved 1 Jan 2027, PlusMenu.kt)
//
// What it offers, in a panel over the dimmed page, as WHOOP's does.

enum PlusPick { case start, add, strength, journal, meal, water, caffeine(CaffeinePreset), otherCaffeine }

struct PlusMenu: View {
    /// Whether caffeine is tracked.
    let caffeine: Bool
    let pick: (PlusPick) -> Void
    /// Where the + was when it was pressed; nil: closed. It travels with the panel: kept beside an
    /// open/closed switch, the panel was drawn with its old value, in the corner of the screen.
    @State private var open: Spot?
    @State private var next: PlusPick?

    private struct Spot: Identifiable { let id = UUID(); let frame: CGRect }

    var body: some View {
        GeometryReader { g in
            Button {
                show(Spot(frame: g.frame(in: .global)))
            } label: {
                Image(systemName: "plus").font(.w(16, .bold)).foregroundStyle(Palette.onInk)
                    .frame(width: 32, height: 32)
                    .background(Palette.ink, in: RoundedRectangle(cornerRadius: 8, style: .continuous))
            }
            .buttonStyle(.plain)
            .accessibilityLabel(tr("Add to my day"))
        }
        .frame(width: 32, height: 32)
        // What was picked opens once the panel is gone: two pages can't open over each other at once.
        .fullScreenCover(item: $open, onDismiss: { if let n = next { next = nil; pick(n) } }) { spot in
            PlusPanel(button: spot.frame, caffeine: caffeine) { next = $0; show(nil) }
                .presentationBackground(.clear)
        }
    }

    /// The panel moves by itself; the page under it stays still.
    private func show(_ spot: Spot?) {
        var t = Transaction(); t.disablesAnimations = true
        withTransaction(t) { open = spot }
    }
}

struct PlusPanel: View {
    /// Where the + is on the screen.
    let button: CGRect
    let caffeine: Bool
    /// nil: closed without picking.
    let done: (PlusPick?) -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var drinks = false
    @State private var shown = false
    @State private var height: CGFloat = 0

    private static let panel = [Color(light: 0xFAFBFF, dark: 0x2C3A5C), Color(light: 0xF1F3FD, dark: 0x2B2D49), Color(light: 0xECEEFA, dark: 0x26283A)]
    private static let symbol = Color(light: 0x5D678F, dark: 0xA9B0CC)
    private static let edge = Color(light: 0x1B2140, dark: 0xFFFFFF, lightAlpha: 0.08, darkAlpha: 0.07)

    var body: some View {
        GeometryReader { g in
            let gap: CGFloat = 12, room = g.size.height - 40
            let tall = min(height, room - gap * 3)
            let under = button.midY + 19 + gap, over = button.midY - 19 - gap - tall
            let below = under + tall <= room
            let y = below ? under : over >= gap * 3 ? over : room - tall
            // By the + on whichever side it is: the left in Arabic.
            let inset = min(button.midX, g.size.width - button.midX)
            ZStack(alignment: .topTrailing) {
                Color.black.opacity(0.58).contentShape(Rectangle()).onTapGesture { close(nil) }.accessibilityHidden(true)
                // The + turns into a way out, in the same place.
                Button { close(nil) } label: {
                    Image(systemName: "xmark").font(.w(15, .semibold)).foregroundStyle(.wText)
                        .frame(width: 38, height: 38)
                        .background(Color(light: 0xFFFFFF, dark: 0x31383D), in: RoundedRectangle(cornerRadius: 11, style: .continuous))
                }
                .buttonStyle(.plain)
                .accessibilityLabel(tr("Close"))
                .padding(.trailing, max(0, inset - 19)).padding(.top, max(0, button.midY - 19))
                rows
                    .frame(width: 288, height: max(1, tall))
                    .background(LinearGradient(stops: [.init(color: Self.panel[0], location: 0), .init(color: Self.panel[1], location: 0.45), .init(color: Self.panel[2], location: 1)],
                                               startPoint: UnitPoint(x: 0.3, y: 0), endPoint: UnitPoint(x: 0.7, y: 1)), in: shape)
                    .overlay(shape.strokeBorder(Self.edge, lineWidth: 1))
                    .clipShape(shape)
                    .shadow(color: .black.opacity(0.35), radius: 24, y: 12)
                    .scaleEffect(shown || reduceMotion ? 1 : 0.92, anchor: below ? .topTrailing : .bottomTrailing)
                    .padding(.trailing, gap).padding(.top, max(0, y))
            }
            .opacity(shown && height > 0 ? 1 : 0)
        }
        .ignoresSafeArea()
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape) { close(nil) }
        .onAppear { withAnimation(.spring(response: 0.3, dampingFraction: 0.82)) { shown = true } }
    }

    private var shape: RoundedRectangle { RoundedRectangle(cornerRadius: 22, style: .continuous) }

    private func close(_ p: PlusPick?) {
        withAnimation(.easeOut(duration: 0.14)) { shown = false } completion: { done(p) }
    }

    private var rows: some View {
        ScrollView {
            VStack(spacing: 0) {
                if drinks {
                    ForEach(CaffeinePreset.all) { p in drink(tr("%@, %lld mg", tr(p.name), Int(p.milligrams))) { close(.caffeine(p)) } }
                    line
                    drink(tr("Custom amount or time…")) { close(.otherCaffeine) }
                } else {
                    row("Start activity", "stopwatch") { close(.start) }
                    row("Add activity", "plus") { close(.add) }
                    row("Strength Trainer", "dumbbell") { close(.strength) }
                    row("Journal", "book.closed") { close(.journal) }
                    line
                    row("Meal", "fork.knife") { close(.meal) }
                    row("Water, 250 ml", "drop") { close(.water) }
                    if caffeine { row("Caffeine", "cup.and.saucer", more: true) { drinks = true } }
                }
            }
            .padding(.horizontal, 22).padding(.vertical, 10)
            .background { GeometryReader { g in Color.clear.onAppear { height = g.size.height }.onChange(of: g.size.height) { height = $1 } } }
        }
        .scrollBounceBehavior(.basedOnSize)
        .scrollIndicators(.hidden)
    }

    private var line: some View { Rectangle().fill(Self.edge).frame(height: 1).padding(.vertical, 4) }

    private func row(_ title: String, _ symbol: String, more: Bool = false, _ tap: @escaping () -> Void) -> some View {
        Button(action: tap) {
            HStack(spacing: 18) {
                Image(systemName: symbol).font(.w(19)).foregroundStyle(Self.symbol).frame(width: 24).accessibilityHidden(true)
                Text(tr(title)).homeCaps(12.5).multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                if more { Image(systemName: "chevron.forward").font(.w(12, .semibold)).foregroundStyle(Self.symbol).accessibilityHidden(true) }
            }
            .frame(minHeight: 53).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func drink(_ title: String, _ tap: @escaping () -> Void) -> some View {
        Button(action: tap) {
            Text(title).font(.w(16)).foregroundStyle(.wText).multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, minHeight: 46, alignment: .leading).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
