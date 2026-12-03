# Aniyomi — TOUS les paramètres — Android

**Source :** `github.com/aniyomiorg/aniyomi`, branche `main`, clone du 2026-12-02 — **version v0.18.2.1 du 2026-09-14** (v0.18.2.0 du 2026-09-14). Android 8.0+, licence Apache 2.0. Fichiers principaux lus : `app/src/main/java/eu/kanade/tachiyomi/ui/player/settings/PlayerPreferences.kt`, `DecoderPreferences.kt`, `AudioPreferences.kt`, `SubtitlePreferences.kt`, `GesturePreferences.kt`, `AdvancedPlayerPreferences.kt`, `app/src/main/java/eu/kanade/presentation/more/settings/screen/player/PlayerSettingsPlayerScreen.kt`, `PlayerSettingsDecoderScreen.kt`, `PlayerSettingsGesturesScreen.kt`, `PlayerSettingsSubtitleScreen.kt`, `PlayerSettingsAudioScreen.kt`, `PlayerSettingsAdvancedScreen.kt`, `PlayerSettingsTorrentScreen.kt`, `PlayerSettingsMainScreen.kt`, `PlayerSettingsCustomButtonScreen.kt`, `player/editor/PlayerSettingsEditorScreenModel.kt`, `app/src/main/java/eu/kanade/tachiyomi/ui/player/PlayerEnums.kt`, `controls/PlayerPanels.kt`, `controls/components/panels/SubtitleSettingsTypographyCard.kt`, `SubtitleSettingsColorsCard.kt`, `SubtitleSettingsMiscellaneousCard.kt`, `VideoFiltersPanel.kt`, `SubtitleDelayPanel.kt`, `AudioDelayPanel.kt`, `app/src/main/java/eu/kanade/presentation/more/settings/screen/SettingsMainScreen.kt`, `SettingsAppearanceScreen.kt`, `SettingsLibraryScreen.kt`, `SettingsReaderScreen.kt`, `SettingsDownloadScreen.kt`, `SettingsDataScreen.kt`, `SettingsBrowseScreen.kt`, `SettingsTrackingScreen.kt`, `SettingsSecurityScreen.kt`, `SettingsAdvancedScreen.kt`, `app/src/main/java/eu/kanade/tachiyomi/ui/reader/setting/ReaderPreferences.kt`, `ReadingMode.kt`, `ReaderOrientation.kt`, `app/src/main/java/eu/kanade/domain/ui/model/AppTheme.kt`, `ThemeMode.kt`, `StartScreen.kt`, `NavStyle.kt`, `TabletUiMode.kt`, `CHANGELOG.md`, docs `aniyomi.org/docs/guides/player-settings/` et `/docs/guides/video-player/sheets`.

> Sans explication, juste noms + valeurs + sous-options. Valeurs par défaut entre parenthèses quand elles figurent dans le code lu. « Non vérifié » = non lu dans les fichiers ci-dessus, non inventé.

---

## 1. Lecteur interne — `PlayerPreferences.kt` / `PlayerSettingsPlayerScreen.kt`

### Général
- **Marquer l'épisode comme vu à** (`pref_progress_preference`) : 100 %, 95 %, 90 %, 85 % (défaut), 80 %, 75 %, 70 %
- **Conserver la position de lecture sur les épisodes vus** (`pref_preserve_watching_position`) : oui/non (non)
- **Orientation du lecteur** (`pref_default_player_orientation_type_key`) : Libre, Vidéo, Portrait, Portrait inversé, Portrait capteur, Paysage, Paysage inversé, Paysage capteur (défaut : Paysage capteur)
- **Lecture automatique de l'épisode suivant** (`pref_auto_play_enabled`) : oui/non (non)
- **Vitesse du lecteur** (`pref_player_speed`) : 1.0 (défaut)
- **Présélections de vitesse** (`default_speed_presets`) : 0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0, 3.5, 4.0
- **Inverser la durée** (`invert_duration`) : oui/non (non)
- **Ratio d'aspect** (`pref_player_aspect_state`) : Recadrer (Crop), Adapter (Fit, défaut), Étirer (Stretch)

### Contrôles
- **Autoriser les gestes dans les panneaux** (`pref_allow_gestures_in_panels`) : oui/non (non)
- **Afficher le cercle de chargement** (`pref_show_loading`) : oui/non (oui)
- **Afficher l'indicateur de chapitre actuel** (`pref_show_current_chapter`) : oui/non (oui)
- **Mémoriser et passer à la dernière luminosité utilisée** (`pref_remember_brightness`) : oui/non (non) ; **valeur luminosité** (`player_brightness_value`) : -1.0 (défaut)
- **Mémoriser et passer au dernier volume utilisé** (`pref_remember_volume`) : oui/non (non) ; **valeur volume** (`player_volume_value`) : -1.0 (défaut)

### Hôtes vidéo (Hosters)
- **Afficher les hôtes en échec** (`pref_show_failed_hosters`) : oui/non (non)
- **Afficher les hôtes vides** (`pref_show_empty_hosters`) : oui/non (non)

