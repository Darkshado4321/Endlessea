package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.ServerRef
import dev.endlesssea.extensions.api.model.VideoLink

internal data class DeclaredServerChoiceRequest(
    val episode: Episode,
    val options: List<ServerRef>,
    val onReady: () -> Unit,
)

/**
 * §serveur-principal : regroupe les liens d'un episode par serveur et les
 * classe selon la priorite choisie par l'utilisateur.
 *
 * Jusqu'ici la lecture partait sur le premier lien venu : si ce serveur etait
 * lent, il fallait quitter puis revenir pour en essayer un autre. On presente
 * desormais la liste, dans l'ordre de priorite, avant de lancer.
 */
data class ServerOption(
    val server: String,
    val links: List<VideoLink>,
) {
    /** Index du meilleur lien de ce serveur dans la liste complete. */
    val qualities: List<String> get() = links.map { it.quality.name }.distinct()
}

internal fun declaredServerOptions(servers: List<ServerRef>): List<ServerRef> =
    servers.filter { it.id.isNotBlank() || it.name.isNotBlank() }
        .distinctBy { it.id.ifBlank { it.name }.trim().lowercase() }

internal fun preferredServerLinkIndex(links: List<VideoLink>, preferred: ServerRef): Int {
    val wanted = listOf(preferred.id, preferred.name).filter { it.isNotBlank() }
    return links.indexOfFirst { link -> wanted.any { token -> link.server.contains(token, ignoreCase = true) } }
        .takeIf { it >= 0 } ?: 0
}

/**
 * Classe les serveurs : d'abord ceux nommes dans [priority] et dans cet ordre,
 * puis les autres dans leur ordre d'apparition. La comparaison ignore la casse
 * et les espaces, les extensions n'ecrivant pas toujours « Vidmoly » pareil.
 */
fun serverOptions(links: List<VideoLink>, priority: List<String>): List<ServerOption> {
    if (links.isEmpty()) return emptyList()
    val normalise = { raw: String -> raw.trim().lowercase() }
    val grouped = LinkedHashMap<String, MutableList<VideoLink>>()
    for (link in links) {
        val name = link.server.trim().ifBlank { "Lecteur" }
        grouped.getOrPut(name) { mutableListOf() }.add(link)
    }
    val ranks = priority.mapIndexed { index, name -> normalise(name) to index }.toMap()
    return grouped.entries
        .map { ServerOption(it.key, it.value) }
        .sortedBy { option ->
            // Un serveur absent de la priorite passe apres, sans changer
            // l'ordre relatif que l'extension a renvoye.
            ranks.entries.firstOrNull { (key, _) -> normalise(option.server).contains(key) }?.value
                ?: Int.MAX_VALUE
        }
}
