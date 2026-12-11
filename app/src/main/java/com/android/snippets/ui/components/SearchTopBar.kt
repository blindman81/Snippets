package com.android.snippets.ui.components

import android.os.Build
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExpandedFullScreenContainedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarColors
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarState
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.flow.first

/**
 * Pinned search header containing the Material 3 [SearchBar] and [SecondaryTabRow]
 * for switching between filter tabs while content scrolls underneath.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchTopBar(
    searchBarState: SearchBarState,
    searchBarColors: SearchBarColors,
    searchInputField: @Composable (Modifier, MutableInteractionSource?) -> Unit,
    searchTabs: List<FilterPhotoTab>,
    selectedSearchTab: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        SearchBar(
            state = searchBarState,
            inputField = { searchInputField(Modifier, null) },
            colors = searchBarColors,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(SearchBarDefaults.windowInsets)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
        val baseMotionScheme = MaterialTheme.motionScheme
        val tabIndicatorMotionScheme = remember(baseMotionScheme) {
            object : MotionScheme by baseMotionScheme {
                override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
                    baseMotionScheme.fastSpatialSpec()
            }
        }
        MaterialTheme(motionScheme = tabIndicatorMotionScheme) {
            SecondaryTabRow(
                selectedTabIndex = selectedSearchTab,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.primary,
                divider = {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            ) {
                searchTabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedSearchTab == index,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onTabSelected(index)
                        },
                        text = {
                            Text(
                                text = tab.label,
                                fontFamily = LocalAppFontFamily.current,
                                fontWeight = if (selectedSearchTab == index) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }
    }
}

/**
 * Full-screen contained search layout wrapping [ExpandedFullScreenContainedSearchBar],
 * managing dialog window insets, focus, and IME visibility after the expand transition.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchContainedLayout(
    searchBarState: SearchBarState,
    searchBarColors: SearchBarColors,
    searchInputField: @Composable (Modifier, MutableInteractionSource?) -> Unit,
    isSearchExpanded: Boolean,
    expandSearchBarTrigger: Int,
    suppressAutoKeyboardOnExpand: Boolean,
    onSuppressAutoKeyboardConsumed: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val expandedSearchFocusRequester = remember { FocusRequester() }
    val expandedSearchInteractionSource = remember { MutableInteractionSource() }

    ExpandedFullScreenContainedSearchBar(
        state = searchBarState,
        inputField = {
            searchInputField(
                Modifier.focusRequester(expandedSearchFocusRequester),
                expandedSearchInteractionSource
            )
        },
        colors = searchBarColors,
        windowInsets = {
            WindowInsets.systemBars.union(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        }
    ) {
        val dialogView = LocalView.current
        val dialogFocusManager = LocalFocusManager.current
        val dialogKeyboardController = LocalSoftwareKeyboardController.current
        val isDark = LocalIsDarkTheme.current

        LaunchedEffect(isSearchExpanded, expandSearchBarTrigger) {
            if (isSearchExpanded) {
                if (suppressAutoKeyboardOnExpand) {
                    onSuppressAutoKeyboardConsumed()
                    withFrameNanos { }
                    dialogFocusManager.clearFocus(force = true)
                    dialogKeyboardController?.hide()
                } else {
                    // Wait for the expand animation to finish before raising the IME so keyboard
                    // inflation and inset changes do not drop frames mid-transition.
                    snapshotFlow { !searchBarState.isAnimating }.first { it }
                    withFrameNanos { }
                    val fieldFocused = try {
                        expandedSearchFocusRequester.requestFocus()
                    } catch (_: Exception) {
                        false
                    }
                    if (fieldFocused) {
                        withFrameNanos { }
                        dialogKeyboardController?.show()
                    }
                }
            }
        }
        LaunchedEffect(expandedSearchInteractionSource) {
            expandedSearchInteractionSource.interactions.collect { interaction ->
                if (interaction is PressInteraction.Press && isSearchExpanded) {
                    expandedSearchFocusRequester.requestFocus()
                    withFrameNanos { }
                    dialogKeyboardController?.show()
                }
            }
        }
        LaunchedEffect(dialogView, isDark) {
            val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
            if (dialogWindow != null) {
                WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    dialogWindow.isNavigationBarContrastEnforced = false
                }
                @Suppress("DEPRECATION")
                dialogWindow.navigationBarColor = android.graphics.Color.TRANSPARENT
                val controller = WindowCompat.getInsetsController(dialogWindow, dialogWindow.decorView)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }

        content()
    }
}
