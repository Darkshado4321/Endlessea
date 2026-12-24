package dev.endlesssea.app.transposable

/**
 * §chantier-G — fiabilité des sources : score avec oubli progressif et
 * disjoncteur (logique pure, non branchée).
 *
 * Idées transposées : sources saines d'abord et sources mortes marquées
 * (catalogue 01, références), écran d'erreurs et migration des
 * titres d'une source en panne, délais pour ménager les sources
 *, diagnostic exportable. Complète `SourceHealthMonitor`
 * existant : ici le score est une fonction pure des événements, testable,
 * avec décroissance temporelle (une panne d'il y a un mois ne condamne
 * pas une source réparée) et disjoncteur qui évite de marteler une source
 * en panne tout en la retestant prudemment.
 *
 * Hook parent : alimenter depuis les résultats du moteur d'extensions
 * natif ; utiliser [SourceReliability.rank] pour ordonner recherche et
 * candidats de migration, [SourceReliability.state] pour décider de
 * sauter une source pendant [SmartLibraryUpdate.plan]
 * (`unavailableSources`).
 */

enum class SourceOutcomeKind { SUCCESS, NETWORK_ERROR, RATE_LIMITED, BLOCKED, PARSE_ERROR, NOT_FOUND }

data class SourceEvent(
    val sourceId: String,
    val kind: SourceOutcomeKind,
    val atMs: Long,
    val latencyMs: Long? = null,
)

enum class SourceHealth { HEALTHY, DEGRADED, FAILING, DEAD, UNKNOWN }

enum class CircuitState { CLOSED, OPEN, HALF_OPEN }

data class SourceScore(
    val sourceId: String,
    /** 0..1, pondéré par la récence. 0.5 = neutre sans données. */
    val reliability: Double,
    val health: SourceHealth,
    val circuit: CircuitState,
    val sampleCount: Int,
    val successStreak: Int,
    val failureStreak: Int,
    val medianLatencyMs: Long?,
    val lastEventAtMs: Long?,
    /** Instant à partir duquel retester une source en disjonction. */
    val retryAfterMs: Long?,
)

object SourceReliability {

    /** Demi-vie de l'oubli : un événement vieux de 14 j pèse moitié moins. */
    const val HALF_LIFE_MS = 14L * 86_400_000L
    /** Échecs consécutifs avant ouverture du disjoncteur. */
    const val CIRCUIT_FAILURE_THRESHOLD = 5
    const val CIRCUIT_OPEN_MS = 30L * 60_000L
    const val CIRCUIT_MAX_OPEN_MS = 6L * 3_600_000L

    fun score(sourceId: String, events: List<SourceEvent>, nowMs: Long): SourceScore {
        val mine = events.filter { it.sourceId == sourceId }.sortedBy { it.atMs }
        if (mine.isEmpty()) {
            return SourceScore(sourceId, 0.5, SourceHealth.UNKNOWN, CircuitState.CLOSED, 0, 0, 0, null, null, null)
        }
        var weightedSuccess = 0.0
        var weightedTotal = 0.0
        for (event in mine) {
            val age = (nowMs - event.atMs).coerceAtLeast(0L)
            val weight = Math.pow(0.5, age.toDouble() / HALF_LIFE_MS.toDouble())
            weightedTotal += weight
            weightedSuccess += weight * successValue(event.kind)
        }
        // Prior neutre faible : peu de données = score proche de 0.5.
        val reliability = (weightedSuccess + 0.5) / (weightedTotal + 1.0)

        var successStreak = 0
        var failureStreak = 0
        for (event in mine.asReversed()) {
            if (event.kind == SourceOutcomeKind.SUCCESS) {
                if (failureStreak > 0) break
                successStreak++
            } else {
                if (successStreak > 0) break
                failureStreak++
            }
        }

        val latencies = mine.mapNotNull { it.latencyMs }.sorted()
        val medianLatency = if (latencies.isEmpty()) null else latencies[latencies.size / 2]
        val last = mine.last()

        val (circuit, retryAfter) = circuitFor(failureStreak, last.atMs, nowMs)
        val health = when {
            mine.size >= 8 && reliability < 0.15 -> SourceHealth.DEAD
            circuit == CircuitState.OPEN || reliability < 0.35 -> SourceHealth.FAILING
            reliability < 0.7 -> SourceHealth.DEGRADED
            else -> SourceHealth.HEALTHY
        }
        return SourceScore(
            sourceId = sourceId,
            reliability = reliability,
            health = health,
            circuit = circuit,
            sampleCount = mine.size,
            successStreak = successStreak,
            failureStreak = failureStreak,
            medianLatencyMs = medianLatency,
            lastEventAtMs = last.atMs,
            retryAfterMs = retryAfter,
        )
    }

