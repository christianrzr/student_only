package com.zeo.studentassistant.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController

private const val SETTINGS_ROUTE = "settings"

private enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Home", Icons.Default.Home),
    INBOX("inbox", "Inbox", Icons.Default.Email),
    TASKS("tasks", "Tasks", Icons.AutoMirrored.Filled.List),
    NOTES("notes", "Notes", Icons.Default.Create),
    ASSISTANT("assistant", "Assistant", Icons.Default.Face),
}

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    val route = current?.destination?.route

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
}
