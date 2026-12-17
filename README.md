<div align="center">

# 🌊 Endless Sea

**Plateforme Android open source — anime, films & séries : streaming, téléchargement avancé et bibliothèque locale, pilotée par des extensions.**

*An open-source Android platform for anime, movies & series — streaming, advanced downloading and a local library, powered by extensions.*

[![Android CI](https://github.com/j97970293-lang/endlesssea/actions/workflows/android-ci.yml/badge.svg)](https://github.com/j97970293-lang/endlesssea/actions/workflows/android-ci.yml)

Android 8.0+ (API 26, cible Android 15) • Kotlin • Jetpack Compose • GPL-3.0 • version du code **2.0.2**

</div>

---

## 🇫🇷 Français

### Qu'est-ce qu'Endless Sea ?

Endless Sea est une application Android moderne et légère, conçue comme une **plateforme extensible** :

> **L'application ne contient aucune source en dur.** L'utilisateur installe les extensions/providers qu'il souhaite depuis des dépôts. Le dépôt principal ne dépend d'aucune liste fixe de sites.

- 🔌 **Système d'extensions** indépendant (plugins compilés `.esx`, scripts QuickJS `.js`, providers déclaratifs `.json`), dépôts multiples, vérification `GET_SIGNING_CERTIFICATES` et diagnostics clairs sans bridage créateur
- ⬇️ **Gestionnaire de téléchargement performant** : multi-connexions segmentées, tableau de bord cumulatif, jauge de stockage SAF/SD, changement rapide de serveur alternatif, pause/reprise, HLS et DASH statique, sous-titres en fichiers séparés
- 📺 **IPTV & Torrents intégrés** : M3U/M3U8, flux **UDP / RTP / RTSP**, logos (`tvg-logo`), guide EPG (**XMLTV**) et comptes **Xtream Codes** ; client torrent avec chiffrement de protocole (**MSE/PE**), **uTP** et **PEX**
- 🔗 **Suivi des épisodes vus** : AniList, MyAnimeList, Shikimori, Simkl, Kitsu, Trakt (jetons OAuth2 chiffrés au repos via `AndroidKeyStore`) et TMDB pour les affiches et bandes-annonces manquantes
- ▶️ **Lecteur moderne** (Media3/ExoPlayer + backend natif optionnel **libmpv** & **libass-android**) : mode plein écran bord-à-bord sans barre d'encoche, onglets séparés Pistes audio vs Boost/Égaliseur 7 bandes, barre flottante de synchronisation Audio/Sous-titres en direct, pilotage complet Clavier/D-Pad/Manette, **7 thèmes**, vitesse 0,25×–4×, upscaling par niveaux (OFF/AUTO/PERFORMANCE/QUALITY) avec deband GPU et garde thermique
- ⏭️ **Megaskip** : saut d'intro/récap/générique/aperçu alimenté par **TheIntroDB**, **IntroDB** et **AniSkip**, cache hors-ligne et boutons personnalisés
- 📚 **Bibliothèque locale hors-ligne & Design System M3 adaptatif** : NavigationBar (téléphone) ↔ NavigationRail (tablette/pliable), paramètres avec mode **Essentiel / Avancé**, i18n FR/EN
- 📂 **Dossiers vidéo par série** : `Série/cover.jpg` + `details.json` + `episodes.json`, tri par numéro d'épisode
- 💾 **Sauvegarde JSON v2 chiffrable & fusion cross-source** : toggles de périmètre (dépôts, extensions + réglages, Megaskip, préférences), chiffrement optionnel **PBKDF2 + AES-256-GCM** par mot de passe, rotation automatique `WorkManager` + SAF/Documents
- 🛡️ **Zéro télémétrie propriétaire** : aucune dépendance Firebase, compatibilité F-Droid, gestion WebView CAPTCHA avec timeout et reprise après rotation/page blanche
- 📱 Android 8.0+ (API 26 → 15), stockage interne ou carte SD (SAF)

### Animations et chargements

Les composants partagés proposent des chargements animés, des placeholders de catalogue, des entrées de cartes, des retours d’appui et des transitions courtes. Les nouveaux effets respectent la réduction du mouvement et arrêtent leurs boucles en arrière-plan. [Périmètre et checklist appareil](docs/maintenance/motion-and-loading.md).

### État des lieux & audit

Les travaux actuels et la checklist appareil sont décrits dans [Fiabilité et sauvegardes](docs/maintenance/reliability-and-backups.md). Les tests unitaires et la compilation en CI ne remplacent pas une validation sur téléphone.

L’audit historique, par composant, est conservé dans [`docs/fr/AUDIT.md`](docs/fr/AUDIT.md) (compilation, mise à jour, WebView, images d'extensions, téléchargements, erreurs, Android 8, DNS — + fondations Phase 2).

### Avertissement légal

Endless Sea est un **logiciel neutre**, distribué sans aucune source de contenu pirate. Les extensions de démonstration fournies utilisent uniquement des sources légales et libres (Internet Archive — domaine public, films Blender Foundation — Creative Commons, fichiers d'exemple). **L'utilisateur est seul responsable des extensions tierces qu'il installe** et doit respecter les lois de son pays ainsi que les conditions d'utilisation des sources.

### Arborescence complète du dépôt

```
endless-sea/
├── README.md                        ← ce fichier (FR + EN)
├── LICENSE                          ← GPL-3.0
├── CONTRIBUTING.md                  ← guide de contribution
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradle/
│   └── libs.versions.toml           ← catalogue de versions (source unique de vérité)
├── .github/
│   └── workflows/android-ci.yml     ← CI : build + tests unitaires
│
├── docs/                            ← documentation complète (EN, résumés FR)
│   ├── en/
│   │   ├── 02-architecture.md                  ← architecture générale
│   │   ├── 03-technology-choices.md            ← technologies + justification
│   │   ├── 04-extension-model.md               ← modèle des extensions
│   │   ├── 05-extension-api.md                 ← API complète des extensions
│   │   ├── 06-download-system.md               ← moteur de téléchargement
│   │   ├── 07-player.md                        ← lecteur vidéo
│   │   ├── 08-storage.md                       ← stockage & SAF
│   │   ├── 09-database-model.md                ← schéma de base de données
│   │   ├── 10-android-permissions.md           ← permissions Android
│   │   ├── 11-android-8-compatibility.md       ← compatibilité Android 8→15
│   │   └── 12-testing-strategy.md              ← stratégie de tests
│   └── fr/
│       ├── 00-resume.md                        ← résumé complet en français
│       ├── AUDIT.md                            ← audit vivant par composant
│       ├── conversations-0.22.md               ← suivi des 11 conversations (ligne par ligne)
│       └── ETAT-0.25.md                        ← archive des exigences 0.25.0 (pas l’état actuel)
│
├── core/                            ← modèles partagés, erreurs, réseau commun
│   └── src/main/java/dev/endlesssea/core/
│       ├── model/Models.kt          ← catégories, statuts de téléchargement…
│       ├── net/HttpClients.kt       ← OkHttp commun (UA, cookies, logs)
│       └── util/FileNames.kt        ← sanitisation + templates de nommage
│
├── extensions-api/                  ← CONTRAT des extensions (publié pour les devs tiers)
│   └── src/main/java/dev/endlesssea/extensions/api/
│       ├── EsExtension.kt           ← interface principale d'un provider
│       ├── ExtractorApi.kt          ← résolveurs d'hébergeurs vidéo
│       ├── manifest/                ← ExtensionManifest + RepositoryIndex (JSON)
│       └── captcha/                 ← CaptchaChallenge / extensionAuth
│
├── extensions-loader/               ← chargeur : dépôts, signature, isolation, WebView
│   └── src/main/java/dev/endlesssea/extensions/loader/
│       ├── ExtensionLoader.kt       ← chargement DEX + vérification SHA-256
│       ├── RepoManager.kt           ← ajout/sync des dépôts JSON
│       ├── JsonProviderEngine.kt    ← interpréteur des providers déclaratifs
│       └── captcha/CaptchaActivity.kt
│
├── downloader/                      ← moteur de téléchargement segmenté
│   └── src/main/java/dev/endlesssea/downloader/
│       ├── segment/SegmentEngine.kt ← multi-connexions + reprise + HLS
│       ├── DownloadManager.kt       ← file d'attente, pause/reprise, priorités
│       └── DownloadService.kt       ← service de premier plan + notifications
│
├── player/                          ← lecteur vidéo (backend interchangeable)
│   └── src/main/java/dev/endlesssea/player/
│       └── EsPlayer.kt              ← wrapper Media3 (vitesse, pistes, sous-titres)
│
├── data/                            ← Room (bibliothèque, téléchargements, historique)
│   └── src/main/java/dev/endlesssea/data/
│       └── db/                      ← EsDatabase, Entities, DAOs
│
├── app/                             ← application Android (Compose, MVVM, Hilt)
│   └── src/main/
│       ├── AndroidManifest.xml
│       └── java/dev/endlesssea/app/
│           ├── EndlessSeaApp.kt
│           ├── MainActivity.kt
│           ├── navigation/NavGraph.kt
│           ├── ui/ (home·explore·search·library·downloads·extensions·settings·theme)
│           └── di/AppModule.kt
│
├── demo-extensions/                 ← extensions de démonstration LÉGALES
│   ├── archive-org/                 ← provider Internet Archive (domaine public) — Kotlin
│   └── static-json/                 ← provider déclaratif + JSON (Blender® open movies, CC)
│
└── repos/official/index.json        ← exemple de dépôt d'extensions officiel
```

### Compiler

```bash
# Prérequis : JDK 17+, Android SDK 35
git clone https://github.com/j97970293-lang/endlesssea.git
cd endlesssea
./gradlew :app:assembleDebug
```

Ouvrez ensuite le projet dans **Android Studio** (Hedgehog+) pour le développement.

---

## 🇬🇧 English

### What is Endless Sea?

Endless Sea is a modern, lightweight Android app designed as an **extensible platform**:

> **No hardcoded sources.** Users install the extensions/providers they want from pluggable repositories. The main repo has zero mandatory streaming sources.

- 🔌 Independent **extension system** (compiled `.esx` plugins, QuickJS `.js` scripts, declarative `.json` providers), multiple repositories, modern `GET_SIGNING_CERTIFICATES` verification, and clear creator diagnostics
- ⬇️ **Powerful download manager**: segmented multi-connection downloads, live queue dashboard, SD/SAF storage gauge, one-tap mirror switching, pause/resume, direct files, HLS and static DASH, sidecar subtitles
- 📺 **IPTV & Torrent**: M3U/M3U8, **UDP / RTP / RTSP** streams, channel logos (`tvg-logo`), **XMLTV** EPG guide and **Xtream Codes** accounts; peer client with **MSE/PE** encryption, **uTP** and **PEX**
- 🔗 **Episode tracking**: AniList, MyAnimeList, Shikimori, Simkl, Kitsu, Trakt (OAuth2 tokens encrypted at rest via `AndroidKeyStore`) plus TMDB metadata — zero proprietary telemetry or Firebase
- ▶️ **Modern player** (Media3/ExoPlayer + optional native **libmpv** & **libass-android** backend): edge-to-edge cutout `ALWAYS` rendering, separate Audio Tracks vs 7-band Boost/EQ tabs, live floating Audio/Subtitle sync bar, full Keyboard/D-Pad/Gamepad router, **7 themes**, GPU deband & tiered upscaling
- ⏭️ **Megaskip**: intro/recap/credits/preview skipping powered by **TheIntroDB**, **IntroDB** and **AniSkip**, offline cache & custom skip buttons
- 📚 **Offline local library & Adaptive M3 UI**: NavigationBar ↔ NavigationRail on tablets/foldables, **Essential / Advanced** Settings mode, FR/EN localization
- 💾 **Encrypted JSON v2 backups & cross-source merge**: selectable scopes (repos, extensions & settings, Megaskip, preferences), optional **PBKDF2 + AES-256-GCM** passphrase encryption, `WorkManager` rotating snapshots
- 📱 Android 8.0+, internal or SD-card storage (SAF)

### Validation status

CI runs unit tests and assembles a debug APK. This is not proof of real-device playback, launcher behavior or tracker-account interoperability; see the [device checklist](docs/maintenance/reliability-and-backups.md#vérifications-sur-appareil-à-effectuer).

### Legal notice

Endless Sea is **neutral software**, shipped without any pirated content source. Demo extensions use only legal, freely redistributable sources (Internet Archive — public domain, Blender Foundation open movies — Creative Commons, sample files). **Users are solely responsible for third-party extensions they install** and must respect their local laws and each source's terms of use.

### Documentation

Full design docs live in [`docs/en`](docs/en) (a French summary is in [`docs/fr/00-resume.md`](docs/fr/00-resume.md)):

2. [Architecture](docs/en/02-architecture.md) · 3. [Technology choices](docs/en/03-technology-choices.md)
4. [Extension model](docs/en/04-extension-model.md) · 5. [Extension API](docs/en/05-extension-api.md)
6. [Download system](docs/en/06-download-system.md) · 7. [Player](docs/en/07-player.md)
8. [Storage](docs/en/08-storage.md) · 9. [Database model](docs/en/09-database-model.md)
10. [Android permissions](docs/en/10-android-permissions.md) · 11. [Android 8+ compatibility](docs/en/11-android-8-compatibility.md)
12. [Testing strategy](docs/en/12-testing-strategy.md)

🇫🇷 Documentation complémentaire : [résumé complet](docs/fr/00-resume.md) ·
[audit par composant](docs/fr/AUDIT.md) · [suivi des 11 conversations](docs/fr/conversations-0.22.md) ·
[archive 0.25.0](docs/fr/ETAT-0.25.md) · [fiabilité et sauvegardes actuelles](docs/maintenance/reliability-and-backups.md).

### Build

```bash
# Requires: JDK 17+, Android SDK 35
git clone https://github.com/j97970293-lang/endlesssea.git
cd endlesssea
./gradlew :app:assembleDebug
```

Version du code : **2.0.2** (versionCode 102) — APK de débogage :
`app/build/outputs/apk/debug/app-debug.apk`.

### License

**GPL-3.0** — see [LICENSE](LICENSE). Third-party extension repositories may pick their own license.
