# Module 2 — Lecteur et audio

**Règle d'indépendance.** Ce module n'importe aucun autre module. Il a ses propres réglages, son propre stockage et sa propre interface. Il ne communique que par le contrat de données (voir 00-contrat-et-regles.md). Si un autre module manque, celui-ci fonctionne quand même. Tout accès réseau utilise le bloc réseau de ce module (proxy, DNS, User-Agent), pas celui d'un autre.

Format : nom (clé technique) : valeurs ou plage — défaut.


## Lecteur — Lecture et comportement

- Orientation (player_orientation): Free, Video, Portrait, Reverse Portrait, Sensor Portrait, Landscape, Reverse Landscape, Sensor Landscape; + Intelligente — Video
- Reprise de lecture (resume_playback_mode): Always resume, Ask every time, Never, Only for longer videos; Toujours reprendre, Demander, Toujours recommencer — Always / Toujours reprendre
- Reprise auto quand « Demander » (auto_resume_on_ask): — Oui
- Durée minimale de reprise (resume_minimum_video_duration_seconds): curseur 0–3600 s (visible si « Only for longer videos ») — 100 s
- Sauvegarder la position en quittant (save_position): — true
- Seuil « vu » (watched_threshold): curseur 0–100 %; 0 = jamais marqué vu automatiquement; pourcentage 1–100 — 95 %
- Fermer après la fin de la vidéo (close_after_eof): — true
- Lecture en arrière-plan vidéo (automatic_background_playback): — continue après Accueil, changement d'app, écran éteint — false
- Lecture en arrière-plan (background_playback_mode): Toujours, Audio seulement, Vidéo seulement, Jamais — Audio seulement
- Arrière-plan aussi avec Retour (video_background_on_back): — true
- PiP automatique à la navigation (auto_pip_on_navigation): — false
- PiP avec Retour (auto_pip_on_back): — true
- PiP sur Accueil uniquement (pip_on_home): (Home → PiP, Back ferme le lecteur) — Non
- PiP uniquement sur geste Accueil (auto_pip_home_gesture_only): — non
- Mini-lecteur vidéo (enable_video_mini_player, dépend de la lecture en arrière-plan): on/off — non
- Lire directement dans le mini-lecteur (play_in_mini_player_directly): on/off (lecture « headless » dans la barre inférieure, sans ouvrir le lecteur plein écran) — Non
- Lecture automatique vidéo suivante (autoplay_next_video): — true
- Lecture automatique audio suivant (autoplay_next_audio): — true
- Lecture auto à l'ouverture (autoplay_on_open): — Oui
- Afficher les contrôles à la lecture (show_controls_on_play): — Non
- Mode playlist (playlist_mode): — true
- Vue playlist (playlist_view_mode_list): Liste / Grille — Liste
- Garder l'écran allumé en pause (keep_screen_on_when_paused): — false
- Reprise auto après déverrouillage (autoplay_after_screen_unlock): — false
- Projection sur écran externe (external_display_projection): — false
- Mémoriser la luminosité (remember_brightness): — false
- Luminosité par défaut (default_brightness): float, −1 = non définie — −1
- Afficher MediaInfo dans le sélecteur (enable_mediainfo_intent): — true
- Liens de flux web (enable_web_stream_link_intents): — true
- Vitesse par défaut (default_speed): float — 1.0×
- Presets de vitesse (default_speed_presets): 0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0, 3.5, 4.0; + 5.0, 6.0, 7.0, 8.0
- Préréglages de cycle de vitesse (speed_cycle_presets): ensemble modifiable — 1.0, 1.25, 1.5, 1.75, 2.0
- Maintenir pour vitesse multiple (hold_for_multiple_speed): 0 (= désactivé), 0.5, 1, 1.5, 2, 2.5, 3, 3.5, 4× — 2×
- Mémorisation de la vitesse au maintien (long_press_speed_memory_mode): Réinitialiser, Globale, Par vidéo — Réinitialiser
- Mode répétition (repeat_mode): OFF, Repeat All, Repeat One; Off / One / All (valeurs exactes non vérifiées) — OFF
- Lecture aléatoire (shuffle_enabled): — false
- Volume affiché en % (display_volume_as_percentage): — true
- Inverser volume/luminosité (display_volume_on_right): — false
- Durée double-tap (double_tap_to_seek_duration): presets 3, 5, 10, 15, 20, 25, 30 s + Personnalisé (1–120 s); secondes (entier) — 10 s
- Durée de seek TV / D-pad (tv_seek_duration): presets 3, 5, 10, 15, 20, 25, 30 s + Personnalisé (1–120 s) — 10 s
- Afficher les ovales de double-tap (show_double_tap_ovals): — true
- Afficher le temps pendant le seek (show_seek_time_while_seeking): — true
- Afficher la plage mise en mémoire tampon (show_buffered_range): — true
- Afficher les indicateurs de chapitres (show_chapter_indicators): — true
- Seeking précis (use_precise_seeking): on/off; désactivé si hr-seek imposé par player.conf — false
- Durée de saut personnalisée (custom_skip_duration): curseur 5–180 s (bouton Custom Skip); secondes — 90 s
- Inverser la durée affichée (invert_duration): — false
- Temps restant selon la vitesse (speed_adjusted_remaining_time): (à 2x, une vidéo de 2 min affiche 1 min restante) — Non
- Tiroir des contrôles (show_controls_drawer): — true
- Barre d'état système / Barre de navigation système (show_system_status_bar, show_system_navigation_bar): — false
- Fenêtre zone sûre (safe_area_window): — false
- Réduire les animations (reduce_motion): — false / Oui / oui
- Cercle de chargement (show_loading_circle): — true
- Gestes autorisés dans les panneaux (allow_gestures_in_panels): — false
- Délai de disparition des contrôles (player_time_to_disappear): téléphone: 500–5000 ms par pas de 500 + Personnalisé (100–1 000 000 000 000 ms); TV: 4000, 4500, 5000, 7500, 10000 ms (min 4000); millisecondes (entier) — 4000 ms
- Format de l'horloge (player_clock_format): System, 12 hour, 24 hour — System
- Animation des contrôles (controls_anim_style): Default, Cinematic Scale, Fluid Expand, Gentle Bounce, Minimal Fade, None; Default, Elastic Bounce, Cinematic Scale, Slide Up, Minimal Fade (5 styles, README) — Default
- Animation d'ouverture vidéo (video_open_animation): Default, Fade from Black, Zoom Burst, Slide Up, Cinema Bars, None — Default
- Style de navigation (app_nav_style): Fluid (Default), Depth, Fade through, Soft fade, None (désactive aussi les animations d'onglets) — Default
- Style de mouvement de navigation (navigation_motion_style): Expressive Parallax, Depth Zoom (SharedZ), Classic Slide — Expressive Parallax
- Vitesse d'animation (animation_speed): 0.25–2.5× (Très rapide <0.6, Rapide <0.9, Normale <1.1, Lente <1.6, Très lente); multiplicateur (0,5 = moitié, 2,0 = double) — 1.0
- Overlays suivent le zoom vidéo (overlays_follow_video_zoom): — sous-titres + OSD statistiques suivent le zoom — false
- Zoom vidéo par défaut (default_video_zoom): float — 0
- Pan & zoom activé (pan_and_zoom_enabled): — false
- Zoom avancé (advanced_zoom_enabled): (échelle indépendantes) — Non
- Échelle X / Y par défaut (default_video_scale_x, default_video_scale_y): float — 1,0
- Décalage horizontal / vertical par défaut (default_video_pan_x, default_video_pan_y): float — 0
- Toasts de l'app (show_app_toasts): — true
- Overlays / pastilles (tous, défaut true sauf indiqué): Volume, Luminosité, Vitesse maintenue, Ratio d'aspect, Niveau de zoom, Répétition/aléatoire, Retour d'action (boutons personnalisés, ambiance, glisser de sous-titre, scripts Lua), Indicateur de reprise (avec Recommencer), Statut fournisseur/réseau (défaut false) — true
- Overlays (pastilles): Pastille volume (show_volume_gesture_overlay), luminosité (show_brightness_gesture_overlay), vitesse maintenue (show_hold_speed_overlay), ratio (show_aspect_ratio_overlay), niveau de zoom (show_zoom_level_overlay), (show_repeat_shuffle_overlay), retour d'action (show_action_feedback_overlay), statut fournisseur/réseau (show_provider_status_overlay, défaut non), ovales de double-tap, temps de seek pendant le seek — oui (sauf statut fournisseur/réseau: non)
- Aspect (last_video_aspect): Fit Screen, Stretch, Crop (+ ratios personnalisés) — Fit
- Ratios d'aspect personnalisés (custom_aspect_ratios): ensemble de chaînes — vide
- Dernier ratio personnalisé (last_custom_aspect_ratio): float, −1 = aucun — −1
- Mémoriser le ratio vidéo (remember_video_aspect): — Non
- Mémoriser le ratio par vidéo (remember_video_aspect_per_video): — non
- Ratio vidéo par défaut (default_video_aspect): Adapter (Fit), Rogner (Crop), Étirer (Stretch) — Adapter
- Ratio personnalisé par défaut (default_custom_aspect_ratio): float; −1 = aucun — −1,0
- Recadrage auto des bandes noires (auto_crop_black_bars): — non
- Opacité du dégradé du lecteur (player_gradient_opacity): float 0–1 — 1,0
- Afficher l'overlay de vitesse dynamique (show_dynamic_speed_overlay): — Oui
- Afficher l'indicateur de vitesse (show_speed_indicator_overlay): — Oui
- Afficher le cercle de recherche par double-tap (show_circular_double_tap_seek): — Oui
- Seekbar ondulée (use_wavy_seekbar): — Oui / oui
- Contrôles sous la seekbar (bottom_controls_below_seekbar): — Non
- Position des contrôles de lecture (playback_controls_position): Centre de l'écran / Barre du bas / Masqués — Centre
- Afficher la seekbar pendant la recherche (show_seekbar_when_seeking): — Non
- Seekbar blanche (white_seekbar): — Non
- Chapitres sur la seekbar (show_seekbar_chapters): (chapitres + signets affichés comme bornes) — Oui
- Lecture anticipée sur la seekbar (show_seekbar_read_ahead): — Oui
- Masquer le texte OSD (hide_osd_text_v2): — Non
- Dernier onglet de la feuille « Plus » (last_more_sheet_tab): entier (onglet mémorisé) — 0
- Désactiver les boutons multimédias externes (disable_media_buttons): — Non
- Statistiques — page par défaut (enabled_stats_page): entier (0 = off; pages 1–7; page 7: heure, réseau, batterie, thermique, CPU, mémoire, cache, torrent); 0 Désactivé; 1 Vue d'ensemble (, sync, frames perdues, horloge); 2 Timing des frames (décodage/rendu, scaler); 3 Cache (tampon, cache démultiplexeur, plages seekables); 4 Raccourcis clavier; 5 Liste des pistes; 6 (README) Moniteur système live: FPS, frames perdues, codecs, sparkline réseau, batterie — 0
- MediaScope — résolution d'analyse (media_scope_analysis_resolution): int — 360
- MediaScope — fréquence d'images (media_scope_frame_rate): int — 5
- Minuteur vidéo: aucun minuteur vidéo dans le code (seul un minuteur existe); minuteur d'arrêt (Sleep Timer): presets 15, 30, 45, 60, 90, 120 min; curseur personnalisé 5–180 min (pas de 5 min); minuteur de sommeil: presets / min (README); sélecteur de durée
- Mini-lecteur connecté à la navigation (connected_mini_player_navigation): on/off — true
- Lecteur vidéo préféré (player_default_key): Lecteur intégré (défaut, valeur ""),, player, Web Video Cast, Navigateur web — liste des lecteurs détectés sur l'appareil
- Synchronisation des épisodes (episode_sync_enabled_key / episodeSync): — défaut: oui
- Priorité des sources (player_source_priority_key): dialogue profils de qualité — sources par défaut, ordre / priorité par qualité
- Picture-in-picture (pip_enabled_key / pipEnabled): — défaut: oui
- Redimensionner le lecteur (player_resize_enabled_key / resizeEnabled): oui/non — défaut: oui — modes en lecture: Adapter à l'écran (Fit), Étirer (Stretch), Zoom
- Vitesse de lecture (playback_speed_enabled_key / speedEnabled, anciennement Eigengravy mode): — défaut: non
- Compresseur audio (compressor_enabled_key / compressorEnabled): — défaut: non
- Accélération (speedup_key / tiktokEnabled, titre Speedup): — défaut: non — masqué sur TV / Émulateur
- Lecture auto de l'épisode suivant (autoplay_next_key / autoPlayEnabled): — défaut: oui
- Démarrer en pause (startPaused)
- Sauter l'opening (enable_skip_op_from_database / skipOpEnabled, vidéo skip OP): — défaut: oui — sources: base de données, AnimeSkip
- Rotation vidéo (bouton) (rotate_video_key / rotateButtonEnabled): — défaut: non — masqué sur TV / Émulateur
- Rotation auto vidéo (auto_rotate_video_key / autoRotateEnabled): — défaut: oui — masqué sur TV / Émulateur
- Aperçu sur la seekbar (preview_seekbar_key / previewBarEnabled): — défaut: oui — masqué sur TV
- Luminosité supplémentaire (extra_brightness_key / extraBrightnessEnabled): — défaut: non
- Lecture tunnelée (tunneledPlayback)
- Verrouillage du lecteur (en lecture, mobile uniquement): verrouille boutons + gestes jusqu'au déverrouillage
- Qualité de lecture (quality_pref_key): valeurs Qualities, ordre inversé, sans Unknown
- Qualité sur données mobiles (quality_pref_mobile_data_key, code): mêmes valeurs Qualities
- Vitesse, redimensionnement, rotation, verrouillage, PiP, pistes vidéo / audio / sous-titres, sélection de la source, qualité, synchronisation des sous-titres, Chromecast, aperçu des images sur la seekbar, navigation épisode précédent / suivant, lecture en arrière-plan / notification
- Marquer comme vu à: 100 %, 95 %, 90 %, 85 %, 80 %, 75 %, 70 % (défaut 85 %)
- Conserver la position de lecture: (défaut non)
- Dossier par anime: (défaut non)
- Sauter les épisodes vus: (défaut non)
- Sauter les épisodes filtrés: (défaut oui)
- Lecture auto: (défaut non)
- Changer de flux en cas d'échec: (défaut oui)
- Vitesse de lecture: float (défaut 1.0)
- Vitesse appui long: float (défaut 2.0)
- Présélections de vitesse: 0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0, 3.5, 4.0
- Présélections de vitesse appui long: 0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5, 4.0
- Seuil haute vitesse: 1.25x (au-dessus: interpolation désactivée, synchro vidéo = audio)
- Marquer l'épisode comme vu à (pref_progress_preference): 100 %, 95 %, 90 %, 85 % (défaut), 80 %, 75 %, 70 %
- Conserver la position de lecture sur les épisodes vus (pref_preserve_watching_position): (non)
- Orientation du lecteur: Libre, Vidéo, Portrait, Portrait inversé, Portrait capteur, Paysage, Paysage inversé, Paysage capteur (défaut: Paysage capteur)
- Lecture automatique de l'épisode suivant (pref_auto_play_enabled): (non)
- Vitesse du lecteur (pref_player_speed): 1.0 (défaut)
- Présélections de vitesse (default_speed_presets): 0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0, 3.5, 4.0
- Inverser la durée (invert_duration): (non)
- Ratio d'aspect (pref_player_aspect_state): Recadrer (Crop), Adapter (Fit, défaut), Étirer (Stretch)
- Autoriser les gestes dans les panneaux (pref_allow_gestures_in_panels): (non)
- Afficher le cercle de chargement (pref_show_loading): (oui)
- Afficher l'indicateur de chapitre actuel (pref_show_current_chapter): (oui)
- Mémoriser et passer à la dernière luminosité utilisée (pref_remember_brightness): oui/non (non); valeur luminosité (player_brightness_value): -1.0 (défaut)
- Mémoriser et passer au dernier volume utilisé (pref_remember_volume): oui/non (non); valeur volume (player_volume_value): -1.0 (défaut)
- Remplacer les sous-titres ASS (pref_override_subtitles_ass): (non) — force si oui, scale si non
- Échelle des sous-titres (pref_sub_scale): curseur 0–5 (1.0), affichage 2 décimales
- Position des sous-titres (pref_sub_pos): curseur 0–150 (100)
- Réinitialiser divers: bouton Réinitialiser
- Sous-titre concerné: Primaire, Secondaire, Les deux
- Délai sous-titres (pref_subtitles_delay): ms, pas de 50 ms (0); délai secondaire (pref_subtitles_secondary_delay): ms (0)
- Vitesse sous-titres (pref_subtitles_speed): 0.1–10.0, pas de 0.01 (1.0) — primaire seulement
- Voix entendue / texte vu: boutons de mesure en direct (chronomètre, sens positif/négatif)
- Définir comme défaut / Réinitialiser (délai 0, vitesse 1.0)
- Vitesse: 1.00x, curseur précis; liste des vitesses: ajouter / retirer, réinitialiser
- Correction de la hauteur audio
- Définir comme vitesse par défaut:; réinitialiser = 1.00x
- Bouton vitesse (barre du haut): tap = +0.25x par tap, appui long = feuille Lecture
- Minuteur de sommeil: dialogue, la vidéo se met en pause à zéro
- Filtres vidéo: panneau filtres (voir §2)
- Mode de décodage matériel: Auto, HW+, HW, SW
- Page de statistiques par défaut: Off, Page 1, Page 2, Page 3, Page 4, Page 5
- Boutons personnalisés: liste
- Canaux audio: voir §5
- Définir comme couverture: image actuelle = couverture de l'entrée
- Partager l'image actuelle
- Enregistrer l'image actuelle
- Haut: Retour, Sous-titres (tap = feuille, appui long = panneau réglages), Audio (tap = feuille, appui long = panneau délai), Liste vidéo / qualité (absent pour la source locale), Plus, Rotation (paysage / portrait)
- Bas: +85 s (bouton principal personnalisé), Picture-in-Picture (seulement si PiP supporté et activé), Cycle du mode d'affichage: Fit / Crop / Stretch
- Chapitres: feuille chapitres, indicateur de chapitre actuel
- Liste des épisodes: dans le lecteur, respecte les filtres
- Qualité / hôtes: sélection de la qualité par hôte, saisons, hôtes
- Sauter les chapitres lus (skip_read): (non)
- Sauter les chapitres filtrés (skip_filtered): (oui)
- Sauter les chapitres en double (skip_dupe): (non)
- Toujours afficher la transition de chapitre (always_show_chapter_transition): (oui)
- Conserver la position de lecture (pref_preserve_reading_position): (non)
- Navigation (zones de tap) (reader_navigation_mode_pager): Défaut (0), Gauche (L), Kindle, Bord, Droite et gauche, Désactivé (5)
- Inversion du tap (reader_tapping_inverted): Aucune (défaut), Horizontale, Verticale, Les deux — désactivé si navigation = Désactivé
- Type d'échelle d'image (pref_image_scale_type_key): Adapter à l'écran (1, défaut), Étirer, Adapter à la largeur, Adapter à la hauteur, Taille originale, Adapter intelligemment
- Début du zoom (pref_zoom_start_key): Automatique (1, défaut), Gauche, Droite, Centre
- Rogner les bordures (crop_borders): (non)
- Zoom paysage (landscape_zoom): (oui) — actif seulement si échelle = Adapter à l'écran
- Naviguer vers le panoramique (navigate_pan): (oui) — désactivé si navigation = Désactivé
- Double page (pref_dual_page_split): (non); inverser la double page (pref_dual_page_invert): (non) — actif seulement si double page
- Rotation pour adapter (pref_dual_page_rotate): (non); inverser la rotation (pref_dual_page_rotate_invert): (non) — actif seulement si rotation
- Seuil de masquage (reader_hide_threshold): Le plus haut (5), Haut (13), Bas (31, défaut), Le plus bas (47)
- Double-tap pour zoomer: (oui)
- Vitesse (speed): 0,25 / 0,5 / 0,75 / 1,0 / 1,25 / 1,5 / 1,75 / 2,0 — défaut: 1,0
- Vitesse maudite (cursedSpeed): — vitesses: 0,25 / 0,5 / 0,75 / 1,0 / 1,25 / 1,5 / 1,75 / 2,0 / 2,5 / 3,0 / 4,0 / 5,0 / 8,0 / 10,0 — défaut: non
- Vitesse maintenue (holdSpeed): valeur libre — défaut: 2,0
- Maintenir pour vitesse (holdToSpeed): — défaut: oui
- Étape vitesse en lecteur: pas de 0,05, min 0,25, max 4,0 (10,0 si vitesse maudite)
- Scène collante (stickyStage): — défaut: non
- Mode redimensionnement (resizeMode): 0 = Fit, 1 = Cover, 2 = Stretch — défaut: 0
- Durée de saut (skipDuration): 5–300 s — défaut: 85 s
- Durée de seek (seekDuration): 5–60 s — défaut: 10 s
- Ouvrir en grand (openBig): — défaut: non
- Pause si perte de focus (pauseOnBlur): — défaut: non
- Lecture auto épisode suivant (autoPlay): — défaut: oui
- Délai lecture auto (autoPlayDelay): 0–15 s, 0 = désactivé — défaut: 5 s
- PiP auto (autoPip, Android): — défaut: oui
- Reprendre (resume): — défaut: oui
- Marqué vu à (watchedAt): 50–100 % — défaut: 80 %
- Rotation auto (autoRotate): — défaut: oui
- Orientation (orientation): auto, landscape, portrait — défaut: landscape
- Volume lecteur (playerVolume): 0,0–1,0+ — défaut: 1,0
- Réinitialiser réglages lecteur: action
- Orientation par défaut: landscape (Auto Landscape), auto_full (Auto Full), landscape_left, landscape_right, portrait — défaut: landscape
- Vitesse de lecture par défaut (dialogue): 0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0 — défaut: 1.0; guide: aussi 3.0, 5.0, 10.0
- Mode de redimensionnement (Resize Mode): contain, cover, fill, fitWidth, fitHeight
- Lecteur externe: (défaut: non) — ouvre les flux vidéo dans une autre app
- Portrait par défaut
- Lecture auto (Auto Play): — épisode suivant
- Sauvegarder la dernière image (Save Last Frame / Enable Screenshot): — capture en aperçu à l'arrêt; nécessite le moteur MediaKit
- Session média Bluetooth (Media Session Bluetooth): — contrôles Bluetooth + barre de notification; plus de batterie
- Durée de seek: 10 s
- Double-tap seek: 5 / 10 / 15 / 30 s (même clé que le seek)
- Seek TV: 10 s
- Boutons de seek TV: vrai (TV seulement)
- Garder l'écran allumé: vrai
- Orientation du lecteur: landscape — choix: landscape, portrait, system
- Vidéo portrait bord à bord: faux
- Confirmation de fermeture: double_back — choix: double_back, confirm, direct
- Style de téléchargement par lot: classic — choix: classic, minimal
- Mise à jour automatique des extensions: faux
- Vitesse par défaut: 1.0 — choix: 0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0 (même liste dans la feuille de vitesse du lecteur)
- Lecture automatique de l'épisode suivant: vrai
- Codes touches Personnalisé: précédent 0x10004, lecture 0x10005, suivant 0x10006
- Fichiers éditables: fichiers de configuration du lecteur et scripts (voir §11)
- Vitesse animation (animationSpeed): 0–3,0, 0 = désactivée — défaut: 1,0
- Raccourcis — app / lecteur / roman (shortcutsApp, shortcutsPlayer, shortcutsReader): oui/non par groupe — défaut: oui / oui / oui
- Langue de l'app (App Language / appLanguageCode): sélecteur (locale)
- Taux de rafraîchissement (Refresh Rate): sélecteur — valeurs Hz de l'appareil (60 / 90 / 120 / 144 Hz, selon l'appareil)
- Résolution (Resolution): sélecteur — modes d'affichage de l'appareil
- Fichier central: (boîte Hive playback_prefs, 1 294 lignes).
- Lecteur: lecteur configurable basé sur player-android
- Largeur du contour des sous-titres + aperçu en direct dans les réglages du lecteur
- Lecteurs externes: reçoivent les sous-titres et pistes audio du flux
- Lecteur configurable: plusieurs visionneuses, sens de lecture
- Moteurs: moteur Player + moteur Media3, sélection automatique / manuelle, bascule en conservant position, file, sous-titres, pistes audio, rotation
- Recherche Trakt: suivi, historique, reprise
- Sélecteur de fichiers système: Vidéos (dossiers contenant des vidéos), Navigateur de fichiers (arborescence complète)
- Informations: résolution, taille, date, point de reprise
- Remplissage automatique: titre en cours de lecture
- Clients lecteur Yo: liste
- Gestion des tâches: pause / reprise / réessayer / lot / recherche / filtres; historique; carte de vitesse globale; renommage auto
- Wi-Fi only: — défaut non — « Only download on Wi-Fi; blocks on mobile data »; si activé, le passage en données mobiles met vraiment la tâche en pause et reprend au retour du Wi-Fi (v0.8.0)
- Run speed test / Cancel: résultat en + + verdict + « ≈ X min per GB »
- Device (lecture seule): Model / RAM (Mo libres / Mo total) / CPU cores / App version
- Dossier de sortie — outputPath — défaut dossier Downloads public — sélecteur de dossier (avant Android R); chemin invalide / non inscriptible refusé
- Détection auto du mode: Oui / Non
- Zoom `ZoomMode`: `FIT_CENTER`, `FIT_HEIGHT`, `FIT_WIDTH`, `KEEP_START`
- Numéros de page `pages_numbers`: Oui / Non
- Préchargement pages `pages_preload`: Oui / Non; 10 pages suivantes; Wi-Fi seulement possible
- Minuteur défilement auto: vitesse 0,0–1,0; pause au toucher
- Afficher mode lecture: Oui / Non, défaut Oui
- Superposition zones de tap: Oui / Non, défaut Non
- Animer transitions de page: Oui / Non, défaut Oui
- Rotation par défaut: Libre (défaut)
- Plein écran: Oui / Non, défaut Oui
- Contenu dans encoche: Oui / Non, défaut Oui
- Garder écran allumé: Oui / Non, défaut Oui
- Numéro de page: Oui / Non, défaut Oui
- E-ink: flash au changement de page, Oui / Non, défaut Non; durée / intervalle / style non relevés
- Zones de tap: Défaut; modes Défaut, L, Kindlish, Bord, Droite et gauche, Désactivé
- Inverser zones de tap: Aucune (défaut)
- Rogner bordures: Oui / Non, défaut Non
- Diviser pages larges: Oui / Non, défaut Non
- Pivoter pages larges: Oui / Non, défaut Non; inversion rotation
- Paginé: type d'échelle Adapter à l'écran (défaut); position zoom Automatique; zoom auto images larges Oui (défaut); pan images larges Oui (défaut); zoom paysage; transitions; type zoom gauche / centre / droite; écart charnière
- Actions tap long: Oui (défaut); Définir comme couverture, Copier, Partager, Enregistrer
- Images: JPEG, PNG, GIF, WebP, AVIF, HEIF, JXL, APNG (Android 9+)
- Réglages du lecteur: nouveau lecteur — activé / désactivé
- Conserver la position de visionnage (défaut: non)
- Basculer de vidéo en cas d'échec de chargement (défaut: oui)
- Hébergeurs: Afficher les hébergeurs en échec (défaut: non); Afficher les hébergeurs vides (défaut: non)
- Hors écran: Vitesse de lecture (défaut: 1.0; préréglages 0.25 / 0.5 / 0.75 / 1.0 / 1.25 / 1.5 / 1.75 / 2.0 / 2.5 / 3.0 / 3.5 / 4.0); Inverser la durée (défaut: non); Format d'image (Ajuster / Remplir-recadrer / Étirer; défaut: Ajuster); Lecture automatique (défaut: non)
- Serveur BT: Installer / Démarrer / Arrêter / Mettre à jour / Désinstaller — états: non installé / en cours / arrêté; version installée + version distante affichées
- Désactiver le mini-lecteur: on / off
- Pause en cas de perte de focus: on / off — défaut: on (`true`)
- Débandage vidéo: on / off — défaut: off (`false`)
- Pistes vidéo: sélection
- Capture d'écran: enregistrer dans le presse-papiers
- Ajustement vidéo: Remplir (`Fill`) / Ajuster (`Best fit`)
- Lecture automatique (épisode suivant): on / off — défaut: on (`true`, clé `player_auto_play`)
- Qualité: 480p / 720p / 1080p (selon les qualités disponibles de l'épisode)
- Vitesse d'animation du double-clic: Sans animation (1) / Normale (500, défaut) / Rapide (250)
- Afficher le mode de lecture (défaut: oui)
- Afficher les zones tactiles (superposition) (défaut: non)
- Activer les transitions (défaut: oui)
- Charger à l'avance uniquement en Wi-Fi (défaut: oui)
- Pages (lecteur paginé): Zones tactiles: Par défaut / En L / Style livre / Bords / Droite et gauche / Désactivées; Inverser les zones tactiles: Aucune (défaut) / Horizontale / Verticale / Les deux (si zones ≠ Désactivées); Type de mise à l'échelle: Ajuster à l'écran (défaut) / Étirer / Ajuster à la largeur / Ajuster à la hauteur / Taille originale / Ajustement intelligent; Position du zoom initial: Automatique (défaut) / Gauche / Droite / Centre; Rogner les bordures (défaut: non); Zoom automatique dans les images larges (défaut: oui, si échelle = Ajuster à l'écran); Panoramique des images larges (défaut: oui, si zones ≠ Désactivées); Diviser les pages larges (défaut: non); Inverser le placement des pages divisées (défaut: non, si division active); Tourner les pages larges pour qu'elles rentrent (défaut: non); Inverser l'orientation des pages larges retournées (défaut: non, si rotation active)
- Actions: Afficher les actions en appuyant longuement (défaut: oui); Enregistrer les pages dans des dossiers séparés (défaut: non)
- Bande continue avec espaces: Tapoter par page (défaut: non); Rogner les bordures (défaut: non)
- Zones de tap plus petites (défaut: non)
- Forcer la barre de défilement horizontale (défaut: non)
- Afficher la barre de défilement verticale en paysage (défaut: non)
- Barre de défilement verticale pour gaucher (défaut: non)
- Paramètres de la duplication (groupe): Ignorer la file d'attente lors d'une nouvelle tentative (défaut: non)
- Mode navigation privée (défaut: non — suspend l'historique de lecture)
- À quel moment marquer l'épisode comme vu: 100 % / 95 % / 90 % / 85 % (défaut) / 80 % / 75 % / 70 %
- Conserver la position de veille sur les épisodes vus: oui/non, défaut non
- Basculer la vidéo en cas d'échec de chargement: oui/non, défaut oui
- Non-préférences (mémorisées par le lecteur): vitesse de lecture (défaut 1,0), presets de vitesse 0,25 / 0,5 / 0,75 / 1,0 / 1,25 / 1,5 / 1,75 / 2,0 / 2,5 / 3,0 / 3,5 / 4,0; aspect vidéo: Rogné / Adapter (défaut) / Étiré; inverser la durée: oui/non, défaut non; lecture automatique: oui/non, défaut non

## Audio

- Langues audio préférées (audio_preferred_languages): texte libre, codes séparés par virgules, minuscules; vide = défaut vidéo — vide
- Délai audio par défaut (audio_delay_default): ms (entier) — 0
- Correction de hauteur (audio_pitch_correction): — true
- Normalisation du volume (audio_volume_normalization): on/off (player af) — false
- Audio spatial (audio_spatial_audio): on/off (player af) — false
- Compression de plage dynamique / DRC (audio_drc_enabled): on/off (player af) — false
- Ignorer le focus audio (ignore_audio_focus): — false
- Canaux audio (audio_channels): AutoSafe, Auto, Mono, Stereo, ReverseStereo — AutoSafe
- Plafond du boost de volume (audio_volume_boost_cap): curseur 0–200 (0 = désactivé; player volume-max); %; entier — 30
- Sortie audio (audio_output): Auto, AudioTrack (audiotrack), AAudio (aaudio, faible latence), OpenSL ES (opensles) — Auto
- Sortie audio (sélecteur): Haut-parleur, Bluetooth, filaire, USB (une icône par appareil, routes silencieuses masquées)
- Passthrough surround (audio_passthrough): Off, Dolby Digital (ac3,eac3), Dolby Digital + DTS (ac3,eac3,dts), Tout (ac3,eac3,dts,dts-hd,truehd — incl. TrueHD / DTS-HD); force AudioTrack — Off
- Passthrough audio: Absent (vérifié)
- Passthrough audio : Non vérifié — aucun réglage nommé trouvé dans strings.xml ni dans les préférences audio
- Ouvrir le sélecteur à l'emplacement de la vidéo (audio_open_at_video_location): — Oui
- Qualité vidéo en ligne (HLS): démarrage sur le rendu de plus haute qualité; changement de rendu depuis Video Quality, y compris live; hls-bitrate dans player.conf prioritaire
- Badge LIVE (streams live): affiché dans la seekbar
- Proxy HLS (enable_hls_proxy): oui / non — oui
- Égaliseur (audio_equalizer_enabled): — false
- Égaliseur — mode (audio_equalizer_mode): DYNAMIC, MANUAL — DYNAMIC
- Égaliseur — bandes (audio_equalizer_bands): 7 bandes, gains −12…+12 dB (défaut 0), sérialisées en CSV — 0 partout
- Égaliseur — bandes: 7 bandes: 31 Hz, 62 Hz, 125 Hz, 250 Hz, 500 Hz, 1 kHz, 4 kHz; plage ±15 dB; gains persistés entre sessions — 0,0,0,0,0,0,0
- Égaliseur — pad Tone (audio_equalizer_tone_x, audio_equalizer_tone_y): Warm / Forward / Bright, Tilt, Contour — 0, 0
- Égaliseur — Tone pad dynamique: Tone X, Tone Y (0 par défaut), Tone Focused (non); 4 pas × 3 dB; réglages persistés
- Égaliseur — largeur de bande (audio_equalizer_focused): Broad, Focused — Broad
- Égaliseur — boost de volume (audio_equalizer_volume_boost) / (audio_equalizer_volume_boost_db): — / dB — 0
- Égaliseur — presets: Flat, Acoustic, Bass boost, Bass cut, Vocal, Treble boost, Treble cut, Loudness, Spoken word, Electronic, Rock, Hip hop, Jazz, Classical, Small speakers, Late night, Custom — Flat
- Gains des presets (dB, dans l'ordre des 7 bandes): Flat (0,0,0,0,0,0,0); Acoustic (3,2,1,2,1,2,2); Bass Boost (8,6,4,2,0,0,0); Bass Cut (−8,−6,−4,0,0,0,0); Vocal (−4,−2,1,4,4,2,0); Treble Boost (0,0,0,0,2,4,6); Treble Cut (0,0,0,0,−2,−4,−6); Loudness (7,4,0,−2,0,4,7); Spoken Word (−6,−3,2,4,3,0,−2); Electronic (6,4,1,0,2,4,5); Rock (5,3,−1,−3,1,4,5); Hip Hop (7,5,1,−1,1,2,3); Jazz (4,2,0,1,2,3,4); Classical (4,3,2,0,2,3,4); Small Speakers (6,4,2,0,−1,−2,−2); Late Night (4,2,1,0,−1,−2,−3); Custom (0,0,0,0,0,0,0)
- Bouton lecteur EQUALIZER: ajoutable aux contrôles
- AutoEq — profil casque (audio_autoeq_profile): recherche de casque, preset mesuré (« Preamp X.X dB, N filters ») — vide
- AutoEq — activé (audio_autoeq_enabled): — true
- AutoEq — cible Harman (audio_eq_target_in_ear): In-ear 2019, Over-ear 2018 — Over-ear (false)
- AutoEq: Non vérifié — aucun réglage nommé AutoEq trouvé; l'égaliseur propose des presets nommés et un mode dynamique (tone pad)
- Égaliseur: Absent (vérifié) — aucune occurrence dans le code; AutoEq absent aussi
- Paroles — récupération auto en ligne (lyrics_auto_fetch_online): — true
- Paroles — traduction auto (lyrics_auto_translate, hors Play Store): — false / non
- Paroles — langue cible (lyrics_target_language): liste des langues / code — en
- Paroles — affichage traduction (lyrics_translation_display_mode): DualLine, Replace — DualLine
- Paroles flottantes (floating_lyrics_enabled): — nécessite « Display over other apps »; ancrées à droite (floating_lyrics_dock_end, défaut true), position verticale (floating_lyrics_y, défaut 350) — false
- Artwork haute qualité (high_quality_artwork): — cover Apple Music jusqu'à 3000 px, puis TIDAL, même avec art embarqué; mise en cache — true
- Visualiseur audio (show_audio_visualizer): oui / non — non
- Style de visualiseur (audio_visualizer_style): Blob, Galaxy, Cuboid, Particle — Blob
- Mode veille audio (audio_standby_mode): oui / non — non
- Délai de veille (audio_standby_delay_seconds): secondes — 5
- Décodage logiciel audio: voir §2 — Automatique, Matériel, Logiciel puis Matériel, Matériel puis Logiciel
- Compresseur audio: voir §1 —, défaut: non
- Piste audio: sélection en lecture parmi les pistes de la vidéo
- Accélération: voir §1
- Langues audio préférées: champ texte, codes séparés par virgules (vide = défaut)
- Correction de la hauteur (pitch): (défaut oui)
- Canaux audio: Auto (auto-safe), Auto-Safe (auto, défaut), Mono, Stéréo, Stéréo inversée (af pan=[stereo|c0=c1|c1=c0])
- Plafond du boost de volume: curseur 0–200 (défaut 30, % au-delà de 100 %; boost jusqu'à 200 %)
- Délai audio: entier ms (défaut 0, panneau lecteur)
- Langues audio préférées (pref_audio_lang): texte libre, codes 2–3 lettres séparés par virgules, ex. ja,jpn (vide)
- Correction de la hauteur (pref_audio_pitch_correction): (oui)
- Canaux audio (pref_audio_config): AutoSafe (défaut), Auto, Mono, Stéréo, Stéréo inversée
- AutoSafe: layout système, sinon stéréo forcé; Auto: layout d'origine préféré; Mono: 1 canal; Stéréo: 2 canaux; Stéréo inversée: af pan=[stereo|c0=c1|c1=c0]
- Plafond du boost de volume (pref_audio_volume_boost_cap): curseur 0–200 (30)
- Délai audio (pref_audio_delay): ms (0) — panneau en lecture, pas de 50 ms, boutons Son entendu / Son repéré, Définir comme défaut / Réinitialiser
- Feuille pistes audio (en lecture): ajouter un audio externe, panneau délai audio, liste des pistes, « Off » = pas d'audio
- Qualité par défaut: auto — choix: auto, highest, 1080p, 720p, 480p
- Catégorie audio par défaut: sub — choix: sub, dub
- Bande-annonce automatique: vrai
- Bande-annonce HD: faux
- Reprise automatique: vrai
- Demander avant de sauter (épisode): faux
- Ajout automatique à Ma Liste: vrai
- Suivi automatique (trackers): vrai
- Choisir le lien avant de lire: faux
- Ambiance du lecteur portrait: vrai
- Boost de volume: 100 — bornes 0–200 (100 = aucun boost; 100–200 réglable dans le lecteur)
- Normalisation audio: faux (filtre dynaudnorm quand actif, bascule dans le lecteur)
- Recherche de livres audio: Audiobookshelf, navigation, chapitres, pochettes, recherche dans la timeline
- Tri: albums audio, séries TV (tri intelligent)
- Égaliseur: 10 bandes, 31 Hz à 16 kHz
- Effets: limiteur, gain de sortie, compression dynamique, bass boost dynamique, égaliseur FIR interpolé, égaliseur graphique, ViPER-DDC, convolver (réponses impulsionnelles), LiveProg, modélisation analogique, largeur de scène sonore, crossfeed, pièce virtuelle (réverbération)
- Audio: M4A / OPUS
- Qualité audio: meilleure / 192 / 128 / 64 / 32 / la plus basse (kbps)
- Multi-audio
- Type de téléchargement initial: Audio / Vidéo / Playlist / Commande — défaut Vidéo
- Audio: débit jusqu'à 968 kbps; intégrer / rogner la miniature; intégrer les paroles; sauvegarder.lrc; playlist comme album; langue audio ~100 langues; codec M4A / OPUS; format mp3 / m4a / aac / alac / flac / opus / wav / vorbis
- enableHighQualityAudioTimeStretch: on, défaut true
- playerVolume: 1.0, muet false
- Navigation: touches volume Non (défaut); inverser touches volume Non (défaut)
- Affichage: Plein écran (défaut: oui, Android 9+); Masquer les contrôles (défaut: non); Volume en pourcentage (défaut: oui); Barre système (défaut: non); Réduire les animations (défaut: non); Délai de disparition des contrôles (500 / 1000 / 1500 / 2000 / 2500 / 3000 / 3500 / 4000 / 4500 / 5000 ms; défaut: 4000); Opacité des panneaux (curseur 0–100 %; défaut: 60 %)
- Curseurs: Gestes volume / luminosité (défaut: oui); Inverser volume et luminosité (défaut: non)
- Correction de la hauteur tonale (défaut: oui)
- Plafond d'amplification du volume (défaut: 30)
- Dans le lecteur: Délai audio (défaut: 0)
- Volume: `0`–`1`, défaut `1`; boost de volume (gain mémorisé par série, `lastBoosted`)
- Pistes audio: sélection (piste préférée = langue audio préférée, sinon japonais)
- Audio préféré: `eng` / `jpn` / `chi` / `por` / `spa` / `ger` / `pol` / `cze` / `dan` / `gre` / `fin` / `fre` / `hun` / `ita` / `kor` / `dut` / `nor` / `rum` / `rus` / `slo` / `swe` / `ara` / `idn` — défaut: `jpn`
- Lecteur interne — Écran: Utiliser le mode plein écran: oui/non, défaut non; Forcer le mode paysage: oui/non, défaut non; Retenir le volume: oui/non, défaut non (reprend le volume de fin de l'épisode précédent); Retenir la luminosité (hors bureau): oui/non, défaut non
- Langues préférées: codes de langue séparés par des virgules (2–3 lettres), validation des codes
- Activer la correction de la hauteur de l'audio: oui/non, défaut oui
- Chaînes audio: Auto (`auto-safe` dans le code), Auto-safe (`auto` dans le code), Mono, Stéréo, Stéréo inversée (`pan=[stereo|c0=c1|c1=c0]`); défaut Auto-safe
- Limite de l'amplification du volume: curseur 0–200, défaut 30

## Gestes

- Retour haptique (haptic_feedback_enabled): — true
- Balayages page principale (main_page_swipes_enabled) / onglets imbriqués (nested_tab_swipes_enabled): — true
- Confirmer Retour pour quitter (confirm_back_to_exit): — false
- Geste luminosité (gestures_brightness) / geste volume (volume_brightness): — true
- Pincer pour zoomer (pinch_to_zoom_gesture): — true
- Glisser horizontal pour seek (horizontal_swipe_to_seek): — true
- Afficher la seekbar pendant le seek horizontal (show_seekbar_during_horizontal_seeking): — false
- Sensibilité du glisser horizontal (horizontal_swipe_sensitivity): curseur 0.020–0.100; Faible (<30), Moyen (<55), Élevé; float — 0.05
- Glisser les sous-titres → dialogue de seek (swipe_subtitles_to_seek_dialog): — true
- Glisser vers sous-titre suivant/précédent (swipe_to_subtitle_seek): — Oui
- Inverser la direction du glisser sous-titres (swipe_subtitles_invert_direction): — false
- Glisser vers le haut au centre (enable_center_swipe_up_gesture): — true
- Geste vertical au centre = position des sous-titres (center_vertical_subtitle_position_gesture): — true
- Exiger le double-tap pour chaque seek (require_double_tap_for_every_seek): — false
- Largeur des zones de double-tap (double_tap_seek_area_width): 20, 25, 30, 35, 40, 45 %; pourcentage (entier) — 35 %
- Actions par zone (gauche / centre / droite): None, PlayPause, Seek, Custom (Custom = codes Lua DoubleTapLeft / DoubleTapCenter / DoubleTapRight; centre: seulement None, PlayPause, Custom) — gauche Seek, centre PlayPause, droite Seek
- Geste simple gauche / centre / droite (left_double_tap_gesture, center_drag_gesture, right_drag_gesture): Aucun, Rechercher, Rechercher sous-titre,, Personnalisé, Précédent, Suivant — gauche Rechercher, centre, droite Rechercher
- Geste double-tap gauche / glisser centre / glisser droit (left_double_tap_gesture, center_drag_gesture, right_drag_gesture): None, Seek, PlayPause, Custom — gauche Seek, centre PlayPause, droite Seek
- Tap simple au lieu du double-tap (/right): — false
- Tap simple au centre (use_single_tap_for_center): — Non
- Tap simple (use_single_tap_for_left_right): — Non
- Empêcher le tap sur la seekbar (prevent_seekbar_tap): — Non
- Recherche relative (use_relative_seeking): — Oui
- Relâcher pour annuler (enable_release_to_cancel): — Oui
- Inverser le double-tap (reverse_double_tap): — Non
- Contrôles instantanés (instant_controls_toggle): (off = les contrôles attendent la fenêtre de double-tap; on = bascule immédiate au lever du doigt, peut clignoter pendant une recherche) — Non
- Touches multimédia Précédent / Lecture / Suivant (media_previous_gesture, media_play_gesture, media_next_gesture): None, PlayPause, Seek, Custom (codes Lua MediaPrevious / MediaPlay / MediaNext; Lecture: seulement None, PlayPause, Custom); Aucun, Rechercher, Rechercher sous-titre,, Personnalisé, Précédent, Suivant; None, Seek, PlayPause, Custom — Précédent Seek, Lecture PlayPause, Suivant Seek
- Balayage listes vidéo — droite (video_swipe_right) / gauche (video_swipe_left): None, ToggleWatched, AddToPlaylist, PlayNext, AddToQueue, Delete, MarkNew, LastPlayed, Finished, ClearHistory — droite ToggleWatched, gauche AddToPlaylist
- Balayage listes vidéo — largeur de zone par côté: curseur 1–50 % — 25 %
- Actions de balayage séparées pour l'audio (separate_audio_swipe_actions):; audio: seulement None, AddToPlaylist, PlayNext, AddToQueue, Delete — false (audio droite None, gauche AddToPlaylist)
- Toucher la miniature pour sélectionner (tap_thumbnail_to_select): — false
- Gestes personnalisés (Custom): Définis dans input.conf avec les codes: MBTN_LEFT_DBL (double-tap gauche), MBTN_MID_DBL (centre), MBTN_RIGHT_DBL (droite), PREV, PLAYPAUSE, NEXT
- Multi-tap continu: tap pour continuer à seeker sans lever le doigt (README)
- Glisser sous-titres (long-press centre): Déplacer les sous-titres verticalement (README)
- Boost de volume par geste: Le glisser vertical de volume peut dépasser 100 % jusqu'au plafond de boost (30 %)
- Fond d'écran — décalages : curseurs −1…1 (glisser) — 0
- Glisser horizontal pour chercher (swipe_enabled_key / swipeHorizontalEnabled): — défaut: oui
- Glisser vertical pour changer (swipe_vertical_enabled_key / swipeVerticalEnabled): — défaut: oui — droite: volume, gauche: luminosité
- Double-tap pour chercher (double_tap_enabled_key / doubleTapToSeekEnabled): — défaut: non
- Double-tap pour pause (double_tap_pause_enabled_key / doubleTapToPauseEnabled): — défaut: non — double-tap au centre
- Durée du double-tap (double_tap_seek_time_key / doubleTapTime): curseur 5–60 s, pas de 5 s — défaut: 10 s
- Gestes: non disponibles sur TV
- Gestes volume / luminosité: (défaut oui)
- Échanger volume et luminosité: (défaut non)
- Geste de zoom vidéo (pincer): (défaut non) — zoom jusqu'à 3x
- Glisser horizontal pour chercher: (défaut oui)
- Afficher la seekbar pendant le seek: (défaut non)
- Longueur d'intro par défaut: dialogue, 0–255 s (défaut 85 s)
- Longueur de saut: 30, 20, 10 (défaut), 5, 3 s, Désactivé (0)
- Seek fluide: (défaut non)
- Afficher les ovales de double-tap: (défaut oui)
- Afficher l'icône de seek: (défaut oui)
- Afficher le temps pendant le seek: (défaut oui)
- Double-tap gauche: Aucun, Chercher (défaut),, Basculer (Switch), Personnalisé
- Double-tap centre: Aucun, (défaut), Personnalisé
- Double-tap droite: Aucun, Chercher (défaut),, Basculer, Personnalisé
- Appui long: Aucun, Vitesse (défaut), Capture d'écran
- Appui long en pause: Ne rien faire (défaut), Lecture 2x, Capture d'écran
- Glisser vitesse en appui long: (défaut oui)
- Touche média Précédent: Aucun, Chercher,, Basculer (défaut)
- Touche média Lecture: Aucun, (défaut), Personnalisé
- Touche média Suivant: Aucun, Chercher,, Basculer (défaut)
- Codes personnalisés (option Personnalisé): DoubleTapLeft 0x10001, DoubleTapCenter 0x10002, DoubleTapRight 0x10003, MediaPrevious 0x10004, MediaPlay 0x10005, MediaNext 0x10006
- Activer les gestes volume et luminosité (pref_gesture_volume_brightness): (oui)
- Échanger volume et luminosité (pref_swap_volume_and_brightness): (non) — défaut: droite = volume, gauche = luminosité
- Double-tap gauche (pref_left_double_tap): Aucun, Chercher (défaut),, Basculer, Personnalisé
- Double-tap centre (pref_center_double_tap): Aucun, (défaut), Personnalisé
- Double-tap droite (pref_right_double_tap): Aucun, Chercher (défaut),, Basculer, Personnalisé
- Codes touches Personnalisé: gauche 0x10001, centre 0x10002, droite 0x10003
- Ajuster luminosité (adjustBrightness): — défaut: oui
- Ajuster volume (adjustVolume): — défaut: oui
- Inverser gestes (swapGestures): — défaut: non
- Seekbar sans pouce (thumbLessSeekBar): — défaut: non
- Aperçu de seek (seekPreview): — défaut: oui
- Double-tap seek, glisser vertical volume/luminosité, appui long vitesse: gestes en lecteur
- Délai sous-titres / audio en lecteur: sub-delay / audio-delay, valeur live, défaut 0,0 s — défaut: 0,0
- Thème des contrôles (Player Theme): sélecteur avec aperçu live 16:9
- Gestionnaire de thèmes JSON (JSON Theme Manager): importer / exporter / créer des thèmes de contrôles en JSON; compteur de thèmes importés
- Thème des indicateurs de glissement (Swipe Indicator Theme): sélecteur avec aperçu live, bascule Volume / Luminosité; volume 0–2.0, luminosité 0–1.0
- Style de la seekbar (Progress Slider Style): wavy (Linear Wavy), defaultm3 (Default M3), capsule, ios
- Forcer le style de seekbar du thème (Override Theme Slider Style): — utilise le style choisi au lieu de celui du thème actif
- Animer les contrôles (Animate Control Overlay / Animate Controls)
- Zones de gestes (Gesture Areas): Largeur zone luminosité: 10–45 % (défaut 35 %); Largeur zone volume: 10–45 % (défaut 35 %); Zone centrale : 10–80 % (100 − luminosité − volume); réinitialisation à 35 % / 35 %; réglage par glisser sur l'aperçu 16:9 ou par curseurs
- Gestes luminosité/volume ( Gestures / Enable Swipe Controls): — glisser vertical gauche = luminosité, droite = volume
- Maintenir pour accélérer (Hold to Speed Up)
- Doubler la vitesse actuelle en maintien (Double Current Speed on Hold / relativeHoldSpeed)
- Glisser pour chercher (Swipe to Seek / Slide to Seek): — glisser horizontal
- Double-tap pour chercher (DoubleTap Seek / seekDuration): curseur 0–50 s
- MegaSkip (skipDuration): curseur 0–120 s — défaut code: 85 s (guide)
- Aperçu de recherche (Seek Preview): — miniature pendant le scrubbing
- Pause à l'ouverture d'un panneau (Pause on Pane Open)
- Disposition des boutons (Bottom Controls / Layout Editor): emplacements Top Bar / Bottom Left / Bottom Right / Hidden; réordonnable par glisser-déposer; déplacement par menu (Top Bar, Bottom Left, Bottom Right, Hidden); réinitialiser la disposition par défaut; placement actif uniquement sur le thème de contrôles Default; boutons du guide: Playlist, Shaders, Quality, Subtitles, Audio, Sync Subs, Speed, Orientation, Aspect Ratio, External Player, Watch Together; migrations d'anciens identifiants: server → source, subtitles → tracks, audio_track → audio, quality → source
- Activer les Tap Zones
- Orientation: Horizontal, Vertical
- Contrôles par gestes: vrai — vertical: luminosité à gauche, volume à droite
- Glisser pour seek (horizontal): vrai
- Maintien pour vitesse 2×: vrai
- Verrouillage des contrôles, zoom (cycle de format), carte « Up next » avec compte à rebours
- Format vidéo (bouton Fit, cycle): Fit (contain) → Fill (cover) → Stretch (fill)
- Minuteur de sommeil: 5, 15, 30, 45, 60 min
- Mini-lecteur intégré: vrai
- PiP automatique: vrai; PiP natif (v2.3.7); mini-lecteur déplaçable (v2.3.7)
- Contrôles du lecteur — 16 contrôles: speed, tracks, quality, sources, more (épinglé, non masquable), episodes, fit, rotate, cast, info, decoder, enhance, colour, snapshot, sleep, pip
- Emplacements: top / left / right / hidden; max 5 en haut
- Défauts: haut = cast, info; gauche = speed, tracks, quality, sources, more; droite = episodes, rotate, fit; le reste masqué
- Barre supérieure fixe: retour, verrouillage, réglages
- Feuilles du lecteur: vitesse, pistes, qualité des liens, sources, épisodes, décodeur, amélioration (Anime4K), couleur, capture d'écran (snapshot), sommeil, PiP, Cast
- Flux (Feed): flux unifié multi-sources, recherches sauvegardées en lignes de flux, sections par catégorie (glisser-déposer), ordre des lignes
- Gestes de balayage
- Délai réseau — a2_networkTimeout — SeekBar 1–60 s — défaut 5
- Vitesse animation double-tap: Sans animation (1), Normale (500), Rapide (250); défaut Normale
- Bande longue: marge latérale Aucune (défaut); sensibilité masquage menu Faible (défaut); double-tap zoom Oui (défaut); désactiver zoom arrière Non (défaut); rogner bordures; diviser pages; seuil de menu
- Pas de groupe Zoom / Panoramique / Appui long dans cet écran (ajout propre à)
- Défilement automatique: Gestes de défilement automatique (défaut: non); Toasts de gestes de défilement automatique (défaut: non, si gestes actifs)
- Double Tap: Double tap (gauche): Aucun / Chercher (défaut) / Lecture-Pause / Basculer / Personnalisé; Double tap (centre): Aucun / Lecture-Pause (défaut) / Personnalisé; Double tap (droite): Aucun / Chercher (défaut) / Lecture-Pause / Basculer / Personnalisé; Personnalisé: lié via `input.conf`; codes: gauche `0x10001`, centre `0x10002`, droite `0x10003`
- Contrôles (médias): Précédent: Aucun / Chercher / Lecture-Pause / Basculer (défaut) / Personnalisé; Lecture/Pause: Aucun / Lecture-Pause (défaut) / Personnalisé; Suivant: Aucun / Chercher / Lecture-Pause / Basculer (défaut) / Personnalisé; Personnalisé: lié via `input.conf`; codes: précédent `0x10004`, lecture/pause `0x10005`, suivant `0x10006`

## Disposition / Contrôles / Boutons

- BACK_ARROW (fixe), VIDEO_TITLE (fixe), BOOKMARKS_CHAPTERS, PLAYBACK_SPEED, DECODER, HDR_MODE, SCREEN_ROTATION, FRAME_NAVIGATION, VIDEO_ZOOM, PICTURE_IN_PICTURE, CAST, ASPECT_RATIO, LOCK_CONTROLS, VIDEO_QUALITY, AUDIO_TRACK, SUBTITLES, CLIP, MORE_OPTIONS, CURRENT_CHAPTER, REPEAT_MODE, SHUFFLE, MIRROR, VERTICAL_FLIP, AB_LOOP, CUSTOM_SKIP, BACKGROUND_PLAYBACK, AMBIENT_MODE, POST_PROCESSING, TIME_NETWORK, EQUALIZER, SCOPES, PLAYLIST, MOTION_INTERPOLATION (si build compatible), FRAME_INTERPOLATION, FRAME_INTERPOLATION_FPS, FX, SLEEP_TIMER (feuille Plus), SWITCH_PLAYER_LAYOUT, NONE (réservé).
- player: 35 types.
- player: 32 types: BACK_ARROW, VIDEO_TITLE, BOOKMARKS_CHAPTERS, PLAYBACK_SPEED, DECODER, HDR_MODE, SCREEN_ROTATION, FRAME_NAVIGATION, VIDEO_ZOOM, PICTURE_IN_PICTURE, CAST, ASPECT_RATIO, LOCK_CONTROLS, VIDEO_QUALITY, AUDIO_TRACK, SUBTITLES, CLIP, MORE_OPTIONS, CURRENT_CHAPTER, REPEAT_MODE, SHUFFLE, MIRROR, VERTICAL_FLIP, AB_LOOP, CUSTOM_SKIP, BACKGROUND_PLAYBACK, AMBIENT_MODE, TIME_NETWORK, EQUALIZER, FRAME_INTERPOLATION, FRAME_INTERPOLATION_FPS, FX, NONE.
- player: Retour, Titre vidéo, Signets/Chapitres, Vitesse, Décodeur, Rotation, Navigation par image, Zoom, PiP, Ratio, Verrouiller, Piste audio, Sous-titres, Plus, Chapitre actuel, Répéter, Aléatoire, Miroir, Retournement vertical, Boucle A-B, Saut personnalisé, Lecture en arrière-plan, Mode Ambiant, Minuteur, Qualité vidéo, Aucun.
- Zone: player — player — player
- Haut gauche (top_left_controls): BACK_ARROW, VIDEO_TITLE — BACK_ARROW, VIDEO_TITLE — BACK_ARROW, VIDEO_TITLE
- Haut droite (top_right_controls): CAST, AUDIO_TRACK, SUBTITLES, MORE_OPTIONS — VIDEO_QUALITY, CURRENT_CHAPTER, DECODER, AUDIO_TRACK, SUBTITLES, MORE_OPTIONS — CAST, CURRENT_CHAPTER, DECODER, AUDIO_TRACK, SUBTITLES, MORE_OPTIONS
- Bas droite (bottom_right_controls): PLAYLIST, ASPECT_RATIO, SWITCH_PLAYER_LAYOUT, CLIP — PICTURE_IN_PICTURE, ASPECT_RATIO — FRAME_NAVIGATION, CLIP, VIDEO_ZOOM, PICTURE_IN_PICTURE, ASPECT_RATIO
- Bas gauche (bottom_left_controls): LOCK_CONTROLS, PLAYBACK_SPEED — LOCK_CONTROLS, BACKGROUND_PLAYBACK, SCREEN_ROTATION, PLAYBACK_SPEED, REPEAT_MODE, SHUFFLE, AB_LOOP — BACKGROUND_PLAYBACK, LOCK_CONTROLS, SCREEN_ROTATION, PLAYBACK_SPEED, REPEAT_MODE, SHUFFLE, AB_LOOP
- Rangée portrait (portrait_bottom_controls): CAST, SCREEN_ROTATION, SWITCH_PLAYER_LAYOUT, AUDIO_TRACK, SUBTITLES, PLAYBACK_SPEED, BACKGROUND_PLAYBACK, LOCK_CONTROLS, MORE_OPTIONS, CLIP — VIDEO_QUALITY, DECODER, AUDIO_TRACK, SUBTITLES, PLAYBACK_SPEED, REPEAT_MODE, SHUFFLE, SCREEN_ROTATION, LOCK_CONTROLS, BACKGROUND_PLAYBACK, PICTURE_IN_PICTURE, ASPECT_RATIO — CAST, SCREEN_ROTATION, DECODER, AUDIO_TRACK, SUBTITLES, BOOKMARKS_CHAPTERS, PLAYBACK_SPEED, BACKGROUND_PLAYBACK, REPEAT_MODE, SHUFFLE, VIDEO_ZOOM, FRAME_NAVIGATION, CLIP, ASPECT_RATIO, PICTURE_IN_PICTURE, LOCK_CONTROLS, MORE_OPTIONS
- Feuille « Plus » (more_sheet_controls): VIDEO_QUALITY, SCREEN_ROTATION, DECODER, AUDIO_TRACK, SUBTITLES, PLAYBACK_SPEED, REPEAT_MODE, SHUFFLE, VIDEO_ZOOM, FRAME_NAVIGATION, ASPECT_RATIO, PICTURE_IN_PICTURE, LOCK_CONTROLS, SLEEP_TIMER
- « More Sheet »: Accès rapide à tous les boutons et contrôles personnalisés (README)
- Un bouton = une seule zone paysage à la fois; réorganisation par glisser-déposer (appui long); Réinitialiser par défaut; aperçu en direct.
- Feuille « Plus » — onglets: Contrôles (boutons configurés dans more_sheet_controls), Esthétique (Verre, Mode Ambiant, etc.), Gestes (Pincer pour zoomer, pincer pour redimensionner le sous-titre, etc.), Réglages (réglages rapides du lecteur), Interaction (interrupteurs d'interaction).
- Placement de la seekbar : AboveButtons, BelowButtons (séparé ) — AboveButtons
- Placement des contrôles de lecture : Center, AboveSeekbar, BelowSeekbar (paysage: BelowSeekbar = « With button row ») — portrait Center, paysage BelowSeekbar
- Position des contrôles de lecture (portrait_playback_controls_position): AboveSeekbar, BelowSeekbar — AboveSeekbar
- Style de seekbar (seekbar_style): Thick, Normal, Standard, Wavy, Slim, Liquid; Standard, Wavy (ondulée), Thick (épaisse), Circular (circulaire), Simple; Normal, Standard, Wavy, Thick, Slim — Thick / Standard
- Thème des contrôles (player_controls_theme): Classic, Glass, Glossy — Classic
- Masquer le fond des boutons (hide_player_buttons_background): on/off — non
- Forcer le fond sombre des boutons (force_dark_player_buttons_background): on/off — false
- Afficher le conteneur externe de la seekbar (show_seekbar_outer_container): — non
- Opacité du fond des boutons (player_buttons_background_opacity): curseur 0–100 % par pas de 5 % — 55 %
- Badges de format média (show_media_format_badges): — résolution, codec vidéo, bit depth, HDR (HDR10, HDR10+, Dolby Vision), IMAX, 3D, audio (Dolby Atmos, TrueHD, Dolby Digital Plus, DTS:X, DTS-HD MA), canaux, source (Remux, WEB-DL, Blu-ray…) — true
- Coloriser les badges (colorize_media_format_badges): — couleurs de marque vs symboles couleur thème + logos gris — true
- Badges médias (show_media_badges): — oui
- Style de badges vidéo (video_badge_style): text (badges intégrés); packs de badges par marqueurs / packs distants — text
- HUD persistant dans la vidéo (persistent_status_enabled): — false
- HUD — ligne de progression (persistent_status_progress_line): — false
- HUD — position (persistent_status_position): Top, Bottom — Top
- HUD — emplacements (PersistentStatusSlot): None, PlaybackProgress, CurrentTime, BatteryStatus — gauche défaut CurrentTime, centre BatteryStatus, droite PlaybackProgress (TV: pas de BatteryStatus)
- HUD — préférer l'heure de fin / afficher la vitesse / micro-batterie: — true / true / true
- Verrouillage des contrôles: One-Tap Unlock (bouton en haut selon le côté touché), Double-Back Unlock (1er Retour = rappel, 2e rapide = déverrouille)
- Verrouillage « Slide to Unlock »: Mécanisme de glissement quand les contrôles sont verrouillés (README)
- Basculer lecteur vidéo/audio (SWITCH_PLAYER_LAYOUT): bouton « Switch to audio / video player », lecture continue
- Cartes vidéo —: extension (false), durée (false), taille (false), résolution (false), framerate dans résolution (false), indicateur sous-titres (false), indicateur support codec (false), barre de progression (true), miniatures grises si vu (true), titres centrés en grille (true)
- Chips vidéo: Extension (non), Durée (oui), Taille (oui), Résolution (non), fps dans résolution (non), indicateur sous-titres (non), indicateur support codec (non), barre de progression (oui), titres de grille centrés (oui)
- Limite du titre (prefer_limit_title_key / limitPlayerTitle): Aucune (0), 16 caractères, 32 caractères, 64 caractères, 128 caractères, Masquer le titre (-1) — défaut: 0
- Masquer les noms des contrôles (hide_player_control_names_key / hidePlayerControlNames): oui/non — défaut: non — Téléphone / Émulateur uniquement
- Infos affichées sur le titre (prefer_limit_show_player_info): multi-choix — Nom de la source (défaut: oui), Résolution (défaut: oui), Infos média (défaut: non)
- Nom de la source (showName)
- Résolution (showResolution)
- Infos vidéo (showMediaInfo)
- Métadonnées du lecteur: voir §6
- Plein écran: (défaut oui, Android 9+)
- Masquer les contrôles: (défaut non)
- Afficher le volume en %: (défaut oui)
- Afficher la barre de statut système: (défaut non)
- Réduire les animations: (défaut non)
- Temps avant disparition des contrôles: 500, 1000, 1500, 2000, 2500, 3000, 3500, 4000 (défaut), 4500, 5000 ms
- Opacité des panneaux: curseur 0–100 (défaut 60, affiché en %)
- Inverser la durée affichée: (défaut non)
- Boutons disponibles (17): BackArrow, VideoTitle, AutoPlay, Cast, SubtitleTracks, AudioTracks, QualityTracks, MoreOptions, PlaybackSpeed, CurrentChapter, LockControls, ScreenRotation, PictureInPicture, AspectRatio, VideoZoom, SkipIntro, CustomButton
- Zones: Haut droite paysage, Bas gauche paysage, Bas droite paysage, Portrait bas
- Haut gauche (fixe): BackArrow, VideoTitle
- Haut droite (défaut): AutoPlay, Cast, SubtitleTracks, AudioTracks, QualityTracks, MoreOptions
- Bas gauche (défaut): LockControls, ScreenRotation, PlaybackSpeed, CurrentChapter
- Bas droite (défaut): SkipIntro, CustomButton, PictureInPicture, VideoZoom, AspectRatio
- Portrait bas (défaut): ScreenRotation, AudioTracks, SubtitleTracks, CurrentChapter, PlaybackSpeed, VideoZoom, SkipIntro, AspectRatio, PictureInPicture, LockControls, MoreOptions
- Panneaux (feuilles): Vitesse de lecture, Pistes de sous-titres, Pistes audio, Pistes de qualité, Chapitres, Zoom vidéo, Ratios d'aspect, Plus, Capture d'écran
- Panneaux de réglages: Réglages sous-titres, Délai sous-titres, Délai audio, Filtres vidéo
- Créer / modifier / supprimer / monter / descendre / bouton principal: oui
- Champs par bouton: nom (unique), contenu (script au tap), contenu appui long, contenu au démarrage
- FAQ: lien vers le guide des boutons personnalisés
- Plein écran (player_fullscreen): oui/non (oui) — Android 9+ seulement
- Masquer les contrôles à l'ouverture du lecteur (player_hide_controls): oui/non (non)
- Afficher le volume en pourcentage (pref_display_vol_as_per): (oui)
- Afficher la barre de statut système avec les contrôles (pref_show_system_status_bar): (non)
- Réduire les animations du lecteur (pref_reduce_motion): (non)
- Temps avant masquage des contrôles (pref_player_time_to_disappear): 500, 1000, 1500, 2000, 2500, 3000, 3500, 4000 (défaut), 4500, 5000 ms
- Opacité des panneaux (pref_panel_opacity): curseur 0–100 % (60 %)
- Bouton par défaut: +85 s (saut d'intro, durée modifiable par appui long)
- Ajouter un bouton: bouton Ajouter en bas à droite; modifier: flèches = ordre, tap = définir comme principal / modifier / supprimer
- Bouton principal: un seul, affiché dans le lecteur; les autres dans la feuille Plus
- Par bouton: nom, contenu (code Lua au tap), contenu appui long, au démarrage (onStartup)
- Interface Lua
- Exemples documentés: +85 s, bascule debanding (appui long = choisir le seuil 0–4096)
- Dispatch interne: message de script call_button_<id> / call_button_<id>_long; $id, $isPrimary comme placeholders
- Type de rotation: Défaut, Libre (défaut), Portrait, Paysage, Portrait verrouillé, Paysage verrouillé, Portrait inversé
- Thème du lecteur (pref_reader_theme_key): Blanc (0), Noir (1, défaut), Gris (2), Automatique (3)
- Plein écran (fullscreen): (oui)
- Raccourcir l'encoche (cutout_short): (oui) — actif seulement si plein écran + Android 9+ + encoche présente
- Garder l'écran allumé (pref_keep_screen_on_key): (oui)
- Afficher le numéro de page (pref_show_page_number_key): (oui)
- Flash lors du changement de page (pref_reader_flash): (non)
- Durée du flash (pref_reader_flash_duration): curseur 1–15 (×100 ms, défaut 100 ms)
- Intervalle du flash (pref_reader_flash_interval): curseur 1–10 pages (1)
- Flash avec (pref_reader_flash_mode): Noir (défaut), Blanc, Blanc-Noir
- Style hero: cinematic — choix: cinematic, parallax
- Overlay d'infos lecteur: 15 champs possibles — resolution, source, provider, quality, vcodec, acodec, fps, vbitrate, buffer, dropped, decoder, speed, atrack, strack, af — vide par défaut = overlay désactivé
- Toujours afficher la qualité: faux
- Badges de qualité: vrai
- Cartes d'affiches: mise en page portrait / wide (défaut portrait); taille small / standard / large (défaut standard); placement du titre adaptive / inside / below; style du titre text / artwork
- Badges d'affiche: qualité, audio, score (héritent des badges, défaut vrai), genre = faux, adulte = faux, progression = faux, derrière = vrai
- Affiche personnalisée: URL d'affiche personnalisée (champ texte, enregistrer / effacer / réinitialiser), utiliser l'affiche personnalisée, masquer les libellés, surfaces: Accueil, Continuer, Collections, Bibliothèque, Recherche, Détails
- Telegram: bouton; Discord: bouton; Reddit: bouton
- GitHub: bouton; Contributeurs: bouton; Ko-fi: bouton; Fonctionnalités / Problèmes: bouton; Forks: bouton
- CGU / Politique de confidentialité (TOS / Privacy Policy): bouton; Politique des commentaires: bouton; Politique Watch Together: bouton
- Vérifier les mises à jour (Check for Updates): bouton
- Lecteur (9 sous-écrans): Lecteur interne, Disposition du lecteur, Gestes, Décodeur, Sous-titres, Audio, Boutons personnalisés, Éditeur, Avancé
- Partager les journaux (Share Logs): bouton — feuille de partage système
- Dossier des journaux (Log Directory): bouton — défaut: Documents de l'app; dossier personnalisé (customLogDirectory)
- with_genres: IDs, virgule = ET, barre verticale = OU
- with_keywords: IDs, virgule = ET, barre verticale = OU
- Barre de menu: macOS seulement
- Détection intelligente: nom de fichier depuis Content-Disposition + taille avant démarrage/queue
- Onglets catégories: Oui / Non; nombre d'éléments: Oui / Non; bouton Continuer la lecture: Oui / Non
- Bouton +1: oui, répétable
- Bouton traducteur: dans les notes
- Liste de boutons personnalisés: créer / modifier / supprimer / réordonner / marquer comme favori (primaire); Guide / FAQ
- Boutons de saut (opening / ending): on / off — défaut: on (`true`, clé `player_skips`)
- Version de l'app (affichée), Vérifier les mises à jour (bouton)
- Opening et ending: Boutons de saut (on / off); Saut automatique après 5 s (on / off)
- Défilement automatique: Afficher les contrôles dans le menu du lecteur (défaut: non); intervalle de défilement auto 1–30 s (défaut 8 s, dans le lecteur)
- Remplacer le dernier bouton (vue de navigation personnalisée: dernières + navigation; défaut: non)
- Afficher les boutons (défaut: non)
- Afficher le bouton Discord (défaut: non)
- Boutons personnalisés: Liste réordonnable par glisser; bouton « Définir par défaut » (favori); modifier / supprimer; Formulaire: Texte du bouton (requis), Code JS — appui (requis), Code JS — appui long, Code JS — démarrage
- Chaque raccourci est réassignable (appuyer sur la touche); un raccourci déjà utilisé est signalé; bouton Tout réinitialiser

## Sauts / Segments / Chapitres

- Chapitres Media3: Timeline avec chapitres, actions de segments (intro, récap, outro, crédits)
- Marqueurs de saut (enable_introdb): — true
- Fournisseur de segments (intro_segment_provider): IntroDB, TIDB (TheIntroDB v3), AniSkip (Anime v2), Anime Skip, Hybrid (All Providers), SkipDB; IntroDB, TIDB (The IntroDB), AniSkip (Anime), Anime Skip, Hybrid (le plus rapide) — Hybrid
- Détecter depuis les chapitres (detect_intro_outro_from_chapters): — true
- Mots-clés d' personnalisés (custom_intro_keywords_enabled + texte, custom_outro_keywords_enabled + texte): + texte libre (ex. « Intro, Opening, OP » / « Outro, Ending, ED ») — off / vide
- Saut automatique de l'intro / de l'outro (auto_skip_intro, auto_skip_outro): — false
- Saut en un tap: Segments intro, outro, récap, crédits, aperçu
- Saut de segments: Absent (chapitres et signets manuels uniquement; pas de détection de segments)
- Chapitres & signets (feuille Chapitres): Chapitres intégrés + signets manuels fusionnés sur une seule chronologie; toucher = sauter; double-tap saut atterrit aussi sur les signets; signet = position (ms) + titre + date de création
- Double-tap sur chapitre pour sauter (double_tap_chapter_to_skip): — Non
- Navigation par image (Frame Review): Image précédente/suivante (frame-back-step / frame-step), affichage image actuelle / totale, capture d'écran
- Navigation image par image (Frame Review): Bouton FRAME_NAVIGATION; image par image avec affichage du numéro d'image
- Bouton FRAME_NAVIGATION: ajoutable à la disposition des contrôles
- Export de clip (ClipExport): Intervalle A–B avec précision ms; Fast (Lossless Copy, copie de flux, démarre à la keyframe la plus proche); Exact Frame (Transcode, précis à l'image)
- Clips: Créer un clip, rogner et créer un clip, sauvegarder, effacer, export avec progression %
- Bouton CLIP: ajoutable à la disposition des contrôles
- Boucle A–B: Points A et B, bouton dédié; boucle avec marqueurs visuels sur la seekbar
- Compresseur vidéo (FFmpeg): Presets (taille cible en Mo, résolution cible, fps cible, ratio de taille 0–1), presets personnalisés, compression par lot, total d'espace économisé affiché
- Miroir / retournement vertical: Boutons MIRROR, VERTICAL_FLIP
- Saut personnalisé: Bouton CUSTOM_SKIP (90 s par défaut)
- Activer le saut d'intro: (défaut oui)
- Saut auto AniSkip: (défaut non, dépend du précédent)
- Saut d'intro style Netflix: (défaut non, dépend du précédent)
- Temps d'attente AniSkip: 5 (défaut), 6, 7, 8, 9, 10 s (dépend du précédent)
- Activer AniSkip: (défaut non, dépend du précédent)
- Désactiver AniSkip sur les chapitres: (défaut oui, dépend des deux précédents)
- Sauter les épisodes fillers: (défaut non)
- Activer le saut d'intro (pref_enable_skip_intro): (oui)
- Saut automatique de l'intro (pref_enable_auto_skip_ani_skip): (non) — actif seulement si saut d'intro activé
- Style Netflix pour le saut d'intro (pref_enable_netflixStyle_aniskip): (non) — actif seulement si saut d'intro activé
- Temps d'attente avant saut (pref_waiting_time_aniskip): 5 (défaut), 6, 7, 8, 9, 10 s — actif seulement si saut d'intro activé
- Activer AniSkip (pref_enable_ani_skip): (non) — actif seulement si saut d'intro activé; nécessite un suivi AniList ou MyAnimeList
- Désactiver AniSkip sur les chapitres (pref_disabled_ani_skip_chapters): (oui) — actif seulement si saut d'intro + AniSkip activés
- Désactiver les sauts (disableSkips): — masque les 4 suivants si oui — défaut: non
- Saut auto opening (autoSkipOpening): — défaut: non
- Saut auto ending (autoSkipEnding): — défaut: non
- Saut auto récap (autoSkipRecap): — défaut: non
- Sauter une seule fois (skipOnce): — défaut: oui
- Source sauts: AniSkip
- Nom de soumission AniSkip (aniSkipSubmitter): texte libre — défaut: vide
- Activer AniSkip (Enable AniSkip): — affiche les boutons sauter intro / outro / récap dans le lecteur
- Saut auto OP (Auto Skip OP)
- Saut auto ED (Auto Skip ED)
- Saut auto Récap (Auto Skip Recap)
- Saut auto une seule fois (Auto Skip Once Only)
- Saut auto Filler (Auto Skip Filler)
- Marquer comme vu (Mark As Watched / markAsCompleted): curseur 0–100 %
- Bouton sauter l'intro: vrai
- Guide parental (avertissements de contenu): vrai
- Saut automatique opening / ending / récap: faux
- MegaSkip: vrai — durée 85 s, bornes 5–180 s
- Saut automatique des fillers: faux
- Mises à jour ignorées (skippedUpdates): liste — défaut: vide
- Quantité personnalisée, sélection multiple: dans listes épisodes/chapitres
- Liste d'épisodes par anime, liste de chapitres par manga
- Tri des chapitres: alphabétique
- Indicateurs: chapitres manquants, point à côté des chapitres non lus
- Saut des fillers: automatique, selon les informations de suivi
- Saut d'intro: base AniSkip, bouton de saut
- Tri: alphabétique
- Actions par balayage sur les chapitres
- Saut d'intro / outro / récap: bases TheIntroDB, IntroDB, invites activées par défaut, saut automatique séparé (désactivé par défaut)
- Saut d'intro
- Ignorer la boîte de dialogue WebView — a2_skipWebViewDialog — booléen — défaut non
- autoSkipOpEd: on, défaut true; opEdSkipDuration: 85 s
- Durée de saut: nombre `1`–`50` s — défaut: `2`
- Saut automatique intro / outro: on / off — défaut: off (`false`)
- Saut de l'opening par minuteur: on / off — défaut: on (`true`, clé `player_skips_timer`)
- Lecteur interne — Lecture: Vitesse de lecture par défaut: 0,25 / 0,5 / 0,75 / 1,0 (défaut) / 1,25 / 1,5 / 1,75 / 2,0; Longueur de saut par défaut (double-clic): 1 / 3 / 5 / 10 (défaut) / 20 / 30 s; Longueur par défaut du passage de l'intro: curseur 1–255 s, défaut 85 s; À quel moment marquer l'épisode comme vu: 70 / 75 / 80 / 85 (défaut du constructeur) / 90 / 95 / 100 % (repli 75 % si valeur nulle — conflit de défauts noté)

## Lecteur externe / Cast / PiP / TV

- Seek TV, interface affichée (android_tv_interface_on_seek_key / tvSeekOnTime): curseur 5–60 s, pas de 5 s — défaut: 30 s
- Seek TV, interface masquée (tvSeekOffTime): curseur 5–60 s, pas de 5 s — défaut: 10 s
- Catégorie Android TV: masquée sur Téléphone
- Activer le Cast: (défaut non)
- Serveur Cast local — Port: champ entier (service HTTP local, arrêt/redémarrage du service à la modification)
- Autoriser les gestes dans les panneaux: (défaut non)
- Afficher le cercle de chargement: (défaut oui)
- Afficher l'indicateur de chapitre courant: (défaut oui)
- Mémoriser la luminosité: (défaut non); Valeur de luminosité mémorisée: float, -1 = non définie
- Mémoriser le volume: (défaut non); Valeur de volume mémorisée: float, -1 = non définie
- Mémoriser le ratio d'aspect: (défaut non); Dernier ratio d'aspect: float, -1 = aucun; Dernier anime du ratio: id, -1 = aucun
- Ratios d'aspect personnalisés: ensemble de chaînes (vide)
- Aspect: Recadrer (Crop), Adapter (Fit, défaut), Étirer (Stretch)
- Activer PiP: (défaut oui, si l'appareil le supporte)
- Toasts d'épisode en PiP: (défaut oui, dépend du précédent)
- PiP à la sortie: (défaut non, dépend du précédent)
- PiP: remplacer par le précédent: (défaut non, dépend du précédent)
- Toujours utiliser un lecteur externe: (défaut non)
- Lecteur externe préféré: Aucun (défaut) + lecteurs installés détectés: Player (interne), lecteurs de la famille Player (KT, KT Preview, Remote, REX, RX, Ex), MX Player, MX Player Free, MX Player Pro,,, Next Player, X Player, Web Video Caster, Amnis
- Activer le PiP (pref_enable_pip): (oui) — affiché seulement si l'appareil supporte le PiP
- Afficher les toasts d'épisode en PiP (pref_pip_episode_toasts): (oui) — actif seulement si PiP activé
- Passer automatiquement en PiP en quittant le lecteur (pref_pip_on_exit): (non) — actif seulement si PiP activé
- Remplacer par le précédent (pip_replace_with_previous): (non) — actif seulement si PiP activé
- Toujours utiliser un lecteur externe (pref_always_use_external_player): oui/non (non)
- Préférence de lecteur externe (external_player_preference): Aucun (défaut, ""), + lecteurs installés détectés
- Lecteurs externes supportés:, MX Player, MX Player Free, MX Player Pro,, playerKt, playerKt Preview, player Remote, Next Player, XPlayer, Web Video Caster
- Intent externe: titre Anime - Épisode, position reprise, return_result, headers HTTP, sous-titres (subs,, subtitles_location pour )
- Lecteur externe — feuille: Copier URL; Sélecteur (Android); Web Video Cast (Android); (bureau/iOS); Player externe (bureau)
- Lecteur externe — transmis: URL, titre, en-têtes, sous-titres, pistes audio
- Cast: feuille cast: épisodes, qualité, sous-titres, volume, vitesse
- Ouvrir fichiers locaux: sélecteur de fichiers
- Ouvrir dossier local: sélecteur de dossier
- Flux réseau: URL manuelle
- Torrent: magnet / fichier, lecture en streaming
- Ouvrir livre local: sélecteur de livre
- Lecteur TV natif: vrai; mode décodeur TV: hardwareOnly / hardwareFirst / softwareFirst
- Seek TV: 10 s; boutons de seek TV: vrai
- Recherche TV: style new / classic; overlay d'infos lecteur; télécommande TV
- Auth: clé API + JWT — Authorization: Bearer
- Recherche: GET /search?query=&type=&language= — type: series, movie, person
- Série: GET /series/{id}?meta=translations — name, slug, overview, firstAired, lastAired, status: Continuing, Ended — originalCountry, originalLanguage, averageRuntime, episodeCount, seasonCount, image, poster, fanart, banner, genres, networks, studios, airsDays, airsTime, rating, score
- Épisodes: GET /series/{id}/episodes/{season-type}?season=&page= — season-type: default, dvd, absolute, alternate — episodes — name, overview, aired, seasonNumber, number, absoluteNumber, image, runtime, finaleType
- Saison: GET /series/{id}/seasons/{season-type} — seasons — number, name, image
- Personnes: GET /series/{id}/cast, GET /series/{id}/crew — name, character, image, role
- Traductions: GET /series/{id}/translations/{language} — name, overview
- Ordres d'épisodes: airdate, DVD, absolute
- Langue de repli: anglais si traduction manquante
- with_cast: IDs
- sort_by: popularity.desc, vote_average.desc, first_air_date.desc, first_air_date.asc
- with_genres, without_genres
- with_networks
- with_keywords, without_keywords
- with_original_language
- vote_average_gte, vote_count_gte
- air_date_gte, air_date_lte
- first_air_date_gte, first_air_date_lte
- first_air_date_year
- include_null_first_air_dates
- language, page, timezone
- Recherche réseau: SMB v1 / v2 / v3, NFS, FTP, SFTP, UPnP / DLNA
- Recherche réseau: SMB, DLNA, TorrServer (réseau local)
- Recherche de titres: titre, affiche, synopsis, casting, scores
- Courbe de correction: neutre, cible Harman
- Réglages: activation par entrée, ajustement fin
- Égaliseur graphique: 9 bandes
- Presets: bass boost, réduction des basses, treble boost, réduction des aigus, loudness, vocal boost
- Mode hérité: si l'interface est vide pendant la lecture (Tidal, Yo, Soundcloud,, Poweramp, autres)
- Portée: système, musique et vidéo
- Connexions: 1–32 — défaut 4
- TLS: aucun / explicite / implicite
- WatchTogetherSettings: enabled: off, défaut false; followHost: on, défaut true; lastRoomName: vide; rememberedSession: null (roomName, password, joinedAt)
- Pas de groupe Cast dans cet écran (contrairement à)
- Activer le lecteur externe: on / off — défaut: off (`false`)
- Lecteur vidéo externe: chemin d'exécutable — défaut: `` (vide)
- Image dans l'image (PiP): on / off
- Plein écran, Muet, Cast (indiqué cassé: `Toggle Cast [broken]`)
- Incrustation vidéo (PiP, si l'appareil le supporte): Permettre l'utilisation du mode PiP: oui/non, défaut oui; Afficher les toasts d'épisode lors du passage d'un épisode à l'autre en mode PiP (si PiP): oui/non, défaut oui; Passer automatiquement en mode PiP en quittant le lecteur (si PiP): oui/non, défaut non; Remplace l'option passer 10 secondes par épisode précédent (si PiP): oui/non, défaut non
- Serveur de diffusion (Cast): Port du serveur Cast: texte (nombre entier)

## Config player / Scripts / Avancé lecteur

- Emplacement de stockage player.conf (player_conf_storage_location_uri): URI SAF du dossier de config player; vide = stockage interne — vide
- player.conf: texte (défaut vide); éditeur intégré avec coloration syntaxique, brouillon auto-sauvegardé (800 ms), indicateur « modifications non enregistrées », dialogue d'abandon, aide intégrée (liste des options player); sauvegarde externe + cache interne; texte complet, éditeur intégré (Sora, coloration TextMate); texte libre (éditeur intégré, ConfigEditorScreen) — vide
- input.conf: texte (défaut vide); même éditeur, aide sur les commandes; (+ externe si configuré); texte complet, éditeur intégré — vide
- Fichier player.conf / input.conf par défaut dans le repo: AUCUN (seuls des fichiers de coloration syntaxique TextMate existent sous assets/textmate/)
- Synchronisation du dossier player (PlayerConfigSync): Synchronise player.conf, input.conf, scripts/, script-opts/, shaders/ (.glsl/.hook/.comp), fonts/ (.ttf/.otf/.ttc/.woff/.woff2) depuis le dossier utilisateur vers le stockage interne avant l'init de libplayer; sinon utilise le contenu des préférences
- Propriété player.conf (player_conf_overrides): ensemble de clés; case à trois états par groupe (tout/rien/partiel) + compteur; alias gérés (sub-back-color/sub-shadow-color, sub-border-color/sub-outline-color, sub-border-size/sub-outline-size, script-opts/script-opts-append); « Tout réinitialiser »; ensemble de catégories ou d'options individuelles cédées à player.conf; les fonctions de l'app concernées se désactivent alors
- Fonctionnalités désactivées si option cédée: HDR_OUTPUT, ANIME4K, AMBIENT, AUDIO_TRACK_SELECTION (alang), SUBTITLE_TRACK_SELECTION (slang), SUBTITLE_DISCOVERY, VIDEO_ZOOM, VIDEO_ASPECT, HARDWARE_DECODER
- Activer les scripts Lua (enable_lua_scripts): — false / non
- Scripts sélectionnés (selected_lua_scripts): ensemble de noms de fichiers.lua /.js (dossier scripts/); activer/désactiver, partager, modifier (éditeur intégré), créer (+); liste inactive sans emplacement de stockage; ensemble de noms de fichiers (.lua/.js, dans le dossier player de l'utilisateur); ensemble — vide
- Scripts — chargement: Lua (.lua) et JavaScript (.js); éditeur Sora avec coloration TextMate; chargement sans redémarrage; support require via script-modules/; Lua (.lua) et JavaScript (.js); chargement à l'exécution sans redémarrage; support des modules Lua (script-modules/, require); éditeur Sora avec coloration TextMate; écran de gestion + éditeur Lua intégré (LuaScriptEditorScreen)
- Boutons personnalisés (custom_buttons_json): 8 emplacements (gauche 0–3, droite 4–7); par bouton: id (UUID), title, content (script au tap), longPressContent (appui long, ""), onStartup (au démarrage, ""), enabled (true), scriptLanguage: LUA, JS (défaut LUA); import/export XML; 8 emplacements réordonnables; chaque bouton: titre, commande (tap), commande appui long, commande au démarrage, activé/désactivé; export/import XML; JSON — boutons exécutant du Lua, du JavaScript ou des commandes player —
- Commandes personnalisées: fichier _CUSTOM_COMMANDS.md présent à la racine du repo
- Effacer le cache: miniatures (taille affichée), polices (taille + nombre.otf/.ttf), config player.conf+input.conf (taille affichée)
- Activer les scripts: (défaut non) — demande l'accès à tous les fichiers (Android 11+)
- player.conf: éditeur intégré, texte (vide par défaut)
- input.conf: éditeur intégré, texte (vide par défaut)
- Page de statistiques du lecteur: entier (défaut 0 = désactivée)
- Exporter les journaux de crash: action
- Journalisation détaillée: (redémarrage requis)
- Infos de débogage: écran dédié (infos appareil, workers, schéma de sauvegarde)
- Guide d'onboarding: écran dédié
- Gérer les notifications: action (réglages système)
- Mise à jour auto de l'app: multi-sélection: Wi-Fi uniquement, Réseau non mesuré, En charge, Désactiver le téléchargement auto
- Téléchargement des mises à jour dans l'app (v0.5.221): — téléchargement dans l'écran, descriptions auto-dépliantes
- Activité en arrière-plan — Désactiver l'optimisation de la batterie: action; Don't kill my app: lien
- Données — Invalider le cache de téléchargement: action; Effacer la base de données anime: écran dédié
- Réseau — Effacer les cookies: action; Effacer les données WebView: action (cache, formulaires, historique, SSL, stockage)
- DNS over HTTPS: Désactivé (-1), Cloudflare, Google, AdGuard, Quad9, AliDNS, DNSPod, 360, Quad 101, Mullvad, Control D, Njalla, Shecan, LibreDNS (redémarrage requis)
- User-Agent par défaut: champ texte; Réinitialiser le User-Agent: action (redémarrage requis)
- Masquer les en-têtes sensibles dans les journaux HTTP détaillés: (redémarrage requis)
- Bibliothèque — Actualiser les couvertures de la bibliothèque: action
- Réinitialiser les drapeaux de lecteur par série: action
- Mettre à jour les titres des animes de la bibliothèque
- Extensions — Installateur d'extensions: Système, Shizuku, Privé (Privé exclu en release); Révoquer la confiance des extensions: action
- Outils de développement — Chiffrer la base de données: (confirmation)
- Performance — Lancer le benchmark de performance (30 s): action, rapport copiable (frames + mémoire)
- Activer les scripts player (player_scripts, pref_player_user_files): oui/non (non) — scripts Lua dans le sous-dossier de l'emplacement de stockage
- Éditer le fichier de configuration player (pref_player_conf): texte, fichier
- Éditer le fichier d'entrée player (pref_player_input): texte, fichier
- Page de statistiques par défaut (pref_player_statistics_page): entier (0 = désactivée)
- Pages de statistiques (feuille Plus, en lecture): Off, Page 1 = stats usuelles, Page 2 = timings des frames, Page 3 = stats du cache d'entrée, Page 4 = raccourcis actifs, Page 5 = infos des pistes sélectionnées
- Éditeur de fichiers player: types Scripts ( dossier scripts), Script-opts ( dossier script-opts); créer / renommer / supprimer un fichier, éditeur de code intégré, nom de fichier validé (unicité insensible à la casse, nom de fichier valide), taille et date de modification affichées
- Dossier de config player: sous l'emplacement de stockage; sous-dossiers scripts, script-opts
- Masquer dans les éléments de la bibliothèque anime (hideInAnimeLibraryItems)
- Dépôts d'extensions anime: écran dédié, nombre de dépôts
- Afficher les sources NSFW (showNsfwSource): — redémarrage requis, authentification biométrique
- Installateur d'extensions (extensionInstaller): liste selon le build; option Privée masquée en version stable; option Shizuku (dialogue si Shizuku absent)
- Révoquer la confiance des extensions: action (manga + anime, redémarrage requis)
- Économiseur de données (dataSaver): Désactivé (défaut), Bandwidth Hero, WSRV, Resmush.it
- Serveur d'économiseur (dataSaverServer): texte — actif seulement si Bandwidth Hero
- Économiseur pour le téléchargeur (dataSaverDownloader): — actif si ≠ Désactivé
- Ignorer JPEG (dataSaverIgnoreJpeg): — actif si ≠ Désactivé
- Ignorer GIF (dataSaverIgnoreGif): — actif si ≠ Désactivé
- Qualité d'image (dataSaverImageQuality): 10 %, 20 %, 40 %, 50 %, 70 %, 80 %, 90 %, 95 % — actif si ≠ Désactivé
- Format image JPEG (dataSaverImageFormatJpeg): — actif si ≠ Désactivé et ≠ Resmush.it
- Couleur noir et blanc (dataSaverColorBW): — actif seulement si Bandwidth Hero
- Exporter les journaux de crash (dumpCrashLogs): action
- Journalisation détaillée (verboseLogging): — redémarrage requis
- Infos de débogage: écran dédié (DebugInfo, WorkerInfo, schéma de sauvegarde)
- Guide d'accueil: écran d'onboarding
- Gérer les notifications: réglages système Android
- Activité en arrière-plan: désactiver l'optimisation de la batterie (action système), « Don't kill my app! » (lien)
- Données: invalider le cache de téléchargement (action), effacer la base manga (écran), effacer la base anime (écran)
- Réseau: effacer les cookies (action), effacer les données WebView (action), DNS over HTTPS (dohProvider): Désactivé (-1), Cloudflare, Google, AdGuard, Quad9, AliDNS, DNSPod, 360, Quad 101, Mullvad, Control D, Njalla, Shecan, LibreDNS — redémarrage requis; User-Agent par défaut (defaultUserAgent): texte; réinitialiser le User-Agent: action
- Bibliothèque: actualiser les couvertures de la bibliothèque (action), réinitialiser les drapeaux du lecteur (action)
- Utiliser player.conf (usePlayerConfig renommé: utiliser config player): oui/non — défaut: oui
- Éditeur player.conf: texte, fichier, lignes clé=valeur, commentaires #, profils [nom] ignorés, préfixe -- retiré, no- = no — défaut: vide
- Utiliser scripts (useScripts): — défaut: oui
- Scripts:,, — import, suppression, liste désactivés (disabledScripts) — défaut: vide
- Réglage fin (tuning): — affiche les réglages suivants — défaut: non
- Sync vidéo (videoSync, si tuning): audio, display-resample, display-vdrop, desync — défaut: audio
- Interpolation (interpolation, si tuning): — défaut: non
- Cache secondes (cacheSeconds, si tuning): 10–1800 s — défaut: 300 s
- Lecture anticipée (readahead, si tuning): 5–300 s — défaut: 30 s
- Threads décodeur (decoderThreads, si tuning): 0–16 — défaut: 4
- Deband (deband, si tuning): — défaut: non
- Deband itérations (debandIterations, si tuning): 1–8 — défaut: 2
- Deband seuil (debandThreshold, si tuning): 0–200 — défaut: 64
- Downscaling correct (correctDownscaling, si tuning): — défaut: oui
- Upscaling sigmoïde (sigmoidUpscaling, si tuning): — défaut: oui
- Scale (scale, si tuning): bilinear, spline36, ewa_lanczos, ewa_lanczossharp, mitchell, catmull_rom — défaut: spline36
- Cscale (cscale, si tuning): mêmes valeurs — défaut: spline36
- Dscale (dscale, si tuning): mêmes valeurs — défaut: mitchell
- Tone mapping (toneMapping, si tuning): auto, bt.2390, hable, mobius, reinhard, clip — défaut: auto
- Pic cible (targetPeak, si tuning): 10–1000 — défaut: 100
- Activer les réglages expérimentaux: oui/non (défaut: non) — verrouille tout le §3 et la configuration player.conf
- Synchronisation vidéo (Video Sync): audio (défaut), display-resample, display-vdrop, display-adrop
- Interpolation d'images (Frame Interpolation): (défaut: non)
- Correction de hauteur audio (Audio Pitch Correction): (défaut: true)
- Cache Minutes: curseur 0–60 min — défaut code: 2; guide: 5
- Demuxer Readahead: curseur 0–120 s — défaut code: 20; guide: 30
- Demuxer Max Buffer: curseur 16–512 Mo — défaut code: 32; guide: 128
- Threads décodeur (Decoder Threads): curseur 0–16 — défaut: 4; 0 = auto
- Algorithme d'upscale (Scaling Algorithm / scale): spline36 (défaut), ewa_lanczossharp, bilinear, bicubic, oversample
- Scalaire chroma (Chroma Scaler / cscale): spline36 (défaut), ewa_lanczossharp, bilinear, mitchell
- Algorithme de downscale (Downscaling Algorithm / dscale): mitchell (défaut), bicubic, bilinear, hermite
- Debanding (Deband): (défaut: true)
- Tone Mapping: auto (défaut), clip, mobius, reinhard, hable, spline
- Profondeur de dithering (Dither Depth): auto (défaut), 8, 10, no
- Taille du tampon (Buffer Size): valeur en octets (registre) — valeur par défaut non vérifiée
- Utiliser le tampon (Use Buffering)
- Configuration player.conf: Utiliser player.conf: oui/non (défaut: non); Éditeur player.conf intégré (texte, 85 % de l'écran, chemin du fichier affiché + copie du chemin, bouton Charger le modèle, bouton Effacer); modèle fourni: hwdec=auto, scale=ewa_lanczossharp, cscale=ewa_lanczossharp, dscale=mitchell, correct-downscaling=yes, sigmoid-upscaling=yes, deband=yes, cache=yes, demuxer-readahead-secs=60; aide: une option par ligne, ex.
- Site de contournement (override_site_key): ajouter / supprimer un site
- Description
- Script: — défaut non (bureau seulement)
- Automatic library update; Automatic updates device restrictions (ensemble); Categories (incluses/exclues, exclu gagne); Refresh entry details; Smart update; Auto update interval (défaut 0); Auto update metadata: off, défaut false; Custom update interval per entry (expérimental)
- Version; Check for updates; Check for updates automatically (max 1/jour à l'ouverture); Check extension updates
- Allow background work: on/off; Crash logs; Verbose logging: off (redémarrage requis)
- Load pages in parallel: max 3 pages à la fois
- Custom update interval per entry
- Auto-scroll in long strip (+ Scroll speed 1–10, défaut 4)
- Two pages side by side
- Trust certificates you installed (redémarrage requis)
- FullscreenSwitchMode: ALWAYS_SHOW_FLOATING (défaut), AUTO_HIDE_FLOATING, ONLY_IN_CONTROLLER
- enableFramePreview: on, défaut true
- VideoEnhancementDefaultMode: OFF (défaut), PERFORMANCE, QUALITY
- autoMarkDone: on, défaut true
- hideSelectorOnSelect: défaut false dans le code (migration V2: true pour anciennes installations)
- autoFullscreenOnLandscapeMode: off, défaut false
- enableFoldableHoverMode: on, défaut true
- autoPlayNext: on, défaut true
- autoSwitchMediaOnPlayerError: on, défaut true
- enableHlsAdFiltering: on, défaut true; hlsAdFilteringMode: ALL, SMART, OFF (null par défaut)
- displayModeId: 0
- fastForwardSpeed: 2.5x
- playbackSpeed: 1.0; rememberPlaybackSpeed: on, défaut true; minPlaybackSpeed: 0.5; maxPlaybackSpeed: 2.5 (vitesses proposées 0.5–2.5, dont 2.5x + vitesse personnalisée)
- backgroundBehavior: AUTO_PICTURE_IN_PICTURE (défaut), PAUSE, BACKGROUND_PLAYBACK
- Description dépliée `KEY_COLLAPSE_DESCRIPTION`: Oui / Non, défaut Non
- Types de fichiers; fichiers `.lua` / `.conf` et autres: créer / ouvrir-éditer (coloration syntaxique) / renommer / supprimer; taille et date de modification affichées
- Fichiers utilisateur du lecteur (scripts) (défaut: non)
- Fichier de configuration du lecteur (éditeur intégré, fichier `player.conf`)
- Fichier de saisie du lecteur (éditeur intégré, fichier `input.conf`)
- Partager les rapports de plantage (action)
- Rapports détaillés (défaut: non, sauf build debug)
- Masquer les en-têtes sensibles dans les logs (défaut: oui)
- Informations de débogage (action)
- Guide de premier lancement (action)
- Désactiver la fonction d'optimisation de la batterie (action)
- Don't kill my app! (lien)
- Effacer la base de données (action: historique des séries hors bibliothèque)
- Services spéciaux: Discord (connexion: nom d'utilisateur / mot de passe, configuration Discord)
- Types de fichiers (scripts et options du lecteur), création / renommage / suppression de fichiers, éditeur de code avec coloration syntaxique
- Utiliser les fichiers du lecteur de l'utilisateur: oui/non, défaut non (dossier `player-config`)
- Modifier le fichier de configuration du lecteur (`player.conf`): éditeur de texte
- Modifier le fichier d'entrée du lecteur (`input.conf`): éditeur de texte (affectation du clavier)
- Discord: configuration Discord RPC (connexion par token, stocké localement, à vos propres risques)
- Informations de débogage; Ouvrir le menu de débogage (avertissement: peut corrompre la bibliothèque)
- Effacer les cookies; Effacer la base de données (supprime l'historique des séries hors bibliothèque); Effacer les données WebView
- Liste d'agents utilisateurs par défaut: texte libre, défaut `Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Mobile Safari/537.36`; Réinitialiser la liste
- Actualiser les couvertures de la bibliothèque
- Réinitialiser les paramètres du lecteur par série (longueur d'intro et diffusion de l'épisode suivant)
- Installeur d'extensions: Legacy, PackageInstaller, Shizuku, Privé
- Révoquer les extensions provenant d'un répertoire additionnel
- Niveau de journal (EHLogLevel): liste des niveaux
- Chiffrer la base de données: oui/non, défaut non

## Téléchargements

- Lecture d'URL directe: Champ URL + bouton combiné
- Syncplay: Rejoindre une salle Syncplay pour synchroniser pause, reprise, seek et position avec d'autres spectateurs
- Google Cast: Bouton Cast natif, découverte, transfert titre/état/position, cast de fichiers locaux via serveur LAN temporaire tokenisé (byte-range, CORS), cast de flux HTTP(S), retour au téléphone à la position du récepteur
- Cast: aucun réglage Cast dédié — seul le bouton CAST du lecteur; Google Cast (Default Media Receiver, handoff position, serveur LAN temporaire avec byte-range + CORS, retour au téléphone à la position du récepteur)

## Réseau / Proxy / DNS / Serveurs

- Moteur réseau du lecteur: Système (`SYSTEM`) / OkHttp (`OKHTTP`) / Cronet (`CRONET`) — défaut: `OKHTTP`; visible en debug seulement, release forcée à `OKHTTP` (clé `player_transport`)
- Décodeur: ExoPlayer Media3 1.7.1, HLS; source de données OkHttp / Cronet / Système (voir Moteur réseau)
- Cache lecteur: `PlayerCacheDataSourceProvider` / `PlayerDataSourceProvider` (aucun réglage exposé)

## Données / Stockage / Sauvegarde / Mises à jour

- Exporter les journaux: infos appareil + tampon de log (limité par debug_log_size_mb); copie les logs à partager avec les développeurs (Dump logs)
- Écran Codecs (CodecCapabilitiesScreen): capacités de décodage de l'appareil
- Informations codec: Écran en lecture seule (codecs disponibles)
- Syncplay: aucun réglage trouvé dans le code
- Compression vidéo (FFmpeg): aucune occurrence dans le code (seule la compression PNG des captures 0–9 et la qualité existent)
- Tampon disque (video_buffer_disk_key / bufferDiskMB): Automatique (0), 10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 150, 200, 250, 300, 350, 400, 450, 500 Mo — défaut: 0
- Tampon RAM (video_buffer_size_key / bufferRamMB): mêmes valeurs — défaut: 0
- Durée du tampon (video_buffer_length_key / bufferTimeSec): Automatique (0), 1 min, 1 min 30 s, 2 min, 2 min 30 s, 3 min, 3 min 30 s, 4 min, 5 min, 6 min, 7 min, 8 min, 9 min, 10 min, 15 min, 20 min, 30 min — valeurs 0, 60, 90, 120, 150, 180, 210, 240, 300, 360, 420, 480, 540, 600, 900, 1200, 1800 s — défaut: 0
- Vider le cache vidéo (video_buffer_clear_key): action, taille du dossier cache affichée
- Preset taille de tampon: default — choix: low, default, high
- Taille max: low 32 Mio, default 128 Mio, 512 Mio
- Tampon arrière: low 16 Mio, default 48 Mio, high 128 Mio
- Preset longueur de tampon: default — choix: low, default, high, max
- Longueurs: low 15 s, default 60 s, high 120 s, max 300 s
- Tampon personnalisé: faux — si actif: min 50 s (5–1200), max 60 s (5–1200), début 3 s (1–30), après blocage 5 s (1–60), arrière 30 s (0–120), mémoire 128 Mo (32–2000; max 512 côté player)
- Cache natif téléphone: faux — 128 Mo, bornes 32–2000
- Cache disque téléphone: faux — 2 Go, bornes 1–20
- Taille max du journal — entier — défaut 10000

## IA

- Précédent (pref_media_previous): Aucun, Chercher,, Basculer (défaut), Personnalisé
- (pref_media_playpause): Aucun, (défaut), Personnalisé
- Suivant (pref_media_next): Aucun, Chercher,, Basculer (défaut), Personnalisé

## Outils de recherche

- Recherche de casque AutoEq: « Headphone or measurement source », recherche, « No matching headphones », « Choose headphones »
- Activer le geste de recherche horizontale (pref_gesture_horizontal_seek): (oui)
- Afficher la seekbar pendant la recherche (pref_show_seekbar): (non)
- Durée d'intro par défaut (pref_default_intro_length): 0–255 s (85 s); 0 = bouton +85s désactivé
- Durée de saut (pref_skip_length_preference): 30, 20, 10 (défaut), 5, 3, 0 s (0 = désactivé)
- Recherche de casque / polices: non — absent
- Piste secondaire affichable
- Recherche AutoEq: par modèle de casque
- Base AutoEq: 2 000+ modèles, 5 000+ profils (selon la source)
- Recherche AutoEq: par modèle de casque, via aeq.timschneeberger.me
- Recherche en cours: Activer le geste de recherche horizontale: oui/non, défaut oui; Afficher la barre de recherche lors de la recherche: oui/non, défaut non; Longueur par défaut du saut d'intro: roue 0–255 s, défaut 85 s; Durée de saut par double tap: 30 / 20 / 10 (défaut) / 5 / 3 s, Désactiver (0); Activer la recherche précise: oui/non, défaut non (ne se limite pas aux images-clés: plus précis, plus lent)

## Captures / Thermique / Divers

- Captures — format (screenshot_format): PNG, WEBP; PNG, JPG, JPEG, WebP; PNG player_snapshot_<horodatage>.png dans — PNG
- Captures — inclure les sous-titres (include_subtitles_in_snapshot): — false
- Captures — modèle de nom (screenshot_template): texte, variables: %f titre/fichier, %p position (s), %Y %m %d, %H %M %S, %wH %wM %wS %wT heure murale — player_snapshot_%Y%m%d_%H%M%S
- Captures — qualité (screenshot_quality): 1–100; 0–100 — 90
- Captures — compression PNG (screenshot_png_compression): 0–9; entier — 7
- Captures — WebP sans perte (screenshot_webp_lossless, si WEBP): — false
- Captures — dossier (last_snapshot_folder_id) / (screenshot_folder_uri): sélecteur de dossier, −1 = aucun; URI — −1 / « »

# Compléments (présents dans les autres fichiers, absents du rapport unique)

## Lecteur en lecture

- **Aperçu miniature lors de la recherche** : ajouté en v0.18.2.0, aucun réglage dédié lu dans les fichiers de préférences

## Lecteur

| Paramètre | Valeurs / options | Défaut |
| Étape vitesse en lecteur | pas de 0,05, min 0,25, max 4,0 (10,0 si vitesse maudite) | — |
| Source sauts | AniSkip | — |
| Double-tap seek, glisser vertical volume/luminosité, appui long vitesse | gestes en lecteur | — |
| Minuteur vidéo | aucun minuteur vidéo dans le code  (seul un minuteur musique/audiobook existe) ; minuteur d'arrêt (Sleep Timer)  : presets 15, 30, 45, 60, 90, 120 min ; curseur personnalisé 5–180 min (pas de 5 min) ; minuteur de sommeil  : presets 15/30/45/60 min (README) ; sélecteur de durée | — |
| Saut en un tap  | Segments intro, outro, récap, crédits, aperçu | — |
| Bouton FRAME_NAVIGATION  | ajoutable à la disposition des contrôles | — |
| Clips  | Créer un clip, rogner et créer un clip, sauvegarder, effacer, export avec progression % | — |
| Bouton CLIP  | ajoutable à la disposition des contrôles | — |
| Boucle A–B | Points A et B, bouton dédié ; boucle avec marqueurs visuels sur la seekbar  | — |
| Miroir / retournement vertical  | Boutons MIRROR, VERTICAL_FLIP | — |
| Saut personnalisé  | Bouton CUSTOM_SKIP (90 s par défaut) | — |

## Lecteur externe / Cast / Lecture locale

| Cast | feuille cast : épisodes, qualité, sous-titres, volume, vitesse | — |
| Ouvrir fichiers locaux | sélecteur de fichiers | — |
| Ouvrir dossier local | sélecteur de dossier | — |
| Flux réseau | URL manuelle | — |
| Torrent | magnet / fichier, lecture en streaming | — |
| Ouvrir livre local | sélecteur de livre | — |

## Audio (réglages vidéo inclus)

| Passthrough audio  | Absent (vérifié) | — |
| Dossier du sélecteur audio (`audio_picker_path`)  | chemin | vide |
| Bouton lecteur EQUALIZER  | ajoutable aux contrôles | — |
| AutoEq  | Non vérifié — aucun réglage nommé AutoEq trouvé ; l'égaliseur propose des presets nommés et un mode dynamique (tone pad) | — |
| Égaliseur  | Absent (vérifié) — aucune occurrence dans le code ; AutoEq absent aussi | — |

## Gestes

| Multi-tap continu  | Triple/quadruple tap pour continuer à seeker sans lever le doigt (README) | — |
| Boost de volume par geste  | Le glisser vertical de volume peut dépasser 100 % jusqu'au plafond de boost (30 %) | — |

## Disposition des contrôles (Player Layout)

| Zone | player | player | player |
| « More Sheet »  | — | — | Accès rapide à tous les boutons et contrôles personnalisés (README) |
- Un bouton = une seule zone paysage à la fois ; réorganisation par glisser-déposer (appui long) ; Réinitialiser par défaut ; aperçu en direct .
| Verrouillage des contrôles  | One-Tap Unlock (bouton en haut selon le côté touché), Double-Back Unlock (1er Retour = rappel, 2e rapide = déverrouille) | — |
| Verrouillage « Slide to Unlock »  | Mécanisme de glissement quand les contrôles sont verrouillés (README) | — |

## Apparence

| Éditeur de thème personnalisé  | modes Light / Dark / Amoled ; 4 couleurs de base (hex, clair et sombre) : primary, secondary, tertiary, background ; surcharges pour tous les autres rôles (OnPrimary, OnSecondary, OnTertiary, PrimaryContainer, OnPrimaryContainer, SecondaryContainer, OnSecondaryContainer, TertiaryContainer, OnTertiaryContainer, Surface, OnSurface, SurfaceVariant, OnSurfaceVariant, OnBackground, SurfaceDim, SurfaceBright, SurfaceContainerLowest/Low/Container/High/Highest, Outline, OutlineVariant, SurfaceTint, InverseSurface, InverseOnSurface, InversePrimary, Error, OnError, ErrorContainer, OnErrorContainer, PrimaryFixed, OnPrimaryFixed(Variant), SecondaryFixed, TertiaryFixed, Scrim) ; aperçu ; réinitialisation par rôle | — |
| Pilule de navigation  | Glisser la pilule du bas pour changer d'onglet (README) | — |
| Chips vidéo  | Extension (non), Durée (oui), Taille (oui), Résolution (non), fps dans résolution (non), indicateur sous-titres (non), indicateur support codec (non), barre de progression (oui), titres de grille centrés (oui) | — |
| Chips dossier  | Nombre total de vidéos (oui), durée totale (non), taille totale (oui), date (non), chemin du dossier (oui) | — |

## Bibliothèque / Navigateur / Dossiers

| Colonnes grille dossiers portrait / paysage  | entier ; 1–4 (téléphone) / 1–8 (tablette)  | 3 (4 sur tablette) / 5 |
| Colonnes grille vidéos portrait / paysage  | entier ; 1–4 / 1–8  | 2 (4 sur tablette) / 4 |
| Dispositions Jellyfin / réseau / livres audio / IPTV  | Jellyfin Grid ; réseau List ; livres audio Grid ; IPTV List | — |
| Maintenance de la bibliothèque  | Forcer une nouvelle analyse ; Effacer le cache (métadonnées + miniatures, confirmation) | — |
| Réanalyser la bibliothèque / Effacer le cache des métadonnées / Effacer l'historique de lecture  | actions | — |
| Épingler dossier / vidéo / audio | Action (menu de sélection) — l'élément reste en haut du navigateur, garde son ordre d'épingle quel que soit le tri, suit les renommages, supprimé si le fichier disparaît ; badge épingle sur la miniature | — |
| Flux Shorts | Chargement progressif au fil de la découverte (sans analyse complète de la bibliothèque) ; la vidéo ouverte explicitement est épinglée en tête | — |

## Réseau / Serveurs / Téléchargements

| Protocoles réseau intégrés | SMB, FTP, WebDAV (clients intégrés) ; SFTP (découverte LAN)  ; SMB (port 445), FTP (21), WebDAV (80), SFTP (22)  ; SMB (port 445), FTP (port 21), WebDAV (port 80)  — SFTP absent  | — |
| DLNA / UPnP  | navigation serveurs, ajout par URL de description | — |
| Actions sur une connexion  | Connecter, Parcourir, Modifier, Connexion auto, Supprimer (appui long) | — |
| Tri des fichiers réseau  | Nom (naturel), date de modification, taille ; dossiers d'abord | — |
| Miniatures réseau | Mises en cache par connexion et par taille (téléchargées une fois)  | — |
| Lecture d'URL directe  | Champ URL + bouton Coller/Lire combiné | — |
| Seerr  | Absent (vérifié) | — |
| Navidrome  | Absent (vérifié) | — |
| Syncplay  | Rejoindre une salle Syncplay pour synchroniser pause, reprise, seek et position avec d'autres spectateurs | — |
| Catalogue Stream  | Catalogue intégré + add-ons compatibles, liens directs ouverts dans le lecteur avec le moteur préféré ; enrichissement des affiches par clés de métadonnées (v2.1.5) | — |
| IPTV / radio  | Listes IPTV, playlists radio ouvertes dans le lecteur musical avec infos station/morceau et pochette ; playlist Radio dédiée | — |
| Google Cast  | Bouton Cast natif, découverte Chromecast/TV, transfert titre/état/position, cast de fichiers locaux via serveur LAN temporaire tokenisé (byte-range, CORS), cast de flux HTTP(S), retour au téléphone à la position du récepteur | — |
| Cast  | aucun réglage Cast dédié — seul le bouton CAST du lecteur ; Google Cast (Default Media Receiver, handoff position, serveur LAN temporaire avec byte-range + CORS, retour au téléphone à la position du récepteur) | — |
| Playlists M3U  | Lecture de playlists M3U locales, export/partage en M3U | — |

## Outils de recherche

| Recherche de réglages | recherche intégrée en haut de l'écran Réglages (+ recherche dans les réglages du lecteur, avec favoris en cœur)  ; recherche plein texte sur ~186 réglages répertoriés (catégories : Apparence, Lecteur, Disposition du lecteur, Gestes, Audio, Décodeur, Sous-titres, Médias & Bibliothèque, Shorts, Intégrations, Avancé, Dossiers, À propos)  ; recherche dans les réglages (avec suggestions et requêtes récentes)  |
| Recherche de fichiers | sélecteur de fichiers (TV : télécommande, grandes lignes, focus visible, Retour = dossier parent ; Search filtre le dossier courant ; Grant access / System picker)  |
| Recherche de sous-titres en ligne | Wyzie, SubtitleHub (6 sources), Hybrid (fusion) — voir §8.1 |
| Recherche média TMDB | recherche de films/séries + saisons/épisodes (sous-titres, enrichissement affiches/synopsis)  |
| Recherche de casque AutoEq  | « Headphone or measurement source », recherche, « No matching headphones », « Choose headphones » |
| Recherche de modèles IA | liste des modèles par fournisseur (OpenAI, Anthropic, Groq, OpenRouter, Together, OpenCode Zen, OpenAI-compatible custom)  ; modèle sélectionné (par fournisseur) / modèles disponibles  |
| Recherche de paroles en ligne  | LRCLIB (+ sources locales/embarquées) ; qualité d'horodatage : Word-synced, Partly word-synced, Line-synced, Plain text |
| Recherche dans la bibliothèque | recherche titres, dossiers, playlists, récents ; surlignage du dernier titre lu  ; globale (long-press sur un résultat = options)  ; routage de recherche audio→musique / vidéo→vidéo  |
| Recherche  | Globale ; recherche dans les réglages ; recherche dans la timeline (Audiobookshelf) | — |

## player.conf / input.conf + overrides

| player.conf | texte (défaut vide) ; éditeur intégré avec coloration syntaxique, brouillon auto-sauvegardé (800 ms), indicateur « modifications non enregistrées », dialogue d'abandon, aide intégrée (liste des options player) ; sauvegarde externe + cache interne  ; texte complet, éditeur intégré (Sora, coloration TextMate)  ; texte libre (éditeur intégré, ConfigEditorScreen)  | vide |
| input.conf | texte (défaut vide) ; même éditeur, aide sur les commandes ; `filesDir/input.conf` (+ externe si configuré)  ; texte complet, éditeur intégré  | vide |
| Fichier player.conf / input.conf par défaut dans le repo  | AUCUN (seuls des fichiers de coloration syntaxique TextMate existent sous `assets/textmate/`) | — |

## Scripts Lua / JS et boutons personnalisés

| Commandes personnalisées  | fichier `PLAYERRX_CUSTOM_COMMANDS.md` présent à la racine du repo | — |

## Avancé / Mises à jour / Données

| Export / import des réglages  | Export XML (`playerrx_settings_AAAAMMJJ_HHMMSS.xml`) ; Import XML (statistiques importés/ignorés/version/erreurs ; mots de passe réseau jamais restaurés ; redémarrage requis) | — |
| Exporter les réglages  | Action → fichier XML (toutes les préférences + connexions réseau ; horodatage d'export) | — |
| Importer les réglages  | Action ← fichier XML (restauration) | — |
| Effacer l'historique de lecture | confirmation, compteur d'éléments récents  | — |
| Effacer le cache  | miniatures (taille affichée), polices (taille + nombre .otf/.ttf), config player.conf+input.conf (taille affichée) | — |
| Vider le cache des miniatures / de configuration / Supprimer les polices mises en cache  | actions (confirmation pour les miniatures) | — |
| Vérifier les mises à jour maintenant  | bouton (écran À propos) | — |
| Canaux Stable/Preview distincts  | ABSENTS — seul le basculement bêta/CI existe ; canal Experimental supprimé en v3.1.1 | — |
| Vérifier les mises à jour  | action manuelle (toujours exécutée) ; intervalle de vérification auto : 1 heure minimum entre deux vérifications automatiques (les versions ignorées restent ignorées ; une mise à jour connue s'affiche quand même à la réouverture) | 1 h |
| Journal des modifications des builds preview  | Commits entre le build actuel et le plus récent, liens cliquables, note « N commits de plus » au-delà de 20 | — |
| Mise à jour intégrée  | Vérification auprès des releases GitHub (canaux stable / preview), version ignorable, vérification au démarrage ; sélection de l'APK par architecture | — |
| Informations codec  | Écran en lecture seule (codecs disponibles) | — |
| Écran À propos  | version, Hall of Fame, bibliothèques open source (nom, artefact, licence, description, lien) | — |
| Onboarding  | Flux de permissions au premier lancement ; tutoriel de démonstration optionnel | — |
| Syncplay  | aucun réglage trouvé dans le code | — |

## IA (fournisseurs et fonctions)

| Fournisseurs IA  | OpenAI, Anthropic, Groq, OpenRouter, Together, OpenCode Zen, OpenAI-compatible custom (liste des modèles par fournisseur) | — |
| Traduction IA des sous-titres  | voir §8.2 | — |
