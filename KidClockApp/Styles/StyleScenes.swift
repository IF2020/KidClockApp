import SwiftUI

/// Everything a style's child screen draws from, for one frame.
struct SceneInput {
    var state: NightState
    /// 0 when the session started, 1 at wake.
    var progress: Double
    var now: Date
    var wake: Date
    var warmupStart: Date
    var nightColor: NightColor
    /// The parent's moon-brightness setting (0.01...1).
    var dim: Double
    var starsEnabled: Bool
    var starCount: Int
    var burnIn: CGSize

    /// Brightness of the night artwork: the parent's setting through the night, full at wake.
    var nightAlpha: Double {
        let n = max(0.01, min(1, dim))
        return n + (1 - n) * state.morph
    }

    /// 0 at night, 1 once the sun is fully up.
    var day: Double { state.morph }
    var ink: Color { SkyView.strokeColor(for: state, night: nightColor) }
    var litStars: Int { starsEnabled ? state.litStars(of: starCount) : 0 }
}

/// Picks the child-facing artwork for the chosen look.
struct StyledSkyView: View {
    let style: DesignStyle
    let input: SceneInput

    var body: some View {
        Group {
            switch style {
            case .classic:
                SkyView(state: input.state, nightColor: input.nightColor, strokeOpacity: input.dim,
                        starsEnabled: input.starsEnabled, starCount: input.starCount, burnInOffset: input.burnIn)
            case .storybook: StorybookScene(input: input)
            case .dial: DialScene(input: input)
            case .sky: SkyJourneyScene(input: input)
            case .buddy: BuddyScene(input: input)
            case .clock: ClockScene(input: input)
            }
        }
        .drawingGroup(opaque: true)
        .ignoresSafeArea()
        .accessibilityElement()
        .accessibilityLabel(text)
    }

    private var text: String {
        switch input.state.stage {
        case .deepNight: return "Night time. Stay in bed."
        case .warmup: return "Morning is coming soon. Stay in bed quietly."
        case .okToWake: return "The sun is up. OK to wake."
        }
    }
}

// MARK: - Drawing helpers

func hexColor(_ v: UInt32) -> Color { RGB(hex: v).color }
func mixColor(_ a: UInt32, _ b: UInt32, _ t: Double) -> Color { RGB(hex: a).mixed(with: RGB(hex: b), t).color }

func circlePath(_ c: CGPoint, _ r: CGFloat) -> Path {
    Path(ellipseIn: CGRect(x: c.x - r, y: c.y - r, width: r * 2, height: r * 2))
}

/// A point at `angle` radians clockwise from 12 o'clock.
func polar(_ c: CGPoint, _ angle: Double, _ r: CGFloat) -> CGPoint {
    CGPoint(x: c.x + r * CGFloat(sin(angle)), y: c.y - r * CGFloat(cos(angle)))
}

/// A filled crescent moon, lit on the left.
func fillCrescent(_ ctx: GraphicsContext, center c: CGPoint, r: CGFloat, color: Color) {
    ctx.drawLayer { layer in
        layer.fill(circlePath(c, r), with: .color(color))
        layer.blendMode = .destinationOut
        layer.fill(circlePath(CGPoint(x: c.x + r * 0.48, y: c.y - r * 0.12), r * 0.82), with: .color(.black))
    }
}

/// Two eyes and a mouth: happy arcs when awake, closed sleepy ones otherwise.
func drawFace(_ ctx: GraphicsContext, center c: CGPoint, r: CGFloat, awake: Bool, color: Color) {
    let style = StrokeStyle(lineWidth: max(2, r * 0.08), lineCap: .round)
    var eyes = Path()
    for side in [-1.0, 1.0] {
        let ex = c.x + CGFloat(side) * r * 0.32
        let ey = c.y - r * 0.12
        eyes.move(to: CGPoint(x: ex - r * 0.13, y: ey))
        eyes.addQuadCurve(to: CGPoint(x: ex + r * 0.13, y: ey),
                          control: CGPoint(x: ex, y: ey + (awake ? -r * 0.18 : r * 0.18)))
    }
    ctx.stroke(eyes, with: .color(color), style: style)
    var mouth = Path()
    if awake {
        mouth.move(to: CGPoint(x: c.x - r * 0.3, y: c.y + r * 0.22))
        mouth.addQuadCurve(to: CGPoint(x: c.x + r * 0.3, y: c.y + r * 0.22), control: CGPoint(x: c.x, y: c.y + r * 0.62))
    } else {
        mouth.move(to: CGPoint(x: c.x - r * 0.1, y: c.y + r * 0.3))
        mouth.addQuadCurve(to: CGPoint(x: c.x + r * 0.1, y: c.y + r * 0.3), control: CGPoint(x: c.x, y: c.y + r * 0.42))
    }
    ctx.stroke(mouth, with: .color(color), style: style)
}

