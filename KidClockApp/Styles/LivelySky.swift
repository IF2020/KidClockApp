import SwiftUI

// Scenery for the lively screens, used only while the device is charging. On battery none of this
// is drawn. The rule for the child is the same on both: no sun before wake time.

/// The sky's colours. The parent's "Night colour" is respected: warm plum by default, blue if chosen.
enum LivelyPalette {
    static func top(_ night: NightColor) -> UInt32 { night == .amber ? 0x0C0612 : 0x060C22 }
    static func bottom(_ night: NightColor) -> UInt32 { night == .amber ? 0x34182A : 0x1D2854 }
    static func cloud(_ night: NightColor) -> UInt32 { night == .amber ? 0x5A3346 : 0x34407A }
    static func star(_ night: NightColor) -> UInt32 { night == .amber ? 0xFFE3B8 : 0xD6DEFF }
    static func ink(_ night: NightColor) -> UInt32 { night == .amber ? 0xC98A45 : 0x7FA3D8 }
    /// Morning sky for the two looks that keep a black morning on battery.
    static let dayTop: UInt32 = 0x4C6FB0
    static let dayBottom: UInt32 = 0xF7B267
}

private func fillSky(_ ctx: GraphicsContext, _ size: CGSize, top: UInt32, bottom: UInt32) {
    ctx.fill(Path(CGRect(x: -8, y: -8, width: size.width + 16, height: size.height + 16)),
             with: .linearGradient(Gradient(colors: [hexColor(top), hexColor(bottom)]),
                                   startPoint: .zero, endPoint: CGPoint(x: 0, y: size.height)))
}

/// Soft light around the moon, the sun or a lamp.
func fillHalo(_ ctx: GraphicsContext, center c: CGPoint, r: CGFloat, color: Color, strength: Double) {
    ctx.fill(circlePath(c, r), with: .radialGradient(Gradient(colors: [color.opacity(strength), color.opacity(0)]),
                                                     center: c, startRadius: r * 0.2, endRadius: r))
}

/// Three clouds drifting right. Each is a single path, so its puffs don't show through each other.
func drawClouds(_ ctx: GraphicsContext, size: CGSize, time t: Double, color: Color) {
    let u = min(size.width, size.height)
    let clouds: [(y: CGFloat, s: CGFloat, period: Double, offset: Double)] =
        [(0.15, 0.085, 260, 0.1), (0.07, 0.06, 340, 0.55), (0.23, 0.07, 420, 0.8)]
    for cloud in clouds {
        let s = u * cloud.s
        let across = CGFloat(Ambient.loop(t, period: cloud.period, offset: cloud.offset))
        let c = CGPoint(x: across * (size.width + 4 * s) - 2 * s, y: size.height * cloud.y)
        var p = Path()
        p.addEllipse(in: CGRect(x: c.x - 1.45 * s, y: c.y - 0.35 * s, width: 1.1 * s, height: 1.1 * s))
        p.addEllipse(in: CGRect(x: c.x - 0.9 * s, y: c.y - 0.95 * s, width: 1.5 * s, height: 1.5 * s))
        p.addEllipse(in: CGRect(x: c.x + 0.1 * s, y: c.y - 0.5 * s, width: 1.25 * s, height: 1.25 * s))
        p.addRect(CGRect(x: c.x - 0.9 * s, y: c.y, width: 1.6 * s, height: 0.75 * s))
        ctx.fill(p, with: .color(color))
    }
}

