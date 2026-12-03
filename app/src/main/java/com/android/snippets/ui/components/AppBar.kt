package com.android.snippets.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.android.snippets.ui.theme.GoogleSansFlexRound
import com.android.snippets.ui.theme.titleEmphasized
import com.android.snippets.ui.util.HazeBlurController
import com.android.snippets.ui.util.Motion
import com.android.snippets.viewmodel.SnippetsViewModel
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

@Composable
fun AppBar(
    viewModel: SnippetsViewModel? = null,
    title: String? = null,
    subtext: String? = null,
    onNavigationClick: () -> Unit,
    navigationIcon: ImageVector = Icons.Rounded.Menu,
    isSpinning: Boolean = true,
    isScrolled: Boolean = false,
    showNavigationIcon: Boolean = true,
    leftAlignTitle: Boolean = true,
    titleIcon: ImageVector? = null,
    forceTransparentBackground: Boolean = false,
    showDividerOnScroll: Boolean = true,
    scrolledColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    dividerColor: Color = MaterialTheme.colorScheme.outlineVariant,
    enableBlur: Boolean = false,
    hazeState: HazeState? = LocalHazeState.current,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    val effectiveEnableBlur = enableBlur && HazeBlurController.isHazeEnabled
    
    val scrollProgress by animateFloatAsState(
        targetValue = if (isScrolled) 1f else 0f,
        animationSpec = Motion.MediumFade,
        label = "headerScrollProgress"
    )

    val blurRadius by animateDpAsState(
        targetValue = if (isScrolled && effectiveEnableBlur) 20.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "app_bar_blur_radius"
    )

    val baseScrolledColor = if (effectiveEnableBlur) scrolledColor.copy(alpha = 0.85f) else scrolledColor
    val headerColor = if (forceTransparentBackground) {
        Color.Transparent
    } else {
        lerp(
            MaterialTheme.colorScheme.surfaceContainer,
            baseScrolledColor,
            scrollProgress
        )
    }

    val isHazeActive = effectiveEnableBlur && hazeState != null && blurRadius > 0.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val appBarHazeStyle = remember(headerColor, blurRadius) {
        HazeStyle(
            tint = HazeTint(headerColor),
            blurRadius = blurRadius,
            noiseFactor = HazeDefaults.noiseFactor
        )
    }
    
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(1f)
            .then(
                if (isHazeActive && hazeState != null) {
                    Modifier.hazeEffect(state = hazeState, style = appBarHazeStyle)
                } else {
                    Modifier.background(headerColor)
                }
            ),
        color = Color.Transparent,
        shape = RectangleShape,
        tonalElevation = 0.dp
    ) {
        CompositionLocalProvider(
            LocalIsOnBlurredSurface provides isHazeActive
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .statusBarsPadding()
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Navigation Button
                if (showNavigationIcon) {
                    Cookiebutton(
                        onClick = {
                            focusManager.clearFocus()
                            onNavigationClick()
                        },
                        icon = navigationIcon,
                        contentDescription = "Navigation",
                        isSpinning = isSpinning
                    )
                    if (leftAlignTitle) {
                        Spacer(modifier = Modifier.width(16.dp))
                    }
                } else if (leftAlignTitle) {
                    Spacer(modifier = Modifier.width(8.dp))
                }
                
                // Centered Title Text
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = if (leftAlignTitle) Alignment.CenterStart else Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        val icon = if (titleIcon != null) {
                            titleIcon
                        } else if (viewModel != null && title != null) {
                            if (viewModel.userBoxes.any { it.equals(title, ignoreCase = true) }) {
                                viewModel.getBoxIcon(title)
                            } else {
                                null
                            }
                        } else {
                            null
                        }

                        if (icon != null) {
                            if (icon is String) {
                                Text(
                                    text = icon,
                                    style = titleEmphasized,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            } else if (icon is ImageVector) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                            } else if (icon is Int) {
                                Icon(
                                    painter = painterResource(id = icon),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                            }
                        }

                        Column(
                            horizontalAlignment = if (leftAlignTitle) Alignment.Start else Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = title ?: "",
                                style = titleEmphasized,
                                fontFamily = GoogleSansFlexRound,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!subtext.isNullOrBlank()) {
                                Text(
                                    text = subtext,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = GoogleSansFlexRound
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                
                // Right actions
                Row(
                    modifier = Modifier.widthIn(min = 56.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (actions != @Composable {}) {
                        Spacer(modifier = Modifier.width(8.dp))
                        actions()
                    }
                }
            }
            
            // Show progress if searching or filtering
            if (viewModel?.isSearching == true || viewModel?.isFiltering == true) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .align(Alignment.BottomCenter),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Transparent
                )
            } else if (isScrolled && !forceTransparentBackground && showDividerOnScroll) {
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    thickness = 0.5.dp,
                    color = dividerColor
                )
            }
        }
        }
    }
}

