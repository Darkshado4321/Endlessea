# AniZen — Tous les paramètres — Android

**Repo officiel :** `salmanbappi/AniZen`, branche `master`, commit `62cbfd94` — **v0.5.221** — package `app.anizen` — Licence Apache-2.0 — base Aniyomi / Anikku — 222 releases
**Sources lues :** `README.md`, releases v0.5.221 / v0.5.219 / v0.5.215, `presentation/more/settings/screen/SettingsMainScreen.kt`, `SettingsAppearanceScreen.kt`, `SettingsLibraryScreen.kt`, `SettingsScheduleScreen.kt`, `SettingsDownloadScreen.kt`, `SettingsTrackingScreen.kt`, `SettingsAiScreen.kt`, `SettingsBrowseScreen.kt`, `SettingsDataScreen.kt`, `SettingsSecurityScreen.kt`, `SettingsAdvancedScreen.kt`, `SettingsConnectionsScreen.kt`, `SettingsSearchScreen.kt`, `NavigationSettingsScreen.kt`, `player/PlayerSettingsMainScreen.kt`, `player/PlayerSettingsPlayerScreen.kt`, `player/PlayerSettingsDecoderScreen.kt`, `player/PlayerSettingsAudioScreen.kt`, `player/PlayerSettingsSubtitleScreen.kt`, `player/PlayerSettingsGesturesScreen.kt`, `player/PlayerSettingsAdvancedScreen.kt`, `player/layout/PlayerSettingsLayoutMainScreen.kt`, `player/custombutton/PlayerSettingsCustomButtonScreen.kt`, `player/editor/PlayerSettingsEditorScreen.kt`, `tachiyomi/ui/player/PlayerEnums.kt`, `tachiyomi/ui/player/VideoFilterUtils.kt`, `tachiyomi/ui/player/utils/Anime4KManager.kt`, `tachiyomi/ui/player/settings/PlayerPreferences.kt`, `DecoderPreferences.kt`, `AudioPreferences.kt`, `GesturePreferences.kt`, `SubtitlePreferences.kt`, `AdvancedPlayerPreferences.kt`, `domain/ui/model/AppTheme.kt`, `StartScreen.kt`, `TabletUiMode.kt`, `ThemeMode.kt`

## 0. Catégories de l'écran Réglages
Interface : Apparence, Bibliothèque — Fonctionnalités principales : Planning (Schedule), Téléchargements, Suivi (Tracking), IA — Connexions : Connexions, Parcourir (Browse) — Système : Données et stockage, Sécurité, Avancé — À propos
Lecteur (9 sous-écrans) : Lecteur interne, Disposition du lecteur, Gestes, Décodeur, Sous-titres, Audio, Boutons personnalisés, Éditeur, Avancé

## 1. Lecteur interne — `PlayerSettingsPlayerScreen.kt` / `PlayerPreferences.kt`

### Progression / reprise
- **Marquer comme vu à** : 100 %, 95 %, 90 %, 85 %, 80 %, 75 %, 70 % (défaut 85 %)
- **Conserver la position de lecture** : oui/non (défaut non)
- **Dossier par anime** : oui/non (défaut non)
- **Sauter les épisodes vus** : oui/non (défaut non)
- **Sauter les épisodes filtrés** : oui/non (défaut oui)
- **Lecture auto** : oui/non (défaut non)
- **Changer de flux en cas d'échec** : oui/non (défaut oui)

### Cast
- **Activer le Cast** : oui/non (défaut non)
- **Serveur Cast local** — Port : champ entier (service HTTP local, arrêt/redémarrage du service à la modification)

### Orientation
- **Orientation du lecteur** : Libre, Vidéo, Portrait, Portrait inversé, Portrait capteur, Paysage, Paysage inversé, Paysage capteur (défaut Paysage capteur)

### Contrôles
- **Autoriser les gestes dans les panneaux** : oui/non (défaut non)
- **Afficher le cercle de chargement** : oui/non (défaut oui)
- **Afficher l'indicateur de chapitre courant** : oui/non (défaut oui)
- **Mémoriser la luminosité** : oui/non (défaut non) ; **Valeur de luminosité mémorisée** : float, -1 = non définie
- **Mémoriser le volume** : oui/non (défaut non) ; **Valeur de volume mémorisée** : float, -1 = non définie
- **Mémoriser le ratio d'aspect** : oui/non (défaut non) ; **Dernier ratio d'aspect** : float, -1 = aucun ; **Dernier anime du ratio** : id, -1 = aucun
- **Ratios d'aspect personnalisés** : ensemble de chaînes (vide)
- **Aspect** : Recadrer (Crop), Adapter (Fit, défaut), Étirer (Stretch)

