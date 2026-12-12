package com.audiosticker.app.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import com.audiosticker.app.audio.AacEncoder
import com.audiosticker.app.audio.AudioDecoder
import com.audiosticker.app.audio.AudioPlayer
import com.audiosticker.app.audio.UnsupportedAudioException
import com.audiosticker.app.audio.VideoExporter
import com.audiosticker.app.audio.VoiceRecorder
import com.audiosticker.app.audio.Waveform
import com.audiosticker.app.audio.DecodedAudio
import com.audiosticker.app.cover.CoverRenderer
import com.audiosticker.app.cover.CoverSpec
import com.audiosticker.app.cover.ImageUtil
import com.audiosticker.app.data.SettingsStore
import com.audiosticker.app.data.Sticker
import com.audiosticker.app.data.StickerRepository
import com.audiosticker.app.data.ThemeMode
import com.audiosticker.app.share.ShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed interface UiEvent {
    data class Toast(val message: String) : UiEvent
    data class Launch(val intent: Intent) : UiEvent
    data object OpenEditor : UiEvent
}

enum class ShareTarget { WHATSAPP, INSTAGRAM, OTHER_AUDIO, OTHER_VIDEO, SAVE_VIDEO }

data class Busy(val label: String, val progress: Float? = null)

data class RecState(val recording: Boolean = false, val elapsedMs: Long = 0, val level: Float = 0f)

