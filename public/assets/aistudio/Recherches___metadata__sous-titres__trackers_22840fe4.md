# Recherches — Metadata, Sous-titres, Trackers, Autres — Apps anime / vidéo (Android) — liste fusionnée

Apps couvertes : CloudStream, Anymex, Dartotsu, Zangetsu, Aniyomi, Anizen, Dantotsu, Saikou, Mihon, Anikku/Komikku, Mangayomi, Nuvio, Stremio.

## 1. Metadata


## Repos GitHub utilisés
- recloudstream/cloudstream
- RyanYuuki/AnyMex — RyanYuuki/anymex
- aayush2622/Dartotsu
- albertxiao/dantotsu
- Spyou/Zangetsu
- aniyomiorg/aniyomi
- komikku-app/anikku
- kodjodevf/mangayomi
- mihonapp/mihon — Tachiyomi / TachiyomiSY (cfouche3005/TachiyomiSY)
- Saikou (client AniList uniquement, cf. AlternativeTo)
- Anizen — AniZen (fork Aniyomi/Anikku)
- jikan-me/jikan — jikan-me/jikan-rest
- manami-project/anime-offline-database
- MALSync/MALSync

## 1. AniList — GraphQL — POST https://graphql.anilist.co
- Auth : OAuth2 — pas de clé API — limite : 30 requêtes / minute
- Requête : `Page` — `page`, `perPage` (max 25 pour characters / staff / studios / airingSchedule / trends / reviews / recommendations), `pageInfo` — `currentPage`, `hasNextPage`, `perPage`
- Recherche : `Media` / `Page.media` — `search`, `id`, `idMal`, `type`, `isAdult`
- Filtres `Media` :
  - `season` : WINTER, SPRING, SUMMER, FALL
  - `seasonYear` : Int — requiert `season`
  - `type` : ANIME, MANGA
  - `format` / `format_in` / `format_not` / `format_not_in` : TV, TV_SHORT, MOVIE, SPECIAL, OVA, ONA, MUSIC, MANGA, NOVEL, ONE_SHOT
  - `status` / `status_in` / `status_not` / `status_not_in` : FINISHED, RELEASING, NOT_YET_RELEASED, CANCELLED, HIATUS
  - `source` / `source_in` : ORIGINAL, MANGA, LIGHT_NOVEL, VISUAL_NOVEL, VIDEO_GAME, NOVEL, WEB_NOVEL
  - `countryOfOrigin` : CountryCode — ISO 3166-1 alpha-2
  - `genre` / `genre_in` / `genre_not_in`
  - `tag` / `tag_in` / `tag_not_in` — `minimumTagRank` : Int
  - `search`
  - `startDate` / `startDate_greater` / `startDate_lesser` / `startDate_like` — FuzzyDateInt
  - `endDate` / `endDate_greater` / `endDate_lesser` — FuzzyDateInt
  - `episodes` / `episodes_greater` / `episodes_lesser`
  - `duration` / `duration_greater` / `duration_lesser`
  - `chapters` / `chapters_greater` / `chapters_lesser`
  - `volumes` / `volumes_greater` / `volumes_lesser`
  - `averageScore` / `averageScore_greater` / `averageScore_lesser` / `averageScore_not`
  - `popularity` / `popularity_greater` / `popularity_lesser`
  - `isLicensed` : Boolean
  - `licensedBy` : [Int]
  - `onList` : Boolean
  - `isAdult` : Boolean
- Tri : `sort` — [MediaSort] — ID, ID_DESC, TITLE_ROMAJI, TITLE_ROMAJI_DESC, TITLE_ENGLISH, TITLE_ENGLISH_DESC, TITLE_NATIVE, TITLE_NATIVE_DESC, TYPE, TYPE_DESC, FORMAT, FORMAT_DESC, START_DATE, START_DATE_DESC, END_DATE, END_DATE_DESC, SCORE, SCORE_DESC, POPULARITY, POPULARITY_DESC, TRENDING, TRENDING_DESC, EPISODES, EPISODES_DESC, DURATION, DURATION_DESC, STATUS, STATUS_DESC, UPDATED_AT, UPDATED_AT_DESC, SEARCH_MATCH, FAVOURITES, FAVOURITES_DESC
- Champs `Media` :
  - `id`, `idMal`, `siteUrl`
  - `title` — `romaji`, `english`, `native`, `userPreferred`
  - `type`, `format`, `status`, `description` — `asHtml` : Boolean
  - `startDate`, `endDate` — FuzzyDate — `year`, `month`, `day`
  - `season`, `seasonYear`, `seasonInt`
  - `episodes`, `duration`, `chapters`, `volumes`
  - `countryOfOrigin`, `isLicensed`, `source`, `hashtag`
  - `trailer` — `id`, `site`, `thumbnail`
  - `updatedAt`, `coverImage` — `large`, `medium`, `extraLarge`, `color`
  - `bannerImage`
  - `genres`, `synonyms`
  - `averageScore`, `meanScore`, `popularity`, `trending`, `favourites`
  - `tags` — `id`, `name`, `description`, `category`, `rank`, `isGeneralSpoiler`, `isMediaSpoiler`, `isAdult`
  - `relations` — `edges` — `relationType` : ADAPTATION, PREQUEL, SEQUEL, PARENT, SIDE_STORY, CHARACTER, SUMMARY, ALTERNATIVE, SPIN_OFF, OTHER, SOURCE, COMPILATION, CONTAINS — `node`
  - `characters` — `sort` : [CharacterSort] — `role` : MAIN, SUPPORTING, BACKGROUND — `page`, `perPage`
  - `staff` — `sort` : [StaffSort] — `page`, `perPage`
  - `studios` — `sort` : [StudioSort] — `isMain` : Boolean
  - `isFavourite`, `isFavouriteBlocked`, `isAdult`
  - `nextAiringEpisode` — `airingAt`, `timeUntilAiring`, `episode`
  - `airingSchedule` — `notYetAired` : Boolean — `page`, `perPage`
  - `trends` — `sort` : [MediaTrendSort] — `releasing` : Boolean — `page`, `perPage`
  - `externalLinks` — `id`, `url`, `site`, `siteId`, `type`, `language`, `color`, `icon`, `notes`, `isDisabled`
  - `streamingEpisodes` — `title`, `thumbnail`, `url`, `site`
  - `rankings` — `id`, `rank`, `type`, `format`, `year`, `season`, `allTime`, `context`
  - `mediaListEntry`
  - `reviews` — `limit`, `sort` : [ReviewSort] — `page`, `perPage`
  - `recommendations` — `sort` : [RecommendationSort] — `page`, `perPage`
  - `stats` — `scoreDistribution`, `statusDistribution`
  - `isLocked`, `isRecommendationBlocked`, `isReviewBlocked`, `autoCreateForumThread`, `modNotes`
- `GenreCollection` : [String]
- `MediaList` :
  - `id`, `userId`, `mediaId`, `status` : CURRENT, PLANNING, COMPLETED, DROPPED, PAUSED, REPEATING
  - `score` : Float — `format` : ScoreFormat — POINT_100, POINT_10_DECIMAL, POINT_10, POINT_5, POINT_3
  - `progress`, `progressVolumes`, `repeat`
  - `priority`, `private` : Boolean, `notes`, `hiddenFromStatusLists` : Boolean
  - `customLists` : Json
  - `advancedScores` : Json
  - `startedAt`, `completedAt` — FuzzyDate
  - `updatedAt`, `createdAt`
  - `media`
- `Character` : `id`, `name` — `first`, `middle`, `last`, `full`, `native`, `alternative`, `alternativeSpoiler` — `image` — `large`, `medium` — `description` — `asHtml` — `gender`, `dateOfBirth` — `year`, `month`, `day` — `age`, `bloodType`, `isFavourite`, `isFavouriteBlocked`, `siteUrl`, `media` — `role`, `favourites`
- `Staff` : `id`, `name`, `languageV2`, `image`, `description`, `primaryOccupations`, `gender`, `dateOfBirth`, `dateOfDeath`, `age`, `yearsActive`, `homeTown`, `bloodType`, `isFavourite`, `isFavouriteBlocked`, `siteUrl`, `staffMedia`, `characters`, `characterMedia`
- `Studio` : `id`, `name`, `isAnimationStudio`, `media`, `siteUrl`, `isFavourite`
- `AiringSchedule` : `id`, `airingAt`, `timeUntilAiring`, `episode`, `mediaId`, `media`
- Champs CloudStream — `AniListApi.GetSearchMedia` : `id`, `idMal`, `seasonYear`, `title`, `startDate`, `averageScore`, `meanScore`, `bannerImage`, `trailer`, `nextAiringEpisode`, `recommendations`, `relations`
- Champs CloudStream — `AniListApi.Media` : `id`, `idMal`, `season`, `seasonYear`, `format`, `episodes`, `title`, `description`, `coverImage`, `synonyms`, `nextAiringEpisode`
- Champs CloudStream — `AniListApi.SeasonMedia` : `id`, `title`, `idMal`, `format`, `nextAiringEpisode`, `relations`, `coverImage`, `duration`, `episodes`, `genres`, `synonyms`, `averageScore`, `isAdult`, `trailer`, `description`, `characters`, `recommendations`
- Champs CloudStream — `SyncUtil.Anilist` : `id`, `malId`, `type`, `title`, `url`, `image`, `category`, `hentai`, `createdAt`, `updatedAt`, `deletedAt`

