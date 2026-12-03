# AnymeX — TOUS les paramètres — Android — relevé du GitHub

**Source :** `github.com/RyanYuuki/AnymeX`, branche `main`, commit `2b052e9` — **version 3.2.2+44** (`pubspec.yaml`) ; dernière release relevée v3.2.1 (26/11/2026). Dart/Flutter, licence MIT. Application anime/manga/novel : suivi AniList / MyAnimeList / Simkl + extensions de sources + lecteur vidéo intégré + lecteur manga/novel.
**Fichiers lus :** `lib/screens/settings/registry/settings_registry.dart`, `lib/screens/settings/sub_settings/settings_player.dart`, `lib/screens/settings/sub_settings/player/settings_player_engine.dart`, `settings_player_shaders.dart`, `settings_player_subtitles.dart`, `settings_player_controls.dart`, `lib/screens/settings/sub_settings/settings_reader.dart`, `settings_theme.dart`, `lib/database/data_keys/keys.dart` ; guide officiel des réglages `anymex-guide.vercel.app/guides/settings/*` (Player, Common, UI, Theme, Reader, Downloads, Extensions, Accounts, Backup, Storage, Logs, About, AniList, Tap Zones).
**Exclus :** lecteurs audio autonomes. Aucune valeur inventée ; les valeurs non vérifiées dans le code lu sont marquées « non vérifié ».

## 1. Lecteur vidéo — Général / Quick Defaults
- **Orientation par défaut** : `landscape` (Auto Landscape), `auto_full` (Auto Full), `landscape_left`, `landscape_right`, `portrait` — défaut : `landscape`
- **Vitesse de lecture par défaut** (dialogue) : 0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0 — défaut : 1.0 ; guide : aussi 3.0, 5.0, 10.0
- **Mode de redimensionnement (Resize Mode)** : `contain`, `cover`, `fill`, `fitWidth`, `fitHeight`
- **Lecteur externe** : oui/non (défaut : non) — ouvre les flux vidéo dans une autre app
- **Portrait par défaut** : oui/non
- **Lecture auto (Auto Play)** : oui/non — épisode suivant
- **Sauvegarder la dernière image (Save Last Frame / Enable Screenshot)** : oui/non — capture en aperçu à l'arrêt ; nécessite le moteur MediaKit
- **Session média Bluetooth (Media Session Bluetooth)** : oui/non — contrôles Bluetooth + barre de notification ; plus de batterie

## 2. Moteur / Décodeur / Rendu / Audio — `SettingsPlayerEngine`
- **Moteur de lecture (Player Engine, mobile uniquement)** : MediaKit (player) / Native Player — Android : ExoPlayer natif (PiP natif, HDR) ; iOS : AVPlayer natif (AirPlay, PiP natif, HDR) — défaut : MediaKit
- **Décodeur (Decoder, Android)** : HW+ (`mediacodec-copy`), HW (`mediacodec`), SW (`no`)
- **Décodeur (autres plateformes, à titre de repère)** : iOS/macOS HW+/HW `videotoolbox`, SW `no` ; Windows HW+ `d3d11va-copy`, HW `d3d11va`, SW `no` ; Linux HW+ `vaapi-copy`, HW `vaapi`, SW `no`
- **Rendu vidéo (Video Renderer)** : Auto (GPU auto), GPU, GPU Next (Vulkan, expérimental, haute performance), MediaCodec Embed (Android uniquement, rendu direct sur surface)
- **Moteur audio (Audio Engine, Android)** : Auto (audiotrack), audiotrack, opensles
- **Moteur audio (autres plateformes)** : Windows Auto (WASAPI) / WASAPI / SDL ; iOS/macOS Auto (CoreAudio) / CoreAudio ; Linux Auto (PulseAudio) / PulseAudio / ALSA / SDL
- **Utiliser Libass pour les sous-titres** : oui/non (défaut : non) — nécessite le moteur MediaKit

