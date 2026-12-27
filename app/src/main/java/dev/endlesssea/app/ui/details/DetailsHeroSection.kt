package dev.endlesssea.app.ui.details

import android.content.Context
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.request.ImageRequest
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.AppText
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.ExpandableText
import dev.endlesssea.extensions.api.model.MediaDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Fond de fiche piloté par l'axe `backdrop_style` (dérivé de la
 * variante, surchargeable). `blurDp`/`backdropAlpha` nuls = valeurs
 * historiques du fond flouté et aucun effet forcé sur les autres
 * fonds ; explicites, ils agissent sur tous les fonds (flou et
 * opacité de la bannière nette, intensité des halos, voile tonal,
 * teinte du fond uni) — plus de réglage fantôme hors « ambiance ».
 * Images bornées, aucun nouveau flou plein écran permanent.
 */
@Composable
fun DetailsHeroBackdrop(
    details: MediaDetails?,
    posterGlow: Color,
    skin: String = "ambiance",
    blurDp: Float? = 42f,
    backdropAlpha: Float? = 0.56f,
    axes: DetailsVariant.DetailsAxes = DetailsVariant.axes(skin),
) {
    when (axes.backdropStyle) {
        "sharp" -> {
            DetailsSharpBannerBackdrop(
                details = details,
                heroFactor = 1.25f * axes.backdropScale,
                explicitBlurDp = blurDp,
                explicitAlpha = backdropAlpha,
            )
            return
        }
        "sharp_tall" -> {
            DetailsSharpBannerBackdrop(
                details = details,
                heroFactor = 1.45f * axes.backdropScale,
                fadeFraction = 0.28f,
                maxHeroDp = 640f * axes.backdropScale,
                explicitBlurDp = blurDp,
                explicitAlpha = backdropAlpha,
            )
            return
        }
        "halo" -> {
            val base = MaterialTheme.colorScheme.background
            val accentHalo = MaterialTheme.colorScheme.primary
            val intensity = backdropAlpha?.let { (it / 0.56f).coerceIn(0.25f, 1.6f) } ?: 1f
            val spread = 1f + (blurDp ?: 0f) / 160f
            Box(Modifier.fillMaxSize().background(base)) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        posterGlow.copy(alpha = (0.26f * intensity).coerceAtMost(0.6f)),
                        radius = size.width * 0.60f * spread,
                        center = Offset(size.width * 0.22f, size.height * 0.14f),
                    )
                    drawCircle(
                        accentHalo.copy(alpha = (0.16f * intensity).coerceAtMost(0.45f)),
                        radius = size.width * 0.66f * spread,
                        center = Offset(size.width * 0.90f, size.height * 0.42f),
                    )
                }
            }
            return
        }
        "tonal" -> {
            val base = MaterialTheme.colorScheme.background
            val tonalAlpha = backdropAlpha?.coerceIn(0.15f, 0.9f) ?: 0.55f
            Box(Modifier.fillMaxSize().background(base)) {
                Box(
                    Modifier.fillMaxWidth()
                        .height((240f * axes.backdropScale).dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant
                                .copy(alpha = tonalAlpha),
                        ),
                )
                if (blurDp != null && blurDp > 0f) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(
                            posterGlow.copy(alpha = 0.14f),
                            radius = size.width * (0.4f + blurDp / 160f),
                            center = Offset(size.width * 0.85f, size.height * 0.08f),
                        )
                    }
                }
            }
            return
        }
        "none" -> {
            val base = MaterialTheme.colorScheme.background
            Box(Modifier.fillMaxSize().background(base)) {
                // Réglages explicites seulement : teinte/halo discrets,
                // sinon fond uni strictement historique.
                if (backdropAlpha != null) {
                    Box(
                        Modifier.fillMaxSize().background(
                            posterGlow.copy(
                                alpha = ((0.9f - backdropAlpha) * 0.22f)
                                    .coerceIn(0f, 0.18f),
                            ),
                        ),
                    )
                }
                if (blurDp != null && blurDp > 0f) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(
                            posterGlow.copy(alpha = 0.10f),
                            radius = size.width * (0.35f + blurDp / 140f),
                            center = Offset(size.width * 0.2f, size.height * 0.1f),
                        )
                    }
                }
            }
            return
        }
    }
    // Fond flouté historique (« ambiance » / carte verre).
    val base = MaterialTheme.colorScheme.background
    val accentHalo = MaterialTheme.colorScheme.primary
    val blurOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val effectiveBlur = blurDp ?: 42f
    val effectiveAlpha = backdropAlpha ?: 0.56f
    Box(Modifier.fillMaxSize().background(base)) {
        (details?.bannerUrl ?: details?.posterUrl)?.let { img ->
            SafeAsyncImage(
                url = img,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (blurOk && effectiveBlur > 0f) {
                            Modifier.blur(effectiveBlur.dp)
                        } else {
                            Modifier
                        },
                    )
                    .graphicsLayer(alpha = effectiveAlpha),
                contentScale = ContentScale.Crop,
                targetWidthDp = 900f, targetHeightDp = 900f,
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                posterGlow.copy(alpha = 0.30f),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.25f, size.height * 0.16f),
            )
            drawCircle(
                accentHalo.copy(alpha = 0.22f),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.88f, size.height * 0.58f),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            base.copy(alpha = 0.33f),
                            base.copy(alpha = 0.65f),
                            base.copy(alpha = 0.86f),
                            base.copy(alpha = 0.95f),
                        ),
                    ),
                ),
        )
    }
}

