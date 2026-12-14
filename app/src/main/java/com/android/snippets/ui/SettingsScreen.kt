package com.android.snippets.ui

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.snippets.model.ThemePreference
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.components.SectionHeader
import com.android.snippets.ui.components.rememberTonalButtonHighlightColors
import com.android.snippets.ui.components.rememberTonalToggleButtonHighlightColors
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.android.snippets.viewmodel.SettingsViewModel
import com.ln.android.snippets.R

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            Toast.makeText(
                context,
                "Backing up... please wait.",
                Toast.LENGTH_SHORT
            ).show()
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
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    val onThemeSelect = remember(viewModel) { viewModel::updateThemePreference }
    val onDynamicColorsToggle = remember(viewModel) { viewModel::updateUseDynamicColors }
    val onExpandLabelToggle = remember(viewModel) { viewModel::updateExpandLabelIcon }
    val onExpandCalendarToggle = remember(viewModel) { viewModel::updateExpandCalendarIcon }
    val onExpandLocationToggle = remember(viewModel) { viewModel::updateExpandLocationIcon }
    val onShowAddSnippetButtonToggle = remember(viewModel) { viewModel::updateShowAddSnippetButton }
    val onHideNavigationBarOnScrollToggle = remember(viewModel) { viewModel::updateHideNavigationBarOnScroll }
    val onUseSystemFontToggle = remember(viewModel) { viewModel::updateUseSystemFont }
    val onHapticFeedbackToggle = remember(viewModel) { viewModel::updateHapticFeedbackEnabled }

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
    val showAddSnippetButtonCheckedProvider = remember(viewModel) { { viewModel.showAddSnippetButton } }
    val hideNavigationBarOnScrollCheckedProvider = remember(viewModel) { { viewModel.hideNavigationBarOnScroll } }
    val useSystemFontCheckedProvider = remember(viewModel) { { viewModel.useSystemFont } }
    val dynamicColorsCheckedProvider = remember(viewModel) { { viewModel.useDynamicColors } }
    val hapticFeedbackCheckedProvider = remember(viewModel) { { viewModel.hapticFeedbackEnabled } }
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
            SmallFlexibleAppBar(
                title = "Settings",
                onNavigationClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    backDispatcher?.onBackPressed() ?: (context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed() ?: (context as? ComponentActivity)?.finish()
                },
                scrollBehavior = scrollBehavior,
                scrollableState = scrollState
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
                        .padding(
                            top = innerPadding.calculateTopPadding(),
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
                count = 6,
                label = "Dynamic Colors",
                checkedProvider = dynamicColorsCheckedProvider,
                onCheckedChange = onDynamicColorsToggle,
                labelMaxLines = 2
            )
            SettingsSwitchItem(
                index = 2,
                count = 6,
                label = "Add a Snippet button",
                labelContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_add_symbol),
                            contentDescription = "Add",
                            tint = LocalContentColor.current,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Snippet button",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = LocalAppFontFamily.current
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                subtext = "Shortcut button in Snippets list",
                checkedProvider = showAddSnippetButtonCheckedProvider,
                onCheckedChange = onShowAddSnippetButtonToggle,
                labelMaxLines = 2
            )
            SettingsSwitchItem(
                index = 3,
                count = 6,
                label = "Hide navigation bar on scroll",
                checkedProvider = hideNavigationBarOnScrollCheckedProvider,
                onCheckedChange = onHideNavigationBarOnScrollToggle,
                labelMaxLines = 2
            )
            SettingsSwitchItem(
                index = 4,
                count = 6,
                label = "System font",
                checkedProvider = useSystemFontCheckedProvider,
                onCheckedChange = onUseSystemFontToggle,
                labelMaxLines = 2
            )
            SettingsSwitchItem(
                index = 5,
                count = 6,
                label = "Haptic feedback",
                checkedProvider = hapticFeedbackCheckedProvider,
                onCheckedChange = onHapticFeedbackToggle,
                labelMaxLines = 2
            )

            // --- PHOTO CARD SECTION ---
            SectionHeader(
                title = "Photo card",
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
            )

            SettingsCheckboxItem(
                index = 0,
                count = 3,
                label = "Always show photo name",
                checkedProvider = expandLabelCheckedProvider,
                onCheckedChange = onExpandLabelToggle,
                labelMaxLines = 2
            )
            SettingsCheckboxItem(
                index = 1,
                count = 3,
                label = "Always show day, date and month",
                checkedProvider = expandCalendarCheckedProvider,
                onCheckedChange = onExpandCalendarToggle,
                labelMaxLines = 2
            )
            SettingsCheckboxItem(
                index = 2,
                count = 3,
                label = "Always show location name",
                checkedProvider = expandLocationCheckedProvider,
                onCheckedChange = onExpandLocationToggle,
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
                subtext = "Backup occurs at 9 PM when you add a new Snippet or photo",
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
}

