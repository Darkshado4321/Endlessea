package dev.endlesssea.app.refplus

/**
 * §chantier F (référence la référence, code lu :
 * `shared/src/commonMain/kotlin/SpaceMerge.kt` — fusion d'un espace ouvert
 * sur deux appareils : ce que chacun a changé depuis la base est gardé,
 * titre par titre et réglage par réglage, suppression respectée sauf si
 * l'autre a modifié entre-temps) — **fusion trois voies générique**.
 *
 * EndlessSea a `data/SyncLogic`; ce module fournit la brique manquante
 * pour les cas « même donnée modifiée des deux côtés » (bibliothèque,
 * listes personnelles, réglages par titre) : au lieu du dernier-écrivain-
 * gagne qui écrase le travail de l'autre appareil, on compare à la base
 * commune. Pur et générique, réutilisable par sync, backup-restauration
 * « fusion » et profils.
 */
object FusionTroisVoies {

    /**
     * Valeur scalaire fusionnée : si un seul côté a changé depuis [base],
     * c'est lui ; si les deux ont changé différemment, [mien] gagne (l'appareil
     * qui fusionne est celui que l'utilisateur a en main) — mais le conflit
     * est signalé par [fusionnerAvecConflit] si l'UI veut le montrer.
     */
    fun <T> fusionner(base: T, mien: T, leur: T): T = when {
        mien == base -> leur
        leur == base -> mien
        else -> mien
    }

    /** Résultat avec indication de conflit réel (deux changements différents). */
    data class Resultat<T>(val valeur: T, val conflit: Boolean)

    fun <T> fusionnerAvecConflit(base: T, mien: T, leur: T): Resultat<T> = Resultat(
        valeur = fusionner(base, mien, leur),
        conflit = mien != base && leur != base && mien != leur,
    )

    /**
     * Liste fusionnée élément par élément, identifiés par [cle]:
     *  - ajouté d'un côté → gardé ;
     *  - modifié d'un côté → sa version ;
     *  - supprimé d'un côté et inchangé de l'autre → supprimé ;
     *  - supprimé d'un côté mais **modifié** de l'autre → gardé (la
     *    modification prouve que l'élément servait encore) ;
     *  - modifié des deux côtés → [trancher] (défaut : le mien).
     *
     * Ordre : les nouveautés de l'autre d'abord (listes « plus récent
     * d'abord » usuelles), puis les miens dans mon ordre.
     */
    fun <T, K> fusionnerListe(
        base: List<T>,
        mienne: List<T>,
        leur: List<T>,
        cle: (T) -> K,
        trancher: (mien: T, leur: T) -> T = { mien, _ -> mien },
    ): List<T> {
        val baseParCle = base.associateBy(cle)
        val mienParCle = mienne.associateBy(cle)
        val leurParCle = leur.associateBy(cle)
        val resultat = LinkedHashMap<K, T>()

        // D'abord leurs éléments (nouveautés et modifications), dans leur ordre.
        for (element in leur) {
            val k = cle(element)
            val dansBase = baseParCle[k]
            val chezMoi = mienParCle[k]
            when {
                dansBase == null && chezMoi == null -> resultat[k] = element // ajouté chez eux
                dansBase == null && chezMoi != null ->
                    resultat[k] = if (chezMoi == element) element else trancher(chezMoi, element)
                chezMoi == null -> {
                    // Supprimé chez moi : gardé seulement s'ils l'ont modifié.
                    if (element != dansBase) resultat[k] = element
                }
                else -> resultat[k] = when {
                    chezMoi == dansBase -> element          // seul eux ont changé
                    element == dansBase -> chezMoi          // seul moi ai changé
                    chezMoi == element -> element           // même changement
                    else -> trancher(chezMoi, element)      // conflit
                }
            }
        }
        // Puis mes éléments absents de leur liste.
        for (element in mienne) {
            val k = cle(element)
            if (k in leurParCle || k in resultat) continue
            val dansBase = baseParCle[k]
            when {
                dansBase == null -> resultat[k] = element   // ajouté chez moi
                element != dansBase -> resultat[k] = element // supprimé chez eux, modifié chez moi
                else -> Unit                                 // supprimé chez eux, inchangé chez moi
            }
        }
        return resultat.values.toList()
    }

    /**
     * Carte de réglages fusionnée clé par clé (mêmes règles que les listes :
     * suppression respectée sauf modification en face).
     */
    fun <V> fusionnerCarte(
        base: Map<String, V>,
        mienne: Map<String, V>,
        leur: Map<String, V>,
    ): Map<String, V> {
        val cles = base.keys + mienne.keys + leur.keys
        val out = LinkedHashMap<String, V>()
        for (k in cles) {
            val b = base[k]; val m = mienne[k]; val l = leur[k]
            val valeur: V? = when {
                m == b -> l
                l == b -> m
                m == l -> m
                m == null -> l   // supprimé chez moi, modifié chez eux : gardé
                l == null -> m   // supprimé chez eux, modifié chez moi : gardé
                else -> m        // conflit : le mien
            }
            if (valeur != null) out[k] = valeur
        }
        return out
    }
}
