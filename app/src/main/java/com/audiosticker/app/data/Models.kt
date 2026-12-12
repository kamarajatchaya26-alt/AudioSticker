package com.audiosticker.app.data

data class Sticker(
    val id: String,
    val title: String,
    val emoji: String,
    val gradientIndex: Int,
    val audioFile: String,
    val coverImageFile: String?,
    val durationMs: Long,
    val favorite: Boolean,
    val createdAt: Long
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }
