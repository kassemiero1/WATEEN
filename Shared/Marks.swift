import SwiftUI

// Shapes drawn by both the app and its home-screen widgets.

/// The Wateen waw mark, drawn from the logo geometry (100-unit box).
struct WateenMark: Shape {
    func path(in rect: CGRect) -> Path {
        let s = min(rect.width, rect.height) / 100
        let ox = rect.midX - 50 * s, oy = rect.midY - 50 * s
        func p(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: ox + x * s, y: oy + y * s) }
        var path = Path()
        // One continuous stroke, the way و is handwritten: start where the head
        // meets the tail, circle the head anticlockwise (up, left, down, back),
        // then sweep down into the tail. Explicit cubics keep the direction fixed.
        path.move(to: p(71, 38))
        path.addCurve(to: p(57, 24), control1: p(71, 30.27), control2: p(64.73, 24))
        path.addCurve(to: p(43, 38), control1: p(49.27, 24), control2: p(43, 30.27))
        path.addCurve(to: p(57, 52), control1: p(43, 45.73), control2: p(49.27, 52))
        path.addCurve(to: p(71, 38), control1: p(64.73, 52), control2: p(71, 45.73))
        path.addCurve(to: p(29, 84), control1: p(71, 66), control2: p(55, 82))
        return path
    }
}

/// WHOOP's streak flame (Mazen's screenshot, 15 Dec 2026): tall and narrow, the tip at the
/// top, waves down both sides, widest near the round bottom.
struct FlameShape: Shape {
    func path(in r: CGRect) -> Path {
        let w = r.width, h = r.height
        func p(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: r.minX + x * w, y: r.minY + y * h) }
        var path = Path()
        path.move(to: p(0.48, 0))
        path.addCurve(to: p(0.66, 0.2), control1: p(0.52, 0.06), control2: p(0.6, 0.12))
        path.addCurve(to: p(0.71, 0.38), control1: p(0.72, 0.27), control2: p(0.74, 0.33))
        path.addCurve(to: p(1, 0.75), control1: p(0.86, 0.46), control2: p(1, 0.58))
        path.addCurve(to: p(0.5, 1), control1: p(1, 0.9), control2: p(0.78, 1))
        path.addCurve(to: p(0, 0.75), control1: p(0.22, 1), control2: p(0, 0.9))
        path.addCurve(to: p(0.22, 0.42), control1: p(0, 0.6), control2: p(0.1, 0.5))
        path.addCurve(to: p(0.32, 0.22), control1: p(0.28, 0.38), control2: p(0.26, 0.3))
        path.addCurve(to: p(0.48, 0), control1: p(0.38, 0.14), control2: p(0.44, 0.08))
        path.closeSubpath()
        return path
    }
}

/// The inner flame: a teardrop sitting on the bottom of the outer one.
struct InnerFlameShape: Shape {
    func path(in r: CGRect) -> Path {
        let w = r.width, h = r.height
        func p(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: r.minX + x * w, y: r.minY + y * h) }
        var path = Path()
        path.move(to: p(0.5, 0))
        path.addCurve(to: p(1, 0.72), control1: p(0.62, 0.22), control2: p(1, 0.42))
        path.addCurve(to: p(0.5, 1), control1: p(1, 0.9), control2: p(0.78, 1))
        path.addCurve(to: p(0, 0.72), control1: p(0.22, 1), control2: p(0, 0.9))
        path.addCurve(to: p(0.5, 0), control1: p(0, 0.42), control2: p(0.38, 0.22))
        path.closeSubpath()
        return path
    }
}