## 3. Player Core — Expérimental (nécessite « Enable Experimental Settings »)
- **Activer les réglages expérimentaux** : oui/non (défaut : non) — verrouille tout le §3 et la configuration player.conf
- **Synchronisation vidéo (Video Sync)** : `audio` (défaut), `display-resample`, `display-vdrop`, `display-adrop`
- **Interpolation d'images (Frame Interpolation)** : oui/non (défaut : non)
- **Correction de hauteur audio (Audio Pitch Correction)** : oui/non (défaut : true)
- **Cache Minutes** : curseur 0–60 min — défaut code : 2 ; guide : 5
- **Demuxer Readahead** : curseur 0–120 s — défaut code : 20 ; guide : 30
- **Demuxer Max Buffer** : curseur 16–512 Mo — défaut code : 32 ; guide : 128
- **Threads décodeur (Decoder Threads)** : curseur 0–16 — défaut : 4 ; 0 = auto
- **Algorithme d'upscale (Scaling Algorithm / scale)** : `spline36` (défaut), `ewa_lanczossharp`, `bilinear`, `bicubic`, `oversample`
- **Scalaire chroma (Chroma Scaler / cscale)** : `spline36` (défaut), `ewa_lanczossharp`, `bilinear`, `mitchell`
- **Algorithme de downscale (Downscaling Algorithm / dscale)** : `mitchell` (défaut), `bicubic`, `bilinear`, `hermite`
- **Debanding (Deband)** : oui/non (défaut : true)
- **Tone Mapping** : `auto` (défaut), `clip`, `mobius`, `reinhard`, `hable`, `bt.2390`, `spline`
- **Profondeur de dithering (Dither Depth)** : `auto` (défaut), `8`, `10`, `no`
- **Taille du tampon (Buffer Size)** : valeur en octets (registre) — valeur par défaut non vérifiée
- **Utiliser le tampon (Use Buffering)** : oui/non
- **Configuration player.conf** : Utiliser player.conf : oui/non (défaut : non) ; Éditeur player.conf intégré (texte, 85 % de l'écran, chemin du fichier affiché + copie du chemin, bouton Charger le modèle, bouton Effacer) ; modèle fourni : `hwdec=auto`, `scale=ewa_lanczossharp`, `cscale=ewa_lanczossharp`, `dscale=mitchell`, `correct-downscaling=yes`, `sigmoid-upscaling=yes`, `deband=yes`, `cache=yes`, `demuxer-readahead-secs=60` ; aide : une option par ligne, ex. `hwdec=...`

## 4. Anime4K / Shaders — Upscaling d'image
- **Télécharger les shaders** : bouton — ~17 Mo, fichier `shaders_new.zip` (dépôt AnymeX, dossier `assets/shaders/`)
- **Activer les shaders (Enable Shaders)** : oui/non (défaut : non) — nécessite le moteur MediaKit ; si activé sans choix, mode B sélectionné
- **Supprimer les shaders (Delete Shaders)** : bouton
- **Profil appareil (Device Performance Tier / Choose Shader Profile)** : MID-END, HIGH-END — suffixe du shader : `(Fast)` en MID-END, `(HQ)` en HIGH-END
- **Mode de shader (Shader Mode)** : Default (aucun shader), Mode A, Mode B, Mode C, Mode A+A, Mode B+B, Mode C+A — noms des shaders : `Anime4K: Mode <X> (Fast)/(HQ)` ; A = lignes nettes/douces, B = doux, garde le grain, C = débruitage + upscale, A+A = plus net/plus lourd, B+B = doux/plus lourd, C+A = propre puis net
- **Presets de couleurs (Color Preset / currentVisualProfile)** : `natural` (défaut), `vivid`, `cinema`, `anime_soft` (Soft), `warm`, `cool`, `anime_4k`, `cinema_hdr`, `vivid_pop`, `dark`, `grayscale` — chaque preset : 3 couleurs
- **Raccourcis clavier (Desktop uniquement)** : CTRL+1 = Mode A, CTRL+2 = Mode B, CTRL+3 = Mode C, CTRL+4 = Mode A+A, CTRL+5 = Mode B+B, CTRL+6 = Mode C+A, CTRL+0 = réinitialiser / effacer les shaders

## 5. Contrôles du lecteur / Gestes — `SettingsPlayerControls`
- **Thème des contrôles (Player Theme)** : sélecteur avec aperçu live 16:9 (thèmes du registre `PlayerControlThemeRegistry`, noms non vérifiés dans le code lu)
- **Gestionnaire de thèmes JSON (JSON Theme Manager)** : importer / exporter / créer des thèmes de contrôles en JSON ; compteur de thèmes importés
- **Thème des indicateurs de glissement (Swipe Indicator Theme)** : sélecteur avec aperçu live, bascule Volume / Luminosité ; volume 0–2.0, luminosité 0–1.0
- **Style de la seekbar (Progress Slider Style)** : `wavy` (Linear Wavy), `defaultm3` (Default M3), `capsule`, `ios`
- **Forcer le style de seekbar du thème (Override Theme Slider Style)** : oui/non — utilise le style choisi au lieu de celui du thème actif
- **Animer les contrôles (Animate Control Overlay / Animate Controls)** : oui/non
- **Zones de gestes (Gesture Areas)** : Largeur zone luminosité : 10–45 % (défaut 35 %) ; Largeur zone volume : 10–45 % (défaut 35 %) ; Zone centrale (overlay/tap) : 10–80 % (100 − luminosité − volume) ; réinitialisation à 35 % / 35 % ; réglage par glisser sur l'aperçu 16:9 ou par curseurs
- **Gestes luminosité/volume (Brightness/Volume Gestures / Enable Swipe Controls)** : oui/non — glisser vertical gauche = luminosité, droite = volume
- **Maintenir pour accélérer (Hold to Speed Up)** : oui/non
- **Doubler la vitesse actuelle en maintien (Double Current Speed on Hold / relativeHoldSpeed)** : oui/non
- **Glisser pour chercher (Swipe to Seek / Slide to Seek)** : oui/non — glisser horizontal
- **Double-tap pour chercher (DoubleTap Seek / seekDuration)** : curseur 0–50 s
- **MegaSkip (skipDuration)** : curseur 0–120 s — défaut code : 85 s (guide)
- **Aperçu de recherche (Seek Preview)** : oui/non — miniature pendant le scrubbing
- **Pause à l'ouverture d'un panneau (Pause on Pane Open)** : oui/non
- **Disposition des boutons (Bottom Controls / Layout Editor)** : emplacements Top Bar / Bottom Left / Bottom Right / Hidden ; réordonnable par glisser-déposer ; déplacement par menu (Top Bar, Bottom Left, Bottom Right, Hidden) ; réinitialiser la disposition par défaut ; placement actif uniquement sur le thème de contrôles Default ; boutons du guide : Playlist, Shaders, Quality, Subtitles, Audio, Sync Subs, Speed, Orientation, Aspect Ratio, External Player, Watch Together ; migrations d'anciens identifiants : `server` → `source`, `subtitles` → `tracks`, `audio_track` → `audio`, `quality` → `source`

## 6. Sous-titres — `SettingsPlayerSubtitles`
- **Langue préférée des sous-titres (Preferred Language)** : `none` (désactivé) + toutes les langues du traducteur (liste `SubtitleTranslator.languages`, contenu exact non vérifié)
- **Traduction auto (Auto Translate)** : oui/non (défaut : non)
- **Traduire vers (Translate To)** : sélecteur de langue cible — visible uniquement si Traduction auto activée ; défaut : `en`
- **Utiliser Libass** : oui/non (défaut : non) — nécessite le moteur MediaKit
- **Transition des sous-titres (Transition Subtitle)** : oui/non — fondu à l'apparition/disparition
- **Police des sous-titres (Subtitle Font)** : Default ; Latin : Trebuchet, Bahnschrift, Tahoma, Anime Ace 3, Linotte ; Japanese : Cinecaption ; + polices personnalisées importées (fichiers .ttf / .otf, suppression par appui long) ; défaut : `Poppins` (ancien défaut relevé dans un commit)
- **Taille des sous-titres (Subtitle Size)** : curseur 12–90 — défaut : 16
- **Type de contour (Outline Type)** : sélecteur (`subtitleOutlineTypes`, valeurs exactes non vérifiées — ex. Outline)
- **Largeur du contour (Outline Width)** : curseur 1–8
- **Couleur du texte (Subtitle Color)** : sélecteur (couleurs : None/Transparent, White, Black, Red… — liste exacte `fontColorOptions` non vérifiée) ; défaut : White
- **Couleur du contour (Outline Color)** : sélecteur ; défaut : Black
- **Couleur de fond (Background Color)** : sélecteur ; défaut : None/Transparent
- **Transparence du fond (Subtitle Background Transparency / subtitleBackgroundOpacity)** : curseur 0.0–1.0
- **Transparence du texte (Subtitle Transparency / subtitleOpacity)** : curseur 0.1–1.0 (défaut : 1.0)
- **Marge basse (Bottom Margin / subtitleBottomMargin)** : curseur 0–500 (défaut : 10.0)
- **Aperçu live des sous-titres** : carte 16:9 avec police + taille affichées

## 7. Saut auto / AniSkip / Fin d'épisode
- **Activer AniSkip (Enable AniSkip)** : oui/non — affiche les boutons sauter intro / outro / récap dans le lecteur
- **Saut auto OP (Auto Skip OP)** : oui/non
- **Saut auto ED (Auto Skip ED)** : oui/non
- **Saut auto Récap (Auto Skip Recap)** : oui/non
- **Saut auto une seule fois (Auto Skip Once Only)** : oui/non
- **Saut auto Filler (Auto Skip Filler)** : oui/non
- **Marquer comme vu (Mark As Watched / markAsCompleted)** : curseur 0–100 %

## 8. Lecteur manga — `SettingsReader` (Manga)
- **Thème des contrôles (Control Theme)** : sélecteur avec aperçu live
- **Disposition (Layout / readingLayout)** : 0 = Continue (webtoon), 1 = Paginé — défaut : 0
- **Direction (Direction / readingDirection)** : 0 = Bottom-Up, 1 = Top-Down (défaut), 2 = RTL, 3 = LTR
- **Mode double page (Dual Page Mode)** : 0 = Standard (défaut), 1 = Auto, 2 = Force
- **Qualité du filtre d'image (Image Filter Quality)** : 0 = None (Nearest-neighbor), 1 = Low (Bilinear), 2 = Medium (défaut), 3 = High (Bicubic), 4 = Lanczos Pre-scale (meilleure qualité, plus lent)
- **Style des tuiles de chapitres (Chapter Tile Style)** : `compact`, `detailed` (Detailed Classic)
- **Pages espacées (Spaced Pages)** : oui/non (défaut : non) — mode continu uniquement
- **Overscroll (Overscroll to Chapter)** : oui/non (défaut : true) — dépassement vers chapitre précédent/suivant
- **Indicateur de page persistant (Persistent Page Indicator)** : oui/non (défaut : non)
- **Rogner les bordures (Crop Borders)** : oui/non (défaut : non)
- **Ajuster à la largeur d'écran (Fit to Screen Width)** : oui/non (défaut : non)
- **Défilement auto (Auto Scroll)** : oui/non (défaut : non) ; **Vitesse de défilement auto** : curseur 1–10 (défaut : 3.0)
- **Touches volume pour naviguer (Volume Keys Navigation)** : oui/non (défaut : non) — Android uniquement
- **Inverser les touches volume (Invert Volume Keys)** : oui/non (défaut : non) — Android uniquement
- **Garder l'écran allumé (Keep Screen On)** : oui/non (défaut : true)
- **Mode webtoon auto (Auto Webtoon Mode)** : oui/non (défaut : non)
- **Toujours afficher la transition de chapitre (Always Show Chapter Transition)** : oui/non (défaut : non)
- **Actions par appui long sur une page (Long Press Page Actions)** : oui/non (défaut : true) — sauvegarder, partager, etc.
- **Clés lecteur présentes dans `ReaderKeys` (valeurs UI non vérifiées)** : largeur d'image (`imageWidth`), préchargement des pages (`preloadPages`), luminosité personnalisée (`customBrightnessEnabled` + valeur), filtre couleur (`colorFilterEnabled` + valeur + mode), amélioration des couleurs (`enhanceColorsEnabled` + profil), niveaux de gris (`grayscaleEnabled`), inversion des couleurs (`invertColorsEnabled`), rafraîchissement d'affichage (`displayRefreshEnabled` + durée + intervalle + couleur), upscaling d'image (`upscalingEnabled`, `upscalerShader`, `upscalerProfile`, `upscalerSharpness`, `upscalerDenoise`, `customGlslShaders`), navigation par numéro (`navigateByNumber`)

## 9. Lecteur novel — `SettingsReader` (Novel)
- **Thème (Theme)** : 0 = Light, 1 = Dark, 2 = Sepia, 3 = System (défaut)
- **Opacité du fond (Background Opacity)** : curseur 0.1–1.0 (défaut : 1.0 ; guide : 0.3–1.0)
- **Police (Font Family)** : System (défaut), Serif, Roboto, Open Sans, Lato, Merriweather, Crimson Text, Libre Baskerville
- **Taille de police (Font Size)** : curseur 12–32 (défaut : 16 ; guide : 12–24)
- **Hauteur de ligne (Line Height)** : curseur 1.0–3.0 (défaut : 1.6)
- **Espacement des lettres (Letter Spacing)** : curseur −1.0–5.0 (défaut : 0.0 ; guide : −1.0–2.0)
- **Espacement des mots (Word Spacing)** : curseur −2.0–10.0 (défaut : 0.0 ; guide : 0–5)
- **Espacement des paragraphes (Paragraph Spacing)** : curseur 4–36 (défaut : 16 ; guide : 8–32)
- **Mode lecteur paginé (Page Reader Mode)** : oui/non (défaut : non)
- **Garder l'écran allumé (Keep Screen On)** : oui/non (défaut : true)
- **Afficher la progression de lecture (Show Reading Progress)** : oui/non (défaut : true)
- **Afficher batterie et heure (Show Battery & Time)** : oui/non (défaut : true)
- **Activer TTS (Enable TTS)** : oui/non (défaut : non) — synthèse vocale
- **Vitesse TTS (TTS Speed)** : défaut : 0.5
- **Hauteur TTS (TTS Pitch)** : défaut : 1.0
- **Voix TTS (TTS Voice)** : sélecteur — valeurs non vérifiées
- **Avance auto TTS (TTS Auto Advance)** : oui/non (défaut : true)
- **Défilement auto (Auto Scroll)** : oui/non (défaut : non) ; **Vitesse** : curseur 1–10 (défaut : 3.0)
- **Défilement par touches volume (Volume Key Scrolling)** : oui/non (défaut : non) — Android uniquement
- **Tap pour défiler (Tap to Scroll)** : oui/non (défaut : non)
- **Gestes de balayage (Swipe Gestures)** : oui/non (défaut : true) — balayer pour changer de chapitre
- **Alignement du texte (Text Align)** : clé présente — valeurs non vérifiées
- **Marges horizontale / verticale (Padding Horizontal / Vertical)** : clés présentes — valeurs non vérifiées
- **Barre de défilement verticale (Vertical Seekbar)** : clé présente — valeur non vérifiée
- **Réinitialiser les réglages novel (Reset Settings)** : bouton — restaure tous les défauts ci-dessus

## 10. Tap Zones — lecteur manga
- **Activer les Tap Zones** : oui/non
- **Mode lecteur** : Paged, Webtoon
- **Orientation** : Horizontal, Vertical
- **Éditeur de zones** : 4 dispositions (Paged, Paged Vertical, Webtoon, Webtoon Horizontal), chacune réinitialisable par défaut ; actions par zone : Next Page, Prev Page, Toggle Menu, Scroll Up, Scroll Down, Next Chapter, Prev Chapter, None

## 11. Thème / Apparence — `SettingsTheme`
- **Mode de thème (Theme Mode)** : Light, Dark, System
- **Thème par défaut (Default Theme)** : oui/non (bascule exclusive)
- **Material You** : oui/non (bascule exclusive) — couleurs depuis le fond d'écran, Android 12+
- **Thème personnalisé (Custom Theme)** : oui/non (bascule exclusive) — couleur de base au choix (liste `colorMap`, couleur par défaut DeepPurple) + sélecteur de couleur personnalisée : teinte 0–360, saturation 0–1, luminosité 0–1, code hex (défaut `#FFFFFF`)
- **Palette (Palette / Scheme Variant)** : variantes Material — clés `dynamicSchemeVariantKeys` (valeurs exactes non vérifiées)
- **Bloom** : oui/non — désactivé automatiquement en Liquid Mode
- **Texture de grain (Grain Texture Overlay)** : oui/non ; **Intensité du grain** : 0.03 = Low, 0.07 = Medium, 0.15 = High
- **Mode OLED (Oled Mode)** : oui/non — noir pur #000000
- **Mode Liquide (Liquid Mode)** : oui/non — fond animé liquide ; désactive Bloom
- **Fond liquide (Liquid Background)** : bouton — choisir / importer un fond animé
- **Conserver la couleur d'origine (Retain Original Color)** : oui/non — visible uniquement en Liquid Mode
- **Utiliser la couleur de l'affiche (Use Poster Color)** : oui/non — teinte du fond avec la couleur dominante de l'affiche
- **Réinitialiser l'image par défaut (Reset to Default Picture)** : bouton
- **Animation du logo (Logo Animation)** : sélecteur avec aperçu live — types `LogoAnimationType` (index, défaut 0 ; noms non vérifiés)

## 12. Interface / UI — `SettingsUi` + guide UI
- **Activer les animations (Enable Animation)** : oui/non
- **Activer Ken Burns** : oui/non — zoom sur les bannières
- **Barre de navigation translucide (Translucent Nav)** : oui/non — flou
- **Utiliser l'ancien en-tête (Use Legacy Header)** : oui/non
- **Mode immersif (Immersive Mode)** : oui/non — masque les barres système ; Android / iOS uniquement
- **Style des cartes (Card Style)** : sélecteur
- **Style des cartes d'historique (History Card Style)** : sélecteur
- **Style du carrousel (Carousel Style)** : sélecteur
- **Style de la barre de navigation (Nav Bar Style)** : sélecteur
- **Réorganiser les onglets de navigation (Reorder Navigation Tabs)** : ordre par glisser-déposer, au moins 2 visibles — onglets : Home, Anime, Manga, Library, Novel, Extensions
- **Police de l'app (Font Family)** : Linotte, Outfit, Inter, Poppins, Montserrat, Lato, Lexend, Ubuntu, JetBrains Mono
- **Échelle globale des polices (Global Font Scaling / appFontScale)** : curseur — valeurs non vérifiées
- **Multiplicateur de lueur (Glow Multiplier)** : curseur 0–5.0
- **Multiplicateur de rayon (Radius Multiplier)** : curseur 0–3.0
- **Multiplicateur de flou (Blur Multiplier)** : curseur 0–5.0
- **Arrondi des cartes (Card Roundness)** : curseur 0–5.0
- **Durée d'animation des cartes (Card Animation Duration)** : curseur 0–1000 ms
- **Marge de la barre de navigation basse (Bottom Nav Bar Margin)** : curseur 0–100
- **Page Détails** : Utiliser la couleur de l'affiche ; Mode de flou de l'affiche (Poster Blur Mode : calculé / live / baked) ; Portée du flou (Poster Blur Scope : plein écran / en-tête seul) ; Source du fond (Backdrop Source : affiche / couverture / fond) ; Teinte du flou (Blur Color Tint) ; Quantité de flou (Blur Amount) ; Luminosité du fond (Backdrop Brightness) — valeurs exactes non vérifiées
- **Afficher Continuer à regarder sur l'accueil (Show Continue Watching on Home)** : oui/non

## 13. Polices & typographie
- **Échelle globale des polices (Global Font Scaling)** : curseur
- **Famille de police (Font Family)** : sélecteur (voir §12)
- **Importer une police personnalisée (Import Custom Font)** : fichiers .ttf / .otf

## 14. Commun / Bibliothèque / Contenu — `SettingsCommon`
- **Langue de l'app (App Language / appLanguageCode)** : sélecteur (locale)
- **Mode Bridge (Bridge Mode)** : JNI, Sidecar — Desktop uniquement ; redémarrage requis
- **Demander la permission de suivi (Ask for Tracking Permission / shouldAskForTrack)** : oui/non (défaut : true)
- **Bibliothèque unifiée (Unified Library)** : oui/non (défaut : true) — anime + manga + novel en une seule vue
- **Masquer le contenu adulte (Hide Adult Content)** : oui/non (défaut : true)
- **Métadonnées des épisodes (Episode Metadata)** : sources : AniZip, Kitsu, Simkl, AniList, Tenrai, Anify — ordre et sources activées configurables (`episodeMetaOrder`, `episodeMetaDisabled`, `selectedEpisodeMetaSource`)
- **Recommandations communautaires (Community Recommendations)** : Afficher : oui/non (défaut : true) ; Masquer NSFW : oui/non ; Masquer par statut de liste : oui/non ; Masquer Terminés / En cours / Abandonnés / Planifiés / En pause / Re-regardés : oui/non chacun (nécessitent « Masquer par statut »)
- **Gestion des listes (Manage Lists)** : listes par statut — Watching/Reading, Plan to Watch/Read, Completed, On-Hold/Paused, Dropped — par service (AniList, MyAnimeList)
- **Mode incognito (Incognito Mode)** : clé présente — valeur non vérifiée
- **Tri / affichage de la bibliothèque (DynamicKeys)** : type de tri (`librarySortType`), ordre (`librarySortOrder`), taille de grille (`libraryGridSize`), dernier type / dernier index de liste — valeurs non vérifiées

## 15. Comptes & Sync
- **AniList** : Connecter (bouton), Gérer (bouton)
- **MyAnimeList** : Connecter (bouton), Gérer (bouton)
- **Simkl** : Connecter (bouton), Gérer (bouton)
- **Discord Rich Presence (Discord RPC)** : Activer : oui/non ; Connexion Discord (bouton), Déconnexion (bouton) ; Masquer le contenu NSFW / 18+ : oui/non ; Afficher les horodatages : oui/non ; Phrases d'activité personnalisables : Watching Anime, Viewing Anime Details, Reading Manga, Viewing Manga Details, Reading Novel, Viewing Novel Details, Browsing / Idle

## 16. AniList API — `SettingsAnilistApi`
- **Langue des titres (Title Language)** : Romaji, English, Native
- **Langue des noms du staff (Staff Name Language)** : Romaji (ordre occidental), Romaji, Native
- **Fenêtre de fusion des activités (Activity Merge Time)** : 6h, 12h, 1d, 2d, 3d, 1w, 2w, Always
- **Notifications de diffusion (Airing Notifications)** : oui/non
- **Contenu 18+ (18+ Content)** : oui/non
- **Système de notation (Scoring System)** : 100 Point, 10 Decimal, 10 Point, 5 Star, 3 Smiley
- **Ordre par défaut des listes (Default List Order)** : Score, Title, Last Updated, Last Added
- **Séparer les anime terminés (Split Completed Anime)** : oui/non
- **Séparer les manga terminés (Split Completed Manga)** : oui/non
- **Listes personnalisées (Custom Lists)** : éditeur
- **Ordre des sections (Section Order)** : réordonnable par glisser-déposer
- **Restreindre les messages (Restrict Messages)** : oui/non
- **Fuseau horaire (Timezone)** : sélecteur
- **À propos / Bio (About / Bio)** : éditeur (Markdown)
- **Enregistrer (Save)** : bouton

## 17. Extensions / Sources / Add-ons
- **Extensions** : onglets Anime, Manga, Novel ; barre Installées / Disponibles / Mises à jour ; liste des extensions installées (nom, version, mettre à jour, supprimer)
- **Ajouter un dépôt (Add Repository)** : bouton / FAB (+) — URL de dépôt personnalisée
- **Dépôts actifs** : Anime, Manga, Novel + dépôts Aniyomi Anime / Manga (`activeAnimeRepo`, `activeMangaRepo`, `activeNovelRepo`, `activeAniyomiAnimeRepo`, `activeAniyomiMangaRepo`) ; ordre des extensions (Anime / Manga / Novel) ; extensions activées (`extensionsEnabled`) ; source active par type (`activeSourceId`, `activeMangaSourceId`, `activeNovelSourceId`)
- **Gestionnaire d'extensions (Extension Manager / Plugin)** : statut du plugin, installation, gestion des versions, rollback
- **Add-ons** : liste des add-ons disponibles ; vérifier les mises à jour des add-ons (bouton)
- **Mode Bridge / Runtime** : `bridgeMode`, version du runtime hôte installée, `useInternalExtensionLoading` — valeurs non vérifiées

## 18. Téléchargements — `SettingsDownloads`
- **Chemin de téléchargement (Download Path)** : sélecteur de dossier
- **Réinitialiser le chemin (Reset Download Path)** : bouton
- **Limite de concurrence globale (Global Concurrency Limit)** : curseur 1–10
- **Segments HLS en parallèle (HLS Parallel Segments)** : curseur 1–10
- **Chunks par téléchargement (Download Chunks)** : curseur 1–8
- **Clés présentes (valeurs UI non vérifiées)** : sauvegarder les tâches actives (`saveActiveTasks`), compression JXL (`enableJxlCompression`), guide de téléchargement vu (`hasSeenDownloadGuide`) ; chemins hors-ligne (`watchOfflinePath`, `watchOfflineDownloadPath` + historiques)

## 19. Réseau & Proxy — `SettingsNetwork`
- **User-Agent personnalisé (User-Agent / customUserAgent)** : champ texte ; User-Agent récupéré (`fetchedUserAgent`)
- **Vérifier les certificats TLS (Verify TLS certificates)** : oui/non
- **DNS-over-HTTPS (DNS-over-HTTPS / enableDoh)** : oui/non ; URL DNS personnalisée (`customDnsUrl`) — fournisseurs : Cloudflare, Google, AdGuard
- **Proxy (Proxy / proxyUrl)** : champ — HTTP, SOCKS5
- **Effacer les cookies (Clear cookies)** : bouton

## 20. Performance — Android / iOS uniquement
- **Taux de rafraîchissement (Refresh Rate)** : sélecteur — valeurs Hz de l'appareil (60 / 90 / 120 / 144 Hz, selon l'appareil)
- **Résolution (Resolution)** : sélecteur — modes d'affichage de l'appareil

