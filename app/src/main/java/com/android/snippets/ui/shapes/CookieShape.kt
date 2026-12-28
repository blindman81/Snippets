package com.android.snippets.ui.shapes

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val CookiePolygon: RoundedPolygon = MaterialShapes.Cookie9Sided

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun cookieShape(): Shape = CookiePolygon.toShape()

@Composable
fun CookieIconSurface(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        shape = cookieShape(),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.size(size)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

fun cookiePath(cx: Float, cy: Float, radius: Float): Path {
    val diameter = 2f * radius
    val path = CookiePolygon.toPath()
    val bounds = RectF()
    path.computeBounds(bounds, true)
    val matrix = Matrix().apply {
        postTranslate(-bounds.left, -bounds.top)
        val sx = if (bounds.width() > 0f) diameter / bounds.width() else 1f
        val sy = if (bounds.height() > 0f) diameter / bounds.height() else 1f
        postScale(sx, sy)
        postTranslate(cx - radius, cy - radius)
    }
    path.transform(matrix)
    return path
}
