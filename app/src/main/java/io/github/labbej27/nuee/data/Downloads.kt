package io.github.labbej27.nuee.data

import android.content.Context
import android.net.Uri
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import io.github.labbej27.nuee.playback.NueeDownloadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

data class DlInfo(val state: Int, val percent: Float, val song: Song?) {
    val done get() = state == Download.STATE_COMPLETED
    val active get() = state == Download.STATE_QUEUED || state == Download.STATE_DOWNLOADING || state == Download.STATE_RESTARTING
}

/**
 * Téléchargements hors ligne : les fichiers vont dans un cache Media3 qui n'est jamais vidé
 * automatiquement. La lecture passe toujours par ce cache, donc un titre téléchargé
 * se lit sans réseau (clé de cache = « song-<id> »).
 */
class Downloads(private val context: Context, private val api: SubsonicApi, http: OkHttpClient, prefs: Prefs) {
    private val db = StandaloneDatabaseProvider(context)
    val cache = SimpleCache(File(context.getExternalFilesDir(null) ?: context.filesDir, "offline"), NoOpCacheEvictor(), db)
    private val httpFactory = OkHttpDataSource.Factory(http)

    val manager = DownloadManager(context, db, cache, httpFactory, Executors.newFixedThreadPool(2)).apply {
        maxParallelDownloads = 2
        requirements = requirementsFor(prefs.wifiOnlyDownloads)
    }

    /** Lecture : d'abord le cache hors ligne, sinon le réseau (sans écrire dans le cache). */
    val playbackFactory: DataSource.Factory = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context, httpFactory))
        .setCacheWriteDataSinkFactory(null)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private val _states = MutableStateFlow<Map<String, DlInfo>>(emptyMap())
    val states: StateFlow<Map<String, DlInfo>> = _states

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    init {
        manager.addListener(object : DownloadManager.Listener {
            override fun onInitialized(downloadManager: DownloadManager) = refresh()
            override fun onDownloadChanged(downloadManager: DownloadManager, download: Download, finalException: Exception?) = refresh()
            override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) = refresh()
        })
        scope.launch {
            while (true) {
                delay(1000)
                if (manager.currentDownloads.isNotEmpty()) refresh()
            }
        }
    }

    fun refresh() {
        val map = HashMap<String, DlInfo>()
        manager.downloadIndex.getDownloads().use { c ->
            while (c.moveToNext()) {
                val d = c.download
                val song = runCatching { JSONObject(String(d.request.data)).toSong() }.getOrNull()
                map[d.request.id.removePrefix("song-")] = DlInfo(d.state, d.percentDownloaded, song)
            }
        }
        for (d in manager.currentDownloads) {
            val id = d.request.id.removePrefix("song-")
            map[id] = (map[id] ?: DlInfo(d.state, 0f, null)).copy(state = d.state, percent = d.percentDownloaded)
        }
        _states.value = map
    }

    fun add(songs: List<Song>) {
        for (s in songs) {
            if (_states.value[s.id]?.done == true) continue
            val req = DownloadRequest.Builder("song-${s.id}", Uri.parse(api.streamUrl(s.id)))
                .setCustomCacheKey(cacheKey(s.id))
                .setData(s.toJson().toString().toByteArray())
                .build()
            DownloadService.sendAddDownload(context, NueeDownloadService::class.java, req, false)
        }
    }

    fun remove(songIds: List<String>) {
        for (id in songIds) DownloadService.sendRemoveDownload(context, NueeDownloadService::class.java, "song-$id", false)
    }

    fun removeAll() = DownloadService.sendRemoveAllDownloads(context, NueeDownloadService::class.java, false)

    fun setWifiOnly(wifiOnly: Boolean) {
        DownloadService.sendSetRequirements(context, NueeDownloadService::class.java, requirementsFor(wifiOnly), false)
    }

    fun completedSongs(): List<Song> = _states.value.values.filter { it.done }.mapNotNull { it.song }
        .sortedWith(compareBy({ it.album.lowercase() }, { it.disc }, { it.track }, { it.title.lowercase() }))

    fun usedBytes(): Long = cache.cacheSpace

    companion object {
        fun cacheKey(songId: String) = "song-$songId"
        private fun requirementsFor(wifiOnly: Boolean) =
            Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
    }
}
