# Dartotsu — Tous les paramètres — Android

**Source :** repo officiel `github.com/aayush2622/Dartotsu` — Flutter, multiplateforme — version `1.2.2` (`pubspec.yaml`), commit cloné `9f2c956` — moteur lecteur `media_kit`, base player native.
**Fichiers :** `lib/Core/Preferences/Preferences.dart`, `lib/Core/Preferences/PrefManager.dart`, `lib/Screen/Player/Engine/PlayerSettings.dart`, `lib/Screen/Player/Engine/PlayerEngine.dart`, `lib/Screen/Player/Engine/PlayerFiles.dart` (shaders / config / scripts), `lib/Screen/Player/Engine/ColorPresets.dart`, `lib/Screen/Settings/SettingsCategories.dart`, `lib/Screen/Settings/Categories/PlayerSettings.dart`, `WatchSettings.dart`, `GeneralSettings.dart`, `AppearanceSettings.dart`, `DownloadSettings.dart`, `ExtensionSettings.dart`, `NetworkSettings.dart`, `NotificationSettings.dart`, `AccountSettings.dart`, `AboutSettings.dart`, `UpdateSettings.dart`, `AddonSettings.dart`, `ReaderSettings.dart`, `lib/Screen/Player/Components/PlayerSheets.dart`, `ShaderSheet.dart`, `ColorSheet.dart`, `lib/Utils/Functions/ExternalPlayer.dart`, `lib/Core/Downloads/DownloadPrefs.dart`, `lib/Screen/Detail/Watch/Data/WatchPrefs.dart`, `lib/Core/ThemeManager/AppTheme.dart`, `README.md`, releases GitHub.
**Exclus :** lecteur audio autonome.

## 1. Lecteur — Lecture

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Vitesse (`speed`) | 0,25 / 0,5 / 0,75 / 1,0 / 1,25 / 1,5 / 1,75 / 2,0 | 1,0 |
| Vitesse maudite (`cursedSpeed`) | oui/non — vitesses : 0,25 / 0,5 / 0,75 / 1,0 / 1,25 / 1,5 / 1,75 / 2,0 / 2,5 / 3,0 / 4,0 / 5,0 / 8,0 / 10,0 | non |
| Vitesse maintenue (`holdSpeed`) | valeur libre | 2,0 |
| Maintenir pour vitesse (`holdToSpeed`) | oui/non | oui |
| Étape vitesse en lecteur | pas de 0,05, min 0,25, max 4,0 (10,0 si vitesse maudite) | — |
| Scène collante (`stickyStage`) | oui/non | non |
| Mode redimensionnement (`resizeMode`) | 0 = Fit, 1 = Cover, 2 = Stretch | 0 |
| Durée de saut (`skipDuration`) | 5–300 s | 85 s |
| Durée de seek (`seekDuration`) | 5–60 s | 10 s |
| Ouvrir en grand (`openBig`) | oui/non | non |
| Pause si perte de focus (`pauseOnBlur`) | oui/non | non |
| Lecture auto épisode suivant (`autoPlay`) | oui/non | oui |
| Délai lecture auto (`autoPlayDelay`) | 0–15 s, 0 = désactivé | 5 s |
| PiP auto (`autoPip`, Android) | oui/non | oui |
| Reprendre (`resume`) | oui/non | oui |
| Marqué vu à (`watchedAt`) | 50–100 % | 80 % |
| Rotation auto (`autoRotate`, Android/iOS) | oui/non | oui |
| Orientation (`orientation`) | auto, landscape, portrait | landscape |
| Volume lecteur (`playerVolume`) | 0,0–1,0+ | 1,0 |
| Réinitialiser réglages lecteur (`PlayerPrefs.reset`) | action | — |

