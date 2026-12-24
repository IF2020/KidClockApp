package com.kidclock.moonrise.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

// Pure Kotlin (no Android imports) so it runs in plain JVM unit tests.
// All times are epoch milliseconds; all durations are milliseconds.

/** What kind of session is running. Night and nap use real time; demo compresses a night into 10 seconds. */
enum class SessionKind { NIGHT, NAP, DEMO }

/**
 * A single sleep session: when it started, when the child may get up, and how long
 * the pre-wake warm-up and the moon-to-sun morph last.
 *
 * The rule the child learns is "moon means stay in bed, sun means get up", so nothing sun-shaped
 * may appear before [wake]. The warm-up only changes the moon's colour.
 */
data class SleepSchedule(
    val kind: SessionKind,
    val start: Long,
    val wake: Long,
    /** Stage 2 length (spec: 30 minutes before wake for a night). */
    val warmup: Long,
    /** Length of the smooth moon-to-sun morph, which starts exactly at wake. */
    val morph: Long,
) {
    val duration: Long get() = wake - start
    val warmupStart: Long get() = wake - warmup
    /** When the sun is fully up. */
    val sunUp: Long get() = wake + morph

    fun state(now: Long): NightState {
        val stage1Length = max(1L, warmupStart - start).toDouble()
        val elapsed = (now - start).toDouble()

        val starsRemaining = clamp01(1 - elapsed / stage1Length)
        val warmth = if (warmup > 0) clamp01((now - warmupStart).toDouble() / warmup) else if (now >= wake) 1.0 else 0.0
        val morphT = if (morph > 0) clamp01((now - wake).toDouble() / morph) else if (now >= wake) 1.0 else 0.0

        val stage = when {
            now >= wake -> NightStage.OK_TO_WAKE
            now >= warmupStart -> NightStage.WARMUP
            else -> NightStage.DEEP_NIGHT
        }
        return NightState(stage, starsRemaining, warmth, morphT)
    }

    /**
     * True while the screen should animate smoothly (the short sunrise after wake), false while
     * it can sleep between 5-minute updates.
     */
    fun needsSmoothAnimation(now: Long): Boolean {
        if (kind == SessionKind.DEMO) return true
        return now in wake..sunUp
    }

    /** True through the night and the first hours of the morning. */
    fun keepsScreenOn(now: Long): Boolean = now < wake + MORNING_SCREEN_ON

    companion object {
        const val NIGHT_WARMUP: Long = 30 * 60_000L
        const val NIGHT_MORPH: Long = 20_000L

        /**
         * How long after wake the app holds the screen on. Later than this the phone may lock as
         * usual, so a forgotten phone doesn't burn its battery all day.
         */
        const val MORNING_SCREEN_ON: Long = 3 * 3_600_000L

        /** A full night that ends at [wake]. */
        fun night(start: Long, wake: Long): SleepSchedule {
            val total = max(1_000L, wake - start)
            // Very short "nights" (parent starting late) keep the same proportions.
            val warm = min(NIGHT_WARMUP, total / 4)
            val morph = min(NIGHT_MORPH, warm)
            return SleepSchedule(SessionKind.NIGHT, start, wake, warm, morph)
        }

        /** An afternoon nap of [duration] ms starting at [start]. */
        fun nap(start: Long, duration: Long): SleepSchedule {
            val warm = min(NIGHT_WARMUP, duration / 4)
            val morph = min(NIGHT_MORPH, warm)
            return SleepSchedule(SessionKind.NAP, start, start + duration, warm, morph)
        }

        /** The 10-second bedtime demo: 6 s of night with stars going out, 2 s of warm-up, 2 s of sunrise. */
        fun demo(start: Long): SleepSchedule =
            SleepSchedule(SessionKind.DEMO, start, start + 8_000, 2_000, 2_000)
    }
}

enum class NightStage { DEEP_NIGHT, WARMUP, OK_TO_WAKE }

/** Everything the renderer needs to draw one frame. */
data class NightState(
    val stage: NightStage,
    /** 1 at bedtime, 0 when the warm-up starts. */
    val starsRemaining: Double,
    /** 0 before the warm-up, 1 at wake: drives the colour shift toward gold. */
    val warmth: Double,
    /** 0 = sleeping moon, 1 = smiling sun. Always 0 before wake. */
    val morph: Double,
) {
    /** How many of [total] countdown stars are still lit. */
    fun litStars(total: Int): Int {
        if (total <= 0 || stage != NightStage.DEEP_NIGHT) return 0
        return min(total, ceil(starsRemaining * total - 1e-9).toInt())
    }
}

/** Wake-time rules for weekday/weekend presets. */
object WakeCalculator {
    /**
     * The next wake moment after [now], using [weekdayMinutes] on Mon–Fri mornings and
     * [weekendMinutes] on Sat/Sun mornings (minutes after midnight).
     * A wake time less than [minimumLead] away is skipped to the following day.
     */
    fun nextWake(
        now: Long,
        weekdayMinutes: Int,
        weekendMinutes: Int,
        zone: ZoneId = ZoneId.systemDefault(),
        minimumLead: Long = 60_000L,
    ): Long {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (offset in 0..7) {
            val day = today.plusDays(offset.toLong())
            val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
            val minutes = if (weekend) weekendMinutes else weekdayMinutes
            val candidate = day.atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli()
            if (candidate - now >= minimumLead) return candidate
        }
        return now + 10 * 3_600_000L
    }
}

/** Small offsets (in dp) that move the artwork every 15 minutes to avoid OLED burn-in. */
object BurnInShift {
    const val PERIOD: Long = 15 * 60_000L
    private val pattern = listOf(
        0.0 to 0.0, 1.5 to 0.0, 1.5 to 1.5, 0.0 to 1.5, -1.5 to 1.5,
        -1.5 to 0.0, -1.5 to -1.5, 0.0 to -1.5, 1.5 to -1.5,
    )

    fun offset(now: Long): Pair<Double, Double> {
        val slot = Math.floorDiv(now, PERIOD)
        return pattern[Math.floorMod(slot, pattern.size.toLong()).toInt()]
    }
}

/**
 * The overnight redraw schedule. Between 5-minute ticks nothing is drawn at all, so the GPU
 * stays idle; the only smooth (30 fps) stretch is the 20-second sunrise at wake.
 */
object SleepTimeline {
    const val SMOOTH_INTERVAL: Long = 33

    /** When the next frame is due after [current]. [coarse] is 5 min normally, 1 min when corner digits show. */
    fun nextRedraw(current: Long, schedule: SleepSchedule, coarse: Long): Long {
        if (schedule.needsSmoothAnimation(current)) return current + SMOOTH_INTERVAL
        // Next aligned coarse tick (e.g. on the 5-minute mark), but never skip a stage boundary.
        var candidate = ((floor(current.toDouble() / coarse).toLong()) + 1) * coarse
        for (boundary in listOf(schedule.warmupStart, schedule.wake, schedule.sunUp)) {
            if (boundary > current && boundary < candidate) candidate = boundary
        }
        return candidate
    }
}

/** Formats durations like "10h 15m". */
object DurationText {
    fun short(millis: Long): String {
        val totalMinutes = max(0L, millis / 60_000)
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return if (h == 0L) "${m}m" else "${h}h ${m}m"
    }
}

fun clamp01(x: Double): Double = min(1.0, max(0.0, x))
