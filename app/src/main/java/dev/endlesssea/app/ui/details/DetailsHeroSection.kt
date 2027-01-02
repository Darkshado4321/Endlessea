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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.request.ImageRequest
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.AppText
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.tracking.TitleExtras
import dev.endlesssea.app.ui.components.EsLoadingIndicator
import dev.endlesssea.app.ui.components.ExpandableText
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.extensions.api.model.CharacterCredit
import dev.endlesssea.extensions.api.model.MediaDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun DetailsHeroBackdrop(
    details: MediaDetails?,
    posterGlow: Color,
    /**
     * §presentations-modulaires : « ambiance » (defaut) noie toute la page
     * dans la banniere floutee ; « banniere » la montre nette en haut, a
     * hauteur fixe, puis la fond vers le fond de page.
     */
    skin: String = "ambiance",
) {
    if (skin == "banniere") {
        DetailsSharpBannerBackdrop(details = details)
        return
    }
    // §fiche-ignore-le-theme — le fond de la fiche etait peint avec des couleurs
    // ecrites en dur (0xFF0A1720, degrade 0x..0B1821) : ni le noir pur AMOLED ni
    // la palette choisie ne s'y appliquaient. Tout derive desormais du theme.
    val base = MaterialTheme.colorScheme.background
    val accentHalo = MaterialTheme.colorScheme.primary
    val blurOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(Modifier.fillMaxSize().background(base)) {
        (details?.bannerUrl ?: details?.posterUrl)?.let { img ->
            SafeAsyncImage(
                url = img,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (blurOk) Modifier.blur(42.dp) else Modifier)
                    .graphicsLayer(alpha = 0.56f),
                contentScale = ContentScale.Crop,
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
                    // Le voile reprend la couleur de fond du theme : en AMOLED il
                    // s'agit de noir pur, donc la fiche devient reellement noire.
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
    onShare: () -> Unit,
    onOpenImage: () -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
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
                IconButton(onClick = onOpenImage, modifier = Modifier.size(48.dp).testTag("details_image_button")) {
                    Icon(Icons.Filled.Image, t("Voir l'image"), tint = DetailsGlassPalette.SoftText, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onOpenParams, modifier = Modifier.size(48.dp).testTag("details_params_button")) {
                    Icon(Icons.Filled.Tune, t("Paramètres de la fiche"), tint = DetailsGlassPalette.SoftText, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onOpenTracking, modifier = Modifier.size(48.dp).testTag("details_tracker_button")) {
                    Icon(
                        // Le suivi portait Bookmark, exactement comme le bouton
                        // « Ma liste » juste en dessous : deux fonctions
                        // differentes, le meme dessin, dans le meme ecran. Sync
                        // est deja l'icone des trackers dans l'ecran Trackers et
                        // dans le catalogue des reglages — on s'aligne dessus.
                        // Sync (deux fleches circulaires) est un dessin dense :
                        // a 19 dp, au milieu de glyphes simples comme Share ou
                        // Tune, il devient une tache illisible. SyncAlt dit la
                        // meme chose avec deux fleches droites, donc moins de
                        // traits et un contour reconnaissable a cette taille.
                        Icons.Filled.SyncAlt,
                        t("Suivi"),
                        tint = if (hasTrackerLink) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.SoftText,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(onClick = onTogglePrivate, modifier = Modifier.size(48.dp).testTag("details_private_button")) {
                    Icon(
                        if (privateOn) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        t(if (privateOn) "Lecture privée activée" else "Lecture privée"),
                        tint = if (privateOn) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.SoftText,
                        modifier = Modifier.size(19.dp),
                    )
                }
                detailsUrl?.takeIf { it.startsWith("http") }?.let { url ->
                    IconButton(onClick = { onOpenBrowser(url) }, modifier = Modifier.size(48.dp).testTag("details_browser_button")) {
                        Icon(Icons.Filled.Public, t("Ouvrir dans le navigateur"), tint = DetailsGlassPalette.SoftText, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailsHeroHeader(
    state: DetailsUiState,
    posterGlow: Color,
    isLocal: Boolean,
) {
    val studioSubtitle = state.details?.studios?.filter { it.isNotBlank() }?.take(2)?.joinToString(" · ")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Canvas(Modifier.size(width = 132.dp, height = 188.dp)) {
                drawCircle(
                    color = posterGlow.copy(alpha = 0.34f),
                    radius = size.minDimension * 0.56f,
                    center = center,
                )
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 12.dp,
                border = BorderStroke(1.dp, DetailsGlassPalette.SoftText.copy(alpha = 0.18f)),
            ) {
                SafeAsyncImage(
                    url = state.details?.posterUrl,
                    contentDescription = state.details?.title,
                    modifier = Modifier.size(width = 122.dp, height = 178.dp),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.details?.type?.name?.let { typeName ->
                    FrostedHeaderChip(typeName.lowercase().replaceFirstChar { it.uppercase() })
                }
                state.details?.status?.takeIf { it.name != "UNKNOWN" }?.let { status ->
                    FrostedHeaderChip("• ${t(mediaStatusLabel(status.name))}")
                }
                state.details?.year?.let { year ->
                    FrostedHeaderChip(year.toString())
                }
                if (isLocal) {
                    FrostedHeaderChip(t("Local"))
                }
            }
            ExpandableText(
                text = state.details?.title ?: t("Chargement de la fiche…"),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = DetailsGlassPalette.SoftText),
                maxLines = 3,
                dialogTitle = t("Titre complet"),
            )
            if (!studioSubtitle.isNullOrBlank()) {
                Text(
                    text = studioSubtitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = DetailsGlassPalette.SkyAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.inLibrary) {
                FrostedHeaderChip(watchStatusLabel(state.libraryStatus), accent = true)
            }
        }
    }
}

@Composable
private fun FrostedHeaderChip(text: String, accent: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (accent) DetailsGlassPalette.SkyAccent.copy(alpha = 0.22f) else DetailsGlassPalette.SoftText.copy(alpha = 0.10f),
        border = BorderStroke(
            1.dp,
            if (accent) DetailsGlassPalette.SkyAccent.copy(alpha = 0.45f) else DetailsGlassPalette.SoftText.copy(alpha = 0.14f),
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (accent) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.SoftText,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun DetailsActionBar(
    state: DetailsUiState,
    isLocal: Boolean,
    playTargetAvailable: Boolean,
    onToggleLibrary: () -> Unit,
    onShowMetadata: () -> Unit,
    onShowTracking: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenParams: () -> Unit,
    onPlayMain: () -> Unit,
    onBatchDownload: () -> Unit,
    onSearchSources: () -> Unit,
) {
    val active = state.inLibrary
    val playEnabled = playTargetAvailable || state.deviceFiles.isNotEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("details_hero_action_dock"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = onPlayMain,
            enabled = playEnabled,
            shape = RoundedCornerShape(16.dp),
            color = if (playEnabled) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.SoftText.copy(alpha = 0.14f),
            contentColor = DetailsGlassPalette.OnAccent,
            modifier = Modifier
                .weight(1.1f)
                .height(48.dp)
                .minimumInteractiveComponentSize()
                .testTag("details_play_button"),
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = playButtonLabel(state),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Surface(
            onClick = onToggleLibrary,
            shape = RoundedCornerShape(16.dp),
            color = if (active) DetailsGlassPalette.SkyAccent.copy(alpha = 0.22f) else DetailsGlassPalette.PillBg,
            contentColor = if (active) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.SoftText,
            border = BorderStroke(
                1.dp,
                if (active) DetailsGlassPalette.SkyAccent.copy(alpha = 0.50f) else DetailsGlassPalette.Border,
            ),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .minimumInteractiveComponentSize()
                .testTag("details_library_toggle"),
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (active) Icons.Filled.Check else Icons.Filled.Bookmark,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = t(if (active) "Dans ma liste" else "Ma liste"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Surface(
            onClick = onToggleFavorite,
            shape = RoundedCornerShape(16.dp),
            color = if (state.favorite) DetailsGlassPalette.SkyAccent.copy(alpha = 0.20f) else DetailsGlassPalette.PillBg,
            contentColor = if (state.favorite) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.SoftText,
            border = BorderStroke(1.dp, DetailsGlassPalette.Border),
            modifier = Modifier.size(48.dp).minimumInteractiveComponentSize().testTag("details_favorite_toggle"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (state.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = t("Favori"),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        run {
            Surface(
                onClick = onSearchSources,
                shape = RoundedCornerShape(16.dp),
                color = DetailsGlassPalette.PillBg,
                contentColor = DetailsGlassPalette.SoftText,
                border = BorderStroke(1.dp, DetailsGlassPalette.Border),
                modifier = Modifier.size(48.dp).minimumInteractiveComponentSize().testTag("details_search_sources_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = t("Autres sources"),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun DetailsMetadataSections(
    details: MediaDetails?,
    extras: TitleExtras,
    onOpenExtras: () -> Unit,
    onOpenTrailer: (String) -> Unit,
) {
    var synopsisExpanded by remember { mutableStateOf(false) }
    var peopleOpen by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        details?.synopsis?.takeIf { it.isNotBlank() }?.let { synopsis ->
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                Column {
                    Text(t("Synopsis"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        synopsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (synopsisExpanded) 40 else 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { synopsisExpanded = !synopsisExpanded },
                    )
                    Row(
                        Modifier.clickable { synopsisExpanded = !synopsisExpanded }.padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            t(if (synopsisExpanded) "Réduire" else "Lire la suite"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(
                            if (synopsisExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (!details?.genres.isNullOrEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(details?.genres.orEmpty()) { genre -> MetaPill(genre, accent = true) }
            }
        }

        val studios = details?.studios?.filter { it.isNotBlank() }.orEmpty()
        if (studios.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                MetaPill(studios.take(3).joinToString(", "))
            }
        }

        val trailer = details?.trailerUrl ?: extras.trailerUrl
        val hasExtras = extras.openings.isNotEmpty() || extras.endings.isNotEmpty() ||
            extras.news.isNotEmpty() || extras.themes.isNotEmpty()
        if (hasExtras || !trailer.isNullOrBlank() || extras.loading) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (hasExtras || extras.loading) {
                    OutlinedButton(onClick = onOpenExtras, modifier = Modifier.weight(1f)) {
                        Text(t("Génériques"), maxLines = 1, softWrap = false)
                    }
                }
                if (!trailer.isNullOrBlank()) {
                    OutlinedButton(onClick = { onOpenTrailer(trailer) }, modifier = Modifier.weight(1f)) {
                        Text(t("Bande-annonce"), maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        val characters = details?.characters.orEmpty()
        if (characters.isNotEmpty()) {
            TextButton(onClick = { peopleOpen = !peopleOpen }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(t("Personnages (${characters.size})"), maxLines = 1, softWrap = false)
            }
            if (peopleOpen) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(characters) { credit -> CharacterCard(credit) }
                }
            }
        }
    }
}

@Composable
private fun CharacterCard(credit: CharacterCredit) {
    GlassCard(cornerRadius = 16.dp, contentPadding = PaddingValues(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                SafeAsyncImage(
                    url = credit.imageUrl,
                    contentDescription = credit.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(t(credit.name), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val va = buildString {
                    credit.voiceActor?.let { append("VA : $it") }
                    credit.voiceActorLang?.let { if (isNotEmpty()) append(" ($it)") else append(it) }
                }
                if (va.isNotBlank()) {
                    Text(va, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (credit.role.isNotBlank()) {
                    Text(credit.role, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
internal fun MetaPill(text: String, accent: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = if (accent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            1.dp,
            (if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.outline)
                .copy(alpha = 0.25f),
        ),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun ImmersiveCircleButton(
    onClick: () -> Unit,
    tag: String = "",
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(48.dp)
            .minimumInteractiveComponentSize()
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.44f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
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
            val drawable = ImageLoader(context).execute(req).drawable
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

internal fun sharePoster(context: Context, title: String, url: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "$title\n$url")
    }
    context.startActivity(Intent.createChooser(intent, "Partager l'affiche"))
}

internal fun downloadPoster(context: Context, title: String, url: String) {
    runCatching {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
        val clean = title.replace(Regex("[^\\p{L}0-9._-]+"), "_").take(60)
        val req = android.app.DownloadManager.Request(Uri.parse(url))
            .setTitle("Affiche — $title")
            .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_PICTURES, "EndlessSea/$clean.jpg")
        dm.enqueue(req)
        Toast.makeText(context, "Affiche enregistrée dans Android ▸ Images/EndlessSea", Toast.LENGTH_LONG).show()
    }.onFailure {
        Toast.makeText(context, "Téléchargement de l'affiche impossible", Toast.LENGTH_LONG).show()
    }
}

internal fun openExternal(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}


/**
 * En-tete « Banniere nette », transpose de l'ecran de detail de Zangetsu
 * (`lib/features/detail/detail_screen.dart`).
 *
 * Metriques relevees dans la source : la banniere occupe `largeur x 1.25`,
 * bornee entre 380 et 560 dp (`_heroFor`), et son bas est fondu vers le fond
 * de page (`_HeroFade`) pour que le texte qui suit reste lisible sans voile
 * sur toute la hauteur.
 *
 * Difference assumee avec « ambiance » : ici l'image n'est ni floutee ni
 * assombrie sur toute la page. On voit la banniere telle quelle, et le reste
 * de la fiche se lit sur le fond du theme.
 */
@Composable
private fun DetailsSharpBannerBackdrop(details: MediaDetails?) {
    val base = MaterialTheme.colorScheme.background
    BoxWithConstraints(Modifier.fillMaxSize().background(base)) {
        val heroHeight = (maxWidth * 1.25f).coerceIn(380.dp, 560.dp)
        (details?.bannerUrl ?: details?.posterUrl)?.let { img ->
            Box(Modifier.fillMaxWidth().height(heroHeight)) {
                SafeAsyncImage(
                    url = img,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                // Fondu du bas de la banniere vers le fond : sans lui, la
                // coupure nette entre l'image et la page se voit beaucoup.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(heroHeight * 0.45f)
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
