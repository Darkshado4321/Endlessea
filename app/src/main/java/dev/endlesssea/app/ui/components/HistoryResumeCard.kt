package dev.endlesssea.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.local.LocalVideoThumbnail

/**
 * §chantier H — carte historique / reprise **unique**, pilotée par la
 * déclaration [HistoryCardSpec] de la variante choisie.
 *
 * Même composable sur l'accueil (« Reprendre la lecture »), l'écran
 * historique et les aperçus (atelier, presets, panneau historique) :
 * l'aperçu montre donc le vrai rendu, avec des données factices
 * étiquetées par l'appelant et un fond dégradé local
 * ([previewPlaceholder]) — aucun réseau, aucun contenu par défaut.
 *
 * Actions : reprendre et retirer sont toujours présentes quand
 * l'appelant fournit les callbacks, sous la forme déclarée par la
 * variante (bouton Reprendre, icônes 48 dp, ou boutons texte du rendu
 * historique actuel). Aucune animation propre, aucun flou ajouté :
 * le verre éventuel est celui, borné, de [GlassCard].
 */
data class HistoryCardData(
    val title: String,
    /** Libellé épisode/saison libre (« Saison 2 · Épisode 5 »), peut être vide. */
    val episodeLabel: String = "",
    val posterUrl: String? = null,
    /** Fichier local à vignetter quand il n'y a pas d'affiche (accueil). */
    val localThumbUri: String? = null,
    /** Progression 0f..1f. */
    val progress: Float = 0f,
    /** « 23 min restantes », vide si inconnu. */
    val remainingLabel: String = "",
    /** « 12:34 / 24:10 », vide si non fourni. */
    val positionLabel: String = "",
    val watched: Boolean = false,
    /** Date / ancienneté (« 12/12 · 21:04 », « hier »…). */
    val timeLabel: String = "",
    /** Résumé série (« 12 épisode(s) · 5 vu(s) »), mode groupé. */
    val seriesSummary: String? = null,
    /** Badge supplémentaire (« Suivant prêt · S2 E6 »). */
    val extraBadge: String? = null,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryResumeCard(
    variantId: String?,
    data: HistoryCardData,
    modifier: Modifier = Modifier,
    /** Contexte accueil : disposition/actions déclarées pour l'accueil. */
    forHome: Boolean = false,
    /** Aperçu : dégradé local à la place de l'image, aucune action réelle requise. */
    previewPlaceholder: Boolean = false,
    /** Largeur imposée (rangée accueil, aperçu borné) ; sinon pleine largeur. */
    cardWidthDp: Int? = null,
    onOpen: (() -> Unit)? = null,
    onResume: (() -> Unit)? = null,
    resumeLabel: String = "Reprendre",
    resumeTestTag: String? = null,
    onRemove: (() -> Unit)? = null,
    removeLabel: String = "Supprimer",
    onLongPress: (() -> Unit)? = null,
    extraActions: @Composable RowScope.() -> Unit = {},
) {
    val spec = HistoryCardSpec.forVariant(variantId)
    val layout = spec.layoutFor(forHome)
    val scale by UiTuning.cardScale.collectAsStateWithLifecycle()
    val progress = data.progress.coerceIn(0f, 1f)
    val percent = (progress * 100f).toInt().coerceIn(0, 100)
    val shape = RoundedCornerShape(if (layout == HistoryCardLayout.HERO) 20.dp else 16.dp)
    val widthModifier = if (cardWidthDp != null) {
        Modifier.width(cardWidthDp.dp)
    } else {
        Modifier.fillMaxWidth()
    }
    val shellModifier = modifier.then(widthModifier)

    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            when (layout) {
                HistoryCardLayout.HERO, HistoryCardLayout.LANDSCAPE -> {
                    val imageModifier = if (layout == HistoryCardLayout.HERO) {
                        val heroHeight = if (cardWidthDp != null) {
                            (cardWidthDp * 0.62f).coerceIn(72f, 148f)
                        } else {
                            148f * scale
                        }
                        Modifier.fillMaxWidth().height(heroHeight.dp)
                    } else {
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    }
                    HistoryCardImage(
                        spec = spec,
                        data = data,
                        percent = percent,
                        previewPlaceholder = previewPlaceholder,
                        // Image bornée à la taille affichée (avant : 800 dp
                        // par défaut même pour une vignette de rangée).
                        targetWidthDp = (cardWidthDp ?: 360).toFloat(),
                        targetHeightDp = 220f,
                        openLabel = if (onOpen != null) t("Ouvrir") + " : " + data.title else null,
                        modifier = imageModifier
                            .clip(RoundedCornerShape(12.dp))
                            .then(
                                if (onOpen != null || onLongPress != null) {
                                    Modifier.combinedClickable(
                                        onClick = { onOpen?.invoke() },
                                        onLongClick = onLongPress,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                    )
                    if (spec.progressStyle == HistoryProgressStyle.THICK_BAR) {
                        Spacer(Modifier.height(6.dp))
                        HistoryProgressBar(progress, thick = true)
                    }
                    Spacer(Modifier.height(8.dp))
                    HistoryCardTextBlock(
                        spec = spec,
                        data = data,
                        percent = percent,
                        forHome = forHome,
                        onOpen = onOpen,
                        onResume = onResume,
                        resumeLabel = resumeLabel,
                        resumeTestTag = resumeTestTag,
                        onRemove = onRemove,
                        removeLabel = removeLabel,
                        extraActions = extraActions,
                    )
                }
                HistoryCardLayout.POSTER, HistoryCardLayout.LINE, HistoryCardLayout.TEXT -> {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (layout != HistoryCardLayout.TEXT) {
                            val thumbWidth = when {
                                layout == HistoryCardLayout.LINE ->
                                    (if (spec.dense) 64f else 72f) * scale
                                spec.variantId == "poster_progress" -> 74f * scale
                                else -> 46f * scale
                            }
                            val thumbModifier = if (layout == HistoryCardLayout.LINE) {
                                Modifier.size(
                                    width = thumbWidth.dp,
                                    height = (thumbWidth * 9f / 16f).dp,
                                )
                            } else {
                                Modifier.size(
                                    width = thumbWidth.dp,
                                    height = (thumbWidth * 1.45f).dp,
                                )
                            }
                            HistoryCardImage(
                                spec = spec,
                                data = data,
                                percent = percent,
                                previewPlaceholder = previewPlaceholder,
                                targetWidthDp = thumbWidth,
                                targetHeightDp = thumbWidth * 1.45f,
                                openLabel = if (onOpen != null) t("Ouvrir") + " : " + data.title else null,
                                modifier = thumbModifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .then(
                                        if (onOpen != null || onLongPress != null) {
                                            Modifier.combinedClickable(
                                                onClick = { onOpen?.invoke() },
                                                onLongClick = onLongPress,
                                            )
                                        } else {
                                            Modifier
                                        },
                                    ),
                                small = true,
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Box(Modifier.weight(1f)) {
                            HistoryCardTextBlock(
                                spec = spec,
                                data = data,
                                percent = percent,
                                forHome = forHome,
                                onOpen = onOpen,
                                onResume = onResume,
                                resumeLabel = resumeLabel,
                                resumeTestTag = resumeTestTag,
                                onRemove = onRemove,
                                removeLabel = removeLabel,
                                extraActions = extraActions,
                            )
                        }
                    }
                }
            }
        }
    }

    val padding = PaddingValues(
        when {
            spec.dense -> 8.dp
            layout == HistoryCardLayout.HERO -> 10.dp
            else -> 12.dp
        },
    )
    if (spec.glassFor(forHome)) {
        GlassCard(
            modifier = shellModifier,
            cornerRadius = if (layout == HistoryCardLayout.HERO) 20.dp else 16.dp,
            contentPadding = padding,
        ) { content() }
    } else {
        Surface(
            modifier = shellModifier,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            tonalElevation = 0.dp,
        ) {
            Box(Modifier.padding(padding)) { content() }
        }
    }
}

@Composable
private fun HistoryCardImage(
    spec: HistoryCardSpec,
    data: HistoryCardData,
    percent: Int,
    previewPlaceholder: Boolean,
    modifier: Modifier,
    small: Boolean = false,
    targetWidthDp: Float = 360f,
    targetHeightDp: Float = 220f,
    /** Libellé quand l'image est cliquable (sinon aucun arrêt TalkBack). */
    openLabel: String? = null,
) {
    Box(
        modifier
            .then(
                if (openLabel != null) {
                    Modifier.semantics { contentDescription = openLabel }
                } else {
                    Modifier
                },
            )
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        when {
            !data.posterUrl.isNullOrBlank() -> SafeAsyncImage(
                url = data.posterUrl,
                // Décorative : le titre adjacent porte le sens, sans doublon.
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                targetWidthDp = targetWidthDp,
                targetHeightDp = targetHeightDp,
            )
            data.localThumbUri != null -> LocalVideoThumbnail(
                uri = data.localThumbUri,
                bytes = 0L,
                modifier = Modifier.fillMaxSize(),
            )
            previewPlaceholder -> Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f),
                            ),
                        ),
                    )
                    .padding(6.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                if (!small) {
                    Text(
                        data.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // Voile bas pour la lisibilité des badges sur image réelle.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)),
                    ),
                ),
        )
        val pill = if (spec.showEpisodePill) historyEpisodePill(data.episodeLabel) else ""
        if (pill.isNotBlank()) {
            HistoryBadge(
                text = pill,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
            )
        }
        if (data.watched || (spec.showPercent && percent in 1..99)) {
            HistoryBadge(
                text = if (data.watched) t("Vu") else "$percent%",
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                emphasized = data.watched,
            )
        }
        if (!data.extraBadge.isNullOrBlank()) {
            HistoryBadge(
                text = data.extraBadge,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 6.dp, bottom = 8.dp),
                emphasized = true,
            )
        }
        if (spec.progressStyle == HistoryProgressStyle.OVERLAY_FILET &&
            data.progress > 0f
        ) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(data.progress.coerceIn(0f, 1f))
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun HistoryBadge(
    text: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (emphasized) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Black.copy(alpha = 0.68f)
        },
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (emphasized) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                Color.White
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HistoryProgressBar(progress: Float, thick: Boolean) {
    val fraction = progress.coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = t("Progression")
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
            }
            .height(if (thick) 6.dp else 4.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(if (thick) 6.dp else 4.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun HistoryCardTextBlock(
    spec: HistoryCardSpec,
    data: HistoryCardData,
    percent: Int,
    forHome: Boolean,
    onOpen: (() -> Unit)?,
    onResume: (() -> Unit)?,
    resumeLabel: String,
    resumeTestTag: String?,
    onRemove: (() -> Unit)?,
    removeLabel: String,
    extraActions: @Composable RowScope.() -> Unit,
) {
    val actionStyle = spec.actionStyleFor(forHome)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                data.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .then(
                        if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier,
                    ),
            )
            if (data.watched) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        t("Vu"),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            // Accueil, carte paysage : bouton lecture plein à droite du
            // titre (rendu actuel `bootiful`, repris par les variantes
            // carte). Les variantes ligne gardent leurs icônes ci-dessous.
            if (forHome && actionStyle == HistoryActionStyle.ICONS &&
                !spec.isRowLayout(home = true) && onResume != null
            ) {
                Surface(
                    onClick = onResume,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .size(48.dp)
                        .then(
                            if (resumeTestTag != null) {
                                Modifier.testTag(resumeTestTag)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.PlayArrow, t(resumeLabel), Modifier.size(22.dp))
                    }
                }
            }
        }
        if (spec.showEpisodeLine && data.episodeLabel.isNotBlank()) {
            Text(
                data.episodeLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!data.seriesSummary.isNullOrBlank()) {
            Text(
                data.seriesSummary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val showRemaining = if (forHome) spec.homeShowRemaining else spec.showRemaining
        val metaParts = listOfNotNull(
            data.remainingLabel.takeIf {
                showRemaining && !data.watched && it.isNotBlank()
            },
            data.positionLabel.takeIf { it.isNotBlank() }?.let { pos ->
                if (spec.showPercent) "$pos ($percent%)" else pos
            },
            data.timeLabel.takeIf { spec.showTimeLabel && it.isNotBlank() },
        )
        if (metaParts.isNotEmpty()) {
            Text(
                metaParts.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (spec.progressStyle != HistoryProgressStyle.OVERLAY_FILET &&
            data.progress > 0f
        ) {
            Box(Modifier.padding(top = 3.dp)) {
                HistoryProgressBar(
                    data.progress,
                    thick = spec.progressStyle == HistoryProgressStyle.THICK_BAR,
                )
            }
        }
        // Actions reprendre / retirer, forme déclarée par la variante.
        when (actionStyle) {
            HistoryActionStyle.TEXT_BUTTONS -> {
                if (onRemove != null || onResume != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onRemove != null) {
                            TextButton(onClick = onRemove) { Text(t(removeLabel)) }
                        }
                        extraActions()
                        if (onResume != null) {
                            TextButton(
                                onClick = onResume,
                                modifier = if (resumeTestTag != null) {
                                    Modifier.testTag(resumeTestTag)
                                } else {
                                    Modifier
                                },
                            ) { Text(t(resumeLabel)) }
                        }
                    }
                }
            }
            HistoryActionStyle.RESUME_BUTTON -> {
                if (onResume != null || onRemove != null) {
                    Row(
                        Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onResume != null) {
                            Button(
                                onClick = onResume,
                                modifier = if (resumeTestTag != null) {
                                    Modifier.testTag(resumeTestTag)
                                } else {
                                    Modifier
                                },
                            ) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(t(resumeLabel), maxLines = 1, softWrap = false)
                            }
                        }
                        extraActions()
                        if (onRemove != null) {
                            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = t(removeLabel),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            HistoryActionStyle.ICONS -> {
                // En carte accueil, la lecture est déjà le bouton plein
                // ci-dessus ; en ligne, lecture + retirer en icônes.
                if (spec.isRowLayout(home = forHome) &&
                    (onResume != null || onRemove != null)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        extraActions()
                        if (onResume != null) {
                            IconButton(
                                onClick = onResume,
                                modifier = Modifier
                                    .size(48.dp)
                                    .then(
                                        if (resumeTestTag != null) {
                                            Modifier.testTag(resumeTestTag)
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    t(resumeLabel),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (onRemove != null) {
                            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    Icons.Filled.Delete,
                                    t(removeLabel),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Aperçu dédié d'une variante de carte historique : vraie carte, données
 * factices locales (titre/épisode/progression/restant), dégradé au lieu
 * d'image, actions inertes mais visibles. Borné par [cardWidthDp].
 */
@Composable
fun HistoryCardPreview(
    variantId: String?,
    modifier: Modifier = Modifier,
    cardWidthDp: Int? = 260,
    forHome: Boolean = false,
) {
    HistoryResumeCard(
        variantId = variantId,
        data = HistoryCardData(
            title = t("Titre fictif d'aperçu"),
            episodeLabel = t("Saison 2 · Épisode 5 (aperçu)"),
            progress = 0.53f,
            remainingLabel = t("23 min restantes (aperçu)"),
            positionLabel = "12:34 / 24:10",
            timeLabel = t("hier (aperçu)"),
        ),
        modifier = modifier,
        forHome = forHome,
        previewPlaceholder = true,
        cardWidthDp = cardWidthDp,
        onOpen = {},
        onResume = {},
        onRemove = {},
    )
}
