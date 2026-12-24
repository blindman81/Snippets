package com.android.snippets.ui

import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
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
import com.android.snippets.model.FontPreference
import com.android.snippets.model.ShotScrollDirection
import com.android.snippets.model.ThemePreference
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.components.SectionHeader
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.android.snippets.viewmodel.SettingsViewModel
import com.ln.android.snippets.R

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val isDynamicColorsSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val isSystemHapticFeedbackEnabled = rememberSystemHapticFeedbackEnabled(context)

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
    val onFontSelect = remember(viewModel) { viewModel::updateFontPreference }
    val onExpandLabelToggle = remember(viewModel) { viewModel::updateExpandLabelIcon }
    val onExpandCalendarToggle = remember(viewModel) { viewModel::updateExpandCalendarIcon }
    val onExpandLocationToggle = remember(viewModel) { viewModel::updateExpandLocationIcon }
    val onAlwaysShowCardBadgesToggle = remember(viewModel) { viewModel::updateAlwaysShowCardBadges }
    val onShowAddSnippetButtonToggle = remember(viewModel) { viewModel::updateShowAddSnippetButton }
    val onHideNavigationBarOnScrollToggle = remember(viewModel) { viewModel::updateHideNavigationBarOnScroll }
    val onHapticFeedbackToggle = remember(viewModel) { viewModel::updateHapticFeedbackEnabled }
    val onShotScrollDirectionSelect = remember(viewModel) { viewModel::updateShotScrollDirection }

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
    val alwaysShowCardBadgesCheckedProvider = remember(viewModel) { { viewModel.alwaysShowCardBadges } }
    val showAddSnippetButtonCheckedProvider = remember(viewModel) { { viewModel.showAddSnippetButton } }
    val hideNavigationBarOnScrollCheckedProvider = remember(viewModel) { { viewModel.hideNavigationBarOnScroll } }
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
                        .adaptiveContentWidth()
                        .padding(
                            top = innerPadding.calculateTopPadding(),
                            bottom = innerPadding.calculateBottomPadding() + 24.dp,
                            start = 16.dp,
                            end = 16.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
            // --- COLOR SECTION ---
            SectionHeader(
                title = "Color",
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
            )

            ThemeConnectedButtonGroup(
                selectedTheme = viewModel.themePreference,
                onSelectTheme = onThemeSelect
            )

            Spacer(modifier = Modifier.height(8.dp))

            SettingsSwitchItem(
                index = 0,
                count = 1,
                label = "Dynamic colors",
                checkedProvider = dynamicColorsCheckedProvider,
                onCheckedChange = onDynamicColorsToggle,
                labelMaxLines = 2,
                enabled = isDynamicColorsSupported
            )

            // --- FONT SECTION ---
            SectionHeader(
                title = "Font",
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
            )

            FontPreferenceRadioGroup(
                selectedFont = viewModel.fontPreference,
                onSelectFont = onFontSelect
            )

            // --- PHOTO CARD SECTION ---
            SectionHeader(
                title = "Photo card",
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
            )

            SettingsCheckboxItem(
                index = 0,
                count = 4,
                label = "Always show day, date and month",
                checkedProvider = expandCalendarCheckedProvider,
                onCheckedChange = onExpandCalendarToggle,
                labelMaxLines = 2
            )
            SettingsCheckboxItem(
                index = 1,
                count = 4,
                label = "Always show photo name",
                checkedProvider = expandLabelCheckedProvider,
                onCheckedChange = onExpandLabelToggle,
                labelMaxLines = 2
            )
            SettingsCheckboxItem(
                index = 2,
                count = 4,
                label = "Always show location name",
                checkedProvider = expandLocationCheckedProvider,
                onCheckedChange = onExpandLocationToggle,
                labelMaxLines = 2
            )
            SettingsCheckboxItem(
                index = 3,
                count = 4,
                label = "Always show box",
                checkedProvider = alwaysShowCardBadgesCheckedProvider,
                onCheckedChange = onAlwaysShowCardBadgesToggle,
                labelMaxLines = 2
            )

            // --- LIVE SHOT SCROLL ---
            SectionHeader(
                title = "Live shot scroll",
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
            )

            ShotScrollDirectionRadioGroup(
                selectedDirection = viewModel.shotScrollDirection,
                onSelectDirection = onShotScrollDirectionSelect
            )

            // --- GENERAL SECTION ---
            SectionHeader(
                title = "General",
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
            )

            SettingsSwitchItem(
                index = 0,
                count = 3,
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
                                fontWeight = FontWeight.Medium,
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
                index = 1,
                count = 3,
                label = "Hide navigation bar on scroll",
                checkedProvider = hideNavigationBarOnScrollCheckedProvider,
                onCheckedChange = onHideNavigationBarOnScrollToggle,
                labelMaxLines = 2
            )
            SettingsSwitchItem(
                index = 2,
                count = 3,
                label = "Haptic feedback",
                checkedProvider = hapticFeedbackCheckedProvider,
                onCheckedChange = onHapticFeedbackToggle,
                labelMaxLines = 2,
                enabled = isSystemHapticFeedbackEnabled
            )

            // --- BACKUP AND RESTORE SECTION ---
            SectionHeader(
                title = "Backup and restore",
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
            )

            SettingsSwitchItem(
                index = 0,
                count = 1,
                label = "Auto backup",
                subtext = "Backup occurs at 9 PM when you add a new Snippet or photo",
                checkedProvider = autoBackupCheckedProvider,
                onCheckedChange = onAutoBackupToggle,
                subtextMaxLines = 3
            )

            Spacer(modifier = Modifier.height(8.dp))

            BackupActionsButtonGroup(
                onExportClick = onExportClick,
                onImportClick = onImportClick
            )
            }
        }
    }
}

