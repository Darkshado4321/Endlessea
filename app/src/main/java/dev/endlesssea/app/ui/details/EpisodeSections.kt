package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.Episode
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Certaines extensions publient VF, VOSTFR, VOSTEN… comme des saisons
 * supplémentaires. Trois saisons deviennent alors six pastilles. On les
 * regroupe par langue, puis on réaffiche le vrai numéro de saison.
 */
internal enum class DubKind(val id: String, val label: String) {
    VF("vf", "VF"),
    VFQ("vfq", "VFQ"),
    VOSTFR("vostfr", "VOSTFR"),
    VOSTEN("vosten", "VOSTEN"),
    VO("vo", "VO"),
    MULTI("multi", "Multi"),
    VOSTDE("vostde", "VOSTDE"),
    VOSTES("vostes", "VOSTES"),
    VOSTIT("vostit", "VOSTIT"),
    VOSTPT("vostpt", "VOSTPT"),
    VOSTA("vosta", "VOSTA"),
    OTHER("other", "Autre"),
}

internal data class EpisodeSlot(
    val episode: Episode,
    val language: DubKind?,
    val displaySeason: Int?,
    val rawSeason: Int?,
    val sectionLabel: String? = language?.label,
    val displayGroupLabel: String? = null,
)

internal data class EpisodeCatalogView(
    val slots: List<EpisodeSlot>,
) {
    val languages: List<DubKind> = slots.mapNotNull { it.language }.distinct()
    val usesNamedGroups: Boolean = slots.any { !it.displayGroupLabel.isNullOrBlank() }

    /** Chips the extension actually provided, including languages outside the short list. */
    val sectionChips: List<Pair<String, String>> = slots.mapNotNull { slot ->
        val label = slot.sectionLabel?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val id = if (slot.language != null && slot.language != DubKind.OTHER) slot.language.id else label.lowercase()
        id to label
    }.distinctBy { it.first }

    private fun matchesLanguage(slot: EpisodeSlot, languageId: String?) =
        languageId == null || slot.language?.id == languageId ||
            slot.sectionLabel?.equals(languageId, true) == true

    fun seasons(languageId: String?): List<Int> = slots
        .filter { matchesLanguage(it, languageId) }
        .mapNotNull { it.displaySeason }
        .distinct()
        .sorted()

    fun seasonDisplayLabel(displaySeason: Int): String =
        slots.asSequence()
            .filter { it.displaySeason == displaySeason }
            .mapNotNull { slot -> slot.displayGroupLabel?.takeIf { label -> label.isNotBlank() } }
            .firstOrNull()
            ?: seasonLabel(displaySeason)

    /** Nombre d'episodes d'un groupe, pour l'annoncer dans le selecteur d'arcs. */
    fun seasonCount(displaySeason: Int): Int = slots.count { it.displaySeason == displaySeason }

    /** Langues de la saison, dans l'ordre fourni par l'extension. Pas de tri de l'application. */
    fun sectionChipsFor(displaySeason: Int?): List<Pair<String, String>> = slots
        .filter { displaySeason == null || it.displaySeason == displaySeason }
        .mapNotNull { slot ->
            val label = slot.sectionLabel?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val id = if (slot.language != null && slot.language != DubKind.OTHER) slot.language.id else label.lowercase()
            id to label
        }
        .distinctBy { it.first }

    fun filter(languageId: String?, displaySeason: Int?): List<Episode> = slots
        .filter { matchesLanguage(it, languageId) }
        .filter { displaySeason == null || it.displaySeason == displaySeason }
        .map { it.episode }

    fun labelFor(episodeId: String): String? = slots.firstOrNull { it.episode.id == episodeId }?.let { slot ->
        if (languages.size < 2) return@let null
        listOfNotNull(slot.language?.label, slot.displaySeason?.let { seasonLabel(it) })
            .joinToString(" · ")
            .ifBlank { null }
    }

    /** En-têtes du téléchargement groupé : langue puis saison affichée. */
    fun downloadGroups(): List<Pair<String, List<Episode>>> {
        if (languages.size < 2) {
            return slots.groupBy { it.rawSeason }.entries
                .sortedBy { it.key ?: Int.MAX_VALUE }
                .map { (season, group) -> seasonHeader(season) to group.map { it.episode } }
        }
        return slots.groupBy { it.language to it.displaySeason }.entries
            .sortedWith(compareBy({ it.key.first?.ordinal ?: Int.MAX_VALUE }, { it.key.second ?: Int.MAX_VALUE }))
            .map { (key, group) ->
                val (language, season) = key
                listOfNotNull(language?.label, season?.let { seasonLabel(it) } ?: "Saison non renseignée")
                    .joinToString(" · ") + " (${group.size})" to group.map { it.episode }
            }
    }

    /** Valeurs brutes pour le suivi automatique, avec un libellé lisible. */
    fun matchLabels(): Map<Int?, String> = slots
        .groupBy { it.rawSeason }
        .mapValues { (raw, group) ->
            val langs = group.mapNotNull { it.language?.label }.distinct()
            val shown = group.mapNotNull { it.displaySeason }.distinct()
            when {
                langs.isEmpty() -> raw?.let { seasonLabel(it) } ?: "Sans saison renseignée"
                shown.size == 1 -> (langs + seasonLabel(shown.first())).joinToString(" · ")
                else -> langs.joinToString(" · ") + (raw?.let { " · ${seasonLabel(it)}" } ?: "")
            }
        }
}

