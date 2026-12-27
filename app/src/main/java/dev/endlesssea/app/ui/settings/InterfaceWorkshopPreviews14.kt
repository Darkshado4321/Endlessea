package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsBeautyLogic
import dev.endlesssea.app.ui.components.EsHeaderMode
import dev.endlesssea.app.ui.components.EsScreenHeader
import dev.endlesssea.app.ui.details.DetailsVariant
import dev.endlesssea.app.ui.home.HomeBlockKind
import dev.endlesssea.app.ui.home.carouselRenderParams
import dev.endlesssea.app.ui.home.effectiveHeroCarousel
import dev.endlesssea.app.ui.home.homeRenderParams
import dev.endlesssea.app.ui.player.themes.PlayerControlsActions
import dev.endlesssea.app.ui.player.themes.PlayerControlsState
import dev.endlesssea.app.ui.player.themes.PlayerSeekBar
import dev.endlesssea.app.ui.player.themes.PlayerThemePreviews
import dev.endlesssea.app.ui.player.themes.ThemeProvider

/**
 * Aperçus fidèles tranche 14 (intégration M).
 *
 * Chaque mini-rendu est piloté par la **même logique pure** que l'écran
 * réel — axes fiche ([DetailsVariant.axes]), params carrousel/accueil
 * ([carouselRenderParams], [homeRenderParams]), beauté/en-tête
 * ([EsBeautyLogic]) et spécification lecteur
 * ([PlayerThemePreviews.specFor]) — avec des données factices
 * étiquetées « aperçu ». Changer de variante ou de param change donc
 * visiblement ce que l'écran réel changera ; ce ne sont pas des
 * maquettes génériques. Hauteurs bornées, aucun réseau, aucun flou.
 */

// ------------------------------------------------------------------ commun

