# CloudStream 3 — Tous les paramètres — Android

**Source :** `github.com/recloudstream/cloudstream`, branche master — **v4.9.1 « November Update Patch 1 » du 2026-11-09**, pré-release du 2026-11-28, v4.9.0 du 2026-11-08, v4.8.0 du 2026-07-10. Licence GPL-3.0. Layouts : Téléphone / TV / Émulateur. Lecteur interne : AndroidX Media3 / ExoPlayer.
**Fichiers :** `app/src/main/res/xml/settings_player.xml`, `settings_general.xml`, `settings_ui.xml`, `settings_providers.xml`, `settings_account.xml`, `settings_updates.xml`, `app/src/main/res/values/array.xml`, `ui/settings/SettingsPlayer.kt`, `SettingsPlayerScreen.kt`, `SettingsUIScreen.kt`, `SettingsGeneralScreen.kt`, `SettingsProvidersScreen.kt`, `SettingsAccountScreen.kt`, `SettingsUpdatesScreen.kt`, `ui/settings/extensions/ExtensionsScreen.kt`, `ui/subtitles/SubtitlesFragment.kt`, `README.md`.

## 1. Lecteur — `SettingsPlayer` / `SettingsPlayerScreen`, `settings_player.xml`

### Lecteur par défaut
- **Lecteur vidéo préféré** (`player_default_key` / `settings.player.defaultPlayer`) : Lecteur intégré (défaut, valeur `""`), VLC, player, Web Video Cast, Navigateur web — liste des lecteurs détectés sur l'appareil

### Fonctionnalités
- **Synchronisation des épisodes** (`episode_sync_enabled_key` / `episodeSync`) : oui/non — défaut : oui
- **Priorité des sources** (`player_source_priority_key`) : dialogue profils de qualité — sources par défaut, ordre / priorité par qualité
- **Picture-in-picture** (`pip_enabled_key` / `pipEnabled`) : oui/non — défaut : oui
- **Redimensionner le lecteur** (`player_resize_enabled_key` / `resizeEnabled`) : oui/non — défaut : oui — modes en lecture : Adapter à l'écran (Fit), Étirer (Stretch), Zoom
- **Vitesse de lecture** (`playback_speed_enabled_key` / `speedEnabled`, anciennement Eigengravy mode) : oui/non — défaut : non
- **Compresseur audio** (`compressor_enabled_key` / `compressorEnabled`) : oui/non — défaut : non
- **Accélération** (`speedup_key` / `tiktokEnabled`, titre Speedup) : oui/non — défaut : non — masqué sur TV / Émulateur
- **Lecture auto de l'épisode suivant** (`autoplay_next_key` / `autoPlayEnabled`) : oui/non — défaut : oui
- **Démarrer en pause** (`startPaused`) : oui/non
- **Sauter l'opening** (`enable_skip_op_from_database` / `skipOpEnabled`, vidéo skip OP) : oui/non — défaut : oui — sources : base de données, AnimeSkip
- **Rotation vidéo (bouton)** (`rotate_video_key` / `rotateButtonEnabled`) : oui/non — défaut : non — masqué sur TV / Émulateur
- **Rotation auto vidéo** (`auto_rotate_video_key` / `autoRotateEnabled`) : oui/non — défaut : oui — masqué sur TV / Émulateur
- **Aperçu sur la seekbar** (`preview_seekbar_key` / `previewBarEnabled`) : oui/non — défaut : oui — masqué sur TV
- **Luminosité supplémentaire** (`extra_brightness_key` / `extraBrightnessEnabled`) : oui/non — défaut : non
- **Lecture tunnelée** (`tunneledPlayback`) : oui/non
- **Verrouillage du lecteur** (en lecture, mobile uniquement) : verrouille boutons + gestes jusqu'au déverrouillage
- **Qualité de lecture** (`quality_pref_key`, code dans `SettingsPlayer.kt`, commenté dans `settings_player.xml`) : valeurs Qualities, ordre inversé, sans Unknown
- **Qualité sur données mobiles** (`quality_pref_mobile_data_key`, code, commenté dans `settings_player.xml`) : mêmes valeurs Qualities