internal fun seasonLabel(season: Int) = when (season) {
    0 -> "Spéciaux"
    else -> "Saison $season"
}

internal fun seasonHeader(season: Int?) = when (season) {
    null -> "Saison non renseignée"
    0 -> "Spéciaux"
    else -> "Saison $season"
}

/**
 * Pastille de langue d'un episode (VF, VOSTFR, VO...), deduite exactement
 * comme dans buildEpisodeCatalog : titre + identifiant + charge utile.
 * Rend null quand rien n'est reconnu — mieux vaut pas de pastille qu'une
 * pastille fausse.
 */
internal fun episodeLangBadge(episode: Episode): String? =
    detectDub("${episode.title.orEmpty()} ${episode.id} ${episode.data}")?.label

internal fun buildEpisodeCatalog(
    episodes: List<Episode>,
    seasonNames: Map<Int, String?> = emptyMap(),
    mediaTitle: String? = null,
): EpisodeCatalogView {
    val detected = episodes.map { episode ->
        val blob = "${episode.title.orEmpty()} ${episode.id} ${episode.data}"
        val name = episode.season?.let { seasonNames[it] }
        val language = detectDub(blob) ?: name?.let { detectDub(it) }
        val label = name?.let { extensionSectionLabel(it) } ?: extensionSectionLabel(blob)
        Triple(episode, language, label)
    }
    val languages = detected.mapNotNull { it.second }.distinct()
    val split = languages.size >= 2 || detected.mapNotNull { it.third }.distinct().size >= 2
    val isOnePiece = mediaTitle?.let(::isOnePieceTitle) == true
    /*
     * §one-piece-arcs : la table d'arcs ci-dessous est une photo de la serie.
     * Appliquee a une source qui nomme deja ses sagas (anime-sama en publie 26,
     * jusqu'a Elbaf), elle ecrasait ces noms et avalait tout ce qui suit
     * l'episode 1086 dans « Arc Egghead » : l'arc Elbaf n'apparaissait nulle part.
     * Les episodes Kai et les films, numerotes a partir de 1 dans leur propre
     * saison, retombaient en plus dans les premiers arcs et y creaient des
     * doublons. La table ne sert donc qu'en repli, quand la source ne fournit
     * aucune saga nommee.
     */
    val extensionSagas = detected.mapNotNull { (episode, _, _) ->
        episode.season?.let { season -> seasonNames[season]?.trim()?.takeIf { it.isNotBlank() } }
    }.distinct()
    val useOnePieceArcs = isOnePiece && extensionSagas.size < 3
    val slots = detected.map { (episode, language, label) ->
        val raw = episode.season
        val seasonName = raw?.let { seasonNames[it] }?.trim()?.takeIf { it.isNotBlank() }
        val named = seasonName?.let(::explicitSeasonNumber)
        val onePieceArc = if (useOnePieceArcs) onePieceArc(episode.number) else null
        val display = when {
            onePieceArc != null -> onePieceArc.index
            !split -> raw
            named != null -> named
            else -> raw
        }
        EpisodeSlot(
            episode = episode,
            language = language,
            displaySeason = display,
            rawSeason = raw,
            sectionLabel = label ?: language?.label,
            displayGroupLabel = onePieceArc?.label ?: seasonName?.takeIf { isOnePiece },
        )
    }
    return EpisodeCatalogView(slots)
}

private data class OnePieceArc(val index: Int, val firstEpisode: Int, val label: String)

/**
 * One Piece est une série continue : les « saisons » techniques changent selon
 * les sites et ne sont pas comparables. Ces bornes ne servent plus qu'aux
 * sources qui ne nomment pas leurs sagas : dès qu'une source nomme les siennes
 * (anime-sama en publie 26), ce sont ses noms qui commandent. Sans cela un arc
 * encore en diffusion — Elbaf — resterait invisible, avalé par le précédent.
 */
