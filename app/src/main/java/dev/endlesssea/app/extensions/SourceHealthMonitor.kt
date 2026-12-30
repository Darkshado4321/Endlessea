package dev.endlesssea.app.extensions

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.core.extensions.SourceHealthChecker
import dev.endlesssea.core.extensions.SourceHealthReport as CoreSourceHealthReport
import dev.endlesssea.core.extensions.SourceHealthStatus as CoreSourceHealthStatus
import dev.endlesssea.data.db.ExtensionDao
import dev.endlesssea.data.db.ExtensionEntity
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.FilterSet
import dev.endlesssea.extensions.api.model.LinkRequest
import dev.endlesssea.extensions.api.model.MainPageRequest
import dev.endlesssea.extensions.loader.ExtensionRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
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

    override suspend fun runScheduledCheck(): Boolean {
        if (!dev.endlesssea.app.net.MobileData.allowed(context)) return false
        checkRotationBatch(limit = DAILY_ROTATION_LIMIT, forceLinksProbe = false)
        return true
    }

    suspend fun checkIfDue(intervalMs: Long = DEFAULT_CHECK_INTERVAL_MS) {
        val lastAt = prefs.getLong(KEY_LAST_CHECK_AT, 0L)
        if (System.currentTimeMillis() - lastAt < intervalMs) return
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
            val enabled = extensionDao.enabled()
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
            val enabled = extensionDao.enabled()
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
        _reports.update { it + (pkg to report) }
        persistReports(_reports.value)
        report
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

        // Ne crée jamais des centaines de coroutines/runtimes QuickJS d'un
        // coup. Le diagnostic joint montre un OOM à la limite de 384 Mio lors
        // d'une passe sur le catalogue complet. Deux sondes transitoires en
        // parallèle gardent un débit correct sans retenir toutes les sources.
        batch.chunked(PROBE_CONCURRENCY).forEach { chunk ->
            coroutineScope {
                chunk.map { ext ->
                    async {
                        val prev = previous[ext.pkg]
                        val report = probeSource(
                            pkg = ext.pkg,
                            name = ext.name,
                            prev = prev,
                            forceLinksProbe = forceLinksProbe,
                            nowMs = nowMs,
                        )
                        _reports.update { it + (ext.pkg to report) }
                    }
                }.awaitAll()
            }
        }
        prefs.edit().putLong(KEY_LAST_CHECK_AT, nowMs).apply()
        persistReports(_reports.value)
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
                val ext = registry.transientInstance(pkg)
                try {
                val searchRes = runCatching { ext.search("a", 1, FilterSet()) }.getOrNull()
                val searchItems = searchRes?.items.orEmpty()
                val searchOk = searchItems.isNotEmpty()

                val catalogItems = if (!searchOk) {
                    val cats = runCatching { ext.categories() }.getOrDefault(emptyList())
                    if (cats.isNotEmpty()) {
                        runCatching { ext.getMainPage(MainPageRequest(cats.first().key, 1)) }
                            .getOrNull()?.items.orEmpty()
                    } else {
                        emptyList()
                    }
                } else {
                    emptyList()
                }

                val items = searchItems.ifEmpty { catalogItems }
                if (items.isEmpty()) {
                    val sharedExt = runCatching { ext.extractors() }.getOrDefault(emptyList())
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
                    EsLog.e(
                        "SourceHealth",
                        pkg,
                        "Source « $name » en panne : recherche et catalogue vides (${elapsed} ms)",
                        recoverable = false,
                    )
                    return@withTimeout SourceHealthReport(
                        pkg = pkg,
                        name = name,
                        status = SourceHealthStatus.DOWN,
                        latencyMs = elapsed,
                        catalogItems = 0,
                        searchOk = false,
                        linksCount = 0,
                        detail = "Recherche et catalogue vides",
                        checkedAtMs = nowMs,
                        lastLinksProbeAtMs = prevLinksAt,
                    )
                }

                val sample = items.first()
                val loadedDetails = runCatching { ext.load(sample.url) }.getOrNull()
                if (loadedDetails == null) {
                    val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                    EsLog.e(
                        "SourceHealth",
                        pkg,
                        "Source « $name » : fiche d'aperçu inaccessible (${elapsed} ms)",
                        sample.url,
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

                if (!doLinks) {
                    val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                    val carriedLinks = prev?.linksCount ?: 0
                    val status = when {
                        !searchOk || elapsed >= 4500L -> SourceHealthStatus.DEGRADED
                        else -> SourceHealthStatus.HEALTHY
                    }
                    val detail = when {
                        !searchOk -> "Catalogue OK · recherche vide (liens hebdo)"
                        elapsed >= 4500L -> "Lent (${elapsed} ms) · fiche OK"
                        carriedLinks > 0 -> "Recherche & fiche OK ($carriedLinks lien(s) hebdo)"
                        else -> "Recherche & fiche OK"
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
                val linksResult = runCatching {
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
                        val reason = linksResult.exceptionOrNull()?.message?.take(48)
                        EsLog.e(
                            "SourceHealth",
                            pkg,
                            "Source « $name » : aucun lien vidéo résolu (${elapsed} ms)",
                            reason ?: sample.url,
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
                            detail = "${if (searchOk) "Recherche OK" else "Catalogue OK"} · liens indisponibles",
                            checkedAtMs = nowMs,
                            lastLinksProbeAtMs = nowMs,
                        )
                    }
                    !searchOk -> {
                        EsLog.e(
                            "SourceHealth",
                            pkg,
                            "Source « $name » : recherche muette mais catalogue & liens OK (${elapsed} ms)",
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
                            detail = "Catalogue OK · ${resolvedLinks.size} lien(s) · recherche vide",
                            checkedAtMs = nowMs,
                            lastLinksProbeAtMs = nowMs,
                        )
                    }
                    elapsed >= 4500L -> {
                        EsLog.e(
                            "SourceHealth",
                            pkg,
                            "Source « $name » lente (${elapsed} ms)",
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
                            detail = "Lent (${elapsed} ms) · ${resolvedLinks.size} lien(s)",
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
                            detail = "Recherche OK · ${resolvedLinks.size} lien(s) résolu(s)",
                            checkedAtMs = nowMs,
                            lastLinksProbeAtMs = nowMs,
                        )
                    }
                }
                } finally {
                    registry.releaseTransientInstance(ext)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            EsLog.e(
                "SourceHealth",
                pkg,
                "Source « $name » en panne (${elapsed} ms)",
                t.message ?: t::class.simpleName.orEmpty(),
                recoverable = false,
            )
            SourceHealthReport(
                pkg = pkg,
                name = name,
                status = SourceHealthStatus.DOWN,
                latencyMs = elapsed,
                catalogItems = 0,
                searchOk = false,
                linksCount = 0,
                detail = t.message?.take(70) ?: "Erreur de réponse",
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
        private const val KEY_LAST_CHECK_AT = "last_check_at_ms"
        private const val DEFAULT_CHECK_INTERVAL_MS = 24L * 3_600_000L
        const val WEEKLY_LINKS_INTERVAL_MS = 7L * 24L * 3_600_000L
        const val DAILY_ROTATION_LIMIT = 5
        private const val PROBE_CONCURRENCY = 2
    }
}
