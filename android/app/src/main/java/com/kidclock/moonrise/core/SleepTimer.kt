package com.kidclock.moonrise.core

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** The sleep timer that turns the lullaby or noise off by itself, fading out over the last 30 seconds. */
data class SleepTimer(val start: Long, val minutes: Int) {
    val end: Long get() = start + minutes * 60_000L

    fun remainingMs(now: Long): Long = max(0L, end - now)
    fun isFinished(now: Long): Boolean = remainingMs(now) <= 0

    /** 1 while playing normally, then down to 0 across the final fade. */
    fun volumeFactor(now: Long): Double {
        val fade = min(FADE_MS, minutes * 60_000L).toDouble()
        return min(1.0, max(0.0, remainingMs(now) / fade))
    }

    companion object {
        /** Choices offered to the parent, in minutes. 0 means "keep playing". */
        val OPTIONS = listOf(0, 5, 10, 15, 30, 60)
        const val FADE_MS = 30_000L

        fun label(minutes: Int): String = when (minutes) {
            0 -> "Off"
            60 -> "1 h"
            else -> "$minutes min"
        }

        /** "12:05" for the countdown shown on the parent screen. */
        fun countdown(ms: Long): String {
            val s = ceil(ms / 1000.0).toInt()
            return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
        }
    }
}
