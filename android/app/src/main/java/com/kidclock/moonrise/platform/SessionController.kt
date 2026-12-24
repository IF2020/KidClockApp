package com.kidclock.moonrise.platform

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kidclock.moonrise.core.BatteryForecast
import com.kidclock.moonrise.core.BatteryReceipt
import com.kidclock.moonrise.core.BatterySnapshot
import com.kidclock.moonrise.core.SessionKind
import com.kidclock.moonrise.core.SleepSchedule
import com.kidclock.moonrise.core.WakeCalculator

/** Owns the running sleep session (night, nap or demo) and the morning receipt. */
class SessionController(context: Context, private val prefs: SharedPreferences) {
    var schedule by mutableStateOf<SleepSchedule?>(null)
        private set
    /** A charger is attached. Kept up to date while a session runs. */
    var isCharging by mutableStateOf(false)
        private set
    var receipt by mutableStateOf<BatteryReceipt?>(null)
    /** Set when the third efficient morning completes; the parent screen asks for a review. */
    var shouldRequestReview by mutableStateOf(false)

    private val battery = BatteryTracker(context.applicationContext)
    private var snapshot: BatterySnapshot? = null

    init { restore() }

    // Starting

    /** Debug screenshot runs only (see ScreenshotScene): show a moment of a night without recording it. */
    fun showForScreenshot(s: SleepSchedule, charging: Boolean) {
        receipt = null
        isCharging = charging
        schedule = s
    }

    fun startNight(settings: AppSettings, now: Long = System.currentTimeMillis()) =
        begin(SleepSchedule.night(now, nextWake(settings, now)))

    fun nextWake(settings: AppSettings, now: Long = System.currentTimeMillis()): Long =
        WakeCalculator.nextWake(now, settings.weekdayWakeMinutes, settings.weekendWakeMinutes)

    /** A battery warning to show before starting, or null when the charge should last. */
    fun startWarning(settings: AppSettings, duration: Long): String? {
        val (level, pluggedIn) = battery.read()
        return BatteryForecast.warning(level, pluggedIn, duration, settings.drainPerHour.toDouble())
    }

    fun startNap(minutes: Int, now: Long = System.currentTimeMillis()) =
        begin(SleepSchedule.nap(now, minutes * 60_000L))

    fun startDemo(now: Long = System.currentTimeMillis()) {
        receipt = null
        isCharging = battery.read().second
        schedule = SleepSchedule.demo(now)
    }

    private fun begin(newSchedule: SleepSchedule) {
        receipt = null
        isCharging = battery.read().second
        schedule = newSchedule
        snapshot = battery.begin(newSchedule.start)
        watchCharger()
        persist()
    }

    private fun watchCharger() {
        battery.watchCharger { pluggedIn ->
            isCharging = pluggedIn
            if (pluggedIn) {
                snapshot = snapshot?.copy(wasUnpluggedOnly = false)
                persist()
            }
        }
    }

    // Ending

    /** Called after the parent's 3-second hold (or PIN). Builds the battery receipt. */
    fun stop(settings: AppSettings, now: Long = System.currentTimeMillis()) {
        val current = schedule ?: return
        schedule = null
        if (current.kind == SessionKind.DEMO) {
            clearPersisted()
            return
        }
        val (endLevel, pluggedNow) = battery.end()
        snapshot?.let { snap0 ->
            val snap = if (pluggedNow) snap0.copy(wasUnpluggedOnly = false) else snap0
            val r = BatteryReceipt.make(snap, endLevel, now)
            receipt = r
            BatteryForecast.learn(r, settings.drainPerHour.toDouble())?.let { settings.drainPerHour = it.toFloat() }
            val reachedSun = now >= current.wake
            if (current.kind == SessionKind.NIGHT && reachedSun && r.isEfficient) {
                settings.efficientMornings += 1
                if (settings.efficientMornings >= 3 && !settings.reviewRequested) {
                    settings.reviewRequested = true
                    shouldRequestReview = true
                }
            }
        }
        snapshot = null
        clearPersisted()
    }

    /** Demo sessions end by themselves a few seconds after the sun appears. */
    fun finishDemoIfNeeded(now: Long = System.currentTimeMillis()) {
        val s = schedule ?: return
        if (s.kind == SessionKind.DEMO && now >= s.sunUp + 4_000) schedule = null
    }

    // Persistence, so a relaunch in the night (or the OS killing the app) resumes the same session.

    private fun persist() {
        val e = prefs.edit()
        schedule?.let {
            e.putString(K_KIND, it.kind.name).putLong(K_START, it.start).putLong(K_WAKE, it.wake)
                .putLong(K_WARMUP, it.warmup).putLong(K_MORPH, it.morph)
        }
        snapshot?.let {
            e.putFloat(K_LEVEL, it.startLevel ?: -1f).putLong(K_SNAP_START, it.startTimestamp)
                .putBoolean(K_UNPLUGGED, it.wasUnpluggedOnly)
        }
        e.apply()
    }

    private fun clearPersisted() {
        prefs.edit().apply { listOf(K_KIND, K_START, K_WAKE, K_WARMUP, K_MORPH, K_LEVEL, K_SNAP_START, K_UNPLUGGED).forEach(::remove) }.apply()
    }

    private fun restore() {
        val kind = SessionKind.entries.firstOrNull { it.name == prefs.getString(K_KIND, null) }
        val s = kind?.let {
            SleepSchedule(it, prefs.getLong(K_START, 0), prefs.getLong(K_WAKE, 0), prefs.getLong(K_WARMUP, 0), prefs.getLong(K_MORPH, 0))
        }
        if (s == null || s.kind == SessionKind.DEMO || System.currentTimeMillis() >= s.wake + 6 * 3_600_000L) {
            clearPersisted()
            return
        }
        schedule = s
        if (prefs.contains(K_SNAP_START)) {
            val level = prefs.getFloat(K_LEVEL, -1f)
            snapshot = BatterySnapshot(level.takeIf { it >= 0 }, prefs.getLong(K_SNAP_START, s.start), prefs.getBoolean(K_UNPLUGGED, false))
        }
        isCharging = battery.read().second
        watchCharger()
    }

    private companion object {
        const val K_KIND = "activeKind"
        const val K_START = "activeStart"
        const val K_WAKE = "activeWake"
        const val K_WARMUP = "activeWarmup"
        const val K_MORPH = "activeMorph"
        const val K_LEVEL = "snapStartLevel"
        const val K_SNAP_START = "snapStart"
        const val K_UNPLUGGED = "snapUnplugged"
    }
}
