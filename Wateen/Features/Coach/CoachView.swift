import SwiftUI

/// Coach: Wateen's AI, explaining your own data. The layout is in place; answers
/// switch on in Phase 2, once an AI provider is chosen. Until then it says so
/// plainly instead of inventing replies.
struct CoachView: View {
    @State private var draft = ""
    private let suggestions = ["Why is my recovery low?", "Compare this week", "Why do I wake at 3?", "What should I eat tonight?"]

    var body: some View {
        Screen(title: "Coach", glow: .coach) {
            HStack(spacing: Spacing.s) {
                WateenMarkView(size: 34)
                Text("Explains your own data, with evidence")
                    .font(.footnote.weight(.semibold)).foregroundStyle(.wText2)
            }
            .padding(.top, -Spacing.m)

            AICard(title: "How Coach answers") {
                VStack(alignment: .leading, spacing: Spacing.s) {
                    Text("Every answer is built from numbers Wateen computed on your iPhone, and each claim carries a tag:")
                    claim(.measured, "straight from the band or your logs.")
                    claim(.estimate, "a model's best guess, like caffeine in your body.")
                    claim(.pattern, "something that repeated in your data. Likely related, not proven.")
                }
            }

            Card {
                VStack(alignment: .leading, spacing: Spacing.xs) {
                    Text("Coach isn't switched on yet").font(.subheadline.weight(.semibold)).foregroundStyle(.wText)
                    Text("It needs an AI provider, which comes in Phase 2, and a few nights of band data to talk about.")
                        .font(.footnote).foregroundStyle(.wText2)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }

            SectionHeader("You'll be able to ask")
            FlowRow(items: suggestions) { text in
                Text(text)
                    .font(.footnote.weight(.semibold))
                    .foregroundStyle(.wText2)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(.wRaised, in: Capsule())
            }

            HStack(spacing: Spacing.xs) {
                TextField("Ask about your health", text: $draft)
                    .disabled(true)
                    .padding(.horizontal, Spacing.m)
                    .frame(minHeight: 44)
                    .modifier(GlassCapsule())
                Image(systemName: "arrow.up")
                    .font(.body.weight(.bold))
                    .foregroundStyle(.wText3)
                    .frame(width: 44, height: 44)
                    .modifier(GlassCapsule())
                    .accessibilityHidden(true)
            }
            .padding(.top, Spacing.s)
            .accessibilityLabel("Message box, available in Phase 2")
        }
    }

    private func claim(_ kind: ClaimChip.Kind, _ text: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: Spacing.xs) {
            ClaimChip(kind: kind)
            Text(text)
        }
    }
}

/// Simple wrapping row for chips.
struct FlowRow<Item: Hashable, Content: View>: View {
    let items: [Item]
    @ViewBuilder var content: (Item) -> Content

    var body: some View {
        FlowLayout(spacing: 8) {
            ForEach(items, id: \.self) { content($0) }
        }
    }
}

struct FlowLayout: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, rowH: CGFloat = 0, maxX: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > 0 && x + s.width > width { x = 0; y += rowH + spacing; rowH = 0 }
            x += s.width + spacing
            rowH = max(rowH, s.height)
            maxX = max(maxX, x - spacing)
        }
        return CGSize(width: min(maxX, width), height: y + rowH)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, rowH: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > bounds.minX && x + s.width > bounds.maxX { x = bounds.minX; y += rowH + spacing; rowH = 0 }
            v.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(s))
            x += s.width + spacing
            rowH = max(rowH, s.height)
        }
    }
}
