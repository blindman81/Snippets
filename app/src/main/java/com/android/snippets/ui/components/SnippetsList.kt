package com.android.snippets.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.snippets.ui.theme.LocalAppFontFamily
import com.android.snippets.ui.theme.getSnippetTextStyle
import com.android.snippets.ui.util.hapticCombinedClickable

private val SnippetsContainerShape = RoundedCornerShape(
    topStart = 4.dp,
    topEnd = 4.dp,
    bottomEnd = 16.dp,
    bottomStart = 16.dp
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SnippetsList(
    snippets: List<String>,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    horizontalPadding: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .padding(horizontal = horizontalPadding)
            .fillMaxWidth()
            .clip(SnippetsContainerShape)
            .hapticCombinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = SnippetsContainerShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        if (snippets.isEmpty()) {
            Box(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "Tap the photo to Add a Snippet, Rate photo and more",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = LocalAppFontFamily.current
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.Start),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                snippets.forEach { snippet ->
                    SnippetPill(
                        snippet = snippet,
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                }
            }
        }
    }
}

@Composable
fun NoSnippetsYetText(
    style: TextStyle,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
    modifier: Modifier = Modifier
) {
    Text(
        text = "No Snippets yet",
        style = style.copy(
            fontFamily = LocalAppFontFamily.current
        ),
        color = color,
        modifier = modifier
    )
}

@Composable
fun SnippetPill(
    snippet: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    defaultTextColor: Color = MaterialTheme.colorScheme.primary,
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
) {
    val resolvedTextStyle = getSnippetTextStyle(textStyle.copy(fontWeight = FontWeight.Medium))

    Surface(
        shape = CircleShape,
        color = containerColor,
        border = null,
        modifier = modifier
            .wrapContentWidth()
            .clip(CircleShape)
            .hapticCombinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = Modifier.padding(contentPadding),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = snippet,
                style = resolvedTextStyle,
                color = defaultTextColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }
    }
}