## 2. Lecteur — Sauts / segments

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Désactiver les sauts (`disableSkips`) | oui/non — masque les 4 suivants si oui | non |
| Saut auto opening (`autoSkipOpening`) | oui/non | non |
| Saut auto ending (`autoSkipEnding`) | oui/non | non |
| Saut auto récap (`autoSkipRecap`) | oui/non | non |
| Sauter une seule fois (`skipOnce`) | oui/non | oui |
| Source sauts | AniSkip | — |
| Nom de soumission AniSkip (`aniSkipSubmitter`) | texte libre | vide |

## 3. Lecteur — Gestes

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Ajuster luminosité (`adjustBrightness`) | oui/non | oui |
| Ajuster volume (`adjustVolume`) | oui/non | oui |
| Inverser gestes (`swapGestures`) | oui/non | non |
| Seekbar sans pouce (`thumbLessSeekBar`) | oui/non | non |
| Aperçu de seek (`seekPreview`) | oui/non | oui |
| Double-tap seek, glisser vertical volume/luminosité, appui long vitesse | gestes en lecteur | — |
| Délai sous-titres / audio en lecteur | `sub-delay` / `audio-delay`, valeur live, défaut 0,0 s | 0,0 |

## 4. Sous-titres

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Afficher sous-titres (`showSubtitle`) | oui/non | oui |
| Langue sous-titres (`subtitleLanguage`) | texte libre, ex. English, Spanish | English |
| Langue audio (`audioLanguage`) | texte libre, ordre de priorité, ex. Japanese, English | vide (= défaut) |
| Taille (`subtitleSize`) | 8–80 | 26 |
| Épaisseur (`subtitleWeight`) | 0–8 | 5 |
| Marge basse (`subtitleBottomPadding`) | 0–200 | 0 |
| Police (`subtitleFont`) | police intégrée, police personnalisée | police intégrée |
| Couleur texte (`subtitleColor`) | couleur | blanc `0xFFFFFFFF` |
| Couleur fond (`subtitleBackgroundColor`) | couleur | transparent `0x00000000` |
| Couleur contour (`subtitleOutlineColor`) | couleur | noir `0xFF000000` |
| Largeur contour (`subtitleOutlineWidth`) | 0–10 | 3 |
| Aperçu sous-titres en direct | dans réglages lecteur | — |
| Utiliser libass (`useLibass`) | oui/non | non |
| Libass — police Android | Manrope, `assets/fonts/manrope_medium.ttf` | — |
| Sélection auto sous-titres | par langue, visible | — |
| Pistes sous-titres / audio | liste, choix, pistes externes, sous-titres désactivés | — |

