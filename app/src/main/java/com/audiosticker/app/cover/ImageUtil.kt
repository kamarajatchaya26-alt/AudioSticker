package com.audiosticker.app.cover

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import kotlin.math.max

object ImageUtil {
    fun decodeUri(context: Context, uri: Uri, maxSide: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        opts.inSampleSize = sample(opts.outWidth, opts.outHeight, maxSide)
        opts.inJustDecodeBounds = false
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    fun decodeFile(file: File, maxSide: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        opts.inSampleSize = sample(opts.outWidth, opts.outHeight, maxSide)
        opts.inJustDecodeBounds = false
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    fun saveJpeg(bmp: Bitmap, file: File) {
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    private fun sample(w: Int, h: Int, maxSide: Int): Int {
        var s = 1
        var mw = w
        var mh = h
        while (max(mw, mh) / 2 >= maxSide) {
            mw /= 2; mh /= 2; s *= 2
        }
        return s
    }
}