### Affichage
- **Plein écran** (`player_fullscreen`) : oui/non (oui) — Android 9+ seulement
- **Masquer les contrôles à l'ouverture du lecteur** (`player_hide_controls`) : oui/non (non)
- **Afficher le volume en pourcentage** (`pref_display_vol_as_per`) : oui/non (oui)
- **Afficher la barre de statut système avec les contrôles** (`pref_show_system_status_bar`) : oui/non (non)
- **Réduire les animations du lecteur** (`pref_reduce_motion`) : oui/non (non)
- **Temps avant masquage des contrôles** (`pref_player_time_to_disappear`) : 500, 1000, 1500, 2000, 2500, 3000, 3500, 4000 (défaut), 4500, 5000 ms
- **Opacité des panneaux** (`pref_panel_opacity`) : curseur 0–100 % (60 %)

### Saut d'intro / AniSkip
- **Activer le saut d'intro** (`pref_enable_skip_intro`) : oui/non (oui)
- **Saut automatique de l'intro** (`pref_enable_auto_skip_ani_skip`) : oui/non (non) — actif seulement si saut d'intro activé
- **Style Netflix pour le saut d'intro** (`pref_enable_netflixStyle_aniskip`) : oui/non (non) — actif seulement si saut d'intro activé
- **Temps d'attente avant saut** (`pref_waiting_time_aniskip`) : 5 (défaut), 6, 7, 8, 9, 10 s — actif seulement si saut d'intro activé
- **Activer AniSkip** (`pref_enable_ani_skip`) : oui/non (non) — actif seulement si saut d'intro activé ; nécessite un suivi AniList ou MyAnimeList
- **Désactiver AniSkip sur les chapitres** (`pref_disabled_ani_skip_chapters`) : oui/non (oui) — actif seulement si saut d'intro + AniSkip activés

### Picture-in-Picture (PiP)
- **Activer le PiP** (`pref_enable_pip`) : oui/non (oui) — affiché seulement si l'appareil supporte le PiP
- **Afficher les toasts d'épisode en PiP** (`pref_pip_episode_toasts`) : oui/non (oui) — actif seulement si PiP activé
- **Passer automatiquement en PiP en quittant le lecteur** (`pref_pip_on_exit`) : oui/non (non) — actif seulement si PiP activé
- **Remplacer par le précédent** (`pip_replace_with_previous`) : oui/non (non) — actif seulement si PiP activé

### Lecteur externe
- **Toujours utiliser un lecteur externe** (`pref_always_use_external_player`) : oui/non (non)
- **Préférence de lecteur externe** (`external_player_preference`) : Aucun (défaut, ""), + lecteurs installés détectés
- **Lecteurs externes supportés** : Just Player, MX Player, MX Player Free, MX Player Pro, VLC, playerKt, playerKt Preview, player Remote, Next Player, XPlayer, Web Video Caster
- **Intent externe** : titre `Anime - Épisode`, position reprise, `return_result`, headers HTTP, sous-titres (`subs`, `subs.name`, `subs.enable`, `subtitles_location` pour VLC)

---

## 2. Décodeur — `DecoderPreferences.kt` / `PlayerSettingsDecoderScreen.kt`

- **Essayer le décodage matériel** (`pref_try_hwdec`) : oui/non (oui)
- **Activer gpu-next** (`pref_gpu_next`) : oui/non (non) — vidéo violette possible si désactivé sur anciens téléphones
- **Debanding** (`pref_video_debanding`) : None (défaut), CPU, GPU
- **Utiliser le format YUV420P** (`use_yuv420p`) : oui/non (oui)
- **Mode de décodage matériel (feuille Plus, en lecture)** : Auto (auto-copy), Auto (auto), SW (no), HW (mediacodec-copy), HW+ (mediacodec)
- **Codecs matériels (librairie player)** : H.264, HEVC, MPEG-4, MPEG-2 Video, VP8, VP9, AV1
- **Upscaling / shaders** : aucun réglage Anime4K / upscaling dans les réglages UI lus ; upscaling uniquement via `player.conf` / scripts (voir §7)

### Filtres vidéo (panneau en lecture) — `VideoFilters`
- Luminosité (`brightness`) : -100 à +100 (0)
- Saturation (`saturation`) : -100 à +100 (0)
- Contraste (`contrast`) : -100 à +100 (0)
- Gamma (`gamma`) : -100 à +100 (0)
- Teinte (`hue`) : -100 à +100 (0)
- Bouton Réinitialiser ; avertissement affiché si gpu-next désactivé

---

## 3. Gestes — `GesturePreferences.kt` / `PlayerSettingsGesturesScreen.kt`

### Curseurs
- **Activer les gestes volume et luminosité** (`pref_gesture_volume_brightness`) : oui/non (oui)
- **Échanger volume et luminosité** (`pref_swap_volume_and_brightness`) : oui/non (non) — défaut : droite = volume, gauche = luminosité

### Recherche (seek)
- **Activer le geste de recherche horizontale** (`pref_gesture_horizontal_seek`) : oui/non (oui)
- **Afficher la seekbar pendant la recherche** (`pref_show_seekbar`) : oui/non (non)
- **Durée d'intro par défaut** (`pref_default_intro_length`) : 0–255 s (85 s) ; 0 = bouton +85s désactivé
- **Durée de saut** (`pref_skip_length_preference`) : 30, 20, 10 (défaut), 5, 3, 0 s (0 = désactivé)
- **Recherche fluide** (`pref_player_smooth_seek`) : oui/non (non)

### Double-tap
- **Double-tap gauche** (`pref_left_double_tap`) : Aucun, Chercher (défaut), Lecture/Pause, Basculer, Personnalisé
- **Double-tap centre** (`pref_center_double_tap`) : Aucun, Lecture/Pause (défaut), Personnalisé
- **Double-tap droite** (`pref_right_double_tap`) : Aucun, Chercher (défaut), Lecture/Pause, Basculer, Personnalisé
- **Codes touches Personnalisé** : gauche `0x10001`, centre `0x10002`, droite `0x10003`

