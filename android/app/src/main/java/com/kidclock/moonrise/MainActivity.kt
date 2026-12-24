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
import com.kidclock.moonrise.ui.hex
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
        ScreenshotScene.current?.schedule()?.let { session.showForScreenshot(it, ScreenshotScene.charging) }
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

/** Material colours for each look's parent screen. Every role a control uses is set, so none falls back to Material's purple. */
private fun colorsFor(style: DesignStyle, light: Boolean): ColorScheme = when (style) {
    DesignStyle.CLASSIC -> darkColors(style, onPrimary = 0x2A1A00, card = 0x141414, raised = 0x1F1D1A, track = 0x33302B,
        text = 0xF2EEE6, muted = 0xB9B3A8, outline = 0x6E685E, selected = 0x4A360A, onSelected = 0xFFE2A3)
    DesignStyle.DIAL -> darkColors(style, onPrimary = 0x201400, card = 0x16171A, raised = 0x202226, track = 0x33363B,
        text = 0xF1F1F2, muted = 0xB0B3B8, outline = 0x666A70, selected = 0x47370F, onSelected = 0xFFE3A8)
    DesignStyle.BUDDY -> darkColors(style, onPrimary = 0x2A1E5C, card = 0x34286E, raised = 0x3E3280, track = 0x51449A,
        text = 0xF5F2FF, muted = 0xC3BAE8, outline = 0x8B7FC4, selected = 0x2F6B62, onSelected = 0xDDF7EC)
    // Sleep Mode is always dark; only the PIN pad and caption show there and they set their own colours.
    else -> if (!light) darkColorScheme(primary = style.accent, background = Color.Black, surface = Color.Black)
    else if (style == DesignStyle.SKY) lightColors(style, raised = 0xF4F6FC, track = 0xD5DCEE,
        text = 0x18213F, muted = 0x525C7C, outline = 0x8A94B2, selected = 0xD5DCF2)
    else lightColors(style, raised = 0xFBF7EF, track = 0xE4DBC9,
        text = 0x26221B, muted = 0x665D4E, outline = 0x978C78, selected = if (style == DesignStyle.CLOCK) 0xD3E0EE else 0xDEDAF0)
}

private fun darkColors(
    style: DesignStyle, onPrimary: Long, card: Long, raised: Long, track: Long,
    text: Long, muted: Long, outline: Long, selected: Long, onSelected: Long,
) = darkColorScheme(
    primary = style.accent, onPrimary = hex(onPrimary),
    primaryContainer = hex(selected), onPrimaryContainer = hex(onSelected),
    secondary = style.accent, secondaryContainer = hex(selected), onSecondaryContainer = hex(onSelected),
    tertiaryContainer = hex(selected), onTertiaryContainer = hex(onSelected),
    background = style.pageColor, onBackground = hex(text), surface = style.pageColor, onSurface = hex(text),
    surfaceVariant = hex(track), onSurfaceVariant = hex(muted),
    surfaceContainer = hex(card), surfaceContainerHigh = hex(raised), surfaceContainerHighest = hex(track),
    outline = hex(outline), outlineVariant = hex(track),
)

private fun lightColors(style: DesignStyle, raised: Long, track: Long, text: Long, muted: Long, outline: Long, selected: Long) = lightColorScheme(
    primary = style.accent, onPrimary = Color.White,
    primaryContainer = hex(selected), onPrimaryContainer = hex(text),
    secondary = style.accent, secondaryContainer = hex(selected), onSecondaryContainer = hex(text),
    tertiaryContainer = hex(selected), onTertiaryContainer = hex(text),
    background = style.pageColor, onBackground = hex(text), surface = style.pageColor, onSurface = hex(text),
    surfaceVariant = hex(track), onSurfaceVariant = hex(muted),
    surfaceContainer = Color.White, surfaceContainerHigh = hex(raised), surfaceContainerHighest = hex(track),
    outline = hex(outline), outlineVariant = hex(track),
)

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
