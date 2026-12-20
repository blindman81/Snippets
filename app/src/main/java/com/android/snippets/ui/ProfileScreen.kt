package com.android.snippets.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.android.snippets.ui.components.SmallFlexibleAppBar
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect
import com.android.snippets.viewmodel.ProfileViewModel
import com.ln.android.snippets.R

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProfileScreen(viewModel: ProfileViewModel) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val scrollState = rememberScrollState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.setProfilePhoto(uri)
        }
    }

    val launchMediaPicker = {
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        mediaPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val hasPhoto = viewModel.profilePhotoUri.isNotBlank()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SmallFlexibleAppBar(
                title = "Profile",
                onNavigationClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    backDispatcher?.onBackPressed()
                        ?: (context as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed()
                        ?: (context as? ComponentActivity)?.finish()
                },
                scrollBehavior = scrollBehavior,
                scrollableState = scrollState
            )
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState, overscrollEffect = overscrollEffect)
                    .heightIn(min = maxHeight)
                    .adaptiveContentWidth(maxWidth = 600.dp)
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.size(120.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceBright
                ) {
                    if (hasPhoto) {
                        AsyncImage(
                            model = viewModel.profilePhotoUri,
                            contentDescription = "Profile picture",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_person_filled),
                            contentDescription = "Profile picture placeholder",
                            modifier = Modifier
                                .padding(34.dp)
                                .fillMaxSize(),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                val mediumButtonSize = ButtonDefaults.MediumContainerHeight
                val mediumButtonShapes = ButtonDefaults.shapesFor(mediumButtonSize)
                val mediumButtonPadding = ButtonDefaults.contentPaddingFor(mediumButtonSize)
                val mediumButtonTextStyle = ButtonDefaults.textStyleFor(mediumButtonSize)

                if (!hasPhoto) {
                    Button(
                        onClick = launchMediaPicker,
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
                                    onClick = launchMediaPicker,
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
                                        launchMediaPicker()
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
                                        viewModel.removeProfilePhoto()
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
                                        viewModel.removeProfilePhoto()
                                    }
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                TextField(
                    state = viewModel.profileNameState,
                    textStyle = LocalTextStyle.current.copy(
                        fontFamily = LocalAppFontFamily.current,
                        fontWeight = FontWeight.SemiBold
                    ),
                    label = {
                        Text(
                            text = "Name",
                            fontFamily = LocalAppFontFamily.current,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Person,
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

                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}
