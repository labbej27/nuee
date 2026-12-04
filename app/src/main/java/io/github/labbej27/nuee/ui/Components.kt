package io.github.labbej27.nuee.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import io.github.labbej27.nuee.NueeApp
import io.github.labbej27.nuee.data.Album
import io.github.labbej27.nuee.data.Song
import io.github.labbej27.nuee.data.formatDuration
import io.github.labbej27.nuee.playback.Media
import android.net.Uri

val LocalApp = compositionLocalOf<NueeApp> { error("app") }
val LocalPlayer = compositionLocalOf<PlayerConnection> { error("player") }
val LocalNav = compositionLocalOf<NavController> { error("nav") }

fun NavController.openAlbum(id: String) = navigate("album/${Uri.encode(id)}")
fun NavController.openArtist(id: String) = navigate("artist/${Uri.encode(id)}")
fun NavController.openPlaylist(id: String) = navigate("playlist/${Uri.encode(id)}")
fun NavController.openGenre(name: String) = navigate("genre/${Uri.encode(name)}")

@Composable
fun Cover(coverId: String?, modifier: Modifier = Modifier, size: Dp? = null, shape: Shape = MaterialTheme.shapes.small, icon: ImageVector = Icons.Default.MusicNote) {
    val ctx = LocalContext.current
    val m = (if (size != null) modifier.size(size) else modifier).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
    Box(m, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
        if (coverId != null) {
            AsyncImage(
                model = Media.artUri(ctx, coverId),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Charge des données avec un indicateur et un bouton « Réessayer ». */
@Composable
fun <T> Loader(key: Any?, load: suspend () -> T, content: @Composable (T) -> Unit) {
    var result by remember(key) { mutableStateOf<Result<T>?>(null) }
    var attempt by remember(key) { mutableIntStateOf(0) }
    LaunchedEffect(key, attempt) {
        result = null
        result = try {
            Result.success(load())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val r = result
    when {
        r == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        r.isSuccess -> content(r.getOrThrow())
        else -> ErrorBox(r.exceptionOrNull()?.message) { attempt++ }
    }
}

@Composable
fun ErrorBox(message: String?, retry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.CloudOff, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(12.dp))
        Text("Impossible de joindre le serveur", style = MaterialTheme.typography.titleMedium)
        if (message != null) Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Button(onClick = retry) { Text("Réessayer") }
    }
}

@Composable
fun EmptyBox(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    back: Boolean = true,
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val nav = LocalNav.current
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (back) IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
                },
                actions = { actions() },
            )
        },
    ) { content(it) }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun AlbumCard(album: Album, modifier: Modifier = Modifier, width: Dp? = 150.dp) {
    val nav = LocalNav.current
    Column(
        (if (width != null) modifier.width(width) else modifier)
            .clip(MaterialTheme.shapes.medium)
            .clickable { nav.openAlbum(album.id) }
            .padding(6.dp),
    ) {
        Cover(album.cover, Modifier.fillMaxWidth().aspectRatio(1f), shape = MaterialTheme.shapes.medium, icon = Icons.Default.Album)
        Spacer(Modifier.height(6.dp))
        Text(album.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(album.artist.ifBlank { null }, album.year.takeIf { it > 0 }?.toString()).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing()
    }
}

/**
 * Ligne de titre : [songs] et [index] servent à lancer toute la liste à partir de ce titre.
 * [showCover] = false dans un album (on affiche le numéro de piste).
 */
@Composable
fun SongRow(songs: List<Song>, index: Int, showCover: Boolean = true, showAlbum: Boolean = true) {
    val s = songs[index]
    val player = LocalPlayer.current
    val app = LocalApp.current
    val ui by player.state.collectAsState()
    val dl by app.downloads.states.collectAsState()
    val playing = ui.current?.mediaId?.let { Media.songId(it) } == s.id
    ListRow(
        title = s.title,
        subtitle = listOfNotNull(s.artist, if (showAlbum) s.album else null).joinToString(" · "),
        leading = {
            if (showCover) {
                Cover(s.cover, size = 48.dp)
            } else {
                Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (s.track > 0) "${s.track}" else "•",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        trailing = {
            if (dl[s.id]?.done == true) Icon(Icons.Default.DownloadDone, "Téléchargé", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Text(formatDuration(s.duration), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp))
            SongMenu(s)
        },
        onClick = { player.playSongs(songs, index) },
    )
}

@Composable
fun SongMenu(s: Song) {
    val player = LocalPlayer.current
    val app = LocalApp.current
    val nav = LocalNav.current
    val dl by app.downloads.states.collectAsState()
    val starred by app.starred.collectAsState()
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "Options") }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Lire ensuite") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null) },
                onClick = { open = false; player.playNext(listOf(s)) })
            DropdownMenuItem(text = { Text("Ajouter à la file") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) },
                onClick = { open = false; player.enqueue(listOf(s)) })
            val isStar = s.id in starred
            DropdownMenuItem(text = { Text(if (isStar) "Retirer des favoris" else "Ajouter aux favoris") },
                leadingIcon = { Icon(if (isStar) Icons.Default.Star else Icons.Default.StarBorder, null) },
                onClick = { open = false; app.toggleStar(s.id) })
            if (s.albumId != null) DropdownMenuItem(text = { Text("Aller à l'album") }, leadingIcon = { Icon(Icons.Default.Album, null) },
                onClick = { open = false; nav.openAlbum(s.albumId) })
            if (s.artistId != null) DropdownMenuItem(text = { Text("Aller à l'artiste") }, leadingIcon = { Icon(Icons.Default.Person, null) },
                onClick = { open = false; nav.openArtist(s.artistId) })
            if (dl[s.id]?.done == true) {
                DropdownMenuItem(text = { Text("Supprimer du téléphone") }, leadingIcon = { Icon(Icons.Default.Delete, null) },
                    onClick = { open = false; app.downloads.remove(listOf(s.id)) })
            } else {
                DropdownMenuItem(text = { Text("Télécharger") }, leadingIcon = { Icon(Icons.Default.Download, null) },
                    onClick = { open = false; app.downloads.add(listOf(s)) })
            }
        }
    }
}

