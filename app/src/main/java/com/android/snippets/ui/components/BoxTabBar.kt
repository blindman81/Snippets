package com.android.snippets.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.snippets.logic.BoxManager
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.rememberSpringHorizontalOverscrollEffect
import com.android.snippets.viewmodel.SnippetsViewModel
import com.ln.android.snippets.R
import kotlinx.coroutines.launch

@Composable
fun BoxTabBar(
    allTabs: List<String>,
    activeTabTarget: String,
    currentTab: String,
    pageTabs: List<String>,
    pagerState: PagerState,
    viewModel: SnippetsViewModel,
    tabRowScrollState: ScrollState,
    statusBarTop: Dp,
    boxTabBarOffset: Dp = 0.dp,
    boxTabBarAlpha: Float = 1f,
    userBoxes: List<String> = viewModel.userBoxes,
    boxIcons: Map<String, String> = emptyMap(),
    boxNames: Map<String, String> = viewModel.boxNames,
    selectedPhotoCount: Int = viewModel.selectedPhotoIds.size,
    onTabSelected: ((String) -> Unit)? = null,
    onScrollCarouselToTop: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (allTabs.isEmpty()) return

    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val selectedTabIndex = allTabs.indexOf(activeTabTarget).coerceIn(0, allTabs.lastIndex)
    val resolvedBoxIcons = boxIcons.ifEmpty { viewModel.boxIcons }
    val boxIcon = ImageVector.vectorResource(R.drawable.ic_box)
    val boxFilledIcon = ImageVector.vectorResource(R.drawable.ic_box_filled)

    val baseMotionScheme = MaterialTheme.motionScheme
    val tabIndicatorMotionScheme = remember(baseMotionScheme) {
        object : MotionScheme by baseMotionScheme {
            override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
                baseMotionScheme.fastSpatialSpec()
        }
    }
    val tabOverscrollEffect = rememberSpringHorizontalOverscrollEffect(tabRowScrollState)
    val tabOverscrollFactory = remember(tabOverscrollEffect) {
        SingleOverscrollFactory(tabOverscrollEffect)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = statusBarTop)
            .graphicsLayer {
                translationY = boxTabBarOffset.toPx()
                alpha = boxTabBarAlpha
            }
    ) {
        CompositionLocalProvider(LocalOverscrollFactory provides tabOverscrollFactory) {
            MaterialTheme(motionScheme = tabIndicatorMotionScheme) {
                PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                modifier = Modifier.fillMaxWidth(),
                scrollState = tabRowScrollState,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                edgePadding = 16.dp,
                indicator = {
                    TabRowDefaults.PrimaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(selectedTabIndex, matchContentSize = true),
                        width = Dp.Unspecified
                    )
                }
            ) {
                allTabs.forEach { tabName ->
                    key(tabName) {
                        val isSelected = tabName == activeTabTarget
                        val iconOrEmoji = resolveBoxTabIconOrEmoji(
                            tabName = tabName,
                            isSelected = isSelected,
                            boxIcon = boxIcon,
                            boxFilledIcon = boxFilledIcon,
                            editingBoxEmoji = viewModel.editingBoxEmoji,
                            editingEmojiPreview = viewModel.editingEmojiPreview,
                            boxIcons = resolvedBoxIcons
                        )
                        val displayName = BoxManager.getBoxDisplayName(
                            box = tabName,
                            userBoxes = userBoxes,
                            boxNames = boxNames
                        )

                        Tab(
                            selected = isSelected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                val pageIndex = pageTabs.indexOf(tabName)
                                if (pageIndex != -1) {
                                    if (tabName == currentTab) {
                                        onScrollCarouselToTop?.invoke()
                                    } else {
                                        onTabSelected?.invoke(tabName)
                                        scope.launch {
                                            pagerState.animateScrollToPage(pageIndex)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.clip(
                                RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = 4.dp,
                                    bottomEnd = 4.dp
                                )
                            ),
                            selectedContentColor = MaterialTheme.colorScheme.primary,
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            icon = {
                                val tabIcon: @Composable () -> Unit = {
                                    BoxTabButtonIcon(
                                        iconOrEmoji = iconOrEmoji,
                                        isSelected = isSelected,
                                        contentDescription = displayName,
                                        tint = LocalContentColor.current,
                                        boxIcon = boxIcon,
                                        boxFilledIcon = boxFilledIcon,
                                        iconSize = 24.dp,
                                        emojiFontSize = 19.sp
                                    )
                                }
                                if (isSelected && selectedPhotoCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge {
                                                Text(
                                                    text = selectedPhotoCount.toString(),
                                                    fontFamily = LocalAppFontFamily.current,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    ) {
                                        tabIcon()
                                    }
                                } else {
                                    tabIcon()
                                }
                            },
                            text = {
                                Text(
                                    text = displayName,
                                    fontFamily = LocalAppFontFamily.current,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }
        }
    }
}

/**
 * Resolves the icon or emoji for a box tab in [BoxTabBar].
 */
fun resolveBoxTabIconOrEmoji(
    tabName: String,
    isSelected: Boolean,
    boxIcon: ImageVector,
    boxFilledIcon: ImageVector,
    editingBoxEmoji: String? = null,
    editingEmojiPreview: String? = null,
    boxIcons: Map<String, String> = emptyMap()
): Any {
    return when (tabName) {
        "Box", "Home" -> {
            val resolved = BoxManager.getBoxIcon(
                box = "Box",
                editingBoxEmoji = editingBoxEmoji,
                editingEmojiPreview = editingEmojiPreview,
                boxIcons = boxIcons
            )
            if (resolved is String) resolved else if (isSelected) boxFilledIcon else boxIcon
        }
        "Box 1", "Favorites" -> BoxManager.getBoxIcon(
            box = "Box 1",
            editingBoxEmoji = editingBoxEmoji,
            editingEmojiPreview = editingEmojiPreview,
            boxIcons = boxIcons
        )
        else -> BoxManager.getBoxIcon(
            box = tabName,
            editingBoxEmoji = editingBoxEmoji,
            editingEmojiPreview = editingEmojiPreview,
            boxIcons = boxIcons
        )
    }
}

/**
 * Renders a box tab's icon or emoji matching Material 3 tab icon sizing.
 */
@Composable
fun BoxTabButtonIcon(
    iconOrEmoji: Any,
    isSelected: Boolean,
    contentDescription: String,
    tint: Color,
    boxIcon: ImageVector,
    boxFilledIcon: ImageVector,
    iconSize: Dp = 24.dp,
    emojiFontSize: TextUnit = 19.sp
) {
    when (iconOrEmoji) {
        is ImageVector -> Icon(
            imageVector = iconOrEmoji,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = tint
        )
        is Int -> {
            val resId = if (isSelected && (iconOrEmoji == R.drawable.ic_box || iconOrEmoji == R.drawable.ic_box_filled)) {
                R.drawable.ic_box_filled
            } else if (!isSelected && iconOrEmoji == R.drawable.ic_box_filled) {
                R.drawable.ic_box
            } else {
                iconOrEmoji
            }
            Icon(
                painter = painterResource(id = resId),
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize),
                tint = tint
            )
        }
        is String -> if (iconOrEmoji.isNotEmpty() && iconOrEmoji.none { it in 'a'..'z' || it in 'A'..'Z' }) {
            Box(
                modifier = Modifier.size(iconSize),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = iconOrEmoji,
                    fontSize = emojiFontSize
                )
            }
        } else {
            Icon(
                imageVector = if (isSelected) boxFilledIcon else boxIcon,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize),
                tint = tint
            )
        }
        else -> Icon(
            imageVector = if (isSelected) boxFilledIcon else boxIcon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = tint
        )
    }
}

private data class SingleOverscrollFactory(
    private val overscrollEffect: OverscrollEffect
) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = overscrollEffect
}
