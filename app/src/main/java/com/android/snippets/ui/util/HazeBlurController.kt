package com.android.snippets.ui.util

import androidx.compose.runtime.mutableStateOf

/**
 * Global controller that tracks whether Haze backdrop blur effects are enabled.
 * Controlled by the "Blur effects" setting (off by default, falling back to solid surfaces).
 */
object HazeBlurController {
    private val _blurEffects = mutableStateOf(false)
    var blurEffects: Boolean
        get() = _blurEffects.value
        set(value) {
            if (_blurEffects.value != value) {
                _blurEffects.value = value
            }
        }

    val isHazeEnabled: Boolean
        get() = _blurEffects.value
}