/** Bouton télécharger / téléchargé pour un ensemble de titres. */
@Composable
fun DownloadButton(songs: List<Song>) {
    val app = LocalApp.current
    val dl by app.downloads.states.collectAsState()
    val done = songs.isNotEmpty() && songs.all { dl[it.id]?.done == true }
    val active = songs.any { dl[it.id]?.active == true }
    var confirm by remember { mutableStateOf(false) }
    when {
        active -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            val pct = songs.mapNotNull { dl[it.id] }.let { l -> if (l.isEmpty()) 0f else l.sumOf { (if (it.done) 100f else it.percent.coerceAtLeast(0f)).toDouble() }.toFloat() / songs.size }
            CircularProgressIndicator(progress = { pct / 100f }, modifier = Modifier.size(28.dp))
        }
        done -> Box {
            IconButton(onClick = { confirm = true }) { Icon(Icons.Default.DownloadDone, "Téléchargé", tint = MaterialTheme.colorScheme.primary) }
            DropdownMenu(confirm, onDismissRequest = { confirm = false }) {
                DropdownMenuItem(text = { Text("Supprimer du téléphone") }, leadingIcon = { Icon(Icons.Default.Delete, null) },
                    onClick = { confirm = false; app.downloads.remove(songs.map { it.id }) })
            }
        }
        else -> IconButton(onClick = { app.downloads.add(songs) }) { Icon(Icons.Default.Download, "Télécharger") }
    }
}

@Composable
fun RoundIcon(icon: ImageVector, modifier: Modifier = Modifier) {
    Box(modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

val CardShape = RoundedCornerShape(18.dp)
