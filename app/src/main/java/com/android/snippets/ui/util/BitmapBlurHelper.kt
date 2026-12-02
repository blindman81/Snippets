package com.android.snippets.ui.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.os.Build

object BitmapBlurHelper {

    fun createBlurredBackground(
        src: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        upscaleToTarget: Boolean = true
    ): Bitmap {
        val safeSrc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && src.config == Bitmap.Config.HARDWARE) {
            src.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            src
        }
        val srcWidth = safeSrc.width.toFloat().coerceAtLeast(1f)
        val srcHeight = safeSrc.height.toFloat().coerceAtLeast(1f)
        // Downsample directly to 15% to reduce blur pixel count and intermediate bitmap allocations
        val blurW = (targetWidth * 0.15f).toInt().coerceAtLeast(16)
        val blurH = (targetHeight * 0.15f).toInt().coerceAtLeast(16)
        val scaleX = blurW / srcWidth
        val scaleY = blurH / srcHeight
        val scale = maxOf(scaleX, scaleY) * 1.08f
        val scaledW = (srcWidth * scale).toInt().coerceAtLeast(1)
        val scaledH = (srcHeight * scale).toInt().coerceAtLeast(1)

        val downscaled = Bitmap.createBitmap(blurW, blurH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(downscaled)
        val matrix = Matrix()
        matrix.postScale(scale, scale)
        matrix.postTranslate((blurW - scaledW) * 0.5f, (blurH - scaledH) * 0.5f)
        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(safeSrc, matrix, drawPaint)
        if (safeSrc !== src) {
            safeSrc.recycle()
        }

        val lightBlurred = gaussianBlur(downscaled, 4, 3)
        val deepBlurred = gaussianBlur(downscaled, 14, 3)
        downscaled.recycle()

        val composite = Bitmap.createBitmap(blurW, blurH, Bitmap.Config.ARGB_8888)
        val compCanvas = Canvas(composite)
        compCanvas.drawBitmap(lightBlurred, 0f, 0f, null)

        val gradientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, blurH.toFloat(),
                Color.TRANSPARENT, Color.BLACK,
                Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        val deepCanvas = Canvas(deepBlurred)
        deepCanvas.drawRect(0f, 0f, blurW.toFloat(), blurH.toFloat(), gradientPaint)

        compCanvas.drawBitmap(deepBlurred, 0f, 0f, null)
        lightBlurred.recycle()
        deepBlurred.recycle()

        if (!upscaleToTarget) {
            return composite
        }

        val blurredFull = Bitmap.createScaledBitmap(composite, targetWidth, targetHeight, true)
        composite.recycle()
        return blurredFull
    }

    fun gaussianBlur(src: Bitmap, range: Int, passes: Int = 3): Bitmap {
        val width = src.width
        val height = src.height
        val pixels = IntArray(width * height)
        val temp = IntArray(width * height)
        src.getPixels(pixels, 0, width, 0, 0, width, height)

        repeat(passes) {
            boxBlurPass(pixels, temp, width, height, range)
        }

        val dest = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        dest.setPixels(pixels, 0, width, 0, 0, width, height)
        return dest
    }

    fun boxBlur(src: Bitmap, range: Int): Bitmap {
        return gaussianBlur(src, range, passes = 1)
    }

    private fun boxBlurPass(
        pixels: IntArray,
        temp: IntArray,
        width: Int,
        height: Int,
        range: Int
    ) {
        val size = range * 2 + 1

        // Horizontal pass: pixels -> temp
        for (y in 0 until height) {
            val offset = y * width
            var rSum = 0
            var gSum = 0
            var bSum = 0

            for (i in -range..range) {
                val x = i.coerceIn(0, width - 1)
                val pixel = pixels[offset + x]
                rSum += (pixel ushr 16) and 0xFF
                gSum += (pixel ushr 8) and 0xFF
                bSum += pixel and 0xFF
            }

            for (x in 0 until width) {
                temp[offset + x] = (0xFF shl 24) or ((rSum / size) shl 16) or ((gSum / size) shl 8) or (bSum / size)
                val prevX = (x - range).coerceIn(0, width - 1)
                val nextX = (x + range + 1).coerceIn(0, width - 1)
                val prevPixel = pixels[offset + prevX]
                val nextPixel = pixels[offset + nextX]
                rSum += ((nextPixel ushr 16) and 0xFF) - ((prevPixel ushr 16) and 0xFF)
                gSum += ((nextPixel ushr 8) and 0xFF) - ((prevPixel ushr 8) and 0xFF)
                bSum += (nextPixel and 0xFF) - (prevPixel and 0xFF)
            }
        }

        // Vertical pass: temp -> pixels
        for (x in 0 until width) {
            var rSum = 0
            var gSum = 0
            var bSum = 0

            for (i in -range..range) {
                val y = i.coerceIn(0, height - 1)
                val pixel = temp[y * width + x]
                rSum += (pixel ushr 16) and 0xFF
                gSum += (pixel ushr 8) and 0xFF
                bSum += pixel and 0xFF
            }

            for (y in 0 until height) {
                pixels[y * width + x] = (0xFF shl 24) or ((rSum / size) shl 16) or ((gSum / size) shl 8) or (bSum / size)
                val prevY = (y - range).coerceIn(0, height - 1)
                val nextY = (y + range + 1).coerceIn(0, height - 1)
                val prevPixel = temp[prevY * width + x]
                val nextPixel = temp[nextY * width + x]
                rSum += ((nextPixel ushr 16) and 0xFF) - ((prevPixel ushr 16) and 0xFF)
                gSum += ((nextPixel ushr 8) and 0xFF) - ((prevPixel ushr 8) and 0xFF)
                bSum += (nextPixel and 0xFF) - (prevPixel and 0xFF)
            }
        }
    }
}
