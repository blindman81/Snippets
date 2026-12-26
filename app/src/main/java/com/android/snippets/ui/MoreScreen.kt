package com.android.snippets.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil3.compose.AsyncImage
import com.android.snippets.logic.BoxManager
import com.android.snippets.data.repository.GroupItem
import com.android.snippets.data.repository.GroupStore
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.M3IconButton
import com.android.snippets.ui.components.SectionHeader
import com.android.snippets.ui.components.StatusBarBrush
import com.android.snippets.ui.components.statusBarBlur
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.ln.android.snippets.R

private data class MoreItemData(
    val label: String,
    val icon: Any,
    val subtext: String? = null,
    val leadingContent: (@Composable () -> Unit)? = null,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MoreScreen(
    userBoxes: List<String> = emptyList(),
    profileName: String = "",
    profilePhotoUri: String = "",
    bottomPadding: Dp = 0.dp,
    onCreateBox: () -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)

    var groups by remember(context) { mutableStateOf(GroupStore.loadGroups(context)) }
    var editingGroup by remember { mutableStateOf<GroupItem?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                groups = GroupStore.loadGroups(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val nextBoxName = remember(userBoxes) {
        BoxManager.generateNextBoxName(userBoxes)
    }

    val totalBoxesCount = remember(userBoxes) {
        1 + BoxManager.computeOrderedBoxes(emptyList(), userBoxes).size
    }
    val boxesCountSubtext = if (totalBoxesCount == 1) "1 box" else "$totalBoxesCount boxes"
    val trimmedProfileName = remember(profileName) { profileName.trim() }

    val moreSections = remember(
        context,
        nextBoxName,
        boxesCountSubtext,
        onCreateBox,
        trimmedProfileName,
        profilePhotoUri
    ) {
        val profileLabel = trimmedProfileName.ifBlank { "Profile" }
        val profileSubtext = if (trimmedProfileName.isNotBlank()) "Profile" else "Set profile picture and name"
        val profileLeadingContent: (@Composable () -> Unit)? = if (profilePhotoUri.isNotBlank()) {
            {
                AsyncImage(
                    model = profilePhotoUri,
                    contentDescription = profileLabel,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            }
        } else {
            null
        }

        listOf(
            "You" to listOf(
                MoreItemData(
                    label = profileLabel,
                    icon = R.drawable.ic_person_filled,
                    subtext = profileSubtext,
                    leadingContent = profileLeadingContent,
                    onClick = { context.startActivity(Intent(context, ProfileActivity::class.java)) }
                ),
                MoreItemData(
                    label = "Your Shots",
                    icon = R.drawable.ic_cards_stack_filled,
                    subtext = "Live shots",
                    onClick = { context.startActivity(Intent(context, YourShotsActivity::class.java)) }
                ),
                MoreItemData(
                    label = "Stats",
                    icon = Icons.Rounded.QueryStats,
                    subtext = "Insights, ratings, location",
                    onClick = { context.startActivity(Intent(context, StatsActivity::class.java)) }
                )
            ),
            "Box" to listOf(
                MoreItemData(
                    label = "Add box",
                    icon = R.drawable.ic_box_add_filled,
                    subtext = nextBoxName,
                    onClick = onCreateBox
                ),
                MoreItemData(
                    label = "Reorder",
                    icon = R.drawable.ic_reorder,
                    subtext = boxesCountSubtext,
                    onClick = { context.startActivity(Intent(context, ReorderBoxesActivity::class.java)) }
                )
            ),
            "App" to listOf(
                MoreItemData(
                    label = "Settings",
                    icon = Icons.Rounded.Settings,
                    subtext = "Theme, customization, backup",
                    onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) }
                ),
                MoreItemData(
                    label = "Tips",
                    icon = Icons.Rounded.Lightbulb,
                    subtext = "Tap shortcuts, long press",
                    onClick = { context.startActivity(Intent(context, TipsActivity::class.java)) }
                ),
                MoreItemData(
                    label = "About",
                    icon = Icons.Rounded.Info,
                    subtext = "Credits, licenses, contact mail",
                    onClick = { context.startActivity(Intent(context, AboutActivity::class.java)) }
                )
            )
        )
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarBlur(statusBarTop = statusBarTop)
                    .verticalScroll(scrollState, overscrollEffect = overscrollEffect)
                    .heightIn(min = maxHeight + 1.dp)
                    .adaptiveContentWidth()
                    .padding(
                        top = statusBarTop + 16.dp,
                        bottom = innerPadding.calculateBottomPadding() + bottomPadding + 24.dp,
                        start = 16.dp,
                        end = 16.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                moreSections.forEach { (sectionTitle, sectionItems) ->
                    if (sectionTitle == "Box") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            context.startActivity(Intent(context, BrowseGroupsActivity::class.java))
                                        }
                                    )
                                    .padding(start = 8.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Groups",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = LocalAppFontFamily.current
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Browse groups",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            val recentGroups = remember(groups) {
                                groups
                                    .sortedByDescending { it.lastActivityTime }
                                    .take(3)
                            }

                            recentGroups.forEachIndexed { index, group ->
                                val groupLeading: (@Composable () -> Unit)? = when {
                                    group.photoUri.isNotBlank() -> {
                                        {
                                            AsyncImage(
                                                model = group.photoUri,
                                                contentDescription = group.name,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(CircleShape),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                    }
                                    group.emoji.isNotBlank() -> {
                                        {
                                            androidx.compose.material3.Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                modifier = Modifier.size(44.dp)
                                            ) {
                                                androidx.compose.foundation.layout.Box(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(text = group.emoji)
                                                }
                                            }
                                        }
                                    }
                                    else -> null
                                }
                                ExpressiveSegmentedListItem(
                                    index = index,
                                    count = recentGroups.size,
                                    label = group.name,
                                    icon = Icons.Rounded.Group,
                                    leadingContent = groupLeading,
                                    trailingContent = if (group.newPhotosCount > 0) {
                                        {
                                            Badge {
                                                Text(text = group.newPhotosCount.toString())
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        val intent = Intent(context, GroupActivity::class.java).apply {
                                            putExtra(GroupActivity.EXTRA_GROUP_ID, group.id)
                                        }
                                        context.startActivity(intent)
                                    }
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SectionHeader(
                            title = sectionTitle,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        sectionItems.forEachIndexed { index, item ->
                            ExpressiveSegmentedListItem(
                                index = index,
                                count = sectionItems.size,
                                label = item.label,
                                subtext = item.subtext,
                                icon = item.icon,
                                leadingContent = item.leadingContent,
                                onClick = item.onClick
                            )
                        }
                    }
                }
            }

            StatusBarBrush(
                statusBarTop = statusBarTop,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    editingGroup?.let { group ->
        EditGroupNameDialog(
            initialName = group.name,
            onDismiss = { editingGroup = null },
            onSave = { newName ->
                groups = GroupStore.renameGroup(context, group.id, newName)
                editingGroup = null
            }
        )
    }
}

@Composable
private fun EditGroupNameDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val nameState = rememberTextFieldState(initialName)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Edit group name",
                fontFamily = LocalAppFontFamily.current
            )
        },
        text = {
            OutlinedTextField(
                state = nameState,
                label = {
                    Text(
                        text = "Group name",
                        fontFamily = LocalAppFontFamily.current
                    )
                },
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done
                ),
                shape = OutlinedTextFieldDefaults.shape,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = nameState.text.toString().trim()
                    if (trimmed.isNotBlank()) {
                        onSave(trimmed)
                    }
                },
                enabled = nameState.text.toString().isNotBlank()
            ) {
                Text(
                    text = "Save",
                    fontFamily = LocalAppFontFamily.current
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    fontFamily = LocalAppFontFamily.current
                )
            }
        }
    )
}
