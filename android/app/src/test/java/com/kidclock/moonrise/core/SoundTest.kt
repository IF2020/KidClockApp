package com.kidclock.moonrise.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/** Same checks as the sleep-sound part of the iOS LogicTests. */
class SoundTest {
    private fun raw(name: String) = File("src/main/res/raw/$name.mid").readBytes()

    @Test fun bundledLullabiesParseWithExpectedNotesAndLength() {
        val expected = mapOf(
            "brahms_lullaby" to (262 to 88.2), "mozart_twinkle" to (279 to 78.9), "bach_prelude" to (549 to 142.0),
            "pachelbel_canon" to (380 to 77.8), "greensleeves" to (230 to 69.3),
        )
        assertEquals(expected.keys, SoundCatalog.lullabies.map { it.id }.toSet())
        for ((name, e) in expected) {
            val notes = MidiSynth.parse(raw(name))
            assertEquals(name, e.first, notes.size)
            assertEquals(name, e.second, notes.maxOf { it.end }, 0.6)
            assertTrue(name, notes.all { it.end > it.start && it.key in 21..108 })
        }
    }

    @Test fun renderIsNormalisedWithSilentTail() {
        val notes = MidiSynth.parse(raw("brahms_lullaby"))
        val pcm = MidiSynth.render(notes)
        assertEquals(((notes.maxOf { it.end } + 2.5) * MidiSynth.SAMPLE_RATE).toInt().toDouble(), pcm.size.toDouble(), 1.0)
        assertEquals(0.7, pcm.maxOf { abs(it) }.toDouble(), 0.001)
        assertTrue(pcm.all { it.isFinite() })
        assertTrue(pcm.takeLast(MidiSynth.SAMPLE_RATE).all { abs(it) < 0.001f })
    }

    @Test fun handMadeMidiWithRunningStatusAndTempo() {
        val bytes = intArrayOf(
            0x4D, 0x54, 0x68, 0x64, 0, 0, 0, 6, 0, 0, 0, 1, 0x00, 0x60,
            0x4D, 0x54, 0x72, 0x6B, 0, 0, 0, 0x21,
            0x00, 0xFF, 0x51, 0x03, 0x0F, 0x42, 0x40,
            0x00, 0x90, 60, 100,
            0x60, 62, 90,
            0x00, 60, 0,
            0x60, 0x80, 62, 0,
            0x00, 0x99, 36, 100, 0x10, 0x89, 36, 0,
            0x00, 0xFF, 0x2F, 0x00,
        ).map { it.toByte() }.toByteArray()
        assertEquals(listOf(MidiNote(0.0, 1.0, 60, 100), MidiNote(1.0, 2.0, 62, 90)), MidiSynth.parse(bytes))
        assertTrue(runCatching { MidiSynth.parse("ID3 not midi".toByteArray()) }.isFailure)
    }

    @Test fun noiseLoopsAreSteadyAndDeterministic() {
        for (kind in NoiseKind.entries) {
            val loop = NoiseSynth.render(kind)
            assertEquals((NoiseSynth.LOOP_SECONDS * NoiseSynth.SAMPLE_RATE).toInt(), loop.size)
            assertTrue(kind.name, loop.all { it.isFinite() && abs(it) <= 0.95f })
            val rms = sqrt(loop.sumOf { it.toDouble() * it } / loop.size)
            assertTrue("$kind rms $rms", rms > 0.08 && rms < 0.2)
        }
        assertArrayEquals(NoiseSynth.render(NoiseKind.PINK, seconds = 2.0), NoiseSynth.render(NoiseKind.PINK, seconds = 2.0), 0f)
    }

    @Test fun sleepTimerFadesThenStops() {
        val start = 1_000_000L
        val t = SleepTimer(start, 15)
        assertEquals(1.0, t.volumeFactor(start), 0.0)
        assertEquals(1.0, t.volumeFactor(start + 14 * 60_000L), 0.0)
        assertEquals(0.5, t.volumeFactor(start + 15 * 60_000L - 15_000L), 1e-9)
        assertEquals(0.0, t.volumeFactor(t.end), 0.0)
        assertTrue(t.isFinished(t.end))
        assertFalse(t.isFinished(t.end - 1_000L))
        assertEquals(listOf(0, 5, 10, 15, 30, 60), SleepTimer.OPTIONS)
        assertEquals("14:30", SleepTimer.countdown(t.remainingMs(start + 30_000L)))
        assertEquals("1 h", SleepTimer.label(60))
        assertEquals("Off", SleepTimer.label(0))
    }

    @Test fun soundIdsAndImportNames() {
        for (c in listOf(SoundChoice.LullabyChoice("bach_prelude"), SoundChoice.Noise(NoiseKind.OCEAN), SoundChoice.File("My song: v2.mp3"))) {
            assertEquals(c, SoundChoice.fromId(c.id))
        }
        assertNull(SoundChoice.fromId("noise:nope"))
        assertNull(SoundChoice.fromId("junk"))
        assertEquals("Song 3.mp3", SoundCatalog.uniqueName("Song.mp3", setOf("Song.mp3", "Song 2.mp3")))
        assertTrue(SoundCatalog.isMidi("a.MID"))
        assertFalse(SoundCatalog.isMidi("a.mp3"))
    }
}
