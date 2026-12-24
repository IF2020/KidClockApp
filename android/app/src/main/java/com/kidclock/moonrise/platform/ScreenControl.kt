package com.kidclock.moonrise.platform

import android.app.Activity
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Window-level screen controls: 1% brightness overnight (5% while charging), the panel's slowest refresh rate, no screen timeout, hidden system bars,
 * and optional screen pinning so a toddler can't leave the app. Brightness is a per-window
 * override, so it needs no permission and the system setting comes back as soon as we exit.
 */
object ScreenControl {
    const val NIGHT_BRIGHTNESS = 0.01f
    /** Raised slightly once the sun is up so the morning signal is visible in daylight. */
    const val MORNING_BRIGHTNESS = 0.2f
    /** While charging there is power to spare, but the room should still be dark enough to sleep in. */
    const val LIVELY_NIGHT_BRIGHTNESS = 0.05f
    const val LIVELY_MORNING_BRIGHTNESS = 0.4f

    fun enterSleepMode(activity: Activity, dimHardware: Boolean, pinScreen: Boolean) {
        val window = activity.window
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (dimHardware) setBrightness(activity, NIGHT_BRIGHTNESS)
        setRefreshRate(activity, slowestRefreshRate(activity))
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        if (pinScreen) runCatching { activity.startLockTask() }
    }

    fun setLevel(activity: Activity, morning: Boolean, lively: Boolean) = setBrightness(
        activity,
        if (lively) (if (morning) LIVELY_MORNING_BRIGHTNESS else LIVELY_NIGHT_BRIGHTNESS)
        else (if (morning) MORNING_BRIGHTNESS else NIGHT_BRIGHTNESS),
    )

    /** Hours after the sun came up the phone may lock by itself again. */
    fun setKeepAwake(activity: Activity, on: Boolean) {
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (on) activity.window.addFlags(flag) else activity.window.clearFlags(flag)
    }

    fun exitSleepMode(activity: Activity) {
        val window = activity.window
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setBrightness(activity, WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        setRefreshRate(activity, 0f) // 0 = no preference
        WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
        runCatching { activity.stopLockTask() }
    }

    /** A still picture gains nothing from 90 or 120 Hz. Only rates at the current resolution are considered. */
    @Suppress("DEPRECATION") // Activity.getDisplay() needs API 30; this works on every version we support.
    private fun slowestRefreshRate(activity: Activity): Float {
        val display = activity.windowManager.defaultDisplay
        val mode = display.mode
        return display.supportedModes
            .filter { it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight && it.refreshRate >= 30f }
            .minOfOrNull { it.refreshRate } ?: 0f
    }

    private fun setRefreshRate(activity: Activity, rate: Float) {
        val window = activity.window
        window.attributes = window.attributes.apply { preferredRefreshRate = rate }
    }

    private fun setBrightness(activity: Activity, value: Float) {
        val window = activity.window
        window.attributes = window.attributes.apply { screenBrightness = value }
    }
}
