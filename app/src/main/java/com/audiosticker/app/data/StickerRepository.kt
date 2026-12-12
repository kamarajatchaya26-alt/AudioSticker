package com.audiosticker.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Stores sticker metadata as JSON in app-private storage; audio and covers live in sub-folders. */
class StickerRepository(context: Context) {
    private val dbFile = File(context.filesDir, "stickers.json")
    val audioDir = File(context.filesDir, "audio").apply { mkdirs() }
    val coverDir = File(context.filesDir, "covers").apply { mkdirs() }

    private val _stickers = MutableStateFlow(load())
    val stickers: StateFlow<List<Sticker>> = _stickers.asStateFlow()

    fun audioFile(s: Sticker): File = File(audioDir, s.audioFile)

    fun coverImage(s: Sticker): File? =
        s.coverImageFile?.let { File(coverDir, it) }?.takeIf { it.exists() }

    fun get(id: String): Sticker? = _stickers.value.firstOrNull { it.id == id }

    @Synchronized
    fun upsert(s: Sticker) {
        val list = _stickers.value.toMutableList()
        val i = list.indexOfFirst { it.id == s.id }
        if (i >= 0) list[i] = s else list.add(0, s)
        commit(list)
    }

    @Synchronized
    fun delete(s: Sticker) {
        audioFile(s).delete()
        coverImage(s)?.delete()
        commit(_stickers.value.filterNot { it.id == s.id })
    }

    private fun commit(list: List<Sticker>) {
        _stickers.value = list
        try {
            val arr = JSONArray()
            list.forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("emoji", s.emoji)
                    put("gradient", s.gradientIndex)
                    put("audio", s.audioFile)
                    if (s.coverImageFile != null) put("cover", s.coverImageFile)
                    put("durationMs", s.durationMs)
                    put("favorite", s.favorite)
                    put("createdAt", s.createdAt)
                })
            }
            val tmp = File(dbFile.parentFile, "stickers.json.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(dbFile)) {
                dbFile.writeText(arr.toString())
                tmp.delete()
            }
        } catch (_: Exception) {
            // Keep the in-memory list; the next successful write will persist it.
        }
    }

    private fun load(): List<Sticker> = try {
        if (!dbFile.exists()) emptyList() else {
            val arr = JSONArray(dbFile.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Sticker(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    emoji = o.optString("emoji", "🎵"),
                    gradientIndex = o.optInt("gradient", 0),
                    audioFile = o.getString("audio"),
                    coverImageFile = if (o.has("cover")) o.getString("cover") else null,
                    durationMs = o.optLong("durationMs"),
                    favorite = o.optBoolean("favorite"),
                    createdAt = o.optLong("createdAt")
                )
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}
