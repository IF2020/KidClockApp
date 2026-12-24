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
    /// Seconds since the session started, for the lively screens shown while charging. Nil on battery.
    var time: Double?

    /// Brightness of the night artwork: the parent's setting through the night, full at wake.
    var nightAlpha: Double {
        let n = max(0.01, min(1, dim))
        return n + (1 - n) * state.morph
    }

    /// 0 at night, 1 once the sun is fully up.
    var day: Double { state.morph }
    var ink: Color {
        guard time != nil else { return SkyView.strokeColor(for: state, night: nightColor) }
        return RGB(hex: LivelyPalette.ink(nightColor)).mixed(with: RGB(hex: 0xF0A040), state.warmth)
            .mixed(with: RGB(hex: 0xFFE08A), day).color
    }
    /// -1...1 with the sleeping breath, 0 on battery.
    var breath: Double { time.map { Ambient.breath(at: $0) } ?? 0 }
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
                if let time = input.time {
                    LivelyClassicScene(input: input, time: time)
                } else {
                    SkyView(state: input.state, nightColor: input.nightColor, strokeOpacity: input.dim,
                            starsEnabled: input.starsEnabled, starCount: input.starCount, burnInOffset: input.burnIn)
                }
            case .storybook: StorybookScene(input: input)
            case .dial: DialScene(input: input)
            case .sky: SkyJourneyScene(input: input)
            case .buddy: BuddyScene(input: input)
            case .clock: ClockScene(input: input)
            }
        }
        .drawingGroup(opaque: true)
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

/// Horizon light: transparent at `top`, full colour at `bottom`.
func fillGlow(_ ctx: GraphicsContext, width: CGFloat, top: CGFloat, bottom: CGFloat, color: Color) {
    ctx.fill(Path(CGRect(x: -8, y: top, width: width + 16, height: bottom - top)),
             with: .linearGradient(Gradient(colors: [color.opacity(0), color]),
                                   startPoint: CGPoint(x: 0, y: top), endPoint: CGPoint(x: 0, y: bottom)))
}

/// A tiny sun icon (disc and eight rays) that fits inside radius `r`.
func fillSunGlyph(_ ctx: GraphicsContext, center c: CGPoint, r: CGFloat, color: Color) {
    ctx.fill(circlePath(c, r * 0.5), with: .color(color))
    var rays = Path()
    for i in 0..<8 {
        let a = Double(i) * .pi / 4
        rays.move(to: polar(c, a, r * 0.76))
        rays.addLine(to: polar(c, a, r))
    }
    ctx.stroke(rays, with: .color(color), style: StrokeStyle(lineWidth: r * 0.2, lineCap: .round))
}

