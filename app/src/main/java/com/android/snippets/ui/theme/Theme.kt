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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.core.view.WindowCompat
import com.android.snippets.data.preferences.UserPreferencesRepository
import com.android.snippets.model.ThemePreference

val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalAppFontFamily = staticCompositionLocalOf<FontFamily> { GoogleSans }
val LocalAppBarFontFamily = staticCompositionLocalOf<FontFamily> { GoogleSansAppBar }
val LocalHapticFeedbackEnabled = staticCompositionLocalOf { true }

private val LightColorScheme = lightColorScheme()
private val DarkColorScheme = darkColorScheme()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SnippetsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+ (API 31+)
    dynamicColor: Boolean = true,
    motionScheme: MotionScheme = MotionScheme.expressive(),
    useSystemFont: Boolean? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val resolvedUseSystemFont = useSystemFont ?: if (view.isInEditMode) {
        false
    } else {
        val repo = remember(context) { UserPreferencesRepository.getInstance(context) }
        repo.useSystemFontFlow.collectAsState(initial = repo.getCachedUseSystemFontSync()).value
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
    val appFontFamily = if (resolvedUseSystemFont) FontFamily.Default else GoogleSans
    val appBarFontFamily = if (resolvedUseSystemFont) FontFamily.Default else GoogleSansAppBar
    val typography = if (resolvedUseSystemFont) SystemTypography else Typography

    val colorScheme = remember(context, darkTheme, dynamicColor) {
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> DarkColorScheme
            else      -> LightColorScheme
        }
    }

    if (!view.isInEditMode) {
        val activity = (view.context as? ComponentActivity) ?: (context as? ComponentActivity)
        if (activity != null && activity !is com.android.snippets.ui.MemoryActivity) {
            val argbColor = colorScheme.surfaceContainer.toArgb()
            LaunchedEffect(activity, darkTheme, argbColor) {
                val window = activity.window
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }

                window.setBackgroundDrawable(ColorDrawable(argbColor))

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val taskDesc = ActivityManager.TaskDescription.Builder()
                        .setBackgroundColor(argbColor)
                        .build()
                    activity.setTaskDescription(taskDesc)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val taskDesc = ActivityManager.TaskDescription.Builder()
                        .setPrimaryColor(argbColor)
                        .build()
                    activity.setTaskDescription(taskDesc)
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalAppFontFamily provides appFontFamily,
        LocalAppBarFontFamily provides appBarFontFamily,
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
        if (theme.resolveAttribute(com.google.android.material.R.attr.colorSurfaceContainer, typedValue, true)) {
            typedValue.data
        } else null
    } ?: return

    window.setBackgroundDrawable(ColorDrawable(color))

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val taskDesc = ActivityManager.TaskDescription.Builder()
            .setBackgroundColor(color)
            .build()
        setTaskDescription(taskDesc)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val taskDesc = ActivityManager.TaskDescription.Builder()
            .setPrimaryColor(color)
            .build()
        setTaskDescription(taskDesc)
    }
}

fun getAppColorScheme(context: android.content.Context, isDark: Boolean = false): ColorScheme {
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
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
