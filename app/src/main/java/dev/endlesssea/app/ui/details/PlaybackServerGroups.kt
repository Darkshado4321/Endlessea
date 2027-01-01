package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.VideoLink

/** Audio buckets ordered with VOSTFR and VF first for quick access in the player sheet. */
internal fun playbackLanguageGroups(
    links: List<VideoLink>,
    preferredLanguage: String = "auto",
): List<Pair<AudioLang, List<VideoLink>>> {
    val defaultOrder = listOf(AudioLang.VOSTFR, AudioLang.VF, AudioLang.MULTI, AudioLang.VO, AudioLang.OTHER)
    val preferred = AudioLang.entries.firstOrNull {
        !LanguageMatch.neutral(preferredLanguage) && it.iso.equals(preferredLanguage, true)
    }
    val order = listOfNotNull(preferred) + defaultOrder.filterNot { it == preferred }
    // Doublons exacts (même URL renvoyée par deux résolutions de la même
    // source) : une seule ligne, sinon le choix de serveur est illisible
    // et la bascule peut retomber sur la copie déjà active.
    val unique = links.filter { it.url.isNotBlank() }
        .distinctBy { listOf(it.url, it.server, it.audioLang.name, it.quality.name) }
    val grouped = order.mapNotNull { lang ->
        unique.filter { it.audioLang == lang }.takeIf { it.isNotEmpty() }?.let { lang to it }
    }
    if (LanguageMatch.neutral(preferredLanguage) || preferred != null) return grouped
    val hits = unique.filter { LanguageMatch.matches(preferredLanguage, it) }
    if (hits.isEmpty()) return grouped
    val rest = grouped.map { (lang, items) -> lang to items.filter { it !in hits } }.filter { it.second.isNotEmpty() }
    return (listOf(hits.first().audioLang to hits) + rest)
        .groupBy({ it.first }, { it.second })
        .map { (lang, lists) -> lang to lists.flatten() }
}
