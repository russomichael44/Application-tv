# Application TV – lecteur IPTV

Application Android (téléphone, tablette, **Android TV / Google TV / Fire TV**) pour regarder un abonnement IPTV au format Xtream Codes.

- **Deux types de connexion** :
  - **Xtream Codes** : URL du serveur (pré-remplie avec `http://pro.ipcover.lol:8080/`), nom d'utilisateur et mot de passe. Donne en plus le guide TV, les résumés et les infos de l'abonnement.
  - **Lien M3U** : l'adresse d'une liste de lecture M3U/M3U8. Les chaînes, films et séries sont triés automatiquement par dossier (`group-title`), et les épisodes regroupés par série et saison. La liste est gardée 12 h sur l'appareil pour un démarrage rapide.
- **Accueil** : TV en direct · Films · Séries · Paramètres.
- **Tout est rangé par dossier** : en ouvrant « TV en direct », « Films » ou « Séries », on voit les dossiers (catégories) du fournisseur, puis leur contenu. Dossiers spéciaux « Favoris » et « Tout afficher ».
- **Recherche** dans les dossiers et dans tout le contenu.
- **Séries** : saisons, épisodes, reprise et épisode suivant automatique.
- **Favoris** (étoile) pour les chaînes, films et séries.
- **Utilisable à la télécommande** : en direct, ▲/▼ ou CH+/CH− pour zapper ; en film, ◀/▶ pour reculer/avancer de 10 s ; OK pour afficher les commandes (pistes audio, sous-titres).

## Paramètres de lecture

| Réglage | Choix |
| --- | --- |
| Lecteur vidéo | Intégré (ExoPlayer) ou externe (VLC, MX Player…) |
| Format des chaînes en direct | MPEG-TS (.ts) ou HLS (.m3u8) |
| Mémoire tampon | Faible / Normale / Élevée |
| Format de l'image | Adapter / Étirer / Zoomer |
| Langue audio préférée | Automatique / Français / Anglais |
| Sous-titres automatiques | Oui / Non |
| Reprendre la lecture | Oui / Non |
| Épisode suivant automatique | Oui / Non |
| Tri des dossiers et du contenu | Ordre du fournisseur, A → Z, ajouts récents |
| Masquer les dossiers adultes | Oui / Non |

On y trouve aussi les infos du compte (expiration, connexions), l'adresse du serveur, le rechargement des listes et la déconnexion.

## Installer l'APK

L'APK est compilé automatiquement par GitHub Actions à chaque envoi de code et publié ici (lien direct, toujours à jour) :

**https://github.com/russomichael44/Application-tv/releases/latest/download/ApplicationTV.apk**

Sur Fire TV / Android TV : installer l'application *Downloader* et saisir ce lien.

Sur l'appareil, autorisez l'installation d'applications de sources inconnues.

Compatible Android 5.0 et plus.

## Compiler soi-même

Avec Android Studio (ou JDK 17 + SDK Android) :

```bash
./gradlew assembleRelease
# APK : app/build/outputs/apk/release/app-release.apk
```

## Structure du code

```
app/src/main/java/com/applicationtv/iptv/
├── data/        API Xtream (player_api.php), listes M3U, réglages, favoris, reprise de lecture
├── player/      Lecteur plein écran (Media3 / ExoPlayer) et file de lecture
└── ui/          Écrans Compose : connexion, accueil, dossiers, contenu, fiches, paramètres
```

La clé de signature `app/keystore/applicationtv.jks` sert uniquement à ce que chaque nouvelle version s'installe par-dessus la précédente sans perdre les réglages. Pour une diffusion publique (Play Store), utilisez une clé privée.
