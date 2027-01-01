package dev.endlesssea.app.ui.details

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import dev.endlesssea.app.ui.focus.esFocusMemoryItem
import dev.endlesssea.app.ui.focus.esFocusRestorer
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.tracking.TitleExtras
import dev.endlesssea.app.ui.components.ExpandableText
import dev.endlesssea.extensions.api.model.CharacterCredit
import dev.endlesssea.extensions.api.model.MediaDetails
import kotlin.math.PI
import kotlin.math.sin

/**
 * §fiche-ignore-le-theme — Cette palette etait un bloc de couleurs ECRITES EN DUR
 * (0x80101E29, 0xFF8CD3FA...). Toute la fiche s'en servait, donc ni la palette
 * choisie par l'utilisateur ni le mode AMOLED n'avaient le moindre effet dessus :
 * la fiche restait bleu ardoise en toutes circonstances.
 *
 * Chaque teinte derive desormais du ColorScheme courant, en conservant exactement
 * les memes opacites qu'avant pour ne rien changer a l'aspect « verre ».
 * Les proprietes sont des accesseurs @Composable : tous les points d'appel sont
 * deja en contexte composable (y compris les lambdas `item { }` des LazyColumn).
 */
internal object DetailsGlassPalette {
    val CardBg: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.50f)
    val InnerCardBg: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.53f)
    val PillBg: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.60f)
    val FloatingBarBg: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
    val Border: Color
        @Composable get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val SoftText: Color
        @Composable get() = MaterialTheme.colorScheme.onSurface
    val MutedText: Color
        @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val SkyAccent: Color
        @Composable get() = MaterialTheme.colorScheme.primary
    val OnAccent: Color
        @Composable get() = MaterialTheme.colorScheme.onPrimary
}

/** Axe `info_style` courant, fourni par les contenus info/extras. */
internal val LocalDetailsInfoStyle = compositionLocalOf { "glass" }

/**
 * Carte de section de fiche. Le style suit l'axe `info_style`:
 * verre historique, à plat sans carte, liste dense, éditorial avec
 * filet d'accent. Même contenu, présentation réellement différente.
 */
