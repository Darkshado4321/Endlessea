package dev.endlesssea.app.ui.components

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Source unique de la largeur d'une carte média.
 *
 * §largeurs-de-colonne : la largeur d'une carte était recalculée à la main
 * dans chaque écran, avec une constante différente à chaque fois — 104, 110,
 * 120, 130, 140. Ces nombres avaient été choisis à des moments différents et
 * ne correspondaient plus au style de carte choisi par l'utilisateur : passer
 * la carte en « Portrait net » (140 dp) dans une grille déclarée à 120 dp
 * faisait déborder les cellules, et le réglage d'échelle n'était honoré que
 * dans deux écrans sur huit.
 *
 * Désormais [MediaCard] et toutes les grilles lisent la même fonction, donc
 * une cellule de grille fait toujours exactement la largeur de la carte
 * qu'elle contient.
 */
object CardMetrics {

    /**
     * Largeur de référence d'une carte, à l'échelle 1, pour un style donné.
     * Le style « portrait » est plus large car il porte un bandeau de titre
     * sous l'affiche ; les styles à titre en surimpression sont plus étroits.
     */
    fun baseWidth(style: String): Float = when (style) {
        // Le mode liste occupe toute la largeur : une valeur superieure a la
        // largeur d'un telephone force GridCells.Adaptive a une seule colonne,
        // tout en laissant deux colonnes sur une tablette large.
        "list" -> 560f
        "portrait" -> 140f
        "exotic" -> 125f
        else -> 120f
    }

    /**
     * Largeur de colonne à passer à `GridCells.Adaptive`, pour le style et
     * l'échelle courants.
     *
     * @param compact réduit la largeur pour les écrans « calmes », qui
     *   assument une densité plus forte. Le style et l'échelle restent
     *   respectés : c'est une densité relative, pas une constante figée.
     */
    @Composable
    fun columnWidth(compact: Boolean = false): Dp {
        val style by UiTuning.cardStyle.collectAsStateWithLifecycle()
        val scale by UiTuning.cardScale.collectAsStateWithLifecycle()
        // §personnalisation : la cellule doit suivre la MEME largeur que la
        // carte. Sans cette lecture du reglage fin, regler la largeur de la
        // carte la ferait deborder de sa cellule — exactement le defaut que
        // ce fichier a ete cree pour corriger.
        val specJson by UiTuning.cardSpecJson.collectAsStateWithLifecycle()
        val width = remember(style, specJson) { UiTuning.cardSpecFor(style).width }
        val factor = if (compact) 0.86f else 1f
        return (width * scale * factor).dp
    }
}
