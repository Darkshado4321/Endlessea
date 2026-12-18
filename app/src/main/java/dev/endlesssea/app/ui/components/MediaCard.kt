package dev.endlesssea.app.ui.components

import dev.endlesssea.app.ui.motion.motionReveal
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImageContent
import dev.endlesssea.app.EsImagePlaceholder
import dev.endlesssea.app.EsImages
import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * Carte média — quatre styles réglables depuis la page Interface :
 *
 *  * `portrait`       : affiche verticale nette, note en pastille en bas à droite, titre dessous ;
 *  * `exotic`         : carte bordée, ombre colorée (halo) et bandeau d'action vif ;
 *  * `minimal_exotic` : carte bordée, titre sur dégradé bas, sans bandeau coloré ;
 *  * `modern`         : affiche pleine, titre en surimpression sur un dégradé sombre.
 *
 * L'arrondi suit le multiplicateur « Card Roundness » et l'appui joue une
 * animation d'échelle quand « Card Animation » est actif.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun MediaCard(item: SearchItemUi, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val style by UiTuning.cardStyle.collectAsState()
    val roundnessMult by UiTuning.roundness.collectAsState()
    val glowMult by UiTuning.glow.collectAsState()
    val animate by UiTuning.cardAnimation.collectAsState()
    val cardScale by UiTuning.cardScale.collectAsState()
    val motion = dev.endlesssea.app.ui.motion.LocalAppMotion.current

    val corner = (18.dp * roundnessMult.coerceIn(0f, 5f)).coerceIn(0.dp, 48.dp)
    // §etude-anymex-dartotsu : l'affiche garde un rapport 2:3 (hauteur = 1,5 x
    // largeur), comme le `aspect` explicite de la carte de Dartotsu. Avant,
    // la largeur suivait `cardScale` mais la hauteur restait figee a 156 dp :
    // l'affiche s'ecrasait ou s'etirait des que l'utilisateur changeait la
    // taille des cartes.
    val cardWidth = (108f * cardScale).dp
    val posterHeight = cardWidth * 1.5f
    val shape = RoundedCornerShape(corner)
    val accent = MaterialTheme.colorScheme.primary

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (animate && motion.enabled && pressed) 0.975f else 1f,
        animationSpec = androidx.compose.animation.core.tween(motion.duration(140)),
        label = "cardPress",
    )

    Column(
        modifier = Modifier
            .width(cardWidth)
            .motionReveal(item.id)
            .scale(scale)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        var poster = Modifier
            .fillMaxWidth()
            .height(posterHeight)
        if (style == "exotic" && glowMult > 0f) {
            poster = poster.shadow(
                elevation = (6.dp * glowMult).coerceAtMost(24.dp),
                shape = shape,
                ambientColor = accent,
                spotColor = accent,
            )
        }
        poster = poster
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
        // §bordures : liseré d'affiche proportionnel au réglage global
        val borderStrength = UiTuning.borders.collectAsState().value / 100f
        if (style == "exotic" || style == "minimal_exotic") {
            val bs = borderStrength
            if (bs > 0.01f) {
                poster = poster.border(BorderStroke(1.dp, accent.copy(alpha = 0.55f * bs)), shape)
            }
        }

        Box(poster) {
            coil.compose.SubcomposeAsyncImage(
                // §4 : URL purgée (null → placeholder bleu, jamais de plantage) + crop
                model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                    .data(EsImages.safeImageUrl(item.posterUrl))
                    .size(324, 468)
                    .memoryCacheKey(item.posterUrl)
                    .crossfade(motion.duration(180))
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(posterHeight),
            ) {
                when (painter.state) {
                    is coil.compose.AsyncImagePainter.State.Error ->
                        // §couleurs (conversation 3) : l'erreur prend la couleur
                        // d'erreur du thème, le chargement celle de l'accent.
                        EsImagePlaceholder(
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth().height(posterHeight),
                        )
                    is coil.compose.AsyncImagePainter.State.Loading,
                    is coil.compose.AsyncImagePainter.State.Empty ->
                        EsImagePlaceholder(modifier = Modifier.fillMaxWidth().height(posterHeight))
                    else -> SubcomposeAsyncImageContent()
                }
            }

            // Langue et hors-ligne en haut à gauche : le titre et la note occupent le bas.
            val langBadge = when {
                item.audioLangs.any { it.equals("vf", ignoreCase = true) } -> "VF"
                item.audioLangs.any { it.equals("vostfr", ignoreCase = true) } -> "VOSTFR"
                else -> null
            }
            val offline = DownloadedRegistry.ids.collectAsState().value.contains(item.id)
            if (langBadge != null || offline) {
                androidx.compose.foundation.layout.Column(
                    Modifier.align(Alignment.TopStart).padding(6.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
                ) {
                    if (langBadge != null) Pill(langBadge, Modifier, accent)
                    if (offline) {
                        val offlineBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f)
                        val offlineFg = dev.endlesssea.app.ui.theme.contrastForeground(offlineBg)
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(offlineBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                dev.endlesssea.app.i18n.t("⤓ ") + dev.endlesssea.app.i18n.t("Hors ligne"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = offlineFg,
                            )
                        }
                    }
                }
            }

            // ---- Note : pastille en bas à droite pour le style portrait, en haut à droite sinon
            item.rating?.let { note ->
                Pill("%.1f".format(note), Modifier.align(Alignment.TopEnd).padding(6.dp), accent)
            }

            // ---- Titre en surimpression (Modern / Minimal Exotic) + bandeau vif (Exotic)
            if (style != "portrait") {
                val exoticFg = dev.endlesssea.app.ui.theme.contrastForeground(accent)
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(if (style == "exotic") 56.dp else 64.dp)
                        .background(
                            Brush.verticalGradient(
                                if (style == "exotic") {
                                    listOf(Color.Transparent, accent.copy(alpha = 0.94f))
                                } else {
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                                },
                            ),
                        ),
                ) {
                    Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(
                            dev.endlesssea.app.i18n.t(item.title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (style == "exotic") exoticFg else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        item.subtitle?.takeIf { style != "minimal_exotic" && it.length <= 24 }?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (style == "exotic") exoticFg.copy(alpha = 0.80f)
                                else Color.White.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // ---- Style portrait : titre sobre sous l'affiche
        if (style == "portrait") {
            Text(
                dev.endlesssea.app.i18n.t(item.title),
                modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Petite pastille sombre lisible sur n'importe quelle affiche. */
@Composable
private fun Pill(text: String, modifier: Modifier = Modifier, accent: Color) {
    val pillBg = Color(0xCC0A0D16)
    val textColor = dev.endlesssea.app.ui.theme.ensureContrast(accent, pillBg, minRatio = 4.5)
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(pillBg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = textColor,
        )
    }
}
