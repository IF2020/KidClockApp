package com.kidclock.moonrise

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.google.android.play.core.review.ReviewManagerFactory
import com.kidclock.moonrise.ui.ParentHomeScreen
import com.kidclock.moonrise.ui.SleepModeScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val app = application as MoonRiseApp
        val settings = app.settings
        val session = app.session
        ScreenshotScene.readFrom(this)
        ScreenshotScene.current?.schedule()?.let(session::showForScreenshot)

        setContent {
            MaterialTheme(colorScheme = MoonRiseColors) {
                Surface(Modifier.fillMaxSize(), color = Color.Black) {
                    Crossfade(targetState = session.schedule, animationSpec = tween(400), label = "mode") { schedule ->
                        if (schedule != null) {
                            SleepModeScreen(schedule, settings, session)
                        } else {
                            ParentHomeScreen(settings, session, requestReview = ::requestReview)
                        }
                    }
                }
            }
        }
    }

    /** Google Play in-app review. Play decides whether to actually show it; failures are ignored. */
    private fun requestReview() {
        val manager = ReviewManagerFactory.create(this)
        manager.requestReviewFlow().addOnCompleteListener { task ->
            if (task.isSuccessful && !isFinishing) manager.launchReviewFlow(this, task.result)
        }
    }
}

private val MoonRiseColors = darkColorScheme(
    primary = Color(0xFFFFB800),
    onPrimary = Color(0xFF2A1A00),
    secondary = Color(0xFFCC6A00),
    background = Color.Black,
    surface = Color.Black,
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1E1E1E),
)