private val ONE_PIECE_ARCS = listOf(
    OnePieceArc(1, 1, "Arc Romance Dawn"),
    OnePieceArc(2, 4, "Arc Orange Town"),
    OnePieceArc(3, 9, "Arc Village de Sirop"),
    OnePieceArc(4, 19, "Arc Baratie"),
    OnePieceArc(5, 31, "Arc Arlong Park"),
    OnePieceArc(6, 45, "Arc Loguetown"),
    OnePieceArc(7, 62, "Arc Reverse Mountain"),
    OnePieceArc(8, 64, "Arc Whiskey Peak"),
    OnePieceArc(9, 70, "Arc Little Garden"),
    OnePieceArc(10, 78, "Arc Île de Drum"),
    OnePieceArc(11, 92, "Arc Alabasta"),
    OnePieceArc(12, 144, "Arc Jaya"),
    OnePieceArc(13, 153, "Arc Skypiea"),
    OnePieceArc(14, 207, "Arc Long Ring Long Land"),
    OnePieceArc(15, 229, "Arc Water Seven"),
    OnePieceArc(16, 264, "Arc Enies Lobby"),
    OnePieceArc(17, 313, "Arc Post-Enies Lobby"),
    OnePieceArc(18, 337, "Arc Thriller Bark"),
    OnePieceArc(19, 385, "Arc Archipel Sabaody"),
    OnePieceArc(20, 408, "Arc Amazon Lily"),
    OnePieceArc(21, 422, "Arc Impel Down"),
    OnePieceArc(22, 457, "Arc Marineford"),
    OnePieceArc(23, 490, "Arc Après-guerre"),
    OnePieceArc(24, 517, "Arc Retour à Sabaody"),
    OnePieceArc(25, 523, "Arc Île des Hommes-Poissons"),
    OnePieceArc(26, 579, "Arc Punk Hazard"),
    OnePieceArc(27, 629, "Arc Dressrosa"),
    OnePieceArc(28, 751, "Arc Zo"),
    OnePieceArc(29, 783, "Arc Whole Cake Island"),
    OnePieceArc(30, 878, "Arc Rêverie"),
    OnePieceArc(31, 890, "Arc Pays des Wa"),
    OnePieceArc(32, 1086, "Arc Egghead"),
    OnePieceArc(33, 1156, "Arc Elbaf"),
)

private fun isOnePieceTitle(title: String): Boolean =
    title.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim() == "one piece"

private fun onePieceArc(number: Float): OnePieceArc? {
    if (!number.isFinite() || number < 1f) return null
    val episode = number.toInt()
    return ONE_PIECE_ARCS.lastOrNull { episode >= it.firstEpisode }
}

internal fun detectDub(text: String): DubKind? {
    val n = text.lowercase()
        .replace('é', 'e').replace('è', 'e').replace('ê', 'e')
        .replace(Regex("[\\[\\](){}|_./+]+"), " ")
    return when {
        n.contains("vostfr") || n.contains("vost fr") || n.contains("vost-fr") -> DubKind.VOSTFR
        n.contains("vosten") || n.contains("vosteng") || n.contains("vost en") || n.contains("vosteng") -> DubKind.VOSTEN
        n.contains("vostde") || n.contains("vost de") -> DubKind.VOSTDE
        n.contains("vostes") || n.contains("vost es") -> DubKind.VOSTES
        n.contains("vostit") || n.contains("vost it") -> DubKind.VOSTIT
        n.contains("vostpt") || n.contains("vost pt") -> DubKind.VOSTPT
        n.contains("vosta") || n.contains("vost ar") -> DubKind.VOSTA
        Regex("""(?<![a-z0-9])vfq(?![a-z0-9])""").containsMatchIn(n) -> DubKind.VFQ
        Regex("""(?<![a-z0-9])vf(?![a-z0-9])""").containsMatchIn(n) || n.contains("true french") -> DubKind.VF
        Regex("""(?<![a-z0-9])multi(?![a-z0-9])""").containsMatchIn(n) -> DubKind.MULTI
        Regex("""(?<![a-z0-9])vo(?![a-z0-9])""").containsMatchIn(n) ||
            Regex("""(?<![a-z0-9])raw(?![a-z0-9])""").containsMatchIn(n) -> DubKind.VO
        Regex("""(?<![a-z0-9])vost[a-z]{2,4}(?![a-z0-9])""").containsMatchIn(n) -> DubKind.OTHER
        else -> null
    }
}

/** Label written by the extension, including a language that is not in the short list. */
internal fun extensionSectionLabel(text: String): String? {
    detectDub(text)?.takeIf { it != DubKind.OTHER }?.let { return it.label }
    val n = text.lowercase()
        .replace('é', 'e').replace('è', 'e').replace('ê', 'e')
        .replace(Regex("""[\[\](){}|_./+]+"""), " ")
    return Regex("""(?<![a-z0-9])(vost[a-z]{2,4})(?![a-z0-9])""").find(n)?.groupValues?.get(1)?.uppercase()
}

private fun explicitSeasonNumber(name: String): Int? =
    Regex("""(?i)(?:saison|season)\s*(\d+)""").find(name)?.groupValues?.get(1)?.toIntOrNull()

/** « 23 ép. » se coupait en « 23e » / « p. ». Le libellé tient sur une seule ligne. */
internal fun trackerProgressLabel(progress: Int, total: Int): String =
    if (total > 0) "Ép. $progress/$total" else "Ép. $progress"


@Composable
internal fun DubSectionRow(
    languages: List<Pair<String, String>>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    if (languages.size < 2) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        languages.forEach { (id, label) ->
            FilterChip(
                selected == id,
                { onSelect(id) },
                label = { Text(label, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
            )
        }
        FilterChip(selected == null, { onSelect(null) }, label = { Text(dev.endlesssea.app.i18n.t("Toutes les langues"), maxLines = 1, softWrap = false) })
    }
}