@Composable
private fun FakePoster(modifier: Modifier = Modifier, label: String, seed: Int) {
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(
        scheme.primary, scheme.secondary, scheme.tertiary, scheme.primaryContainer,
    )
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        colors[seed.mod(colors.size)].copy(alpha = 0.85f),
                        colors[(seed + 1).mod(colors.size)].copy(alpha = 0.55f),
                    ),
                ),
            )
            .padding(6.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PreviewChip(label: String, selected: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) scheme.primary else scheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            t(label),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun PreviewNote(text: String) {
    Text(
        t(text),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun PosterRowMini(count: Int = 3, heightDp: Int = 84, ranked: Boolean = false) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        repeat(count) { i ->
            if (ranked) {
                Text(
                    "${i + 1}",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            FakePoster(
                Modifier.weight(1f).height(heightDp.dp),
                t("Titre fictif") + " ${i + 1}",
                i,
            )
        }
    }
}

@Composable
private fun ListRowsMini(count: Int = 3, dense: Boolean = false, numbered: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(if (dense) 4.dp else 6.dp)) {
        repeat(count) { i ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(if (dense) 5.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (numbered) {
                    Text(
                        "${i + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                FakePoster(
                    Modifier.width(if (dense) 28.dp else 36.dp)
                        .height(if (dense) 40.dp else 52.dp),
                    "",
                    i,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        t("Titre fictif") + " ${i + 1}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!dense) {
                        Text(
                            t("2026 · Animation (aperçu)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GridMini(columns: Int = 4, rows: Int = 2, heightDp: Int = 64) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(rows) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(columns) { col ->
                    FakePoster(
                        Modifier.weight(1f).height(heightDp.dp),
                        "",
                        row * columns + col,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ fiche

/**
 * Fiche : fond, en-tête, méta, actions, onglets, infos, similaires,
 * personnages et disposition suivent les axes effectifs (variante +
 * params), comme [DetailsVariant.axes] les résout pour l'écran réel.
 */
@Composable
internal fun WorkshopDetailsPreview14(
    variantId: String,
    params: Map<String, String> = emptyMap(),
) {
    val axes = DetailsVariant.axes(variantId, params)
    val scheme = MaterialTheme.colorScheme
    val sidePanel = axes.layoutStyle == "side_panel"
    val twoPane = axes.layoutStyle == "two_pane"

    @Composable
    fun Backdrop() {
        when (axes.backdropStyle) {
            "none" -> Box(
                Modifier.fillMaxWidth().height(28.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.surfaceVariant)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                PreviewNote("Fond uni du thème, sans image (aperçu)")
            }
            "tonal" -> Box(
                Modifier.fillMaxWidth().height(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.primaryContainer)
                    .padding(10.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                PreviewNote("Bandeau tonal, sans image (aperçu)")
            }
            "halo" -> Box(
                Modifier.fillMaxWidth().height(84.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceVariant),
            ) {
                Box(
                    Modifier.align(Alignment.Center).size(76.dp)
                        .clip(CircleShape)
                        .background(scheme.primary.copy(alpha = 0.35f)),
                )
                FakePoster(
                    Modifier.align(Alignment.Center).width(44.dp).height(64.dp),
                    "",
                    2,
                )
            }
            else -> {
                val tall = axes.backdropStyle == "sharp_tall"
                val height = ((if (tall) 128 else 92) * axes.backdropScale)
                    .toInt().coerceIn(56, 170)
                Box(
                    Modifier.fillMaxWidth().height(height.dp)
                        .clip(RoundedCornerShape(10.dp)),
                ) {
                    FakePoster(
                        Modifier.fillMaxSize(),
                        when (axes.backdropStyle) {
                            "blurred" -> t("Bannière fictive floutée (aperçu)")
                            else -> t("Bannière fictive nette (aperçu)")
                        },
                        1,
                    )
                    if (axes.headerStyle == "gallery") {
                        Row(
                            Modifier.align(Alignment.BottomEnd).padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PreviewChip("Bannière", selected = true)
                            PreviewChip("Affiche")
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun Header() {
        val align = when (axes.headerAlign) {
            "center" -> Alignment.CenterHorizontally
            "end" -> Alignment.End
            else -> Alignment.Start
        }
        val posterW = (54 * axes.posterScale).toInt().coerceIn(34, 96)
        val posterH = (posterW * 1.48f).toInt()
        val titleStyle = when (axes.headerStyle) {
            "cinematic" -> MaterialTheme.typography.headlineMedium
            "editorial", "rich", "tv" -> MaterialTheme.typography.titleLarge
            "compact" -> MaterialTheme.typography.titleSmall
            else -> MaterialTheme.typography.titleMedium
        }
        val glass = axes.headerStyle == "glass"
        Column(
            Modifier
                .fillMaxWidth()
                .then(
                    if (glass) {
                        Modifier.clip(RoundedCornerShape(16.dp))
                            .background(scheme.primary.copy(alpha = 0.16f))
                            .border(1.dp, scheme.outlineVariant, RoundedCornerShape(16.dp))
                            .padding(10.dp)
                    } else {
                        Modifier
                    },
                ),
            horizontalAlignment = align,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (axes.headerStyle == "editorial") {
                Text(
                    t("ANIMATION · SÉRIE (aperçu)"),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (axes.headerStyle != "text" && axes.headerStyle != "cinematic") {
                    FakePoster(Modifier.width(posterW.dp).height(posterH.dp), "", 2)
                }
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = align,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        t("Titre fictif d'aperçu"),
                        style = titleStyle,
                        fontWeight = FontWeight.Bold,
                        textAlign = when (axes.headerAlign) {
                            "center" -> TextAlign.Center
                            "end" -> TextAlign.End
                            else -> TextAlign.Start
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "2026",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                    when (axes.headerMeta) {
                        "chips" -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PreviewChip("24 épisodes")
                            PreviewChip("★ 8,4")
                        }
                        "line" -> PreviewNote("Animation · 24 épisodes (fictif)")
                        "rich" -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            PreviewNote("★ 8,4 · En cours · Studio fictif")
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PreviewChip("Action")
                                PreviewChip("Aventure")
                            }
                        }
                        else -> Unit
                    }
                    if (axes.headerStyle == "rich" || axes.headerStyle == "editorial") {
                        PreviewNote("Synopsis fictif, uniquement pour cet aperçu.")
                    }
                }
            }
        }
    }

    @Composable
    fun Actions() {
        when (axes.actionStyle) {
            "stacked" -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(scheme.primary).padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(t("▶ Lire"), color = scheme.onPrimary)
                }
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(scheme.surfaceVariant).padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(t("+ Ma liste"), color = scheme.onSurfaceVariant)
                }
            }
            "icons", "minimal" -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf("▶", "+", "♥", "⤓").forEach { glyph ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(glyph, style = MaterialTheme.typography.titleMedium)
                        if (axes.actionStyle == "icons") PreviewNote("Action")
                    }
                }
            }
            "tv" -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("▶ Lire", "+ Ma liste").forEachIndexed { i, label ->
                    Box(
                        Modifier.weight(1f).height(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (i == 0) scheme.primary else scheme.surfaceVariant)
                            .border(
                                if (i == 0) 3.dp else 1.dp,
                                if (i == 0) scheme.primary else scheme.outlineVariant,
                                RoundedCornerShape(14.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            t(label),
                            color = if (i == 0) scheme.onPrimary else scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
            "glass" -> Row(
                Modifier.clip(RoundedCornerShape(50))
                    .background(scheme.primary.copy(alpha = 0.22f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                listOf("▶ Lire", "+ Liste", "♥").forEach { label ->
                    Text(t(label), style = MaterialTheme.typography.labelLarge)
                }
            }
            else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PreviewChip("▶ Lire", selected = true)
                PreviewChip("+ Ma liste")
                PreviewChip("♥ Favori")
            }
        }
    }

    @Composable
    fun Tabs() {
        when (axes.tabStyle) {
            "top", "overview_episodes" -> Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PreviewChip("Aperçu", selected = true)
                PreviewChip("Épisodes")
                if (axes.tabStyle == "top") PreviewChip("Extras")
            }
            "floating" -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Row(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(scheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(t("Infos"), color = scheme.primary, fontWeight = FontWeight.Bold)
                    Text(t("Épisodes"), color = scheme.onSurfaceVariant)
                    Text(t("Extras"), color = scheme.onSurfaceVariant)
                }
            }
            "episodes_first" -> PreviewNote("Épisodes juste après les actions, infos ensuite")
            else -> PreviewNote("Un seul défilement, sans onglets")
        }
    }

    @Composable
    fun InfoAndExtras() {
        when (axes.infoStyle) {
            "list" -> ListRowsMini(count = 2, dense = true)
            "editorial" -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("Informations"), style = MaterialTheme.typography.titleSmall)
                PreviewNote("Durée, saisons et épisodes en texte éditorial (aperçu).")
                Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
                PreviewNote("Synopsis fictif en pleine largeur.")
            }
            "flat" -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("Informations"), style = MaterialTheme.typography.titleSmall)
                PreviewNote("Infos à plat, sans carte (aperçu).")
            }
            else -> Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(scheme.primary.copy(alpha = 0.14f))
                    .padding(10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(t("Informations"), style = MaterialTheme.typography.titleSmall)
                    PreviewNote("Carte verre : durée, saisons, épisodes (aperçu).")
                }
            }
        }
        Text(t("Similaires et relations"), style = MaterialTheme.typography.titleSmall)
        when (axes.similarStyle) {
            "list" -> ListRowsMini(count = 2, dense = true)
            "grid" -> GridMini(columns = 4, rows = 1, heightDp = 64)
            "ranked" -> PosterRowMini(count = 3, heightDp = 72, ranked = true)
            "card_row" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(2) { i ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(scheme.surfaceVariant).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FakePoster(Modifier.fillMaxWidth().height(56.dp), "", i)
                        Text(t("Titre fictif") + " ${i + 1}", maxLines = 1)
                        PreviewNote("★ 8,4 · 2026")
                    }
                }
            }
            else -> PosterRowMini(count = 3, heightDp = 84)
        }
        Text(t("Personnages"), style = MaterialTheme.typography.titleSmall)
        when (axes.castStyle) {
            "grid" -> GridMini(columns = 4, rows = 1, heightDp = 48)
            "list" -> ListRowsMini(count = 2, dense = true)
            else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(4) { i ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape)
                                .background(
                                    listOf(
                                        scheme.primary, scheme.secondary,
                                        scheme.tertiary, scheme.primaryContainer,
                                    )[i].copy(alpha = 0.7f),
                                ),
                        )
                        PreviewNote("Perso ${i + 1}")
                    }
                }
            }
        }
        if (axes.antiSpoilerEpisodes != "off") {
            PreviewNote(
                "Anti-spoiler épisodes : " + axes.antiSpoilerEpisodes +
                    " (titres/vignettes non vus masqués)",
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Backdrop()
        if (sidePanel || twoPane) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    Modifier.weight(if (sidePanel) 0.42f else 0.5f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Header()
                    Actions()
                }
                Column(
                    Modifier.weight(if (sidePanel) 0.58f else 0.5f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Tabs()
                    InfoAndExtras()
                }
            }
            PreviewNote(
                if (sidePanel) {
                    "Panneau latéral sur grand écran, liste sobre sur téléphone"
                } else {
                    "Deux volets dès 600 dp, grandes actions"
                },
            )
        } else {
            Header()
            Actions()
            Tabs()
            if (axes.tabStyle == "episodes_first") {
                Text(t("Épisodes"), style = MaterialTheme.typography.titleSmall)
                ListRowsMini(count = 2, dense = true)
            }
            InfoAndExtras()
        }
    }
}

// -------------------------------------------------------------- carrousel

@Composable
private fun CarouselIndicators(style: String, show: Boolean) {
    if (!show || style == "none") return
    val scheme = MaterialTheme.colorScheme
    when (style) {
        "dots" -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(5) { i ->
                Box(
                    Modifier.size(if (i == 0) 10.dp else 7.dp).clip(CircleShape)
                        .background(
                            if (i == 0) scheme.primary else scheme.onSurfaceVariant,
                        ),
                )
            }
        }
        "bar" -> Box(
            Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50))
                .background(scheme.surfaceVariant),
        ) {
            Box(
                Modifier.fillMaxWidth(0.25f).height(5.dp)
                    .clip(RoundedCornerShape(50)).background(scheme.primary),
            )
        }
        else -> Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(5) { i ->
                Box(
                    Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50))
                        .background(
                            if (i == 0) scheme.primary else scheme.surfaceVariant,
                        ),
                )
            }
        }
    }
}

