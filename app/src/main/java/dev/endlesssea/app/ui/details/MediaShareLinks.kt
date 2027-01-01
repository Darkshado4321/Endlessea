package dev.endlesssea.app.ui.details

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Custom Android deep link ; the app opens the exact extension/media ID when installed. */
internal fun mediaShareLink(mediaId: String): String {
    val pathSegment = URLEncoder.encode(mediaId, StandardCharsets.UTF_8.name()).replace("+", "%20")
    return "endlesssea://media/$pathSegment"
}

/**
 * Lit l'identifiant entier après `endlesssea://media/`.
 * `Uri.lastPathSegment` décode `%2F` puis coupe sur `/`, donc un id
 * `extension:https://…/anime/slug/` n'ouvrait pas la fiche.
 */
internal fun mediaIdFromDeepLink(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val marker = "://media/"
    val at = raw.indexOf(marker)
    if (at < 0 || !raw.substring(0, at).endsWith("endlesssea")) return null
    var rest = raw.substring(at + marker.length).substringBefore('?').substringBefore('#')
    if (rest.isBlank()) return null
    if ('%' in rest) {
        rest = runCatching { URLDecoder.decode(rest, StandardCharsets.UTF_8.name()) }.getOrDefault(rest)
    }
    return rest.trim().takeIf { it.isNotBlank() }
}
