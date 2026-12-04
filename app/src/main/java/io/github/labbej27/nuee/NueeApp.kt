package io.github.labbej27.nuee

import android.app.Application
import io.github.labbej27.nuee.data.Downloads
import io.github.labbej27.nuee.data.Prefs
import io.github.labbej27.nuee.data.SubsonicApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class NueeApp : Application() {
    lateinit var prefs: Prefs
    lateinit var http: OkHttpClient
    lateinit var api: SubsonicApi
    lateinit var downloads: Downloads

    /** Identifiants des titres mis en favoris (étoile Subsonic). */
    val starred = MutableStateFlow<Set<String>>(emptySet())

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        http = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
        api = SubsonicApi(prefs, http)
        downloads = Downloads(this, api, http, prefs)
        refreshStarred()
    }

    fun refreshStarred() {
        if (!prefs.isConfigured) return
        scope.launch { runCatching { starred.value = api.starred().map { it.id }.toSet() } }
    }

    fun toggleStar(songId: String) {
        val on = songId !in starred.value
        starred.value = if (on) starred.value + songId else starred.value - songId
        scope.launch {
            runCatching { api.setStarred(songId, on) }
                .onFailure { starred.value = if (on) starred.value - songId else starred.value + songId }
        }
    }
}
