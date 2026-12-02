package com.android.snippets.ui.util

import androidx.compose.runtime.mutableStateOf

/**
 * Global controller that tracks whether Haze backdrop blur effects are enabled.
 * Controlled by the "Reduce blur effects" setting (off by default).
 */
object HazeBlurController {
    private val _reduceBlurEffects = mutableStateOf(false)
    var reduceBlurEffects: Boolean
        get() = _reduceBlurEffects.value
        set(value) {
            if (_reduceBlurEffects.value != value) {
                _reduceBlurEffects.value = value
            }
        }

    val isHazeEnabled: Boolean
        get() = !_reduceBlurEffects.value
}