    /** Un 404 titre n'accuse pas la source autant qu'un blocage global. */
    private fun successValue(kind: SourceOutcomeKind): Double = when (kind) {
        SourceOutcomeKind.SUCCESS -> 1.0
        SourceOutcomeKind.NOT_FOUND -> 0.4
        SourceOutcomeKind.PARSE_ERROR -> 0.15
        SourceOutcomeKind.NETWORK_ERROR -> 0.1
        SourceOutcomeKind.RATE_LIMITED -> 0.2
        SourceOutcomeKind.BLOCKED -> 0.0
    }

    /**
     * Disjoncteur : après [CIRCUIT_FAILURE_THRESHOLD] échecs consécutifs,
     * pause exponentielle bornée ; passé le délai, un essai prudent
     * (HALF_OPEN) est autorisé.
     */
    fun circuitFor(failureStreak: Int, lastFailureAtMs: Long, nowMs: Long): Pair<CircuitState, Long?> {
        if (failureStreak < CIRCUIT_FAILURE_THRESHOLD) return CircuitState.CLOSED to null
        val exponent = (failureStreak - CIRCUIT_FAILURE_THRESHOLD).coerceAtMost(6)
        val openMs = minOf(CIRCUIT_OPEN_MS shl exponent, CIRCUIT_MAX_OPEN_MS)
        val retryAfter = lastFailureAtMs + openMs
        return if (nowMs >= retryAfter) CircuitState.HALF_OPEN to retryAfter
        else CircuitState.OPEN to retryAfter
    }

    /** Sources à sauter maintenant (disjoncteur ouvert ou mortes). */
    fun unavailableSources(scores: List<SourceScore>): Set<String> =
        scores.filter { it.circuit == CircuitState.OPEN || it.health == SourceHealth.DEAD }
            .map { it.sourceId }.toSet()

    /**
     * Classe des identifiants de sources : fiabilité d'abord, latence en
     * départage, ordre d'origine en dernier recours (stable).
     */
    fun rank(sourceIds: List<String>, scores: Map<String, SourceScore>): List<String> =
        sourceIds.withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<String>> { scores[it.value]?.reliability ?: 0.5 }
                    .thenBy { scores[it.value]?.medianLatencyMs ?: Long.MAX_VALUE }
                    .thenBy { it.index },
            )
            .map { it.value }

    /** Délai conseillé avant la prochaine requête à cette source. */
    fun suggestedDelayMs(score: SourceScore, baseDelayMs: Long = 1_500L): Long = when (score.health) {
        SourceHealth.HEALTHY, SourceHealth.UNKNOWN -> baseDelayMs
        SourceHealth.DEGRADED -> baseDelayMs * 2
        SourceHealth.FAILING -> baseDelayMs * 5
        SourceHealth.DEAD -> baseDelayMs * 10
    }

    /** Diagnostic texte exportable, sans URL ni donnée personnelle. */
    fun diagnostic(scores: List<SourceScore>): String = buildString {
        appendLine("Fiabilité des sources EndlessSea")
        scores.sortedBy { it.reliability }.forEach { s ->
            appendLine(
                "- ${s.sourceId} : ${(s.reliability * 100).toInt()}% (${s.health}), " +
                    "${s.sampleCount} mesures, échecs consécutifs ${s.failureStreak}" +
                    (s.medianLatencyMs?.let { ", latence médiane ${it} ms" } ?: ""),
            )
        }
    }.trimEnd()
}
