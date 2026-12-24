package dev.endlesssea.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import dev.endlesssea.app.ui.focus.esFocusMemoryItem
import dev.endlesssea.app.ui.focus.esFocusRing
import dev.endlesssea.app.ui.focus.esCenterLongPress
import dev.endlesssea.app.ui.focus.esMenuKeyLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.EsImages
import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * Affiche de catalogue (explore, recherche, bibliothèque, voir-tout).
 *
 * ES-050 : cette carte ignorait le style et le spec fin — changer de style
 * transformait l'accueil ([MediaCard]) mais pas la recherche. Elle honore
 * désormais les mêmes paramètres : style, spec (arrondi, lignes de titre,
 * note et son coin, badges, progression, compact, proportion d'affiche),
 * via les mêmes overlays partagés que [MediaCard].
 *
 * [style]/[spec] explicites quand l'écran les a déjà résolus ; null =
 * réglage global courant ([UiTuning]), donc les appels existants honorent
 * le style sans modification. La forme d'affiche choisie
 * (`posterShape`: carré/cercle/large) garde la priorité sur la proportion
 * du spec, comme avant ; en portrait, la proportion vient du spec.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun CatalogPoster(
    item: SearchItemUi,
    onClick: () -> Unit,
    offline: Boolean = false,
    caption: String? = null,
    videoPoster: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    local: Boolean = false,
    shapeKind: String? = null,
    originLabel: String? = null,
    style: String? = null,
    spec: CardStyleSpec? = null,
    /**
     * Résolution unique de l'écran (tranche 2) : fournie, cette carte ne
     * collecte aucun flow. Null = chemin legacy inchangé.
     */
    resolution: EsCardResolution? = null,
) {
    val legacy = resolution == null
    val downloaded = if (legacy) DownloadedRegistry.ids.collectAsStateWithLifecycle().value
        else resolution!!.offlineIds
    val tunedStyle = if (legacy) UiTuning.cardStyle.collectAsStateWithLifecycle().value else resolution!!.style
    // Collecté pour recomposer quand le réglage fin change.
    val specJson = if (legacy) UiTuning.cardSpecJson.collectAsStateWithLifecycle().value else ""
    val roundnessMult = if (legacy) UiTuning.roundness.collectAsStateWithLifecycle().value else resolution!!.roundnessMult
    val glowMult = if (legacy) UiTuning.glow.collectAsStateWithLifecycle().value else resolution!!.glowMult
    val cardScale = if (legacy) UiTuning.cardScale.collectAsStateWithLifecycle().value else resolution!!.cardScale
    val borderStrength = if (legacy) UiTuning.borders.collectAsStateWithLifecycle().value / 100f
        else resolution!!.borderStrength
    val config = dev.endlesssea.app.ui.config.LocalUiConfig.current
    val effectiveStyle = style ?: resolution?.style ?: spec?.preset
        ?: EsCardVariants.resolve(config.choices["card"], tunedStyle)
    val effectiveSpec = spec ?: resolution?.spec ?: esCardSpecFor(effectiveStyle)
    val cardParams = resolution?.params ?: remember(config.params["card"], effectiveStyle, effectiveSpec) {
        EsCardParams.fromParams(config.params["card"].orEmpty(), effectiveStyle, effectiveSpec)
    }
    // Lu pour recomposer quand le niveau anti-spoiler change.
    UiTuning.spoilerLevel.collectAsStateWithLifecycle().value
    val spoilerActive = esSpoilerActive(item, cardParams)
    val displayTitle = if (spoilerActive) dev.endlesssea.app.i18n.t("Spoiler")
        else dev.endlesssea.app.i18n.t(item.title)
    val isOffline = offline || item.id in downloaded
    val accent = MaterialTheme.colorScheme.primary

    if (effectiveStyle in EsCardVariants.NEW) {
        EsVariantCard(
            item = item,
            resolution = (resolution ?: EsCardResolution(
                style = effectiveStyle, spec = effectiveSpec, params = cardParams,
                roundnessMult = roundnessMult, glowMult = glowMult,
                cardScale = cardScale, borderStrength = borderStrength,
                offlineIds = downloaded,
            )).let { if (it.style == effectiveStyle) it else it.withStyle(effectiveStyle) },
            onClick = onClick,
            onLongClick = onLongClick,
            fixedWidthDp = null,
            caption = caption,
            originLabel = originLabel,
            offline = isOffline,
            videoPoster = videoPoster,
        )
        return
    }

    if (effectiveStyle == "list") {
        CatalogPosterListRow(
            item = item,
            onClick = onClick,
            onLongClick = onLongClick,
            caption = caption,
            offline = isOffline,
            originLabel = originLabel,
            spec = effectiveSpec,
            cardScale = cardScale,
            roundnessMult = roundnessMult,
            spoilerActive = spoilerActive,
        )
        return
    }

    val posterInteraction = androidx.compose.runtime.remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    Column(
        Modifier.fillMaxWidth()
            .esFocusMemoryItem(item.id)
            .esFocusRing()
            .esMenuKeyLongPress(onLongClick)
            .esCenterLongPress(onLongClick)
            .esCardSemantics(
                label = esCardAccessibilityLabel(
                    item, spoilerActive,
                    offline = isOffline, caption = caption, originLabel = originLabel,
                ),
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .combinedClickable(
                interactionSource = posterInteraction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        val catalogShape = if (legacy) UiTuning.posterShape.collectAsStateWithLifecycle().value
            else resolution!!.posterShape
        val localShape = if (legacy) UiTuning.localPosterShape.collectAsStateWithLifecycle().value
            else resolution!!.localPosterShape
        val resolvedShape = shapeKind ?: when {
            local && localShape == catalogShape -> localShape
            local -> cardStyleShape(effectiveStyle)
            else -> catalogShape
        }
        val corner = (18.dp * roundnessMult.coerceIn(0f, 5f) * effectiveSpec.roundness)
            .coerceIn(0.dp, 48.dp)
        val posterShape = if (resolvedShape == "circle") CircleShape else RoundedCornerShape(corner)
        // Aspect libre borné (params) prioritaire, sauf forme cercle.
        val posterAspect = when {
            cardParams.aspectOverride != null && resolvedShape != "circle" ->
                cardParams.aspectOverride
            resolvedShape == "portrait" -> effectiveSpec.posterAspect
            else -> dev.endlesssea.app.ui.details.posterAspectOf(resolvedShape)
        }

        var poster = Modifier.fillMaxWidth().aspectRatio(posterAspect)
        if (effectiveStyle == "exotic" && glowMult > 0f) {
            poster = poster.shadow(
                elevation = (6.dp * glowMult).coerceAtMost(24.dp),
                shape = posterShape,
                ambientColor = accent,
                spotColor = accent,
            )
        }
        poster = poster.clip(posterShape).background(MaterialTheme.colorScheme.surfaceVariant)
        if ((effectiveStyle == "exotic" || effectiveStyle == "minimal_exotic") &&
            borderStrength > 0.01f
        ) {
            poster = poster.border(
                BorderStroke(1.dp, accent.copy(alpha = 0.55f * borderStrength)),
                posterShape,
            )
        }

        Box(poster) {
            Icon(
                Icons.Default.Movie, null,
                Modifier.align(Alignment.Center).size(36.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (videoPoster && item.posterUrl != null) {
                dev.endlesssea.app.ui.local.LocalVideoThumbnail(
                    item.posterUrl, 0L, Modifier.fillMaxSize(),
                )
            } else {
                // Taille demandée bornée à la taille de carte × densité,
                // URL purgée : plus d'AsyncImage brut pleine résolution.
                val context = LocalContext.current
                val density = LocalDensity.current.density
                val request = remember(item.posterUrl, effectiveSpec, cardScale, density, specJson, posterAspect, context) {
                    val widthDp = effectiveSpec.width * cardScale
                    val (reqW, reqH) = EsImages.boundedRequestSize(
                        widthDp, widthDp / posterAspect.coerceAtLeast(0.2f), density,
                    )
                    coil.request.ImageRequest.Builder(context)
                        .data(EsImages.safeImageUrl(item.posterUrl))
                        .size(reqW, reqH)
                        .memoryCacheKey(EsSurfaceLogic.imageMemoryCacheKey(item.posterUrl, reqW, reqH))
                        .build()
                }
                coil.compose.AsyncImage(
                    model = request,
                    // Décorative : libellé unique de la carte (spoiler-safe).
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }

            // Mêmes overlays que MediaCard. Le badge d'origine de l'écran
            // (Mixte/Local/Lié…) remplace le badge hors-ligne générique pour
            // ne pas afficher deux fois la même information.
            if (spoilerActive) EsSpoilerOverlay()
            // Plan de badges par coin (ES-051) : défauts = placement actuel.
            // Le badge d'origine de l'écran remplace le hors-ligne générique.
            EsCardBadgesOverlay(
                badges = cardParams.planBadges(
                    esBadgeInput(item, isOffline && originLabel.isNullOrBlank()),
                    effectiveSpec,
                ),
                accent = accent,
            )
            if (effectiveSpec.showBadge && !originLabel.isNullOrBlank()) {
                Surface(
                    Modifier.align(Alignment.TopEnd).padding(7.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            if (local && originLabel != "Téléchargé") {
                                Icons.Default.Folder
                            } else {
                                Icons.Default.DownloadDone
                            },
                            originLabel,
                            Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            originLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                    }
                }
            }
            CardProgressOverlay(spec = effectiveSpec, fraction = item.progress, accent = accent)

            // Titre en surimpression pour les styles qui le prévoient, comme
            // sur l'accueil ; « cover » n'affiche volontairement aucun titre.
            if (effectiveStyle != "portrait" && effectiveStyle != "cover") {
                val exoticFg = dev.endlesssea.app.ui.theme.contrastForeground(accent)
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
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
                    Column(
                        Modifier.align(Alignment.BottomStart)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(
                            displayTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (effectiveStyle == "exotic") exoticFg else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        item.subtitle?.takeIf {
                            !spoilerActive && effectiveSpec.showSubtitle &&
                                effectiveStyle != "minimal_exotic" && it.length <= 24
                        }?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (effectiveStyle == "exotic") {
                                    exoticFg.copy(alpha = 0.80f)
                                } else {
                                    Color.White.copy(alpha = 0.82f)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Bandeau sous l'affiche : présent si le spec lui donne une hauteur
        // (portrait, exotic, minimal), absent en modern/cover — comme
        // MediaCard. La caption fournie par l'écran (année, statut…) reste
        // affichée sauf en « cover », où l'utilisateur a choisi des
        // affiches nues.
        if (effectiveStyle != "cover") {
            val capTop = if (effectiveSpec.compact) 3.dp else 4.dp
            if (effectiveSpec.captionHeight > 0f) {
                Text(
                    displayTitle,
                    Modifier.padding(top = capTop),
                    style = MaterialTheme.typography.labelLarge.copy(
                        hyphens = androidx.compose.ui.text.style.Hyphens.None,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = effectiveSpec.titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Sous voile anti-spoiler, caption/sous-titre peuvent nommer
            // l'épisode : masqués comme le titre.
            val captionText = if (spoilerActive) null else caption?.takeIf { it.isNotBlank() }
                ?: item.subtitle?.takeIf { effectiveSpec.showSubtitle && it.isNotBlank() }
            if (captionText != null) {
                Text(
                    dev.endlesssea.app.i18n.t(captionText),
                    Modifier.padding(top = 3.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Style « Liste » en grille catalogue : une rangée, comme sur l'accueil. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CatalogPosterListRow(
    item: SearchItemUi,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    caption: String?,
    offline: Boolean,
    originLabel: String?,
    spec: CardStyleSpec,
    cardScale: Float,
    roundnessMult: Float,
    spoilerActive: Boolean = false,
) {
    val posterW = (52f * cardScale).dp
    val posterH = (78f * cardScale).dp
    val corner = (18.dp * roundnessMult.coerceIn(0f, 5f) * spec.roundness)
        .coerceIn(0.dp, 48.dp)
    Row(
        modifier = Modifier.fillMaxWidth()
            .esFocusMemoryItem(item.id)
            .esFocusRing()
            .esMenuKeyLongPress(onLongClick)
            .esCenterLongPress(onLongClick)
            .esCardSemantics(
                label = esCardAccessibilityLabel(
                    item, spoilerActive,
                    offline = offline, caption = caption, originLabel = originLabel,
                ),
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 4.dp, vertical = if (spec.compact) 3.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(posterW).height(posterH)
                .clip(RoundedCornerShape(corner))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            val context = LocalContext.current
            val density = LocalDensity.current.density
            val request = remember(item.posterUrl, posterW, posterH, density) {
                val (reqW, reqH) = EsImages.boundedRequestSize(
                    posterW.value, posterH.value, density,
                )
                coil.request.ImageRequest.Builder(context)
                    .data(EsImages.safeImageUrl(item.posterUrl))
                    .size(reqW, reqH)
                    .memoryCacheKey(EsSurfaceLogic.imageMemoryCacheKey(item.posterUrl, reqW, reqH))
                    .build()
            }
            coil.compose.AsyncImage(
                model = request,
                contentDescription = null, // titre adjacent ; évite aussi de révéler un titre masqué « Spoiler »,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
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
                if (spoilerActive) null else caption?.takeIf { it.isNotBlank() }
                    ?: item.subtitle?.takeIf { spec.showSubtitle && it.isNotBlank() },
                originLabel?.takeIf { spec.showBadge && it.isNotBlank() },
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
        if (spec.showBadge && offline) {
            Text(
                dev.endlesssea.app.i18n.t("⤓"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 6.dp),
            )
        }
    }
}

private fun cardStyleShape(style: String): String = when (style) {
    "minimal_exotic" -> "square"
    "modern" -> "wide"
    else -> "portrait"
}
