# Recherche de sous-titres — apps anime / vidéo Android open-source et players

## Repos GitHub utilisés
- recloudstream/cloudstream
- RyanYuuki/AnymeX
- aayush2622/Dartotsu
- Spyou/Zangetsu
- aniyomiorg/aniyomi
- salmanbappi/AniZen
- Riteshp2001/playerRx
- ZHINFINITY/Player-infinity
- playerRex/REX-Player
- Zain-Imam/just-player-pro

## 1. CloudStream — recloudstream/cloudstream

### Fournisseurs de sous-titres intégrés
- OpenSubtitles
- Addic7ed
- SubDL
- SubSource
- Index subtitles — subscene.cyou — not stable (doc officielle)

### Sources de sous-titres dans le lecteur
- Charger depuis le fournisseur — listé automatiquement quand disponible
- Charger depuis un fichier — fichier manuel sur l'appareil
- Charger depuis Internet — OpenSubtitles (connexion requise), Addic7ed, Index subtitles

### OpenSubtitles — dans CloudStream
- Nom : OpenSubtitles
- Préfixe id : opensubtitles
- Hôte : https://api.opensubtitles.com/api/v1
- Connexion in-app : oui
- Identifiants requis : nom d'utilisateur + mot de passe
- Création de compte : https://www.opensubtitles.com/en/users/sign_up
- Chemin réglage : Réglages → Compte → OpenSubtitles → Connexion nom d'utilisateur + mot de passe
- Clé API : en-tête Api-Key (clé intégrée à l'app)
- User-Agent : Cloudstream3 v0.2
- Authentification : POST $HOST/login — username + password — jeton JWT — durée de validité 24 h
- Téléchargement : POST $HOST/download — Authorization Bearer <jeton> — file_id
- Recherche :
  - imdb_id : si imdbId > 0 — `$HOST/subtitles?imdb_id=<id sans tt>&languages=<tag>`
  - sinon : `$HOST/subtitles?query=<texte>&languages=<tag>`
  - episode_number : `&episode_number=<n>` si > 0
  - season_number : `&season_number=<n>` si > 0
  - year : `&year=<n>` si > 0
  - languages : tag OpenSubtitles converti depuis le code langue (fromCodeToOpenSubtitlesTag)
- Résultat retourné :
  - name : filename, sinon movieName, title, parentTitle, release, query
  - lang : tag IETF (fromCodeToLangTagIETF)
  - data : fileId
  - type : TvSeries si seasonNumber > 0, sinon Movie
  - source : OpenSubtitles
  - epNumber, seasonNumber, year
  - isHearingImpaired : attributes.hearing_impaired
- Limite : 429 — cooldown 30 000 ms — message Too many requests

### SubDL — dans CloudStream
- Nom : SubDL
- Préfixe id : subdl
- Hôte : https://api.subdl.com
- Endpoint : https://api.subdl.com/api/v1/subtitles
- Connexion in-app : oui
- Identifiants requis : e-mail + mot de passe
- requiresLogin : true
- Connexion : POST login e-mail + password — réponse apiKey — AuthToken accessToken = apiKey, payload = e-mail
- Recherche :
  - query : query.query (texte)
  - epNumber : query.epNumber, défaut 0
  - seasonNumber : query.seasonNumber, défaut 0
  - year : query.year, défaut 0
  - lang : code SubDL (langTagIETF2subdl), sinon query.lang
  - imdb_id : `&imdb_id=<id>` si imdbId non nul
  - tmdb_id : `&tmdb_id=<id>` si tmdbId non nul
  - sinon : `film_name=<queryText>&languages=<lang>`
  - episode_number : `&episode_number=<n>` si > 0
  - season_number : `&season_number=<n>` si > 0
  - year : `&year=<n>` si > 0

### SubSource — dans CloudStream
- Nom : SubSource
- Préfixe id : subsource
- Hôte : https://api.subsource.net/v1
- requiresLogin : false
- Recherche :
  - imdbId obligatoire — si nul : retour nul — Only supports Imdb Id search for now
  - langue : nom anglais depuis le tag (fromTagToEnglishLanguageName)
  - type : TvSeries si seasonNumber > 0, sinon Movie
  - Étape 1 : POST $APIURL/movie/search — includeSeasons=false, limit=15, query=imdbId, signal={}
  - Cache : 120 minutes
  - Étape 2 : GET $APIURL + link du premier résultat
  - Filtre : releaseType != trailer, language == langue demandée (insensible à la casse)
  - Séries : filtre local sur le nom d'épisode (l'API n'a pas de filtre episode ni langue)
- Champs sous-titre retournés :
  - id, uploadedAt, language, rating, uploadedBy, releaseInfo, commentary, files, size, downloads, comments, productionType, releaseType, episode, hearingImpaired, foreignParts, framerate, preview, userUploaded, downloadToken
  - language, releaseType, releaseInfo, uploadDate, hearingImpaired, caption, rating, uploaderId, uploaderDisplayname, uploaderBadges, link, productionType, lastSubtitle

### Addic7ed — dans CloudStream
- Nom : Addic7ed
- Fournisseur de sous-titres listé dans AccountManager / subtitleProviders
- Recherche documentée côté fournisseur (hors CloudStream) :
  - Séries : recherche show id via shows.php, puis ajax_loadShow.php pour la saison demandée
  - Films : résolution movie id via search.php?search=<titre>, puis page movie/<id>
  - Paramètres : série, saison, épisode, année, langue
  - Langue par défaut : 1 (anglais) — identifiant de langue Addic7ed ou locale
  - Sous-titres incomplets (pourcentage) : ignorés
  - Authentification : nom d'utilisateur + mot de passe ou cookies — VIP possible

### Formats décodés — CloudStream
- WebVTT — TEXT_VTT — WebvttParser
- SRT — APPLICATION_SUBRIP — SubripParser
- SSA / ASS — TEXT_SSA — SsaParser
- TTML — APPLICATION_TTML — TtmlParser
- MP4WebVTT — APPLICATION_MP4VTT — Mp4WebvttParser
- TX3G — APPLICATION_TX3G — Tx3gParser
- DVB — APPLICATION_DVBSUBS — DvbParser
- PGS — APPLICATION_PGS — PgsParser
- Détection : analyse du contenu, repli sur le type MIME

### Encodage — CloudStream
- Détection automatique de l'encodage : bibliothèque UniversalDetector
- Spécification manuelle de l'encodage dans les réglages si la détection automatique échoue

### Traitement du texte — CloudStream
- Suppression de publicité (bloat removal) : textes publicitaires courants, ex. OpenSubtitles
- Formatage : majuscules, gras, italique appliqués à tout le texte
- Alignement : détection et application de l'alignement du fichier

### Style et sélection — CloudStream
- Chemin : Réglages → Lecteur → Sous-titres
- SaveCaptionStyle : toutes les options d'apparence des sous-titres
- Polices intégrées : Google Sans, Netflix Sans, Ubuntu, Comic Sans, etc.
- Sélection automatique :
  - Auto-Select Language : sélection automatique selon la langue préférée
  - Download Languages : langues à télécharger en téléchargement automatique
  - Auto-Select Language → None (option citée dans la doc)
- Synchronisation : Lecteur vidéo → Sync Subtitles → délai positif ou négatif

## 2. OpenSubtitles — API v1 (général)

- Base : https://api.opensubtitles.com/api/v1
- Endpoints :
  - GET /subtitles — recherche
  - POST /login — authentification
  - POST /logout
  - POST /download — téléchargement
  - GET /infos/formats — formats
  - GET /infos/languages — langues
  - GET /infos/user — utilisateur authentifié
  - GET /ai/translate/{correlation_id} — statut traduction IA
  - POST /ai-translation — traduction IA
- Authentification :
  - En-tête Api-Key obligatoire pour toutes les requêtes
  - Jeton JWT via /login, en-tête Authorization Bearer
  - En-tête User-Agent obligatoire, format AppName vVersion
  - Clé API : créée dans le profil / section API Consumers
- Paramètres GET /subtitles :
  - query : titre film / épisode
  - imdb_id : ex. tt1375666 / nombre sans tt selon client
  - tmdb_id : ex. 27205
  - parent_imdb_id : série parente
  - parent_tmdb_id : série parente
  - season_number
  - episode_number
  - year
  - languages : codes ISO 639-2B séparés par virgules, ex. en,es,fr
  - moviehash : hash fichier vidéo
  - movieHashMatch
  - type : movie, episode
  - hearing_impaired : exclude, include, only
  - ai_translated : exclude, include, only
  - machine_translated : exclude, include, only
  - foreign_parts_only : exclude, include, only
  - trusted_sources : exclude, include, only
  - order_by : language, download_count, new, rating
  - id, uploaderId
- Champs résultat :
  - subtitle_id, language, release, url, files, file_id, file_name
  - hearing_impaired : booléen
  - hd : booléen
  - fps
  - from_trusted : booléen
  - foreign_parts_only : booléen
  - ai_translated : booléen
  - machine_translated : booléen
  - download_count, new_download_count
- Ancienne API XML-RPC OpenSubtitles.org :
  - Arrêt définitif annoncé 29 janvier 2026 pour les apps tierces
  - Anciens paramètres : sublanguageid, hash, filesize, filename, season, episode, extensions (srt, vtt par défaut), limit (best, all, nombre), imdbid, fps, query, gzip, highdefinition, hearingimpaired, moviereleasename, movieaka, moviefps, movieframes, movietimems, automatictranslation, subauthorcomment, subtranslator, foreignpartsonly
- Limites : téléchargements plafonnés — 20/jour gratuit, 1000 VIP (cité côté client Go subapi)

## 3. SubDL — API officielle

- Endpoint : https://api.subdl.com/api/v1/subtitles
- Méthode : GET
- Clé API : gratuite depuis le panneau de compte SubDL
- Paramètres :
  - api_key : obligatoire + au moins un paramètre de recherche (film_name, file_name, sd_id, imdb_id, tmdb_id)
  - film_name : recherche texte par nom de film
  - file_name : recherche par nom de fichier
  - sd_id : recherche par ID SubDL
  - imdb_id : recherche par ID IMDb
  - tmdb_id : recherche par ID TMDB
  - type : movie, tv
  - season_number : séries
  - episode_number : séries
  - year : année de sortie
  - languages : codes séparés par virgules, ex. EN,FR
  - subs_per_page : défaut 10, maximum 30
  - comment : comment=1 — inclure le commentaire d'auteur
  - releases : releases=1 — inclure la liste des releases
  - hi : hi=1 — malentendants seulement ; hi=0 — non malentendants seulement ; absent — les deux ; champ hi présent dans tous les cas
  - unpack : unpack=1 — inclure les fichiers épisode individuels des packs saison complète
- Réponse :
  - subtitles[].framerate : code (0 = défaut / inconnu)
  - subtitles[].fps : ex. 23.976, ou null
  - subtitles[].unpack_files (si unpack=1) : file_n_id, name, release_name, season, episode, language, hi, format, size, md5, url
- Téléchargement : URL de la réponse ajoutée à dl.subdl.com — ex. https://dl.subdl.com/subtitle/3197651-3213944.zip
- Authentification téléchargement payant : paramètre api_key ou en-tête x-api-key
- Traduction IA Pro :
  - Utilisateurs payants avec quota de traduction — demander un sous-titre dans une langue inexistante
  - Endpoints IA (côté client Go subapi) : Translate (nID, targetLang, tone), Transcribe (mediaURL, lang), FilenameSearch (filename → match TMDB, bêta)
  - Traduction IA : 60 traductions / mois sur Plus et Pro (prix observés août 2026 : Plus 3 $/mois, Pro 5 $/mois ou 50 $/an ; Pro : API, 30 000 requêtes API / jour, 2 000 téléchargements / jour)

## 4. SubSource — API

- Site : https://subsource.net/
- Base API : https://api.subsource.net/api/v1 — documentation /api-docs
- Clé API : créée depuis l'onglet API du tableau de bord du compte
- Lancement : 2 mai 2024 — 2 900 000+ sous-titres, 118 langues, archive Subscene importée
- Endpoints :
  - GET /movies/search — recherche de titre
  - GET /subtitles — liste des sous-titres
  - GET /subtitles/{id}/download — téléchargement
- Recherche (côté client Bazarr+) :
  - Une requête par langue demandée
  - movieId, limit=100, saison + épisode si présents
  - Sous-titres forcés : retournés seulement pour les demandes de langue forcée
  - Malentendants : demande de langue malentendante requiert métadonnées malentendantes ou marqueurs de commentaire
  - Sans clé : HTTP 401 API key required (sonde 2026-05-29)
- Types de sous-titres (capture d'écran SubSource / Nuvio) :
  - Translated
  - Retail
  - Machine / AI
  - Forced
- Malentendants : hearing impairment = INCLUDE (option citée)
- Plateforme : APP (option citée)
- Production type : AI / Machine Translated — étiqueté sur la page du sous-titre
- Règle machine / IA : autorisé seulement si ≥ 1 semaine après la sortie, aucun sous-titre humain disponible, mention Machine Translated Subtitle, production type AI / Machine Translated, maximum 5 sous-titres machine-traduits / mois par utilisateur
- Page sous-titre : flags malentendants et foreign-parts quand définis par l'uploader

## 5. Wyzie — API de recherche de sous-titres

- Base : https://sub.wyzie.io
- Clé : obligatoire — gratuite sur sub.wyzie.io/redeem — 1 000 requêtes / jour en gratuit ; Pro 5 $ une fois pour 2 000 000 requêtes
- Coût : 1 requête par source exécutée pour une recherche, 1 par téléchargement
- Endpoint recherche : GET /search
- Paramètres /search :
  - id : TMDB ou IMDb — ex. tt3659388, 286217 — obligatoire sauf id anime
  - season, episode : saison + épisode TV — envoyer les deux
  - language : codes ISO 639-1 ou tags BCP 47 — ex. en,es, pt-BR, zh-TW, es-419 — language=fil retourne aussi tl natif
  - format : ex. srt,ass
  - hi : hi=true — malentendants seulement (sources sans marquage : aucun résultat) ; sinon malentendants en dernier
  - encoding : ex. utf-8,latin-1
  - source : ex. charlie,oscar — défaut charlie ; all — toutes les sources utilisables par la clé
  - release : noms de release / scène — ex. martian,1080p
  - file / fileName : filtres de nom de fichier — alias filename, fileName
  - origin : ex. WEB,BLURAY, DVD
  - key : clé API — obligatoire
  - refresh : refresh=true — ignorer le cache
  - page : numéro de page à partir de 1 — nécessite limit
  - limit : résultats par page, 1 à 200 — défaut : tous en une réponse
  - sort : downloads — plus téléchargés d'abord ; quality — meilleur rank d'abord
  - best : best=1 — un seul meilleur objet (jamais une ligne IA ; 404 si aucun utilisable ; 1 requête) ; best=file — le meilleur fichier lui-même (2 requêtes)
  - machine : machine=exclude — supprimer toutes les traductions machine avant pagination (fichiers fournisseur + lignes IA ; 404 si rien d'autre) ; défaut include ; autre valeur : 400
  - anilist, mal, anidb, kitsu : ids anime à la place de id — ex. /search?anilist=21&episode=5
  - video : nom de fichier vidéo — ex. Show.S01E02.1080p.WEB-DL.x264-NTb.mkv — score et tri, ne filtre pas
  - hash : hash film 16 caractères hex — ex. 8e245d9679d31e12 — sous-titres de ce fichier exact en premier (score 100)
  - legacy_codes : legacy_codes=1 — déprécié — anciens codes pb, zt, ze, zc, ea, sp
- IDs anime : mapping vers titre IMDb / TMDB ; episode seul mappe saison + épisode ; saison envoyée prioritaire ; en-tête X-Resolved-Id — ex. tt1234567:1:5 ; erreurs 404 Anime not found, 400 Invalid anime id
- Repli : rien sur la source par défaut → essai de toutes les sources autorisées (en-tête X-Sources-Widened) ; rien dans la langue mais quelque chose dans une autre → lignes de traduction IA
- Données retournées :
  - id, url (https://sub.wyzie.io/c/... avec tok chiffré), flagUrl, format, encoding, display, language (tag BCP 47), media, isHearingImpaired, source, release, releases, fileName, downloadCount, origin, matchedRelease, matchedFilter, ai, machine, match, quality, rank
  - isHearingImpaired : true pour SDH, aussi depuis noms de fichier [CC] ou -HI.
  - ai : true pour une traduction IA
  - machine : true pour traduction machine — flag fournisseur, fichier quebec non anglais, crédit dans release / nom de fichier, vérification de fichier ; toujours true sur les lignes IA
  - match / quality / rank : score 0 à 100 + reasons / flags
  - match reasons : hash, group, source, resolution, codec, edition, episode, season_pack, source_close, codec_close, edition_mismatch, wrong_season, wrong_episode
  - quality flags (baissent le score) : too_few_cues, overlapping_cues, bad_timing, leftover_ads, wrong_language, machine_translated, encoding_problems ; hearing_impaired_tags : note seulement, sans changement de score
  - rank reasons : image_format (pas un format texte SRT, WebVTT, ASS), sdh, not_sdh, machine_translated, unreliable_source, language_variant (ex. portugais brésilien pour pt), release_match, release_partial, release_mismatch, hash, quality, extra_file (-30 : chanson, bande-annonce, langue des signes)
  - Tri par défaut : ordre rank, traductions machine et français québécois en dernier ; avec video ou hash : release la plus proche d'abord
- Téléchargement :
  - Utiliser url de /search telle quelle + options de téléchargement ; tok chiffré cache la clé, valable 60 jours, ouvre seulement ce fichier
  - Options :
    - to : srt, vtt, ass, sub, sbv, ttml, txt, json — défaut format du fichier ; vtt pour <track> navigateur ; dfxp = alias de ttml ; sub (MicroDVD) utilise fps, sinon 25
    - offset : décalage en secondes — ex. -1.5
    - fps : correction de dérive — ex. 25:23.976 — SUBTITLE_FPS:VIDEO_FPS
    - plain : plain=1 — retire le style ({\an8}, <font>), lignes vides et répétées, tri par temps, petits chevauchements
    - shift : ex. -1500ms, +2.5s, 01:02.500 — plage ± 3 600 secondes
    - lines : max caractères par ligne, 10 à 100
    - reflow : reflow=1 — identique à lines=42
    - maxlines : lignes par repère, 1 à 3, défaut 2
    - mindur : durée minimale à l'écran, 0.2 à 10 secondes
    - sdh : sdh=strip — retire texte malentendant [DOOR SLAMS], (sighs), étiquettes JOHN:, notes courtes, ♪ / # paroles
    - clean : clean=1 — masque grossièretés fortes, première lettre conservée (f***) — anglais seulement
    - dual : dual=ja — deuxième langue (ISO 639-1) sous chaque ligne, sur le timing du fichier — 1 requête supplémentaire si trouvée
    - Pro seulement : sdh, clean, dual
  - En-têtes : X-Subtitle-Transforms, X-Ads-Removed, X-Cache (HIT / MISS)
  - Répétition gratuite : même clé + même sous-titre dans 6 h, options non encore servies — X-Wyzie-Cost: 0 — maximum 20 répétitions gratuites par sous-titre par fenêtre
- Téléchargement en un appel : GET /download — exécute /search (langue par défaut en) et retourne le meilleur fichier — 2 requêtes ; préfère SRT, WebVTT, ASS (sauf format défini) et fichiers sans texte malentendant (sauf hi=true) ; en-têtes X-Subtitle-Release, X-Subtitle-Source, X-Subtitle-Language, X-Subtitle-Url
- Recherche par lot : POST /search/batch — jusqu'à 50 recherches — items = ids ou objets de paramètres /search (id requis) ; champs de niveau supérieur (language, format, source, hi, best, autres) = défauts ; best=true — un subtitle (ou null) par item au lieu de subtitles + count
- Sources Wyzie (noms de code OTAN, GET /sources, liste live — ne pas coder en dur) :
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
  - Gratuites : charlie, oscar, quebec, xray — selon la page d'accueil : oscar, quebec, xray en gratuit (charlie listé Free dans /sources)
  - Total : 14 sources + ai
  - Santé : vérification chaque heure (recherche + téléchargement réels) ; source en échec 2 fois de suite = pausée — exclue de GET /sources et source=all jusqu'à nouveau succès ; re-vérification toutes les 15 minutes ; statut sur sub.wyzie.io/status et GET /api/status (listed: false = pausée)
- Traduction IA Wyzie :
  - Toutes les clés, clés navigateur-safe exclues ; 1 requête par appel ; cache 30 jours (titre, épisode, langue cible)
  - Lignes IA dans /search : ai=true, url vers /translate — une par langue supportée, ou seulement les langues du filtre language=
  - GET /translate?id=<tt/tmdb>&target=<langue>&key=<clé> — target : nom (Spanish, Japanese, Portuguese (Brazil)) ou code (es, ja, pt-BR)
  - Réponse : fichier SRT en streaming text/plain ; charset=utf-8
  - 90+ langues (138 codes, régionaux pt-BR, zh-CN inclus ; kurde kurmanji ku et sorani ckb)
  - Source préférée : SRT anglais si disponible ; VTT, ASS, SSA, SUB convertis en SRT d'abord ; découpage en lots ~3 800 caractères, Google Translate, 4 lots à la fois
  - GET /languages : paires {code, name}, gratuit, sans clé
- Synchronisation Wyzie (Synced, Pro seulement) :
  - POST /sync — coût 60 requêtes si succès ; échecs gratuits
  - Paramètres : url (lien /search), id (TMDB / IMDb — essaie les 5 meilleurs sous-titres texte), speech ([[début, fin], …] en secondes)
  - Retour : lien de téléchargement avec correction (décalage constant jusqu'à ±10 minutes + changement fps 23.976, 24 ou 25)

## 6. SubtitleHub — dans les players

- Mode de recherche en ligne : Wyzie, SubtitleHub (6 sources agrégées), Hybride (les deux fusionnés)
- Noms des 6 sources agrégées : non listés dans le README consulté
- Recherche en temps réel : résultats SubHub et Wyzie diffusés en direct au fur et à mesure des requêtes
- Recherche sensible à l'épisode : les recherches SubHub conservent le contexte saison + épisode
- Site SubtitleHub.org (hors apps) : formats SRT, SUB, IDX cités ; recherche avancée par année et semaine courante

## 7. Players — playerRx / Player-infinity / REX-Player

### Modes de recherche en ligne (communs)
- Wyzie
- SubtitleHub (6 sources agrégées)
- Hybride (les deux fusionnés)

### TMDB
- Intégration TMDB : recherche média complète avec navigation saison / épisode pour les sous-titres
- Enrichissement TMDB automatisé : affiches, fonds, synopsis, années de sortie, types de média via Wyzie / TMDB
- playerRx v1.3.7 : endpoints TMDB corrigés pour inclure l'authentification par clé API

### Recherche
- Champ de recherche de sous-titres en ligne modifiable
- Résultats en temps réel (fusion SubHub + Wyzie)
- Recherche sensible à l'épisode (saison + épisode conservés dans le pipeline de lecture)

### REX-Player — recherche Wyzie
- Fichier : app/src/main/kotlin/xyz/player/rex/repository/wyzie/WyzieSearchRepository.kt
- Clé API : champ clé API en haut de Recherche de sous-titres (v5.5.1)
- Échecs expliqués avec prochaine étape au lieu d'un résultat vide silencieux : clé API manquante ou invalide, limite de débit, erreur réseau, aucune correspondance
- Résultats plus précis pour séries et films (v5.5.1)
- Recherche de sous-titres plus intelligente (v5.5.1)
- Recherche en ligne : nécessite une clé API d'un service tiers

### Sous-titres IA et génération vocale
- Traduction IA des sous-titres : avec invites personnalisées
- Formatage IA des sous-titres : avec invites personnalisées
- Fournisseurs IA : OpenAI, Anthropic, Groq, OpenRouter, Together, OpenCode Zen
- Génération parole-vers-sous-titres : expérimentale, depuis l'audio actif, fournisseurs Whisper cloud ou hors ligne supportés
- Traduction des repères, surcouches de sous-titres traduits, traduction native des sous-titres secondaires
- Wyzie v1.3.7 : champ ai ajouté pour la détection des sous-titres traduits par IA ; liste des sources fournisseur mise à jour (subdl, podnapisi, ajatttools retirés ; tvsubtitles ajouté)

### Style de sous-titres lié à la recherche
- Sous-titres doubles : primaire + secondaire avec décalage automatique anti-chevauchement
- Sous-titres doubles Media3 : pistes dialogue + langue des signes rendues ensemble en couches
- Modes ASS Override : Smart force / scale pour les sous-titres secondaires
- Style complet : police, taille, gras, italique, bordure, ombre, couleurs, justification, échelle par fenêtre
- Gestionnaire de polices de sous-titres : choix d'un répertoire de polices, rechargement des polices, vidage du cache, sélection d'une police par défaut
- Geste de glissement des sous-titres : appui long au centre pour déplacer verticalement
- Zoom des sous-titres : pincement pour redimensionner le texte ; balayage sur les sous-titres pour naviguer entre les lignes de dialogue
- Sous-titres explicites Off : désactivation directe sans parcourir toutes les pistes
- Pistes intégrées et externes : pistes depuis les conteneurs ou fichiers externes de même nom découverts automatiquement
- Détection automatique de l'encodage des sous-titres (REX v5.3.0) — avec remplacement manuel — rechargement immédiat sans redémarrage de la lecture
- Pincement pour mettre à l'échelle (REX v5.5.0) : glisser les sous-titres vers le haut / bas, pincement à deux doigts pour la taille — bascule dans Réglages
- Section Sous-titres dédiée dans Réglages (playerRx v2.0.0 / v2.5.0)
- Délai des sous-titres : réglage du timing
- Traduction dans le lecteur : opt-in lecteur seulement

## 8. Aniyomi — aniyomiorg/aniyomi

- Recherche de sous-titres en ligne intégrée : non documentée — demande de fonctionnalité #142 (recherche par nom d'anime, saison, épisode, ex. OpenSubtitles, téléchargement puis lecture) — non implémentée dans les sources consultées
- Issue #637 : options de sous-titres absentes du lecteur interne, CC disponible sur le site de l'extension — suggestion de recherche en ligne type OpenSubtitles.org
- Lecteur : lecteur configurable basé sur player-android
- Sous-titres :
  - Ajout de fichiers de sous-titres externes
  - Piste secondaire affichable
  - Police, taille, style de bordure, décalage d'ombre, couleurs
  - Délai audio et délai sous-titres (curseurs)
  - Décodage matériel : Auto, SW, HW, HW+

## 9. AniZen — salmanbappi/AniZen

- Recherche de sous-titres en ligne : fournisseur non documenté dans les sources consultées
- Sous-titres :
  - SubtitleAssOverride : No, Yes, Scale, Force, Strip — menu déroulant 5 voies (v0.5.214)
  - Remuxage des sous-titres : bascule expérimentale opt-in pour remuxer les sous-titres téléchargés directement dans un seul fichier Matroska (MKV) (v0.5.219)
  - Rendu ASS : résolution des polices, espaces manquants, graisses gras

## 10. AnyMex — RyanYuuki/AnymeX

- Recherche de sous-titres en ligne : mention « online subtitles back again » dans les notes de version — fournisseur non nommé dans les sources consultées
- Sous-titres :
  - Sous-titres forcés pour les épisodes doublés
  - Import local de sous-titres
  - Import de police personnalisée pour le style des sous-titres
  - Couleur, contour, fond, police, taille des sous-titres
  - Largeur du trait des sous-titres (v2.9.3)
  - Limite de taille maximale des sous-titres augmentée (v2.9.5)
  - Aperçu de l'apparence des sous-titres
  - Contrôleur de progression des phrases de sous-titres synchronisé
  - Sous-titres affichés même quand Aucun sélectionné : corrigé (v2.8.3)

## 11. Dartotsu — aayush2622/Dartotsu

- Recherche de sous-titres en ligne : « faster online subtitle search » (v1.2.2) — fournisseur non nommé dans les sources consultées
- Sous-titres :
  - Sélection automatique des sous-titres avec correspondance de langue et sélection visible
  - Téléchargement de plusieurs sous-titres et pistes audio par épisode
  - Largeur du contour des sous-titres + aperçu en direct dans les réglages du lecteur
  - Pistes par défaut audio et sous-titres sélectionnées explicitement et affichées comme actives
  - Lecteurs externes : reçoivent les sous-titres et pistes audio du flux
  - Synchronisation par appareil : apparence des sous-titres, couleurs d'image, couleurs de thème

## 12. Zangetsu — Spyou/Zangetsu

- Recherche de sous-titres en ligne : oui — lecteur natif Android, Beta 2 / v2.3.7 — fournisseur non nommé dans les sources consultées
- Sous-titres :
  - Recherche de sous-titres en ligne
  - Timing des sous-titres et contrôles de traduction
  - Téléchargements automatiques des sous-titres
  - Sous-titres des addons Stremio utilisables
  - Style et position des sous-titres ; taille et position supplémentaires ; contours réels des sous-titres
  - Sous-titres multilignes TV qui se chevauchent : corrigé ; repli décodeur natif amélioré
  - TV : choix de sous-titres mémorisés par titre
  - Sélections audio et sous-titres plus fiables entre épisodes
  - Sous-titres conservés après réouverture d'un épisode ; contours conservés après recherche

## 13. Just Player Pro — Zain-Imam/just-player-pro (autre similaire)

- Recherche de sous-titres en ligne : OpenSubtitles, SubDL, Wyzie, tout addon Stremio ajouté — plus de 100 langues
- Formats : SRT, ASS, WebVTT, TTML, SAMI, SubViewer, MicroDVD, MPL2 — dans le fichier ou à côté — y compris VTT dans MKV / WebM
- Clés : TMDB requise pour l'identification (clé gratuite) ; clés OpenSubtitles, SubDL, Wyzie optionnelles
- Addons de sous-titres Stremio personnalisés : jusqu'à 5 — addon 1 pré-rempli avec l'addon officiel OpenSubtitles
- Recherche automatique des sous-titres : désactivée par défaut — demande quel film d'abord

## 14. Jimaku

- Dépôt communautaire de sous-titres japonais pour anime et live action — jimaku.cc
- Clé API : obligatoire — compte gratuit sur jimaku.cc — apiKey en texte clair ou apiKeyCommand (commande shell imprimant la clé, délai 10 s)
- Base : https://jimaku.cc
- Recherche :
  - Par titre — résultats = entrées anime (noms japonais et anglais)
  - Onglets Anime / Live action — changement d'onglet relance la recherche
  - Analyse du nom de fichier : titre, saison, épisode — motifs S01E03, 1x03, E03, EP03, Titre - 03 -, saison depuis le dossier parent Season 2 — ignore les tags [SubGroup] et années (2024)
  - Recherche automatique si titre + épisode à haute confiance
  - Fichiers filtrés par épisode détecté — Broaden search (all files) pour tous les fichiers de l'entrée
  - Fichiers : nom, taille, date de dernière modification
- Préférence de langue : languagePreference — ja, en, none — défaut ja — trie les fichiers tagués en premier
- maxEntryResults : défaut 10
- autoOpenWhenPrimarySubtitleMissing : pause et ouverture de la modale quand une vidéo locale n'a pas de piste japonaise

## 15. BetaSeries

- API : https://api.betaseries.com/ — documentation developers.betaseries.com
- Clé API : enregistrement d'une application — clé + secret
- Locale par défaut : fr
- Endpoints sous-titres :
  - GET /subtitles/show — sous-titres d'une série donnée
  - GET /subtitles/last — derniers sous-titres récupérés
  - GET /episodes/search — détails d'épisode par ID série, URL, numéro d'épisode, ou sous-titres
  - GET /episodes/scraper?file=<nom de fichier> — scraper d'épisode
- Langues (client jimaku / BetaSeries) : en → VO, fr → VF — autres langues : erreur
- Recherche : par nom de fichier ; filtrage des sous-titres par langue (VO / VF)

## 16. Subs.ro / SubX — sources (catalogue Bazarr+ / Sublarr)

- Subs.ro : roumain, anglais — clé API
- SubX : espagnol — clé API
- Contexte : sources de catalogue Bazarr+ / Sublarr, 43 sources — désactivées par défaut — non trouvées comme fournisseurs intégrés dans les apps anime consultées ci-dessus
- SubX Player (application distincte, Play Store) :
  - Génération IA de sous-titres hors ligne, traduction en 130+ langues, sous-titres doubles
  - Formats : SRT, WebVTT (VTT), LRC — plus PGS Blu-ray et DVD / DVB
  - Modèles IA : rapide ou précis, sur appareil
  - Liste de sous-titres, recherche par sous-titre, export Anki

## 17. Non trouvé dans les sources consultées

- Aucune intégration documentée de Jimaku, BetaSeries, Subs.ro ou SubX dans CloudStream, AnyMex, Dartotsu, Zangetsu, Aniyomi, AniZen
- Aucun paramètre all / human only / ai only nommé tel quel dans les apps consultées — équivalents documentés :
  - OpenSubtitles : ai_translated / machine_translated — exclude, include, only
  - Wyzie : machine=exclude / include ; ai=true sur les lignes IA
  - SubDL : traduction IA Pro
  - SubSource : productionType AI / Machine Translated, types Translated / Retail / Machine-AI / Forced
- Aucune liste documentée des 6 sources de SubtitleHub dans les README consultés
- Aucun fournisseur nommé pour la recherche en ligne de AnyMex, Dartotsu, Zangetsu dans les sources consultées