data class EditorState(
    val loading: Boolean = false,
    val error: String? = null,
    val sourceFile: File? = null,
    val durationMs: Long = 0,
    val peaks: FloatArray = FloatArray(0),
    val trimStartMs: Long = 0,
    val trimEndMs: Long = 0,
    val title: String = "",
    val emoji: String = "🎵",
    val gradientIndex: Int = 0,
    val coverImage: Bitmap? = null,
    val savedId: String? = null,
    val truncated: Boolean = false
) {
    val hasAudio: Boolean get() = sourceFile != null && durationMs > 0
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    companion object {
        const val MIN_TRIM_MS = 300L
        const val MAX_RECORD_MS = 120_000L
        private const val DEFAULT_MAX_CLIP_MS = 60_000L
    }

    private val context: Context get() = getApplication()
    val repo = StickerRepository(app)
    private val settings = SettingsStore(app)
    private val recorder = VoiceRecorder(app)

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    val player = AudioPlayer(app) { msg -> toast(msg) }

    val themeMode = MutableStateFlow(settings.themeMode)
    val query = MutableStateFlow("")
    val stickers: StateFlow<List<Sticker>> = repo.stickers
    val visibleStickers: StateFlow<List<Sticker>> = combine(repo.stickers, query) { list, q ->
        val t = q.trim()
        if (t.isEmpty()) list else list.filter { it.title.contains(t, ignoreCase = true) || it.emoji.contains(t) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, repo.stickers.value)

    val editor = MutableStateFlow(EditorState())
    val busy = MutableStateFlow<Busy?>(null)
    val rec = MutableStateFlow(RecState())

    private var decoded: DecodedAudio? = null
    private var recJob: Job? = null

    private fun toast(msg: String) {
        _events.tryEmit(UiEvent.Toast(msg))
    }

    // ---------- settings ----------
    fun setTheme(mode: ThemeMode) {
        settings.themeMode = mode
        themeMode.value = mode
    }

    fun clearTempFiles() {
        context.cacheDir.listFiles()?.forEach { f ->
            if (f != editor.value.sourceFile) f.deleteRecursively()
        }
        toast("Temporary files cleared")
    }

    // ---------- importing / recording ----------
    private fun beginEditor() {
        player.stop()
        editor.value.sourceFile?.takeIf { it.parentFile == context.cacheDir }?.delete()
        decoded = null
        editor.value = EditorState(loading = true)
        _events.tryEmit(UiEvent.OpenEditor)
    }

    private fun fail(message: String) {
        editor.update { it.copy(loading = false, error = message) }
    }

    fun importAudio(uri: Uri) {
        beginEditor()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
                val ext = name?.substringAfterLast('.', "")?.takeIf { it.length in 2..5 }
                    ?: when (resolver.getType(uri)) {
                        "audio/mpeg" -> "mp3"
                        "audio/wav", "audio/x-wav" -> "wav"
                        "audio/mp4", "audio/x-m4a", "audio/aac" -> "m4a"
                        else -> "audio"
                    }
                val file = File(context.cacheDir, "import_${System.currentTimeMillis()}.$ext")
                val input = resolver.openInputStream(uri)
                    ?: throw UnsupportedAudioException("Couldn't read the selected file.")
                input.use { i -> file.outputStream().use { o -> i.copyTo(o) } }
                loadEditor(file, name?.substringBeforeLast('.') ?: "My sticker")
            } catch (e: UnsupportedAudioException) {
                fail(e.message ?: "Unsupported audio file.")
            } catch (e: Exception) {
                fail("Couldn't open this audio file. ${e.localizedMessage ?: ""}".trim())
            }
        }
    }

    private fun loadEditor(file: File, title: String) {
        val audio = AudioDecoder.decode(file)
        if (audio.samples.isEmpty()) throw UnsupportedAudioException("No audio could be read from this file.")
        decoded = audio
        val dur = audio.durationMs
        editor.value = EditorState(
            sourceFile = file,
            durationMs = dur,
            peaks = Waveform.peaks(audio.samples),
            trimStartMs = 0,
            trimEndMs = minOf(dur, DEFAULT_MAX_CLIP_MS),
            title = title.take(40),
            emoji = "🎵",
            gradientIndex = CoverRenderer.gradients.indices.random(),
            truncated = audio.truncated
        )
    }

    fun startRecording() {
        if (rec.value.recording) return
        player.stop()
        try {
            recorder.start()
        } catch (e: Exception) {
            toast("Couldn't start recording. Is another app using the microphone?")
            return
        }
        rec.value = RecState(true, 0, 0f)
        val t0 = SystemClock.elapsedRealtime()
        recJob = viewModelScope.launch {
            while (isActive) {
                delay(80)
                val el = SystemClock.elapsedRealtime() - t0
                rec.value = RecState(true, el, (recorder.amplitude() / 22000f).coerceIn(0f, 1f))
                if (el >= MAX_RECORD_MS) {
                    stopRecording()
                    break
                }
            }
        }
    }

    fun stopRecording() {
        recJob?.cancel()
        rec.value = RecState()
        val file = recorder.stop()
        if (file == null || file.length() < 2000) {
            file?.delete()
            toast("Recording was too short")
            return
        }
        beginEditor()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val label = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date())
                loadEditor(file, "Voice $label")
            } catch (e: UnsupportedAudioException) {
                fail(e.message ?: "Unsupported audio.")
            } catch (e: Exception) {
                fail("Couldn't process the recording. ${e.localizedMessage ?: ""}".trim())
            }
        }
    }

    fun cancelRecording() {
        recJob?.cancel()
        recorder.cancel()
        rec.value = RecState()
    }

    // ---------- editor ----------
    fun setTrim(startMs: Long, endMs: Long) {
        val s = editor.value
        val st = startMs.coerceIn(0, s.durationMs)
        val en = endMs.coerceIn(0, s.durationMs)
        if (en - st < MIN_TRIM_MS) return
        if (player.playingKey.value?.startsWith("editor") == true) player.stop()
        editor.update { it.copy(trimStartMs = st, trimEndMs = en) }
    }

    fun resetTrim() = setTrim(0, editor.value.durationMs)
    fun setTitle(t: String) = editor.update { it.copy(title = t.take(40)) }
    fun setEmoji(e: String) = editor.update { it.copy(emoji = e) }
    fun setGradient(i: Int) = editor.update { it.copy(gradientIndex = i) }
    fun clearCoverImage() = editor.update { it.copy(coverImage = null) }

    fun setCoverImage(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = try { ImageUtil.decodeUri(context, uri, 1024) } catch (_: Exception) { null }
            if (bmp == null) toast("That image couldn't be loaded.") else editor.update { it.copy(coverImage = bmp) }
        }
    }

    fun togglePreview() {
        val s = editor.value
        val f = s.sourceFile ?: return
        val end = if (s.trimEndMs >= s.durationMs - 30) C.TIME_END_OF_SOURCE else s.trimEndMs
        player.toggle("editor:${s.trimStartMs}:${s.trimEndMs}", f, s.trimStartMs, end)
    }

    fun saveSticker(onSaved: (Sticker) -> Unit) {
        val s = editor.value
        val audio = decoded ?: return
        player.stop()
        busy.value = Busy("Saving sticker…", 0f)
        viewModelScope.launch {
            try {
                val sticker = withContext(Dispatchers.Default) {
                    val existing = s.savedId?.let { repo.get(it) }
                    val id = existing?.id ?: UUID.randomUUID().toString()
                    val audioName = "$id.m4a"
                    val from = (s.trimStartMs * audio.sampleRate / 1000).toInt().coerceIn(0, audio.samples.size)
                    val to = (s.trimEndMs * audio.sampleRate / 1000).toInt().coerceIn(from, audio.samples.size)
                    AacEncoder.encode(audio.samples, from, to, audio.sampleRate, File(repo.audioDir, audioName)) { p ->
                        busy.value = Busy("Saving sticker…", p)
                    }
                    val img = s.coverImage
                    val coverName = if (img != null) "$id.jpg" else null
                    if (img != null) ImageUtil.saveJpeg(img, File(repo.coverDir, "$id.jpg"))
                    else existing?.coverImageFile?.let { File(repo.coverDir, it).delete() }
                    val st = Sticker(
                        id = id,
                        title = s.title.trim().ifEmpty { "Untitled" },
                        emoji = s.emoji,
                        gradientIndex = s.gradientIndex,
                        audioFile = audioName,
                        coverImageFile = coverName,
                        durationMs = (to - from) * 1000L / audio.sampleRate,
                        favorite = existing?.favorite ?: false,
                        createdAt = existing?.createdAt ?: System.currentTimeMillis()
                    )
                    repo.upsert(st)
                    st
                }
                editor.update { it.copy(savedId = sticker.id) }
                toast("Saved to My Stickers")
                onSaved(sticker)
            } catch (e: Exception) {
                toast("Couldn't save the sticker: ${e.localizedMessage ?: "unknown error"}")
            } finally {
                busy.value = null
            }
        }
    }

    // ---------- library ----------
    fun togglePlay(s: Sticker) = player.toggle("sticker:${s.id}", repo.audioFile(s))

    fun toggleFavorite(s: Sticker) = repo.upsert(s.copy(favorite = !s.favorite))

    fun rename(s: Sticker, title: String) {
        val t = title.trim()
        if (t.isNotEmpty()) repo.upsert(s.copy(title = t.take(40)))
    }

    fun delete(s: Sticker) {
        if (player.playingKey.value == "sticker:${s.id}") player.stop()
        repo.delete(s)
        toast("Sticker deleted")
    }

    // ---------- sharing / export ----------
    private fun exportsDir() = File(context.cacheDir, "exports").apply { mkdirs() }

    private fun audioCopyForShare(s: Sticker): File {
        val out = File(exportsDir(), "${ShareHelper.safeName(s.title)}.m4a")
        repo.audioFile(s).copyTo(out, overwrite = true)
        return out
    }

    private suspend fun renderVideo(s: Sticker): File = withContext(Dispatchers.Default) {
        if (s.durationMs > VideoExporter.MAX_MS) {
            throw IllegalStateException("Video export supports clips up to ${VideoExporter.MAX_MS / 1000} seconds. Trim the sticker first.")
        }
        val out = File(exportsDir(), "${ShareHelper.safeName(s.title)}.mp4")
        val img = repo.coverImage(s)?.let { ImageUtil.decodeFile(it, VideoExporter.SIZE) }
        busy.value = Busy("Rendering video (takes about as long as the clip)…", 0f)
        VideoExporter.export(repo.audioFile(s), s.durationMs, CoverSpec(s.emoji, s.title, s.gradientIndex), img, out) {
            busy.value = Busy("Rendering video (takes about as long as the clip)…", it)
        }
        out
    }

    fun share(s: Sticker, target: ShareTarget) {
        player.stop()
        viewModelScope.launch {
            try {
                when (target) {
                    ShareTarget.WHATSAPP -> {
                        val f = withContext(Dispatchers.IO) { audioCopyForShare(s) }
                        val pkg = ShareHelper.whatsappPackage(context)
                        if (pkg == null) toast("WhatsApp isn't installed – choose another app.")
                        _events.tryEmit(UiEvent.Launch(ShareHelper.sendIntent(context, f, "audio/mp4", pkg, s.title)))
                    }
                    ShareTarget.OTHER_AUDIO -> {
                        val f = withContext(Dispatchers.IO) { audioCopyForShare(s) }
                        _events.tryEmit(UiEvent.Launch(ShareHelper.sendIntent(context, f, "audio/mp4", null, s.title)))
                    }
                    ShareTarget.INSTAGRAM -> {
                        val f = renderVideo(s)
                        val pkg = ShareHelper.INSTAGRAM.takeIf { ShareHelper.isInstalled(context, it) }
                        if (pkg == null) toast("Instagram isn't installed – choose another app.")
                        _events.tryEmit(UiEvent.Launch(ShareHelper.sendIntent(context, f, "video/mp4", pkg, s.title)))
                    }
                    ShareTarget.OTHER_VIDEO -> {
                        val f = renderVideo(s)
                        _events.tryEmit(UiEvent.Launch(ShareHelper.sendIntent(context, f, "video/mp4", null, s.title)))
                    }
                    ShareTarget.SAVE_VIDEO -> {
                        val f = renderVideo(s)
                        val ok = withContext(Dispatchers.IO) { ShareHelper.saveVideoToGallery(context, f, ShareHelper.safeName(s.title)) }
                        toast(if (ok) "Saved to Movies/AudioSticker" else "Saving to gallery needs Android 10+. Use \"Share video\" and pick Save/Files instead.")
                    }
                }
            } catch (e: Exception) {
                toast("Couldn't share: ${e.localizedMessage ?: "unknown error"}")
            } finally {
                busy.value = null
            }
        }
    }

    override fun onCleared() {
        recorder.cancel()
        player.release()
        super.onCleared()
    }
}
