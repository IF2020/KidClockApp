import Foundation

/// A note read from a MIDI file, in seconds.
struct MidiNote: Equatable {
    var start: Double
    var end: Double
    var key: Int
    var velocity: Int
}

enum MidiError: Error {
    case notMidi
}

/// Reads Standard MIDI Files (format 0 and 1) and renders them with a soft, music-box-like piano
/// voice. The app ships only tiny .mid files and turns them into sound on the device, so no
/// sound bank or recordings are needed. Foundation-only so it runs in the logic checks.
enum MidiSynth {
    static let sampleRate: Double = 22_050

    // MARK: Parsing

    static func parse(_ data: Data) throws -> [MidiNote] {
        let bytes = [UInt8](data)
        guard bytes.count >= 14, bytes[0] == 0x4D, bytes[1] == 0x54, bytes[2] == 0x68, bytes[3] == 0x64 else {
            throw MidiError.notMidi
        }
        func u32(_ i: Int) -> Int { Int(bytes[i]) << 24 | Int(bytes[i + 1]) << 16 | Int(bytes[i + 2]) << 8 | Int(bytes[i + 3]) }
        func u16(_ i: Int) -> Int { Int(bytes[i]) << 8 | Int(bytes[i + 1]) }

        let trackCount = u16(10)
        let division = u16(12)
        let ppq = division & 0x8000 == 0 && division > 0 ? division : 480
        var pos = 8 + u32(4)

        var raw: [(start: Int, end: Int, key: Int, velocity: Int)] = []
        var tempos: [(tick: Int, order: Int, usPerQuarter: Int)] = []

        for _ in 0..<trackCount {
            guard pos + 8 <= bytes.count, bytes[pos] == 0x4D, bytes[pos + 1] == 0x54, bytes[pos + 2] == 0x72, bytes[pos + 3] == 0x6B else { break }
            var p = pos + 8
            let end = min(bytes.count, p + u32(pos + 4))
            pos = end
            var tick = 0
            var status: UInt8 = 0
            var pending: [Int: [(tick: Int, velocity: Int)]] = [:] // key: channel * 128 + note

            func vlq() -> Int {
                var v = 0
                while p < end {
                    let b = bytes[p]
                    p += 1
                    v = (v << 7) | Int(b & 0x7F)
                    if b < 0x80 { break }
                }
                return v
            }

            trackLoop: while p < end {
                tick += vlq()
                guard p < end else { break }
                let first = bytes[p]
                if first == 0xFF {
                    // Meta event (tempo, end of track, ...). Doesn't change the running status.
                    guard p + 1 < end else { break trackLoop }
                    let type = bytes[p + 1]
                    p += 2
                    let len = vlq()
                    if type == 0x51, len == 3, p + 2 < end {
                        tempos.append((tick, tempos.count, Int(bytes[p]) << 16 | Int(bytes[p + 1]) << 8 | Int(bytes[p + 2])))
                    }
                    p += len
                    if type == 0x2F { break trackLoop }
                    continue
                }
                if first == 0xF0 || first == 0xF7 {
                    p += 1
                    p += vlq()
                    continue
                }
                if first & 0x80 != 0 {
                    status = first
                    p += 1
                }
                let kind = status & 0xF0
                let channel = Int(status & 0x0F)
                guard kind >= 0x80, kind < 0xF0 else { break trackLoop }
                if kind == 0xC0 || kind == 0xD0 { p += 1; continue }
                guard p + 1 < end else { break trackLoop }
                let note = Int(bytes[p]), value = Int(bytes[p + 1])
                p += 2
                let id = channel * 128 + note
                if kind == 0x90 && value > 0 {
                    pending[id, default: []].append((tick, value))
                } else if kind == 0x80 || kind == 0x90 {
                    guard var list = pending[id], !list.isEmpty else { continue }
                    let on = list.removeFirst()
                    pending[id] = list
                    // Channel 10 is drums, which a melodic voice would turn into odd thumps.
                    if channel != 9 { raw.append((on.tick, tick, note, on.velocity)) }
                }
            }
        }

        tempos.sort { ($0.tick, $0.order) < ($1.tick, $1.order) }
        func seconds(_ t: Int) -> Double {
            var secs = 0.0, lastTick = 0, us = 500_000
            for tempo in tempos {
                if tempo.tick >= t { break }
                secs += Double(tempo.tick - lastTick) * Double(us) / 1e6 / Double(ppq)
                lastTick = tempo.tick
                us = tempo.usPerQuarter
            }
            return secs + Double(t - lastTick) * Double(us) / 1e6 / Double(ppq)
        }
        return raw.map { MidiNote(start: seconds($0.start), end: seconds($0.end), key: $0.key, velocity: $0.velocity) }
            .sorted { $0.start < $1.start }
    }

    // MARK: Rendering

    /// Renders to mono samples (peak 0.7) followed by a short silence, so the piece loops gently.
    /// Long imported files are cut at `maxSeconds`.
    static func render(_ notes: [MidiNote], sampleRate: Double = sampleRate, maxSeconds: Double = 20 * 60) -> [Float] {
        guard let last = notes.map(\.end).max() else { return [] }
        let length = min(last, maxSeconds) + 2.5
        let count = Int(length * sampleRate)
        var out = [Float](repeating: 0, count: count)

        let tableSize = 4096
        let table = (0..<tableSize).map { Float(sin(2 * Double.pi * Double($0) / Double(tableSize))) }
        let mask = tableSize - 1
        let release = 0.3

        for note in notes where note.start < maxSeconds {
            let freq = 440 * pow(2, Double(note.key - 69) / 12)
            guard freq < sampleRate / 2 else { continue }
            let tau = min(3.0, max(0.6, 2.5 - Double(note.key - 48) * 0.03))
            let held = max(0.05, note.end - note.start)
            let first = Int(note.start * sampleRate)
            let len = min(Int(min(held + release, tau * 5) * sampleRate), count - first)
            guard len > 0 else { continue }
            let amp = pow(Double(note.velocity) / 127, 1.5) * 0.2
            let step = freq * Double(tableSize) / sampleRate

            // Envelopes are stepped by multiplication, which is much cheaper than exp() per sample.
            let decay = exp(-1 / (tau * sampleRate))
            let decay2 = exp(-2 / sampleRate), decay3 = exp(-4 / sampleRate)
            var e1 = amp, e2 = amp * 0.25, e3 = amp * 0.08
            var phase = 0.0
            let attack = 0.005 * sampleRate
            let releaseStart = held * sampleRate
            let releaseLen = release * sampleRate
            for i in 0..<len {
                let x = Double(i)
                var gate = x < attack ? x / attack : 1
                if x > releaseStart { gate *= max(0, 1 - (x - releaseStart) / releaseLen) }
                let ip = Int(phase)
                let s = Double(table[ip & mask]) * e1 + Double(table[(ip * 2) & mask]) * e2 + Double(table[(ip * 3) & mask]) * e3
                out[first + i] += Float(s * gate)
                phase += step
                if phase >= Double(tableSize) { phase -= Double(tableSize) }
                e1 *= decay
                e2 *= decay * decay2
                e3 *= decay * decay3
            }
        }

        let peak = out.reduce(Float(0)) { max($0, abs($1)) }
        if peak > 0 {
            let gain = 0.7 / peak
            for i in out.indices { out[i] *= gain }
        }
        return out
    }
}
