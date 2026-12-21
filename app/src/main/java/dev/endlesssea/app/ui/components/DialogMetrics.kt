package dev.endlesssea.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Hauteur maximale du contenu d'une boîte de dialogue.
 *
 * Le défaut corrigé : une vingtaine d'écrans plafonnaient leur contenu
 * avec une valeur écrite en dur — `heightIn(max = 680.dp)` pour la boîte
 * de style des sous-titres, 560 pour l'accueil, 520 pour la fiche. Ces
 * nombres ont été choisis sur un téléphone tenu verticalement.
 *
 * Ils cassent dans deux situations courantes :
 *
 * - **en paysage**, où la hauteur utile d'un téléphone descend souvent
 *   sous 400 dp : un plafond de 680 dp n'en est plus un, la boîte occupe
 *   tout l'écran et **ses boutons sortent par le bas**. L'utilisateur voit
 *   un dialogue qu'il ne peut ni valider ni annuler ;
 * - avec une **grande taille de police système**, qui gonfle le titre et
 *   les boutons sans que le plafond du contenu en tienne compte.
 *
 * La règle ici : on garde la valeur souhaitée comme plafond *maximal*,
 * mais jamais au-delà de ce que l'écran peut réellement afficher une fois
 * réservée la place du titre, des boutons et des encoches.
 */
object DialogMetrics {

    /**
     * Place réservée au titre, aux boutons et aux marges système.
     *
     * Volontairement généreuse : une boîte un peu plus courte que
     * nécessaire reste utilisable, une boîte dont le bouton « Valider »
     * est hors écran ne l'est pas.
     */
    const val RESERVED_DP = 180

    /**
     * Plancher. En dessous, mieux vaut un contenu serré mais défilant
     * qu'un contenu réduit à néant : tous ces appels sont déjà associés à
     * un défilement.
     */
    const val MIN_CONTENT_DP = 140

    /** Calcul pur, pour être vérifiable sans écran. */
    fun contentMaxHeightDp(screenHeightDp: Int, preferredDp: Int): Int {
        val disponible = screenHeightDp - RESERVED_DP
        return preferredDp.coerceAtMost(disponible).coerceAtLeast(MIN_CONTENT_DP)
    }
}

/**
 * Plafond de contenu adapté à l'écran courant.
 *
 * @param preferred valeur souhaitée sur un grand écran — celle qui était
 *   écrite en dur auparavant.
 */
@Composable
fun dialogContentMaxHeight(preferred: Dp): Dp {
    val hauteurEcran = LocalConfiguration.current.screenHeightDp
    return DialogMetrics.contentMaxHeightDp(hauteurEcran, preferred.value.toInt()).dp
}
