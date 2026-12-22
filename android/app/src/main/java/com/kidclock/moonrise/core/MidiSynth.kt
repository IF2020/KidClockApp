package com.kidclock.moonrise.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** A note read from a MIDI file, in seconds. */
data class MidiNote(val start: Double, val end: Double, val key: Int, val velocity: Int)

class NotMidiException : Exception("Not a MIDI file")

/**
 * Reads Standard MIDI Files (format 0 and 1) and renders them with a soft, music-box-like piano
 * voice. The app ships only tiny .mid files and turns them into sound on the device, so no sound
 * bank or recordings are needed. Same algorithm as the iOS MidiSynth.swift.
 */
object MidiSynth {
    const val SAMPLE_RATE = 22_050

    fun parse(bytes: ByteArray): List<MidiNote> {
        fun b(i: Int) = bytes[i].toInt() and 0xFF
        if (bytes.size < 14 || b(0) != 0x4D || b(1) != 0x54 || b(2) != 0x68 || b(3) != 0x64) throw NotMidiException()
        fun u32(i: Int) = (b(i) shl 24) or (b(i + 1) shl 16) or (b(i + 2) shl 8) or b(i + 3)
        fun u16(i: Int) = (b(i) shl 8) or b(i + 1)

        val trackCount = u16(10)
        val division = u16(12)
        val ppq = if (division and 0x8000 == 0 && division > 0) division else 480
        var pos = 8 + u32(4)

        data class Raw(val start: Int, val end: Int, val key: Int, val velocity: Int)
        data class Tempo(val tick: Int, val order: Int, val usPerQuarter: Int)
        val raw = ArrayList<Raw>()
        val tempos = ArrayList<Tempo>()

        repeat(trackCount) {
            if (pos + 8 > bytes.size || b(pos) != 0x4D || b(pos + 1) != 0x54 || b(pos + 2) != 0x72 || b(pos + 3) != 0x6B) return@repeat
            var p = pos + 8
            val end = min(bytes.size.toLong(), p.toLong() + (u32(pos + 4).toLong() and 0xFFFFFFFFL)).toInt()
            pos = end
            var tick = 0
            var status = 0
            val pending = HashMap<Int, ArrayDeque<Pair<Int, Int>>>() // channel * 128 + note -> (tick, velocity)

            fun vlq(): Int {
                var v = 0
                while (p < end) {
                    val x = b(p++)
                    v = (v shl 7) or (x and 0x7F)
                    if (x < 0x80) break
                }
                return v
            }

            while (p < end) {
                tick += vlq()
                if (p >= end) break
                val first = b(p)
                if (first == 0xFF) {
                    // Meta event (tempo, end of track, ...). Doesn't change the running status.
                    if (p + 1 >= end) break
                    val type = b(p + 1)
                    p += 2
                    val len = vlq()
                    if (type == 0x51 && len == 3 && p + 2 < end) {
                        tempos += Tempo(tick, tempos.size, (b(p) shl 16) or (b(p + 1) shl 8) or b(p + 2))
                    }
                    p += len
                    if (type == 0x2F) break
                    continue
                }
                if (first == 0xF0 || first == 0xF7) {
                    p += 1
                    p += vlq()
                    continue
                }
                if (first and 0x80 != 0) {
                    status = first
                    p += 1
                }
                val kind = status and 0xF0
                val channel = status and 0x0F
                if (kind < 0x80 || kind >= 0xF0) break
                if (kind == 0xC0 || kind == 0xD0) { p += 1; continue }
                if (p + 1 >= end) break
                val note = b(p)
                val value = b(p + 1)
                p += 2
                val id = channel * 128 + note
                if (kind == 0x90 && value > 0) {
                    pending.getOrPut(id) { ArrayDeque() }.addLast(tick to value)
                } else if (kind == 0x80 || kind == 0x90) {
                    val on = pending[id]?.removeFirstOrNull() ?: continue
                    // Channel 10 is drums, which a melodic voice would turn into odd thumps.
                    if (channel != 9) raw += Raw(on.first, tick, note, on.second)
                }
            }
        }

        val sorted = tempos.sortedWith(compareBy<Tempo>({ it.tick }, { it.order }))
        fun seconds(t: Int): Double {
            var secs = 0.0
            var lastTick = 0
            var us = 500_000
            for (tempo in sorted) {
                if (tempo.tick >= t) break
                secs += (tempo.tick - lastTick).toDouble() * us / 1e6 / ppq
                lastTick = tempo.tick
                us = tempo.usPerQuarter
            }
            return secs + (t - lastTick).toDouble() * us / 1e6 / ppq
        }
        return raw.map { MidiNote(seconds(it.start), seconds(it.end), it.key, it.velocity) }.sortedBy { it.start }
    }

    /**
     * Renders to mono samples (peak 0.7) followed by a short silence, so the piece loops gently.
     * Long imported files are cut at [maxSeconds].
     */
    fun render(notes: List<MidiNote>, sampleRate: Int = SAMPLE_RATE, maxSeconds: Double = 20 * 60.0): FloatArray {
        val last = notes.maxOfOrNull { it.end } ?: return FloatArray(0)
        val sr = sampleRate.toDouble()
        val count = ((min(last, maxSeconds) + 2.5) * sr).toInt()
        val out = FloatArray(count)

        val tableSize = 4096
        val table = FloatArray(tableSize) { sin(2 * Math.PI * it / tableSize).toFloat() }
        val mask = tableSize - 1
        val release = 0.3

        for (note in notes) {
            if (note.start >= maxSeconds) continue
            val freq = 440 * 2.0.pow((note.key - 69) / 12.0)
            if (freq >= sr / 2) continue
            val tau = min(3.0, max(0.6, 2.5 - (note.key - 48) * 0.03))
            val held = max(0.05, note.end - note.start)
            val first = (note.start * sr).toInt()
            val len = min((min(held + release, tau * 5) * sr).toInt(), count - first)
            if (len <= 0) continue
            val amp = (note.velocity / 127.0).pow(1.5) * 0.2
            val step = freq * tableSize / sr

            // Envelopes are stepped by multiplication, which is much cheaper than exp() per sample.
            val decay = exp(-1 / (tau * sr))
            val decay2 = exp(-2 / sr)
            val decay3 = exp(-4 / sr)
            var e1 = amp
            var e2 = amp * 0.25
            var e3 = amp * 0.08
            var phase = 0.0
            val attack = 0.005 * sr
            val releaseStart = held * sr
            val releaseLen = release * sr
            for (i in 0 until len) {
                val x = i.toDouble()
                var gate = if (x < attack) x / attack else 1.0
                if (x > releaseStart) gate *= max(0.0, 1 - (x - releaseStart) / releaseLen)
                val ip = phase.toInt()
                val s = table[ip and mask] * e1 + table[(ip * 2) and mask] * e2 + table[(ip * 3) and mask] * e3
                out[first + i] += (s * gate).toFloat()
                phase += step
                if (phase >= tableSize) phase -= tableSize
                e1 *= decay
                e2 *= decay * decay2
                e3 *= decay * decay3
            }
        }

        var peak = 0f
        for (v in out) peak = max(peak, abs(v))
        if (peak > 0) {
            val gain = 0.7f / peak
            for (i in out.indices) out[i] *= gain
        }
        return out
    }
}