/// A round sun with a face and eight rays.
func drawSun(_ ctx: GraphicsContext, center c: CGPoint, r: CGFloat, fill: Color, ray: Color, line: Color, rays: Bool = true) {
    if rays {
        var p = Path()
        for i in 0..<8 {
            let a = Double(i) * .pi / 4
            p.move(to: polar(c, a, r * 1.28))
            p.addLine(to: polar(c, a, r * 1.62))
        }
        ctx.stroke(p, with: .color(ray), style: StrokeStyle(lineWidth: r * 0.12, lineCap: .round))
    }
    ctx.fill(circlePath(c, r), with: .color(fill))
    ctx.stroke(circlePath(c, r), with: .color(line), lineWidth: max(2, r * 0.04))
    drawFace(ctx, center: c, r: r, awake: true, color: line)
}

/// A point on a quadratic Bézier curve.
func bezierPoint(_ p0: CGPoint, _ c: CGPoint, _ p2: CGPoint, _ t: CGFloat) -> CGPoint {
    let mt: CGFloat = 1 - t
    let a: CGFloat = mt * mt, b: CGFloat = 2 * mt * t, d: CGFloat = t * t
    let x: CGFloat = a * p0.x + b * c.x + d * p2.x
    let y: CGFloat = a * p0.y + b * c.y + d * p2.y
    return CGPoint(x: x, y: y)
}

/// A five-point star (stickers, rewards).
func starPath(_ c: CGPoint, _ r: CGFloat) -> Path {
    var p = Path()
    for i in 0..<10 {
        let rr = i % 2 == 0 ? r : r * 0.45
        let pt = polar(c, Double(i) * .pi / 5, rr)
        if i == 0 { p.move(to: pt) } else { p.addLine(to: pt) }
    }
    p.closeSubpath()
    return p
}

/// Countdown stars: small dots spread over the sky that go out through the night.
func drawNightStars(_ ctx: GraphicsContext, size: CGSize, lit: Int, color: Color) {
    let spots: [(CGFloat, CGFloat)] = [(0.14, 0.10), (0.84, 0.09), (0.70, 0.20), (0.24, 0.24), (0.90, 0.33), (0.08, 0.40),
                                       (0.50, 0.06), (0.36, 0.14), (0.60, 0.13), (0.94, 0.18), (0.18, 0.50), (0.82, 0.48)]
    let r = max(1.5, min(size.width, size.height) * 0.006)
    for (i, s) in spots.prefix(lit).enumerated() {
        let c = CGPoint(x: size.width * s.0, y: size.height * s.1)
        ctx.fill(circlePath(c, i % 3 == 0 ? r * 1.4 : r), with: .color(color))
    }
}

func zzz(_ ctx: GraphicsContext, at p: CGPoint, size: CGFloat, color: Color) {
    ctx.draw(Text("z").font(.system(size: size, weight: .bold, design: .rounded)).foregroundColor(color), at: p)
    ctx.draw(Text("z").font(.system(size: size * 0.75, weight: .bold, design: .rounded)).foregroundColor(color),
             at: CGPoint(x: p.x + size * 0.8, y: p.y - size * 0.9))
}

// MARK: - 1 Storybook

/// A picture-book scene: a sleeping moon in a nightcap over a little house; at wake the sky turns
/// to morning and a smiling sun comes up over the hill.
struct StorybookScene: View {
    let input: SceneInput

