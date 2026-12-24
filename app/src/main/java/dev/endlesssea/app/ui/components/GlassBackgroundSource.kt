package dev.endlesssea.app.ui.components

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Source de l'arrière-plan du verre.
 *
 * §verre-dynamique : transposition de `GlassBackgroundSource.dart` de
 * la référence, qui résout le fond dans cet ordre précis :
 *
 *  1. l'image choisie par l'utilisateur, si elle existe ;
 *  2. sinon la bannière du média actuellement consulté ;
 *  3. sinon rien.
 *
 * la référence termine par une image de repli téléchargée depuis le web. On ne
 * reprend pas ce troisième niveau : il ferait dépendre l'arrière-plan de
 * l'application d'une URL distante que nous ne maîtrisons pas, et le fond
 * dégradé du thème fait très bien l'affaire quand il n'y a pas d'image.
 *
 * La bannière est publiée par l'écran de détails et volontairement
 * conservée après la sortie de la fiche, comme dans la référence : le fond reste
 * celui du dernier titre consulté au lieu de clignoter à chaque navigation.
 */
object GlassBackgroundSource {

    private val _currentBanner = MutableStateFlow<String?>(null)

    /** Bannière du dernier média consulté, ou null. */
    val currentBanner: StateFlow<String?> = _currentBanner

    /** Appelé par l'écran de détails quand une fiche s'affiche. */
    fun publishBanner(url: String?) {
        val clean = url?.trim()?.takeIf { it.isNotBlank() } ?: return
        if (_currentBanner.value != clean) _currentBanner.value = clean
    }

    /** Oublie la bannière retenue (changement de profil, réinitialisation). */
    fun clear() {
        _currentBanner.value = null
    }

    /**
     * Arrière-plan effectif.
     *
     * @param custom image choisie dans les réglages, prioritaire.
     * @param followBanner suivre la bannière du média courant à défaut.
     */
    fun resolve(custom: String?, followBanner: Boolean, banner: String?): String? {
        val chosen = custom?.trim()?.takeIf { it.isNotBlank() }
        if (chosen != null) return chosen
        if (!followBanner) return null
        return banner?.trim()?.takeIf { it.isNotBlank() }
    }
}
