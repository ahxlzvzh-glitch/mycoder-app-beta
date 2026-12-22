package ir.mycoder.app.ui.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ir.mycoder.app.ui.chat.ChatScreen
import ir.mycoder.app.ui.code.CodeScreen
import ir.mycoder.app.ui.files.FilesScreen
import ir.mycoder.app.ui.lab.LabScreen
import ir.mycoder.app.ui.settings.SettingsScreen
import ir.mycoder.app.ui.workshop.WorkshopScreen

private data class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    Tab("chat", "چت", Icons.Filled.Chat),
    Tab("code", "کد", Icons.Filled.Build),
    Tab("files", "فایل‌ها", Icons.Filled.Folder),
    Tab("lab", "کارگاه", Icons.Filled.Terminal),
    Tab("workshop", "آزمایشگاه", Icons.Filled.Layers),
    Tab("settings", "تنظیمات", Icons.Filled.Settings),
)

@Composable
fun AppNav(onRequestMic: () -> Unit = {}) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    val selected = current?.hierarchy?.any { it.route == tab.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .windowInsetsPadding(WindowInsets.systemBars),
            verticalArrangement = Arrangement.Top,
        ) {
            NavHost(navController = nav, startDestination = "chat", modifier = Modifier.fillMaxSize()) {
                composable("chat") { ChatScreen(onRequestMic = onRequestMic) }
                composable("code") { CodeScreen() }
                composable("files") { FilesScreen() }
                composable("lab") { LabScreen() }
                composable("workshop") { WorkshopScreen() }
                composable("settings") { SettingsScreen() }
            }
        }
    }
}