    var body: some View {
        Canvas { ctx, size in
            let w = size.width, h = size.height, u = min(w, h)
            let day = input.day, a = input.nightAlpha
            ctx.fill(Path(CGRect(origin: .zero, size: size)), with: .color(.black))
            ctx.translateBy(x: input.burnIn.width, y: input.burnIn.height)

            if day > 0 {
                var sky = ctx
                sky.opacity = day
                sky.fill(Path(CGRect(x: -8, y: -8, width: w + 16, height: h + 16)), with: .color(hexColor(0xFFE3A3)))
            }
            // Warm-up: a faint glow behind the hills.
            if input.state.warmth > 0 && day < 1 {
                var glow = ctx
                glow.opacity = input.state.warmth * 0.55 * a * (1 - day)
                glow.fill(Path(CGRect(x: 0, y: h * 0.62, width: w, height: h * 0.2)), with: .color(hexColor(0x3A1E05)))
            }

            if day < 1 {
                var night = ctx
                night.opacity = (1 - day) * a
                drawNightStars(night, size: size, lit: input.litStars, color: hexColor(0x8A6A2A))
                let mc = CGPoint(x: w * 0.5 + u * 0.03, y: h * 0.36)
                let r = u * 0.2
                fillCrescent(night, center: mc, r: r, color: hexColor(0xF2C55C))
                let faceInk = hexColor(0x2B2540)
                var face = Path()
                face.move(to: CGPoint(x: mc.x - r * 0.72, y: mc.y - r * 0.12))
                face.addQuadCurve(to: CGPoint(x: mc.x - r * 0.48, y: mc.y - r * 0.12), control: CGPoint(x: mc.x - r * 0.6, y: mc.y))
                face.move(to: CGPoint(x: mc.x - r * 0.74, y: mc.y + r * 0.3))
                face.addQuadCurve(to: CGPoint(x: mc.x - r * 0.46, y: mc.y + r * 0.3), control: CGPoint(x: mc.x - r * 0.6, y: mc.y + r * 0.46))
                night.stroke(face, with: .color(faceInk), style: StrokeStyle(lineWidth: max(2, r * 0.06), lineCap: .round))
                // Nightcap with a pompom.
                var cap = Path()
                cap.move(to: polar(mc, -0.95, r))
                cap.addLine(to: polar(mc, 0.22, r * 0.98))
                cap.addLine(to: CGPoint(x: mc.x + r * 0.6, y: mc.y - r * 1.5))
                cap.closeSubpath()
                night.fill(cap, with: .color(hexColor(0x5B6BB5)))
                night.fill(circlePath(CGPoint(x: mc.x + r * 0.6, y: mc.y - r * 1.5), r * 0.11), with: .color(hexColor(0xE6E3F0)))
                zzz(night, at: CGPoint(x: mc.x + r * 0.95, y: mc.y - r * 0.15), size: u * 0.07, color: hexColor(0x8A6A2A))
            }

            // The sun climbs over the hill as the morph runs.
            if day > 0 {
                var sun = ctx
                sun.opacity = day
                drawSun(sun, center: CGPoint(x: w * 0.5, y: h * 0.34 + CGFloat(1 - day) * u * 0.3), r: u * 0.16,
                        fill: hexColor(0xFFB938), ray: hexColor(0xE8931F), line: hexColor(0x2B2540))
            }

            // Hills and the little house, night colours turning to day colours.
            var back = Path()
            back.move(to: CGPoint(x: 0, y: h * 0.80))
            back.addQuadCurve(to: CGPoint(x: w * 0.53, y: h * 0.78), control: CGPoint(x: w * 0.28, y: h * 0.70))
            back.addQuadCurve(to: CGPoint(x: w, y: h * 0.76), control: CGPoint(x: w * 0.78, y: h * 0.84))
            back.addLine(to: CGPoint(x: w, y: h + 8)); back.addLine(to: CGPoint(x: 0, y: h + 8)); back.closeSubpath()
            ctx.fill(back, with: .color(mixColor(0x0C0F1E, 0x7DB36A, day)))

            let hw = u * 0.2, hx = w * 0.36, hb = h * 0.785
            let wall = Path(CGRect(x: hx - hw / 2, y: hb - hw * 0.8, width: hw, height: hw * 0.8))
            var roof = Path()
            roof.move(to: CGPoint(x: hx - hw * 0.62, y: hb - hw * 0.78))
            roof.addLine(to: CGPoint(x: hx, y: hb - hw * 1.38))
            roof.addLine(to: CGPoint(x: hx + hw * 0.62, y: hb - hw * 0.78))
            roof.closeSubpath()
            ctx.fill(wall, with: .color(mixColor(0x121629, 0xF7EBD6, day)))
            ctx.fill(roof, with: .color(mixColor(0x101326, 0xD9694A, day)))
            let win = Path(CGRect(x: hx - hw * 0.15, y: hb - hw * 0.55, width: hw * 0.3, height: hw * 0.26))
            let nightWindow = RGB(hex: 0x2A1E08).mixed(with: RGB(hex: 0xFFC24A), input.state.warmth * 0.7 * a)
            ctx.fill(win, with: .color(nightWindow.mixed(with: RGB(hex: 0xFFD36B), day).color))
            if day > 0 {
                var outline = ctx
                outline.opacity = day
                let ink = hexColor(0x2B2540)
                outline.stroke(wall, with: .color(ink), lineWidth: 2)
                outline.stroke(roof, with: .color(ink), lineWidth: 2)
                outline.stroke(win, with: .color(ink), lineWidth: 2)
                var bird = Path()
                let bx = w * 0.72, by = h * 0.62
                bird.move(to: CGPoint(x: bx, y: by))
                bird.addQuadCurve(to: CGPoint(x: bx + u * 0.04, y: by), control: CGPoint(x: bx + u * 0.02, y: by - u * 0.03))
                bird.addQuadCurve(to: CGPoint(x: bx + u * 0.08, y: by), control: CGPoint(x: bx + u * 0.06, y: by - u * 0.03))
                outline.stroke(bird, with: .color(ink), style: StrokeStyle(lineWidth: 3, lineCap: .round))
            }

            var front = Path()
            front.move(to: CGPoint(x: 0, y: h * 0.90))
            front.addQuadCurve(to: CGPoint(x: w, y: h * 0.88), control: CGPoint(x: w * 0.4, y: h * 0.82))
            front.addLine(to: CGPoint(x: w, y: h + 8)); front.addLine(to: CGPoint(x: 0, y: h + 8)); front.closeSubpath()
            ctx.fill(front, with: .color(mixColor(0x080A14, 0x5E9A50, day)))
        }
    }
}