/// The Storybook moon: a sleeping crescent in a floppy nightcap. Drawn as one layer, so when the
/// context is dimmed the moon doesn't show through the cap.
func drawNightcapMoon(_ ctx: GraphicsContext, center c: CGPoint, r: CGFloat) {
    func q(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: c.x + x * r, y: c.y + y * r) }
    ctx.drawLayer { layer in
        fillCrescent(layer, center: c, r: r, color: hexColor(0xF2C55C))
        var face = Path()
        face.move(to: q(-0.72, -0.12))
        face.addQuadCurve(to: q(-0.48, -0.12), control: q(-0.6, 0))
        face.move(to: q(-0.74, 0.3))
        face.addQuadCurve(to: q(-0.46, 0.3), control: q(-0.6, 0.46))
        layer.stroke(face, with: .color(hexColor(0x2B2540)), style: StrokeStyle(lineWidth: max(1.5, r * 0.06), lineCap: .round))
        var cap = Path()
        cap.move(to: q(-0.86, -0.56))
        cap.addCurve(to: q(0.52, -1.5), control1: q(-0.78, -1.25), control2: q(-0.1, -1.72))
        cap.addCurve(to: q(1.0, -0.78), control1: q(0.86, -1.38), control2: q(1.02, -1.1))
        cap.addCurve(to: q(0.3, -0.98), control1: q(0.84, -1.08), control2: q(0.62, -1.16))
        cap.addQuadCurve(to: q(-0.86, -0.56), control: q(-0.35, -1.1))
        cap.closeSubpath()
        layer.fill(cap, with: .color(hexColor(0x5B6BB5)))
        var brim = Path()
        brim.move(to: q(-0.84, -0.6))
        brim.addQuadCurve(to: q(0.26, -1.0), control: q(-0.4, -1.1))
        layer.stroke(brim, with: .color(hexColor(0xE6E3F0)), style: StrokeStyle(lineWidth: r * 0.17, lineCap: .round))
        layer.fill(circlePath(q(1.0, -0.7), r * 0.13), with: .color(hexColor(0xE6E3F0)))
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

/// A round sun with a face and eight rays, turned by `spin` radians.
func drawSun(_ ctx: GraphicsContext, center c: CGPoint, r: CGFloat, fill: Color, ray: Color, line: Color, rays: Bool = true, spin: Double = 0) {
    if rays {
        var p = Path()
        for i in 0..<8 {
            let a = Double(i) * .pi / 4 + spin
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

/// A hill filling the screen below its top edge, in fractions of the screen: the height at the left,
/// then each curve's control point and end. Runs past the edges, to cover the burn-in shift.
func hillPath(_ size: CGSize, left: CGFloat, _ curves: [(cx: CGFloat, cy: CGFloat, x: CGFloat, y: CGFloat)]) -> Path {
    let w = size.width, h = size.height
    var p = Path()
    p.move(to: CGPoint(x: -8, y: h + 8))
    p.addLine(to: CGPoint(x: -8, y: h * left))
    p.addLine(to: CGPoint(x: 0, y: h * left))
    for q in curves {
        p.addQuadCurve(to: CGPoint(x: w * q.x, y: h * q.y), control: CGPoint(x: w * q.cx, y: h * q.cy))
    }
    p.addLine(to: CGPoint(x: w + 8, y: h * (curves.last?.y ?? left)))
    p.addLine(to: CGPoint(x: w + 8, y: h + 8))
    p.closeSubpath()
    return p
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
            if let time = input.time { drawLivelySky(ctx, size: size, input: input, time: time, brightMorning: true) }

            if day > 0 {
                var sky = ctx
                sky.opacity = day
                sky.fill(Path(CGRect(x: -8, y: -8, width: w + 16, height: h + 16)), with: .color(hexColor(0xFFE3A3)))
                if let time = input.time { drawClouds(sky, size: size, time: time, color: .white.opacity(0.8)) }
            }
            // Warm-up: a faint glow behind the hills.
            if input.state.warmth > 0 && day < 1 {
                var glow = ctx
                glow.opacity = input.state.warmth * a * (1 - day)
                fillGlow(glow, width: w, top: h * 0.46, bottom: h * 0.82, color: hexColor(0x3A1E05))
            }

            if day < 1 {
                var night = ctx
                night.opacity = (1 - day) * a
                drawNightStars(night, size: size, lit: input.litStars, color: hexColor(0x8A6A2A))
                let mc = CGPoint(x: w * 0.5 + u * 0.03, y: h * 0.36 + CGFloat(input.breath) * u * 0.008)
                let r = u * 0.2
                if input.time != nil {
                    fillHalo(night, center: mc, r: r * 2.1, color: hexColor(0xF2C55C), strength: 0.3 + 0.03 * input.breath)
                }
                drawNightcapMoon(night, center: mc, r: r)
                driftingZzz(night, at: CGPoint(x: mc.x + r * 0.95, y: mc.y), size: u * 0.07,
                            color: hexColor(input.time == nil ? 0x8A6A2A : 0xD9B56A), time: input.time)
            }

            // The sun climbs over the hill as the morph runs.
            if day > 0 {
                var sun = ctx
                sun.opacity = day
                let sc = CGPoint(x: w * 0.5, y: h * 0.34 + CGFloat(1 - day) * u * 0.3)
                if input.time != nil { fillHalo(sun, center: sc, r: u * 0.42, color: hexColor(0xFFC23D), strength: 0.6) }
                drawSun(sun, center: sc, r: u * 0.16, fill: hexColor(0xFFB938), ray: hexColor(0xE8931F),
                        line: hexColor(0x2B2540), spin: (input.time ?? 0) * 0.12)
            }

            // Hills and the little house, night colours turning to day colours.
            let back = hillPath(size, left: 0.80, [(0.28, 0.70, 0.53, 0.78), (0.78, 0.84, 1, 0.76)])
            ctx.fill(back, with: .color(mixColor(input.time == nil ? 0x0C0F1E : 0x1C1730, 0x7DB36A, day)))

            let hw = u * 0.2, hx = w * 0.36, hb = h * 0.785
            let wall = Path(CGRect(x: hx - hw / 2, y: hb - hw * 0.8, width: hw, height: hw * 0.8))
            var roof = Path()
            roof.move(to: CGPoint(x: hx - hw * 0.62, y: hb - hw * 0.78))
            roof.addLine(to: CGPoint(x: hx, y: hb - hw * 1.38))
            roof.addLine(to: CGPoint(x: hx + hw * 0.62, y: hb - hw * 0.78))
            roof.closeSubpath()
            ctx.fill(wall, with: .color(mixColor(input.time == nil ? 0x121629 : 0x3A2E4C, 0xF7EBD6, day)))
            ctx.fill(roof, with: .color(mixColor(input.time == nil ? 0x101326 : 0x52293A, 0xD9694A, day)))
            let win = Path(CGRect(x: hx - hw * 0.15, y: hb - hw * 0.55, width: hw * 0.3, height: hw * 0.26))
            // A night light: steady on battery, a candle's flicker while charging.
            let lamp = input.time.map { 0.6 + 0.06 * sin($0 * 2.3) + 0.04 * sin($0 * 5.1) } ?? input.state.warmth * 0.7 * a
            let nightWindow = RGB(hex: 0x2A1E08).mixed(with: RGB(hex: 0xFFC24A), lamp)
            if input.time != nil {
                fillHalo(ctx, center: CGPoint(x: hx, y: hb - hw * 0.42), r: hw * 0.8, color: hexColor(0xFFC24A), strength: 0.3 * lamp * (1 - day))
            }
            ctx.fill(win, with: .color(nightWindow.mixed(with: RGB(hex: 0xFFD36B), day).color))
            if day > 0 {
                var outline = ctx
                outline.opacity = day
                let ink = hexColor(0x2B2540)
                outline.stroke(wall, with: .color(ink), lineWidth: 2)
                outline.stroke(roof, with: .color(ink), lineWidth: 2)
                outline.stroke(win, with: .color(ink), lineWidth: 2)
                var bird = Path()
                // The bird crosses the sky while charging, and sits still on battery.
                let bx = input.time.map { w * CGFloat(Ambient.loop($0, period: 45, offset: 0.4) * 1.2 - 0.1) } ?? w * 0.72
                let by = h * 0.62 + CGFloat(input.time.map { sin($0 * 0.9) } ?? 0) * u * 0.012
                bird.move(to: CGPoint(x: bx, y: by))
                bird.addQuadCurve(to: CGPoint(x: bx + u * 0.04, y: by), control: CGPoint(x: bx + u * 0.02, y: by - u * 0.03))
                bird.addQuadCurve(to: CGPoint(x: bx + u * 0.08, y: by), control: CGPoint(x: bx + u * 0.06, y: by - u * 0.03))
                outline.stroke(bird, with: .color(ink), style: StrokeStyle(lineWidth: 3, lineCap: .round))
            }

            let front = hillPath(size, left: 0.90, [(0.4, 0.82, 1, 0.88)])
            ctx.fill(front, with: .color(mixColor(input.time == nil ? 0x080A14 : 0x130F22, 0x5E9A50, day)))
            if let time = input.time { drawFireflies(ctx, size: size, time: time, strength: 1 - day) }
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
            if let time = input.time { drawLivelySky(ctx, size: size, input: input, time: time, brightMorning: false) }
            if let time = input.time { drawMeadow(ctx, size: size, day: input.day, top: 0.86, time: time) }

            // The ring leaves a gap at the top for the marker, so the sky shows through behind it.
            let sr = lw * 1.5
            let gap = Double(sr * 1.6 / R) * 180 / .pi
            func ring(to end: Double) -> Path {
                var arc = Path()
                arc.addArc(center: c, radius: R, startAngle: .degrees(-90 + gap), endAngle: .degrees(-90 + end), clockwise: false)
                return arc
            }
            ctx.stroke(ring(to: 360 - gap), with: .color(ink.opacity(0.2 * a)), lineWidth: lw)
            let p = input.progress
            let tip = 360 * p
            if tip > gap {
                let arc = ring(to: min(tip, 360 - gap))
                if input.time != nil {
                    ctx.stroke(arc, with: .color(ink.opacity(0.13 * a)), lineWidth: lw * 3.4)
                    ctx.stroke(arc, with: .color(ink.opacity(0.16 * a)), lineWidth: lw * 2.1)
                }
                ctx.stroke(arc, with: .color(ink.opacity(a)), lineWidth: lw)
            }
            if tip > gap && tip < 360 - gap {
                if input.time != nil {
                    fillHalo(ctx, center: polar(c, p * 2 * .pi, R), r: lw * CGFloat(4 + input.breath), color: ink, strength: 0.55 * a)
                }
                ctx.fill(circlePath(polar(c, p * 2 * .pi, R), lw * 0.9), with: .color(ink.opacity(a)))
            }
            // The marker the ring is heading for: a plain ring at night, with sun rays only after wake.
            let top = polar(c, 0, R)
            var rays = Path()
            for i in 0..<8 {
                let ang = Double(i) * .pi / 4
                rays.move(to: polar(top, ang, sr * 1.15))
                rays.addLine(to: polar(top, ang, sr * 1.5))
            }
            ctx.stroke(rays, with: .color(ink.opacity(input.day)), style: StrokeStyle(lineWidth: max(1.5, lw * 0.25), lineCap: .round))
            ctx.stroke(circlePath(top, sr * 0.8), with: .color(ink.opacity(a)), lineWidth: max(1.5, lw * 0.3))

            // Moon → sun in the middle, reusing the Classic morph.
            let side = u * 0.62
            let rect = CGRect(x: c.x - side / 2, y: c.y - side / 2, width: side, height: side)
            let t = CGFloat(input.state.morph)
            let line = StrokeStyle(lineWidth: max(2, u * 0.006), lineCap: .round, lineJoin: .round)
            if let time = input.time {
                drawLivelyMoonSun(ctx, in: rect, input: input, time: time)
                return
            }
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
            if let time = input.time { drawLivelySky(ctx, size: size, input: input, time: time, brightMorning: true) }

            if day > 0 {
                var sky = ctx
                sky.opacity = day
                sky.fill(Path(CGRect(x: -8, y: -8, width: w + 16, height: h + 16)), with: .color(hexColor(0xFCE7C1)))
                fillGlow(sky, width: w, top: h * 0.3, bottom: h * 0.74, color: hexColor(0xFBCB80))
                if let time = input.time { drawClouds(sky, size: size, time: time, color: .white.opacity(0.8)) }
            }
            if warmth > 0 && day < 1 {
                var glow = ctx
                glow.opacity = warmth * a * (1 - day)
                fillGlow(glow, width: w, top: h * 0.36, bottom: h * 0.74, color: hexColor(0x4A2606))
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
                // It rests on the far hill until wake, then sinks as the sun comes up.
                let sink: CGFloat = CGFloat(day) * u * 0.12
                moon.y += sink
                if input.time != nil {
                    moon.y += CGFloat(input.breath) * u * 0.004
                    fillHalo(night, center: moon, r: u * 0.2, color: hexColor(0xF2C55C), strength: 0.35 + 0.04 * input.breath)
                }
                fillCrescent(night, center: moon, r: u * 0.075, color: hexColor(0xF2C55C))
            }

            if day > 0 {
                var sun = ctx
                sun.opacity = day
                let rise: CGFloat = CGFloat(day) * h * 0.32
                let sunCenter = CGPoint(x: w * 0.5, y: h * 0.74 - rise)
                let rayColor: Color = hexColor(0xF6A623).opacity(day)
                if input.time != nil { fillHalo(sun, center: sunCenter, r: u * 0.4, color: hexColor(0xFFB53D), strength: 0.6) }
                drawSun(sun, center: sunCenter, r: u * 0.15, fill: hexColor(0xF6A623), ray: rayColor,
                        line: hexColor(0x5B3304), rays: day > 0.2, spin: (input.time ?? 0) * 0.12)
            }

            let back = hillPath(size, left: 0.70, [(0.2, 0.62, 0.45, 0.68), (0.75, 0.74, 1, 0.67)])
            ctx.fill(back, with: .color(mixColor(input.time == nil ? 0x0A0C14 : 0x1C1730, 0x8DBF73, day)))
            let front = hillPath(size, left: 0.80, [(0.55, 0.70, 1, 0.78)])
            ctx.fill(front, with: .color(mixColor(input.time == nil ? 0x06070C : 0x130F22, 0x5F9A55, day)))
            if let time = input.time { drawFireflies(ctx, size: size, time: time, strength: 1 - day) }
        }
    }
}

// MARK: - 5 Sleepy Buddy

/// Draws Pip, the round sleepy buddy, centred on `c` with body radius `s`.
func drawPip(_ ctx: GraphicsContext, center c: CGPoint, s: CGFloat, body: Color, innerEar: Color, line: Color, awake: Bool) {
    for side in [CGFloat(-1), 1] {
        ctx.fill(circlePath(CGPoint(x: c.x + side * s * 0.58, y: c.y - s * 0.75), s * 0.26), with: .color(body))
        ctx.fill(circlePath(CGPoint(x: c.x + side * s * 0.6, y: c.y - s * 0.78), s * 0.13), with: .color(innerEar))
    }
    ctx.fill(Path(ellipseIn: CGRect(x: c.x - s, y: c.y - s * 0.88, width: s * 2, height: s * 1.76)), with: .color(body))
    if awake {
        for side in [CGFloat(-1), 1] {
            let cheek = CGRect(x: c.x + side * s * 0.5 - s * 0.11, y: c.y + s * 0.085, width: s * 0.22, height: s * 0.15)
            ctx.fill(Path(ellipseIn: cheek), with: .color(hexColor(0xF4A9A0)))
        }
    }
    drawFace(ctx, center: CGPoint(x: c.x, y: c.y + s * 0.05), r: s * 0.7, awake: awake, color: line)
}

/// Pip's spotty blanket, tucked up to the chin.
private func drawBlanket(_ ctx: GraphicsContext, center c: CGPoint, s: CGFloat, fill: Color, trim: Color) {
    func q(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: c.x + x * s, y: c.y + y * s) }
    var p = Path()
    p.move(to: q(-1.3, 0.62))
    p.addQuadCurve(to: q(1.3, 0.62), control: q(0, 0.3))
    p.addCurve(to: q(1.36, 1.36), control1: q(1.42, 1.0), control2: q(1.46, 1.2))
    p.addQuadCurve(to: q(-1.36, 1.36), control: q(0, 1.56))
    p.addCurve(to: q(-1.3, 0.62), control1: q(-1.46, 1.2), control2: q(-1.42, 1.0))
    p.closeSubpath()
    ctx.fill(p, with: .color(fill))
    var hem = Path()
    hem.move(to: q(-1.26, 0.66))
    hem.addQuadCurve(to: q(1.26, 0.66), control: q(0, 0.34))
    ctx.stroke(hem, with: .color(trim), style: StrokeStyle(lineWidth: s * 0.2, lineCap: .round))
    let spots: [(CGFloat, CGFloat)] = [(-0.8, 1.02), (0, 0.92), (0.8, 1.02), (-0.4, 1.24), (0.4, 1.24)]
    for spot in spots { ctx.fill(circlePath(q(spot.0, spot.1), s * 0.055), with: .color(trim)) }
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
            if let time = input.time { drawLivelySky(ctx, size: size, input: input, time: time, brightMorning: true) }
            if day > 0 {
                var bg = ctx
                bg.opacity = day
                bg.fill(Path(CGRect(x: -8, y: -8, width: w + 16, height: h + 16)), with: .color(hexColor(0xCDEFE3)))
                if let time = input.time {
                    drawClouds(bg, size: size, time: time, color: .white.opacity(0.8))
                    drawSparkles(bg, size: size, time: time, strength: 1)
                }
            }

            // While charging, Pip breathes while asleep and bounces in the morning.
            let bounce = CGFloat(input.time.map { abs(sin($0 * 1.6)) } ?? 0) * u * 0.02 * CGFloat(day)
            let wave = CGFloat(input.time.map { sin($0 * 2.6) } ?? 0)
            let c = CGPoint(x: w / 2, y: h * 0.54 - bounce)
            let s = u * 0.24 * CGFloat(1 + 0.014 * input.breath * (1 - day))
            if let time = input.time { drawMeadow(ctx, size: size, day: day, top: 0.54 + 0.23 * u / h, time: time) }
            // A moon hangs above Pip all night; the sun takes its place at wake.
            let headroom = h * 0.54 - u * 0.2424
            let sunC = CGPoint(x: w / 2, y: headroom * 0.58)
            let sunR = min(u * 0.085, headroom * 0.2)
            if day > 0 {
                var sun = ctx
                sun.opacity = day
                if input.time != nil { fillHalo(sun, center: sunC, r: sunR * 2.6, color: hexColor(0xFFC94A), strength: 0.6) }
                sun.fill(circlePath(sunC, sunR), with: .color(hexColor(0xFFC94A)))
                var rays = Path()
                for i in 0..<8 {
                    let ang = Double(i) * .pi / 4 + (input.time ?? 0) * 0.12
                    rays.move(to: polar(sunC, ang, sunR * 1.3))
                    rays.addLine(to: polar(sunC, ang, sunR * 1.6))
                }
                sun.stroke(rays, with: .color(hexColor(0xFFC94A)), style: StrokeStyle(lineWidth: sunR * 0.14, lineCap: .round))
            }

            if day < 1 {
                var night = ctx
                night.opacity = (1 - day) * a
                drawNightStars(night, size: size, lit: input.litStars, color: hexColor(0x5A4C9A))
                if input.time != nil {
                    fillHalo(night, center: sunC, r: sunR * 2.6, color: hexColor(0xF2C55C), strength: 0.35 + 0.04 * input.breath)
                }
                fillCrescent(night, center: sunC, r: sunR, color: hexColor(0xF2C55C))
                driftingZzz(night, at: CGPoint(x: c.x + s * 1.05, y: c.y - s * 1.2), size: u * 0.08,
                            color: hexColor(input.time == nil ? 0x6A5CB0 : 0xB9A8F0), time: input.time)
            }
            if day > 0 {
                var arms = ctx
                arms.opacity = day
                var p = Path()
                p.move(to: CGPoint(x: c.x - s * 0.9, y: c.y + s * 0.05)); p.addLine(to: CGPoint(x: c.x - s * (1.35 + 0.12 * wave), y: c.y - s * 0.7))
                p.move(to: CGPoint(x: c.x + s * 0.9, y: c.y + s * 0.05)); p.addLine(to: CGPoint(x: c.x + s * (1.35 - 0.12 * wave), y: c.y - s * 0.7))
                arms.stroke(p, with: .color(hexColor(0x8FDCC0)), style: StrokeStyle(lineWidth: s * 0.28, lineCap: .round))
            }
            // Pre-dimmed colours rather than opacity, so the ears don't show through the body.
            let black = RGB(hex: 0x000000)
            let live = input.time != nil
            let bodyRGB = RGB(hex: live ? 0x4C8A78 : 0x1F3A33).mixed(with: RGB(hex: 0x8FDCC0), day)
            let earRGB = RGB(hex: live ? 0x5FA08C : 0x2B4A42).mixed(with: RGB(hex: 0x6CC4A6), day)
            drawPip(ctx, center: c, s: s, body: black.mixed(with: bodyRGB, a).color, innerEar: black.mixed(with: earRGB, a).color,
                    line: black.mixed(with: RGB(hex: 0x2A1E5C), a).color, awake: day > 0.5)
            if day < 1 {
                var blanket = ctx
                blanket.opacity = 1 - day
                drawBlanket(blanket, center: c, s: s, fill: black.mixed(with: RGB(hex: live ? 0x57409C : 0x211850), a).color,
                            trim: black.mixed(with: RGB(hex: live ? 0x8570CC : 0x3A2D78), a).color)
            }
            if day > 0 {
                var sticker = ctx
                sticker.opacity = day
                // Clear of Pip on a tablet held sideways too.
                let sc = CGPoint(x: w / 2, y: max(h * 0.82, c.y + s * 0.88 + u * 0.1))
                sticker.fill(starPath(sc, u * 0.08), with: .color(hexColor(0xFFC94A)))
                sticker.stroke(starPath(sc, u * 0.08), with: .color(hexColor(0x2A1E5C)), style: StrokeStyle(lineWidth: 3, lineJoin: .round))
            }
        }
    }
}

