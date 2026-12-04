package io.github.labbej27.nuee.playback

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import io.github.labbej27.nuee.NueeApp
import okhttp3.Request
import java.io.File
import java.io.FileNotFoundException

/**
 * Sert les pochettes sous forme d'adresses content:// : Android Auto et la notification
 * ne savent pas s'authentifier auprès du serveur, et la clé API ne sort jamais de l'appli.
 * Les images sont gardées dans le cache de l'appli.
 */
class ArtworkProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val ctx = context ?: throw FileNotFoundException()
        val id = uri.pathSegments.getOrNull(1) ?: throw FileNotFoundException("$uri")
        val app = ctx.applicationContext as NueeApp
        val dir = File(ctx.cacheDir, "art").apply { mkdirs() }
        val safe = id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(dir, "$safe.img")
        if (!file.exists() || file.length() == 0L) {
            try {
                val req = Request.Builder().url(app.api.coverUrl(id, 600)).build()
                app.http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) throw FileNotFoundException("HTTP ${r.code}")
                    val tmp = File(dir, "$safe.${Thread.currentThread().id}.tmp")
                    tmp.outputStream().use { r.body.byteStream().copyTo(it) }
                    if (!tmp.renameTo(file)) tmp.delete()
                }
            } catch (e: FileNotFoundException) {
                throw e
            } catch (e: Exception) {
                throw FileNotFoundException(e.message)
            }
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/*"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
