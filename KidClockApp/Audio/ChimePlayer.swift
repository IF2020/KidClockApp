import AVFoundation

/// Gentle wake sounds, synthesised on the device so the app ships no audio files and stays tiny.
@MainActor
final class ChimePlayer {
    static let shared = ChimePlayer()

    private var engine: AVAudioEngine?
    private var player: AVAudioPlayerNode?
    private let sampleRate: Double = 44_100

    func play(_ sound: WakeSound) {
        guard sound != .silent else { return }
        let samples = Self.render(sound, sampleRate: sampleRate)
        guard let format = AVAudioFormat(standardFormatWithSampleRate: sampleRate, channels: 1),
              let buffer = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: AVAudioFrameCount(samples.count)),
              let channel = buffer.floatChannelData?[0] else { return }
        buffer.frameLength = AVAudioFrameCount(samples.count)
        samples.withUnsafeBufferPointer { src in
            channel.update(from: src.baseAddress!, count: samples.count)
        }

        do {
            try AVAudioSession.sharedInstance().setCategory(.playback, options: [.mixWithOthers])
            try AVAudioSession.sharedInstance().setActive(true)
        } catch {
            return
        }

        let engine = AVAudioEngine()
        let player = AVAudioPlayerNode()
        engine.attach(player)
        engine.connect(player, to: engine.mainMixerNode, format: format)
        engine.mainMixerNode.outputVolume = 0.6
        do { try engine.start() } catch { return }
        self.engine = engine
        self.player = player
        player.scheduleBuffer(buffer) { [weak self] in
            Task { @MainActor in self?.teardown() }
        }
        player.play()
    }

    private func teardown() {
        player?.stop()
        engine?.stop()
        player = nil
        engine = nil
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    /// Builds the waveform for a sound (mono, -1...1).
    nonisolated static func render(_ sound: WakeSound, sampleRate: Double) -> [Float] {
        switch sound {
        case .silent:
            return []
        case .chime:
            // Three soft bell notes: C6, E6, G6.
            return renderNotes([(1046.5, 0.0), (1318.5, 0.45), (1568.0, 0.9)], length: 3.2, sampleRate: sampleRate) { f, t in
                bell(f, t, decay: 2.2)
            }
        case .bells:
            // Lower, slower pair of bells: G5 then C6, repeated.
            return renderNotes([(784.0, 0.0), (1046.5, 0.8), (784.0, 1.6), (1046.5, 2.4)], length: 4.4, sampleRate: sampleRate) { f, t in
                bell(f, t, decay: 1.6)
            }
        case .birds:
            // Short rising chirps in two little phrases.
            let starts: [(Double, Double)] = [(2600, 0.0), (2800, 0.18), (2700, 0.36), (3000, 1.2), (2900, 1.38), (3200, 1.56)]
            return renderNotes(starts, length: 2.2, sampleRate: sampleRate) { f, t in
                chirp(f, t)
            }
        }
    }

    private nonisolated static func renderNotes(_ notes: [(Double, Double)], length: Double, sampleRate: Double,
                                             voice: (Double, Double) -> Double) -> [Float] {
        let count = Int(length * sampleRate)
        var out = [Float](repeating: 0, count: count)
        for (freq, start) in notes {
            let first = Int(start * sampleRate)
            guard first < count else { continue }
            for i in first..<count {
                let t = Double(i - first) / sampleRate
                out[i] += Float(voice(freq, t) * 0.25)
            }
        }
        // Gentle fade-out at the end to avoid clicks.
        let fade = min(count, Int(0.2 * sampleRate))
        for i in 0..<fade {
            out[count - 1 - i] *= Float(Double(i) / Double(fade))
        }
        return out
    }

    private nonisolated static func bell(_ f: Double, _ t: Double, decay: Double) -> Double {
        let attack = min(1, t / 0.01)
        let env = attack * exp(-t * decay)
        let twoPi = 2 * Double.pi
        return env * (sin(twoPi * f * t) + 0.35 * sin(twoPi * f * 2.0 * t) * exp(-t * 2) + 0.15 * sin(twoPi * f * 3.01 * t) * exp(-t * 3))
    }

    private nonisolated static func chirp(_ f: Double, _ t: Double) -> Double {
        let dur = 0.12
        guard t < dur else { return 0 }
        let env = sin(Double.pi * t / dur)
        // Frequency glides up ~30% across the chirp.
        let phase = 2 * Double.pi * (f * t + 0.3 * f * t * t / (2 * dur))
        return env * sin(phase)
    }
}