@Composable
private fun CarouselHeroActions(
    showActions: Boolean,
    actionsStyle: String,
    showPause: Boolean,
) {
    if (!showActions && !showPause) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showActions) {
            when (actionsStyle) {
                "icons" -> {
                    PreviewChip("▶", selected = true)
                    PreviewChip("+")
                }
                "none" -> Unit
                else -> {
                    PreviewChip("Voir la fiche", selected = true)
                    PreviewChip("+ Ma liste")
                }
            }
        }
        if (showPause) PreviewChip("❚❚ Pause")
    }
}

@Composable
private fun CarouselMeta(
    showBadges: Boolean,
    badgeStyle: String,
    showMeta: Boolean,
    showSynopsis: Boolean,
    titleLines: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            t("Titre fictif d'aperçu"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (showBadges && badgeStyle != "none") {
            PreviewChip(
                when (badgeStyle) {
                    "language" -> "VOSTFR"
                    "genre" -> "Action"
                    else -> "★ 8,4"
                },
            )
        }
        if (showMeta) PreviewNote("2026 · Animation · 24 épisodes (fictif)")
        if (showSynopsis) PreviewNote("Synopsis fictif, uniquement pour cet aperçu.")
    }
}

/**
 * Carrousel : hauteur, actions, indicateurs, badges, méta, synopsis,
 * pause et nombre viennent de [carouselRenderParams] (variante +
 * params) ; la disposition propre à chaque variante est dessinée.
 */
