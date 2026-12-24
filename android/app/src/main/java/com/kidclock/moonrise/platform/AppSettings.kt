package com.kidclock.moonrise.platform

import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import com.kidclock.moonrise.core.DesignStyle
import com.kidclock.moonrise.core.NightColor
import com.kidclock.moonrise.core.WakeCalculator
import com.kidclock.moonrise.core.nextWakeIsWeekend
import com.kidclock.moonrise.core.SoundCatalog
import com.kidclock.moonrise.core.WakeSound
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Parent settings, saved on the device only (no network, no analytics). Backed by Compose state. */
class AppSettings(private val prefs: SharedPreferences) {
    var weekdayWakeMinutes by intPref("weekdayWakeMinutes", 6 * 60 + 45)
    var weekendWakeMinutes by intPref("weekendWakeMinutes", 7 * 60 + 15)
    var showDigits by boolPref("showDigits", false)
    var starsEnabled by boolPref("starsEnabled", true)
    var starCount by intPref("starCount", 8)
    /** Software dimming of the artwork, 0.01..1. */
    var strokeOpacity by floatPref("strokeOpacity", 0.6f)
    /** Show the richer, moving screens while the device is charging. */
    var livelyWhenCharging by boolPref("livelyWhenCharging", true)
    var nightColor by enumPref("nightColor", NightColor.AMBER)
    var wakeSound by enumPref("wakeSound", WakeSound.SILENT)
    /** Sleep sounds: what to play (a SoundChoice id), the timer, volume, and whether it starts with Sleep Mode. */
    var sleepSoundId by stringPref("sleepSoundID", SoundCatalog.defaultChoice.id)
    var sleepTimerMinutes by intPref("sleepTimerMinutes", 15)
    var sleepVolume by floatPref("sleepVolume", 0.5f)
    var soundWithSleepMode by boolPref("soundWithSleepMode", false)
    var pinEnabled by boolPref("pinEnabled", false)
    var pin by stringPref("parentPIN", "")
    /** Ask Android to pin the app (screen pinning) while Sleep Mode runs. */
    var pinScreen by boolPref("pinScreen", false)
    var efficientMornings by intPref("efficientMornings", 0)
    /** Battery percent per hour measured on this device during past nights. 0 until there is one. */
    var drainPerHour by floatPref("drainPerHour", 0f)
    var reviewRequested by boolPref("reviewRequested", false)
    /** Which look the app uses (Classic, Storybook, Dial, Sky Journey, Sleepy Buddy, Learn the Clock). */
    var designStyle by enumPref("designStyle", DesignStyle.CLASSIC)
    /** Sleepy Buddy's bedtime routine: the steps ticked off (joined with "|"), and the evening they belong to. */
    var routineDone by stringPref("routineDone", "")
    var routineDay by stringPref("routineDay", "")

    /** True when the next wake-up is a Saturday or Sunday morning. */
    val tonightIsWeekend: Boolean
        get() = WakeCalculator.nextWakeIsWeekend(System.currentTimeMillis(), weekdayWakeMinutes, weekendWakeMinutes)

    /** The wake time for the next morning; setting it changes the weekday or weekend time, whichever applies. */
    var tonightWakeMinutes: Int
        get() = if (tonightIsWeekend) weekendWakeMinutes else weekdayWakeMinutes
        set(value) {
            if (tonightIsWeekend) weekendWakeMinutes = value else weekdayWakeMinutes = value
        }

    private fun <T> pref(key: String, read: (SharedPreferences) -> T, write: SharedPreferences.Editor.(T) -> Unit) =
        object : ReadWriteProperty<Any?, T> {
            private val state = mutableStateOf(read(prefs))
            override fun getValue(thisRef: Any?, property: KProperty<*>): T = state.value
            override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
                state.value = value
                prefs.edit().apply { write(value) }.apply()
            }
        }

    private fun intPref(key: String, default: Int) = pref(key, { it.getInt(key, default) }) { putInt(key, it) }
    private fun boolPref(key: String, default: Boolean) = pref(key, { it.getBoolean(key, default) }) { putBoolean(key, it) }
    private fun floatPref(key: String, default: Float) = pref(key, { it.getFloat(key, default) }) { putFloat(key, it) }
    private fun stringPref(key: String, default: String) = pref(key, { it.getString(key, default) ?: default }) { putString(key, it) }
    private inline fun <reified E : Enum<E>> enumPref(key: String, default: E) = pref(
        key,
        { p -> enumValues<E>().firstOrNull { it.name == p.getString(key, null) } ?: default },
    ) { putString(key, it.name) }
}
