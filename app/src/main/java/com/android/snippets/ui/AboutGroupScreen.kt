package com.android.snippets.ui

import com.ln.android.snippets.R
import androidx.compose.ui.res.painterResource

import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.android.snippets.logic.BoxManager
import com.android.snippets.data.repository.GroupStore
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.SectionHeader
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.android.snippets.viewmodel.SnippetsViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AboutGroupScreen(
    groupId: String,
    snippetsViewModel: SnippetsViewModel
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val scrollState = rememberScrollState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val uiState by snippetsViewModel.uiState.collectAsStateWithLifecycle()

    var group by remember(groupId) { mutableStateOf(GroupStore.getGroupById(context, groupId)) }
    val groupNameState = rememberTextFieldState(group?.name.orEmpty())
    val groupPhotoUri = group?.photoUri.orEmpty()
    val groupEmoji = group?.emoji.orEmpty()
    val hasMediaOrEmoji = groupPhotoUri.isNotBlank() || groupEmoji.isNotBlank()
    val isPublic = group?.isPublic == true
    val notificationsEnabled = group?.notificationsEnabled != false
    val selectedBox = group?.selectedBox
    val members = group?.members.orEmpty()
    val owner = members.firstOrNull { it.isOwner } ?: members.firstOrNull()
    val otherMembers = members.filter { it != owner }
    val currentUid = remember {
        runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
    }
    val isOwner = remember(group, currentUid) {
        val g = group ?: return@remember false
        when {
            g.ownerUid != null && currentUid != null -> g.ownerUid == currentUid
            g.members.any { it.id == "owner_remote" && it.isOwner } -> false
            else -> true
        }
    }

    var isBoxesExpanded by remember { mutableStateOf(false) }
    var isMembersExpanded by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSelectSourceDialog by remember { mutableStateOf(false) }
    var selectedSourceOption by remember { mutableStateOf("Media picker") }
    var isEditingEmoji by remember { mutableStateOf(false) }
    var emojiDraft by remember(groupEmoji) { mutableStateOf(groupEmoji) }
    val emojiFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(isEditingEmoji) {
        if (isEditingEmoji) {
            emojiFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    val availableBoxes = remember(uiState.userBoxes) {
        buildList {
            add("Home")
            addAll(BoxManager.computeOrderedBoxes(emptyList(), uiState.userBoxes))
        }
    }

    LaunchedEffect(groupNameState.text) {
        val currentText = groupNameState.text.toString().trim()
        if (currentText.isNotBlank() && currentText != group?.name) {
            val updated = GroupStore.renameGroup(context, groupId, currentText)
            group = updated.find { it.id == groupId }
        }
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val updated = GroupStore.updateGroupPhoto(context, groupId, uri.toString())
            group = updated.find { it.id == groupId }
        }
    }

    val launchMediaPicker = {
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        mediaPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val uniformSmallSize = IconButtonDefaults.smallContainerSize(
        IconButtonDefaults.IconButtonWidthOption.Uniform
    )

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SmallFlexibleAppBar(
                title = "About group",
                onNavigationClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    backDispatcher?.onBackPressed()
                        ?: (context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed()
                        ?: (context as? ComponentActivity)?.finish()
                },
                scrollBehavior = scrollBehavior,
                actions = {
                    if (isOwner) {
                        FilledIconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                val updated = GroupStore.toggleGroupPublic(context, groupId)
                                group = updated.find { it.id == groupId }
                                val statusText = if (group?.isPublic == true) "Group is now public" else "Group is now private"
                                Toast.makeText(context, statusText, Toast.LENGTH_SHORT).show()
                            },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(uniformSmallSize)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = if (isPublic) R.drawable.ic_public else R.drawable.ic_public_off),
                                    contentDescription = if (isPublic) "Make group private" else "Make group public",
                                    modifier = Modifier.size(IconButtonDefaults.smallIconSize)
                                )
                            }
                        }
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState, overscrollEffect = overscrollEffect)
                    .heightIn(min = maxHeight)
                    .adaptiveContentWidth(maxWidth = 600.dp)
                    .padding(
                        top = innerPadding.calculateTopPadding() + 24.dp,
                        bottom = innerPadding.calculateBottomPadding() + 24.dp,
                        start = 16.dp,
                        end = 16.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier
                        .size(120.dp)
                        .then(
                            if (isEditingEmoji) {
                                Modifier.border(8.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            } else {
                                Modifier
                            }
                        ),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceBright
                ) {
                    if (isEditingEmoji) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicTextField(
                                value = emojiDraft,
                                onValueChange = { raw ->
                                    val trimmed = raw.trim()
                                    val nextEmoji = extractLastGrapheme(trimmed)
                                    emojiDraft = nextEmoji
                                    if (nextEmoji.isNotEmpty()) {
                                        val updated = GroupStore.updateGroupEmoji(context, groupId, nextEmoji)
                                        group = updated.find { it.id == groupId }
                                        isEditingEmoji = false
                                        focusManager.clearFocus()
                                    }
                                },
                                singleLine = true,
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                textStyle = LocalTextStyle.current.copy(
                                    fontSize = 48.sp,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(emojiFocusRequester)
                            )
                        }
                    } else if (groupPhotoUri.isNotBlank()) {
                        AsyncImage(
                            model = groupPhotoUri,
                            contentDescription = "Group icon",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else if (groupEmoji.isNotBlank()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = groupEmoji,
                                fontSize = 52.sp
                            )
                        }
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_group),
                            contentDescription = "Group icon placeholder",
                            modifier = Modifier
                                .padding(34.dp)
                                .fillMaxSize(),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isOwner) {
                    Spacer(modifier = Modifier.height(16.dp))

                    val mediumButtonSize = ButtonDefaults.MediumContainerHeight
                    val mediumButtonShapes = ButtonDefaults.shapesFor(mediumButtonSize)
                    val mediumButtonPadding = ButtonDefaults.contentPaddingFor(mediumButtonSize)
                    val mediumButtonTextStyle = ButtonDefaults.textStyleFor(mediumButtonSize)

                    if (!hasMediaOrEmoji) {
                        Button(
                            onClick = { showSelectSourceDialog = true },
                            modifier = Modifier.heightIn(min = mediumButtonSize),
                            shapes = mediumButtonShapes,
                            contentPadding = mediumButtonPadding
                        ) {
                            Text(
                                text = "Add",
                                style = mediumButtonTextStyle,
                                fontFamily = LocalAppFontFamily.current
                            )
                        }
                    } else {
                        ButtonGroup(
                            overflowIndicator = { menuState ->
                                ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            customItem(
                                buttonGroupContent = {
                                    val editInteractionSource = remember { MutableInteractionSource() }
                                    Button(
                                        onClick = { showSelectSourceDialog = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = mediumButtonSize)
                                            .animateWidth(editInteractionSource),
                                        shapes = mediumButtonShapes,
                                        contentPadding = mediumButtonPadding,
                                        interactionSource = editInteractionSource
                                    ) {
                                        Text(
                                            text = "Change",
                                            style = mediumButtonTextStyle,
                                            fontFamily = LocalAppFontFamily.current,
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
                                                text = "Change",
                                                fontFamily = LocalAppFontFamily.current
                                            )
                                        },
                                        onClick = {
                                            state.dismiss()
                                            showSelectSourceDialog = true
                                        }
                                    )
                                }
                            )

                            customItem(
                                buttonGroupContent = {
                                    val removeInteractionSource = remember { MutableInteractionSource() }
                                    Button(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                            val updated = GroupStore.removeGroupPhoto(context, groupId)
                                            group = updated.find { it.id == groupId }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = mediumButtonSize)
                                            .animateWidth(removeInteractionSource),
                                        shapes = mediumButtonShapes,
                                        contentPadding = mediumButtonPadding,
                                        interactionSource = removeInteractionSource
                                    ) {
                                        Text(
                                            text = "Remove",
                                            style = mediumButtonTextStyle,
                                            fontFamily = LocalAppFontFamily.current,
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
                                                text = "Remove",
                                                fontFamily = LocalAppFontFamily.current
                                            )
                                        },
                                        onClick = {
                                            state.dismiss()
                                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                            val updated = GroupStore.removeGroupPhoto(context, groupId)
                                            group = updated.find { it.id == groupId }
                                        }
                                    )
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    TextField(
                        state = groupNameState,
                        textStyle = LocalTextStyle.current.copy(
                            fontFamily = LocalAppFontFamily.current
                        ),
                        label = {
                            Text(
                                text = "Name",
                                fontFamily = LocalAppFontFamily.current
                            )
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_group),
                                contentDescription = null
                            )
                        },
                        lineLimits = TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done
                        ),
                        onKeyboardAction = { focusManager.clearFocus() },
                        shape = TextFieldDefaults.roundedShape,
                        colors = TextFieldDefaults.tonalColors().copy(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceBright,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceBright
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Expandable Boxes radio segmented list (owner only)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SectionHeader(
                            title = "Boxes",
                            modifier = Modifier.padding(bottom = 4.dp)
                        )

                        val boxHeaderLabel = selectedBox?.let { box ->
                            BoxManager.getBoxDisplayName(box, uiState.userBoxes, uiState.boxNames)
                        } ?: "Select box"
                        val totalBoxRows = if (isBoxesExpanded) 1 + availableBoxes.size else 1

                        ExpressiveSegmentedListItem(
                            index = 0,
                            count = totalBoxRows,
                            label = boxHeaderLabel,
                            subtext = if (selectedBox != null) "Selected box" else "Choose a box to share photos",
                            trailingContent = {
                                Icon(
                                    painter = painterResource(id = if (isBoxesExpanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more),
                                    contentDescription = if (isBoxesExpanded) "Collapse boxes" else "Expand boxes"
                                )
                            },
                            onClick = { isBoxesExpanded = !isBoxesExpanded }
                        )

                        AnimatedVisibility(visible = isBoxesExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectableGroup(),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                availableBoxes.forEachIndexed { idx, box ->
                                    val isSelected = selectedBox == box
                                    val displayName = BoxManager.getBoxDisplayName(box, uiState.userBoxes, uiState.boxNames)
                                    ExpressiveSegmentedListItem(
                                        index = idx + 1,
                                        count = totalBoxRows,
                                        label = displayName,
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
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            val updated = GroupStore.updateSelectedBox(context, groupId, box)
                                            group = updated.find { it.id == groupId }
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = group?.name.orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = LocalAppFontFamily.current,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (group != null) {
                        Spacer(modifier = Modifier.height(16.dp))

                        val notifCheckPainter = painterResource(id = R.drawable.ic_check)
                        val notifClosePainter = painterResource(id = R.drawable.ic_close)
                        ExpressiveSegmentedListItem(
                            index = 0,
                            count = 1,
                            label = "Notifications",
                            trailingContent = {
                                androidx.compose.material3.Switch(
                                    checked = notificationsEnabled,
                                    onCheckedChange = { checked ->
                                        haptic.performHapticFeedback(
                                            if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                                        )
                                        val updated = GroupStore.toggleGroupNotifications(context, groupId)
                                        group = updated.find { it.id == groupId }
                                    },
                                    colors = androidx.compose.material3.SwitchDefaults.colors(
                                        checkedIconColor = MaterialTheme.colorScheme.primary
                                    ),
                                    thumbContent = {
                                        Icon(
                                            painter = if (notificationsEnabled) notifCheckPainter else notifClosePainter,
                                            contentDescription = null,
                                            modifier = Modifier.size(androidx.compose.material3.SwitchDefaults.IconSize)
                                        )
                                    }
                                )
                            },
                            onClick = {
                                val next = !notificationsEnabled
                                haptic.performHapticFeedback(
                                    if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                                )
                                val updated = GroupStore.toggleGroupNotifications(context, groupId)
                                group = updated.find { it.id == groupId }
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Expandable Members segmented list
                if (owner != null) {
                    Spacer(modifier = Modifier.height(20.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SectionHeader(
                            title = if (members.size == 1) "1 Member" else "${members.size} Members",
                            modifier = Modifier.padding(bottom = 4.dp)
                        )

                        val hasOtherMembers = otherMembers.isNotEmpty()
                        val totalMemberRows = if (isMembersExpanded && hasOtherMembers) 1 + otherMembers.size else 1
                        val currentUserName = uiState.profileName.trim()
                        val currentUserPhotoUri = uiState.profilePhotoUri

                        val isOwnerCurrentUser = (owner.id == "owner_self") ||
                            (currentUid != null && owner.id == currentUid) ||
                            (owner.isOwner && isOwner) ||
                            owner.name.equals("You", ignoreCase = true)
                        val ownerDisplayName = if (isOwnerCurrentUser && currentUserName.isNotBlank()) currentUserName else owner.name
                        val ownerPhotoUri = if (isOwnerCurrentUser) currentUserPhotoUri else ""

                        ExpressiveSegmentedListItem(
                            index = 0,
                            count = totalMemberRows,
                            label = ownerDisplayName,
                            subtext = "Owner",
                            icon = R.drawable.ic_person_filled,
                            leadingContent = if (ownerPhotoUri.isNotBlank()) {
                                {
                                    AsyncImage(
                                        model = ownerPhotoUri,
                                        contentDescription = ownerDisplayName,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            } else {
                                null
                            },
                            trailingContent = if (hasOtherMembers) {
                                {
                                    Icon(
                                        painter = painterResource(id = if (isMembersExpanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more),
                                        contentDescription = if (isMembersExpanded) "Collapse members" else "Expand members"
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = if (hasOtherMembers) {
                                { isMembersExpanded = !isMembersExpanded }
                            } else {
                                null
                            }
                        )

                        if (hasOtherMembers) {
                            AnimatedVisibility(visible = isMembersExpanded) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    otherMembers.forEachIndexed { idx, member ->
                                        val isCurrentUser = (currentUid != null && member.id == currentUid) ||
                                            member.id.startsWith("member_") ||
                                            member.name.equals("You", ignoreCase = true)
                                        val memberDisplayName = if (isCurrentUser && currentUserName.isNotBlank()) currentUserName else member.name
                                        val memberPhotoUri = if (isCurrentUser) currentUserPhotoUri else ""
                                        ExpressiveSegmentedListItem(
                                            index = idx + 1,
                                            count = totalMemberRows,
                                            label = memberDisplayName,
                                            icon = R.drawable.ic_person_filled,
                                            leadingContent = if (memberPhotoUri.isNotBlank()) {
                                                {
                                                    AsyncImage(
                                                        model = memberPhotoUri,
                                                        contentDescription = memberDisplayName,
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .clip(CircleShape),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                }
                                            } else {
                                                null
                                            },
                                            trailingContent = if (isOwner) {
                                                {
                                                    IconButton(
                                                        onClick = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                                            val updated = GroupStore.removeMember(context, groupId, member.id)
                                                            group = updated.find { it.id == groupId }
                                                        }
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(id = R.drawable.ic_person_remove),
                                                            contentDescription = "Remove $memberDisplayName"
                                                        )
                                                    }
                                                }
                                            } else {
                                                null
                                            },
                                            onClick = null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isOwner) {
                    Spacer(modifier = Modifier.height(20.dp))

                    val smallButtonHeight = ButtonDefaults.MinHeight
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            showDeleteConfirm = true
                        },
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = ButtonDefaults.contentPaddingFor(smallButtonHeight),
                        modifier = Modifier.height(smallButtonHeight)
                    ) {
                        Text(
                            text = "Delete group",
                            fontFamily = LocalAppFontFamily.current
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showSelectSourceDialog) {
        val sources = listOf("Media picker", "Emoji")
        AlertDialog(
            onDismissRequest = { showSelectSourceDialog = false },
            title = {
                Text(
                    text = "Select source",
                    fontFamily = LocalAppFontFamily.current
                )
            },
            text = {
                Column(modifier = Modifier.selectableGroup()) {
                    sources.forEach { option ->
                        val isSelected = selectedSourceOption == option
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .selectable(
                                    selected = isSelected,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        selectedSourceOption = option
                                    },
                                    role = Role.RadioButton
                                )
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = option,
                                style = MaterialTheme.typography.bodyLarge,
                                fontFamily = LocalAppFontFamily.current
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSelectSourceDialog = false
                        if (selectedSourceOption == "Emoji") {
                            emojiDraft = ""
                            isEditingEmoji = true
                        } else {
                            isEditingEmoji = false
                            launchMediaPicker()
                        }
                    }
                ) {
                    Text(
                        text = "OK",
                        fontFamily = LocalAppFontFamily.current
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showSelectSourceDialog = false }) {
                    Text(
                        text = "Cancel",
                        fontFamily = LocalAppFontFamily.current
                    )
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = {
                Text(
                    text = "Delete group?",
                    fontFamily = LocalAppFontFamily.current
                )
            },
            text = {
                Text(
                    text = "This will remove \"${group?.name ?: "this group"}\" from your groups.",
                    fontFamily = LocalAppFontFamily.current
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        showDeleteConfirm = false
                        GroupStore.deleteGroup(context, groupId)
                        (context as? ComponentActivity)?.apply {
                            setResult(android.app.Activity.RESULT_OK)
                            finish()
                        }
                    }
                ) {
                    Text(
                        text = "Delete",
                        fontFamily = LocalAppFontFamily.current
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(
                        text = "Cancel",
                        fontFamily = LocalAppFontFamily.current
                    )
                }
            }
        )
    }
}

private fun extractLastGrapheme(text: String): String {
    if (text.isEmpty()) return ""
    val iterator = java.text.BreakIterator.getCharacterInstance()
    iterator.setText(text)
    val end = iterator.last()
    val start = iterator.previous()
    return if (start != java.text.BreakIterator.DONE && end != java.text.BreakIterator.DONE && start < end) {
        text.substring(start, end)
    } else {
        ""
    }
}