// MARK: - 7 Learn the Clock

/// A clock face: minute dots, numbers, an "almost" band on the rim (minutes of the day), a sun
/// sticker at `sunAt` and hands at `handsAt`. The hands stop short of the numbers so none is covered.
func drawClockFace(_ ctx: GraphicsContext, center c: CGPoint, r: CGFloat, ink: Color, sunFill: Color, band: Color,
                   bandFrom: Int, sunAt: Int, handsAt: Int, faceFill: Color? = nil) {
    let u = r / 0.38
    if let faceFill { ctx.fill(circlePath(c, r), with: .color(faceFill)) }
    ctx.stroke(circlePath(c, r), with: .color(ink.opacity(0.4)), lineWidth: max(2, u * 0.01))
    var dots = Path()
    for i in 0..<60 where i % 5 != 0 {
        dots.addPath(circlePath(polar(c, Double(i) / 60 * 2 * .pi, r * 0.91), max(0.6, u * 0.0035)))
    }
    ctx.fill(dots, with: .color(ink))
    let a0 = ClockMath.clock12Angle(minutes: bandFrom)
    var a1 = ClockMath.clock12Angle(minutes: sunAt)
    if a1 < a0 { a1 += 360 }
    var arc = Path()
    arc.addArc(center: c, radius: r, startAngle: .degrees(a0 - 90), endAngle: .degrees(a1 - 90), clockwise: false)
    ctx.stroke(arc, with: .color(band), style: StrokeStyle(lineWidth: u * 0.026, lineCap: .round))
    for i in 1...12 {
        ctx.draw(Text("\(i)").font(.system(size: u * 0.068, weight: .semibold, design: .rounded)).foregroundColor(ink),
                 at: polar(c, Double(i) * .pi / 6, r * 0.77))
    }
    let sticker = circlePath(polar(c, a1 * .pi / 180, r), u * 0.05)
    ctx.fill(sticker, with: .color(sunFill))
    ctx.stroke(sticker, with: .color(ink), lineWidth: 2)
    var hour = Path()
    hour.move(to: c)
    hour.addLine(to: polar(c, ClockMath.clock12Angle(minutes: handsAt) * .pi / 180, r * 0.4))
    ctx.stroke(hour, with: .color(ink), style: StrokeStyle(lineWidth: u * 0.03, lineCap: .round))
    var minute = Path()
    minute.move(to: c)
    minute.addLine(to: polar(c, Double(handsAt % 60) / 60 * 2 * .pi, r * 0.62))
    ctx.stroke(minute, with: .color(ink), style: StrokeStyle(lineWidth: u * 0.014, lineCap: .round))
    ctx.fill(circlePath(c, u * 0.022), with: .color(ink))
}

