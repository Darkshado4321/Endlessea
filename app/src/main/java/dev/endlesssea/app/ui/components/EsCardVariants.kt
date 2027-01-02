package dev.endlesssea.app.ui.components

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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.EsImagePlaceholder
import dev.endlesssea.app.EsImages
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.motion.motionReveal
import dev.endlesssea.app.ui.focus.esFocusMemoryItem
import dev.endlesssea.app.ui.focus.esFocusRing
import dev.endlesssea.app.ui.focus.esCenterLongPress
import dev.endlesssea.app.ui.focus.esMenuKeyLongPress
import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * §es-052 (tranche 2) — rendu des cinq nouvelles variantes de carte.
 * Compositions originales inspirées des références (références,
 * références) sans reprendre leurs assets ni leur code.
 *
 * Aucun flow n'est collecté ici : tout vient de [EsCardResolution],
 * résolue une fois par grille. Images bornées à la taille affichée.
 */

/** Entrée badges d'un item, à partir des seules données déjà présentes. */
internal fun esBadgeInput(item: SearchItemUi, offline: Boolean): EsBadgeInput = EsBadgeInput(
    rating = item.rating,
    statusLabel = item.statusLabel,
    remainingCount = item.remainingCount,
    sourceName = item.sourceName.takeIf { it.isNotBlank() },
    languageLabel = cardLangBadge(item),
    offline = offline,
    unseenCount = item.unseenCount,
    // §tranche14-O : disponibilité sans doublon avec le badge hors-ligne.
    availabilityLabel = if (offline) {
        null
    } else {
        when (dev.endlesssea.app.ui.plus.availabilityOf(
            offline = false,
            inLibrary = item.addedAt != null,
            progress = item.progress,
            unseenCount = item.unseenCount,
            sourceHealthy = null,
        )) {
            dev.endlesssea.app.ui.plus.AvailabilityState.IN_PROGRESS -> "En cours"
            dev.endlesssea.app.ui.plus.AvailabilityState.UNSEEN -> "À voir"
            dev.endlesssea.app.ui.plus.AvailabilityState.IN_LIBRARY -> "Bibliothèque"
            else -> null
        }
    },
)

/** Vrai si l'anti-spoiler doit masquer cet item. */
internal fun esSpoilerActive(item: SearchItemUi, params: EsCardParams): Boolean {
    if (params.antiSpoiler && item.spoiler) return true
    // §chantier-L/J : bouclier gradué opt-in (OFF = comportement historique).
    val level = runCatching {
        dev.endlesssea.app.inedit.SpoilerLevel.valueOf(UiTuning.spoilerLevel.value)
    }.getOrDefault(dev.endlesssea.app.inedit.SpoilerLevel.OFF)
    if (level == dev.endlesssea.app.inedit.SpoilerLevel.OFF) return false
    return dev.endlesssea.app.inedit.SpoilerShield.decide(
        level = level,
        field = dev.endlesssea.app.inedit.SpoilerField.POSTER,
        ctx = dev.endlesssea.app.inedit.SpoilerContext(markedSpoiler = item.spoiler),
    ) != dev.endlesssea.app.inedit.SpoilerDecision.SHOW
}

/**
 * Badges regroupés par coin, piles conservant l'ordre du plan.
 * Reproduit le placement legacy : langue + hors-ligne en pile haut-gauche
 * (padding 6 dp, écart 4 dp), note seule à son coin.
 */
@Composable
internal fun BoxScope.EsCardBadgesOverlay(badges: List<EsBadge>, accent: Color) {
    if (badges.isEmpty()) return
    for ((corner, pile) in badges.groupBy { it.corner }) {
        val alignment = when (corner) {
            EsCorner.TOP_START -> Alignment.TopStart
            EsCorner.TOP_END -> Alignment.TopEnd
            EsCorner.BOTTOM_START -> Alignment.BottomStart
            EsCorner.BOTTOM_END -> Alignment.BottomEnd
            EsCorner.NONE -> continue
        }
        Column(
            Modifier.align(alignment).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = if (corner == EsCorner.TOP_END || corner == EsCorner.BOTTOM_END) {
                Alignment.End
            } else {
                Alignment.Start
            },
        ) {
            pile.forEach { badge ->
                if (badge.kind == EsBadgeKind.OFFLINE) {
                    val bg = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f)
                    val fg = dev.endlesssea.app.ui.theme.contrastForeground(bg)
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            t("⤓ ") + t(badge.text),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = fg,
                            maxLines = 1,
                        )
                    }
                } else {
                    CardPill(t(badge.text), Modifier, accent)
                }
            }
        }
    }
}

