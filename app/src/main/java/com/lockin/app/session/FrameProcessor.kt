package com.lockin.app.session

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import java.io.File
import kotlin.math.max

/**
 * Turns a raw camera frame into an upright, centre-cropped [width] x [height] frame.
 * Everything is reused between frames so a 1-hour session doesn't churn the GC.
 */
class FrameProcessor(val width: Int = VIDEO_WIDTH, val height: Int = VIDEO_HEIGHT) {

    private val target = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(target)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val matrix = Matrix()

    /** ARGB pixels of the most recent frame. */
    val pixels = IntArray(width * height)

    /** Draws [source] rotated clockwise by [rotationDegrees] and scaled to cover the target, then fills [pixels]. */
    fun process(source: Bitmap, rotationDegrees: Int): IntArray {
        val sideways = rotationDegrees % 180 != 0
        val uprightWidth = if (sideways) source.height else source.width
        val uprightHeight = if (sideways) source.width else source.height
        val scale = max(width / uprightWidth.toFloat(), height / uprightHeight.toFloat())

        matrix.reset()
        matrix.postTranslate(-source.width / 2f, -source.height / 2f)
        matrix.postRotate(rotationDegrees.toFloat())
        matrix.postScale(scale, scale)
        matrix.postTranslate(width / 2f, height / 2f)

        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(source, matrix, paint)
        target.getPixels(pixels, 0, width, 0, 0, width, height)
        return pixels
    }

    /** Saves the most recent frame as a small JPEG. */
    fun saveThumbnail(file: File, thumbWidth: Int = 360, quality: Int = 80) {
        val thumbHeight = thumbWidth * height / width
        val small = Bitmap.createScaledBitmap(target, thumbWidth, thumbHeight, true)
        file.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        if (small !== target) small.recycle()
    }

    /** Saves the most recent frame as a tiny JPEG; the preview clip for friends is built from these. */
    fun saveSmall(file: File, smallWidth: Int = 160, smallHeight: Int = 288, quality: Int = 60) {
        val small = Bitmap.createScaledBitmap(target, smallWidth, smallHeight, true)
        file.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        if (small !== target) small.recycle()
    }

    companion object {
        const val VIDEO_WIDTH = 720
        const val VIDEO_HEIGHT = 1280
    }
}
