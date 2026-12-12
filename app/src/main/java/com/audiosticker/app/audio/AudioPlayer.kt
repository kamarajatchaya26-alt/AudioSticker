package com.audiosticker.app.audio

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/** Single shared Media3 player. A "key" identifies what is loaded (e.g. "sticker:<id>" or "editor:<start>:<end>"). */
class AudioPlayer(context: Context, private val onError: (String) -> Unit = {}) {
    private val player = ExoPlayer.Builder(context).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loadedKey: String? = null

    val playingKey = MutableStateFlow<String?>(null)
    val isPlaying = MutableStateFlow(false)
    /** Position inside the loaded clip (0 = clip start). */
    val positionMs = MutableStateFlow(0L)

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                isPlaying.value = isPlayingNow
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    isPlaying.value = false
                    playingKey.value = null
                    positionMs.value = 0
                    loadedKey = null
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isPlaying.value = false
                playingKey.value = null
                loadedKey = null
                onError("Couldn't play this audio: ${error.errorCodeName}")
            }
        })
        scope.launch {
            while (isActive) {
                delay(50)
                if (player.isPlaying) positionMs.value = player.currentPosition
            }
        }
    }

    fun toggle(key: String, file: File, startMs: Long = 0, endMs: Long = C.TIME_END_OF_SOURCE) {
        when {
            playingKey.value == key && isPlaying.value -> player.pause()
            loadedKey == key -> {
                playingKey.value = key
                player.play()
            }
            else -> {
                val clip = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build()
                player.setMediaItem(
                    MediaItem.Builder().setUri(Uri.fromFile(file)).setClippingConfiguration(clip).build()
                )
                player.prepare()
                loadedKey = key
                positionMs.value = 0
                playingKey.value = key
                player.play()
            }
        }
    }

    fun stop() {
        if (loadedKey == null && playingKey.value == null) return
        player.stop()
        player.clearMediaItems()
        loadedKey = null
        playingKey.value = null
        isPlaying.value = false
        positionMs.value = 0
    }

    fun release() {
        scope.cancel()
        player.release()
    }
}
