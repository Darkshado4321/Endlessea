<div align="center">

# 🌊 Endless Sea

**Plateforme Android open source — anime, films & séries : streaming, téléchargement avancé et bibliothèque locale, pilotée par des extensions.**

*An open-source Android platform for anime, movies & series — streaming, advanced downloading and a local library, powered by extensions.*

[![Android CI](https://github.com/Darkshado4321/Endlessea/actions/workflows/android-ci.yml/badge.svg)](https://github.com/Darkshado4321/Endlessea/actions/workflows/android-ci.yml)
[![Release](https://github.com/Darkshado4321/Endlessea/actions/workflows/release.yml/badge.svg)](https://github.com/Darkshado4321/Endlessea/actions/workflows/release.yml)

[![Release](https://img.shields.io/github/v/release/Darkshado4321/Endlessea?label=derni%C3%A8re%20version)](https://github.com/Darkshado4321/Endlessea/releases/latest)
[![Licence](https://img.shields.io/badge/licence-GPL--3.0-blue)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84)](#installer)

Kotlin 2.1 • Jetpack Compose • 234 fichiers de tests unitaires (refonte non publiée, voir ci-dessous) • 3 workflows CI

</div>

---

> **Refonte tranches 1 à 6 + chantier 12 (A–L) terminés côté code
> (23 décembre 2026) — aucune release.** Références élargies vérifiées dans
> leur code (FMHY/Wotaku/EverythingMoe en découverte, apps hors streaming,
> fonctions inédites opt-in locales : boussole de reprise, souvenirs,
> objectif hebdomadaire, catégories dynamiques, anti-spoiler gradué,
> confiance expliquée, code d'apparence) et fonctionnement sans
> streaming/réseau (bibliothèque locale, téléchargements, historique,
> favoris, recherche locale, lecteur local et réglages hors ligne). Socle de confiance sans manga, modèle d'interface composable et
> surfaces, recherche/sources existantes, lecteur, téléchargements,
> bibliothèque/sync/profils, TV/accessibilité/performance, fiabilisation de
> l'existant (IPTV/EPG, torrent, trackers, local), démarrage et audit final
> sont intégrés dans le code source, sans version intermédiaire à tester et
> sans publication tant que la validation n'est pas faite. Aucune nouvelle
> extension, source, addon ou format, zéro télémétrie, aucun contenu par
> défaut ajouté. Le livrable final sera le code source complet avec
> l'application, une fois compilé et validé sur appareil. État détaillé :
> [`docs/ETAT-ET-PLAN.md`](docs/ETAT-ET-PLAN.md). La version du code reste
> 2.0.29 et cette refonte n'a pas encore été compilée ni validée sur appareil.

---

## 🇫🇷 Français

### Installer

1. Ouvrez la [page des versions](https://github.com/Darkshado4321/Endlessea/releases/latest).
2. Téléchargez `endless-sea-<version>.apk` (**≈ 16 Mo**, toutes architectures).
3. Ouvrez le fichier et autorisez l'installation depuis une source inconnue si Android le demande.

Chaque version publie un `SHA256SUMS.txt` : vous pouvez vérifier l'empreinte de l'APK avant de l'installer.

> **À savoir sur la signature.** Les APK sont signés avec la clé de débogage publique du dépôt
> (`debug.keystore`), pour que les mises à jour s'installent par-dessus la version précédente sans
> désinstallation. Cette clé n'est **pas** un secret : n'importe qui peut signer un paquet que votre
> appareil acceptera comme une mise à jour d'Endless Sea. N'installez donc que des APK venant de la
> page des versions officielle, et vérifiez l'empreinte.

Au premier lancement, l'application ajoute automatiquement le dépôt d'extensions
[`Darkshado4321/endlesssea-extensions`](https://github.com/Darkshado4321/endlesssea-extensions),
une seule fois : si vous le retirez ensuite, il ne revient pas. Aucune source
n'est compilée dans l'application elle-même.

### Lecteur avancé — téléchargé à la demande

Les bibliothèques natives **libmpv + FFmpeg** pèsent 88,9 Mo pour les quatre architectures Android.
Elles **ne sont pas** embarquées : l'application resterait à 105 Mo pour un code dont chaque appareil
n'utilise qu'un quart.

> **Réglages → Lecteur → Lecteur avancé (libmpv) → Télécharger** (~10 Mo, uniquement pour l'architecture de votre appareil)

Sans ce téléchargement, l'application est **pleinement fonctionnelle** : la lecture passe par Media3,
qui convient à la plupart des vidéos. Le lecteur avancé apporte le décodage natif et les sous-titres
ASS/SSA stylés — c'est un supplément, jamais un prérequis.

L'archive est vérifiée par **empreinte SHA-256 avant d'être utilisée** et rejetée au moindre écart :
ce code natif s'exécute avec tous les droits de l'application. Seuls les neuf fichiers attendus sont
extraits. Un bouton permet de tout supprimer et de récupérer la place.

### Qu'est-ce qu'Endless Sea ?

> **L'application ne contient aucune source en dur.** L'utilisateur installe les extensions qu'il
> souhaite depuis des dépôts. Le dépôt principal ne dépend d'aucune liste fixe de sites.

- 🔌 **Système d'extensions** : scripts **QuickJS `.js`** (format utilisé par le dépôt officiel), plugins compilés `.esx` et providers déclaratifs `.json` ; dépôts multiples, vérification SHA-256 et `GET_SIGNING_CERTIFICATES`, diagnostics par hôte
- ⬇️ **Téléchargement segmenté** : multi-connexions, reprise, pause, priorités, HLS et DASH statique, sous-titres en fichiers séparés, stockage interne ou carte SD (SAF)
- 📺 **IPTV & Torrents** : M3U/M3U8, flux UDP/RTP/RTSP, logos `tvg-logo`, EPG **XMLTV**, comptes **Xtream Codes** ; client torrent avec **MSE/PE**, **uTP** et **PEX**
- 🔗 **Suivi des épisodes** : AniList, MyAnimeList, Shikimori, Simkl, Kitsu, Trakt, Bangumi (+ suivi local hors-ligne) — jetons OAuth2 chiffrés au repos via `AndroidKeyStore` ; TMDB pour les affiches et bandes-annonces manquantes. **Sans manga** : aucun tracker ni surface de lecture
- ▶️ **Lecteur** Media3/ExoPlayer, backend natif **libmpv** optionnel : plein écran bord-à-bord, pistes audio et égaliseur 7 bandes séparés, synchronisation audio/sous-titres en direct, clavier/D-Pad/manette, vitesse 0,25×–4×, upscaling par niveaux avec deband GPU et garde thermique
- ⏭️ **Megaskip** : saut d'intro/récap/générique via **TheIntroDB**, **IntroDB** et **AniSkip**, cache hors-ligne
- 🎨 **12 ambiances de couleur** (Mer, Abysse, Sakura, Forêt, Brasier, Aurore, Encre, Lagon, Crépuscule, Sable, Néon, Vin) + mode clair/sombre, **AMOLED** et couleur dynamique Material You
- 📚 **Bibliothèque locale hors-ligne**, interface adaptative `NavigationBar` ↔ `NavigationRail` sur tablette/pliable, i18n **FR/EN**
- 📂 **Dossiers vidéo par série** : `Série/cover.jpg` + `details.json` + `episodes.json`
- 💾 **Sauvegarde JSON v2** : périmètres sélectionnables, chiffrement optionnel **PBKDF2 + AES-256-GCM**, rotation automatique `WorkManager` (sous contrainte batterie/stockage) vers SAF
- 🔞 **Filtre 18+** en deux réglages distincts : masquer les **dépôts** pour adultes, et masquer leur **contenu** dans l'accueil, l'Explorateur et la recherche — les deux désactivés par défaut
- 🛡️ **Zéro télémétrie** : aucune dépendance Firebase, aucun identifiant publicitaire, compatible F-Droid

### Avertissement légal

Endless Sea est un **logiciel neutre**, distribué sans aucune source de contenu pirate. Les extensions
de démonstration fournies utilisent uniquement des sources légales et libres (Internet Archive —
domaine public, films Blender Foundation — Creative Commons). **L'utilisateur est seul responsable des
extensions tierces qu'il installe** et doit respecter les lois de son pays ainsi que les conditions
d'utilisation des sources.

### Compiler

```bash
# Prérequis : JDK 17, Android SDK 35
git clone https://github.com/Darkshado4321/Endlessea.git
cd Endlessea
./gradlew :app:assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
./gradlew test                   # tests unitaires
./gradlew :app:lintVitalRelease  # bloquant pour une publication
```

> **Piège connu** : toute clé présente dans `app/src/main/res/values-en/strings.xml` **doit** exister
> dans `values/strings.xml` (la locale par défaut est le français), sinon `lintVitalRelease` échoue et
> la publication est bloquée.

Trois workflows GitHub Actions :

| Workflow | Fichier | Rôle |
|---|---|---|
| Android CI | `.github/workflows/android-ci.yml` | compilation + tests unitaires + lint |
| Android instrumented | `.github/workflows/android-instrumented.yml` | tests sur émulateur |
| Release | `.github/workflows/release.yml` | APK signé + `SHA256SUMS.txt` sur un tag `v*` |

### Écrire une extension

Le format recommandé est le script **`.js`** exécuté par QuickJS :
[`tools/extensions-js/GUIDE-EXTENSION-JS.md`](tools/extensions-js/GUIDE-EXTENSION-JS.md) (contrat complet,
API `ES`, exemples) et [`docs/en/extension-dev-guide.md`](docs/en/extension-dev-guide.md).

### Structure du dépôt

```
Endlessea/
├── app/                   ← application Android (Compose, MVVM, Hilt)
│   └── src/main/java/dev/endlesssea/app/
│       ├── MainActivity.kt · EndlessSeaApp.kt · navigation/ · di/AppModule.kt
│       ├── extensions/    ← dépôts, bootstrap, adressage
│       ├── tracking/      ← 7 services de suivi + OAuth2
│       └── ui/            ← home · explore · search · library · downloads · details
│                            player · settings · history · statistics · diagnostics
│                            tracking · local · lock · theme · components
├── core/                  ← modèles partagés, OkHttp commun, utilitaires de nommage
├── extensions-api/        ← CONTRAT des extensions (publié pour les devs tiers)
├── extensions-loader/     ← chargement, signature, isolation, WebView CAPTCHA
│                            ExtensionLoader · RepoManager · JsProviderEngine · JsonProviderEngine
├── downloader/            ← moteur segmenté : SegmentEngine · DownloadManager · DownloadService
├── player/                ← EsPlayer (Media3) · LibMpvPlayerBridge · MpvNativeInstaller
│                            PlayerAudioEffects · PlayerSleepTimer · effets vidéo GPU
├── data/                  ← Room : EsDatabase, entités, DAOs
├── demo-extensions/       ← extensions de démonstration LÉGALES (archive-org, static-json)
├── repos/                 ← index d'exemple (official/, fr/)
├── tools/extensions-js/   ← guide et outillage des extensions JavaScript
├── docs/                  ← documentation + notes de version
└── gradle/libs.versions.toml  ← catalogue de versions (source unique de vérité)
```

### Documentation

[Architecture](docs/en/02-architecture.md) · [Choix technologiques](docs/en/03-technology-choices.md) ·
[Modèle d'extension](docs/en/04-extension-model.md) · [API d'extension](docs/en/05-extension-api.md) ·
[Téléchargement](docs/en/06-download-system.md) · [Lecteur](docs/en/07-player.md) ·
[Stockage](docs/en/08-storage.md) · [Base de données](docs/en/09-database-model.md) ·
[Permissions](docs/en/10-android-permissions.md) · [Compatibilité Android 8→15](docs/en/11-android-8-compatibility.md) ·
[Stratégie de tests](docs/en/12-testing-strategy.md)

🇫🇷 [Résumé complet](docs/fr/00-resume.md) · [Audit par composant](docs/fr/AUDIT.md) ·
[Fiabilité et sauvegardes](docs/maintenance/reliability-and-backups.md) ·
[Animations et chargements](docs/maintenance/motion-and-loading.md) ·
[Notes de version](docs/) · [Guide de contribution](CONTRIBUTING.md)

### Ce qui est vérifié, et ce qui ne l'est pas

Pour la version publiée 2.0.29, la CI compile l'application, exécute les tests unitaires et le lint de publication. **La refonte tranches 1 à 6 décrite ci-dessus, terminée côté code, n'a pas encore été compilée ni testée** (pas de JDK dans l'environnement de travail) : ses fichiers de tests unitaires (234) sont écrits mais non lancés, et aucune affirmation de ce README ne vaut validation de ce code non publié.
**Cela ne prouve pas** que la lecture fonctionne sur un vrai téléphone, ni que les extensions tierces
résolvent encore leurs hébergeurs — ces sites changent sans préavis. La
[checklist appareil](docs/maintenance/reliability-and-backups.md#vérifications-sur-appareil-à-effectuer)
liste ce qui doit être validé à la main.

---

## 🇬🇧 English

### Install

Grab `endless-sea-<version>.apk` (**≈ 16 MB**) from the
[latest release](https://github.com/Darkshado4321/Endlessea/releases/latest) and open it.
Every release ships a `SHA256SUMS.txt` so you can verify the file first.

On first launch the app adds the
[`Darkshado4321/endlesssea-extensions`](https://github.com/Darkshado4321/endlesssea-extensions)
repository automatically, once only: remove it afterwards and it stays
removed. **No source is compiled into the app itself.**

### Advanced player — downloaded on demand

The native **libmpv + FFmpeg** libraries weigh 88.9 MB across the four Android ABIs, so they are
**not bundled** — that alone had pushed the APK to 105 MB for code each device only uses a quarter of.

> **Settings → Player → Advanced player (libmpv) → Download** (~10 MB, your device's ABI only)

Without it the app is **fully functional**: playback falls back to Media3. The advanced player adds
native decoding and styled ASS/SSA subtitles — a supplement, never a requirement. The archive is
**SHA-256 verified before use** and rejected on any mismatch, since this native code runs with the
app's full privileges; only the nine expected files are extracted, and a button removes everything.

### What is Endless Sea?

> **No hardcoded sources.** Users install the extensions they want from pluggable repositories.

- 🔌 **Extension system**: QuickJS **`.js`** scripts (the format used by the official repo), compiled `.esx` plugins, declarative `.json` providers; multiple repositories, SHA-256 and signing-certificate verification, per-host diagnostics
- ⬇️ **Segmented download manager**: multi-connection, resume, pause, priorities, HLS and static DASH, sidecar subtitles, internal or SD-card storage (SAF)
- 📺 **IPTV & Torrents**: M3U/M3U8, UDP/RTP/RTSP, `tvg-logo`, **XMLTV** EPG, **Xtream Codes**; torrent client with **MSE/PE**, **uTP**, **PEX**
- 🔗 **Episode tracking**: AniList, MyAnimeList, Shikimori, Simkl, Kitsu, Trakt, Bangumi (+ offline local tracking) — OAuth2 tokens encrypted at rest via `AndroidKeyStore`; TMDB for missing artwork and trailers. **No manga**: no reading tracker or surface
- ▶️ **Player**: Media3/ExoPlayer with optional native **libmpv** backend, edge-to-edge playback, separate audio-track and 7-band EQ panels, live audio/subtitle sync, keyboard/D-Pad/gamepad router, 0.25×–4× speed, tiered upscaling with GPU deband and thermal guard
- ⏭️ **Megaskip**: intro/recap/credits skipping via **TheIntroDB**, **IntroDB**, **AniSkip**, offline cache
- 🎨 **12 colour moods** plus light/dark, **AMOLED** and Material You dynamic colour
- 📚 Offline local library, adaptive `NavigationBar` ↔ `NavigationRail`, FR/EN localisation
- 💾 **JSON v2 backups**: selectable scopes, optional **PBKDF2 + AES-256-GCM** encryption, `WorkManager` rotation under battery/storage constraints
- 🔞 **Adult filter** as two independent settings (hide adult *repositories*, hide their *content* in Home/Explore/Search), both off by default
- 🛡️ **Zero telemetry**: no Firebase, no advertising identifier, F-Droid friendly

### Legal notice

Endless Sea is **neutral software**, shipped without any pirated content source. Demo extensions use
only legal, freely redistributable sources (Internet Archive — public domain, Blender Foundation open
movies — Creative Commons). **Users are solely responsible for third-party extensions they install.**

### Build

```bash
# Requires: JDK 17, Android SDK 35
git clone https://github.com/Darkshado4321/Endlessea.git
cd Endlessea
./gradlew :app:assembleDebug
```

> Any key in `values-en/strings.xml` **must** also exist in `values/strings.xml` (French is the
> default locale), otherwise `lintVitalRelease` fails and the release is blocked.

### Validation status

For the published 2.0.29, CI assembles the app, runs the unit tests and the release lint. **The tranche 1-6 rework described above, complete code-wise, has not been compiled or tested yet** (no JDK in the working environment): its unit test files (234) are written but not run. That is **not** proof of
real-device playback, nor that third-party extensions still resolve their hosts — those sites change
without notice. See the
[device checklist](docs/maintenance/reliability-and-backups.md#vérifications-sur-appareil-à-effectuer).

### License

**GPL-3.0** — see [LICENSE](LICENSE). Third-party extension repositories may pick their own license.
