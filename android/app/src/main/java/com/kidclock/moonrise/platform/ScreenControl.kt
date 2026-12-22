package com.kidclock.moonrise.platform

import android.app.Activity
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Window-level screen controls: 1% brightness overnight, no screen timeout, hidden system bars,
 * and optional screen pinning so a toddler can't leave the app. Brightness is a per-window
 * override, so it needs no permission and the system setting comes back as soon as we exit.
 */
object ScreenControl {
    const val NIGHT_BRIGHTNESS = 0.01f
    /** Raised slightly once the sun is up so the morning signal is visible in daylight. */
    const val MORNING_BRIGHTNESS = 0.2f

    fun enterSleepMode(activity: Activity, dimHardware: Boolean, pinScreen: Boolean) {
        val window = activity.window
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (dimHardware) setBrightness(activity, NIGHT_BRIGHTNESS)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        if (pinScreen) runCatching { activity.startLockTask() }
    }

    fun setMorning(activity: Activity) {
        val current = activity.window.attributes.screenBrightness
        if (current in 0f..MORNING_BRIGHTNESS) setBrightness(activity, MORNING_BRIGHTNESS)
    }

    fun exitSleepMode(activity: Activity) {
        val window = activity.window
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setBrightness(activity, WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
        runCatching { activity.stopLockTask() }
    }

    private fun setBrightness(activity: Activity, value: Float) {
        val window = activity.window
        window.attributes = window.attributes.apply { screenBrightness = value }
    }
}
