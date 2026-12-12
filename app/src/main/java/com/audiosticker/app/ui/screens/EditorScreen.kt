package com.audiosticker.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.audiosticker.app.cover.CoverRenderer
import com.audiosticker.app.cover.CoverSpec
import com.audiosticker.app.data.Sticker
import com.audiosticker.app.ui.components.CoverPreview
import com.audiosticker.app.ui.components.ShareSheet
import com.audiosticker.app.ui.components.WaveformView
import com.audiosticker.app.ui.components.firstGrapheme
import com.audiosticker.app.ui.components.formatMs
import com.audiosticker.app.viewmodel.MainViewModel

private val EMOJIS = ("😀 😂 🥳 😎 🤩 😍 😭 😡 🤯 🥺 👍 🔥 💯 🎉 🎵 🎤 🎧 🎸 🥁 🐶 🐱 🦄 🐸 🐵 👻 💀 👽 🤖 💥 ✨ ❤️ 💜 🌈 🍕 🍔 ☕ ⚡ 🚀 🌙 ⭐ 🙏").split(" ")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(vm: MainViewModel, onBack: () -> Unit) {
    val st by vm.editor.collectAsStateWithLifecycle()
    val playingKey by vm.player.playingKey.collectAsStateWithLifecycle()
    val isPlaying by vm.player.isPlaying.collectAsStateWithLifecycle()
    val position by vm.player.positionMs.collectAsStateWithLifecycle()
    var shareFor by remember { mutableStateOf<Sticker?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.setCoverImage(uri)
    }
    DisposableEffect(Unit) { onDispose { vm.player.stop() } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit Sticker") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                }
            )
        },
        bottomBar = {
            if (st.hasAudio) {
                Surface(tonalElevation = 3.dp) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { vm.saveSticker { } }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Save, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Save")
                        }
                        FilledTonalButton(onClick = { vm.saveSticker { shareFor = it } }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Share, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }
    ) { pad ->
        when {
            st.loading -> Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("Reading audio…")
                }
            }
            st.error != null -> Box(Modifier.fillMaxSize().padding(pad).padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Couldn't use this audio", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(st.error ?: "", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onBack) { Text("Go back") }
                }
            }
            !st.hasAudio -> Box(Modifier.fillMaxSize().padding(pad).padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Nothing to edit yet. Import or record audio from the home screen.", textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onBack) { Text("Go back") }
                }
            }
            else -> {
                val key = "editor:${st.trimStartMs}:${st.trimEndMs}"
                val active = playingKey == key
                val playing = active && isPlaying
                Column(
                    Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CoverPreview(
                        CoverSpec(st.emoji, st.title, st.gradientIndex), st.coverImage,
                        Modifier.size(220.dp).align(Alignment.CenterHorizontally)
                    )
                    OutlinedTextField(
                        value = st.title, onValueChange = vm::setTitle,
                        label = { Text("Sticker title") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )

                    SectionTitle("Trim audio")
                    if (st.truncated) {
                        Text(
                            "Long file: only the first 5 minutes were loaded.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    WaveformView(
                        st.peaks, st.durationMs, st.trimStartMs, st.trimEndMs,
                        playheadMs = if (active) st.trimStartMs + position else null,
                        modifier = Modifier.fillMaxWidth().height(110.dp)
                    )
                    RangeSlider(
                        value = st.trimStartMs.toFloat()..st.trimEndMs.toFloat(),
                        onValueChange = { r -> vm.setTrim(r.start.toLong(), r.endInclusive.toLong()) },
                        valueRange = 0f..st.durationMs.toFloat()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Start ${formatMs(st.trimStartMs)}", style = MaterialTheme.typography.bodySmall)
                        Text("Length ${formatMs(st.trimEndMs - st.trimStartMs)}", style = MaterialTheme.typography.bodySmall)
                        Text("End ${formatMs(st.trimEndMs)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FilledIconButton(onClick = { vm.togglePreview() }, modifier = Modifier.size(64.dp)) {
                            Icon(
                                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (playing) "Pause preview" else "Play preview",
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Spacer(Modifier.size(12.dp))
                        Text("Preview the trimmed clip", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.resetTrim() }) { Text("Reset trim") }
                    }

                    SectionTitle("Emoji")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(EMOJIS) { e ->
                            val selected = e == st.emoji
                            Box(
                                Modifier.size(48.dp).clip(CircleShape)
                                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { vm.setEmoji(e) },
                                contentAlignment = Alignment.Center
                            ) { Text(e, style = MaterialTheme.typography.titleLarge) }
                        }
                    }
                    var custom by remember { mutableStateOf("") }
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { v ->
                            if (v.isNotBlank()) vm.setEmoji(firstGrapheme(v.trim()))
                            custom = ""
                        },
                        label = { Text("Any other emoji (use your emoji keyboard)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )

                    SectionTitle("Cover style")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(CoverRenderer.gradients.indices.toList()) { i ->
                            val (c1, c2) = CoverRenderer.gradients[i]
                            Box(
                                Modifier.size(44.dp).clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(Color(c1), Color(c2))))
                                    .then(
                                        if (i == st.gradientIndex) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        else Modifier
                                    )
                                    .clickable { vm.setGradient(i) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { imagePicker.launch(arrayOf("image/*")) }) {
                            Icon(Icons.Filled.Image, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(if (st.coverImage == null) "Add cover image" else "Change image")
                        }
                        if (st.coverImage != null) TextButton(onClick = { vm.clearCoverImage() }) { Text("Remove image") }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    shareFor?.let { s ->
        ShareSheet(s, onDismiss = { shareFor = null }) { target ->
            shareFor = null
            vm.share(s, target)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}
