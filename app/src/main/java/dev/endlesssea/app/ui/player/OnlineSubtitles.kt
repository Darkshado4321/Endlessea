package dev.endlesssea.app.ui.player

import dev.endlesssea.app.downloads.SubtitleDownloader
import dev.endlesssea.app.skip.SkipTarget

import dev.endlesssea.core.util.Formats
import dev.endlesssea.app.skip.cleanPlaybackTitle
import dev.endlesssea.app.tracking.MetadataEnricher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.log10
import kotlin.math.min

/**
 * §sous-titres-en-ligne (chantier L) — recherche multi-sources de
 * sous-titres publics, fournisseurs DÉJÀ présents uniquement :
 *  1. OpenSubtitles v3 (addon la référence public, par IMDb)
 *  2. Wyzie Subs (par TMDB/IMDb, clé utilisateur optionnelle)
 *  3. OpenSubtitles REST v1 (clé utilisateur, lien de téléchargement
 *     demandé seulement au moment d'appliquer — jamais pendant la
 *     recherche, pour ne pas brûler le quota de téléchargement)
 *  4. OpenSubtitles REST historique (par titre, sans clé)
 *  5. SubDL v1 (clé utilisateur)
 *  6. SubSource v1 (clé utilisateur)
 *  7. BetaSeries (clé utilisateur)
 *  8. Jimaku (clé utilisateur, anime)
 *
 * Aucune clé embarquée, aucun nouveau service. Sans clé, seuls les
 * fournisseurs 1 et 4 peuvent répondre, et encore faut-il un IMDb
 * résolu pour le 1 : c'est la première cause de « presque rien »
 * (voir rapport 11-parts/L). Chaque fournisseur rapporte donc son
 * état (résultats / zéro / clé manquante / identifiant introuvable /
 * erreur classée) au lieu de disparaître en silence.
 *
 * Requête élargie puis repli progressif, seulement si les résultats
 * sont insuffisants : (A) titre + saison/épisode + année + langues
 * préférées dans l'ordre, tous fournisseurs en parallèle ;
 * (B) titres alternatifs (romaji/anglais/résolu) et année relâchée,
 * fournisseurs « titre » ; (C) pack de saison (épisode relâché) ;
 * (D) titre seul, langues élargies si rien dans les langues voulues.
 * Classement : épisode exact > pack > titre seul, puis ordre des
 * langues préférées, malentendants/IA en retrait, téléchargements,
 * note, correspondance de release. Doublons fusionnés.
 */
enum class SubtitleMatch(val labelFr: String) {
    EPISODE_EXACT("Épisode exact"),
    SEASON_PACK("Pack saison"),
    TITLE_ONLY("Titre seul"),
    OTHER_EPISODE("Autre épisode"),
    UNKNOWN("À vérifier"),
}

data class OnlineSubtitle(
    val name: String,
    /** Langue affichée en clair (« Français »). */
    val lang: String,
    val downloadUrl: String,
    val format: String,
    val source: String = "OpenSubtitles",
    val isAiTranslated: Boolean = false,
    val encodingDetected: String? = null,
    /** Code ISO 639-1 (« fr »), vide si inconnu. */
    val langCode: String = "",
    val hearingImpaired: Boolean = false,
    val downloadCount: Int? = null,
    val rating: Double? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val year: Int? = null,
    val match: SubtitleMatch = SubtitleMatch.UNKNOWN,
    /** OpenSubtitles v1 : lien résolu à la demande (quota protégé). */
    val fileId: Long? = null,
)

enum class ProviderState { RESULTS, ZERO, NO_KEY, NO_ID, ERROR }

data class ProviderStatus(
    val provider: String,
    val state: ProviderState,
    val count: Int = 0,
    /** Message clair en français, vide si tout va bien. */
    val message: String = "",
)

data class SubtitleSearchOutcome(
    val results: List<OnlineSubtitle>,
    val errorsByProvider: Map<String, String> = emptyMap(),
    val providerStatuses: List<ProviderStatus> = emptyList(),
    /** Résumé lisible de la requête réellement cherchée. */
    val querySummary: String = "",
    /** Vrai si un repli (titres alternatifs / pack / titre seul) a servi. */
    val widened: Boolean = false,
    val searchedTitles: List<String> = emptyList(),
)

data class OnlineSubtitleKeys(
    val wyzieKey: String = "",
    val includeAiSubtitles: Boolean = true,
    val openSubtitlesApiKey: String = "",
    val subdlApiKey: String = "",
    val subsourceApiKey: String = "",
    val betaSeriesApiKey: String = "",
    val jimakuKey: String = "",
)

data class DownloadedOnlineSubtitle(
    val uri: String,
    val format: String,
    /** Premières répliques (« 00:42 — … ») pour l'aperçu avant application. */
    val previewLines: List<String>,
    val byteSize: Int,
)

/** Plan de requête pur (testable sans réseau). */
internal data class OnlineSubtitleQueryPlan(
    val titles: List<String>,
    val season: Int?,
    val episode: Int?,
    val year: Int?,
    /** Langues préférées ISO2 dans l'ordre demandé ; vide = toutes. */
    val langsOrdered: List<String>,
) {
    val episodeTag: String?
        get() = when {
            season != null && episode != null ->
                "S%02dE%02d".format(Locale.ROOT, season, episode)
            episode != null -> "Épisode $episode"
            season != null -> "Saison $season"
            else -> null
        }
}

internal class ProviderHttpException(val code: Int) :
    IOException("HTTP $code")

object OnlineSubtitles {

    private const val REST_BASE = "https://rest.opensubtitles.org/search"
    private const val OS_API_V1_BASE = "https://api.opensubtitles.com/api/v1"
    private const val OS_V3_BASE = "https://opensubtitles-v3.strem.io/subtitles"
    private const val WYZIE_IO_BASE = "https://sub.wyzie.io/search"
    private const val WYZIE_RU_BASE = "https://sub.wyzie.ru/search"
    private const val UA = "EndlessSea/2.0"
    private const val MAX_JSON_BYTES = 4 * 1024 * 1024
    private const val MAX_RESULTS = 80

    const val P_OS_V3 = "OpenSubtitles v3"
    const val P_WYZIE = "Wyzie"
    const val P_OS_V1 = "OpenSubtitles"
    const val P_OS_REST = "OpenSubtitles (titre)"
    const val P_SUBDL = "SubDL"
    const val P_SUBSOURCE = "SubSource"
    const val P_BETA = "BetaSeries"
    const val P_JIMAKU = "Jimaku"

