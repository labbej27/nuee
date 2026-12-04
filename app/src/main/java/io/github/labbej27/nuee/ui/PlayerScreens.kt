package io.github.labbej27.nuee.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import io.github.labbej27.nuee.data.SearchResult
import io.github.labbej27.nuee.data.formatDuration
import io.github.labbej27.nuee.playback.Media
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Recherche

@Composable
fun SearchScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    var query by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<SearchResult?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { result = null; return@LaunchedEffect }
        delay(350)
        busy = true
        runCatching { app.api.search(q) }
            .onSuccess { result = it; error = null }
            .onFailure { error = it.message }
        busy = false
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        OutlinedTextField(
            query, { query = it },
            Modifier.fillMaxWidth().padding(16.dp),
            placeholder = { Text("Artistes, albums, titres") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Clear, "Effacer") }
            },
            singleLine = true,
            shape = CircleShape,
        )
        val r = result
        when {
            error != null -> EmptyBox("Erreur : $error")
            r == null -> EmptyBox("Tape au moins deux lettres")
            r.isEmpty -> EmptyBox("Aucun résultat pour « ${query.trim()} »")
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                if (r.artists.isNotEmpty()) {
                    item { SectionTitle("Artistes") }
                    items(r.artists, key = { "a" + it.id }) { a ->
                        ListRow(a.name, null, leading = { Cover(a.coverArt, size = 48.dp, shape = CircleShape, icon = Icons.Default.Person) },
                            onClick = { nav.openArtist(a.id) })
                    }
                }
                if (r.albums.isNotEmpty()) {
                    item { SectionTitle("Albums") }
                    items(r.albums, key = { "b" + it.id }) { al ->
                        ListRow(al.name, listOfNotNull(al.artist, al.year.takeIf { it > 0 }?.toString()).joinToString(" · "),
                            leading = { Cover(al.cover, size = 48.dp, icon = Icons.Default.Album) },
                            onClick = { nav.openAlbum(al.id) })
                    }
                }
                if (r.songs.isNotEmpty()) {
                    item { SectionTitle("Titres") }
                    itemsIndexed(r.songs, key = { i, s -> "s$i-${s.id}" }) { i, _ -> SongRow(r.songs, i) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Hors ligne

@Composable
fun DownloadsScreen() {
    val app = LocalApp.current
    val states by app.downloads.states.collectAsState()
    val done = remember(states) { app.downloads.completedSongs() }
    val active = states.values.filter { it.active }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(
            "Hors ligne", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
        )
        if (active.isNotEmpty()) {
            val pct = active.map { it.percent.coerceAtLeast(0f) }.average().toFloat()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("${active.size} titre${if (active.size > 1) "s" else ""} en cours de téléchargement", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
                if (app.prefs.wifiOnlyDownloads) Text(
                    "En attente d'un réseau Wi-Fi si tu es en données mobiles (réglable dans Réglages)",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (done.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.DownloadForOffline, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Rien sur le téléphone pour l'instant.\nTouche ⬇ sur un album ou une playlist pour l'écouter sans réseau, en voiture par exemple.",
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                item { PlayButtons(done, Modifier.padding(16.dp)) }
                itemsIndexed(done, key = { i, s -> "$i-${s.id}" }) { i, _ -> SongRow(done, i) }
            }
        }
    }
}

// ---------------------------------------------------------------- Lecture en cours

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen() {
    val player = LocalPlayer.current
    val app = LocalApp.current
    val nav = LocalNav.current
    val ui by player.state.collectAsState()
    val starred by app.starred.collectAsState()
    var showQueue by remember { mutableStateOf(false) }
    val item = ui.current
    if (item == null) {
        LaunchedEffect(Unit) { nav.popBackStack() }
        return
    }
    val song = Media.songOf(item)
    val isRadio = item.mediaId.startsWith(Media.RADIO)
    val meta = item.mediaMetadata
    var dragging by remember { mutableStateOf<Float?>(null) }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.background)),
        ),
    ) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.KeyboardArrowDown, "Fermer") }
                Text(
                    if (isRadio) "Radio" else meta.albumTitle?.toString() ?: "",
                    Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = { showQueue = true }) { Icon(Icons.AutoMirrored.Filled.QueueMusic, "File d'attente") }
            }
            Spacer(Modifier.weight(0.5f))
            Cover(
                song?.cover, Modifier.fillMaxWidth().aspectRatio(1f), shape = MaterialTheme.shapes.large,
                icon = if (isRadio) Icons.Default.Radio else Icons.Default.Album,
            )
            Spacer(Modifier.weight(0.5f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(meta.title?.toString() ?: "", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        meta.artist?.toString() ?: "", style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = if (song?.artistId != null) Modifier.padding(vertical = 2.dp) else Modifier,
                    )
                }
                if (song != null) {
                    val isStar = song.id in starred
                    IconButton(onClick = { app.toggleStar(song.id) }) {
                        Icon(if (isStar) Icons.Default.Star else Icons.Default.StarBorder, if (isStar) "Retirer des favoris" else "Favori",
                            tint = if (isStar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(12.dp))
            if (!isRadio && ui.duration > 0) {
                Slider(
                    value = dragging ?: (ui.position.toFloat() / ui.duration).coerceIn(0f, 1f),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = { dragging?.let { player.seekTo((it * ui.duration).toLong()) }; dragging = null },
                )
                Row(Modifier.fillMaxWidth()) {
                    val pos = dragging?.let { (it * ui.duration).toLong() } ?: ui.position
                    Text(formatDuration((pos / 1000).toInt()), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.weight(1f))
                    Text(formatDuration((ui.duration / 1000).toInt()), style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Spacer(Modifier.height(48.dp))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { player.toggleShuffle() }) {
                    Icon(Icons.Default.Shuffle, "Aléatoire", tint = if (ui.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { player.previous() }, Modifier.size(56.dp)) { Icon(Icons.Default.SkipPrevious, "Précédent", Modifier.size(36.dp)) }
                FilledIconButton(onClick = { player.toggle() }, Modifier.size(76.dp), colors = IconButtonDefaults.filledIconButtonColors()) {
                    if (ui.buffering && !ui.isPlaying) CircularProgressIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 3.dp)
                    else Icon(if (ui.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (ui.isPlaying) "Pause" else "Lecture", Modifier.size(40.dp))
                }
                IconButton(onClick = { player.next() }, Modifier.size(56.dp)) { Icon(Icons.Default.SkipNext, "Suivant", Modifier.size(36.dp)) }
                IconButton(onClick = { player.cycleRepeat() }) {
                    Icon(
                        if (ui.repeat == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, "Répéter",
                        tint = if (ui.repeat != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.weight(0.4f))
        }
    }

    if (showQueue) {
        ModalBottomSheet(onDismissRequest = { showQueue = false }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("File d'attente · ${ui.queue.size}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    // garde le titre en cours, retire le reste
                    val n = ui.queue.size
                    for (i in n - 1 downTo 0) if (i != ui.index) player.removeAt(i)
                }) { Text("Vider") }
            }
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = ui.index.coerceAtLeast(0))
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().height(480.dp)) {
                itemsIndexed(ui.queue, key = { i, it -> "$i-${it.mediaId}" }) { i, q ->
                    val current = i == ui.index
                    ListRow(
                        q.mediaMetadata.title?.toString() ?: "",
                        q.mediaMetadata.artist?.toString(),
                        leading = {
                            Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                                if (current) Icon(Icons.Default.PlayArrow, null, tint = MaterialTheme.colorScheme.primary)
                                else Text("${i + 1}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        trailing = {
                            if (!current) IconButton(onClick = { player.removeAt(i) }) { Icon(Icons.Default.Close, "Retirer") }
                        },
                        onClick = { player.skipTo(i) },
                    )
                }
            }
        }
    }
}
