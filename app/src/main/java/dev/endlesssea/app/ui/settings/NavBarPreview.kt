package dev.endlesssea.app.ui.settings

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Aperçu de la barre de navigation, fidèle aux réglages.
 *
 * L'aperçu précédent ne montrait **qu'un seul onglet**, une maison et un mot,
 * et ignorait le style choisi, la largeur, le flottement et la transparence.
 * Régler « pilule dynamique » ou « pilule flottante » ne changeait donc rien
 * à l'écran de réglage : il fallait quitter les réglages, regarder la vraie
 * barre, revenir. Autant dire deviner.
 *
 * Celui-ci affiche quatre onglets, avec l'onglet actif distingué comme dans
 * la vraie barre, et réagit à tous les réglages de la page.
 *
 * Ce n'est pas la barre réelle — la recopier entièrement créerait deux codes
 * à maintenir, et c'est ainsi que naissent les aperçus qui mentent. C'est une
 * maquette qui applique les **mêmes** valeurs de réglage.
 */
@Composable
internal fun NavBarPreview(
    style: String,
    labelMode: String,
    scale: Float,
    lift: Int,
    wide: Boolean,
    floating: Boolean,
    hidden: Boolean,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf("⌂" to "Accueil", "⌕" to "Recherche", "☰" to "Biblio", "⚙" to "Réglages")
    val activeIndex = 0

    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(top = 14.dp, bottom = (lift.coerceIn(0, 64)).dp, start = 8.dp, end = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (hidden) {
            Text(
                dev.endlesssea.app.i18n.t("Barre masquée — elle réapparaît en faisant défiler vers le haut"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Box
        }

        // « Pilule flottante » occupe 85 % de la largeur ; les autres styles
        // prennent toute la largeur, sauf si « barre plus large » est actif.
        val widthFraction = when {
            style == "reference" -> 0.85f
            wide -> 1f
            else -> 0.92f
        }

        Row(
            Modifier
                .fillMaxWidth(widthFraction)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(if (floating) 24.dp else 12.dp))
                .background(
                    if (floating) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.surface,
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, (glyph, label) ->
                val active = index == activeIndex
                // « classic » : chaque onglet garde son libellé selon le mode.
                // « dynamic » et « reference » : seul l'actif porte le sien,
                // les autres restent en icone — c'est tout leur principe.
                val showLabel = when (labelMode) {
                    "none" -> false
                    "all" -> style == "classic" || active
                    else -> active
                }
                val activeWidth by animateDpAsState(
                    targetValue = if (active && style != "classic") 94.dp else 0.dp,
                    label = "navPreviewActiveWidth",
                )
                Row(
                    Modifier
                        .then(if (active && style != "classic") Modifier.width(activeWidth) else Modifier)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.26f)
                            else Color.Transparent,
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        glyph,
                        color = if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    )
                    if (showLabel) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            dev.endlesssea.app.i18n.t(label),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Phrase expliquant, en clair, ce que le style sélectionné change. */
internal fun navBarStyleExplanation(style: String): String = when (style) {
    "dynamic" -> "L'onglet actif s'étire pour afficher son libellé ; les autres restent en icône."
    "reference" -> "Barre étroite centrée sur 85 % de la largeur, onglet actif nettement élargi."
    else -> "Chaque onglet garde son icône et son libellé, selon le réglage des lettres."
}

/** Hauteur de respiration sous l'aperçu, pour que le décalage se voie. */
@Composable
internal fun NavBarPreviewSpacer() {
    Column { Spacer(Modifier.height(4.dp)) }
}
