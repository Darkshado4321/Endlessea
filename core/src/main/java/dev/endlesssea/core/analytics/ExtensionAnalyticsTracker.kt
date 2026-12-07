package dev.endlesssea.core.analytics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

interface AnalyticsStorage {
    fun load(): PersistedAnalyticsState
    fun save(state: PersistedAnalyticsState)
    fun clear()
}

/**
 * Optional external sink (e.g., Firebase Analytics configured in privacy-safe opt-in mode)
 * that receives only pre-sanitized, PII-free extension events when the user has opted in.
 */
interface ExternalAnalyticsSink {
    fun setConsent(enabled: Boolean)
    fun onInstallEvent(event: ExtensionInstallEvent)
    fun onUsageEvent(event: ExtensionUsageEvent)
    fun onReset()
}

class InMemoryAnalyticsStorage(
    private var state: PersistedAnalyticsState = PersistedAnalyticsState(),
) : AnalyticsStorage {
    override fun load(): PersistedAnalyticsState = state
    override fun save(state: PersistedAnalyticsState) { this.state = state }
    override fun clear() {
        state = PersistedAnalyticsState(optInEnabled = false, events = emptyList(), usageEvents = emptyList())
    }
}

class FileAnalyticsStorage(private val file: File) : AnalyticsStorage {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    override fun load(): PersistedAnalyticsState = runCatching {
        if (!file.exists()) return PersistedAnalyticsState()
        json.decodeFromString<PersistedAnalyticsState>(file.readText())
    }.getOrDefault(PersistedAnalyticsState())

    override fun save(state: PersistedAnalyticsState) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(state))
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    override fun clear() {
        runCatching { file.delete() }
    }
}

/**
 * Privacy-focused, strictly opt-in analytics tracker for extension installs, updates,
 * and runtime usage statistics (search, catalog, stream extraction).
 *
 * - Default state is **opt-out** (`optInEnabled = false`).
 * - When opted out, [recordInstall] and [recordUsage] are complete no-ops and write/emit nothing.
 * - All stored and forwarded telemetry contains zero URLs, queries, media titles, file paths, or user IDs.
 */