@Composable
private fun FontPreferenceRadioGroup(
    selectedFont: FontPreference,
    onSelectFont: (FontPreference) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val options = remember {
        listOf(
            FontPreference.GOOGLE_SANS_FLEX to "Google Sans Flex",
            FontPreference.ROBOTO_FLEX to "Roboto Flex",
            FontPreference.SYSTEM to "System Font"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEachIndexed { index, (font, label) ->
            val isSelected = selectedFont == font
            ExpressiveSegmentedListItem(
                index = index,
                count = options.size,
                label = label,
                selected = isSelected,
                modifier = Modifier.semantics { role = Role.RadioButton },
                leadingContent = {
                    RadioButton(
                        selected = isSelected,
                        onClick = null,
                        modifier = Modifier.padding(end = 10.dp)
                    )
                },
                onClick = {
                    if (!isSelected) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelectFont(font)
                    }
                }
            )
        }
    }
}

@Composable
private fun ShotScrollDirectionRadioGroup(
    selectedDirection: ShotScrollDirection,
    onSelectDirection: (ShotScrollDirection) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val options = remember {
        listOf(
            ShotScrollDirection.VERTICAL to "Vertical",
            ShotScrollDirection.HORIZONTAL to "Horizontal"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEachIndexed { index, (direction, label) ->
            val isSelected = selectedDirection == direction
            ExpressiveSegmentedListItem(
                index = index,
                count = options.size,
                label = label,
                selected = isSelected,
                modifier = Modifier.semantics { role = Role.RadioButton },
                leadingContent = {
                    RadioButton(
                        selected = isSelected,
                        onClick = null,
                        modifier = Modifier.padding(end = 10.dp)
                    )
                },
                onClick = {
                    if (!isSelected) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelectDirection(direction)
                    }
                }
            )
        }
    }
}

@Composable
private fun ThemeConnectedButtonGroup(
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
                                fontWeight = FontWeight.Medium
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
                                fontWeight = FontWeight.Medium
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

@Composable
private fun BackupActionsButtonGroup(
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

    ButtonGroup(
        overflowIndicator = { menuState ->
            ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        actions.forEach { (label, onClick) ->
            customItem(
                buttonGroupContent = {
                    val interactionSource = remember { MutableInteractionSource() }
                    val shapes = ButtonDefaults.shapes()
                    val contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight)
                    val compressionLimit = contentPadding.calculateEndPadding(layoutDirection)

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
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
                        contentPadding = contentPadding
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = LocalAppFontFamily.current,
                                fontWeight = FontWeight.Medium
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
                                fontWeight = FontWeight.Medium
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

@Composable
private fun rememberSystemHapticFeedbackEnabled(context: Context): Boolean {
    fun readSystemHapticEnabled(): Boolean {
        return try {
            @Suppress("DEPRECATION")
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1
            ) != 0
        } catch (_: Exception) {
            true
        }
    }

    var isEnabled by remember(context) { mutableStateOf(readSystemHapticEnabled()) }

    DisposableEffect(context) {
        @Suppress("DEPRECATION")
        val uri = Settings.System.getUriFor(Settings.System.HAPTIC_FEEDBACK_ENABLED)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                isEnabled = readSystemHapticEnabled()
            }
        }
        val contentResolver = context.contentResolver
        contentResolver.registerContentObserver(uri, false, observer)
        isEnabled = readSystemHapticEnabled()
        onDispose {
            contentResolver.unregisterContentObserver(observer)
        }
    }

    return isEnabled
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
    labelContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true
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
        labelContent = labelContent,
        enabled = enabled
    ) { checked, onToggle ->
        ExpressiveSwitch(
            checked = checked,
            onCheckedChange = onToggle,
            enabled = enabled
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
    labelContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true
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
        placeControlAtStart = true,
        useSelectionStyle = true,
        enabled = enabled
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
            enabled = enabled,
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
    useSelectionStyle: Boolean = false,
    enabled: Boolean = true,
    trailingControl: @Composable (checked: Boolean, onCheckedChange: (Boolean) -> Unit) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val onRowClick = remember(haptic, checkedProvider, onCheckedChange, enabled) {
        {
            if (enabled) {
                val nextChecked = !checkedProvider()
                haptic.performHapticFeedback(
                    if (nextChecked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                )
                onCheckedChange(nextChecked)
            }
        }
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
        selected = if (useSelectionStyle) checkedProvider() else false,
        leadingContent = if (placeControlAtStart) controlSlot else null,
        trailingContent = if (!placeControlAtStart) controlSlot else null,
        onClick = onRowClick,
        enabled = enabled
    )
}

@Composable
private fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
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
        enabled = enabled,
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
