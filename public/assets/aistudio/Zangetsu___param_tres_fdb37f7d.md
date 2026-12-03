# Zangetsu — TOUS les paramètres / réglages (Android)

**Repo officiel :** `Spyou/Zangetsu`, branche `main`, GPL-3.0, créé 2026-06-02, auteur Krishna Vishwakarma. App Flutter/Dart — anime, films, séries, manga, light novels — Android, Android TV, iOS (bêta).
**Version fouillée :** 2.3.7+23703 (`pubspec.yaml`), commit `d5348f00fa9ec0048be7e6ada79310f08afc79f7` du 2026-12-02, 2 790 commits, 601 étoiles, 79 forks, 672 fichiers Dart dans `lib/`. Dernière release : v2.3.7 (2026-11-30). API GitHub anonyme en rate limit le 2026-12-02 — fouille faite sur le clone git.
**Fichier central :** `lib/core/playback/playback_prefs.dart` (boîte Hive `playback_prefs`, 1 294 lignes).

## 1. Lecture — qualité et audio

- Qualité par défaut : `auto` — choix : auto, highest, 1080p, 720p, 480p
- Catégorie audio par défaut : `sub` — choix : sub, dub
- Vitesse par défaut : 1.0 — choix : 0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0 (même liste dans la feuille de vitesse du lecteur)
- Lecture automatique de l'épisode suivant : vrai
- Bande-annonce automatique : vrai
- Bande-annonce HD : faux
- Reprise automatique : vrai
- Demander avant de sauter (épisode) : faux
- Ajout automatique à Ma Liste : vrai
- Suivi automatique (trackers) : vrai
- Choisir le lien avant de lire : faux
- Ambiance du lecteur portrait : vrai

## 2. Lecture — seek, orientation, écran

- Durée de seek : 10 s
- Double-tap seek : 5 / 10 / 15 / 30 s (même clé que le seek)
- Seek TV : 10 s
- Boutons de seek TV : vrai (TV seulement)
- Garder l'écran allumé : vrai
- Orientation du lecteur : `landscape` — choix : landscape, portrait, system
- Vidéo portrait bord à bord : faux
- Confirmation de fermeture : `double_back` — choix : double_back, confirm, direct
- Style de téléchargement par lot : `classic` — choix : classic, minimal
- Mise à jour automatique des extensions : faux

## 3. Lecteur — décodeur et rendu

- Décodeur vidéo : `copy` (défaut) — choix : copy = Hardware+ (recommandé), direct = Hardware (plus rapide), sw = logiciel, auto
  - Mapping matériel : copy → mediacodec-copy, direct → mediacodec, sw → aucun, auto → auto-safe ; anciens `hw`/`hw+` migrés vers copy
  - Reprise avec décodeur logiciel en cas d'échec : oui (v2.3.7)
- Sortie vidéo : `auto` — choix : auto, gpu, gpu-next, mediacodec_embed
- Lecteur Android natif par défaut (v2.3.7), bascule possible vers le lecteur basé sur le moteur player
- Lecteur TV natif : vrai
- Mode décodeur TV : `hardwareOnly` (0), `hardwareFirst` (1), `softwareFirst` (2) — défaut effectif hardwareFirst (ancien réglage logiciel = vrai comme repli)
- Repli automatique vers l'autre lecteur : faux
- Lecteur externe : paquet externe vide par défaut (lecteur intégré utilisé) ; identifiant du lecteur Android intégré : `zangetsu.android.player`

## 4. Lecteur — upscaling Anime4K

- Style Anime4K : `off` (défaut) — choix : off, a = Sharpen, b = De-blur, c = Denoise
- Niveau GPU : `mid` — choix : mid, high
- Fichiers téléchargés à la demande (~0,8 Mo, dossier `shaders/anime4k`, 11 fichiers)
- Chaînes Mid : Clamp_Highlights → Restore_CNN_M / Restore_CNN_Soft_M / Upscale_Denoise_CNN_x2_M → Upscale_CNN_x2_M
- Chaînes High (VL) : mêmes + AutoDownscalePre_x2, AutoDownscalePre_x4, Upscale_CNN_x2_M
- Scalers associés : sans amélioration scale/cscale `lanczos`, dscale `hermite` ; haute qualité scale/cscale `spline36`, dscale `mitchell` ; sinon `bilinear`
- Rendu gpu-next quand l'amélioration est active

## 5. Lecteur — couleur vidéo et profils