@Composable
private fun ThemeConnectedButtonGroupItem(
    selectedTheme: ThemePreference,
    onSelectTheme: (ThemePreference) -> Unit
) {
    val haptic = LocalHapticFeedback.current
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
                    fontFamily = LocalAppFontFamily.current,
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
                            val contentPadding = FilledTonalToggleButtonDefaults.contentPaddingFor(
                                buttonSize = FilledTonalToggleButtonDefaults.size,
                                hasStartIcon = false
                            )
                            val compressionLimit = contentPadding.calculateEndPadding(layoutDirection)
                            val isSelected = selectedTheme == pref

                            FilledTonalToggleButton(
                                checked = isSelected,
                                onCheckedChange = {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        onSelectTheme(pref)
                                    }
                                },
                                interactionSource = interactionSource,
                                colors = rememberTonalToggleButtonHighlightColors(
                                    interactionSource = interactionSource,
                                    isSelected = isSelected
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .animateWidth(
                                        interactionSource = interactionSource,
                                        compressionLimit = compressionLimit
                                    )
                                    .semantics { role = Role.RadioButton },
                                shapes = shapes,
                                contentPadding = contentPadding
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = LocalAppFontFamily.current,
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
                                        fontFamily = LocalAppFontFamily.current,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                onClick = {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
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
    val haptic = LocalHapticFeedback.current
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
                    fontFamily = LocalAppFontFamily.current,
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

                            FilledTonalButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                    onClick()
                                },
                                shapes = shapes,
                                colors = rememberTonalButtonHighlightColors(
                                    interactionSource = interactionSource
                                ),
                                interactionSource = interactionSource,
                                modifier = Modifier
                                    .weight(1f)
                                    .animateWidth(
                                        interactionSource = interactionSource,
                                        compressionLimit = compressionLimit
                                    ),
                                contentPadding = contentPadding
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = LocalAppFontFamily.current,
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
                                        fontFamily = LocalAppFontFamily.current,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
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
    subtextMaxLines: Int = 2,
    labelContent: (@Composable () -> Unit)? = null
) {
    SettingsToggleItem(
        index = index,
        count = count,
        label = label,
        checkedProvider = checkedProvider,
        onCheckedChange = onCheckedChange,
        subtext = subtext,
        labelMaxLines = labelMaxLines,
        subtextMaxLines = subtextMaxLines,
        labelContent = labelContent
    ) { checked, onToggle ->
        ExpressiveSwitch(
            checked = checked,
            onCheckedChange = onToggle
        )
    }
}

@Composable
private fun SettingsCheckboxItem(
    index: Int,
    count: Int,
    label: String,
    checkedProvider: () -> Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtext: String? = null,
    labelMaxLines: Int = 1,
    subtextMaxLines: Int = 2,
    labelContent: (@Composable () -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    SettingsToggleItem(
        index = index,
        count = count,
        label = label,
        checkedProvider = checkedProvider,
        onCheckedChange = onCheckedChange,
        subtext = subtext,
        labelMaxLines = labelMaxLines,
        subtextMaxLines = subtextMaxLines,
        labelContent = labelContent,
        placeControlAtStart = true
    ) { checked, onToggle ->
        val handleCheckedChange = remember(haptic, onToggle) {
            { nextChecked: Boolean ->
                haptic.performHapticFeedback(
                    if (nextChecked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                )
                onToggle(nextChecked)
            }
        }
        Checkbox(
            checked = checked,
            onCheckedChange = handleCheckedChange,
            modifier = Modifier.padding(end = 10.dp)
        )
    }
}

@Composable
private fun SettingsToggleItem(
    index: Int,
    count: Int,
    label: String,
    checkedProvider: () -> Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtext: String? = null,
    labelMaxLines: Int = 1,
    subtextMaxLines: Int = 2,
    labelContent: (@Composable () -> Unit)? = null,
    placeControlAtStart: Boolean = false,
    trailingControl: @Composable (checked: Boolean, onCheckedChange: (Boolean) -> Unit) -> Unit
) {
    val onRowClick = remember(checkedProvider, onCheckedChange) {
        { onCheckedChange(!checkedProvider()) }
    }
    val controlSlot: @Composable () -> Unit = {
        trailingControl(checkedProvider(), onCheckedChange)
    }
    ExpressiveSegmentedListItem(
        index = index,
        count = count,
        label = label,
        labelContent = labelContent,
        subtext = subtext,
        labelMaxLines = labelMaxLines,
        subtextMaxLines = subtextMaxLines,
        leadingContent = if (placeControlAtStart) controlSlot else null,
        trailingContent = if (!placeControlAtStart) controlSlot else null,
        onClick = onRowClick
    )
}

@Composable
private fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val checkPainter = rememberVectorPainter(Icons.Rounded.Check)
    val closePainter = rememberVectorPainter(Icons.Rounded.Close)
    val handleCheckedChange = remember(haptic, onCheckedChange) {
        { nextChecked: Boolean ->
            haptic.performHapticFeedback(
                if (nextChecked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
            )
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
