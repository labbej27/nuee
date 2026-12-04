package io.github.labbej27.nuee.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.labbej27.nuee.NueeApp

class MainActivity : ComponentActivity() {
    private lateinit var player: PlayerConnection

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        player = PlayerConnection(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val app = application as NueeApp
        setContent {
            NueeTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    CompositionLocalProvider(LocalApp provides app, LocalPlayer provides player) {
                        var configured by remember { mutableStateOf(app.prefs.isConfigured) }
                        if (!configured) {
                            LoginScreen(onDone = { configured = true; app.refreshStarred() })
                        } else {
                            MainScaffold(onLogout = {
                                player.clearQueue()
                                app.prefs.logout()
                                app.api.clearCache()
                                configured = false
                            })
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Accueil", Icons.Default.Home),
    Tab("library", "Bibliothèque", Icons.Default.LibraryMusic),
    Tab("search", "Recherche", Icons.Default.Search),
    Tab("downloads", "Hors ligne", Icons.Default.DownloadForOffline),
)

@Composable
fun MainScaffold(onLogout: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    CompositionLocalProvider(LocalNav provides nav) {
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                if (route != "player") Column {
                    MiniPlayer(onOpen = { nav.navigate("player") { launchSingleTop = true } })
                    NavigationBar {
                        tabs.forEach { t ->
                            NavigationBarItem(
                                selected = entry?.destination?.hierarchy?.any { it.route == t.route } == true,
                                onClick = {
                                    nav.navigate(t.route) {
                                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(t.icon, null) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                }
            },
        ) { pad ->
            NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
                composable("home") { HomeScreen() }
                composable("library") { LibraryScreen() }
                composable("search") { SearchScreen() }
                composable("downloads") { DownloadsScreen() }
                composable("settings") { SettingsScreen(onLogout) }
                composable("player") { NowPlayingScreen() }
                composable("album/{id}") { AlbumScreen(it.arguments?.getString("id").orEmpty()) }
                composable("artist/{id}") { ArtistScreen(it.arguments?.getString("id").orEmpty()) }
                composable("playlist/{id}") { PlaylistScreen(it.arguments?.getString("id").orEmpty()) }
                composable("genre/{name}") { GenreScreen(it.arguments?.getString("name").orEmpty()) }
            }
        }
    }
}

@Composable
fun MiniPlayer(onOpen: () -> Unit) {
    val player = LocalPlayer.current
    val ui by player.state.collectAsState()
    val item = ui.current ?: return
    val meta = item.mediaMetadata
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 2.dp) {
        Column {
            if (ui.duration > 0) {
                LinearProgressIndicator(
                    progress = { (ui.position.toFloat() / ui.duration).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    drawStopIndicator = {},
                )
            }
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val ctxCover = io.github.labbej27.nuee.playback.Media.songOf(item)?.cover
                Cover(ctxCover, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(meta.title?.toString() ?: "", style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        ui.error ?: meta.artist?.toString() ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ui.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { player.toggle() }) {
                    Icon(if (ui.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (ui.isPlaying) "Pause" else "Lecture")
                }
                IconButton(onClick = { player.next() }) { Icon(Icons.Default.SkipNext, "Suivant") }
            }
        }
    }
}

@Composable
fun Centered(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
