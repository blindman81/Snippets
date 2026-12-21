package com.android.snippets.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AddReaction
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.snippets.logic.BoxManager
import com.android.snippets.ui.components.ExpressiveSegmentedListItem
import com.android.snippets.ui.components.SectionHeader
import com.android.snippets.ui.components.StatusBarBrush
import com.android.snippets.ui.components.statusBarBlur
import com.android.snippets.ui.util.adaptiveContentWidth
import com.android.snippets.ui.util.rememberSpringVerticalOverscrollEffect

enum class EditBoxAction {
    ADD_PHOTOS,
    REMOVE_PHOTOS,
    EDIT_NAME,
    EDIT_EMOJI,
    DELETE_BOX
}

private data class EditBoxActionData(
    val id: EditBoxAction,
    val label: String,
    val subtext: String? = null,
    val icon: Any,
    val onClick: () -> Unit
)

@Composable
fun EditBoxScreen(
    box: String,
    userBoxes: List<String> = emptyList(),
    boxNames: Map<String, String> = emptyMap(),
    hasEmoji: Boolean = true,
    bottomPadding: Dp = 0.dp,
    onAction: (EditBoxAction) -> Unit
) {
    val scrollState = rememberScrollState()
    val overscrollEffect = rememberSpringVerticalOverscrollEffect(scrollState)

    val isHome = box == "Box" || box == "Home"

    val boxDisplayName = remember(box, userBoxes, boxNames) {
        BoxManager.getBoxDisplayName(box, userBoxes, boxNames)
    }
    val homeDisplayName = remember(userBoxes, boxNames) {
        BoxManager.getBoxDisplayName("Box", userBoxes, boxNames)
    }

    val actionSections = remember(box, boxDisplayName, homeDisplayName, isHome, hasEmoji) {
        val addSubtext = if (isHome) "To $boxDisplayName" else "From $homeDisplayName"
        val removeSubtext = "From $boxDisplayName"

        val addAndRemoveItems = listOfNotNull(
            EditBoxActionData(
                id = EditBoxAction.ADD_PHOTOS,
                label = "Add photos",
                subtext = addSubtext,
                icon = Icons.Rounded.AddAPhoto,
                onClick = { onAction(EditBoxAction.ADD_PHOTOS) }
            ),
            if (!isHome) EditBoxActionData(
                id = EditBoxAction.REMOVE_PHOTOS,
                label = "Remove photos",
                subtext = removeSubtext,
                icon = Icons.Rounded.Remove,
                onClick = { onAction(EditBoxAction.REMOVE_PHOTOS) }
            ) else null
        )

        val customizeItems = listOf(
            EditBoxActionData(
                id = EditBoxAction.EDIT_NAME,
                label = "Edit name",
                subtext = "Of $boxDisplayName",
                icon = Icons.AutoMirrored.Rounded.Label,
                onClick = { onAction(EditBoxAction.EDIT_NAME) }
            ),
            EditBoxActionData(
                id = EditBoxAction.EDIT_EMOJI,
                label = if (hasEmoji) "Edit emoji" else "Add emoji",
                subtext = if (hasEmoji) "Of $boxDisplayName" else "To $boxDisplayName",
                icon = if (hasEmoji) Icons.Rounded.Edit else Icons.Rounded.AddReaction,
                onClick = { onAction(EditBoxAction.EDIT_EMOJI) }
            )
        )

        val deleteItems = if (!isHome) {
            listOf(
                EditBoxActionData(
                    id = EditBoxAction.DELETE_BOX,
                    label = "Delete $boxDisplayName",
                    subtext = "Your photos will still be in $homeDisplayName",
                    icon = Icons.Rounded.Delete,
                    onClick = { onAction(EditBoxAction.DELETE_BOX) }
                )
            )
        } else {
            emptyList()
        }

        listOfNotNull(
            (if (isHome) "Add" else "Add and Remove") to addAndRemoveItems,
            "Customization" to customizeItems,
            if (deleteItems.isNotEmpty()) "Delete" to deleteItems else null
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
                actionSections.forEach { (sectionTitle, sectionItems) ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SectionHeader(
                            title = sectionTitle,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        sectionItems.forEachIndexed { index, action ->
                            ExpressiveSegmentedListItem(
                                index = index,
                                count = sectionItems.size,
                                label = action.label,
                                subtext = action.subtext,
                                icon = action.icon,
                                onClick = action.onClick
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
}
