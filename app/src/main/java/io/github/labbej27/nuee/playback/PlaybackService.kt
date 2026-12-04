package io.github.labbej27.nuee.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import io.github.labbej27.nuee.NueeApp
import io.github.labbej27.nuee.R
import io.github.labbej27.nuee.data.Song
import io.github.labbej27.nuee.data.toJson
import io.github.labbej27.nuee.data.toSong
import io.github.labbej27.nuee.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var session: MediaLibrarySession? = null
    private lateinit var player: ExoPlayer
    private val app get() = application as NueeApp

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(app.downloads.playbackFactory))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(Scrobbler())
        player.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = updateButtons()
            override fun onRepeatModeChanged(repeatMode: Int) = updateButtons()
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = updateButtons()
        })

        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaLibrarySession.Builder(this, player, Library())
            .setSessionActivity(open)
            .setMediaButtonPreferences(buttons())
            .build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_nuee) },
        )
        scope.launch { app.starred.collect { updateButtons() } }
    }

    // ---------- Boutons aléatoire / répétition (Android Auto, notification) ----------

    private fun buttons(): List<CommandButton> {
        val shuffle = if (::player.isInitialized) player.shuffleModeEnabled else false
        val repeat = if (::player.isInitialized) player.repeatMode else Player.REPEAT_MODE_OFF
        val songId = if (::player.isInitialized) player.currentMediaItem?.mediaId?.let { Media.songId(it) } else null
        val star = songId?.let { id ->
            val on = id in app.starred.value
            CommandButton.Builder(if (on) CommandButton.ICON_STAR_FILLED else CommandButton.ICON_STAR_UNFILLED)
                .setDisplayName(if (on) "Retirer des favoris" else "Ajouter aux favoris")
                .setSessionCommand(CMD_STAR)
                .setSlots(CommandButton.SLOT_OVERFLOW)
                .build()
        }
        return listOfNotNull(
            star,
            CommandButton.Builder(if (shuffle) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF)
                .setDisplayName(if (shuffle) "Aléatoire activé" else "Lecture aléatoire")
                .setSessionCommand(CMD_SHUFFLE)
                .setSlots(CommandButton.SLOT_OVERFLOW)
                .build(),
            CommandButton.Builder(
                when (repeat) {
                    Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                    Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                    else -> CommandButton.ICON_REPEAT_OFF
                },
            )
                .setDisplayName(
                    when (repeat) {
                        Player.REPEAT_MODE_ONE -> "Répéter le titre"
                        Player.REPEAT_MODE_ALL -> "Répéter tout"
                        else -> "Répétition désactivée"
                    },
                )
                .setSessionCommand(CMD_REPEAT)
                .setSlots(CommandButton.SLOT_OVERFLOW)
                .build(),
        )
    }

    private fun updateButtons() {
        session?.setMediaButtonPreferences(buttons())
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0 || p.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        saveQueue()
        session?.run {
            player.release()
            release()
        }
        session = null
        scope.cancel()
        super.onDestroy()
    }

    // ---------- File d'attente mémorisée (reprise après redémarrage, bouton « reprendre ») ----------

    private fun saveQueue() {
        if (!::player.isInitialized || player.mediaItemCount == 0) return
        val arr = JSONArray()
        val n = player.mediaItemCount
        val from = (player.currentMediaItemIndex - 200).coerceAtLeast(0)
        val to = (from + 500).coerceAtMost(n)
        for (i in from until to) Media.songOf(player.getMediaItemAt(i))?.let { arr.put(it.toJson()) }
        if (arr.length() == 0) return
        app.prefs.lastQueue = JSONObject()
            .put("songs", arr)
            .put("index", player.currentMediaItemIndex - from)
            .put("pos", player.currentPosition)
            .toString()
    }

    private fun loadQueue(): MediaSession.MediaItemsWithStartPosition? {
        val o = app.prefs.lastQueue?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return null
        val arr = o.optJSONArray("songs") ?: return null
        val items = (0 until arr.length()).map {
            Media.playable(this, app.api, Media.song(this, arr.getJSONObject(it).toSong()))
        }
        if (items.isEmpty()) return null
        return MediaSession.MediaItemsWithStartPosition(items, o.optInt("index").coerceIn(0, items.lastIndex), o.optLong("pos"))
    }

    /** Signale les écoutes au serveur (compteurs « les plus écoutés » de Music). */
    private inner class Scrobbler : Player.Listener {
        private var lastId: String? = null
        private var lastStart = 0L

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val prev = lastId
            if (prev != null && System.currentTimeMillis() - lastStart > 30_000) {
                scope.launch { app.api.scrobble(prev, true) }
            }
            lastId = mediaItem?.mediaId?.let { Media.songId(it) }
            lastStart = System.currentTimeMillis()
            lastId?.let { id -> scope.launch { app.api.scrobble(id, false) } }
            saveQueue()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) saveQueue()
        }
    }

    // ---------- Bibliothèque (Android Auto, notification, appli) ----------

    private inner class Library : MediaLibrarySession.Callback {
        private val searchResults = HashMap<String, List<MediaItem>>()

        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(CMD_STAR).add(CMD_SHUFFLE).add(CMD_REPEAT).build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .setMediaButtonPreferences(buttons())
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                CMD_STAR.customAction -> player.currentMediaItem?.mediaId?.let { Media.songId(it) }?.let { app.toggleStar(it) }
                CMD_SHUFFLE.customAction -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                CMD_REPEAT.customAction -> player.repeatMode = when (player.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                else -> return com.google.common.util.concurrent.Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            return com.google.common.util.concurrent.Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val extras = Bundle().apply {
                putBoolean("android.media.browse.SEARCH_SUPPORTED", true)
                putInt(androidx.media3.session.MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, Media.GRID)
                putInt(androidx.media3.session.MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, Media.LIST)
            }
            val root = Media.folder(Media.ROOT, "Nuée")
            return com.google.common.util.concurrent.Futures.immediateFuture(
                LibraryResult.ofItem(root, LibraryParams.Builder().setExtras(extras).build()),
            )
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            runCatching { children(parentId, page, pageSize) }
                .fold(
                    { LibraryResult.ofItemList(it, params) },
                    { LibraryResult.ofError(LibraryResult.RESULT_ERROR_IO) },
                )
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            val sid = Media.songId(mediaId)
            val item = if (sid != null) {
                runCatching { Media.song(this@PlaybackService, app.api.song(sid)) }.getOrNull()
            } else {
                Media.folder(mediaId, mediaId.substringAfter(':'))
            }
            if (item != null) LibraryResult.ofItem(item, null) else LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = scope.future {
            val items = runCatching { searchItems(query) }.getOrElse { emptyList() }
            searchResults[query] = items
            session.notifySearchResultChanged(browser, query, items.size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val items = searchResults[query] ?: runCatching { searchItems(query) }.getOrElse { emptyList() }
            LibraryResult.ofItemList(items.page(page, pageSize), params)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = scope.future {
            mediaItems.flatMap { resolveOne(it) }.toMutableList()
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            if (mediaItems.size == 1) {
                val (list, idx) = expand(mediaItems[0])
                MediaSession.MediaItemsWithStartPosition(list, idx, if (list.size > 1 || startPositionMs == 0L) C.TIME_UNSET else startPositionMs)
            } else {
                val list = mediaItems.flatMap { resolveOne(it) }
                MediaSession.MediaItemsWithStartPosition(list, startIndex.coerceAtLeast(0), startPositionMs)
            }
        }

        @Suppress("OVERRIDE_DEPRECATION")
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            loadQueue() ?: run {
                val songs = app.api.randomSongs(50)
                MediaSession.MediaItemsWithStartPosition(songs.map { playableSong(it) }, 0, 0)
            }
        }
    }

    // ---------- Construction de l'arborescence ----------

    private fun <T> List<T>.page(page: Int, pageSize: Int): List<T> {
        if (pageSize <= 0 || pageSize >= size) return if (page == 0) this else emptyList()
        val from = page * pageSize
        return if (from >= size) emptyList() else subList(from, minOf(size, from + pageSize))
    }

    private fun playableSong(s: Song) = Media.playable(this, app.api, Media.song(this, s))

    private suspend fun children(parentId: String, page: Int, pageSize: Int): List<MediaItem> {
        val c = this
        val api = app.api
        return when {
            parentId == Media.ROOT -> listOf(
                Media.folder(Media.HOME, "Accueil", type = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                Media.folder(Media.PLAYLISTS, "Playlists", type = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS, childrenStyle = Media.GRID),
                Media.folder(Media.LIBRARY, "Bibliothèque", type = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                Media.folder(Media.RADIOS, "Radios", type = MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS),
            )
            parentId == Media.HOME -> listOf(
                Media.folder(Media.MIX, "Mix aléatoire", "Toute la bibliothèque au hasard", type = MediaMetadata.MEDIA_TYPE_PLAYLIST, playable = true),
                Media.folder(Media.ALBUMS + "newest", "Ajouts récents", type = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS, childrenStyle = Media.GRID),
                Media.folder(Media.ALBUMS + "frequent", "Les plus écoutés", type = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS, childrenStyle = Media.GRID),
                Media.folder(Media.ALBUMS + "recent", "Écoutés récemment", type = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS, childrenStyle = Media.GRID),
                Media.folder(Media.ALBUMS + "random", "Albums au hasard", type = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS, childrenStyle = Media.GRID),
                Media.folder(Media.STARRED, "Favoris", type = MediaMetadata.MEDIA_TYPE_PLAYLIST, playable = true),
                Media.folder(Media.DOWNLOADS, "Téléchargés", "Disponibles sans réseau", type = MediaMetadata.MEDIA_TYPE_PLAYLIST, playable = true),
            )
            parentId == Media.LIBRARY -> listOf(
                Media.folder(Media.ARTISTS, "Artistes", type = MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
                Media.folder(Media.ALBUMS + "alphabeticalByName", "Albums de A à Z", type = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS, childrenStyle = Media.GRID),
                Media.folder(Media.GENRES, "Genres", type = MediaMetadata.MEDIA_TYPE_FOLDER_GENRES),
            )
            parentId == Media.PLAYLISTS -> api.playlists().map { Media.playlist(c, it) }.page(page, pageSize)
            parentId == Media.RADIOS -> api.radios().map { Media.radio(it) }.page(page, pageSize)
            parentId == Media.ARTISTS -> api.artists().map { Media.artist(c, it) }.page(page, pageSize)
            parentId == Media.GENRES -> api.genres().map {
                Media.folder(Media.GENRE + it.name, it.name, "${it.songCount} titres", type = MediaMetadata.MEDIA_TYPE_GENRE)
            }.page(page, pageSize)
            parentId.startsWith(Media.ALBUMS) -> {
                val type = parentId.removePrefix(Media.ALBUMS)
                val size = if (pageSize in 1..500) pageSize else if (type == "alphabeticalByName") 500 else 60
                api.albumList(type, size, page * size).map { Media.album(c, it) }
            }
            parentId.startsWith(Media.ARTIST) -> api.artist(parentId.removePrefix(Media.ARTIST)).second.map { Media.album(c, it) }
            parentId.startsWith(Media.GENRE) -> {
                val g = parentId.removePrefix(Media.GENRE)
                val shuffle = Media.folder(Media.GENRE_PLAY + g, "Lecture aléatoire", g, type = MediaMetadata.MEDIA_TYPE_PLAYLIST, playable = true)
                    .let { it.buildUpon().setMediaMetadata(it.mediaMetadata.buildUpon().setIsBrowsable(false).build()).build() }
                (listOf(shuffle) + songsOf(parentId).map { Media.song(c, it, parentId) }).page(page, pageSize)
            }
            parentId.startsWith(Media.ALBUM) || parentId.startsWith(Media.PLAYLIST) -> {
                val songs = songsOf(parentId)
                val shuffle = Media.folder(Media.SHUFFLE + parentId, "Lecture aléatoire", "${songs.size} titres", type = MediaMetadata.MEDIA_TYPE_PLAYLIST, playable = true)
                    .let { it.buildUpon().setMediaMetadata(it.mediaMetadata.buildUpon().setIsBrowsable(false).build()).build() }
                (listOf(shuffle) + songs.map { Media.song(c, it, parentId) }).page(page, pageSize)
            }
            else -> songsOf(parentId).map { Media.song(c, it, parentId) }.page(page, pageSize)
        }
    }

    /** Titres d'un conteneur jouable (album, playlist, genre, favoris, téléchargés). */
    private suspend fun songsOf(id: String): List<Song> {
        val api = app.api
        return when {
            id.startsWith(Media.ALBUM) -> api.album(id.removePrefix(Media.ALBUM)).second
            id.startsWith(Media.PLAYLIST) -> api.playlist(id.removePrefix(Media.PLAYLIST)).second
            id.startsWith(Media.GENRE_PLAY) -> api.randomSongs(100, id.removePrefix(Media.GENRE_PLAY))
            id.startsWith(Media.GENRE) -> api.songsByGenre(id.removePrefix(Media.GENRE), 300)
            id.startsWith(Media.ARTIST) -> artistSongs(id.removePrefix(Media.ARTIST)).shuffled()
            id == Media.STARRED -> api.starred()
            id == Media.DOWNLOADS -> app.downloads.completedSongs()
            id == Media.MIX -> api.randomSongs(100)
            else -> emptyList()
        }
    }

    private suspend fun artistSongs(artistId: String): List<Song> {
        val albums = app.api.artist(artistId).second.take(15)
        return kotlinx.coroutines.coroutineScope {
            albums.map { a -> async { runCatching { app.api.album(a.id).second }.getOrElse { emptyList() } } }.awaitAll().flatten()
        }
    }

    /** Un élément choisi seul (Android Auto, recherche vocale…) devient une file complète. */
    private suspend fun expand(item: MediaItem): Pair<List<MediaItem>, Int> {
        val id = item.mediaId
        val query = item.requestMetadata.searchQuery
        if (id.isEmpty() && query != null) return voiceSearch(query) to 0
        if (id.startsWith(Media.SHUFFLE)) {
            val songs = songsOf(id.removePrefix(Media.SHUFFLE)).map { playableSong(it) }
            player.shuffleModeEnabled = true
            return songs to (if (songs.isEmpty()) 0 else songs.indices.random())
        }
        val sid = Media.songId(id)
        if (sid != null && id.contains('|')) {
            val parent = id.substringAfter('|')
            val songs = runCatching { songsOf(parent) }.getOrElse { emptyList() }
            val idx = songs.indexOfFirst { it.id == sid }
            if (idx >= 0) return songs.map { playableSong(it) } to idx
        }
        if (id == Media.MIX || id.startsWith(Media.ALBUM) || id.startsWith(Media.PLAYLIST) ||
            id.startsWith(Media.GENRE_PLAY) || id == Media.STARRED || id == Media.DOWNLOADS || id.startsWith(Media.ARTIST)
        ) {
            return songsOf(id).map { playableSong(it) } to 0
        }
        return resolveOne(item) to 0
    }

    private suspend fun resolveOne(item: MediaItem): List<MediaItem> {
        val id = item.mediaId
        val sid = Media.songId(id)
        return when {
            sid != null && Media.songOf(item) == null -> listOf(playableSong(app.api.song(sid)))
            sid != null -> listOf(Media.playable(this, app.api, item))
            id.startsWith(Media.RADIO) -> {
                val r = if (Media.radioUrl(item) != null) item
                else app.api.radios().firstOrNull { Media.RADIO + it.id == id }?.let { Media.radio(it) } ?: return emptyList()
                listOf(Media.playable(this, app.api, r))
            }
            id.startsWith(Media.SHUFFLE) -> songsOf(id.removePrefix(Media.SHUFFLE)).shuffled().map { playableSong(it) }
            else -> songsOf(id).map { playableSong(it) }
        }
    }

    /** « Ok Google, mets <artiste|album|titre> sur Nuée ». */
    private suspend fun voiceSearch(query: String): List<MediaItem> {
        val q = query.trim()
        if (q.isEmpty()) return app.api.randomSongs(100).map { playableSong(it) }
        val r = app.api.search(q, artists = 3, albums = 3, songs = 30)
        val norm = q.lowercase()
        val artist = r.artists.firstOrNull { it.name.lowercase() == norm } ?: r.artists.firstOrNull()?.takeIf { r.songs.isEmpty() }
        if (artist != null) return artistSongs(artist.id).shuffled().map { playableSong(it) }
        val album = r.albums.firstOrNull { it.name.lowercase() == norm }
        if (album != null) return app.api.album(album.id).second.map { playableSong(it) }
        if (r.songs.isNotEmpty()) return r.songs.map { playableSong(it) }
        r.albums.firstOrNull()?.let { return app.api.album(it.id).second.map { s -> playableSong(s) } }
        return app.api.randomSongs(100).map { playableSong(it) }
    }

    private suspend fun searchItems(query: String): List<MediaItem> {
        val r = app.api.search(query, artists = 5, albums = 10, songs = 30)
        return r.artists.map { Media.artist(this, it) } +
            r.albums.map { Media.album(this, it) } +
            r.songs.map { Media.song(this, it) }
    }

    companion object {
        val CMD_STAR = SessionCommand("nuee.STAR", Bundle.EMPTY)
        val CMD_SHUFFLE = SessionCommand("nuee.SHUFFLE", Bundle.EMPTY)
        val CMD_REPEAT = SessionCommand("nuee.REPEAT", Bundle.EMPTY)
    }
}
