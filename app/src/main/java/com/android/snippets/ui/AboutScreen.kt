package com.android.snippets.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContactMail
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.snippets.logic.AppUpdateManager
import com.android.snippets.ui.components.*
import com.android.snippets.ui.theme.GoogleSansFlexRound
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.ln.android.snippets.R

private data class AboutItemData(
    val label: String,
    val subtext: String? = null,
    val trailingContent: (@Composable () -> Unit)? = null,
    val onClick: (() -> Unit)? = null
)

private data class LicenseData(
    val name: String,
    val license: String,
    val year: String
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AboutScreen() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val scrollState = rememberScrollState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val updateState by AppUpdateManager.state.collectAsStateWithLifecycle()
    val currentVersionName = remember(context) {
        AppUpdateManager.getCurrentVersionName(context)
    }
    val isUpdateAvailable = updateState.isUpdateAvailable

    val onContactMailClick: () -> Unit = {
        val email = "lnsnippets2026@gmail.com"
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$email")
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            try {
                val fallbackIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:$email")
                }
                context.startActivity(fallbackIntent)
            } catch (e2: Exception) {
                // Fallback if no email client is available
            }
        }
    }

    val aboutItems = remember(context, currentVersionName, isUpdateAvailable) {
        val updateTrailingContent: @Composable () -> Unit = {
            if (isUpdateAvailable) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_release_alert_filled),
                    contentDescription = "Update available",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        listOf(
            AboutItemData(
                label = if (currentVersionName.isNotBlank()) "Snippets $currentVersionName" else "Snippets",
                trailingContent = updateTrailingContent,
                onClick = { context.startActivity(Intent(context, UpdateActivity::class.java)) }
            ),
            AboutItemData(
                label = "Lakshmi Narayana",
                subtext = "UI and UX design ideas",
                trailingContent = {
                    M3IconButton(
                        onClick = onContactMailClick,
                        icon = Icons.Rounded.ContactMail,
                        contentDescription = "Contact Mail"
                    )
                },
                onClick = onContactMailClick
            ),
            AboutItemData(
                label = "Code by Agentic tools",
                subtext = "Antigravity with Codex and Claude sparsely used",
                onClick = {}
            ),
            AboutItemData(
                label = "In development since April 1, 2026",
                onClick = {}
            )
        )
    }

    val licenseItems = remember {
        listOf(
            LicenseData("Android Jetpack & Jetpack Compose", "Apache License 2.0", "2018–2026"),
            LicenseData("Material Components & Material 3", "Apache License 2.0", "2015–2026"),
            LicenseData("Google Material Symbols", "Apache License 2.0", "2020–2026"),
            LicenseData("Kotlin & Kotlinx Coroutines", "Apache License 2.0", "2010–2026"),
            LicenseData("Kotlinx Serialization", "Apache License 2.0", "2017–2026"),
            LicenseData("Dagger Hilt", "Apache License 2.0", "2012–2026"),
            LicenseData("Coil", "Apache License 2.0", "2026"),
            LicenseData("OkHttp", "Apache License 2.0", "2013–2026"),
            LicenseData("Okio", "Apache License 2.0", "2013–2026"),
            LicenseData("AndroidX Graphics Shapes", "Apache License 2.0", "2022–2026"),
            LicenseData("AndroidX Room", "Apache License 2.0", "2017–2026"),
            LicenseData("AndroidX DataStore", "Apache License 2.0", "2020–2026"),
            LicenseData("AndroidX WorkManager", "Apache License 2.0", "2018–2026"),
            LicenseData("AndroidX Navigation Compose", "Apache License 2.0", "2020–2026"),
            LicenseData("AndroidX ExifInterface", "Apache License 2.0", "2016–2026"),
            LicenseData("AndroidX Core SplashScreen", "Apache License 2.0", "2021–2026"),
            LicenseData("AndroidX Profile Installer", "Apache License 2.0", "2021–2026"),
            LicenseData("Firebase (Auth, Firestore)", "Apache License 2.0", "2016–2026"),
            LicenseData("Google Play Services Code Scanner", "Apache License 2.0", "2022–2026"),
            LicenseData("ZXing Core", "Apache License 2.0", "2007–2026"),
            LicenseData("Google Sans Flex", "SIL Open Font License 1.1", "2025"),
            LicenseData("Roboto Flex", "SIL Open Font License 1.1", "2022–2026"),
            LicenseData("GitHub Octicons (mark-github)", "MIT License", "2020–2026")
        )
    }

    var selectedLicense by remember { mutableStateOf<LicenseData?>(null) }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                SmallFlexibleAppBar(
                    title = "About",
                    onNavigationClick = { 
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        backDispatcher?.onBackPressed() ?: (context as? androidx.activity.ComponentActivity)?.onBackPressedDispatcher?.onBackPressed() ?: (context as? androidx.activity.ComponentActivity)?.finish()
                    },
                    scrollBehavior = scrollBehavior
                )
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState, overscrollEffect = overscrollEffect)
                            .adaptiveContentWidth()
                            .padding(
                                top = innerPadding.calculateTopPadding(),
                                bottom = innerPadding.calculateBottomPadding() + 24.dp,
                                start = 16.dp,
                                end = 16.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                    SectionHeader(
                        title = "Development",
                        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                    )

                    aboutItems.forEachIndexed { index, item ->
                        ExpressiveSegmentedListItem(
                            index = index,
                            count = aboutItems.size,
                            label = item.label,
                            subtext = item.subtext,
                            icon = null,
                            trailingContent = item.trailingContent,
                            onClick = item.onClick
                        )
                    }

                    SectionHeader(
                        title = "Licenses",
                        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp)
                    )

                    licenseItems.forEachIndexed { index, item ->
                        ExpressiveSegmentedListItem(
                            index = index,
                            count = licenseItems.size,
                            label = item.name,
                            subtext = item.license,
                            icon = null,
                            onClick = {
                                selectedLicense = item
                            }
                        )
                    }
                }
            }
        }

        selectedLicense?.let { license ->
            LicenseAgreementBottomSheet(
                license = license,
                onDismiss = { selectedLicense = null }
            )
        }
    }
}

/**
 * Displays the full license agreement text in a Material 3 modal bottom sheet
 * for a library selected from the About screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LicenseAgreementBottomSheet(
    license: LicenseData,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val scrollState = rememberScrollState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)

    val agreementText = remember(license.license, context) {
        val rawResId = when {
            license.license.contains("SIL", ignoreCase = true) ||
                license.license.contains("OFL", ignoreCase = true) ->
                R.raw.license_sil_ofl_1_1
            license.license.contains("MIT", ignoreCase = true) ->
                R.raw.license_mit
            else -> R.raw.license_apache_2_0
        }
        context.resources.openRawResource(rawResId).bufferedReader().use { it.readText() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = true),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = license.name,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = GoogleSansFlexRound
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${license.license} • ${license.year}",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = LocalAppFontFamily.current
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState, overscrollEffect = overscrollEffect)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                SelectionContainer {
                    Text(
                        text = agreementText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = LocalAppFontFamily.current,
                            lineHeight = 20.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }
}