    private val client by lazy {
        dev.endlesssea.core.net.HttpClients.baseBuilder()
            .callTimeout(12, TimeUnit.SECONDS)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    suspend fun search(
        query: String,
        langs: String = "fre,eng",
        jimakuKey: String = "",
        imdbId: String? = null,
        tmdbId: String? = null,
        season: Int? = null,
        episode: Int? = null,
    ): List<OnlineSubtitle> = searchDetailed(
        query = query,
        langs = langs,
        keys = OnlineSubtitleKeys(jimakuKey = jimakuKey),
        imdbId = imdbId,
        tmdbId = tmdbId,
        season = season,
        episode = episode,
    ).results

    suspend fun searchDetailed(
        query: String,
        langs: String = "fre,eng,jpn",
        keys: OnlineSubtitleKeys = OnlineSubtitleKeys(),
        imdbId: String? = null,
        tmdbId: String? = null,
        season: Int? = null,
        episode: Int? = null,
        year: Int? = null,
        altTitles: List<String> = emptyList(),
        anilistId: String? = null,
        releaseHint: String? = null,
        // Tranche 14-N : empreinte du fichier local (voir LocalFileHash),
        // transmise seulement aux fournisseurs qui la comprennent.
        movieHash: String? = null,
        movieByteSize: Long? = null,
    ): SubtitleSearchOutcome = withContext(Dispatchers.IO) {
        var plan = planQuery(query, langs, season, episode, year, altTitles)
        var effImdb = imdbId?.trim()?.takeIf { it.startsWith("tt") }
        var effTmdb = tmdbId?.trim()?.takeIf { it.isNotBlank() && it != "0" }
        if (plan.titles.isEmpty() && effImdb == null && effTmdb == null) {
            return@withContext SubtitleSearchOutcome(
                emptyList(),
                querySummary = "Titre vide : rien à chercher.",
            )
        }

        // Identifiants / titre alternatif / année depuis les métadonnées
        // déjà utilisées par l'app (AniList + ani.zip). Avant : l'appel
        // passait needMediaMeta=false, donc titre résolu et année étaient
        // calculés… puis jetés, et aucun identifiant n'était jamais
        // transmis par l'écran (IMDb/TMDB toujours null côté lecteur).
        if ((effImdb == null || effTmdb == null || plan.titles.size < 2 || plan.year == null) &&
            (plan.titles.firstOrNull()?.length ?: 0) >= 2
        ) {
            val resolved = withTimeoutOrNull(7_000L) {
                runCatching {
                    MetadataEnricher.resolve(
                        http = client,
                        title = plan.titles.first(),
                        existingIds = buildMap {
                            anilistId?.takeIf { it.isNotBlank() }?.let { put("anilist", it) }
                            effImdb?.let { put("imdb", it) }
                            effTmdb?.let { put("tmdb", it) }
                        },
                        needMediaMeta = true,
                        needEpisodes = false,
                    )
                }.getOrElse { e ->
                    if (e is CancellationException) throw e
                    null
                }
            }
            if (resolved != null) {
                effImdb = effImdb ?: resolved.imdbId
                effTmdb = effTmdb ?: resolved.tmdbId
                plan = planQuery(
                    query = query,
                    langs = langs,
                    season = plan.season,
                    episode = plan.episode,
                    year = plan.year ?: resolved.year,
                    altTitles = altTitles + listOfNotNull(resolved.title),
                )
            }
        }
        currentCoroutineContext().ensureActive()

        val safeHash = movieHash?.trim()?.lowercase()
            ?.takeIf { it.matches(Regex("[0-9a-f]{16}")) }
        val ctx = SearchContext(
            plan, keys, effImdb, effTmdb,
            movieHash = safeHash,
            movieByteSize = movieByteSize?.takeIf { it > 0L && safeHash != null },
        )
        val collected = mutableListOf<OnlineSubtitle>()
        val statuses = linkedMapOf<String, ProviderStatus>()
        var widened = false
        val searchedTitles = linkedSetOf<String>()

        suspend fun runStage(stage: Stage) {
            searchedTitles += stage.titles
            val fetches = coroutineScope {
                stage.providers.map { provider ->
                    async { provider to guarded(provider) { fetch(provider, stage, ctx) } }
                }.awaitAll()
            }
            for ((provider, fetch) in fetches) {
                val annotated = fetch.results.map { sub ->
                    if (sub.match == SubtitleMatch.UNKNOWN) {
                        sub.copy(match = stage.defaultMatch)
                    } else {
                        sub
                    }
                }
                collected += annotated
                mergeStatus(statuses, provider, fetch, annotated.size)
            }
        }

        fun rankedSoFar(): List<OnlineSubtitle> =
            rankSubtitles(collected, plan, keys.includeAiSubtitles, releaseHint)

        fun enough(ranked: List<OnlineSubtitle>): Boolean {
            if (ranked.size >= 60) return true
            val preferred = plan.langsOrdered.firstOrNull()
            val strong = ranked.count { sub ->
                (plan.episode == null || sub.match == SubtitleMatch.EPISODE_EXACT ||
                    sub.match == SubtitleMatch.UNKNOWN) &&
                    (preferred == null || sub.langCode == preferred)
            }
            return strong >= 6
        }

        // A — exact : tous les fournisseurs en parallèle.
        runStage(
            Stage(
                titles = plan.titles.take(1),
                season = plan.season, episode = plan.episode, year = plan.year,
                langs = plan.langsOrdered, forceTitle = false,
                providers = ALL_PROVIDERS,
                defaultMatch = if (plan.episode != null) {
                    SubtitleMatch.UNKNOWN
                } else {
                    SubtitleMatch.TITLE_ONLY
                },
            ),
        )
        var ranked = rankedSoFar()

        // B — titres alternatifs + année relâchée (fournisseurs « titre »,
        // y compris ceux qui avaient cherché par identifiant sans succès).
        if (!enough(ranked) && plan.titles.isNotEmpty()) {
            widened = true
            runStage(
                Stage(
                    titles = plan.titles.drop(1).ifEmpty { plan.titles.take(1) },
                    season = plan.season, episode = plan.episode, year = null,
                    langs = plan.langsOrdered, forceTitle = true,
                    providers = TITLE_PROVIDERS,
                    defaultMatch = if (plan.episode != null) {
                        SubtitleMatch.UNKNOWN
                    } else {
                        SubtitleMatch.TITLE_ONLY
                    },
                ),
            )
            ranked = rankedSoFar()
        }

        // C — pack de saison : on relâche l'épisode, on garde la saison.
        if (!enough(ranked) && plan.episode != null) {
            widened = true
            runStage(
                Stage(
                    titles = plan.titles.take(2),
                    season = plan.season, episode = null, year = null,
                    langs = plan.langsOrdered, forceTitle = false,
                    providers = PACK_PROVIDERS,
                    defaultMatch = SubtitleMatch.SEASON_PACK,
                ),
            )
            ranked = rankedSoFar()
        }

        // D — titre seul ; langues élargies si rien dans les langues voulues.
        if (!enough(ranked) && (plan.season != null || plan.episode != null ||
                ranked.none { it.langCode in plan.langsOrdered })
        ) {
            widened = true
            val widenLangs = plan.langsOrdered.isNotEmpty() &&
                ranked.none { it.langCode in plan.langsOrdered }
            runStage(
                Stage(
                    titles = plan.titles.take(2),
                    season = null, episode = null, year = null,
                    langs = if (widenLangs) emptyList() else plan.langsOrdered,
                    forceTitle = false,
                    providers = TITLE_ONLY_PROVIDERS,
                    defaultMatch = SubtitleMatch.TITLE_ONLY,
                ),
            )
            ranked = rankedSoFar()
        }

        val finalResults = ranked.take(MAX_RESULTS)
        // Recaler les compteurs sur ce qui est réellement affiché.
        val finalStatuses = ALL_PROVIDERS.map { provider ->
            val count = finalResults.count { it.source == provider }
            val previous = statuses[provider]
            when {
                count > 0 -> ProviderStatus(provider, ProviderState.RESULTS, count)
                previous != null && previous.state == ProviderState.ERROR -> previous
                previous != null && (previous.state == ProviderState.NO_KEY ||
                    previous.state == ProviderState.NO_ID) -> previous
                else -> ProviderStatus(provider, ProviderState.ZERO, 0, "aucun résultat")
            }
        }
        SubtitleSearchOutcome(
            results = finalResults,
            errorsByProvider = finalStatuses
                .filter { it.state == ProviderState.ERROR }
                .associate { it.provider to it.message },
            providerStatuses = finalStatuses,
            querySummary = buildString {
                append(plan.titles.firstOrNull() ?: "Sans titre")
                plan.episodeTag?.let { append(" · ").append(it) }
                plan.year?.let { append(" · ").append(it) }
                append(" · ")
                append(
                    if (plan.langsOrdered.isEmpty()) {
                        "toutes langues"
                    } else {
                        plan.langsOrdered.joinToString(" > ") { displayLang(it, it) }
                    },
                )
                if (widened) append(" · recherche élargie")
            },
            widened = widened,
            searchedTitles = searchedTitles.toList(),
        )
    }

    private val ALL_PROVIDERS = listOf(
        P_OS_V3, P_WYZIE, P_OS_V1, P_OS_REST,
        P_SUBDL, P_SUBSOURCE, P_BETA, P_JIMAKU,
    )
    private val TITLE_PROVIDERS = listOf(
        P_OS_V1, P_OS_REST, P_SUBDL, P_SUBSOURCE, P_BETA, P_JIMAKU,
    )
    private val PACK_PROVIDERS = listOf(
        P_WYZIE, P_OS_V1, P_OS_REST, P_SUBDL, P_SUBSOURCE, P_BETA,
    )
    private val TITLE_ONLY_PROVIDERS = listOf(
        P_WYZIE, P_OS_V1, P_OS_REST, P_SUBDL, P_SUBSOURCE, P_BETA,
    )

    private data class SearchContext(
        val plan: OnlineSubtitleQueryPlan,
        val keys: OnlineSubtitleKeys,
        val imdbId: String?,
        val tmdbId: String?,
        val movieHash: String? = null,
        val movieByteSize: Long? = null,
    )

    private data class Stage(
        val titles: List<String>,
        val season: Int?,
        val episode: Int?,
        val year: Int?,
        /** Vide = toutes les langues. */
        val langs: List<String>,
        val forceTitle: Boolean,
        val providers: List<String>,
        val defaultMatch: SubtitleMatch,
    )

    private data class ProviderFetch(
        val results: List<OnlineSubtitle> = emptyList(),
        val skipState: ProviderState? = null,
        val skipMessage: String = "",
    )

    private suspend fun guarded(
        provider: String,
        block: () -> ProviderFetch,
    ): ProviderFetch = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ProviderHttpException) {
        ProviderFetch(
            skipState = ProviderState.ERROR,
            skipMessage = httpErrorMessage(provider, e.code),
        )
    } catch (e: IOException) {
        ProviderFetch(
            skipState = ProviderState.ERROR,
            skipMessage = "réseau injoignable ou délai dépassé",
        )
    } catch (e: Exception) {
        ProviderFetch(
            skipState = ProviderState.ERROR,
            skipMessage = "réponse illisible du fournisseur",
        )
    }

