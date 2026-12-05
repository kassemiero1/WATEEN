import SwiftUI
import WateenCore

// MARK: - Whoop-style building blocks (redesign approved 2-5 Dec 2026)
//
// Thin solid rings with a bold number, tracked capital labels, charcoal
// gradient cards and dashboard rows (today's value over your 30-day normal).

/// A thin ring with a value inside. `progress == nil` draws only the track.
/// `band` draws a lighter arc (e.g. today's strain target range) under the
/// value arc, and `tick` a small white mark (the target itself).
struct WDial<Center: View>: View {
    let progress: Double?
    let color: Color
    // Measured on WHOOP Home (IMG_6380/6525): 88 pt rings, 6 pt stroke.
    var size: CGFloat = 88
    var lineWidth: CGFloat = 6
    var band: ClosedRange<Double>? = nil
    var tick: Double? = nil
    @ViewBuilder var center: Center
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var shown: Double = 0

    var body: some View {
        ZStack {
            Circle().stroke(Palette.track, lineWidth: lineWidth)
            if let band {
                Circle()
                    .trim(from: max(0, band.lowerBound), to: min(1, band.upperBound))
                    .stroke(Palette.textPrimary.opacity(0.22), style: StrokeStyle(lineWidth: lineWidth, lineCap: .butt))
                    .rotationEffect(.degrees(-90))
            }
            if let progress {
                Circle()
                    .trim(from: 0, to: max(0.006, min(shown, 1)))
                    .stroke(color, style: StrokeStyle(lineWidth: lineWidth, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .onAppear {
                        if reduceMotion { shown = progress } else {
                            withAnimation(.spring(response: 1.0, dampingFraction: 0.9).delay(0.1)) { shown = progress }
                        }
                    }
                    .onChange(of: progress) { _, new in shown = new }
            }
            if let tick {
                Capsule().fill(Palette.textPrimary)
                    .frame(width: 2.5, height: lineWidth + 2)
                    .offset(y: -size / 2 + lineWidth / 2)
                    .rotationEffect(.degrees(360 * min(max(tick, 0), 1)))
            }
            center
        }
        .frame(width: size, height: size)
        // Rings fill clockwise like a clock face in both languages.
        .environment(\.layoutDirection, .leftToRight)
    }
}

/// Number inside a dial: "80%" with a smaller percent sign.
struct DialNumber: View {
    let value: String?
    var unit: String? = nil
    var size: CGFloat = 25

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 1) {
            Text((value ?? "—").displayDigits)
                // WHOOP's numerals are a condensed face (cap ≈ 18 pt in an 88 pt ring).
                .font(.system(size: size, weight: .bold).width(.condensed))
                .monospacedDigit()
            if let unit, value != nil {
                Text(unit).font(.system(size: size * 0.55, weight: .semibold).width(.condensed))
            }
        }
        .foregroundStyle(value == nil ? Palette.textTertiary : Palette.textPrimary)
        .lineLimit(1)
        .minimumScaleFactor(0.6)
        .environment(\.layoutDirection, .leftToRight)
    }
}

/// A charcoal gradient card: 12 pt corners, 16 pt padding (measured, IMG_6380/6535).
struct WCard<Content: View>: View {
    var padding: CGFloat = 16
    @ViewBuilder var content: Content
    var body: some View {
        content
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(WCardFill(), in: RoundedRectangle(cornerRadius: Radius.card, style: .continuous))
    }
}

/// "STRESS MONITOR  >" card header.
struct WCardHeader: View {
    let title: String
    var chevron = true
    var trailing: AnyView? = nil
    var body: some View {
        HStack(spacing: 6) {
            Text(tr(title)).trackedCaps(12)
            Spacer(minLength: 4)
            if let trailing { trailing }
            if chevron {
                Image(systemName: "chevron.forward").font(.system(size: 12, weight: .medium)).foregroundStyle(.wText2)
            }
        }
    }
}

/// Big section title on Home: "My day", "My dashboard".
struct WSectionTitle<Trailing: View>: View {
    let title: String
    @ViewBuilder var trailing: Trailing
    var body: some View {
        HStack(alignment: .center) {
            Text(tr(title)).font(.system(size: 20, weight: .semibold))   // "My Day" ≈ 20 pt (IMG_6525).foregroundStyle(.wText)
                .accessibilityAddTraits(.isHeader)
            Spacer()
            trailing
        }
        .padding(.top, 10)
    }
}

