package io.github.labbej27.nuee.data

import org.json.JSONArray
import org.json.JSONObject

data class Artist(val id: String, val name: String, val albumCount: Int, val coverArt: String?)

data class Album(
    val id: String,
    val name: String,
    val artist: String,
    val artistId: String?,
    val year: Int,
    val songCount: Int,
    val duration: Int,
    val coverArt: String?,
    val genre: String?,
) {
    val cover: String get() = coverArt ?: id
}

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val album: String,
    val albumId: String?,
    val track: Int,
    val disc: Int,
    val duration: Int,
    val coverArt: String?,
    val year: Int,
    val genre: String?,
) {
    val cover: String? get() = coverArt ?: albumId
}

data class Playlist(val id: String, val name: String, val songCount: Int, val duration: Int, val coverArt: String?)

data class Genre(val name: String, val songCount: Int, val albumCount: Int)

data class Radio(val id: String, val name: String, val streamUrl: String)

data class SearchResult(val artists: List<Artist>, val albums: List<Album>, val songs: List<Song>) {
    val isEmpty get() = artists.isEmpty() && albums.isEmpty() && songs.isEmpty()
}

/** Subsonic renvoie parfois un objet seul au lieu d'une liste : on accepte les deux. */
internal fun JSONObject.list(key: String): List<JSONObject> = when (val v = opt(key)) {
    is JSONArray -> (0 until v.length()).mapNotNull { v.optJSONObject(it) }
    is JSONObject -> listOf(v)
    else -> emptyList()
}

internal fun JSONObject.str(key: String): String? =
    if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotEmpty() } else null

fun JSONObject.toArtist() = Artist(optString("id"), optString("name"), optInt("albumCount"), str("coverArt"))

fun JSONObject.toAlbum() = Album(
    id = optString("id"),
    name = str("name") ?: str("title") ?: "",
    artist = str("artist") ?: "",
    artistId = str("artistId"),
    year = optInt("year"),
    songCount = optInt("songCount"),
    duration = optInt("duration"),
    coverArt = str("coverArt"),
    genre = str("genre"),
)

fun JSONObject.toSong() = Song(
    id = optString("id"),
    title = str("title") ?: "",
    artist = str("artist") ?: "",
    artistId = str("artistId"),
    album = str("album") ?: "",
    albumId = str("albumId"),
    track = optInt("track"),
    disc = optInt("discNumber"),
    duration = optInt("duration"),
    coverArt = str("coverArt"),
    year = optInt("year"),
    genre = str("genre"),
)

fun Song.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("title", title); put("artist", artist); put("artistId", artistId)
    put("album", album); put("albumId", albumId); put("track", track); put("discNumber", disc)
    put("duration", duration); put("coverArt", coverArt); put("year", year); put("genre", genre)
}

fun formatDuration(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatLongDuration(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return if (h > 0) "$h h ${"%02d".format(m)}" else "$m min"
}