- Luminosité / Contraste / Saturation / Gamma / Teinte : chacun −100..100, défaut 0
- Profils (`lib/features/player/color_profiles.dart`, ordre luminosité, contraste, saturation, gamma, teinte) :
  - Natural : 0, 0, 0, 0, 0
  - Cinema : 2, 12, 8, 5, 0
  - Cinema Dark : −12, 18, 6, 12, −1
  - Anime : 10, 22, 30, −3, 3
  - Anime Vibrant : 14, 28, 42, −6, 4
  - Anime Soft : 8, 16, 25, −1, 2
  - Vivid : 8, 25, 35, 2, 1
  - Warm : 3, 10, 15, 2, 6
  - Cool : 1, 8, 12, 1, −6
  - Grayscale : 2, 20, −100, 8

## 6. Lecteur — audio

- Boost de volume : 100 — bornes 0–200 (100 = aucun boost ; 100–200 réglable dans le lecteur)
- Normalisation audio : faux (filtre dynaudnorm quand actif, bascule dans le lecteur)

## 7. Lecteur — tampon et cache (page « Buffer and cache », Réglages > Lecture, v2.3.7)

- Preset taille de tampon : `default` — choix : low, default, high
  - Taille max : low 32 Mio, default 128 Mio, high/max 512 Mio
  - Tampon arrière : low 16 Mio, default 48 Mio, high 128 Mio
- Preset longueur de tampon : `default` — choix : low, default, high, max
  - Longueurs : low 15 s, default 60 s, high 120 s, max 300 s
- Tampon personnalisé : faux — si actif : min 50 s (5–1200), max 60 s (5–1200), début 3 s (1–30), après blocage 5 s (1–60), arrière 30 s (0–120), mémoire 128 Mo (32–2000 ; max 512 côté player)
- Cache natif téléphone : faux — 128 Mo, bornes 32–2000
- Cache disque téléphone : faux — 2 Go, bornes 1–20

## 8. Lecteur — affichage, overlay, cartes

- Style hero : `cinematic` — choix : cinematic, parallax
- Overlay d'infos lecteur : 15 champs possibles — resolution, source, provider, quality, vcodec, acodec, fps, vbitrate, buffer, dropped, decoder, speed, atrack, strack, af — vide par défaut = overlay désactivé
- Toujours afficher la qualité : faux
- Badges de qualité : vrai
- Cartes d'affiches : mise en page portrait / wide (défaut portrait) ; taille portrait/paysage small / standard / large (défaut standard) ; placement du titre adaptive / inside / below ; style du titre text / artwork
- Badges d'affiche : qualité, audio, score (héritent des badges, défaut vrai), genre = faux, adulte = faux, progression = faux, derrière = vrai
- Affiche personnalisée : URL d'affiche personnalisée (champ texte, enregistrer / effacer / réinitialiser), utiliser l'affiche personnalisée, masquer les libellés, surfaces : Accueil, Continuer, Collections, Bibliothèque, Recherche, Détails

## 9. Lecteur — sauts et segments

- Bouton sauter l'intro : vrai
- Guide parental (avertissements de contenu) : vrai
- Saut automatique opening / ending / récap : faux
- MegaSkip : vrai — durée 85 s, bornes 5–180 s
- Saut automatique des fillers : faux

## 10. Lecteur — gestes et contrôles

- Contrôles par gestes : vrai — vertical : luminosité à gauche, volume à droite
- Glisser pour seek (horizontal) : vrai
- Maintien pour vitesse 2× : vrai
- Verrouillage des contrôles, zoom (cycle de format), carte « Up next » avec compte à rebours
- Format vidéo (bouton Fit, cycle) : Fit (contain) → Fill (cover) → Stretch (fill)
- Minuteur de sommeil : 5, 15, 30, 45, 60 min
- Mini-lecteur intégré : vrai
- PiP automatique : vrai ; PiP natif (v2.3.7) ; mini-lecteur déplaçable (v2.3.7)
- Contrôles du lecteur (`lib/features/player/player_controls_config.dart`) — 16 contrôles : speed, tracks, quality, sources, more (épinglé, non masquable), episodes, fit, rotate, cast, info, decoder, enhance, colour, snapshot, sleep, pip
  - Emplacements : top / left / right / hidden ; max 5 en haut
  - Défauts : haut = cast, info ; gauche = speed, tracks, quality, sources, more ; droite = episodes, rotate, fit ; le reste masqué
  - Barre supérieure fixe : retour, verrouillage, réglages
