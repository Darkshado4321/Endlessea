package dev.endlesssea.app.inedit

/**
 * §chantier J (inédit EndlessSea) — Récap local « Où j'en étais ».
 *
 * Après une pause de plusieurs semaines, l'historique dit *où* on s'est
 * arrêté, pas *où on en était*. Ce récap ne résume **aucune intrigue** (ce
 * serait inventer, et spoiler) : il recompose uniquement des faits locaux —
 * dernier épisode, avancement, ancienneté, prochain épisode connu, et les
 * notes/signets que l'utilisateur a lui-même laissés. Tout est local et
 * opt-in ; sans note utilisateur, aucune phrase d'histoire n'est fabriquée.
 */
data class WhereWasIFacts(
    val title: String,
    /** Libellé du dernier épisode entamé, ex. « S2 · Épisode 5 ». */
    val lastEpisodeLabel: String?,
    /** Fraction vue de cet épisode 0..1, null si inconnue. */
    val episodeProgress: Float?,
    /** Dernière activité (epoch ms). */
    val lastWatchedAtMs: Long,
    /** Prochain épisode connu non vu, ex. « S2 · Épisode 6 », null si inconnu. */
    val nextEpisodeLabel: String? = null,
    /** Épisodes restants connus, null si inconnu. */
    val episodesLeft: Int? = null,
    /** Notes libres de l'utilisateur (jamais générées). */
    val userNotes: List<String> = emptyList(),
    /** Signets utilisateur : libellés déjà formatés par l'appelant. */
    val userBookmarks: List<String> = emptyList(),
)

data class WhereWasIRecap(
    val headlineFr: String,
    val linesFr: List<String>,
    /** Vrai si la pause dépasse ~3 semaines : ton « reprise en douceur ». */
    val longBreak: Boolean,
)

object WhereWasI {

    fun recap(facts: WhereWasIFacts, nowMs: Long): WhereWasIRecap {
        val days = ((nowMs - facts.lastWatchedAtMs).coerceAtLeast(0L) / 86_400_000L).toInt()
        val longBreak = days >= 21
        val lines = ArrayList<String>()
        facts.lastEpisodeLabel?.let { label ->
            val progress = facts.episodeProgress
            lines += if (progress != null && progress in 0.01f..0.97f) {
                "Vous étiez à $label, à environ ${(progress * 100).toInt()} % de l'épisode."
            } else {
                "Dernier épisode entamé : $label."
            }
        }
        lines += when {
            days == 0 -> "Dernière session : aujourd'hui."
            days == 1 -> "Dernière session : hier."
            days < 30 -> "Dernière session : il y a $days jours."
            else -> "Dernière session : il y a environ ${days / 30} mois."
        }
        facts.nextEpisodeLabel?.let { lines += "La suite connue : $it." }
        facts.episodesLeft?.takeIf { it > 0 }?.let {
            lines += if (it == 1) "Plus qu'un épisode connu après celui-ci."
            else "Encore $it épisodes connus après celui-ci."
        }
        // Notes et signets : uniquement ce que l'utilisateur a écrit/posé.
        facts.userNotes.map { it.trim() }.filter { it.isNotEmpty() }.take(3)
            .forEach { lines += "Votre note : « $it »" }
        facts.userBookmarks.map { it.trim() }.filter { it.isNotEmpty() }.take(3)
            .forEach { lines += "Votre signet : $it" }
        if (longBreak && facts.userNotes.isEmpty()) {
            lines += "Astuce : revoir la fin du dernier épisode vu aide souvent à raccrocher."
        }
        return WhereWasIRecap(
            headlineFr = if (longBreak) "Où vous en étiez — ${facts.title}"
            else "Reprendre ${facts.title}",
            linesFr = lines,
            longBreak = longBreak,
        )
    }
}
