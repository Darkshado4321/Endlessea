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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.runtime.collectAsState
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

internal object DetailsGlassPalette {
    val CardBg = Color(0x80101E29)
    val InnerCardBg = Color(0x880B151D)
    val PillBg = Color(0x9912202B)
    val FloatingBarBg = Color(0xE00D1923)
    val Border = Color.White.copy(alpha = 0.14f)
    val SoftText = Color(0xFFEAF2F8)
    val MutedText = Color(0xFFA7BCCB)
    val SkyAccent = Color(0xFF8CD3FA)
}

@Composable
internal fun FrostedDetailCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    containerColor: Color = DetailsGlassPalette.CardBg,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        contentColor = DetailsGlassPalette.SoftText,
        border = BorderStroke(1.dp, DetailsGlassPalette.Border),
    ) {
        Column(Modifier.padding(contentPadding), content = content)
    }
}

@Composable
internal fun DetailsBottomFloatingTabs(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // « Plus » a disparu : son contenu est passe a la suite d'Info.
    val tabs = listOf(
        Triple(0, t("Info"), Pair(Icons.Filled.Info, Icons.Outlined.Info)),
        Triple(1, t("Regarder"), Pair(Icons.Filled.PlayArrow, Icons.Outlined.PlayArrow)),
    )
    Surface(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .shadow(14.dp, RoundedCornerShape(32.dp)),
        shape = RoundedCornerShape(32.dp),
        color = DetailsGlassPalette.FloatingBarBg,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
    ) {
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { (idx, label, icons) ->
                val selected = selectedTab == idx
                val pillColor by animateColorAsState(
                    targetValue = if (selected) DetailsGlassPalette.SkyAccent else Color.Transparent,
                    label = "details_tab_bg",
                )
                val fgColor = if (selected) Color(0xFF082030) else DetailsGlassPalette.MutedText
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(26.dp))
                        .background(pillColor)
                        .minimumInteractiveComponentSize()
                        .testTag("details_tab_$idx")
                        .clickable { onSelectTab(idx) }
                        .padding(horizontal = if (selected) 18.dp else 16.dp, vertical = 10.dp)
                        .animateContentSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (selected) icons.first else icons.second,
                        contentDescription = label,
                        tint = fgColor,
                        modifier = Modifier.size(20.dp),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailsInfoTabContent(
    state: DetailsUiState,
    watchedCount: Int,
    sourceName: String,
    isLocal: Boolean,
    extras: TitleExtras,
    onPlayMain: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenTracking: () -> Unit,
    onOpenParams: () -> Unit,
    onOpenTrailer: (String) -> Unit,
    onOpenExtras: () -> Unit,
    onOpenExtension: () -> Unit,
) {
    val details = state.details
    val totalEpisodes = maxOf(details?.episodeCount ?: 0, state.episodes.size)
    val progress = if (totalEpisodes > 0) (watchedCount.toFloat() / totalEpisodes).coerceIn(0f, 1f) else 0f

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Watching progress card (matches screenshot wavy bar + episode CTA)
        FrostedDetailCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t("Progression"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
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
                    state.resumeHasProgress && !state.resumeLabel.isNullOrBlank() ->
                        "${t("Continuer")} : ${state.resumeLabel}"
                    state.episodes.isNotEmpty() ->
                        "${t("Commencer")} : ${t("épisode")} 1"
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
                val playEnabled = state.episodes.isNotEmpty() || state.deviceFiles.isNotEmpty()
                Surface(
                    onClick = onPlayMain,
                    enabled = playEnabled,
                    shape = RoundedCornerShape(20.dp),
                    color = if (playEnabled) DetailsGlassPalette.SkyAccent else Color.White.copy(alpha = 0.14f),
                    contentColor = Color(0xFF071E2C),
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("details_play_button"),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(playButtonLabel(state), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // 2. Note, format et nombre d'episodes — uniquement ce qui est connu.
        //    Une note absente n'affiche plus « Non noté » : tant que la fiche
        //    charge on anime un bloc d'attente, et si la donnee n'existe pas
        //    la ligne disparait au lieu d'afficher un faux renseignement.
        val ratingKnown = details?.rating != null
        val formatKnown = details?.type != null
        val episodesKnown = totalEpisodes > 0
        val stillLoading = state.loading || details == null
        if (ratingKnown || formatKnown || episodesKnown || stillLoading) {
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
                                color = Color.White,
                            )
                        } else if (stillLoading) {
                            ShimmerBlock(Modifier.fillMaxWidth(0.5f).height(13.dp), cornerRadius = 6.dp)
                            Spacer(Modifier.height(7.dp))
                            ShimmerBlock(Modifier.fillMaxWidth(0.75f).height(17.dp), cornerRadius = 6.dp)
                        }
                        val studios = details?.studios?.filter { it.isNotBlank() }?.take(2)?.joinToString(" · ")
                        if (!studios.isNullOrBlank()) {
                            Text(studios, style = MaterialTheme.typography.bodySmall, color = DetailsGlassPalette.MutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (state.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = t("Favori"),
                            tint = if (state.favorite) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.MutedText,
                        )
                    }
                }
                if (formatKnown || episodesKnown) {
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (formatKnown) {
                            FrostedStatSubCard(
                                label = t("FORMAT"),
                                value = details?.type?.name.orEmpty(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (episodesKnown) {
                            FrostedStatSubCard(
                                label = t("ÉPISODES"),
                                value = totalEpisodes.toString(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // 3. Synopsis — en attente, on anime des lignes plutot qu'un trou.
        if (details?.synopsis.isNullOrBlank() && stillLoading) {
            FrostedDetailCard(Modifier.fillMaxWidth()) {
                Text(t("Synopsis"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(10.dp))
                ShimmerTextLines(lines = 4, modifier = Modifier.fillMaxWidth())
            }
        }
        details?.synopsis?.takeIf { it.isNotBlank() }?.let { synopsis ->
            var expanded by remember { mutableStateOf(false) }
            // §traduction : beaucoup d'extensions ne publient leur synopsis
            // qu'en anglais. On le bascule vers la langue choisie dans
            // l'application — quelle qu'elle soit, pas seulement le francais.
            // Le reglage est desactive par defaut et l'original reste a un
            // appui : une traduction automatique se trompe, elle ne doit
            // jamais effacer le texte de la source.
            val autoTranslate by dev.endlesssea.app.ui.components.UiTuning.autoTranslate.collectAsState()
            var showOriginal by remember(synopsis) { mutableStateOf(false) }
            val translation = dev.endlesssea.app.i18n.rememberAutoTranslated(synopsis, autoTranslate)
            val body = if (showOriginal) translation.original else translation.shown
            FrostedDetailCard(Modifier.fillMaxWidth()) {
                Text(t("Synopsis"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(8.dp))
                if (translation.translated) {
                    Text(
                        text = if (showOriginal) t("Original") else t("Traduit automatiquement · voir l'original"),
                        style = MaterialTheme.typography.labelSmall,
                        color = DetailsGlassPalette.SkyAccent,
                        modifier = Modifier
                            .clickable { showOriginal = !showOriginal }
                            .padding(bottom = 6.dp),
                    )
                }
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = DetailsGlassPalette.SoftText.copy(alpha = 0.90f),
                    maxLines = if (expanded) 40 else 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { expanded = !expanded },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = t(if (expanded) "Réduire" else "Lire la suite"),
                    style = MaterialTheme.typography.labelLarge,
                    color = DetailsGlassPalette.SkyAccent,
                    modifier = Modifier.clickable { expanded = !expanded }.padding(vertical = 2.dp),
                )
            }
        }

        // 4. Genres card
        if (!details?.genres.isNullOrEmpty()) {
            FrostedDetailCard(Modifier.fillMaxWidth()) {
                Text(t("Genres"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    details?.genres.orEmpty().forEach { genre ->
                        Surface(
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
            }
        }

        // 5. Informations — la source est partie tout en bas ; la carte ne
        //    s'affiche que si elle a vraiment quelque chose a dire.
        val hasYear = details?.year != null
        val hasStatus = details?.status?.takeIf { it.name != "UNKNOWN" } != null
        if (hasYear || hasStatus || state.inLibrary) {
            FrostedDetailCard(Modifier.fillMaxWidth()) {
                Text(t("Informations"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(10.dp))
                details?.year?.let { InfoKeyValueRow(t("Année"), it.toString()) }
                details?.status?.takeIf { it.name != "UNKNOWN" }?.let { InfoKeyValueRow(t("Statut"), t(mediaStatusLabel(it.name))) }
                if (state.inLibrary) InfoKeyValueRow(t("Suivi"), watchStatusLabel(state.libraryStatus))
            }
        }

        // 6. Extras card (matches screenshot 3 inner icon cards with chevron)
        val trailer = details?.trailerUrl ?: extras.trailerUrl
        FrostedDetailCard(Modifier.fillMaxWidth()) {
            Text(t("Extras"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!trailer.isNullOrBlank()) {
                    ExtraNavTile(
                        icon = Icons.Filled.Movie,
                        title = t("Bande-annonce"),
                        subtitle = t("Lire dans l'application"),
                        onClick = { onOpenTrailer(trailer) },
                    )
                } else if (extras.loading) {
                    // La bande-annonce arrive souvent apres le reste : on montre
                    // l'attente au lieu de laisser croire qu'il n'y en a pas.
                    ShimmerBlock(Modifier.fillMaxWidth().height(58.dp), cornerRadius = 14.dp)
                }
                val hasThemes = extras.openings.isNotEmpty() || extras.endings.isNotEmpty()
                if (hasThemes) {
                    ExtraNavTile(
                        icon = Icons.Filled.MusicNote,
                        title = t("Openings & Endings"),
                        subtitle = "${extras.openings.size} OP · ${extras.endings.size} ED",
                        onClick = onOpenExtras,
                    )
                } else if (extras.loading) {
                    ShimmerBlock(Modifier.fillMaxWidth().height(58.dp), cornerRadius = 14.dp)
                }
                ExtraNavTile(
                    icon = Icons.Filled.Bookmark,
                    title = t("Suivi & Tracker"),
                    subtitle = t("Synchroniser votre progression"),
                    onClick = onOpenTracking,
                )
                ExtraNavTile(
                    icon = Icons.Filled.Tune,
                    title = t("Réglages de la fiche"),
                    subtitle = t("Serveurs, métadonnées & options"),
                    onClick = onOpenParams,
                )
            }
        }

        // Tout en bas, discretement : d'ou vient cette fiche.
        val originLabel = if (isLocal) t("Bibliothèque locale") else sourceName.ifBlank { "Endless Sea" }
        Text(
            text = originLabel,
            style = MaterialTheme.typography.labelMedium,
            color = DetailsGlassPalette.MutedText.copy(alpha = 0.75f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Start)
                .then(if (!isLocal && sourceName.isNotBlank()) Modifier.clickable { onOpenExtension() } else Modifier)
                .padding(top = 4.dp, bottom = 2.dp),
        )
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
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val trailer = details?.trailerUrl ?: extras.trailerUrl
        if (!trailer.isNullOrBlank()) {
            val trailerTitle = t("Bande-annonce")
            FrostedDetailCard(Modifier.fillMaxWidth()) {
                Text(trailerTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(8.dp))
                ExtraNavTile(
                    icon = Icons.Filled.Movie,
                    title = t("Lire la bande-annonce"),
                    subtitle = t("Lecteur vidéo intégré"),
                    onClick = { onPlayTrailer(trailer, trailerTitle) },
                )
            }
        }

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

        val characters = details?.characters.orEmpty()
        if (characters.isNotEmpty()) {
            FrostedDetailCard(Modifier.fillMaxWidth()) {
                Text("${t("Personnages")} (${characters.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(characters) { credit ->
                        FrostedCharacterTile(credit, onClick = { onOpenCharacter(credit) })
                    }
                }
            }
        }

        if (deviceFiles.isNotEmpty()) {
            FrostedDetailCard(Modifier.fillMaxWidth()) {
                Text(t("Sur l'appareil"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    deviceFiles.forEach { file ->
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
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = DetailsGlassPalette.MutedText)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = DetailsGlassPalette.SkyAccent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            color = if (clickable) DetailsGlassPalette.SkyAccent else Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ScoreRing(score: Double?, modifier: Modifier = Modifier) {
    val normalized = ((score ?: 0.0) / 10.0).toFloat().coerceIn(0f, 1f)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 5.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = Color.White.copy(alpha = 0.14f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (normalized > 0f) {
                drawArc(
                    color = Color(0xFF8CD3FA),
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
            color = Color.White,
        )
    }
}

@Composable
private fun WavyProgressLine(progress: Float, modifier: Modifier = Modifier) {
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
        drawPath(trackPath, color = Color.White.copy(alpha = 0.14f), style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round))
        if (progress > 0.01f) {
            drawPath(fillPath, color = Color(0xFF8CD3FA), style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun FrostedCharacterTile(credit: CharacterCredit, onClick: () -> Unit) {
    // Les castings etaient inertes : ils ouvrent desormais une fiche.
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = DetailsGlassPalette.InnerCardBg,
        border = BorderStroke(1.dp, DetailsGlassPalette.Border),
        modifier = Modifier.testTag("character_tile"),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))) {
                SafeAsyncImage(url = credit.imageUrl, contentDescription = credit.name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(t(credit.name), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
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
    val base = Color.White.copy(alpha = 0.07f)
    val crest = Color.White.copy(alpha = 0.17f)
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