## 5. Shaders / Upscaling — Anime4K

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Activer shaders (`shaders`) | oui/non | non |
| Profil shader (`shaderProfile`) | MID-END, HIGH-END, CUSTOM | MID-END |
| Shader choisi (`shader`) | nom, vide = aucun | vide |
| Shaders personnalisés (`customShaders`) | liste de fichiers | vide |
| **MID-END — Mode A (Fast)** | `Anime4K_Clamp_Highlights.glsl`, `Anime4K_Restore_CNN_M.glsl`, `Anime4K_Upscale_CNN_x2_M.glsl` | — |
| **MID-END — Mode B (Fast)** | `Anime4K_Clamp_Highlights.glsl`, `Anime4K_Restore_CNN_Soft_M.glsl`, `Anime4K_Upscale_CNN_x2_M.glsl` | — |
| **MID-END — Mode C (Fast)** | `Anime4K_Clamp_Highlights.glsl`, `Anime4K_Upscale_Denoise_CNN_x2_M.glsl` | — |
| **MID-END — Mode A+A (Fast)** | Clamp_Highlights, Restore_CNN_VL, Upscale_CNN_x2_VL, Restore_CNN_M, Upscale_CNN_x2_M | — |
| **MID-END — Mode B+B (Fast)** | Clamp_Highlights, Restore_CNN_Soft_VL, Upscale_CNN_x2_VL, Restore_CNN_Soft_M, Upscale_CNN_x2_M | — |
| **MID-END — Mode C+A (Fast)** | Clamp_Highlights, Upscale_Denoise_CNN_x2_VL, Restore_CNN_M, Upscale_CNN_x2_M | — |
| **HIGH-END — Mode A (HQ)** | Clamp_Highlights, Restore_CNN_VL, Upscale_CNN_x2_VL, AutoDownscalePre_x2, AutoDownscalePre_x4, Upscale_CNN_x2_M | — |
| **HIGH-END — Mode B (HQ)** | Clamp_Highlights, Restore_CNN_Soft_VL, Upscale_CNN_x2_VL, AutoDownscalePre_x2, AutoDownscalePre_x4, Upscale_CNN_x2_M | — |
| **HIGH-END — Mode C (HQ)** | Clamp_Highlights, Upscale_Denoise_CNN_x2_VL, AutoDownscalePre_x2, AutoDownscalePre_x4, Upscale_CNN_x2_M | — |
| **HIGH-END — Mode A+A (HQ)** | Clamp_Highlights, Restore_CNN_VL, Upscale_CNN_x2_VL, Restore_CNN_M, AutoDownscalePre_x2, AutoDownscalePre_x4, Upscale_CNN_x2_M | — |
| **HIGH-END — Mode B+B (HQ)** | Clamp_Highlights, Restore_CNN_Soft_VL, Upscale_CNN_x2_VL, AutoDownscalePre_x2, AutoDownscalePre_x4, Restore_CNN_Soft_M, Upscale_CNN_x2_M | — |
| **HIGH-END — Mode C+A (HQ)** | Clamp_Highlights, Upscale_Denoise_CNN_x2_VL, AutoDownscalePre_x2, AutoDownscalePre_x4, Restore_CNN_M, Upscale_CNN_x2_M | — |
| Installation Anime4K | téléchargement zip Anime4K v4.0.1, import, suppression | — |
| Import shader | fichiers `.glsl`, `.hook` | — |
| Pas d'autre upscaler embarqué | FSRCNNX, ArtCNN : absents du code | — |

## 6. Couleurs image — presets

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Luminosité (`colorBrightness`) | entier | 0 |
| Contraste (`colorContrast`) | entier | 0 |
| Saturation (`colorSaturation`) | entier | 0 |
| Gamma (`colorGamma`) | entier | 0 |
| Teinte (`colorHue`) | entier | 0 |
| Presets (`colorPresets`) | default (0,0,0,0,0) ; vivid (saturation 25, contraste 8) ; pop (saturation 35, contraste 10, gamma 5) ; soft (contraste -8, saturation -5, luminosité 3) ; cinematic (contraste 15, saturation -10, gamma -5) ; bright (luminosité 10, gamma 8) ; night (luminosité -8, contraste 5, saturation -5) ; mono (saturation -100) ; custom | default |

## 7. Moteur / Décodeur

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Décodeur (`decoder`) | auto-safe, auto, sw, hw, hw-plus | auto (Android), sw (Linux), hw (iOS) |
| Mapping décodeur Android | sw = no ; hw = mediacodec-copy ; hw-plus = mediacodec ; auto-safe = auto-safe ; auto = auto | — |
| Sortie vidéo (`videoOutput`, Android) | auto, gpu, gpu-next | auto |
| Rendu logiciel (`softwareRender`, hors mobile) | oui/non | non |
| Sortie audio (`audioOutput`) | auto + pilotes détectés (liste) | auto |
| Périphérique audio (`audioDevice`) | auto + périphériques détectés | auto |
| Canaux audio (`audioChannels`) | auto, stereo, 5.1, 7.1 | auto |
| Tampon (`bufferMb`) | 16–512 Mo | 64 Mo |
| Correction de hauteur (`pitchCorrection`) | oui/non — filtre `scaletempo2=max-speed=8` | oui |
| Fixe moteur | `network-timeout` 60 ; `demuxer-lavf-o` seg_max_retry=300 ; `cache-pause-initial` yes ; `cache-pause-wait` 8 ; `demuxer-max-bytes` 256MiB ; `cache-on-disk` no (mobile) | — |
| Repli logiciel auto | bascule en logiciel après échec | — |

## 8. Config player / Scripts / Tuning

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Utiliser player.conf (`usePlayerConfig` renommé : utiliser config player) | oui/non | oui |
| Éditeur player.conf | texte, fichier `player.conf`, lignes `clé=valeur`, commentaires `#`, profils `[nom]` ignorés, préfixe `--` retiré, `no-` = no | vide |
| Utiliser scripts (`useScripts`) | oui/non | oui |
| Scripts | `.lua`, `.js`, `.so`, `.dll`, `.dylib` — import, suppression, liste désactivés (`disabledScripts`) | vide |
| Réglage fin (`tuning`) | oui/non — affiche les réglages suivants | non |
| Sync vidéo (`videoSync`, si tuning) | audio, display-resample, display-vdrop, desync | audio |
| Interpolation (`interpolation`, si tuning) | oui/non | non |
| Cache secondes (`cacheSeconds`, si tuning) | 10–1800 s | 300 s |
| Lecture anticipée (`readahead`, si tuning) | 5–300 s | 30 s |
| Threads décodeur (`decoderThreads`, si tuning) | 0–16 | 4 |
| Deband (`deband`, si tuning) | oui/non | non |
| Deband itérations (`debandIterations`, si tuning) | 1–8 | 2 |
| Deband seuil (`debandThreshold`, si tuning) | 0–200 | 64 |
| Downscaling correct (`correctDownscaling`, si tuning) | oui/non | oui |
| Upscaling sigmoïde (`sigmoidUpscaling`, si tuning) | oui/non | oui |
| Scale (`scale`, si tuning) | bilinear, spline36, ewa_lanczos, ewa_lanczossharp, mitchell, catmull_rom | spline36 |
| Cscale (`cscale`, si tuning) | mêmes valeurs | spline36 |
| Dscale (`dscale`, si tuning) | mêmes valeurs | mitchell |
| Tone mapping (`toneMapping`, si tuning) | auto, bt.2390, hable, mobius, reinhard, clip | auto |
| Pic cible (`targetPeak`, si tuning) | 10–1000 | 100 |

## 9. Lecteur externe / Cast / Lecture locale

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Lecteur externe — feuille | Copier URL ; Sélecteur (Android) ; Web Video Cast (Android) ; VLC (bureau/iOS) ; Player externe (bureau) | — |
| Lecteur externe — transmis | URL, titre, en-têtes user-agent/referer, sous-titres, pistes audio | — |
| Cast | feuille cast : épisodes, qualité, sous-titres, volume, vitesse | — |
| Ouvrir fichiers locaux | sélecteur de fichiers | — |
| Ouvrir dossier local | sélecteur de dossier | — |
| Flux réseau | URL manuelle | — |
| Torrent | magnet / fichier, lecture en streaming | — |
| Ouvrir livre local | sélecteur de livre | — |

## 10. Regarder — Anime

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Étage reprise (`watchResumeShelf`) | oui/non | oui |
| Vue par défaut (`watchDefaultView`) | 0 = liste, 1 = grille, 2 = confortable | 0 |
| Taille paquet épisodes (`watchChunkSize`) | 20, 30, 50, 100 | 30 |
| Afficher description (`watchShowDescription`) | oui/non | oui |
| Marquer appui long (`watchMarkOnLongPress`) | oui/non | oui |
| Correspondance source (`watchAutoMatch`) | closest, exact | closest |
| Source auto (`watchAutoSource`) | oui/non | oui |
| Qualité bande-annonce (`trailerQuality`) | 1080, 720, 480, 360 | 1080p |
| Afficher fillers (`watchShowFiller`) | oui/non | oui |
| Flouter non vus (`watchBlurUnwatched`) | oui/non | non |
| Suivi progression anime (`trackAnime`) | ask, always, never, off | ask |
| Fournisseurs métadonnées épisodes | anizip, kitsu, simkl, anilist, tenrai — ordre réordonnable, activation par fournisseur | — |
| Effacer cache métadonnées | action | — |
| Éditeur de disposition | surfaces : lecteur, lecteur manga, novel | — |
| Regarder ensemble (Together) | feuille, session partagée | — |
| Par média (`MediaWatchSettings`) | viewType, reverse (non), sourceId, sourceName, scanlators masqués, matchMode, metaSource, saison | — |

## 11. Bibliothèque / Listes / Recherche

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Tri liste (`ListSort`) | listOrder, score, title, updated, progress, released, average | listOrder |
| Tri inversé | oui/non | non |
| Tri anime / manga | préférences séparées | — |
| Recherche globale | écran recherche, filtres, tri `TRENDING_DESC` | — |
| Filtres recherche | non-dans-liste, année de début, autres filtres de service | — |
| Identification anime par capture | SauceNAO, clé API (`sauceNaoKey`) | vide |
| Recherche dans les réglages | recherche plein texte, toutes catégories | — |
| Recherche de sources | par titre, correspondance closest/exact | — |
| Recherche sous-titres en ligne | recherche en ligne, sélection auto par langue | — |

## 12. Téléchargement

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Téléchargements parallèles (`downloadParallel`) | 1, 2, 3, 4 | 2 |
| Connexions (`downloadConnections`) | 1, 2, 4, 8 | 4 |
| Limite de vitesse (`downloadSpeedLimit`) | 0 = illimité, 512 Ko/s, 1 Mo/s, 2 Mo/s, 5 Mo/s | 0 |
| Wi-Fi seulement (`downloadWifiOnly`) | oui/non | non |
| Données mesurées (`downloadMetered`) | oui/non | non |
| Notifications (`downloadNotify`) | live, done, off | live |
| Fichier info (`downloadInfoFile`) | oui/non | non |
| Suppression auto (`downloadAutoDelete`) | oui/non | non |
| Mode hors ligne (`offlineMode`) | auto, off, always | auto |
| Écritures en attente hors ligne | liste, rejouer | — |
| Téléchargement DASH | choix qualité + audio | — |
| Téléchargement multi-pistes | plusieurs sous-titres et audios par épisode | — |
| Quantité personnalisée, sélection multiple | dans listes épisodes/chapitres | — |

## 13. Extensions / Sources

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Gestionnaires d'extensions | par type : anime, manga, novel | — |
| Réglages par gestionnaire | écran réglages du gestionnaire actif | — |
| Charger icônes extensions (`loadExtensionIcon`) | oui/non | oui |
| Mise à jour auto runtimes (`autoUpdateRuntimes`) | oui/non | — |
| Addons | JVM, runtime player — installer / mettre à jour / désinstaller, progression | — |
| Outils de repo débloqués (`repoToolsUnlocked`) | oui/non | non |
| Ordre extensions | par extension et par type, liste | vide |
| Sources 18+ | masquer des flux et du sélecteur (option) | — |

## 14. Apparence

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Thème (`theme`) | oriax, saikou, rosePine, catppuccin, oneDark, gruvbox, nord, dracula, tokyoNight, github, everforest, kanagawa, monokai, solarized | oneDark |
| Mode thème (`themeMode`) | system, light, dark | system |
| Couleur personnalisée (`customColor`) | hex | `0xFF6200EE` |
| Utiliser couleur personnalisée (`useCustomColor`) | oui/non | non |
| Material You (`useMaterialYou`) | oui/non | non |
| Suivre pochette (`followCover`) | oui/non | non |
| Suivre pochette médias seulement (`followCoverMediaOnly`) | oui/non, si suivre pochette | non |
| Thème JSON (`useJsonTheme`, Linux) | oui/non | non |
| Taux de rafraîchissement élevé (`highRefreshRate`, Android) | oui/non | oui |
| Noir OLED (`isOled`) | oui/non | non |
| Mode verre (`useGlassMode`) | oui/non | non |
| Cadre étagère (`shelfFrame`) | oui/non | oui |
| Fond verre (`glassBackgroundUrl`) | URL / fichier | vide |
| Style de carte (`cardStyle`) | cozy + options JSON (coins, compteurs, badges) | cozy |
| Police personnalisée (`useCustomFont`, `customFontPath`) | oui/non + chemin | non / vide |

## 15. Général

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Langue app (`appLocale`) | 40+ langues, code langue | en |
| Service (`service`) | anilist + autres services | anilist |
| Vitesse animation (`animationSpeed`) | 0–3,0, 0 = désactivée | 1,0 |
| Action fermeture (`closeAction`, bureau) | quit, whenBusy, always | whenBusy |
| Navigation manette (`gamepadNav`) | oui/non | oui |
| Verrouillage app (`appLockHash`) | code PIN, hash | vide |
| Verrouillage biométrique (`appLockBiometric`) | oui/non, si code défini | non |
| Délai verrouillage (`appLockDelay`) | 0, 1, 2, 5, 10, never (minutes) | 1 |
| Partager analyses (`shareAnalytics`) | oui/non | oui |
| Mode incognito (`incognito`) | oui/non | non |
| Bloquer modifications incognito (`incognitoBlockEdits`) | oui/non | non |
| Raccourcis — app / lecteur / roman (`shortcutsApp`, `shortcutsPlayer`, `shortcutsReader`) | oui/non par groupe | oui / oui / oui |
| Raccourcis clavier | éditables par groupe et par action | — |
| Dossier personnalisé (`customPath`) | chemin dossier | vide |
| Gestionnaire de cache différent (`useDifferentCacheManager`) | oui/non | non |
| Sauvegarde / restauration | feuille sauvegarde, mot de passe si protégée | — |
| Ouvrir liens dans l'app | réglages liens système | — |
| Commentaires — activés (`commentsEnabled`) | oui/non | oui |
| Commentaires — alertes (`commentsAlerts`) | oui/non | oui |
| Commentaires — intervalle (`commentsPollMinutes`) | minutes | 5 |
| Commentaires — tri (`commentsSort`) | newest | newest |
| Commentaires — règles vues (`commentsRulesSeen`) | oui/non | non |
| Alertes activité (`activityAlerts`) | oui/non | non |
| Intervalle activité (`activityPollMinutes`) | minutes | 4 |
| Types activité muets (`activityMutedKinds`) | texte | vide |

## 16. Réseau

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| User-Agent personnalisé (`customUserAgent`) | texte | vide (= défaut) |
| User-Agent récupéré (`fetchedUserAgent`) | texte, WebView | vide |
| DNS personnalisé (`customDnsUrl`) | URL DoH, ex. `https://cloudflare-dns.com/dns-query` | vide (= défaut) |
| Proxy (`proxyUrl`) | http, socks5 — hôte, port, utilisateur, mot de passe, test de connexion | vide (= aucun) |
| Vérifier TLS (`verifyTls`) | oui/non | oui |
| Effacer cookies | action | — |