@Composable
internal fun FrostedDetailCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    containerColor: Color = DetailsGlassPalette.CardBg,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    when (LocalDetailsInfoStyle.current) {
        "flat" -> Column(
            modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            content = content,
        )
        "list" -> Surface(
            modifier = modifier,
            shape = RoundedCornerShape(12.dp),
            color = DetailsGlassPalette.InnerCardBg,
            contentColor = DetailsGlassPalette.SoftText,
            border = BorderStroke(1.dp, DetailsGlassPalette.Border),
        ) {
            Column(
                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                content = content,
            )
        }
        "editorial" -> Row(modifier) {
            Box(
                Modifier.width(3.dp).height(48.dp)
                    .background(DetailsGlassPalette.SkyAccent),
            )
            Spacer(Modifier.width(14.dp))
            Column(
                Modifier.weight(1f).padding(vertical = 4.dp),
                content = content,
            )
        }
        else -> Surface(
            modifier = modifier,
            shape = RoundedCornerShape(cornerRadius),
            color = containerColor,
            contentColor = DetailsGlassPalette.SoftText,
            border = BorderStroke(1.dp, DetailsGlassPalette.Border),
        ) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
internal fun DetailsBottomFloatingTabs(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Libellés Aperçu / Épisodes au lieu de Info / Regarder. */
    overviewLabels: Boolean = false,
) {
    val tabs = listOf(
        Triple(
            0, t(if (overviewLabels) "Aperçu" else "Info"),
            Pair(Icons.Filled.Info, Icons.Outlined.Info),
        ),
        Triple(
            1, t(if (overviewLabels) "Épisodes" else "Regarder"),
            Pair(Icons.Filled.PlayArrow, Icons.Outlined.PlayArrow),
        ),
        Triple(
            2, t("Votre espace"),
            Pair(Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder),
        ),
    )
    Surface(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .shadow(8.dp, RoundedCornerShape(28.dp)),
        shape = RoundedCornerShape(28.dp),
        color = DetailsGlassPalette.FloatingBarBg,
        border = BorderStroke(1.dp, DetailsGlassPalette.SoftText.copy(alpha = 0.16f)),
    ) {
        Row(
            Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { (idx, label, icons) ->
                val selected = selectedTab == idx
                val pillColor by animateColorAsState(
                    targetValue = if (selected) DetailsGlassPalette.SkyAccent else Color.Transparent,
                    label = "details_tab_bg",
                )
                val fgColor = if (selected) DetailsGlassPalette.OnAccent else DetailsGlassPalette.MutedText
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(26.dp))
                        .background(pillColor)
                        .minimumInteractiveComponentSize()
                        .testTag("details_tab_$idx")
                        .clickable { onSelectTab(idx) }
                        .padding(horizontal = if (selected) 14.dp else 12.dp, vertical = 8.dp)
                        .animateContentSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (selected) icons.first else icons.second,
                        contentDescription = label,
                        tint = fgColor,
                        modifier = Modifier.size(18.dp),
                    )
                    if (selected) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = label,
                            color = fgColor,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}


/**
 * Onglets en haut de fiche (axe `tab_style` = top / overview_episodes) :
 * segmenté pleine largeur, libellés toujours visibles, cibles 48 dp,
 * état sélectionné plein. Remplace la pilule flottante du bas.
 */
@Composable
internal fun DetailsTopTabs(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    overviewLabels: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val labels = listOf(
        t(if (overviewLabels) "Aperçu" else "Info"),
        t(if (overviewLabels) "Épisodes" else "Regarder"),
        t("Votre espace"),
    )
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .testTag("details_top_tabs"),
        shape = RoundedCornerShape(18.dp),
        color = DetailsGlassPalette.PillBg,
        border = BorderStroke(1.dp, DetailsGlassPalette.Border),
    ) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            labels.forEachIndexed { index, label ->
                val selected = selectedTab == index
                Surface(
                    onClick = { onSelectTab(index) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        DetailsGlassPalette.SkyAccent
                    } else {
                        Color.Transparent
                    },
                    contentColor = if (selected) {
                        DetailsGlassPalette.OnAccent
                    } else {
                        DetailsGlassPalette.MutedText
                    },
                    modifier = Modifier.weight(1f).height(48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("details_top_tab_$index")
                        .semantics {
                            contentDescription = if (selected) {
                                "$label, ${t("sélectionné")}"
                            } else {
                                label
                            }
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailsInfoTabContent(
    state: DetailsUiState,
    watchedCount: Int,
    sourceName: String,
    isLocal: Boolean,
    extras: TitleExtras,
    onOpenExtension: () -> Unit,
    onGenreClick: (String) -> Unit = {},
    /** Blocs à rendre, dans l'ordre (défaut = ordre actuel). */
    blocks: List<String> = DetailsVariant.INFO_BLOCKS,
    /** Axes fiche : style d'infos et méta d'en-tête (anti-doublon). */
    axes: DetailsVariant.DetailsAxes = DetailsVariant.axes("ambiance"),
) {
    val details = state.details
    var visibleGenreCount by remember(details?.id, details?.genres?.size) {
        mutableStateOf(minOf(12, details?.genres?.size ?: 0))
    }
    val totalEpisodes = maxOf(details?.episodeCount ?: 0, state.episodes.size)
    val progress = if (totalEpisodes > 0) (watchedCount.toFloat() / totalEpisodes).coerceIn(0f, 1f) else 0f

    CompositionLocalProvider(LocalDetailsInfoStyle provides axes.infoStyle) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(
            if (axes.infoStyle == "list") 8.dp else 12.dp,
        ),
    ) {
        val ratingKnown = details?.rating != null
        val stillLoading = state.loading || details == null
        // §es-054 : blocs ordonnables/masquables via les params du
        // document UI ; sans params, ordre et rendu actuels exacts.
        blocks.forEach { block ->
            when (block) {
                "progress" -> {
            // 1. Watching progress card (matches screenshot wavy bar + episode CTA)
            FrostedDetailCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        t("Progression"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DetailsGlassPalette.SoftText,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "$watchedCount / ${if (totalEpisodes > 0) totalEpisodes else "?"}",
                        style = MaterialTheme.typography.titleSmall,
                        color = DetailsGlassPalette.SoftText,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(14.dp))
                WavyProgressLine(progress = progress, modifier = Modifier.fillMaxWidth().height(16.dp))
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val resumeText = when {
                        state.resumeHasProgress && !state.resumeLabel.isNullOrBlank() -> {
                            val cleaned = state.resumeLabel
                                .removePrefix("▶ ")
                                .removePrefix("Continuer — ")
                                .removePrefix("Continuer : ")
                                .trim()
                            "${t("Continuer")} : $cleaned"
                        }
                        state.episodes.isNotEmpty() ->
                            "${t("Prêt à regarder")} · ${totalEpisodes} ${t("épisodes")}"
                        else -> t("Aucun épisode prêt")
                    }
                    Text(
                        text = resumeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = DetailsGlassPalette.MutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
                }
                "rating" -> {
            // 2. Note, format et nombre d'episodes — uniquement ce qui est connu.
            //    Une note absente n'affiche plus « Non noté » : tant que la fiche
            //    charge on anime un bloc d'attente, et si la donnee n'existe pas
            //    la ligne disparait au lieu d'afficher un faux renseignement.
            if (ratingKnown || stillLoading) {
                FrostedDetailCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (ratingKnown) {
                            ScoreRing(score = details?.rating, modifier = Modifier.size(66.dp))
                            Spacer(Modifier.width(16.dp))
                        } else if (stillLoading) {
                            ShimmerBlock(Modifier.size(66.dp), cornerRadius = 33.dp)
                            Spacer(Modifier.width(16.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            if (ratingKnown) {
                                Text(t("Note"), style = MaterialTheme.typography.labelMedium, color = DetailsGlassPalette.MutedText)
                                Text(
                                    text = details?.rating?.let { scoreDescriptor(it) }.orEmpty(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = DetailsGlassPalette.SoftText,
                                )
                            } else if (stillLoading) {
                                ShimmerBlock(Modifier.fillMaxWidth(0.5f).height(13.dp), cornerRadius = 6.dp)
                                Spacer(Modifier.height(7.dp))
                                ShimmerBlock(Modifier.fillMaxWidth(0.75f).height(17.dp), cornerRadius = 6.dp)
                            }
                        }
                    }
                }
            }
                }
                "synopsis" -> {
            // 3. Synopsis — en attente, on anime des lignes plutot qu'un trou.
            if (details?.synopsis.isNullOrBlank() && stillLoading) {
                FrostedDetailCard(Modifier.fillMaxWidth()) {
                    Text(t("Synopsis"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DetailsGlassPalette.SoftText)
                    Spacer(Modifier.height(10.dp))
                    ShimmerTextLines(lines = 4, modifier = Modifier.fillMaxWidth())
                }
            }
            details?.synopsis
                ?.let(dev.endlesssea.core.text.DisplayText::plain)
                ?.takeIf { it.isNotBlank() }
                ?.let { synopsis ->
                var expanded by remember { mutableStateOf(false) }
                // §traduction : beaucoup d'extensions ne publient leur synopsis
                // qu'en anglais. On le bascule vers la langue choisie dans
                // l'application — quelle qu'elle soit, pas seulement le francais.
                // Le reglage est desactive par defaut et l'original reste a un
                // appui : une traduction automatique se trompe, elle ne doit
                // jamais effacer le texte de la source.
                val autoTranslate by dev.endlesssea.app.ui.components.UiTuning.autoTranslate.collectAsStateWithLifecycle()
                var showOriginal by remember(synopsis) { mutableStateOf(false) }
                val translation = dev.endlesssea.app.i18n.rememberAutoTranslated(synopsis, autoTranslate)
                val body = if (showOriginal) translation.original else translation.shown
                FrostedDetailCard(Modifier.fillMaxWidth()) {
                    Text(t("Synopsis"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DetailsGlassPalette.SoftText)
                    Spacer(Modifier.height(8.dp))
                    if (translation.translated) {
                        // Une seule cible 48 dp, libellée.
                        TextButton(
                            onClick = { showOriginal = !showOriginal },
                            modifier = Modifier.height(48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("details_synopsis_translation_toggle"),
                        ) {
                            Text(
                                text = if (showOriginal) {
                                    t("Voir la traduction")
                                } else {
                                    t("Traduit automatiquement · voir l'original")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = DetailsGlassPalette.SkyAccent,
                            )
                        }
                    }
                    Text(
                        text = markdownAnnotated(body),
                        style = if (axes.infoStyle == "editorial") {
                            MaterialTheme.typography.bodyLarge
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        color = DetailsGlassPalette.SoftText.copy(alpha = 0.90f),
                        maxLines = if (expanded) 40 else 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // Une seule bascule, pleine largeur, 48 dp.
                    TextButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("details_synopsis_expand"),
                    ) {
                        Text(
                            text = t(if (expanded) "Réduire" else "Lire la suite"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = DetailsGlassPalette.SkyAccent,
                        )
                    }
                }
            }
                }
                "genres" -> {
            // 4. Genres card
            if (!details?.genres.isNullOrEmpty()) {
                FrostedDetailCard(Modifier.fillMaxWidth()) {
                    Text(t("Genres"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DetailsGlassPalette.SoftText)
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        details?.genres.orEmpty().take(visibleGenreCount).forEach { genre ->
                            Surface(
                                onClick = { onGenreClick(genre) },
                                shape = RoundedCornerShape(20.dp),
                                color = DetailsGlassPalette.SkyAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, DetailsGlassPalette.SkyAccent.copy(alpha = 0.30f)),
                            ) {
                                Text(
                                    text = genre,
                                    color = DetailsGlassPalette.SkyAccent,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    val genreCount = details?.genres?.size ?: 0
                    if (visibleGenreCount < genreCount) {
                        TextButton(
                            onClick = {
                                visibleGenreCount = (visibleGenreCount + 12)
                                    .coerceAtMost(genreCount)
                            },
                            modifier = Modifier.fillMaxWidth()
                                .testTag("details_genres_show_more"),
                        ) {
                            Text(t("Afficher la suite") +
                                " (${genreCount - visibleGenreCount})")
                        }
                    }
                }
            }
                }
                "info" -> {
            // Informations non déjà dans l'en-tête : durée, saisons,
            // épisodes. Année/statut seulement si la méta d'en-tête
            // est masquée (sinon doublon avec les chips du hero).
            val hasYear = details?.year != null && axes.headerMeta == "none"
            val hasStatus = details?.status?.takeIf { it.name != "UNKNOWN" } != null &&
                axes.headerMeta == "none"
            val seasonCount = details?.seasons?.size ?: 0
            if (hasYear || hasStatus || state.inLibrary ||
                details?.durationMin != null || seasonCount > 0 ||
                totalEpisodes > 0
            ) {
                FrostedDetailCard(Modifier.fillMaxWidth()) {
                    Text(t("Informations"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DetailsGlassPalette.SoftText)
                    Spacer(Modifier.height(10.dp))
                    if (hasYear) {
                        InfoKeyValueRow(t("Année"), details?.year.toString())
                    }
                    if (hasStatus) {
                        InfoKeyValueRow(
                            t("Statut"),
                            t(mediaStatusLabel(details?.status?.name.orEmpty())),
                        )
                    }
                    details?.durationMin?.let {
                        InfoKeyValueRow(t("Durée"), "$it min")
                    }
                    if (seasonCount > 0) {
                        InfoKeyValueRow(t("Saisons"), seasonCount.toString())
                    }
                    if (totalEpisodes > 0) {
                        InfoKeyValueRow(t("Épisodes"), totalEpisodes.toString())
                    }
                    if (state.inLibrary) {
                        InfoKeyValueRow(
                            t("Suivi"), watchStatusLabel(state.libraryStatus),
                        )
                    }
                }
            }
                }
                "origin" -> {
            // Tout en bas, discretement : d'ou vient cette fiche.
            val originLabel = if (isLocal) t("Bibliothèque locale") else sourceName.ifBlank { "Endless Sea" }
            if (!isLocal && sourceName.isNotBlank()) {
                TextButton(
                    onClick = onOpenExtension,
                    modifier = Modifier.align(Alignment.Start).height(48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("details_origin_source"),
                ) {
                    Text(
                        text = originLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = DetailsGlassPalette.MutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    text = originLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = DetailsGlassPalette.MutedText.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Start)
                        .padding(top = 4.dp, bottom = 2.dp),
                )
            }
                }
                else -> Unit
            }
        }
    }
    }
}

@Composable
internal fun DetailsExtrasTabContent(
    details: MediaDetails?,
    extras: TitleExtras,
    deviceFiles: List<DeviceFileUi>,
    onPlayTrailer: (String, String) -> Unit,
    onDownloadExtra: (String, String) -> Unit,
    onDownloadThemes: () -> Unit,
    onPlayDeviceFile: (DeviceFileUi) -> Unit,
    onDeleteDeviceFile: (DeviceFileUi) -> Unit,
    onOpenCharacter: (CharacterCredit) -> Unit = {},
    /** Blocs à rendre, dans l'ordre (défaut = ordre actuel exact). */
    blocks: List<String> = DetailsVariant.EXTRA_BLOCKS,
    /** §restes-t2 (ES-055) : relations/recommandations + similaires locaux. */
    similar: List<DetailsRelatedTitle> = emptyList(),
    onOpenSimilar: (DetailsRelatedTitle) -> Unit = {},
    /** Axes fiche : style d'infos, personnages, similaires. */
    axes: DetailsVariant.DetailsAxes = DetailsVariant.axes("ambiance"),
) {
    val allCharacters = details?.characters.orEmpty()
    var visibleCharacterCount by remember(
        allCharacters.size,
        allCharacters.firstOrNull()?.name,
        axes.castStyle,
    ) { mutableStateOf(minOf(12, allCharacters.size)) }
    var visibleDeviceFileCount by remember(deviceFiles.size, deviceFiles.firstOrNull()?.label) {
        mutableStateOf(minOf(8, deviceFiles.size))
    }
    CompositionLocalProvider(LocalDetailsInfoStyle provides axes.infoStyle) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(
            if (axes.infoStyle == "list") 8.dp else 12.dp,
        ),
    ) {
        blocks.forEach { block ->
            when (block) {
                "trailer" -> {
            val trailer = details?.trailerUrl ?: extras.trailerUrl
            if (!trailer.isNullOrBlank()) {
                val trailerTitle = t("Bande-annonce")
                FrostedDetailCard(Modifier.fillMaxWidth()) {
                    Text(trailerTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DetailsGlassPalette.SoftText)
                    Spacer(Modifier.height(8.dp))
                    ExtraNavTile(
                        icon = Icons.Filled.Movie,
                        title = t("Lire la bande-annonce"),
                        subtitle = t("Lecteur vidéo intégré"),
                        onClick = { onPlayTrailer(trailer, trailerTitle) },
                    )
                }
            }
                }
                "extras" -> {
            if (extras.loading || extras.hasContent || extras.error != null) {
                FrostedDetailCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 14.dp, horizontal = 4.dp)) {
                    TitleExtrasPanel(
                        extras = extras,
                        onPlay = onPlayTrailer,
                        onDownload = onDownloadExtra,
                        onDownloadThemes = onDownloadThemes,
                    )
                }
            }
                }
                "characters" -> {
            val characters = allCharacters
            if (characters.isNotEmpty()) {
                FrostedDetailCard(Modifier.fillMaxWidth()) {
                    Text("${t("Personnages")} (${characters.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DetailsGlassPalette.SoftText)
                    Spacer(Modifier.height(10.dp))
                    when (axes.castStyle) {
                        "list" -> Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            characters.take(visibleCharacterCount).forEach { credit ->
                                FrostedCharacterTile(
                                    credit, onClick = { onOpenCharacter(credit) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        "grid" -> Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            characters.take(visibleCharacterCount).chunked(2).forEach { pair ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pair.forEach { credit ->
                                        FrostedCharacterTile(
                                            credit,
                                            onClick = { onOpenCharacter(credit) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        else -> LazyRow(
                            modifier = Modifier.esFocusRestorer(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(characters) { credit ->
                                FrostedCharacterTile(
                                    credit, onClick = { onOpenCharacter(credit) },
                                )
                            }
                        }
                    }
                    if (axes.castStyle in setOf("list", "grid") &&
                        visibleCharacterCount < characters.size
                    ) {
                        TextButton(
                            onClick = {
                                visibleCharacterCount =
                                    (visibleCharacterCount + 12).coerceAtMost(characters.size)
                            },
                            modifier = Modifier.fillMaxWidth()
                                .testTag("details_characters_show_more"),
                        ) {
                            Text(t("Afficher la suite") + " (${characters.size - visibleCharacterCount})")
                        }
                    }
                }
            }
                }
                "device" -> {
            if (deviceFiles.isNotEmpty()) {
                FrostedDetailCard(Modifier.fillMaxWidth()) {
                    Text(t("Sur l'appareil"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DetailsGlassPalette.SoftText)
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        deviceFiles.take(visibleDeviceFileCount).forEach { file ->
                            @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = DetailsGlassPalette.InnerCardBg,
                                border = BorderStroke(1.dp, DetailsGlassPalette.Border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = { onPlayDeviceFile(file) },
                                        onLongClick = { onDeleteDeviceFile(file) },
                                    ),
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Download, null, tint = DetailsGlassPalette.SkyAccent)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        ExpandableText(text = file.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, dialogTitle = t("Fichier sur l'appareil"))
                                        Text(
                                            file.location.ifBlank { t("Stockage de l'appareil") },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = DetailsGlassPalette.MutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(onClick = { onPlayDeviceFile(file) }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Filled.PlayArrow, t("Lire"), tint = DetailsGlassPalette.SkyAccent)
                                    }
                                }
                            }
                        }
                        if (visibleDeviceFileCount < deviceFiles.size) {
                            TextButton(
                                onClick = {
                                    visibleDeviceFileCount =
                                        (visibleDeviceFileCount + 8).coerceAtMost(deviceFiles.size)
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .testTag("details_device_files_show_more"),
                            ) {
                                Text(t("Afficher la suite") + " (${deviceFiles.size - visibleDeviceFileCount})")
                            }
                        }
                    }
                }
            }
                }
                "similar" -> {
            // §restes-t2 (ES-055) : relations/recommandations de la
            // requête AniList déjà faite + similaires locaux par genres.
            // Aucune donnée = bloc honnête, pas de placeholder inventé.
            FrostedDetailCard(Modifier.fillMaxWidth()) {
                Text(
                    t("Similaires et relations"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = DetailsGlassPalette.SoftText,
                )
                Spacer(Modifier.height(8.dp))
                if (similar.isEmpty()) {
                    Text(
                        t("Aucun titre similaire connu pour le moment : ni relation publique identifiée, ni titre local partageant ses genres."),
                        style = MaterialTheme.typography.bodySmall,
                        color = DetailsGlassPalette.MutedText,
                        modifier = Modifier.testTag("details_similar_empty"),
                    )
                } else {
                    val order = DetailsSimilar.watchOrder(
                        details?.title.orEmpty(), similar,
                    )
                    if (order.isNotEmpty()) {
                        Text(
                            t("Ordre de visionnage (relations publiques)") +
                                " : " + order.joinToString(" → ") { (step, title) ->
                                if (step == "Vous êtes ici") {
                                    "【$title】"
                                } else {
                                    "$title (${t(step)})"
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = DetailsGlassPalette.MutedText,
                            modifier = Modifier.testTag("details_watch_order"),
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    SimilarTitles(
                        similar = similar,
                        style = axes.similarStyle,
                        onOpenSimilar = onOpenSimilar,
                    )
                    Text(
                        t("Toucher un titre local ouvre sa fiche ; sinon, recherche dans vos sources (aucun appariement deviné)."),
                        style = MaterialTheme.typography.bodySmall,
                        color = DetailsGlassPalette.MutedText,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
                }
                else -> Unit
            }
        }
    }
    }
}


/**
 * Similaires/relations selon l'axe `similar_style`: rangée
 * d'affiches historique, cartes paysage, liste, grille, classé
 * numéroté. Sémantique fusionnée par titre, images bornées.
 */
@Composable
private fun SimilarTitles(
    similar: List<DetailsRelatedTitle>,
    style: String,
    onOpenSimilar: (DetailsRelatedTitle) -> Unit,
) {
    var visibleSimilarCount by remember(similar.size, similar.firstOrNull()?.title, style) {
        mutableStateOf(minOf(12, similar.size))
    }
    fun metaOf(item: DetailsRelatedTitle): String = listOfNotNull(
        t(item.relation),
        item.year?.toString(),
        item.rating?.let { "★ %.1f".format(it) },
    ).joinToString(" · ")

    @Composable
    fun Poster(item: DetailsRelatedTitle, width: Int, height: Int) {
        Box(
            Modifier.width(width.dp).height(height.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(DetailsGlassPalette.InnerCardBg),
        ) {
            if (!item.posterUrl.isNullOrBlank()) {
                SafeAsyncImage(
                    url = item.posterUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    targetWidthDp = width.toFloat(),
                    targetHeightDp = height.toFloat(),
                )
            }
        }
    }

    @Composable
    fun TitleMeta(item: DetailsRelatedTitle, modifier: Modifier = Modifier) {
        Column(modifier) {
            Text(
                item.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = DetailsGlassPalette.SoftText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                metaOf(item),
                style = MaterialTheme.typography.bodySmall,
                color = DetailsGlassPalette.MutedText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    fun ShowMoreSimilar() {
        if (visibleSimilarCount < similar.size) {
            TextButton(
                onClick = {
                    visibleSimilarCount =
                        (visibleSimilarCount + 12).coerceAtMost(similar.size)
                },
                modifier = Modifier.fillMaxWidth()
                    .testTag("details_similar_show_more"),
            ) {
                Text(t("Afficher la suite") + " (${similar.size - visibleSimilarCount})")
            }
        }
    }

    when (style) {
        "list" -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            similar.take(visibleSimilarCount).forEach { item ->
                Surface(
                    onClick = { onOpenSimilar(item) },
                    shape = RoundedCornerShape(14.dp),
                    color = DetailsGlassPalette.InnerCardBg,
                    border = BorderStroke(1.dp, DetailsGlassPalette.Border),
                    modifier = Modifier.fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .esFocusMemoryItem("similar:${item.title}")
                        .testTag("details_similar_${item.title}")
                        .semantics {
                            contentDescription = "${item.title} · ${metaOf(item)}"
                        },
                ) {
                    Row(
                        Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Poster(item, width = 46, height = 66)
                        Spacer(Modifier.width(12.dp))
                        TitleMeta(item, Modifier.weight(1f))
                    }
                }
            }
            ShowMoreSimilar()
        }
        "grid" -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            similar.take(visibleSimilarCount).chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { item ->
                        Column(
                            Modifier.weight(1f)
                                .esFocusMemoryItem("similar:${item.title}")
                                .semantics {
                                    contentDescription =
                                        "${item.title} · ${metaOf(item)}"
                                }
                                .clickable { onOpenSimilar(item) }
                                .testTag("details_similar_${item.title}"),
                        ) {
                            Box(
                                Modifier.fillMaxWidth().height(146.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(DetailsGlassPalette.InnerCardBg),
                            ) {
                                if (!item.posterUrl.isNullOrBlank()) {
                                    SafeAsyncImage(
                                        url = item.posterUrl,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                        targetWidthDp = 130f,
                                        targetHeightDp = 146f,
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            TitleMeta(item)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            ShowMoreSimilar()
        }
        "card_row" -> LazyRow(
            modifier = Modifier.esFocusRestorer(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(similar, key = { it.relationType + ":" + it.title }) { item ->
                Column(
                    Modifier.width(220.dp)
                        .esFocusMemoryItem("similar:${item.title}")
                        .semantics {
                            contentDescription = "${item.title} · ${metaOf(item)}"
                        }
                        .clickable { onOpenSimilar(item) }
                        .testTag("details_similar_${item.title}"),
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(124.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(DetailsGlassPalette.InnerCardBg),
                    ) {
                        if (!item.posterUrl.isNullOrBlank()) {
                            SafeAsyncImage(
                                url = item.posterUrl,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                targetWidthDp = 220f,
                                targetHeightDp = 124f,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    TitleMeta(item)
                }
            }
        }
        "ranked" -> LazyRow(
            modifier = Modifier.esFocusRestorer(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(similar, key = { it.relationType + ":" + it.title }) { item ->
                val index = similar.indexOf(item)
                Row(
                    Modifier.esFocusMemoryItem("similar:${item.title}")
                        .semantics {
                            contentDescription =
                                "${index + 1}. ${item.title} · ${metaOf(item)}"
                        }
                        .clickable { onOpenSimilar(item) }
                        .testTag("details_similar_${item.title}"),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Black,
                        color = DetailsGlassPalette.SkyAccent.copy(alpha = 0.85f),
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(4.dp))
                    Column(Modifier.width(104.dp)) {
                        Poster(item, width = 104, height = 146)
                        Spacer(Modifier.height(6.dp))
                        TitleMeta(item)
                    }
                }
            }
        }
        else -> LazyRow(
            modifier = Modifier.esFocusRestorer(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(similar, key = { it.relationType + ":" + it.title }) { item ->
                Column(
                    Modifier.width(104.dp)
                        .esFocusMemoryItem("similar:${item.title}")
                        .semantics {
                            contentDescription = "${item.title} · ${metaOf(item)}"
                        }
                        .clickable { onOpenSimilar(item) }
                        .testTag("details_similar_${item.title}"),
                ) {
                    Poster(item, width = 104, height = 146)
                    Spacer(Modifier.height(6.dp))
                    TitleMeta(item)
                }
            }
        }
    }
}

@Composable
private fun FrostedStatSubCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = DetailsGlassPalette.InnerCardBg,
        border = BorderStroke(1.dp, DetailsGlassPalette.SoftText.copy(alpha = 0.09f)),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = DetailsGlassPalette.MutedText)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = DetailsGlassPalette.SoftText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ExtraNavTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = DetailsGlassPalette.InnerCardBg,
        border = BorderStroke(1.dp, DetailsGlassPalette.SoftText.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(DetailsGlassPalette.SoftText.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = DetailsGlassPalette.SkyAccent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = DetailsGlassPalette.SoftText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DetailsGlassPalette.MutedText, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = DetailsGlassPalette.MutedText)
        }
    }
}

@Composable
private fun InfoKeyValueRow(label: String, value: String, clickable: Boolean = false, onClick: () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = DetailsGlassPalette.MutedText, modifier = Modifier.width(110.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (clickable) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.SoftText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ScoreRing(score: Double?, modifier: Modifier = Modifier) {
    val normalized = ((score ?: 0.0) / 10.0).toFloat().coerceIn(0f, 1f)
    val trackColor = DetailsGlassPalette.SoftText.copy(alpha = 0.14f)
    val accentColor = DetailsGlassPalette.SkyAccent
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 5.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (normalized > 0f) {
                drawArc(
                    color = accentColor,
                    startAngle = -90f,
                    sweepAngle = 360f * normalized,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = score?.let { "%.1f".format(it) } ?: "0.0",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = DetailsGlassPalette.SoftText,
        )
    }
}

@Composable
private fun WavyProgressLine(progress: Float, modifier: Modifier = Modifier) {
    val trackColor = DetailsGlassPalette.SoftText.copy(alpha = 0.14f)
    val accentColor = DetailsGlassPalette.SkyAccent
    Canvas(modifier) {
        val midY = size.height / 2f
        val amp = 2.4.dp.toPx()
        val freq = (2f * PI / 22.dp.toPx()).toFloat()
        val steps = 64
        val trackPath = Path()
        val fillPath = Path()
        val fillEndX = size.width * progress.coerceIn(0f, 1f)
        for (i in 0..steps) {
            val x = size.width * i / steps
            val y = midY + sin(x * freq) * amp
            if (i == 0) {
                trackPath.moveTo(x, y)
                fillPath.moveTo(x, y)
            } else {
                trackPath.lineTo(x, y)
                if (x <= fillEndX) fillPath.lineTo(x, y)
            }
        }
        drawPath(trackPath, color = trackColor, style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round))
        if (progress > 0.01f) {
            drawPath(fillPath, color = accentColor, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun FrostedCharacterTile(
    credit: CharacterCredit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Les castings etaient inertes : ils ouvrent desormais une fiche.
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = DetailsGlassPalette.InnerCardBg,
        border = BorderStroke(1.dp, DetailsGlassPalette.Border),
        modifier = modifier.minimumInteractiveComponentSize()
            .testTag("character_tile"),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(CircleShape).background(DetailsGlassPalette.SoftText.copy(alpha = 0.08f))) {
                SafeAsyncImage(url = credit.imageUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, targetWidthDp = 46f, targetHeightDp = 46f)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(t(credit.name), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = DetailsGlassPalette.SoftText, maxLines = 1)
                credit.voiceActor?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DetailsGlassPalette.MutedText, maxLines = 1)
                }
                if (credit.role.isNotBlank()) {
                    Text(credit.role, style = MaterialTheme.typography.labelSmall, color = DetailsGlassPalette.SkyAccent)
                }
            }
        }
    }
}

@Composable
private fun scoreDescriptor(score: Double): String = when {
    score >= 8.5 -> t("Chef-d'œuvre")
    score >= 7.5 -> t("Très apprécié")
    score >= 6.0 -> t("Populaire")
    score > 0.0 -> t("Correct")
    else -> t("Non noté")
}

// ---------------------------------------------------------------------
// Attente de metadonnees
// ---------------------------------------------------------------------

/**
 * Bloc gris anime, en attendant une donnee qui arrive plus tard (bande-annonce,
 * note, synopsis enrichi). Mieux qu'un vide : l'utilisateur voit qu'il se passe
 * quelque chose, et mieux qu'un texte creux comme « Non noté », qui ressemble a
 * une reponse definitive alors que la donnee est seulement en route.
 */
@Composable
internal fun ShimmerBlock(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
) {
    // ES-164 : mouvement réduit = bloc statique, aucun balayage.
    if (!dev.endlesssea.app.ui.motion.LocalAppMotion.current.loop) {
        Box(
            modifier
                .clip(RoundedCornerShape(cornerRadius))
                .background(DetailsGlassPalette.SoftText.copy(alpha = 0.10f)),
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "chargement-metadonnees")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "balayage",
    )
    val base = DetailsGlassPalette.SoftText.copy(alpha = 0.07f)
    val crest = DetailsGlassPalette.SoftText.copy(alpha = 0.17f)
    Box(
        modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(base, crest, base),
                    start = Offset(x = -600f + shift * 1800f, y = 0f),
                    end = Offset(x = -200f + shift * 1800f, y = 220f),
                ),
            ),
    )
}

/** Quelques lignes de texte en attente, de largeurs inegales comme un vrai paragraphe. */
@Composable
internal fun ShimmerTextLines(lines: Int = 3, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(lines) { index ->
            val fraction = when (index) {
                lines - 1 -> 0.55f
                0 -> 1f
                else -> 0.92f
            }
            ShimmerBlock(Modifier.fillMaxWidth(fraction).height(12.dp), cornerRadius = 6.dp)
        }
    }
}
