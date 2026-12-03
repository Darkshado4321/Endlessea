# Trackers — apps anime / vidéo Android open-source

Sans explication, juste noms + valeurs / options + sous-paramètres. Structuré par tracker.
Sources : repos GitHub cités en fin de chaque section.

---

## 1. AniList

### Statuts
- Aniyomi / Mihon / Tachiyomi — `TrackStatus` : READING, PLAN_TO_READ, COMPLETED, ON_HOLD, DROPPED, REREADING
- Dantotsu / Dartotsu (chaînes `status`) : PLANNING, CURRENT, COMPLETED, REPEATING, PAUSED, DROPPED
- Dantotsu / Dartotsu — anime (`status_anime`) : PLANNING, WATCHING, COMPLETED, RE-WATCHING, PAUSED, DROPPED
- Dantotsu / Dartotsu — manga (`status_manga`) : PLANNING, READING, COMPLETED, RE-READING, PAUSED, DROPPED
- CloudStream — `SyncWatchType` : NONE (-1), WATCHING (0), COMPLETED (1), ONHOLD (2), DROPPED (3), PLANTOWATCH (4), REWATCHING (5)
- Saikou (nouveau, shinsaikou) : score selon le système choisi sur AniList

### Score / note
- Mihon / Aniyomi : stocké sur 100 en interne, affiché selon `ScoreFormat` de l'utilisateur
- `ScoreFormat` : POINT_100, POINT_10_DECIMAL, POINT_10, POINT_5 (étoiles), POINT_3 (smileys)
- Dantotsu : SCORE, suffixe « / 10 »
- Saikou : 100 points, 10 points ou 5 étoiles (selon réglage AniList)

### Champs synchronisés
- Progression : épisodes regardés, chapitres lus
- Statut, score
- Dates : `startedAt` / `completedAt`, date de début, date de fin
- Relecture / rewatch : `repeat`, REPEATING / RE-WATCHING / RE-READING
- Privé : suivi privé (`private`, Track privately / Track publicly — Aniyomi, Mihon, Saikou)
- `libraryId` : id d'entrée de liste AniList (distinct de l'id média)
- `remoteId` / `mediaId`, `title`, `remoteUrl`
- CloudStream — `AbstractSyncStatus` / `SyncStatus` : `status`, `score`, `watchedEpisodes`
- CloudStream — `GetSearchMedia` / `Media` : `id`, `idMal`, `season`, `seasonYear`, `format`, `episodes`, `title`, `description`, `coverImage`, `synonyms`, `nextAiringEpisode`, `averageScore`, `meanScore`, `bannerImage`, `trailer`, `recommendations`, `relations`, `isAdult`, `duration`, `genres`
- Dartotsu : GraphQL, requêtes `AnilistQueries`, mutations `AnilistMutations`, calendrier de diffusion, favoris, profils, flux d'activité, statistiques, entrées privées (Zangetsu v2.3.6 : support des entrées privées AniList, photos de profil des trackers, changement de liste)