## 21. Stockage & Cache — `SettingsStorageManager`
- **Cache temporaire de l'app (Temporary App Cache)** : taille affichée (images, flux, fichiers temporaires)
- **Seuil d'effacement auto (Auto-clear Threshold / imageCacheThresholdGb)** : curseur 0–8 Go
- **Effacer le cache maintenant (Clear App Cache Now)** : bouton — types : Cached Images, Torrent Stream Cache, Novel Snapshots, Other Temporary Files
- **Réinitialisation d'usine (Factory Reset)** : bouton — efface toutes les données (réglages, bibliothèque, téléchargements), irréversible

## 22. Sauvegarde & Restauration
- **Créer une sauvegarde (Create Backup)** : bouton — options : Utiliser un mot de passe, Inclure les réglages (défaut : oui), Inclure les jetons d'authentification (défaut : non)
- **Restaurer les données (Restore Data)** : bouton — redémarrage requis après restauration
- **Tableau de bord de la bibliothèque (Library Dashboard)** : statistiques par statut, type et service de suivi
- **Sync cloud (Cloud Sync)** : synchronisation automatique de la bibliothèque vers GitHub Gist (jeton GitHub, nom d'utilisateur, suppression auto des terminés, notifications de sync à la sortie — clés `SyncKeys`)

## 23. Journaux — `SettingsLogs`
- **Écrire les journaux dans un fichier (Write Log to File)** : oui/non
- **Partager les journaux (Share Logs)** : bouton — feuille de partage système
- **Dossier des journaux (Log Directory)** : bouton — défaut : Documents de l'app ; dossier personnalisé (`customLogDirectory`)

## 24. À propos / Mises à jour
- **Telegram** : bouton ; **Discord** : bouton ; **Reddit** : bouton
- **GitHub** : bouton ; **Contributeurs** : bouton ; **Ko-fi** : bouton ; **Fonctionnalités / Problèmes** : bouton ; **Forks** : bouton
- **CGU / Politique de confidentialité (TOS / Privacy Policy)** : bouton ; **Politique des commentaires** : bouton ; **Politique Watch Together** : bouton
- **Vérifier les mises à jour (Check for Updates)** : bouton
- **Activer les mises à jour bêta (Enable Beta Updates)** : oui/non
- **Soutien (Support AnymeX)** : don UPI, don PayPal

## 25. Outils de recherche
- **Recherche dans les réglages** : recherche plein texte sur toutes les catégories (`settings_registry.dart`, `settings_search_controller.dart`) — chaque réglage a des tags de recherche
- **Recherche dans la bibliothèque** : titres, dossiers, playlists, récents ; historique de recherche (`searchHistory`)
- **Recherche d'extensions / sources** : onglets Anime / Manga / Novel, dépôts
- **Recherche de sous-titres en ligne** : langue préférée + traduction auto (§6)
- **Recherche de titres / métadonnées d'épisodes** : sources AniZip, Kitsu, Simkl, AniList, Tenrai, Anify (§14)
- **Recherche de casque / polices** : non — absent
- **Recherche dans les listes AniList / MAL / Simkl** : via les comptes connectés (§15–16)

## 26. Divers / clés présentes sans UI vérifiée
- **Commentaires / Communauté (Commentum)** : Open Closet, Leaderboard, Avatar Decorations, Nameplates, Profile Effects, Custom Banners, notifications Comment Replies / Mentions / Votes, Markdown Guide, Privacy & Safety, Help & Support — rendu des décorations / nameplates / effets / bannières : oui/non chacun (`CommentKeys`)
- **Modération** : écran `settings_moderation.dart` — contenu non vérifié
- **Épisode / source sticky** : `stickySource`, `stickyServer`, `legacyVideoFetcher`, progression vidéo hors-ligne (`offlineVideoProgress`), progression de suivi (`watchProgress`), titres mappés (`mappedMediaTitle`)
- **Notifications de sortie / dons** : compteurs de dialogues de don, `hasShownHomeDonationDialog`, `dontShowDonationDialog`
- **Limites de ce relevé** : API GitHub en rate-limit au moment de la fouille (clone partiel sparse `lib/screens/settings`, `lib/database`, `lib/models`, `lib/constants`, `lib/screens/anime/watch`) ; les noms exacts des thèmes de contrôles du lecteur, des thèmes du lecteur manga, des langues du traducteur de sous-titres, des types de contour de sous-titres et des options de couleurs n'ont pas pu être vérifiés dans le code lu ; le lecteur audio autonome est exclu comme demandé.
