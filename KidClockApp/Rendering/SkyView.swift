import SwiftUI

/// Simple RGB triple so colours can be interpolated without UIKit.
struct RGB: Equatable {
    var r: Double, g: Double, b: Double

    init(hex: UInt32) {
        r = Double((hex >> 16) & 0xFF) / 255
        g = Double((hex >> 8) & 0xFF) / 255
        b = Double(hex & 0xFF) / 255
    }

    init(r: Double, g: Double, b: Double) { self.r = r; self.g = g; self.b = b }

    func mixed(with other: RGB, _ t: Double) -> RGB {
        let k = clamp01(t)
        return RGB(r: r + (other.r - r) * k, g: g + (other.g - g) * k, b: b + (other.b - b) * k)
    }

    var color: Color { Color(red: r, green: g, blue: b) }

    static let nightAmber = RGB(hex: 0x663300)
    static let nightBlue = RGB(hex: 0x0D2B45)
    static let warmupGold = RGB(hex: 0xCC6A00)
    static let sunGold = RGB(hex: 0xFFB800)
}

/// Draws one frame of the sleep trainer on pure #000000.
/// Only thin strokes are lit, so on OLED almost every pixel stays off.
struct SkyView: View {
    let state: NightState
    let nightColor: NightColor
    let strokeOpacity: Double
    let starsEnabled: Bool
    let starCount: Int
    let burnInOffset: CGSize

    /// Thin on a phone, and in proportion on a tablet so the moon doesn't turn into a hairline.
    static func lineWidth(for size: CGSize) -> CGFloat { max(1.75, min(size.width, size.height) * 0.0045) }

    var strokeColor: Color { Self.strokeColor(for: state, night: nightColor) }

    /// Night colour → golden-orange during the warm-up → sunshine gold as the morph completes.
    static func strokeColor(for state: NightState, night: NightColor) -> Color {
        let base: RGB = night == .amber ? .nightAmber : .nightBlue
        return base.mixed(with: .warmupGold, state.warmth).mixed(with: .sunGold, state.morph).color
    }

    /// Software dimming applies through the night; the sun brightens to full strength.
    var opacity: Double {
        let night = max(0.01, min(1, strokeOpacity))
        return night + (1 - night) * state.morph
    }

    var body: some View {
        let morph = CGFloat(state.morph)
        GeometryReader { geo in
            let width = Self.lineWidth(for: geo.size)
            let style = StrokeStyle(lineWidth: width, lineCap: .round, lineJoin: .round)
            ZStack {
                Color.black
                Group {
                    if starsEnabled {
                        CountdownStars(total: starCount, lit: state.litStars(of: starCount))
                            .stroke(strokeColor, style: StrokeStyle(lineWidth: width * 0.72, lineCap: .round))
                    }
                    // The sun fills in softly as it wakes, so it reads from across the room.
                    if morph > 0 {
                        MoonSunBody(t: morph).fill(strokeColor.opacity(0.22 * state.morph))
                    }
                    MoonSunBody(t: morph).stroke(strokeColor, style: style)
                    MoonSunFace(t: morph).stroke(strokeColor, style: style)
                }
                .opacity(opacity)
                .offset(burnInOffset)
            }
        }
        .drawingGroup(opaque: true)
        .accessibilityElement()
        .accessibilityLabel(accessibilityText)
    }

    private var accessibilityText: String {
        switch state.stage {
        case .deepNight: return "Sleeping moon. Stay in bed."
        case .warmup: return "The moon is getting warmer. Morning is coming soon."
        case .okToWake: return "Smiling sun. OK to wake."
        }
    }
}

struct SkyView_Previews: PreviewProvider {
    static var previews: some View {
        VStack(spacing: 0) {
            SkyView(state: NightState(stage: .deepNight, starsRemaining: 0.6, warmth: 0, morph: 0),
                    nightColor: .amber, strokeOpacity: 1, starsEnabled: true, starCount: 8, burnInOffset: .zero)
            SkyView(state: NightState(stage: .warmup, starsRemaining: 0, warmth: 1, morph: 0.5),
                    nightColor: .amber, strokeOpacity: 1, starsEnabled: true, starCount: 8, burnInOffset: .zero)
            SkyView(state: NightState(stage: .okToWake, starsRemaining: 0, warmth: 1, morph: 1),
                    nightColor: .amber, strokeOpacity: 1, starsEnabled: true, starCount: 8, burnInOffset: .zero)
        }
    }
}
