package dev.endlesssea.app.ui.player

import android.content.Context
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.downloads.SubtitleDownloader
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.player.EsPlayer
import okhttp3.OkHttpClient

/**
 * Helpers de recherche, téléchargement et traduction de sous-titres en ligne
 * extraits de [PlayerViewModel].
 */
internal object PlayerSubtitleHelper {

    suspend fun searchOnlineSubtitlesDetailed(
        prefs: AppPrefs,
        query: String,
        langs: String,
        season: Int?,
        episode: Int?,
        year: Int? = null,
        altTitles: List<String> = emptyList(),
        imdbId: String? = null,
        tmdbId: String? = null,
        anilistId: String? = null,
        releaseHint: String? = null,
        movieHash: String? = null,
        movieByteSize: Long? = null,
    ): SubtitleSearchOutcome {
        val keys = OnlineSubtitleKeys(
            wyzieKey = prefs.extra.wyzieApiKey.value,
            includeAiSubtitles = prefs.extra.includeAiSubtitles.value,
            openSubtitlesApiKey = prefs.extra.openSubtitlesApiKey.value,
            subdlApiKey = prefs.extra.subdlApiKey.value,
            subsourceApiKey = prefs.extra.subsourceApiKey.value,
            betaSeriesApiKey = prefs.extra.betaSeriesApiKey.value,
            jimakuKey = prefs.jimakuKey.value,
        )
        return OnlineSubtitles.searchDetailed(
            query = query,
            langs = langs,
            keys = keys,
            season = season,
            episode = episode,
            year = year,
            altTitles = altTitles,
            imdbId = imdbId,
            tmdbId = tmdbId,
            anilistId = anilistId,
            releaseHint = releaseHint,
            movieHash = movieHash,
            movieByteSize = movieByteSize,
        )
    }

    suspend fun downloadOnlineSubtitle(
        context: Context,
        http: OkHttpClient,
        prefs: AppPrefs,
        engine: EsPlayer,
        seriesTitle: String,
        sub: OnlineSubtitle,
        attachAfter: Boolean,
    ): String {
        val res = SubtitleDownloader.downloadOnlineSubtitle(
            context = context,
            http = http,
            storageRoot = prefs.storageRoot.value,
            seriesTitle = seriesTitle,
            sub = sub,
            openSubtitlesApiKey = prefs.extra.openSubtitlesApiKey.value,
        )
        return res.fold(
            onSuccess = { saved ->
                if (attachAfter) engine.addExternalSubtitle(saved.cacheUri, "${sub.lang} · ${sub.source}")
                "Sous-titre enregistré : ${saved.fileName}"
            },
            onFailure = { err ->
                "Téléchargement impossible : ${err.message ?: "erreur réseau"}"
            },
        )
    }

    suspend fun downloadSubtitleTrack(
        context: Context,
        http: OkHttpClient,
        prefs: AppPrefs,
        seriesTitle: String,
        track: SubtitleTrack,
        headers: Map<String, String>,
    ): String {
        val res = SubtitleDownloader.downloadSubtitleTrack(
            context = context,
            http = http,
            storageRoot = prefs.storageRoot.value,
            seriesTitle = seriesTitle,
            episodeTitle = seriesTitle,
            track = track,
            headers = headers,
        )
        return res.fold(
            onSuccess = { saved -> "Sous-titre enregistré : ${saved.fileName}" },
            onFailure = { err -> "Téléchargement impossible : ${err.message ?: "erreur réseau"}" },
        )
    }

    suspend fun translateAndAttachSubtitle(
        context: Context,
        prefs: AppPrefs,
        engine: EsPlayer,
        sourceUri: String,
        label: String,
        targetLangIso2: String,
    ): String {
        val provider = SubtitleTranslationProvider.of(prefs.extra.subTranslateProvider.value)
        val key = prefs.extra.subTranslateApiKey.value
        val result = SubtitleTranslator.translateToCache(
            context = context,
            sourceUri = sourceUri,
            targetLangIso2 = targetLangIso2,
            provider = provider,
            apiKey = key,
        )
        return result.fold(
            onSuccess = { translatedUri ->
                engine.addExternalSubtitle(translatedUri, "$label ($targetLangIso2)")
                "Sous-titre traduit chargé ($targetLangIso2)"
            },
            onFailure = { err ->
                "Traduction impossible : ${err.message ?: "erreur réseau"}"
            },
        )
    }
}

