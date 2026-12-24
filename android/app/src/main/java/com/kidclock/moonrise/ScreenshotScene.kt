package com.kidclock.moonrise

import android.app.Activity
import android.content.pm.ApplicationInfo
import com.kidclock.moonrise.core.DesignStyle
import com.kidclock.moonrise.core.SleepSchedule

/**
 * Debug builds only: lets the screenshot workflow open the app straight into one screen,
 * e.g. `adb shell am start -n com.kidclock.moonrise/.MainActivity --es scene night`.
 * Release builds aren't debuggable, so the extra is ignored there.
 */
enum class ScreenshotScene {
    HOME, RECEIPT, SOUNDS, PICKER, DISPLAY, NIGHT, WARMUP, MORPH, SUN, DEMO;

    /** A fixed point in a night for the child-facing scenes. */
    fun schedule(now: Long = System.currentTimeMillis()): SleepSchedule? {
        val h = 3_600_000L
        return when (this) {
            NIGHT -> SleepSchedule.night(now - 2 * h, now + 8 * h)
            WARMUP -> SleepSchedule.night(now - 9 * h, now + 15 * 60_000L)
            MORPH -> SleepSchedule.night(now - 10 * h, now - 2_000L)
            SUN -> SleepSchedule.night(now - 11 * h, now - h)
            DEMO -> SleepSchedule.demo(now - 60_000L)
            else -> null
        }
    }

    companion object {
        var current: ScreenshotScene? = null
            private set

        /** `--es style dial` opens the app in that look. */
        var style: DesignStyle? = null
            private set

        /** `--ez charging true` shows the lively screens. */
        var charging = false
            private set

        fun readFrom(activity: Activity) {
            val debuggable = activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
            val name = activity.intent?.getStringExtra("scene") ?: return
            if (!debuggable) return
            current = entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            charging = activity.intent?.getBooleanExtra("charging", false) == true
            style = DesignStyle.fromName(activity.intent?.getStringExtra("style"))
        }
    }
}
