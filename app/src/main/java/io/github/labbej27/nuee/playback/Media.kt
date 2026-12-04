package io.github.labbej27.nuee.playback

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaConstants
import io.github.labbej27.nuee.data.Album
import io.github.labbej27.nuee.data.Artist
import io.github.labbej27.nuee.data.Downloads
import io.github.labbej27.nuee.data.Playlist
import io.github.labbej27.nuee.data.Radio
import io.github.labbej27.nuee.data.Song
import io.github.labbej27.nuee.data.SubsonicApi
import io.github.labbej27.nuee.data.toJson
import io.github.labbej27.nuee.data.toSong
import org.json.JSONObject

/** Conversion des objets Subsonic en MediaItem Media3 (appli, notification et Android Auto). */
object Media {
    const val ROOT = "root"
    const val HOME = "home"
    const val PLAYLISTS = "playlists"
    const val LIBRARY = "library"
    const val RADIOS = "radios"
    const val MIX = "mix"
    const val ARTISTS = "artists"
    const val GENRES = "genres"
    const val STARRED = "starred"
    const val DOWNLOADS = "downloads"
    const val ALBUMS = "albums:"       // albums:<type Subsonic>
    const val ARTIST = "artist:"
    const val ALBUM = "album:"
    const val PLAYLIST = "playlist:"
    const val GENRE = "genre:"
    const val GENRE_PLAY = "genreplay:"
    const val SHUFFLE = "shuffle:"     // shuffle:<album:…|playlist:…>
    const val RADIO = "radio:"
    const val SONG = "song:"

    private const val KEY_SONG = "nuee.song"
    private const val KEY_URL = "nuee.url"

    fun artUri(context: Context, coverId: String?): Uri? =
        coverId?.let { Uri.parse("content://${context.packageName}.art/cover/${Uri.encode(it)}") }

    private fun style(browsable: Int? = null, playable: Int? = null, group: String? = null) = Bundle().apply {
        browsable?.let { putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, it) }
        playable?.let { putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, it) }
        group?.let { putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, it) }
    }

    val GRID = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
    val LIST = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM

    fun folder(
        id: String,
        title: String,
        subtitle: String? = null,
        art: Uri? = null,
        type: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
        playable: Boolean = false,
        childrenStyle: Int? = LIST,
        group: String? = null,
    ): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setArtist(subtitle)
                .setArtworkUri(art)
                .setIsBrowsable(type != MediaMetadata.MEDIA_TYPE_RADIO_STATION && id != MIX)
                .setIsPlayable(playable)
                .setMediaType(type)
                .setExtras(style(childrenStyle, LIST, group))
                .build(),
        ).build()

    fun artist(c: Context, a: Artist) = folder(
        ARTIST + a.id, a.name, if (a.albumCount > 1) "${a.albumCount} albums" else null,
        artUri(c, a.coverArt), MediaMetadata.MEDIA_TYPE_ARTIST, childrenStyle = GRID,
    )

    fun album(c: Context, a: Album) = folder(
        ALBUM + a.id, a.name, listOfNotNull(a.artist.ifBlank { null }, a.year.takeIf { it > 0 }?.toString()).joinToString(" · "),
        artUri(c, a.cover), MediaMetadata.MEDIA_TYPE_ALBUM, playable = true,
    )

    fun playlist(c: Context, p: Playlist) = folder(
        PLAYLIST + p.id, p.name, "${p.songCount} titres", artUri(c, p.coverArt),
        MediaMetadata.MEDIA_TYPE_PLAYLIST, playable = true,
    )

    fun radio(r: Radio): MediaItem = MediaItem.Builder()
        .setMediaId(RADIO + r.id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(r.name)
                .setStation(r.name)
                .setArtist("Radio")
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                .setExtras(Bundle().apply { putString(KEY_URL, r.streamUrl) })
                .build(),
        ).build()

    /** [parent] : contexte de lecture (album, playlist…) pour qu'Android Auto lise toute la liste. */
    fun song(c: Context, s: Song, parent: String? = null): MediaItem = MediaItem.Builder()
        .setMediaId(if (parent != null) "$SONG${s.id}|$parent" else SONG + s.id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(s.title)
                .setArtist(s.artist)
                .setAlbumTitle(s.album)
                .setArtworkUri(artUri(c, s.cover))
                .setTrackNumber(s.track.takeIf { it > 0 })
                .setDiscNumber(s.disc.takeIf { it > 0 })
                .setReleaseYear(s.year.takeIf { it > 0 })
                .setGenre(s.genre)
                .setDurationMs(s.duration * 1000L)
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .setExtras(Bundle().apply { putString(KEY_SONG, s.toJson().toString()) })
                .build(),
        ).build()

    fun songOf(item: MediaItem): Song? =
        item.mediaMetadata.extras?.getString(KEY_SONG)?.let { runCatching { JSONObject(it).toSong() }.getOrNull() }

    fun songId(mediaId: String): String? =
        if (mediaId.startsWith(SONG)) mediaId.removePrefix(SONG).substringBefore('|') else null

    fun radioUrl(item: MediaItem): String? = item.mediaMetadata.extras?.getString(KEY_URL)

    /** Ajoute l'adresse de lecture et la clé de cache hors ligne. */
    fun playable(c: Context, api: SubsonicApi, item: MediaItem): MediaItem {
        val id = item.mediaId
        val sid = songId(id)
        return when {
            sid != null -> {
                val meta = songOf(item)?.let { song(c, it).mediaMetadata } ?: item.mediaMetadata
                item.buildUpon()
                    .setMediaId(SONG + sid)
                    .setMediaMetadata(meta)
                    .setUri(api.streamUrl(sid))
                    .setCustomCacheKey(Downloads.cacheKey(sid))
                    .build()
            }
            id.startsWith(RADIO) -> item.buildUpon().setUri(radioUrl(item)).build()
            else -> item
        }
    }
}
