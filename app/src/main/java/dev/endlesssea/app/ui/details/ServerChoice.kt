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
    /** Domaines seulement : aucune URL, requête ou jeton n'est exposé. */
    val origins: List<String> get() = streamOrigins(links)
}

private data class ServerLinkGroup(val displayName: String, val links: MutableList<VideoLink>)

private fun groupedServerLinks(links: List<VideoLink>): List<ServerLinkGroup> {
    val groups = linkedMapOf<String, ServerLinkGroup>()
    links.forEach { link ->
        val display = link.server.trim().ifBlank { "Lecteur" }
        val key = display.lowercase()
        groups.getOrPut(key) { ServerLinkGroup(display, mutableListOf()) }.links += link
    }
    return groups.values.toList()
}

internal fun streamOrigins(links: List<VideoLink>): List<String> = links.mapNotNull { link ->
    runCatching {
        val uri = java.net.URI(link.url)
        uri.host?.takeIf { uri.scheme.equals("http", true) || uri.scheme.equals("https", true) }
    }.getOrNull()?.trim()?.removePrefix("www.")?.takeIf { it.isNotBlank() }
}.distinct()

internal fun declaredServerOptions(servers: List<ServerRef>): List<ServerRef> =
    servers.filter { it.id.isNotBlank() || it.name.isNotBlank() }
        .distinctBy { it.id.ifBlank { it.name }.trim().lowercase() }

internal fun preferredServerLinkIndex(links: List<VideoLink>, preferred: ServerRef): Int {
    val wanted = listOf(preferred.id, preferred.name).filter { it.isNotBlank() }
    return links.indexOfFirst { link -> wanted.any { token -> link.server.contains(token, ignoreCase = true) } }
        .takeIf { it >= 0 } ?: 0
}

/** Libellé non ambigu lorsque plusieurs références partagent le même nom. */
internal fun declaredServerDisplayName(server: ServerRef, all: List<ServerRef>): String {
    val name = server.name.ifBlank { server.id }
    val sameNameCount = all.count { it.name.isNotBlank() && it.name.trim().equals(server.name.trim(), true) }
    return if (sameNameCount > 1 && server.id.isNotBlank() && !server.id.equals(name, true)) {
        "$name · ${server.id}"
    } else name
}

internal data class ServerResolutionProgress(
    val server: String,
    val origins: List<String>,
    val extracted: Int,
    val verifying: Int,
    val verified: Int,
    val rejected: Int,
)

internal enum class ServerResolutionPhase { EXTRACTION, VERIFICATION, READY }

/** Résume les sondes en direct sans exposer les URL dans l'interface. */
internal fun serverResolutionProgress(
    links: List<VideoLink>,
    verification: Map<String, StreamVerification>,
): List<ServerResolutionProgress> {
    return groupedServerLinks(links).map { group ->
        val states = group.links.map { verification[it.url] ?: StreamVerification.EXTRACTED }
        ServerResolutionProgress(
            server = group.displayName,
            origins = streamOrigins(group.links),
            extracted = states.count { it == StreamVerification.EXTRACTED },
            verifying = states.count { it == StreamVerification.VERIFYING },
            verified = states.count { it == StreamVerification.VERIFIED },
            rejected = states.count { it == StreamVerification.REJECTED },
        )
    }
}

internal fun serverResolutionPhase(progress: List<ServerResolutionProgress>): ServerResolutionPhase = when {
    progress.any { it.verified > 0 } -> ServerResolutionPhase.READY
    progress.isNotEmpty() -> ServerResolutionPhase.VERIFICATION
    else -> ServerResolutionPhase.EXTRACTION
}

/**
 * Classe les serveurs : d'abord ceux nommes dans [priority] et dans cet ordre,
 * puis les autres dans leur ordre d'apparition. La comparaison ignore la casse
 * et les espaces, les extensions n'ecrivant pas toujours « Vidmoly » pareil.
 */
fun serverOptions(links: List<VideoLink>, priority: List<String>): List<ServerOption> {
    if (links.isEmpty()) return emptyList()
    val normalise = { raw: String -> raw.trim().lowercase() }
    val ranks = priority.mapIndexed { index, name -> normalise(name) to index }.toMap()
    return groupedServerLinks(links)
        .map { ServerOption(it.displayName, it.links) }
        .sortedBy { option ->
            // Un serveur absent de la priorite passe apres, sans changer
            // l'ordre relatif que l'extension a renvoye.
            ranks.entries.firstOrNull { (key, _) -> normalise(option.server).contains(key) }?.value
                ?: Int.MAX_VALUE
        }
}
