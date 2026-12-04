# Nuée

**Nuée** est un lecteur de musique Android moderne pour écouter sa propre bibliothèque
hébergée sur **Nextcloud** (appli [Music](https://apps.nextcloud.com/apps/music)) ou sur
tout serveur compatible **Subsonic**, au téléphone comme en voiture avec **Android Auto**.

*Nuée is a modern Android music player for your own library hosted on Nextcloud Music or any
Subsonic-compatible server, with full Android Auto support and offline downloads.*

## Captures

### Téléphone

| Accueil | Album | Lecture | Playlists |
|:-:|:-:|:-:|:-:|
| <img src="docs/captures/telephone-home.png" width="200"> | <img src="docs/captures/telephone-album.png" width="200"> | <img src="docs/captures/telephone-player.png" width="200"> | <img src="docs/captures/telephone-playlists.png" width="200"> |

### Android Auto

| Lecture (favori, aléatoire, répétition) | Playlists |
|:-:|:-:|
| <img src="docs/captures/auto-player.png" width="400"> | <img src="docs/captures/auto-playlists.png" width="400"> |
| **Une playlist ouverte** | **Accueil** |
| <img src="docs/captures/auto-playlist.png" width="400"> | <img src="docs/captures/auto-home.png" width="400"> |

## Fonctions

- **Connexion par clé API** : nom d'utilisateur + clé API générée dans Music
  (Paramètres → « Générer une clé API »). La clé est envoyée encodée, jamais le mot de passe du compte.
- **Bibliothèque** : accueil (ajouts récents, les plus écoutés, écoutés récemment, au hasard),
  artistes, albums, playlists, genres, favoris, radios web, recherche.
- **Android Auto** : onglets Accueil / Playlists / Bibliothèque / Radios, pochettes,
  recherche, commande vocale (« Ok Google, mets Linkin Park sur Nuée »). Un album ou une playlist
  s'ouvre avec « Lecture aléatoire » en tête ; toucher un titre lance tout l'album ou toute la
  playlist à partir de ce titre. Boutons favori ★, aléatoire et répétition sur l'écran de lecture.
- **Hors ligne** : téléchargement d'albums, de playlists ou de titres (en Wi-Fi seulement si on veut) ;
  un titre téléchargé se lit sans réseau, y compris dans la voiture.
- **Lecture** : file d'attente, aléatoire, répétition, favoris (étoiles Subsonic), reprise de la
  dernière file au redémarrage, écoutes remontées au serveur (« les plus écoutés »).
- Material 3, thème clair et sombre.

## Place sur le téléphone

Nuée prend très peu de place, contrairement aux lecteurs qui gardent une copie de chaque
morceau écouté (souvent plusieurs Go au fil du temps) :

- **Streaming : rien n'est stocké.** Les morceaux sont lus directement depuis le serveur ;
  seules quelques secondes d'avance restent en mémoire pendant la lecture.
- **Hors ligne : seulement ce que vous téléchargez.** Les titres téléchargés restent jusqu'à ce
  que vous les supprimiez ; la place occupée s'affiche dans les Réglages, avec un bouton pour
  tout effacer.
- **Pochettes : un petit cache** (environ 50 à 150 Ko par image), vidé automatiquement par
  Android quand le téléphone manque de place, ou à la main via *Paramètres → Applis → Nuée →
  Stockage → Vider le cache*.

L'appli elle-même pèse moins de 3 Mo.

## Installation

1. Télécharger l'APK depuis les *Releases* et l'installer (autoriser les sources inconnues).
2. Saisir l'adresse de Nextcloud (par ex. `https://cloud.exemple.fr`), le nom d'utilisateur et la clé API.
   Le chemin `/index.php/apps/music/subsonic` est ajouté automatiquement.

### Android Auto avec un APK installé à la main

Android Auto n'affiche que les applis du Play Store, sauf si l'on active les sources inconnues :

1. Ouvrir les réglages d'Android Auto sur le téléphone, toucher **Version** dix fois de suite
   pour activer le mode développeur.
2. Menu ⋮ → **Paramètres pour les développeurs** → cocher **Sources inconnues**.
3. Nuée apparaît alors dans le lanceur d'applis d'Android Auto.

## Compilation

Prérequis : JDK 17 et le SDK Android (plateforme 37.1).

```bash
./gradlew assembleDebug      # APK de test
./gradlew assembleRelease    # APK signé si keystore.properties existe
```

Pour signer, créer `keystore.properties` (non versionné) :

```
storeFile=signing/nuee-release.jks
storePassword=…
keyAlias=nuee
keyPassword=…
```

Le test `AutoBrowseTest` (`./gradlew connectedDebugAndroidTest`) parcourt la bibliothèque comme
Android Auto et lance un titre ; il demande un compte déjà configuré dans l'appli.

## Technique

Kotlin, Jetpack Compose, Media3 (ExoPlayer, MediaLibraryService, téléchargements), OkHttp, Coil.
Les pochettes passent par un `ContentProvider` local : Android Auto et la notification les
affichent sans jamais recevoir la clé API.

## Licence

MIT. Nuée est un projet indépendant, sans lien avec Nextcloud GmbH ; « Nextcloud » est une
marque de Nextcloud GmbH.
