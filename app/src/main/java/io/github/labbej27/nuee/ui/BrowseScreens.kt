package io.github.labbej27.nuee.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import io.github.labbej27.nuee.data.Album
import io.github.labbej27.nuee.data.Song
import io.github.labbej27.nuee.data.formatLongDuration
import io.github.labbej27.nuee.playback.Media
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.LocalTime

// ---------------------------------------------------------------- Accueil

@Composable
fun HomeScreen() {
    val app = LocalApp.current
    val player = LocalPlayer.current
    val nav = LocalNav.current
    Loader(Unit, load = {
        coroutineScope {
            val newest = async { app.api.albumList("newest", 20) }
            val frequent = async { app.api.albumList("frequent", 20) }
            val recent = async { app.api.albumList("recent", 20) }
            val random = async { app.api.albumList("random", 20) }
            val playlists = async { app.api.playlists() }
            listOf(newest, frequent, recent, random).awaitAll() to playlists.await()
        }
    }) { (lists, playlists) ->
        val (newest, frequent, recent, random) = lists
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val h = LocalTime.now().hour
                    Text(
                        if (h in 5..17) "Bonjour" else "Bonsoir",
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { nav.navigate("settings") }) { Icon(Icons.Default.Settings, "Réglages") }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickCard("Mix aléatoire", Icons.Default.Shuffle, Modifier.weight(1f)) { player.playId(Media.MIX) }
                    QuickCard("Favoris", Icons.Default.Star, Modifier.weight(1f)) { player.playId(Media.STARRED) }
                }
            }
            albumRow("Ajouts récents", newest)
            albumRow("Les plus écoutés", frequent)
            albumRow("Écoutés récemment", recent)
            if (playlists.isNotEmpty()) {
                item { SectionTitle("Playlists") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                        items(playlists) { p ->
                            Column(
                                Modifier.width(150.dp).clip(MaterialTheme.shapes.medium)
                                    .clickable { nav.openPlaylist(p.id) }.padding(6.dp),
                            ) {
                                PlaylistTile(p.name, Modifier.fillMaxWidth().aspectRatio(1f))
                                Spacer(Modifier.height(6.dp))
                                Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${p.songCount} titres", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            albumRow("Au hasard", random)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.albumRow(title: String, albums: List<Album>) {
    if (albums.isEmpty()) return
    item { SectionTitle(title) }
    item {
        LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
            items(albums, key = { it.id }) { AlbumCard(it) }
        }
    }
}

@Composable
private fun QuickCard(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick, modifier = modifier.height(64.dp), shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

/** Vignette de playlist : dégradé coloré dérivé du nom. */
@Composable
fun PlaylistTile(name: String, modifier: Modifier) {
    val hue = (name.hashCode() and 0xffff) % 360
    val c1 = androidx.compose.ui.graphics.Color.hsv(hue.toFloat(), 0.55f, 0.85f)
    val c2 = androidx.compose.ui.graphics.Color.hsv(((hue + 40) % 360).toFloat(), 0.7f, 0.55f)
    Box(
        modifier.clip(MaterialTheme.shapes.medium).background(Brush.linearGradient(listOf(c1, c2))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "♪",
            style = MaterialTheme.typography.displaySmall, color = androidx.compose.ui.graphics.Color.White,
        )
    }
}

// ---------------------------------------------------------------- Bibliothèque

@Composable
fun LibraryScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val titles = listOf("Artistes", "Albums", "Playlists", "Genres", "Favoris", "Radios")
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(
            "Bibliothèque", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
        )
        PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
            titles.forEachIndexed { i, t -> Tab(tab == i, onClick = { tab = i }, text = { Text(t) }) }
        }
        when (tab) {
            0 -> ArtistsTab()
            1 -> AlbumsTab()
            2 -> PlaylistsTab()
            3 -> GenresTab()
            4 -> StarredTab()
            else -> RadiosTab()
        }
    }
}

