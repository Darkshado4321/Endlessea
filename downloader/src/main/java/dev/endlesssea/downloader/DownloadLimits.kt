package dev.endlesssea.downloader

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * §es-111/120 (tranche 4) — bornes effectives du moteur.
 *
 * Deux trous comblés :
 *
 * 1. **Connexions par hôte.** Le contrôleur AIMD ne bornait que le
 *    nombre de *tâches* par hôte ; chaque tâche ouvrait ensuite ses
 *    segments sans compteur (3 tâches × 64 segments = 192 connexions
 *    sur un même CDN, dispatcher OkHttp à 64/hôte). [HostConnectionGate]
 *    compte désormais chaque connexion de segment (direct, HLS, DASH)
 *    et bloque au-delà du plafond AIMD courant : un 429 divise le
 *    plafond, les segments en surnombre attendent au lieu d'insister.
 *
 * 2. **Débit global.** Le plafond réglé par l'utilisateur était
 *    instancié *par tâche* (2 tâches à 500 Ko/s = 1 Mo/s réels) et
 *    ignoré par HLS/DASH. [GlobalDownloadThrottle] est un seau à
 *    jetons unique, partagé par tous les moteurs, dont le taux est
 *    relu à chaque consommation (changer le réglage agit en marche).
 */

/** Plafond dur de connexions simultanées sur un même hôte, segments compris. */
const val MAX_PER_HOST_CONNECTIONS = 16

/**
 * Compteur de connexions en vol par hôte. Le plafond n'est pas figé
 * ici : [withPermit] le relit à chaque tentative via le fournisseur,
 * ce qui laisse l'AIMD ([HostConcurrencyController]) resserrer ou
 * relâcher la borne en marche sans redémarrer les tâches.
 */
class HostConnectionGate {

    private val inFlight = ConcurrentHashMap<String, Int>()

    private fun normalize(host: String?): String =
        host?.trim()?.lowercase(Locale.ROOT)?.removePrefix("www.").orEmpty()

    /** Tente de prendre un permis ; false si l'hôte est au plafond. */
    fun tryAcquire(host: String?, cap: Int): Boolean {
        val key = normalize(host)
        if (key.isEmpty()) return true
        val limit = cap.coerceAtLeast(1)
        synchronized(inFlight) {
            val used = inFlight[key] ?: 0
            if (used >= limit) return false
            inFlight[key] = used + 1
            return true
        }
    }

    fun release(host: String?) {
        val key = normalize(host)
        if (key.isEmpty()) return
        synchronized(inFlight) {
            val used = (inFlight[key] ?: 0) - 1
            if (used <= 0) inFlight.remove(key) else inFlight[key] = used
        }
    }

    fun inFlight(host: String?): Int = inFlight[normalize(host)] ?: 0


    /**
     * Exécute [block] sous permis de l'hôte de [url]; attend (sans
     * brûler de CPU, annulable) tant que le plafond AIMD est atteint.
     * Le permis est rendu même si [block] lève — y compris pendant les
     * backoffs de retry, qui se font donc hors permis.
     */
    suspend fun <T> withPermit(url: String?, capProvider: () -> Int, block: suspend () -> T): T {
        val host = DownloadManager.hostOf(url)
        if (host.isEmpty()) return block()
        while (!tryAcquire(host, capProvider())) {
            currentCoroutineContext().ensureActive()
            delay(POLL_MS)
        }
        try {
            return block()
        } finally {
            release(host)
        }
    }

    companion object {
        const val POLL_MS = 50L
    }
}

/**
 * Seau à jetons global : le débit agrégé de **toutes** les tâches et
 * de tous les moteurs ne dépasse pas le taux fourni (0 = illimité).
 *
 * Modèle : une échéance virtuelle. Chaque consommation réserve
 * `bytes / rate` secondes sur l'échéance ; l'appelant dort jusqu'à
 * son échéance moins une rafale initiale d'une seconde de taux, ce
 * qui borne le débit moyen sans sérialiser les petits segments.
 * Le calcul d'attente est pur ([reserveWaitMs]) et testable avec une
 * horloge injectée.
 */
class GlobalDownloadThrottle(
    private val rateBytesPerSec: () -> Long,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val lock = Any()
    private var virtualDeadlineMs: Long = 0L

    /**
     * Réserve [bytes] et renvoie l'attente en ms avant de pouvoir les
     * considérer comme écoulés. 0 si illimité ou dans la rafale.
     */
    fun reserveWaitMs(bytes: Long): Long {
        val rate = rateBytesPerSec()
        if (rate <= 0L || bytes <= 0L) return 0L
        synchronized(lock) {
            val now = clockMs()
            val start = maxOf(now, virtualDeadlineMs)
            // Division avant multiplication : bytes * 1000 déborderait
            // sur un très gros segment compté d'un bloc.
            val costMs = (bytes / rate) * 1_000L +
                ((bytes % rate) * 1_000L + rate - 1L) / rate
            virtualDeadlineMs = start + costMs
            // Rafale d'une seconde : on ne dort que pour l'excédent.
            return (virtualDeadlineMs - BURST_MS - now).coerceAtLeast(0L)
        }
    }

    /** Consomme [bytes] en dormant le temps nécessaire (annulable). */
    suspend fun consume(bytes: Long) {
        val initialRate = rateBytesPerSec()
        var wait = reserveWaitMs(bytes)
        while (wait > 0L) {
            currentCoroutineContext().ensureActive()
            val slept = wait.coerceAtMost(MAX_SLEEP_MS)
            delay(slept)
            wait -= slept
            // Le taux a pu changer pendant le sommeil : plafond levé =
            // on ne dort pas pour rien ; plafond relevé = l'attente
            // restante se réduit dans la même proportion.
            val nowRate = rateBytesPerSec()
            if (nowRate <= 0L) return
            if (initialRate > 0L && nowRate > initialRate && wait > 0L) {
                wait = wait * initialRate / nowRate
            }
        }
    }

    companion object {
        /** Rafale initiale tolérée : une seconde au taux plafond. */
        const val BURST_MS = 1_000L
        const val MAX_SLEEP_MS = 1_000L
    }
}
