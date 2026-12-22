package com.kidclock.moonrise.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The app's look. Classic is the original line-art moon; the others are the design directions
 * picked from the UX exploration. Each one changes the parent's "Tonight" card and the night,
 * warm-up and wake screens the child sees. Schedules and sounds are shared.
 */
enum class DesignStyle(val label: String, val blurb: String) {
    CLASSIC("Classic", "A thin moon that morphs into a sun. Darkest screen."),
    STORYBOOK("Storybook", "A picture-book moon in a nightcap over a little house."),
    DIAL("The Dial", "A ring that fills up through the night until the sun."),
    SKY("Sky Journey", "The moon travels across the sky; the sun rises over the hills."),
    BUDDY("Sleepy Buddy", "Pip does the bedtime routine, sleeps with your child and wakes up with them."),
    CLOCK("Learn the Clock", "A real clock face with a sun at wake-up time.");

    /** Light parent screen (cream/paper) rather than the black one. */
    val lightParentScreen: Boolean get() = this == STORYBOOK || this == SKY || this == CLOCK

    /** The morning screen is bright (sky, paper or mint) rather than a gold sun on black. */
    val brightMorning: Boolean get() = this != CLASSIC && this != DIAL

    /** The clock face shows hands, so it needs a redraw every minute rather than every five. */
    val needsMinuteRedraws: Boolean get() = this == CLOCK

    companion object {
        fun fromName(name: String?): DesignStyle? = entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

/** Maths shared by the Dial and Clock styles: converting between a time of day and an angle. */
object ClockMath {
    /** Degrees clockwise from 12 o'clock on a 24-hour dial (midnight at the top). */
    fun dial24Angle(minutes: Int): Double = Math.floorMod(minutes, 1440) / 1440.0 * 360

    /** Degrees on a 12-hour clock face (12 at the top). */
    fun clock12Angle(minutes: Int): Double = Math.floorMod(minutes, 720) / 720.0 * 360

    private fun norm(angle: Double): Double = ((angle % 360) + 360) % 360

    /** Minutes after midnight for an angle on the 24-hour dial, rounded to [step] minutes. */
    fun minutesForDial24(angle: Double, step: Int = 5): Int =
        ((norm(angle) / 360 * 1440 / step).roundToInt() * step) % 1440

    /** A morning (AM) wake-up time for an angle on the 12-hour clock face. */
    fun morningMinutesForClock12(angle: Double, step: Int = 5): Int =
        ((norm(angle) / 360 * 720 / step).roundToInt() * step) % 720

    /** Angle (degrees clockwise from the top) of a point relative to the centre, y pointing down. */
    fun angle(dx: Double, dy: Double): Double {
        val deg = atan2(dx, -dy) * 180 / PI
        return if (deg < 0) deg + 360 else deg
    }

    /** Keeps a wake time inside sensible morning hours (04:00–11:00). */
    fun clampMorning(minutes: Int): Int = min(11 * 60, max(4 * 60, minutes))
}

/** 0 at the start of the session, 1 at wake. */
fun SleepSchedule.progress(now: Long): Double = clamp01((now - start).toDouble() / max(1L, duration))

/** True when the next wake-up falls on a Saturday or Sunday (so "tonight" edits the weekend time). */
fun WakeCalculator.nextWakeIsWeekend(now: Long, weekdayMinutes: Int, weekendMinutes: Int, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    val wake = nextWake(now, weekdayMinutes, weekendMinutes, zone)
    val day = Instant.ofEpochMilli(wake).atZone(zone).dayOfWeek
    return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
}
