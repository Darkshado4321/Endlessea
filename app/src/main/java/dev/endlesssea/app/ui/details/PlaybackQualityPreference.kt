package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.VideoLink

/**
 * Cible de résolution lue depuis le réglage : « 1080 », « 1080p », « 4K »,
 * « 2160p »… Avant, seul un entier nu était compris ; « 1080p » retombait
 * en silence sur « auto » (plus haute qualité), donc sur un flux plus lourd
 * que celui demandé. `null` = auto (ou valeur illisible assumée comme auto).
 */
internal fun playbackQualityTarget(preference: String): Int? {
    val clean = preference.trim().lowercase()
    if (clean.isEmpty() || clean == "auto") return null
    if (clean == "4k" || clean == "uhd") return 2160
    val digits = clean.removeSuffix("p").trim()
    return digits.toIntOrNull()?.takeIf { it > 0 }
}

/**
 * Sort key for a target resolution. A user-selected target prefers an exact
 * match, then the nearest lower resolution, and only then a higher resolution.
 * "auto" picks the highest known resolution. Unknown qualities are last.
 */
internal fun playbackQualityRank(quality: Quality, preference: String): Int {
    if (quality.pixels <= 0) return Int.MAX_VALUE
    val target = playbackQualityTarget(preference) ?: return -quality.pixels
    return if (quality.pixels <= target) {
        target - quality.pixels
    } else {
        1_000_000 + quality.pixels - target
    }
}

internal fun preferredPlaybackLink(links: List<VideoLink>, preference: String): VideoLink? =
    links
        // Un lien sans URL lisible ne doit jamais gagner le tri.
        .filter { it.url.isNotBlank() }
        .minWithOrNull(
            compareBy<VideoLink> { playbackQualityRank(it.quality, preference) }
                .thenByDescending { it.quality.pixels }
                // À qualité égale, un lien qui porte déjà ses sous-titres
                // évite une piste absente après bascule de source.
                .thenByDescending { it.subtitles.size },
        )