private val LargeFlexibleAppBarCollapsedHeight = 84.dp
private val LargeFlexibleAppBarExpandedHeightWithoutSubtitle = 160.dp
private val LargeFlexibleAppBarExpandedHeightWithSubtitle = 184.dp

/**
 * Material 3 Expressive large flexible top app bar styled for Snippets screens,
 * pairing [LargeFlexibleTopAppBar] with a spinning [Cookiebutton] back navigation button.
 */
@Composable
fun LargeFlexibleAppBar(
    title: String,
    onNavigationClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigationIcon: ImageVector = Icons.AutoMirrored.Rounded.ArrowBack,
    navigationContentDescription: String = "Back",
    isSpinning: Boolean = true,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    scrollableState: ScrollableState? = null,
    showDividerOnScroll: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    scrolledContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    dividerColor: Color = MaterialTheme.colorScheme.outlineVariant,
    titleHorizontalAlignment: Alignment.Horizontal = Alignment.Start,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    val hasSubtitle = !subtitle.isNullOrBlank()
    val expandedHeight = if (hasSubtitle) {
        LargeFlexibleAppBarExpandedHeightWithSubtitle
    } else {
        LargeFlexibleAppBarExpandedHeightWithoutSubtitle
    }
    val isContentScrolled by remember(scrollBehavior, scrollableState) {
        derivedStateOf {
            scrollableState?.canScrollBackward
                ?: ((scrollBehavior?.state?.overlappedFraction ?: 0f) > 0.01f)
        }
    }
    val appBarContainerColor by animateColorAsState(
        targetValue = if (isContentScrolled) scrolledContainerColor else containerColor,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "large_flexible_app_bar_container_color"
    )
    val dividerAlpha by animateFloatAsState(
        targetValue = if (showDividerOnScroll && isContentScrolled) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "large_flexible_app_bar_divider_alpha"
    )

    Box(modifier = modifier) {
        LargeFlexibleTopAppBar(
            title = {
                Text(
                    text = title,
                    fontFamily = GoogleSansFlexRound,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            modifier = Modifier.fillMaxWidth(),
            subtitle = subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                {
                    Text(
                        text = sub,
                        fontFamily = GoogleSansFlexRound,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            navigationIcon = {
                Box(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp)
                ) {
                    Cookiebutton(
                        onClick = {
                            focusManager.clearFocus()
                            onNavigationClick()
                        },
                        icon = navigationIcon,
                        contentDescription = navigationContentDescription,
                        isSpinning = isSpinning,
                        size = 56.dp
                    )
                }
            },
            actions = actions,
            titleHorizontalAlignment = titleHorizontalAlignment,
            collapsedHeight = LargeFlexibleAppBarCollapsedHeight,
            expandedHeight = expandedHeight,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = appBarContainerColor,
                scrolledContainerColor = appBarContainerColor,
                navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                subtitleContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            scrollBehavior = scrollBehavior
        )

        if (dividerAlpha > 0.001f) {
            HorizontalDivider(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = dividerAlpha },
                thickness = 0.5.dp,
                color = dividerColor
            )
        }
    }
}

/**
 * Remembers a [TopAppBarScrollBehavior] for [LargeFlexibleAppBar] that starts collapsed by default
 * and expands when the user scrolls down past the top of the content.
 */
@Composable
fun rememberCollapsedLargeFlexibleTopAppBarScrollBehavior(
    hasSubtitle: Boolean = false
): TopAppBarScrollBehavior {
    val expandedHeight = if (hasSubtitle) {
        LargeFlexibleAppBarExpandedHeightWithSubtitle
    } else {
        LargeFlexibleAppBarExpandedHeightWithoutSubtitle
    }
    val initialHeightOffsetPx = with(LocalDensity.current) {
        -(expandedHeight - LargeFlexibleAppBarCollapsedHeight).toPx()
    }
    val topAppBarState = rememberTopAppBarState(
        initialHeightOffsetLimit = initialHeightOffsetPx,
        initialHeightOffset = initialHeightOffsetPx
    )
    var didSnapInitialLimit by rememberSaveable { mutableStateOf(false) }

    // If font scaling expands the bottom row beyond its token height on first layout,
    // snap heightOffset once to match the measured limit so the bar remains collapsed.
    LaunchedEffect(topAppBarState.heightOffsetLimit) {
        if (!didSnapInitialLimit &&
            topAppBarState.heightOffsetLimit < 0f &&
            topAppBarState.heightOffsetLimit > -Float.MAX_VALUE / 2f
        ) {
            topAppBarState.heightOffset = topAppBarState.heightOffsetLimit
            didSnapInitialLimit = true
        }
    }

    return TopAppBarDefaults.exitUntilCollapsedScrollBehavior(state = topAppBarState)
}