class ExtensionAnalyticsTracker(
    private val storage: AnalyticsStorage = InMemoryAnalyticsStorage(),
    private val maxEvents: Int = 200,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val externalSink: ExternalAnalyticsSink? = null,
) {
    private val lock = Any()
    private val exportJson = Json {
        encodeDefaults = true
        prettyPrint = true
    }

    private var state: PersistedAnalyticsState = storage.load()
    private val _summary = MutableStateFlow(buildSummary(state))
    val summary: StateFlow<ExtensionAnalyticsSummary> = _summary

    init {
        runCatching { externalSink?.setConsent(state.optInEnabled) }
    }

    fun isOptInEnabled(): Boolean = synchronized(lock) { state.optInEnabled }

    fun setOptIn(enabled: Boolean, purgeOnDisable: Boolean = false) {
        synchronized(lock) {
            val nextEvents = if (!enabled && purgeOnDisable) emptyList() else state.events
            val nextUsage = if (!enabled && purgeOnDisable) emptyList() else state.usageEvents
            state = state.copy(optInEnabled = enabled, events = nextEvents, usageEvents = nextUsage)
            storage.save(state)
            _summary.value = buildSummary(state)
        }
        runCatching {
            externalSink?.setConsent(enabled)
            if (!enabled && purgeOnDisable) externalSink?.onReset()
        }
    }

    fun recordInstall(
        extensionId: String?,
        source: ExtensionInstallSource,
        success: Boolean,
        rawErrorReason: String? = null,
        throwable: Throwable? = null,
        durationMs: Long = 0L,
    ) {
        val emittedEvent: ExtensionInstallEvent? = synchronized(lock) {
            if (!state.optInEnabled) return
            val category = if (success) {
                ExtensionErrorCategory.NONE
            } else {
                ExtensionErrorClassifier.classify(rawErrorReason, throwable)
            }
            val event = ExtensionInstallEvent(
                timestampMs = clockMs(),
                extensionKey = ExtensionErrorClassifier.sanitizeExtensionKey(extensionId),
                source = source,
                success = success,
                errorCategory = category,
                durationMs = durationMs.coerceAtLeast(0L),
            )
            val updated = (state.events + event).takeLast(maxEvents.coerceAtLeast(10))
            state = state.copy(events = updated)
            storage.save(state)
            _summary.value = buildSummary(state)
            event
        }
        if (emittedEvent != null) {
            runCatching { externalSink?.onInstallEvent(emittedEvent) }
        }
    }

    fun recordUsage(
        extensionId: String?,
        action: ExtensionUsageAction,
        success: Boolean,
        rawErrorReason: String? = null,
        throwable: Throwable? = null,
        durationMs: Long = 0L,
        resultCount: Int = 0,
    ) {
        val emittedEvent: ExtensionUsageEvent? = synchronized(lock) {
            if (!state.optInEnabled) return
            val category = if (success) {
                ExtensionErrorCategory.NONE
            } else {
                ExtensionErrorClassifier.classify(rawErrorReason, throwable)
            }
            val event = ExtensionUsageEvent(
                timestampMs = clockMs(),
                extensionKey = ExtensionErrorClassifier.sanitizeExtensionKey(extensionId),
                action = action,
                success = success,
                errorCategory = category,
                durationMs = durationMs.coerceAtLeast(0L),
                resultCount = resultCount.coerceAtLeast(0),
            )
            val updatedUsage = (state.usageEvents + event).takeLast(maxEvents.coerceAtLeast(10))
            state = state.copy(usageEvents = updatedUsage)
            storage.save(state)
            _summary.value = buildSummary(state)
            event
        }
        if (emittedEvent != null) {
            runCatching { externalSink?.onUsageEvent(emittedEvent) }
        }
    }

    fun purgeData(keepOptInChoice: Boolean = true) {
        synchronized(lock) {
            val optIn = if (keepOptInChoice) state.optInEnabled else false
            state = PersistedAnalyticsState(optInEnabled = optIn, events = emptyList(), usageEvents = emptyList())
            if (optIn) {
                storage.save(state)
            } else {
                storage.clear()
            }
            _summary.value = buildSummary(state)
        }
        runCatching {
            externalSink?.onReset()
            externalSink?.setConsent(keepOptInChoice && isOptInEnabled())
        }
    }

    fun exportAnonymizedJson(): String = synchronized(lock) {
        val snap = _summary.value
        val payload = AnonymizedAnalyticsExport(
            generatedAtMs = clockMs(),
            totalAttempts = snap.totalAttempts,
            successCount = snap.successCount,
            failureCount = snap.failureCount,
            successRatePercent = snap.successRatePercent,
            averageDurationMs = snap.averageDurationMs,
            errorCounts = snap.errorCounts,
            perSource = snap.perSource,
            usageStats = snap.usageStats,
        )
        exportJson.encodeToString(payload)
    }

    private fun buildSummary(current: PersistedAnalyticsState): ExtensionAnalyticsSummary {
        val events = current.events
        val usageStats = buildUsageStats(current.usageEvents)
        if (events.isEmpty()) {
            return ExtensionAnalyticsSummary(
                optInEnabled = current.optInEnabled,
                usageStats = usageStats,
            )
        }
        val total = events.size
        val successes = events.count { it.success }
        val failures = total - successes
        val rate = (successes * 100f) / total.toFloat()
        val avgDuration = events.map { it.durationMs }.average().toLong()

        val errorCounts = events
            .filter { !it.success }
            .groupingBy { it.errorCategory }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .associate { it.key to it.value }

        val perSource = events.groupBy { it.source }.mapValues { (_, list) ->
            val ok = list.count { it.success }
            val fail = list.size - ok
            SourceReliabilityStats(
                attempts = list.size,
                successes = ok,
                failures = fail,
                successRatePercent = (ok * 100f) / list.size.toFloat(),
            )
        }

        val topFailing = events.groupBy { it.extensionKey }
            .map { (extKey, list) ->
                val ok = list.count { it.success }
                val fail = list.size - ok
                val lastErr = list.lastOrNull { !it.success }?.errorCategory ?: ExtensionErrorCategory.NONE
                ExtensionReliabilityItem(
                    extensionKey = extKey,
                    attempts = list.size,
                    successes = ok,
                    failures = fail,
                    successRatePercent = (ok * 100f) / list.size.toFloat(),
                    lastErrorCategory = lastErr,
                )
            }
            .filter { it.failures > 0 }
            .sortedWith(compareByDescending<ExtensionReliabilityItem> { it.failures }.thenBy { it.successRatePercent })
            .take(8)

        return ExtensionAnalyticsSummary(
            optInEnabled = current.optInEnabled,
            totalAttempts = total,
            successCount = successes,
            failureCount = failures,
            successRatePercent = rate,
            averageDurationMs = avgDuration,
            errorCounts = errorCounts,
            perSource = perSource,
            topFailingExtensions = topFailing,
            recentEvents = events.takeLast(25).reversed(),
            usageStats = usageStats,
        )
    }

    private fun buildUsageStats(usageEvents: List<ExtensionUsageEvent>): ExtensionUsageStats {
        if (usageEvents.isEmpty()) return ExtensionUsageStats()
        val avgDuration = usageEvents.map { it.durationMs }.average().toLong()
        val topUsed = usageEvents.groupBy { it.extensionKey }
            .map { (extKey, list) ->
                val ok = list.count { it.success }
                val fail = list.size - ok
                ExtensionUsageBreakdown(
                    extensionKey = extKey,
                    calls = list.size,
                    successes = ok,
                    failures = fail,
                    averageDurationMs = list.map { it.durationMs }.average().toLong(),
                    successRatePercent = (ok * 100f) / list.size.toFloat(),
                )
            }
            .sortedWith(compareByDescending<ExtensionUsageBreakdown> { it.calls }.thenByDescending { it.successes })
            .take(8)
        return ExtensionUsageStats(
            totalUsageCalls = usageEvents.size,
            searchCalls = usageEvents.count { it.action == ExtensionUsageAction.SEARCH },
            catalogCalls = usageEvents.count { it.action == ExtensionUsageAction.CATALOG },
            extractionCalls = usageEvents.count { it.action == ExtensionUsageAction.EXTRACTION },
            averageUsageDurationMs = avgDuration,
            topUsedExtensions = topUsed,
            recentUsageEvents = usageEvents.takeLast(25).reversed(),
        )
    }
}
