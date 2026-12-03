package com.android.snippets.ui

import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.snippets.model.ThemePreference
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.LargeFlexibleAppBar
import com.android.snippets.ui.components.rememberCollapsedLargeFlexibleTopAppBarScrollBehavior
import com.android.snippets.ui.theme.GoogleSansFlexRound
import com.android.snippets.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val view = LocalView.current
    val context = LocalContext.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToFile(context, uri)
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.restoreBackupFromFile(context, uri)
        }
    }

    val scrollState = rememberScrollState()
    val scrollBehavior = rememberCollapsedLargeFlexibleTopAppBarScrollBehavior()

    val onThemeSelect = remember(viewModel) { viewModel::updateThemePreference }
    val onExpandLabelToggle = remember(viewModel) { viewModel::updateExpandLabelIcon }
    val onExpandCalendarToggle = remember(viewModel) { viewModel::updateExpandCalendarIcon }
    val onExpandLocationToggle = remember(viewModel) { viewModel::updateExpandLocationIcon }
    val onShowSnippetPhotoCountToggle = remember(viewModel) { viewModel::updateShowSnippetPhotoCount }
    val onCookieOrientationTiltToggle = remember(viewModel) { viewModel::updateCookieOrientationTilt }
    val onBlurEffectsToggle = remember(viewModel) { viewModel::updateBlurEffects }
    val onShowAddSnippetButtonToggle = remember(viewModel) { viewModel::updateShowAddSnippetButton }

    val onAutoBackupToggle = remember(context, viewModel) {
        { enabled: Boolean ->
            val nextSchedule = if (enabled) {
                com.android.snippets.logic.AutoBackupWorker.SCHEDULE_9PM
            } else {
                com.android.snippets.logic.AutoBackupWorker.SCHEDULE_DISABLED
            }
            viewModel.updateAutoBackupSchedule(nextSchedule)
            if (enabled) {
                Toast.makeText(
                    context,
                    "Auto backup occurs at 9:00 PM",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val expandLabelCheckedProvider = remember(viewModel) { { viewModel.expandLabelIcon } }
    val expandCalendarCheckedProvider = remember(viewModel) { { viewModel.expandCalendarIcon } }
    val expandLocationCheckedProvider = remember(viewModel) { { viewModel.expandLocationIcon } }
    val showSnippetPhotoCountCheckedProvider = remember(viewModel) { { viewModel.showSnippetPhotoCount } }
    val cookieOrientationTiltCheckedProvider = remember(viewModel) { { viewModel.cookieOrientationTilt } }
    val blurEffectsCheckedProvider = remember(viewModel) { { viewModel.blurEffects } }
    val showAddSnippetButtonCheckedProvider = remember(viewModel) { { viewModel.showAddSnippetButton } }
    val autoBackupCheckedProvider = remember(viewModel) {
        { com.android.snippets.logic.AutoBackupWorker.isScheduleEnabled(viewModel.autoBackupSchedule) }
    }
    val onExportClick = remember(exportLauncher) {
        { exportLauncher.launch("snippets_backup_${System.currentTimeMillis() / 1000}.zip") }
    }
    val onImportClick = remember(restoreLauncher) {
        { restoreLauncher.launch(arrayOf("application/json", "application/zip", "application/octet-stream", "*/*")) }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleAppBar(
                title = "Settings",
                onNavigationClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
                    backDispatcher?.onBackPressed() ?: (view.context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed() ?: (view.context as? ComponentActivity)?.finish()
                },
                scrollBehavior = scrollBehavior,
                scrollableState = scrollState
            )
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp,
                    start = 16.dp,
                    end = 16.dp
                ),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // --- GENERAL SECTION ---
            SectionHeader(
                title = "General",
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
            )

            ThemeConnectedButtonGroupItem(
                selectedTheme = viewModel.themePreference,
                onSelectTheme = onThemeSelect
            )

            SettingsSwitchItem(
                index = 1,
                count = 3,
                label = "Add a Snippet button",
                subtext = "Show a shortcut button in Snippets list",
                checkedProvider = showAddSnippetButtonCheckedProvider,
                onCheckedChange = onShowAddSnippetButtonToggle,
                labelMaxLines = 2
            )
            SettingsSwitchItem(
                index = 2,
                count = 3,
                label = "Show the photo count in Snippets page",
                checkedProvider = showSnippetPhotoCountCheckedProvider,
                onCheckedChange = onShowSnippetPhotoCountToggle,
                labelMaxLines = 2
            )

            // --- PHOTO CARD SECTION ---
            SectionHeader(
                title = "Photo card",
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
            )

            SettingsSwitchItem(
                index = 0,
                count = 3,
                label = "Expand label icon",
                subtext = "Always show photo name",
                checkedProvider = expandLabelCheckedProvider,
                onCheckedChange = onExpandLabelToggle,
                labelMaxLines = 2
            )
            SettingsSwitchItem(
                index = 1,
                count = 3,
                label = "Expand calendar icon",
                subtext = "Always show day, date and month",
                checkedProvider = expandCalendarCheckedProvider,
                onCheckedChange = onExpandCalendarToggle,
                labelMaxLines = 2
            )
            SettingsSwitchItem(
                index = 2,
                count = 3,
                label = "Expand location icon",
                subtext = "Always show location name",
                checkedProvider = expandLocationCheckedProvider,
                onCheckedChange = onExpandLocationToggle,
                labelMaxLines = 2
            )

            // --- SYSTEM SECTION ---
            SectionHeader(
                title = "System",
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
            )

            SettingsSwitchItem(
                index = 0,
                count = 2,
                label = "Blur effects",
                checkedProvider = blurEffectsCheckedProvider,
                onCheckedChange = onBlurEffectsToggle,
                labelMaxLines = 2
            )
            SettingsSwitchItem(
                index = 1,
                count = 2,
                label = "Cookie rotation tilt",
                subtext = "Primary themed cookie buttons tilt by rotation",
                checkedProvider = cookieOrientationTiltCheckedProvider,
                onCheckedChange = onCookieOrientationTiltToggle,
                labelMaxLines = 2
            )

            // --- BACKUP AND RESTORE SECTION ---
            SectionHeader(
                title = "Backup and restore",
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
            )

            SettingsSwitchItem(
                index = 0,
                count = 2,
                label = "Auto backup",
                subtext = "The backup occurs at 9 PM when you add a new Snippet or photo",
                checkedProvider = autoBackupCheckedProvider,
                onCheckedChange = onAutoBackupToggle,
                subtextMaxLines = 3
            )

            BackupActionsConnectedButtonGroup(
                onExportClick = onExportClick,
                onImportClick = onImportClick
            )
        }
    }
}

@Composable
private fun ThemeConnectedButtonGroupItem(
    selectedTheme: ThemePreference,
    onSelectTheme: (ThemePreference) -> Unit
) {
    val view = LocalView.current
    val layoutDirection = LocalLayoutDirection.current
    val options = remember {
        listOf(
            ThemePreference.SYSTEM to "System",
            ThemePreference.LIGHT to "Light",
            ThemePreference.DARK to "Dark"
        )
    }

    val topSegmentedShape = remember {
        RoundedCornerShape(
            topStart = 16.dp,
            topEnd = 16.dp,
            bottomStart = 4.dp,
            bottomEnd = 4.dp
        )
    }

    Surface(
        shape = topSegmentedShape,
        color = MaterialTheme.colorScheme.surfaceBright,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Theme",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = GoogleSansFlexRound,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            ButtonGroup(
                overflowIndicator = { menuState ->
                    ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
                },
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
            ) {
                options.forEachIndexed { index, (pref, label) ->
                    customItem(
                        buttonGroupContent = {
                            val interactionSource = remember { MutableInteractionSource() }
                            val shapes = when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            }
                            val contentPadding = ToggleButtonDefaults.contentPaddingFor(
                                buttonSize = ToggleButtonDefaults.size,
                                hasStartIcon = false
                            )
                            val compressionLimit = contentPadding.calculateEndPadding(layoutDirection)
                            val isSelected = selectedTheme == pref

                            ToggleButton(
                                checked = isSelected,
                                onCheckedChange = {
                                    if (!isSelected) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                        onSelectTheme(pref)
                                    }
                                },
                                interactionSource = interactionSource,
                                modifier = Modifier
                                    .weight(1f)
                                    .animateWidth(
                                        interactionSource = interactionSource,
                                        compressionLimit = compressionLimit
                                    )
                                    .semantics { role = Role.RadioButton },
                                shapes = shapes,
                                contentPadding = contentPadding,
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                                    checkedContentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = GoogleSansFlexRound,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        menuContent = { state ->
                            val isSelected = selectedTheme == pref
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = label,
                                        fontFamily = GoogleSansFlexRound,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                onClick = {
                                    if (!isSelected) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                        onSelectTheme(pref)
                                    }
                                    state.dismiss()
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BackupActionsConnectedButtonGroup(
    onExportClick: () -> Unit,
    onImportClick: () -> Unit
) {
    val view = LocalView.current
    val layoutDirection = LocalLayoutDirection.current
    val actions = remember(onExportClick, onImportClick) {
        listOf(
            "Export" to onExportClick,
            "Import" to onImportClick
        )
    }

    val bottomSegmentedShape = remember {
        RoundedCornerShape(
            topStart = 4.dp,
            topEnd = 4.dp,
            bottomStart = 16.dp,
            bottomEnd = 16.dp
        )
    }

    Surface(
        shape = bottomSegmentedShape,
        color = MaterialTheme.colorScheme.surfaceBright,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Manual",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = GoogleSansFlexRound,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            ButtonGroup(
                overflowIndicator = { menuState ->
                    ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
                },
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
            ) {
                actions.forEachIndexed { index, (label, onClick) ->
                    customItem(
                        buttonGroupContent = {
                            val interactionSource = remember { MutableInteractionSource() }
                            val shapes = if (index == 0) {
                                ButtonDefaults.shapes(
                                    shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                                    pressedShape = ButtonGroupDefaults.connectedLeadingButtonPressShape
                                )
                            } else {
                                ButtonDefaults.shapes(
                                    shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                                    pressedShape = ButtonGroupDefaults.connectedTrailingButtonPressShape
                                )
                            }
                            val contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight)
                            val compressionLimit = contentPadding.calculateEndPadding(layoutDirection)

                            Button(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                    onClick()
                                },
                                shapes = shapes,
                                interactionSource = interactionSource,
                                modifier = Modifier
                                    .weight(1f)
                                    .animateWidth(
                                        interactionSource = interactionSource,
                                        compressionLimit = compressionLimit
                                    ),
                                contentPadding = contentPadding,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = GoogleSansFlexRound,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        menuContent = { state ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = label,
                                        fontFamily = GoogleSansFlexRound,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                    onClick()
                                    state.dismiss()
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchItem(
    index: Int,
    count: Int,
    label: String,
    checkedProvider: () -> Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtext: String? = null,
    labelMaxLines: Int = 1,
    subtextMaxLines: Int = 2
) {
    val onRowClick = remember(checkedProvider, onCheckedChange) {
        { onCheckedChange(!checkedProvider()) }
    }
    ExpressiveSegmentedListItem(
        index = index,
        count = count,
        label = label,
        subtext = subtext,
        labelMaxLines = labelMaxLines,
        subtextMaxLines = subtextMaxLines,
        trailingContent = {
            ExpressiveSwitch(
                checked = checkedProvider(),
                onCheckedChange = onCheckedChange
            )
        },
        onClick = onRowClick
    )
}

@Composable
private fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val checkPainter = rememberVectorPainter(Icons.Rounded.Check)
    val closePainter = rememberVectorPainter(Icons.Rounded.Close)
    val handleCheckedChange = remember(view, onCheckedChange) {
        { nextChecked: Boolean ->
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            onCheckedChange(nextChecked)
        }
    }
    Switch(
        checked = checked,
        onCheckedChange = handleCheckedChange,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedIconColor = MaterialTheme.colorScheme.primary
        ),
        thumbContent = {
            Icon(
                painter = if (checked) checkPainter else closePainter,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize)
            )
        }
    )
}

@Composable
private fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(
            fontFamily = GoogleSansFlexRound,
            fontWeight = FontWeight.SemiBold
        ),
        color = color,
        modifier = modifier.padding(start = 8.dp)
    )
}
