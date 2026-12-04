package io.github.labbej27.nuee.data

import android.content.Context
import androidx.core.content.edit

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("nuee", Context.MODE_PRIVATE)

    /** Adresse de l'API Subsonic, par ex. https://cloud.exemple.fr/index.php/apps/music/subsonic */
    var server: String
        get() = sp.getString("server", "") ?: ""
        set(v) = sp.edit { putString("server", v) }

    var user: String
        get() = sp.getString("user", "") ?: ""
        set(v) = sp.edit { putString("user", v) }

    /** Clé API générée dans l'appli Music de Nextcloud (Paramètres → clé API). */
    var apiKey: String
        get() = sp.getString("apiKey", "") ?: ""
        set(v) = sp.edit { putString("apiKey", v) }

    var wifiOnlyDownloads: Boolean
        get() = sp.getBoolean("wifiOnly", true)
        set(v) = sp.edit { putBoolean("wifiOnly", v) }

    var lastQueue: String?
        get() = sp.getString("lastQueue", null)
        set(v) = sp.edit { putString("lastQueue", v) }

    val isConfigured get() = server.isNotBlank() && user.isNotBlank() && apiKey.isNotBlank()

    fun logout() = sp.edit { remove("apiKey"); remove("lastQueue") }

    companion object {
        /** Accepte l'adresse de Nextcloud seule ou l'adresse complète de l'API Subsonic. */
        fun normalizeServer(input: String): String {
            var s = input.trim().trimEnd('/')
            if (!s.startsWith("http://") && !s.startsWith("https://")) s = "https://$s"
            s = s.removeSuffix("/rest")
            if (!s.contains("/subsonic")) s += "/index.php/apps/music/subsonic"
            return s
        }
    }
}