### Hôtes / flux (Hosters)
- **Qualité préférée** : 1080 (Haute qualité), 720p, 480p, 360p (défaut 1080)
- **Flux par défaut par anime** : oui/non (défaut oui)
- **Surligner le flux par défaut** : oui/non (défaut oui, dépend du précédent)
- **Défilement auto vers le flux par défaut** : oui/non (défaut oui, dépend du précédent)
- **Afficher les hôtes en échec** : oui/non (défaut non)
- **Afficher les hôtes vides** : oui/non (défaut non)
- **Effacer les flux par défaut enregistrés** : action, compteur d'animes enregistrés
- **Sélecteur de flux par défaut** : champ texte (vide)

### Performance
- **Profil de performance** : Automatique (défaut), Performance max, Équilibré, Économie d'énergie
- **Mode de préchargement** : Désactivé, Wi-Fi uniquement (défaut), Toujours
- **Limitation réseau intelligente** : oui/non (défaut oui)
- **Liens auto-réparants** : oui/non (défaut oui)
- **Transfert de tampon intelligent** : oui/non (défaut non)

### Affichage
- **Plein écran** : oui/non (défaut oui, Android 9+)
- **Masquer les contrôles** : oui/non (défaut non)
- **Afficher le volume en %** : oui/non (défaut oui)
- **Afficher la barre de statut système** : oui/non (défaut non)
- **Réduire les animations** : oui/non (défaut non)
- **Temps avant disparition des contrôles** : 500, 1000, 1500, 2000, 2500, 3000, 3500, 4000 (défaut), 4500, 5000 ms
- **Opacité des panneaux** : curseur 0–100 (défaut 60, affiché en %)
- **Inverser la durée affichée** : oui/non (défaut non)

### Saut d'intro / AniSkip
- **Activer le saut d'intro** : oui/non (défaut oui)
- **Saut auto AniSkip** : oui/non (défaut non, dépend du précédent)
- **Saut d'intro style Netflix** : oui/non (défaut non, dépend du précédent)
- **Temps d'attente AniSkip** : 5 (défaut), 6, 7, 8, 9, 10 s (dépend du précédent)
- **Activer AniSkip** : oui/non (défaut non, dépend du précédent)
- **Désactiver AniSkip sur les chapitres** : oui/non (défaut oui, dépend des deux précédents)

### Saut des fillers
- **Sauter les épisodes fillers** : oui/non (défaut non)

