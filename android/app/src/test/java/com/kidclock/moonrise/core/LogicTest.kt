package com.kidclock.moonrise.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs

/** Same checks as the iOS LogicTests, so both apps behave identically. */
class LogicTest {
    private val london = ZoneId.of("Europe/London")
    private fun date(y: Int, m: Int, d: Int, h: Int, min: Int): Long =
        LocalDateTime.of(y, m, d, h, min).atZone(london).toInstant().toEpochMilli()

    private val weekday = 6 * 60 + 45
    private val weekend = 7 * 60 + 15
    private val minute = 60_000L

    @Test fun fridayNightWakesSaturdayWeekendTime() {
        val wake = WakeCalculator.nextWake(date(2026, 12, 11, 19, 30), weekday, weekend, london)
        assertEquals(date(2026, 12, 12, 7, 15), wake)
    }

    @Test fun sundayNightWakesMondayWeekdayTime() {
        val wake = WakeCalculator.nextWake(date(2026, 12, 13, 19, 30), weekday, weekend, london)
        assertEquals(date(2026, 12, 14, 6, 45), wake)
    }

    @Test fun earlyMorningStartWakesSameMorning() {
        val wake = WakeCalculator.nextWake(date(2026, 12, 15, 2, 0), weekday, weekend, london)
        assertEquals(date(2026, 12, 15, 6, 45), wake)
    }

    @Test fun clocksGoBackNightStillWakesAtLocalTime() {
        // UK clocks go back at 02:00 on Sunday 25 October 2026.
        val wake = WakeCalculator.nextWake(date(2026, 10, 24, 19, 0), weekday, weekend, london)
        assertEquals(date(2026, 10, 25, 7, 15), wake)
    }

    private val start = date(2026, 12, 14, 19, 0)
    private val wake = date(2026, 12, 15, 6, 45)
    private val night = SleepSchedule.night(start, wake)

    @Test fun nightStages() {
        assertEquals(30 * minute, night.warmup)
        assertEquals(5 * minute, night.morph)

        var s = night.state(start)
        assertEquals(NightStage.DEEP_NIGHT, s.stage)
        assertEquals(8, s.litStars(8))
        assertEquals(0.0, s.morph, 0.0)
        assertEquals(0.0, s.warmth, 0.0)

        s = night.state(start + (night.warmupStart - start) / 2)
        assertEquals(4, s.litStars(8))

        s = night.state(wake - 20 * minute)
        assertEquals(NightStage.WARMUP, s.stage)
        assertEquals(0, s.litStars(8))
        assertEquals(1.0 / 3.0, s.warmth, 0.001)
        assertEquals(0.0, s.morph, 0.0)

        s = night.state(wake - 150_000)
        assertEquals(0.5, s.morph, 0.001)
        assertTrue(night.needsSmoothAnimation(wake - 150_000))
        assertFalse(night.needsSmoothAnimation(start + 60 * minute))

        s = night.state(wake)
        assertEquals(NightStage.OK_TO_WAKE, s.stage)
        assertEquals(1.0, s.morph, 0.0)
        assertEquals(1.0, s.warmth, 0.0)
    }

    @Test fun napAndDemoProportions() {
        val nap = SleepSchedule.nap(start, 45 * minute)
        assertEquals(11 * minute + 15_000, nap.warmup)
        assertEquals(5 * minute, nap.morph)

        val demo = SleepSchedule.demo(start)
        assertEquals(10_000L, demo.duration)
        assertEquals(3, demo.state(start + 3_000).litStars(6))
        assertEquals(NightStage.OK_TO_WAKE, demo.state(start + 10_000).stage)
    }

    @Test fun redrawsEveryFiveMinutesOvernightAndSmoothlyAtSunrise() {
        val t = start + 7 * minute + 12_000
        val next = SleepTimeline.nextRedraw(t, night, 5 * minute)
        assertEquals(0L, next % (5 * minute))
        assertTrue(next - t <= 5 * minute)
        // Never jumps over the start of the warm-up.
        val beforeWarmup = night.warmupStart - 30_000
        assertTrue(SleepTimeline.nextRedraw(beforeWarmup, night, 5 * minute) <= night.warmupStart)
        // 30 fps during the morph.
        assertEquals(SleepTimeline.SMOOTH_INTERVAL, SleepTimeline.nextRedraw(wake - 60_000, night, 5 * minute) - (wake - 60_000))
    }

