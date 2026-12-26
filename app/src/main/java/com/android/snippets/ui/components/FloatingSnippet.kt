package com.android.snippets.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.snippets.ui.theme.getAppColorScheme
import com.android.snippets.ui.theme.getSnippetTextStyle
import com.android.snippets.ui.util.DistributionMath
import com.android.snippets.ui.util.rotateWithBounds
import kotlin.random.Random

private data class SnippetTier(
    val fontSizeSp: Int,
    val horizontalPaddingDp: Int,
    val verticalPaddingDp: Int,
    val baseTypography: TextStyle
)

@Composable
fun FloatingSnippet(
    text: String,
    total: Int,
    dynamicColors: Boolean = true,
    maxWidthBoundary: Dp = 360.dp,
    sizeScale: Float = 1f
) {
    val scalingFactor = DistributionMath.getCloudScalingFactor(total) * sizeScale
    val (personality, rotation) = remember(text) {
        val rng = Random(text.hashCode().toLong())
        rng.nextInt(0, 5) to (rng.nextFloat() * 16f - 8f)
    }

    val tier = when (personality) {
        0, 1 -> SnippetTier(24, 24, 12, MaterialTheme.typography.headlineMedium)
        2, 3 -> SnippetTier(18, 18, 9, MaterialTheme.typography.titleLarge)
        else -> SnippetTier(14, 12, 6, MaterialTheme.typography.labelLarge)
    }

    val edgePadding = 24.dp
    val rotationGutter = 18.dp
    val maxSnippetWidth = (maxWidthBoundary - (edgePadding * 2) - rotationGutter).coerceAtLeast(96.dp)
    val density = LocalDensity.current

    val emojiCount = text.count { it.code > 0x2000 }
    val nonEmojiCount = text.length - emojiCount
    val estimatedPillWidth = with(density) {
        (
            (nonEmojiCount * tier.fontSizeSp * 0.6f) +
                (emojiCount * tier.fontSizeSp * 1.5f) +
                (tier.fontSizeSp * 2.5f)
            ).sp.toDp()
    } * scalingFactor

    val finalScaling = if (estimatedPillWidth > maxSnippetWidth) {
        scalingFactor * (maxSnippetWidth / estimatedPillWidth)
    } else {
        scalingFactor
    }

    val textStyle = getSnippetTextStyle(
        base = tier.baseTypography.copy(
            fontSize = (tier.fontSizeSp * finalScaling).sp,
            fontWeight = FontWeight.SemiBold
        )
    )

    val context = LocalContext.current
    val snippetColorScheme = remember(context, dynamicColors) {
        getAppColorScheme(context, isDark = false, dynamicColors = dynamicColors)
    }
    val paddingScale = finalScaling.coerceAtMost(1.5f)

    Box(modifier = Modifier.rotateWithBounds(rotation)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .widthIn(max = maxSnippetWidth)
                .clip(CircleShape)
                .background(snippetColorScheme.surface)
        ) {
            Text(
                text = text,
                style = textStyle,
                color = snippetColorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .offset(y = 1.dp)
                    .padding(
                        horizontal = (tier.horizontalPaddingDp * paddingScale).dp,
                        vertical = (tier.verticalPaddingDp * paddingScale).dp
                    )
            )
        }
    }
}
