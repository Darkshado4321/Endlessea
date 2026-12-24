package dev.endlesssea.app.ui.components

import dev.endlesssea.app.ui.motion.motionReveal
import dev.endlesssea.app.ui.focus.esFocusMemoryItem
import dev.endlesssea.app.ui.focus.esFocusRing
import dev.endlesssea.app.ui.focus.esCenterLongPress
import dev.endlesssea.app.ui.focus.esMenuKeyLongPress
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import dev.endlesssea.app.EsImagePlaceholder
import dev.endlesssea.app.EsImages
import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * Carte média — quatre styles réglables depuis la page Interface :
 *
 *  * `portrait`: affiche verticale nette, note en pastille en bas à droite, titre dessous ;
 *  * `exotic`: carte bordée, ombre colorée (halo) et bandeau d'action vif ;
 *  * `minimal_exotic`: carte bordée, titre sur dégradé bas, sans bandeau coloré ;
 *  * `modern`: affiche pleine, titre en surimpression sur un dégradé sombre.
 *
 * L'arrondi suit le multiplicateur « Card Roundness » et l'appui joue une
 * animation d'échelle quand « Card Animation » est actif.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun MediaCard(
    item: SearchItemUi,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    /**
     * Style et spec explicites, quand l'écran les a déjà résolus (une seule
     * résolution par grille plutôt que par carte). Null = réglage global
     * courant via [UiTuning]: les appels existants honorent donc le même
     * style sans modification.
     */
    style: String? = null,
    spec: CardStyleSpec? = null,
    /**
     * Résolution unique de l'écran (tranche 2) : quand elle est fournie,
     * cette carte ne collecte aucun flow et ne parse rien — tout vient
     * de la grille. Null = chemin legacy ci-dessous, inchangé.
     */
    resolution: EsCardResolution? = null,
) {
    val legacy = resolution == null
    val tunedStyle = if (legacy) UiTuning.cardStyle.collectAsStateWithLifecycle().value else resolution!!.style
    // Collecté pour recomposer quand le réglage fin change, même si le
    // style, lui, ne bouge pas.
    val specJson = if (legacy) UiTuning.cardSpecJson.collectAsStateWithLifecycle().value else ""
    val config = dev.endlesssea.app.ui.config.LocalUiConfig.current
    val effectiveStyle = style ?: resolution?.style ?: spec?.preset
        ?: EsCardVariants.resolve(config.choices["card"], tunedStyle)
    val roundnessMult = if (legacy) UiTuning.roundness.collectAsStateWithLifecycle().value else resolution!!.roundnessMult
    val glowMult = if (legacy) UiTuning.glow.collectAsStateWithLifecycle().value else resolution!!.glowMult
    val animate = if (legacy) UiTuning.cardAnimation.collectAsStateWithLifecycle().value else resolution!!.animate
    val cardScale = if (legacy) UiTuning.cardScale.collectAsStateWithLifecycle().value else resolution!!.cardScale
    val motion = dev.endlesssea.app.ui.motion.LocalAppMotion.current

    // L'arrondi combine le reglage global et celui de la carte. Le
    // multiplicateur du prereglage vaut 1, donc le rendu est inchange tant
    // que l'utilisateur n'y touche pas.
    val resolvedSpec = spec ?: resolution?.spec ?: esCardSpecFor(effectiveStyle)
    val cardParams = resolution?.params ?: remember(config.params["card"], effectiveStyle, resolvedSpec) {
        EsCardParams.fromParams(config.params["card"].orEmpty(), effectiveStyle, resolvedSpec)
    }
    // Lu pour recomposer quand le niveau anti-spoiler change.
    UiTuning.spoilerLevel.collectAsStateWithLifecycle().value
    val spoilerActive = esSpoilerActive(item, cardParams)
    val displayTitle = if (spoilerActive) dev.endlesssea.app.i18n.t("Spoiler")
        else dev.endlesssea.app.i18n.t(item.title)
    val corner = (18.dp * roundnessMult.coerceIn(0f, 5f) * resolvedSpec.roundness)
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
    val cardSpec = resolvedSpec
    val cardWidth = (cardSpec.width * cardScale).dp
    // Aspect libre borné (params) : absent = hauteur du spec, inchangée.
    val posterHeight = if (cardParams.aspectOverride != null) {
        (cardSpec.width * cardScale / cardParams.aspectOverride).dp
    } else {
        (cardSpec.posterHeight * cardScale).dp
    }

    // Hauteur du bandeau sous l'affiche. Elle est fixe pour que toutes les
    // cellules d'une grille s'alignent, meme quand un titre tient sur une
    // ligne et le voisin sur deux.
    val captionHeight = cardSpec.captionHeight * cardScale
    val shape = RoundedCornerShape(corner)
    val accent = MaterialTheme.colorScheme.primary

    if (effectiveStyle in EsCardVariants.NEW) {
        EsVariantCard(
            item = item,
            resolution = (resolution ?: EsCardResolution(
                style = effectiveStyle, spec = cardSpec, params = cardParams,
                roundnessMult = roundnessMult, glowMult = glowMult,
                cardScale = cardScale, animate = animate,
                borderStrength = UiTuning.borders.value / 100f,
                offlineIds = DownloadedRegistry.ids.value,
            )).let { if (it.style == effectiveStyle) it else it.withStyle(effectiveStyle) },
            onClick = onClick,
            onLongClick = onLongClick,
            fixedWidthDp = cardSpec.width * cardScale,
            offline = if (legacy) item.id in DownloadedRegistry.ids.collectAsStateWithLifecycle().value
                else item.id in resolution!!.offlineIds,
        )
        return
    }

    if (effectiveStyle == "list") {
        MediaCardListRow(
            item = item, onClick = onClick, onLongClick = onLongClick, shape = shape,
            spec = cardSpec, spoilerActive = spoilerActive,
            offline = if (legacy) null else item.id in resolution!!.offlineIds,
            cardScaleOverride = if (legacy) null else cardScale,
        )
        return
    }

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (animate && motion.enabled && pressed) 0.975f else 1f,
        animationSpec = androidx.compose.animation.core.tween(motion.duration(140)),
        label = "cardPress",
    )

    // Hors-ligne résolu avant la racine : le libellé d'accessibilité unique
    // (spoiler-safe) le porte, comme le badge visuel plus bas.
    val offline = if (legacy) {
        DownloadedRegistry.ids.collectAsStateWithLifecycle().value.contains(item.id)
    } else {
        item.id in resolution!!.offlineIds
    }
    Column(
        modifier = Modifier
            .width(cardWidth)
            .motionReveal(item.id)
            .scale(scale)
            // ES-160/233 : focus D-pad visible + retour sur cette carte.
            .esFocusMemoryItem(item.id)
            .esFocusRing(corner.value)
            .esMenuKeyLongPress(onLongClick)
            .esCenterLongPress(onLongClick)
            .esCardSemantics(
                label = esCardAccessibilityLabel(item, spoilerActive, offline = offline),
                onClick = onClick,
                onLongClick = onLongClick,
            )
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
        if (effectiveStyle == "exotic" && glowMult > 0f) {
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
        val borderStrength = if (legacy) {
            UiTuning.borders.collectAsStateWithLifecycle().value / 100f
        } else {
            resolution!!.borderStrength
        }
        if (effectiveStyle == "exotic" || effectiveStyle == "minimal_exotic") {
            val bs = borderStrength
            if (bs > 0.01f) {
                poster = poster.border(BorderStroke(1.dp, accent.copy(alpha = 0.55f * bs)), shape)
            }
        }

        Box(poster) {
            val posterContext = androidx.compose.ui.platform.LocalContext.current
            val posterDensity = androidx.compose.ui.platform.LocalDensity.current.density
            val posterRequest = remember(item.posterUrl, cardWidth, posterHeight, posterDensity, specJson) {
                // Taille demandée = taille affichée × densité, bornée :
                // jamais un décodage pleine résolution pour une carte.
                val (reqW, reqH) = EsImages.boundedRequestSize(
                    cardWidth.value, posterHeight.value, posterDensity,
                )
                coil.request.ImageRequest.Builder(posterContext)
                    .data(EsImages.safeImageUrl(item.posterUrl))
                    .size(reqW, reqH)
                    .memoryCacheKey(
                        EsSurfaceLogic.imageMemoryCacheKey(item.posterUrl, reqW, reqH),
                    )
                    .crossfade(motion.duration(180))
                    .build()
            }
            // Chantier F : sans sous-composition, décorative (libellé carte).
            dev.endlesssea.app.EsBoundedImage(
                model = posterRequest,
                modifier = Modifier.fillMaxWidth().height(posterHeight),
            )

            // Langue et hors-ligne en haut à gauche : le titre et la note occupent le bas.
            // Overlays partagés avec CatalogPoster : même spec, même rendu
            // accueil / explore / recherche / bibliothèque (ES-050).
            if (spoilerActive) EsSpoilerOverlay()
            // Plan de badges par coin (ES-051) : défauts = placement actuel.
            EsCardBadgesOverlay(
                badges = cardParams.planBadges(esBadgeInput(item, offline), cardSpec),
                accent = accent,
            )
            CardProgressOverlay(spec = cardSpec, fraction = item.progress, accent = accent)

            // ---- Titre en surimpression (Modern / Minimal Exotic) + bandeau vif (Exotic)
            // « cover » n'affiche volontairement aucun titre : c'est tout son
            // interet, une planche d'affiches nues (mode CoverOnlyGrid
            // d'la référence).
            if (effectiveStyle != "portrait" && effectiveStyle != "cover") {
                val exoticFg = dev.endlesssea.app.ui.theme.contrastForeground(accent)
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(if (effectiveStyle == "exotic") 56.dp else 64.dp)
                        .background(
                            Brush.verticalGradient(
                                if (effectiveStyle == "exotic") {
                                    listOf(Color.Transparent, accent.copy(alpha = 0.94f))
                                } else {
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                                },
                            ),
                        ),
                ) {
                    Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(
                            displayTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (effectiveStyle == "exotic") exoticFg else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        item.subtitle?.takeIf { !spoilerActive && cardSpec.showSubtitle && effectiveStyle != "minimal_exotic" && it.length <= 24 }?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (effectiveStyle == "exotic") exoticFg.copy(alpha = 0.80f)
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
            val capTop = if (cardSpec.compact) 3.dp else 6.dp
            val capSide = if (cardSpec.compact) 1.dp else 2.dp
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(captionHeight.dp)
                    .padding(top = capTop, start = capSide, end = capSide),
            ) {
                Text(
                    displayTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = cardSpec.titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Petite pastille sombre lisible sur n'importe quelle affiche. */
@Composable
internal fun CardPill(text: String, modifier: Modifier = Modifier, accent: Color) {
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


/** Badge langue déduit des langues audio annoncées par la source. */
internal fun cardLangBadge(item: SearchItemUi): String? = when {
    item.audioLangs.any { it.equals("vf", ignoreCase = true) } -> "VF"
    item.audioLangs.any { it.equals("vostfr", ignoreCase = true) } -> "VOSTFR"
    else -> null
}

/**
 * Progression de lecture selon `spec.progress` (NONE/BAR/PILL/OUTSIDE).
 * OUTSIDE partage le rendu de BAR : un vrai placement sous l'affiche
 * demanderait de la place dans le bandeau à hauteur fixe.
 */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.CardProgressOverlay(
    spec: CardStyleSpec,
    fraction: Float?,
    accent: Color,
) {
    val f = fraction?.coerceIn(0f, 1f) ?: return
    if (f <= 0f || spec.progress == CardStyleSpec.Progress.NONE) return
    val track = Color.Black.copy(alpha = 0.55f)
    when (spec.progress) {
        CardStyleSpec.Progress.BAR, CardStyleSpec.Progress.OUTSIDE -> {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp)
                    .background(track),
            ) {
                Box(Modifier.fillMaxWidth(f).height(3.dp).background(accent))
            }
        }
        CardStyleSpec.Progress.PILL -> {
            Box(
                Modifier.align(Alignment.BottomStart)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(4.dp)).background(track)
                    .width(52.dp).height(5.dp),
            ) {
                Box(
                    Modifier.fillMaxWidth(f).height(5.dp)
                        .clip(RoundedCornerShape(4.dp)).background(accent),
                )
            }
        }
        CardStyleSpec.Progress.NONE -> Unit
    }
}

/**
 * Mode « Liste » : une rangee par titre, affiche miniature a gauche.
 *
 * §modes-affichage : transpose le mode `List` d'la référence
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
    spec: CardStyleSpec = CardStyleSpec.forPreset("list"),
    spoilerActive: Boolean = false,
    /** Null = lecture legacy du registre ; sinon valeur de la grille. */
    offline: Boolean? = null,
    cardScaleOverride: Float? = null,
) {
    val cardScale = cardScaleOverride ?: UiTuning.cardScale.collectAsStateWithLifecycle().value
    val posterW = (52f * cardScale).dp
    val posterH = (78f * cardScale).dp
    val isOffline = offline
        ?: DownloadedRegistry.ids.collectAsStateWithLifecycle().value.contains(item.id)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .motionReveal(item.id)
            .esFocusMemoryItem(item.id)
            .esFocusRing()
            .esMenuKeyLongPress(onLongClick)
            .esCenterLongPress(onLongClick)
            .esCardSemantics(
                label = esCardAccessibilityLabel(item, spoilerActive, offline = isOffline),
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 4.dp, vertical = if (spec.compact) 3.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(posterW)
                .height(posterH)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            val listContext = androidx.compose.ui.platform.LocalContext.current
            val listDensity = androidx.compose.ui.platform.LocalDensity.current.density
            val listRequest = remember(item.posterUrl, posterW, posterH, listDensity) {
                val (reqW, reqH) = EsImages.boundedRequestSize(
                    posterW.value, posterH.value, listDensity,
                )
                coil.request.ImageRequest.Builder(listContext)
                    .data(EsImages.safeImageUrl(item.posterUrl))
                    .size(reqW, reqH)
                    .memoryCacheKey(
                        EsSurfaceLogic.imageMemoryCacheKey(item.posterUrl, reqW, reqH),
                    )
                    .build()
            }
            dev.endlesssea.app.EsBoundedImage(
                model = listRequest,
                modifier = Modifier.fillMaxWidth().height(posterH),
            )
            if (spoilerActive) EsSpoilerOverlay()
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (spoilerActive) dev.endlesssea.app.i18n.t("Spoiler")
                else dev.endlesssea.app.i18n.t(item.title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = spec.titleLines,
                overflow = TextOverflow.Ellipsis,
            )
            val line = listOfNotNull(
                item.subtitle?.takeIf { !spoilerActive && spec.showSubtitle && it.isNotBlank() },
                cardLangBadge(item)?.takeIf { spec.showBadge },
                item.rating?.takeIf { spec.showScore }?.let { "%.1f".format(it) },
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
            val fraction = item.progress?.coerceIn(0f, 1f)
            if (fraction != null && fraction > 0f &&
                spec.progress != CardStyleSpec.Progress.NONE
            ) {
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Box(
                        Modifier.fillMaxWidth(fraction).height(3.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
        if (spec.showBadge && isOffline) {
            Text(
                dev.endlesssea.app.i18n.t("⤓"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 6.dp),
            )
        }
    }
}