- Feuilles du lecteur : vitesse, pistes audio/sous-titres, qualité des liens, sources, épisodes, décodeur, amélioration (Anime4K), couleur, capture d'écran (snapshot), sommeil, PiP, Cast

## 11. Sous-titres — style

- Sous-titres stylisés (libass) : faux
- Échelle : 1.0 — curseur 0.25–5.0 (95 divisions, affiché en %)
- Délai : 0 s — bornes −60..60 s ; décalage en ms dans le lecteur (SRT, WebVTT, ASS/SSA)
- Couleur : `white` (white, yellow, puis hex)
- Couleur hex : `#FFFFFFFF`
- Fond : faux (ancien réglage) ; opacité du fond 0.0 (0–1)
- Police : `` (vide = défaut) ; polices intégrées : Inter, Poppins, Roboto, Open Sans, Lato, Montserrat, Nunito, Rubik, Noto Sans, Source Sans 3 ; polices personnalisées (famille → fichier dans `sub_fonts/`)
- Couleur du contour : `#000000FF` ; épaisseur du contour 2.0 (0–8)
- Type de contour : `soft` — choix : none, soft, outline, bold, shadow, glow (équivalents libass : bordure / flou / ombre)
- Opacité du texte : 1.0 (0.1–1.0)
- Position : 95 (0–100 ; 0 = haut, 100 = bas ; ≥ 50 = bas)
- Réinitialisation du style aux valeurs par défaut (bouton dans la feuille)
- Contours réels des sous-titres (v2.3.7)

## 12. Sous-titres — recherche et traduction

- Clé API OpenSubtitles : `` (vide) — création gratuite sur opensubtitles.com/consumers
- Langue préférée : `` (vide = Auto), `off` = désactivés, ou code ISO-639-1
- Téléchargement automatique des sous-titres : vrai
- Traduction automatique : faux ; langue cible de traduction : `` (vide)
- Langues de sous-titres (`kSubtitleLanguages`, ~25) : en, es, ar, hi, fr, de, pt, it, ru, ja, ko, zh, tr, id, nl, pl, vi, th, ta, te, bn, ml, ur, fa, el
- Recherche de sous-titres en ligne (OpenSubtitles, v2.3.7), chargement depuis un fichier, traduction dans le lecteur

## 13. Téléchargement

- Emplacement SAF (URI, vide = Téléchargements/Zangetsu par défaut) ; libellé d'emplacement
- Garder les téléchargements privés : faux
- Téléchargements parallèles : 3 (bornes 1–10)
- Connexions par téléchargement HLS : 4 (bornes 1–8)
- Style de téléchargement par lot : classic / minimal
- Statuts : downloading, paused, finalizing, queued, resolving, failed, unsupported, canceled
- Onglets : Épisodes, Romans, Manga ; recherche dans les téléchargements ; tout arrêter ; effacer les échecs ; supprimer tout
- Torrents : utiliser les données mobiles pour les torrents = faux (Wi-Fi seulement par défaut, `lib/core/torrent/torrent_prefs.dart`)

## 14. Apparence et thème

- Accents : Coral (défaut), Blue, Violet, Emerald, Amber, Rose, Cyan, Crimson + couleur personnalisée (roue chromatique, sans alpha)
- Material You : faux (Android 12+ seulement)
- Fond noir pur AMOLED : faux
- Couleur de fond : teinte / saturation / luminosité (luminosité max 0.42)
- Couleur adaptative (teinte d'après l'affiche) : oui
- Logo de titre : vrai
- Police de l'app : System, Nunito, Inter, Noto Sans (intégrées), Rubik, Open Sans, Source Sans 3, Montserrat, Roboto (téléchargées au premier usage)
- Animer les listes : vrai ; style d'animation : rise / fade / zoom
- Inverser la liste d'épisodes : faux par défaut (`DetailPrefs`)
- Icône d'app (Android seulement) : plusieurs icônes au choix, confirmation avant changement
- Splash : Bankai, Wordmark
- Bannière d'accueil : Edge (pleine largeur), Card (carte encadrée), Panels (planche manga)

## 15. Accueil, navigation, bibliothèque

