package com.audiosticker.app.audio

import kotlin.math.abs
import kotlin.math.max

object Waveform {
    /** Returns [count] peak values normalised to 0..1. */
    fun peaks(samples: ShortArray, count: Int = 160): FloatArray {
        if (samples.isEmpty()) return FloatArray(count)
        val out = FloatArray(count)
        val per = max(1, samples.size / count)
        var globalMax = 1
        for (i in 0 until count) {
            val start = i * per
            val end = minOf(samples.size, start + per)
            var m = 0
            var j = start
            while (j < end) {
                val a = abs(samples[j].toInt())
                if (a > m) m = a
                j++
            }
            out[i] = m.toFloat()
            if (m > globalMax) globalMax = m
        }
        for (i in out.indices) out[i] = (out[i] / globalMax).coerceIn(0f, 1f)
        return out
    }
}