    @Test fun burnInShiftStaysSmallAndMoves() {
        val o1 = BurnInShift.offset(start)
        val o2 = BurnInShift.offset(start + 15 * minute)
        assertTrue(abs(o1.first) <= 2 && abs(o1.second) <= 2)
        assertNotEquals(o1, o2)
    }

    @Test fun batteryReceiptTexts() {
        val snap = BatterySnapshot(0.80f, start, wasUnpluggedOnly = true)
        val r = BatteryReceipt.make(snap, 0.78f, start + 10 * 3_600_000L + 15 * minute)
        assertEquals("Sleep Cycle: 10h 15m • Battery used: 2% (Eco-OLED)", r.text)
        assertTrue(r.isEfficient)

        val plugged = BatteryReceipt.make(BatterySnapshot(0.5f, start, false), 0.9f, start + 10 * 3_600_000L + 15 * minute)
        assertEquals("Sleep Cycle: 10h 15m • Eco-OLED Active (Zero Blue Light)", plugged.text)

        val heavy = BatteryReceipt.make(snap, 0.70f, start + 3_600_000L)
        assertEquals(10, heavy.batteryDelta)
        assertFalse(heavy.isEfficient)

        assertEquals(0, BatteryReceipt.make(snap, 0.95f, start + 3_600_000L).batteryDelta)
    }

    @Test fun morphGeometryIsContinuous() {
        val moon = MoonSunGeometry.body(0.0)
        val sun = MoonSunGeometry.body(1.0)
        assertEquals(MoonSunGeometry.contour.size * 2, moon.size)
        // Everything stays inside the drawing frame (radius ~1.0 around the centre).
        for (i in sun.indices) assertTrue(abs(sun[i]) <= 1.3f && abs(moon[i]) <= 1.3f)
        assertEquals(2, MoonSunGeometry.face(0.0).size)   // one closed eye + smile
        assertEquals(3, MoonSunGeometry.face(1.0).size)   // two happy eyes + smile
        assertEquals(5, MoonSunGeometry.starCentres(8, 5).size)
    }

    @Test fun colourShiftsFromNightToSunGold() {
        val nightState = NightState(NightStage.DEEP_NIGHT, 1.0, 0.0, 0.0)
        val sunState = NightState(NightStage.OK_TO_WAKE, 0.0, 1.0, 1.0)
        assertEquals(0x663300, SkyPalette.strokeRgb(nightState, NightColor.AMBER))
        assertEquals(0xFFB800, SkyPalette.strokeRgb(sunState, NightColor.BLUE))
        assertEquals(1.0, SkyPalette.opacity(sunState, 0.2), 0.0)
    }

    @Test fun chimesAreShortAndQuiet() {
        assertEquals(0, ChimeSynth.render(WakeSound.SILENT, 44_100).size)
        for (s in listOf(WakeSound.CHIME, WakeSound.BIRDS, WakeSound.BELLS)) {
            val wave = ChimeSynth.render(s, 22_050)
            assertTrue(wave.isNotEmpty() && wave.size < 22_050 * 5)
            assertTrue(wave.all { abs(it) <= 1f })
        }
    }

    @Test fun designStyleClockMath() {
        assertEquals(90.0, ClockMath.dial24Angle(6 * 60), 1e-9)
        assertEquals(6 * 60 + 45, ClockMath.minutesForDial24(101.25))
        assertEquals(18 * 60, ClockMath.minutesForDial24(-90.0))
        assertEquals(210.0, ClockMath.clock12Angle(7 * 60), 1e-9)
        assertEquals(7 * 60, ClockMath.morningMinutesForClock12(210.0))
        assertEquals(0, ClockMath.morningMinutesForClock12(359.9))
        assertEquals(90.0, ClockMath.angle(1.0, 0.0), 1e-9)
        assertEquals(180.0, ClockMath.angle(0.0, 1.0), 1e-9)
        assertEquals(4 * 60, ClockMath.clampMorning(2 * 60))
        assertEquals(11 * 60, ClockMath.clampMorning(12 * 60))
        assertEquals(0.25, night.progress(start + night.duration / 4), 1e-9)
        assertTrue(WakeCalculator.nextWakeIsWeekend(date(2026, 12, 11, 19, 30), weekday, weekend, london))
        assertFalse(WakeCalculator.nextWakeIsWeekend(date(2026, 12, 13, 19, 30), weekday, weekend, london))
        assertEquals(DesignStyle.DIAL, DesignStyle.fromName("dial"))
        assertEquals(6, DesignStyle.entries.size)
        assertEquals(listOf(DesignStyle.CLASSIC, DesignStyle.DIAL), DesignStyle.entries.filter { !it.brightMorning })
    }
}