// MARK: - 2 The Dial

/// A ring that fills clockwise through the night. When it reaches the little sun at the top,
/// the moon in the middle turns into the sun.
struct DialScene: View {
    let input: SceneInput

    var body: some View {
        Canvas { ctx, size in
            let w = size.width, h = size.height, u = min(w, h)
            let a = input.nightAlpha
            ctx.fill(Path(CGRect(origin: .zero, size: size)), with: .color(.black))
            ctx.translateBy(x: input.burnIn.width, y: input.burnIn.height)
            let c = CGPoint(x: w / 2, y: h / 2)
            let R = u * 0.40
            let lw = max(4, u * 0.022) * (1 + CGFloat(input.day) * 0.6)
            let ink = input.ink

            ctx.stroke(circlePath(c, R), with: .color(ink.opacity(0.2 * a)), lineWidth: lw)
            let p = input.progress
            if p > 0 {
                var arc = Path()
                arc.addArc(center: c, radius: R, startAngle: .degrees(-90), endAngle: .degrees(-90 + 360 * p), clockwise: false)
                ctx.stroke(arc, with: .color(ink.opacity(a)), style: StrokeStyle(lineWidth: lw, lineCap: .round))
            }
            if p < 1 {
                ctx.fill(circlePath(polar(c, p * 2 * .pi, R), lw * 0.9), with: .color(ink.opacity(a)))
            }
            // The little sun the ring is heading for.
            let top = polar(c, 0, R)
            let sr = lw * 1.5
            ctx.fill(circlePath(top, sr * 1.6), with: .color(.black))
            var rays = Path()
            for i in 0..<8 {
                let ang = Double(i) * .pi / 4
                rays.move(to: polar(top, ang, sr * 1.15))
                rays.addLine(to: polar(top, ang, sr * 1.5))
            }
            ctx.stroke(rays, with: .color(ink.opacity(a)), style: StrokeStyle(lineWidth: max(1.5, lw * 0.25), lineCap: .round))
            ctx.stroke(circlePath(top, sr * 0.8), with: .color(ink.opacity(a)), lineWidth: max(1.5, lw * 0.3))

            // Moon → sun in the middle, reusing the Classic morph.
            let side = u * 0.62
            let rect = CGRect(x: c.x - side / 2, y: c.y - side / 2, width: side, height: side)
            let t = CGFloat(input.state.morph)
            let line = StrokeStyle(lineWidth: max(2, u * 0.006), lineCap: .round, lineJoin: .round)
            if input.day > 0 {
                ctx.fill(MoonSunBody(t: t).path(in: rect), with: .color(ink.opacity(0.22 * input.day)))
            }
            ctx.stroke(MoonSunBody(t: t).path(in: rect), with: .color(ink.opacity(a)), style: line)
            ctx.stroke(MoonSunFace(t: t).path(in: rect), with: .color(ink.opacity(a)), style: line)
        }
    }
}