@Composable
internal fun WorkshopCarouselPreview14(
    variantId: String,
    params: Map<String, String> = emptyMap(),
) {
    val render = carouselRenderParams(variantId, params)
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (render.variant) {
            "none" -> PreviewNote("Aucun carrousel : l'accueil commence par les rangées.")
            "portrait", "affiches" -> {
                PosterRowMini(count = 3, heightDp = 110)
                PreviewNote(
                    if (render.variant == "affiches") {
                        "Grande affiche au centre, la suivante dépasse"
                    } else {
                        "Cartes d'affiches verticales qui défilent"
                    },
                )
            }
            "landscape" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(2) { i ->
                    FakePoster(
                        Modifier.weight(1f).height(84.dp),
                        t("Titre fictif") + " ${i + 1}",
                        i,
                    )
                }
            }
            "top10", "editorial_top" -> {
                PosterRowMini(count = 3, heightDp = 104, ranked = true)
                PreviewNote(
                    if (render.variant == "top10") {
                        "Dix titres numérotés en très grand"
                    } else {
                        "Classement éditorial : rang et grande carte paysage"
                    },
                )
            }
            "minimal" -> {
                FakePoster(
                    Modifier.fillMaxWidth().height(72.dp),
                    t("Titre fictif d'aperçu"),
                    0,
                )
                CarouselIndicators(render.indicatorStyle, render.showIndicators)
                PreviewNote("Bannière discrète, titre seul, sans synopsis")
            }
            "shelf" -> {
                PosterRowMini(count = 3, heightDp = 96)
                Box(
                    Modifier.fillMaxWidth().height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(scheme.outlineVariant),
                )
                PreviewNote("Affiches posées sur une étagère, titre sous chacune")
            }
            "collections" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(2) { card ->
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GridMini(columns = 2, rows = 2, heightDp = 48)
                        Text(
                            t("Collection fictive") + " ${card + 1}",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            "resume_next" -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(2) { i ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(scheme.surfaceVariant).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FakePoster(Modifier.width(76.dp).height(48.dp), "", i)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(t("Titre fictif") + " ${i + 1}", maxLines = 1)
                            Box(
                                Modifier.fillMaxWidth().height(5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(scheme.surface),
                            ) {
                                Box(
                                    Modifier.fillMaxWidth(if (i == 0) 0.65f else 0.3f)
                                        .height(5.dp).clip(RoundedCornerShape(50))
                                        .background(scheme.primary),
                                )
                            }
                            PreviewNote("S1 E${i + 3} · reste 12 min (aperçu)")
                        }
                        PreviewChip("▶", selected = true)
                    }
                }
            }
            "pinned_searches" -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Recherche fictive A", "Recherche fictive B").forEach { label ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(scheme.surfaceVariant).padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("⌕", style = MaterialTheme.typography.titleMedium)
                        Text(t(label), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            "panorama" -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FakePoster(Modifier.weight(0.18f).height(96.dp), "", 3)
                    FakePoster(
                        Modifier.weight(1f).height(96.dp),
                        t("Titre fictif d'aperçu"),
                        0,
                    )
                    FakePoster(Modifier.weight(0.18f).height(96.dp), "", 1)
                }
                CarouselIndicators(render.indicatorStyle, render.showIndicators)
            }
            "poster_wall" -> GridMini(columns = 4, rows = 2, heightDp = 72)
            "mosaic" -> Row(
                Modifier.fillMaxWidth().height(150.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FakePoster(Modifier.weight(1.2f).fillMaxHeight(), t("Titre fictif"), 0)
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FakePoster(Modifier.fillMaxWidth().weight(1f), "", 1)
                    Row(
                        Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FakePoster(Modifier.weight(1f).fillMaxHeight(), "", 2)
                        FakePoster(Modifier.weight(1f).fillMaxHeight(), "", 3)
                    }
                }
            }
            "genre_hubs" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Action", "Romance", "Fantastique").forEachIndexed { i, genre ->
                    FakePoster(
                        Modifier.weight(1f).height(96.dp),
                        t(genre),
                        i,
                    )
                }
            }
            "queue_next" -> ListRowsMini(count = 3, dense = true, numbered = true)
            "calendar_day" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(2) { i ->
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box {
                            FakePoster(Modifier.fillMaxWidth().height(76.dp), "", i)
                            Box(Modifier.align(Alignment.TopStart).padding(6.dp)) {
                                PreviewChip("Aujourd'hui", selected = true)
                            }
                        }
                        Text(t("Titre fictif") + " ${i + 1}", maxLines = 1)
                        PreviewNote("S1 E${i + 5} · 18 h (aperçu)")
                    }
                }
            }
            "ambient" -> {
                FakePoster(
                    Modifier.fillMaxWidth()
                        .height((render.heroHeightDp / 3).coerceIn(90, 180).dp),
                    t("Titre fictif d'aperçu"),
                    0,
                )
                PreviewNote("Grande image calme, aucune action, défilement très lent")
            }
            else -> {
                // classic / cinematic / spotlight / hero_tv : hero paginé.
                val height = (render.heroHeightDp / 3).coerceIn(96, 200)
                Box(
                    Modifier.fillMaxWidth().height(height.dp)
                        .clip(RoundedCornerShape(12.dp)),
                ) {
                    FakePoster(Modifier.fillMaxSize(), "", 0)
                    Column(
                        Modifier.align(Alignment.BottomStart).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CarouselMeta(
                            render.showBadges, render.badgeStyle,
                            render.showMeta, render.showSynopsis, render.titleLines,
                        )
                        CarouselHeroActions(
                            render.showActions, render.actionsStyle,
                            render.showPauseButton,
                        )
                    }
                    if (render.variant == "hero_tv") {
                        FakePoster(
                            Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)
                                .width(56.dp).height(84.dp),
                            "",
                            2,
                        )
                    }
                }
                CarouselIndicators(render.indicatorStyle, render.showIndicators)
            }
        }
        if (render.variant !in setOf("none", "minimal", "panorama", "ambient")) {
            CarouselMeta(
                render.showBadges, render.badgeStyle,
                render.showMeta, render.showSynopsis, render.titleLines,
            )
            CarouselHeroActions(
                render.showActions, render.actionsStyle, render.showPauseButton,
            )
            CarouselIndicators(render.indicatorStyle, render.showIndicators)
        }
        PreviewNote(
            "Max ${render.maxItems} titres · défilement " +
                if (render.autoScroll) {
                    "auto ${(render.autoDelayMs / 1000)} s"
                } else {
                    "manuel"
                } + " (aperçu, données fictives)",
        )
    }
}