## 2. MyAnimeList (MAL) — API v2 officielle — https://api.myanimelist.net/v2
- Auth : OAuth2 PKCE — `client_id`, `redirect_uri` — `tachiyomi://myanimelist-auth` (Mihon)
- Recherche anime : `GET /v2/anime?q={nom}&limit={n}` — limite max 100 — CloudStream : `MAL_MAX_SEARCH_LIMIT = 25`
- Champs demandables (`fields`) :
  - `id`, `title`, `main_picture` — `medium`, `large`
  - `alternative_titles` — `synonyms`, `en`, `ja`
  - `start_date`, `end_date`, `synopsis`, `mean`, `rank`, `popularity`, `num_list_users`, `num_scoring_users`
  - `nsfw` : white, gray, black
  - `created_at`, `updated_at`
  - `media_type` : tv, movie, ova, ona, special, cm, pv, music, tv_special
  - `status` : finished_airing, currently_airing, not_yet_aired
  - `genres` — `id`, `name`
  - `my_list_status` — `status`, `score`, `num_watched_episodes`, `is_rewatching`, `start_date`, `finish_date`, `priority`, `num_times_rewatched`, `rewatch_value`, `tags`, `comments`, `updated_at`
  - `num_episodes`, `start_season` — `year`, `season` : winter, spring, summer, fall
  - `broadcast` — `start_time`, `day_of_the_week`
  - `source`, `average_episode_duration`, `rating` : g, pg, pg_13, r, r_plus, rx
  - `pictures` — `medium`, `large`
  - `background`, `related_anime` — `node`, `relation_type` : sequel, prequel, alternative_setting, alternative_version, side_story, parent_story, summary, full_story
  - `related_manga`, `recommendations` — `node`, `num_recommendations`
  - `studios` — `id`, `name`
  - `statistics` — `status` — `watching`, `completed`, `on_hold`, `dropped`, `plan_to_watch` — `num_list_users`
- Classement : `GET /v2/anime/ranking?ranking_type={type}&limit=&offset=&fields=` — `ranking_type` : all, airing, upcoming, tv, ova, movie, special, bypopularity, favorite
- Saison : `GET /v2/anime/season/{year}/{season}?sort=&limit=&offset=&fields=` — `season` : winter, spring, summer, fall — `sort` : anime_score, anime_num_list_users — `nsfw` : Boolean
- Suggestions : `GET /v2/anime/suggestions?limit=&offset=&fields=`
- Liste utilisateur : `GET /v2/users/@me/animelist?status=&sort=&limit=&offset=&fields=` — `status` : watching, completed, on_hold, dropped, plan_to_watch — `sort` : list_score, list_updated, anime_title, anime_start_date, anime_id
- Champs CloudStream — `SyncUtil.Mal` : `id`, `type`, `title`, `url`, `image`, `category`, `hentai`, `createdAt`, `updatedAt`, `deletedAt`
- Champs CloudStream — `SyncUtil.MalSyncPage` : `identifier`, `type`, `page`, `title`, `url`, `image`, `hentai`, `sticky`, `active`, `actor`, `malId`, `aniId`, `createdAt`, `updatedAt`, `deletedAt`, `mal`, `anilist`, `malUrl`
- Champs CloudStream — `SyncUtil.ProviderPage` : `url` — `SyncPages` : `nineanime`, `gogoanime`, `twistmoe` — Map<String, ProviderPage>

## 3. Jikan — API REST non officielle MAL — https://api.jikan.moe/v4
- Recherche anime : `GET /anime`
  - `q`, `page` (défaut 1), `limit` (défaut 25), `unapproved` : Boolean
  - `type` : tv, movie, ova, special, ona, music, cm, pv, tv_special
  - `score`, `min_score`, `max_score`
  - `status` : airing, complete, upcoming
  - `rating` : g, pg, pg13, r17, r, rx
  - `sfw` : Boolean (défaut true)
  - `genres` : IDs — virgule — `genres_exclude` : IDs — virgule
  - `order_by` : mal_id, title, type, rating, start_date, end_date, episodes, score, scored_by, rank, popularity, members, favorites
  - `sort` : desc, asc
  - `letter`
  - `producers` : IDs — virgule
  - `start_date`, `end_date` — YYYY-MM-DD — `2022`, `2005-05`, `2005-01-01`
- Recherche personnages : `GET /characters` — `q`, `page`, `limit`, `letter`, `order_by` : mal_id, favorites, name — `sort` : desc, asc
- Endpoints : `anime/{id}`, `anime/{id}/full`, `anime/{id}/characters`, `anime/{id}/staff`, `anime/{id}/episodes`, `anime/{id}/episode/{n}`, `anime/{id}/videos`, `anime/{id}/pictures`, `anime/{id}/statistics`, `anime/{id}/recommendations`, `anime/{id}/relations`, `anime/{id}/themes`, `anime/{id}/external`, `anime/{id}/streaming`, `anime/{id}/news`, `anime/{id}/forum`, `anime/{id}/reviews`, `anime/{id}/userupdates`
- Saison : `GET /seasons/{year}/{season}`, `GET /seasons/now`, `GET /seasons/upcoming`, `GET /seasons/archive`, `GET /seasons/later`
- Planning : `GET /schedules?filter=&page=&limit=&kids=&sfw=` — `filter` : monday, tuesday, wednesday, thursday, friday, saturday, sunday, unknown, other
- Top : `GET /top/anime?type=&filter=&rating=&page=&limit=` — `filter` : airing, upcoming, bypopularity, favorite
- Genres : `GET /genres/anime?filter=` — `filter` : genres, explicit_genres, themes, demographics
- Champs anime Jikan : `mal_id`, `url`, `images` — `jpg` — `image_url`, `small_image_url`, `large_image_url` — `webp` — `trailer` — `youtube_id`, `url`, `embed_url`, `images` — `approved`, `titles` — `type`, `title` — `title`, `title_english`, `title_japanese`, `title_synonyms`, `type`, `source`, `episodes`, `status`, `airing`, `aired` — `from`, `to`, `prop`, `string` — `duration`, `rating`, `score`, `scored_by`, `rank`, `popularity`, `members`, `favorites`, `synopsis`, `background`, `season`, `year`, `broadcast` — `string`, `timezone`, `time`, `day` — `producers`, `licensors`, `studios`, `genres`, `explicit_genres`, `themes`, `demographics`

## 4. Kitsu — JSON:API — https://kitsu.io/api/edge
- Auth : OAuth2 — lecture publique sans auth — `Accept: application/vnd.api+json`
- Recherche : `GET /anime?filter[text]={q}` — `page[limit]`, `page[offset]` — `sort=`, `sort=-` (desc) — `include=` — `fields[anime]=`
- Filtres :
  - `filter[text]`
  - `filter[status]` : current, finished, tba, unreleased, upcoming
  - `filter[subtype]` : TV, movie, OVA, ONA, special, music — manga : manga, novel, manhwa, manhua, oneshot, doujin, oel
  - `filter[category]`, `filter[genre]`
  - `filter[season]` : winter, spring, summer, fall — `filter[seasonYear]`
  - `filter[year]`, `filter[startYear]`, `filter[endYear]` — plage d'années
  - `filter[ageRating]` : G, PG, R, R18
  - `filter[streamers]`, `filter[streamingPlatform]`
  - `filter[averageRating]` — plage d'approbation communautaire
  - `filter[userCount]` — plage
  - `filter[episodeCount]`, `filter[episodeLength]` — min / max en minutes
  - `filter[chapterCount]`
  - `filter[nsfw]` : Boolean
- Tri : 11 tris — `averageRating`, `-averageRating`, `popularityRank`, `ratingRank`, `userCount`, `favoritesCount`, `startDate`, `-startDate`, `episodeCount`, `createdAt`, `-createdAt`
- Champs anime :
  - `slug`, `canonicalTitle`, `titles` — `en`, `en_jp`, `ja_jp` — `abbreviatedTitles`
  - `synopsis`, `description`
  - `averageRating` — 0-100 — `ratingFrequencies` — échelle 20 pas — `ratingsCount`
  - `popularityRank`, `ratingRank`, `userCount`, `favoritesCount`
  - `status`, `subtype`, `ageRating` — `ageRatingGuide`
  - `startDate`, `endDate`, `nextRelease`
  - `episodeCount`, `episodeLength`, `totalLength`
  - `posterImage` — `tiny`, `small`, `medium`, `large`, `original` — `coverImage` — `tiny`, `small`, `large`, `original`
  - `youtubeVideoId` — bande-annonce
  - `categories`, `genres`
  - `studios`, `producers`
  - `streamingLinks` — `title`, `url`, `subs` : [langues], `dubs` : [langues]
  - `mappings` — `externalSite`, `externalId` — `myanimelist/anime`, `anilist/anime`, `anidb`, `thetvdb`, `trakt`, `mangaupdates`
- Relations (`include=`) : `genres`, `categories`, `episodes`, `chapters`, `characters`, `mediaRelationships`, `productions`, `castings`, `staff`, `reviews`, `streamingLinks`
- Endpoints : `/anime`, `/anime/{id}`, `/anime/{id}/episodes`, `/anime/{id}/characters`, `/anime/{id}/staff`, `/manga`, `/manga/{id}`, `/manga/{id}/chapters`, `/episodes/{id}`, `/characters/{id}`, `/people/{id}`, `/producers/{id}`, `/genres`, `/categories`, `/users/{id}`, `/users/{id}/libraryEntries`, `/users/{id}/favorites`, `/library-entries`
- `library-entries` : `status` : current, planned, completed, on_hold, dropped — `progress`, `rating` : 1-10 par 0.5 — `ratingTwenty` — `notes`, `private` : Boolean, `reconsuming`, `reconsumeCount`, `volumesOwned`

## 5. Simkl — https://api.simkl.com — docs : https://api.simkl.org
- Auth : `client_id` — header `simkl-api-key` — OAuth2 / PIN — `GET /oauth/pin?client_id=` — `device_code`, `user_code`, `verification_url`, `expires_in`, `interval`
- IDs — `ids` :
  - `simkl` : Int — seul entier — `slug` : String
  - `imdb` : tt…, `tmdb`, `tvdb`, `tvdbslug`, `traktslug`, `letterboxd` — films
  - `mal`, `anidb`, `anilist`, `kitsu` — anime
  - `mdlslug` — MyDramaList
  - Acceptés en requête, non renvoyés : `crunchyroll`, `netflix`, `hulu`, `anisearch`, `animeplanet`, `livechart`, `anfo`, `ann`, `tvcom`, `zap2it`, `mdl`, `boxd`