### Authentification / connexion
- OAuth2 (token grant), GraphQL `graphql.anilist.co`, bearer token
- CloudStream — `AniListApi : SyncAPI` : connexion dans l'app (dialogue), OAuth2 (`login`, `loginRequest`, `refreshToken`), connexion par PIN / QR code (`verificationUrl`, vérification périodique du PIN), `redirectUrl` contenant `/redirectUrlIdentifier`
- Mihon / Aniyomi : OAuth2, page d'autorisation sur le site du service, le mot de passe n'est jamais vu par l'app
- AnymeX : OAuth2 via le point d'autorisation officiel AniList
- Zangetsu : Settings → Connections → Connect ; TV : QR code à scanner (avec l'app Zangetsu, ou navigateur du téléphone)
- Saikou : connexion AniList valable 1 an, non renouvelable, nouvelle connexion demandée après 1 an
- AniZen : correctif expiration du token AniList (v0.5.219)

### Synchronisation / mise à jour auto
- Mihon / Aniyomi : sens unique, app → tracker ; déclencheurs : dernière page d'un chapitre lue, ou chapitre marqué lu (option) ; statut et dates de début / fin changent auto au début / à la fin ; synchro hors-ligne au retour en ligne
- Komikku : synchro bidirectionnelle optionnelle (`SyncDataJob`), un sens ou deux sens : Komikku → Tracker ou Komikku ↔ Tracker
- Dantotsu / Saikou : synchronisation anime et manga en temps réel avec AniList
- Zangetsu : scrobble auto pendant le visionnage ; mode Incognito : pause historique, scrobble et présence Discord
- Dartotsu : `AnilistService`, `listEditor`, synchro auto, synchro instantanée manga, index de correspondance inter-services, synchro des comptes via Gist privé GitHub (avec phrase secrète)
- AnymeX : listes, notes, progression et statut de planification synchronisés dans les deux sens quand l'API le permet

### Apps concernées
- CloudStream, Aniyomi, Mihon, Tachiyomi, Komikku, Saikou, Dantotsu, Dartotsu, AnymeX, Zangetsu, AniZen, Mangayomi, Animetail, Anikku

### Repos
- `recloudstream/cloudstream` — `AniListApi`, `SyncAPI`, `WatchType.kt`
- `aniyomiorg/aniyomi`
- `mihonapp/mihon`
- `rebelonion/Dantotsu`, `aayush2622/Dartotsu`
- `RyanYuuki/AnymeX` (fork `Neoniq/AnymeX`)
- `Spyou/Zangetsu`
- `salmanbappi/AniZen`
- `kodjodevf/mangayomi`
- `brahmkshatriya/saikou`

---

## 2. MyAnimeList (MAL)

### Statuts
- CloudStream — `MALApi`, `supportedWatchTypes` : WATCHING, COMPLETED, PLANTOWATCH, DROPPED, ONHOLD, NONE
- CloudStream — `MALApi.Status` : `watching`, `completed`, `onHold`, `dropped`, `planToWatch`
- Mihon / Aniyomi — `TrackStatus` : READING, PLAN_TO_READ, COMPLETED, ON_HOLD, DROPPED, REREADING
- Dantotsu : mêmes statuts AniList (PLANNING, CURRENT / WATCHING / READING, COMPLETED, REPEATING / RE-WATCHING / RE-READING, PAUSED, DROPPED)
- AniZen : mise à jour auto du statut : Plan to Watch → Watching → Completed → On Hold / Dropped, selon l'activité, configurable

### Score / note
- Mihon / Aniyomi : 0–10, entier
- CloudStream — `MyListStatus` : `score: Int?`
- Dantotsu : SCORE, « / 10 »

### Champs synchronisés
- CloudStream — `MyListStatus` : `status`, `score`, `numEpisodesWatched`, `isRewatching`, `updatedAt`
- CloudStream — `MalAnime` : `id`, `title`, `mainPicture`, `alternativeTitles`, `startDate`, `endDate`, `synopsis`, `mean`, `rank`, `popularity`, `numListUsers`, `numScoringUsers`, `nsfw`, `mediaType`, `status`, `genres`, `myListStatus`, `numEpisodes`, `startSeason`, `broadcast`, `source`, `averageEpisodeDuration`, `rating`, `pictures`, `background`, `relatedAnime`, `relatedManga`, `recommendations`, `studios`, `statistics`
- Mihon / Aniyomi — entité `Track` : `lastChapterRead` (Double, chapitres partiels / décimaux), `totalChapters`, `status`, `score`, `startDate`, `finishDate` (epoch millis, 0 = non défini), `remoteUrl`, `private`
- Saikou : Statut, Chapitres, Score, date de début, date de fin
- Recherche : préfixes `id:<id>`, `my:<nom>` (recherche dans sa propre liste MAL)

### Authentification / connexion
- Mihon / Aniyomi : OAuth2 avec PKCE, API MAL v2 (`api.myanimelist.net/v2`), access token + refresh token
- CloudStream — `MALApi : SyncAPI` : connexion dans l'app, OAuth2 (`login`, `loginRequest`, `refreshToken`), connexion par PIN / QR code, `redirectUrl` contenant `/redirectUrlIdentifier`
- AnymeX : OAuth2 sécurisé PKCE
- Zangetsu : Settings → Connections → Connect ; TV : QR code

### Synchronisation / mise à jour auto
- Mihon / Aniyomi : sens unique, app → tracker ; dernière page lue / chapitre marqué lu ; synchro hors-ligne au retour en ligne
- Komikku : bidirectionnelle optionnelle
- Saikou : envoi après lecture d'un chapitre ; « Update progress when marked as read » : Always, Ask, Never ; premier chapitre envoyé → statut Reading ; dernier chapitre connu du tracker → Completed, date de fin = aujourd'hui
- Saikou : « Compare with MyAnimeList » : comparaison entrée par entrée, choix du côté à garder, rien ne change avant confirmation ; comparaison disponible pour MAL uniquement
- Zangetsu : scrobble auto ; mode Incognito : pause historique et scrobble
- Dartotsu : `MalService`, `MalToken` persisté via Isar, OAuth2, écrans de listes spécifiques MAL
- Dantotsu : import d'une liste MAL / Kitsu vers AniList : export XML via outil externe, puis import
- CloudStream : limite de recherche `MAL_MAX_SEARCH_LIMIT = 25` (max 100 selon API MAL v2)

### Apps concernées
- CloudStream, Aniyomi, Mihon, Tachiyomi, Komikku, Saikou, Dantotsu, Dartotsu, AnymeX, Zangetsu, AniZen, Mangayomi

### Repos
- `recloudstream/cloudstream` — `MALApi.kt` v4.9.0, `SyncAPI.kt`, `AccountManager.kt`
- `aniyomiorg/aniyomi`, `mihonapp/mihon`
- `RyanYuuki/AnymeX`, `Spyou/Zangetsu`, `salmanbappi/AniZen`, `kodjodevf/mangayomi`, `aayush2622/Dartotsu`

---

## 3. Kitsu

### Statuts
- CloudStream — `KitsuApi`, `supportedWatchTypes` : WATCHING, COMPLETED, PLANTOWATCH, DROPPED, ONHOLD, NONE
- Mihon / Aniyomi — `TrackStatus` : READING, PLAN_TO_READ, COMPLETED, ON_HOLD, DROPPED, REREADING
- Dantotsu : PLANNING, CURRENT / WATCHING / READING, COMPLETED, REPEATING, PAUSED, DROPPED

### Score / note
- Mihon / Aniyomi : échelle interne 20 points, `ratingTwenty`, affichée 0–5 étoiles par demi-pas
- CloudStream — `KitsuNodeAttributes` : `ratingTwenty: Int?`, `progress: Int?`, `status: String?`
- Komikku : utilise le système de notation choisi sur le tracker quand le tracker le permet (AniList, Kitsu, MangaBaka)

### Champs synchronisés
- CloudStream — `KitsuNodeAttributes` : `titles`, `canonicalTitle`, `posterImage`, `synopsis`, `startDate`, `endDate`, `episodeCount`, `episodeLength`, `name`, `location`, `createdAt`, `avatar`, `progress`, `ratingTwenty`, `updatedAt`, `status`
- Mihon / Aniyomi — `Track` : `lastChapterRead`, `totalChapters`, `status`, `score`, `startDate`, `finishDate`, `remoteUrl`, `private` (suivi privé supporté)
- `libraryId` : id d'entrée de liste Kitsu (distinct de l'id média)