// MARK: - 3 Sky Journey

/// The moon travels along an arc over the hills through the night; at wake the sun rises behind them.
struct SkyJourneyScene: View {
    let input: SceneInput

    var body: some View {
        Canvas { ctx, size in
            let w = size.width, h = size.height, u = min(w, h)
            let day = input.day, a = input.nightAlpha, warmth = input.state.warmth
            ctx.fill(Path(CGRect(origin: .zero, size: size)), with: .color(.black))
            ctx.translateBy(x: input.burnIn.width, y: input.burnIn.height)

            if day > 0 {
                var sky = ctx
                sky.opacity = day
                sky.fill(Path(CGRect(x: -8, y: -8, width: w + 16, height: h + 16)), with: .color(hexColor(0xFCE7C1)))
                sky.fill(Path(CGRect(x: -8, y: h * 0.48, width: w + 16, height: h * 0.22)), with: .color(hexColor(0xFBD79A)))
            }
            if warmth > 0 && day < 1 {
                var glow = ctx
                glow.opacity = warmth * 0.6 * a * (1 - day)
                glow.fill(Path(CGRect(x: 0, y: h * 0.52, width: w, height: h * 0.18)), with: .color(hexColor(0x4A2606)))
            }

            if day < 1 {
                var night = ctx
                night.opacity = (1 - day) * a
                drawNightStars(night, size: size, lit: input.litStars, color: hexColor(0x6A5A3A))
                let p0 = CGPoint(x: w * 0.08, y: h * 0.62), ctl = CGPoint(x: w * 0.5, y: -h * 0.18), p2 = CGPoint(x: w * 0.92, y: h * 0.62)
                var path = Path()
                path.move(to: p0)
                path.addQuadCurve(to: p2, control: ctl)
                night.stroke(path, with: .color(input.ink.opacity(0.45)), style: StrokeStyle(lineWidth: 2, lineCap: .round, dash: [1, 10]))
                // Where the moon is: how far through the night we are (it reaches the far hill as the warm-up starts).
                let t: CGFloat = CGFloat(clamp01(1 - input.state.starsRemaining))
                var moon = bezierPoint(p0, ctl, p2, t)
                let sink: CGFloat = CGFloat(warmth) * u * 0.12
                moon.y += sink
                fillCrescent(night, center: moon, r: u * 0.075, color: hexColor(0xF2C55C))
            }

            if warmth > 0 {
                var sun = ctx
                sun.opacity = max(day, warmth * 0.35 * a)
                let rise: CGFloat = CGFloat(day) * h * 0.32
                let sunCenter = CGPoint(x: w * 0.5, y: h * 0.74 - rise)
                let rayColor: Color = hexColor(0xF6A623).opacity(day)
                drawSun(sun, center: sunCenter, r: u * 0.15,
                        fill: hexColor(0xF6A623), ray: rayColor, line: hexColor(0x5B3304), rays: day > 0.2)
            }

            var back = Path()
            back.move(to: CGPoint(x: 0, y: h * 0.70))
            back.addQuadCurve(to: CGPoint(x: w * 0.45, y: h * 0.68), control: CGPoint(x: w * 0.2, y: h * 0.62))
            back.addQuadCurve(to: CGPoint(x: w, y: h * 0.67), control: CGPoint(x: w * 0.75, y: h * 0.74))
            back.addLine(to: CGPoint(x: w, y: h + 8)); back.addLine(to: CGPoint(x: 0, y: h + 8)); back.closeSubpath()
            ctx.fill(back, with: .color(mixColor(0x0A0C14, 0x8DBF73, day)))
            var front = Path()
            front.move(to: CGPoint(x: 0, y: h * 0.80))
            front.addQuadCurve(to: CGPoint(x: w, y: h * 0.78), control: CGPoint(x: w * 0.55, y: h * 0.70))
            front.addLine(to: CGPoint(x: w, y: h + 8)); front.addLine(to: CGPoint(x: 0, y: h + 8)); front.closeSubpath()
            ctx.fill(front, with: .color(mixColor(0x06070C, 0x5F9A55, day)))
        }
    }
}

