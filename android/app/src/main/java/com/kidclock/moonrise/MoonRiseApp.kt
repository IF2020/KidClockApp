package com.kidclock.moonrise

import android.app.Application
import android.content.Context
import com.kidclock.moonrise.platform.AppSettings
import com.kidclock.moonrise.platform.SessionController
import com.kidclock.moonrise.platform.SoundPlayer

/** Holds the app-wide settings and session so they survive rotation and activity restarts. */
class MoonRiseApp : Application() {
    lateinit var settings: AppSettings
        private set
    lateinit var session: SessionController
        private set

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("moonrise", Context.MODE_PRIVATE)
        settings = AppSettings(prefs)
        session = SessionController(this, prefs)
        SoundPlayer.init(this)
    }
}
