package com.audiosticker.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.audiosticker.app.ui.components.formatMs
import com.audiosticker.app.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(vm: MainViewModel, onBack: () -> Unit) {
    val rec by vm.rec.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { denied = false; vm.startRecording() } else denied = true
    }
    DisposableEffect(Unit) { onDispose { vm.cancelRecording() } }

    fun toggle() {
        if (rec.recording) {
            vm.stopRecording()
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            vm.startRecording()
        } else {
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val pulse by animateFloatAsState(1f + rec.level * 0.6f, label = "pulse")

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Record Audio") },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            }
        )
    }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(48.dp))
            Text(formatMs(rec.elapsedMs), style = MaterialTheme.typography.displayMedium)
            Text(
                if (rec.recording) "Recording… tap to stop" else "Tap the microphone to start",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(64.dp))
            Box(contentAlignment = Alignment.Center) {
                if (rec.recording) {
                    Box(
                        Modifier.size(150.dp).scale(pulse).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f))
                    )
                }
                Box(
                    Modifier.size(120.dp).clip(CircleShape)
                        .background(if (rec.recording) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
                        .clickable { toggle() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (rec.recording) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = if (rec.recording) "Stop recording" else "Start recording",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(56.dp)
                    )
                }
            }
            Spacer(Modifier.height(48.dp))
            if (denied) {
                Text(
                    "Microphone permission is needed to record. You can allow it in the app settings.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    )
                }) { Text("Open app settings") }
            } else {
                Text(
                    "Recordings are limited to 2 minutes. After you stop, you can trim and decorate them.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