- Recherche texte : `GET /search/{type}?q=&page=&limit=&extended=` — `type` : movie, tv, anime — `page` défaut 1 — cap 20 — `limit` défaut 10 — cap 50 — `extended` : simple, full — full ajoute `all_titles[]`, `url`, `ep_count`, `rank`, `status`, `ratings{simkl,imdb,mal}`
- Recherche par ID : `GET /search/id?imdb=&tmdb=&tvdb=&mal=&anidb=&anilist=&kitsu=&livechart=&anisearch=&animeplanet=&type=&title=&year=&client_id=`
- Résolution ID : `GET /redirect?to=simkl&simkl=&imdb=&tmdb=&tvdb=&mal=&anidb=&anilist=&kitsu=&livechart=&anisearch=&animeplanet=&crunchyroll=&netflix=&hulu=&title=&year=&season=&episode=&type=` — `type` : movie, tv, anime, show — `to` : simkl — réponse 301 — header `Location`
- Détail : `GET /movies/{id}`, `GET /tv/{id}`, `GET /anime/{id}`, `GET /tv/episodes/{id}`, `GET /anime/episodes/{id}`
- Champs anime :
  - `title`, `en_title`, `year`, `type` : anime, `anime_type` : tv, movie, ova, ona, special
  - `ids`
  - `rank`, `droprate`
  - `poster`, `fanart`
  - `overview`, `genres`, `network`, `status` : ended, returning, canceled — `status_additional`
  - `first_aired`, `last_aired`, `airs` — `day`, `time`, `timezone`
  - `total_episodes`, `year_start_end`, `season_name_year`
  - `mapped_tvdb_seasons` : [Int]
  - `studios` — `id`, `name`
  - `alt_titles` — `name`, `type`
  - `trailers` — `name`, `youtube`, `size`
  - `ratings` — `simkl` — `rating`, `votes` — `imdb`, `mal`
  - `recommendations` — `title`, `year`, `ids`, `poster`
  - `episodes` — `season`, `episode`, `title`, `aired`, `description`, `img`
- Parcours : `GET /tv/genres/{genre}/{type}/{country}/{network}/{year}/{sort}?client_id=` — `GET /anime/genres/{genre}/{type}/{country}/{network}/{year}/{sort}`
- Recommandations aléatoires : `POST /search/random?service=&type=&genre=&rating_from=&rating_to=&rank_limit=&year_from=&year_to=&limit=&client_id=`
- Liste utilisateur : `status` : watching, plantowatch, completed, hold, dropped — `rating` : 1-10 — `watched_episodes`, `rewatched`
- Champs CloudStream — `SimklApi.Ids` : `simkl`, `slug`, `imdb`, `zap2it`, `tmdb`, `offen`, `tvdb`, `mal`, `anidb`, `anilist`, `traktslug`

## 6. TMDB — The Movie Database — API v3 — https://api.themoviedb.org/3
- Auth : `api_key` ou `Authorization: Bearer` — clé lecture
- Paramètres communs : `language` — BCP-47 — `en-US`, `fr-FR`, `ja-JP` — `page` — 1-500 — `region` — ISO-3166-1 — `include_adult` : Boolean — `append_to_response`
- Recherche :
  - `GET /search/movie?query=&page=&language=&region=&include_adult=&year=&primary_release_year=`
  - `GET /search/tv?query=&page=&language=&first_air_date_year=&year=`
  - `GET /search/person?query=&page=&language=`
  - `GET /search/multi?query=&page=&language=&include_adult=`
  - `GET /search/keyword?query=&page=`
  - `GET /search/company?query=&page=`
  - `GET /search/collection?query=&page=&language=`
- Découverte :
  - `GET /discover/movie`, `GET /discover/tv`
  - `sort_by` : popularity.desc, popularity.asc, vote_average.desc, vote_average.asc, vote_count.desc, vote_count.asc, primary_release_date.desc, primary_release_date.asc, first_air_date.desc, first_air_date.asc, revenue.desc, revenue.asc, original_title.asc, title.asc, name.asc
  - `with_genres` — IDs — virgule = AND — pipe = OR
  - `without_genres`
  - `with_cast`, `with_crew`, `with_people`
  - `with_companies`, `with_networks`, `with_watch_providers` + `watch_region`
  - `with_original_language`, `with_keywords`, `without_keywords`
  - `primary_release_year`, `primary_release_date.gte`, `primary_release_date.lte`, `release_date.gte`, `release_date.lte`, `first_air_date.gte`, `first_air_date.lte`
  - `vote_average.gte`, `vote_average.lte`, `vote_count.gte`, `vote_count.lte`
  - `with_runtime.gte`, `with_runtime.lte`
  - `certification`, `certification.lte`, `certification_country`
  - `include_adult`, `include_video`, `include_null_first_air_dates`
  - `year`, `region`
- Listes : `/movie/popular`, `/movie/top_rated`, `/movie/upcoming`, `/movie/now_playing` — `/tv/popular`, `/tv/top_rated`, `/tv/airing_today`, `/tv/on_the_air` — `/trending/{media_type}/{time_window}` — `time_window` : day, week
- Détail film : `GET /movie/{id}?language=&append_to_response=` — `belongs_to_collection`, `budget`, `revenue`, `runtime`, `release_date`, `status`, `tagline`, `overview`, `title`, `original_title`, `original_language`, `adult`, `video`, `popularity`, `vote_average`, `vote_count`, `genres`, `production_companies`, `production_countries`, `spoken_languages`, `poster_path`, `backdrop_path`, `homepage`, `imdb_id`
- Détail série : `GET /tv/{id}` — `name`, `original_name`, `overview`, `first_air_date`, `last_air_date`, `status`, `type`, `number_of_seasons`, `number_of_episodes`, `networks`, `created_by`, `episode_run_time`, `genres`, `homepage`, `in_production`, `languages`, `last_episode_to_air`, `next_episode_to_air`, `origin_country`, `original_language`, `popularity`, `poster_path`, `backdrop_path`, `production_companies`, `production_countries`, `seasons` — `air_date`, `episode_count`, `id`, `name`, `overview`, `poster_path`, `season_number`, `vote_average` — `spoken_languages`, `tagline`, `vote_average`, `vote_count`
- Saison : `GET /tv/{id}/season/{season_number}?language=` — `episodes` — `air_date`, `episode_number`, `episode_type`, `id`, `name`, `overview`, `production_code`, `runtime`, `season_number`, `show_id`, `still_path`, `vote_average`, `vote_count`, `crew`, `guest_stars`
- Épisode : `GET /tv/{id}/season/{n}/episode/{m}?language=` — `air_date`, `episode_number`, `episode_type`, `name`, `overview`, `production_code`, `runtime`, `season_number`, `still_path`, `vote_average`, `vote_count`, `crew`, `guest_stars`
- Sous-ressources : `/credits` — `cast` — `id`, `name`, `character`, `profile_path`, `order` — `crew` — `job`, `department` — `/videos` — `key`, `site` : YouTube, `type` : Trailer, Teaser, Clip — `/images` — `backdrops`, `posters`, `logos` — `file_path`, `width`, `height`, `vote_average`, `iso_639_1` — `include_image_language=en,null` — `/similar`, `/recommendations`, `/keywords`, `/reviews`, `/release_dates` — par pays — `certification` — `/watch/providers` — par région — `/external_ids` — `imdb_id`, `tvdb_id`, `facebook_id`, `instagram_id`, `twitter_id`
- Genres : `GET /genre/movie/list?language=`, `GET /genre/tv/list?language=` — `id`, `name`
- Personne : `GET /person/{id}` — `name`, `biography`, `birthday`, `deathday`, `place_of_birth`, `profile_path`, `known_for_department`, `popularity`, `also_known_as` — `/person/{id}/movie_credits`, `/person/{id}/tv_credits`, `/person/{id}/combined_credits`, `/person/{id}/images`
- Enrichissement dans les apps : Zangetsu — `TMDB backdrops for anime` — affiches / fonds d'écran — SkyStream (fork CloudStream) — `TMDB metadata enrichment`

## 7. TVDB — TheTVDB — API v4
- Auth : clé API + JWT — `Authorization: Bearer`
- Recherche : `GET /search?query=&type=&language=` — `type` : series, movie, person
- Série : `GET /series/{id}?meta=translations` — `name`, `slug`, `overview`, `firstAired`, `lastAired`, `status` : Continuing, Ended — `originalCountry`, `originalLanguage`, `averageRuntime`, `episodeCount`, `seasonCount`, `image`, `poster`, `fanart`, `banner`, `genres`, `networks`, `studios`, `airsDays`, `airsTime`, `rating`, `score`
- Épisodes : `GET /series/{id}/episodes/{season-type}?season=&page=` — `season-type` : default, dvd, absolute, alternate — `episodes` — `name`, `overview`, `aired`, `seasonNumber`, `number`, `absoluteNumber`, `image`, `runtime`, `finaleType`
- Saison : `GET /series/{id}/seasons/{season-type}` — `seasons` — `number`, `name`, `image`
- Personnes : `GET /series/{id}/cast`, `GET /series/{id}/crew` — `name`, `character`, `image`, `role`
- Traductions : `GET /series/{id}/translations/{language}` — `name`, `overview`
- Ordres d'épisodes : airdate, DVD, absolute
- Langue de repli : anglais si traduction manquante
- Mapping : Anime-Lists — `anime-list-full.xml`, `anime-list-master.xml` — AniDB ID → TVDB ID — studio — mapping épisodes — TMDB / TVDB ID

## 8. AniDB — https://anidb.net — API HTTP / UDP
- Recherche : base locale `anime-titles.xml.gz` — titres toutes langues — correspondance floue
- Anime — champs :
  - `aid`, `titles` — `type` : main, official, short, synonym — `lang` : x-jat, en, ja — `title`
  - `year`, `type` : TV Series, Movie, OVA, ONA, Special, Music Video, Other
  - `nr_of_episodes`, `highest_episode_number`, `special_ep_count`, `special_count`, `credit_count`, `other_count`, `trailer_count`, `parody_count`
  - `air_date`, `end_date`, `url`, `picname`
  - `rating`, `vote_count`, `temp_rating`, `temp_vote_count`, `average_review_rating`, `review_count`
  - `is_18_restricted`
  - `ann_id`, `allcinema_id`, `animenfo_id`, `anidb_updated`
  - `description` — résumé
  - `categories` — genres / tags — `weight`
  - `characters` — `id`, `name`, `type` : main, secondary, appears — `seiyuu`
  - `creators` — `id`, `name`, `type` : Direction, Series Composition, Character Design, Music, Original Work
  - `relations` — `type` : sequel, prequel, same setting, alternative setting, alternative version, side story, parent story, summary, full story, other — `aid`
  - `resources` — liens externes — `type` : ANN, MAL, AniList, Official
  - `tags` — `name`, `weight`, `localspoiler`, `globalspoiler`
