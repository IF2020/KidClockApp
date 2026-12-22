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
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.core.view.WindowCompat
import com.kidclock.moonrise.core.DesignStyle
import com.kidclock.moonrise.ui.accent
import com.kidclock.moonrise.ui.fontFamily
import com.kidclock.moonrise.ui.pageColor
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
        ScreenshotScene.style?.let { settings.designStyle = it }

        setContent {
            val style = settings.designStyle
            // Storybook, Sky Journey and Learn the Clock use a light parent screen; Sleep Mode is always dark.
            val light = style.lightParentScreen && session.schedule == null
            val view = LocalView.current
            SideEffect {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
            MaterialTheme(colorScheme = colorsFor(style, light), typography = typographyFor(style.fontFamily)) {
                Surface(Modifier.fillMaxSize(), color = if (session.schedule == null) style.pageColor else Color.Black) {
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

/** Material colours for each look's parent screen. */
private fun colorsFor(style: DesignStyle, light: Boolean): ColorScheme = when {
    style == DesignStyle.CLASSIC -> MoonRiseColors
    light -> lightColorScheme(
        primary = style.accent,
        onPrimary = Color.White,
        background = style.pageColor,
        surface = style.pageColor,
        surfaceContainer = Color.White,
        surfaceContainerHigh = Color(0xFFF7F4EE),
    )
    else -> darkColorScheme(
        primary = style.accent,
        onPrimary = Color(0xFF14102E),
        background = style.pageColor,
        surface = style.pageColor,
        surfaceContainer = if (style == DesignStyle.BUDDY) Color(0xFF34286E) else Color(0xFF141414),
        surfaceContainerHigh = if (style == DesignStyle.BUDDY) Color(0xFF3E3280) else Color(0xFF1E1E1E),
    )
}

/** The default Material type scale in the look's font family. */
private fun typographyFor(family: FontFamily): Typography {
    val t = Typography()
    if (family == FontFamily.Default) return t
    return t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = family),
        displayMedium = t.displayMedium.copy(fontFamily = family),
        displaySmall = t.displaySmall.copy(fontFamily = family),
        headlineLarge = t.headlineLarge.copy(fontFamily = family),
        headlineMedium = t.headlineMedium.copy(fontFamily = family),
        headlineSmall = t.headlineSmall.copy(fontFamily = family),
        titleLarge = t.titleLarge.copy(fontFamily = family),
        titleMedium = t.titleMedium.copy(fontFamily = family),
        titleSmall = t.titleSmall.copy(fontFamily = family),
        bodyLarge = t.bodyLarge.copy(fontFamily = family),
        bodyMedium = t.bodyMedium.copy(fontFamily = family),
        bodySmall = t.bodySmall.copy(fontFamily = family),
        labelLarge = t.labelLarge.copy(fontFamily = family),
        labelMedium = t.labelMedium.copy(fontFamily = family),
        labelSmall = t.labelSmall.copy(fontFamily = family),
    )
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