### Touches média
- **Précédent** (`pref_media_previous`) : Aucun, Chercher, Lecture/Pause, Basculer (défaut), Personnalisé
- **Lecture/Pause** (`pref_media_playpause`) : Aucun, Lecture/Pause (défaut), Personnalisé
- **Suivant** (`pref_media_next`) : Aucun, Chercher, Lecture/Pause, Basculer (défaut), Personnalisé
- **Codes touches Personnalisé** : précédent `0x10004`, lecture `0x10005`, suivant `0x10006`

---

## 4. Sous-titres — `SubtitlePreferences.kt` / `PlayerSettingsSubtitleScreen.kt` + panneaux en lecture

### Réglages (écran)
- **Langues préférées** (`pref_subtitle_lang`) : texte libre, codes 2–3 lettres séparés par virgules, ex. `en,eng` (vide)
- **Liste blanche** (`pref_subtitle_whitelist`) : texte libre, ex. `Full Subtitles,Dialog` (vide)
- **Liste noire** (`pref_subtitle_blacklist`) : texte libre, ex. `Signs,Songs` (vide)
- **Sélection auto avancée** : fichier JSON `{lang, blacklist, whitelist}` — `lang` = codes ISO 639 2–3 lettres, `blacklist` / `whitelist` = mots-clés insensibles à la casse ; premier sous-titre de la première langue correspondante, puis premier avec mot de la liste blanche, sinon premier de la liste filtrée
- **Inclure les sous-titres dans la capture d'écran** (`pref_screenshot_subtitles`) : oui/non (non)

### Typographie (panneau en lecture)
- **Police** (`pref_subtitle_font`) : « Sans Serif » (défaut) + polices `.otf` / `.ttf` du dossier des polices
- **Taille de police** (`pref_subtitles_font_size`) : curseur 1–100 (55)
- **Gras** (`pref_bold_subtitles`) : oui/non (non)
- **Italique** (`pref_italic_subtitles`) : oui/non (non)
- **Justification** (`pref_sub_justify`) : Auto (défaut), Gauche, Centre, Droite — Auto = `sub-ass-justify` désactivé
- **Style de bordure** (`pref_border_style_subtitles`) : OutlineAndShadow (défaut), OpaqueBox, BackgroundBox
- **Taille de bordure** (`pref_sub_border_size`) : curseur 0–100 (3)
- **Décalage de l'ombre** (`sub_shadow_offset`) : curseur 0–100 (0)
- **Réinitialiser la typographie** : bouton Réinitialiser

### Couleurs (panneau en lecture)
- **Couleur du texte** (`pref_text_color_subtitles`) : blanc (défaut) — Rouge / Vert / Bleu / Alpha, chacun 0–255
- **Couleur de bordure** (`pref_border_color_subtitles`) : noir (défaut) — Rouge / Vert / Bleu / Alpha, chacun 0–255
- **Couleur de fond** (`pref_background_color_subtitles`) : transparent (défaut) — Rouge / Vert / Bleu / Alpha, chacun 0–255
- **Réinitialiser les couleurs** : bouton Réinitialiser, par type de couleur

### Divers (panneau en lecture)
- **Remplacer les sous-titres ASS** (`pref_override_subtitles_ass`) : oui/non (non) — `force` si oui, `scale` si non
- **Échelle des sous-titres** (`pref_sub_scale`) : curseur 0–5 (1.0), affichage 2 décimales
- **Position des sous-titres** (`pref_sub_pos`) : curseur 0–150 (100)
- **Réinitialiser divers** : bouton Réinitialiser

### Délai / vitesse (panneau en lecture)
- **Sous-titre concerné** : Primaire, Secondaire, Les deux
- **Délai sous-titres** (`pref_subtitles_delay`) : ms, pas de 50 ms (0) ; **délai secondaire** (`pref_subtitles_secondary_delay`) : ms (0)
- **Vitesse sous-titres** (`pref_subtitles_speed`) : 0.1–10.0, pas de 0.01 (1.0) — primaire seulement
- **Voix entendue / texte vu** : boutons de mesure en direct (chronomètre, sens positif/négatif)
- **Définir comme défaut** / **Réinitialiser** (délai 0, vitesse 1.0)

### Feuille pistes de sous-titres (en lecture)
- **Ajouter des sous-titres externes** : fichier de l'appareil
- **Panneau réglages sous-titres** ; **panneau délai sous-titres**
- **Liste des sous-titres** : #1 = primaire, #2 = secondaire ; style désactivé sur le secondaire

---

## 5. Audio (lecteur vidéo) — `AudioPreferences.kt` / `PlayerSettingsAudioScreen.kt` + panneaux en lecture

- **Langues audio préférées** (`pref_audio_lang`) : texte libre, codes 2–3 lettres séparés par virgules, ex. `ja,jpn` (vide)
- **Correction de la hauteur** (`pref_audio_pitch_correction`) : oui/non (oui)
- **Canaux audio** (`pref_audio_config`) : AutoSafe (défaut), Auto, Mono, Stéréo, Stéréo inversée
  - AutoSafe : layout système, sinon stéréo forcé ; Auto : layout d'origine préféré ; Mono : 1 canal ; Stéréo : 2 canaux ; Stéréo inversée : `af pan=[stereo|c0=c1|c1=c0]`