### Picture-in-Picture (PiP)
- **Activer PiP** : oui/non (défaut oui, si l'appareil le supporte)
- **Toasts d'épisode en PiP** : oui/non (défaut oui, dépend du précédent)
- **PiP à la sortie** : oui/non (défaut non, dépend du précédent)
- **PiP : remplacer par le précédent** : oui/non (défaut non, dépend du précédent)

### Lecteur externe
- **Toujours utiliser un lecteur externe** : oui/non (défaut non)
- **Lecteur externe préféré** : Aucun (défaut) + lecteurs installés détectés : Player (interne), lecteurs de la famille Player (KT, KT Preview, Remote, REX, RX, Ex), MX Player, MX Player Free, MX Player Pro, VLC, Just Player, Next Player, X Player, Web Video Caster, Amnis

### Serveur torrent
- **Port du serveur torrent** : champ entier
- **Trackers torrent** : champ multi-lignes (texte)
- **Réinitialiser les trackers torrent** : action (restaure la valeur par défaut)

### Vitesse (panneau lecteur, non-écran Réglages)
- **Vitesse de lecture** : float (défaut 1.0)
- **Vitesse appui long** : float (défaut 2.0)
- **Présélections de vitesse** : 0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0, 3.5, 4.0
- **Présélections de vitesse appui long** : 0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5, 4.0
- **Seuil haute vitesse** : 1.25x (au-dessus : interpolation désactivée, synchro vidéo = audio)

## 2. Décodeur — `PlayerSettingsDecoderScreen.kt` / `DecoderPreferences.kt`
- **Essayer le décodage matériel** : oui/non (défaut oui)
- **Utiliser gpu-next** : oui/non (défaut non)
- **Debanding** : Aucun (défaut), CPU, GPU
- **Mise à l'échelle haute qualité** : oui/non (défaut non) — `ewa_lanczossharp`
- **Mise à l'échelle adaptative des shaders (IA performance)** : oui/non (défaut non) — baisse auto de la qualité Anime4K en cas de frames perdues / retardées
- **Utiliser le format YUV420P** : oui/non (défaut oui)
- **Décodeur (sélecteur, panneau lecteur)** : Auto (auto-copy), Auto (auto), SW (no), HW (mediacodec-copy), HW+ (mediacodec)

### Interpolation de mouvement (panneau Filtres vidéo, `VideoFilterUtils.kt`)
- **Mouvement fluide** : oui/non (défaut non)
- **Mode d'interpolation** : Anime (oversample, défaut), Cinéma (mitchell), Net (catmull_rom), Basse consommation (linear)
- **Limite FPS d'interpolation** : entier (défaut 0 = aucune)
- **Réglages appliqués quand activée** : `tscale` = mode choisi, `interpolation` = yes, `video-sync` = display-resample, `interpolation-threshold` = -1, `video-sync-max-audio-change` = 0.125, `video-sync-max-video-change` = 1, `correct-pts` = yes, `gpu-dumb-mode` = no, `display-fps-override` = taux de l'écran ; décodage matériel : `mediacodec-copy` si gpu-next, sinon `mediacodec,mediacodec-copy`
- **Incompatible** : Anime4K + gpu-next (Anime4K ignoré si gpu-next activé)

## 3. Anime4K / Upscaling — `Anime4KManager.kt` / `DecoderPreferences.kt`
- **Activer Anime4K** : oui/non (défaut non)
- **Mode Anime4K** : OFF (défaut), A, B, C, A+, B+, C+
  - A : Restore CNN → Upscale CNN x2 → AutoDownscalePre x2 → Upscale CNN x2
  - B : Restore CNN Soft → Upscale CNN x2 → AutoDownscalePre x2 → Upscale CNN x2
  - C : Upscale Denoise CNN x2 → AutoDownscalePre x2 → Upscale CNN x2
  - A+ : Restore → Upscale → AutoDownscalePre → Restore → Upscale
  - B+ : Restore Soft → Upscale → AutoDownscalePre → Restore Soft → Upscale
  - C+ : Upscale Denoise → AutoDownscalePre → Restore → Upscale
  - Toujours en premier : `Anime4K_Clamp_Highlights.glsl`
- **Qualité Anime4K** : FAST (S), BALANCED (M, défaut), HIGH (L)
- **Shaders copiés** : `assets/shaders/*.glsl` → stockage interne `shaders/` ; chaîne jointe par `:`
- **Fichiers utilisés** : `Anime4K_Clamp_Highlights.glsl`, `Anime4K_Restore_CNN_{S,M,L}.glsl`, `Anime4K_Restore_CNN_Soft_{S,M,L}.glsl`, `Anime4K_Upscale_CNN_x2_{S,M,L}.glsl`, `Anime4K_Upscale_Denoise_CNN_x2_{S,M,L}.glsl`, `Anime4K_AutoDownscalePre_x2.glsl`

## 4. Filtres vidéo — panneau lecteur (`PlayerEnums.kt` : `VideoFilters`, `VideoFilterTheme`, `DebandSettings`)
- **Luminosité** : -100 à +100 (défaut 0)
- **Saturation** : -100 à +100 (défaut 0)
- **Contraste** : -100 à +100 (défaut 0)
- **Gamma** : -100 à +100 (défaut 0)
- **Teinte** : -100 à +100 (défaut 0)
- **Netteté** : -5 (flou) à +5 (net) (défaut 0)
- **Deband (filtre)** : itérations 0–16 (défaut 1) ; seuil 0–200 (défaut 48) ; portée 1–64 (défaut 16) ; grain 0–200 (défaut 32)
  - Deband CPU : `vf` = `gradfun=radius=12`, `deband` = no
  - Deband GPU : `deband` = yes + les 4 valeurs ci-dessus
- **Thèmes de filtres (presets, valeurs luminosité / contraste / saturation / gamma / teinte / netteté)** :
  - Défaut : 0 / 0 / 0 / 0 / 0 / 0
  - Anime : 0 / 5 / 20 / 0 / 0 / 1
  - Cinéma : -5 / 15 / -10 / -5 / 0 / 0
  - Chaud (Warm) : 0 / 0 / 5 / 0 / -5 / 0
  - Froid (Cold) : 0 / 0 / -5 / 0 / 5 / 0
  - Nuit (Night) : -20 / -10 / 0 / -10 / 0 / 0
  - Niveaux de gris (Grayscale) : 0 / 0 / -100 / 0 / 0 / 0
  - Vibrant : 0 / 10 / 30 / 0 / 0 / 0
  - Vintage : 0 / 10 / -30 / -10 / -5 / 0
  - Contraste élevé (HighContrast) : -10 / 30 / 0 / 0 / 0 / 0
  - Application d'un thème : réinitialise deband (itérations 0, grain 0, seuil 32, portée 16)

## 5. Audio — `PlayerSettingsAudioScreen.kt` / `AudioPreferences.kt`
- **Langues audio préférées** : champ texte, codes séparés par virgules (vide = défaut)
- **Correction de la hauteur (pitch)** : oui/non (défaut oui)
- **Canaux audio** : Auto (auto-safe), Auto-Safe (auto, défaut), Mono, Stéréo, Stéréo inversée (`af pan=[stereo|c0=c1|c1=c0]`)
- **Plafond du boost de volume** : curseur 0–200 (défaut 30, % au-delà de 100 % ; boost jusqu'à 200 %)
- **Délai audio** : entier ms (défaut 0, panneau lecteur)

## 6. Sous-titres — `PlayerSettingsSubtitleScreen.kt` / `SubtitlePreferences.kt`
- **Désactiver les sous-titres auto** : oui/non (défaut non)
- **Langues de sous-titres préférées** : champ texte, codes séparés par virgules (vide = défaut)
- **Liste blanche de sous-titres** : champ texte
- **Liste noire de sous-titres** : champ texte
- **Polices système pour les sous-titres** : oui/non (défaut non)
- **Barres noires pour les sous-titres** : oui/non (défaut non)
- **Police des sous-titres** : texte (défaut Sans Serif)
- **Taille de police** : entier (défaut 55)
- **Échelle des sous-titres** : float (défaut 1.0)
- **Taille de bordure** : entier (défaut 3)
- **Gras** : oui/non (défaut non) ; **Italique** : oui/non (défaut non)
- **Couleur du texte** : blanc (défaut) ; **Couleur de bordure** : noir (défaut) ; **Couleur de fond** : transparent (défaut)
- **Style de bordure** : Contour et ombre (OutlineAndShadow, défaut) + autres styles
- **Décalage de l'ombre** : entier (défaut 0)
- **Justification** : Auto (défaut), Gauche, Centre, Droite
- **Position des sous-titres** : entier (défaut 100)
- **Remplacement ASS** : Non (défaut), Oui (yes), Échelle (scale), Forcer (force), Dépouiller (strip)
- **Délai sous-titres** : entier ms (défaut 0) ; **Vitesse sous-titres** : float (défaut 1.0) ; **Délai sous-titres secondaires** : entier ms (défaut 0)
- **Inclure les sous-titres dans la capture d'écran** : oui/non (défaut non)
- **Sous-titres à la demande** : chargement de fichiers externes / locaux par URI dans la session active
- **Remuxage des sous-titres téléchargés** : oui/non (expérimental, v0.5.219) — remuxe les sous-titres dans un seul fichier MKV

## 7. Gestes — `PlayerSettingsGesturesScreen.kt` / `GesturePreferences.kt`
- **Gestes volume / luminosité** : oui/non (défaut oui)
- **Échanger volume et luminosité** : oui/non (défaut non)
- **Geste de zoom vidéo (pincer)** : oui/non (défaut non) — zoom jusqu'à 3x
- **Glisser horizontal pour chercher** : oui/non (défaut oui)
- **Afficher la seekbar pendant le seek** : oui/non (défaut non)
- **Longueur d'intro par défaut** : dialogue, 0–255 s (défaut 85 s)
- **Longueur de saut** : 30, 20, 10 (défaut), 5, 3 s, Désactivé (0)
- **Seek fluide** : oui/non (défaut non)
- **Afficher les ovales de double-tap** : oui/non (défaut oui)
- **Afficher l'icône de seek** : oui/non (défaut oui)
- **Afficher le temps pendant le seek** : oui/non (défaut oui)
- **Double-tap gauche** : Aucun, Chercher (défaut), Lecture/Pause, Basculer (Switch), Personnalisé
- **Double-tap centre** : Aucun, Lecture/Pause (défaut), Personnalisé
- **Double-tap droite** : Aucun, Chercher (défaut), Lecture/Pause, Basculer, Personnalisé
- **Appui long** : Aucun, Vitesse (défaut), Capture d'écran
- **Appui long en pause** : Ne rien faire (défaut), Lecture 2x, Capture d'écran
- **Glisser vitesse en appui long** : oui/non (défaut oui)
- **Touche média Précédent** : Aucun, Chercher, Lecture/Pause, Basculer (défaut)
- **Touche média Lecture** : Aucun, Lecture/Pause (défaut), Personnalisé
- **Touche média Suivant** : Aucun, Chercher, Lecture/Pause, Basculer (défaut)
- **Codes personnalisés (option Personnalisé)** : DoubleTapLeft `0x10001`, DoubleTapCenter `0x10002`, DoubleTapRight `0x10003`, MediaPrevious `0x10004`, MediaPlay `0x10005`, MediaNext `0x10006`

## 8. Disposition du lecteur — `PlayerSettingsLayoutMainScreen.kt` / `PlayerEnums.kt`
- **Boutons disponibles (17)** : BackArrow, VideoTitle, AutoPlay, Cast, SubtitleTracks, AudioTracks, QualityTracks, MoreOptions, PlaybackSpeed, CurrentChapter, LockControls, ScreenRotation, PictureInPicture, AspectRatio, VideoZoom, SkipIntro, CustomButton
- **Zones** : Haut droite paysage, Bas gauche paysage, Bas droite paysage, Portrait bas
- **Haut gauche (fixe)** : BackArrow, VideoTitle
- **Haut droite (défaut)** : AutoPlay, Cast, SubtitleTracks, AudioTracks, QualityTracks, MoreOptions
- **Bas gauche (défaut)** : LockControls, ScreenRotation, PlaybackSpeed, CurrentChapter
- **Bas droite (défaut)** : SkipIntro, CustomButton, PictureInPicture, VideoZoom, AspectRatio
- **Portrait bas (défaut)** : ScreenRotation, AudioTracks, SubtitleTracks, CurrentChapter, PlaybackSpeed, VideoZoom, SkipIntro, AspectRatio, PictureInPicture, LockControls, MoreOptions
- **Panneaux (feuilles)** : Vitesse de lecture, Pistes de sous-titres, Pistes audio, Pistes de qualité, Chapitres, Zoom vidéo, Ratios d'aspect, Plus, Capture d'écran
- **Panneaux de réglages** : Réglages sous-titres, Délai sous-titres, Délai audio, Filtres vidéo

## 9. Boutons personnalisés — `PlayerSettingsCustomButtonScreen.kt`
- **Créer / modifier / supprimer / monter / descendre / bouton principal** : oui
- **Champs par bouton** : nom (unique), contenu (script au tap), contenu appui long, contenu au démarrage
- **FAQ** : lien vers le guide des boutons personnalisés

## 10. Éditeur — `PlayerSettingsEditorScreen.kt`
- **Types de fichiers** : éditeur de code intégré, création / renommage / suppression de fichiers, coloration syntaxique
- **Fichiers éditables** : fichiers de configuration du lecteur et scripts (voir §11)

## 11. Lecteur — Avancé — `PlayerSettingsAdvancedScreen.kt` / `AdvancedPlayerPreferences.kt`
- **Activer les scripts** : oui/non (défaut non) — demande l'accès à tous les fichiers (Android 11+)
- **player.conf** : éditeur intégré, texte (vide par défaut)
- **input.conf** : éditeur intégré, texte (vide par défaut)
- **Page de statistiques du lecteur** : entier (défaut 0 = désactivée)

## 12. Apparence — `SettingsAppearanceScreen.kt`
- **Mode de thème** : Clair, Sombre, Système
- **Thème de l'app (22 palettes)** : Défaut, Monet (Material You), Personnalisé, Cloudflare, CottonCandy, Doom, Green Apple, Lavender, Matrix, Midnight Dusk, Mocha, Sapphire, Nord, Strawberry Daiquiri, Tako, TealTurquoise, Tidal Wave, YinYang, Yotsuba, Golden, Monochrome (+ Dark Blue, Hot Pink, Blue — dépréciés)
- **Couleur personnalisée** : écran de sélection (si thème = Personnalisé)
- **Noir pur AMOLED** : oui/non (désactivé en mode Clair)
- **Langue de l'app** : écran dédié (sélecteur de langue)
- **Mode UI tablette** : Automatique, Toujours, Paysage, Jamais
- **Écran de démarrage** : Bibliothèque, Flux (Feed), Mises à jour, Historique, Parcourir
- **Réglages de la navigation du bas** : écran dédié (voir §13)
- **Format de date** : Défaut (vide), MM/dd/yy, dd/MM/yy, yyyy-MM-dd, dd MMM yyyy, MMM dd, yyyy
- **Heure relative** : oui/non
- **Thème dynamique anime** : oui/non — couleurs de l'app adaptées à la couverture de l'anime courant
- **Thème dynamique lecteur** : oui/non — couleurs du lecteur adaptées à la couverture (dépend du précédent)
- **Couverture panorama** : oui/non
- **Style de conteneur** : multi-sélection : Bibliothèque, Mises à jour, Historique, Réglages, Parcourir (Sources/Extensions)
- **Précharger la couleur de couverture de la bibliothèque** : oui/non (Avancé)
- **Effet verre (Haze)** : oui/non — flou verre sur les barres de navigation haut et bas

## 13. Navigation du bas — `NavigationSettingsScreen.kt`
- **Onglets visibles / masqués** : réordonnables par glisser-déposer, max d'onglets, onglets requis non masquables
- **Style des libellés** : liste (valeurs de `NavLabelVisibility`)
- **Toujours afficher la barre de navigation** : oui/non (désactive le masquage au défilement)
- **Masquer les onglets cachés de Plus** : oui/non
- **Afficher le flux dans Parcourir** : oui/non
- **Navigation adaptative (bêta)** : oui/non ; **Suggestions hors ligne** : oui/non ; **Suggestions tard le soir** : oui/non ; **Heure de début** : 0–23 h ; **Heure de fin** : 0–23 h
- **Journaux d'usage locaux** : oui/non (données locales uniquement)
- **Presets** : Défaut, Minimal, Power ; **Réinitialiser la disposition** ; **Copier la chaîne de disposition** ; **Importer une chaîne de disposition** (format `v1|library,updates...`) ; **Galerie de navigation**

## 14. Bibliothèque — `SettingsLibraryScreen.kt`
- **Modifier les catégories d'anime** : écran dédié, compteur de catégories
- **Catégorie par défaut** : Défaut + chaque catégorie (liste)
- **Réglages d'affichage par catégorie** : oui/non (désactiver = réinitialise les drapeaux de catégorie)
- **Afficher les catégories masquées** : oui/non
- **Intervalle de mise à jour de la bibliothèque** : Jamais (0), 12 h, 24 h, 48 h, 72 h, Hebdomadaire (168 h)
- **Restrictions de mise à jour de l'appareil** : multi-sélection : Wi-Fi uniquement, Réseau non mesuré, En charge (si intervalle > 0)
- **Catégories à mettre à jour** : tri-état inclus / exclu par catégorie
- **Mode de mise à jour groupée** : Global, Tout sauf non groupé, Tout
- **Actualiser les métadonnées à la mise à jour** : oui/non
- **Mise à jour intelligente** : multi-sélection : Avec épisodes non vus, Seulement commencés, Seulement non terminés, Seulement dans la période de diffusion
- **Badge de compteur de mises à jour** : oui/non
- **Bannière de progression de mise à jour** : oui/non
- **Afficher les catégories vides dans la recherche** : oui/non
- **Synchroniser à l'ajout** : oui/non
- **Afficher le résumé d'épisode** : oui/non
- **Afficher la miniature d'épisode** : oui/non
- **Sauter les épisodes en double** : oui/non
- **Masquer les épisodes manquants** : oui/non
- **Regroupement par saison** : Désactivé, En-têtes, Onglets
- **Balayage d'épisode — début** : Désactivé, Basculer signet, Basculer marqueur filler, Basculer vu, Télécharger
- **Balayage d'épisode — fin** : Désactivé, Basculer signet, Basculer marqueur filler, Basculer vu, Télécharger

## 15. Planning (Schedule) — `SettingsScheduleScreen.kt`
- **Actualisation auto du planning** : oui/non
- **Fréquence d'actualisation** : Tous les 1, 2, 3, 4, 5, 6, 7 jours (défaut 7 jours, dépend du précédent)
- **Sources favorites** : multi-sélection (sources installées)
- **Dans la bibliothèque uniquement** : oui/non
- **Synchronisation auto de l'heure de mise en ligne des sources** : oui/non
- **Intervalle de rafraîchissement du délai** : Toutes les 30 min, 1 h, 2 h, 6 h, 12 h, Personnalisé, Jamais (manuel)
- **Délai personnalisé (minutes)** : champ entier, -1440 à +1440 (si intervalle = Personnalisé)
- **Langue de titre préférée** : Préférée par l'utilisateur (défaut AniList), Anglais, Romaji, Native
- **Afficher les animes 18+** : oui/non
- **Accorder la permission d'alarme exacte** : action (Android 13+)

## 16. Téléchargements — `SettingsDownloadScreen.kt`
- **Télécharger uniquement en Wi-Fi** : oui/non
- **Limite de vitesse de téléchargement (expérimental)** : 0 = désactivé, sinon KiB/s, pas de 100
- **Emplacements de téléchargement (slots)** : 1 à 5
- **Téléchargements simultanés (interne)** : 1 à 100 épisodes à la fois
- **Threads de téléchargement** : 1 à 64 connexions par fichier (sources compatibles)
- **Remuxer les sous-titres en fichier annexe** : oui/non (expérimental)
- **Supprimer après marqué comme vu** : oui/non
- **Supprimer après lecture** : Désactivé (-1), Dernier épisode lu (0), Avant-dernier (1), 3e en partant de la fin (2), 4e (3), 5e (4)
- **Supprimer les épisodes en signet** : oui/non
- **Exclure des catégories de la suppression** : multi-sélection par catégorie
- **Télécharger les nouveaux épisodes** : oui/non
- **Télécharger uniquement les nouveaux épisodes non vus** : oui/non (dépend du précédent)
- **Catégories de téléchargement auto** : tri-état inclus / exclu par catégorie (dépend du précédent)
- **Téléchargement en avance (pendant la lecture)** : Désactivé (0), 2, 3, 5, 10 prochains épisodes non vus
- **Utiliser un téléchargeur externe** : oui/non
- **Sélection du téléchargeur externe** : Aucun (défaut) + installés détectés : 1DM, 1DM+, ADM Lite, ADM

## 17. Suivi (Tracking) — `SettingsTrackingScreen.kt`
- **Mise à jour auto du suivi** : oui/non
- **Synchronisation auto depuis les trackers** : oui/non
- **Suivre à l'ajout à la bibliothèque** : oui/non
- **Ajout auto du suivi à l'ajout** : oui/non
- **Suivi auto pendant la lecture** : oui/non
- **Afficher l'heure de diffusion du prochain épisode** : oui/non
- **Mise à jour auto du suivi à la marque comme vu** : valeurs de `AutoTrackState` (liste)
- **Services** : MyAnimeList (connexion navigateur + import), AniList (connexion navigateur + import), Kitsu (email + mot de passe), Shikimori (connexion navigateur), Simkl (connexion navigateur + import), Trakt (connexion navigateur + import), TMDB (clé API + validation), Bangumi (connexion navigateur)
- **Services améliorés** : liste des trackers améliorés installés + info (sources acceptées / manquantes)
- **Suivi local (v0.5.221)** : système de suivi local + dialogue statut / score

## 18. IA — `SettingsAiScreen.kt`
- **Activer les fonctions IA** : oui/non
- **Fournisseur de modèle IA** : Google Gemini, DeepSeek V4 (officiel), OpenCode Zen, LiteRouter, TokenReply, OpenAI (ChatGPT), Anthropic (Claude), OpenRouter, Together AI, Groq
- **Clé API du fournisseur actif** : champ texte (Gemini : plusieurs clés séparées par virgules, rotation)
- **Modèles accessibles** : liste dynamique récupérée selon la clé API
- **Modèle personnalisé (override)** : champ texte (sauf Gemini)
- **Assistant de diagnostic — Activer l'assistant** : oui/non
- **Assistant — Ingérer les journaux d'erreurs** : oui/non
- **Assistant — Ingérer le contexte de la bibliothèque** : oui/non
- **Assistant — Intelligence communautaire des extensions (EverythingMoe)** : oui/non
- **Assistant — Prompt système personnalisé** : champ multi-lignes (vide = défaut)
- **Analyses avancées — Résumé des données** : oui/non

## 19. Parcourir / Sources / Extensions — `SettingsBrowseScreen.kt`
- **Masquer dans les éléments de la bibliothèque anime** : oui/non
- **Masquer les derniers** : oui/non
- **Recherche auto** : oui/non
- **Magasins d'extensions** : écran dédié, compteur de dépôts (support protobuf + index v2, v0.5.219)
- **Contenu NSFW — niveau d'avertissement** : Sûr, Sûr et Mixte, Tout (authentification requise au changement)
- **Animes liés — Afficher la source** : oui/non
- **Animes liés — Déplier** : oui/non
- **Animes liés — Intelligent** : oui/non
- **Animes liés — Dans le menu débordement** : oui/non
- **Animes liés — Afficher l'accueil** : oui/non
- **Notes MIXED (v0.5.221)** : option de note MIXED dans les sources ; relations officielles pour le filtrage de franchise et l'ordre de visionnage

## 20. Données et stockage — `SettingsDataScreen.kt`
- **Emplacement de stockage** : sélecteur SAF (arborescence de documents)
- **Sauvegarde — Créer** : action ; **Restaurer** : action (sélecteur de fichier)
- **Intervalle de sauvegarde auto** : Désactivé (0), 6 h, 12 h, 24 h, 48 h, Hebdomadaire (168 h)
- **Nombre de sauvegardes** : 1, 2, 3, 4, 5 (si intervalle > 0)
- **Afficher la bannière de progression de restauration** : oui/non
- **Utilisation du stockage** : écran d'infos de stockage
- **Afficher la taille des épisodes téléchargés** : oui/non
- **Stockage** : écran de stockage
- **Effacer le cache des chapitres** : action, taille affichée
- **Effacer auto le cache des chapitres** : oui/non
- **Service de synchronisation** : Aucun, SyncYomi, Google Drive
- **SyncYomi — Hôte** : champ texte ; **Clé API** : champ texte
- **Google Drive — Connexion / Compte** : connexion, déconnexion ; **Purger les données de synchro** : action
- **Synchroniser maintenant** : action ; **Options de synchronisation** : écran dédié
- **Intervalle de synchronisation auto** : Désactivé (0), 30 min, 1 h, 3 h, 6 h, 12 h, 24 h, 48 h, Hebdomadaire (10080 min)

## 21. Sécurité — `SettingsSecurityScreen.kt`
- **Verrouiller avec la biométrie** : oui/non (si authentification supportée)
- **Verrouiller quand inactif** : Toujours (0), 1, 2, 5, 10 min, Jamais (-1) (dépend du précédent)
- **Masquer le contenu des notifications** : oui/non
- **Écran sécurisé** : liste des modes (`SecureScreenMode`)

## 22. Avancé — `SettingsAdvancedScreen.kt`
- **Exporter les journaux de crash** : action
- **Journalisation détaillée** : oui/non (redémarrage requis)
- **Infos de débogage** : écran dédié (infos appareil, workers, schéma de sauvegarde)
- **Guide d'onboarding** : écran dédié
- **Gérer les notifications** : action (réglages système)
- **Mise à jour auto de l'app** : multi-sélection : Wi-Fi uniquement, Réseau non mesuré, En charge, Désactiver le téléchargement auto
- **Téléchargement des mises à jour dans l'app (v0.5.221)** : oui/non — téléchargement dans l'écran, descriptions auto-dépliantes
- **Activité en arrière-plan — Désactiver l'optimisation de la batterie** : action ; **Don't kill my app** : lien
- **Données — Invalider le cache de téléchargement** : action ; **Effacer la base de données anime** : écran dédié
- **Réseau — Effacer les cookies** : action ; **Effacer les données WebView** : action (cache, formulaires, historique, SSL, stockage)
- **DNS over HTTPS** : Désactivé (-1), Cloudflare, Google, AdGuard, Quad9, AliDNS, DNSPod, 360, Quad 101, Mullvad, Control D, Njalla, Shecan, LibreDNS (redémarrage requis)
- **User-Agent par défaut** : champ texte ; **Réinitialiser le User-Agent** : action (redémarrage requis)
- **Masquer les en-têtes sensibles dans les journaux HTTP détaillés** : oui/non (redémarrage requis)
- **Bibliothèque — Actualiser les couvertures de la bibliothèque** : action
- **Réinitialiser les drapeaux de lecteur par série** : action
- **Mettre à jour les titres des animes de la bibliothèque** : oui/non
- **Extensions — Installateur d'extensions** : Système, Shizuku, Privé (Privé exclu en release) ; **Révoquer la confiance des extensions** : action
- **Outils de développement — Chiffrer la base de données** : oui/non (confirmation)
- **Performance — Lancer le benchmark de performance (30 s)** : action, rapport copiable (frames + mémoire)

## 23. Connexions / Discord — `SettingsConnectionsScreen.kt`
- **Discord** : connexion (identifiant + mot de passe), déconnexion, écran de réglages Discord dédié
- **Services spéciaux** : liste des services de connexion

## 24. Outils de recherche
- **Recherche dans les réglages (app)** : champ de recherche, résultats top 10, fil d'Ariane (catégorie > réglage), surbrillance, écrans indexés : Apparence, Bibliothèque, Planning, Téléchargements, Suivi, Connexions, Parcourir, Données, Sécurité, Avancé
- **Recherche dans les réglages du lecteur** : même recherche, écrans indexés : Lecteur interne, Gestes, Décodeur, Sous-titres, Audio, Avancé
- **Recherche de sources** : recherche auto (oui/non, §19), recherche par mot-clé dans Parcourir, recherche dans les flux sauvegardés, recherche dans la bibliothèque, recherche dans l'historique, recherche dans les mises à jour
- **Recherche de modèles IA** : liste dynamique par fournisseur (§18)
- **Recherche dans le planning** : recherche d'anime dans les sources depuis le planning
- **Filtres de recherche (sources)** : filtres par source, recherche sauvegardée en flux, tri des résultats

## 25. Divers / écrans liés
- **À propos** : version de l'app, licences open source, nouveautés, journal des modifications
- **Statistiques** : heatmaps hebdomadaires, affinité par genre, répartition par statut, activité 30 jours, heures de visionnage préférées, titres les plus vus, débit, latence, topologie, santé des extensions, rapport d'extensions (export presse-papiers)
- **Stockage (écran)** : utilisation par catégorie, gestion des fichiers
- **Mises à jour** : onglet Mises à jour, badge de compteur, mise à jour auto de la bibliothèque (§14)
- **Historique** : onglet Historique, recherche dans l'historique
- **Flux (Feed)** : flux unifié multi-sources, recherches sauvegardées en lignes de flux, sections par catégorie (glisser-déposer), ordre des lignes

## Limites de ce relevé
- Les libellés français ci-dessus sont des traductions des clés de chaînes (`strings.xml` / noms d'enum) ; les clés exactes (`pref_*`, noms de fichiers) sont citées dans les en-têtes de section.
- Valeurs non relevées dans les fichiers lus : valeurs exactes de `SecureScreenMode`, de `NavLabelVisibility`, d'`AutoTrackState`, des modes de l'écran Discord, des types de l'éditeur de code — je ne les ai pas inventées.
- Le lecteur de l'app est basé sur le moteur interne ; les réglages de décodage / shaders ci-dessus sont ceux du code lu (`DecoderPreferences.kt`, `VideoFilterUtils.kt`, `Anime4KManager.kt`).