// ----------------------------------------------------------------- accueil

@Composable
private fun HomeRowStyleMini(rowStyle: String) {
    when (rowStyle) {
        "landscape_row" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(2) { i ->
                FakePoster(Modifier.weight(1f).height(64.dp), t("Titre fictif"), i)
            }
        }
        "ranked_row" -> PosterRowMini(count = 3, heightDp = 76, ranked = true)
        "grid_row", "wall_row" -> GridMini(columns = 4, rows = 1, heightDp = 68)
        "dense_list" -> ListRowsMini(count = 2, dense = true)
        "text_list" -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(3) { i ->
                Text("• " + t("Titre fictif") + " ${i + 1}")
            }
        }
        "editorial_row" -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                t("Rangée éditoriale (aperçu)"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            PosterRowMini(count = 3, heightDp = 96)
        }
        "shelf_row" -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PosterRowMini(count = 3, heightDp = 84)
            Box(
                Modifier.fillMaxWidth().height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
        }
        "collection_cards" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(2) { i ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GridMini(columns = 2, rows = 2, heightDp = 40)
                    Text(t("Collection fictive"), maxLines = 1)
                }
            }
        }
        else -> PosterRowMini(count = 3, heightDp = 88)
    }
}

/**
 * Accueil : hero effectif, amorces de blocs, style de rangée,
 * espacement et densité viennent de [homeRenderParams] et
 * [effectiveHeroCarousel] (variante + params), comme l'écran réel.
 */