- Lignes d'accueil : par mode anime / manga / roman / films-TV — afficher / masquer, réordonner, réinitialiser
- Onglets du dock : Home, My List, Downloads, History, Sources, Search, Profile — défaut : Home, My List, Sources, Profile (Profile épinglé, non masquable) ; onglet de démarrage configurable
- Langue des titres : `english` (défaut) — choix : romaji, english, native
- Langue de l'app : système + 12 langues (fichiers `.arb` : ar, de, en, es, fr, id, it, ja, pt, tr, zh, zh_TW)
- Région de streaming : 20 codes — IN, US, GB, CA, AU, DE, FR, ES, IT, BR, MX, JP, KR, SG, AE, ZA, NL, SE, PL, ID — défaut : région de l'appareil, sinon US
- Historique : mode incognito (pause le suivi de l'historique et la présence Discord)

## 16. Recherche

- Mise en page : `vertical` (défaut = grille) — choix : vertical, horizontal
- Source actuelle seulement : vrai
- Style de recherche TV : `new` — choix : new, classic
- Filtres mémorisés : type de contenu, audio, statut, tri, genre ; décennie conservée mais inutilisée
- Filtre contenu : all, anime, movies & series
- Filtre audio : any, subbed, dubbed
- Filtre statut : any, ongoing, completed
- Tri : best match, newest, title A–Z, title Z–A
- Portées de recherche : library (AniList/TMDB), sources
- Filtres de métadonnées (browse) : type, genre, statut, tri popularity / score / trending / newest / title

## 17. Sources et extensions

- CloudStream : dépôts par code court ou lien
- Stremio : addons — ajouter / gérer / activer / réordonner, catalogues, filtres type / catalogue / genre
- Mangayomi : dépôts, filtres de langue, sources adultes, mises à jour
- Aniyomi / Mihon : extensions (Mihon : Android 8.0+)
- Santé des sources, priorité des sources (ordre), région de streaming
- Mise à jour automatique des extensions : faux
- Fournisseurs de streaming, services connectés

## 18. Lecteur manga / roman (`lib/core/reading/reader_prefs.dart`, boîte `reader_prefs`)

- Voix roman : `` ; prononciations roman
- Taille de police : 16.0 ; hauteur de ligne : 1.6 ; thème : `dark` — dark, black, sepia ; marge : 20.0
- Direction : `ltr` — ltr, rtl, vertical ; fond : `black` — black, dark
- Numéro de page : vrai ; garder l'écran allumé : vrai ; plein écran : vrai
- Touches volume pour tourner les pages : faux ; inverser les touches volume : faux
- Défilement au-delà du chapitre : vrai ; espacement lettres : 0.0 ; espacement mots : 0.0
- Webtoon automatique : vrai ; opacité fond roman : 1.0
- Défilement automatique : vitesse 3.0 (échelle 1–10), bouton vrai, position 0.88 / 0.74
- Préchargement : 6 pages (bornes 1–8)
- Mode de lecture : `ltr` — ltr, rtl, vertical_paged, webtoon
- Ajustement : `contain` — contain, width, height, original, smart
- Fond manga : `black` — black, white, gray, system
- Double page paysage : faux ; recadrer les bords : faux ; écart pages webtoon : 0.0
- Filtre couleur : `none` — none, grayscale, invert, sepia ; filtre personnalisé : faux, couleur 0xFFFFBA55, mode de fusion `multiply` — default, multiply, screen, overlay, dodge, lighten
- Traduction manga : langue source `ja`, cible `en`, moteur `online`, fournisseur en ligne `google`, taille de police 14.0 (bornes 8–32), texte blanc, fond noir, opacité fond 1.0
- Luminosité : −1.0 (système, bornes −1..1) ; orientation : `system` — system, portrait, landscape
- Police roman : `inter` — inter, serif, system ; texte justifié : faux ; espacement paragraphes : 8.0 ; roman paginé : faux ; direction du texte : `auto` — auto, ltr, rtl
- Zones de tap par mode de lecture (écran dédié)

## 19. Confidentialité, comptes, suivi

- Mode incognito : pause l'historique et la présence Discord
- Sources NSFW : vrai ; métadonnées adultes : faux ; sources Aniyomi NSFW affichées : vrai
- Trackers : AniList, Simkl — connexion / déconnexion, synchronisation automatique (mise à jour du tracker pendant le visionnage)
- Discord Rich Presence : statut online, idle, dnd (Do Not Disturb), invisible ; connexion / déconnexion
- Notifications : abonnements par titre (alertes nouvel épisode / nouveau chapitre), sauvegarde des notifications
- Profils : PIN 4 ou 6 chiffres, biométrie, avatar, couleurs par profil
- Sauvegarde / restauration : cloud (une ligne par compte, table `backups`), fichier JSON `zangetsu-backup-AAAA-MM-JJ-HHMM.json` ; sauvegarde bibliothèque, réglages, sources, notifications
- Stockage : vider le cache d'images, vider le cache des fournisseurs (fichiers JS mis en cache)
- Réglages : Compte, Profils, Télécommande TV, Services connectés, Watch Party, Fournisseurs, Priorité des sources, Région de streaming, Santé des sources, Mises à jour des sources, Lecture, Lecteur (manga/roman), Historique, Téléchargements, Stockage, Torrents, Thème et couleur, Icône/splash/bannière, Cartes d'affiches, Lignes d'accueil, Barre de navigation, Style de recherche, Mise en page de recherche, Style de téléchargement par lot, Langue des titres, Métadonnées, Langue de l'app, Notifications, DNS, Choisir le lien d'abord, Confidentialité, Partager les journaux (envoi du journal avec code de diagnostic), À propos (v2.3.7)
- Recherche dans les réglages incluse

## 20. TV

- Lecteur TV natif : vrai ; mode décodeur TV : hardwareOnly / hardwareFirst / softwareFirst
- Seek TV : 10 s ; boutons de seek TV : vrai
- Recherche TV : style new / classic ; overlay d'infos lecteur ; télécommande TV

## Sources GitHub utilisées

- `lib/core/playback/playback_prefs.dart` — qualité, vitesse, seek, gestes, décodeur, tampon, sous-titres, Anime4K, affiches, sauts
- `lib/core/playback/shader_presets.dart`, `lib/core/playback/playback_options.dart` — chaînes Anime4K, scalers
- `lib/features/player/color_profiles.dart` — profils couleur
- `lib/features/player/player_controls_config.dart` — 16 contrôles, emplacements, défauts
- `lib/features/player/player_screen.dart`, `lib/features/player/player_sheets.dart` — feuilles vitesse/décodeur/couleur/sous-titres, cycle Fit/Fill/Stretch, minuteur de sommeil, boost volume
- `lib/features/player/buffer_cache_screen.dart` — presets tampon/cache
- `lib/core/download/download_prefs.dart` — téléchargements
- `lib/core/reading/reader_prefs.dart` — lecteur manga/roman
- `lib/core/playback/search_prefs.dart`, `lib/features/search/bloc/search_state.dart` — recherche, filtres, tri
- `lib/core/ui/streaming_prefs.dart` — régions de streaming (20 codes)
- `lib/core/ui/nav_prefs.dart` — onglets du dock ; `lib/core/ui/home_rows_prefs.dart` — lignes d'accueil
- `lib/features/settings/settings_screen.dart` (1 827 lignes), `settings_playback.dart` (1 343 lignes), `settings_storage.dart`, `settings_privacy.dart`, `torrent_settings_screen.dart`, `poster_card_settings_screen.dart`, `app_face_screen.dart`, `home_rows_screen.dart`, `nav_tabs_screen.dart`, `discord_settings_screen.dart`, `tracker_settings_screen.dart`, `streaming_services_screen.dart`
- `lib/core/torrent/torrent_prefs.dart` — données mobiles torrents
- `lib/core/theme/theme_controller.dart`, `lib/core/theme/app_font_prefs.dart` — thème, polices
- `lib/core/app_icon/app_icon_service.dart`, `lib/core/ui/splash_style.dart`, `lib/core/ui/banner_style.dart` — icône, splash, bannière
- `lib/core/zmode/metadata_provider_prefs.dart` — langue des titres
- `lib/core/backup/backup_cloud.dart`, `backup_file.dart` — sauvegarde cloud/fichier
- Releases GitHub v2.3.7 / v2.3.6 / v2.3.5 / v2.3.4 / v2.3.2 — notes v2.3.7 : lecteur Android natif par défaut, mini-lecteur déplaçable, PiP natif, glisser-pour-pivoter, portrait bord à bord, miniatures de seek, minuteur de sommeil, recherche de sous-titres en ligne, timing et traduction des sous-titres, contours réels, choix du décodeur, reprise logicielle, page Buffer and cache

**Limites de la fouille :** le détail des écrans Watch Party et Télécommande TV n'a pas été extrait (présents dans Réglages, valeurs non relevées) ; les noms exacts des icônes d'app alternatives n'ont pas été relevés (liste dans `app_icon_service.dart`) ; aucune valeur n'a été inventée — tout ce qui précède vient du code ou des releases cités.
