package com.android.snippets.ui.theme

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.core.view.WindowCompat
import com.android.snippets.data.preferences.UserPreferencesRepository
import com.android.snippets.model.FontPreference
import com.android.snippets.model.ThemePreference

val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalAppFontFamily = staticCompositionLocalOf<FontFamily> { GoogleSans }
val LocalHapticFeedbackEnabled = staticCompositionLocalOf { true }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0061A4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD1E4FF),
    onPrimaryContainer = Color(0xFF001D36),
    secondary = Color(0xFF535F70),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7E3F7),
    onSecondaryContainer = Color(0xFF101C2B),
    tertiary = Color(0xFF6B5778),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF2DAFF),
    onTertiaryContainer = Color(0xFF251431),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF8F9FF),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF8F9FF),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFDFE2EB),
    onSurfaceVariant = Color(0xFF43474E),
    outline = Color(0xFF73777F),
    outlineVariant = Color(0xFFC3C7CF),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF2E3135),
    inverseOnSurface = Color(0xFFEFF0F7),
    inversePrimary = Color(0xFF9ECAFF),
    surfaceDim = Color(0xFFD8DAE0),
    surfaceBright = Color(0xFFF8F9FF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F3FA),
    surfaceContainer = Color(0xFFECEEF4),
    surfaceContainerHigh = Color(0xFFE6E8EE),
    surfaceContainerHighest = Color(0xFFE0E2E8)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF9ECAFF),
    onPrimary = Color(0xFF003258),
    primaryContainer = Color(0xFF00497D),
    onPrimaryContainer = Color(0xFFD1E4FF),
    secondary = Color(0xFFBBC7DB),
    onSecondary = Color(0xFF253140),
    secondaryContainer = Color(0xFF3B4858),
    onSecondaryContainer = Color(0xFFD7E3F7),
    tertiary = Color(0xFFD6BEE4),
    onTertiary = Color(0xFF3B2948),
    tertiaryContainer = Color(0xFF523F5F),
    onTertiaryContainer = Color(0xFFF2DAFF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF43474E),
    onSurfaceVariant = Color(0xFFC3C7CF),
    outline = Color(0xFF8D9199),
    outlineVariant = Color(0xFF43474E),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFE2E2E9),
    inverseOnSurface = Color(0xFF2E3135),
    inversePrimary = Color(0xFF0061A4),
    surfaceDim = Color(0xFF111318),
    surfaceBright = Color(0xFF37393E),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF282A2F),
    surfaceContainerHighest = Color(0xFF33353A)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SnippetsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+ (API 31+)
    dynamicColor: Boolean? = null,
    motionScheme: MotionScheme = MotionScheme.expressive(),
    fontPreference: FontPreference? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val resolvedDynamicColor = dynamicColor ?: if (view.isInEditMode) {
        true
    } else {
        val repo = remember(context) { UserPreferencesRepository.getInstance(context) }
        repo.userPreferencesFlow.collectAsState(
            initial = com.android.snippets.data.preferences.UserPreferences(
                useDynamicColors = repo.getCachedUseDynamicColorsSync()
            )
        ).value.useDynamicColors
    }
    val resolvedFontPreference = fontPreference ?: if (view.isInEditMode) {
        FontPreference.SYSTEM
    } else {
        val repo = remember(context) { UserPreferencesRepository.getInstance(context) }
        repo.fontPreferenceFlow.collectAsState(initial = repo.getCachedFontPreferenceSync()).value
    }
    val customFontPath = if (view.isInEditMode || resolvedFontPreference != FontPreference.CUSTOM) {
        ""
    } else {
        val repo = remember(context) { UserPreferencesRepository.getInstance(context) }
        repo.customFontPathFlow.collectAsState(initial = repo.getCachedCustomFontPathSync()).value
    }
    val customFontFamily = remember(customFontPath) {
        loadCustomFontFamily(customFontPath)
    }
    val resolvedHapticEnabled = if (view.isInEditMode) {
        true
    } else {
        val repo = remember(context) { UserPreferencesRepository.getInstance(context) }
        repo.hapticFeedbackEnabledFlow.collectAsState(initial = true).value
    }
    val platformHaptic = LocalHapticFeedback.current
    val appHapticFeedback = remember(platformHaptic, resolvedHapticEnabled) {
        if (resolvedHapticEnabled) {
            platformHaptic
        } else {
            object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
            }
        }
    }
    val customTypography = remember(customFontFamily) {
        if (customFontFamily != null) Typography(fontFamily = customFontFamily) else SystemTypography
    }
    val appFontFamily = when (resolvedFontPreference) {
        FontPreference.GOOGLE_SANS_FLEX -> GoogleSans
        FontPreference.ROBOTO_FLEX -> RobotoFlex
        FontPreference.SYSTEM -> FontFamily.Default
        FontPreference.CUSTOM -> customFontFamily ?: FontFamily.Default
    }
    val typography = when (resolvedFontPreference) {
        FontPreference.GOOGLE_SANS_FLEX -> Typography
        FontPreference.ROBOTO_FLEX -> RobotoFlexTypography
        FontPreference.SYSTEM -> SystemTypography
        FontPreference.CUSTOM -> customTypography
    }

    val colorScheme = remember(context, darkTheme, resolvedDynamicColor) {
        when {
            resolvedDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> DarkColorScheme
            else      -> LightColorScheme
        }
    }

    if (!view.isInEditMode) {
        val activity = (view.context as? ComponentActivity) ?: (context as? ComponentActivity)
        if (activity != null && activity !is com.android.snippets.ui.ShotActivity) {
            val argbColor = colorScheme.surface.toArgb()
            LaunchedEffect(activity, darkTheme, argbColor) {
                val window = activity.window
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }

                window.setBackgroundDrawable(ColorDrawable(argbColor))
                activity.applyTaskDescriptionColor(argbColor)
            }
        }
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalAppFontFamily provides appFontFamily,
        LocalHapticFeedback provides appHapticFeedback,
        LocalHapticFeedbackEnabled provides resolvedHapticEnabled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = Shapes,
            motionScheme = motionScheme,
            content = content
        )
    }
}