@Composable
internal fun WorkshopHomePreview14(
    variantId: String,
    params: Map<String, String> = emptyMap(),
    carouselVariant: String? = null,
) {
    val render = homeRenderParams(variantId, params)
    val hero = effectiveHeroCarousel(variantId, carouselVariant)
    val spacing = render.sectionSpacingDp.coerceIn(4, 28)
    val seedBlocks = render.seedBlocks?.split(',')
        ?.mapNotNull { HomeBlockKind.of(it) }
        ?: listOf(HomeBlockKind.CONTINUE, HomeBlockKind.ROWS)
    Column(verticalArrangement = Arrangement.spacedBy(spacing.dp)) {
        if (render.showHero && hero != "none") {
            val heroHeight = (110 * render.heroScale).toInt().coerceIn(56, 180)
            FakePoster(
                Modifier.fillMaxWidth().height(heroHeight.dp),
                t("Hero fictif") + " · " + hero,
                0,
            )
        } else {
            PreviewNote("Sans hero : les rangées commencent l'écran")
        }
        seedBlocks.take(3).forEach { block ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        t(block.label),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // Même sémantique que HomeScreen : vrai sauf off.
                    if (params["show_row_count"]?.trim()?.lowercase() !in
                        setOf("off", "false", "0", "non")
                    ) {
                        PreviewNote("12 titres")
                    }
                }
                when (block) {
                    HomeBlockKind.CONTINUE -> Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FakePoster(Modifier.weight(1f).height(64.dp), t("Reprendre"), 1)
                        FakePoster(Modifier.weight(1f).height(64.dp), t("Reprendre"), 2)
                    }
                    HomeBlockKind.COLLECTIONS -> HomeRowStyleMini("collection_cards")
                    HomeBlockKind.SAVED_SEARCHES -> Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PreviewChip("⌕ Recherche fictive")
                        PreviewChip("⌕ Autre recherche")
                    }
                    HomeBlockKind.CALENDAR -> PreviewNote(
                        "Sorties du jour d'abord (aperçu fictif)",
                    )
                    else -> HomeRowStyleMini(render.rowStyle)
                }
            }
        }
        PreviewNote(
            "Rangées : " + render.rowStyle + " · espacement " +
                spacing + " dp" +
                if (render.compactRows) " · cartes compactes" else "" +
                " (aperçu, données fictives)",
        )
    }
}

