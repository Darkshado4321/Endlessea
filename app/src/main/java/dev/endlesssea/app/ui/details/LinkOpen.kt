package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink

/** Où un lien renvoyé par une extension peut s'ouvrir. */
enum class OpenKind { PLAYER, PAGE, TORRENT, EXTERNAL }

fun openKind(url: String, type: StreamType): OpenKind {
    val clean = url.trim()
    if (type == StreamType.TORRENT ||
        clean.startsWith("magnet:", ignoreCase = true) ||
        clean.substringBefore('?').endsWith(".torrent", ignoreCase = true)
    ) {
        return OpenKind.TORRENT
    }
    if (type == StreamType.EMBED || TrailerUrls.embed(clean) != null) return OpenKind.PAGE
    val path = clean.substringBefore('?').lowercase()
    if (path.endsWith(".html") || path.endsWith(".htm") || path.endsWith(".php")) return OpenKind.PAGE
    if (clean.startsWith("http://") || clean.startsWith("https://") ||
        clean.startsWith("file:") || clean.startsWith("content:")
    ) {
        return OpenKind.PLAYER
    }
    return OpenKind.EXTERNAL
}

/**
 * Un appui sur Lire ouvre d'abord un flux lisible dans l'application.
 * Sinon une page, sinon un torrent, sinon le premier lien.
 */
fun preferredOpenIndex(links: List<VideoLink>, preference: String): Int {
    if (links.isEmpty()) return 0
    val players = links.mapIndexedNotNull { index, link ->
        if (openKind(link.url, link.streamType) == OpenKind.PLAYER) index to link else null
    }
    if (players.isNotEmpty()) {
        val best = preferredPlaybackLink(players.map { it.second }, preference)
        return players.firstOrNull { it.second == best }?.first ?: players.first().first
    }
    val page = links.indexOfFirst { openKind(it.url, it.streamType) == OpenKind.PAGE }
    if (page >= 0) return page
    val torrent = links.indexOfFirst { openKind(it.url, it.streamType) == OpenKind.TORRENT }
    if (torrent >= 0) return torrent
    return 0
}

fun viewExternal(context: android.content.Context, url: String): Boolean = runCatching {
    context.startActivity(
        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    true
}.getOrDefault(false)
