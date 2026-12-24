package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `shared/src/commonMain/kotlin/StreamFilter.kt` — longue liste de flux
 * réduite par fournisseur (onglets avec compteurs), qualité, type, taille,
 * langue, et réordonnée ; `Ranking.kt` — plafond de qualité selon l'appareil)
 * — **filtrage et classement des flux proposés**.
 *
 * Quand les extensions natives proposent des dizaines de serveurs/qualités,
 * l'écran de choix devient illisible. Ce module pur fournit les compteurs
 * par fournisseur, les filtres combinables et les tris, plus le plafond de
 * qualité « ce qui convient à cet appareil » (1080p, 720p si faible) pour
 * le choix automatique. Aucun format d'extension étranger : les flux sont
 * ceux des extensions natives d'EndlessSea, réduits à leurs métadonnées.
 */
object FiltresFlux {

    /** Un flux proposé, réduit à ses métadonnées de choix. */
    data class Flux(
        val id: String,
        val fournisseur: String,
        /** Hauteur vidéo (2160, 1080, 720…), 0 si inconnue. */
        val hauteur: Int = 0,
        val tailleOctets: Long = 0,
        val langue: String? = null,
        /** Démarre immédiatement (pas de résolution/fetch préalable). */
        val immediat: Boolean = true,
        /** Réussites passées de cet hôte sur cet appareil. */
        val reussitesHote: Int = 0,
        val echecsHote: Int = 0,
    )

    enum class Tri { QUALITE, FOURNISSEUR, TAILLE, FIABILITE }

    /** Filtres combinables ; `null`/vide = pas de filtre sur ce critère. */
    data class Filtres(
        val fournisseurs: Set<String> = emptySet(),
        val hauteurMin: Int = 0,
        val hauteurMax: Int = Int.MAX_VALUE,
        val tailleMaxOctets: Long = Long.MAX_VALUE,
        val langues: Set<String> = emptySet(),
        val immediatsSeulement: Boolean = false,
        val tri: Tri = Tri.QUALITE,
    )

    /** Compteurs par fournisseur, pour les onglets « Fournisseur (n) ». */
    fun compteursParFournisseur(flux: List<Flux>): List<Pair<String, Int>> =
        flux.groupingBy { it.fournisseur }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
            .map { it.key to it.value }

    /** Qualités présentes, décroissantes, inconnues (0) en dernier. */
    fun qualitesPresentes(flux: List<Flux>): List<Int> =
        flux.map { it.hauteur }.distinct().sortedWith(compareByDescending<Int> { it != 0 }.thenByDescending { it })

    fun appliquer(flux: List<Flux>, filtres: Filtres): List<Flux> {
        val retenus = flux.filter { f ->
            (filtres.fournisseurs.isEmpty() || f.fournisseur in filtres.fournisseurs) &&
                (f.hauteur == 0 || f.hauteur in filtres.hauteurMin..filtres.hauteurMax) &&
                (f.tailleOctets == 0L || f.tailleOctets <= filtres.tailleMaxOctets) &&
                (filtres.langues.isEmpty() || f.langue?.lowercase() in filtres.langues.map { it.lowercase() }) &&
                (!filtres.immediatsSeulement || f.immediat)
        }
        return when (filtres.tri) {
            // Qualité : hauteur décroissante, plus gros fichier d'abord à hauteur égale.
            Tri.QUALITE -> retenus.sortedWith(
                compareByDescending<Flux> { it.hauteur }.thenByDescending { it.tailleOctets },
            )
            // Fournisseur : groupes dans l'ordre des compteurs, ordre d'origine gardé.
            Tri.FOURNISSEUR -> {
                val ordre = compteursParFournisseur(retenus).map { it.first }
                retenus.sortedBy { ordre.indexOf(it.fournisseur) }
            }
            Tri.TAILLE -> retenus.sortedWith(
                compareBy<Flux> { it.tailleOctets == 0L }.thenBy { it.tailleOctets },
            )
            Tri.FIABILITE -> retenus.sortedByDescending { fiabilite(it) }
        }
    }

    /** Fiabilité d'hôte 0..1, neutre (0,5) sans historique. */
    fun fiabilite(flux: Flux): Double {
        val total = flux.reussitesHote + flux.echecsHote
        return if (total == 0) 0.5 else flux.reussitesHote.toDouble() / total
    }

    /**
     * Plafond de qualité pour le choix automatique : ce que l'utilisateur a
     * demandé, sinon 1080p (720p sur appareil faible) — un fichier 4K énorme
     * sur un hôte lent démarre mal, « le meilleur » reste un choix explicite.
     */
    fun plafondQualite(demande: Int, appareilFaible: Boolean): Int =
        if (demande > 0) demande else if (appareilFaible) 720 else 1080

    /**
     * Choix automatique : immédiat d'abord, sous le plafond, puis fiabilité
     * d'hôte, puis hauteur. `null` si aucun flux.
     */
    fun choixAutomatique(flux: List<Flux>, demande: Int = 0, appareilFaible: Boolean = false): Flux? {
        if (flux.isEmpty()) return null
        val plafond = plafondQualite(demande, appareilFaible)
        val sousPlafond = flux.filter { it.hauteur in 1..plafond }
        val bassin = sousPlafond.ifEmpty { flux }
        return bassin.sortedWith(
            compareByDescending<Flux> { it.immediat }
                .thenByDescending { fiabilite(it) }
                .thenByDescending { it.hauteur },
        ).first()
    }
}
