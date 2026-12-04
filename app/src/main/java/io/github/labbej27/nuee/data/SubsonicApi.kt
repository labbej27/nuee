package io.github.labbej27.nuee.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class SubsonicException(message: String) : Exception(message)

/**
 * Client de l'API Subsonic, telle que la sert l'appli Music de Nextcloud.
 * Authentification : nom d'utilisateur + clé API (envoyée encodée « enc: », jamais en clair).
 */
class SubsonicApi(private val prefs: Prefs, val http: OkHttpClient) {

    private val cache = object : LinkedHashMap<String, Pair<Long, JSONObject>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, JSONObject>>?) = size > 120
    }

    fun url(
        method: String,
        params: List<Pair<String, String?>> = emptyList(),
        server: String = prefs.server,
        user: String = prefs.user,
        key: String = prefs.apiKey,
    ): String {
        val b = server.trimEnd('/').toHttpUrl().newBuilder()
            .addPathSegment("rest").addPathSegment(method)
            .addQueryParameter("u", user)
            .addQueryParameter("p", "enc:" + key.toByteArray().joinToString("") { "%02x".format(it) })
            .addQueryParameter("v", "1.16.1")
            .addQueryParameter("c", "Nuee")
            .addQueryParameter("f", "json")
        for ((k, v) in params) if (v != null) b.addQueryParameter(k, v)
        return b.build().toString()
    }

    private suspend fun get(url: String, ttlMs: Long): JSONObject = withContext(Dispatchers.IO) {
        if (ttlMs > 0) {
            val hit = synchronized(cache) { cache[url] }
            if (hit != null && System.currentTimeMillis() - hit.first < ttlMs) return@withContext hit.second
        }
        val body = http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw SubsonicException("Erreur HTTP ${r.code}")
            r.body.string()
        }
        val root = runCatching { JSONObject(body).getJSONObject("subsonic-response") }
            .getOrElse { throw SubsonicException("Réponse inattendue : est-ce bien l'API Subsonic de Music ?") }
        if (root.optString("status") != "ok") {
            throw SubsonicException(root.optJSONObject("error")?.optString("message") ?: "Erreur du serveur")
        }
        if (ttlMs > 0) synchronized(cache) { cache[url] = System.currentTimeMillis() to root }
        root
    }

    private suspend fun call(method: String, vararg params: Pair<String, String?>, ttlMs: Long = TTL) =
        get(url(method, params.toList()), ttlMs)

    fun clearCache() = synchronized(cache) { cache.clear() }

    suspend fun ping(server: String, user: String, key: String) {
        get(url("ping", server = server, user = user, key = key), 0)
    }

    suspend fun artists(): List<Artist> =
        call("getArtists").optJSONObject("artists")?.list("index")
            ?.flatMap { it.list("artist") }?.map { it.toArtist() } ?: emptyList()

    suspend fun artist(id: String): Pair<Artist, List<Album>> {
        val a = call("getArtist", "id" to id).getJSONObject("artist")
        return a.toArtist() to a.list("album").map { it.toAlbum() }.sortedBy { it.year }
    }

    suspend fun album(id: String): Pair<Album, List<Song>> {
        val a = call("getAlbum", "id" to id).getJSONObject("album")
        return a.toAlbum() to a.list("song").map { it.toSong() }
    }

    /** type : newest, recent, frequent, random, alphabeticalByName, starred… */
    suspend fun albumList(type: String, size: Int = 50, offset: Int = 0): List<Album> =
        call(
            "getAlbumList2", "type" to type, "size" to "$size", "offset" to "$offset",
            ttlMs = if (type == "random") 0 else TTL,
        ).optJSONObject("albumList2")?.list("album")?.map { it.toAlbum() } ?: emptyList()

    suspend fun allAlbums(): List<Album> {
        val out = ArrayList<Album>()
        while (true) {
            val page = albumList("alphabeticalByName", 500, out.size)
            out += page
            if (page.size < 500) break
        }
        return out
    }

    suspend fun playlists(): List<Playlist> =
        call("getPlaylists").optJSONObject("playlists")?.list("playlist")?.map {
            Playlist(it.optString("id"), it.optString("name"), it.optInt("songCount"), it.optInt("duration"), it.str("coverArt"))
        } ?: emptyList()

    suspend fun playlist(id: String): Pair<Playlist, List<Song>> {
        val p = call("getPlaylist", "id" to id).getJSONObject("playlist")
        return Playlist(p.optString("id"), p.optString("name"), p.optInt("songCount"), p.optInt("duration"), p.str("coverArt")) to
            p.list("entry").map { it.toSong() }
    }

    suspend fun genres(): List<Genre> =
        call("getGenres").optJSONObject("genres")?.list("genre")
            ?.map { Genre(it.optString("value"), it.optInt("songCount"), it.optInt("albumCount")) }
            ?.filter { it.songCount > 0 }
            ?.sortedByDescending { it.songCount } ?: emptyList()

    suspend fun songsByGenre(genre: String, count: Int = 500, offset: Int = 0): List<Song> =
        call("getSongsByGenre", "genre" to genre, "count" to "$count", "offset" to "$offset")
            .optJSONObject("songsByGenre")?.list("song")?.map { it.toSong() } ?: emptyList()

    suspend fun randomSongs(size: Int = 100, genre: String? = null): List<Song> =
        call("getRandomSongs", "size" to "$size", "genre" to genre, ttlMs = 0)
            .optJSONObject("randomSongs")?.list("song")?.map { it.toSong() } ?: emptyList()

    suspend fun search(query: String, artists: Int = 10, albums: Int = 20, songs: Int = 50): SearchResult {
        val r = call(
            "search3", "query" to query, "artistCount" to "$artists",
            "albumCount" to "$albums", "songCount" to "$songs",
        ).optJSONObject("searchResult3") ?: return SearchResult(emptyList(), emptyList(), emptyList())
        return SearchResult(
            r.list("artist").map { it.toArtist() },
            r.list("album").map { it.toAlbum() },
            r.list("song").map { it.toSong() },
        )
    }

    suspend fun radios(): List<Radio> =
        call("getInternetRadioStations").optJSONObject("internetRadioStations")
            ?.list("internetRadioStation")
            ?.map { Radio(it.optString("id"), it.optString("name"), it.optString("streamUrl")) } ?: emptyList()

    suspend fun song(id: String): Song = call("getSong", "id" to id).getJSONObject("song").toSong()

    suspend fun starred(): List<Song> =
        call("getStarred2", ttlMs = 0).optJSONObject("starred2")?.list("song")?.map { it.toSong() } ?: emptyList()

    suspend fun setStarred(id: String, starred: Boolean) {
        call(if (starred) "star" else "unstar", "id" to id, ttlMs = 0)
    }

    suspend fun scrobble(id: String, submission: Boolean) {
        runCatching { call("scrobble", "id" to id, "submission" to "$submission", ttlMs = 0) }
    }

    fun streamUrl(id: String) = url("stream", listOf("id" to id))

    fun coverUrl(id: String, size: Int?) = url("getCoverArt", listOf("id" to id, "size" to size?.toString()))

    companion object {
        const val TTL = 5 * 60_000L
    }
}
