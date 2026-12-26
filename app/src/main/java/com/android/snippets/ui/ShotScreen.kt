package com.android.snippets.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.android.snippets.MainActivity
import com.android.snippets.model.ShotScrollDirection
import com.android.snippets.model.ThemePreference
import com.android.snippets.ui.components.ShotPageContent
import com.android.snippets.ui.components.ShotPlaybackPrefs
import com.android.snippets.ui.components.modals.SaveShareFormatDialog
import com.android.snippets.ui.theme.getAppColorScheme
import com.android.snippets.ui.util.PhotoCardExporter
import com.android.snippets.ui.util.rememberSpringHorizontalOverscrollEffect
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.android.snippets.viewmodel.ShotsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun ShotScreen(
    viewModel: ShotsViewModel,
    playlistKey: String? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val activity = context as? ComponentActivity
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    val shots = remember(viewModel.activeShotsSnapshot, viewModel.currentPhoto) {
        viewModel.activeShotsSnapshot.ifEmpty { listOfNotNull(viewModel.currentPhoto) }
    }

    if (shots.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 3.dp
            )
        }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = viewModel.currentShotIndex.coerceIn(0, (shots.size - 1).coerceAtLeast(0)),
        pageCount = { shots.size }
    )
    val isVerticalScroll = viewModel.shotScrollDirection == ShotScrollDirection.VERTICAL
    val horizontalOverscrollEffect = rememberSpringHorizontalOverscrollEffect(pagerState = pagerState)
    val verticalOverscrollEffect = rememberSpringVerticalOverscrollEffect(pagerState = pagerState)
    LaunchedEffect(pagerState.settledPage) {
        viewModel.currentShotIndex = pagerState.settledPage
    }
    val photo = shots[pagerState.currentPage.coerceIn(0, shots.lastIndex)]

    val isDarkTheme = when (viewModel.themePreference) {
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    LaunchedEffect(isDarkTheme) {
        activity?.window?.let { window ->
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.isAppearanceLightStatusBars = false
        }
    }

    DisposableEffect(isDarkTheme) {
        onDispose {
            activity?.window?.let { window ->
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = !isDarkTheme
            }
        }
    }

    var isOpening by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(400)
        isOpening = false
    }
    val isOpeningTransition = isOpening

    val uiAlpha by animateFloatAsState(
        targetValue = if (isOpeningTransition) 0f else 1f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "uiAlpha"
    )

    var isMarkedViewed by remember(photo.id) { mutableStateOf(photo.isViewed) }
    var isPaused by remember(photo.id) { mutableStateOf(false) }
    val shouldAnimateSpin = !isPaused && !isOpeningTransition

    val rotationAngleState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(shouldAnimateSpin) {
        if (shouldAnimateSpin) {
            var lastTime = withFrameNanos { it }
            while (true) {
                withFrameNanos { frameTime ->
                    val deltaMs = (frameTime - lastTime) / 1_000_000f
                    lastTime = frameTime
                    rotationAngleState.floatValue =
                        (rotationAngleState.floatValue + deltaMs * (360f / 60000f)) % 360f
                }
            }
        }
    }

    val currentShotProgressState = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(pagerState.settledPage, isOpeningTransition) {
        if (!isOpeningTransition) {
            val activePhoto = shots[pagerState.settledPage.coerceIn(0, shots.lastIndex)]
            if (playlistKey != null) {
                ShotPlaybackPrefs.setLastShotId(context, playlistKey, activePhoto.id)
            }
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            currentShotProgressState.floatValue = 0f

            var lastTime = 0L
            while (currentShotProgressState.floatValue < 1f && !isOpeningTransition) {
                withFrameNanos { frameTime ->
                    if (!isPaused && !isOpeningTransition) {
                        if (lastTime != 0L) {
                            val deltaSec = ((frameTime - lastTime) / 1_000_000_000f).coerceAtMost(0.05f)
                            currentShotProgressState.floatValue =
                                (currentShotProgressState.floatValue + deltaSec / 10f).coerceAtMost(1f)
                        }
                    }
                    lastTime = frameTime
                }
            }
            if (currentShotProgressState.floatValue >= 1f && !isOpeningTransition) {
                if (!isMarkedViewed) {
                    isMarkedViewed = true
                    viewModel.onShotViewed(activePhoto.id)
                }
                if (pagerState.settledPage + 1 < shots.size) {
                    pagerState.animateScrollToPage(pagerState.settledPage + 1)
                } else {
                    if (playlistKey != null) {
                        ShotPlaybackPrefs.clearLastShotId(context, playlistKey)
                    }
                    backDispatcher?.onBackPressed()
                        ?: activity?.onBackPressedDispatcher?.onBackPressed()
                        ?: activity?.finish()
                }
            }
        }
    }

    val shotColorScheme = remember(context, viewModel.useDynamicColors) {
        getAppColorScheme(context, isDark = false, dynamicColors = viewModel.useDynamicColors)
    }
    val coroutineScope = rememberCoroutineScope()
    var pendingSharePhoto by remember { mutableStateOf<com.android.snippets.model.Photo?>(null) }

    LaunchedEffect(photo.id, photo.isPublic) {
        if (photo.isPublic) {
            viewModel.checkShotLiked(photo.id)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
            .graphicsLayer { clip = true }
            .pointerInput(photo.id) {
                detectTapGestures(
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        isPaused = !isPaused
                    }
                )
            }
    ) {
        val renderShotPage: @Composable (Int) -> Unit = { page ->
            val pagePhoto = shots[page]
            ShotPageContent(
                photo = pagePhoto,
                isCurrentPage = page == pagerState.currentPage,
                isOpeningTransition = isOpeningTransition,
                uiAlpha = uiAlpha,
                progressProvider = { currentShotProgressState.floatValue },
                rotationAngleProvider = { rotationAngleState.floatValue },
                shotColorScheme = shotColorScheme,
                useDynamicColors = viewModel.useDynamicColors,
                profileName = viewModel.profileName,
                profilePhotoUri = viewModel.profilePhotoUri,
                isFavorited = pagePhoto.id in viewModel.favoritedShotIds,
                onFavoriteClick = {
                    viewModel.toggleShotLike(pagePhoto.id)
                },
                onCopyAllClick = {
                    val copiedText = listOfNotNull(
                        pagePhoto.name?.trim()?.takeIf { it.isNotBlank() },
                        pagePhoto.locationName?.trim()?.takeIf { it.isNotBlank() }
                    ).joinToString("\n")
                    if (copiedText.isNotBlank()) {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Shot details", copiedText))
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Nothing to copy", Toast.LENGTH_SHORT).show()
                    }
                },
                onShareClick = {
                    isPaused = true
                    pendingSharePhoto = pagePhoto
                },
                onCookieClick = {
                    val intent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra("open_photo_id", pagePhoto.id)
                    }
                    context.startActivity(intent)
                    activity?.finish()
                }
            )
        }
        if (isVerticalScroll) {
            VerticalPager(
                state = pagerState,
                overscrollEffect = verticalOverscrollEffect,
                pageSpacing = 4.dp,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                renderShotPage(page)
            }
        } else {
            HorizontalPager(
                state = pagerState,
                overscrollEffect = horizontalOverscrollEffect,
                pageSpacing = 4.dp,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                renderShotPage(page)
            }
        }

        pendingSharePhoto?.let { shareTarget ->
            SaveShareFormatDialog(
                isShare = true,
                requestKey = shareTarget.id,
                onConfirm = { format ->
                    pendingSharePhoto = null
                    isPaused = false
                    coroutineScope.launch {
                        PhotoCardExporter.sharePhotoCard(
                            context = context,
                            photo = shareTarget,
                            pureSnippets = shareTarget.snippets,
                            isDark = isDarkTheme,
                            bgColor = if (isDarkTheme) android.graphics.Color.BLACK else android.graphics.Color.WHITE,
                            format = format
                        )
                    }
                },
                onDismiss = {
                    pendingSharePhoto = null
                    isPaused = false
                }
            )
        }
    }
}