/// The backdrop: sky, twinkling stars, drifting clouds, a rare shooting star, and a warm horizon
/// before wake. The stars fade away with the countdown stars, so an emptier sky still means later.
func drawLivelySky(_ ctx: GraphicsContext, size: CGSize, input: SceneInput, time t: Double, brightMorning: Bool) {
    let w = size.width, h = size.height, u = min(w, h)
    let day = input.day
    if day < 1 {
        var night = ctx
        night.opacity = 1 - day
        fillSky(night, size, top: LivelyPalette.top(input.nightColor), bottom: LivelyPalette.bottom(input.nightColor))
        if input.state.warmth > 0 {
            var glow = night
            glow.opacity = (1 - day) * input.state.warmth * 0.8
            fillGlow(glow, width: w, top: h * 0.5, bottom: h + 8, color: hexColor(0x8A4315))
        }
        let left = input.starsEnabled ? min(1, input.state.starsRemaining * 4) : 0
        if left > 0 {
            let color = hexColor(LivelyPalette.star(input.nightColor))
            for star in Ambient.stars {
                let c = CGPoint(x: w * CGFloat(star.x), y: h * CGFloat(star.y))
                let strength = 0.55 * left * star.size * Ambient.twinkle(star, at: t)
                night.fill(circlePath(c, max(0.7, u * 0.0028 * CGFloat(star.size))), with: .color(color.opacity(strength)))
            }
            if let p = Ambient.shootingStar(at: t) {
                let head = CGPoint(x: w * CGFloat(0.2 + 0.5 * p), y: h * CGFloat(0.08 + 0.12 * p))
                let tail = CGPoint(x: head.x - w * 0.1, y: head.y - h * 0.024)
                var line = Path()
                line.move(to: tail)
                line.addLine(to: head)
                let faded = color.opacity(0.7 * left * sin(.pi * p))
                night.stroke(line, with: .linearGradient(Gradient(colors: [color.opacity(0), faded]), startPoint: tail, endPoint: head),
                             style: StrokeStyle(lineWidth: max(1.5, u * 0.004), lineCap: .round))
            }
        }
        drawClouds(night, size: size, time: t, color: hexColor(LivelyPalette.cloud(input.nightColor)).opacity(0.4))
    }
    if day > 0 && !brightMorning {
        var morning = ctx
        morning.opacity = day
        fillSky(morning, size, top: LivelyPalette.dayTop, bottom: LivelyPalette.dayBottom)
        drawClouds(morning, size: size, time: t, color: .white.opacity(0.55))
    }
}

/// Hills and fireflies along the bottom, for the looks whose battery version floats on black.
/// `top` is where the grass starts, as a fraction of the height.
func drawMeadow(_ ctx: GraphicsContext, size: CGSize, day: Double, top: CGFloat, time: Double) {
    let d: CGFloat = 1 - top
    let k: CGFloat = min(d, 0.14) // Gentle slopes, however tall the hill.
    let back = hillPath(size, left: top + 0.15 * k, [(0.25, top - 0.3 * k, 0.5, top + 0.1 * k), (0.78, top + 0.5 * k, 1, top)])
    let front = hillPath(size, left: top + 0.6 * d, [(0.55, top + 0.2 * d, 1, top + 0.5 * d)])
    ctx.fill(back, with: .color(mixColor(0x1C1730, 0x8DBF73, day)))
    ctx.fill(front, with: .color(mixColor(0x130F22, 0x5F9A55, day)))
    drawFireflies(ctx, size: size, time: time, strength: 1 - day)
}

/// A few fireflies wandering over the hills. They go to bed when the sun gets up.
func drawFireflies(_ ctx: GraphicsContext, size: CGSize, time t: Double, strength: Double) {
    guard strength > 0 else { return }
    let u = min(size.width, size.height)
    for i in 0..<6 {
        let k = Double(i)
        let light = max(0, sin(t * 0.6 + k * 1.7)) * strength
        if light <= 0 { continue }
        let fx: Double = 0.12 + 0.76 * Ambient.loop(k * 0.37, period: 1) + 0.03 * sin(t * 0.21 + k)
        let fy: Double = 0.72 + 0.16 * Ambient.loop(k * 0.61, period: 1) + 0.015 * sin(t * 0.33 + 2 * k)
        let c = CGPoint(x: size.width * CGFloat(fx), y: size.height * CGFloat(fy))
        fillHalo(ctx, center: c, r: u * 0.03, color: hexColor(0xFFD97A), strength: 0.5 * light)
        ctx.fill(circlePath(c, max(1, u * 0.004)), with: .color(hexColor(0xFFE9A8).opacity(light)))
    }
}

