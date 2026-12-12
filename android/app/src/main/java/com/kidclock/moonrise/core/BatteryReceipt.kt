package com.kidclock.moonrise.core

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

/** The morning "battery efficiency receipt" shown after the parent unlocks. */
data class BatteryReceipt(
    val elapsed: Long,
    /** Whole percentage points used, or null when unknown. */
    val batteryDelta: Int?,
    val wasUnpluggedOnly: Boolean,
) {
    val text: String
        get() {
            val cycle = "Sleep Cycle: ${DurationText.short(elapsed)}"
            return if (wasUnpluggedOnly && batteryDelta != null) {
                "$cycle • Battery used: $batteryDelta% (Eco-OLED)"
            } else {
                "$cycle • Eco-OLED Active (Zero Blue Light)"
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
