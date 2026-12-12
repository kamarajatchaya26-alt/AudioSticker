package com.audiosticker.app.cover

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.max

data class CoverSpec(val emoji: String, val title: String, val gradientIndex: Int)

/** Draws the square cover art used in the UI, in exported videos and for sharing. */
object CoverRenderer {
    val gradients: List<Pair<Int, Int>> = listOf(
        0xFF7C4DFF.toInt() to 0xFF00E5FF.toInt(),
        0xFFFF6D00.toInt() to 0xFFFF1744.toInt(),
        0xFF00C853.toInt() to 0xFF00B8D4.toInt(),
        0xFFE040FB.toInt() to 0xFFFF4081.toInt(),
        0xFF2979FF.toInt() to 0xFF651FFF.toInt(),
        0xFFFFC400.toInt() to 0xFFFF6D00.toInt(),
        0xFF1DE9B6.toInt() to 0xFF1976D2.toInt(),
        0xFF263238.toInt() to 0xFF7C4DFF.toInt()
    )

    fun render(size: Int, spec: CoverSpec, image: Bitmap?): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), size, spec, image)
        return bmp
    }

    fun draw(canvas: Canvas, size: Int, spec: CoverSpec, image: Bitmap?) {
        val s = size.toFloat()
        val (c1, c2) = gradients[spec.gradientIndex.mod(gradients.size)]

        val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        bg.shader = LinearGradient(0f, 0f, s, s, c1, c2, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, s, s, bg)

        if (image != null && image.width > 0 && image.height > 0) {
            val scale = max(s / image.width, s / image.height)
            val srcW = s / scale
            val srcH = s / scale
            val left = (image.width - srcW) / 2f
            val top = (image.height - srcH) / 2f
            val src = Rect(left.toInt(), top.toInt(), (left + srcW).toInt(), (top + srcH).toInt())
            canvas.drawBitmap(image, src, RectF(0f, 0f, s, s), Paint(Paint.FILTER_BITMAP_FLAG))
        }

        // bottom scrim for legible title
        val scrim = Paint()
        scrim.shader = LinearGradient(0f, s * 0.5f, 0f, s, 0x00000000, 0xB3000000.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, s * 0.5f, s, s, scrim)

        val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        if (image == null) {
            // decorative waveform
            val rnd = java.util.Random(spec.title.hashCode().toLong())
            val bars = 21
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB3FFFFFF.toInt() }
            val gap = s * 0.84f / bars
            val bw = gap * 0.55f
            for (i in 0 until bars) {
                val h = s * (0.04f + rnd.nextFloat() * 0.12f)
                val x = s * 0.08f + gap * i + gap / 2
                canvas.drawRoundRect(RectF(x - bw / 2, s * 0.73f - h, x + bw / 2, s * 0.73f + h), bw / 2, bw / 2, barPaint)
            }
            emojiPaint.textSize = s * 0.34f
            drawCentered(canvas, spec.emoji, s / 2f, s * 0.38f, emojiPaint)
        } else {
            val badge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xD9FFFFFF.toInt() }
            canvas.drawCircle(s * 0.85f, s * 0.15f, s * 0.1f, badge)
            emojiPaint.textSize = s * 0.12f
            drawCentered(canvas, spec.emoji, s * 0.85f, s * 0.15f, emojiPaint)
        }

        var t = spec.title.trim()
        if (t.isNotEmpty()) {
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
                textSize = s * 0.075f
            }
            val maxW = s * 0.86f
            while (tp.measureText(t) > maxW && tp.textSize > s * 0.045f) tp.textSize -= s * 0.004f
            if (tp.measureText(t) > maxW) {
                while (t.length > 1 && tp.measureText("$t…") > maxW) t = t.dropLast(1)
                t += "…"
            }
            canvas.drawText(t, s / 2f, s * 0.92f, tp)
        }
    }

    private fun drawCentered(canvas: Canvas, text: String, cx: Float, cy: Float, paint: Paint) {
        val fm = paint.fontMetrics
        canvas.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, paint)
    }
}