- Épisode : `eid`, `episode_number`, `title_eng`, `title_jap`, `title_romaji`, `length`, `aired`, `rating`, `vote_count`
- Limite : 2 requêtes / 5 secondes — cache local obligatoire
- Mapping : `tvdbid`, `tmdbid`, `imdbid` — via Anime-Lists

## 9. Autres sources
- Anify — épisodes : `title`, `description`, `thumbnail`, `airDate`, `episodeNumber`, `seasonNumber` — IDs : AniList, MAL, AniDB, Kitsu
- AniSkip — `GET /v2/skip-times/{malId}/{episodeNumber}?types[]=op&types[]=ed&episodeLength=` — `results` — `interval` — `startTime`, `endTime` — `skipType` : op, ed — `skipId`, `episodeLength`
- Shikimori — trackers Aniyomi / Mihon / Anikku / AniZen — `GET /api/animes?search=&order=&kind=&status=&season=&score=&genre=&studio=&duration=&rating=&mylist=` — `kind` : tv, movie, ova, ona, special, music, tv_13, tv_24, tv_48 — `status` : anons, ongoing, released — `order` : id, ranked, kind, popularity, name, aired_on, episodes, status, random — `rating` : g, pg, pg_13, r, r_plus, rx — champs : `id`, `name`, `russian`, `image` — `original`, `preview`, `x96`, `x48` — `url`, `kind`, `score`, `status`, `episodes`, `episodes_aired`, `aired_on`, `released_on`
- Bangumi — trackers Aniyomi / Mihon / Anikku — `GET /v0/search/subjects?keyword=&type=&tag=&sort=&limit=&offset=` — `type` : 1 livre, 2 anime, 3 musique, 4 jeu, 6 réel — `sort` : match, heat, rank, score — champs : `id`, `type`, `name`, `name_cn`, `summary`, `date`, `images` — `large`, `common`, `medium`, `small`, `grid` — `eps`, `eps_count`, `volumes`, `collection` — `wish`, `collect`, `doing`, `on_hold`, `dropped` — `rating` — `rank`, `score`, `total`, `count`
- MangaUpdates — trackers Aniyomi / Mihon / Dartotsu — `GET /v1/series/search` — `search`, `type` : Manga, Manhwa, Manhua, Novel, OEL, Doujinshi — `status` : Ongoing, Complete, Hiatus, Cancelled — `genres` — `include` / `exclude` — `year` — `rating` — champs : `title`, `description`, `image` — `url` — `year`, `type`, `status`, `genres`, `authors`, `artists`, `publishers`, `rating`, `rank`
- Trakt — Mangayomi / SkyStream — `GET /search/movie,show?query=&fields=` — `fields` : title, tagline, overview, people, translations, aliases — `GET /shows/{id}?extended=full` — `title`, `year`, `ids` — `trakt`, `slug`, `tvdb`, `imdb`, `tmdb` — `overview`, `first_aired`, `airs` — `day`, `time`, `timezone` — `runtime`, `certification`, `network`, `country`, `status`, `rating`, `votes`, `comment_count`, `genres`, `aired_episodes`
- Anime-Planet — Dartotsu v1.2.1 — service de tracking — IDs : `animeplanet`
- AniSearch — ID Simkl — `anisearch`
- LiveChart.me — ID Simkl — `livechart`
- Anime News Network (ANN) — ID Simkl / AniDB — `ann`
- MangaBaka — Dartotsu — service de tracking
- Hikka — Mihon — tracker manga
- anime-offline-database — manami-project/anime-offline-database — JSON hebdomadaire — champs : `title`, `type` : TV, MOVIE, OVA, ONA, SPECIAL — `episodes`, `picture`, `thumbnail`, `status`, `animeSeason` — `season`, `year` — `synonyms`, `relations`, `tags`, `sources` — MAL, ANIDB, ANILIST, KITSU, ANISEARCH, ANIME-PLANET, LIVECHART, ANN, SIMKL, TRAKT — `score`, `scored_by`, `rank`, `popularity`, `members`, `favorites`, `duration`, `rating`, `start_date`, `end_date`, `broadcast`, `studios`, `producers`, `licensors`, `genres`, `explicit_genres`, `themes`, `demographics`
- MALSync — malsync/malsync — intégration MAL / AniList / Kitsu / Simkl — suivi auto d'épisodes — scrobble

## 10. Enrichissement metadata par app
- CloudStream — recloudstream/cloudstream :
  - Comptes — `Settings → Account` : MAL, Kitsu, AniList, Simkl — sync — `SyncRepo`
  - Sous-titres — `Settings → Account` : OpenSubtitles, SubDL — `SubtitleRepo` — AniSkip — `PlainAuthRepo` — `animeSkipApi`
  - Sous-titres — `Player → Sources → Subtitles` : `Load from provider`, `Load from file`, `Load from Internet` — OpenSubtitles (login requis), Addic7ed, Index Subtitles — `Load First Available`
  - Sous-titres — `Settings → Player → Subtitles` : police, taille, couleur, fond — aperçu — `Auto-Select Language` : None + langues — `Sync Subtitles` : délai positif / négatif
  - Recherche sync : AniList — `GetSearchMedia`, `Media`, `SeasonMedia` — MAL — `search(name)` — limite 25 — `title`, `id`, `url`, `mainPicture.large / medium`
  - IDs croisés : Simkl — `simkl`, `slug`, `imdb`, `zap2it`, `tmdb`, `offen`, `tvdb`, `mal`, `anidb`, `anilist`, `traktslug`
- AnyMex — RyanYuuki/AnyMex :
  - Services : AniList, MAL, Simkl — première classe — `lib/controllers/services/anilist/anilist_data.dart`, `anilist_queries.dart`, `anilist_auth.dart`, `mal/mal_service.dart`, `simkl/simkl_service.dart`, `anilist/kitsu.dart`
  - Simkl — issue #499 — IDs supportés : simkl, mal, anilist, anidb, kitsu, animeplanet, anisearch, livechart, ann, imdb, tmdb, tvdb — `GET /redirect?to=simkl&mal=` / `&anilist=` — `GET /anime/{simklId}`
  - Sections : `Upcoming Anime`, `Community Recommendations`, `Underrated Anime` — `category` : anime — `type` : ItemType.anime
  - Champs : listes, notes, progression épisodes / chapitres, planning, favoris
- Dartotsu — aayush2622/Dartotsu — Dantotsu — albertxiao/dantotsu :
  - Services : AniList (principal), MAL, Simkl, Kitsu, MangaBaka, MangaUpdates, Anime-Planet (v1.2.1)
  - `MediaService` — `Home`, `Anime`, `Manga`, `Search`, `listEditor`
  - AniList : GraphQL — filtres complexes, calendrier de diffusion, social
  - MAL : OAuth2 — `MalToken` — Isar
  - Simkl : OAuth2 — `Anime`, `ShowElement`, `MovieElement` — `idAnilist`, `idSimkl`, `idKitsu`, `idMAL`
  - Enrichissement épisodes : Anify, Jikan, Kitsu, AniSkip — `GetMediaIDs` — pont AniList ↔ MAL — miniatures d'épisodes + descriptions — Anify, Kitsu — timestamps intro / outro — AniSkip
  - Détails : `AniList Missing Sequel rail`, `released episode count`, `pull to refresh`, `prequel / sequel cards`, `private-aware list sync`, `community lists`
  - Player : sous-titres — `subtitle outline width`, `live subtitle preview`, `download several subtitles and audio tracks per episode`, `external players get stream subtitles and audio tracks`
  - Reprise : `resume shelf shows episode thumbnail, falling back to cover`
- Zangetsu — Spyou/Zangetsu :
  - Modes : Streaming, Manga, Novel — Android, Android TV, iOS (bêta)
  - Trackers : AniList, MyAnimeList, Simkl — sync listes, progression, historique — `tracker profile pictures`, `private AniList entries`, `live Simkl tracking`
  - Metadata : `TMDB backdrops for anime`, `banners`, `Anime and series details — Overview and Episodes tabs`, `episode version picker`, `Anime filler badges`, `named seasons`, `each episode's rating, runtime and air date`, `when the next episode airs`, `Coming soon`
  - Stremio addons : `Add, manage, enable and reorder`, `Browse addon catalogues on Home`, `search tabs and filters for type, catalogue and genre`
  - Player : `online subtitle search`, `subtitle timing and translation controls`, `subtitle styling and positioning`, `automatic subtitle downloads`, `intro and outro skipping`, `seek thumbnails`
  - Sources : JavaScript, CloudStream .cs3, Aniyomi / Mihon extensions
- Aniyomi — aniyomiorg/aniyomi :
  - Trackers : MyAnimeList, AniList, Kitsu, MangaUpdates, Shikimori, Simkl, Bangumi
  - `Categories to organize your library`, `Schedule updating your library for new chapters / episodes`, `Related entries support`
  - Player : configurable — options et réglages — `player` Android
- Anikku — komikku-app/anikku — base Aniyomi :
  - Trackers : MyAnimeList, AniList, Kitsu, Simkl, Shikimori, Bangumi
  - `Auto 2-way sync progress with trackers`
  - `Anime Recommendations showing community recommends from Anilist, MyAnimeList`
  - `Edit Anime Info manually, or fill data from MyAnimeList, Kitsu, Shikimori, Bangumi, Simkl`
  - `Tracking filter — filter your tracked anime`
  - `Android TV`, `Fire TV`
- AniZen — base Aniyomi / Anikku :
  - Trackers : MAL, AniList, Kitsu, Shikimori, Simkl — 5 trackers
  - `Series Season Switcher on detail pages`, `AI-powered recommendations on every detail page`, `Multi-select library with bulk operations`, `Library Context Ingestion`
- Saikou :
  - Client AniList uniquement — stream / download Anime & Manga — AniList : titres, listes, progression, recherche
- Mihon — mihonapp/mihon — Tachiyomi :
  - Trackers : MAL, AniList, Kitsu, Shikimori, Bangumi, Hikka, MangaUpdates
  - `Fetch details from AniList` — manga local — écrit `details.json` + `ComicInfo.xml` (+ cover optionnelle)
  - `Manga info edit`
