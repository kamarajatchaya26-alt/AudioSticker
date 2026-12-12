package com.audiosticker.app.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class UnsupportedAudioException(message: String) : Exception(message)

/** Mono 16-bit PCM. */
class DecodedAudio(val samples: ShortArray, val sampleRate: Int, val truncated: Boolean) {
    val durationMs: Long get() = samples.size * 1000L / sampleRate
}

private class ShortBuilder {
    var data = ShortArray(1 shl 16)
    var size = 0
    fun add(v: Short) {
        if (size == data.size) data = data.copyOf(data.size * 2)
        data[size++] = v
    }
    fun toArray(): ShortArray = data.copyOf(size)
}

/** Decodes MP3 / WAV / M4A / AAC / OGG ... (whatever the device codecs support) to mono PCM. */
object AudioDecoder {
    const val MAX_SECONDS = 300

    fun decode(file: File): DecodedAudio {
        val extractor = MediaExtractor()
        try {
            try {
                extractor.setDataSource(file.absolutePath)
            } catch (e: Exception) {
                throw UnsupportedAudioException("This file can't be opened as audio.")
            }
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    track = i; format = f; break
                }
            }
            if (track < 0 || format == null) throw UnsupportedAudioException("No audio track found in this file.")
            extractor.selectTrack(track)
            val mime = format.getString(MediaFormat.KEY_MIME)!!

            val codec = try {
                MediaCodec.createDecoderByType(mime)
            } catch (e: Exception) {
                throw UnsupportedAudioException("This audio format ($mime) isn't supported on this device.")
            }

            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            var isFloat = false
            val out = ShortBuilder()
            var truncated = false

            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val buf = codec.getInputBuffer(inIdx)!!
                            val size = extractor.readSampleData(buf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val nf = codec.outputFormat
                            if (nf.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            if (nf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            isFloat = Build.VERSION.SDK_INT >= 24 &&
                                nf.containsKey("pcm-encoding") && nf.getInteger("pcm-encoding") == 4 // ENCODING_PCM_FLOAT
                        }
                        outIdx >= 0 -> {
                            val buf = codec.getOutputBuffer(outIdx)
                            if (buf != null && info.size > 0) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                appendPcm(buf.order(ByteOrder.nativeOrder()), channels.coerceAtLeast(1), isFloat, out)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                            if (out.size >= sampleRate * MAX_SECONDS) {
                                truncated = true
                                outputDone = true
                            }
                        }
                    }
                }
            } finally {
                try { codec.stop() } catch (_: Exception) {}
                codec.release()
            }
            return DecodedAudio(out.toArray(), sampleRate.coerceAtLeast(8000), truncated)
        } finally {
            extractor.release()
        }
    }

    private fun appendPcm(buf: ByteBuffer, channels: Int, isFloat: Boolean, out: ShortBuilder) {
        if (isFloat) {
            val fb = buf.asFloatBuffer()
            val frames = fb.remaining() / channels
            repeat(frames) {
                var sum = 0f
                repeat(channels) { sum += fb.get() }
                out.add((sum / channels * 32767f).coerceIn(-32768f, 32767f).toInt().toShort())
            }
        } else {
            val sb = buf.asShortBuffer()
            val frames = sb.remaining() / channels
            repeat(frames) {
                var sum = 0
                repeat(channels) { sum += sb.get().toInt() }
                out.add((sum / channels).toShort())
            }
        }
    }
}
