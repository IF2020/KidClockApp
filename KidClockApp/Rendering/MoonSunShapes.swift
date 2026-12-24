import SwiftUI

/// Geometry shared by the shapes: everything is expressed in units of `R`,
/// the moon's outer radius, around the centre of the drawing rect.
private struct Frame {
    let center: CGPoint
    let R: CGFloat

    init(_ rect: CGRect) {
        center = CGPoint(x: rect.midX, y: rect.midY)
        R = min(rect.width, rect.height) * 0.30
    }

    /// Converts unit coordinates (x right, y down) into points.
    func p(_ x: CGFloat, _ y: CGFloat) -> CGPoint {
        CGPoint(x: center.x + x * R, y: center.y + y * R)
    }
}

@inline(__always) private func lerp(_ a: CGFloat, _ b: CGFloat, _ t: CGFloat) -> CGFloat { a + (b - a) * t }

/// The outer contour that morphs from a sleeping crescent moon (t = 0) into a rayed sun (t = 1).
/// The morph is a point-by-point interpolation of vector paths that share the same samples:
/// first half, the crescent "waxes" into a full round moon (the inner arc swings out to close
/// the circle); second half, the circle grows sunshine rays.
struct MoonSunBody: Shape {
    var t: CGFloat
    private static let samples = contour(720)

    var animatableData: CGFloat {
        get { t }
        set { t = newValue }
    }

    // Crescent: outer circle (radius 1, centre 0) minus inner circle (radius 0.85, centre +0.5),
    // then shifted right by 0.24 so the crescent sits visually centred.
    static let moonShift: CGFloat = 0.24
    private static let innerR: CGFloat = 0.85
    private static let innerD: CGFloat = 0.5
    private static let ix: CGFloat = (1 - innerR * innerR + innerD * innerD) / (2 * innerD)
    private static let iy: CGFloat = sqrt(max(0, 1 - ix * ix))
    private static let outerStart: CGFloat = atan2(iy, ix)               // ≈ 58°
    private static let innerStart: CGFloat = atan2(iy, ix - innerD)      // ≈ 88°

    /// One sample of the contour: where it sits on the crescent, the full moon and the sun.
    struct Sample {
        let moon: CGPoint, circle: CGPoint, sun: CGPoint

        init(moon: CGPoint, angle: CGFloat) {
            self.moon = moon
            circle = MoonSunBody.circlePoint(angle)
            sun = MoonSunBody.sunPoint(angle)
        }
    }

    static func contour(_ n: Int) -> [Sample] {
        // Split samples proportionally to arc length.
        let outerSweep = 2 * CGFloat.pi - 2 * outerStart
        let innerSweep = 2 * CGFloat.pi - 2 * innerStart
        let nOuter = max(2, Int((CGFloat(n) * outerSweep / (outerSweep + innerSweep * innerR)).rounded()))
        let nInner = max(2, n - nOuter)

        var out: [Sample] = []
        out.reserveCapacity(nOuter + nInner)
        // Outer arc, counter-clockwise (maths orientation) from the top tip, round the left, to the bottom tip.
        for i in 0..<nOuter {
            let a = outerStart + outerSweep * CGFloat(i) / CGFloat(nOuter)
            out.append(Sample(moon: CGPoint(x: cos(a) + moonShift, y: -sin(a)), angle: a))
        }
        // Inner arc back from the bottom tip to the top tip. On the full moon these samples
        // become the missing right-hand part of the circle.
        for i in 0..<nInner {
            let a = (2 * CGFloat.pi - innerStart) - innerSweep * CGFloat(i) / CGFloat(nInner)
            let fullAngle = (2 * CGFloat.pi - outerStart) + 2 * outerStart * CGFloat(i) / CGFloat(nInner)
            out.append(Sample(moon: CGPoint(x: innerD + innerR * cos(a) + moonShift, y: -innerR * sin(a)), angle: fullAngle))
        }
        return out
    }

    static func circlePoint(_ angle: CGFloat) -> CGPoint {
        CGPoint(x: 0.8 * cos(angle), y: -0.8 * sin(angle))
    }

    static func sunPoint(_ angle: CGFloat) -> CGPoint {
        let core: CGFloat = 0.62
        let rayLength: CGFloat = 0.36
        let rays: CGFloat = 10
        let spike = pow((1 + cos(rays * (angle - CGFloat.pi / 2))) / 2, 8)
        let r = core + rayLength * spike
        return CGPoint(x: r * cos(angle), y: -r * sin(angle))
    }

