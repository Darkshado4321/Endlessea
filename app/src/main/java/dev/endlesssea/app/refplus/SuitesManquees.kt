package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu : `common/modules/sections.js` —
 * sections « Sequels You Missed » et « Stories You Missed ») — **suites et
 * histoires manquées**.
 *
 * la référence construit deux rangées d'accueil depuis la liste « terminé » :
 * les suites (relation SEQUEL) des titres terminés que l'utilisateur n'a
 * dans aucune liste active, et les autres relations (préquelles, histoires
 * parallèles, spin-offs…) hors relations triviales (personnage, autre).
 * C'est une découverte très ciblée : « tu as fini X, sa suite existe ».
 *
 * Transposition pure : l'appelant fournit les relations déjà connues
 * (tracker ou métadonnées d'extension) et les statuts de bibliothèque ;
 * ce fichier classe, dédoublonne et explique chaque proposition.
 */
object SuitesManquees {

    /** Nature d'une relation entre deux titres (vocabulaire des trackers). */
    enum class Relation { SUITE, PREQUELLE, HISTOIRE_PARALLELE, SPIN_OFF, ADAPTATION, PERSONNAGE, AUTRE }

    /** Statut d'un titre dans la bibliothèque de l'utilisateur. */
    enum class Statut { EN_COURS, TERMINE, EN_PAUSE, ABANDONNE, PREVU, ABSENT }

    /** Un titre connu, avec ses relations sortantes. */
    data class Titre(
        val id: String,
        val nom: String,
        val statut: Statut = Statut.ABSENT,
        val relations: List<Pair<Relation, String>> = emptyList(),
        val popularite: Int = 0,
    )

    /** Une proposition : le titre manqué, d'où il vient, et pourquoi. */
    data class Proposition(
        val id: String,
        val nom: String,
        val relation: Relation,
        /** Nom du titre terminé qui mène à cette proposition. */
        val depuis: String,
        val explication: String,
    )

    private val relationsHistoires = setOf(
        Relation.PREQUELLE, Relation.HISTOIRE_PARALLELE, Relation.SPIN_OFF, Relation.ADAPTATION,
    )

    /**
     * Propositions depuis les titres **terminés**.
     *
     * @param suites `true` = rangée des suites directes ; `false` = rangée
     *   des autres histoires (préquelles, parallèles, spin-offs, adaptations).
     * Un titre déjà dans la bibliothèque (quel que soit le statut, y compris
     * abandonné — l'utilisateur a tranché) n'est jamais proposé. Si plusieurs
     * titres terminés mènent au même titre manqué, la première source (la plus
     * populaire) explique, et le nombre de sources renforce le rang.
     */
    fun propositions(titres: List<Titre>, suites: Boolean, max: Int = 20): List<Proposition> {
        val parId = titres.associateBy { it.id }
        val visees = if (suites) setOf(Relation.SUITE) else relationsHistoires
        data class Acc(val proposition: Proposition, var sources: Int, val popularite: Int)
        val acc = LinkedHashMap<String, Acc>()
        // Sources les plus populaires d'abord : l'explication cite le titre
        // que l'utilisateur reconnaîtra le plus sûrement.
        val termines = titres.filter { it.statut == Statut.TERMINE }
            .sortedByDescending { it.popularite }
        for (source in termines) {
            for ((relation, cibleId) in source.relations) {
                if (relation !in visees || cibleId == source.id) continue
                val cible = parId[cibleId] ?: continue
                if (cible.statut != Statut.ABSENT) continue
                val existant = acc[cibleId]
                if (existant != null) {
                    existant.sources++
                    continue
                }
                acc[cibleId] = Acc(
                    Proposition(
                        id = cible.id,
                        nom = cible.nom,
                        relation = relation,
                        depuis = source.nom,
                        explication = explication(relation, source.nom),
                    ),
                    sources = 1,
                    popularite = cible.popularite,
                )
            }
        }
        return acc.values
            .sortedWith(compareByDescending<Acc> { it.sources }.thenByDescending { it.popularite })
            .take(max.coerceAtLeast(0))
            .map { it.proposition }
    }

    /** Phrase d'explication affichable sous la carte. */
    fun explication(relation: Relation, depuis: String): String = when (relation) {
        Relation.SUITE -> "Suite de « $depuis », que vous avez terminé"
        Relation.PREQUELLE -> "Préquelle de « $depuis », que vous avez terminé"
        Relation.HISTOIRE_PARALLELE -> "Histoire parallèle à « $depuis »"
        Relation.SPIN_OFF -> "Spin-off de « $depuis », que vous avez terminé"
        Relation.ADAPTATION -> "Autre adaptation liée à « $depuis »"
        Relation.PERSONNAGE, Relation.AUTRE -> "Lié à « $depuis »"
    }
}