    private fun mergeStatus(
        statuses: MutableMap<String, ProviderStatus>,
        provider: String,
        fetch: ProviderFetch,
        added: Int,
    ) {
        val previous = statuses[provider]
        val next = when {
            added > 0 || (previous?.count ?: 0) > 0 -> ProviderStatus(
                provider, ProviderState.RESULTS, (previous?.count ?: 0) + added,
            )
            fetch.skipState == ProviderState.ERROR ->
                ProviderStatus(provider, ProviderState.ERROR, 0, fetch.skipMessage)
            previous?.state == ProviderState.ERROR -> previous
            fetch.skipState != null -> ProviderStatus(
                provider, fetch.skipState ?: ProviderState.ZERO, 0, fetch.skipMessage,
            )
            else -> ProviderStatus(provider, ProviderState.ZERO, 0, "aucun résultat")
        }
        statuses[provider] = next
    }

    private fun fetch(provider: String, stage: Stage, ctx: SearchContext): ProviderFetch =
        when (provider) {
            P_OS_V3 -> openSubtitlesV3(stage, ctx)
            P_WYZIE -> wyzie(stage, ctx)
            P_OS_V1 -> openSubtitlesV1(stage, ctx)
            P_OS_REST -> openSubtitlesRest(stage, ctx)
            P_SUBDL -> subDl(stage, ctx)
            P_SUBSOURCE -> subSource(stage, ctx)
            P_BETA -> betaSeries(stage, ctx)
            P_JIMAKU -> jimaku(stage, ctx)
            else -> ProviderFetch()
        }

    private fun noKey() = ProviderFetch(
        skipState = ProviderState.NO_KEY,
        skipMessage = "clé API non configurée (optionnel, Paramètres)",
    )

    private fun noId() = ProviderFetch(
        skipState = ProviderState.NO_ID,
        skipMessage = "identifiant IMDb/TMDB introuvable pour ce titre",
    )

    // ------------------------------------------------------------------
    // Fournisseurs (existants uniquement, clés de l'utilisatrice)
    // ------------------------------------------------------------------

    private fun openSubtitlesV3(stage: Stage, ctx: SearchContext): ProviderFetch {
        val imdbId = ctx.imdbId ?: return noId()
        val path = if (stage.episode != null) {
            "series/$imdbId:${stage.season ?: 1}:${stage.episode}.json"
        } else {
            "movie/$imdbId.json"
        }
        val body = getTextOrThrow("$OS_V3_BASE/$path")
        val arr = JSONObject(body).optJSONArray("subtitles") ?: return ProviderFetch()
        val out = mutableListOf<OnlineSubtitle>()
        for (i in 0 until min(arr.length(), 200)) {
            if (out.size >= 60) break
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url")
            if (!url.startsWith("http")) continue
            val iso2 = normalizeLangCode(o.optString("lang"))
            if (stage.langs.isNotEmpty() && iso2 !in stage.langs) continue
            // L'addon ne renvoie presque jamais « SubFileName », seulement
            // un id numérique : préférer le nom déduit de l'URL, jamais l'id.
            val fromUrl = url.substringAfterLast('/').substringBefore('?')
                .substringBeforeLast('.')
                .replace('_', ' ').replace('.', ' ').trim()
                .takeIf { it.length in 3..90 && it.any { c -> c.isLetter() } }
            val label = o.optString("SubFileName")
                .ifBlank { fromUrl.orEmpty() }
                .ifBlank { "${displayLang(iso2, iso2)} · $P_OS_V3" }
            out += OnlineSubtitle(
                name = label,
                lang = displayLang(iso2, o.optString("lang")),
                downloadUrl = url,
                format = formatFromUrl(url),
                source = P_OS_V3,
                langCode = iso2,
                hearingImpaired = o.optBoolean("hearingImpaired", false) ||
                    o.optString("SubHearingImpaired") == "1",
                downloadCount = o.optInt("SubDownloadsCnt").takeIf { it > 0 },
                season = stage.season,
                episode = stage.episode,
                match = classifyMatch(label, ctx.plan.season, ctx.plan.episode, stage.season, stage.episode),
            )
        }
        return ProviderFetch(out)
    }

