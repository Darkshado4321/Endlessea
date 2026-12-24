package dev.endlesssea.downloader

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * §telechargements — limite de connexions **par hôte**, ajustée en marche.
 *
 * Transposition du `HostConcurrencyController` d'la référence. Algorithme **AIMD**
 * (augmentation additive, diminution multiplicative), le même principe que le
 * contrôle de congestion TCP :
 *
 *  - un échec (429, coupure, erreur passagère) **divise la limite par deux** —
 *    on recule vite, car insister aggrave le blocage ;
 *  - une série de [increaseStreakThreshold] succès **ajoute une unité** — on
 *    revient lentement, pour ne pas provoquer un nouveau blocage.
 *
 * Point important repris d'la référence : **aucun nom de domaine n'est codé en
 * dur**. Le contrôleur découvre seul ce que chaque hôte supporte, ce qui le
 * rend valable pour nos 110 hôtes actuels comme pour ceux de demain.
 *
 * C'est ce qui permet de tenir la demande « 64 téléchargements simultanés »
 * sans se faire bannir : le plafond global reste élevé, mais aucun hôte
 * particulier n'est submergé.
 *
 * Cette classe est sûre vis-à-vis des accès concurrents : le moteur de
 * téléchargement l'interroge depuis plusieurs coroutines à la fois.
 */
class HostConcurrencyController(
    private val increaseStreakThreshold: Int = DEFAULT_INCREASE_STREAK,
) {

    private data class HostState(var limit: Int, var successStreak: Int = 0)

    private val states = ConcurrentHashMap<String, HostState>()

    /** Limite actuellement applicable à [host], jamais supérieure à [baseCap]. */
    fun effectiveLimit(host: String?, baseCap: Int): Int {
        val cap = baseCap.coerceAtLeast(1)
        val normalized = normalizeHost(host) ?: return cap
        val state = states[normalized] ?: return cap
        return synchronized(state) { state.limit.coerceIn(1, cap) }
    }

    /** Signale un échec sur [host]: la limite est divisée par deux. */
    fun recordFailure(host: String?, baseCap: Int): Int {
        val cap = baseCap.coerceAtLeast(1)
        val normalized = normalizeHost(host) ?: return (cap / 2).coerceAtLeast(1)
        val state = states.computeIfAbsent(normalized) { HostState(limit = cap) }
        return synchronized(state) {
            val next = (state.limit.coerceIn(1, cap) / 2).coerceAtLeast(1)
            state.limit = next
            state.successStreak = 0
            next
        }
    }

    /** Signale un succès sur [host]: la limite remonte d'un cran, lentement. */
    fun recordSuccess(host: String?, baseCap: Int): Int {
        val cap = baseCap.coerceAtLeast(1)
        val normalized = normalizeHost(host) ?: return cap
        val state = states.computeIfAbsent(normalized) { HostState(limit = cap) }
        return synchronized(state) {
            val current = state.limit.coerceIn(1, cap)
            if (current >= cap) {
                state.limit = cap
                state.successStreak = 0
                return@synchronized cap
            }
            state.successStreak++
            if (state.successStreak >= increaseStreakThreshold) {
                state.limit = (current + 1).coerceAtMost(cap)
                state.successStreak = 0
            }
            state.limit
        }
    }

    /** Oublie ce qui a été appris. Utile après un changement de réseau. */
    fun reset() = states.clear()

    private fun normalizeHost(host: String?): String? =
        host?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }

    companion object {
        private const val DEFAULT_INCREASE_STREAK = 12
    }
}