@Composable
private fun ArtistsTab() {
    val app = LocalApp.current
    val nav = LocalNav.current
    Loader("artists", load = { app.api.artists() }) { artists ->
        LazyColumn(Modifier.fillMaxSize()) {
            items(artists, key = { it.id }) { a ->
                ListRow(
                    a.name, if (a.albumCount > 0) "${a.albumCount} album${if (a.albumCount > 1) "s" else ""}" else null,
                    leading = { Cover(a.coverArt, size = 48.dp, shape = CircleShape, icon = Icons.Default.Person) },
                    onClick = { nav.openArtist(a.id) },
                )
            }
        }
    }
}

@Composable
private fun AlbumsTab() {
    val app = LocalApp.current
    Loader("albums", load = { app.api.allAlbums() }) { albums ->
        LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp)) {
            items(albums, key = { it.id }) { AlbumCard(it, width = null) }
        }
    }
}

@Composable
private fun PlaylistsTab() {
    val app = LocalApp.current
    val nav = LocalNav.current
    Loader("playlists", load = { app.api.playlists() }) { list ->
        if (list.isEmpty()) EmptyBox("Aucune playlist") else LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.id }) { p ->
                ListRow(
                    p.name, "${p.songCount} titres · ${formatLongDuration(p.duration)}",
                    leading = { PlaylistTile(p.name, Modifier.size(48.dp)) },
                    onClick = { nav.openPlaylist(p.id) },
                )
            }
        }
    }
}

@Composable
private fun GenresTab() {
    val app = LocalApp.current
    val nav = LocalNav.current
    Loader("genres", load = { app.api.genres() }) { list ->
        LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.name }) { g ->
                ListRow(
                    g.name, "${g.songCount} titres · ${g.albumCount} albums",
                    leading = { RoundIcon(Icons.Default.Category) },
                    onClick = { nav.openGenre(g.name) },
                )
            }
        }
    }
}

@Composable
private fun StarredTab() {
    val app = LocalApp.current
    val player = LocalPlayer.current
    Loader("starred", load = { app.api.starred() }) { songs ->
        if (songs.isEmpty()) EmptyBox("Pas encore de favoris : menu ⋮ d'un titre → « Ajouter aux favoris »")
        else LazyColumn(Modifier.fillMaxSize()) {
            item { PlayButtons(songs, Modifier.padding(16.dp)) }
            itemsIndexed(songs, key = { i, s -> "$i-${s.id}" }) { i, _ -> SongRow(songs, i) }
        }
    }
}

@Composable
private fun RadiosTab() {
    val app = LocalApp.current
    val player = LocalPlayer.current
    Loader("radios", load = { app.api.radios() }) { list ->
        if (list.isEmpty()) EmptyBox("Aucune radio : ajoute-les dans l'appli Music de Nextcloud")
        else LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.id }) { r ->
                ListRow(r.name, r.streamUrl.substringAfter("://").substringBefore('/'),
                    leading = { RoundIcon(Icons.Default.Radio) },
                    trailing = { Icon(Icons.Default.PlayArrow, null, Modifier.padding(end = 8.dp)) },
                    onClick = { player.playRadio(r) })
            }
        }
    }
}

// ---------------------------------------------------------------- Détails

@Composable
fun PlayButtons(songs: List<Song>, modifier: Modifier = Modifier, extra: @Composable () -> Unit = {}) {
    val player = LocalPlayer.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = { player.playSongs(songs) }, Modifier.weight(1f), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Lecture")
        }
        FilledTonalButton(onClick = { player.playSongs(songs, shuffle = true) }, Modifier.weight(1f), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            Icon(Icons.Default.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Aléatoire")
        }
        extra()
    }
}