// MARK: - 5 Sleepy Buddy

/// Draws Pip, the round sleepy buddy, centred on `c` with body radius `s`.
func drawPip(_ ctx: GraphicsContext, center c: CGPoint, s: CGFloat, body: Color, line: Color, awake: Bool) {
    ctx.fill(circlePath(CGPoint(x: c.x - s * 0.58, y: c.y - s * 0.75), s * 0.26), with: .color(body))
    ctx.fill(circlePath(CGPoint(x: c.x + s * 0.58, y: c.y - s * 0.75), s * 0.26), with: .color(body))
    ctx.fill(Path(ellipseIn: CGRect(x: c.x - s, y: c.y - s * 0.88, width: s * 2, height: s * 1.76)), with: .color(body))
    drawFace(ctx, center: CGPoint(x: c.x, y: c.y + s * 0.05), r: s * 0.7, awake: awake, color: line)
}

/// Pip sleeps under a blanket all night and jumps up with a sticker in the morning.
struct BuddyScene: View {
    let input: SceneInput

    var body: some View {
        Canvas { ctx, size in
            let w = size.width, h = size.height, u = min(w, h)
            let day = input.day, a = input.nightAlpha
            ctx.fill(Path(CGRect(origin: .zero, size: size)), with: .color(.black))
            ctx.translateBy(x: input.burnIn.width, y: input.burnIn.height)
            if day > 0 {
                var bg = ctx
                bg.opacity = day
                bg.fill(Path(CGRect(x: -8, y: -8, width: w + 16, height: h + 16)), with: .color(hexColor(0xCDEFE3)))
            }

            let c = CGPoint(x: w / 2, y: h * 0.54)
            let s = u * 0.24
            // A sun peeks in at the top during the warm-up and is fully up at wake.
            let warmth = input.state.warmth
            if warmth > 0 {
                var sun = ctx
                sun.opacity = max(day, warmth * 0.4 * a)
                sun.fill(circlePath(CGPoint(x: w / 2, y: h * 0.17), u * (0.04 + 0.06 * CGFloat(warmth))), with: .color(hexColor(0xFFC94A)))
            }

            if day < 1 {
                var night = ctx
                night.opacity = (1 - day) * a
                drawNightStars(night, size: size, lit: input.litStars, color: hexColor(0x5A4C9A))
                zzz(night, at: CGPoint(x: c.x + s * 1.05, y: c.y - s * 1.2), size: u * 0.08, color: hexColor(0x6A5CB0))
            }
            if day > 0 {
                var arms = ctx
                arms.opacity = day
                var p = Path()
                p.move(to: CGPoint(x: c.x - s * 0.9, y: c.y + s * 0.05)); p.addLine(to: CGPoint(x: c.x - s * 1.35, y: c.y - s * 0.7))
                p.move(to: CGPoint(x: c.x + s * 0.9, y: c.y + s * 0.05)); p.addLine(to: CGPoint(x: c.x + s * 1.35, y: c.y - s * 0.7))
                arms.stroke(p, with: .color(hexColor(0x8FDCC0)), style: StrokeStyle(lineWidth: s * 0.28, lineCap: .round))
            }
            // Pre-dimmed colours rather than opacity, so the ears don't show through the body.
            let black = RGB(hex: 0x000000)
            let bodyRGB = RGB(hex: 0x1F3A33).mixed(with: RGB(hex: 0x8FDCC0), day)
            drawPip(ctx, center: c, s: s, body: black.mixed(with: bodyRGB, a).color,
                    line: black.mixed(with: RGB(hex: 0x2A1E5C), a).color, awake: day > 0.5)
            if day < 1 {
                var blanket = ctx
                blanket.opacity = (1 - day) * a
                var p = Path()
                p.move(to: CGPoint(x: c.x - s * 1.25, y: c.y + s * 0.55))
                p.addQuadCurve(to: CGPoint(x: c.x + s * 1.25, y: c.y + s * 0.55), control: CGPoint(x: c.x, y: c.y + s * 1.1))
                blanket.stroke(p, with: .color(hexColor(0x3A2D78)), style: StrokeStyle(lineWidth: s * 0.35, lineCap: .round))
            }
            if day > 0 {
                var sticker = ctx
                sticker.opacity = day
                let sc = CGPoint(x: w / 2, y: h * 0.82)
                sticker.fill(starPath(sc, u * 0.08), with: .color(hexColor(0xFFC94A)))
                sticker.stroke(starPath(sc, u * 0.08), with: .color(hexColor(0x2A1E5C)), style: StrokeStyle(lineWidth: 3, lineJoin: .round))
            }
        }
    }
}

