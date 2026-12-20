package com.android.snippets.ui

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.shapes.cookieShape
import com.ln.android.snippets.R

@Composable
fun PremiumEmptyState(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    cookieSize: Dp = 170.dp,
    iconSize: Dp = 72.dp,
    fillContainer: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val borderStroke = BorderStroke(2.dp, containerColor.copy(alpha = 0.5f))
    val iconContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    val containerModifier = if (fillContainer) {
        modifier
            .fillMaxSize()
            .padding(32.dp)
    } else {
        modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp)
    }

    Column(
        modifier = containerModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(cookieSize),
            contentAlignment = Alignment.Center
        ) {
            val shape = cookieShape()
            if (onClick != null) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onClick()
                    },
                    modifier = Modifier.size(cookieSize),
                    shape = shape,
                    color = containerColor,
                    border = borderStroke,
                    content = iconContent
                )
            } else {
                Surface(
                    modifier = Modifier.size(cookieSize),
                    shape = shape,
                    color = containerColor,
                    border = borderStroke,
                    content = iconContent
                )
            }
        }
    }
}

@Composable
fun EmptyHomeState(
    modifier: Modifier = Modifier
) {
    PremiumEmptyState(
        modifier = modifier,
        icon = ImageVector.vectorResource(R.drawable.ic_box_add)
    )
}

@Composable
fun EmptyBoxState(
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.AddPhotoAlternate,
    onClick: (() -> Unit)? = null
) {
    PremiumEmptyState(
        modifier = modifier,
        icon = icon,
        onClick = onClick
    )
}

@Composable
fun EmptyFilterState(
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.FilterListOff,
    onClick: (() -> Unit)? = null
) {
    PremiumEmptyState(
        modifier = modifier,
        icon = icon,
        onClick = onClick
    )
}

@Composable
fun EmptyLocationState(
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.LocationOff,
    onClick: (() -> Unit)? = null
) {
    PremiumEmptyState(
        modifier = modifier,
        icon = icon,
        fillContainer = false,
        onClick = onClick
    )
}

@Composable
fun EmptyUpdateState(
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Update,
    onClick: (() -> Unit)? = null
) {
    PremiumEmptyState(
        modifier = modifier,
        icon = icon,
        onClick = onClick
    )
}