## 17. Compte / Synchronisation / Services

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Service de suivi | AniList, MyAnimeList, Kitsu, Simkl, Anime-Planet, MangaUpdates, MangaBaka, Trakt, Comick, Extension | AniList |
| Connexion / déconnexion | par service | — |
| Ordre services (`serviceOrder`) | liste | vide |
| Services masqués (`servicesHidden`) | liste | vide |
| Sync désactivée par service (`syncDisabled`) | liste | vide |
| Sync à l'édition (`syncOnEdit`) | oui/non | non |
| Sync auto (`syncAuto`) | oui/non | non |
| Sync confirmer (`syncConfirm`) | oui/non | oui |
| Sync privée (`syncPrivate`) | ask + autres | ask |
| Sync ajouter manquants (`syncAddMissing`) | oui/non | oui |
| Sync supprimer (`syncDelete`) | oui/non | non |
| Sync seulement avant (`syncOnlyForward`) | oui/non | oui |
| Sync réglages (`settingsSync`) | oui/non, via Gist GitHub privé | non |
| Catégories sync réglages (`settingsSyncCategories`) | THEME, COMMON, PLAYER, READER, OTHER | toutes |
| Sync locale (`settingsSyncLocal`) | subtitles, pictureColors | — |
| Sync titres (`settingsSyncTitles`) | oui/non | oui |
| Gist sync (`settingsSyncGist`, `settingsSyncUser`) | texte | vide |
| Jeton GitHub (`githubToken`) | texte protégé | vide |
| Phrase secrète sync (`settingsSyncPassphrase`) | texte protégé | vide |
| Dernière sauvegarde (`lastBackupAt`) | horodatage | vide |
| Sync principale (`syncMain`) | texte | vide |

## 18. Notifications

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Notifications par service | réglages propres à chaque service | — |
| Alertes sources (`sourceAlerts`) | oui/non | — |
| Ignorer non commencées (`sourceSkipUnstarted`) | oui/non | — |
| Ignorer non vues (`sourceSkipUnseen`) | oui/non | — |
| Gérer abonnements sources | liste abonnements | — |
| Vérifier maintenant | action | — |
| Commentaires — alertes | oui/non | oui |
| Commentaires — intervalle | minutes | 5 |

## 19. Discord

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Rich Presence (`discordRpc`) | oui/non | non |
| Navigation (`discordBrowsing`) | oui/non | oui |
| Images (`discordImages`) | oui/non | oui |
| Boutons (`discordButtons`) | oui/non | oui |
| Minuteur (`discordTimer`) | oui/non | oui |
| Masquer titres (`discordHideTitles`) | oui/non | non |
| Activité (`discordActivity`) | auto, playing, watching, listening, competing | auto |
| Statut (`discordStatus`) | online, idle, dnd, invisible | online |
| En direct (`discordLive`) | oui/non | non |
| Statut personnalisé (`discordCustomStatus`) | texte | vide |
| Mode nom (`discordNameMode`) | app, title, custom | app |
| Nom personnalisé (`discordCustomName`) | texte | vide |
| Affichage statut (`discordStatusDisplay`) | name, state, details | name |
| Modèles détails / état (`discordDetailsTemplate`, `discordStateTemplate`) | texte, variables | vide |
| Grande image (`discordLargeImage`) | auto, cover, logo | auto |
| Petite image (`discordSmallImage`) | auto, none | auto |
| Style minuteur (`discordTimerStyle`) | auto, elapsed, remaining | auto |
| Bouton média (`discordMediaButton`) | oui/non | oui |
| Bouton app (`discordAppButton`) | oui/non | oui |
| Bouton personnalisé — libellé / URL (`discordButtonLabel`, `discordButtonUrl`) | texte | vide |
| Texte privé (`discordPrivateText`) | texte | vide |
| Afficher en train de regarder (`discordShowWatching`) | oui/non | oui |
| Afficher en train de lire (`discordShowReading`) | oui/non | oui |
| Aperçu | watching, reading, browsing, live | — |

## 20. Mises à jour / À propos

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Vérifier mises à jour (`checkForUpdates`) | oui/non | oui |
| Canal mise à jour (`updateChannel`) | stable, prerelease, alpha | stable |
| Mises à jour ignorées (`skippedUpdates`) | liste | vide |
| Vérifier maintenant | action | — |
| Version | affichage | 1.2.2 |
| Contributeurs | écran | — |
| Forks | écran | — |
| Fichier journal | partager | — |
| Supprimer journaux | action | — |
| GitHub, Discord, Soutenir | liens | — |

## 21. Lecteur manga / novel

