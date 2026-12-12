package com.audiosticker.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.audiosticker.app.cover.CoverRenderer
import com.audiosticker.app.cover.CoverSpec
import com.audiosticker.app.cover.ImageUtil
import com.audiosticker.app.data.Sticker
import com.audiosticker.app.data.StickerRepository
import com.audiosticker.app.viewmodel.Busy
import com.audiosticker.app.viewmodel.ShareTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.BreakIterator

fun formatMs(ms: Long): String {
    val tenths = (ms / 100) % 10
    val totalSec = ms / 1000
    return "%d:%02d.%d".format(totalSec / 60, totalSec % 60, tenths)
}

fun firstGrapheme(s: String): String {
    if (s.isEmpty()) return s
    val it = BreakIterator.getCharacterInstance()
    it.setText(s)
    val end = it.next()
    return s.substring(0, if (end == BreakIterator.DONE) s.length else end)
}

/** Cover art for a saved sticker (rendered off the main thread). */
@Composable
fun StickerCover(sticker: Sticker, repo: StickerRepository, modifier: Modifier = Modifier, sizePx: Int = 360) {
    val bmp by produceState<ImageBitmap?>(
        null, sticker.id, sticker.title, sticker.emoji, sticker.gradientIndex, sticker.coverImageFile
    ) {
        value = withContext(Dispatchers.Default) {
            val img = repo.coverImage(sticker)?.let { ImageUtil.decodeFile(it, sizePx) }
            CoverRenderer.render(sizePx, CoverSpec(sticker.emoji, sticker.title, sticker.gradientIndex), img).asImageBitmap()
        }
    }
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        bmp?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** Live cover preview inside the editor. */
@Composable
fun CoverPreview(spec: CoverSpec, image: android.graphics.Bitmap?, modifier: Modifier = Modifier) {
    val bmp = remember(spec, image) { CoverRenderer.render(480, spec, image).asImageBitmap() }
    Image(
        bmp, contentDescription = "Cover preview",
        modifier = modifier.clip(RoundedCornerShape(24.dp)),
        contentScale = ContentScale.Crop
    )
}

/** Waveform with the selected (trimmed) range highlighted and an optional playhead. */
@Composable
fun WaveformView(
    peaks: FloatArray,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    playheadMs: Long?,
    modifier: Modifier = Modifier
) {
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    val head = MaterialTheme.colorScheme.tertiary
    Canvas(modifier) {
        if (peaks.isEmpty() || durationMs <= 0) return@Canvas
        val n = peaks.size
        val slot = size.width / n
        val barW = slot * 0.62f
        val mid = size.height / 2f
        for (i in 0 until n) {
            val tMs = (i + 0.5f) / n * durationMs
            val inside = tMs in startMs.toFloat()..endMs.toFloat()
            val h = (peaks[i] * size.height * 0.92f).coerceAtLeast(4f)
            drawRoundRect(
                color = if (inside) active else inactive,
                topLeft = androidx.compose.ui.geometry.Offset(i * slot + (slot - barW) / 2f, mid - h / 2f),
                size = androidx.compose.ui.geometry.Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f)
            )
        }
        if (playheadMs != null) {
            val x = playheadMs.toFloat() / durationMs * size.width
            drawLine(head, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), strokeWidth = 4f)
        }
    }
}

@Composable
fun BusyDialog(busy: Busy?) {
    if (busy == null) return
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (busy.progress != null) {
                    LinearProgressIndicator(progress = { busy.progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    CircularProgressIndicator()
                }
                Spacer(Modifier.size(16.dp))
                Text(busy.label, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(sticker: Sticker, onDismiss: () -> Unit, onPick: (ShareTarget) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text(
                "Share “${sticker.title}”",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
            ShareRow(Icons.Filled.Chat, "WhatsApp", "Send as an audio file") { onPick(ShareTarget.WHATSAPP) }
            ShareRow(Icons.Filled.Movie, "Instagram", "Video with your cover art + audio") { onPick(ShareTarget.INSTAGRAM) }
            ShareRow(Icons.Filled.Audiotrack, "Other apps – audio", "Share the .m4a audio file") { onPick(ShareTarget.OTHER_AUDIO) }
            ShareRow(Icons.Filled.Share, "Other apps – video", "Share the MP4 with cover art") { onPick(ShareTarget.OTHER_VIDEO) }
            ShareRow(Icons.Filled.Download, "Save video to gallery", "Exports an MP4 to Movies/AudioSticker (Android 10+)") { onPick(ShareTarget.SAVE_VIDEO) }
            Text(
                "WhatsApp and Instagram don't have native audio stickers, so Audio Sticker shares a normal audio file or a video with your cover art.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun ShareRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
