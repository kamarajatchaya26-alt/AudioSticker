package com.audiosticker.app.ui

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.audiosticker.app.ui.components.BusyDialog
import com.audiosticker.app.ui.screens.EditorScreen
import com.audiosticker.app.ui.screens.HomeScreen
import com.audiosticker.app.ui.screens.LibraryScreen
import com.audiosticker.app.ui.screens.RecordScreen
import com.audiosticker.app.ui.screens.SettingsScreen
import com.audiosticker.app.viewmodel.MainViewModel
import com.audiosticker.app.viewmodel.UiEvent

@Composable
fun AudioStickerApp(vm: MainViewModel) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val busy by vm.busy.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is UiEvent.Toast -> Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
                is UiEvent.Launch -> try {
                    context.startActivity(e.intent)
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "No app found to handle this.", Toast.LENGTH_LONG).show()
                }
                UiEvent.OpenEditor -> nav.navigate("editor") {
                    if (nav.currentDestination?.route == "record") popUpTo("record") { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        NavHost(nav, startDestination = "home") {
            composable("home") {
                HomeScreen(
                    vm,
                    onRecord = { nav.navigate("record") },
                    onLibrary = { nav.navigate("library") },
                    onFavorites = { nav.navigate("favorites") },
                    onSettings = { nav.navigate("settings") }
                )
            }
            composable("library") { LibraryScreen(vm, favoritesOnly = false) { nav.popBackStack() } }
            composable("favorites") { LibraryScreen(vm, favoritesOnly = true) { nav.popBackStack() } }
            composable("record") { RecordScreen(vm) { nav.popBackStack() } }
            composable("editor") { EditorScreen(vm) { nav.popBackStack() } }
            composable("settings") { SettingsScreen(vm) { nav.popBackStack() } }
        }
    }
    BusyDialog(busy)
}
