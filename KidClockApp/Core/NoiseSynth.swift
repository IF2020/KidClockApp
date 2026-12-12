import Foundation

/// Soothing sounds generated on the device (nothing recorded, nothing to license).
enum NoiseKind: String, CaseIterable, Identifiable {
    case white, pink, brown, rain, ocean, heartbeat
    var id: String { rawValue }
    var label: String {
        switch self {
        case .white: return "White noise"
        case .pink: return "Pink noise (softer)"
        case .brown: return "Brown noise (deep rumble)"
        case .rain: return "Gentle rain"
        case .ocean: return "Ocean waves"
        case .heartbeat: return "Heartbeat"
        }
    }
}

enum NoiseSynth {
    static let sampleRate: Double = 22_050
    static let loopSeconds: Double = 30

    /// A seamless loop (last sample flows into the first) of mono samples. Same output on iOS and Android.
    static func render(_ kind: NoiseKind, sampleRate: Double = sampleRate, seconds: Double = loopSeconds) -> [Float] {
        let n = Int(seconds * sampleRate)
        let fade = Int(sampleRate) // 1 s crossfade joins the end back to the start
        let total = n + fade
        var rng = XorShift(seed: 0x9E37_79B9)
        var out = [Float](repeating: 0, count: total)

        var b0 = 0.0, b1 = 0.0, b2 = 0.0, brown = 0.0, low = 0.0, drop = 0.0
        for i in 0..<total {
            let w = rng.next()
            let t = Double(i % n) / sampleRate
            var v: Double
            switch kind {
            case .white:
                v = w
            case .pink, .rain:
                // Paul Kellet's economy pink filter.
                b0 = 0.99765 * b0 + w * 0.0990460
                b1 = 0.96300 * b1 + w * 0.2965164
                b2 = 0.57000 * b2 + w * 1.0526913
                v = b0 + b1 + b2 + w * 0.1848
                if kind == .rain {
                    // Lighter, hissier bed plus scattered soft droplets.
                    low += 0.35 * (v - low)
                    v = (v - low) * 0.8
                    if rng.unit() < 25 / sampleRate { drop = 0.6 + 1.4 * rng.unit() }
                    v += drop * w * 3
                    drop *= 0.995
                }
            case .brown, .ocean:
                brown = (brown + 0.02 * w) / 1.02
                v = brown
                if kind == .ocean {
                    // A wave rolls in every 10 s (3 per loop, so the loop is seamless).
                    let swell = 0.5 - 0.5 * cos(2 * Double.pi * t / 10)
                    low += 0.05 * (w - low)
                    v = brown * (0.25 + 0.75 * pow(swell, 1.5)) + low * 0.6 * pow(swell, 3)
                }
            case .heartbeat:
                // "Lub-dub" at 60 bpm over a quiet womb-like rumble.
                brown = (brown + 0.02 * w) / 1.02
                let beat = t.truncatingRemainder(dividingBy: 1)
                v = brown * 0.25 + thump(beat) + 0.7 * thump(beat - 0.32)
            }
            out[i] = Float(v)
        }

        // Equal-power crossfade of the tail into the head.
        for i in 0..<fade {
            let x = Double(i) / Double(fade) * Double.pi / 2
            out[i] = Float(Double(out[i]) * sin(x) + Double(out[n + i]) * cos(x))
        }
        out.removeLast(fade)

        // Same loudness for every sound.
        let rms = sqrt(out.reduce(0.0) { $0 + Double($1) * Double($1) } / Double(n))
        let target = kind == .heartbeat ? 0.16 : 0.12
        if rms > 0 {
            let gain = Float(target / rms)
            for i in out.indices { out[i] = max(-0.95, min(0.95, out[i] * gain)) }
        }
        return out
    }

    private static func thump(_ t: Double) -> Double {
        guard t >= 0, t < 0.15 else { return 0 }
        return sin(2 * Double.pi * 48 * t) * sin(Double.pi * t / 0.15) * exp(-t * 18) * 2.2
    }
}

/// Small deterministic random generator so both apps (and the tests) produce identical noise.
struct XorShift {
    private var state: UInt32
    init(seed: UInt32) { state = seed == 0 ? 1 : seed }
    /// Uniform in 0..<1.
    mutating func unit() -> Double {
        state ^= state << 13
        state ^= state >> 17
        state ^= state << 5
        return Double(state) / 4_294_967_296.0
    }
    /// Uniform in -1..<1.
    mutating func next() -> Double { unit() * 2 - 1 }
}
