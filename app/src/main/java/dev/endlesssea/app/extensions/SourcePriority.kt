package dev.endlesssea.app.extensions

import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * §es-076/205/223 (tranche 3) — santé et priorité des sources **existantes**,
 * logique pure.
 *
 * Idées reprises (code original) : borne basse de Wilson + latence EMA +
 * circuit-breaker à échecs consécutifs avec cooldown exponentiel
 * (la référence `sourcescore`), cooldown source. **Aucune donnée
 * ne quitte l'appareil**: pas de votes, pas de télémétrie, les compteurs
 * sont locaux et le diagnostic exportable est expurgé.
 *
 * Règles d'ordre en recherche :
 * 1. une source dont le circuit est ouvert (échecs répétés, cooldown en
 *    cours) ou marquée morte par le moniteur est reléguée après toutes les
 *    autres et n'est pas interrogée tant que le cooldown court — mais elle
 *    reste **visible** dans l'écran, avec reprise manuelle possible ;
 * 2. sinon l'ordre manuel de l'utilisateur ([sourceRank]) fait foi ;
 * 3. à rang manuel égal, le score de fiabilité locale départage.
 */
object SourcePriority {

    // §optimisation-vitesse : Regex pré-compilés une fois (format de nom
    // de source, appelé à l'affichage de la santé des sources).
    private val reUrl = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    private val reControlChars = Regex("""[\p{Cc}\p{Cf}]""")

    /** Échecs consécutifs avant ouverture du circuit. */
    const val CIRCUIT_THRESHOLD: Int = 5

    /** Cooldown de base, doublé à chaque échec supplémentaire, plafonné. */
    const val BREAKER_BASE_MS: Long = 2L * 60_000L
    const val BREAKER_MAX_MS: Long = 6L * 60L * 60_000L

    /** Statistiques locales d'une source (recherches + sondes du moniteur). */
    data class Stats(
        val okCount: Int = 0,
        val failCount: Int = 0,
        val consecutiveFailures: Int = 0,
        /** Latence moyenne exponentielle (EMA α=0,25), 0 = inconnue. */
        val latencyEmaMs: Long = 0L,
        val lastOkAtMs: Long = 0L,
        val lastFailAtMs: Long = 0L,
    ) {
        val total: Int get() = okCount + failCount
    }

    /**
     * Enregistre l'issue d'un appel réel (recherche ou sonde). Un succès
     * referme immédiatement le circuit : une source revenue doit être
     * utilisable tout de suite, pas après un cooldown périmé.
     */
    fun record(prev: Stats?, success: Boolean, latencyMs: Long, nowMs: Long): Stats {
        val base = prev ?: Stats()
        // Latence bornée : un timeout de sonde (18 s) ne doit pas écraser
        // durablement l'EMA d'une source habituellement rapide.
        val boundedLatency = latencyMs.coerceIn(0L, 30_000L)
        val latency = when {
            boundedLatency <= 0L -> base.latencyEmaMs
            base.latencyEmaMs == 0L -> boundedLatency
            else -> (base.latencyEmaMs * 0.75 + boundedLatency * 0.25).toLong().coerceAtLeast(1L)
        }
        return base.copy(
            okCount = base.okCount + if (success) 1 else 0,
            failCount = base.failCount + if (success) 0 else 1,
            consecutiveFailures = if (success) 0 else base.consecutiveFailures + 1,
            latencyEmaMs = latency,
            lastOkAtMs = if (success) nowMs else base.lastOkAtMs,
            lastFailAtMs = if (success) base.lastFailAtMs else nowMs,
        )
    }

    /**
     * §chantier-E — issue neutre (dégradée, captcha, limite de débit) :
     * la source répond, donc ni succès ni échec. Avant, « dégradée »
     * comptait comme succès et remettait le compteur d'échecs à zéro,
     * masquant une source qui ne rend plus de liens.
     */
    fun recordNeutral(prev: Stats?, latencyMs: Long, nowMs: Long): Stats {
        val base = prev ?: Stats()
        val boundedLatency = latencyMs.coerceIn(0L, 30_000L)
        val latency = when {
            boundedLatency <= 0L -> base.latencyEmaMs
            base.latencyEmaMs == 0L -> boundedLatency
            else -> (base.latencyEmaMs * 0.75 + boundedLatency * 0.25).toLong().coerceAtLeast(1L)
        }
        return base.copy(latencyEmaMs = latency)
    }

    /** Instant jusqu'auquel le circuit reste ouvert, 0 si fermé. */
    fun circuitOpenUntil(stats: Stats?): Long {
        if (stats == null || stats.consecutiveFailures < CIRCUIT_THRESHOLD) return 0L
        if (stats.lastFailAtMs <= 0L) return 0L
        val overshoot = stats.consecutiveFailures - CIRCUIT_THRESHOLD
        val cooldown = min(
            BREAKER_MAX_MS,
            (BREAKER_BASE_MS * 2.0.pow(overshoot.coerceAtMost(20))).toLong(),
        )
        return stats.lastFailAtMs + cooldown
    }

    fun isCircuitOpen(stats: Stats?, nowMs: Long): Boolean = circuitOpenUntil(stats) > nowMs