/// A real clock face with a sun at wake-up time and an orange "almost" band.
struct ClockScene: View {
    let input: SceneInput

    var body: some View {
        Canvas { ctx, size in
            let w = size.width, h = size.height, u = min(w, h)
            let day = input.day, a = input.nightAlpha
            ctx.fill(Path(CGRect(origin: .zero, size: size)), with: .color(.black))
            ctx.translateBy(x: input.burnIn.width, y: input.burnIn.height)
            if let time = input.time { drawLivelySky(ctx, size: size, input: input, time: time, brightMorning: true) }
            if day > 0 {
                var bg = ctx
                bg.opacity = day
                bg.fill(Path(CGRect(x: -8, y: -8, width: w + 16, height: h + 16)), with: .color(hexColor(0xFFF6DA)))
                if let time = input.time {
                    drawClouds(bg, size: size, time: time, color: .white)
                    drawSparkles(bg, size: size, time: time, strength: 0.8)
                }
            }
            if let time = input.time { drawMeadow(ctx, size: size, day: day, top: 0.86, time: time) }
            // Not every child can read a clock yet, so the moon and sun sit beside the face.
            let spot = skySpot(size)
            if day < 1 {
                var night = ctx
                night.opacity = (1 - day) * a
                if input.time != nil {
                    fillHalo(night, center: spot.center, r: spot.radius * 2.4, color: hexColor(0xF2C55C), strength: 0.35 + 0.04 * input.breath)
                    fillHalo(night, center: CGPoint(x: w / 2, y: h / 2), r: u * 0.5, color: input.ink, strength: 0.14)
                }
                fillCrescent(night, center: spot.center, r: spot.radius, color: input.time == nil ? input.ink : hexColor(0xF2C55C))
                drawClock(night, size: size, ink: input.ink, sunFill: input.ink, band: input.ink, u: u)
            }
            if day > 0 {
                var morning = ctx
                morning.opacity = day
                if input.time != nil {
                    fillHalo(morning, center: spot.center, r: spot.radius * 1.9, color: hexColor(0xFFC23D), strength: 0.6)
                }
                drawSun(morning, center: spot.center, r: spot.radius * 0.62, fill: hexColor(0xFFB21E),
                        ray: hexColor(0xF3A04A), line: hexColor(0x1F3B5A), spin: (input.time ?? 0) * 0.12)
                drawClock(morning, size: size, ink: hexColor(0x1F3B5A), sunFill: hexColor(0xFFB21E), band: hexColor(0xF3A04A), u: u)
            }
        }
    }

    /// Above the clock when the screen is tall, to its left when it is wide.
    private func skySpot(_ size: CGSize) -> (center: CGPoint, radius: CGFloat) {
        let u = min(size.width, size.height)
        let room = (max(size.width, size.height) / 2) - u * 0.43
        let radius = min(u * 0.11, room * 0.34)
        return size.height >= size.width
            ? (CGPoint(x: size.width / 2, y: room * 0.62), radius)
            : (CGPoint(x: room * 0.5, y: size.height / 2), radius)
    }

    private func minutes(_ d: Date) -> Int {
        let c = Calendar.current.dateComponents([.hour, .minute], from: d)
        return (c.hour ?? 0) * 60 + (c.minute ?? 0)
    }

    private func drawClock(_ ctx: GraphicsContext, size: CGSize, ink: Color, sunFill: Color, band: Color, u: CGFloat) {
        drawClockFace(ctx, center: CGPoint(x: size.width / 2, y: size.height / 2), r: u * 0.38, ink: ink, sunFill: sunFill,
                      band: band, bandFrom: minutes(input.warmupStart), sunAt: minutes(input.wake), handsAt: minutes(input.now))
    }
}
