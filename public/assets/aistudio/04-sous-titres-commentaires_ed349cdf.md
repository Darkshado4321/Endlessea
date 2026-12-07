# Module 4 — Sous-titres et commentaires en surimpression

**Règle d'indépendance.** Ce module n'importe aucun autre module. Il a ses propres réglages, son propre stockage et sa propre interface. Il ne communique que par le contrat de données (voir 00-contrat-et-regles.md). Si un autre module manque, celui-ci fonctionne quand même. Tout accès réseau utilise le bloc réseau de ce module (proxy, DNS, User-Agent), pas celui d'un autre.

Format : nom (clé technique) : valeurs ou plage — défaut.


## Filtres vidéo / Couleurs / Post-traitement

- Couleur du texte (pref_text_color_subtitles): blanc (défaut) — Rouge / Vert / Bleu / Alpha, chacun 0–255
- Couleur de bordure (pref_border_color_subtitles): noir (défaut) — Rouge / Vert / Bleu / Alpha, chacun 0–255
- Couleur de fond (pref_background_color_subtitles): transparent (défaut) — Rouge / Vert / Bleu / Alpha, chacun 0–255
- Police, taille, style de bordure, décalage d'ombre, couleurs
- Couleur, contour, fond, police, taille des sous-titres
- Sous-titres: taille, couleur, gras, fond, contour, aperçu en direct; deuxième ligne dans une autre langue, toujours ou seulement en pause
- Vidéo: intégrer / écrire / automatiques sous-titres; langue sous-titres défaut.*-orig; format sous-titres srt / ass / lrc / vtt; miniature PNG / JPG (défaut jpg); chapitres; format vidéo mp4 / webm / mkv / mov / avi / flv / gif; ré-encodage; vidéo compatible; codec VP9 / HEVC; qualité meilleure / ~2160p / ~1440p / ~1080p / ~720p / ~480p / ~360p / ~240p / pire; preset FFmpeg veryfast–slow; retirer l'audio; télécharger aussi l'audio
- Affichage: Rotation par défaut: Par défaut / Libre (défaut) / Portrait / Paysage / Portrait forcé / Paysage forcé / Portrait inversé; Couleur de fond: Noir (défaut) / Gris / Blanc / Auto; Plein écran (défaut: oui); Utiliser la zone de l'encoche (défaut: oui, si encoche et plein écran); Garder l'écran allumé (défaut: non); Afficher le numéro des pages (défaut: oui)

## Sous-titres