/**
 * Identité du média transmise à la recherche de sous-titres en ligne.
 *
 * Chantier 12-B (reste du rapport 11-L §6.1) : le helper savait déjà
 * recevoir ids/année/titres alternatifs, mais le ViewModel ne lui passait
 * que titre/langues/saison/épisode. Wyzie et OpenSubtitles v3, qui
 * exigent un IMDb/TMDB, restaient donc muets pour les films et les
 * séries non-anime (la résolution de secours AniList/ani.zip ne couvre
 * que l'anime). Tout est lu localement (fiche Room, lien tracker déjà
 * établi, file de lecture, nom de fichier du lien courant) : aucun
 * nouvel appel réseau, aucune clé, aucune télémétrie.
 */
internal data class OnlineSubtitleIdentity(
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val anilistId: String? = null,
    val year: Int? = null,
    val altTitles: List<String> = emptyList(),
    val season: Int? = null,
    val episode: Int? = null,
    val releaseHint: String? = null,
)

/** Résolution pure (testable sans Android) de [OnlineSubtitleIdentity]. */
internal object OnlineSubtitleIdentityResolver {

    private val imdbPattern = Regex("(?i)tt(\\d{5,10})")
    private val seasonEpisodePattern =
        Regex("(?i)(?:^|[^a-z0-9])s(\\d{1,2})\\s*[:._\\- ]?\\s*e(\\d{1,4})(?:[^0-9]|$)")
    private val crossPattern = Regex("(?i)(?:^|[^0-9])(\\d{1,2})x(\\d{1,4})(?:[^0-9]|$)")
    private val absolutePattern =
        Regex("(?i)(?:^|[^a-z0-9])(?:ep|episode|épisode)\\s*(\\d{1,4})(?:[^0-9]|$)")
    private val releaseTokens = setOf(
        "1080p", "720p", "2160p", "480p", "web", "webrip", "bluray", "hdtv",
        "amzn", "nf", "dsnp", "hmax", "atvp", "x264", "x265", "hevc", "av1",
        "hdr", "atmos", "aac", "dts", "remux", "vostfr", "truefrench",
    )
    private val genericFileNames = setOf(
        "index", "master", "playlist", "stream", "video", "movie", "media",
        "chunklist", "manifest", "output", "file", "download", "play",
    )