### Disposition du lecteur
- **Limite du titre** (`prefer_limit_title_key` / `limitPlayerTitle`) : Aucune (0), 16 caractères, 32 caractères, 64 caractères, 128 caractères, Masquer le titre (-1) — défaut : 0
- **Masquer les noms des contrôles** (`hide_player_control_names_key` / `hidePlayerControlNames`) : oui/non — défaut : non — Téléphone / Émulateur uniquement
- **Infos affichées sur le titre** (`prefer_limit_show_player_info`) : multi-choix — Nom de la source (défaut : oui), Résolution (défaut : oui), Infos média (défaut : non)
- **Nom de la source** (`showName`) : oui/non
- **Résolution** (`showResolution`) : oui/non
- **Infos vidéo** (`showMediaInfo`) : oui/non
- **Métadonnées du lecteur** : voir §6

### Gestes
- **Glisser horizontal pour chercher** (`swipe_enabled_key` / `swipeHorizontalEnabled`) : oui/non — défaut : oui
- **Glisser vertical pour changer** (`swipe_vertical_enabled_key` / `swipeVerticalEnabled`) : oui/non — défaut : oui — droite : volume, gauche : luminosité
- **Double-tap pour chercher** (`double_tap_enabled_key` / `doubleTapToSeekEnabled`) : oui/non — défaut : non
- **Double-tap pour pause** (`double_tap_pause_enabled_key` / `doubleTapToPauseEnabled`) : oui/non — défaut : non — double-tap au centre
- **Durée du double-tap** (`double_tap_seek_time_key` / `doubleTapTime`) : curseur 5–60 s, pas de 5 s — défaut : 10 s
- **Gestes** : non disponibles sur TV

### Android TV
- **Seek TV, interface affichée** (`android_tv_interface_on_seek_key` / `tvSeekOnTime`) : curseur 5–60 s, pas de 5 s — défaut : 30 s
- **Seek TV, interface masquée** (`android_tv_interface_off_seek_key` / `tvSeekOffTime`) : curseur 5–60 s, pas de 5 s — défaut : 10 s
- **Catégorie Android TV** : masquée sur Téléphone

### Cache / tampon vidéo
- **Tampon disque** (`video_buffer_disk_key` / `bufferDiskMB`) : Automatique (0), 10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 150, 200, 250, 300, 350, 400, 450, 500 Mo — défaut : 0
- **Tampon RAM** (`video_buffer_size_key` / `bufferRamMB`) : mêmes valeurs — défaut : 0
- **Durée du tampon** (`video_buffer_length_key` / `bufferTimeSec`) : Automatique (0), 1 min, 1 min 30 s, 2 min, 2 min 30 s, 3 min, 3 min 30 s, 4 min, 5 min, 6 min, 7 min, 8 min, 9 min, 10 min, 15 min, 20 min, 30 min — valeurs 0, 60, 90, 120, 150, 180, 210, 240, 300, 360, 420, 480, 540, 600, 900, 1200, 1800 s — défaut : 0
- **Vider le cache vidéo** (`video_buffer_clear_key`) : action, taille du dossier cache affichée

### En lecture (contrôles du lecteur intégré)
- Vitesse, redimensionnement, rotation, verrouillage, PiP, pistes vidéo / audio / sous-titres, sélection de la source, qualité, synchronisation des sous-titres, Chromecast, aperçu des images sur la seekbar, navigation épisode précédent / suivant, lecture en arrière-plan / notification

