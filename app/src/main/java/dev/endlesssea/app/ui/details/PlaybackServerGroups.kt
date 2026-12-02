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
    val grouped = order.mapNotNull { lang ->
        links.filter { it.audioLang == lang }.takeIf { it.isNotEmpty() }?.let { lang to it }
    }
    if (LanguageMatch.neutral(preferredLanguage) || preferred != null) return grouped
    val hits = links.filter { LanguageMatch.matches(preferredLanguage, it) }
    if (hits.isEmpty()) return grouped
    val rest = grouped.map { (lang, items) -> lang to items.filter { it !in hits } }.filter { it.second.isNotEmpty() }
    return (listOf(hits.first().audioLang to hits) + rest)
        .groupBy({ it.first }, { it.second })
        .map { (lang, lists) -> lang to lists.flatten() }
}