- TachiyomiSY — cfouche3005/TachiyomiSY :
  - Trackers : MyAnimeList, AniList, Kitsu, MangaUpdates, Shikimori, Bangumi
  - `Manga recommendations — uses MAL and Anilist, as well as Neko Similar Manga for Mangadex manga`
  - `Tracking filter — filter your tracked manga`
  - `Library search engine — includes exclude, quotes as absolute`
- Mangayomi — kodjodevf/mangayomi :
  - Trackers : MyAnimeList, AniList, SIMKL, Trakt, Kitsu
  - Lecture locale, lecteur configurable, catégories de bibliothèque, thèmes clair / sombre, sauvegarde

## 11. Sous-titres — sources metadata
- OpenSubtitles — CloudStream — login : nom d'utilisateur + mot de passe — `Settings → Account → OpenSubtitles` — recherche par titre / hash — langues
- SubDL — CloudStream — `SubtitleRepo(subDlApi)`
- Addic7ed — CloudStream — `Load from Internet` — pas de login
- Index Subtitles — CloudStream — `Load from Internet` — instable
- AniSkip — CloudStream, Dartotsu, Dantotsu — timestamps op / ed — `PlainAuthRepo(animeSkipApi)`
- Zangetsu — `online subtitle search`, `automatic subtitle downloads`, `subtitle timing`, `subtitle translation controls`
- SkyStream — akashdh11/skystream — `Subtitle search also asks Stremio subtitle add-ons, and OpenSubtitles' own Stremio add-on — film or episode with IMDb id finds subtitles with no key or account` — `SubSource now finds Chinese subtitles` — `Subtitle style — size, colours, background, outline, position, bold, font, text opacity and encoding`

## 12. Langues — titres / synopsis / sous-titres
- AniList : `title.romaji`, `title.english`, `title.native`, `title.userPreferred`
- MAL : `title`, `alternative_titles.en`, `alternative_titles.ja`, `alternative_titles.synonyms`
- Jikan : `title`, `title_english`, `title_japanese`, `title_synonyms`
- Kitsu : `titles.en`, `titles.en_jp`, `titles.ja_jp`, `canonicalTitle`, `abbreviatedTitles`
- TMDB : `language` — `title`, `overview`, `tagline` traduits — `original_language`, `original_title` / `original_name` — `include_image_language=en,null`
- TVDB : traductions par langue — repli anglais
- AniDB : titres `x-jat`, `en`, `ja` — `main`, `official`, `short`, `synonym`
- Simkl : `title`, `en_title`, `alt_titles`
- Kitsu voix : `characters[].locale` — `ja_jp`, `en` — `voice_cast` — `Japanese`, `English`, `French`, `German`
- CloudStream sous-titres : `Auto-Select Language` — langues + None

## 2. Sous-titres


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

## 3. Trackers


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

## 4. Autres outils de recherche


# 1. CloudStream — recloudstream/cloudstream

## 1.1. Recherche de titres
- Recherche globale : 1 requête, tous les fournisseurs installés, en simultané
- Recherche par fournisseur : 1 fournisseur sélectionné
- Portée : films, séries, anime, dessins animés, direct, sports
- Résultats : affiche, description, épisodes, regroupés par extension
- Types de médias : films, séries, anime, autres
- Filtres : genre, année de sortie, popularité, numéro d'épisode, numéro de saison

## 1.2. Recherche dans les sources / extensions
- Réglages → Extensions → Ajouter un dépôt
- Dépôts : code court (ex. megarepo), lien de dépôt
- Extensions : par langue (anglais, non-anglais, anime, turc, arabe, hindi, indonésien, français, espagnol)
- Fournisseurs : directs (site de streaming), méta (TMDB, Trakt)
- Méthodes : search(query), getMainPage(page, request), load(url)
- Préférences : fournisseur de l'accueil, fournisseurs inclus dans la recherche, types de médias préférés

## 1.3. Recherche TMDB / Trakt (méta-fournisseurs)
- TMDB : métadonnées films et séries, sans liens de lecture directs
- Trakt : métadonnées films et séries, sans liens de lecture directs
- Redirection de synchronisation : CrossTmdbProvider, SyncRedirector

## 1.4. Recherche de sous-titres
- Sources : extension (automatique), fichier local, internet
- Fournisseurs en ligne : OpenSubtitles (compte requis), SubDL (compte requis), Addic7ed (sans compte)
- Recherche : Réglages → Lecteur → Sous-titres → langues de téléchargement
- Langues de téléchargement par défaut : anglais
- Options : langue de sélection automatique, famille de police, taille, synchronisation (avancer / reculer)
- Chargement : Lecteur → Source → Charger depuis un fichier, Charger depuis internet

## 1.5. Recherche d'épisodes
- Liste d'épisodes par titre, avec numéro d'épisode et de saison
- Filtre : numéro d'épisode, numéro de saison

## 1.6. Bibliothèque
- Signets
- Historique de visionnage
- Téléchargements : section Téléchargements, qualité au choix

# 2. AnyMex — RyanYuuki/AnymeX

## 2.1. Recherche anime / manga / novels
- Services : AniList, MyAnimeList, Simkl
- Types : anime, manga, novel
- Recherche avancée (bêta) : filtres avancés
- Filtre adulte : isAdult
- Filtre direct depuis la page de détails
- Historique de recherche : par service
- Recherche de chapitres : sélecteur de scanlator, regroupement de scans (ComicK)
- Recherche de sources : HiAnime (API), HiAnime (Scraper), Gogoanime, YugenAnime, AniVibe, HiddenLeaf, MangaFire
- Sources novels : NovelBuddy, Wuxia Click

## 2.2. Filtres de recherche avancée AniList
- Genres : inclusion, exclusion
- Tags : inclusion, exclusion, rang minimum de tag
- Format : TV, TV_SHORT, MOVIE, SPECIAL, OVA, ONA, MUSIC, MANGA, NOVEL, ONE_SHOT
- Statut : FINISHED, RELEASING, NOT_YET_RELEASED, CANCELLED, HIATUS
- Saison : WINTER, SPRING, SUMMER, FALL
- Année : année de saison, année de début, plage de dates de début
- Source : ORIGINAL, MANGA, LIGHT_NOVEL, VISUAL_NOVEL, VIDEO_GAME, NOVEL, WEB_NOVEL
- Pays d'origine : JP, KR, CN, TW
- Score : minimum, maximum, moyenne
- Épisodes : minimum, maximum
- Durée : minimum, maximum
- Chapitres : minimum, maximum
- Volumes : minimum, maximum
- Sur la liste : onList (oui / non)
- Licencié : isLicensed, licensedBy
- Tri : POPULARITY_DESC, SCORE_DESC, TRENDING_DESC, FAVOURITES_DESC, START_DATE_DESC, START_DATE, TITLE_ROMAJI, TITLE_ENGLISH, EPISODES_DESC, UPDATED_AT_DESC, SEARCH_MATCH

## 2.3. Recherche dans la bibliothèque
- Tri : ajouté, tri et inversion d'onglets (anime et manga)
- Tri dans la bibliothèque et dans l'historique
- Favoris : anime, manga, novels
- Listes personnalisées MAL
- Listes : en cours, terminés, planifiés, abandonnés
- Indicateur d'épisode vu
- Recherche dans les épisodes : métadonnées d'épisode, chapitres d'ouverture et de fin

## 2.4. Recherche dans les réglages
- Recherche dynamique des réglages

## 2.5. Recherche de modèles IA / recommandations IA
- AI Picks : recommandations IA
- Recherche de modèles : découverte dynamique de modèles (AniZen, voir section 7 ; AnyMex : correctif AI Picks documenté)

## 2.6. Recherche de personnages
- Cartes de personnages

## 2.7. Langues
- Plus de 40 langues
- Réglage : Réglages → Contenu et préférences → Langue

# 3. Dartotsu — aayush2622/Dartotsu

## 3.1. Recherche unifiée
- Types de recherche : ANIME, MANGA, CHARACTER, STAFF, STUDIO, USER
- Services : AniList, MyAnimeList, Simkl, Kitsu, MangaBaka, MangaUpdates, Anime-Planet
- Saisie : anti-rebond 500 ms après la frappe
- Historique récent : persistant, effaçable
- Pagination : défilement infini
- Affichage des résultats : grille, liste, bannière

## 3.2. Filtres de recherche (AniList)
- Tri : options de tri AniList
- Format : TV, TV_SHORT, MOVIE, SPECIAL, OVA, ONA, MUSIC, MANGA, NOVEL, ONE_SHOT
- Statut : FINISHED, RELEASING, NOT_YET_RELEASED, CANCELLED, HIATUS
- Source : ORIGINAL, MANGA, LIGHT_NOVEL, VISUAL_NOVEL, VIDEO_GAME, NOVEL, WEB_NOVEL
- Saison : WINTER, SPRING, SUMMER, FALL
- Année : année de saison
- Pays : JP, KR, CN, TW
- Genres : inclusion, exclusion, avec recherche dans les pastilles
- Tags : inclusion, exclusion, avec recherche dans les pastilles, genres / tags en cache
- Contenu adulte : oui / non
- Filtre : pas dans la liste (not-in-list, AniList)
- Application : réinitialise la page à 1, relance la requête

