package com.android.snippets.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.theme.LocalAppBarFontFamily
import com.android.snippets.ui.theme.LocalAppFontFamily

/**
 * Material 3 Expressive small flexible top app bar styled for Snippets screens,
 * wrapping [TopAppBar] with optional subtitle and [M3IconButton] navigation.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SmallFlexibleAppBar(
    title: String,
    onNavigationClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigationIcon: ImageVector = Icons.AutoMirrored.Rounded.ArrowBack,
    navigationContentDescription: String = "Back",
    scrollBehavior: TopAppBarScrollBehavior? = null,
    scrollableState: ScrollableState? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    scrolledContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    titleHorizontalAlignment: Alignment.Horizontal = Alignment.Start,
    subtitleFontWeight: FontWeight? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    val trimmedSubtitle = subtitle?.takeIf { it.isNotBlank() }
    val isContentScrolled by remember(scrollBehavior, scrollableState) {
        derivedStateOf {
            scrollableState?.canScrollBackward
                ?: ((scrollBehavior?.state?.overlappedFraction ?: 0f) > 0.01f)
        }
    }
    val appBarContainerColor by animateColorAsState(
        targetValue = if (isContentScrolled) scrolledContainerColor else containerColor,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "small_flexible_app_bar_container_color"
    )
    val colors = TopAppBarDefaults.topAppBarColors(
        containerColor = appBarContainerColor,
        scrolledContainerColor = appBarContainerColor,
        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        subtitleContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val titleContent: @Composable () -> Unit = {
        Text(
            text = title,
            fontFamily = LocalAppBarFontFamily.current,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
    val navigationContent: @Composable () -> Unit = {
        if (onNavigationClick != null) {
            Box(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp)
            ) {
                M3IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        onNavigationClick()
                    },
                    icon = navigationIcon,
                    contentDescription = navigationContentDescription,
                    hapticFeedback = null
                )
            }
        }
    }
    val actionsContent: @Composable RowScope.() -> Unit = {
        Row(
            modifier = Modifier.padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions
        )
    }

    if (trimmedSubtitle != null) {
        TopAppBar(
            title = titleContent,
            subtitle = {
                Text(
                    text = trimmedSubtitle,
                    fontFamily = LocalAppFontFamily.current,
                    fontWeight = subtitleFontWeight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            modifier = modifier.fillMaxWidth(),
            navigationIcon = navigationContent,
            actions = actionsContent,
            titleHorizontalAlignment = titleHorizontalAlignment,
            colors = colors,
            scrollBehavior = scrollBehavior
        )
    } else {
        TopAppBar(
            title = titleContent,
            modifier = modifier.fillMaxWidth(),
            navigationIcon = navigationContent,
            actions = actionsContent,
            colors = colors,
            scrollBehavior = scrollBehavior
        )
    }
}
