package com.zeo.studentassistant.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.zeo.studentassistant.data.AppUpdateChecker
import com.zeo.studentassistant.data.AppUpdateInfo
import com.zeo.studentassistant.data.UpdateCheckResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    val updateChecker: AppUpdateChecker,
) : ViewModel()

private const val SETTINGS_ROUTE = "settings"

private enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Home", Icons.Default.Home),
    INBOX("inbox", "Inbox", Icons.Default.Email),
    TASKS("tasks", "Tasks", Icons.AutoMirrored.Filled.List),
    NOTES("notes", "Notes", Icons.Default.Create),
    ASSISTANT("assistant", "Assistant", Icons.Default.Face),
}

@Composable
fun AppRoot(updateModel: AppUpdateViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    val route = current?.destination?.route
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }

    LaunchedEffect(Unit) {
        val result = updateModel.updateChecker.checkForUpdate()
        if (result is UpdateCheckResult.UpdateAvailable) {
            availableUpdate = result.info
        }
    }

    fun open(destination: Destination) = nav.navigate(destination.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    fun openSettings() = nav.navigate(SETTINGS_ROUTE) {
        launchSingleTop = true
    }

    Scaffold(
        bottomBar = {
            if (route != SETTINGS_ROUTE) {
                NavigationBar {
                    Destination.entries.forEach { d ->
                        NavigationBarItem(
                            selected = route == d.route,
                            onClick = { open(d) },
                            icon = { Icon(d.icon, contentDescription = null) },
                            label = { Text(d.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            nav,
            startDestination = Destination.HOME.route,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Destination.HOME.route) {
                HomeScreen(
                    onAskAssistant = { open(Destination.ASSISTANT) },
                    onOpenInbox = { open(Destination.INBOX) },
                    onOpenSettings = ::openSettings,
                )
            }
            composable(Destination.INBOX.route) {
                InboxScreen(onOpenSettings = ::openSettings)
            }
            composable(Destination.TASKS.route) { TasksScreen() }
            composable(Destination.NOTES.route) { NotesScreen() }
            composable(Destination.ASSISTANT.route) {
                ChatScreen(onOpenSettings = ::openSettings)
            }
            composable(SETTINGS_ROUTE) {
                SettingsScreen(onBack = { nav.popBackStack() })
            }
        }
    }

    availableUpdate?.let { info ->
        AlertDialog(
            onDismissRequest = { availableUpdate = null },
            title = { Text("Update available (v${info.latestVersion})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "You're running v${info.currentVersion}. A newer version (v${info.latestVersion}) is available.",
                    )
                    if (info.releaseNotes.isNotBlank()) {
                        Text(
                            info.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val url = info.apkDownloadUrl ?: info.releaseUrl
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (_: Exception) {
                        }
                        availableUpdate = null
                    },
                ) {
                    Text(if (info.apkDownloadUrl != null) "Download APK" else "View release")
                }
            },
            dismissButton = {
                TextButton(onClick = { availableUpdate = null }) { Text("Later") }
            },
        )
    }
}