## 3.3. Recherche de personnages / staff / studios / utilisateurs
- Personnages : par nom
- Staff : par nom (réalisateurs, scénaristes, animateurs, doubleurs)
- Studios : par nom (studios d'animation, producteurs)
- Utilisateurs : par nom d'utilisateur
- Fiches : personnages (description, sexe, date de naissance, médias, doubleurs), staff (biographie, métiers, médias, personnages doublés), studios (studio d'animation oui / non, œuvres populaires)

## 3.4. Recherche dans la bibliothèque
- Recherche locale : LocalListStore, hors ligne, sans réseau
- Portée : titres, tags, statuts
- Compteurs : non lus / non vus, nombre de chapitres récupérés
- Filtres de listes personnalisées : déplacés dans les onglets

## 3.5. Recherche dans les sources / extensions
- Écrans : ExtensionsAnimeScreen, ExtensionsMangaScreen, ExtensionsSearchScreen
- Méthodes : getPopular(page), getLatestUpdates(page), search(query, page, filters), getDetail(media), getVideoList(episode), getPageList(episode), getPreference()
- Types : anime, manga, novel
- Option : masquer les sources 18+ des flux d'extensions et du sélecteur de sources
- Sources locales : AnimeLocalSource (fichiers locaux)

## 3.6. Recherche d'épisodes
- Calendrier de diffusion : calendrier de sortie manga, calendrier anime
- Compteur non vus sur les cartes
- Prochain épisode : date et heure de diffusion

## 3.7. Identification par image
- Identification d'anime à partir d'une capture d'écran

# 4. Dantotsu — albertxiao/dantotsu

## 4.1. Recherche anime / manga
- Source de métadonnées : AniList (client AniList uniquement), MyAnimeList (synchronisation)
- Portée : anime, manga, films, séries
- Recherche par mot-clé
- Listes : tendances, populaires, en cours, par score
- Détails : synopsis, personnages, staff, notes, compte à rebours du prochain épisode

## 4.2. Recherche de personnages / staff / studios / utilisateurs
- Utilisateurs : recherche par nom
- Personnages : recherche par nom
- Studios : recherche par nom
- Staff : recherche par nom, informations staff étendues

## 4.3. Recherche de manga
- Filtres : mot-clé, genre, date de sortie, notes, autres facteurs
- Organisation de la bibliothèque : genre, année de sortie, popularité

## 4.4. Recherche dans les sources / extensions
- Extensions Aniyomi : anime, manga
- Statut des extensions : anime (fonctionnel), manga (fonctionnel), light novel (non fonctionnel)
- Ajout de dépôts : par bouton en ligne, ajout amélioré
- Aucune source intégrée

## 4.5. Recherche d'épisodes
- Calendrier de diffusion en temps réel
- Notifications : nouveaux épisodes / chapitres

# 5. Zangetsu — Spyou/Zangetsu

## 5.1. Recherche de titres
- Modes : Streaming, Manga, Novel (sources et lecteur propres à chaque mode)
- Portée : anime, films, séries, manga, light novels
- Écrans : Accueil, Recherche, Détails, Ma Liste
- Calendrier : disponible depuis Recherche

## 5.2. Recherche Stremio (addons)
- Addons : ajout, gestion, activation, réorganisation
- Catalogues d'addons : navigation sur l'accueil
- Onglets de recherche : par addon
- Filtres : type, catalogue, genre
- Types de catalogue : film, série

## 5.3. Recherche d'épisodes
- Onglets de détails : Aperçu, Épisodes
- Sélecteur de version d'épisode
- Page de visionnage portrait : vidéo, liste d'épisodes, description, contrôles

## 5.4. Recherche dans les sources / extensions
- Sources JavaScript propres
- Extensions CloudStream, Aniyomi, Mihon : chargeables sur Android, non chargeables sur iOS
- Lecteur et téléchargements : fonctionnels sur iOS

## 5.5. Recherche dans la bibliothèque
- Ma Liste : suivi, progression, historique
- Synchronisation : listes, progression, historique, entre appareils

## 5.6. Recherche de mises à jour
- Réglages → Vérifier les mises à jour (vérifie les releases GitHub, mise à jour directe)

# 6. Aniyomi — aniyomiorg/aniyomi

## 6.1. Recherche globale
- Recherche globale : toutes les sources installées, en une fois
- Recherche par source : 1 source
- Portée : anime, manga, dessins animés, séries
- Onglets : Anime, Manga, Mises à jour, Parcourir, Plus

## 6.2. Filtres de recherche par source (AnimeFilter)
- AnimeFilter.Header : en-tête, sans état
- AnimeFilter.Separator : séparateur, sans état
- AnimeFilter.Select : sélection unique, état = index
- AnimeFilter.Text : texte libre, état = chaîne
- AnimeFilter.CheckBox : case à cocher, état = booléen
- AnimeFilter.Group : groupe de filtres
- Exemples : genres, statut, types
- Passage : getFilterList(), puis searchAnimeRequest avec l'état des filtres

## 6.3. Recherche dans la bibliothèque
- Catégories : organisation anime et manga, catégories personnalisées
- Recherche : par titre, auteur, genre
- Filtres : non lus, téléchargés, commencés, suivis
- Tris : alphabétique, dernière lecture, dernier chapitre, nombre de non lus, score moyen du tracker
- Affichage : grille compacte, grille confortable, liste, grille couvertures seules

## 6.4. Recherche de chapitres / épisodes
- Liste d'épisodes par anime, liste de chapitres par manga
- Filtre : scanlator
- Tri des chapitres : alphabétique
- Indicateurs : chapitres manquants, point à côté des chapitres non lus

## 6.5. Recherche dans les sources / extensions
- Extensions : dépôts à ajouter, par langue, par type (anime, manga)
- Source locale : fichiers déjà sur l'appareil
- Filtres rapides de recherche globale : Épinglé / Toutes les sources, Avec résultats
- Option : masquer les titres déjà en bibliothèque pendant la navigation
- Scores moyens affichés dans les résultats de recherche

## 6.6. Trackers (recherche de listes)
- MyAnimeList, AniList, Kitsu, MangaUpdates, Shikimori, Simkl, Bangumi

# 7. AniZen — salmanbappi/AniZen

## 7.1. Recherche de titres
- Recherche unifiée : plusieurs sources en simultané
- Portée : anime, films
- Lignes par défaut : Populaire, Récent (depuis les sources)
- Recherche enregistrée : voir 7.2

## 7.2. Recherches enregistrées (Feed)
- Recherches sauvegardées : requête mot-clé + configuration de filtres, épinglée en ligne de flux auto-actualisée
- Filtres de ligne : genre, année, état, type
- Tri des lignes : glisser-déposer
- Emplacement : onglet principal, section de navigation
- Catégories de flux : sections personnalisées, ordre par glisser-déposer
- Onglet Flux unifié : dernières entrées, recherches enregistrées, plusieurs sources

## 7.3. Recherche d'épisodes / franchise
- Filtrage de franchise : strict, préserve l'ordre de visionnage
- Relations officielles : intégrées, filtrage et ordre de visionnage
- Note MIXED : option de note dans les sources
- Pré-chargement de l'épisode suivant : résolution des liens en arrière-plan
- Mémoire du flux préféré : hébergeur et qualité préférés par anime
- Saut des fillers : automatique, selon les informations de suivi
- Saut d'intro : base AniSkip, bouton de saut

## 7.4. Recherche de modèles IA
- Fournisseurs multiples : multi-provider
- Découverte dynamique des modèles
- Sélecteur de processeur LLM : Gemini, Groq (inférence rapide), autres
- Architecture de bascule 3 niveaux
- Assistant IA : conversationnel, lit les journaux d'erreurs et les traces, analyse la bibliothèque, recommandations personnalisées, résumés de versions (Groq, Gemini)
- Invite système personnalisée : remplace le comportement par défaut de l'assistant
- Recommandations IA : sur chaque page de détails

## 7.5. Recherche dans les sources / extensions
- Extension Stores : prise en charge étendue des dépôts d'extensions, protobuf, index v2
- Cartographie des sources de dépôts : dépôt GitHub (propriétaire / dépôt) d'origine de chaque extension
- Surveillance de santé des extensions : latence, nœuds en ligne, métriques de connexion
- Export de diagnostic : statistiques de santé, statuts de résolution, journaux, vers le presse-papiers

## 7.6. Recherche dans la bibliothèque
- Dossiers de bibliothèque : groupes d'anime dans des sous-dossiers repliables, dans les catégories
- Statistiques de comportement : cartes de chaleur hebdomadaires, affinité de genre, répartition par statut, 30 derniers jours, heures de visionnage préférées, titres les plus vus
- Distribution des notes : notes locales + trackers synchronisés, moyenne
- Trackers : MAL, AniList, Kitsu, Shikimori, Simkl

## 7.7. Recherche de fichiers / téléchargements
- Téléchargeur multi-thread : découpage par plages d'octets, reprise, 5 tentatives avec délai exponentiel
- Prise en charge : HLS, DASH, sous-titres VTT / ASS / SRT téléchargés avec la vidéo
- Couvertures personnalisées : fichier local, URL web

# 8. Mihon — mihonapp/mihon

## 8.1. Recherche de manga
- Recherche par source : 1 source, avec filtres
- Recherche globale : toutes les sources actives, en une fois
- Portée : manga, manhwa, manhua, webtoons, comics
- Filtres rapides de recherche globale : Épinglé / Toutes les sources, Avec résultats
- Option : masquer les titres déjà en bibliothèque
- Scores moyens affichés dans les résultats

## 8.2. Recherche dans la bibliothèque
- Catégories : Lecture, À lire, Terminé, personnalisées, assignation multiple, réorganisation des onglets
- Recherche : par nom, auteur, genre
- Filtres : non lus, téléchargés, commencés, suivis
- Tris : alphabétique, dernière lecture, dernier chapitre, nombre de non lus, score moyen du tracker, date de mise à jour
- Affichage : grille compacte, grille confortable, liste, grille couvertures seules
- Recherche : anti-rebond (délai de frappe)

## 8.3. Recherche de chapitres
- Filtre : scanlator
- Tri : alphabétique
- Indicateurs : chapitres manquants, point à côté des chapitres non lus
- Actions par balayage sur les chapitres

## 8.4. Recherche dans les sources / extensions
- Extensions : dépôts tiers, par langue, par note de contenu
- Sources : MangaDex, Mangakakalot, Batoto, Mangapark, Toonily, et autres
- Dépôt Keiyoushi : centaines de sources
- Filtre des sources : par langue, par note de contenu
- Source locale : dossier sélectionné, téléchargements, sauvegardes

## 8.5. Recherche de mises à jour
- Calendrier À venir : sorties à venir
- Mise à jour planifiée : par catégorie, Wi-Fi uniquement (option)
- Trackers : MyAnimeList, AniList, Kitsu, Shikimori, Bangumi

# 9. Mangayomi — kodjodevf/mangayomi

## 9.1. Recherche de titres
- Portée : manga, webtoons, comics, novels, anime, films
- Recherche multi-sources : manga, anime, novel
- Lecteur configurable : plusieurs visionneuses, sens de lecture

## 9.2. Recherche dans les sources / extensions
- Extensions : Dart, JavaScript
- Dépôts séparés : manga (index.json), anime (anime_index.json), novel (novel_index.json)
- Dépôts : kodjodevf (officiel), m2k3a, Mallyd11, Swakshan
- Langues des sources : anglais, français, indonésien, arabe, allemand, espagnol, chinois, autres
- Exemples anime : Gogoanime, AnimePahe, HiAnime, Kaido.to, DopeBox, SFlix, FrAnime
- Ajout de dépôt : Plus → Réglages → Parcourir
- Aucune source intégrée

## 9.3. Recherche dans la bibliothèque
- Catégories : organisation de la bibliothèque
- Lecture locale : contenu téléchargé
- Trackers : MyAnimeList, AniList, Kitsu, Simkl, Trakt

# 10. Anikku / Komikku — komikku-app/anikku, komikku-app/komikku

## 10.1. Anikku
- Base : Aniyomi
- Portée : anime, manga
- Recherche globale : héritée d'Aniyomi (toutes les sources, en une fois)
- Recherche par source : filtres AnimeFilter (Select, Text, CheckBox, Group)
- Onglet Flux : recherches enregistrées, lignes
- Fusion d'entrées : titres fusionnés
- Filtre contenu : filtre adulte
- Migration en masse : bibliothèque, favoris
- Synchronisation entre appareils : SyncYomi, Google Drive
- Thème automatique : par couverture

## 10.2. Komikku
- Base : Mihon / TachiyomiSY
- Portée : manga, webtoons, comics
- Suggestions / recommandations : toutes les sources
- Recherche globale : héritée de Mihon (toutes les sources, en une fois)
- Recherche dans la bibliothèque : nom, auteur, genre ; filtres non lus, téléchargés, suivis ; tris alphabétique, dernière lecture, dernier chapitre, nombre de non lus
- Catégories masquées
- Thème automatique : par couverture (Subtil, Vif)
- Trackers : AniList, MyAnimeList, autres (synchronisation avancée)

# 11. Nuvio — NuvioMedia/NuvioDesktop, UmbraProjects/NuvioDesktop

## 11.1. Recherche de titres
- Écran Recherche : mode accueil, champ dans la barre de navigation, carrousel héros, lignes de catalogue
- Portée : films, séries, anime
- Préparation des flux à l'avance : recherche des flux à l'ouverture de la page de détails, à la mise en surbrillance d'un élément Continuer à regarder, expiration configurable
- Recherche Kitsu : saisons au-delà de la première, visuels par saison (Kitsu, puis AniList en repli), sans clé API

## 11.2. Recherche TMDB (Discover, lignes personnalisées)
- Types : films, séries, les deux
- Genres : n'importe lequel, tous
- Tri : ordre de tri
- Note minimum : note moyenne
- Nombre de votes minimum
- Statut de sortie
- Langue originale
- Certification US
- Durée : plage
- Année de sortie : plage
- Sociétés de production
- Casting
- Équipe
- Lignes : Parce que vous avez regardé, Terminez ce que vous avez commencé, Plus comme vos favoris, Pépites cachées, Tendances dans vos genres les plus regardés
- Lignes personnalisées : modifiables sur place, promouvables en collection sur l'accueil
- Export / import : fichier nuvio-discover-catalog, liste statique MDBList, IDs pour BingeCat, fichier de collection

## 11.3. Recherche par IA (Discover AI Rows)
- Fournisseurs : OpenAI, Anthropic, OpenAI-compatible, OpenRouter, Groq, Ollama, LM Studio
- Clé : stockée localement, jamais synchronisée
- Envoi : titres regardés, par nom uniquement, après consentement
- Correspondance : contre TMDB, titres inventés écartés

## 11.4. Recherche dans la bibliothèque locale
- Bibliothèque locale : dossiers PC, films et séries
- Correspondance TMDB : automatique, correction manuelle de la correspondance
- Recherche : films, séries, par dossier
- Correspondance anime : base Fribb (numérotation / correspondance automatique), IMDb, MyAnimeList, Kitsu, AniDB, AniList, SIMKL, TMDB, TVDB
- Images héros : Addon (par défaut), TMDB pour tout, TMDB (films) + TheTVDB (séries et anime)
- Clés : clé API TMDB, clé API TheTVDB v4

## 11.5. Recherche dans les catalogues / addons
- Addons : catalogues, recherche par addon
- Calendrier : Nuvio, Trakt, MDBList, SIMKL
- Trackers : SIMKL, MDBList, Floppy / Yamtrack (auto-hébergé), Trakt

# 12. Stremio — Stremio/stremio-addon-sdk, Stremio/stremio-addon-guide

## 12.1. Recherche dans les catalogues
- Recherche : extra search, isRequired (faux / vrai)
- Requête : search=terme, transmise au gestionnaire de catalogue
- Portée : tous les addons installés
- Correspondances partielles : oui
- Recherche par : titre, acteur, réalisateur, mot-clé, année

## 12.2. Filtres de catalogue
- Genre : extra genre, options (liste de genres de l'addon)
- Type : movie, series, channel, tv
- Pagination : extra skip, page de 100 éléments
- Date : extra date, format AAAA-MM-JJ (guide électronique natif)
- Filtres côté app : type (films, séries, les deux), genre, année (plage), note IMDb / TMDB, langue, qualité

## 12.3. Catalogues
- Catalogues : listes d'éléments méta, dans Tableau, Découvrir, Recherche
- Types : movie, series
- Exemples : Tendances, Meilleures notes, Nouveautés, Genres (Action, Comédie, Drame)
- Addons de métadonnées : IMDb, TMDB, Trakt, Letterboxd
- Addons agrégateurs : Torrentio, Jackett, Prowlarr

# 13. AniList — docs.anilist.co (API commune à AnyMex, Dartotsu, Dantotsu)

## 13.1. Recherche anime
- Texte : search
- Type : ANIME, MANGA
- Format : TV, TV_SHORT, MOVIE, SPECIAL, OVA, ONA, MUSIC, MANGA, NOVEL, ONE_SHOT
- Statut : FINISHED, RELEASING, NOT_YET_RELEASED, CANCELLED, HIATUS
- Genre : genre_in, genre_not_in
- Tag : tag_in, tag_not_in, catégorie de tag, rang minimum de tag
- Saison : WINTER, SPRING, SUMMER, FALL
- Année de saison : seasonYear
- Année de début : startDate, plage de dates de début
- Source : ORIGINAL, MANGA, LIGHT_NOVEL, VISUAL_NOVEL, VIDEO_GAME, NOVEL, WEB_NOVEL
- Pays d'origine : JP, KR, CN, TW
- Score : averageScore, averageScore_greater, averageScore_lesser, minimum, maximum
- Popularité : minimum, maximum
- Épisodes : minimum, maximum
- Durée d'épisode : minimum, maximum
- Chapitres : minimum, maximum
- Volumes : minimum, maximum
- Licencié : isLicensed, licensedBy, service de streaming
- Adulte : isAdult
- Sur la liste : onList
- Tri : POPULARITY_DESC, SCORE_DESC, TRENDING_DESC, FAVOURITES_DESC, START_DATE_DESC, START_DATE, TITLE_ROMAJI, TITLE_ENGLISH, EPISODES_DESC, UPDATED_AT_DESC, SEARCH_MATCH

## 13.2. Recherche manga
- Texte : search
- Type : MANGA
- Format : MANGA, NOVEL, ONE_SHOT
- Statut : FINISHED, RELEASING, NOT_YET_RELEASED, CANCELLED, HIATUS
- Genre : genre_in, genre_not_in
- Tag : tag_in, tag_not_in
- Source : ORIGINAL, MANGA, LIGHT_NOVEL, VISUAL_NOVEL, VIDEO_GAME, NOVEL, WEB_NOVEL
- Pays d'origine : JP, KR, CN, TW
- Score : minimum, maximum
- Chapitres : minimum, maximum
- Volumes : minimum, maximum
- Tri : POPULARITY_DESC, SCORE_DESC, TRENDING_DESC, FAVOURITES_DESC, START_DATE_DESC, TITLE_ROMAJI, TITLE_ENGLISH, UPDATED_AT_DESC, SEARCH_MATCH

## 13.3. Recherche de personnages
- Texte : par nom
- Fiche : description, sexe, date de naissance, médias, doubleurs

## 13.4. Recherche de staff
- Texte : par nom
- Fiche : biographie, métiers, médias, personnages doublés

## 13.5. Recherche de studios
- Texte : par nom
- Fiche : studio d'animation oui / non, œuvres populaires

## 13.6. Recherche d'utilisateurs
- Texte : par nom d'utilisateur
- Listes publiques : statut, score, progression, relectures, dates de début / fin, notes, listes personnalisées
- Statistiques : par genre, tag, format, année, studio, staff, doubleur

## 13.7. Recherche de diffusion
- Calendrier de diffusion : horaires des épisodes
- Filtres : épisodes à venir, 1 anime, fenêtre de temps
- Tri : le plus proche d'abord

# 14. TMDB — developer.themoviedb.org (API commune à Nuvio, Nova, CloudStream)

## 14.1. Recherche
- Recherche films : query, page, language, region, include_adult, year
- Recherche séries : query, page, language, first_air_date_year, include_adult
- Recherche personnes : query, page, language, include_adult
- Recherche collections : query, page, language
- Recherche multi : query, page, language, include_adult ; media_type (movie, tv, person)

## 14.2. Découverte films (discover/movie)
- sort_by : popularity.desc, popularity.asc, vote_average.desc, vote_average.asc, primary_release_date.desc, primary_release_date.asc, revenue.desc, revenue.asc, title.asc, title.desc
- with_genres : IDs, virgule = ET, barre verticale = OU
- without_genres : IDs
- with_cast : IDs
- with_crew : IDs
- with_companies : IDs
- with_keywords : IDs, virgule = ET, barre verticale = OU
- without_keywords : IDs
- with_people : IDs
- with_original_language : code ISO 639-1
- with_runtime_gte, with_runtime_lte
- vote_average_gte, vote_average_lte
- vote_count_gte, vote_count_lte
- primary_release_year
- primary_release_date_gte, primary_release_date_lte
- release_date_gte, release_date_lte
- year
- certification, certification_country, certification_lte
- with_release_type
- include_adult, include_video
- language, region, page

## 14.3. Découverte séries (discover/tv)
- sort_by : popularity.desc, vote_average.desc, first_air_date.desc, first_air_date.asc
- with_genres, without_genres
- with_networks
- with_keywords, without_keywords
- with_original_language
- with_runtime_gte, with_runtime_lte
- vote_average_gte, vote_count_gte
- air_date_gte, air_date_lte
- first_air_date_gte, first_air_date_lte
- first_air_date_year
- include_null_first_air_dates
- language, page, timezone

## 14.4. Listes de genres
- Genres films : GET /genre/movie/list, language
- Genres séries : GET /genre/tv/list, language

# 15. Players déjà connus

## 15.1. Player∞ — ZHINFINITY/Player-infinity
- Recherche Jellyfin : films, séries, bibliothèques du serveur, navigation par serveur
- Recherche Seerr : découverte, recherche, disponibilité, demandes de saisons, lecture directe du contenu Jellyfin disponible
- Recherche musique locale : Chansons, Albums, Artistes, Playlists, Dossiers ; recherche, tri, pochettes, files d'attente, lecture en arrière-plan
- Recherche globale : options par appui long dans les résultats
- Recherche de catalogue Stream : recherche par nom, annulation des recherches obsolètes, état de recherche conservé, chargement progressif, mise en cache, actualisation
- Recherche dans les addons / catalogues : manifestes de catalogues personnalisés persistants, plusieurs catalogues d'addons, types de catalogues arbitraires, noms de fournisseurs, IDs de catalogues, rails d'addons, changement de fournisseur
- Recherche de sources torrent : catalogues multi-sources, métadonnées magnet, sélection de source par épisode, sources classées
- Recherche de sous-titres : traduction IA des sous-titres (Gemini, DeepL, OpenAI-compatible, Google Translate, Google Traduction gratuite)
- Recherche de fichiers : dossiers, listes de lecture de dossiers, pochettes
- Moteurs : moteur Player + moteur Media3, sélection automatique / manuelle, bascule en conservant position, file, sous-titres, pistes audio, rotation
- Recherche de livres audio : Audiobookshelf, navigation, chapitres, pochettes, recherche dans la timeline

## 15.2. VLC — videolan/vlc-android
- Bibliothèque audio et vidéo : recherche complète, historique
- Recherche vocale
- Tri : albums audio, séries TV (tri intelligent)
- Recherche de fichiers : dossiers directs, index média du système
- Recherche réseau : NAS, partages, HLS, DASH
- Recherche de sous-titres : Audio et sous-titres → Sous-titres → Options → Télécharger les sous-titres ; sélection par fichier ; recherche selon les métadonnées du titre
- Sous-titres : intégrés, externes, ASS, DVD, télétexte, sous-titres codés
- Pistes : audio multiples, sous-titres multiples
- Égaliseur : 10 bandes, 31 Hz à 16 kHz

## 15.3. Nova Video Player — nova-video-player/aos-AVP
- Bibliothèque : posters et descriptions TMDB / TVDB, fichiers NFO style Kodi, pochettes à côté des vidéos
- Correspondance TMDB : automatique par nom de fichier, correction manuelle
- Sections : films, séries groupées par série et saison
- Tri : année, genre, durée, note, récemment ajouté
- Recherche Trakt : suivi, historique, reprise
- Recherche réseau : SMB v1 / v2 / v3, NFS, FTP, SFTP, UPnP / DLNA
- Recherche de fichiers : stockage interne, carte SD, emplacements réseau, vue unifiée
- Recherche de bandes-annonces : onglet Bandes-annonces (YouTube)
- Saut d'intro / outro / récap : bases TheIntroDB, IntroDB, invites activées par défaut, saut automatique séparé (désactivé par défaut)
- Clés API : clé TMDB, clé Trakt (à injecter dans donottranslate.xml)

## 15.4. Just Player — moneytoo/Player
- Sélecteur de fichiers système : Vidéos (dossiers contenant des vidéos), Navigateur de fichiers (arborescence complète)
- Modes d'accès aux fichiers : Storage Access Framework, MediaStore, accès hérité
- Sous-titres : SRT, SSA / ASS (style limité), TTML, VTT, DVB
- Chargement de sous-titres : appui long sur l'ouverture de fichier, dossier vidéo racine, détection par même nom (video.mkv → video.srt), détection HTTP / HTTPS

## 15.5. Just+ Player — just-plus-player/just-plus-player
- Navigateur : Fichiers, Réseau, Favoris ; page d'accueil TV par cartes
- Affichage fichiers : lignes, tuiles avec image fixe, colonnes sur écran large
- Informations : résolution, taille, date, point de reprise
- Recherche réseau : SMB, DLNA, TorrServer (réseau local)
- Recherche de sous-titres en ligne : manuelle, automatique quand la langue manque, correspondance par hash du fichier, OpenSubtitles et autres
- Traduction automatique des sous-titres : quand aucun sous-titre dans la langue n'existe
- Sous-titres : taille, couleur, gras, fond, contour, aperçu en direct ; deuxième ligne dans une autre langue, toujours ou seulement en pause
- Dossiers : sans permission, index média du système ; Accès à tous les fichiers (Android 11+, Réglages → Navigateur)

## 15.6. Just Player Pro — Zain-Imam/just-player-pro
- Recherche par nom de fichier : sur tout l'appareil
- Tri : 4 façons
- Recherche de titres : titre, affiche, synopsis, casting, scores
- Recherche de sous-titres : plusieurs sources
- Saut d'intro
- Suivi : Simkl
- Moteurs : Media3, moteur Player (bascule automatique)

# 16. Recherche de casque AutoEq

## 16.1. Wavelet — pittvandewitt/Wavelet
- Recherche AutoEq : par modèle de casque
- Base AutoEq : 2 000+ modèles, 5 000+ profils (selon la source)
- Courbe de correction : neutre, cible Harman
- Réglages : activation par entrée, ajustement fin
- Égaliseur graphique : 9 bandes
- Presets : bass boost, réduction des basses, treble boost, réduction des aigus, loudness, vocal boost
- Mode hérité : si l'interface est vide pendant la lecture (Tidal, YouTube, Soundcloud, VLC, Poweramp, autres)
- Portée : système, musique et vidéo

## 16.2. RootlessJamesDSP — ThePBone/RootlessJamesDSP
- Recherche AutoEq : par modèle de casque, via aeq.timschneeberger.me
- Import : courbe de correction
- Effets : limiteur, gain de sortie, compression dynamique, bass boost dynamique, égaliseur FIR interpolé, égaliseur graphique, ViPER-DDC, convolver (réponses impulsionnelles), LiveProg, modélisation analogique, largeur de scène sonore, crossfeed, pièce virtuelle (réverbération)
- Portée : médias et jeux (pas les appels, sonneries, notifications)

# 17. Recherche de paroles

## 17.1. Rush — shub39/Rush
- Recherche de paroles : Genius
- Remplissage automatique : titre en cours de lecture
- Paroles synchronisées
- Téléchargement : paroles, téléchargement par lot
- Partage : paroles
- Romanisations : japonais, chinois, coréen, hindi, pendjabi, cyrillique
- Sources d'inspiration : Fastlyrics, SongSync, LrcLib, LyricsPlus

## 17.2. AirLyrics
- Recherche de paroles : NetEase Cloud Music, Musixmatch, LRCLIB, Spicy Lyrics, Apple Music (connexion requise)
- Aperçu : avant application
- Paroles mot à mot : NetEase Cloud Music, Kugou, QQ Music
- Détection : média en cours, paroles synchronisées flottantes

## 17.3. Lyrics 2
- Recherche de paroles : par auteur, titre, quelques mots de la chanson
- Recherche : titre en cours d'écoute sur l'appareil
- Sources : Genius, ChartLyrics
- Sauvegarde : locale

# 18. Recherche dans les réglages

- AnyMex : recherche dynamique des réglages
- CloudStream : non documentée dans les sources consultées
- Dartotsu : non documentée dans les sources consultées
- Dantotsu : non documentée dans les sources consultées
- Zangetsu : non documentée dans les sources consultées (Réglages → Vérifier les mises à jour : recherche de version, pas de réglage)
- Aniyomi : non documentée dans les sources consultées
- AniZen : non documentée dans les sources consultées
- Mihon : non documentée dans les sources consultées
- Mangayomi : non documentée dans les sources consultées
- Anikku / Komikku : non documentée dans les sources consultées
- Nuvio : non documentée dans les sources consultées

# 19. Recherche de fichiers (locaux)

- CloudStream : téléchargements, section Téléchargements
- Aniyomi : source locale, fichiers sur l'appareil
- Mihon : source locale, dossier sélectionné
- Mangayomi : lecture locale, contenu téléchargé
- Dartotsu : source locale AnimeLocalSource
- VLC : bibliothèque, dossiers, index média du système
- Nova Video Player : dossiers locaux, carte SD, réseau
- Just Player / Just+ Player : navigateur de fichiers, MediaStore, Storage Access Framework
- Player∞ : dossiers, listes de lecture de dossiers
- Nuvio : bibliothèque locale, dossiers PC

# Sources / dépôts utilisés

- github.com/recloudstream/cloudstream
- deepwiki.com/recloudstream/cloudstream/4-content-discovery
- github.com/RyanYuuki/AnymeX
- github.com/aayush2622/Dartotsu
- deepwiki.com/aayush2622/Dartotsu/3.5-progress-tracking
- github.com/albertxiao/dantotsu
- github.com/Spyou/Zangetsu
- github.com/aniyomiorg/aniyomi
- github.com/salmanbappi/AniZen
- github.com/mihonapp/mihon
- github.com/kodjodevf/mangayomi
- github.com/komikku-app/anikku
- github.com/komikku-app/komikku
- github.com/NuvioMedia/NuvioDesktop
- github.com/UmbraProjects/NuvioDesktop
- github.com/Stremio/stremio-addon-sdk
- docs.anilist.co
- developer.themoviedb.org
- github.com/ZHINFINITY/Player-infinity
- github.com/nova-video-player/aos-AVP
- github.com/moneytoo/Player
- github.com/just-plus-player/just-plus-player
- github.com/Zain-Imam/just-player-pro
- github.com/pittvandewitt/Wavelet
- github.com/ThePBone/RootlessJamesDSP
- github.com/shub39/Rush
- f-droid.org/en/packages/com.andsi.airlyrics/
- f-droid.org/en/packages/it.zitzusoft.lyrics_2/
- videolan.org/vlc/download-android.html