- Langues préférées (sub_preferred_languages): texte libre, codes séparés par virgules (ex. en,fr), régional (2–3 lettres); vide = défaut vidéo — vide
- Désactiver les sous-titres par défaut (sub_disable_by_default): — Non
- Chargement auto des sous-titres correspondants (sub_autoload_enabled): — true
- Activer auto les sous-titres (sub_auto_enable): — true
- Dossier de sauvegarde des sous-titres téléchargés (sub_save_folder): sélecteur; action Effacer les sous-titres téléchargés — vide
- Dossier de polices (sub_fonts_folder): sélecteur (copie, recharge); boutons Recharger les polices, Effacer le dossier de polices; polices synchronisées vers le stockage interne, extensions././.woff2 — vide
- Police (sub_font): sans-serif (défaut) + polices Google téléchargées + polices personnalisées importées; import avec validation et détection de doublons, un import unique s'applique immédiatement — vide (= défaut)
- Taille de police (sub_font_size): int — 55
- Échelle primaire (sub_scale) / secondaire (secondary_sub_scale): float; secondaire: −1 = suit la piste principale — 1.0 / 1.0; 1.0 / −1
- Taille de bordure (sub_border_size): int — 3
- Gras (sub_bold) / Italique (sub_italic): — false
- Justification (sub_justify): Auto, Left, Center, Right — Auto
- Position verticale primaire (sub_pos) / secondaire (secondary_sub_pos): int (% de la hauteur); secondaire: −1 = évitement automatique du chevauchement — 100 / 10; 100 / −1
- Décalage vertical (sub_offset_y / secondary_sub_offset_y, player): int (% hauteur, déplace toute la piste rendue, sous-titres image inclus) — 0
- Pincer pour zoomer le sous-titre secondaire (secondary_sub_pinch_zoom): — false
- Couleur du texte (sub_color_text): blanc — blanc
- Couleur de bordure (sub_color_border): noir — noir
- Style de bordure (sub_border_style): OutlineAndShadow; OutlineAndShadow / OpaqueBox — OutlineAndShadow
- Décalage de l'ombre (sub_shadow_offset) / couleur de l'ombre (sub_color_shadow): int / noir — 0 / noir
- Couleur de fond (sub_color_bg) / rayon des coins du fond (sub_back_radius): transparent / int — transparent / 0
- Fusionner avec la vidéo (sub_blend_with_video): — false
- Sous-titres image (PGS, VobSub, DVB) — luminosité (image_subs_brightness): float — 1.0
- Sous-titres image — recoloration (image_subs_override) + couleur (image_subs_color): + blanc — false / blanc
- Remplacer les sous-titres ASS (sub_override_ass, = sub-ass-override): — aussi pour le secondaire — false
- Forcer le sens de lecture (sub_force_ltr): — false
- Échelle selon la fenêtre (sub_scale_by_window): — Oui / oui / non vérifié
- Encodage (sub_encoding): texte (auto par défaut) — auto
- Délai par défaut (sub_default_delay): int (ms) — 0
- Délai secondaire (sub_secondary_default_delay): ms; MIN_VALUE = suit le principal — MIN_VALUE
- Vitesse par défaut des sous-titres (sub_default_speed): float — 1.0
- Vitesse secondaire (sub_secondary_default_speed): float; −1 = suit le principal — −1
- Dossier du sélecteur (sub_picker_path): chemin — vide
- Dossier du sélecteur de police (sub_font_picker_path): chemin — vide
- Dossier de sous-titres personnalisé (sub_custom_folder): chemin — vide
- Ouvrir le sélecteur à l'emplacement de la vidéo (sub_open_at_video_location): — Non
- Échelle par fenêtre, délai, vitesse, « voix entendue / texte vu »: libellés de panneau lecteur
- Sous-titres secondaires: primaire + secondaire avec auto-offset anti-chevauchement, modes ASS override Smart; désactivation explicite: possibilité de couper les sous-titres directement sans parcourir toutes les pistes
- Génération de sous-titres par la parole (Whisper): expérimental, fournisseurs cloud ou hors-ligne; STT temps réel, voir §22
- TMDB: recherche média + saisons/épisodes pour sous-titres
- Recherche en ligne — mode (online_subtitle_search_mode): HYBRID, WYZIE, SUBHUB (alias _SUBTITLE_HUB); Wyzie, SubtitleHub, Hybrid (fusion des deux) — HYBRID / Hybrid
- SubtitleHub — sources (subtitle_hub_sources): choix multiples + « Toutes »: BetaSeries, Jimaku, SubDL, SubSource, Subs.ro, SubX; all (toutes sans clé), SubtitleCat, MovieSubtitles.org, MovieSubtitlesRT, My Subs, TVSubtitles, BetaSeries, Jimaku, SubDL.com, SubSource.net, Subs.ro, SubX — {all}
- Clés API stockées: betaseries_api_key, jimaku_api_key, subdl_api_key, subsource_api_key, subs_ro_api_key, subx_api_key, wyzie_api_key — vides
- Langues de recherche (subdl_languages): choix multiples + « Toutes les langues » — {en}
- Wyzie — sources (wyzie_sources): {all} par défaut; groupes Gratuites / Payantes (payantes verrouillées sans clé); Toutes, SubDL, Subf2m, OpenSubtitles, Podnapisi, Gestdown, AnimeTosho — {all}
- Wyzie — formats (wyzie_formats) / encodages (wyzie_encodings): {srt, ass} / {utf-8}; SRT, ASS, SSA, VTT, SUB / ~60 encodages (ISO-8859-x, Cp125x, /GBK, Shift_JIS, /CN, Big5, etc.) — srt, ass / utf-8
- Wyzie — malentendants (wyzie_hi): — false
- Wyzie — sous-titres IA (wyzie_ai_subtitles): all, human only, ai only — all
- Clé API Wyzie (wyzie_api_key): texte — requise pour la recherche (à obtenir sur ) — vide
- Clé API SubDL (subdl_api_key): texte (clé personnelle) — vide
- Recherche « plus intelligente »: Meilleure précision pour séries et films; erreurs explicites (clé, limite de débit, erreur réseau, aucun résultat); le champ clé API est en haut de la section Recherche de sous-titres
- SubtitleHub: Absent (vérifié) — sources en ligne: Wyzie (agrégateur) et SubDL uniquement
- Traduction des sous-titres (globale, ai_subtitle_translation_enabled_v2): oui / non — non
- Traduction dans le lecteur (ai_player_subtitle_translation_enabled): oui / non (opt-in séparé; ne s'active jamais automatiquement) — non
- Fournisseur de traduction intégrée (ai_embedded_subtitle_translation_provider): Google Translate (gratuit), Google Cloud, DeepL, Gemini, OpenAI-compatible — Google Translate
- Endpoint de traduction intégrée: URL — `
- Clé API traduction intégrée: « »
- Modèle de traduction intégrée: — (vide = défaut du fournisseur) — « »
- Langue cible des sous-titres intégrés (ai_embedded_subtitle_target_language): code de langue — « »
- Langues de traduction auto (ai_auto_translate_languages): codes séparés par des virgules (ex. en,es,fr) — « »
- Prompt personnalisé de traduction (ai_custom_subtitle_translation_prompt): texte — « »
- Prompt personnalisé de formatage (ai_custom_subtitle_format_prompt): texte — « »
- Formatage des sous-titres par IA (ai_subtitle_format_enabled): oui / non — oui
- Repli de police automatique pour la traduction (ai_automatic_subtitle_font_fallback): oui / non — oui
- Génération de sous-titres en temps réel / STT (ai_realtime_subs_enabled): oui / non — oui
- Génération de sous-titres (format de sortie, ai_subtitle_generation_output_format): srt… — srt
- Fournisseur STT (ai_stt_provider): OpenCode, Groq, OpenAI, Anthropic, OpenRouter, Together — Groq
- Modèle STT / langue STT: « »
- Pincer pour zoomer les sous-titres (pinch_to_zoom_subtitles): — true
- Déplacer le sous-titre en glissant (move_subtitle_by_dragging): — Oui
- Pincer pour redimensionner le sous-titre (pinch_to_resize_subtitle): — Oui
- Indicateur de sous-titres (show_subtitle_indicator): — Non
- Recherche de sous-titres en ligne: Wyzie, SubtitleHub (6 sources), Hybrid (fusion) — voir §8.1
- Réglages des sous-titres (subtitle_settings_key)
- Réglages des sous-titres Chromecast (subtitle_settings_chromecast_key)
- Couleur du texte (foregroundColor): sélecteur de couleur, curseur alpha — défaut: blanc — appui long: réinitialiser
- Couleur du contour (edgeColor): sélecteur de couleur, curseur alpha — défaut: noir — appui long: réinitialiser
- Couleur de fond (backgroundColor): sélecteur de couleur, curseur alpha — défaut: transparent — appui long: réinitialiser
- Couleur de la fenêtre (windowColor): sélecteur de couleur, curseur alpha — défaut: transparent — appui long: réinitialiser
- Type de contour (edgeType): Aucun, Contour (Outline, défaut), Enfoncé (Depressed), Ombre portée (Drop Shadow), Surélevé (Raised) — appui long: Outline
- Taille du contour (edgeSize): Normal (null), 1–60 px — appui long: Normal
- Taille de la police (fixedTextSize): Normal (null, 25 sp appliqué), 6–60 sp — appui long: Normal
- Police (font / typefaceFilePath): Normal, Trebuchet MS, Netflix Sans, Google Sans, Open Sans, Futura, Consola, Gotham, Lucida Grande, STIX General, Times New Roman, Verdana, Ubuntu, Comic Sans, Poppins, + polices personnalisées.ttf /.otf du dossier Fonts (fichiers externes de l'app) — appui long: Normal
- Élévation (elevation): Aucune (0), 10–400 dp par pas de 10 — défaut: 20 dp — appui long: 20 dp
- Rayon du fond (backgroundRadius): Aucun (null), 5–50 px par pas de 5 — appui long: Aucun
- Alignement (alignment): Automatique (null), Bas gauche, Bas centre, Bas droite, Milieu gauche, Milieu centre, Milieu droite, Haut gauche, Haut centre, Haut droite
- Majuscules (upperCase): — défaut: non
- Gras (bold): — défaut: non
- Italique (italic): — défaut: non
- Supprimer les indications sonores (removeCaptions): — défaut: non — supprime le texte entre ,, { }
- Supprimer le superflu (removeBloat): — défaut: oui
- Sélection auto de la langue (subs_auto_select, SUBTITLE_AUTO_SELECT_KEY): Aucune, + toutes les langues (tags IETF, triées par nom avec drapeau) — défaut: en — appui long: en
- Langues de téléchargement (subs_auto_download, SUBTITLE_DOWNLOAD_KEY): multi-sélection, toutes les langues (tags IETF) — défaut: ["en"] — appui long: ["en"]
- Filtrer par langue des sous-titres (filter_sub_lang_key): — défaut: non
- Désactiver les sous-titres auto: (défaut non)
- Langues de sous-titres préférées: champ texte, codes séparés par virgules (vide = défaut)
- Liste blanche de sous-titres: champ texte
- Liste noire de sous-titres: champ texte
- Polices système pour les sous-titres: (défaut non)
- Barres noires pour les sous-titres: (défaut non)
- Police des sous-titres: texte (défaut Sans Serif)
- Taille de police: entier (défaut 55)
- Échelle des sous-titres: float (défaut 1.0)
- Taille de bordure: entier (défaut 3)
- Gras: (défaut non); Italique: (défaut non)
- Couleur du texte: blanc (défaut); Couleur de bordure: noir (défaut); Couleur de fond: transparent (défaut)
- Style de bordure: Contour et ombre (OutlineAndShadow, défaut) + autres styles
- Décalage de l'ombre: entier (défaut 0)
- Justification: Auto (défaut), Gauche, Centre, Droite
- Position des sous-titres: entier (défaut 100)
- Remplacement ASS: Non (défaut), Oui (yes), Échelle (scale), Forcer (force), Dépouiller (strip)
- Délai sous-titres: entier ms (défaut 0); Vitesse sous-titres: float (défaut 1.0); Délai sous-titres secondaires: entier ms (défaut 0)
- Inclure les sous-titres dans la capture d'écran: (défaut non)
- Sous-titres à la demande: chargement de fichiers externes / locaux par URI dans la session active
- Remuxage des sous-titres téléchargés: (expérimental, v0.5.219) — remuxe les sous-titres dans un seul fichier MKV
- Langues préférées (pref_subtitle_lang): texte libre, codes 2–3 lettres séparés par virgules, ex. en,eng (vide)
- Liste blanche (pref_subtitle_whitelist): texte libre, ex. Full Subtitles,Dialog (vide)
- Liste noire (pref_subtitle_blacklist): texte libre, ex. Signs,Songs (vide)
- Sélection auto avancée: fichier JSON {lang, blacklist, whitelist} — lang = codes ISO 639 2–3 lettres, blacklist / whitelist = mots-clés insensibles à la casse; premier sous-titre de la première langue correspondante, puis premier avec mot de la liste blanche, sinon premier de la liste filtrée
- Inclure les sous-titres dans la capture d'écran (pref_screenshot_subtitles): (non)
- Ajouter des sous-titres externes: fichier de l'appareil
- Panneau réglages sous-titres; panneau délai sous-titres
- Liste des sous-titres: #1 = primaire, #2 = secondaire; style désactivé sur le secondaire
- Afficher sous-titres (showSubtitle): — défaut: oui
- Langue sous-titres (subtitleLanguage): texte libre, ex. English, Spanish — défaut: English
- Langue audio (audioLanguage): texte libre, ordre de priorité, ex. Japanese, English — défaut: vide (= défaut)
- Taille (subtitleSize): 8–80 — défaut: 26
- Épaisseur (subtitleWeight): 0–8 — défaut: 5
- Marge basse (subtitleBottomPadding): 0–200 — défaut: 0
- Police (subtitleFont): police intégrée, police personnalisée — défaut: police intégrée
- Couleur texte (subtitleColor): couleur — défaut: blanc 0xFFFFFFFF
- Couleur fond (subtitleBackgroundColor): couleur — défaut: transparent 0x00000000
- Couleur contour (subtitleOutlineColor): couleur — défaut: noir 0xFF000000
- Largeur contour (subtitleOutlineWidth): 0–10 — défaut: 3
- Aperçu sous-titres en direct: dans réglages lecteur
- Utiliser libass (useLibass): — défaut: non
- Libass — police Android: Manrope
- Sélection auto sous-titres: par langue, visible
- Pistes sous-titres / audio: liste, choix, pistes externes, sous-titres désactivés
- Langue préférée des sous-titres (Preferred Language): none (désactivé) + toutes les langues du traducteur
- Traduction auto (Auto Translate): (défaut: non)
- Traduire vers (Translate To): sélecteur de langue cible — visible uniquement si Traduction auto activée; défaut: en
- Utiliser Libass: (défaut: non) — nécessite le moteur MediaKit
- Transition des sous-titres (Transition Subtitle): — fondu à l'
- Police des sous-titres (Subtitle Font): Default; Latin: Trebuchet, Bahnschrift, Tahoma, Anime Ace 3, Linotte; Japanese: Cinecaption; + polices personnalisées importées (fichiers.ttf /.otf, suppression par appui long); défaut: Poppins (ancien défaut relevé dans un commit)
- Taille des sous-titres (Subtitle Size): curseur 12–90 — défaut: 16
- Type de contour (Outline Type): sélecteur
- Largeur du contour (Outline Width): curseur 1–8
- Couleur du texte (Subtitle Color): sélecteur; défaut: White
- Couleur du contour (Outline Color): sélecteur; défaut: Black
- Couleur de fond (Background Color): sélecteur; défaut
- Transparence du fond (Subtitle Background Transparency / subtitleBackgroundOpacity): curseur 0.0–1.0
- Transparence du texte (Subtitle Transparency / subtitleOpacity): curseur 0.1–1.0 (défaut: 1.0)
- Marge basse (Bottom Margin / subtitleBottomMargin): curseur 0–500 (défaut: 10.0)
- Aperçu live des sous-titres: carte 16:9 avec police + taille affichées
- Sous-titres stylisés (libass): faux
- Échelle: 1.0 — curseur 0.25–5.0 (95 divisions, affiché en %)
- Délai: 0 s — bornes −60..60 s; décalage en ms dans le lecteur (SRT, WebVTT)
- Couleur: white (white, yellow, puis hex)
- Couleur hex: #FFFFFFFF
- Fond: faux (ancien réglage); opacité du fond 0.0 (0–1)
- Police: sub_fonts/)
- Couleur du contour: #000000FF; épaisseur du contour 2.0 (0–8)
- Type de contour: soft — choix: none, soft, outline, bold, shadow, glow (équivalents libass: bordure / flou / ombre)
- Opacité du texte: 1.0 (0.1–1.0)
- Position: 95 (0–100; 0 = haut, 100 = bas; ≥ 50 = bas)
- Réinitialisation du style aux valeurs par défaut (bouton dans la feuille)
- Contours réels des sous-titres (v2.3.7)
- Clé API OpenSubtitles: (vide) — création gratuite sur
- Langue préférée: (vide = Auto), off = désactivés, ou code ISO-639-1
- Téléchargement automatique des sous-titres: vrai
- Traduction automatique: faux; langue cible de traduction: (vide)
- Langues de sous-titres (kSubtitleLanguages, ~25): en, es, ar, hi, fr, de, pt, it, ru, ja, ko, zh, tr, id, nl, pl, vi, th, ta, te, bn, ml, ur, fa, el
- Recherche de sous-titres en ligne (OpenSubtitles, v2.3.7), chargement depuis un fichier, traduction dans le lecteur
- Recherche de sous-titres en ligne: OpenSubtitles, Addic7ed, Index — voir §3
- Téléchargement multi-pistes: plusieurs sous-titres et audios par épisode
- AniList: title.romaji, title.english, title.native, title.userPreferred
- MAL: title, alternative_titles.en, alternative_titles.ja, alternative_titles.synonyms
- Jikan: title, title_english, title_japanese, title_synonyms
- Kitsu: titles.en, titles.en_jp, titles.ja_jp, canonicalTitle, abbreviatedTitles
- TMDB: language — title, overview, tagline traduits — original_language, original_title / original_name — include_image_language=en,null
- TVDB: traductions par langue — repli anglais
- AniDB: titres x-jat, en, ja — main, official, short, synonym
- Simkl: title, en_title, alt_titles
- Kitsu voix: characters.locale — ja_jp, en — voice_cast — Japanese, English, French, German
- sous-titres: Auto-Select Language — langues + None
- OpenSubtitles
- Addic7ed
- SubSource
- Index subtitles — subscene.cyou — not stable (doc officielle)
- Nom: OpenSubtitles
- Préfixe id: opensubtitles
- Connexion in-app: oui
- Identifiants requis: nom d'utilisateur + mot de passe
- Création de compte
- Chemin réglage: Réglages → Compte → OpenSubtitles → Connexion nom d'utilisateur + mot de passe
- Clé API: en-tête Api-Key (clé intégrée à l'app)
- User-Agent: 3 v0.2
- Authentification: POST $ — username + password — jeton JWT — durée de validité 24 h
- Téléchargement: POST $ — Authorization Bearer <jeton> — file_id
- imdb_id: si imdbId > 0 — $?imdb_id=<id sans tt>&languages=<tag>
- sinon: $?query=<texte>&languages=<tag>
- episode_number: &episode_number=<n> si > 0
- season_number: &season_number=<n> si > 0
- year: &year=<n> si > 0
- languages: tag OpenSubtitles converti depuis le code langue (fromCodeToOpenSubtitlesTag)
- Résultat retourné
- name: filename, sinon movieName, title, parentTitle, release, query
- lang: tag IETF (fromCodeToLangTagIETF)
- data: fileId
- type: TvSeries si seasonNumber > 0, sinon Movie
- epNumber, seasonNumber, year
- isHearingImpaired: attributes.hearing_impaired
- Limite: 429 — cooldown 30 000 ms — message Too many requests
- Nom: SubDL
- Préfixe id: subdl
- Endpoint
- Identifiants requis: e-mail + mot de passe
- requiresLogin: true
- Connexion: POST login e-mail + password — réponse apiKey — AuthToken accessToken = apiKey, payload = e-mail
- query: query.query (texte)
- epNumber: query.epNumber, défaut 0
- seasonNumber: query.seasonNumber, défaut 0
- year: query.year, défaut 0
- lang: code SubDL (langTagIETF2subdl), sinon query.lang
- imdb_id: &imdb_id=<id> si imdbId non nul
- tmdb_id: &tmdb_id=<id> si tmdbId non nul
- sinon: film_name=<queryText>&languages=<lang>
- Nom: Addic7ed
- Fournisseur de sous-titres listé dans AccountManager / subtitleProviders
- Séries: recherche show id via shows.php, puis ajax_loadShow.php pour la saison demandée
- Films: résolution movie id via search.php?search=<titre>, puis page movie/<id>
- Paramètres: série, saison, épisode, année, langue
- Langue par défaut: 1 (anglais) — identifiant de langue Addic7ed ou locale
- Sous-titres incomplets (pourcentage): ignorés
- Authentification: nom d'utilisateur + mot de passe ou cookies — VIP possible
- Endpoints
- GET /subtitles — recherche
- POST /login — authentification
- POST /logout
- POST /download — téléchargement
- GET / — formats
- GET / — langues
- GET / — utilisateur authentifié
- GET //{correlation_id} — statut traduction IA
- POST /ai-translation — traduction IA
- Authentification
- En-tête Api-Key obligatoire pour toutes les requêtes
- Jeton JWT via /login, en-tête Authorization Bearer
- En-tête User-Agent obligatoire, format AppName vVersion
- Clé API: créée dans le profil / section API Consumers
- Paramètres GET /subtitles
- query: titre film / épisode
- imdb_id: ex. tt1375666 / nombre sans tt selon client
- tmdb_id: ex. 27205
- parent_imdb_id: série parente
- parent_tmdb_id: série parente
- season_number
- episode_number
- languages: codes ISO 639-2B séparés par virgules, ex. en,es,fr
- moviehash: hash fichier vidéo
- movieHashMatch
- type: movie, episode
- hearing_impaired: exclude, include, only
- ai_translated: exclude, include, only
- machine_translated: exclude, include, only
- foreign_parts_only: exclude, include, only
- trusted_sources: exclude, include, only
- order_by: language, download_count, new, rating
- id, uploaderId
- Champs résultat
- subtitle_id, language, release, url, files, file_id, file_name
- hearing_impaired: booléen
- hd: booléen
- from_trusted: booléen
- foreign_parts_only: booléen
- ai_translated: booléen
- machine_translated: booléen
- download_count, new_download_count
- Ancienne API XML-RPC OpenSubtitles.org
- Arrêt définitif annoncé 29 janvier 2026 pour les apps tierces
- Anciens paramètres: sublanguageid, hash, filesize, filename, season, episode, extensions (srt, vtt par défaut), limit (best, all, nombre), imdbid, fps, query, gzip, highdefinition, hearingimpaired, moviereleasename, movieaka, moviefps, movieframes, movietimems, automatictranslation, subauthorcomment, subtranslator, foreignpartsonly
- Limites: téléchargements plafonnés — gratuit, 1000 VIP (cité côté client Go subapi)
- Méthode: GET
- Clé API: gratuite depuis le panneau de compte SubDL
- Paramètres
- api_key: obligatoire + au moins un paramètre de recherche (film_name, file_name, sd_id, imdb_id, tmdb_id)
- film_name: recherche texte par nom de film
- file_name: recherche par nom de fichier
- sd_id: recherche par ID SubDL
- imdb_id: recherche par ID IMDb
- tmdb_id: recherche par ID TMDB
- type: movie, tv
- season_number: séries
- episode_number: séries
- year: année de sortie
- languages: codes séparés par virgules, ex. EN,FR
- subs_per_page: défaut 10, maximum 30
- comment: comment=1 — inclure le commentaire d'auteur
- releases: releases=1 — inclure la liste des releases
- hi: hi=1 — malentendants seulement; hi=0 — non malentendants seulement; absent — les deux; champ hi présent dans tous les cas
- unpack: unpack=1 — inclure les fichiers épisode individuels des packs saison complète
- subtitles.framerate: code (0 = défaut / inconnu)
- subtitles.fps: ex. 23.976, ou null
- subtitles.unpack_files (si unpack=1): file_n_id, name, release_name, season, episode, language, hi, format, size, md5, url
- Téléchargement: URL de la réponse ajoutée à dl.subdl.com — ex.
- Authentification téléchargement payant: paramètre api_key ou en-tête x-api-key
- Traduction IA Pro
- Utilisateurs payants avec quota de traduction — demander un sous-titre dans une langue inexistante
- Endpoints IA (côté client Go subapi): Translate (nID, targetLang, tone), Transcribe (mediaURL, lang), FilenameSearch (filename → match TMDB, bêta)
- Traduction IA: 60 traductions / mois sur Plus et Pro (prix observés août 2026: Plus 3 $/mois, Pro 5 $/mois ou 50 $/an; Pro: API, 30 000 requêtes API / jour, 2 000 téléchargements / jour)
- Base API: — documentation /api-docs
- Clé API: créée depuis l'onglet API du tableau de bord du compte
- Lancement: 2 mai 2024 — 2 900 000+ sous-titres, 118 langues, archive Subscene importée
- GET / — recherche de titre
- GET /subtitles — liste des sous-titres
- GET /subtitles/{id}/download — téléchargement
- Recherche (côté client Bazarr+)
- Une requête par langue demandée
- movieId, limit=100, saison + épisode si présents
- Sous-titres forcés: retournés seulement pour les demandes de langue forcée
- Malentendants: demande de langue malentendante requiert métadonnées malentendantes ou marqueurs de commentaire
- Sans clé: HTTP 401 API key required (sonde 2026-05-29)
- Types de sous-titres (capture d'écran SubSource / )
- Translated
- Machine / AI
- Malentendants: hearing impairment = INCLUDE (option citée)
- Plateforme: APP (option citée)
- Production type: AI / Machine Translated — étiqueté sur la page du sous-titre
- Règle machine / IA: autorisé seulement si ≥ 1 semaine après la sortie, aucun sous-titre humain disponible, mention Machine Translated Subtitle, production type AI / Machine Translated, maximum 5 sous-titres machine-traduits / mois par utilisateur
- Page sous-titre: flags malentendants et foreign-parts quand définis par l'uploader
- Clé: obligatoire — gratuite sur — 1 000 requêtes / jour en gratuit; Pro 5 $ une fois pour 2 000 000 requêtes
- Coût: 1 requête par source exécutée pour une recherche, 1 par téléchargement
- Endpoint recherche: GET /search
- Paramètres /search
- id: TMDB ou IMDb — ex. tt3659388, 286217 — obligatoire sauf id anime
- season, episode: saison + épisode TV — envoyer les deux
- language: codes ISO 639-1 ou tags BCP 47 — ex. en,es, pt-BR, zh-TW, es-419 — language=fil retourne aussi tl natif
- format: ex. srt,ass
- hi: hi=true — malentendants seulement (sources sans marquage: aucun résultat); sinon malentendants en dernier
- encoding: ex. utf-8,latin-1
- release: noms de release / scène — ex. martian,1080p
- file / fileName: filtres de nom de fichier — alias filename, fileName
- origin: ex. WEB,BLURAY, DVD
- key: clé API — obligatoire
- refresh: refresh=true — ignorer le cache
- page: numéro de page à partir de 1 — nécessite limit
- limit: résultats par page, 1 à 200 — défaut: tous en une réponse
- sort: downloads — plus téléchargés d'abord; quality — meilleur rank d'abord
- best: best=1 — un seul meilleur objet (jamais une ligne IA; 404 si aucun utilisable; 1 requête); best=file — le meilleur fichier lui-même (2 requêtes)
- machine: machine=exclude — supprimer toutes les traductions machine avant pagination (fichiers fournisseur + lignes IA; 404 si rien d'autre); défaut include; autre valeur: 400
- anilist, mal, anidb, kitsu: ids anime à la place de id — ex. /search?anilist=21&episode=5
- video: nom de fichier vidéo — ex. Show.S01E02.1080p.WEB-DL.x264-NTb.mkv — score et tri, ne filtre pas
- hash: hash film 16 caractères hex — ex. 8e245d9679d31e12 — sous-titres de ce fichier exact en premier (score 100)
- legacy_codes: legacy_codes=1 — déprécié — anciens codes pb, zt, ze, zc, ea, sp
- IDs anime: mapping vers titre IMDb / TMDB; episode seul mappe saison + épisode; saison envoyée prioritaire; en-tête X-Resolved-Id — ex. tt1234567:1:5; erreurs 404 Anime not found, 400 Invalid anime id
- Repli: rien sur la source par défaut → essai de toutes les sources autorisées (en-tête X-Sources-Widened); rien dans la langue mais quelque chose dans une autre → lignes de traduction IA
- Données retournées
- id, url ( avec tok chiffré), flagUrl, format, encoding, display, language (tag BCP 47), media, isHearingImpaired, source, release, releases, fileName, downloadCount, origin, matchedRelease, matchedFilter, ai, machine, match, quality, rank
- isHearingImpaired: true pour SDH, aussi depuis noms de fichier [CC] ou -HI.
- ai: true pour une traduction IA
- machine: true pour traduction machine — flag fournisseur, fichier quebec non anglais, crédit dans release / nom de fichier, vérification de fichier; toujours true sur les lignes IA
- match / quality / rank: score 0 à 100 + reasons / flags
- match reasons: hash, group, source, resolution, codec, edition, episode, season_pack, source_close, codec_close, edition_mismatch, wrong_season, wrong_episode
- quality flags (baissent le score): too_few_cues, overlapping_cues, bad_timing, leftover_ads, wrong_language, machine_translated, encoding_problems; hearing_impaired_tags: note seulement, sans changement de score
- rank reasons: image_format (pas un format texte SRT, WebVTT, ASS), sdh, not_sdh, machine_translated, unreliable_source, language_variant (ex. portugais brésilien pour pt), release_match, release_partial, release_mismatch, hash, quality, extra_file (-30: chanson, bande-annonce, langue des signes)
- Tri par défaut: ordre rank, traductions machine et français québécois en dernier; avec video ou hash: release la plus proche d'abord
- Téléchargement
- Utiliser url de /search telle quelle + options de téléchargement; tok chiffré cache la clé, valable 60 jours, ouvre seulement ce fichier
- to: srt, vtt, ass, sub, sbv, ttml, txt, json — défaut format du fichier; vtt pour <track> navigateur; dfxp = alias de ttml; sub (MicroDVD) utilise fps, sinon 25
- offset: décalage en secondes — ex. -1.5
- fps: correction de dérive — ex. 25:23.976 — SUBTITLE_FPS:VIDEO_FPS
- plain: plain=1 — retire le style ({\an8}, <font>), lignes vides et répétées, tri par temps, petits chevauchements
- shift: ex. -1500ms, +2.5s, 01:02.500 — plage ± 3 600 secondes
- lines: max caractères par ligne, 10 à 100
- reflow: reflow=1 — identique à lines=42
- maxlines: lignes par repère, 1 à 3, défaut 2
- mindur: durée minimale à l'écran, 0.2 à 10 secondes
- sdh: sdh=strip — retire texte malentendant [DOOR SLAMS], (sighs), étiquettes JOHN:, notes courtes, ♪ / # paroles
- clean: clean=1 — masque grossièretés fortes, première lettre conservée (f*) — anglais seulement
- dual: dual=ja — deuxième langue (ISO 639-1) sous chaque ligne, sur le timing du fichier — 1 requête supplémentaire si trouvée
- Pro seulement: sdh, clean, dual
- En-têtes: X-Subtitle-Transforms, X-Ads-Removed, X-Cache (HIT / MISS)
- Répétition gratuite: même clé + même sous-titre dans 6 h, options non encore servies — X-Wyzie-Cost: 0 — maximum 20 répétitions gratuites par sous-titre par fenêtre
- Téléchargement en un appel: GET /download — exécute /search (langue par défaut en) et retourne le meilleur fichier — 2 requêtes; préfère SRT, WebVTT, ASS (sauf format défini) et fichiers sans texte malentendant (sauf hi=true); en-têtes X-Subtitle-Release, X-Subtitle-Source, X-Subtitle-Language, X-Subtitle-Url
- Recherche par lot: POST / — jusqu'à 50 recherches — items = ids ou objets de paramètres /search (id requis); champs de niveau supérieur (language, format, source, hi, best, autres) = défauts; best=true — un subtitle (ou null) par item au lieu de subtitles + count
- Sources Wyzie (noms de code OTAN, GET /sources, liste live — ne pas coder en dur)
- charlie — Gratuit — Films et TV
- delta — Pro — Films et TV
- foxtrot — Pro — anime — Anime
- golf — Pro — Films et TV
- india — Pro — Films et TV
- juliet — Pro — anime — Anime
- mike — Pro — anime — Anime
- oscar — Gratuit — Hébreu seulement
- papa — Pro — Environ 60 langues
- quebec — Gratuit — Beaucoup de langues, la plupart traductions machine de l'original
- romeo — Pro — anime — Anime polonais seulement
- tango — Pro — Séries TV seulement, pas de films
- victor — Pro — Films et TV
- xray — Gratuit — Films et TV
- zulu — Pro — anime — Anime chinois (simplifié et traditionnel)
- ai — Pas un scraper — SRT traduit par IA généré à la demande — toutes les clés — 90+ langues cibles — SRT seulement
- Gratuites: charlie, oscar, quebec, xray — selon la page d'accueil: oscar, quebec, xray en gratuit (charlie listé Free dans /sources)
- Total: 14 sources + ai
- Santé: vérification chaque heure (recherche + téléchargement réels); source en échec 2 fois de suite = pausée — exclue de GET /sources et source=all jusqu'à nouveau succès; re-vérification toutes les 15 minutes; statut sur et GET / (listed: false = pausée)
- Traduction IA Wyzie
- Toutes les clés, clés navigateur-safe exclues; 1 requête par appel; cache 30 jours (titre, épisode, langue cible)
- Lignes IA dans /search: ai=true, url vers /translate — une par langue supportée, ou seulement les langues du filtre language=
- GET /translate?id=<>&target=<langue>&key=<clé> — target: nom (Spanish, Japanese, Portuguese (Brazil)) ou code (es, ja, pt-BR)
- Réponse: fichier SRT en streaming; charset=utf-8
- 90+ langues (138 codes, régionaux pt-BR, zh-CN inclus; kurde kurmanji ku et sorani ckb)
- Source préférée: SRT anglais si disponible; VTT, ASS, SSA, SUB convertis en SRT d'abord; découpage en lots ~3 800 caractères, Google Translate, 4 lots à la fois
- GET /languages: paires {code, name}, gratuit, sans clé
- Synchronisation Wyzie (Synced, Pro seulement)
- POST /sync — coût 60 requêtes si succès; échecs gratuits
- Paramètres: url (lien /search), id (TMDB / IMDb — essaie les 5 meilleurs sous-titres texte), speech ([[début, fin], …] en secondes)
- Retour: lien de téléchargement avec correction (décalage constant jusqu'à ±10 minutes + changement fps 23.976, 24 ou 25)
- Mode de recherche en ligne: Wyzie, SubtitleHub (6 sources agrégées), Hybride (les deux fusionnés)
- Noms des 6 sources agrégées: non listés dans le README consulté
- Recherche en temps réel: résultats SubHub et Wyzie diffusés en direct au fur et à mesure des requêtes
- Recherche sensible à l'épisode: les recherches SubHub conservent le contexte saison + épisode
- Site SubtitleHub.org (hors apps): formats SRT, SUB, IDX cités; recherche avancée par année et semaine courante
- Clé API: champ clé API en haut de Recherche de sous-titres (v5.5.1)
- Échecs expliqués avec prochaine étape au lieu d'un résultat vide silencieux: clé API manquante ou invalide, limite de débit, erreur réseau, aucune correspondance
- Résultats plus précis pour séries et films (v5.5.1)
- Recherche de sous-titres plus intelligente (v5.5.1)
- Recherche en ligne: nécessite une clé API d'un service tiers
- Traduction IA des sous-titres: avec invites personnalisées
- Formatage IA des sous-titres: avec invites personnalisées
- Fournisseurs IA: OpenAI, Anthropic, Groq, OpenRouter, Together, OpenCode Zen
- Génération parole-vers-sous-titres: expérimentale, depuis l'audio actif, fournisseurs Whisper cloud ou hors ligne supportés
- Traduction des repères, surcouches de sous-titres traduits, traduction native des sous-titres secondaires
- Wyzie v1.3.7: champ ai ajouté pour la détection des sous-titres traduits par IA; liste des sources fournisseur mise à jour (subdl, podnapisi, ajatttools retirés; tvsubtitles ajouté)
- Sous-titres doubles: primaire + secondaire avec décalage automatique anti-chevauchement
- Sous-titres doubles Media3: pistes dialogue + langue des signes rendues ensemble en couches
- Modes ASS Override: Smart force / scale pour les sous-titres secondaires
- Style complet: police, taille, gras, italique, bordure, ombre, couleurs, justification, échelle par fenêtre
- Gestionnaire de polices de sous-titres: choix d'un répertoire de polices, rechargement des polices, vidage du cache, sélection d'une police par défaut
- Geste de glissement des sous-titres: appui long au centre pour déplacer verticalement
- Zoom des sous-titres: pincement pour redimensionner le texte; balayage sur les sous-titres pour naviguer entre les lignes de dialogue
- Sous-titres explicites Off: désactivation directe sans parcourir toutes les pistes
- Pistes intégrées et externes: pistes depuis les conteneurs ou fichiers externes de même nom découverts automatiquement
- Détection automatique de l'encodage des sous-titres (REX v5.3.0) — avec remplacement manuel — rechargement immédiat sans redémarrage de la lecture
- Pincement pour mettre à l'échelle (REX v5.5.0): glisser les sous-titres vers le haut / bas, pincement à deux doigts pour la taille — bascule dans Réglages
- Section Sous-titres dédiée dans Réglages (v2.0.0 / v2.5.0)
- Délai des sous-titres: réglage du timing
- Traduction dans le lecteur: opt-in lecteur seulement
- Issue #637: options de sous-titres absentes du lecteur interne, CC disponible sur le site de l'extension — suggestion de recherche en ligne type OpenSubtitles.org
- Sous-titres
- Ajout de fichiers de sous-titres externes
- Délai audio et délai sous-titres (curseurs)
- Remuxage des sous-titres: bascule expérimentale opt-in pour remuxer les sous-titres téléchargés directement dans un seul fichier Matroska (MKV) (v0.5.219)
- Sous-titres forcés pour les épisodes doublés
- Import local de sous-titres
- Import de police personnalisée pour le style des sous-titres
- Largeur du trait des sous-titres (v2.9.3)
- Limite de taille maximale des sous-titres augmentée (v2.9.5)
- Aperçu de l'apparence des sous-titres
- Contrôleur de progression des phrases de sous-titres synchronisé
- Sous-titres affichés même quand Aucun sélectionné: corrigé (v2.8.3)
- Sélection automatique des sous-titres avec correspondance de langue et sélection visible
- Téléchargement de plusieurs sous-titres et pistes audio par épisode
- Pistes par défaut audio et sous-titres sélectionnées explicitement et affichées comme actives
- Recherche de sous-titres en ligne
- Timing des sous-titres et contrôles de traduction
- Téléchargements automatiques des sous-titres
- Sous-titres des addons utilisables
- Style et position des sous-titres; taille et position supplémentaires; contours réels des sous-titres
- TV: choix de sous-titres mémorisés par titre
- Sélections audio et sous-titres plus fiables entre épisodes
- Sous-titres conservés après réouverture d'un épisode; contours conservés après recherche
- Recherche de sous-titres en ligne: OpenSubtitles, SubDL, Wyzie, tout addon ajouté — plus de 100 langues
- Clés: TMDB requise pour l'identification (clé gratuite); clés OpenSubtitles, SubDL, Wyzie optionnelles
- Addons de sous-titres personnalisés: jusqu'à 5 — addon 1 pré-rempli avec l'addon officiel OpenSubtitles
- Recherche automatique des sous-titres: désactivée par défaut — demande quel film d'abord
- Dépôt communautaire de sous-titres japonais pour anime et live action — jimaku.cc
- Clé API: obligatoire — compte gratuit sur jimaku.cc — apiKey en texte clair ou apiKeyCommand (commande shell imprimant la clé, délai 10 s)
- Par titre — résultats = entrées anime (noms japonais et anglais)
- Onglets Anime / Live action — changement d'onglet relance la recherche
- Analyse du nom de fichier: titre, saison, épisode — motifs S01E03, 1x03, E03, EP03, Titre - 03 -, saison depuis le dossier parent Season 2 — ignore les tags [SubGroup] et années (2024)
- Recherche automatique si titre + épisode à haute confiance
- Fichiers filtrés par épisode détecté — Broaden search (all files) pour tous les fichiers de l'entrée
- Fichiers: nom, taille, date de dernière modification
- Préférence de langue: languagePreference — ja, en, none — défaut ja — trie les fichiers tagués en premier
- maxEntryResults: défaut 10
- autoOpenWhenPrimarySubtitleMissing: pause et ouverture de la modale quand une vidéo locale n'a pas de piste japonaise
- API: — documentation developers.betaseries.com
- Clé API: enregistrement d'une application — clé + secret
- Locale par défaut: fr
- Endpoints sous-titres
- GET / — sous-titres d'une série donnée
- GET / — derniers sous-titres récupérés
- GET / — détails d'épisode par ID série, URL, numéro d'épisode, ou sous-titres
- GET /?file=<nom de fichier> — scraper d'épisode
- Langues (client jimaku / BetaSeries): en → VO, fr → VF — autres langues: erreur
- Recherche: par nom de fichier; filtrage des sous-titres par langue (VO / VF)
- Fournisseurs en ligne: OpenSubtitles (compte requis), SubDL (compte requis), Addic7ed (sans compte)
- Recherche: Réglages → Lecteur → Sous-titres → langues de téléchargement
- Langues de téléchargement par défaut: anglais
- Options: langue de sélection automatique, famille de police, taille, synchronisation (avancer / reculer)
- Chargement: Lecteur → Source → Charger depuis un fichier, Charger depuis internet
- Recherche de sous-titres: Audio et sous-titres → Sous-titres → Options → Télécharger les sous-titres; sélection par fichier; recherche selon les métadonnées du titre
- Sous-titres: intégrés, externes, ASS, DVD, télétexte, sous-titres codés
- Pistes: audio multiples, sous-titres multiples
- Sous-titres: SRT, SSA / ASS (style limité), TTML, VTT, DVB
- Chargement de sous-titres: appui long sur l'ouverture de fichier, dossier vidéo racine, détection par même nom (video.mkv → video.srt), détection HTTP / HTTPS
- Recherche de sous-titres en ligne: manuelle, automatique quand la langue manque, correspondance par hash du fichier, OpenSubtitles et autres
- Traduction automatique des sous-titres: quand aucun sous-titre dans la langue n'existe
- Recherche de sous-titres: plusieurs sources
- Formats:.srt /.ass /.vtt
- Options malentendants
- Sous-titres: langue par défaut en.*,.*-orig; convertir ass / lrc / srt / vtt; automatiques / traduits; intégrer; conserver
- MediaPreference: alliance: null; alliancePatterns: null; resolution: null; fallbackResolutions: [2160p, 1440p, 1080p, 720p] par défaut; subtitleLanguageId: null; fallbackSubtitleLanguageIds: [Chinois simplifié, Chinois traditionnel]; showWithoutSubtitle: off, défaut false; mediaSourceId: null; fallbackMediaSourceIds: null
- Écran: Langues préférées (liste séparée par virgules, défaut: vide); Liste blanche (défaut: vide); Liste noire (défaut: vide); Sous-titres sur les barres noires (défaut: non); Inclure les polices système (défaut: non)
- Dans le lecteur: Police (défaut: Sans Serif); Taille (défaut: 55); Échelle (défaut: 1.0); Épaisseur de bordure (défaut: 3); Gras (défaut: non); Italique (défaut: non); Couleur du texte (défaut: blanc); Couleur de bordure (défaut: noir); Style de bordure (Contour et ombre / Boîte opaque / Boîte de fond; défaut: Contour et ombre); Décalage d'ombre (défaut: 0); Couleur de fond (défaut: transparent); Justification (Gauche / Centre / Droite / Auto; défaut: Auto); Position (défaut: 100); Remplacement ASS (Non / Oui / Échelle / Forcer / Retirer; défaut: Non); Délai (défaut: 0); Vitesse (défaut: 1.0); Délai secondaire (défaut: 0); Sous-titres sur capture d'écran (défaut: non)
- Couleur de police: blanc / noir / rouge / orange / jaune / vert / cyan / bleu / violet — défaut: blanc
- Opacité du fond: curseur `0`–`1` — défaut: `0.5`
- Alignement du texte: justifié / gauche / droite / centré — défaut: centré
- Graisse de police: Normale / Grasse — défaut: Grasse (`bold`)
- Police de sous-titres par défaut: polices installées sur l'OS — défaut: Roboto Medium (vide = défaut)
- Trouver les polices de sous-titres manquantes: on / off — défaut: on (`true`)
- Rendu rapide des sous-titres (désactiver le flou): on / off — défaut: Android on, sinon off
- Limite de résolution du rendu des sous-titres: Aucune (`0`) / `1440p` / `1080p` / `720p` / `480p` — défaut: Android `720`, sinon `0`
- Langue de sous-titres préférée: Aucune (``) / `eng` / `jpn` / `chi` / `por` / `spa` / `ger` / `pol` / `cze` / `dan` / `gre` / `fin` / `fre` / `hun` / `ita` / `kor` / `dut` / `nor` / `rum` / `rus` / `slo` / `swe` / `ara` / `idn` — défaut: `eng`
- Raccourcis clavier (personnalisables, éditeur par glisser-déposer): Capture d'écran, Statistiques, Détails « En cours », Raccourcis, Lecture / Pause, Épisode suivant, Épisode précédent, Débandage vidéo, Muet, Image dans l'image, Plein écran, Saut intro / 90 s, Ajuster vidéo, Cast, Cycle sous-titres, Boost volume, Volume + / −, Vitesse − / + / réinitialiser, Délai sous-titres − / +
- Lecteur interne — Sous-titres: Langue des sous-titres par défaut: toutes les locales supportées, défaut `en`; Activer les sous-titres: oui/non, défaut oui; Activer libass (rendu des sous-titres natif): oui/non, défaut oui
- Panneau de réglages en lecture: Sections: Qualité vidéo (une ligne par qualité disponible), Vidéo / Audio (choix des pistes), Vidéo / Sous-titres (choix des pistes), Apparence (sous-titres), Chapitres (marques avec temps), Vitesse de lecture, Filtres vidéo, Ajustement vidéo, Lecture automatique de l'épisode suivant, Shaders, Statistiques, Boutons personnalisés; Vitesse: 0,25 / 0,5 / 0,75 / 1,0 / 1,25 / 1,50 / 1,75 / 2,0; Ajustement vidéo: Contenir, Couvrir, Remplir, Adapter à la hauteur, Adapter à la largeur, Réduire, Aucun; Filtres vidéo (chacun −100 à +100, 0 = neutre): Luminosité, Contraste, Saturation, Gamma, Teinte; Gamma indisponible en sortie logicielle; Shaders (préréglages GLSL): Anime4K Mode A (Rapide), Mode B (Rapide), Mode C (Rapide), Mode A+A (Rapide), Mode B+B (Rapide), Mode C+A (Rapide), Mode A (HQ), Mode B (HQ), Mode C (HQ), Mode A+A (HQ), Mode B+B (HQ), Mode C+A (HQ), AMD FSR, Luma Upscaling, Qualcomm Snapdragon GSR, NVIDIA Image Scaling, Effacer les shaders GLSL; Statistiques: Afficher les statistiques, Page 1, Page 2, Page 3, Page 4, Page 5; Lecture automatique de l'épisode suivant: oui/non; Présentation: feuille basale en portrait, panneau latéral en paysage (largeur ≥ 600); menu popup ancré sur bureau
- Apparence des sous-titres: Aperçu en direct du texte; Police: Taille: pas de ±1 pt, défaut 45 pt; Gras: oui/non, défaut oui; Italique: oui/non, défaut non; Couleur (texte / bordure / fond): préréglages Blanc, Jaune, Cyan, Vert, Orange, Noir + curseurs RVBA 0–255 par canal + Réinitialiser; Défauts: texte blanc opaque (255, 255, 255, 255), bordure noire opaque (255, 0, 0, 0), fond transparent (0, 0, 0, 0); Remplacer les sous-titres ASS (si libass): oui/non, défaut non; quand il est actif, le style ci-dessus s'applique; sinon il est grisé
- Dossiers locaux: Dossier local par défaut (celui de l'app) + dossiers ajoutés (nom + chemin, supprimables); Ajouter un dossier local; Réanalyser tous les dossiers locaux maintenant; Structure attendue: `NomManga/cover.jpg` + `Chapitre1/Page1.jpg|jpeg|png|webp`, `Chapitre2.cbz`, `Chapitre3.zip`, `Chapitre4.cbt`, `Chapitre5.tar`; `NomAnime/cover.jpg` + `Episode1.mp4`, `Episode1_subtitles/en.srt|de.srt`, `Episode2.mov`, `Episode3.avi`, `Episode4.flv`, `Episode5.wmv`, `Episode6.mpeg`, `Episode7.mkv`; `NomRoman/cover.jpg` + `NomRoman.epub`; Demander la destination du téléchargement: oui/non, défaut oui
- 8 sous-écrans: Lecteur interne, Gestes, Décodeur, Sous-titres, Audio, Boutons personnalisés, Éditeur de scripts, Avancé
- Réglages: Langages préférés: codes de langue séparés par des virgules (2–3 lettres), validation des codes; Liste blanche: première piste contenant un mot de la liste (séparés par des virgules); Liste noire: exclut toute piste contenant un mot de la liste (séparés par des virgules); Afficher les sous-titres sur les barres noires quand c'est possible: oui/non, défaut non; Inclure les polices système: oui/non, défaut non
- Panneau sous-titres en lecture — Typographie: Gras: oui/non, défaut non; Italique: oui/non, défaut non; Justification: Gauche / Centre / Droite / Auto (défaut Auto); Police: liste des polices, défaut « Sans Serif »; Taille de police: curseur 1–100, défaut 55; Style de bordure: Contour et ombre (défaut) / Boîte opaque / Boîte de fond; Taille de bordure: curseur 0–100, défaut 3; Décalage de l'ombre: curseur 0–100, défaut 0
- Sous-titres Cast: Taille de police: défaut 20; Couleur du texte: défaut blanc; Couleur de fond: défaut transparent; Rayon de l'ombre: défaut 2; Famille de police: SANS_SERIF (défaut) / SERIF / MONOSPACE / CURSIVE; Style de bordure: NONE (défaut) / autres styles

## Sources / Extensions / Parcourir

- Nom: SubSource
- Préfixe id: subsource
- requiresLogin: false
- imdbId obligatoire — si nul: retour nul — Only supports Imdb Id search for now
- langue: nom anglais depuis le tag (fromTagToEnglishLanguageName)
- Étape 1: POST $/search — includeSeasons=false, limit=15, query=imdbId, signal={}
- Cache: 120 minutes
- Étape 2: GET $APIURL + link du premier résultat
- Filtre: releaseType != trailer, language == langue demandée (insensible à la casse)
- Séries: filtre local sur le nom d'épisode (l'API n'a pas de filtre episode ni langue)
- Champs sous-titre retournés
- id, uploadedAt, language, rating, uploadedBy, releaseInfo, commentary, files, size, downloads, comments, productionType, releaseType, episode, hearingImpaired, foreignParts, framerate, preview, userUploaded, downloadToken
- language, releaseType, releaseInfo, uploadDate, hearingImpaired, caption, rating, uploaderId, uploaderDisplayname, uploaderBadges, link, productionType, lastSubtitle
- Recherche documentée côté fournisseur (hors )
- WebVTT — TEXT_VTT — WebvttParser
- SRT — APPLICATION_SUBRIP — SubripParser
- SSA / ASS — TEXT_SSA — SsaParser
- TTML — APPLICATION_TTML — TtmlParser
- MP4WebVTT — APPLICATION_MP4VTT — Mp4WebvttParser
- TX3G — APPLICATION_TX3G — Tx3gParser
- DVB — APPLICATION_DVBSUBS — DvbParser
- PGS — APPLICATION_PGS — PgsParser
- Détection: analyse du contenu, repli sur le type MIME
- Détection automatique de l'encodage: bibliothèque UniversalDetector
- Spécification manuelle de l'encodage dans les réglages si la détection automatique échoue
- Suppression de publicité (bloat removal): textes publicitaires courants, ex. OpenSubtitles
- Formatage: majuscules, gras, italique appliqués à tout le texte
- Alignement: détection et application de l'alignement du fichier
- Chemin: Réglages → Lecteur → Sous-titres
- SaveCaptionStyle: toutes les options d'apparence des sous-titres
- Polices intégrées: Google Sans, Netflix Sans, Ubuntu, Comic Sans, etc.
- Sélection automatique
- Auto-Select Language: sélection automatique selon la langue préférée
- Download Languages: langues à télécharger en téléchargement automatique
- Auto-Select Language → None (option citée dans la doc)

## IA

- Traduction IA des sous-titres: voir §8.2
- Génération de sous-titres par la parole (Whisper): expérimental, fournisseurs cloud ou hors-ligne
- Recherche de sous-titres: traduction IA des sous-titres (Gemini, DeepL, OpenAI-compatible, Google Translate, Google Traduction gratuite)

## Outils de recherche

- Recherche de paroles en ligne: LRCLIB (+ sources locales/embarquées); qualité d'horodatage: Word-synced, Partly word-synced, Line-synced, Plain text
- Recherche dans les réglages du lecteur: même recherche, écrans indexés: Lecteur interne, Gestes, Décodeur, Sous-titres, Audio, Avancé
- Recherche de sous-titres en ligne: recherche en ligne, sélection auto par langue
- Recherche de sous-titres en ligne: langue préférée + traduction auto (§6)
- SubtitleHub (6 sources agrégées)
- Champ de recherche de sous-titres en ligne modifiable
- Recherche de paroles: Genius
- Partage: paroles
- Recherche de paroles: NetEase Cloud Music, Musixmatch, LRCLIB, Spicy Lyrics, Apple Music (connexion requise)
- Paroles mot à mot: NetEase Cloud Music, Kugou, QQ Music
- Détection: média en cours, paroles synchronisées flottantes
- Recherche de paroles: par auteur, titre, quelques mots de la chanson

## Danmaku / Commentaires en surimpression

- pauseVideoOnEditDanmaku: on, défaut true
- DanmakuSettings: useGlobal: null; sendColor: `0xFFFFFF` (blanc); sendLocation: NORMAL (défaut)
- Affichage: Position: Top, Floating (défilement), Bottom (interrupteurs); Display Area: 0.25–1.0; Font Size: échelle 0.4–2.0; Speed: 0.5–2.0; Opacity: 0.2–1.0; Style: NORMAL, OUTLINED; Color: danmaku colorés on/off; Regex Filters: interrupteur principal + gestion des filtres
- Sources danmaku: serveur danmaku public + sources réseau; filtrage cloud
- MediaCacheSettings: enabled: off, défaut false; maxCountPerSubject: 1; mostRecentOnly: off, défaut false; mostRecentCount: 8; saveDir: null; danmakuCacheStrategy: DON_NOT_CACHE, CACHE_ON_COLLECTION_DOING_MEDIA_PLAY, CACHE_ON_MEDIA_CACHE (défaut)

# Compléments (présents dans les autres fichiers, absents du rapport unique)

## Sous-titres

- **Panneau réglages sous-titres** ; **panneau délai sous-titres**
| Aperçu sous-titres en direct | dans réglages lecteur | — |
| Sélection auto sous-titres | par langue, visible | — |
| Pistes sous-titres / audio | liste, choix, pistes externes, sous-titres désactivés | — |
- Zangetsu — `online subtitle search`, `automatic subtitle downloads`, `subtitle timing`, `subtitle translation controls`
| Échelle par fenêtre, délai, vitesse, « voix entendue / texte vu »  | libellés de panneau lecteur | — |
| Sous-titres secondaires | primaire + secondaire avec auto-offset anti-chevauchement, modes ASS override Smart force/scale  ; désactivation explicite : possibilité de couper les sous-titres directement sans parcourir toutes les pistes  | — |
| TMDB | recherche média + saisons/épisodes pour sous-titres  | — |
| Recherche « plus intelligente »  | Meilleure précision pour séries et films ; erreurs explicites (clé manquante/invalide, limite de débit, erreur réseau, aucun résultat) ; le champ clé API est en haut de la section Recherche de sous-titres | — |
| SubtitleHub  | Absent (vérifié) — sources en ligne : Wyzie (agrégateur) et SubDL uniquement | — |
| Endpoint de traduction intégrée | URL | ` |
| Clé API traduction intégrée | — | « » |
| Modèle de traduction intégrée | — (vide = défaut du fournisseur) | « » |
| Modèle STT / langue STT | — | « » |

## Langues

- CloudStream sous-titres : `Auto-Select Language` — langues + None

## Repos GitHub utilisés

- RyanYuuki/AnymeX
- salmanbappi/AniZen
- Riteshp2001/playerRx
- ZHINFINITY/Player-infinity
- playerRex/REX-Player
- Zain-Imam/just-player-pro
- `recloudstream/cloudstream`
- `aayush2622/Dartotsu`
- `brahmkshatriya/saikou`, `rebelonion/Dantotsu`

## CloudStream

- Charger depuis le fournisseur — listé automatiquement quand disponible

## OpenSubtitles

  - GET /infos/formats — formats
  - GET /infos/languages — langues
  - GET /infos/user — utilisateur authentifié
  - GET /ai/translate/{correlation_id} — statut traduction IA

## SubDL

  - subtitles[].framerate : code (0 = défaut / inconnu)
  - subtitles[].fps : ex. 23.976, ou null
  - subtitles[].unpack_files (si unpack=1) : file_n_id, name, release_name, season, episode, language, hi, format, size, md5, url

## SubSource

  - GET /movies/search — recherche de titre
  - Retail
  - Forced

## Wyzie

  - Utiliser url de /search telle quelle + options de téléchargement ; tok chiffré cache la clé, valable 60 jours, ouvre seulement ce fichier
  - Toutes les clés, clés navigateur-safe exclues ; 1 requête par appel ; cache 30 jours (titre, épisode, langue cible)
  - GET /translate?id=<tt/tmdb>&target=<langue>&key=<clé> — target : nom (Spanish, Japanese, Portuguese (Brazil)) ou code (es, ja, pt-BR)

## Players

- playerRx v1.3.7 : endpoints TMDB corrigés pour inclure l'authentification par clé API

## Aniyomi

- Recherche de sous-titres en ligne intégrée : non documentée — demande de fonctionnalité #142 (recherche par nom d'anime, saison, épisode, ex. OpenSubtitles, téléchargement puis lecture) — non implémentée dans les sources consultées

## Zangetsu

  - Sous-titres des addons Stremio utilisables
  - Style et position des sous-titres ; taille et position supplémentaires ; contours réels des sous-titres
  - Sous-titres conservés après réouverture d'un épisode ; contours conservés après recherche

## Just Player Pro

- Addons de sous-titres Stremio personnalisés : jusqu'à 5 — addon 1 pré-rempli avec l'addon officiel OpenSubtitles

## BetaSeries

  - GET /subtitles/show — sous-titres d'une série donnée
  - GET /subtitles/last — derniers sous-titres récupérés
  - GET /episodes/search — détails d'épisode par ID série, URL, numéro d'épisode, ou sous-titres
  - GET /episodes/scraper?file=<nom de fichier> — scraper d'épisode

## Subs.ro / SubX

- SubX Player (application distincte, Play Store) :
  - Génération IA de sous-titres hors ligne, traduction en 130+ langues, sous-titres doubles
  - Liste de sous-titres, recherche par sous-titre, export Anki

## Non trouvé dans les sources consultées

- Aucune intégration documentée de Jimaku, BetaSeries, Subs.ro ou SubX dans CloudStream, AnyMex, Dartotsu, Zangetsu, Aniyomi, AniZen
- Aucun paramètre all / human only / ai only nommé tel quel dans les apps consultées — équivalents documentés :
- Aucune liste documentée des 6 sources de SubtitleHub dans les README consultés
- Aucun fournisseur nommé pour la recherche en ligne de AnyMex, Dartotsu, Zangetsu dans les sources consultées

## AniList

- Saikou (nouveau, shinsaikou) : score selon le système choisi sur AniList
- Dantotsu : SCORE, suffixe « / 10 »
- Saikou : 100 points, 10 points ou 5 étoiles (selon réglage AniList)
- AnymeX : OAuth2 via le point d'autorisation officiel AniList
- Zangetsu : Settings → Connections → Connect ; TV : QR code à scanner (avec l'app Zangetsu, ou navigateur du téléphone)
- Saikou : connexion AniList valable 1 an, non renouvelable, nouvelle connexion demandée après 1 an
- AniZen : correctif expiration du token AniList (v0.5.219)
- Dantotsu / Saikou : synchronisation anime et manga en temps réel avec AniList
- Zangetsu : scrobble auto pendant le visionnage ; mode Incognito : pause historique, scrobble et présence Discord
- AnymeX : listes, notes, progression et statut de planification synchronisés dans les deux sens quand l'API le permet
- CloudStream, Aniyomi, Mihon, Tachiyomi, Komikku, Saikou, Dantotsu, Dartotsu, AnymeX, Zangetsu, AniZen, Mangayomi, Animetail, Anikku
- `aniyomiorg/aniyomi`
- `rebelonion/Dantotsu`, `aayush2622/Dartotsu`
- `RyanYuuki/AnymeX` (fork `Neoniq/AnymeX`)
- `Spyou/Zangetsu`
- `salmanbappi/AniZen`
- `brahmkshatriya/saikou`

## MyAnimeList (MAL)

- Dantotsu : mêmes statuts AniList (PLANNING, CURRENT / WATCHING / READING, COMPLETED, REPEATING / RE-WATCHING / RE-READING, PAUSED, DROPPED)
- AniZen : mise à jour auto du statut : Plan to Watch → Watching → Completed → On Hold / Dropped, selon l'activité, configurable
- Dantotsu : SCORE, « / 10 »
- Mihon / Aniyomi : OAuth2 avec PKCE, API MAL v2 (`api.myanimelist.net/v2`), access token + refresh token
- AnymeX : OAuth2 sécurisé PKCE
- Zangetsu : Settings → Connections → Connect ; TV : QR code
- Komikku : bidirectionnelle optionnelle
- Saikou : « Compare with MyAnimeList » : comparaison entrée par entrée, choix du côté à garder, rien ne change avant confirmation ; comparaison disponible pour MAL uniquement
- Zangetsu : scrobble auto ; mode Incognito : pause historique et scrobble
- Dantotsu : import d'une liste MAL / Kitsu vers AniList : export XML via outil externe, puis import
- CloudStream : limite de recherche `MAL_MAX_SEARCH_LIMIT = 25` (max 100 selon API MAL v2)
- `recloudstream/cloudstream` — `MALApi.kt` v4.9.0, `SyncAPI.kt`, `AccountManager.kt`

## Kitsu

- Dantotsu : PLANNING, CURRENT / WATCHING / READING, COMPLETED, REPEATING, PAUSED, DROPPED
- CloudStream : limite de recherche `KITSU_MAX_SEARCH_LIMIT = 20`
- `recloudstream/cloudstream` — `KitsuApi.kt` v4.9.0

## Simkl

- Mihon / Aniyomi : Simkl listé comme tracker supporté (anime)
- Dartotsu : listes Simkl : anime, séries et films, avec puces de type ; lignes d'accueil Simkl séparées anime / films et séries
- Zangetsu : suivi Simkl en direct amélioré (v2.3.6)
- AniZen : correctif synchro Simkl « last-watched » (v0.5.219)
- Dartotsu : progression des séries Simkl, nombre de saisons compté à partir de la précédente
- AnymeX : connexion Simkl via API officielle ; demande #499 : synchro Simkl des animes regardés via AniList / MAL, fermée comme terminée dans #502 (25 juil. 2026)
- Zangetsu : scrobble auto ; suivi Simkl en direct ; mode Incognito : pause scrobble
- Dartotsu : synchro anime entre Trakt et Simkl ; la synchro peut supprimer ce que le service principal n'a pas ; Simkl termine les entrées et garde les titres anglais ; interrupteurs de synchro par service dans le sélecteur de service principal
- AnymeX : AniList, MAL et Simkl traités comme services de premier rang, synchro bidirectionnelle quand l'API le permet
- `RyanYuuki/AnymeX` — issue #499, #502
- `Spyou/Zangetsu`, `salmanbappi/AniZen`

## Trakt

- Dartotsu (v1.2.2) : intégration tracker Trakt, listes et abonnés Trakt, synchro anime entre Trakt et Simkl
- Dartotsu : auth Trakt avec PKCE (#184)
- Mangayomi, Dartotsu, Animetail (cité comme supportant Trakt)
- `aayush2622/Dartotsu` — releases v1.2.2

## Bangumi

- Données de volumes conservées ; fusion des mises à jour de progression pour le même livre dans une courte fenêtre

## Comick

- Saikou : Reading, Completed, On hold, Dropped, Plan to read
- Saikou : 0 à 10
- Saikou : More > Settings > Tracking > Sign in ; sens unique, Saikou → trackers
- Docs Saikou : `shinsaikou.com/docs/tracking`

## Tracker local (sans compte)

- Suivi local sans dépendre des services externes ; dialogue de statut et de score
- `salmanbappi/AniZen` — releases v0.5.221

## Anizen (homonyme iOS, à distinguer)

- Anizen iOS : app de suivi de bibliothèque avec comptes Kitsu ou AniList, gratuite, propriétaire, iPhone / iPad, signalée introuvable sur l'App Store
- AniZen Android (`salmanbappi/AniZen`) : 5 trackers fonctionnels : MAL, AniList, Kitsu, Shikimori, Simkl ; suivi local ; mise à jour auto du statut configurable
