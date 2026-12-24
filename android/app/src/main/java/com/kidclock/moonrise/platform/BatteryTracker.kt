package com.kidclock.moonrise.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.kidclock.moonrise.core.BatterySnapshot

/**
 * Reads the battery only while Sleep Trainer Mode is active. No polling: the level is read from
 * the system's sticky battery broadcast at the start and end, and a receiver listens for the
 * charger being connected in between.
 */
class BatteryTracker(private val context: Context) {
    private var receiver: BroadcastReceiver? = null

    /** Current level (null if unknown) and whether a charger is attached. */
    fun read(): Pair<Float?, Boolean> {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return null to false
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val fraction = if (level >= 0 && scale > 0) level.toFloat() / scale else null
        return fraction to plugged
    }

    fun begin(now: Long): BatterySnapshot {
        val (level, plugged) = read()
        return BatterySnapshot(level, now, wasUnpluggedOnly = !plugged)
    }

    /** Reports the charger being connected or pulled out during the night. */
    fun watchCharger(onChange: (Boolean) -> Unit) {
        stopWatching()
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = onChange(i.action == Intent.ACTION_POWER_CONNECTED)
        }
        val filter = IntentFilter(Intent.ACTION_POWER_CONNECTED).apply { addAction(Intent.ACTION_POWER_DISCONNECTED) }
        context.registerReceiver(r, filter)
        receiver = r
    }

    /** Current level (null if unknown) and whether a charger is attached now. */
    fun end(): Pair<Float?, Boolean> {
        stopWatching()
        return read()
    }

    private fun stopWatching() {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
    }
}
