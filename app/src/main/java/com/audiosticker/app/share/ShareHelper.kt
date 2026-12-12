package com.audiosticker.app.share

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

object ShareHelper {
    const val WHATSAPP = "com.whatsapp"
    const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    const val INSTAGRAM = "com.instagram.android"

    fun isInstalled(context: Context, pkg: String): Boolean = try {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: Exception) {
        false
    }

    fun whatsappPackage(context: Context): String? = when {
        isInstalled(context, WHATSAPP) -> WHATSAPP
        isInstalled(context, WHATSAPP_BUSINESS) -> WHATSAPP_BUSINESS
        else -> null
    }

    fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** Direct intent to [pkg] when given, otherwise the system chooser. */
    fun sendIntent(context: Context, file: File, mime: String, pkg: String?, title: String): Intent {
        val uri = uriFor(context, file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return if (pkg != null) send.apply { setPackage(pkg) } else Intent.createChooser(send, "Share $title")
    }

    /** Saves a video to Movies/AudioSticker (Android 10+). Returns false if unsupported. */
    fun saveVideoToGallery(context: Context, file: File, displayName: String): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$displayName.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/AudioSticker")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return true
    }

    fun safeName(title: String): String =
        title.replace(Regex("[^A-Za-z0-9 _-]"), "_").trim().ifEmpty { "sticker" }.take(60)
}