@Composable
private fun Header(cover: @Composable () -> Unit, title: String, subtitle: String?, info: String?, onSubtitle: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        cover()
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (subtitle != null) Text(
            subtitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
            modifier = if (onSubtitle != null) Modifier.clickable(onClick = onSubtitle).padding(4.dp) else Modifier.padding(4.dp),
        )
        if (info != null) Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun AlbumScreen(id: String) {
    val app = LocalApp.current
    val nav = LocalNav.current
    Loader(id, load = { app.api.album(id) }) { (album, songs) ->
        ScreenScaffold(album.name, actions = { DownloadButton(songs) }) { pad ->
            val multiDisc = songs.map { it.disc }.distinct().size > 1
            LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                item {
                    Header(
                        cover = { Cover(album.cover, Modifier.fillMaxWidth(0.7f).aspectRatio(1f), shape = MaterialTheme.shapes.large, icon = Icons.Default.Album) },
                        title = album.name,
                        subtitle = album.artist.ifBlank { null },
                        info = listOfNotNull(
                            album.year.takeIf { it > 0 }?.toString(), album.genre,
                            "${songs.size} titres", formatLongDuration(songs.sumOf { it.duration }),
                        ).joinToString(" · "),
                        onSubtitle = album.artistId?.let { aid -> { nav.openArtist(aid) } },
                    )
                }
                item { PlayButtons(songs, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                songs.forEachIndexed { i, s ->
                    if (multiDisc && (i == 0 || songs[i - 1].disc != s.disc)) item(key = "disc${s.disc}") {
                        Text("Disque ${s.disc}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
                    }
                    item(key = "$i-${s.id}") { SongRow(songs, i, showCover = false, showAlbum = false) }
                }
            }
        }
    }
}

@Composable
fun ArtistScreen(id: String) {
    val app = LocalApp.current
    val player = LocalPlayer.current
    Loader(id, load = { app.api.artist(id) }) { (artist, albums) ->
        ScreenScaffold(artist.name) { pad ->
            LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(10.dp)) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Header(
                        cover = { Cover(artist.coverArt ?: albums.firstOrNull()?.cover, Modifier.size(160.dp), shape = CircleShape, icon = Icons.Default.Person) },
                        title = artist.name, subtitle = null,
                        info = "${albums.size} album${if (albums.size > 1) "s" else ""}",
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    FilledTonalButton(
                        onClick = { player.playId(Media.ARTIST + artist.id) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
                    ) { Icon(Icons.Default.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Lecture aléatoire de l'artiste") }
                }
                items(albums, key = { it.id }) { AlbumCard(it, width = null) }
            }
        }
    }
}

@Composable
fun PlaylistScreen(id: String) {
    val app = LocalApp.current
    Loader(id, load = { app.api.playlist(id) }) { (p, songs) ->
        ScreenScaffold(p.name, actions = { DownloadButton(songs) }) { pad ->
            LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                item {
                    Header(
                        cover = { PlaylistTile(p.name, Modifier.fillMaxWidth(0.6f).aspectRatio(1f)) },
                        title = p.name, subtitle = null,
                        info = "${songs.size} titres · ${formatLongDuration(songs.sumOf { it.duration })}",
                    )
                }
                item { PlayButtons(songs, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                itemsIndexed(songs, key = { i, s -> "$i-${s.id}" }) { i, _ -> SongRow(songs, i) }
            }
        }
    }
}

@Composable
fun GenreScreen(name: String) {
    val app = LocalApp.current
    val player = LocalPlayer.current
    Loader(name, load = { app.api.songsByGenre(name, 500) }) { songs ->
        ScreenScaffold(name) { pad ->
            LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                item {
                    FilledTonalButton(
                        onClick = { player.playId(Media.GENRE_PLAY + name) },
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    ) { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null); Spacer(Modifier.width(6.dp)); Text("Lecture aléatoire du genre") }
                }
                itemsIndexed(songs, key = { i, s -> "$i-${s.id}" }) { i, _ -> SongRow(songs, i) }
            }
        }
    }
}