    /**
     * IMDb normalisé en `tt…`: les fournisseurs rejettent un id sans
     * préfixe (`startsWith("tt")` dans OnlineSubtitles), or certaines
     * fiches stockent le seul numéro. Un numéro pur est complété à
     * 7 chiffres minimum (format historique IMDb).
     */
    fun normalizeImdbId(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotBlank() && it != "0" && it != "null" }
            ?: return null
        imdbPattern.find(value)?.let { return "tt" + it.groupValues[1] }
        val digits = value.substringAfterLast(':').trim()
        if (digits.isNotEmpty() && digits.all { it.isDigit() } && digits.length in 5..10) {
            return "tt" + digits.padStart(7, '0')
        }
        return null
    }

    /**
     * Id numérique (TMDB/AniList) : accepte `123`, `tmdb:123`,
     * `movie:123`; rejette slugs, zéro et valeurs non numériques plutôt
     * que d'envoyer un identifiant faux aux fournisseurs.
     */
    fun normalizeNumericId(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotBlank() && it != "null" } ?: return null
        val digits = value.substringAfterLast(':').trim()
        if (digits.isEmpty() || !digits.all { it.isDigit() }) return null
        return digits.trimStart('0').takeIf { it.isNotEmpty() }
    }

    private fun stringField(obj: org.json.JSONObject, vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key ->
            // optString transformerait un objet/tableau en texte JSON :
            // seuls les champs réellement textuels ou numériques comptent.
            when (val v = obj.opt(key)) {
                is String -> v.takeIf { it.isNotBlank() && it != "null" }
                is Number -> v.toString()
                else -> null
            }
        }

    /** Ids depuis `externalIdsJson` de la fiche (mêmes clés que buildSkipTarget). */
    fun idsFromExternalIdsJson(json: String?): Triple<String?, String?, String?> {
        val obj = json?.takeIf { it.isNotBlank() }
            ?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
            ?: return Triple(null, null, null)
        return Triple(
            normalizeImdbId(stringField(obj, "imdb", "imdb_id", "imdbId")),
            normalizeNumericId(stringField(obj, "tmdb", "tmdb_id", "tmdbId")),
            normalizeNumericId(stringField(obj, "anilist", "anilist_id", "anilistId")),
        )
    }

    /**
     * Titres alternatifs : `altTitlesJson` de la fiche, titre stocké et
     * titre personnalisé s'ils diffèrent de la requête, et champs
     * romaji/anglais/natif quand une extension les a rangés dans les ids
     * externes. Dédupliqués (casse ignorée), bornés, jamais d'URL/id.
     */
    fun altTitles(
        query: String,
        altTitlesJson: String?,
        storedTitle: String?,
        customTitle: String?,
        externalIdsJson: String?,
    ): List<String> {
        val candidates = mutableListOf<String>()
        altTitlesJson?.takeIf { it.isNotBlank() }?.let { json ->
            runCatching {
                val array = org.json.JSONArray(json)
                for (i in 0 until array.length()) {
                    (array.opt(i) as? String)?.let { candidates += it }
                }
            }
        }
        listOfNotNull(customTitle, storedTitle).forEach { candidates += it }
        externalIdsJson?.takeIf { it.isNotBlank() }?.let { json ->
            runCatching {
                val obj = org.json.JSONObject(json)
                listOf(
                    "romaji", "english", "native", "userPreferred",
                    "original_title", "originalTitle",
                    "title_romaji", "title_english", "title_native",
                ).forEach { key -> stringField(obj, key)?.let { candidates += it } }
                when (val synonyms = obj.opt("synonyms")) {
                    is org.json.JSONArray -> for (i in 0 until synonyms.length()) {
                        (synonyms.opt(i) as? String)?.let { candidates += it }
                    }
                    is String -> candidates += synonyms
                    else -> Unit
                }
            }
        }
        val seen = mutableSetOf(query.trim().lowercase())
        return candidates.map { it.trim() }
            .filter { title ->
                title.length in 2..120 &&
                    !title.contains("://") &&
                    normalizeImdbId(title) == null &&
                    seen.add(title.lowercase())
            }
            .take(6)
    }

    /**
     * Saison/épisode de secours quand la file ne les donne pas : id
     * d'épisode (`<mediaId>:S1:E3`), puis titre lecteur (« Série S1:E3 »,
     * que l'ancien parseur ne connaissait pas). Un épisode absolu
     * (« EP107 ») ne force pas de saison 1 : pour l'anime, chercher
     * S01E107 ferait rater les packs numérotés en absolu.
     */
    fun seasonEpisode(
        queueSeason: Int?,
        queueEpisode: Float?,
        episodeId: String?,
        title: String?,
    ): Pair<Int?, Int?> {
        var season = queueSeason?.takeIf { it > 0 }
        var episode = queueEpisode?.toInt()?.takeIf { it > 0 }
        for (raw in listOfNotNull(episodeId, title)) {
            if (season != null && episode != null) break
            seasonEpisodePattern.find(raw)?.let { match ->
                if (season == null) season = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
                if (episode == null) episode = match.groupValues[2].toIntOrNull()?.takeIf { it > 0 }
            } ?: crossPattern.find(raw)?.let { match ->
                if (season == null) season = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
                if (episode == null) episode = match.groupValues[2].toIntOrNull()?.takeIf { it > 0 }
            } ?: absolutePattern.find(raw)?.let { match ->
                if (episode == null) episode = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
            }
        }
        return season to episode
    }

    /**
     * Indice de release pour le classement local (jamais envoyé) : nom
     * de fichier du lien courant seulement s'il porte un marqueur de
     * release ou un SxxEyy. Les noms génériques de CDN (`index.m3u8`,
     * jetons opaques) ne disent rien et sont écartés.
     */
    fun releaseHint(url: String?): String? {
        val raw = url?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val path = raw.substringBefore('?').substringBefore('#')
        val fileName = path.substringAfterLast('/').takeIf { it.isNotBlank() } ?: return null
        val decoded = runCatching {
            java.net.URLDecoder.decode(fileName.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(fileName)
        val stem = decoded.substringBeforeLast('.').lowercase()
        if (stem in genericFileNames) return null
        val tokens = stem.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }.toSet()
        val useful = tokens.any { it in releaseTokens } ||
            seasonEpisodePattern.containsMatchIn(decoded)
        return decoded.takeIf { useful }
    }

    /** Année plausible de fiche ; tout le reste est ignoré plutôt que filtrant à tort. */
    fun plausibleYear(year: Int?): Int? = year?.takeIf { it in 1900..2100 }
}

