package com.android.snippets.ui.util

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Provides the current [WindowSizeClass] to descendant composables so layouts can adapt
 * dynamically to tablets, unfolded foldables, split-screen windows, and resizes.
 */
val LocalWindowSizeClass = compositionLocalOf<WindowSizeClass?> { null }

/**
 * True when the app window has enough width and height to place primary navigation in a
 * side [androidx.compose.material3.WideNavigationRail] instead of a bottom navigation bar.
 *
 * Keeps the bottom bar on compact widths (phones, cover displays, narrow split-screen) and
 * compact heights (phones in landscape / tabletop posture), matching Material 3 adaptive guidance.
 */
val WindowSizeClass?.shouldUseNavigationRail: Boolean
    get() = this != null &&
        widthSizeClass != WindowWidthSizeClass.Compact &&
        heightSizeClass != WindowHeightSizeClass.Compact

/**
 * Number of staggered grid columns for photo feeds based on the current window width class.
 */
val WindowSizeClass?.feedColumnCount: Int
    get() = when (this?.widthSizeClass) {
        WindowWidthSizeClass.Expanded -> 3
        WindowWidthSizeClass.Medium -> 2
        else -> 1
    }

/**
 * Responsive height for monthly Shots carousels so thumbnails scale comfortably on larger screens.
 */
val WindowSizeClass?.shotCarouselHeight: Dp
    get() = when (this?.widthSizeClass) {
        WindowWidthSizeClass.Expanded -> 280.dp
        WindowWidthSizeClass.Medium -> 240.dp
        else -> 205.dp
    }

/**
 * Constrains readable content (forms, settings, segmented lists) to [maxWidth] and centers it
 * horizontally on tablets and unfolded foldables while preserving full width on compact screens.
 */
fun Modifier.adaptiveContentWidth(
    maxWidth: Dp = 720.dp
): Modifier = this
    .fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = maxWidth)
