package io.github.labbej27.nuee

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.labbej27.nuee.playback.PlaybackService
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Parcourt la bibliothèque avec l'API MediaBrowser du système, comme Android Auto,
 * puis lance un titre « depuis la voiture ». Nécessite un compte configuré dans l'appli.
 */
@RunWith(AndroidJUnit4::class)
class AutoBrowseTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val thread = HandlerThread("browser").apply { start() }
    private val handler = Handler(thread.looper)
    private lateinit var browser: MediaBrowser

    private fun connect() {
        val latch = CountDownLatch(1)
        handler.post {
            browser = MediaBrowser(ctx, ComponentName(ctx, PlaybackService::class.java), object : MediaBrowser.ConnectionCallback() {
                override fun onConnected() = latch.countDown()
                override fun onConnectionFailed() = latch.countDown()
            }, Bundle())
            browser.connect()
        }
        latch.await(15, TimeUnit.SECONDS)
        assertTrue("connexion au MediaBrowserService", browser.isConnected)
    }

    private fun children(id: String): List<MediaBrowser.MediaItem> {
        var out: List<MediaBrowser.MediaItem> = emptyList()
        val latch = CountDownLatch(1)
        handler.post {
            browser.subscribe(id, object : MediaBrowser.SubscriptionCallback() {
                override fun onChildrenLoaded(parentId: String, items: MutableList<MediaBrowser.MediaItem>) {
                    out = items; browser.unsubscribe(id); latch.countDown()
                }
                override fun onError(parentId: String) { latch.countDown() }
            })
        }
        latch.await(30, TimeUnit.SECONDS)
        Log.i("AutoTest", "« $id » → ${out.size} : " + out.take(6).joinToString { "${it.description.title} [${it.mediaId}]" })
        return out
    }

    @Test
    fun browseAndPlay() {
        connect()
        Log.i("AutoTest", "racine = ${browser.root}, extras = ${browser.extras?.keySet()}")
        val root = children(browser.root)
        assertTrue("4 onglets", root.size == 4)
        val home = children("home")
        assertTrue(home.isNotEmpty())
        val albums = children("albums:newest")
        assertTrue("albums récents", albums.isNotEmpty())
        assertTrue("un album s'ouvre au lieu de se lancer", albums.all { it.isBrowsable && !it.isPlayable })
        val albumItems = children(albums.first().mediaId!!)
        assertTrue("« Lecture aléatoire » en tête", albumItems.first().mediaId!!.startsWith("shuffle:"))
        val songs = albumItems.filter { it.mediaId!!.startsWith("song:") }
        assertTrue("titres de l'album", songs.isNotEmpty() && songs.all { it.isPlayable })
        val pl = children("playlists"); assertTrue(pl.isNotEmpty())
        children(pl.first().mediaId!!)
        val artists = children("artists"); assertTrue(artists.size > 100)
        children(artists[artists.size / 2].mediaId!!)
        val genres = children("genres"); assertTrue(genres.isNotEmpty())
        children(genres.first().mediaId!!)
        val radios = children("radios"); assertTrue(radios.isNotEmpty())

        // « Toucher » le 3e titre de l'album, comme dans la voiture : toute la liste doit être chargée.
        val target = songs[minOf(2, songs.lastIndex)]
        val controller = MediaController(ctx, browser.sessionToken)
        val playing = CountDownLatch(1)
        handler.post {
            controller.registerCallback(object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    if (state?.state == PlaybackState.STATE_PLAYING) playing.countDown()
                }
            }, handler)
            controller.transportControls.playFromMediaId(target.mediaId, null)
        }
        assertTrue("lecture démarrée", playing.await(30, TimeUnit.SECONDS))
        Thread.sleep(1500)
        val title = controller.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        val queue = controller.queue?.size ?: 0
        Log.i("AutoTest", "joue : $title (attendu ${target.description.title}), file = $queue titres")
        assertTrue("bon titre", title == target.description.title.toString())
        assertTrue("file = album entier", queue == songs.size)

        // Recherche vocale : « mets Linkin Park »
        val voice = CountDownLatch(1)
        handler.post {
            controller.registerCallback(object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    val a = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: return
                    Log.i("AutoTest", "voix → ${metadata.getString(MediaMetadata.METADATA_KEY_TITLE)} / $a")
                    if (a.contains("Linkin", true)) voice.countDown()
                }
            }, handler)
            controller.transportControls.playFromSearch("Linkin Park", null)
        }
        assertTrue("recherche vocale", voice.await(30, TimeUnit.SECONDS))
        controller.transportControls.pause()
        browser.disconnect()
    }
}
