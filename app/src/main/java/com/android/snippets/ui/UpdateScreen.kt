package com.android.snippets.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.snippets.logic.AppUpdateManager
import com.android.snippets.logic.UpdateDownloadState
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.M3IconButton
import com.android.snippets.ui.components.SectionHeader
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.ln.android.snippets.R
import kotlinx.coroutines.launch

private const val SNIPPETS_GITHUB_URL = "https://github.com/blindman81/Snippets"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UpdateScreen() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)

    val updateState by AppUpdateManager.state.collectAsStateWithLifecycle()
    val fallbackVersion = remember(context) { AppUpdateManager.getCurrentVersionName(context) }
    val currentVersion = updateState.currentVersion.ifBlank { fallbackVersion }
    val latestRelease = updateState.latestRelease
    val isUpdateAvailable = updateState.isUpdateAvailable && latestRelease != null
    val downloadState = updateState.downloadState
    val isDownloading = downloadState is UpdateDownloadState.Downloading

    LaunchedEffect(Unit) {
        if (!updateState.isChecking && !isUpdateAvailable) {
            AppUpdateManager.checkForUpdates(context)
        }
    }

    LaunchedEffect(downloadState) {
        if (downloadState is UpdateDownloadState.Error) {
            Toast.makeText(context, downloadState.message, Toast.LENGTH_SHORT).show()
        }
    }

    val onNavigateBack: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        backDispatcher?.onBackPressed()
            ?: (context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed()
            ?: (context as? ComponentActivity)?.finish()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                SmallFlexibleAppBar(
                    title = if (isUpdateAvailable) {
                        "Snippets ${latestRelease.versionName}"
                    } else {
                        "Snippets $currentVersion".trim()
                    },
                    subtitle = if (isUpdateAvailable) "New update" else null,
                    onNavigationClick = onNavigateBack,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    actions = {
                        if (isUpdateAvailable) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_release_alert_filled),
                                contentDescription = "Update available",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(28.dp)
                            )
                        } else {
                            M3IconButton(
                                onClick = {
                                    val intent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse(SNIPPETS_GITHUB_URL)
                                    )
                                    try {
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        Toast.makeText(
                                            context,
                                            "Unable to open GitHub",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                icon = R.drawable.ic_github,
                                contentDescription = "Open Snippets on GitHub",
                                containerSize = IconButtonDefaults.smallContainerSize(
                                    IconButtonDefaults.IconButtonWidthOption.Uniform
                                ),
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                )
                if (isDownloading) {
                    val rawProgress = downloadState.progress
                    if (rawProgress != null) {
                        val animatedProgress by animateFloatAsState(
                            targetValue = rawProgress,
                            animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
                            label = "update_download_progress"
                        )
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (isUpdateAvailable) {
                val buttonHeight = ButtonDefaults.LargeContainerHeight
                val buttonShapes = ButtonDefaults.shapesFor(buttonHeight)
                val contentPadding = ButtonDefaults.contentPaddingFor(buttonHeight)

                val actionLabel = when (downloadState) {
                    is UpdateDownloadState.Downloading -> "Downloading"
                    is UpdateDownloadState.Downloaded -> "Install"
                    UpdateDownloadState.Idle,
                    is UpdateDownloadState.Error -> "Download"
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onNavigateBack,
                        shapes = buttonShapes,
                        contentPadding = contentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(buttonHeight)
                    ) {
                        Text(
                            text = "Later",
                            style = ButtonDefaults.textStyleFor(buttonHeight).copy(
                                fontFamily = LocalAppFontFamily.current,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            when (downloadState) {
                                is UpdateDownloadState.Downloaded -> {
                                    AppUpdateManager.installApk(context, downloadState.apkFile)
                                }
                                is UpdateDownloadState.Downloading -> Unit
                                UpdateDownloadState.Idle,
                                is UpdateDownloadState.Error -> {
                                    scope.launch {
                                        AppUpdateManager.downloadUpdate(context, latestRelease)
                                    }
                                }
                            }
                        },
                        enabled = !isDownloading,
                        shapes = buttonShapes,
                        contentPadding = contentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(buttonHeight)
                    ) {
                        Text(
                            text = actionLabel,
                            style = ButtonDefaults.textStyleFor(buttonHeight).copy(
                                fontFamily = LocalAppFontFamily.current,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        if (isUpdateAvailable) {
            val changelogItems = remember(latestRelease.changelog) {
                latestRelease.changelog.ifEmpty {
                    listOf("Bug fixes and performance improvements")
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        PaddingValues(
                            top = innerPadding.calculateTopPadding() + 8.dp,
                            bottom = innerPadding.calculateBottomPadding(),
                            start = 16.dp,
                            end = 16.dp
                        )
                    )
            ) {
                SectionHeader(
                    title = "Changelog",
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .verticalScroll(scrollState, overscrollEffect = overscrollEffect),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    changelogItems.forEachIndexed { index, entry ->
                        ExpressiveSegmentedListItem(
                            index = index,
                            count = changelogItems.size,
                            label = entry,
                            labelMaxLines = 6,
                            labelFontWeight = FontWeight.Medium,
                            onClick = null
                        )
                    }
                }
            }
        } else {
            EmptyUpdateState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        }
    }
}
