import Foundation

/// The slow movement on the lively screens, shown while the device is charging. Everything is a pure
/// function of `t` (seconds since the session started), so both platforms move the same way and a
/// restart carries on in place. Kept slow and small: a child who wakes should drift off again.
enum Ambient {
    /// 15 frames a second is enough for movement this slow. The sunrise itself still runs at 30.
    static let frameInterval: TimeInterval = 1.0 / 15.0

    struct Star: Equatable {
        /// Position as a fraction of the screen.
        let x: Double, y: Double
        /// 0.5...1
        let size: Double
        let phase: Double
    }

    /// Small background stars, the same ones every night.
    static let stars: [Star] = {
        var seed: UInt32 = 20_261_224
        func next() -> Double {
            seed = seed &* 1_664_525 &+ 1_013_904_223
            return Double(seed >> 8) / 16_777_216
        }
        return (0..<60).map { _ in Star(x: next(), y: next() * 0.7, size: 0.5 + next() * 0.5, phase: next() * 2 * .pi) }
    }()

    /// Star brightness, 0.4...1.
    static func twinkle(_ star: Star, at t: Double) -> Double { 0.7 + 0.3 * sin(t * 0.7 + star.phase) }

    /// -1...1, one sleepy breath every six seconds.
    static func breath(at t: Double) -> Double { sin(t * 2 * .pi / 6) }

    /// 0..<1, going round once every `period` seconds.
    static func loop(_ t: Double, period: Double, offset: Double = 0) -> Double {
        let v = t / period + offset
        return v - floor(v)
    }

    /// A slow shooting star every two and a half minutes: how far it has travelled (0...1), or nil.
    static func shootingStar(at t: Double) -> Double? {
        let p = loop(t, period: 150) * 150 / 2.5
        return t >= 0 && p <= 1 ? p : nil
    }
}
