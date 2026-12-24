package dev.endlesssea.app.ui.config

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * §es-020 — diffusion de la config resolue dans l'arbre Compose.
 *
 * Fournie par MainActivity depuis [UiConfigRepository.resolved]. En
 * tranche 1, aucun rendu ne la consomme encore (mode invisible) : la
 * valeur par defaut ci-dessous est la resolution d'un document vide,
 * c'est-a-dire les defauts effectifs 2.0.29, pour qu'un composant qui
 * commencerait a la lire hors fournisseur ne change pas d'aspect.
 *
 * `staticCompositionLocalOf`: la config change rarement (reglage
 * explicite), invalider tout le sous-arbre a ce moment-la est le
 * comportement voulu et le moins couteux le reste du temps.
 */
val LocalUiConfig = staticCompositionLocalOf {
    UiConfigResolver.resolve(UiProfileDocument())
}
