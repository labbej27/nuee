package io.github.labbej27.nuee.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.labbej27.nuee.BuildConfig
import io.github.labbej27.nuee.R
import io.github.labbej27.nuee.data.Prefs
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(onDone: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var server by remember { mutableStateOf(app.prefs.server) }
    var user by remember { mutableStateOf(app.prefs.user) }
    var key by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(32.dp))
        AppLogo(96.dp)
        Spacer(Modifier.height(12.dp))
        Text("Nuée", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Text(
            "Ta musique, depuis ton propre nuage",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))
        OutlinedTextField(
            server, { server = it }, Modifier.fillMaxWidth(),
            label = { Text("Adresse du serveur") },
            placeholder = { Text("https://cloud.exemple.fr") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(user, { user = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Nom d'utilisateur") }, singleLine = true)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            key, { key = it.trim() }, Modifier.fillMaxWidth(),
            label = { Text("Clé API de l'appli Music") },
            singleLine = true,
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { show = !show }) {
                    Icon(if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (show) "Masquer" else "Afficher")
                }
            },
        )
        Text(
            "Dans Nextcloud : appli Music → Paramètres → « Générer une clé API ». " +
                "Ce n'est pas le mot de passe du compte. L'adresse de Nextcloud suffit, " +
                "le chemin de l'API Subsonic est ajouté automatiquement.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (error != null) {
            Spacer(Modifier.height(12.dp))
            Text(error!!, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(20.dp))
        Button(
            enabled = !busy && server.isNotBlank() && user.isNotBlank() && key.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            onClick = {
                busy = true; error = null
                val url = Prefs.normalizeServer(server)
                scope.launch {
                    runCatching { app.api.ping(url, user, key) }
                        .onSuccess {
                            app.prefs.server = url; app.prefs.user = user; app.prefs.apiKey = key
                            app.api.clearCache()
                            onDone()
                        }
                        .onFailure { error = "Connexion impossible : ${it.message}" }
                    busy = false
                }
            },
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("Se connecter")
        }
    }
}

@Composable
fun SettingsScreen(onLogout: () -> Unit) {
    val app = LocalApp.current
    val dl by app.downloads.states.collectAsState()
    var wifiOnly by remember { mutableStateOf(app.prefs.wifiOnlyDownloads) }
    var askClear by remember { mutableStateOf(false) }
    var askLogout by remember { mutableStateOf(false) }
    val count = dl.values.count { it.done }
    val mb = remember(dl) { app.downloads.usedBytes() / 1_048_576 }
    val ctx = LocalContext.current

    ScreenScaffold("Réglages") { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState())) {
            ListItem(
                headlineContent = { Text(app.prefs.user) },
                supportingContent = { Text(app.prefs.server.substringBefore("/index.php")) },
                leadingContent = { AppLogo(40.dp) },
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Télécharger seulement en Wi-Fi") },
                supportingContent = { Text("Les téléchargements attendent un réseau Wi-Fi") },
                leadingContent = { Icon(Icons.Default.Wifi, null) },
                trailingContent = {
                    Switch(wifiOnly, onCheckedChange = {
                        wifiOnly = it; app.prefs.wifiOnlyDownloads = it; app.downloads.setWifiOnly(it)
                    })
                },
            )
            ListItem(
                headlineContent = { Text("Supprimer tous les téléchargements") },
                supportingContent = { Text("$count titres · $mb Mo sur le téléphone") },
                leadingContent = { Icon(Icons.Default.Delete, null) },
                modifier = Modifier.clickableRow { askClear = true },
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Se déconnecter") },
                leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, null) },
                modifier = Modifier.clickableRow { askLogout = true },
            )
            ListItem(
                headlineContent = { Text("Nuée ${BuildConfig.VERSION_NAME}") },
                supportingContent = { Text("Logiciel libre (licence MIT). Compatible avec l'appli Music de Nextcloud et tout serveur Subsonic.") },
                leadingContent = { Icon(Icons.Default.Info, null) },
            )
        }
    }
    if (askClear) AlertDialog(
        onDismissRequest = { askClear = false },
        title = { Text("Supprimer les téléchargements ?") },
        text = { Text("Les $count titres ne seront plus disponibles hors ligne. Ils restent sur le serveur.") },
        confirmButton = { TextButton(onClick = { askClear = false; app.downloads.removeAll() }) { Text("Supprimer") } },
        dismissButton = { TextButton(onClick = { askClear = false }) { Text("Annuler") } },
    )
    if (askLogout) AlertDialog(
        onDismissRequest = { askLogout = false },
        title = { Text("Se déconnecter ?") },
        text = { Text("La clé API sera oubliée. Les titres téléchargés restent sur le téléphone.") },
        confirmButton = { TextButton(onClick = { askLogout = false; onLogout() }) { Text("Se déconnecter") } },
        dismissButton = { TextButton(onClick = { askLogout = false }) { Text("Annuler") } },
    )
}

fun Modifier.clickableRow(onClick: () -> Unit) = this.clickable(onClick = onClick)

/** Logo de l'appli (les icônes adaptatives ne passent pas par painterResource). */
@Composable
fun AppLogo(size: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.layout.Box(Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape)) {
        Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.fillMaxSize())
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize())
    }
}
