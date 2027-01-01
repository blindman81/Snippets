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
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.Surface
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
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

object MP4MediaSaver {

    private const val VIDEO_MIME = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val VIDEO_WIDTH = 720
    private const val VIDEO_HEIGHT = 1440
    private const val FRAME_RATE = 24
    private const val DURATION_SECONDS = 10
    private const val TOTAL_FRAMES = FRAME_RATE * DURATION_SECONDS
    private const val BIT_RATE = 4_000_000
    private const val I_FRAME_INTERVAL = 1

    private val cachedFonts = ConcurrentHashMap<String, Typeface>()
    private val fontFileLock = Any()

    private fun getCustomTypeface(context: Context, variationSettings: String): Typeface? {
        cachedFonts[variationSettings]?.let { return it }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val cacheFile = File(context.cacheDir, "google_sans_flex_temp.ttf")
                synchronized(fontFileLock) {
                    if (!cacheFile.exists() || cacheFile.length() == 0L) {
                        val tempFontFile = File(context.cacheDir, "google_sans_flex_temp.ttf.tmp")
                        context.resources.openRawResource(R.font.google_sans_flex).use { input ->
                            FileOutputStream(tempFontFile).use { output ->
                                input.copyTo(output)
                            }
                        }
                        if (!tempFontFile.renameTo(cacheFile)) {
                            tempFontFile.copyTo(cacheFile, overwrite = true)
                            tempFontFile.delete()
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

    suspend fun saveLiveShotToGallery(
        context: Context,
        photo: Photo,
        snippets: List<String>,
        bgColor: Int = Color.BLACK,
        showTime: Boolean = true,
        locationText: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "live_shot_temp_${System.currentTimeMillis()}.mp4")
        try {
            val encoded = encodeLiveShotMp4(context, photo, snippets, bgColor, showTime, locationText, tempFile)
            if (!encoded) return@withContext false

            val fileName = "Live_Shot_${System.currentTimeMillis()}.mp4"
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Snippets")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val videoUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)
                ?: return@withContext false

            resolver.openOutputStream(videoUri)?.use { out ->
                FileInputStream(tempFile).use { input ->
                    input.copyTo(out)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(videoUri, contentValues, null, null)
            }
            true
        } catch (t: Throwable) {
            t.printStackTrace()
            false
        } finally {
            tempFile.delete()
        }
    }

    suspend fun getShareableLiveShotUri(
        context: Context,
        photo: Photo,
        snippets: List<String>,
        bgColor: Int = Color.BLACK,
        showTime: Boolean = true,
        locationText: String? = null
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val cachePath = File(context.cacheDir, "videos")
            cachePath.mkdirs()
            val safeId = photo.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(cachePath, "share_live_shot_$safeId.mp4")

            val encoded = encodeLiveShotMp4(context, photo, snippets, bgColor, showTime, locationText, file)
            if (!encoded) {
                file.delete()
                return@withContext null
            }

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        }
    }

    private suspend fun encodeLiveShotMp4(
        context: Context,
        photo: Photo,
        snippets: List<String>,
        bgColor: Int,
        showTime: Boolean,
        overrideLocationText: String?,
        outputFile: File
    ): Boolean {
        val width = VIDEO_WIDTH
        val height = VIDEO_HEIGHT
        val dp = width / 360f // 2.0f
        val s = width / 1440f // 0.5f

        var photoBitmap: Bitmap? = null
        var staticBackdrop: Bitmap? = null
        var frameBitmap: Bitmap? = null

        var codec: MediaCodec? = null
        var codecStarted = false
        var inputSurface: Surface? = null
        var eglRenderer: EglBitmapRenderer? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        return try {
            photoBitmap = runCoil(context, photo.uri)
            val backdrop = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            staticBackdrop = backdrop
            val frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            frameBitmap = frame

            val colorScheme = getAppColorScheme(context, isDark = false)
            val surfaceColor = colorScheme.surface.toArgb()
            val onSurfaceColor = colorScheme.onSurface.toArgb()
            val primaryColor = colorScheme.primary.toArgb()

            // Pre-render static backdrop, star, metadata pills, and snippets cloud
            val staticCanvas = Canvas(backdrop)
            staticCanvas.drawColor(bgColor)

            if (photoBitmap != null) {
                val blurredBg = BitmapBlurHelper.createBlurredBackground(photoBitmap, width, height)
                val blurPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    isFilterBitmap = true
                    isDither = true
                }
                staticCanvas.drawBitmap(blurredBg, 0f, 0f, blurPaint)
                blurredBg.recycle()

                val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    alpha = (255 * 0.5f).toInt()
                }
                staticCanvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
            }

            drawStaticHeaderAndSnippets(
                context = context,
                canvas = staticCanvas,
                photo = photo,
                snippets = snippets,
                width = width,
                height = height,
                dp = dp,
                s = s,
                surfaceColor = surfaceColor,
                onSurfaceColor = onSurfaceColor,
                primaryColor = primaryColor,
                showTime = showTime,
                overrideLocationText = overrideLocationText
            )

            // Cookie geometry centered vertically in middle of frame
            val radius = 624f * s
            val cookieDiameter = 2f * radius
            val cx = width / 2f
            val cy = height / 2f

            val basePath = CookiePolygon.toPath()
            val bounds = RectF()
            basePath.computeBounds(bounds, true)
            val scaleMatrix = Matrix().apply {
                postTranslate(-bounds.left, -bounds.top)
                val sx = if (bounds.width() > 0f) cookieDiameter / bounds.width() else 1f
                val sy = if (bounds.height() > 0f) cookieDiameter / bounds.height() else 1f
                postScale(sx, sy)
                postTranslate(cx - radius, cy - radius)
            }
            basePath.transform(scaleMatrix)

            val imgMatrix = Matrix()
            if (photoBitmap != null) {
                val srcW = photoBitmap.width.toFloat()
                val srcH = photoBitmap.height.toFloat()
                val imgScale = (cookieDiameter * 1.25f) / minOf(srcW, srcH)
                val scaledW = srcW * imgScale
                val scaledH = srcH * imgScale
                imgMatrix.postScale(imgScale, imgScale)
                imgMatrix.postTranslate(cx - scaledW * 0.5f, cy - scaledH * 0.5f)
            }

            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceColor }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 16f * s
                color = surfaceColor
            }

            val format = MediaFormat.createVideoFormat(VIDEO_MIME, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
                setInteger(MediaFormat.KEY_FRAME_RATE, FRAME_RATE)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL)
            }

