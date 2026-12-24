package com.kidclock.moonrise.core

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Battery facts captured when the parent starts a night. */
data class BatterySnapshot(
    /** 0..1, or null when the device can't report it. */
    val startLevel: Float?,
    val startTimestamp: Long,
    /** Stays true only if the device was unplugged for the whole session. */
    val wasUnpluggedOnly: Boolean,
)

/** The morning battery receipt shown after the parent unlocks. */
data class BatteryReceipt(
    val elapsed: Long,
    /** Whole percentage points used, or null when unknown. */
    val batteryDelta: Int?,
    val wasUnpluggedOnly: Boolean,
) {
    val text: String
        get() {
            val cycle = "Sleep Cycle: ${DurationText.short(elapsed)}"
            return when {
                !wasUnpluggedOnly -> "$cycle • Plugged in"
                batteryDelta != null -> "$cycle • Battery used: $batteryDelta%"
                else -> cycle
            }
        }

    /** Counts toward the review prompt: plugged in, or unplugged with at most 3% used. */
    val isEfficient: Boolean
        get() = !wasUnpluggedOnly || batteryDelta == null || batteryDelta <= 3

    companion object {
        fun make(snapshot: BatterySnapshot, endLevel: Float?, end: Long): BatteryReceipt {
            val s = snapshot.startLevel
            val delta = if (s != null && endLevel != null && s >= 0 && endLevel >= 0) {
                max(0, ((s - endLevel) * 100).roundToInt())
            } else null
            return BatteryReceipt(end - snapshot.startTimestamp, delta, snapshot.wasUnpluggedOnly)
        }
    }
}

/** Works out, before a night starts, whether the battery is likely to last until the sun. */
object BatteryForecast {
    /**
     * Percent per hour assumed until this device has a night of its own to go by. An estimate on the
     * cautious side: phones with only an always-on display lit already use about 1% an hour.
     */
    const val DEFAULT_DRAIN_PER_HOUR = 2.5
    /** Percentage points to have left at wake. */
    const val RESERVE = 5.0
    /** Shorter sessions say too little, because some devices report the battery in 5% steps. */
    const val SHORTEST_USEFUL_SESSION = 4 * 3_600_000L

    private fun hours(millis: Long) = max(0L, millis) / 3_600_000.0

    /** Percent of battery the session needs, 1..100. [measuredDrain] is this device's own rate, 0 if unknown. */
    fun needed(duration: Long, measuredDrain: Double): Int {
        val rate = if (measuredDrain > 0) measuredDrain else DEFAULT_DRAIN_PER_HOUR
        return ceil(hours(duration) * rate + RESERVE).toInt().coerceIn(1, 100)
    }

    /**
     * What to tell the parent before starting, or null when the device is plugged in, has enough
     * charge, or can't report its battery.
     */
    fun warning(level: Float?, pluggedIn: Boolean, duration: Long, measuredDrain: Double): String? {
        if (pluggedIn || level == null || level < 0) return null
        val percent = (level * 100).roundToInt()
        val need = needed(duration, measuredDrain)
        if (percent >= need) return null
        return "The battery is at $percent%, and lasting until the sun comes up may take about $need%. If it runs out, the screen goes dark. Plug in if you can."
    }

    /**
     * The new drain rate after a session, or null if the session can't teach us anything.
     * Goes up at once but comes down slowly, so one good night doesn't hide a real problem.
     */
    fun learn(receipt: BatteryReceipt, previous: Double): Double? {
        val used = receipt.batteryDelta ?: return null
        if (!receipt.wasUnpluggedOnly || receipt.elapsed < SHORTEST_USEFUL_SESSION) return null
        val rate = (used / hours(receipt.elapsed)).coerceIn(0.5, 20.0)
        return if (previous > rate) (previous + rate) / 2 else rate
    }
}