    /**
     * Borne basse de Wilson : 1 succès sur 1 ne vaut pas 100 succès sur 101.
     * Sans observation, score neutre 0 (l'ordre manuel départage).
     */
    fun wilsonLowerBound(successes: Int, total: Int, z: Double = 1.96): Double {
        if (total <= 0 || successes < 0) return 0.0
        val p = (successes.toDouble() / total).coerceIn(0.0, 1.0)
        val z2 = z * z
        val denominator = 1.0 + z2 / total
        val centre = p + z2 / (2.0 * total)
        val margin = z * sqrt((p * (1.0 - p) + z2 / (4.0 * total)) / total)
        return ((centre - margin) / denominator).coerceIn(0.0, 1.0)
    }

    /**
     * Score local 0..1 : fiabilité Wilson dominante, latence en appoint
     * (800 ms = parfait, 5,8 s = nul). Aucune observation ⇒ 0,5 neutre pour
     * ne pas punir une source nouvelle jamais essayée.
     */
    fun localScore(stats: Stats?): Double {
        if (stats == null || stats.total == 0) return 0.5
        val reliability = wilsonLowerBound(stats.okCount, stats.total)
        val latency = if (stats.latencyEmaMs <= 0L) {
            0.5
        } else {
            (1.0 - (stats.latencyEmaMs - 800.0) / 5000.0).coerceIn(0.0, 1.0)
        }
        return (0.75 * reliability + 0.25 * latency).coerceIn(0.0, 1.0)
    }

    /** Palier d'ordre : 0 = interrogeable, 1 = reléguée (morte / circuit ouvert). */
    fun tier(stats: Stats?, monitorStatus: SourceHealthStatus?, nowMs: Long): Int =
        if (isCircuitOpen(stats, nowMs) || monitorStatus == SourceHealthStatus.DOWN) 1 else 0

    /**
     * Tri stable des sources pour une recherche : reléguées en dernier,
     * puis rang manuel de l'utilisateur, puis score local décroissant.
     * L'ordre d'arrivée départage les égalités parfaites (tri stable).
     */
    fun <T> orderForSearch(
        sources: List<T>,
        manualOrder: List<String>,
        idOf: (T) -> String,
        nameOf: (T) -> String,
        statsOf: (String) -> Stats?,
        monitorStatusOf: (String) -> SourceHealthStatus?,
        nowMs: Long,
    ): List<T> {
        // Clés précalculées une fois par source : le comparateur rappelait
        // idOf/statsOf/sourceRank (balayage linéaire) à chaque comparaison,
        // soit O(n² log n) avec 197 sources.
        val manualRank = HashMap<String, Int>(manualOrder.size * 2)
        manualOrder.forEachIndexed { index, entry ->
            manualRank.putIfAbsent(entry.lowercase(), index)
        }
        data class Keyed(val source: T, val tier: Int, val rank: Int, val score: Double)
        return sources.map { source ->
            val id = idOf(source)
            val stats = statsOf(id)
            Keyed(
                source = source,
                tier = tier(stats, monitorStatusOf(id), nowMs),
                rank = manualRank[id.lowercase()]
                    ?: manualRank[nameOf(source).lowercase()]
                    ?: if (manualOrder.isEmpty()) 0 else manualOrder.size,
                score = localScore(stats),
            )
        }.sortedWith(
            compareBy<Keyed> { it.tier }
                .thenBy { it.rank }
                .thenByDescending { it.score },
        ).map { it.source }
    }

    /**
     * Diagnostic texte d'une source, **sans secret**: ni URL, ni jeton, ni
     * message d'erreur brut de l'extension (qui peut contenir une adresse
     * signée). Seulement statut, compteurs, latence et échéances.
     */
    fun diagnosticLine(
        name: String,
        status: SourceHealthStatus?,
        stats: Stats?,
        nowMs: Long,
    ): String {
        val statusLabel = when (status) {
            SourceHealthStatus.HEALTHY -> "saine"
            SourceHealthStatus.DEGRADED -> "dégradée"
            SourceHealthStatus.DOWN -> "en panne"
            SourceHealthStatus.CHECKING -> "vérification en cours"
            SourceHealthStatus.UNKNOWN, null -> "inconnue"
        }
        val safeName = name
            .replace(reUrl, "…")
            .replace(reControlChars, " ")
            .trim().take(60)
        val base = "$safeName : $statusLabel"
        if (stats == null || stats.total == 0) return "$base · aucun appel local enregistré"
        val latency = if (stats.latencyEmaMs > 0) " · latence ~${stats.latencyEmaMs} ms" else ""
        val circuit = circuitOpenUntil(stats).takeIf { it > nowMs }
            ?.let { " · en pause encore ${(it - nowMs + 59_999) / 60_000} min (échecs répétés)" }
            .orEmpty()
        return "$base · ${stats.okCount} réussite(s), ${stats.failCount} échec(s)$latency$circuit"
    }

    /** Diagnostic complet exportable (une ligne par source, expurgé). */
    fun diagnosticReport(
        entries: List<Triple<String, SourceHealthStatus?, Stats?>>,
        nowMs: Long,
    ): String = buildString {
        appendLine("Diagnostic des sources EndlessSea (local, contenu expurgé)")
        entries.forEach { (name, status, stats) ->
            appendLine(diagnosticLine(name, status, stats, nowMs))
        }
    }.trimEnd()
}
