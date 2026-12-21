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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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

    // L'arrondi combine le reglage global et celui de la carte. Le
    // multiplicateur du prereglage vaut 1, donc le rendu est inchange tant
    // que l'utilisateur n'y touche pas.
    val corner = (18.dp * roundnessMult.coerceIn(0f, 5f) * UiTuning.cardSpecFor(style).roundness)
        .coerceIn(0.dp, 48.dp)

    // §tailles-de-reference : chaque style a desormais SA largeur et SA
    // hauteur d'affiche, au lieu d'une largeur unique de 108 dp pour tous.
    // Nos cartes etaient nettement plus etroites que la reference, d'ou la
    // difference visible a l'oeil. Les valeurs ci-dessous sont celles d'un
    // telephone, a l'echelle 1 ; `cardScale` les multiplie ensuite.
    //
    // Le style « portrait » ne derive pas sa hauteur du rapport 2:3 : il a
    // une hauteur d'affiche propre, legerement plus courte, ce qui lui donne
    // sa silhouette particuliere. Les autres suivent bien le 2:3.
    // §personnalisation : ces nombres viennent desormais de CardStyleSpec,
    // qui part du prereglage et applique par-dessus les reglages de
    // l'utilisateur. Les prereglages reprennent les valeurs d'origine, donc
    // sans reglage l'affichage est strictement identique a l'ancien.
    val spec = UiTuning.cardSpecFor(style)
    val cardWidth = (spec.width * cardScale).dp
    val posterHeight = (spec.posterHeight * cardScale).dp

    // Hauteur du bandeau sous l'affiche. Elle est fixe pour que toutes les
    // cellules d'une grille s'alignent, meme quand un titre tient sur une
    // ligne et le voisin sur deux.
    val captionHeight = spec.captionHeight * cardScale
    val shape = RoundedCornerShape(corner)
    val accent = MaterialTheme.colorScheme.primary

    if (style == "list") {
        MediaCardListRow(item = item, onClick = onClick, onLongClick = onLongClick, shape = shape)
        return
    }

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
            // §personnalisation : « showBadge » commande ces pastilles. Le
            // champ etait lui aussi sans lecteur, donc l'utilisateur ne
            // pouvait pas obtenir une affiche nue meme en le decochant.
            if (spec.showBadge && (langBadge != null || offline)) {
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

            // ---- Note : le reglage fin decide de l'afficher et de son coin.
            // Ces deux champs existaient dans CardStyleSpec sans que rien ne
            // les lise : la note etait toujours visible, toujours en haut a
            // droite, quoi que l'utilisateur ait regle.
            if (spec.showScore && spec.scoreCorner != CardStyleSpec.Corner.NONE) {
                item.rating?.let { note ->
                    val corner = when (spec.scoreCorner) {
                        CardStyleSpec.Corner.TOP_START -> Alignment.TopStart
                        CardStyleSpec.Corner.TOP_END -> Alignment.TopEnd
                        CardStyleSpec.Corner.BOTTOM_START -> Alignment.BottomStart
                        CardStyleSpec.Corner.BOTTOM_END -> Alignment.BottomEnd
                        CardStyleSpec.Corner.NONE -> Alignment.TopEnd
                    }
                    Pill("%.1f".format(note), Modifier.align(corner).padding(6.dp), accent)
                }
            }

            // ---- Progression de lecture.
            // §personnalisation : CardStyleSpec.progress decrit quatre formes
            // depuis le debut (NONE, BAR, PILL, OUTSIDE), mais rien ne lisait
            // ce champ et aucune carte ne portait de progression : le reglage
            // ne pouvait avoir aucun effet. La barre se pose au bas de
            // l'affiche, au-dessus du degrade de titre, pour rester lisible
            // sur une image claire.
            val fraction = item.progress?.coerceIn(0f, 1f)
            if (fraction != null && fraction > 0f && spec.progress != CardStyleSpec.Progress.NONE) {
                val pisteCouleur = Color.Black.copy(alpha = 0.55f)
                when (spec.progress) {
                    CardStyleSpec.Progress.BAR, CardStyleSpec.Progress.OUTSIDE -> {
                        // OUTSIDE partage le rendu de BAR : un vrai placement
                        // sous l'affiche demanderait de la place dans le
                        // bandeau, qui a une hauteur fixe pour que la grille
                        // reste alignee. Plutot qu'une forme a moitie faite,
                        // les deux donnent la barre pleine largeur.
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(pisteCouleur),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(fraction)
                                    .height(3.dp)
                                    .background(accent),
                            )
                        }
                    }
                    CardStyleSpec.Progress.PILL -> {
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(pisteCouleur)
                                .width(52.dp)
                                .height(5.dp),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(fraction)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accent),
                            )
                        }
                    }
                    CardStyleSpec.Progress.NONE -> Unit
                }
            }

            // ---- Titre en surimpression (Modern / Minimal Exotic) + bandeau vif (Exotic)
            // « cover » n'affiche volontairement aucun titre : c'est tout son
            // interet, une planche d'affiches nues (mode CoverOnlyGrid
            // d'Aniyomi).
            if (style != "portrait" && style != "cover") {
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
                        item.subtitle?.takeIf { spec.showSubtitle && style != "minimal_exotic" && it.length <= 24 }?.let {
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

        // ---- Bandeau sous l'affiche, a hauteur fixe.
        // §tailles-de-reference : la hauteur ne depend plus de la longueur du
        // titre. Deux cartes voisines gardent donc exactement la meme hauteur
        // totale, et les rangees d'une grille cessent de se decaler.
        if (captionHeight > 0f) {
            // §personnalisation : « compact » resserre les marges du bandeau.
            // Le champ existait sans lecteur ; la densite reduite n'avait
            // donc aucun effet visible.
            val capTop = if (spec.compact) 3.dp else 6.dp
            val capSide = if (spec.compact) 1.dp else 2.dp
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(captionHeight.dp)
                    .padding(top = capTop, start = capSide, end = capSide),
            ) {
                Text(
                    dev.endlesssea.app.i18n.t(item.title),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = spec.titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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

/**
 * Mode « Liste » : une rangee par titre, affiche miniature a gauche.
 *
 * §modes-affichage : transpose le mode `List` d'Aniyomi
 * (`LibraryDisplayMode`). Il manquait a notre jeu de styles, qui ne
 * proposait que des grilles. Utile quand les titres sont longs : la grille
 * les tronque, la liste les montre en entier.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun MediaCardListRow(
    item: SearchItemUi,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    shape: androidx.compose.ui.graphics.Shape,
) {
    val cardScale by UiTuning.cardScale.collectAsState()
    val posterW = (52f * cardScale).dp
    val posterH = (78f * cardScale).dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .motionReveal(item.id)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(posterW)
                .height(posterH)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            coil.compose.SubcomposeAsyncImage(
                model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                    .data(EsImages.safeImageUrl(item.posterUrl))
                    .size(162, 234)
                    .memoryCacheKey(item.posterUrl)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(posterH),
            ) {
                when (painter.state) {
                    is coil.compose.AsyncImagePainter.State.Error ->
                        EsImagePlaceholder(
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth().height(posterH),
                        )
                    is coil.compose.AsyncImagePainter.State.Loading,
                    is coil.compose.AsyncImagePainter.State.Empty ->
                        EsImagePlaceholder(modifier = Modifier.fillMaxWidth().height(posterH))
                    else -> SubcomposeAsyncImageContent()
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                dev.endlesssea.app.i18n.t(item.title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val line = listOfNotNull(
                item.subtitle?.takeIf { it.isNotBlank() },
                item.rating?.let { "%.1f".format(it) },
            ).joinToString(" · ")
            if (line.isNotBlank()) {
                Text(
                    line,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (DownloadedRegistry.ids.collectAsState().value.contains(item.id)) {
            Text(
                dev.endlesssea.app.i18n.t("⤓"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 6.dp),
            )
        }
    }
}
