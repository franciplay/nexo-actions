package com.nexo.choptorch

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Icon
import java.util.Locale

/**
 * Formats network speeds and renders a crisp monochrome two-line bitmap icon
 * for the Android status bar (e.g., "12.4" over "KB/s").
 */
object SpeedIconRenderer {

    private const val SIZE = 96

    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = 31f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    fun format(bytesPerSec: Long, showBits: Boolean): Pair<String, String> {
        val raw = if (showBits) bytesPerSec * 8.0 else bytesPerSec.toDouble()
        val factor = if (showBits) 1000.0 else 1024.0
        val unitBase = if (showBits) "b/s" else "B/s"
        val unitK = if (showBits) "Kb/s" else "KB/s"
        val unitM = if (showBits) "Mb/s" else "MB/s"
        val unitG = if (showBits) "Gb/s" else "GB/s"

        return when {
            raw < factor -> String.format(Locale.US, "%.0f", raw) to unitBase
            raw < factor * factor -> {
                val v = raw / factor
                val fmt = if (v >= 100.0) "%.0f" else if (v >= 10.0) "%.1f" else "%.1f"
                String.format(Locale.US, fmt, v) to unitK
            }
            raw < factor * factor * factor -> {
                val v = raw / (factor * factor)
                val fmt = if (v >= 100.0) "%.0f" else "%.1f"
                String.format(Locale.US, fmt, v) to unitM
            }
            else -> {
                val v = raw / (factor * factor * factor)
                String.format(Locale.US, "%.1f", v) to unitG
            }
        }
    }

    fun formatInline(bytesPerSec: Long, showBits: Boolean): String {
        val (value, unit) = format(bytesPerSec, showBits)
        return "$value $unit"
    }

    /**
     * Ultra-compact string for Android 16+ Live Update status bar pill (e.g., "1K/s", "3.2M/s").
     */
    fun formatShortChip(bytesPerSec: Long, showBits: Boolean): String {
        val raw = if (showBits) bytesPerSec * 8.0 else bytesPerSec.toDouble()
        val factor = if (showBits) 1000.0 else 1024.0
        val uBase = if (showBits) "b/s" else "B/s"
        val uK = if (showBits) "Kb/s" else "K/s"
        val uM = if (showBits) "Mb/s" else "M/s"
        val uG = if (showBits) "Gb/s" else "G/s"

        return when {
            raw < factor -> String.format(Locale.US, "%.0f%s", raw, uBase)
            raw < factor * factor -> {
                val v = raw / factor
                if (v >= 10.0) String.format(Locale.US, "%.0f%s", v, uK)
                else String.format(Locale.US, "%.0f%s", v.coerceAtLeast(1.0), uK)
            }
            raw < factor * factor * factor -> {
                val v = raw / (factor * factor)
                if (v >= 10.0) String.format(Locale.US, "%.0f%s", v, uM)
                else String.format(Locale.US, "%.1f%s", v, uM)
            }
            else -> String.format(Locale.US, "%.1f%s", raw / (factor * factor * factor), uG)
        }
    }

    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val cutoutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    fun createStatusBarIcon(bytesPerSec: Long, showBits: Boolean, bigIcon: Boolean = false): Icon {
        val (value, unit) = format(bytesPerSec, showBits)
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (bigIcon) {
            // High-contrast full-bleed rounded badge with punched-out bold text
            // so Big mode still looks unmistakably large on Android 10–15 (API < 36).
            val badgeRect = RectF(1f, 3f, SIZE - 1f, SIZE - 3f)
            canvas.drawRoundRect(badgeRect, 20f, 20f, badgePaint)

            cutoutPaint.textScaleX = if (value.length >= 4) 0.84f else 0.96f
            cutoutPaint.textSize = when (value.length) {
                1, 2 -> 60f
                3 -> 52f
                else -> 44f
            }
            canvas.drawText(value, SIZE / 2f, 52f, cutoutPaint)

            cutoutPaint.textScaleX = 0.92f
            cutoutPaint.textSize = 31f
            canvas.drawText(unit, SIZE / 2f, 84f, cutoutPaint)
        } else {
            valuePaint.textScaleX = 1f
            valuePaint.textSize = when (value.length) {
                1, 2 -> 56f
                3 -> 48f
                else -> 40f
            }
            unitPaint.textScaleX = 1f
            unitPaint.textSize = 31f
            canvas.drawText(value, SIZE / 2f, 52f, valuePaint)
            canvas.drawText(unit, SIZE / 2f, 89f, unitPaint)
        }

        return Icon.createWithBitmap(bitmap)
    }
}