/// Neutral well button: "ADD ACTIVITY", "EDIT ALARM".
struct WellButtonStyle: ButtonStyle {
    var filled = false
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            // Measured on WHOOP (IMG_6380): 40 pt tall, radius 6, fill #3F4143,
            // ≈ 10.5 pt semibold tracked caps.
            .font(.system(size: AppLanguage.isArabic ? 12 : 10.5, weight: .semibold))
            .tracking(AppLanguage.isArabic ? 0 : 0.9)
            .textCase(.uppercase)
            .foregroundStyle(filled ? Palette.onInk : Palette.textPrimary)
            .frame(maxWidth: .infinity, minHeight: 40)
            .padding(.horizontal, 12)
            .background(filled ? AnyShapeStyle(Palette.ink) : AnyShapeStyle(Palette.well),
                        in: RoundedRectangle(cornerRadius: 6, style: .continuous))
            .contentShape(Rectangle().inset(by: -2))
            .modifier(PressSquash(isPressed: configuration.isPressed))
    }
}

extension ButtonStyle where Self == WellButtonStyle {
    static var wWell: WellButtonStyle { .init() }
    static var wSolid: WellButtonStyle { .init(filled: true) }
}

/// Up or down arrow against your normal. Green when the change is good.
struct TrendArrow: View {
    enum Dir { case up, down, flat }
    let dir: Dir
    let good: Bool?
    var body: some View {
        Group {
            switch dir {
            case .up: Image(systemName: "arrowtriangle.up.fill")
            case .down: Image(systemName: "arrowtriangle.down.fill")
            case .flat: Image(systemName: "circle.fill").font(.system(size: 5))
            }
        }
        .font(.system(size: 9))
        .foregroundStyle(dir == .flat || good == nil ? Palette.textTertiary : (good! ? Palette.recoveryHigh : Palette.heartRate))
        .accessibilityHidden(true)
    }
}

/// The streak flame, drawn (not an emoji).
struct FlameShape: Shape {
    func path(in r: CGRect) -> Path {
        let w = r.width, h = r.height
        func p(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: r.minX + x * w, y: r.minY + y * h) }
        var path = Path()
        path.move(to: p(0.5, 0.02))
        path.addCurve(to: p(0.86, 0.6), control1: p(0.56, 0.2), control2: p(0.86, 0.33))
        path.addCurve(to: p(0.5, 1), control1: p(0.86, 0.84), control2: p(0.7, 1))
        path.addCurve(to: p(0.14, 0.6), control1: p(0.3, 1), control2: p(0.14, 0.84))
        path.addCurve(to: p(0.3, 0.32), control1: p(0.14, 0.46), control2: p(0.22, 0.38))
        path.addCurve(to: p(0.42, 0.48), control1: p(0.3, 0.42), control2: p(0.36, 0.48))
        path.addCurve(to: p(0.5, 0.02), control1: p(0.42, 0.3), control2: p(0.38, 0.15))
        path.closeSubpath()
        return path
    }
}

struct Flame: View {
    var size: CGFloat = 18
    var lit = true
    var body: some View {
        ZStack {
            FlameShape().fill(LinearGradient(colors: lit ? [Color(hex: 0xFFD45A), Color(hex: 0xFF7A1A)] : [Color(hex: 0xB9BEC3), Color(hex: 0x6B7076)],
                                             startPoint: .top, endPoint: .bottom))
            FlameShape().fill(Color.white.opacity(0.35)).scaleEffect(0.42, anchor: .bottom)
        }
        .frame(width: size * 0.8, height: size)
        .accessibilityHidden(true)
    }
}

extension View {
    /// Whoop's page ground behind a whole screen.
    func whoopPage() -> some View { background { PageBackground() } }
}

/// Opens the Coach sheet from anywhere (Home's ask bar, insight cards).
struct OpenCoachAction {
    var run: () -> Void = {}
    func callAsFunction() { run() }
}

private struct OpenCoachKey: EnvironmentKey { static let defaultValue = OpenCoachAction() }

extension EnvironmentValues {
    var openCoach: OpenCoachAction {
        get { self[OpenCoachKey.self] }
        set { self[OpenCoachKey.self] = newValue }
    }
}
