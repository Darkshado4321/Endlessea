package dev.endlesssea.app.ui.explore

import dev.endlesssea.extensions.api.model.MainPageRequest
import dev.endlesssea.extensions.api.model.PagedResult
import dev.endlesssea.extensions.api.model.SearchItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * §double-chargement : memoire courte partagee des pages de catalogue.
 *
 * L'accueil et l'explorateur demandaient chacun de leur cote les memes
 * rubriques aux memes extensions : on voyait dans les journaux deux GET
 * identiques a une seconde d'intervalle. C'est du reseau et de la batterie
 * depenses pour rien, et deux fois plus de risque de se faire limiter par le
 * site.
 *
 * Les appels sont ici dedupliques de deux facons :
 *  - une requete deja *en cours* est partagee, pas relancee ;
 *  - un resultat recent (moins de [TTL_MS]) est resservi tel quel.
 *
 * La duree est volontairement courte : un bouton « rafraichir » doit redonner
 * du frais, et le catalogue d'un site bouge dans la journee. La clé inclut
 * aussi l'empreinte des réglages de l'extension : changer de domaine, langue
 * ou filtre invalide immédiatement le résultat de l'ancienne configuration.
 */
object CatalogPageCache {
    private const val TTL_MS = 90_000L

    private data class Entry(val at: Long, val job: Deferred<PagedResult<SearchItem>?>)

    private val mutex = Mutex()
    private val entries = HashMap<String, Entry>()

    /**
     * Portee propre au cache. Indispensable : si la requete appartenait au
     * premier appelant, le delai de 10 s de l'accueil annulerait l'appel que
     * l'explorateur est en train d'attendre.
     */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Rend la page demandee, en reutilisant un appel en cours ou un resultat
     * recent. [fetch] n'est invoque que lorsqu'il faut vraiment aller chercher.
     */
    suspend fun get(
        extensionId: String,
        request: MainPageRequest,
        configurationFingerprint: String = "default",
        fetch: suspend () -> PagedResult<SearchItem>?,
    ): PagedResult<SearchItem>? {
        val key = "$extensionId|${request.category}|${request.page}|$configurationFingerprint"
        val now = System.currentTimeMillis()
        val job = mutex.withLock {
            // §audit-13b : borne mémoire (entrées expirées purgées).
            entries.entries.removeAll { (_, e) -> !e.job.isActive && now - e.at >= TTL_MS }
            val existing = entries[key]
            // Un appel encore actif est partage meme s'il est vieux : le
            // relancer ne ferait que doubler la charge.
            if (existing != null && (existing.job.isActive || now - existing.at < TTL_MS)) {
                existing.job
            } else {
                val started = scope.async { runCatching { fetch() }.getOrNull() }
                entries[key] = Entry(now, started)
                started
            }
        }
        val result = runCatching { job.await() }.getOrNull()
        if (result == null) {
            // §audit-13b : un échec n'est pas mis en cache 90 s ; le
            // prochain appel réessaie vraiment.
            mutex.withLock {
                if (entries[key]?.job === job) entries.remove(key)
            }
        }
        return result
    }

    /** Vide la memoire : utilise par le bouton « rafraichir ». */
    suspend fun invalidate() {
        mutex.withLock { entries.clear() }
    }
}