### Authentification / connexion
- Mihon / Aniyomi : OAuth2 password grant (e-mail comme nom d'utilisateur), JSON:API (`kitsu.app`)
- CloudStream — `KitsuApi : SyncAPI`, API `https://kitsu.io/api/edge` : connexion dans l'app, OAuth2 (`login`, `loginRequest`, `refreshToken`), connexion par PIN / QR code
- Mihon 0.21.2 : correctif connexion Kitsu « Failed to bypass Cloudflare »

### Synchronisation / mise à jour auto
- Mihon / Aniyomi : sens unique, app → tracker ; dernière page lue / chapitre marqué lu ; synchro hors-ligne au retour en ligne
- Komikku : bidirectionnelle optionnelle
- CloudStream : limite de recherche `KITSU_MAX_SEARCH_LIMIT = 20`

### Apps concernées
- CloudStream, Aniyomi, Mihon, Tachiyomi, Komikku, Dantotsu, Dartotsu, AniZen, Mangayomi

### Repos
- `recloudstream/cloudstream` — `KitsuApi.kt` v4.9.0
- `aniyomiorg/aniyomi`, `mihonapp/mihon`
- `salmanbappi/AniZen`, `kodjodevf/mangayomi`, `aayush2622/Dartotsu`

---

## 4. Simkl

### Statuts
- CloudStream — `SimklApi : SyncAPI` : `supportedWatchTypes` par défaut = tous les `SyncWatchType` (NONE, WATCHING, COMPLETED, ONHOLD, DROPPED, PLANTOWATCH, REWATCHING)
- Mihon / Aniyomi : Simkl listé comme tracker supporté (anime)
- Dartotsu : listes Simkl : anime, séries et films, avec puces de type ; lignes d'accueil Simkl séparées anime / films et séries

### Score / note
- CloudStream — `AbstractSyncStatus` : `status`, `score`, `watchedEpisodes`
- Zangetsu : suivi Simkl en direct amélioré (v2.3.6)
- AniZen : correctif synchro Simkl « last-watched » (v0.5.219)

### Champs synchronisés
- Épisodes à la demande (CloudStream : « Useful to get episodes on demand to prevent unnecessary requests »)
- Dartotsu : `SimklMedia` : conversion Simkl → modèle `Media` interne ; types `_fromSimklAnime`, `_fromSimklSeries`, `_fromSimklMovies`
- Dartotsu : progression des séries Simkl, nombre de saisons compté à partir de la précédente
- IDs externes Simkl (AnymeX, issue #499) : `simkl`, `mal`, `anilist`, `anidb`, `kitsu`, `animeplanet`, `anisearch`, `livechart`, `ann`, `imdb`, `tmdb`, `tvdb`
- Résolution ID externe → ID Simkl : `GET https://api.simkl.com/redirect?to=simkl&mal=<id>` ou `&anilist=<id>` → redirection 302, ID Simkl dans l'URL
- Détails anime : `GET https://api.simkl.com/anime/<id_simkl>`

### Authentification / connexion
- CloudStream — `SimklApi` : connexion dans l'app, OAuth2 (`login`, `loginRequest`, `refreshToken`), connexion par PIN / QR code
- Dartotsu : OAuth2 Simkl, `SIMKL_SECRET` (variable d'environnement), redirection `dartotsu://simkl`, ouverture `https://simkl.com/oauth/authorize`
- AnymeX : connexion Simkl via API officielle ; demande #499 : synchro Simkl des animes regardés via AniList / MAL, fermée comme terminée dans #502 (25 juil. 2026)
- Zangetsu : Settings → Connections → Connect ; TV : QR code

### Synchronisation / mise à jour auto
- Zangetsu : scrobble auto ; suivi Simkl en direct ; mode Incognito : pause scrobble
- Dartotsu : synchro anime entre Trakt et Simkl ; la synchro peut supprimer ce que le service principal n'a pas ; Simkl termine les entrées et garde les titres anglais ; interrupteurs de synchro par service dans le sélecteur de service principal
- AnymeX : AniList, MAL et Simkl traités comme services de premier rang, synchro bidirectionnelle quand l'API le permet

### Apps concernées
- CloudStream, Aniyomi, Mangayomi, Dartotsu, AnymeX, Zangetsu, AniZen

### Repos
- `recloudstream/cloudstream` — `SimklApi`
- `aniyomiorg/aniyomi`, `kodjodevf/mangayomi`
- `aayush2622/Dartotsu` — `SimklService`, `SimklQueries`, `SimklMedia.dart`, `Api/Simkl/Login.dart`
- `RyanYuuki/AnymeX` — issue #499, #502
- `Spyou/Zangetsu`, `salmanbappi/AniZen`

---

## 5. Trakt

### Statuts / champs
- Mangayomi : mapping multi-saisons Trakt amélioré, watchlist, synchro des notes
- Dartotsu (v1.2.2) : intégration tracker Trakt, listes et abonnés Trakt, synchro anime entre Trakt et Simkl

### Authentification
- Dartotsu : auth Trakt avec PKCE (#184)

### Apps concernées
- Mangayomi, Dartotsu, Animetail (cité comme supportant Trakt)

### Repos
- `kodjodevf/mangayomi` — releases v0.9.95+
- `aayush2622/Dartotsu` — releases v1.2.2

---

## 6. MangaUpdates

### Statuts
- Mihon / Aniyomi — `TrackStatus` : READING, PLAN_TO_READ, COMPLETED, ON_HOLD, DROPPED, REREADING
- Listes de lecture mappées sur le statut standard

### Score / note
- 0.0–10.0, décimal

### Champs synchronisés
- `Track` : `lastChapterRead`, `totalChapters`, `status`, `score`, `startDate`, `finishDate`, `remoteUrl`
- Recherche avec préfixe `id:` (Mihon 0.21.x : recherche `id:` pour AniList, Bangumi, Kitsu, MangaUpdates, Shikimori, Hikka)

### Authentification / connexion
- Pas OAuth : nom d'utilisateur / mot de passe → session token (`PUT /account/login`), API `api.mangaupdates.com/v1`, nouvelle connexion à l'expiration

### Synchronisation / mise à jour auto
- Mihon / Aniyomi : sens unique, app → tracker
- Komikku : bidirectionnelle optionnelle

### Apps concernées
- Aniyomi, Mihon, Tachiyomi, Komikku, Dartotsu

### Repos
- `aniyomiorg/aniyomi`, `mihonapp/mihon`
- `aayush2622/Dartotsu` — service MangaUpdates ajouté (releases)

---

## 7. Shikimori

### Statuts
- Mihon / Aniyomi — `TrackStatus` : READING, PLAN_TO_READ, COMPLETED, ON_HOLD, DROPPED, REREADING
- Utilise `user_rates`

### Score / note
- 0–10, entier

### Champs synchronisés
- `Track` : `lastChapterRead`, `totalChapters`, `status`, `score`, `startDate`, `finishDate`, `remoteUrl`
- Recherche avec préfixe `id:` ; recherche affichant auteurs / descriptions

### Authentification / connexion
- OAuth2 authorization-code, `shikimori.one`, access token + refresh token

### Synchronisation / mise à jour auto
- Mihon / Aniyomi : sens unique, app → tracker
- Komikku : bidirectionnelle optionnelle

### Apps concernées
- Aniyomi, Mihon, Tachiyomi, Komikku, AniZen

### Repos
- `aniyomiorg/aniyomi`, `mihonapp/mihon`, `salmanbappi/AniZen`

---

## 8. Bangumi

### Statuts
- Codes de statut : 1 = plan / wish, 2 = completed / collect, 3 = reading / do, 4 = on-hold, 5 = dropped
- Mihon / Aniyomi — `TrackStatus` : READING, PLAN_TO_READ, COMPLETED, ON_HOLD, DROPPED, REREADING

### Score / note
- 0–10, entier

### Champs synchronisés
- `Track` : `lastChapterRead`, `totalChapters`, `status`, `score`, `startDate`, `finishDate`, `remoteUrl`, `private` (suivi privé supporté)
- Données de volumes conservées ; fusion des mises à jour de progression pour le même livre dans une courte fenêtre

### Authentification / connexion
- OAuth2 authorization-code, `bgm.tv`, access token + refresh token ; API v0 migrée (token via en-tête, pas en query string)

### Synchronisation / mise à jour auto
- Mihon / Aniyomi : sens unique, app → tracker
- Komikku : bidirectionnelle optionnelle

### Apps concernées
- Aniyomi, Mihon, Tachiyomi, Komikku

### Repos
- `aniyomiorg/aniyomi`, `mihonapp/mihon`

---

## 9. MangaBaka

### Statuts
- Saikou : Considering, Paused, Rereading (en plus des statuts standards)
- Mihon 0.21.x : tracker MangaBaka supporté
- Dartotsu : listes MangaBaka, stacks, rising, news, synchro de bibliothèque, interrupteur privé, sections manga et novels séparées

### Score / note
- Saikou : 0 à 100, par pas définis sur le compte MangaBaka (pas de 1, 5, 10, 20 ou 25) ; Saikou lit les pas à la connexion, se reconnecter après un changement sur MangaBaka
- Komikku : utilise le système de notation choisi sur le tracker quand le tracker le permet

### Champs synchronisés
- Saikou : Statut, Chapitres, Score, date de début, date de fin, privé (Track privately / Track publicly)
- Liaison par adresse de la série sur `mangabaka.org`, ou recherche `id:` + numéro de l'adresse

### Authentification / connexion
- Saikou : More > Settings > Tracking > Sign in
- Mihon : More → Settings → Tracking, connexion OAuth sur le site du service

### Synchronisation / mise à jour auto
- Saikou : sens unique, Saikou → trackers ; envoi après lecture, « Update progress when marked as read » : Always, Ask, Never
- Zangetsu : scrobble auto vers MangaBaka (site zangetsu.online : AniList, MyAnimeList, Simkl et MangaBaka)

### Apps concernées
- Mihon, Komikku, Saikou, Dartotsu, Zangetsu

### Repos
- `mihonapp/mihon`, `aayush2622/Dartotsu`, `Spyou/Zangetsu`
- Docs Saikou : `shinsaikou.com/docs/tracking`

---

## 10. Hikka

### Statuts / score / champs
- Mihon 0.21.x : tracker Hikka supporté
- Recherche avec préfixe `id:` (Mihon 0.21.x)
- Champs `Track` standard : `lastChapterRead`, `totalChapters`, `status`, `score`, `startDate`, `finishDate`, `remoteUrl`

### Authentification / synchronisation
- Mihon : More → Settings → Tracking, connexion sur le site du service
- Sens unique, Mihon → tracker

### Apps concernées
- Mihon, Komikku

### Repos
- `mihonapp/mihon`

---

## 11. Comick

### Statuts
- Saikou : Reading, Completed, On hold, Dropped, Plan to read

### Score / note
- Saikou : 0 à 10

### Champs synchronisés
- Saikou : Statut, Chapitres, Score, date de début, date de fin
- Liaison : recherche `id:` + ID Comick du titre
- Mihon 0.21 : tracker Comick ajouté

### Authentification / synchronisation
- Saikou : More > Settings > Tracking > Sign in ; sens unique, Saikou → trackers
- Mihon : More → Settings → Tracking

### Apps concernées
- Mihon, Saikou, Dartotsu (service média Comick, profil et statistiques Comick, v1.2.2)

### Repos
- `mihonapp/mihon`, `aayush2622/Dartotsu`
- Docs Saikou : `shinsaikou.com/docs/tracking`

---

## 12. Tracker local (sans compte)

### CloudStream — LocalList
- `LocalList : SyncAPI` (même interface que AniList / MAL / Kitsu / Simkl)
- `status`, `score`, `watchedEpisodes` via `AbstractSyncStatus`

### Mangayomi — tracker sur l'appareil
- v0.9.95 : tracker sans compte, avec sa propre étagère dans la bibliothèque de suivi
- Champs : statut, progression, score, dates, sur l'appareil seul

### AniZen — suivi local
- v0.5.221 : système de suivi local ramené, avec dialogue statut + score
- Suivi local sans dépendre des services externes ; dialogue de statut et de score

### Repos
- `recloudstream/cloudstream` — `LocalList`, `AccountManager.kt`
- `kodjodevf/mangayomi` — releases v0.9.95
- `salmanbappi/AniZen` — releases v0.5.221

---

## 13. Champs communs — modèle de suivi (Mihon / Aniyomi / Tachiyomi)

- Entité `Track` : un `Track` par (manga, service)
- `id`, `mangaId`, `trackerId` / `syncId`, `remoteId` / `mediaId`, `libraryId`, `title`, `lastChapterRead` (Double), `totalChapters`, `status`, `score`, `startDate`, `finishDate`, `remoteUrl`, `private`
- Interface `Tracker` / `BaseTracker` : `search()`, `add()` / `bind()`, `update(track, didReadChapter)`, `refresh()`, `getScoreList()`, `displayScore()`, `login()` / `logout()`
- Capacités : `supportsReadingDates`, `supportsPrivateTracking`
- `EnhancedTracker` : liaison auto (Komga, Suwayomi, MangaDex / MDList)
- `DeletableTracker` : suppression d'une entrée distante supportée
- Liaison : recherche manuelle, choix du résultat ; préfixes MAL `id:` / `my:` ; MangaDex : liaison auto via liens tracker dans les métadonnées ; réglage optionnel « Auto-bind enhanced trackers »
- Conflit : conservation du chapitre lu le plus élevé
- Tokens stockés en SharedPreferences non chiffrées (Mihon) ; intercepteurs attachant le bearer token, refresh sur expiration (401), échec du refresh = déconnexion du tracker

### Repos
- `mihonapp/mihon`, `aniyomiorg/aniyomi`

---

## 14. Anizen (homonyme iOS, à distinguer)

- Anizen iOS : app de suivi de bibliothèque avec comptes Kitsu ou AniList, gratuite, propriétaire, iPhone / iPad, signalée introuvable sur l'App Store
- AniZen Android (`salmanbappi/AniZen`) : 5 trackers fonctionnels : MAL, AniList, Kitsu, Shikimori, Simkl ; suivi local ; mise à jour auto du statut configurable

### Repos
- `salmanbappi/AniZen`

---

## Repos GitHub utilisés

- `recloudstream/cloudstream`
- `aniyomiorg/aniyomi`
- `mihonapp/mihon`
- `RyanYuuki/AnymeX` (fork `Neoniq/AnymeX`)
- `aayush2622/Dartotsu`
- `Spyou/Zangetsu`
- `salmanbappi/AniZen`
- `kodjodevf/mangayomi`
- `brahmkshatriya/saikou`, `rebelonion/Dantotsu`
- `komikku-app/anikku` (fork Mihon, docs `komikku-app.github.io/docs/guides/tracking`)
- Docs : `tachiyomi.wiki/setup-tracking-anilist-mal`, `shinsaikou.com/docs/tracking`, `zangetsu.online/guide`