// MARK: - 7 Learn the Clock

/// A real clock face with a sun at wake-up time and an orange "almost" band.
struct ClockScene: View {
    let input: SceneInput

    var body: some View {
        Canvas { ctx, size in
            let w = size.width, h = size.height, u = min(w, h)
            let day = input.day, a = input.nightAlpha
            ctx.fill(Path(CGRect(origin: .zero, size: size)), with: .color(.black))
            ctx.translateBy(x: input.burnIn.width, y: input.burnIn.height)
            if day > 0 {
                var bg = ctx
                bg.opacity = day
                bg.fill(Path(CGRect(x: -8, y: -8, width: w + 16, height: h + 16)), with: .color(hexColor(0xFFF6DA)))
            }
            if day < 1 {
                var night = ctx
                night.opacity = (1 - day) * a
                drawClock(night, size: size, ink: input.ink, sunFill: input.ink, u: u)
            }
            if day > 0 {
                var morning = ctx
                morning.opacity = day
                drawClock(morning, size: size, ink: hexColor(0x1F3B5A), sunFill: hexColor(0xFFB21E), u: u)
            }
        }
    }

    private func minutes(_ d: Date) -> Int {
        let c = Calendar.current.dateComponents([.hour, .minute], from: d)
        return (c.hour ?? 0) * 60 + (c.minute ?? 0)
    }

    private func drawClock(_ ctx: GraphicsContext, size: CGSize, ink: Color, sunFill: Color, u: CGFloat) {
        let c = CGPoint(x: size.width / 2, y: size.height / 2)
        let R = u * 0.38
        ctx.stroke(circlePath(c, R), with: .color(ink.opacity(0.5)), lineWidth: max(2, u * 0.01))
        // The "almost" window from the start of the warm-up to wake.
        let a0 = ClockMath.clock12Angle(minutes: minutes(input.warmupStart))
        var a1 = ClockMath.clock12Angle(minutes: minutes(input.wake))
        if a1 < a0 { a1 += 360 }
        var band = Path()
        band.addArc(center: c, radius: R * 0.9, startAngle: .degrees(a0 - 90), endAngle: .degrees(a1 - 90), clockwise: false)
        ctx.stroke(band, with: .color(hexColor(0xF3A04A).opacity(0.75)), style: StrokeStyle(lineWidth: u * 0.03, lineCap: .round))
        for i in 1...12 {
            let p = polar(c, Double(i) * .pi / 6, R * 0.74)
            ctx.draw(Text("\(i)").font(.system(size: u * 0.068, weight: .semibold, design: .rounded)).foregroundColor(ink), at: p)
        }
        // The sun sticker where the little hand points at wake-up.
        let wakeAngle = ClockMath.clock12Angle(minutes: minutes(input.wake)) * .pi / 180
        let sp = polar(c, wakeAngle, R)
        ctx.fill(circlePath(sp, u * 0.05), with: .color(sunFill))
        ctx.stroke(circlePath(sp, u * 0.05), with: .color(ink), lineWidth: 2)
        // Hands.
        let nowMin = minutes(input.now)
        let hourA = ClockMath.clock12Angle(minutes: nowMin) * .pi / 180
        let minA = Double(nowMin % 60) / 60 * 2 * .pi
        var hand = Path()
        hand.move(to: c); hand.addLine(to: polar(c, hourA, R * 0.5))
        ctx.stroke(hand, with: .color(ink), style: StrokeStyle(lineWidth: u * 0.03, lineCap: .round))
        var minute = Path()
        minute.move(to: c); minute.addLine(to: polar(c, minA, R * 0.78))
        ctx.stroke(minute, with: .color(ink), style: StrokeStyle(lineWidth: u * 0.014, lineCap: .round))
        ctx.fill(circlePath(c, u * 0.022), with: .color(ink))
    }
}
