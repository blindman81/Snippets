package com.android.snippets.ui.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.graphics.shapes.toPath
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Size
import coil3.toBitmap
import com.android.snippets.data.preferences.ShotLocationPrefs
import com.android.snippets.model.Photo
import com.android.snippets.ui.shapes.CookiePolygon
import com.android.snippets.ui.theme.getAppColorScheme
import com.ln.android.snippets.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

object PNGMediaSaver {

    private val cachedFonts = mutableMapOf<String, Typeface>()

    private fun getCustomTypeface(context: Context, variationSettings: String): Typeface? {
        val cached = cachedFonts[variationSettings]
        if (cached != null) return cached

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val cacheFile = File(context.cacheDir, "google_sans_flex_temp.ttf")
                if (!cacheFile.exists()) {
                    context.resources.openRawResource(R.font.google_sans_flex).use { input ->
                        FileOutputStream(cacheFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                val typeface = Typeface.Builder(cacheFile)
                    .setFontVariationSettings(variationSettings)
                    .build()
                if (typeface != null) {
                    cachedFonts[variationSettings] = typeface
                    return typeface
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return try {
            ResourcesCompat.getFont(context, R.font.google_sans_flex)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveStaticShotToGallery(
        context: Context,
        photo: Photo,
        snippets: List<String>,
        isDark: Boolean = false,
        bgColor: Int = Color.BLACK,
        showTime: Boolean = true,
        locationText: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val bitmap = createStaticShotBitmap(context, photo, snippets, isDark, bgColor, showTime, locationText)
                ?: return@withContext false

            val fileName = "Static_Shot_${System.currentTimeMillis()}.png"
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Snippets")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                ?: run {
                    bitmap.recycle()
                    return@withContext false
                }

            val outputStream: OutputStream? = resolver.openOutputStream(imageUri)
            outputStream?.use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(imageUri, contentValues, null, null)
            }
            bitmap.recycle()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun getShareableStaticShotUri(
        context: Context,
        photo: Photo,
        snippets: List<String>,
        isDark: Boolean = false,
        bgColor: Int = Color.BLACK,
        showTime: Boolean = true,
        locationText: String? = null
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val bitmap = createStaticShotBitmap(context, photo, snippets, isDark, bgColor, showTime, locationText)
                ?: return@withContext null

            val cachePath = File(context.cacheDir, "images")
            cachePath.mkdirs()
            val safeId = photo.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(cachePath, "share_static_shot_$safeId.png")
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }

            bitmap.recycle()
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private suspend fun createStaticShotBitmap(
        context: Context,
        photo: Photo,
        snippets: List<String>,
        isDark: Boolean,
        bgColor: Int,
        showTime: Boolean = true,
        overrideLocationText: String? = null
    ): Bitmap? {
        val width = 1440
        val height = 2880
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val colorScheme = getAppColorScheme(context, isDark = false)
        val surfaceColor = colorScheme.surface.toArgb()
        val onSurfaceColor = colorScheme.onSurface.toArgb()

        val photoBitmap = runCoil(context, photo.uri)

        // 1. Clip card to 16dp corner radius and draw Background (Fallback solid color first, then blurred photo if loaded)
        val cornerRadius = 16f * (width / 360f)
        val cardPath = Path().apply {
            addRoundRect(
                RectF(0f, 0f, width.toFloat(), height.toFloat()),
                cornerRadius,
                cornerRadius,
                Path.Direction.CW
            )
        }
        canvas.clipPath(cardPath)
        canvas.drawColor(bgColor)

        val blurredBackground = if (photoBitmap != null) {
            val bg = createBlurredBackground(photoBitmap, width, height)
            val blurPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                isFilterBitmap = true
                isDither = true
            }
            canvas.drawBitmap(bg, 0f, 0f, blurPaint)

            val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                alpha = (255 * 0.5f).toInt()
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
            bg
        } else null

        // 2. Draw Photo in the Cookie Shape centered vertically (matching ShotScreen)
        val cx = width / 2f
        val centerX = cx
        val cy = height / 2f
        val radius = 624f
        val targetSize = 2 * radius // 1248f

        val path = CookiePolygon.toPath()
        val bounds = RectF()
        path.computeBounds(bounds, true)
        val matrix = Matrix()
        matrix.postTranslate(-bounds.left, -bounds.top)
        val scaleX = if (bounds.width() > 0f) targetSize / bounds.width() else 1f
        val scaleY = if (bounds.height() > 0f) targetSize / bounds.height() else 1f
        matrix.postScale(scaleX, scaleY)
        matrix.postTranslate(cx - radius, cy - radius)
        path.transform(matrix)

        if (photoBitmap != null) {
            canvas.save()
            canvas.clipPath(path)

            val srcWidth = photoBitmap.width.toFloat()
            val srcHeight = photoBitmap.height.toFloat()
            val scale = (targetSize * 1.25f) / minOf(srcWidth, srcHeight)
            val scaledWidth = srcWidth * scale
            val scaledHeight = srcHeight * scale
            val focusOffsetX = cx - scaledWidth * 0.5f
            val focusOffsetY = cy - scaledHeight * 0.5f

            val imgMatrix = Matrix()
            imgMatrix.postScale(scale, scale)
            imgMatrix.postTranslate(focusOffsetX, focusOffsetY)

            canvas.drawBitmap(photoBitmap, imgMatrix, null)
            canvas.restore()
            photoBitmap.recycle()
        } else {
            val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = surfaceColor
            }
            canvas.drawPath(path, placeholderPaint)
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 16f
            color = surfaceColor
        }
        canvas.drawPath(path, borderPaint)

        // 3. Draw Header: Label & Photo Name (Left) | Calendar & Date/Time (Center) | Location (Right)
        val is24Hour = DateFormat.is24HourFormat(context)
        val timeFormat = if (is24Hour) "HH:mm" else "h:mm a"
        val datePattern = if (showTime) "EEE, d MMM, $timeFormat" else "EEE, d MMM"
        val dateString = SimpleDateFormat(datePattern, Locale.getDefault()).format(Date(photo.date)).uppercase()
        val showLocation = ShotLocationPrefs.isLocationShownInShots(context, photo.id)
        val locationText = if (showLocation) {
            overrideLocationText ?: photo.locationName?.trim()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val photoName = photo.name?.takeIf { it.isNotBlank() }

        val hasRating = photo.rating > 0
        val scaleFactor = width / 360f
        val paddingX = 48f
        val circleSize = 32f * scaleFactor
        val circleRadius = circleSize / 2f
        val pillH = 26f * scaleFactor
        val pillRadius = pillH / 2f
        val pillTextSize = 10f * scaleFactor
        val iconSize = 16f * scaleFactor
        val circleToPillGap = 8f * scaleFactor
        val rowGap = 6f * scaleFactor
        val pillHorizontalPadding = 10f * scaleFactor
        val maxPillWidth = (width - paddingX * 2 - circleSize - circleToPillGap).coerceAtLeast(10f)

        val surfaceBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = surfaceColor
            style = Paint.Style.FILL
        }

        fun drawCircleIconRow(topY: Float, text: String, iconRes: Int): Float {
            val rowCenterY = topY + circleRadius
            val cxCircle = paddingX + circleRadius
            canvas.drawCircle(cxCircle, rowCenterY, circleRadius, surfaceBgPaint)

            val iconDrawable = ResourcesCompat.getDrawable(context.resources, iconRes, null)
            if (iconDrawable != null) {
                val ix = cxCircle - iconSize / 2f
                val iy = rowCenterY - iconSize / 2f
                iconDrawable.setBounds(ix.toInt(), iy.toInt(), (ix + iconSize).toInt(), (iy + iconSize).toInt())
                val tinted = iconDrawable.mutate()
                DrawableCompat.setTint(tinted, onSurfaceColor)
                tinted.draw(canvas)
            }

            val pillTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = onSurfaceColor
                textSize = pillTextSize
                typeface = getCustomTypeface(context, "'wght' 600, 'ROND' 100")
                    ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val maxTextW = (maxPillWidth - pillHorizontalPadding * 2).coerceAtLeast(10f)
            val ellipsized = TextUtils.ellipsize(text, pillTextPaint, maxTextW, TextUtils.TruncateAt.END).toString()
            val textW = pillTextPaint.measureText(ellipsized)
            val pillLeft = paddingX + circleSize + circleToPillGap
            val pillW = pillHorizontalPadding * 2 + textW
            val pillTop = rowCenterY - pillH / 2f
            canvas.drawRoundRect(
                RectF(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH),
                pillRadius,
                pillRadius,
                surfaceBgPaint
            )

            val textY = rowCenterY - ((pillTextPaint.descent() + pillTextPaint.ascent()) / 2f)
            pillTextPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(ellipsized, pillLeft + pillHorizontalPadding, textY, pillTextPaint)
            return pillLeft + pillW
        }

        // Order: Profile (if configured), Calendar, Photo name (with trailing star rating), Location name
        var nextPillTop = 72f
        val profilePrefs = com.android.snippets.data.preferences.UserPreferencesRepository.getInstance(context)
        val cachedPrefs = runCatching { profilePrefs.userPreferencesFlow.first() }.getOrNull()
        val profileName = cachedPrefs?.profileName?.trim().orEmpty()
        val profilePhotoUri = cachedPrefs?.profilePhotoUri?.trim().orEmpty()
        if (profileName.isNotBlank() || profilePhotoUri.isNotBlank()) {
            val rowCenterY = nextPillTop + circleRadius
            val cxCircle = paddingX + circleRadius
            canvas.drawCircle(cxCircle, rowCenterY, circleRadius, surfaceBgPaint)
            val profileBmp = if (profilePhotoUri.isNotBlank()) {
                runCoil(context, Uri.parse(profilePhotoUri))
            } else null
            if (profileBmp != null) {
                val clipPath = Path().apply { addCircle(cxCircle, rowCenterY, circleRadius, Path.Direction.CW) }
                canvas.save()
                canvas.clipPath(clipPath)
                val pScale = circleSize / minOf(profileBmp.width.toFloat(), profileBmp.height.toFloat())
                val pMatrix = Matrix().apply {
                    postScale(pScale, pScale)
                    postTranslate(
                        cxCircle - profileBmp.width * pScale * 0.5f,
                        rowCenterY - profileBmp.height * pScale * 0.5f
                    )
                }
                canvas.drawBitmap(profileBmp, pMatrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                canvas.restore()
                profileBmp.recycle()
            } else {
                val iconDrawable = ResourcesCompat.getDrawable(context.resources, R.drawable.ic_person_outlined, null)
                if (iconDrawable != null) {
                    val ix = cxCircle - iconSize / 2f
                    val iy = rowCenterY - iconSize / 2f
                    iconDrawable.setBounds(ix.toInt(), iy.toInt(), (ix + iconSize).toInt(), (iy + iconSize).toInt())
                    val tinted = iconDrawable.mutate()
                    DrawableCompat.setTint(tinted, onSurfaceColor)
                    tinted.draw(canvas)
                }
            }
            if (profileName.isNotBlank()) {
                val pillTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = onSurfaceColor
                    textSize = pillTextSize
                    typeface = getCustomTypeface(context, "'wght' 600, 'ROND' 100")
                        ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val maxTextW = (maxPillWidth - pillHorizontalPadding * 2).coerceAtLeast(10f)
                val ellipsized = TextUtils.ellipsize(profileName, pillTextPaint, maxTextW, TextUtils.TruncateAt.END).toString()
                val textW = pillTextPaint.measureText(ellipsized)
                val pillLeft = paddingX + circleSize + circleToPillGap
                val pillW = pillHorizontalPadding * 2 + textW
                val pillTop = rowCenterY - pillH / 2f
                canvas.drawRoundRect(RectF(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH), pillRadius, pillRadius, surfaceBgPaint)
                val textY = rowCenterY - ((pillTextPaint.descent() + pillTextPaint.ascent()) / 2f)
                pillTextPaint.textAlign = Paint.Align.LEFT
                canvas.drawText(ellipsized, pillLeft + pillHorizontalPadding, textY, pillTextPaint)
            }
            nextPillTop += circleSize + rowGap
        }

        drawCircleIconRow(nextPillTop, dateString, R.drawable.ic_calendar_month)
        nextPillTop += circleSize + rowGap

        if (!photoName.isNullOrBlank()) {
            val namePillRight = drawCircleIconRow(nextPillTop, photoName, R.drawable.ic_label)
            if (hasRating) {
                val starSize = 18f * scaleFactor
                val starLeft = namePillRight + 6f * scaleFactor
                val starTop = nextPillTop + (circleSize - starSize) / 2f
                val starRes = if (photo.rating >= 4) R.drawable.ic_star_filled else R.drawable.ic_star_half
                val starDrawable = ResourcesCompat.getDrawable(context.resources, starRes, null)
                if (starDrawable != null) {
                    starDrawable.setBounds(
                        starLeft.toInt(),
                        starTop.toInt(),
                        (starLeft + starSize).toInt(),
                        (starTop + starSize).toInt()
                    )
                    val tinted = starDrawable.mutate()
                    DrawableCompat.setTint(tinted, surfaceColor)
                    tinted.draw(canvas)
                }
            }
            nextPillTop += circleSize + rowGap
        }

        if (!locationText.isNullOrBlank()) {
            drawCircleIconRow(nextPillTop, locationText, R.drawable.ic_location_on_outlined)
        }

        // 4. Draw Snippets Cloud
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        data class PlacedPill(
            val text: String,
            val w: Float,
            val h: Float,
            val boundingW: Float,
            val boundingH: Float,
            val textSize: Float,
            val color: Int,
            val rot: Float,
            val typeface: Typeface
        )

        val maxRowWidth = 1100f
        val spacingX = 48f
        val spacingY = 48f

        val rows = mutableListOf<MutableList<PlacedPill>>()
        val rowHeights = mutableListOf<Float>()
        var currentRow = mutableListOf<PlacedPill>()
        var currentRowWidth = 0f
        var currentRowHeight = 0f

        snippets.forEach { text ->
            val trimmedText = text.trim()
            val colorInt = colorScheme.surface.toArgb()
            val stableRandom = Random(trimmedText.hashCode().toLong())
            val personality = stableRandom.nextInt(0, 5)
            val rotation = stableRandom.nextFloat() * 16f - 8f
            val scalingFactor = DistributionMath.getCloudScalingFactor(snippets.size) * 0.78f

            val typeface = getCustomTypeface(context, "'wght' 600, 'ROND' 100")
                ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    Typeface.create(Typeface.DEFAULT, 600, false)
                } else {
                    Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }

            val baseFontSize = when (personality) {
                0, 1 -> 24f
                2, 3 -> 18f
                else -> 14f
            }
            var size = (baseFontSize * scalingFactor) * scaleFactor

            textPaint.typeface = typeface
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                textPaint.fontVariationSettings = "'wght' 600, 'ROND' 100"
            }
            textPaint.letterSpacing = 0f

            textPaint.textSize = size
            val textBounds = Rect()
            textPaint.getTextBounds(text, 0, text.length, textBounds)
            var pillW = textBounds.width() + (textPaint.textSize * 1.5f)
            val pillH = textBounds.height() + (textPaint.textSize * 1.2f)

            if (pillW > maxRowWidth) {
                val downscaleRatio = maxRowWidth / pillW
                size *= downscaleRatio
                textPaint.textSize = size
                textPaint.getTextBounds(text, 0, text.length, textBounds)
                pillW = textBounds.width() + (textPaint.textSize * 1.5f)
            }

            val rad = Math.toRadians(rotation.toDouble())
            val absCos = abs(cos(rad)).toFloat()
            val absSin = abs(sin(rad)).toFloat()
            val boundingW = pillW * absCos + pillH * absSin
            val boundingH = pillH * absCos + pillW * absSin

            if (currentRow.isNotEmpty() && currentRowWidth + spacingX + boundingW > maxRowWidth) {
                rows.add(currentRow)
                rowHeights.add(currentRowHeight)
                currentRow = mutableListOf()
                currentRowWidth = 0f
                currentRowHeight = 0f
            }

            currentRow.add(PlacedPill(text, pillW, pillH, boundingW, boundingH, size, colorInt, rotation, typeface))
            currentRowWidth += boundingW + (if (currentRow.size > 1) spacingX else 0f)
            currentRowHeight = maxOf(currentRowHeight, boundingH)
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
            rowHeights.add(currentRowHeight)
        }

        val snippetAreaTop = (height / 2f) + 624f + 48f
        val snippetAreaBottom = height - 96f
        val snippetAreaHeight = (snippetAreaBottom - snippetAreaTop).coerceAtLeast(1f)
        val totalHeight = rowHeights.sum() + (rows.size - 1) * spacingY
        val fitScale = (snippetAreaHeight / totalHeight.coerceAtLeast(1f)).coerceAtMost(1f)
        val scaledSpacingX = spacingX * fitScale
        val scaledSpacingY = spacingY * fitScale
        val scaledTotalHeight = (rowHeights.sum() * fitScale) + (rows.size - 1) * scaledSpacingY
        var currentY = snippetAreaTop + ((snippetAreaHeight - scaledTotalHeight) / 2f).coerceAtLeast(0f)

        rows.forEachIndexed { rowIndex, row ->
            val rowHeight = rowHeights[rowIndex] * fitScale
            val rowWidth = row.sumOf { (it.boundingW * fitScale).toDouble() }.toFloat() + (row.size - 1) * scaledSpacingX
            var currentX = centerX - (rowWidth / 2f)
            val centerY = currentY + (rowHeight / 2f)

            row.forEach { pill ->
                val scaledBoundingW = pill.boundingW * fitScale
                val scaledW = pill.w * fitScale
                val scaledH = pill.h * fitScale
                val x = currentX + (scaledBoundingW / 2f)
                val y = centerY

                canvas.save()
                canvas.rotate(pill.rot, x, y)
                textPaint.color = colorScheme.primary.toArgb()
                textPaint.textSize = pill.textSize * fitScale
                textPaint.typeface = pill.typeface
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    textPaint.fontVariationSettings = "'wght' 600, 'ROND' 100"
                }
                textPaint.letterSpacing = 0f

                val pillPath = Path().apply {
                    val corner = scaledH / 2f
                    addRoundRect(
                        RectF(0f, 0f, scaledW, scaledH),
                        corner,
                        corner,
                        Path.Direction.CW
                    )
                    offset(x - (scaledW / 2f), y - (scaledH / 2f))
                }

                pillPaint.style = Paint.Style.FILL
                pillPaint.color = pill.color
                pillPaint.alpha = 255
                canvas.drawPath(pillPath, pillPaint)

                val currentBounds = Rect()
                textPaint.getTextBounds(pill.text, 0, pill.text.length, currentBounds)
                val textY = y - currentBounds.exactCenterY() + textPaint.textSize * 0.06f
                canvas.drawText(pill.text, x, textY, textPaint)
                canvas.restore()

                currentX += scaledBoundingW + scaledSpacingX
            }
            currentY += rowHeight + scaledSpacingY
        }

        blurredBackground?.recycle()
        return bitmap
    }

    private suspend fun runCoil(context: Context, uri: Uri): Bitmap? {
        return try {
            val request = ImageRequest.Builder(context)
                .data(uri)
                .size(Size(1440, 2560))
                .precision(Precision.INEXACT)
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .build()
            val result = context.imageLoader.execute(request)
            result.image?.toBitmap()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun createBlurredBackground(src: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap =
        BitmapBlurHelper.createBlurredBackground(src, targetWidth, targetHeight)
}
