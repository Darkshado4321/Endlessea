package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `shared/src/commonMain/kotlin/Collections.kt` — `OwnList`, ordre « Up next »
 * choisi par l'utilisateur, `Goal` hebdomadaire, `goalBehind`) — **listes
 * personnelles et objectif hebdomadaire**.
 *
 * Au-delà des catégories/favoris existants : des listes libres (« À voir en
 * famille », « Marathons ») dont l'ordre « à suivre » est celui que
 * l'utilisateur a arrangé (les titres non arrangés suivent, plus ancien
 * d'abord), et un objectif doux du type « 3 épisodes par semaine » avec
 * retard calculé — sans gamification agressive ni télémétrie : tout est local.
 */
object ListesPersonnelles {

    /** Une liste de l'utilisateur. [ordreSuivant]: ids arrangés à la main. */
    data class ListePerso(
        val id: String,
        val nom: String,
        val titres: List<String> = emptyList(),
        val ordreSuivant: List<String> = emptyList(),
        val creeeMs: Long = 0,
    )

    /** Ajoute un titre (sans doublon), en fin de liste. */
    fun ajouter(liste: ListePerso, titreId: String): ListePerso =
        if (titreId in liste.titres) liste else liste.copy(titres = liste.titres + titreId)

    /** Retire un titre, y compris de l'ordre arrangé. */
    fun retirer(liste: ListePerso, titreId: String): ListePerso = liste.copy(
        titres = liste.titres - titreId,
        ordreSuivant = liste.ordreSuivant - titreId,
    )

    fun contient(liste: ListePerso, titreId: String): Boolean = titreId in liste.titres

    /**
     * Ordre « à suivre » : d'abord les titres arrangés par l'utilisateur
     * (dans son ordre, en ignorant ceux retirés de la liste), puis les autres
     * dans l'ordre d'ajout. [aCommence] permet de pousser en tête ce qui est
     * déjà entamé sans casser l'ordre manuel des autres.
     */
    fun ordreASuivre(liste: ListePerso, aCommence: (String) -> Boolean = { false }): List<String> {
        val dansListe = liste.titres.toSet()
        val arranges = liste.ordreSuivant.filter { it in dansListe }.distinct()
        val reste = liste.titres.filter { it !in arranges }
        val (commences, pasCommences) = (arranges + reste).partition { aCommence(it) }
        // Les entamés gardent leur ordre relatif, devant les non entamés.
        return commences + pasCommences
    }

    /** Déplace un titre dans l'ordre arrangé (glisser-déposer / flèches). */
    fun deplacerDansOrdre(liste: ListePerso, titreId: String, delta: Int): ListePerso {
        val ordre = ordreASuivre(liste).toMutableList()
        val index = ordre.indexOf(titreId)
        if (index < 0 || delta == 0) return liste
        val cible = (index + delta).coerceIn(0, ordre.lastIndex)
        ordre.add(cible, ordre.removeAt(index))
        return liste.copy(ordreSuivant = ordre)
    }

    // --- Objectif hebdomadaire --------------------------------------------

    /**
     * Objectif doux : [parSemaine] épisodes/films par semaine, semaine
     * commençant le lundi. [vusCetteSemaine]: ids distincts vus cette semaine.
     */
    data class ObjectifHebdo(
        val parSemaine: Int = 0,
        val semaineDebutJour: Long = 0,
        val vusCetteSemaine: List<String> = emptyList(),
    )

    /** Jour (epoch-day) du lundi de la semaine contenant [jour]. */
    fun lundiDe(jour: Long): Long {
        // epoch-day 0 = jeudi 1970-01-01 ; décalage pour lundi=0.
        val jourSemaine = Math.floorMod(jour + 3, 7) // 0=lundi … 6=dimanche
        return jour - jourSemaine
    }

    /** Enregistre un visionnage ; nouvelle semaine = compteur reparti. */
    fun enregistrerVisionnage(objectif: ObjectifHebdo, titreId: String, jour: Long): ObjectifHebdo {
        val lundi = lundiDe(jour)
        val base = if (lundi != objectif.semaineDebutJour) {
            objectif.copy(semaineDebutJour = lundi, vusCetteSemaine = emptyList())
        } else objectif
        return if (titreId in base.vusCetteSemaine) base
        else base.copy(vusCetteSemaine = base.vusCetteSemaine + titreId)
    }

    /**
     * Retard par rapport au rythme régulier : à jour J de la semaine
     * (lundi=0), on attend `parSemaine × (J+1)/7` visionnages. Retourne le
     * nombre manquant (0 si à jour ou objectif désactivé).
     */
    fun retard(objectif: ObjectifHebdo, jour: Long): Int {
        if (objectif.parSemaine <= 0) return 0
        if (lundiDe(jour) != objectif.semaineDebutJour) {
            // Semaine pas encore commencée dans les données : tout est à faire
            // au prorata du jour courant.
            val attendu = attenduA(objectif.parSemaine, jour)
            return attendu
        }
        return (attenduA(objectif.parSemaine, jour) - objectif.vusCetteSemaine.size).coerceAtLeast(0)
    }

    private fun attenduA(parSemaine: Int, jour: Long): Int {
        val jourSemaine = Math.floorMod(jour + 3, 7).toInt() // 0=lundi
        return (parSemaine * (jourSemaine + 1) + 6) / 7
    }

    /** Fraction de l'objectif atteinte cette semaine, 0..1 (1 si désactivé). */
    fun progression(objectif: ObjectifHebdo, jour: Long): Double {
        if (objectif.parSemaine <= 0) return 1.0
        if (lundiDe(jour) != objectif.semaineDebutJour) return 0.0
        return (objectif.vusCetteSemaine.size.toDouble() / objectif.parSemaine).coerceIn(0.0, 1.0)
    }
}