fun ComponentActivity.configurePredictiveBackTransition(surfaceContainerColor: Int? = null) {
    val color = surfaceContainerColor ?: run {
        val typedValue = android.util.TypedValue()
        if (theme.resolveAttribute(com.google.android.material.R.attr.colorSurface, typedValue, true)) {
            typedValue.data
        } else null
    } ?: return

    window.setBackgroundDrawable(ColorDrawable(color))
    applyTaskDescriptionColor(color)
}

private fun ComponentActivity.applyTaskDescriptionColor(color: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val taskDesc = ActivityManager.TaskDescription.Builder()
            .setBackgroundColor(color)
            .build()
        setTaskDescription(taskDesc)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        @Suppress("DEPRECATION")
        val taskDesc = ActivityManager.TaskDescription(null, 0, color)
        setTaskDescription(taskDesc)
    }
}

fun getAppColorScheme(context: android.content.Context, isDark: Boolean = false, dynamicColors: Boolean? = null): ColorScheme {
    val useDynamicColors = dynamicColors
        ?: UserPreferencesRepository.getInstance(context).getCachedUseDynamicColorsSync()
    return when {
        useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> DarkColorScheme
        else -> LightColorScheme
    }
}

fun applyApplicationNightMode(context: Context, themePreference: ThemePreference) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val targetMode = when (themePreference) {
            ThemePreference.LIGHT -> UiModeManager.MODE_NIGHT_NO
            ThemePreference.DARK -> UiModeManager.MODE_NIGHT_YES
            ThemePreference.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
        }
        uiModeManager?.setApplicationNightMode(targetMode)
    }
}
