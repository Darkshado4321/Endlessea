package dev.endlesssea.app.refplus

import kotlin.math.ln

/**
 * §chantier F (référence la référence, code lu :
 * `shared/src/commonMain/kotlin/ForYou.kt` — `rankForYou`, graines pondérées,
 * score par nombre de graines qui pointent vers un candidat, raisons
 * « because », exclusions vu/sauvé/pas-intéressé, genres refusés) —
 * **suggestions expliquées par graines**.
 *
 * EndlessSea a déjà `ui/home/SuggestionEngine` (affinité de genres). Ici,
 * c'est l'autre mécanisme, complémentaire : partir des titres terminés /
 * favoris / regardés au-delà de la moitié (« graines »), suivre leurs
 * recommandations (tracker ou extension), et classer un candidat selon
 * **combien de graines le désignent et avec quel poids**, en gardant la
 * raison affichable (« Parce que vous avez terminé X et aimé Y »). Tout est
 * calculé sur l'appareil ; rien n'est envoyé.
 */
object SuggestionsExpliquees {

    /** Une graine : un titre de l'utilisateur qui recommande d'autres titres. */
    data class Graine(
        val id: String,
        val nom: String,
        /** Poids : terminé/favori > en cours avancé > simplement ouvert. */
        val poids: Double = 1.0,
        /** Identifiants des titres recommandés depuis cette graine. */
        val recommande: List<String> = emptyList(),
        val termine: Boolean = false,
    )

    /** Un candidat recommandé, avec ses métadonnées de filtrage. */
    data class Candidat(
        val id: String,
        val nom: String,
        val genres: List<String> = emptyList(),
        val votes: Int = 0,
        val adulte: Boolean = false,
    )

    /** Une suggestion classée, avec ses raisons (noms des graines, max 3). */
    data class Suggestion(
        val candidat: Candidat,
        val score: Double,
        val raisons: List<String>,
        val explication: String,
    )

    /**
     * Classe les candidats.
     *
     * @param dejaConnus ids vus, sauvés ou graines elles-mêmes : jamais proposés.
     * @param pasInteresse ids refusés explicitement par l'utilisateur.
     * @param genresRefuses genres refusés avec leur force (nombre de refus) :
     *   pénalité douce, pas exclusion — un refus peut viser un titre, pas un genre.
     * @param autoriserAdulte filtre 18+ (réglage existant de l'app).
     *
     * Score = Σ poids des graines qui désignent le candidat, amorti par le
     * rang de recommandation dans chaque graine, + petit bonus de votes
     * (log) pour départager, − pénalité des genres refusés.
     */
    fun classer(
        graines: List<Graine>,
        candidats: List<Candidat>,
        dejaConnus: Set<String> = emptySet(),
        pasInteresse: Set<String> = emptySet(),
        genresRefuses: Map<String, Int> = emptyMap(),
        autoriserAdulte: Boolean = false,
        max: Int = 30,
    ): List<Suggestion> {
        val parId = candidats.associateBy { it.id }
        val grainesIds = graines.map { it.id }.toSet()
        data class Acc(var score: Double = 0.0, val raisons: MutableList<Pair<Double, String>> = mutableListOf())
        val acc = LinkedHashMap<String, Acc>()
        for (graine in graines) {
            graine.recommande.forEachIndexed { rang, candidatId ->
                if (candidatId in dejaConnus || candidatId in pasInteresse) return@forEachIndexed
                if (candidatId in grainesIds) return@forEachIndexed
                val candidat = parId[candidatId] ?: return@forEachIndexed
                if (candidat.adulte && !autoriserAdulte) return@forEachIndexed
                val apport = graine.poids / (1.0 + rang * 0.15)
                val a = acc.getOrPut(candidatId) { Acc() }
                a.score += apport
                val verbe = if (graine.termine) "terminé" else "aimé"
                a.raisons += apport to "vous avez $verbe « ${graine.nom} »"
            }
        }
        return acc.entries.mapNotNull { (id, a) ->
            val candidat = parId[id] ?: return@mapNotNull null
            val penalite = candidat.genres.sumOf { g ->
                (genresRefuses[g.trim().lowercase()] ?: 0) * 0.35
            }
            val score = a.score + ln(1.0 + candidat.votes.coerceAtLeast(0)) * 0.05 - penalite
            if (score <= 0.0) return@mapNotNull null
            val raisons = a.raisons.sortedByDescending { it.first }
                .map { it.second }.distinct().take(3)
            Suggestion(
                candidat = candidat,
                score = score,
                raisons = raisons,
                explication = "Parce que " + raisons.joinToString(" et "),
            )
        }.sortedWith(compareByDescending<Suggestion> { it.score }.thenBy { it.candidat.nom.lowercase() })
            .take(max.coerceAtLeast(0))
    }

    /** Poids d'une graine selon l'engagement, borné et monotone. */
    fun poidsGraine(termine: Boolean, favori: Boolean, fractionVue: Double): Double {
        val base = when {
            termine && favori -> 3.0
            termine -> 2.2
            favori -> 2.0
            fractionVue >= 0.5 -> 1.2
            fractionVue > 0.0 -> 0.6
            else -> 0.0
        }
        return base
    }
}