@Composable
internal fun DetailsFloatingTopBar(
    isLocal: Boolean,
    mediaId: String,
    detailsUrl: String?,
    hasTrackerLink: Boolean,
    privateOn: Boolean,
    onBack: () -> Unit,
    onOpenTracking: () -> Unit,
    onTogglePrivate: () -> Unit,
    onOpenParams: () -> Unit,
    onOpenPersonalSpace: () -> Unit,
    onShare: () -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
    var moreOpen by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = DetailsGlassPalette.PillBg,
            border = BorderStroke(1.dp, DetailsGlassPalette.Border),
            modifier = Modifier.size(48.dp).minimumInteractiveComponentSize().testTag("details_back_button"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Retour"), tint = DetailsGlassPalette.SoftText, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = DetailsGlassPalette.PillBg,
            border = BorderStroke(1.dp, DetailsGlassPalette.Border),
        ) {
            Row(
                Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isLocal && mediaId.isNotBlank()) {
                    IconButton(onClick = onShare, modifier = Modifier.size(48.dp).testTag("details_share_button")) {
                        Icon(Icons.Filled.Share, t("Partager la fiche"), tint = DetailsGlassPalette.SoftText, modifier = Modifier.size(19.dp))
                    }
                }
                Box {
                    IconButton(
                        onClick = { moreOpen = true },
                        modifier = Modifier.size(48.dp).testTag("details_more_button"),
                    ) {
                        Icon(Icons.Filled.MoreVert, t("Plus d’actions"),
                            tint = DetailsGlassPalette.SoftText, modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(
                        expanded = moreOpen,
                        onDismissRequest = { moreOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(t("Votre espace")) },
                            leadingIcon = { Icon(Icons.Filled.Bookmark, null) },
                            onClick = { moreOpen = false; onOpenPersonalSpace() },
                            modifier = Modifier.testTag("details_personal_tools_menu_button"),
                        )
                        DropdownMenuItem(
                            text = { Text(t("Paramètres de la fiche")) },
                            leadingIcon = { Icon(Icons.Filled.Tune, null) },
                            onClick = { moreOpen = false; onOpenParams() },
                            modifier = Modifier.testTag("details_params_button"),
                        )
                        DropdownMenuItem(
                            text = { Text(t("Suivi")) },
                            leadingIcon = {
                                Icon(Icons.Filled.SyncAlt, null,
                                    tint = if (hasTrackerLink) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.SoftText)
                            },
                            onClick = { moreOpen = false; onOpenTracking() },
                            modifier = Modifier.testTag("details_tracker_button"),
                        )
                        DropdownMenuItem(
                            text = { Text(t(if (privateOn) "Désactiver la lecture privée" else "Lecture privée")) },
                            leadingIcon = { Icon(if (privateOn) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, null) },
                            onClick = { moreOpen = false; onTogglePrivate() },
                            modifier = Modifier.testTag("details_private_button"),
                        )
                        detailsUrl?.takeIf { it.startsWith("http") }?.let { url ->
                            DropdownMenuItem(
                                text = { Text(t("Ouvrir dans le navigateur")) },
                                leadingIcon = { Icon(Icons.Filled.Public, null) },
                                onClick = { moreOpen = false; onOpenBrowser(url) },
                                modifier = Modifier.testTag("details_browser_button"),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * En-tête de fiche piloté par les axes (`header_style`,
 * `header_align`, `header_meta`, `poster_scale`). Sans param, chaque
 * variante garde sa disposition historique.
 */
@Composable
internal fun DetailsHeroHeader(
    state: DetailsUiState,
    posterGlow: Color,
    isLocal: Boolean,
    skin: String = "ambiance",
    axes: DetailsVariant.DetailsAxes = DetailsVariant.axes(skin),
) {
    if (axes.headerStyle != "legacy") {
        DetailsVariantHeader(state, posterGlow, isLocal, axes)
        return
    }
    if (axes.headerAlign == "center") {
        DetailsVariantHeader(
            state, posterGlow, isLocal,
            axes.copy(headerStyle = "centered"),
        )
        return
    }
    val studioSubtitle = state.details?.studios?.filter { it.isNotBlank() }
        ?.take(2)?.joinToString(" · ")
    val posterW = 122f * axes.posterScale
    val posterH = 178f * axes.posterScale
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val poster: @Composable () -> Unit = {
            Box {
                Canvas(
                    Modifier.size(
                        width = (posterW + 10f).dp,
                        height = (posterH + 10f).dp,
                    ),
                ) {
                    drawCircle(
                        color = posterGlow.copy(alpha = 0.34f),
                        radius = size.minDimension * 0.56f,
                        center = center,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 12.dp,
                    border = BorderStroke(
                        1.dp,
                        DetailsGlassPalette.SoftText.copy(alpha = 0.18f),
                    ),
                ) {
                    SafeAsyncImage(
                        url = state.details?.posterUrl,
                        contentDescription = null,
                        modifier = Modifier.size(
                            width = posterW.dp, height = posterH.dp,
                        ),
                        contentScale = ContentScale.Crop,
                        targetWidthDp = posterW, targetHeightDp = posterH,
                    )
                }
            }
        }
        val texts: @Composable (Modifier) -> Unit = { modifier ->
            Column(
                modifier,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeaderMeta(state, isLocal, axes)
                ExpandableText(
                    text = state.details?.title ?: t("Chargement de la fiche…"),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = DetailsGlassPalette.SoftText,
                    ),
                    maxLines = 3,
                    dialogTitle = t("Titre complet"),
                )
                state.details?.year?.let { year ->
                    Text(
                        year.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = DetailsGlassPalette.MutedText,
                    )
                }
                if (axes.headerMeta != "none" && !studioSubtitle.isNullOrBlank()) {
                    Text(
                        text = studioSubtitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = DetailsGlassPalette.SkyAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (state.inLibrary && axes.headerMeta == "chips") {
                    FrostedHeaderChip(
                        watchStatusLabel(state.libraryStatus), accent = true,
                    )
                }
            }
        }
        if (axes.headerAlign == "end") {
            texts(Modifier.weight(1f))
            Spacer(Modifier.width(16.dp))
            poster()
        } else {
            poster()
            Spacer(Modifier.width(16.dp))
            texts(Modifier.weight(1f))
        }
    }
}

/** Chips/ligne de métadonnées d'en-tête selon l'axe `header_meta`. */
@Composable
internal fun HeaderMeta(
    state: DetailsUiState,
    isLocal: Boolean,
    axes: DetailsVariant.DetailsAxes,
    centered: Boolean = false,
) {
    if (axes.headerMeta == "none") return
    val details = state.details
    val chips = buildList {
        details?.type?.name?.let {
            add(it.lowercase().replaceFirstChar { c -> c.uppercase() })
        }
        details?.status?.takeIf { it.name != "UNKNOWN" }
            ?.let { add("• ${t(mediaStatusLabel(it.name))}") }
        if (axes.headerMeta == "rich") {
            details?.rating?.let { add("★ %.1f".format(it)) }
            details?.durationMin?.let { add("$it min") }
            details?.genres?.take(2)?.forEach { add(it) }
        }
        if (isLocal) add(t("Local"))
        if (state.inLibrary && axes.headerMeta == "rich") {
            add(watchStatusLabel(state.libraryStatus))
        }
    }
    if (chips.isEmpty()) return
    if (axes.headerMeta == "line") {
        Text(
            chips.joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = DetailsGlassPalette.MutedText,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    } else {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            chips.forEach { FrostedHeaderChip(it) }
        }
    }
}

@Composable
private fun FrostedHeaderChip(text: String, accent: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (accent) {
            DetailsGlassPalette.SkyAccent.copy(alpha = 0.22f)
        } else {
            DetailsGlassPalette.SoftText.copy(alpha = 0.10f)
        },
        border = BorderStroke(
            1.dp,
            if (accent) {
                DetailsGlassPalette.SkyAccent.copy(alpha = 0.45f)
            } else {
                DetailsGlassPalette.SoftText.copy(alpha = 0.14f)
            },
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (accent) {
                DetailsGlassPalette.SkyAccent
            } else {
                DetailsGlassPalette.SoftText
            },
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun HeaderPoster(
    state: DetailsUiState,
    widthDp: Float,
    heightDp: Float,
    corner: Int = 18,
    borderColor: Color? = null,
) {
    Surface(
        shape = RoundedCornerShape(corner.dp),
        shadowElevation = 10.dp,
        border = borderColor?.let { BorderStroke(1.dp, it) },
    ) {
        SafeAsyncImage(
            url = state.details?.posterUrl,
            contentDescription = null,
            modifier = Modifier.size(width = widthDp.dp, height = heightDp.dp),
            contentScale = ContentScale.Crop,
            targetWidthDp = widthDp, targetHeightDp = heightDp,
        )
    }
}

@Composable
private fun HeaderTitle(
    state: DetailsUiState,
    centered: Boolean = false,
    large: Boolean = false,
    color: Color = DetailsGlassPalette.SoftText,
) {
    Column(
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            state.details?.title ?: t("Chargement de la fiche…"),
            style = if (large) {
                MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black)
            } else {
                MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            },
            color = color,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        state.details?.year?.let { year ->
            Text(
                year.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = DetailsGlassPalette.MutedText,
            )
        }
    }
}

@Composable
private fun HeaderStudio(state: DetailsUiState, axes: DetailsVariant.DetailsAxes) {
    if (axes.headerMeta == "none") return
    val studio = state.details?.studios?.filter { it.isNotBlank() }
        ?.take(2)?.joinToString(" · ")
    if (!studio.isNullOrBlank()) {
        Text(
            studio,
            style = MaterialTheme.typography.labelLarge,
            color = DetailsGlassPalette.SkyAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Barre d'actions de fiche, styles mélangeables (`action_style`) :
 * dock historique, empilée, icônes libellées, minimale, TV large,
 * dock en carte verre. États sélectionné (ma liste, favori) et
 * chargement (résolution des liens / lot) toujours visibles.
 * Suivi et paramètres vivent dans la barre haute : un seul accès.
 */
@Composable
internal fun DetailsActionBar(
    state: DetailsUiState,
    isLocal: Boolean,
    playTargetAvailable: Boolean,
    onToggleLibrary: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayMain: () -> Unit,
    onSearchSources: () -> Unit,
    axes: DetailsVariant.DetailsAxes = DetailsVariant.axes("ambiance"),
) {
    val playEnabled = playTargetAvailable || state.deviceFiles.isNotEmpty()
    val loading = state.linksLoadingEpisode != null || state.batchRunning
    val large = axes.actionStyle == "tv"
    val height = if (large) 64.dp else 48.dp

    val playButton: @Composable (Modifier) -> Unit = { modifier ->
        Surface(
            onClick = onPlayMain,
            enabled = playEnabled && !loading,
            shape = RoundedCornerShape(if (large) 20.dp else 16.dp),
            color = if (playEnabled) {
                DetailsGlassPalette.SkyAccent
            } else {
                DetailsGlassPalette.SoftText.copy(alpha = 0.14f)
            },
            contentColor = DetailsGlassPalette.OnAccent,
            shadowElevation = if (playEnabled) 6.dp else 0.dp,
            modifier = modifier.height(height).minimumInteractiveComponentSize()
                .testTag("details_play_button")
                .semantics {
                    contentDescription = if (loading) {
                        t("Chargement des liens…")
                    } else {
                        playButtonLabel(state)
                    }
                },
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = DetailsGlassPalette.OnAccent,
                        strokeWidth = 2.5.dp,
                    )
                } else {
                    Icon(
                        Icons.Filled.PlayArrow, contentDescription = null,
                        modifier = Modifier.size(if (large) 26.dp else 20.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (loading) t("Chargement…") else playButtonLabel(state),
                    style = if (large) {
                        MaterialTheme.typography.titleMedium
                    } else {
                        MaterialTheme.typography.titleSmall
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    val libraryButton: @Composable (Modifier) -> Unit = { modifier ->
        val active = state.inLibrary
        Surface(
            onClick = onToggleLibrary,
            shape = RoundedCornerShape(if (large) 20.dp else 16.dp),
            color = if (active) {
                DetailsGlassPalette.SkyAccent.copy(alpha = 0.22f)
            } else {
                DetailsGlassPalette.PillBg
            },
            contentColor = if (active) {
                DetailsGlassPalette.SkyAccent
            } else {
                DetailsGlassPalette.SoftText
            },
            border = BorderStroke(
                if (active) 1.5.dp else 1.dp,
                if (active) {
                    DetailsGlassPalette.SkyAccent.copy(alpha = 0.65f)
                } else {
                    DetailsGlassPalette.Border
                },
            ),
            modifier = modifier.height(height).minimumInteractiveComponentSize()
                .testTag("details_library_toggle"),
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (active) {
                        Icons.Filled.Check
                    } else {
                        Icons.Filled.Bookmark
                    },
                    contentDescription = null,
                    modifier = Modifier.size(if (large) 22.dp else 18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = t(if (active) "Dans ma liste" else "Ma liste"),
                    style = if (large) {
                        MaterialTheme.typography.titleMedium
                    } else {
                        MaterialTheme.typography.titleSmall
                    },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    val iconAction: @Composable (
        selected: Boolean, label: String, tag: String, onClick: () -> Unit,
        icon: @Composable () -> Unit,
    ) -> Unit = { selected, label, tag, onClick, icon ->
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(if (large) 20.dp else 16.dp),
            color = if (selected) {
                DetailsGlassPalette.SkyAccent.copy(alpha = 0.22f)
            } else {
                DetailsGlassPalette.PillBg
            },
            contentColor = if (selected) {
                DetailsGlassPalette.SkyAccent
            } else {
                DetailsGlassPalette.SoftText
            },
            border = BorderStroke(
                if (selected) 1.5.dp else 1.dp,
                if (selected) {
                    DetailsGlassPalette.SkyAccent.copy(alpha = 0.65f)
                } else {
                    DetailsGlassPalette.Border
                },
            ),
            modifier = Modifier.size(height).minimumInteractiveComponentSize()
                .testTag(tag)
                .semantics { contentDescription = label },
        ) {
            Box(contentAlignment = Alignment.Center) { icon() }
        }
    }
    val favoriteButton: @Composable () -> Unit = {
        iconAction(
            state.favorite,
            t(if (state.favorite) "Favori activé" else "Favori"),
            "details_favorite_toggle",
            onToggleFavorite,
        ) {
            Icon(
                imageVector = if (state.favorite) {
                    Icons.Filled.Favorite
                } else {
                    Icons.Filled.FavoriteBorder
                },
                contentDescription = null,
                modifier = Modifier.size(if (large) 24.dp else 20.dp),
            )
        }
    }
    val sourcesButton: @Composable () -> Unit = {
        iconAction(
            false, t("Autres sources"), "details_search_sources_button",
            onSearchSources,
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                modifier = Modifier.size(if (large) 24.dp else 20.dp),
            )
        }
    }

    when (axes.actionStyle) {
        "stacked" -> Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .testTag("details_hero_action_dock"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            playButton(Modifier.fillMaxWidth())
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                libraryButton(Modifier.weight(1f))
                favoriteButton()
                sourcesButton()
            }
        }
        "icons" -> Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .testTag("details_hero_action_dock"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Tuiles icône + libellé, cibles larges et lisibles.
            val tiles = listOf(
                Triple(playButtonLabel(state), "details_play_button", onPlayMain),
                Triple(
                    t(if (state.inLibrary) "Dans ma liste" else "Ma liste"),
                    "details_library_toggle", onToggleLibrary,
                ),
                Triple(t("Favori"), "details_favorite_toggle", onToggleFavorite),
                Triple(t("Autres sources"), "details_search_sources_button", onSearchSources),
            )
            tiles.forEachIndexed { index, (label, tag, onClick) ->
                val selected = (index == 1 && state.inLibrary) ||
                    (index == 2 && state.favorite)
                Surface(
                    onClick = onClick,
                    enabled = index != 0 || (playEnabled && !loading),
                    shape = RoundedCornerShape(16.dp),
                    color = if (index == 0 && playEnabled) {
                        DetailsGlassPalette.SkyAccent
                    } else if (selected) {
                        DetailsGlassPalette.SkyAccent.copy(alpha = 0.22f)
                    } else {
                        DetailsGlassPalette.PillBg
                    },
                    contentColor = if (index == 0 && playEnabled) {
                        DetailsGlassPalette.OnAccent
                    } else if (selected) {
                        DetailsGlassPalette.SkyAccent
                    } else {
                        DetailsGlassPalette.SoftText
                    },
                    border = BorderStroke(1.dp, DetailsGlassPalette.Border),
                    modifier = Modifier.weight(1f).height(64.dp)
                        .minimumInteractiveComponentSize().testTag(tag),
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        when {
                            index == 0 && loading -> CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                            )
                            index == 0 -> Icon(Icons.Filled.PlayArrow, null, Modifier.size(20.dp))
                            index == 1 -> Icon(
                                if (state.inLibrary) Icons.Filled.Check else Icons.Filled.Bookmark,
                                null, Modifier.size(20.dp),
                            )
                            index == 2 -> Icon(
                                if (state.favorite) {
                                    Icons.Filled.Favorite
                                } else {
                                    Icons.Filled.FavoriteBorder
                                },
                                null, Modifier.size(20.dp),
                            )
                            else -> Icon(Icons.Filled.Search, null, Modifier.size(20.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        "minimal" -> Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .testTag("details_hero_action_dock"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            playButton(Modifier.weight(1f))
            favoriteButton()
            sourcesButton()
        }
        "glass" -> Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .testTag("details_hero_action_dock"),
            shape = RoundedCornerShape(24.dp),
            color = DetailsGlassPalette.CardBg,
            border = BorderStroke(1.dp, DetailsGlassPalette.Border),
            shadowElevation = 8.dp,
        ) {
            Row(
                Modifier.padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                playButton(Modifier.weight(1.1f))
                libraryButton(Modifier.weight(1f))
                favoriteButton()
                sourcesButton()
            }
        }
        else -> Row(
            // dock historique et TV large (hauteur/texte agrandis).
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("details_hero_action_dock"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            playButton(Modifier.weight(1.1f))
            libraryButton(Modifier.weight(1f))
            favoriteButton()
            sourcesButton()
        }
    }
}

internal fun mediaStatusLabel(name: String) = when (name) {
    "ONGOING" -> "En cours"
    "COMPLETED" -> "Terminé"
    "UPCOMING" -> "À venir"
    "HIATUS" -> "Pause"
    "CANCELLED" -> "Arrêté"
    else -> name
}

internal fun playButtonLabel(state: DetailsUiState): String {
    val target = state.episodes.firstOrNull { it.id == state.resumeEpisodeId }
    val french = if (target != null && state.resumeHasProgress && state.resumePositionMs != null) "Continuer" else "Lire"
    return AppText.tr(french)
}

internal suspend fun extractPosterColor(context: Context, url: String?): Color? {
    if (url.isNullOrBlank()) return null
    return withContext(Dispatchers.IO) {
        runCatching {
            val req = ImageRequest.Builder(context).data(url).size(48).allowHardware(false).build()
            // Loader partagé unique (ES-166), comme l'extraction de couverture.
            val drawable = dev.endlesssea.app.EsImages.imageLoader(context).execute(req).drawable
            val bmp = (drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
            var r = 0L; var g = 0L; var b = 0L; var n = 0
            val step = (bmp.width / 16).coerceAtLeast(1)
            val stepY = (bmp.height / 16).coerceAtLeast(1)
            var x = 0
            while (x < bmp.width) {
                var y = 0
                while (y < bmp.height) {
                    val c = bmp.getPixel(x, y)
                    r += android.graphics.Color.red(c)
                    g += android.graphics.Color.green(c)
                    b += android.graphics.Color.blue(c)
                    n += 1
                    y += stepY
                }
                x += step
            }
            if (n == 0) null else Color(minOf(255, (r / n).toInt()), minOf(255, (g / n).toInt()), minOf(255, (b / n).toInt()))
        }.getOrNull()
    }
}

internal fun shareDraftText(title: String, mediaId: String, pageUrl: String?): String {
    val link = mediaShareLink(mediaId)
    val page = pageUrl?.takeIf { it.startsWith("http") }
    return listOfNotNull(title, page, link).joinToString("\n")
}

// §tranche14-O : implémentation unique dans LinkOpen.kt, ces noms
// ne sont plus que des délégations de compatibilité.
internal fun sharePoster(context: Context, title: String, url: String) {
    sharePosterText(context, title, url)
}

internal fun downloadPoster(context: Context, title: String, url: String) {
    downloadPosterImage(context, title, url)
}

internal fun openExternal(context: Context, url: String) {
    openExternalUrl(context, url)
}


/**
 * Bannière nette : image en haut, bas fondu vers le fond de page.
 * Flou/opacité explicites seulement (sinon image nette historique).
 */
@Composable
private fun DetailsSharpBannerBackdrop(
    details: MediaDetails?,
    heroFactor: Float = 1.25f,
    fadeFraction: Float = 0.45f,
    maxHeroDp: Float = 560f,
    explicitBlurDp: Float? = null,
    explicitAlpha: Float? = null,
) {
    val base = MaterialTheme.colorScheme.background
    val blurOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    BoxWithConstraints(Modifier.fillMaxSize().background(base)) {
        val heroHeight = (maxWidth * heroFactor).coerceIn(380.dp, maxHeroDp.dp)
        (details?.bannerUrl ?: details?.posterUrl)?.let { img ->
            Box(Modifier.fillMaxWidth().height(heroHeight)) {
                SafeAsyncImage(
                    url = img,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                        .then(
                            if (blurOk && explicitBlurDp != null && explicitBlurDp > 0f) {
                                Modifier.blur(explicitBlurDp.dp)
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (explicitAlpha != null) {
                                Modifier.graphicsLayer(
                                    alpha = explicitAlpha.coerceIn(0.15f, 0.9f),
                                )
                            } else {
                                Modifier
                            },
                        ),
                    contentScale = ContentScale.Crop,
                    targetWidthDp = 900f,
                    targetHeightDp = heroHeight.value,
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(heroHeight * fadeFraction)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, base.copy(alpha = 0.86f), base),
                            ),
                        ),
                )
            }
        }
    }
}

/**
 * En-têtes par style (`header_style`) : centrée, encadrée, classique,
 * texte, riche, cinématique, éditoriale, compacte, verre, TV,
 * galerie. Même contenu, dispositions réellement différentes.
 */
@Composable
private fun DetailsVariantHeader(
    state: DetailsUiState,
    posterGlow: Color,
    isLocal: Boolean,
    axes: DetailsVariant.DetailsAxes,
) {
    val details = state.details
    val scale = axes.posterScale
    val centered = axes.headerAlign == "center"
    when (axes.headerStyle) {
        "centered" -> Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HeaderPoster(
                state, 116f * scale, 168f * scale, corner = 20,
                borderColor = DetailsGlassPalette.SoftText.copy(alpha = 0.22f),
            )
            HeaderTitle(state, centered = true)
            HeaderMeta(state, isLocal, axes, centered = true)
            HeaderStudio(state, axes)
        }

        "framed" -> Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
            border = BorderStroke(1.5.dp, posterGlow.copy(alpha = 0.55f)),
            shadowElevation = 10.dp,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (axes.headerAlign == "end") {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HeaderTitle(state)
                        HeaderMeta(state, isLocal, axes)
                        HeaderStudio(state, axes)
                    }
                    Spacer(Modifier.width(16.dp))
                }
                HeaderPoster(
                    state, 104f * scale, 152f * scale, corner = 16,
                    borderColor = posterGlow.copy(alpha = 0.45f),
                )
                if (axes.headerAlign != "end") {
                    Spacer(Modifier.width(16.dp))
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HeaderTitle(state)
                        HeaderMeta(state, isLocal, axes)
                        HeaderStudio(state, axes)
                    }
                }
            }
        }

        "rich" -> Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            HeaderPoster(state, 140f * scale, 204f * scale, corner = 18)
            Spacer(Modifier.width(16.dp))
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeaderTitle(state)
                HeaderStudio(state, axes)
                HeaderMeta(state, isLocal, axes)
                details?.rating?.let { rating ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "★ %.1f".format(rating),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = DetailsGlassPalette.SkyAccent,
                        )
                        details.ratingCount?.let { count ->
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "$count ${t("votes")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = DetailsGlassPalette.MutedText,
                            )
                        }
                    }
                }
                details?.synopsis?.takeIf { it.isNotBlank() }?.let { synopsis ->
                    Text(
                        synopsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = DetailsGlassPalette.SoftText.copy(alpha = 0.9f),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (state.inLibrary) {
                    FrostedHeaderChip(
                        watchStatusLabel(state.libraryStatus), accent = true,
                    )
                }
            }
        }

        "cinematic" -> Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 120.dp),
            horizontalAlignment = if (centered) {
                Alignment.CenterHorizontally
            } else {
                Alignment.Start
            },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Titre en très grand, comme un logo typographique original.
            HeaderTitle(state, centered = centered, large = true)
            HeaderMeta(state, isLocal, axes, centered = centered)
            HeaderStudio(state, axes)
        }

        "editorial" -> Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val kicker = listOfNotNull(
                details?.type?.name?.lowercase()
                    ?.replaceFirstChar { it.uppercase() },
                details?.studios?.firstOrNull(),
            ).joinToString(" · ")
            if (kicker.isNotBlank() && axes.headerMeta != "none") {
                Text(
                    kicker.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = DetailsGlassPalette.SkyAccent,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    HeaderTitle(state, large = true)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.width(56.dp).height(3.dp)
                            .background(DetailsGlassPalette.SkyAccent),
                    )
                    Spacer(Modifier.height(8.dp))
                    HeaderMeta(state, isLocal, axes)
                }
                Spacer(Modifier.width(16.dp))
                HeaderPoster(state, 96f * scale, 140f * scale, corner = 10)
            }
        }

        "compact" -> Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeaderPoster(state, 64f * scale, 94f * scale, corner = 10)
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    details?.title ?: t("Chargement de la fiche…"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = DetailsGlassPalette.SoftText,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                details?.year?.let { year ->
                    Text(year.toString(), style = MaterialTheme.typography.labelMedium,
                        color = DetailsGlassPalette.MutedText)
                }
                HeaderMeta(state, isLocal, axes)
                HeaderStudio(state, axes)
            }
        }

        "glass" -> Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp),
            shape = RoundedCornerShape(28.dp),
            color = DetailsGlassPalette.CardBg,
            border = BorderStroke(1.dp, DetailsGlassPalette.Border),
            shadowElevation = 12.dp,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderPoster(
                    state, 112f * scale, 164f * scale, corner = 18,
                    borderColor = DetailsGlassPalette.Border,
                )
                Spacer(Modifier.width(16.dp))
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HeaderMeta(state, isLocal, axes)
                    HeaderTitle(state)
                    HeaderStudio(state, axes)
                }
            }
        }

        "tv" -> Row(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(top = 28.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HeaderTitle(state, large = true)
                HeaderMeta(state, isLocal, axes)
                HeaderStudio(state, axes)
                details?.synopsis?.takeIf { it.isNotBlank() }?.let { synopsis ->
                    Text(
                        synopsis,
                        style = MaterialTheme.typography.bodyLarge,
                        color = DetailsGlassPalette.SoftText.copy(alpha = 0.92f),
                        maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(24.dp))
            HeaderPoster(state, 150f * scale, 220f * scale, corner = 20)
        }

        "gallery" -> {
            var selected by remember(details?.id) { mutableStateOf(0) }
            val images = listOfNotNull(details?.bannerUrl, details?.posterUrl)
                .distinct()
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.fillMaxWidth().height((210f * scale).dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    SafeAsyncImage(
                        url = images.getOrNull(selected) ?: details?.posterUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        targetWidthDp = 800f, targetHeightDp = 210f * scale,
                    )
                }
                if (images.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        images.forEachIndexed { index, url ->
                            Surface(
                                onClick = { selected = index },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    if (index == selected) 2.dp else 1.dp,
                                    if (index == selected) {
                                        DetailsGlassPalette.SkyAccent
                                    } else {
                                        DetailsGlassPalette.Border
                                    },
                                ),
                                modifier = Modifier.size(width = 72.dp, height = 52.dp)
                                    .minimumInteractiveComponentSize(),
                            ) {
                                SafeAsyncImage(
                                    url = url,
                                    contentDescription = t("Image ${index + 1}"),
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                    targetWidthDp = 72f, targetHeightDp = 52f,
                                )
                            }
                        }
                    }
                }
                HeaderTitle(state)
                HeaderMeta(state, isLocal, axes)
                HeaderStudio(state, axes)
            }
        }

        "classic" -> Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            HeaderPoster(
                state, 92f * scale, 138f * scale, corner = 8,
                borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
            )
            Spacer(Modifier.width(14.dp))
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HeaderTitle(state, color = MaterialTheme.colorScheme.onSurface)
                HeaderMeta(state, isLocal, axes)
                HeaderStudio(state, axes)
            }
        }

        else -> Column(
            // Texte seul : aucune affiche ni halo.
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp),
            horizontalAlignment = if (centered) {
                Alignment.CenterHorizontally
            } else {
                Alignment.Start
            },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                details?.title ?: t("Chargement de la fiche…"),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            details?.year?.let { year ->
                Text(year.toString(), style = MaterialTheme.typography.labelLarge,
                    color = DetailsGlassPalette.MutedText)
            }
            HeaderMeta(state, isLocal, axes, centered = centered)
            HeaderStudio(state, axes)
        }
    }
}
