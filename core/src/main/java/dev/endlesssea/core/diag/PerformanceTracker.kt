package dev.endlesssea.core.diag

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.system.measureTimeMillis

/**
 * Utilitaire de mesure et journalisation des temps de chargement dans `:core`.
 * Enregistre chaque mesure dans [EsLog] (catégorie `"Performance"`) et maintient
 * des agrégats par opération (moyenne, pic, nb d'alertes lentes) pour le diagnostic.
 */
object PerformanceTracker {

    const val DEFAULT_SLOW_THRESHOLD_MS = 3_000L

    data class MetricSummary(
        val name: String,
        val count: Long,
        val lastMs: Long,
        val avgMs: Long,
        val maxMs: Long,
        val slowCount: Long,
        val lastUpdatedMs: Long,
    )

    private data class MutableStat(
        var count: Long = 0L,
        var totalMs: Long = 0L,
        var lastMs: Long = 0L,
        var maxMs: Long = 0L,
        var slowCount: Long = 0L,
        var lastUpdatedMs: Long = 0L,
    )

    private val lock = Any()
    private val stats = linkedMapOf<String, MutableStat>()
    private val _metrics = MutableStateFlow<Map<String, MetricSummary>>(emptyMap())
    val metrics: StateFlow<Map<String, MetricSummary>> = _metrics.asStateFlow()

    fun record(
        operation: String,
        component: String,
        elapsedMs: Long,
        slowThresholdMs: Long = DEFAULT_SLOW_THRESHOLD_MS,
        detail: String = "",
    ): Long {
        val safeMs = elapsedMs.coerceAtLeast(1L)
        val isSlow = safeMs >= slowThresholdMs
        val now = System.currentTimeMillis()
        val snapshot = synchronized(lock) {
            val st = stats.getOrPut(operation) { MutableStat() }
            st.count += 1L
            st.totalMs += safeMs
            st.lastMs = safeMs
            if (safeMs > st.maxMs) st.maxMs = safeMs
            if (isSlow) st.slowCount += 1L
            st.lastUpdatedMs = now
            stats.mapValues { (key, value) ->
                MetricSummary(
                    name = key,
                    count = value.count,
                    lastMs = value.lastMs,
                    avgMs = (value.totalMs / value.count.coerceAtLeast(1L)),
                    maxMs = value.maxMs,
                    slowCount = value.slowCount,
                    lastUpdatedMs = value.lastUpdatedMs,
                )
            }
        }
        _metrics.value = snapshot

        val prefix = if (isSlow) "Lenteur détectée ($operation)" else operation
        val suffix = if (detail.isBlank()) "" else " · $detail"
        EsLog.e(
            category = "Performance",
            component = component.ifBlank { "app" },
            message = "$prefix en ${safeMs} ms",
            details = if (isSlow) "seuil=${slowThresholdMs} ms$suffix" else detail,
            recoverable = !isSlow,
        )
        return safeMs
    }

    suspend inline fun <T> measure(
        operation: String,
        component: String,
        slowThresholdMs: Long = DEFAULT_SLOW_THRESHOLD_MS,
        detail: String = "",
        crossinline block: suspend () -> T,
    ): T {
        var out: T
        val elapsed = measureTimeMillis {
            out = block()
        }
        record(
            operation = operation,
            component = component,
            elapsedMs = elapsed,
            slowThresholdMs = slowThresholdMs,
            detail = detail,
        )
        return out
    }

    fun reset() {
        synchronized(lock) { stats.clear() }
        _metrics.value = emptyMap()
    }
}