// ------------------------------------------------- recherche/explorer/biblio

/**
 * Écrans à socle beauté : vrai [EsScreenHeader] dans le mode effectif
 * (param `header_mode`), une rangée de filtres, puis le contenu selon
 * la variante beauté effective (param `beauty`, sinon dérivée de la
 * variante du registre) — exactement la résolution des écrans réels.
 */
@Composable
internal fun WorkshopScreenPreview14(
    familyId: String,
    variantId: String,
    params: Map<String, String> = emptyMap(),
) {
    val beauty = EsBeautyLogic.beautyVariant(familyId, variantId, params)
    val headerMode = EsBeautyLogic.headerMode(
        params,
        if (beauty == "dense") {
            EsHeaderMode.FIXED_COMPACT
        } else {
            EsHeaderMode.COLLAPSING
        },
    )
    val title = when (familyId) {
        "search" -> "Recherche"
        "explore" -> "Explorer"
        "library" -> "Bibliothèque"
        "history" -> "Historique"
        "extensions" -> "Extensions"
        "settings" -> "Paramètres"
        else -> workshopFamilyLabel(familyId)
    }
    val subtitle = when (familyId) {
        "search" -> "Sources interrogées (aperçu)"
        "explore" -> "Découverte d'abord (aperçu)"
        "library" -> "Collection · favoris (aperçu)"
        "history" -> "12 titres · reprendre (aperçu)"
        "extensions" -> "3 installées · 1 mise à jour (aperçu)"
        else -> "Aperçu fictif"
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EsScreenHeader(
            title = title,
            subtitle = subtitle,
            mode = headerMode,
            collapsed = false,
            inset = false,
        )
        // Une seule rangée de filtres, le reste en feuille (socle I).
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PreviewChip("Filtres (2)", selected = true)
            when (familyId) {
                "search" -> PreviewChip("Résultats seuls")
                "library" -> PreviewChip("Collection")
                "explore" -> PreviewChip("Catalogues")
                "history" -> PreviewChip("En cours")
                "extensions" -> PreviewChip("Installées")
                else -> PreviewChip("Tous")
            }
        }
        when {
            familyId == "search" && beauty == "calme" -> Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(t("Tendances (aperçu)"), style = MaterialTheme.typography.titleSmall)
                PosterRowMini(count = 3, heightDp = 92, ranked = true)
                PreviewNote("Page vide éditoriale, récents au focus du champ")
            }
            beauty == "dense" -> GridMini(columns = 4, rows = 2, heightDp = 60)
            beauty == "vitrine" -> PosterRowMini(count = 2, heightDp = 128)
            beauty == "liste" -> ListRowsMini(count = 3)
            beauty == "source" || beauty == "rangees" -> Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(t("Source A (aperçu)"), color = MaterialTheme.colorScheme.primary)
                PosterRowMini(count = 3, heightDp = 76)
                Text(t("Source B (aperçu)"), color = MaterialTheme.colorScheme.primary)
                PosterRowMini(count = 3, heightDp = 76)
            }
            beauty == "genres" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Action", "Romance", "Fantastique").forEachIndexed { i, genre ->
                    FakePoster(Modifier.weight(1f).height(88.dp), t(genre), i)
                }
            }
            beauty == "sources" -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ListRowsMini(count = 2, dense = true)
                PreviewNote("Santé des sources visible dans cette variante")
            }
            beauty == "contenu" -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PosterRowMini(count = 3, heightDp = 96)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewChip("Catalogues")
                    PreviewChip("Extensions")
                    PreviewChip("Sorties")
                }
                PreviewNote("Découverte d'abord, sources en second plan")
            }
            beauty == "dossiers" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("En cours", "Terminés", "À voir").forEachIndexed { i, label ->
                    Box(
                        Modifier.weight(1f).height(76.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(8.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        Text("▦ " + t(label), maxLines = 2)
                    }
                }
            }
            beauty == "statuts" -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(t("En cours"), style = MaterialTheme.typography.titleSmall)
                PosterRowMini(count = 3, heightDp = 76)
                Text(t("À voir"), style = MaterialTheme.typography.titleSmall)
                PosterRowMini(count = 3, heightDp = 76)
            }
            beauty == "journal" -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewChip("12 h cette semaine", selected = true)
                    PreviewChip("Série 4 jours")
                }
                ListRowsMini(count = 2, dense = true)
            }
            beauty == "magasin" -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ListRowsMini(count = 2)
                PreviewNote("Méta courte : version, dépôt, santé si testée")
            }
            beauty == "grille" -> GridMini(columns = 3, rows = 2, heightDp = 72)
            beauty == "calme" -> PosterRowMini(count = 3, heightDp = 96)
            else -> PosterRowMini(count = 3, heightDp = 88)
        }
        PreviewNote(
            "Variante " + beauty + " · en-tête " + when (headerMode) {
                EsHeaderMode.FIXED_COMPACT -> "fixe compact"
                EsHeaderMode.COLLAPSING -> "rétractable"
                EsHeaderMode.FLOATING_GLASS -> "flottant verre"
            } + " (aperçu, données fictives)",
        )
    }
}