    func path(in rect: CGRect) -> Path {
        let f = Frame(rect)
        let k = min(1, max(0, t))
        let wax = smoothstep(min(1, k * 2))          // crescent → full moon
        let shine = smoothstep(max(0, k * 2 - 1))    // full moon → sun
        var path = Path()
        for (i, s) in Self.samples.enumerated() {
            let x = lerp(lerp(s.moon.x, s.circle.x, wax), s.sun.x, shine)
            let y = lerp(lerp(s.moon.y, s.circle.y, wax), s.sun.y, shine)
            let pt = f.p(x, y)
            if i == 0 { path.move(to: pt) } else { path.addLine(to: pt) }
        }
        path.closeSubpath()
        return path
    }
}

@inline(__always) private func smoothstep(_ x: CGFloat) -> CGFloat { x * x * (3 - 2 * x) }

/// The face: closed sleeping eyes and a tiny smile on the moon, opening into happy eyes
/// and a wide smile on the sun.
struct MoonSunFace: Shape {
    var t: CGFloat

    var animatableData: CGFloat {
        get { t }
        set { t = newValue }
    }

    private struct Curve { var a: CGPoint; var c: CGPoint; var b: CGPoint }

    private static func eye(cx: CGFloat, cy: CGFloat, width: CGFloat, bend: CGFloat) -> Curve {
        Curve(a: CGPoint(x: cx - width / 2, y: cy), c: CGPoint(x: cx, y: cy + bend), b: CGPoint(x: cx + width / 2, y: cy))
    }

    private static func mix(_ a: Curve, _ b: Curve, _ t: CGFloat) -> Curve {
        func m(_ p: CGPoint, _ q: CGPoint) -> CGPoint { CGPoint(x: lerp(p.x, q.x, t), y: lerp(p.y, q.y, t)) }
        return Curve(a: m(a.a, b.a), c: m(a.c, b.c), b: m(a.b, b.b))
    }

    func path(in rect: CGRect) -> Path {
        let f = Frame(rect)
        let k = min(1, max(0, t))
        // Moon face sits in the thick part of the crescent (around x = -0.45).
        // Sleeping eyes curve downward like eyelashes; happy sun eyes curve upward.
        let moonEye = Self.eye(cx: -0.50, cy: -0.16, width: 0.13, bend: 0.045)
        let moonEye2 = Self.eye(cx: -0.50, cy: -0.16, width: 0.0, bend: 0.0)
        let moonMouth = Curve(a: CGPoint(x: -0.60, y: 0.16), c: CGPoint(x: -0.49, y: 0.28), b: CGPoint(x: -0.38, y: 0.16))

        let sunEyeL = Self.eye(cx: -0.20, cy: -0.10, width: 0.15, bend: -0.09)
        let sunEyeR = Self.eye(cx: 0.20, cy: -0.10, width: 0.15, bend: -0.09)
        let sunMouth = Curve(a: CGPoint(x: -0.24, y: 0.14), c: CGPoint(x: 0, y: 0.40), b: CGPoint(x: 0.24, y: 0.14))

        var path = Path()
        for curve in [Self.mix(moonEye, sunEyeL, k), Self.mix(moonEye2, sunEyeR, k), Self.mix(moonMouth, sunMouth, k)] {
            // Skip the second eye until it has grown enough to be drawn.
            if abs(curve.b.x - curve.a.x) < 0.005 { continue }
            path.move(to: f.p(curve.a.x, curve.a.y))
            path.addQuadCurve(to: f.p(curve.b.x, curve.b.y), control: f.p(curve.c.x, curve.c.y))
        }
        return path
    }
}

/// Countdown stars in a ring around the moon. Stars go out one by one, clockwise from the top.
struct CountdownStars: Shape {
    var total: Int
    var lit: Int

    func path(in rect: CGRect) -> Path {
        let f = Frame(rect)
        var path = Path()
        guard total > 0, lit > 0 else { return path }
        let ring: CGFloat = 1.45
        let size: CGFloat = 0.07
        for i in 0..<min(lit, total) {
            // Spread stars over the ring; the last stars left are the ones nearest the top.
            let index = total - 1 - i
            let a = -CGFloat.pi / 2 + 2 * CGFloat.pi * CGFloat(index) / CGFloat(total)
            let c = CGPoint(x: ring * cos(a), y: ring * sin(a))
            // A small four-point sparkle drawn as two crossing strokes plus a tiny diamond.
            path.move(to: f.p(c.x, c.y - size))
            path.addLine(to: f.p(c.x, c.y + size))
            path.move(to: f.p(c.x - size, c.y))
            path.addLine(to: f.p(c.x + size, c.y))
        }
        return path
    }
}