/// Little gold stars floating up on a happy morning.
func drawSparkles(_ ctx: GraphicsContext, size: CGSize, time t: Double, strength: Double) {
    guard strength > 0 else { return }
    let u = min(size.width, size.height)
    for i in 0..<8 {
        let p = Ambient.loop(t, period: 11, offset: Double(i) / 8)
        let fx: Double = 0.08 + 0.84 * Ambient.loop(Double(i) * 0.618, period: 1)
        let fy: Double = 1.02 - 1.04 * p
        let c = CGPoint(x: size.width * CGFloat(fx), y: size.height * CGFloat(fy))
        ctx.fill(starPath(c, u * 0.016), with: .color(hexColor(0xFFC94A).opacity(0.85 * strength * sin(.pi * p))))
    }
}

/// "z z" drifting up and fading, or holding still on battery.
func driftingZzz(_ ctx: GraphicsContext, at p: CGPoint, size: CGFloat, color: Color, time: Double?) {
    guard let time else { return zzz(ctx, at: p, size: size, color: color) }
    let k = Ambient.loop(time, period: 6)
    zzz(ctx, at: CGPoint(x: p.x + size * 0.3 * k, y: p.y + size * (0.3 - 0.7 * k)), size: size, color: color.opacity(sin(.pi * k)))
}

/// The Classic moon and sun as a glowing solid shape instead of a thin line.
func drawLivelyMoonSun(_ ctx: GraphicsContext, in rect: CGRect, input: SceneInput, time t: Double) {
    let day = input.day
    let c = CGPoint(x: rect.midX, y: rect.midY)
    let r = min(rect.width, rect.height) * 0.30
    let fill = RGB(hex: 0xD9AE5F).mixed(with: RGB(hex: 0xE8A040), input.state.warmth).mixed(with: RGB(hex: 0xFFC53D), day).color
    let breath = Ambient.breath(at: t)
    fillHalo(ctx, center: c, r: r * CGFloat(1.9 + 0.08 * breath), color: fill, strength: (0.28 + 0.03 * breath) * input.nightAlpha)
    var body = ctx
    // The sun rocks from side to side; the moon only bobs.
    body.translateBy(x: c.x, y: c.y + CGFloat(breath * (1 - day)) * r * 0.025)
    body.rotate(by: .radians(day * 0.1 * sin(t * 0.8)))
    body.translateBy(x: -c.x, y: -c.y)
    body.opacity = input.nightAlpha
    let morph = CGFloat(input.state.morph)
    body.fill(MoonSunBody(t: morph).path(in: rect), with: .color(fill))
    body.stroke(MoonSunFace(t: morph).path(in: rect), with: .color(hexColor(0x3B2415)),
                style: StrokeStyle(lineWidth: max(2, r * 0.03), lineCap: .round, lineJoin: .round))
}

/// Classic, while charging.
struct LivelyClassicScene: View {
    let input: SceneInput
    let time: Double

    var body: some View {
        Canvas { ctx, size in
            ctx.translateBy(x: input.burnIn.width, y: input.burnIn.height)
            drawLivelySky(ctx, size: size, input: input, time: time, brightMorning: false)
            drawMeadow(ctx, size: size, day: input.day, top: 0.86, time: time)
            let rect = CGRect(origin: .zero, size: size)
            let width = SkyView.lineWidth(for: size)
            ctx.stroke(CountdownStars(total: input.starCount, lit: input.litStars).path(in: rect),
                       with: .color(hexColor(0xFFD98A).opacity(input.nightAlpha)), style: StrokeStyle(lineWidth: width, lineCap: .round))
            drawLivelyMoonSun(ctx, in: rect, input: input, time: time)
            drawSparkles(ctx, size: size, time: time, strength: input.day)
        }
    }
}
