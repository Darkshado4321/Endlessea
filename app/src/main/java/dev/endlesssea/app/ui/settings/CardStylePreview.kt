package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.ui.components.CardStyleSpec

/**
 * §personnalisation — aperçu en direct d'une carte, dans les réglages.
 *
 * Sans lui, régler une carte consistait à déplacer un curseur « Hauteur de
 * l'affiche », quitter les réglages, regarder la grille, revenir. Cinq
 * champs sur douze n'avaient d'ailleurs aucun contrôle du tout.
 *
 * L'aperçu **ne réutilise pas** `MediaCard` à dessein : celle-ci lit le
 * style enregistré dans `UiTuning`, donc elle montrerait l'état déjà
 * sauvegardé et non le réglage en cours de manipulation. Il redessine donc
 * une miniature à partir du seul [spec] reçu. La contrepartie est connue :
 * c'est une imitation, elle doit rester simple et ne pas prétendre être le
 * rendu exact — elle répond à « quelle silhouette », pas à « quel pixel ».
 */
@Composable
internal fun CardStylePreview(spec: CardStyleSpec, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val s = spec.sanitized()
    // L'aperçu est borné pour tenir dans la page de réglages, même quand
    // l'utilisateur pousse la largeur à 640 dp (style « liste »).
    val facteur = (160f / s.width).coerceAtMost(1f)
    val largeur = (s.width * facteur).dp
    val hauteurAffiche = (s.posterHeight * facteur).dp
    val hauteurBandeau = (s.captionHeight * facteur).dp
    val arrondi = (18f * s.roundness * facteur).coerceIn(0f, 24f).dp

    Column(modifier.testTag("card_style_preview"), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.width(largeur)) {
            Box(
                Modifier
                    .width(largeur)
                    .height(hauteurAffiche)
                    .clip(RoundedCornerShape(arrondi))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceVariant,
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            ),
                        ),
                    ),
            ) {
                if (s.showBadge) {
                    Pastille("VF", Modifier.align(Alignment.TopStart).padding(4.dp), accent)
                }
                if (s.showScore && s.scoreCorner != CardStyleSpec.Corner.NONE) {
                    val coin = when (s.scoreCorner) {
                        CardStyleSpec.Corner.TOP_START -> Alignment.TopStart
                        CardStyleSpec.Corner.TOP_END -> Alignment.TopEnd
                        CardStyleSpec.Corner.BOTTOM_START -> Alignment.BottomStart
                        CardStyleSpec.Corner.BOTTOM_END -> Alignment.BottomEnd
                        CardStyleSpec.Corner.NONE -> Alignment.TopEnd
                    }
                    Pastille("8.4", Modifier.align(coin).padding(4.dp), accent)
                }
                when (s.progress) {
                    CardStyleSpec.Progress.BAR, CardStyleSpec.Progress.OUTSIDE ->
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Color.Black.copy(alpha = 0.55f)),
                        ) {
                            Box(Modifier.fillMaxWidth(0.45f).height(3.dp).background(accent))
                        }
                    CardStyleSpec.Progress.PILL ->
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .width(40.dp)
                                .height(4.dp),
                        ) {
                            Box(Modifier.fillMaxWidth(0.45f).height(4.dp).background(accent))
                        }
                    CardStyleSpec.Progress.NONE -> Unit
                }
            }
            if (hauteurBandeau > 0.dp) {
                Column(
                    Modifier.width(largeur).height(hauteurBandeau).padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        "Titre d'exemple assez long pour deux lignes",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = s.titleLines,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    if (s.showSubtitle) {
                        Text(
                            "2024 · Animé",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Text(
            "Aperçu — ${s.width.toInt()} × ${s.totalHeight.toInt()} dp" +
                if (s.compact) " · dense" else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun Pastille(texte: String, modifier: Modifier, accent: Color) {
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.92f))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    ) {
        Text(
            texte,
            style = MaterialTheme.typography.labelSmall,
            color = dev.endlesssea.app.ui.theme.contrastForeground(accent),
        )
    }
}

/** Libellé court de chaque forme de progression, pour les puces de réglage. */
internal fun progressLabel(p: CardStyleSpec.Progress): String = when (p) {
    CardStyleSpec.Progress.NONE -> "Aucune"
    CardStyleSpec.Progress.BAR -> "Barre"
    CardStyleSpec.Progress.PILL -> "Pastille"
    CardStyleSpec.Progress.OUTSIDE -> "Sous l'affiche"
}

/** Libellé court de chaque coin, pour les puces de réglage. */
internal fun cornerLabel(c: CardStyleSpec.Corner): String = when (c) {
    CardStyleSpec.Corner.TOP_START -> "Haut gauche"
    CardStyleSpec.Corner.TOP_END -> "Haut droite"
    CardStyleSpec.Corner.BOTTOM_START -> "Bas gauche"
    CardStyleSpec.Corner.BOTTOM_END -> "Bas droite"
    CardStyleSpec.Corner.NONE -> "Masquée"
}