    private fun wyzie(stage: Stage, ctx: SearchContext): ProviderFetch {
        val ids = listOfNotNull(ctx.tmdbId, ctx.imdbId).distinct()
        if (ids.isEmpty()) return noId()
        var lastError: Exception? = null
        for (id in ids) {
            try {
                val found = wyzieForId(id, stage, ctx)
                if (found.isNotEmpty()) return ProviderFetch(found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        lastError?.let { throw it }
        return ProviderFetch()
    }

    private fun wyzieForId(id: String, stage: Stage, ctx: SearchContext): List<OnlineSubtitle> {
        fun buildUrl(base: String) = buildString {
            append("$base?id=").append(URLEncoder.encode(id, "UTF-8"))
            if (stage.season != null) append("&season=${stage.season}")
            if (stage.episode != null) append("&episode=${stage.episode}")
            if (ctx.keys.wyzieKey.isNotBlank()) {
                append("&key=").append(URLEncoder.encode(ctx.keys.wyzieKey.trim(), "UTF-8"))
            }
        }
        val body = try {
            getTextOrThrow(buildUrl(WYZIE_IO_BASE))
        } catch (e: ProviderHttpException) {
            // Repli.ru seulement sur erreur serveur/réseau, pas sur
            // auth/quota (même clé, même refus, double appel inutile).
            if (e.code in 400..499) throw e
            getTextOrThrow(buildUrl(WYZIE_RU_BASE))
        } catch (e: IOException) {
            getTextOrThrow(buildUrl(WYZIE_RU_BASE))
        }
        val arr = JSONArray(body)
        val out = mutableListOf<OnlineSubtitle>()
        for (i in 0 until min(arr.length(), 200)) {
            if (out.size >= 60) break
            val o = arr.optJSONObject(i) ?: continue
            val dl = o.optString("url")
            if (!dl.startsWith("http")) continue
            val rawLang = o.optString("language").ifBlank { o.optString("display") }
            val iso2 = normalizeLangCode(rawLang)
            if (stage.langs.isNotEmpty() && iso2 !in stage.langs) continue
            // Avant : `optBoolean("isHearingImpaired").let { … }` jetait la
            // valeur malentendants et `source.contains("ai")` marquait IA
            // n'importe quelle source contenant « ai ».
            val ai = o.optBoolean("isAi", false) || o.optBoolean("aiTranslated", false) ||
                o.optString("source").trim().equals("ai", true)
            if (!ctx.keys.includeAiSubtitles && ai) continue
            val name = o.optString("release").ifBlank { o.optString("display") }
                .ifBlank { "Wyzie ${displayLang(iso2, rawLang)}" }
            out += OnlineSubtitle(
                name = name,
                lang = displayLang(iso2, rawLang),
                downloadUrl = dl,
                format = o.optString("format").lowercase(Locale.ROOT)
                    .takeIf { it in KNOWN_FORMATS } ?: formatFromUrl(dl),
                source = P_WYZIE,
                isAiTranslated = ai,
                langCode = iso2,
                hearingImpaired = o.optBoolean("isHearingImpaired", false) ||
                    o.optBoolean("hearingImpaired", false),
                downloadCount = o.optInt("downloadCount").takeIf { it > 0 }
                    ?: o.optInt("downloads").takeIf { it > 0 },
                season = stage.season,
                episode = stage.episode,
                match = classifyMatch(name, ctx.plan.season, ctx.plan.episode, stage.season, stage.episode),
            )
        }
        return out
    }

    private fun openSubtitlesV1(stage: Stage, ctx: SearchContext): ProviderFetch {
        val apiKey = ctx.keys.openSubtitlesApiKey
        if (apiKey.isBlank()) return noKey()
        val titles = if (stage.forceTitle) stage.titles else stage.titles.take(1)
        val out = mutableListOf<OnlineSubtitle>()
        var lastError: Exception? = null
        for (title in titles) {
            try {
                out += openSubtitlesV1Once(title, stage, ctx, apiKey)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
            if (out.size >= 60) break
        }
        if (out.isEmpty()) lastError?.let { throw it }
        return ProviderFetch(out)
    }

    private fun openSubtitlesV1Once(
        title: String,
        stage: Stage,
        ctx: SearchContext,
        apiKey: String,
    ): List<OnlineSubtitle> {
        val isEpisode = stage.season != null || stage.episode != null
        val url = buildString {
            append("$OS_API_V1_BASE/subtitles?")
            val params = mutableListOf<String>()
            // Cause majeure de « presque rien » : pour une série,
            // l'identifiant connu est celui de la série, que l'API
            // appelle parent_*; imdb_id seul cherchait un épisode/film
            // portant cet id et ne trouvait rien. TMDB n'était pas utilisé.
            when {
                stage.forceTitle || (ctx.imdbId == null && ctx.tmdbId == null) ->
                    if (title.isNotBlank()) {
                        params += "query=" + URLEncoder.encode(title, "UTF-8")
                    }
                isEpisode && ctx.imdbId != null ->
                    params += "parent_imdb_id=" + ctx.imdbId.removePrefix("tt")
                isEpisode && ctx.tmdbId != null ->
                    params += "parent_tmdb_id=" + ctx.tmdbId
                ctx.imdbId != null ->
                    params += "imdb_id=" + ctx.imdbId.removePrefix("tt")
                ctx.tmdbId != null -> params += "tmdb_id=" + ctx.tmdbId
            }
            // Empreinte fichier local : correspondance exacte d'édition.
            if (ctx.movieHash != null && ctx.movieByteSize != null) {
                params += "moviehash=" + ctx.movieHash
                params += "moviebytesize=" + ctx.movieByteSize
            }
            if (isEpisode) params += "type=episode"
            if (stage.season != null) params += "season_number=${stage.season}"
            if (stage.episode != null) params += "episode_number=${stage.episode}"
            if (stage.year != null && !isEpisode) params += "year=${stage.year}"
            if (stage.langs.isNotEmpty()) {
                params += "languages=" + stage.langs.joinToString(",")
            }
            params += "order_by=download_count"
            params += "order_direction=desc"
            append(params.joinToString("&"))
        }
        val req = Request.Builder().url(url)
            .header("Api-Key", apiKey.trim())
            .header("User-Agent", UA)
            .header("Accept", "application/json")
            .build()
        val data = JSONObject(executeText(req)).optJSONArray("data") ?: return emptyList()
        val out = mutableListOf<OnlineSubtitle>()
        for (i in 0 until min(data.length(), 100)) {
            if (out.size >= 60) break
            val attr = data.optJSONObject(i)?.optJSONObject("attributes") ?: continue
            val files = attr.optJSONArray("files") ?: continue
            if (files.length() == 0) continue
            // Pack multi-fichiers : choisir le fichier du bon épisode,
            // pas aveuglément le premier.
            var bestFile: JSONObject? = null
            var bestScore = Int.MIN_VALUE
            for (f in 0 until min(files.length(), 40)) {
                val file = files.optJSONObject(f) ?: continue
                if (file.optLong("file_id") <= 0) continue
                val fileName = file.optString("file_name")
                val score = when (
                    classifyMatch(fileName, ctx.plan.season, ctx.plan.episode, null, null)
                ) {
                    SubtitleMatch.EPISODE_EXACT -> 3
                    SubtitleMatch.UNKNOWN -> 1
                    SubtitleMatch.SEASON_PACK -> 0
                    else -> -2
                }
                if (score > bestScore) {
                    bestScore = score
                    bestFile = file
                }
            }
            val file = bestFile ?: continue
            val fileId = file.optLong("file_id")
            val fileName = file.optString("file_name")
                .ifBlank { attr.optString("release") }
            val rawLang = attr.optString("language")
            val iso2 = normalizeLangCode(rawLang)
            if (stage.langs.isNotEmpty() && iso2 !in stage.langs) continue
            val feature = attr.optJSONObject("feature_details")
            val resSeason = feature?.optInt("season_number")?.takeIf { it > 0 }
            val resEpisode = feature?.optInt("episode_number")?.takeIf { it > 0 }
            out += OnlineSubtitle(
                name = fileName.ifBlank { "OpenSubtitles" },
                lang = displayLang(iso2, rawLang),
                // Lien résolu seulement à l'application : avant, chaque
                // recherche POSTait /download pour chaque résultat (jusqu'à
                // 20), brûlant le quota ; quota épuisé = zéro résultat muet.
                downloadUrl = "osv1://file/$fileId",
                format = attr.optString("format").lowercase(Locale.ROOT)
                    .takeIf { it in KNOWN_FORMATS }
                    ?: fileName.substringAfterLast('.', "srt").lowercase(Locale.ROOT)
                        .takeIf { it in KNOWN_FORMATS } ?: "srt",
                source = P_OS_V1,
                isAiTranslated = attr.optBoolean("ai_translated", false) ||
                    attr.optBoolean("machine_translated", false),
                langCode = iso2,
                hearingImpaired = attr.optBoolean("hearing_impaired", false),
                downloadCount = attr.optInt("download_count").takeIf { it > 0 },
                rating = attr.optDouble("ratings").takeIf { it > 0.0 },
                season = resSeason ?: stage.season,
                episode = resEpisode ?: stage.episode,
                year = feature?.optInt("year")?.takeIf { it > 0 },
                match = classifyMatch(
                    fileName, ctx.plan.season, ctx.plan.episode, resSeason, resEpisode,
                ),
                fileId = fileId,
            )
        }
        return out
    }

    /** Résout le lien temporaire OpenSubtitles v1 au moment d'appliquer. */
    suspend fun resolveDownloadUrl(sub: OnlineSubtitle, apiKey: String): String =
        withContext(Dispatchers.IO) {
            val fileId = sub.fileId
                ?: sub.downloadUrl.removePrefix("osv1://file/").toLongOrNull()
                ?: return@withContext sub.downloadUrl
            if (apiKey.isBlank()) {
                throw IllegalStateException(
                    "Clé OpenSubtitles manquante : ajoutez-la dans les Paramètres " +
                        "pour télécharger ce sous-titre.",
                )
            }
            val payload = JSONObject().put("file_id", fileId).toString()
            val req = Request.Builder()
                .url("$OS_API_V1_BASE/download")
                .header("Api-Key", apiKey.trim())
                .header("User-Agent", UA)
                .header("Accept", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            val body = try {
                executeText(req)
            } catch (e: ProviderHttpException) {
                throw IllegalStateException(httpErrorMessage(P_OS_V1, e.code))
            }
            val link = JSONObject(body).optString("link")
            if (!link.startsWith("http")) {
                throw IllegalStateException(
                    "OpenSubtitles n'a pas fourni de lien (quota de " +
                        "téléchargement peut-être atteint, réessayez plus tard).",
                )
            }
            link
        }

    private fun openSubtitlesRest(stage: Stage, ctx: SearchContext): ProviderFetch {
        val out = mutableListOf<OnlineSubtitle>()
        var lastError: Exception? = null
        for (title in stage.titles) {
            if (title.isBlank()) continue
            try {
                out += openSubtitlesRestOnce(title, stage, ctx)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
            if (out.size >= 60) break
        }
        if (out.isEmpty()) lastError?.let { throw it }
        return ProviderFetch(out)
    }

    private fun openSubtitlesRestOnce(
        title: String,
        stage: Stage,
        ctx: SearchContext,
    ): List<OnlineSubtitle> {
        // Année dans le texte seulement en étape exacte ; relâchée ensuite.
        val queryText = if (stage.year != null) "$title ${stage.year}" else title
        val langPart = if (stage.langs.isEmpty()) {
            ""
        } else {
            "/sublanguageid-" + stage.langs.joinToString(",") { iso2ToLegacy(it) }
        }
        val epPart = buildString {
            if (stage.season != null) append("/season-${stage.season}")
            if (stage.episode != null) append("/episode-${stage.episode}")
        }
        val hashPart = if (ctx.movieHash != null && ctx.movieByteSize != null) {
            "/moviehash-" + ctx.movieHash + "/moviebytesize-" + ctx.movieByteSize
        } else {
            ""
        }
        val url = "$REST_BASE/query-" +
            URLEncoder.encode(queryText, "UTF-8").replace("+", "%20") +
            hashPart + epPart + langPart
        // L'endpoint historique exige ce User-Agent pour l'accès anonyme ;
        // il n'est utilisé que pour cette recherche, pas pour télécharger.
        val arr = JSONArray(getTextOrThrow(url, "TemporaryUserAgent"))
        val out = mutableListOf<OnlineSubtitle>()
        for (i in 0 until min(arr.length(), 150)) {
            if (out.size >= 60) break
            val o = arr.optJSONObject(i) ?: continue
            val link = o.optString("SubDownloadLink")
            if (!link.startsWith("http")) continue
            val iso2 = normalizeLangCode(
                o.optString("SubLanguageID").ifBlank { o.optString("LanguageName") },
            )
            if (stage.langs.isNotEmpty() && iso2 !in stage.langs) continue
            val name = o.optString("SubFileName").ifBlank { "Sous-titre" }
            val resSeason = o.optString("SeriesSeason").toIntOrNull()?.takeIf { it > 0 }
            val resEpisode = o.optString("SeriesEpisode").toIntOrNull()?.takeIf { it > 0 }
            out += OnlineSubtitle(
                name = name,
                lang = displayLang(iso2, o.optString("LanguageName")),
                downloadUrl = link,
                format = o.optString("SubFormat").lowercase(Locale.ROOT)
                    .takeIf { it in KNOWN_FORMATS } ?: "srt",
                source = P_OS_REST,
                langCode = iso2,
                hearingImpaired = o.optString("SubHearingImpaired") == "1",
                downloadCount = o.optString("SubDownloadsCnt").toIntOrNull()
                    ?.takeIf { it > 0 },
                rating = o.optString("SubRating").toDoubleOrNull()?.takeIf { it > 0.0 },
                season = resSeason ?: stage.season,
                episode = resEpisode ?: stage.episode,
                year = o.optString("MovieYear").toIntOrNull()?.takeIf { it > 0 },
                match = classifyMatch(name, ctx.plan.season, ctx.plan.episode, resSeason, resEpisode),
            )
        }
        return out
    }

    private fun subDl(stage: Stage, ctx: SearchContext): ProviderFetch {
        val apiKey = ctx.keys.subdlApiKey
        if (apiKey.isBlank()) return noKey()
        val titles = if (stage.forceTitle) stage.titles else stage.titles.take(1)
        val out = mutableListOf<OnlineSubtitle>()
        var lastError: Exception? = null
        for (title in titles) {
            try {
                out += subDlOnce(title, stage, ctx, apiKey)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
            if (out.size >= 60) break
        }
        if (out.isEmpty()) lastError?.let { throw it }
        return ProviderFetch(out)
    }

    private fun subDlOnce(
        title: String,
        stage: Stage,
        ctx: SearchContext,
        apiKey: String,
    ): List<OnlineSubtitle> {
        val url = buildString {
            append("https://api.subdl.com/api/v1/subtitles?api_key=")
            append(URLEncoder.encode(apiKey.trim(), "UTF-8"))
            when {
                stage.forceTitle || (ctx.imdbId == null && ctx.tmdbId == null) ->
                    append("&film_name=").append(URLEncoder.encode(title, "UTF-8"))
                ctx.imdbId != null -> append("&imdb_id=${ctx.imdbId}")
                else -> append("&tmdb_id=${ctx.tmdbId}")
            }
            if (stage.season != null) append("&season_number=${stage.season}")
            if (stage.episode != null) append("&episode_number=${stage.episode}")
            if (stage.year != null) append("&year=${stage.year}")
            if (stage.langs.isNotEmpty()) {
                append("&languages=")
                append(stage.langs.joinToString(",") { it.uppercase(Locale.ROOT) })
            }
        }
        val arr = JSONObject(getTextOrThrow(url)).optJSONArray("subtitles")
            ?: return emptyList()
        val out = mutableListOf<OnlineSubtitle>()
        for (i in 0 until min(arr.length(), 150)) {
            if (out.size >= 60) break
            val o = arr.optJSONObject(i) ?: continue
            val rawUrl = o.optString("url")
            if (rawUrl.isBlank()) continue
            val dl = if (rawUrl.startsWith("http")) rawUrl else "https://dl.subdl.com$rawUrl"
            val iso2 = normalizeLangCode(
                o.optString("lang").ifBlank { o.optString("language") },
            )
            // Avant : aucun filtre langue côté client, format forcé « srt »
            // alors que SubDL sert des.zip — le lecteur recevait une
            // archive renommée.srt et n'affichait rien.
            if (stage.langs.isNotEmpty() && iso2.isNotBlank() && iso2 !in stage.langs) continue
            val name = o.optString("release_name").ifBlank { o.optString("name") }
                .ifBlank { "SubDL" }
            val resSeason = o.optInt("season").takeIf { it > 0 }
            val resEpisode = o.optInt("episode").takeIf { it > 0 }
            out += OnlineSubtitle(
                name = name,
                lang = displayLang(iso2, o.optString("language")),
                downloadUrl = dl,
                format = formatFromUrl(dl),
                source = P_SUBDL,
                langCode = iso2,
                hearingImpaired = o.optBoolean("hearing_impaired", false) ||
                    o.optBoolean("hearingImpaired", false),
                season = resSeason ?: stage.season,
                episode = resEpisode ?: stage.episode,
                match = classifyMatch(name, ctx.plan.season, ctx.plan.episode, resSeason, resEpisode),
            )
        }
        return out
    }

    private fun subSource(stage: Stage, ctx: SearchContext): ProviderFetch {
        val apiKey = ctx.keys.subsourceApiKey
        if (apiKey.isBlank()) return noKey()
        val queries = if (stage.forceTitle) {
            stage.titles
        } else {
            listOfNotNull(ctx.imdbId ?: stage.titles.firstOrNull())
        }
        val out = mutableListOf<OnlineSubtitle>()
        var lastError: Exception? = null
        for (q in queries) {
            try {
                val url = buildString {
                    append("https://api.subsource.net/api/v1/subtitles/search?q=")
                    append(URLEncoder.encode(q, "UTF-8"))
                    if (stage.season != null) append("&season=${stage.season}")
                    if (stage.episode != null) append("&episode=${stage.episode}")
                }
                val req = Request.Builder().url(url)
                    .header("X-API-Key", apiKey.trim())
                    .header("User-Agent", UA)
                    .header("Accept", "application/json")
                    .build()
                val arr = JSONObject(executeText(req)).optJSONArray("data")
                    ?: JSONArray()
                for (i in 0 until min(arr.length(), 100)) {
                    if (out.size >= 60) break
                    val o = arr.optJSONObject(i) ?: continue
                    val dl = o.optString("downloadUrl").ifBlank { o.optString("link") }
                    if (!dl.startsWith("http")) continue
                    val iso2 = normalizeLangCode(o.optString("language"))
                    if (stage.langs.isNotEmpty() && iso2 !in stage.langs) continue
                    val name = o.optString("releaseName")
                        .ifBlank { o.optString("title") }.ifBlank { "SubSource" }
                    out += OnlineSubtitle(
                        name = name,
                        lang = displayLang(iso2, o.optString("language")),
                        downloadUrl = dl,
                        format = formatFromUrl(dl),
                        source = P_SUBSOURCE,
                        langCode = iso2,
                        hearingImpaired = o.optBoolean("hearingImpaired", false),
                        downloadCount = o.optInt("downloadCount").takeIf { it > 0 },
                        season = stage.season,
                        episode = stage.episode,
                        match = classifyMatch(name, ctx.plan.season, ctx.plan.episode, stage.season, stage.episode),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
            if (out.size >= 60) break
        }
        if (out.isEmpty()) lastError?.let { throw it }
        return ProviderFetch(out)
    }

    private fun betaSeries(stage: Stage, ctx: SearchContext): ProviderFetch {
        val apiKey = ctx.keys.betaSeriesApiKey
        if (apiKey.isBlank()) return noKey()
        val out = mutableListOf<OnlineSubtitle>()
        var lastError: Exception? = null
        for (title in stage.titles) {
            if (title.isBlank()) continue
            try {
                out += betaSeriesOnce(title, stage, ctx, apiKey)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
            if (out.size >= 60) break
        }
        if (out.isEmpty()) lastError?.let { throw it }
        return ProviderFetch(out)
    }

    private fun betaSeriesOnce(
        title: String,
        stage: Stage,
        ctx: SearchContext,
        apiKey: String,
    ): List<OnlineSubtitle> {
        fun getAuth(url: String): String = executeText(
            Request.Builder().url(url)
                .header("X-BetaSeries-Key", apiKey.trim())
                .header("User-Agent", UA)
                .header("Accept", "application/json")
                .build(),
        )
        val searchUrl = "https://api.betaseries.com/shows/search?title=" +
            URLEncoder.encode(title, "UTF-8")
        val shows = JSONObject(getAuth(searchUrl)).optJSONArray("shows")
            ?: return emptyList()
        // Avant : seule la première série homonyme était interrogée.
        val wantedNorm = normalizeTitleKey(title)
        val showIds = mutableListOf<Int>()
        for (i in 0 until min(shows.length(), 10)) {
            val show = shows.optJSONObject(i) ?: continue
            val id = show.optInt("id").takeIf { it > 0 } ?: continue
            if (normalizeTitleKey(show.optString("title")) == wantedNorm) {
                showIds.clear()
                showIds += id
                break
            }
            if (showIds.size < 2) showIds += id
        }
        val out = mutableListOf<OnlineSubtitle>()
        for (showId in showIds) {
            val epUrl = buildString {
                append("https://api.betaseries.com/subtitles/show?id=$showId")
                if (stage.season != null) append("&season=${stage.season}")
                if (stage.episode != null) append("&episode=${stage.episode}")
            }
            val arr = JSONObject(getAuth(epUrl)).optJSONArray("subtitles") ?: continue
            for (i in 0 until min(arr.length(), 100)) {
                if (out.size >= 60) break
                val o = arr.optJSONObject(i) ?: continue
                val dl = o.optString("url")
                if (!dl.startsWith("http")) continue
                val iso2 = normalizeLangCode(o.optString("language"))
                if (stage.langs.isNotEmpty() && iso2 !in stage.langs) continue
                val name = o.optString("file").ifBlank { "BetaSeries" }
                out += OnlineSubtitle(
                    name = name,
                    lang = displayLang(iso2, o.optString("language")),
                    downloadUrl = dl,
                    format = formatFromUrl(dl),
                    source = P_BETA,
                    langCode = iso2,
                    season = stage.season,
                    episode = stage.episode,
                    match = classifyMatch(name, ctx.plan.season, ctx.plan.episode, stage.season, stage.episode),
                )
            }
        }
        return out
    }

    private fun jimaku(stage: Stage, ctx: SearchContext): ProviderFetch {
        val key = ctx.keys.jimakuKey
        if (key.isBlank()) return noKey()
        fun getAuth(url: String): String = executeText(
            Request.Builder().url(url)
                .header("Authorization", key.trim())
                .header("User-Agent", UA)
                .header("Accept", "application/json")
                .build(),
        )
        val out = mutableListOf<OnlineSubtitle>()
        var lastError: Exception? = null
        for (title in stage.titles) {
            if (title.isBlank()) continue
            try {
                val entries = JSONArray(
                    getAuth(
                        "https://jimaku.cc/api/entries/search?query=" +
                            URLEncoder.encode(title, "UTF-8"),
                    ),
                )
                // Avant : 3 entrées × 6 premiers fichiers, sans tri par
                // épisode ni langue devinée (« Japonais / Anime » pour
                // tout) : le bon épisode était souvent hors des 6 premiers.
                val files = mutableListOf<OnlineSubtitle>()
                for (index in 0 until min(entries.length(), 5)) {
                    val id = entries.optJSONObject(index)?.optInt("id")
                        ?.takeIf { it > 0 } ?: continue
                    val arr = JSONArray(getAuth("https://jimaku.cc/api/entries/$id/files"))
                    for (fileIndex in 0 until min(arr.length(), 300)) {
                        val file = arr.optJSONObject(fileIndex) ?: continue
                        val url = file.optString("url")
                            .ifBlank { file.optString("downloadUrl") }
                        if (!url.startsWith("https://")) continue
                        val name = file.optString("name").ifBlank { "Jimaku" }
                        val iso2 = guessLangFromName(name) ?: "ja"
                        if (stage.langs.isNotEmpty() && iso2 !in stage.langs) continue
                        files += OnlineSubtitle(
                            name = name,
                            lang = displayLang(iso2, iso2),
                            downloadUrl = url,
                            format = formatFromUrl(url),
                            source = P_JIMAKU,
                            langCode = iso2,
                            match = classifyMatch(
                                name, ctx.plan.season, ctx.plan.episode, null, null,
                            ),
                        )
                    }
                }
                out += files
                    .sortedWith(
                        compareByDescending<OnlineSubtitle> {
                            when (it.match) {
                                SubtitleMatch.EPISODE_EXACT -> 3
                                SubtitleMatch.SEASON_PACK -> 2
                                SubtitleMatch.UNKNOWN -> 1
                                else -> 0
                            }
                        }.thenBy { sub ->
                            val idx = stage.langs.indexOf(sub.langCode)
                            if (idx >= 0) idx else 99
                        },
                    )
                    .take(30)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
            if (out.size >= 60) break
        }
        if (out.isEmpty()) lastError?.let { throw it }
        return ProviderFetch(out)
    }

    // ------------------------------------------------------------------
    // Téléchargement borné + aperçu
    // ------------------------------------------------------------------

    /**
     * Télécharge (ZIP/GZIP décompressés de façon bornée, encodage
     * détecté, HTML/JSON d'erreur rejetés) dans le cache et renvoie
     * l'URI + les premières répliques pour l'aperçu. Erreurs classées
     * en français (quota / clé / réseau), annulation respectée, un seul
     * réessai sur erreur réseau ou serveur — jamais sur 4xx.
     */
    suspend fun downloadDetailed(
        context: android.content.Context,
        sub: OnlineSubtitle,
        keys: OnlineSubtitleKeys = OnlineSubtitleKeys(),
        season: Int? = sub.season,
        episode: Int? = sub.episode,
    ): Result<DownloadedOnlineSubtitle> = withContext(Dispatchers.IO) {
        try {
            val url = if (sub.fileId != null || sub.downloadUrl.startsWith("osv1://")) {
                resolveDownloadUrl(sub, keys.openSubtitlesApiKey)
            } else {
                sub.downloadUrl
            }
            require(url.startsWith("http://", true) || url.startsWith("https://", true)) {
                "Adresse de téléchargement invalide pour ce sous-titre."
            }
            var lastError: Exception? = null
            for (attempt in 0..1) {
                try {
                    val bytes = downloadBytesBounded(url)
                    val decoded = SubtitleDownloader.decodeSubtitleBytes(
                        rawBytes = bytes,
                        season = season,
                        episode = episode,
                        langCode = sub.langCode,
                        formatHint = sub.format,
                        url = url,
                    )
                    val dir = File(context.cacheDir, "subs").apply { mkdirs() }
                    val hash = Formats.toHexLower(
                        MessageDigest.getInstance("SHA-256")
                            .digest((sub.downloadUrl + "|" + sub.name).toByteArray(Charsets.UTF_8)),
                    ).take(16)
                    val out = File(dir, "online_$hash.${decoded.extension}")
                    val tmp = File(dir, "online_$hash.tmp")
                    tmp.writeText(decoded.text, Charsets.UTF_8)
                    if (!tmp.renameTo(out)) {
                        tmp.copyTo(out, overwrite = true)
                        tmp.delete()
                    }
                    check(out.length() > 0) { "Sous-titre vide après téléchargement." }
                    return@withContext Result.success(
                        DownloadedOnlineSubtitle(
                            uri = android.net.Uri.fromFile(out).toString(),
                            format = decoded.extension,
                            previewLines = previewLines(decoded.text),
                            byteSize = decoded.text.toByteArray(Charsets.UTF_8).size,
                        ),
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ProviderHttpException) {
                    // 4xx (quota, clé, introuvable) : réessayer ne sert à rien.
                    if (e.code in 400..499 || attempt == 1) {
                        throw IllegalStateException(httpErrorMessage(sub.source, e.code))
                    }
                    lastError = e
                } catch (e: IllegalArgumentException) {
                    throw e
                } catch (e: IOException) {
                    if (attempt == 1) {
                        throw IllegalStateException(
                            "Téléchargement impossible : réseau injoignable " +
                                "ou délai dépassé. Réessayez.",
                        )
                    }
                    lastError = e
                }
            }
            throw IllegalStateException(
                "Téléchargement impossible : ${lastError?.message ?: "erreur inconnue"}",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Compatibilité : URI seule, null en cas d'échec. */
    suspend fun download(
        context: android.content.Context,
        sub: OnlineSubtitle,
    ): String? = downloadDetailed(context, sub).getOrNull()?.uri

    private fun downloadBytesBounded(url: String): ByteArray {
        val req = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Accept", "*/*")
            .build()
        return client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw ProviderHttpException(res.code)
            val body = res.body ?: throw IOException("réponse vide")
            if (body.contentLength() > SubtitleDownloader.MAX_SUBTITLE_BYTES) {
                throw IllegalArgumentException("Fichier de sous-titre trop volumineux.")
            }
            body.byteStream().use { input ->
                SubtitleDownloader.readBounded(input)
                    ?: throw IllegalArgumentException(
                        "Fichier de sous-titre trop volumineux.",
                    )
            }
        }
    }

    private fun getTextOrThrow(url: String, ua: String = UA): String = executeText(
        Request.Builder().url(url)
            .header("User-Agent", ua)
            .header("Accept", "application/json, */*")
            .build(),
    )

    private fun executeText(req: Request): String =
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw ProviderHttpException(res.code)
            val body = res.body ?: return ""
            if (body.contentLength() > MAX_JSON_BYTES) {
                throw IOException("réponse fournisseur trop volumineuse")
            }
            body.byteStream().use { input ->
                val buffer = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(chunk)
                    if (read < 0) break
                    if (buffer.size() + read > MAX_JSON_BYTES) {
                        throw IOException("réponse fournisseur trop volumineuse")
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toString(Charsets.UTF_8.name())
            }
        }

    // ------------------------------------------------------------------
    // Logique pure : plan, langues, classement, dédup, aperçu
    // ------------------------------------------------------------------

    private val KNOWN_FORMATS = setOf("srt", "vtt", "ass", "ssa", "ttml", "zip")

    internal fun planQuery(
        query: String,
        langs: String,
        season: Int?,
        episode: Int?,
        year: Int?,
        altTitles: List<String>,
    ): OnlineSubtitleQueryPlan {
        val raw = query.trim()
        var effSeason = season?.takeIf { it > 0 }
        var effEpisode = episode?.takeIf { it > 0 }
        if (effSeason == null || effEpisode == null) {
            val parsed = parseSeasonEpisodeFr(raw)
            if (effSeason == null) effSeason = parsed.first
            if (effEpisode == null) effEpisode = parsed.second
        }
        var effYear = year?.takeIf { it in 1900..2100 }
        if (effYear == null) {
            effYear = extractYear(raw)
        }
        val titles = linkedSetOf<String>()
        fun addTitle(candidate: String) {
            val cleaned = cleanTitleForSearch(candidate)
            if (cleaned.length >= 2) titles += cleaned
        }
        addTitle(raw)
        altTitles.forEach { addTitle(it) }
        // Variantes utiles : avant le sous-titre (« Titre : Partie 2 »)
        // et sans accents (titres français cherchés tels quels ailleurs).
        titles.toList().forEach { title ->
            if (title.contains(" : ")) addTitle(title.substringBefore(" : "))
            val deaccented = deaccent(title)
            if (deaccented != title) addTitle(deaccented)
        }
        return OnlineSubtitleQueryPlan(
            titles = titles.take(4),
            season = effSeason,
            episode = effEpisode,
            year = effYear,
            langsOrdered = parseOrderedLangs(langs),
        )
    }

    /** Langues préférées dans l'ordre ; « all »/vide = toutes (liste vide). */
    internal fun parseOrderedLangs(langs: String): List<String> {
        if (langs.isBlank() || langs.equals("all", true)) return emptyList()
        return langs.split(",")
            .map { normalizeLangCode(it) }
            .filter { it.isNotBlank() }
            .distinct()
    }

    internal fun cleanTitleForSearch(raw: String): String {
        val trimmed = raw.trim()
        if (Regex("""^(?:19|20)\d{2}$""").matches(trimmed)) return trimmed
        var text = trimmed
            .replace(Regex("""\.(mkv|mp4|webm|avi|mov|ts|srt|vtt|ass|ssa|zip)$""", RegexOption.IGNORE_CASE), " ")
        text = cleanPlaybackTitle(text)
        text = text
            // Titre lecteur réel : « Série S1:E3 » (buildEpisodeTitle) —
            // ni cleanPlaybackTitle ni parseSeasonEpisode ne connaissent
            // les deux-points, le titre cherché gardait « S1 ».
            .replace(Regex("""(?i)\bs\d{1,2}[: ._-]*e\d{1,3}\b"""), " ")
            .replace(Regex("""(?i)\bs\d{1,2}\b"""), " ")
            .replace(Regex("""(?i)\bsaison\s*\d{1,2}\b"""), " ")
            .replace(Regex("""(?i)\b(épisode|episode|ep)\s*\d{1,4}\b"""), " ")
            .replace(Regex("""(?i)\bE\d{1,3}\b"""), " ")
            .replace(
                Regex(
                    """(?i)\b(truefrench|subfrench|vff|vfq|vf|vo|hdlight|amzn|nf|dsnp|hmax|atvp|""" +
                        """10bit|hdr10|hdr|dv|atmos|remux|proper|repack|web|hdtv|bluray|dvdrip)\b""",
                ),
                " ",
            )
            .replace(Regex("""\b(19|20)\d{2}\b\s*$"""), " ")
            .replace(Regex("""[._]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', '–', ':', '·')
        return text
    }

    private fun extractYear(raw: String): Int? {
        val parenthesized = Regex("""\((19|20)\d{2}\)""").find(raw)
            ?.value?.trim('(', ')')?.toIntOrNull()
        if (parenthesized != null) return parenthesized
        val trailing = Regex("""\b((?:19|20)\d{2})\b\s*$""").find(raw.trim())
            ?.groupValues?.get(1)?.toIntOrNull()
        // « 1917 » seul est un titre, pas une année à relâcher.
        if (trailing != null && raw.trim().split(Regex("""\s+""")).size > 1) {
            return trailing
        }
        return null
    }

    /** SxxExx, 1x03, « Saison 2 Épisode 3 », EP03/E03 absolu. */
    internal fun parseSeasonEpisodeFr(raw: String): Pair<Int?, Int?> {
        Regex("""\bs(\d{1,2})[: ._-]*e(\d{1,3})\b""", RegexOption.IGNORE_CASE)
            .find(raw)?.let {
                return it.groupValues[1].toInt() to it.groupValues[2].toInt()
            }
        Regex(
            """saison\s*(\d{1,2}).*?(?:épisode|episode|ep)\s*(\d{1,4})""",
            RegexOption.IGNORE_CASE,
        ).find(raw)?.let {
                return it.groupValues[1].toInt() to it.groupValues[2].toInt()
            }
        val parsed = SkipTarget.parseSeasonEpisode(raw)
        if (parsed.first > 0 || parsed.second > 0) {
            // parseSeasonEpisode rend saison 1 pour un EP absolu : on ne
            // garde la saison que si elle est écrite dans le texte.
            val explicitSeason = Regex("""(?i)(s\d{1,2}[ ._-]*e\d{1,3}|\d{1,2}x\d{1,3})""")
                .containsMatchIn(raw)
            return (if (explicitSeason) parsed.first.takeIf { it > 0 } else null) to
                parsed.second.takeIf { it > 0 }
        }
        Regex("""(?i)\bE(\d{1,3})\b""").find(raw)?.let {
            return null to it.groupValues[1].toInt()
        }
        return null to null
    }

    internal fun normalizeLangCode(raw: String): String {
        val value = deaccent(raw.trim().lowercase(Locale.ROOT))
        return when (value) {
            "fre", "fra", "fr", "french", "francais", "vf", "vff", "vfq" -> "fr"
            "eng", "en", "english", "anglais", "vo" -> "en"
            "jpn", "ja", "jp", "japanese", "japonais" -> "ja"
            "spa", "es", "spanish", "espagnol" -> "es"
            "deu", "ger", "de", "german", "allemand" -> "de"
            "ita", "it", "italian", "italien" -> "it"
            "por", "pob", "pt", "portuguese", "portugais", "pt-br", "brazilian" -> "pt"
            "kor", "ko", "korean", "coreen" -> "ko"
            "zho", "chi", "zh", "chinese", "chinois" -> "zh"
            "ara", "ar", "arabic", "arabe" -> "ar"
            "rus", "ru", "russian", "russe" -> "ru"
            "nld", "dut", "nl", "dutch", "neerlandais" -> "nl"
            else -> value.take(2).takeIf { it.length == 2 && it.all { c -> c.isLetter() } }
                .orEmpty()
        }
    }

    private fun iso2ToLegacy(iso2: String): String = when (iso2) {
        "fr" -> "fre"
        "en" -> "eng"
        "ja" -> "jpn"
        "es" -> "spa"
        "de" -> "ger"
        "it" -> "ita"
        "pt" -> "por"
        "ko" -> "kor"
        "zh" -> "chi"
        "ar" -> "ara"
        "ru" -> "rus"
        "nl" -> "dut"
        else -> iso2
    }

    internal fun displayLang(iso2: String, raw: String): String = when (iso2) {
        "fr" -> "Français"
        "en" -> "Anglais"
        "ja" -> "Japonais"
        "es" -> "Espagnol"
        "de" -> "Allemand"
        "it" -> "Italien"
        "pt" -> "Portugais"
        "ko" -> "Coréen"
        "zh" -> "Chinois"
        "ar" -> "Arabe"
        "ru" -> "Russe"
        "nl" -> "Néerlandais"
        else -> raw.trim().replaceFirstChar { it.uppercase() }
            .ifBlank { "Langue inconnue" }
    }

    private fun formatFromUrl(url: String): String {
        val ext = url.substringBefore('?').substringAfterLast('.', "")
            .lowercase(Locale.ROOT)
        return ext.takeIf { it in KNOWN_FORMATS } ?: "srt"
    }

    internal fun guessLangFromName(name: String): String? {
        val tokens = deaccent(name.lowercase(Locale.ROOT))
            .split(Regex("""[^a-z]+""")).toSet()
        return when {
            tokens.any { it in setOf("fr", "fre", "fra", "french", "francais", "vf", "vostfr") } -> "fr"
            tokens.any { it in setOf("en", "eng", "english") } -> "en"
            tokens.any { it in setOf("ja", "jpn", "japanese", "jp") } -> "ja"
            else -> null
        }
    }

    /**
     * Épisode exact / pack / autre épisode d'après le nom de release et,
     * quand le fournisseur les donne, ses champs saison/épisode.
     */
    internal fun classifyMatch(
        name: String,
        wantedSeason: Int?,
        wantedEpisode: Int?,
        resultSeason: Int?,
        resultEpisode: Int?,
    ): SubtitleMatch {
        if (wantedEpisode == null && wantedSeason == null) {
            return SubtitleMatch.TITLE_ONLY
        }
        if (resultEpisode != null && wantedEpisode != null) {
            return when {
                resultEpisode != wantedEpisode -> SubtitleMatch.OTHER_EPISODE
                wantedSeason != null && resultSeason != null &&
                    resultSeason != wantedSeason -> SubtitleMatch.OTHER_EPISODE
                else -> SubtitleMatch.EPISODE_EXACT
            }
        }
        val text = deaccent(name.lowercase(Locale.ROOT))
        // Plage S01E01-E12 / S01E01-12 : pack contenant peut-être l'épisode.
        Regex("""s(\d{1,2})[ ._-]*e(\d{1,3})\s*[-~]\s*(?:e)?(\d{1,3})""")
            .find(text)?.let { m ->
                val s = m.groupValues[1].toInt()
                val from = m.groupValues[2].toInt()
                val to = m.groupValues[3].toInt()
                return if ((wantedSeason == null || s == wantedSeason) &&
                    wantedEpisode != null && wantedEpisode in from..to
                ) {
                    SubtitleMatch.SEASON_PACK
                } else {
                    SubtitleMatch.OTHER_EPISODE
                }
            }
        Regex("""s(\d{1,2})[ ._-]*e(\d{1,3})""").find(text)?.let { m ->
            val s = m.groupValues[1].toInt()
            val e = m.groupValues[2].toInt()
            return when {
                wantedEpisode != null && e != wantedEpisode ->
                    SubtitleMatch.OTHER_EPISODE
                wantedSeason != null && s != wantedSeason ->
                    SubtitleMatch.OTHER_EPISODE
                else -> SubtitleMatch.EPISODE_EXACT
            }
        }
        Regex("""\b(\d{1,2})x(\d{1,3})\b""").find(text)?.let { m ->
            val s = m.groupValues[1].toInt()
            val e = m.groupValues[2].toInt()
            return when {
                wantedEpisode != null && e != wantedEpisode ->
                    SubtitleMatch.OTHER_EPISODE
                wantedSeason != null && s != wantedSeason ->
                    SubtitleMatch.OTHER_EPISODE
                else -> SubtitleMatch.EPISODE_EXACT
            }
        }
        val isPack = Regex(
            """(?i)(complete|integrale|season\s*pack|pack\s*saison|""" +
                """saison\s*\d{1,2}\s*(complete|integrale)|s\d{1,2}\s*(complete|pack))""",
        ).containsMatchIn(text)
        if (isPack) return SubtitleMatch.SEASON_PACK
        // Épisode absolu « EP107 » / « - 107 » (anime).
        val absolute = Regex("""(?i)\bep?\s*(\d{1,4})\b""").find(text)
            ?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("""-\s*(\d{2,4})(?:\s|\.|_|$)""").find(text)
                ?.groupValues?.get(1)?.toIntOrNull()
        if (absolute != null && wantedEpisode != null && wantedSeason == null) {
            return if (absolute == wantedEpisode) {
                SubtitleMatch.EPISODE_EXACT
            } else {
                SubtitleMatch.OTHER_EPISODE
            }
        }
        if (resultSeason != null && wantedSeason != null &&
            resultSeason != wantedSeason
        ) {
            return SubtitleMatch.OTHER_EPISODE
        }
        return SubtitleMatch.UNKNOWN
    }

    internal fun dedupKey(sub: OnlineSubtitle): String {
        val nameKey = normalizeTitleKey(sub.name)
        val generic = nameKey.length < 8 ||
            nameKey.contains(normalizeTitleKey(sub.source))
        val base = if (generic) {
            sub.downloadUrl.substringBefore('?').lowercase(Locale.ROOT)
        } else {
            nameKey
        }
        return listOf(
            base, sub.langCode, sub.hearingImpaired.toString(),
            sub.isAiTranslated.toString(),
        ).joinToString("|")
    }

    internal fun normalizeTitleKey(raw: String): String =
        deaccent(raw.lowercase(Locale.ROOT))
            .replace(Regex("""\.(srt|vtt|ass|ssa|zip)$"""), "")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()

    internal fun deaccent(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")

    /**
     * Classement clair : épisode exact d'abord, puis ordre des langues
     * préférées, malentendants/IA en retrait (jamais cachés), puis
     * téléchargements, note et correspondance de release. Les résultats
     * d'un autre épisode avéré sont écartés quand l'épisode est connu.
     */
    internal fun rankSubtitles(
        results: List<OnlineSubtitle>,
        plan: OnlineSubtitleQueryPlan,
        includeAi: Boolean,
        releaseHint: String? = null,
    ): List<OnlineSubtitle> {
        val hintTokens = releaseHint?.let { releaseTokens(it) }.orEmpty()
        fun score(sub: OnlineSubtitle): Double {
            var value = when (sub.match) {
                SubtitleMatch.EPISODE_EXACT -> 100.0
                SubtitleMatch.SEASON_PACK -> 55.0
                SubtitleMatch.UNKNOWN -> 35.0
                SubtitleMatch.TITLE_ONLY -> 20.0
                SubtitleMatch.OTHER_EPISODE -> -100.0
            }
            val langIndex = plan.langsOrdered.indexOf(sub.langCode)
            value += when {
                plan.langsOrdered.isEmpty() -> 10.0
                langIndex == 0 -> 40.0
                langIndex == 1 -> 28.0
                langIndex == 2 -> 18.0
                langIndex > 2 -> 10.0
                sub.langCode.isBlank() -> -5.0
                else -> 0.0
            }
            if (sub.hearingImpaired) value -= 18.0
            if (sub.isAiTranslated) value -= 25.0
            sub.downloadCount?.takeIf { it > 0 }?.let {
                value += min(15.0, log10(it.toDouble() + 1.0) * 4.0)
            }
            sub.rating?.let { value += (it - 5.0).coerceIn(-3.0, 5.0) }
            if (plan.year != null && sub.year != null) {
                value += if (sub.year == plan.year) 10.0 else -15.0
            }
            if (hintTokens.isNotEmpty()) {
                val overlap = releaseTokens(sub.name).intersect(hintTokens).size
                value += min(12, overlap * 4).toDouble()
            }
            value += (7 - sourcePriority(sub.source)).toDouble()
            if (sub.format == "zip") value -= 2.0
            return value
        }
        val filtered = results.filter { sub ->
            (includeAi || !sub.isAiTranslated) &&
                !(plan.episode != null && sub.match == SubtitleMatch.OTHER_EPISODE)
        }
        val byUrl = filtered.distinctBy { it.downloadUrl.trim().lowercase(Locale.ROOT) }
        val deduped = byUrl
            .groupBy { dedupKey(it) }
            .values
            .map { group -> group.maxByOrNull { score(it) } ?: group.first() }
        return deduped.sortedWith(
            compareByDescending<OnlineSubtitle> { score(it) }
                .thenBy {
                    val idx = plan.langsOrdered.indexOf(it.langCode)
                    if (idx >= 0) idx else 99
                }
                .thenByDescending { it.downloadCount ?: 0 }
                .thenBy { it.name.lowercase(Locale.ROOT) },
        )
    }

    private fun releaseTokens(raw: String): Set<String> {
        val known = setOf(
            "1080p", "720p", "2160p", "480p", "web", "webrip", "bluray",
            "hdtv", "amzn", "nf", "dsnp", "hmax", "atvp", "x264", "x265",
            "hevc", "av1", "hdr", "atmos", "aac", "dts", "remux",
        )
        return deaccent(raw.lowercase(Locale.ROOT))
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it in known }
            .toSet()
    }

    private fun sourcePriority(source: String): Int = when (source) {
        P_OS_V3 -> 0
        P_WYZIE -> 1
        P_OS_V1 -> 2
        P_OS_REST -> 3
        P_SUBDL -> 4
        P_SUBSOURCE -> 5
        P_JIMAKU -> 6
        P_BETA -> 7
        else -> 8
    }

    /** Erreur HTTP classée en français : quota ≠ clé ≠ serveur. */
    internal fun httpErrorMessage(provider: String, code: Int): String = when (code) {
        401, 403 -> "$provider : clé API refusée ou accès interdit (HTTP $code) — " +
            "vérifiez la clé dans les Paramètres."
        404 -> "$provider : aucun résultat à cette adresse (HTTP 404)."
        406, 429 -> "$provider : quota atteint (HTTP $code) — réessayez plus tard."
        in 500..599 -> "$provider : serveur en panne (HTTP $code) — réessayez plus tard."
        else -> "$provider : erreur HTTP $code."
    }

    /** Premières répliques lisibles (SRT/VTT/ASS), horodatage simplifié. */
    internal fun previewLines(text: String, maxLines: Int = 5): List<String> {
        val out = mutableListOf<String>()
        val lines = text.lineSequence().iterator()
        var pendingTime: String? = null
        while (lines.hasNext() && out.size < maxLines) {
            val raw = lines.next().trim()
            if (raw.isBlank()) continue
            if (raw.startsWith("Dialogue:", true)) {
                val parts = raw.substringAfter(':').split(",", limit = 10)
                val spoken = cleanCueText(parts.getOrNull(9).orEmpty())
                val time = parts.getOrNull(1)?.trim()?.substringBefore('.')
                if (spoken.isNotBlank()) {
                    out += listOfNotNull(time, spoken).joinToString(" — ")
                }
                continue
            }
            if (raw.contains("-->")) {
                pendingTime = raw.substringBefore("-->").trim()
                    .substringBefore(',').substringBefore('.')
                    .removePrefix("00:")
                continue
            }
            if (raw.equals("WEBVTT", true) || raw.all { it.isDigit() } ||
                raw.startsWith("NOTE", true) || raw.startsWith("[")
            ) {
                continue
            }
            val spoken = cleanCueText(raw)
            if (spoken.isBlank()) continue
            out += listOfNotNull(pendingTime, spoken).joinToString(" — ")
            pendingTime = null
        }
        return out.map { it.take(140) }
    }

    private fun cleanCueText(raw: String): String = raw
        .replace(Regex("""\{[^}]*\}"""), "")
        .replace(Regex("""<[^>]+>"""), "")
        .replace("\\N", " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
}
