import SwiftUI
import WateenCore

/// The day as a single arc from sunrise to sunset, with prayer ticks along it and
/// the sun at its real position now. Night shows the sun below the horizon line.
/// One glance tells you how much daylight is left and where you are in the day.
struct SkyArc: View {
    let sun: SunTimes
    let prayers: PrayerTimes
    let now: Date
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var drawn: CGFloat = 0

    var body: some View {
        VStack(spacing: Spacing.xs) {
            Canvas { ctx, size in
                draw(in: &ctx, size: size)
            }
            .mask(alignment: .leading) {
                Rectangle().frame(maxWidth: .infinity).scaleEffect(x: drawn, anchor: .leading)
            }
            HStack {
                endLabel("Sunrise", sun.sunrise)
                Spacer()
                if let len = sun.dayLength {
                    Text("\(Int(len / 3600))h \(Int(len.truncatingRemainder(dividingBy: 3600) / 60))m daylight")
                        .font(.caption)
                        .foregroundStyle(.wText3)
                }
                Spacer()
                endLabel("Sunset", sun.sunset, trailing: true)
            }
        }
        .onAppear {
            if reduceMotion { drawn = 1 } else {
                withAnimation(.spring(response: 0.9, dampingFraction: 0.9)) { drawn = 1 }
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(accessibilityText)
    }

    private func endLabel(_ title: String, _ date: Date?, trailing: Bool = false) -> some View {
        VStack(alignment: trailing ? .trailing : .leading, spacing: 1) {
            Text(title).capsLabel()
            Text(date?.formatted(date: .omitted, time: .shortened) ?? "—")
                .font(.subheadline.weight(.semibold))
                .monospacedDigit()
                .foregroundStyle(.wText)
        }
    }

    private var accessibilityText: String {
        guard let p = sun.dayProgress(at: now) else { return "Sun times unavailable" }
        if p < 0 { return "Before sunrise" }
        if p > 1 { return "After sunset" }
        return "\(Int(p * 100)) percent of daylight has passed"
    }

    // The arc is the top half of an ellipse spanning the width; the horizon is its base.
    private func point(_ progress: Double, in rect: CGRect) -> CGPoint {
        let a = Double.pi * (1 - progress)
        return CGPoint(x: rect.midX + rect.width / 2 * cos(a), y: rect.maxY - rect.height * sin(a))
    }

    private func draw(in ctx: inout GraphicsContext, size: CGSize) {
        let inset: CGFloat = 10
        let rect = CGRect(x: inset, y: inset, width: size.width - inset * 2, height: size.height - inset * 2 - 6)

        // Horizon (dashed, like a baseline in the charts).
        var horizon = Path()
        horizon.move(to: CGPoint(x: 0, y: rect.maxY))
        horizon.addLine(to: CGPoint(x: size.width, y: rect.maxY))
        ctx.stroke(horizon, with: .color(Palette.separator), style: StrokeStyle(lineWidth: 1.5, dash: [4, 4]))

        // Full-day track.
        var track = Path()
        for i in 0...60 {
            let p = point(Double(i) / 60, in: rect)
            if i == 0 { track.move(to: p) } else { track.addLine(to: p) }
        }
        ctx.stroke(track, with: .color(Palette.track), style: StrokeStyle(lineWidth: 6, lineCap: .round))

        let progress = sun.dayProgress(at: now)

        // Elapsed part in the accent.
        if let p = progress, p > 0 {
            var done = Path()
            let end = min(p, 1)
            let steps = max(2, Int(end * 60))
            for i in 0...steps {
                let pt = point(end * Double(i) / Double(steps), in: rect)
                if i == 0 { done.move(to: pt) } else { done.addLine(to: pt) }
            }
            ctx.stroke(done, with: .color(Palette.accentInk), style: StrokeStyle(lineWidth: 6, lineCap: .round))
        }

        // Daytime prayer ticks.
        for prayer in [Prayer.dhuhr, .asr] {
            guard let t = prayers.time(for: prayer), let p = sun.dayProgress(at: t), (0...1).contains(p) else { continue }
            let c = point(p, in: rect)
            ctx.fill(Path(ellipseIn: CGRect(x: c.x - 3.5, y: c.y - 3.5, width: 7, height: 7)), with: .color(Palette.textSecondary))
        }

        // The sun.
        if let p = progress {
            let c: CGPoint
            if p < 0 || p > 1 {
                // Night: park the sun under the horizon at the nearer end.
                let x = p < 0 ? rect.minX : rect.maxX
                c = CGPoint(x: x, y: rect.maxY + 2)
                ctx.fill(Path(ellipseIn: CGRect(x: c.x - 6, y: c.y - 6, width: 12, height: 12)), with: .color(Palette.textTertiary))
            } else {
                c = point(p, in: rect)
                ctx.fill(Path(ellipseIn: CGRect(x: c.x - 11, y: c.y - 11, width: 22, height: 22)), with: .color(Palette.accentFill.opacity(0.25)))
                ctx.fill(Path(ellipseIn: CGRect(x: c.x - 7, y: c.y - 7, width: 14, height: 14)), with: .color(Palette.accentFill))
            }
        }
    }
}
