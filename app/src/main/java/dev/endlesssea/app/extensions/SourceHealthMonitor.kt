package dev.endlesssea.app.extensions

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.core.extensions.SourceHealthChecker
import dev.endlesssea.core.extensions.SourceHealthReport as CoreSourceHealthReport
import dev.endlesssea.core.extensions.SourceHealthStatus as CoreSourceHealthStatus
import dev.endlesssea.data.db.ExtensionDao
import dev.endlesssea.data.db.ExtensionEntity
import dev.endlesssea.extensions.api.error.SourceErrorKind
import dev.endlesssea.extensions.api.error.countsAsSourceFailure
import dev.endlesssea.extensions.api.error.sourceErrorKind
import dev.endlesssea.extensions.api.error.userMessageFr
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.FilterSet
import dev.endlesssea.extensions.api.model.LinkRequest
import dev.endlesssea.extensions.api.model.MainPageRequest
import dev.endlesssea.extensions.loader.ExtensionRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

typealias SourceHealthStatus = CoreSourceHealthStatus
typealias SourceHealthReport = CoreSourceHealthReport

@Singleton
class SourceHealthMonitor @Inject constructor(
    private val extensionDao: ExtensionDao,
    private val registry: ExtensionRegistry,
    @ApplicationContext private val context: Context,
) : SourceHealthChecker {

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _reports = MutableStateFlow(loadPersistedReports())
    val reports: StateFlow<Map<String, SourceHealthReport>> = _reports

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking

    /**
     * §es-076/205/223 : compteurs locaux par source (recherches réelles +
     * sondes), base du circuit-breaker et de l'ordre « saines d'abord ».
     * Persistés dans le même fichier de préférences, clé additive : les
     * rapports existants sont inchangés. Rien ne quitte l'appareil.
     */
    private val _stats = MutableStateFlow(loadPersistedStats())
    val stats: StateFlow<Map<String, SourcePriority.Stats>> = _stats

    fun statsFor(pkg: String): SourcePriority.Stats? = _stats.value[pkg]

    fun statusFor(pkg: String): SourceHealthStatus? = _reports.value[pkg]?.status

    /** Vrai si la source est en pause (circuit ouvert) à [nowMs]. */
    fun isPaused(pkg: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        SourcePriority.isCircuitOpen(_stats.value[pkg], nowMs)

    /**
     * Enregistre l'issue d'un appel réel (recherche, page suivante, sonde).
     * Un succès referme le circuit immédiatement.
     */
    fun recordOutcome(
        pkg: String,
        success: Boolean,
        latencyMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (pkg.isBlank()) return
        _stats.update { current ->
            current + (pkg to SourcePriority.record(current[pkg], success, latencyMs, nowMs))
        }
        persistStatsThrottled(nowMs)
    }

    /** Issue neutre : source dégradée/captcha/limitée — répond, mais pas saine. */
    fun recordNeutral(pkg: String, latencyMs: Long, nowMs: Long = System.currentTimeMillis()) {
        if (pkg.isBlank()) return
        _stats.update { current ->
            current + (pkg to SourcePriority.recordNeutral(current[pkg], latencyMs, nowMs))
        }
        persistStatsThrottled(nowMs)
    }

    @Volatile
    private var lastStatsPersistMs: Long = 0L

    private fun persistStatsThrottled(nowMs: Long) {
        // Une recherche en éventail sur 197 sources réécrivait tout le JSON
        // des compteurs à chaque réponse.
        if (nowMs - lastStatsPersistMs < 2_000L) return
        lastStatsPersistMs = nowMs
        persistStats(_stats.value)
    }

    private fun recordReportOutcome(report: SourceHealthReport, nowMs: Long) {
        when (report.status) {
            SourceHealthStatus.HEALTHY ->
                recordOutcome(report.pkg, true, report.latencyMs, nowMs)
            SourceHealthStatus.DOWN ->
                recordOutcome(report.pkg, false, report.latencyMs, nowMs)
            else -> recordNeutral(report.pkg, report.latencyMs, nowMs)
        }
    }

    /** Diagnostic exportable, expurgé de tout secret (voir [SourcePriority]). */
    fun diagnosticReport(nowMs: Long = System.currentTimeMillis()): String {
        val pkgs = (_reports.value.keys + _stats.value.keys).distinct()
        return SourcePriority.diagnosticReport(
            pkgs.map { pkg ->
                Triple(
                    _reports.value[pkg]?.name ?: pkg,
                    _reports.value[pkg]?.status,
                    _stats.value[pkg],
                )
            },
            nowMs,
        )
    }

    private fun persistStats(map: Map<String, SourcePriority.Stats>) {
        runCatching {
            val arr = JSONArray()
            map.forEach { (pkg, s) ->
                arr.put(
                    JSONObject().apply {
                        put("pkg", pkg)
                        put("ok", s.okCount)
                        put("fail", s.failCount)
                        put("consecFail", s.consecutiveFailures)
                        put("latencyEmaMs", s.latencyEmaMs)
                        put("lastOkAtMs", s.lastOkAtMs)
                        put("lastFailAtMs", s.lastFailAtMs)
                    },
                )
            }
            prefs.edit().putString(KEY_STATS_JSON, arr.toString()).apply()
        }
    }

    private fun loadPersistedStats(): Map<String, SourcePriority.Stats> = runCatching {
        val raw = prefs.getString(KEY_STATS_JSON, null) ?: return@runCatching emptyMap()
        val arr = JSONArray(raw)
        val out = linkedMapOf<String, SourcePriority.Stats>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val pkg = o.optString("pkg").takeIf { it.isNotBlank() } ?: continue
            out[pkg] = SourcePriority.Stats(
                okCount = o.optInt("ok", 0).coerceAtLeast(0),
                failCount = o.optInt("fail", 0).coerceAtLeast(0),
                consecutiveFailures = o.optInt("consecFail", 0).coerceAtLeast(0),
                latencyEmaMs = o.optLong("latencyEmaMs", 0L).coerceAtLeast(0L),
                lastOkAtMs = o.optLong("lastOkAtMs", 0L),
                lastFailAtMs = o.optLong("lastFailAtMs", 0L),
            )
        }
        out
    }.getOrDefault(emptyMap())

    override suspend fun runScheduledCheck(): Boolean {
        // §chantier-M : sonde automatique = appel public imposé, jamais
        // en hors-ligne strict ni sans réseau (le worker réessaiera).
        if (!dev.endlesssea.app.net.MobileData.availability(context)
                .allowsAutomaticPublicCall
        ) {
            return false
        }
        if (!dev.endlesssea.app.net.MobileData.allowed(context)) return false
        checkRotationBatch(limit = DAILY_ROTATION_LIMIT, forceLinksProbe = false)
        return true
    }

    suspend fun checkIfDue(intervalMs: Long = DEFAULT_CHECK_INTERVAL_MS) {
        val lastAt = prefs.getLong(KEY_LAST_CHECK_AT, 0L)
        if (System.currentTimeMillis() - lastAt < intervalMs) return
        if (!dev.endlesssea.app.net.MobileData.availability(context)
                .allowsAutomaticPublicCall
        ) {
            return
        }
        if (!dev.endlesssea.app.net.MobileData.allowed(context)) return
        checkRotationBatch(limit = DAILY_ROTATION_LIMIT, forceLinksProbe = false)
    }

    /**
     * Contrôle quotidien par rotation : teste jusqu'à [limit] sources (les plus anciennement
     * vérifiées en priorité) et réserve la résolution coûteuse `loadLinks` au contrôle
     * hebdomadaire (ou premier passage).
     */
    suspend fun checkRotationBatch(
        limit: Int = DAILY_ROTATION_LIMIT,
        forceLinksProbe: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        if (_checking.value) return@withContext
        _checking.value = true
        try {
            val allEnabled = extensionDao.enabled().orEmpty()
            if (allEnabled.isEmpty()) return@withContext
            // Élaguer seulement les désinstallées : désactiver une source ne
            // doit pas effacer son historique de santé.
            val installed = extensionDao.all().orEmpty()
            pruneStale((installed.ifEmpty { allEnabled }).map { it.pkg }.toSet())
            // §corpus-J : la sonde quotidienne ne doit pas interroger une
            // source adulte en arrière-plan quand l'utilisateur ne les
            // affiche pas (recherche « a » + fiche, noms persistés/journalisés).
            val enabled = if (dev.endlesssea.extensions.loader.AppEnv.showNsfw) {
                allEnabled
            } else {
                allEnabled.filterNot {
                    runCatching { registry.isNsfw(it.pkg) }.getOrNull() == true
                }
            }
            if (enabled.isEmpty()) return@withContext
            val existing = _reports.value
            val batch = enabled
                .sortedWith(
                    compareBy<ExtensionEntity>(
                        { existing[it.pkg]?.checkedAtMs ?: 0L },
                        { it.pkg },
                    ),
                )
                .take(limit.coerceAtLeast(1))
            probeBatch(batch, existing, forceLinksProbe = forceLinksProbe, nowMs = nowMs)
        } finally {
            _checking.value = false
        }
    }

    /** Contrôle manuel complet de toutes les sources activées (inclut `loadLinks`). */
    suspend fun checkAllEnabled() = withContext(Dispatchers.IO) {
        if (_checking.value) return@withContext
        _checking.value = true
        try {
            val enabled = extensionDao.enabled().orEmpty()
            val installed = extensionDao.all().orEmpty()
            pruneStale((installed.ifEmpty { enabled }).map { it.pkg }.toSet())
            if (enabled.isEmpty()) return@withContext
            probeBatch(enabled, _reports.value, forceLinksProbe = true, nowMs = System.currentTimeMillis())
        } finally {
            _checking.value = false
        }
    }

    suspend fun checkSingle(pkg: String): SourceHealthReport = withContext(Dispatchers.IO) {
        val row = extensionDao.byId(pkg)
        val name = row?.name ?: pkg
        val prev = _reports.value[pkg]
        _reports.update {
            it + (
                pkg to SourceHealthReport(
                    pkg = pkg,
                    name = name,
                    status = SourceHealthStatus.CHECKING,
                    detail = "Vérification recherche & liens…",
                    lastLinksProbeAtMs = prev?.lastLinksProbeAtMs ?: 0L,
                )
                )
        }
        val report = probeSource(pkg, name, prev = prev, forceLinksProbe = true)
        recordReportOutcome(report, System.currentTimeMillis())
        _reports.update { it + (pkg to report) }
        persistReports(_reports.value)
        report
    }

    /** §corpus-J : rapports/compteurs des sources désinstallées élagués. */
    private fun pruneStale(installedPkgs: Set<String>) {
        val keptReports = _reports.value.filterKeys { it in installedPkgs }
        if (keptReports.size != _reports.value.size) {
            _reports.value = keptReports
            persistReports(keptReports)
        }
        val keptStats = _stats.value.filterKeys { it in installedPkgs }
        if (keptStats.size != _stats.value.size) {
            _stats.value = keptStats
            persistStats(keptStats)
        }
    }

    private suspend fun probeBatch(
        batch: List<ExtensionEntity>,
        previous: Map<String, SourceHealthReport>,
        forceLinksProbe: Boolean,
        nowMs: Long,
    ) {
        val current = previous.toMutableMap()
        batch.forEach { ext ->
            val prev = previous[ext.pkg]
            current[ext.pkg] = SourceHealthReport(
                pkg = ext.pkg,
                name = ext.name,
                status = SourceHealthStatus.CHECKING,
                detail = if (shouldProbeLinks(prev, forceLinksProbe, nowMs)) {
                    "Vérification recherche & liens…"
                } else {
                    "Vérification recherche & catalogue…"
                },
                lastLinksProbeAtMs = prev?.lastLinksProbeAtMs ?: 0L,
            )
        }
        _reports.value = current.toMap()

        val gate = Semaphore(4)
        coroutineScope {
            batch.map { ext ->
                async {
                    gate.withPermit {
                        val prev = previous[ext.pkg]
                        val report = probeSource(
                            pkg = ext.pkg,
                            name = ext.name,
                            prev = prev,
                            forceLinksProbe = forceLinksProbe,
                            nowMs = nowMs,
                        )
                        recordReportOutcome(report, nowMs)
                        _reports.update { it + (ext.pkg to report) }
                    }
                }
            }.awaitAll()
        }
        prefs.edit().putLong(KEY_LAST_CHECK_AT, nowMs).apply()
        persistReports(_reports.value)
        lastStatsPersistMs = nowMs
        persistStats(_stats.value)
    }

    private fun shouldProbeLinks(
        prev: SourceHealthReport?,
        forceLinksProbe: Boolean,
        nowMs: Long,
    ): Boolean {
        if (forceLinksProbe) return true
        val lastLinksAt = prev?.lastLinksProbeAtMs ?: 0L
        return lastLinksAt <= 0L || (nowMs - lastLinksAt) >= WEEKLY_LINKS_INTERVAL_MS
    }

    /**
     * runCatching qui ne capture pas l'annulation : avant, le timeout de
     * sonde (18 s) était avalé par les runCatching internes, puis relancé
     * en CancellationException qui faisait échouer tout le lot.
     */
    private suspend fun <T> probeCatching(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (c: CancellationException) {
        throw c
    } catch (t: Throwable) {
        Result.failure(t)
    }

    private suspend fun probeSource(
        pkg: String,
        name: String,
        prev: SourceHealthReport? = null,
        forceLinksProbe: Boolean = true,
        nowMs: Long = System.currentTimeMillis(),
    ): SourceHealthReport {
        val startedAt = System.currentTimeMillis()
        val prevLinksAt = prev?.lastLinksProbeAtMs ?: 0L
        val doLinks = shouldProbeLinks(prev, forceLinksProbe, nowMs)
        return try {
            withTimeout(18_000L) {
                val ext = registry.instance(pkg)
                // Les rubriques sont un signal distinct de la recherche : une
                // source peut répondre à « a » tout en n'exposant qu'un pauvre
                // catalogue générique. On les compte à chaque diagnostic sans
                // charger toutes leurs pages.
                val categories = probeCatching { ext.categories() }.getOrDefault(emptyList())
                val categoryCount = categories.size
                val searchAttempt = probeCatching { ext.search("a", 1, FilterSet()) }
                // §corpus-J/chantier-E : captcha, limite de débit et connexion
                // requise ne sont pas des pannes — la source répond.
                searchAttempt.exceptionOrNull()?.let { error ->
                    val kind = error.sourceErrorKind()
                    if (!kind.countsAsSourceFailure() &&
                        kind != SourceErrorKind.NO_RESULTS
                    ) {
                        return@withTimeout SourceHealthReport(
                            pkg = pkg,
                            name = name,
                            status = SourceHealthStatus.DEGRADED,
                            latencyMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
                            detail = kind.userMessageFr(),
                            checkedAtMs = nowMs,
                            lastLinksProbeAtMs = prevLinksAt,
                        )
                    }
                }
                val searchRes = searchAttempt.getOrNull()
                val searchItems = searchRes?.items.orEmpty()
                val searchOk = searchItems.isNotEmpty()

                val catalogItems = if (!searchOk) {
                    if (categories.isNotEmpty()) {
                        probeCatching { ext.getMainPage(MainPageRequest(categories.first().key, 1)) }
                            .getOrNull()?.items.orEmpty()
                    } else {
                        emptyList()
                    }
                } else {
                    emptyList()
                }

                val items = searchItems.ifEmpty { catalogItems }
                if (items.isEmpty()) {
                    val sharedExt = probeCatching { ext.extractors() }.getOrDefault(emptyList())
                    val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                    if (sharedExt.isNotEmpty()) {
                        return@withTimeout SourceHealthReport(
                            pkg = pkg,
                            name = name,
                            status = SourceHealthStatus.HEALTHY,
                            latencyMs = elapsed,
                            catalogItems = 0,
                            searchOk = true,
                            linksCount = sharedExt.size,
                            detail = "${sharedExt.size} extracteur(s) partagé(s)",
                            checkedAtMs = nowMs,
                            lastLinksProbeAtMs = nowMs,
                        )
                    }
                    // Une réponse vide n'est pas une panne : une source de
                    // niche peut légitimement ne rien rendre pour la requête
                    // de sonde et sa première rubrique. Seuls timeout,
                    // exception réseau/parsing ou échec de chargement comptent
                    // comme panne. Le vide reste visible et neutre, sans
                    // ouvrir le circuit ni retirer la source des recherches.
                    EsLog.w(
                        "SourceHealth",
                        pkg,
                        "Sonde sans résultat : source joignable (${elapsed} ms)",
                    )
                    return@withTimeout SourceHealthReport(
                        pkg = pkg,
                        name = name,
                        status = SourceHealthStatus.DEGRADED,
                        latencyMs = elapsed,
                        catalogItems = 0,
                        searchOk = false,
                        linksCount = 0,
                        detail = "Source joignable · aucun résultat de test",
                        checkedAtMs = nowMs,
                        lastLinksProbeAtMs = prevLinksAt,
                    )
                }

                val sample = items.first()
                val loadedDetails = probeCatching { ext.load(sample.url) }.getOrNull()
                if (loadedDetails == null) {
                    val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                    EsLog.e(
                        "SourceHealth",
                        pkg,
                        "Fiche d'aperçu inaccessible (${elapsed} ms)",
                        recoverable = true,
                    )
                    return@withTimeout SourceHealthReport(
                        pkg = pkg,
                        name = name,
                        status = SourceHealthStatus.DEGRADED,
                        latencyMs = elapsed,
                        catalogItems = items.size,
                        searchOk = searchOk,
                        linksCount = 0,
                        detail = "Recherche OK (${items.size}) · fiche inaccessible",
                        checkedAtMs = nowMs,
                        lastLinksProbeAtMs = prevLinksAt,
                    )
                }

                val detailScore = listOf(
                    !loadedDetails.posterUrl.isNullOrBlank(),
                    !loadedDetails.synopsis.isNullOrBlank(),
                    loadedDetails.genres.isNotEmpty(),
                    loadedDetails.year != null,
                    loadedDetails.seasons.any { it.episodes.isNotEmpty() },
                ).count { it }
                val coverageLabel = "$categoryCount catalogue(s) · fiche $detailScore/5"

                if (!doLinks) {
                    val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                    val carriedLinks = prev?.linksCount ?: 0
                    val status = when {
                        !searchOk || elapsed >= 4500L -> SourceHealthStatus.DEGRADED
                        else -> SourceHealthStatus.HEALTHY
                    }
                    val detail = when {
                        !searchOk -> "$coverageLabel · recherche vide (liens hebdo)"
                        elapsed >= 4500L -> "Lent (${elapsed} ms) · $coverageLabel"
                        carriedLinks > 0 -> "$coverageLabel · $carriedLinks lien(s) hebdo"
                        else -> coverageLabel
                    }
                    return@withTimeout SourceHealthReport(
                        pkg = pkg,
                        name = name,
                        status = status,
                        latencyMs = elapsed,
                        catalogItems = items.size,
                        searchOk = searchOk,
                        linksCount = carriedLinks,
                        detail = detail,
                        checkedAtMs = nowMs,
                        lastLinksProbeAtMs = prevLinksAt,
                    )
                }

                val firstEpisode = loadedDetails.seasons.flatMap { it.episodes }.firstOrNull()
                    ?: Episode(id = sample.url, number = 1f, data = sample.url)
                val linksResult = probeCatching {
                    ext.loadLinks(
                        LinkRequest(
                            episode = firstEpisode,
                            mediaId = loadedDetails.id.ifBlank { sample.url },
                        ),
                    )
                }
                val resolvedLinks = linksResult.getOrDefault(emptyList())
                val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)

                when {
                    linksResult.isFailure || resolvedLinks.isEmpty() -> {
                        // Type d'erreur seulement : le message brut peut
                        // contenir une URL signée ou un titre adulte.
                        val reason = linksResult.exceptionOrNull()
                            ?.javaClass?.simpleName.orEmpty()
                        EsLog.e(
                            "SourceHealth",
                            pkg,
                            "Source : aucun lien vidéo résolu (${elapsed} ms)",
                            reason.orEmpty(),
                            recoverable = true,
                        )
                        SourceHealthReport(
                            pkg = pkg,
                            name = name,
                            status = SourceHealthStatus.DEGRADED,
                            latencyMs = elapsed,
                            catalogItems = items.size,
                            searchOk = searchOk,
                            linksCount = 0,
                            detail = "$coverageLabel · liens indisponibles",
                            checkedAtMs = nowMs,
                            lastLinksProbeAtMs = nowMs,
                        )
                    }
                    !searchOk -> {
                        EsLog.e(
                            "SourceHealth",
                            pkg,
                            "Source : recherche muette mais catalogue & liens OK (${elapsed} ms)",
                            recoverable = true,
                        )
                        SourceHealthReport(
                            pkg = pkg,
                            name = name,
                            status = SourceHealthStatus.DEGRADED,
                            latencyMs = elapsed,
                            catalogItems = items.size,
                            searchOk = false,
                            linksCount = resolvedLinks.size,
                            detail = "$coverageLabel · ${resolvedLinks.size} lien(s) · recherche vide",
                            checkedAtMs = nowMs,
                            lastLinksProbeAtMs = nowMs,
                        )
                    }
                    elapsed >= 4500L -> {
                        EsLog.e(
                            "SourceHealth",
                            pkg,
                            "Source lente (${elapsed} ms)",
                            recoverable = true,
                        )
                        SourceHealthReport(
                            pkg = pkg,
                            name = name,
                            status = SourceHealthStatus.DEGRADED,
                            latencyMs = elapsed,
                            catalogItems = items.size,
                            searchOk = true,
                            linksCount = resolvedLinks.size,
                            detail = "Lent (${elapsed} ms) · $coverageLabel · ${resolvedLinks.size} lien(s)",
                            checkedAtMs = nowMs,
                            lastLinksProbeAtMs = nowMs,
                        )
                    }
                    else -> {
                        SourceHealthReport(
                            pkg = pkg,
                            name = name,
                            status = SourceHealthStatus.HEALTHY,
                            latencyMs = elapsed,
                            catalogItems = items.size,
                            searchOk = true,
                            linksCount = resolvedLinks.size,
                            detail = "$coverageLabel · ${resolvedLinks.size} lien(s) résolu(s)",
                            checkedAtMs = nowMs,
                            lastLinksProbeAtMs = nowMs,
                        )
                    }
                }
            }
        } catch (timeout: TimeoutCancellationException) {
            // Délai de sonde dépassé : un verdict, pas une annulation du lot.
            val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            EsLog.e(
                "SourceHealth",
                pkg,
                "Source en panne : délai de vérification dépassé (${elapsed} ms)",
                recoverable = true,
            )
            SourceHealthReport(
                pkg = pkg,
                name = name,
                status = SourceHealthStatus.DOWN,
                latencyMs = elapsed,
                catalogItems = 0,
                searchOk = false,
                linksCount = 0,
                detail = "Délai de vérification dépassé",
                checkedAtMs = nowMs,
                lastLinksProbeAtMs = prevLinksAt,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            val kind = t.sourceErrorKind()
            EsLog.e(
                "SourceHealth",
                pkg,
                "Source en panne (${elapsed} ms)",
                t::class.simpleName.orEmpty(),
                recoverable = false,
            )
            SourceHealthReport(
                pkg = pkg,
                name = name,
                status = if (kind.countsAsSourceFailure()) {
                    SourceHealthStatus.DOWN
                } else {
                    SourceHealthStatus.DEGRADED
                },
                latencyMs = elapsed,
                catalogItems = 0,
                searchOk = false,
                linksCount = 0,
                detail = kind.userMessageFr(),
                checkedAtMs = nowMs,
                lastLinksProbeAtMs = prevLinksAt,
            )
        }
    }

    private fun persistReports(map: Map<String, SourceHealthReport>) {
        runCatching {
            val arr = JSONArray()
            map.values
                .filter { it.status != SourceHealthStatus.CHECKING && it.status != SourceHealthStatus.UNKNOWN }
                .forEach { rep ->
                    arr.put(
                        JSONObject().apply {
                            put("pkg", rep.pkg)
                            put("name", rep.name)
                            put("status", rep.status.name)
                            put("latencyMs", rep.latencyMs)
                            put("catalogItems", rep.catalogItems)
                            put("searchOk", rep.searchOk)
                            put("linksCount", rep.linksCount)
                            put("detail", rep.detail)
                            put("checkedAtMs", rep.checkedAtMs)
                            put("lastLinksProbeAtMs", rep.lastLinksProbeAtMs)
                        },
                    )
                }
            prefs.edit().putString(KEY_REPORTS_JSON, arr.toString()).apply()
        }
    }

    private fun loadPersistedReports(): Map<String, SourceHealthReport> = runCatching {
        val raw = prefs.getString(KEY_REPORTS_JSON, null) ?: return@runCatching emptyMap()
        val arr = JSONArray(raw)
        val out = linkedMapOf<String, SourceHealthReport>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val pkg = o.optString("pkg").takeIf { it.isNotBlank() } ?: continue
            val status = runCatching {
                SourceHealthStatus.valueOf(o.optString("status", SourceHealthStatus.UNKNOWN.name))
            }.getOrDefault(SourceHealthStatus.UNKNOWN)
            out[pkg] = SourceHealthReport(
                pkg = pkg,
                name = o.optString("name", pkg),
                status = status,
                latencyMs = o.optLong("latencyMs", 0L),
                catalogItems = o.optInt("catalogItems", 0),
                searchOk = o.optBoolean("searchOk", false),
                linksCount = o.optInt("linksCount", 0),
                detail = o.optString("detail", ""),
                checkedAtMs = o.optLong("checkedAtMs", 0L),
                lastLinksProbeAtMs = o.optLong("lastLinksProbeAtMs", 0L),
            )
        }
        out
    }.getOrDefault(emptyMap())

    companion object {
        private const val PREFS_NAME = "es_source_health"
        private const val KEY_REPORTS_JSON = "reports_json"
        private const val KEY_STATS_JSON = "stats_json"
        private const val KEY_LAST_CHECK_AT = "last_check_at_ms"
        private const val DEFAULT_CHECK_INTERVAL_MS = 24L * 3_600_000L
        const val WEEKLY_LINKS_INTERVAL_MS = 7L * 24L * 3_600_000L
        const val DAILY_ROTATION_LIMIT = 5
    }
}