// ----------------------------------------------------------------- lecteur

/**
 * Lecteur : spécification d'aperçu du chantier J
 * ([PlayerThemePreviews.specFor]) — taille du bouton lecture, style de
 * dock, libellés, verre, anneau TV, voile — et vraie [PlayerSeekBar].
 * Fond moitié clair / moitié sombre pour juger le voile.
 */
@Composable
internal fun WorkshopPlayerPreview14(variantId: String) {
    val theme = ThemeProvider.of(variantId)
    val spec = PlayerThemePreviews.specFor(theme)
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF101820)),
    ) {
        Row(Modifier.fillMaxWidth().height(168.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF2A3648)))
            Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFD8DEE8)))
        }
        Box(
            Modifier.fillMaxWidth().height(168.dp)
                .background(Color.Black.copy(alpha = spec.scrimAlpha * 0.55f)),
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (variantId != "gestes") {
                Text(
                    t("Titre fictif d'aperçu"),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
            } else {
                PreviewNote("Titre masqué dans cet habillage")
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (variantId != "gestes" && variantId != "minimal") {
                    Text("⏮", color = Color.White, style = MaterialTheme.typography.titleLarge)
                }
                Box(
                    Modifier.padding(horizontal = 14.dp)
                        .size((spec.playSizeDp / 1.6f).toInt().coerceIn(40, 64).dp)
                        .clip(CircleShape)
                        .background(
                            if (spec.glassDock) {
                                scheme.primary.copy(alpha = 0.85f)
                            } else {
                                Color.White.copy(alpha = 0.18f)
                            },
                        )
                        .border(
                            if (spec.tvFocusRing) 3.dp else 1.dp,
                            if (spec.tvFocusRing) scheme.primary else Color.White.copy(alpha = 0.4f),
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("▶", color = Color.White, style = MaterialTheme.typography.titleLarge)
                }
                if (variantId != "gestes" && variantId != "minimal") {
                    Text("⏭", color = Color.White, style = MaterialTheme.typography.titleLarge)
                }
            }
            // Dock selon le style de la spécification.
            val dockLabels = if (spec.showDockLabels) {
                listOf("Qualité", "Sous-titres", "Audio", "Vitesse")
            } else {
                listOf("⚙", "CC", "♪", "1×", "⋯")
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                Row(
                    Modifier
                        .clip(
                            RoundedCornerShape(
                                if (variantId == "cinematique") 28.dp else 14.dp,
                            ),
                        )
                        .background(
                            when {
                                spec.glassDock -> scheme.primary.copy(alpha = 0.30f)
                                spec.dockStyle == "nu" -> Color.Transparent
                                else -> Color.White.copy(alpha = 0.16f)
                            },
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    dockLabels.forEach { label ->
                        Text(
                            t(label),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            PlayerSeekBar(
                state = PlayerControlsState(
                    positionMs = 754_000L,
                    bufferedPositionMs = 1_050_000L,
                    durationMs = 1_420_000L,
                    progressThickness = theme.progressThickness,
                ),
                actions = PlayerControlsActions(),
                accent = scheme.primary,
                inlineTimes = true,
            )
        }
    }
    PreviewNote(
        t(spec.description) + " (aperçu, fond clair/sombre)",
    )
}
