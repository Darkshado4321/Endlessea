package dev.endlesssea.app.ui.theme

/**
 * §3 — le thème suit les couleurs de l'affiche consultée.
 *
 * Deux détails de conception font toute la différence et qu'une
 * implémentation naïve manque :
 *
 * 1. **Une pile de propriétaires, pas une variable globale.** Chaque écran
 *    déclare la couverture qu'il affiche ; seul le **sommet** décide. Avec une
 *    simple variable, quitter une fiche laisserait le thème bloqué sur la
 *    dernière affiche vue, y compris sur l'écran d'accueil. La pile fait
 *    revenir le thème de l'écran précédent toute seule.
 * 2. **Un amortissement avant d'appliquer** (450 ms). Sans lui,
 *    parcourir une liste de fiches ferait clignoter l'interface entière à
 *    chaque affiche survolée. Le dépilement, lui, s'applique immédiatement :
 *    revenir en arrière doit être franc.
 *
 * Cette classe ne contient **que la décision** — quelle couleur doit régner,
 * et faut-il attendre. Le chargement de l'image et l'animation sont ailleurs,
 * pour que cette logique reste testable sans Android.
 *
 * Elle n'est pas sûre vis-à-vis des fils d'exécution : elle est pilotée depuis
 * la composition, donc depuis le fil principal.
 */
class CoverThemeStack(
    /** Délai d'amortissement avant d'appliquer une couleur entrante. */
    val settleMillis: Long = DEFAULT_SETTLE_MILLIS,
) {

    /** Un écran, la couleur qu'il revendique et ses échantillons d'affiche. */
    private data class Owner(
        val id: String,
        val argb: Int?,
        val swatches: List<CoverColorChoice.Swatch> = emptyList(),
    )

    private val owners = ArrayList<Owner>()

    /** Couleur qui doit régner : celle du sommet de la pile. */
    val currentArgb: Int?
        get() = owners.lastOrNull()?.argb

    /** Échantillons d'affiche du sommet (palette complète, tranche 14-J). */
    val currentSwatches: List<CoverColorChoice.Swatch>
        get() = owners.lastOrNull()?.swatches ?: emptyList()

    /** Identifiant du propriétaire au sommet, utile aux tests et aux traces. */
    val currentOwner: String?
        get() = owners.lastOrNull()?.id

    val depth: Int get() = owners.size

    /**
     * Un écran déclare sa couverture.
     *
     * Redéclarer le **même** identifiant met à jour sa couleur sur place au
     * lieu d'empiler : une fiche qui charge d'abord une vignette puis
     * l'affiche pleine ne doit pas laisser deux entrées derrière elle. Sans
     * cette précaution, la pile grossirait à chaque rechargement et le
     * dépilement ne ramènerait pas à l'écran précédent.
     *
     * @return vrai si la couleur régnante a changé.
     */
    fun push(
        ownerId: String,
        argb: Int?,
        swatches: List<CoverColorChoice.Swatch> = emptyList(),
    ): Boolean {
        val before = currentArgb
        val existing = owners.indexOfFirst { it.id == ownerId }
        if (existing >= 0) {
            owners[existing] = Owner(ownerId, argb, swatches)
        } else {
            owners += Owner(ownerId, argb, swatches)
        }
        return currentArgb != before
    }

    /**
     * Un écran disparaît. Retirer un identifiant absent est sans effet : la
     * sortie de composition peut survenir deux fois, cela ne doit pas vider
     * la pile d'un autre écran.
     *
     * @return vrai si la couleur régnante a changé.
     */
    fun pop(ownerId: String): Boolean {
        val before = currentArgb
        val idx = owners.indexOfLast { it.id == ownerId }
        if (idx >= 0) owners.removeAt(idx)
        return currentArgb != before
    }

    fun clear() {
        owners.clear()
    }

    /**
     * Faut-il attendre avant d'appliquer [target] ?
     *
     * Règle : on amortit l'arrivée d'une couleur, jamais son retrait. Revenir
     * à l'écran précédent, ou à l'absence de couleur, s'applique tout de
     * suite ; sinon le retour en arrière traînerait une demi-seconde sur
     * l'affiche qu'on vient de quitter.
     */
    fun delayFor(current: Int?, target: Int?): Long = when {
        current == target -> 0L
        target == null -> 0L
        else -> settleMillis
    }

    companion object {
        /** Assez longue pour ne pas clignoter, assez courte pour ne pas sembler en retard. */
        const val DEFAULT_SETTLE_MILLIS = 450L
    }
}