| Paramètre | Valeurs / options | Défaut |
|---|---|---|
| Mode (`mode`) | auto, rtl, ltr, vertical, webtoon, continuous | ltr |
| Zones de tap (`tapZones`) | default, lshaped, kindle, edge, off | default |
| Inverser taps (`invertTaps`) | oui/non | non |
| Échelle (`scale`) | fit, width, height, original, smart | fit |
| Double page (`doublePage`) | oui/non | non |
| Double-tap zoom (`doubleTapZoom`) | oui/non | oui |
| Animer (`animate`) | oui/non | oui |
| Marge latérale (`sidePadding`) | 0–… | 0 |
| Écart pages (`pageGap`) | 0–… | 0 |
| Rogner bords (`cropBorders`) | oui/non | non |
| Appui long sauvegarder (`longPressSave`) | oui/non | oui |
| Chapitre suivant auto (`autoNext`) | oui/non | oui |
| Préchargement (`preload`) | 1–… | 3 |
| Vitesse défilement auto (`autoScrollSpeed`) | 1–… | 4 |
| Touches volume (`volumeKeys`) | oui/non | non |
| Fond (`background`) | black, gray, white, theme | theme |
| Filtre (`filter`) | none, grayscale, invert, sepia | none |
| Qualité filtre (`filterQuality`) | none, low, medium, high, lanczos | medium |
| Assombrir (`dim`) | 0–… | 0 |
| Numéro de page (`pageNumber`) | oui/non | oui |
| Plein écran (`fullscreen`) | oui/non | oui |
| Écran allumé (`keepOn`) | oui/non | oui |
| Orientation (`orientation`) | free, portrait, landscape | free |
| Sauvegarder progression (`saveProgress`) | oui/non | oui |
| Suivi progression manga (`trackManga`) | ask, always, never, off | ask |
| Novel — taille (`novelSize`) | … | 18 |
| Novel — hauteur ligne (`novelLineHeight`) | … | 1,7 |
| Novel — marge (`novelMargin`) | … | 20 |
| Novel — paragraphe (`novelParagraph`) | … | 12 |
| Novel — espacement lettres (`novelLetterSpacing`) | … | 0 |
| Novel — thème (`novelTheme`) | theme, light, sepia, dark, black | theme |
| Novel — justifier (`novelJustify`) | oui/non | non |
| Novel — gras (`novelBold`) | oui/non | non |
| Novel — retrait (`novelIndent`) | oui/non | non |
| Novel — paginé (`novelPaged`) | oui/non | non |
| Novel — tap pour tourner (`novelTapPaging`) | oui/non | non |
| Novel — traduction bilingue (`translateBilingual`) | oui/non | non |
| Novel — traduire vers (`translateTo`) | langue | vide |
| Novel — voix (`speechVoice`) | voix | vide |
| Novel — débit voix (`speechRate`) | … | 100 |
| Novel — hauteur voix (`speechPitch`) | … | 100 |

## 22. Outils de recherche

| Outil | Détail |
|---|---|
| Recherche dans les réglages | recherche plein texte, toutes catégories, recherche par catégorie |
| Recherche globale | écran recherche, filtres, tri |
| Recherche de sources | correspondance closest / exact, source auto |
| Identification anime par capture | SauceNAO, clé API |
| Recherche de sous-titres en ligne | recherche en ligne, sélection auto par langue |
| Recherche dans la bibliothèque | tri listOrder / score / title / updated / progress / released / average, inversé |
| Recherche de modèles / services | sélecteur de service, ordre et masquage des services |

## Limites

- `lib/Screen/Player/Components/PlayerSheets.dart` : plages exactes des curseurs couleur et du délai sous-titres/audio non bornées dans le code lu — valeurs live, défaut 0.
- Recherche : tris et filtres exacts par service non tous listés dans le code lu — tri global `TRENDING_DESC` vérifié dans `SearchState.dart`.
- Notifications par service : réglages propres à chaque service, non détaillés ici.
