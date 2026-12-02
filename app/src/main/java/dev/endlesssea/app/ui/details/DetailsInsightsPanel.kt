package dev.endlesssea.app.ui.details

import androidx.compose.runtime.Composable

/**
 * Les notes locales et les fiches tracker ne s'affichent plus sur la fiche.
 * Les personnages viennent déjà de la source ; le suivi s'ouvre à part.
 */
@Composable
fun DetailsInsightsPanel(viewModel: DetailsViewModel, onPrivatePlay: () -> Unit, onSearch: (String) -> Unit) {
    // Conservé pour les appels existants. Rien n'est dessiné ici.
}
