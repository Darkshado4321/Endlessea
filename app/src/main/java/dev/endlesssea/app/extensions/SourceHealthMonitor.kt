package dev.endlesssea.app.extensions

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.data.db.ExtensionDao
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

enum class SourceHealthStatus {
    UNKNOWN,
    CHECKING,
    HEALTHY,
    DEGRADED,
    DOWN,
}

data class SourceHealthReport(
    val pkg: String,
    val name: String,
    val status: SourceHealthStatus,
    val latencyMs: Long = 0L,
    val catalogItems: Int = 0,
    val searchOk: Boolean = false,
    val linksCount: Int = 0,
    val detail: String = "",
    val checkedAtMs: Long = System.currentTimeMillis(),
)

@Singleton
class SourceHealthMonitor @Inject constructor(
    private val extensionDao: ExtensionDao,
    private val registry: ExtensionRegistry,
    @ApplicationContext private val context: Context,
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _reports = MutableStateFlow(loadPersistedReports())
    val reports: StateFlow<Map<String, SourceHealthReport>> = _reports

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking

    suspend fun checkIfDue(intervalMs: Long = DEFAULT_CHECK_INTERVAL_MS) {
        val lastAt = prefs.getLong(KEY_LAST_CHECK_AT, 0L)
        if (System.currentTimeMillis() - lastAt < intervalMs) return
        if (!dev.endlesssea.app.net.MobileData.allowed(context)) return
        checkAllEnabled()
    }

    suspend fun checkAllEnabled() = withContext(Dispatchers.IO) {
        if (_checking.value) return@withContext
        _checking.value = true
        try {
            val enabled = extensionDao.enabled()
            if (enabled.isEmpty()) return@withContext
            val current = _reports.value.toMutableMap()
            enabled.forEach { ext ->
                current[ext.pkg] = SourceHealthReport(
                    pkg = ext.pkg,
                    name = ext.name,
                    status = SourceHealthStatus.CHECKING,
                    detail = "Vérification recherche & liens…",
                )
            }
            _reports.value = current.toMap()

            val gate = Semaphore(4)
            coroutineScope {
                enabled.map { ext ->
                    async {
                        gate.withPermit {
                            val report = probeSource(ext.pkg, ext.name)
                            _reports.value = _reports.value + (ext.pkg to report)
                        }
                    }
                }.awaitAll()
            }
            prefs.edit().putLong(KEY_LAST_CHECK_AT, System.currentTimeMillis()).apply()
            persistReports(_reports.value)
        } finally {
            _checking.value = false
        }
    }

    suspend fun checkSingle(pkg: String): SourceHealthReport = withContext(Dispatchers.IO) {
        val row = extensionDao.byId(pkg)
        val name = row?.name ?: pkg
        _reports.value = _reports.value + (
            pkg to SourceHealthReport(
                pkg = pkg,
                name = name,
                status = SourceHealthStatus.CHECKING,
                detail = "Vérification recherche & liens…",
            )
        )
        val report = probeSource(pkg, name)
        _reports.value = _reports.value + (pkg to report)
        persistReports(_reports.value)
        report
    }

    private suspend fun probeSource(pkg: String, name: String): SourceHealthReport {
        val startedAt = System.currentTimeMillis()
        return try {
            withTimeout(18_000L) {
                val ext = registry.instance(pkg)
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
                    val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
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
                        )
                    }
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
            )
        }
        out
    }.getOrDefault(emptyMap())

    companion object {
        private const val PREFS_NAME = "es_source_health"
        private const val KEY_REPORTS_JSON = "reports_json"
        private const val KEY_LAST_CHECK_AT = "last_check_at_ms"
        private const val DEFAULT_CHECK_INTERVAL_MS = 24L * 3_600_000L
    }
}