/** Voile anti-spoiler : opaque, sans flou plein écran ni coût GPU. */
@Composable
internal fun BoxScope.EsSpoilerOverlay() {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            t("Spoiler"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Affiche bornée (requête Coil à la taille affichée × densité). */
@Composable
internal fun EsCardPosterImage(
    url: String?,
    title: String,
    widthDp: Float,
    heightDp: Float,
    modifier: Modifier = Modifier,
    videoPoster: Boolean = false,
) {
    if (videoPoster && url != null) {
        dev.endlesssea.app.ui.local.LocalVideoThumbnail(url, 0L, modifier)
        return
    }
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val request = remember(url, widthDp, heightDp, density) {
        val (reqW, reqH) = EsImages.boundedRequestSize(widthDp, heightDp, density)
        coil.request.ImageRequest.Builder(context)
            .data(EsImages.safeImageUrl(url))
            .size(reqW, reqH)
            .memoryCacheKey(EsSurfaceLogic.imageMemoryCacheKey(url, reqW, reqH))
            .build()
    }
    dev.endlesssea.app.EsBoundedImage(model = request, modifier = modifier)
}

private fun esMetaLine(item: SearchItemUi, caption: String?, originLabel: String?): String =
    listOfNotNull(
        caption?.takeIf { it.isNotBlank() },
        item.year?.toString(),
        item.type?.name?.lowercase()?.replaceFirstChar { it.uppercase() },
        item.statusLabel?.takeIf { it.isNotBlank() },
        originLabel?.takeIf { it.isNotBlank() },
    ).distinct().joinToString(" · ")

/**
 * Carte d'une nouvelle variante. [fixedWidthDp] non nul = rangée
 * (MediaCard), null = cellule de grille pleine largeur (CatalogPoster).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EsVariantCard(
    item: SearchItemUi,
    resolution: EsCardResolution,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    fixedWidthDp: Float? = null,
    caption: String? = null,
    originLabel: String? = null,
    offline: Boolean = false,
    videoPoster: Boolean = false,
) {
    val spec = resolution.spec
    val params = resolution.params
    val accent = MaterialTheme.colorScheme.primary
    val corner = (18.dp * resolution.roundnessMult.coerceIn(0f, 5f) * spec.roundness)
        .coerceIn(0.dp, 48.dp)
    val shape = RoundedCornerShape(corner)
    val scale = resolution.cardScale
    val spoiler = esSpoilerActive(item, params)
    val displayTitle = if (spoiler) t("Spoiler") else t(item.title)
    val badges = params.planBadges(esBadgeInput(item, offline), spec)
    val motion = dev.endlesssea.app.ui.motion.LocalAppMotion.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (resolution.animate && motion.enabled && pressed) 0.975f else 1f,
        animationSpec = androidx.compose.animation.core.tween(motion.duration(140)),
        label = "esCardPress",
    )
    val root = Modifier
        .then(if (fixedWidthDp != null) Modifier.width(fixedWidthDp.dp) else Modifier.fillMaxWidth())
        .motionReveal(item.id)
        .scale(pressScale)
        .esFocusMemoryItem(item.id)
        .esFocusRing(corner.value)
        .esMenuKeyLongPress(onLongClick)
        .esCenterLongPress(onLongClick)
        .esCardSemantics(
            label = esCardAccessibilityLabel(
                item, spoiler,
                offline = offline, caption = caption, originLabel = originLabel,
            ),
            onClick = onClick,
            onLongClick = onLongClick,
        )
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
        )

    when (resolution.style) {
        "landscape_rich" -> {
            val aspect = EsCardParams.boundedAspect(params.aspectOverride, 16f / 9f)
            Column(root) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(aspect)
                        .clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    EsCardPosterImage(
                        url = item.bannerUrl ?: item.posterUrl,
                        title = item.title,
                        widthDp = spec.width * scale,
                        heightDp = spec.width * scale / aspect,
                        modifier = Modifier.fillMaxSize(),
                        videoPoster = videoPoster,
                    )
                    if (spoiler) EsSpoilerOverlay()
                    EsCardBadgesOverlay(badges, accent)
                    CardProgressOverlay(spec = spec, fraction = item.progress, accent = accent)
                }
                Row(
                    Modifier.fillMaxWidth().height((spec.captionHeight * scale).dp)
                        .padding(top = 6.dp, start = 2.dp, end = 2.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            displayTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = spec.titleLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = esMetaLine(item, if (spoiler) null else caption ?: item.subtitle, originLabel)
                        if (meta.isNotBlank() && spec.showSubtitle) {
                            Text(
                                t(meta),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    item.rating?.takeIf { spec.showScore }?.let { note ->
                        Text(
                            "%.1f".format(note),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }

        "dense_library" -> {
            val aspect = EsCardParams.boundedAspect(params.aspectOverride, spec.posterAspect)
            Column(root) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(aspect)
                        .clip(RoundedCornerShape((corner.value * 0.6f).dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    EsCardPosterImage(
                        url = item.posterUrl, title = item.title,
                        widthDp = spec.width * scale,
                        heightDp = spec.width * scale / aspect,
                        modifier = Modifier.fillMaxSize(),
                        videoPoster = videoPoster,
                    )
                    if (spoiler) EsSpoilerOverlay()
                    EsCardBadgesOverlay(badges, accent)
                    CardProgressOverlay(spec = spec, fraction = item.progress, accent = accent)
                }
                Box(
                    Modifier.fillMaxWidth().height((spec.captionHeight * scale).dp)
                        .padding(top = 3.dp, start = 1.dp, end = 1.dp),
                ) {
                    Column {
                        Text(
                            displayTitle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(
                            item.year?.toString(),
                            originLabel?.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                t(meta),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        "m3_expressive" -> {
            val aspect = EsCardParams.boundedAspect(params.aspectOverride, spec.posterAspect)
            val bigShape = RoundedCornerShape((corner.value + 10f).coerceAtMost(48f).dp)
            Column(
                root.clip(bigShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(aspect)
                        .clip(bigShape).background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    EsCardPosterImage(
                        url = item.posterUrl, title = item.title,
                        widthDp = spec.width * scale,
                        heightDp = spec.width * scale / aspect,
                        modifier = Modifier.fillMaxSize(),
                        videoPoster = videoPoster,
                    )
                    if (spoiler) EsSpoilerOverlay()
                    EsCardBadgesOverlay(badges, accent)
                    CardProgressOverlay(spec = spec, fraction = item.progress, accent = accent)
                }
                Column(
                    Modifier.fillMaxWidth().height((spec.captionHeight * scale).dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        displayTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = spec.titleLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = esMetaLine(item, if (spoiler) null else caption ?: item.subtitle, originLabel)
                    if (meta.isNotBlank() && spec.showSubtitle) {
                        Text(
                            t(meta),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        "glass" -> {
            val aspect = EsCardParams.boundedAspect(params.aspectOverride, spec.posterAspect)
            // §refonte-UI : verre vrai — fond translucide (givre) qui laisse
            // le poster transparaître, bordure lumineuse type rebord de verre
            // (au lieu d'une surface opaque qui ressemblait à une carte).
            val glassTint = Color.White.copy(alpha = 0.13f)
            val glassEdge = Color.White.copy(alpha = 0.55f)
            Box(
                root.aspectRatio(aspect).clip(shape)
                    .background(glassTint)
                    .border(
                        BorderStroke(
                            1.dp,
                            glassEdge.copy(
                                alpha = 0.4f * resolution.borderStrength.coerceIn(0f, 1f) + 0.25f,
                            ),
                        ),
                        shape,
                    ),
            ) {
                EsCardPosterImage(
                    url = item.posterUrl, title = item.title,
                    widthDp = spec.width * scale,
                    heightDp = spec.width * scale / aspect,
                    modifier = Modifier.fillMaxSize(),
                    videoPoster = videoPoster,
                )
                // Dégradé bas léger : lisibilité sans flou permanent.
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(96.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)),
                            ),
                        ),
                )
                if (spoiler) EsSpoilerOverlay()
                EsCardBadgesOverlay(badges, accent)
                CardProgressOverlay(spec = spec, fraction = item.progress, accent = accent)
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth().padding(8.dp),
                    shape = RoundedCornerShape((corner.value * 0.7f).dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.30f),
                    ),
                ) {
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Text(
                            displayTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = spec.titleLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = esMetaLine(item, if (spoiler) null else caption ?: item.subtitle, originLabel)
                        if (meta.isNotBlank() && spec.showSubtitle) {
                            Text(
                                t(meta),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        "poster_meta" -> {
            val rowHeight = (spec.posterHeight * scale).dp
            val posterW = 100f * scale
            Row(
                root.height(rowHeight).clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.width(posterW.dp).fillMaxHeight()
                        .clip(RoundedCornerShape((corner.value * 0.7f).dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    EsCardPosterImage(
                        url = item.posterUrl, title = item.title,
                        widthDp = posterW, heightDp = spec.posterHeight * scale,
                        modifier = Modifier.fillMaxSize(),
                        videoPoster = videoPoster,
                    )
                    if (spoiler) EsSpoilerOverlay()
                    EsCardBadgesOverlay(badges, accent)
                }
                Spacer(Modifier.width(12.dp))
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = spec.titleLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = esMetaLine(item, if (spoiler) null else caption ?: item.subtitle, originLabel)
                    if (meta.isNotBlank()) {
                        Text(
                            t(meta),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (item.genres.isNotEmpty()) {
                        Text(
                            item.genres.take(3).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val extra = listOfNotNull(
                        item.statusLabel?.takeIf { it.isNotBlank() },
                        item.sourceName.takeIf { it.isNotBlank() },
                        item.unseenCount?.takeIf { it > 0 }
                            ?.let { if (it == 1) "1 non vu" else "$it non vus" },
                    ).distinct().joinToString(" · ")
                    if (extra.isNotBlank()) {
                        Text(
                            t(extra),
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
                        Spacer(Modifier.height(2.dp))
                        Box(
                            Modifier.fillMaxWidth().height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            Box(
                                Modifier.fillMaxWidth(fraction).height(4.dp)
                                    .background(accent),
                            )
                        }
                    }
                }
            }
        }

        else -> Unit
    }
}
