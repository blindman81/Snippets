package com.android.snippets.ui.shapes

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val CookiePolygon: RoundedPolygon = MaterialShapes.Cookie9Sided

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun cookieShape(): Shape = CookiePolygon.toShape()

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