            codec = MediaCodec.createEncoderByType(VIDEO_MIME)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = codec.createInputSurface()
            codec.start()
            codecStarted = true

            eglRenderer = EglBitmapRenderer(inputSurface, width, height)
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()

            val frameCanvas = Canvas(frame)
            val rotatedPath = Path()
            val rotMatrix = Matrix()

            fun drainEncoder(endOfStream: Boolean) {
                val activeCodec = codec ?: return
                val activeMuxer = muxer ?: return
                if (endOfStream) {
                    activeCodec.signalEndOfInputStream()
                }
                var eosRetries = 0
                while (true) {
                    val outIdx = activeCodec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream || ++eosRetries >= 100) break
                    } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            trackIndex = activeMuxer.addTrack(activeCodec.outputFormat)
                            activeMuxer.start()
                            muxerStarted = true
                        }
                    } else if (outIdx >= 0) {
                        eosRetries = 0
                        val encodedData = activeCodec.getOutputBuffer(outIdx)
                        if (encodedData != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (muxerStarted) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                activeMuxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                            }
                        }
                        activeCodec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }

            for (frameIndex in 0 until TOTAL_FRAMES) {
                val timeSec = frameIndex.toFloat() / FRAME_RATE
                val cookieAngle = timeSec * 6f // 360° / 60s matching ShotScreen

                frameCanvas.drawBitmap(backdrop, 0f, 0f, null)

                rotMatrix.setRotate(cookieAngle, cx, cy)
                basePath.transform(rotMatrix, rotatedPath)

                frameCanvas.save()
                frameCanvas.clipPath(rotatedPath)
                if (photoBitmap != null) {
                    frameCanvas.drawBitmap(photoBitmap, imgMatrix, imgPaint)
                } else {
                    frameCanvas.drawPath(rotatedPath, placeholderPaint)
                }
                frameCanvas.restore()
                frameCanvas.drawPath(rotatedPath, borderPaint)

                val ptsNs = frameIndex * 1_000_000_000L / FRAME_RATE
                eglRenderer.drawBitmap(frame, ptsNs)
                drainEncoder(endOfStream = false)
            }

            drainEncoder(endOfStream = true)
            true
        } catch (t: Throwable) {
            t.printStackTrace()
            false
        } finally {
            try {
                eglRenderer?.release()
            } catch (_: Exception) {
            }
            if (codecStarted) {
                try {
                    codec?.stop()
                } catch (_: Exception) {
                }
            }
            try {
                codec?.release()
            } catch (_: Exception) {
            }
            try {
                inputSurface?.release()
            } catch (_: Exception) {
            }
            if (muxerStarted) {
                try {
                    muxer?.stop()
                } catch (_: Exception) {
                }
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            staticBackdrop?.recycle()
            frameBitmap?.recycle()
            photoBitmap?.recycle()
        }
    }

    private fun drawStaticHeaderAndSnippets(
        context: Context,
        canvas: Canvas,
        photo: Photo,
        snippets: List<String>,
        width: Int,
        height: Int,
        dp: Float,
        s: Float,
        surfaceColor: Int,
        onSurfaceColor: Int,
        primaryColor: Int,
        showTime: Boolean,
        overrideLocationText: String?
    ) {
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

        val paddingX = 48f * s
        val circleSize = 32f * dp
        val circleRadius = circleSize / 2f
        val pillH = 26f * dp
        val pillRadius = pillH / 2f
        val pillTextSize = 10f * dp
        val iconSize = 16f * dp
        val circleToPillGap = 8f * dp
        val rowGap = 6f * dp
        val pillHorizontalPadding = 10f * dp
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
        var nextPillTop = 72f * s
        val prefs = com.android.snippets.data.preferences.UserPreferencesRepository.getInstance(context)
        val cachedPrefs = kotlinx.coroutines.runBlocking {
            runCatching { prefs.userPreferencesFlow.first() }.getOrNull()
        }
        val profileName = cachedPrefs?.profileName?.trim().orEmpty()
        val profilePhotoUri = cachedPrefs?.profilePhotoUri?.trim().orEmpty()
        if (profileName.isNotBlank() || profilePhotoUri.isNotBlank()) {
            val rowCenterY = nextPillTop + circleRadius
            val cxCircle = paddingX + circleRadius
            canvas.drawCircle(cxCircle, rowCenterY, circleRadius, surfaceBgPaint)
            val profileBmp = if (profilePhotoUri.isNotBlank()) {
                kotlinx.coroutines.runBlocking { runCoil(context, Uri.parse(profilePhotoUri)) }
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
                val starSize = 18f * dp
                val starLeft = namePillRight + 6f * dp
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

        if (snippets.isEmpty()) return

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = surfaceColor
            style = Paint.Style.FILL
        }

        data class PlacedPill(
            val text: String,
            val w: Float,
            val h: Float,
            val boundingW: Float,
            val boundingH: Float,
            val textSize: Float,
            val rot: Float,
            val typeface: Typeface
        )

        val maxRowWidth = 1100f * s
        val spacingX = 48f * s
        val spacingY = 48f * s
        val rows = mutableListOf<MutableList<PlacedPill>>()
        val rowHeights = mutableListOf<Float>()
        var currentRow = mutableListOf<PlacedPill>()
        var currentRowWidth = 0f
        var currentRowHeight = 0f

        snippets.forEach { text ->
            val trimmed = text.trim()
            val stableRandom = Random(trimmed.hashCode().toLong())
            val personality = stableRandom.nextInt(0, 5)
            val rotation = stableRandom.nextFloat() * 16f - 8f
            val scalingFactor = DistributionMath.getCloudScalingFactor(snippets.size) * 0.78f
            val typeface = getCustomTypeface(context, "'wght' 600, 'ROND' 100") ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

            val baseFontSize = when (personality) {
                0, 1 -> 24f
                2, 3 -> 18f
                else -> 14f
            }
            var size = (baseFontSize * scalingFactor) * dp
            textPaint.typeface = typeface
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                textPaint.fontVariationSettings = "'wght' 600, 'ROND' 100"
            }
            textPaint.textSize = size
            val textBounds = Rect()
            textPaint.getTextBounds(text, 0, text.length, textBounds)
            var pillW = textBounds.width() + (textPaint.textSize * 1.5f)
            val pillH = textBounds.height() + (textPaint.textSize * 1.2f)

            if (pillW > maxRowWidth) {
                size *= (maxRowWidth / pillW)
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
            currentRow.add(PlacedPill(text, pillW, pillH, boundingW, boundingH, size, rotation, typeface))
            currentRowWidth += boundingW + (if (currentRow.size > 1) spacingX else 0f)
            currentRowHeight = maxOf(currentRowHeight, boundingH)
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
            rowHeights.add(currentRowHeight)
        }

        val snippetAreaTop = (height / 2f) + 624f * s + 48f * s
        val snippetAreaBottom = height - 96f * s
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
            var currentX = (width / 2f) - (rowWidth / 2f)
            val centerY = currentY + (rowHeight / 2f)

            row.forEach { pill ->
                val scaledBoundingW = pill.boundingW * fitScale
                val scaledW = pill.w * fitScale
                val scaledH = pill.h * fitScale
                val x = currentX + (scaledBoundingW / 2f)
                val y = centerY

                canvas.save()
                canvas.rotate(pill.rot, x, y)
                textPaint.color = primaryColor
                textPaint.textSize = pill.textSize * fitScale
                textPaint.typeface = pill.typeface

                val corner = scaledH / 2f
                canvas.drawRoundRect(
                    RectF(x - scaledW / 2f, y - scaledH / 2f, x + scaledW / 2f, y + scaledH / 2f),
                    corner,
                    corner,
                    pillPaint
                )

                val currentBounds = Rect()
                textPaint.getTextBounds(pill.text, 0, pill.text.length, currentBounds)
                val textY = y - currentBounds.exactCenterY() + textPaint.textSize * 0.06f
                canvas.drawText(pill.text, x, textY, textPaint)
                canvas.restore()

                currentX += scaledBoundingW + scaledSpacingX
            }
            currentY += rowHeight + scaledSpacingY
        }
    }

    private suspend fun runCoil(context: Context, uri: Uri): Bitmap? {
        return try {
            val request = ImageRequest.Builder(context)
                .data(uri)
                .size(Size(VIDEO_WIDTH, VIDEO_HEIGHT))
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

    /**
     * Renders ARGB [Bitmap] frames onto a [MediaCodec] input [Surface] via EGL14 + GLES20,
     * letting the encoder handle YUV conversion and stride natively without green-line artifacts.
     */
    private class EglBitmapRenderer(
        surface: Surface,
        private val width: Int,
        private val height: Int
    ) {
        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var eglInitialized = false
        private var program: Int = 0
        private var positionHandle: Int = -1
        private var texCoordHandle: Int = -1
        private var textureId: Int = 0
        private val vertexBuffer: FloatBuffer

        init {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(eglDisplay != EGL14.EGL_NO_DISPLAY) { "eglGetDisplay failed" }
            val version = IntArray(2)
            check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) { "eglInitialize failed" }
            eglInitialized = true

            val attribList = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            check(EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0 && configs[0] != null) {
                "eglChooseConfig failed"
            }

            val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            check(eglContext != EGL14.EGL_NO_CONTEXT) { "eglCreateContext failed" }

            val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], surface, surfaceAttribs, 0)
            check(eglSurface != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface failed" }
            check(EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) { "eglMakeCurrent failed" }

            val quadData = floatArrayOf(
                -1f, -1f, 0f, 1f,
                1f, -1f, 1f, 1f,
                -1f, 1f, 0f, 0f,
                1f, 1f, 1f, 0f
            )
            vertexBuffer = ByteBuffer.allocateDirect(quadData.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(quadData)
            vertexBuffer.position(0)

            val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
            val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
            program = GLES20.glCreateProgram().also {
                GLES20.glAttachShader(it, vs)
                GLES20.glAttachShader(it, fs)
                GLES20.glLinkProgram(it)
            }
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)

            positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
            texCoordHandle = GLES20.glGetAttribLocation(program, "aTexCoord")

            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            textureId = textures[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        fun drawBitmap(bitmap: Bitmap, presentationTimeNs: Long) {
            GLES20.glViewport(0, 0, width, height)
            GLES20.glUseProgram(program)

            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)

            vertexBuffer.position(0)
            GLES20.glEnableVertexAttribArray(positionHandle)
            GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)

            vertexBuffer.position(2)
            GLES20.glEnableVertexAttribArray(texCoordHandle)
            GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, presentationTimeNs)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
        }

        fun release() {
            if (eglDisplay != EGL14.EGL_NO_DISPLAY && eglInitialized) {
                if (eglSurface != EGL14.EGL_NO_SURFACE && eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
                    if (textureId != 0) {
                        GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
                        textureId = 0
                    }
                    if (program != 0) {
                        GLES20.glDeleteProgram(program)
                        program = 0
                    }
                }
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, eglSurface)
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                }
                EGL14.eglReleaseThread()
                EGL14.eglTerminate(eglDisplay)
            }
            eglInitialized = false
            eglDisplay = EGL14.EGL_NO_DISPLAY
            eglContext = EGL14.EGL_NO_CONTEXT
            eglSurface = EGL14.EGL_NO_SURFACE
        }

        private fun compileShader(type: Int, source: String): Int {
            return GLES20.glCreateShader(type).also { shader ->
                GLES20.glShaderSource(shader, source)
                GLES20.glCompileShader(shader)
            }
        }

        companion object {
            private const val EGL_RECORDABLE_ANDROID = 0x3142
            private const val VERTEX_SHADER = """
                attribute vec4 aPosition;
                attribute vec2 aTexCoord;
                varying vec2 vTexCoord;
                void main() {
                    gl_Position = aPosition;
                    vTexCoord = aTexCoord;
                }
            """
            private const val FRAGMENT_SHADER = """
                precision mediump float;
                varying vec2 vTexCoord;
                uniform sampler2D uTexture;
                void main() {
                    gl_FragColor = texture2D(uTexture, vTexCoord);
                }
            """
        }
    }
}