- **Plafond du boost de volume** (`pref_audio_volume_boost_cap`) : curseur 0–200 (30)
- **Délai audio** (`pref_audio_delay`) : ms (0) — panneau en lecture, pas de 50 ms, boutons Son entendu / Son repéré, Définir comme défaut / Réinitialiser
- **Feuille pistes audio (en lecture)** : ajouter un audio externe, panneau délai audio, liste des pistes, « Off » = pas d'audio

---

## 6. Boutons personnalisés — `PlayerSettingsCustomButtonScreen.kt` + docs

- **Bouton par défaut** : +85 s (saut d'intro, durée modifiable par appui long)
- **Ajouter un bouton** : bouton Ajouter en bas à droite ; **modifier** : flèches haut/bas = ordre, tap = définir comme principal / modifier / supprimer
- **Bouton principal** : un seul, affiché dans le lecteur ; les autres dans la feuille Plus
- **Par bouton** : nom, contenu (code Lua au tap), contenu appui long, au démarrage (`onStartup`)
- **Interface Lua** : `aniyomi.show_text(text)`, `aniyomi.hide_ui()`, `aniyomi.show_ui()`, `aniyomi.toggle_ui()`, `aniyomi.show_subtitle_settings()`, `aniyomi.show_subtitle_delay()`, `aniyomi.show_audio_delay()`, `aniyomi.show_video_filters()`, `aniyomi.show_software_keyboard()`, `aniyomi.hide_software_keyboard()`, `aniyomi.pause()`, `aniyomi.unpause()`, `aniyomi.pauseunpause()`, `aniyomi.seek_by(value)`, `aniyomi.seek_to(value)`, `aniyomi.int_picker(title, name_format, start, stop, step, property)`, `aniyomi.toggle_button()`
- **Exemples documentés** : +85 s, bascule debanding (appui long = choisir le seuil 0–4096)
- **Dispatch interne** : message de script `call_button_<id>` / `call_button_<id>_long` ; `$id`, `$isPrimary` comme placeholders

---

## 7. Avancé (lecteur) — `AdvancedPlayerPreferences.kt` / `PlayerSettingsAdvancedScreen.kt` + éditeur

- **Activer les scripts player** (`player_scripts`, `pref_player_user_files`) : oui/non (non) — scripts Lua dans le sous-dossier `player-config/scripts` de l'emplacement de stockage
- **Éditer le fichier de configuration player** (`pref_player_conf`) : texte, fichier `player.conf`
- **Éditer le fichier d'entrée player** (`pref_player_input`) : texte, fichier `input.conf`
- **Page de statistiques par défaut** (`pref_player_statistics_page`) : entier (0 = désactivée)
- **Pages de statistiques (feuille Plus, en lecture)** : Off, Page 1 = stats usuelles, Page 2 = timings des frames, Page 3 = stats du cache d'entrée, Page 4 = raccourcis actifs, Page 5 = infos des pistes sélectionnées
- **Éditeur de fichiers player** (`PlayerSettingsEditorScreen`) : types Scripts (`.lua`, dossier `scripts`), Script-opts (`.conf`, dossier `script-opts`) ; créer / renommer / supprimer un fichier, éditeur de code intégré, nom de fichier validé (unicité insensible à la casse, nom de fichier valide), taille et date de modification affichées
- **Dossier de config player** : `player-config/` sous l'emplacement de stockage ; sous-dossiers `scripts`, `script-opts`

---

## 8. Torrents (streaming) — `PlayerSettingsTorrentScreen.kt`

- **Activer le serveur torrent** (`torrServerEnable`) : oui/non — dialogue d'avertissement à la première activation ; arrêt du service à la désactivation
- **Port du serveur torrent** (`torrServerPort`) : entier 0–65535 (défaut non vérifié)
- **Trackers** (`torrServerTrackers`) : texte multi-lignes, une URL par ligne ; **réinitialiser les trackers** : bouton (actif seulement si différent du défaut)
- **Mode proxy** (`torrServerProxyMode`) : None, Tracker, Peers, Full
- **URL du proxy** (`torrServerProxyUrl`) : http, https, socks4, socks4a, socks5, socks5h — actif seulement si serveur activé et mode proxy ≠ None
- **Streaming torrent** : ajouté en v0.18.2.0 (CHANGELOG)

---

## 9. Lecteur en lecture — feuilles, panneaux et boutons

### Feuille Lecture (Playback)
- **Vitesse** : 1.00x, curseur précis ; **liste des vitesses** : ajouter / retirer, réinitialiser
- **Correction de la hauteur audio** : oui/non
- **Définir comme vitesse par défaut** : oui/non ; réinitialiser = 1.00x
- **Bouton vitesse (barre du haut)** : tap = +0.25x par tap, appui long = feuille Lecture

### Feuille Plus (More)
- **Minuteur de sommeil** : dialogue, la vidéo se met en pause à zéro (durées non vérifiées)
- **Filtres vidéo** : panneau filtres (voir §2)
- **Mode de décodage matériel** : Auto, HW+, HW, SW
- **Page de statistiques par défaut** : Off, Page 1, Page 2, Page 3, Page 4, Page 5
- **Boutons personnalisés** : liste
- **Canaux audio** : voir §5

### Feuille Partage (Share, appui long sur le lecteur)
- **Définir comme couverture** : image actuelle = couverture de l'entrée
- **Partager l'image actuelle**
- **Enregistrer l'image actuelle** : `Pictures/Aniyomi/<nom de l'anime>/`

### Autres contrôles
- **Haut** : Retour, Sous-titres (tap = feuille, appui long = panneau réglages), Audio (tap = feuille, appui long = panneau délai), Liste vidéo / qualité (absent pour la source locale), Plus, Rotation (paysage / portrait)
- **Bas** : +85 s (bouton principal personnalisé), Picture-in-Picture (seulement si PiP supporté et activé), Cycle du mode d'affichage : Fit / Crop / Stretch
- **Aperçu miniature lors de la recherche** : ajouté en v0.18.2.0, aucun réglage dédié lu dans les fichiers de préférences
- **Chapitres** : feuille chapitres, indicateur de chapitre actuel
- **Liste des épisodes** : dans le lecteur, respecte les filtres
- **Qualité / hôtes** : sélection de la qualité par hôte, saisons, hôtes

---

## 10. Apparence — `SettingsAppearanceScreen.kt`

- **Mode du thème** (`themeMode`) : Clair, Sombre, Système
- **Thème de l'app** (`appTheme`) : Défaut, Monet, Cloudflare, CottonCandy, Doom, GreenApple, Lavender, Matrix, Midnight Dusk, Mocha, Sapphire, Nord, Strawberry Daiquiri, Tako, TealTurquoise, Tidal Wave, YinYang, Yotsuba, Monochrome ; dépréciés : Dark Blue, Hot Pink, Blue
- **Noir pur AMOLED** (`themeDarkAmoled`) : oui/non — désactivé en mode Clair ; recrée l'activité au changement
- **Langue de l'app** : écran dédié (liste des langues)
- **Mode UI tablette** (`tabletUiMode`) : Automatique, Toujours, Paysage, Jamais — redémarrage requis
- **Écran de démarrage** (`startScreen`) : Anime, Manga, Mises à jour, Historique, Parcourir — redémarrage requis
- **Style de navigation** (`navStyle`) : déplacer Manga vers Plus, déplacer Mises à jour vers Plus, déplacer Historique vers Plus, déplacer Parcourir vers Plus
- **Format de date** (`dateFormat`) : Défaut (""), MM/dd/yy, dd/MM/yy, yyyy-MM-dd, dd MMM yyyy, MMM dd, yyyy
- **Heure relative** (`relativeTime`) : oui/non

---

## 11. Bibliothèque — `SettingsLibraryScreen.kt`

### Catégories
- **Modifier les catégories anime** : écran catégories, nombre de catégories
- **Catégorie anime par défaut** (`defaultAnimeCategory`) : liste (Défaut + catégories)
- **Modifier les catégories manga** : écran catégories, nombre de catégories
- **Catégorie manga par défaut** (`defaultMangaCategory`) : liste (Défaut + catégories)
- **Réglages d'affichage par catégorie** (`categorizedDisplaySettings`) : oui/non
- **Masquer les catégories cachées** (`hideHiddenCategoriesSettings`) : oui/non

### Mise à jour globale
- **Intervalle de mise à jour de la bibliothèque** (`autoUpdateInterval`) : Jamais (0), 12 h, 24 h, 48 h, 72 h, Hebdomadaire (168 h)
- **Restrictions de mise à jour** (`autoUpdateDeviceRestrictions`, multi-sélection) : Wi-Fi seulement, Réseau non facturé, En charge — actif seulement si intervalle > 0
- **Catégories anime à mettre à jour** : inclure / exclure (dialogue à 3 états)
- **Catégories manga à mettre à jour** : inclure / exclure (dialogue à 3 états)
- **Actualiser les métadonnées** (`autoUpdateMetadata`) : oui/non
- **Mise à jour intelligente** (`autoUpdateItemRestrictions`, multi-sélection) : seulement les entrées complètement lues, seulement les entrées commencées, seulement les non terminées, seulement dans la période de sortie
- **Afficher le nombre de non vus / non lus sur l'onglet Mises à jour** (`newShowUpdatesCount`) : oui/non

### Saisons
- **Mettre à jour les saisons lors de l'actualisation** (`updateSeasonOnRefresh`) : oui/non
- **Mettre à jour les saisons lors de la mise à jour de la bibliothèque** (`updateSeasonOnLibraryUpdate`) : oui/non

### Comportement — chapitres (manga)
- **Glisser chapitre — début** (`swipeChapterStartAction`) : Désactivé, Marquer, Marquer comme lu, Télécharger
- **Glisser chapitre — fin** (`swipeChapterEndAction`) : Désactivé, Marquer, Marquer comme lu, Télécharger
- **Marquer les chapitres en double comme lus** (`markDuplicateReadChapterAsRead`, multi-sélection) : existant, nouveau

### Comportement — épisodes (anime)
- **Glisser épisode — début** (`swipeEpisodeStartAction`) : Désactivé, Marquer, Marqueur (Fillermark), Marquer comme vu, Télécharger
- **Glisser épisode — fin** (`swipeEpisodeEndAction`) : Désactivé, Marquer, Marqueur (Fillermark), Marquer comme vu, Télécharger
- **Marquer les épisodes en double comme vus** (`markDuplicateSeenEpisodeAsSeen`, multi-sélection) : existant, nouveau

---

## 12. Lecteur manga — `ReaderPreferences.kt` / `SettingsReaderScreen.kt`

### Général
- **Type de lecteur par défaut** (`pref_default_reading_mode_key`) : Gauche à droite, Droite à gauche (défaut), Vertical, Webtoon, Vertical continu
- **Vitesse d'animation du double-tap** (`pref_double_tap_anim_speed`) : 1 (instantané), 500 (défaut, normal), 250 (rapide) ms
- **Afficher le mode de lecture** (`pref_show_reading_mode`) : oui/non (oui)
- **Afficher la navigation au démarrage** (`pref_show_navigation_overlay_on_start`) : oui/non (non)
- **Transitions de page** (`pref_enable_transitions_key`) : oui/non (oui)

### Affichage
- **Type de rotation** (`pref_default_orientation_type_key`) : Défaut, Libre (défaut), Portrait, Paysage, Portrait verrouillé, Paysage verrouillé, Portrait inversé
- **Thème du lecteur** (`pref_reader_theme_key`) : Blanc (0), Noir (1, défaut), Gris (2), Automatique (3)
- **Plein écran** (`fullscreen`) : oui/non (oui)
- **Raccourcir l'encoche** (`cutout_short`) : oui/non (oui) — actif seulement si plein écran + Android 9+ + encoche présente
- **Garder l'écran allumé** (`pref_keep_screen_on_key`) : oui/non (oui)
- **Afficher le numéro de page** (`pref_show_page_number_key`) : oui/non (oui)

### E-Ink
- **Flash lors du changement de page** (`pref_reader_flash`) : oui/non (non)
- **Durée du flash** (`pref_reader_flash_duration`) : curseur 1–15 (×100 ms, défaut 100 ms)
- **Intervalle du flash** (`pref_reader_flash_interval`) : curseur 1–10 pages (1)
- **Flash avec** (`pref_reader_flash_mode`) : Noir (défaut), Blanc, Blanc-Noir

### Lecture
- **Sauter les chapitres lus** (`skip_read`) : oui/non (non)
- **Sauter les chapitres filtrés** (`skip_filtered`) : oui/non (oui)
- **Sauter les chapitres en double** (`skip_dupe`) : oui/non (non)
- **Toujours afficher la transition de chapitre** (`always_show_chapter_transition`) : oui/non (oui)
- **Conserver la position de lecture** (`pref_preserve_reading_position`) : oui/non (non)

### Lecteur paginé
- **Navigation (zones de tap)** (`reader_navigation_mode_pager`) : Défaut (0), Gauche (L), Kindle, Bord, Droite et gauche, Désactivé (5)
- **Inversion du tap** (`reader_tapping_inverted`) : Aucune (défaut), Horizontale, Verticale, Les deux — désactivé si navigation = Désactivé
- **Type d'échelle d'image** (`pref_image_scale_type_key`) : Adapter à l'écran (1, défaut), Étirer, Adapter à la largeur, Adapter à la hauteur, Taille originale, Adapter intelligemment
- **Début du zoom** (`pref_zoom_start_key`) : Automatique (1, défaut), Gauche, Droite, Centre
- **Rogner les bordures** (`crop_borders`) : oui/non (non)
- **Zoom paysage** (`landscape_zoom`) : oui/non (oui) — actif seulement si échelle = Adapter à l'écran
- **Naviguer vers le panoramique** (`navigate_pan`) : oui/non (oui) — désactivé si navigation = Désactivé
- **Double page** (`pref_dual_page_split`) : oui/non (non) ; **inverser la double page** (`pref_dual_page_invert`) : oui/non (non) — actif seulement si double page
- **Rotation pour adapter** (`pref_dual_page_rotate`) : oui/non (non) ; **inverser la rotation** (`pref_dual_page_rotate_invert`) : oui/non (non) — actif seulement si rotation

### Lecteur webtoon
- **Navigation (zones de tap)** (`reader_navigation_mode_webtoon`) : Défaut (0), Gauche (L), Kindle, Bord, Droite et gauche, Désactivé (5)
- **Inversion du tap** (`reader_tapping_inverted_webtoon`) : Aucune (défaut), Horizontale, Verticale, Les deux — désactivé si navigation = Désactivé
- **Marge latérale webtoon** (`webtoon_side_padding`) : curseur 0–25 % (0 %)
- **Seuil de masquage** (`reader_hide_threshold`) : Le plus haut (5), Haut (13), Bas (31, défaut), Le plus bas (47)
- **Rogner les bordures** (`crop_borders_webtoon`) : oui/non (non)
- **Double page** (`pref_dual_page_split_webtoon`) : oui/non (non) ; **inverser** : oui/non (non)
- **Rotation pour adapter** (`pref_dual_page_rotate_webtoon`) : oui/non (non) ; **inverser** : oui/non (non)
- **Double-tap pour zoomer** (`pref_enable_double_tap_zoom_webtoon`) : oui/non (oui)
- **Désactiver le dézoom** (`webtoon_disable_zoom_out`) : oui/non (non)

### Navigation / Actions
- **Lire avec les touches de volume** (`reader_volume_keys`) : oui/non (non) ; **inversées** (`reader_volume_keys_inverted`) : oui/non (non) — actif seulement si volume activé
- **Lire avec un appui long** (`reader_long_tap`) : oui/non (oui)
- **Créer un dossier par manga** (`create_folder_per_manga`) : oui/non (non)

### Filtre couleur (préférences lecteur, hors écran Réglages lu)
- **Luminosité personnalisée** (`pref_custom_brightness_key`) : oui/non (non) ; **valeur** (`custom_brightness_value`) : 0
- **Filtre couleur** (`pref_color_filter_key`) : oui/non (non) ; **valeur** (`color_filter_value`) : 0 ; **mode** (`color_filter_mode`) : Défaut, Multiplier, Écran, Superposition (Android 9+), Éclaircir (Android 9+), Assombrir (Android 9+)
- **Niveaux de gris** (`pref_grayscale`) : oui/non (non)
- **Couleurs inversées** (`pref_inverted_colors`) : oui/non (non)

---

## 13. Téléchargements — `SettingsDownloadScreen.kt`

- **Wi-Fi seulement** (`downloadOnlyOverWifi`) : oui/non
- **Limite de vitesse de téléchargement** (`downloadSpeedLimit`) : 0 = désactivé, pas de 100 KiB/s, affichage `X KiB/s`
- **Enregistrer les chapitres en CBZ** (`saveChaptersAsCBZ`) : oui/non
- **Découper les images hautes** (`splitTallImages`) : oui/non
- **Nombre de téléchargements simultanés** (`numberOfDownloads`) : 1, 2, 3, 4, 5
- **Supprimer après lecture** : supprimer après marquage comme lu (`removeAfterMarkedAsRead`) : oui/non ; conserver : Désactivé (-1), Dernier chapitre lu (0), Avant-dernier (1), 3e en partant de la fin (2), 4e (3), 5e (4)
- **Ne pas supprimer les chapitres marqués** (`removeBookmarkedChapters`) : oui/non
- **Télécharger les éléments marqués (fillermark)** (`downloadFillermarkedItems`) : oui/non
- **Catégories exclues de la suppression — anime** (`removeExcludeAnimeCategories`) : multi-sélection ; **— manga** (`removeExcludeCategories`) : multi-sélection
- **Téléchargement auto — nouveaux épisodes** (`downloadNewEpisodes`) : oui/non ; **seulement les non vus** (`downloadNewUnseenEpisodesOnly`) : oui/non ; **catégories anime** : inclure / exclure
- **Téléchargement auto — nouveaux chapitres** (`downloadNewChapters`) : oui/non ; **seulement les non lus** (`downloadNewUnreadChaptersOnly`) : oui/non ; **catégories manga** : inclure / exclure
- **Téléchargement en avance — en regardant** (`autoDownloadWhileWatching`) : Désactivé (0), 2, 3, 5, 10 prochains épisodes non vus
- **Téléchargement en avance — en lisant** (`autoDownloadWhileReading`) : Désactivé (0), 2, 3, 5, 10 prochains chapitres non lus
- **Téléchargeur externe** : utiliser un téléchargeur externe (`useExternalDownloader`) : oui/non ; sélection (`externalDownloaderSelection`) : Aucun, 1DM, 1DM+, ADM Lite, ADM

---

## 14. Parcourir / Sources / Extensions — `SettingsBrowseScreen.kt` + `SettingsAdvancedScreen.kt`

- **Masquer dans les éléments de la bibliothèque anime** (`hideInAnimeLibraryItems`) : oui/non
- **Masquer dans les éléments de la bibliothèque manga** (`hideInMangaLibraryItems`) : oui/non
- **Dépôts d'extensions anime** : écran dédié, nombre de dépôts
- **Dépôts d'extensions manga** : écran dédié, nombre de dépôts
- **Afficher les sources NSFW** (`showNsfwSource`) : oui/non — redémarrage requis, authentification biométrique
- **Installateur d'extensions** (`extensionInstaller`) : liste selon le build ; option Privée masquée en version stable ; option Shizuku (dialogue si Shizuku absent)
- **Révoquer la confiance des extensions** : action (manga + anime, redémarrage requis)
- **Économiseur de données** (`dataSaver`) : Désactivé (défaut), Bandwidth Hero, WSRV, Resmush.it
  - Serveur d'économiseur (`dataSaverServer`) : texte — actif seulement si Bandwidth Hero
  - Économiseur pour le téléchargeur (`dataSaverDownloader`) : oui/non — actif si ≠ Désactivé
  - Ignorer JPEG (`dataSaverIgnoreJpeg`) : oui/non — actif si ≠ Désactivé
  - Ignorer GIF (`dataSaverIgnoreGif`) : oui/non — actif si ≠ Désactivé
  - Qualité d'image (`dataSaverImageQuality`) : 10 %, 20 %, 40 %, 50 %, 70 %, 80 %, 90 %, 95 % — actif si ≠ Désactivé
  - Format image JPEG (`dataSaverImageFormatJpeg`) : oui/non — actif si ≠ Désactivé et ≠ Resmush.it
  - Couleur noir et blanc (`dataSaverColorBW`) : oui/non — actif seulement si Bandwidth Hero

---

## 15. Données et stockage / Sauvegarde — `SettingsDataScreen.kt`

- **Emplacement de stockage** (`baseStorageDirectory`) : sélecteur de dossier (SAF)
- **Créer une sauvegarde** : action ; **Restaurer une sauvegarde** : action (sélecteur de fichier)
- **Fréquence de sauvegarde automatique** (`backupInterval`) : Désactivé (0), 6 h, 12 h, 24 h, 48 h, Hebdomadaire (168 h)
- **Contenu de la sauvegarde** : titres, catégories, épisodes vus / chapitres lus, suivi, historique, infos des séries, extensions, réglages ; non inclus : épisodes/chapitres téléchargés, couvertures personnalisées, historique hors bibliothèque
- **Utilisation du stockage** : infos de stockage ; **Stockage** : écran dédié
- **Effacer le cache des chapitres** : action, taille affichée ; **Effacer auto le cache des chapitres** (`autoClearItemCache`) : oui/non
- **Exporter la bibliothèque (CSV)** : colonnes Titre, Type, Auteur, Artiste (cases à cocher) ; fichier `aniyomi_library.csv`

---

## 16. Suivi — `SettingsTrackingScreen.kt`

- **Mise à jour auto du suivi** (`autoUpdateTrack`) : oui/non
- **Suivre lors de l'ajout à la bibliothèque** (`trackOnAddingToLibrary`) : oui/non
- **Afficher l'heure de diffusion du prochain épisode** (`showNextEpisodeAiringTime`) : oui/non
- **Mise à jour auto du suivi lors du marquage comme lu** (`autoUpdateTrackOnMarkRead`) : liste selon `AutoTrackState` (valeurs non vérifiées)
- **Services** : MyAnimeList (navigateur), AniList (navigateur), Kitsu (email + mot de passe), MangaUpdates (nom d'utilisateur + mot de passe), Shikimori (navigateur), Simkl (navigateur), Bangumi (navigateur)
- **Services améliorés** : suivi amélioré manga / anime selon les sources installées

---

## 17. Sécurité — `SettingsSecurityScreen.kt`

- **Verrouiller avec la biométrie** (`useAuthenticator`) : oui/non — actif seulement si authentification supportée
- **Verrouiller quand inactif** (`lockAppAfter`) : Toujours (0), 1, 2, 5, 10 min, Jamais (-1) — actif seulement si biométrie activée
- **Masquer le contenu des notifications** (`hideNotificationContent`) : oui/non
- **Écran sécurisé** (`secureScreen`) : liste selon `SecureScreenMode` (valeurs non vérifiées)

---

## 18. Avancé (app) — `SettingsAdvancedScreen.kt`

- **Exporter les journaux de crash** (`dumpCrashLogs`) : action
- **Journalisation détaillée** (`verboseLogging`) : oui/non — redémarrage requis
- **Infos de débogage** : écran dédié (DebugInfo, WorkerInfo, schéma de sauvegarde)
- **Guide d'accueil** : écran d'onboarding
- **Gérer les notifications** : réglages système Android
- **Activité en arrière-plan** : désactiver l'optimisation de la batterie (action système), « Don't kill my app! » (lien)
- **Données** : invalider le cache de téléchargement (action), effacer la base manga (écran), effacer la base anime (écran)
- **Réseau** : effacer les cookies (action), effacer les données WebView (action), DNS over HTTPS (`dohProvider`) : Désactivé (-1), Cloudflare, Google, AdGuard, Quad9, AliDNS, DNSPod, 360, Quad 101, Mullvad, Control D, Njalla, Shecan, LibreDNS — redémarrage requis ; User-Agent par défaut (`defaultUserAgent`) : texte ; réinitialiser le User-Agent : action
- **Bibliothèque** : actualiser les couvertures de la bibliothèque (action), réinitialiser les drapeaux du lecteur (action)
- **Lecteur (manga)** : seuil de bitmap matériel (`hardwareBitmapThreshold`) : liste selon la limite de texture de l'appareil ; toujours décoder les longues bandes avec SSIV (`alwaysDecodeLongStripWithSSIV`) : oui/non ; profil d'affichage (`displayProfile`) : sélecteur de fichier (ICC)

---

## 19. Outils de recherche

- **Recherche dans les réglages** : icône Recherche en haut de l'écran Réglages (`SettingsSearchScreen`) ; recherche dans les réglages du lecteur (icône Recherche, écran Lecteur)
- **Recherche globale** : onglet Parcourir — recherche globale sur les sources
- **Recherche de sources / extensions** : écrans Dépôts d'extensions anime / manga, liste des sources installées
- **Recherche dans la bibliothèque** : filtres et tri par onglet Anime / Manga (détail des filtres non lu dans les fichiers de préférences)
- **Recherche d'épisodes / chapitres** : liste des épisodes dans le lecteur, liste des chapitres dans l'entrée
- **Recherche de sous-titres en ligne** : non trouvée dans les fichiers lus
- **Recherche de casque / modèles IA / paroles** : non trouvée dans les fichiers lus

---

## 20. À propos / Divers

- **Version** : v0.18.2.1 (2026-09-14) ; **canal bêta** : dépôt preview séparé ; **Android** : 8.0+
- **Onglets principaux** : Anime, Manga, Mises à jour, Historique, Parcourir, Plus
- **Entrées liées** : support ajouté en v0.18.2.0
- **Serveur HTTP pour les extensions** : ajouté en v0.18.2.0
- **Mode incognito** : présent dans les préférences de base (`incognitoMode`) — historique et progression non enregistrés si activé

---

## Limites de ce relevé

- Le clone du dépôt a déclenché un contrôle de sécurité : aucune commande (git, grep, etc.) n'a été exécutée dans le dépôt cloné après ce contrôle ; la lecture s'est faite uniquement en lecture simple des fichiers listés ci-dessus, complétée par la documentation officielle.
- Non vérifiés (valeurs par défaut non lues) : port / trackers par défaut du torrent, valeurs par défaut des téléchargements, thème / format de date par défaut, valeurs de `AutoTrackState` et de `SecureScreenMode`, durées du minuteur de sommeil, options exactes de l'installateur d'extensions.
- Aucun réglage Anime4K / upscaling dans les réglages UI lus ; upscaling uniquement via `player.conf` / scripts.
- Exclus comme demandé : lecteurs audio autonomes.
