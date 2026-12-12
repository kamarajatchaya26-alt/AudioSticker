package com.audiosticker.app.audio

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.SystemClock
import com.audiosticker.app.cover.CoverRenderer
import com.audiosticker.app.cover.CoverSpec
import java.io.File
import java.nio.ByteBuffer

/**
 * Builds an MP4 (H.264 video of the cover art + the sticker's AAC audio) so audio can be posted
 * to apps that only accept video, e.g. Instagram.
 *
 * Frames are drawn onto the encoder's input Surface in real time, so exporting takes about as
 * long as the clip itself.
 */
object VideoExporter {
    const val SIZE = 720
    private const val FPS = 10
    const val MAX_MS = 90_000L

    fun export(
        audioFile: File,
        durationMs: Long,
        spec: CoverSpec,
        image: Bitmap?,
        outFile: File,
        onProgress: (Float) -> Unit
    ) {
        require(durationMs <= MAX_MS) { "Clips longer than ${MAX_MS / 1000}s can't be exported as video." }
        outFile.parentFile?.mkdirs()
        outFile.delete()

        val cover = CoverRenderer.render(SIZE, spec, image)

        val ax = MediaExtractor()
        ax.setDataSource(audioFile.absolutePath)
        var aIdx = -1
        for (i in 0 until ax.trackCount) {
            if (ax.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { aIdx = i; break }
        }
        if (aIdx < 0) { ax.release(); throw IllegalStateException("Sticker audio is missing.") }
        ax.selectTrack(aIdx)
        val aFormat = ax.getTrackFormat(aIdx)

        val vFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, SIZE, SIZE).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 1_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val vCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var surface: android.view.Surface? = null
        var started = false
        try {
            vCodec.configure(vFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = vCodec.createInputSurface()
            surface = inputSurface
            vCodec.start()

            val barBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF }
            val barFg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
            val info = MediaCodec.BufferInfo()
            var videoTrack = -1
            var audioTrack = -1
            var firstPts = -1L
            var eosSent = false
            var done = false
            var nextFrameMs = 0L
            val t0 = SystemClock.elapsedRealtime()

            while (!done) {
                val now = SystemClock.elapsedRealtime() - t0
                if (!eosSent) {
                    if (now >= durationMs) {
                        vCodec.signalEndOfInputStream()
                        eosSent = true
                    } else if (now >= nextFrameMs) {
                        val canvas = inputSurface.lockCanvas(null)
                        try {
                            canvas.drawBitmap(cover, 0f, 0f, null)
                            val p = (now.toFloat() / durationMs).coerceIn(0f, 1f)
                            val l = SIZE * 0.08f
                            val r = SIZE * 0.92f
                            val y = SIZE * 0.965f
                            canvas.drawRoundRect(RectF(l, y - 5f, r, y + 5f), 5f, 5f, barBg)
                            canvas.drawRoundRect(RectF(l, y - 5f, l + (r - l) * p, y + 5f), 5f, 5f, barFg)
                        } finally {
                            inputSurface.unlockCanvasAndPost(canvas)
                        }
                        nextFrameMs += 1000L / FPS
                        onProgress((now.toFloat() / durationMs).coerceIn(0f, 1f))
                    }
                }

                val oi = vCodec.dequeueOutputBuffer(info, if (eosSent) 10_000 else 2_000)
                when {
                    oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        videoTrack = muxer.addTrack(vCodec.outputFormat)
                        audioTrack = muxer.addTrack(aFormat)
                        muxer.start()
                        started = true
                        copyAudio(ax, muxer, audioTrack)
                    }
                    oi >= 0 -> {
                        val buf = vCodec.getOutputBuffer(oi)!!
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0 && started) {
                            if (firstPts < 0) firstPts = info.presentationTimeUs
                            info.presentationTimeUs -= firstPts
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            muxer.writeSampleData(videoTrack, buf, info)
                        }
                        vCodec.releaseOutputBuffer(oi, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) done = true
                    }
                }
            }
        } finally {
            try { vCodec.stop() } catch (_: Exception) {}
            vCodec.release()
            surface?.release()
            try { if (started) muxer.stop() } catch (_: Exception) {}
            muxer.release()
            ax.release()
        }
    }

    private fun copyAudio(ax: MediaExtractor, muxer: MediaMuxer, track: Int) {
        val buf = ByteBuffer.allocate(256 * 1024)
        val ai = MediaCodec.BufferInfo()
        while (true) {
            buf.clear()
            val size = ax.readSampleData(buf, 0)
            if (size < 0) break
            ai.offset = 0
            ai.size = size
            ai.presentationTimeUs = ax.sampleTime
            ai.flags = if (ax.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
            muxer.writeSampleData(track, buf, ai)
            ax.advance()
        }
    }
}
