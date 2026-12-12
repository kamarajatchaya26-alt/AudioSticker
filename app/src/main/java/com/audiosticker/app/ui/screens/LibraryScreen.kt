package com.audiosticker.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.audiosticker.app.data.Sticker
import com.audiosticker.app.ui.components.ShareSheet
import com.audiosticker.app.ui.components.StickerCover
import com.audiosticker.app.ui.components.formatMs
import com.audiosticker.app.viewmodel.MainViewModel
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(vm: MainViewModel, favoritesOnly: Boolean, onBack: () -> Unit) {
    val all by vm.visibleStickers.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val list = if (favoritesOnly) all.filter { it.favorite } else all

    var shareFor by remember { mutableStateOf<Sticker?>(null) }
    var renameFor by remember { mutableStateOf<Sticker?>(null) }
    var deleteFor by remember { mutableStateOf<Sticker?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (favoritesOnly) "Favorites" else "My Stickers") },
                navigationIcon = {
                    IconButton(onClick = { vm.player.stop(); vm.query.value = ""; onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.query.value = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Search stickers") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { vm.query.value = "" }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp)
            )
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            query.isNotBlank() -> "No stickers match “$query”."
                            favoritesOnly -> "No favorites yet.\nTap the heart on a sticker to add it here."
                            else -> "No stickers yet.\nImport or record audio to create your first one!"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(32.dp)
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(list, key = { it.id }) { s ->
                        StickerRow(
                            s, vm,
                            onShare = { shareFor = s },
                            onRename = { renameFor = s },
                            onDelete = { deleteFor = s }
                        )
                    }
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
    renameFor?.let { s ->
        var text by remember(s.id) { mutableStateOf(s.title) }
        AlertDialog(
            onDismissRequest = { renameFor = null },
            title = { Text("Rename sticker") },
            text = { OutlinedTextField(text, { text = it.take(40) }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.rename(s, text); renameFor = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renameFor = null }) { Text("Cancel") } }
        )
    }
    deleteFor?.let { s ->
        AlertDialog(
            onDismissRequest = { deleteFor = null },
            title = { Text("Delete sticker?") },
            text = { Text("“${s.title}” will be removed from this device.") },
            confirmButton = { TextButton(onClick = { vm.delete(s); deleteFor = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteFor = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun StickerRow(s: Sticker, vm: MainViewModel, onShare: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val playingKey by vm.player.playingKey.collectAsStateWithLifecycle()
    val isPlaying by vm.player.isPlaying.collectAsStateWithLifecycle()
    val active = playingKey == "sticker:${s.id}" && isPlaying
    var menu by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            StickerCover(s, vm.repo, Modifier.size(64.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${formatMs(s.durationMs)} • ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(s.createdAt))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledIconButton(onClick = { vm.togglePlay(s) }) {
                Icon(if (active) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (active) "Pause" else "Play")
            }
            IconButton(onClick = { vm.toggleFavorite(s) }) {
                Icon(
                    if (s.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (s.favorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Share / Export") }, onClick = { menu = false; onShare() })
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}