/**
 * En-têtes à transmettre à une piste de sous-titres.
 *
 * Les en-têtes du lien vidéo (Referer, User-Agent, Cookie…) sont souvent
 * nécessaires au CDN qui sert aussi le sous-titre. Mais un Cookie ou un
 * jeton d'autorisation ne doit pas partir vers un autre hôte que celui du
 * lien : les pistes hébergées ailleurs (fournisseur de sous-titres) ne
 * reçoivent que les en-têtes non sensibles. Hôte illisible = prudence.
 */
internal fun subtitleTrackHeaders(
    headers: Map<String, String>,
    sourceUrl: String?,
    trackUrl: String,
): Map<String, String> {
    fun hostOf(url: String?): String? = url?.let {
        runCatching { java.net.URI(it.trim()).host?.lowercase() }.getOrNull()
    }
    val sourceHost = hostOf(sourceUrl)
    val trackHost = hostOf(trackUrl)
    val sameHost = sourceHost != null && trackHost != null && sourceHost == trackHost
    val sensitive = setOf("cookie", "authorization", "proxy-authorization")
    val out = linkedMapOf<String, String>()
    for ((name, value) in headers) {
        val cleanName = name.trim()
        if (cleanName.isBlank() || value.isBlank()) continue
        if (!sameHost && cleanName.lowercase() in sensitive) continue
        // Doublons de casse différente : la dernière valeur gagne, une seule
        // occurrence part sur le réseau.
        out.keys.firstOrNull { it.equals(cleanName, ignoreCase = true) }?.let { out.remove(it) }
        out[cleanName] = value.trim()
    }
    return out
}

/**
 * Mémorisation du sous-titre en ligne choisi, par épisode.
 *
 * Il n'existait qu'une mémorisation du décalage (par fiche, côté
 * ViewModel) : le sous-titre choisi en ligne était perdu à la
 * réouverture. Ici, choix stocké localement (aucune télémétrie),
 * borné à 100 épisodes, réapplicable en un tap depuis le panneau.
 * L'application automatique à la réouverture demande un branchement
 * ViewModel (voir rapport L) ; les liens signés peuvent expirer,
 * l'échec est alors annoncé et le choix oubliable.
 */
internal object OnlineSubtitleChoiceStore {
    private const val PREFS = "online_subtitle_choices"
    private const val MAX_ENTRIES = 100

    fun episodeKey(
        mediaId: String?,
        episodeId: String?,
        title: String,
        season: Int?,
        episode: Int?,
    ): String {
        val base = listOfNotNull(
            mediaId?.takeIf { it.isNotBlank() },
            episodeId?.takeIf { it.isNotBlank() },
        ).joinToString("|").ifBlank { title.trim().lowercase() }
        return "$base|S${season ?: 0}E${episode ?: 0}"
    }

    fun remember(context: Context, key: String, sub: OnlineSubtitle) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val entry = org.json.JSONObject()
            .put("name", sub.name)
            .put("lang", sub.lang)
            .put("langCode", sub.langCode)
            .put("url", sub.downloadUrl)
            .put("format", sub.format)
            .put("source", sub.source)
            .put("ai", sub.isAiTranslated)
            .put("hi", sub.hearingImpaired)
            .put("fileId", sub.fileId ?: 0L)
            .put("ts", System.currentTimeMillis())
            .toString()
        val editor = prefs.edit().putString(key, entry)
        val all = prefs.all
        if (all.size >= MAX_ENTRIES) {
            all.entries
                .mapNotNull { (k, v) ->
                    val ts = runCatching {
                        org.json.JSONObject(v as String).optLong("ts")
                    }.getOrDefault(0L)
                    k to ts
                }
                .sortedBy { it.second }
                .take(all.size - MAX_ENTRIES + 1)
                .forEach { (k, _) -> if (k != key) editor.remove(k) }
        }
        editor.apply()
    }

    fun recalled(context: Context, key: String): OnlineSubtitle? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(key, null) ?: return null
        return runCatching {
            val o = org.json.JSONObject(raw)
            OnlineSubtitle(
                name = o.optString("name"),
                lang = o.optString("lang"),
                downloadUrl = o.optString("url"),
                format = o.optString("format").ifBlank { "srt" },
                source = o.optString("source"),
                isAiTranslated = o.optBoolean("ai", false),
                langCode = o.optString("langCode"),
                hearingImpaired = o.optBoolean("hi", false),
                fileId = o.optLong("fileId").takeIf { it > 0 },
            ).takeIf { it.downloadUrl.isNotBlank() }
        }.getOrNull()
    }

    fun forget(context: Context, key: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(key).apply()
    }
}
