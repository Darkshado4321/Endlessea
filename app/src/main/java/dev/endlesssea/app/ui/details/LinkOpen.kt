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

/**
 * §tranche14-O — ouverture externe unifiée.
 * Avant : quatre copies (viewExternal, openExternal, downloadPoster,
 * sharePoster) avec des comportements divergents (drapeau NEW_TASK
 * présent ou non, échec muet ou toast). Une seule implémentation ici ;
 * les anciens noms délèguent pour compatibilité d'appel.
 */
fun openExternalUrl(context: android.content.Context, url: String): Boolean {
    val clean = url.trim()
    if (clean.isBlank()) return false
    return runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(clean))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    }.getOrDefault(false)
}

fun viewExternal(context: android.content.Context, url: String): Boolean =
    openExternalUrl(context, url)

fun sharePosterText(context: android.content.Context, title: String, url: String): Boolean =
    runCatching {
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, "$title\n$url")
        }
        context.startActivity(
            android.content.Intent.createChooser(intent, "Partager l'affiche")
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    }.getOrDefault(false)

fun downloadPosterImage(context: android.content.Context, title: String, url: String): Boolean =
    runCatching {
        val dm = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE)
            as android.app.DownloadManager
        val clean = title.replace(Regex("[^\\p{L}0-9._-]+"), "_").take(60)
            .ifBlank { "affiche" }
        val request = android.app.DownloadManager.Request(android.net.Uri.parse(url))
            .setTitle("Affiche — $title")
            .setNotificationVisibility(
                android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
            )
            .setDestinationInExternalFilesDir(
                context,
                android.os.Environment.DIRECTORY_PICTURES,
                "EndlessSea/$clean.jpg",
            )
        dm.enqueue(request)
        android.widget.Toast.makeText(
            context,
            "Affiche enregistrée dans Android ▸ Images/EndlessSea",
            android.widget.Toast.LENGTH_LONG,
        ).show()
        true
    }.getOrElse {
        android.widget.Toast.makeText(
            context,
            "Téléchargement de l'affiche impossible",
            android.widget.Toast.LENGTH_LONG,
        ).show()
        false
    }

/** Partage texte robuste depuis une Activity ou un contexte applicatif. */
fun sharePlainText(context: android.content.Context, title: String, text: String): Boolean {
    if (text.isBlank()) return false
    return runCatching {
        val send = androidx.core.app.ShareCompat.IntentBuilder(context)
            .setType("text/plain")
            .setSubject(title)
            .setText(text)
            .intent
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
        val chooser = android.content.Intent.createChooser(send, title).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    }.getOrElse {
        runCatching {
            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText(title, text))
        }
        false
    }
}