## 2. Décodeur
- **Décodage logiciel — vidéo** (`software_decoding_key` / `videoSoftwareDecoding`) : Automatique (-1), HW+SW (0), SW+HW (2), HW+ (3), HW (1) — écran ancien ; nouvel écran : Automatique, Matériel, Logiciel puis Matériel, Matériel puis Logiciel
- **Décodage logiciel — audio** (`audioSoftwareDecoding`) : Automatique, Matériel, Logiciel puis Matériel, Matériel puis Logiciel
- **Lecture tunnelée** (`tunneledPlayback`) : oui/non
- **Upscaling / shaders** : absent vérifié — aucun réglage Anime4K, shader, upscaling, débruitage, netteté, HDR / tone mapping dans les fichiers de réglages lus
- **Décodeur interne** : Media3 / ExoPlayer, pistes vidéo / audio / sous-titres, DRM

## 3. Sous-titres — `SubtitlesFragment.kt`, `settings_player.xml`

### Écrans
- **Réglages des sous-titres** (`subtitle_settings_key`) : `SubtitlesFragment`
- **Réglages des sous-titres Chromecast** (`subtitle_settings_chromecast_key`) : `ChromecastSubtitlesFragment`

### Style — `SaveCaptionStyle`, défauts
- **Couleur du texte** (`foregroundColor`) : sélecteur de couleur, curseur alpha — défaut : blanc — appui long : réinitialiser
- **Couleur du contour** (`edgeColor`) : sélecteur de couleur, curseur alpha — défaut : noir — appui long : réinitialiser
- **Couleur de fond** (`backgroundColor`) : sélecteur de couleur, curseur alpha — défaut : transparent — appui long : réinitialiser
- **Couleur de la fenêtre** (`windowColor`) : sélecteur de couleur, curseur alpha — défaut : transparent — appui long : réinitialiser
- **Type de contour** (`edgeType`) : Aucun, Contour (Outline, défaut), Enfoncé (Depressed), Ombre portée (Drop Shadow), Surélevé (Raised) — appui long : Outline
- **Taille du contour** (`edgeSize`) : Normal (null), 1–60 px — appui long : Normal
- **Taille de la police** (`fixedTextSize`) : Normal (null, 25 sp appliqué), 6–60 sp — appui long : Normal
- **Police** (`font` / `typefaceFilePath`) : Normal, Trebuchet MS, Netflix Sans, Google Sans, Open Sans, Futura, Consola, Gotham, Lucida Grande, STIX General, Times New Roman, Verdana, Ubuntu, Comic Sans, Poppins, + polices personnalisées .ttf / .otf du dossier `Fonts` (fichiers externes de l'app) — appui long : Normal
- **Élévation** (`elevation`) : Aucune (0), 10–400 dp par pas de 10 — défaut : 20 dp — appui long : 20 dp
- **Rayon du fond** (`backgroundRadius`) : Aucun (null), 5–50 px par pas de 5 — appui long : Aucun
- **Alignement** (`alignment`) : Automatique (null), Bas gauche, Bas centre, Bas droite, Milieu gauche, Milieu centre, Milieu droite, Haut gauche, Haut centre, Haut droite
- **Majuscules** (`upperCase`) : oui/non — défaut : non
- **Gras** (`bold`) : oui/non — défaut : non
- **Italique** (`italic`) : oui/non — défaut : non
- **Supprimer les indications sonores** (`removeCaptions`) : oui/non — défaut : non — supprime le texte entre `[ ]`, `( )`, `{ }`
- **Supprimer le superflu** (`removeBloat`) : oui/non — défaut : oui

### Langues
- **Sélection auto de la langue** (`subs_auto_select`, `SUBTITLE_AUTO_SELECT_KEY`) : Aucune, + toutes les langues (tags IETF, triées par nom avec drapeau) — défaut : `en` — appui long : `en`
- **Langues de téléchargement** (`subs_auto_download`, `SUBTITLE_DOWNLOAD_KEY`) : multi-sélection, toutes les langues (tags IETF) — défaut : `["en"]` — appui long : `["en"]`
- **Filtrer par langue des sous-titres** (`filter_sub_lang_key`) : oui/non — défaut : non

### Sources en lecture
- Fournisseur (automatique), Fichier (manuel, sur l'appareil), Internet : OpenSubtitles (connexion requise), Addic7ed, Index
- **Synchronisation** : en lecture, Sync Subtitles, délai positif / négatif
- **Encodages** (`subtitles_encoding_list` / `subtitles_encoding_values`, `array.xml`) : Automatique (vide), UTF-8, UTF-16, UTF-16BE, UTF-16LE, GB18030, ISO-8859-15, Windows-1252, IBM850, ISO-8859-2, Windows-1250, ISO-8859-3, ISO-8859-10, Windows-1251, KOI8-R, KOI8-U, ISO-8859-6, Windows-1256, ISO-8859-7, Windows-1253, ISO-8859-8, Windows-1255, ISO-8859-9, Windows-1254, ISO-8859-11, Windows-874, ISO-8859-13, Windows-1257, ISO-8859-14, ISO-8859-16, ISO-2022-CN-EXT, EUC-CN, ISO-2022-JP-2, EUC-JP, Shift_JIS, CP949, ISO-2022-KR, Big5, ISO-2022-TW, Big5-HKSCS, VISCII, Windows-1258

## 4. Audio (lecteur vidéo uniquement)
- **Décodage logiciel audio** : voir §2 — Automatique, Matériel, Logiciel puis Matériel, Matériel puis Logiciel
- **Compresseur audio** : voir §1 — oui/non, défaut : non
- **Piste audio** : sélection en lecture parmi les pistes de la vidéo
- **Accélération** : voir §1

## 5. Général / Téléchargement — `SettingsGeneralScreen.kt`, `settings_general.xml`
- **Langue de l'app** (`locale_key` / `locale`) : toutes les langues de l'app, avec drapeaux — redémarrage de l'activité au changement
- **Mention légale** (`legal_notice_key`) : texte
- **Compteur** (`benene`) : compteur incrémenté au tap
- **Chemin de téléchargement** (`download_path_key` / `downloadPath`, `downloadPathVisual`) : sélecteur de dossier SAF (URI persistante)
- **Téléchargements parallèles** (`download_parallel_key` / `parallelDownloads`) : curseur 1–10 — défaut : 3
- **Connexions simultanées** (`download_concurrent_key` / `concurrentConnections`) : curseur 1–10 — défaut : 3
- **Optimisation de la batterie** (`battery_optimisation_key` / `batterOptimization`) : dialogue de demande d'exemption — Téléphone uniquement
- **Site de contournement** (`override_site_key`) : ajouter / supprimer un site
- **DNS** (`dns_key` / `dns`) : Aucun (0), Google (1), Cloudflare (2), AdGuard (4), DNS.WATCH (5), Quad9 (6), DNS.SB (7), Canadian Shield (8)
- **Proxy jsDelivr** (`jsdelivr_proxy_key` / `jsdelivrProxy`) : oui/non — défaut : non
- **Liens** : GitHub, QuickNovel, Discord, Wiki CloudStream

## 6. Interface — `SettingsUIScreen.kt`, `settings_ui.xml`
- **Couleur principale** (`primary_color_key` / `primaryColor`) : Normal, Dandelion Yellow, Carnation Pink, Orange, Dark Green, Maroon, Navy Blue, Grey, White, Cool Blue, Brown, Cool, Fire, Burple, Green, Apple, Banana, Party, Pink Pain, Lavender, Material You, Material You (Secondary) — valeurs : Normal, DandelionYellow, CarnationPink, Orange, DarkGreen, Maroon, NavyBlue, Grey, White, CoolBlue, Brown, Blue, Red, Purple, Green, GreenApple, Banana, Party, Pink, Lavender, Monet, Monet2 — Monet / Monet2 retirés sous Android 12
- **Thème de l'app** (`app_theme_key` / `theme`) : Dark, Gray, Amoled, Flashbang, System, Material You, Dracula, Lavender Dreams, Silent Blue — valeurs : AmoledLight, Black, Amoled, Light, System, Monet, Dracula, Lavender, SilentBlue — Monet retiré sous Android 12, System retiré sous Android 10
- **Disposition de l'app** (`app_layout_key` / `layout`) : Automatique (-1), Téléphone (0), TV (1), Émulateur (2)
- **Titre en bas** (`bottom_title_key` / `bottomTitle`) : oui/non — défaut : oui
- **Surbalayage TV** (`overscan_key` / `overscanDp`) : curseur 0–100 dp — défaut : 0 — TV uniquement
- **Taille des affiches** (`poster_size_key` / `posterSize`) : curseur 0–15 — défaut : 0
- **Affichage des affiches** (`poster_ui_key`) : multi-choix — Note, Épisode, Titre, HD, Doublé, Sous-titré — tous oui/non
- **Recherche avancée** (`advanced_search`) : oui/non — défaut : oui
- **Suggestions de recherche** (`search_suggestions_enabled` / `searchSuggestions`) : oui/non — défaut : oui
- **Afficher les bandes-annonces** (`show_trailers_key` / `trailersEnabled`) : oui/non — défaut : oui
- **Affiches Kitsu** (`show_kitsu_posters_key` / `kitsuPostersEnabled`) : oui/non — défaut : oui
- **Afficher le casting** (`show_cast_in_details_key` / `castEnabled`) : oui/non — défaut : oui
- **Afficher les fillers** (`show_fillers_key` / `fillersEnabled`) : oui/non — défaut : non
- **Overlay des métadonnées du lecteur** (`show_player_metadata_key` / `showMetadataOverlay`) : oui/non — défaut : oui
- **Horloge TV** (`tv_layout_clock_key` / `showClock`) : oui/non — défaut : non — TV uniquement
- **Bouton aléatoire** (`random_button_key` / `randomButtonEnabled`) : oui/non — défaut : non
- **Confirmer avant de quitter** (`confirm_exit_key` / `confirmExit`) : Automatique (-1), Afficher (0), Ne pas afficher (1)
- **Filtre de qualité de recherche** (`pref_filter_search_quality_key` / `filterQuality`) : multi-sélection — BluRay, Cam, CamRip, DVD, HD, HQ, HdCam, Telecine, Telesync, WorkPrint, SD, 4K, UHD, SDR, HDR, WebRip
- **Afficher doublé / sous-titré** (`display_sub_key` / `displayDubSub`) : multi-sélection — Aucun, Doublé, Sous-titré

## 7. Extensions / Sources — `SettingsProvidersScreen.kt`, `ExtensionsScreen.kt`, `settings_providers.xml`
- **Langues des extensions** (`provider_lang_key` / `extensionLanguages`) : multi-sélection — Toutes les langues + langues des extensions installées (distinctes, triées)
- **Type de média préféré** (`prefer_media_type_key` / `preferredMedia`) : multi-sélection — Série TV, Anime, OVA, Film d'anime, Dessin animé, Documentaire, Film, Torrent, Drama asiatique, Live, Autres, NSFW, Musique, Livre audio, Média personnalisé, Audio, Podcast, Vidéo — Film sélectionne aussi Film d'anime
- **Activer NSFW sur les extensions** (`enable_nsfw_on_providers_key` / `enableNsfwOnProviders`) : oui/non — défaut : non — appliqué au redémarrage
- **Tester les extensions** (`test_providers_key`) : écran de test des extensions
- **Dépôts** : Ajouter un dépôt (URL ou shortcode), Supprimer un dépôt, Recharger un dépôt, Supprimer les extensions d'un dépôt, Supprimer tous les dépôts (debug uniquement)
- **Extensions** : Installer, Télécharger, Supprimer, Mettre à jour, Mettre à jour toutes les extensions, Activer / Désactiver, Détails : description, auteurs, version, statut (Down, Ok, Slow, Beta), taille, types, langue, URL du dépôt, icône
- **Recherche d'extensions** : texte libre, filtres par langue, filtres par type (Films, Séries TV, Anime, Dessins animés, Drama asiatique, Live, Documentaires, Torrent, Audio, NSFW, Autres)
- **Téléchargement auto des extensions** (`auto_download_plugins_key`, valeurs `array.xml`) : Désactivé, Langue des sous-titres, Tous, NSFW — écran de mise à jour commenté dans `SettingsUpdatesScreen.kt`
- **Aucune source fournie par défaut** : extensions à installer pour ajouter des sources

## 8. Comptes — `SettingsAccountScreen.kt`, `settings_account.xml`
- **Comptes de suivi** : MyAnimeList, Kitsu, AniList, Simkl — connexion, infos de connexion, déconnexion
- **Comptes de sous-titres** : OpenSubtitles, SubDL — connexion (identifiant + mot de passe pour OpenSubtitles)
- **AnimeSkip** : connexion simple
- **Ignorer la sélection de compte au démarrage** (`skip_startup_account_select_key` / `skipAccountSelection`) : oui/non — défaut : non
- **Biométrie** (`biometric_key` / `biometrics`) : oui/non — défaut : non — Téléphone uniquement, verrouillage PIN / mot de passe requis, sauvegarde déclenchée à l'activation

## 9. Mises à jour / Sauvegarde — `SettingsUpdatesScreen.kt`, `settings_updates.xml`
- **Vérifier les mises à jour** (`manual_check_update_key`) : action, version actuelle affichée
- **Installer la pré-release** (`install_prerelease_key`) : action — version stable uniquement
- **Installateur APK** (`apk_installer_key` / `apkInstaller`) : Installateur de paquets (0), Legacy (1)
- **Mises à jour auto de l'app** (`auto_update_key` / `showAppUpdates`) : oui/non — défaut : oui
- **Mises à jour auto des extensions** (`auto_update_plugins_key` / `autoUpdate`) : oui/non — défaut : oui
- **Sauvegarde** (`backup_key`) : action Sauvegarder
- **Fréquence de sauvegarde auto** (`automatic_backup_key` / `backup.frequency`) : Aucune (0), 3 h (3), 6 h (6), 12 h (12), 24 h (24), 3 j (72), 7 j (168) — valeurs en heures
- **Chemin de sauvegarde** (`backup_path_key` / `backup.path`, `backup.visualPath`) : sélecteur de dossier SAF
- **Restaurer** (`restore_key`) : action Restaurer
- **Journal** (`show_logcat_key`) : afficher le logcat
- **Refaire la configuration** (`redo_setup_key`) : relance l'écran de configuration initiale (langue)

## 10. Outils de recherche
- **Recherche dans les réglages** : écrans `SearchableSettings`, recherche plein texte des réglages
- **Recherche avancée** : oui/non, défaut : oui — voir §6
- **Suggestions de recherche** : oui/non, défaut : oui — voir §6
- **Filtre de qualité de recherche** : 16 qualités, voir §6
- **Recherche d'extensions** : texte + filtres langue / type, voir §7
- **Tester les extensions** : voir §7
- **Recherche de sous-titres en ligne** : OpenSubtitles, Addic7ed, Index — voir §3

## 11. Bibliothèque / Accueil — vérifié dans le README
- **Signets** : oui
- **Téléphone et TV** : oui
- **Chromecast** : oui — contrôleur mini : Retour 30 s, Lecture / Pause, Avance 30 s ; contrôleur étendu : mêmes boutons + bouton de saut d'opening
- **Suivi** : oui — comptes MAL / Kitsu / AniList / Simkl, voir §8
- **Écran de réglages dédié à la bibliothèque** : absent dans les fichiers de réglages lus

## Limites
- Qualité de lecture (`quality_pref_key`, `quality_pref_mobile_data_key`) : code présent dans `SettingsPlayer.kt`, entrées commentées dans `settings_player.xml` — valeurs exactes de Qualities non relevées dans les fichiers lus.
- Téléchargement auto des extensions : liste commentée dans `SettingsUpdatesScreen.kt`.
- Aucun réglage d'upscaling / shader / HDR / tone mapping trouvé dans les fichiers de réglages lus.
