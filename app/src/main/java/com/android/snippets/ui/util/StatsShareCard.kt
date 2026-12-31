package com.android.snippets.ui.util

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import android.widget.Toast
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.DrawableCompat
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.android.snippets.ui.shapes.cookiePath
import com.ln.android.snippets.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object StatsShareCard {

    suspend fun shareSectionStats(
        context: Context,
        sectionTitle: String,
        items: List<Triple<String, String, Int?>>,
        profileName: String,
        profilePhotoUri: String,
        colorScheme: ColorScheme
    ) {
        val uri = withContext(Dispatchers.IO) {
            createShareableStatsUri(
                context = context,
                sectionTitle = sectionTitle,
                items = items,
                profileName = profileName,
                profilePhotoUri = profilePhotoUri,
                colorScheme = colorScheme
            )
        }

        if (uri == null) {
            Toast.makeText(context, "Unable to share $sectionTitle", Toast.LENGTH_SHORT).show()
            return
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share $sectionTitle").apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Unable to open share sheet", Toast.LENGTH_SHORT).show()
        }
    }

    private suspend fun createShareableStatsUri(
        context: Context,
        sectionTitle: String,
        items: List<Triple<String, String, Int?>>,
        profileName: String,
        profilePhotoUri: String,
        colorScheme: ColorScheme
    ): Uri? {
        return try {
            val profileBitmap = loadProfileBitmap(context, profilePhotoUri)
            val appIconBitmap = loadAppIconBitmap(context)
            val bitmap = renderStatsBitmap(
                context = context,
                sectionTitle = sectionTitle,
                items = items,
                profileName = profileName.trim(),
                profileBitmap = profileBitmap,
                appIconBitmap = appIconBitmap,
                colorScheme = colorScheme
            )

            val cachePath = File(context.cacheDir, "images")
            cachePath.mkdirs()
            val safeTitle = sectionTitle.lowercase().replace(Regex("[^a-z0-9_-]"), "_")
            val file = File(cachePath, "share_stats_$safeTitle.png")
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            bitmap.recycle()
            appIconBitmap?.recycle()

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private suspend fun loadProfileBitmap(context: Context, profilePhotoUri: String): Bitmap? {
        if (profilePhotoUri.isBlank()) return null
        return try {
            val request = ImageRequest.Builder(context)
                .data(profilePhotoUri)
                .size(320, 320)
                .allowHardware(false)
                .build()
            context.imageLoader.execute(request).image?.toBitmap()
        } catch (_: Exception) {
            null
        }
    }

    private fun loadAppIconBitmap(context: Context): Bitmap? {
        return try {
            val size = 256
            val drawable = ResourcesCompat.getDrawable(
                context.resources,
                R.mipmap.ic_launcher_round,
                context.theme
            ) ?: return null
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun renderStatsBitmap(
        context: Context,
        sectionTitle: String,
        items: List<Triple<String, String, Int?>>,
        profileName: String,
        profileBitmap: Bitmap?,
        appIconBitmap: Bitmap?,
        colorScheme: ColorScheme
    ): Bitmap {
        val width = 1080
        val horizontalPadding = 64f
        val topPadding = 64f
        val bottomPadding = 72f
        val appIconSize = 88f
        val appIconGap = 24f
        val gapAfterBrandHeader = 44f
        val avatarSize = 200f
        val avatarRadius = avatarSize / 2f
        val gapAfterAvatar = 24f
        val gapAfterProfile = 56f
        val gapAfterHeader = 20f
        val itemGap = 6f
        val itemHeight = 148f
        val itemHorizontalPadding = 40f
        val outerRadius = 36f
        val innerRadius = 10f

        val bgColor = colorScheme.surface.toArgb()
        val cardColor = colorScheme.surfaceContainer.toArgb()
        val primaryColor = colorScheme.primary.toArgb()
        val onSurfaceColor = colorScheme.onSurface.toArgb()
        val onSurfaceVariantColor = colorScheme.onSurfaceVariant.toArgb()

        val semiBoldTypeface = loadGoogleSansFlexTypeface(context, "'ROND' 100, 'wght' 600")
            ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val boldTypeface = loadGoogleSansFlexTypeface(context, "'ROND' 100, 'wght' 700")
            ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val mediumTypeface = loadGoogleSansFlexTypeface(context, "'ROND' 100, 'wght' 500")
            ?: Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

        val brandTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceColor
            textSize = 40f
            typeface = semiBoldTypeface
        }
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceColor
            textSize = 46f
            typeface = semiBoldTypeface
            textAlign = Paint.Align.CENTER
        }
        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = 34f
            typeface = semiBoldTypeface
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceColor
            textSize = 38f
            typeface = boldTypeface
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceVariantColor
            textSize = 30f
            typeface = mediumTypeface
        }

        val displayItems = if (items.isEmpty()) {
            listOf(Triple("0", "No $sectionTitle yet", null))
        } else {
            items
        }

        val nameHeight = if (profileName.isNotBlank()) {
            val fm = namePaint.fontMetrics
            gapAfterAvatar + (fm.descent - fm.ascent)
        } else {
            0f
        }
        val sectionHeaderHeight = sectionPaint.fontMetrics.let { it.descent - it.ascent }
        val listHeight = displayItems.size * itemHeight + (displayItems.size - 1).coerceAtLeast(0) * itemGap

        val brandHeaderHeight = appIconSize
        val totalHeight = (
            topPadding +
                brandHeaderHeight +
                gapAfterBrandHeader +
                avatarSize +
                nameHeight +
                gapAfterProfile +
                sectionHeaderHeight +
                gapAfterHeader +
                listHeight +
                bottomPadding
            ).toInt().coerceAtLeast(600)

        val bitmap = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(bgColor)

        val centerX = width / 2f
        var currentY = topPadding

        // Top left: round app icon from assets + semi-bold "Snippets" title medium
        if (appIconBitmap != null) {
            val iconRect = RectF(
                horizontalPadding,
                currentY,
                horizontalPadding + appIconSize,
                currentY + appIconSize
            )
            canvas.save()
            val iconClipPath = Path().apply {
                addOval(iconRect, Path.Direction.CW)
            }
            canvas.clipPath(iconClipPath)
            canvas.drawBitmap(appIconBitmap, null, iconRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        }
        val brandTextX = horizontalPadding + if (appIconBitmap != null) appIconSize + appIconGap else 0f
        val brandFm = brandTitlePaint.fontMetrics
        val brandBaseline = currentY + (brandHeaderHeight - (brandFm.descent - brandFm.ascent)) / 2f - brandFm.ascent
        canvas.drawText("Snippets", brandTextX, brandBaseline, brandTitlePaint)
        currentY += brandHeaderHeight + gapAfterBrandHeader

        // Top center: 9-sided cookie profile picture
        val avatarRect = RectF(
            centerX - avatarRadius,
            currentY,
            centerX + avatarRadius,
            currentY + avatarSize
        )
        val avatarCookiePath = cookiePath(centerX, avatarRect.centerY(), avatarRadius)
        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cardColor
        }
        canvas.drawPath(avatarCookiePath, circlePaint)

        if (profileBitmap != null) {
            canvas.save()
            canvas.clipPath(avatarCookiePath)

            val scale = maxOf(
                avatarSize / profileBitmap.width.toFloat(),
                avatarSize / profileBitmap.height.toFloat()
            )
            val scaledWidth = profileBitmap.width * scale
            val scaledHeight = profileBitmap.height * scale
            val destRect = RectF(
                centerX - scaledWidth / 2f,
                avatarRect.centerY() - scaledHeight / 2f,
                centerX + scaledWidth / 2f,
                avatarRect.centerY() + scaledHeight / 2f
            )
            canvas.drawBitmap(profileBitmap, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        } else {
            val iconDrawable = ResourcesCompat.getDrawable(context.resources, R.drawable.ic_person_outlined, context.theme)
            if (iconDrawable != null) {
                val wrapped = DrawableCompat.wrap(iconDrawable).mutate()
                DrawableCompat.setTint(wrapped, onSurfaceVariantColor)
                val iconSize = (avatarSize * 0.45f).toInt()
                val left = (centerX - iconSize / 2f).toInt()
                val top = (avatarRect.centerY() - iconSize / 2f).toInt()
                wrapped.setBounds(left, top, left + iconSize, top + iconSize)
                wrapped.draw(canvas)
            }
        }

        currentY += avatarSize

        // Name below circle
        if (profileName.isNotBlank()) {
            currentY += gapAfterAvatar
            val maxNameWidth = width - horizontalPadding * 2f
            val ellipsizedName = TextUtils.ellipsize(
                profileName,
                namePaint,
                maxNameWidth,
                TextUtils.TruncateAt.END
            ).toString()
            val fm = namePaint.fontMetrics
            canvas.drawText(ellipsizedName, centerX, currentY - fm.ascent, namePaint)
            currentY += (fm.descent - fm.ascent)
        }

        currentY += gapAfterProfile

        // Middle: section header + segmented list of the section
        val sectionFm = sectionPaint.fontMetrics
        canvas.drawText(sectionTitle, horizontalPadding, currentY - sectionFm.ascent, sectionPaint)
        currentY += sectionHeaderHeight + gapAfterHeader

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cardColor
        }
        val cardWidth = width - horizontalPadding * 2f
        val leadingIconSize = 56f
        val leadingIconGap = 32f
        val valueFm = valuePaint.fontMetrics
        val labelFm = labelPaint.fontMetrics
        val valueHeight = valueFm.descent - valueFm.ascent
        val labelHeight = labelFm.descent - labelFm.ascent
        val textGap = 8f
        val combinedTextHeight = valueHeight + textGap + labelHeight

        displayItems.forEachIndexed { index, (value, label, iconRes) ->
            val topRadius = if (index == 0 || displayItems.size == 1) outerRadius else innerRadius
            val bottomRadius = if (index == displayItems.lastIndex || displayItems.size == 1) outerRadius else innerRadius
            val radii = floatArrayOf(
                topRadius, topRadius,
                topRadius, topRadius,
                bottomRadius, bottomRadius,
                bottomRadius, bottomRadius
            )
            val rect = RectF(
                horizontalPadding,
                currentY,
                horizontalPadding + cardWidth,
                currentY + itemHeight
            )
            val cardPath = Path().apply {
                addRoundRect(rect, radii, Path.Direction.CW)
            }
            canvas.drawPath(cardPath, cardPaint)

            val contentStartX = horizontalPadding + itemHorizontalPadding
            var textX = contentStartX
            var maxTextWidth = cardWidth - itemHorizontalPadding * 2f

            if (iconRes != null) {
                val iconDrawable = ResourcesCompat.getDrawable(context.resources, iconRes, context.theme)
                if (iconDrawable != null) {
                    val wrapped = DrawableCompat.wrap(iconDrawable).mutate()
                    DrawableCompat.setTint(wrapped, onSurfaceVariantColor)
                    val iconLeft = contentStartX.toInt()
                    val iconTop = (currentY + (itemHeight - leadingIconSize) / 2f).toInt()
                    wrapped.setBounds(
                        iconLeft,
                        iconTop,
                        iconLeft + leadingIconSize.toInt(),
                        iconTop + leadingIconSize.toInt()
                    )
                    wrapped.draw(canvas)
                    textX = contentStartX + leadingIconSize + leadingIconGap
                    maxTextWidth -= leadingIconSize + leadingIconGap
                }
            }

            val textStartY = currentY + (itemHeight - combinedTextHeight) / 2f
            val ellipsizedValue = TextUtils.ellipsize(
                value,
                valuePaint,
                maxTextWidth,
                TextUtils.TruncateAt.END
            ).toString()
            val ellipsizedLabel = TextUtils.ellipsize(
                label,
                labelPaint,
                maxTextWidth,
                TextUtils.TruncateAt.END
            ).toString()

            canvas.drawText(ellipsizedValue, textX, textStartY - valueFm.ascent, valuePaint)
            canvas.drawText(
                ellipsizedLabel,
                textX,
                textStartY + valueHeight + textGap - labelFm.ascent,
                labelPaint
            )

            currentY += itemHeight + itemGap
        }

        return bitmap
    }

    private fun loadGoogleSansFlexTypeface(context: Context, variationSettings: String): Typeface? {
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
                if (typeface != null) return typeface
            } catch (_: Exception) {
            }
        }
        return try {
            ResourcesCompat.getFont(context, R.font.google_sans_flex)
        } catch (_: Exception) {
            null
        }
    }
}
