package dev.endlesssea.app.ui.plus

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsButton
import dev.endlesssea.app.ui.components.EsButtonRole
import dev.endlesssea.app.ui.components.EsChipAction
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.ui.search.SearchItemUi
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Tranche 14-O — composants des nouvelles surfaces (code original,
 * libellés neutres). Chaque réglage exposé ici agit réellement ou
 * dit pourquoi il ne peut pas.
 */

// ------------------------------------------------------------ disponibilité

@Composable
fun AvailabilityBadge(state: AvailabilityState, modifier: Modifier = Modifier) {
    if (state == AvailabilityState.UNKNOWN) return
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (state) {
        AvailabilityState.OFFLINE, AvailabilityState.IN_LIBRARY ->
            colors.primaryContainer to colors.onPrimaryContainer
        AvailabilityState.IN_PROGRESS, AvailabilityState.UNSEEN ->
            colors.secondaryContainer to colors.onSecondaryContainer
        AvailabilityState.SOURCE_DOWN -> colors.errorContainer to colors.onErrorContainer
        else -> colors.surfaceContainerHigh to colors.onSurfaceVariant
    }
    Surface(
        modifier = modifier
            .semantics { contentDescription = t(state.label) }
            .testTag("availability_${state.name.lowercase()}"),
        shape = RoundedCornerShape(8.dp),
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (state == AvailabilityState.OFFLINE) {
                Icon(Icons.Filled.CloudOff, contentDescription = null, modifier = Modifier.size(12.dp))
            }
            Text(
                t(state.label),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

// ---------------------------------------------------------- statut épisode

/**
 * Boutons de statut par épisode : À voir / En cours / Vu / Passé.
 * Le statut choisi est persisté localement et ne remplace pas l'état
 * « vu » calculé par l'historique : les deux restent visibles.
 */
@Composable
fun EpisodeStatusButtons(
    mediaId: String?,
    episodeId: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var status by remember(mediaId, episodeId) {
        mutableStateOf(PlusPrefs.episodeStatus(context, mediaId, episodeId))
    }
    var expanded by remember { mutableStateOf(false) }
    Box(modifier.testTag("episode_status_$episodeId")) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(12.dp),
            color = if (status == EpisodePersonalStatus.NONE) {
                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.70f)
            } else MaterialTheme.colorScheme.primaryContainer,
            contentColor = if (status == EpisodePersonalStatus.NONE) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Row(
                Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (status != EpisodePersonalStatus.NONE) {
                    Icon(Icons.Filled.Check, null, Modifier.size(15.dp))
                }
                Text(
                    t(if (status == EpisodePersonalStatus.NONE) "État" else status.label),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        androidx.compose.material3.DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(t("Aucun état")) },
                onClick = {
                    expanded = false
                    status = EpisodePersonalStatus.NONE
                    PlusPrefs.setEpisodeStatus(context, mediaId, episodeId, status)
                },
            )
            EpisodePersonalStatus.entries.filter { it != EpisodePersonalStatus.NONE }.forEach { candidate ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(t(candidate.label)) },
                    leadingIcon = if (status == candidate) {
                        { Icon(Icons.Filled.Check, null) }
                    } else null,
                    onClick = {
                        expanded = false
                        status = candidate
                        PlusPrefs.setEpisodeStatus(context, mediaId, episodeId, candidate)
                    },
                )
            }
        }
    }
}

// ------------------------------------------------------------- fiche rapide

/**
 * Fiche rapide : aperçu compact avant la fiche complète.
 * Sur TV, elle s'ouvre au focus prolongé via [Modifier.quickDetailsOnFocus] ;
 * au tactile/souris, l'appui long existant reste le chemin.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickDetailsSheet(
    item: SearchItemUi,
    availability: AvailabilityState,
    inLibrary: Boolean = availability == AvailabilityState.IN_LIBRARY,
    onPlay: (() -> Unit)? = null,
    onToggleLibrary: (() -> Unit)? = null,
    onOpenFull: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("quick_details"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier
                        .width(92.dp)
                        .height(138.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    SafeAsyncImage(
                        url = item.posterUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOfNotNull(
                        item.year?.toString(),
                        item.rating?.let { "★ ${"%.1f".format(it)}" },
                        item.statusLabel,
                        item.sourceName.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            meta,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (item.genres.isNotEmpty()) {
                        Text(
                            item.genres.take(4).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    AvailabilityBadge(availability)
                    item.unseenCount?.takeIf { it > 0 }?.let { unseen ->
                        Text(
                            t("$unseen épisode(s) à voir"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            if (onPlay != null || onToggleLibrary != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onPlay != null) {
                        EsButton(
                            label = t("Regarder"),
                            icon = Icons.Filled.PlayArrow,
                            role = EsButtonRole.Primary,
                            onClick = onPlay,
                            modifier = Modifier.weight(1f).testTag("quick_details_play"),
                        )
                    }
                    if (onToggleLibrary != null) {
                        EsButton(
                            label = t(if (inLibrary) "Retirer" else "À voir"),
                            icon = if (inLibrary) Icons.Filled.Check else Icons.Filled.PushPin,
                            role = EsButtonRole.Secondary,
                            onClick = onToggleLibrary,
                            modifier = Modifier.weight(1f).testTag("quick_details_library"),
                        )
                    }
                }
            }
            EsButton(
                label = t("Voir la fiche"),
                icon = Icons.Filled.Visibility,
                role = EsButtonRole.Ghost,
                onClick = onOpenFull,
                modifier = Modifier.fillMaxWidth().testTag("quick_details_open"),
            )
        }
    }
}

/**
 * Ouvre la fiche rapide quand le focus TV reste posé ~900 ms sur une
 * carte. Un focus qui traverse vite (D-pad en rafale) ne déclenche rien.
 */
@Composable
fun Modifier.quickDetailsOnFocus(
    enabled: Boolean,
    onQuickDetails: () -> Unit,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused, enabled) {
        if (enabled && focused) {
            delay(900L)
            if (focused) onQuickDetails()
        }
    }
    return this.onFocusChanged { focused = it.hasFocus }
}

// ----------------------------------------------------------------- balayage

/**
 * Actions par balayage sur une carte (historique / bibliothèque).
 * Balayer à gauche révèle l'action destructive, à droite l'action
 * positive ; les mêmes actions restent accessibles par les boutons
 * révélés (cibles ≥ 48 dp, utilisables au D-pad une fois révélées).
 */
@Composable
fun SwipeActionRow(
    rightLabel: String,
    leftLabel: String,
    onSwipeRight: () -> Unit,
    onSwipeLeft: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(0f) }
    val direction = swipeDirection(offsetX, widthPx)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { widthPx = it.width.toFloat() }
            .clip(RoundedCornerShape(18.dp))
            .background(
                when (direction) {
                    SwipeDirection.RIGHT -> MaterialTheme.colorScheme.primaryContainer
                    SwipeDirection.LEFT -> MaterialTheme.colorScheme.errorContainer
                    SwipeDirection.NONE -> Color.Transparent
                },
            )
            .testTag("swipe_action_row"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    t(rightLabel),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t(leftLabel),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), 0) }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when (swipeDirection(offsetX, widthPx)) {
                                SwipeDirection.RIGHT -> onSwipeRight()
                                SwipeDirection.LEFT -> onSwipeLeft()
                                SwipeDirection.NONE -> Unit
                            }
                            offsetX = 0f
                        },
                        onDragCancel = { offsetX = 0f },
                    ) { _, dragAmount ->
                        offsetX = (offsetX + dragAmount).coerceIn(-widthPx * 0.6f, widthPx * 0.6f)
                    }
                },
        ) {
            content()
        }
    }
}

// ------------------------------------------------------------- thème éditeur

/**
 * Éditeur teinte / chroma / contraste avec aperçu fidèle.
 * « Appliquer » écrit l'accent réel du thème ; l'aperçu montre le
 * ratio de contraste calculé, jamais un faux rendu.
 */
@Composable
fun ThemeEditorCard(
    onApplyAccent: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    var spec by remember { mutableStateOf(PlusPrefs.themeEditor(context)) }
    val accent = Color(spec.accentArgb(dark))
    val surface = Color(spec.surfaceArgb(dark))
    val ratio = spec.contrastRatio(dark)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp)
            .testTag("theme_editor_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            t("Éditeur de couleur fin"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        // Aperçu : fond teinté + carte + bouton accent, comme l'app.
        Box(
            Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(surface)
                .padding(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    t("Aperçu"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (dark) Color.White else Color(0xFF14181D),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = RoundedCornerShape(999.dp), color = accent) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                t("Lire"),
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accent.copy(alpha = 0.22f),
                    ) {
                        Text(
                            t("Dans ma liste"),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (dark) Color.White else Color(0xFF14181D),
                        )
                    }
                }
            }
        }
        Text(
            t("Contraste accent/fond : ${"%.1f".format(ratio)}:1") +
                if (ratio < 3.0) " — " + t("faible, l'accent sera peu lisible") else "",
            style = MaterialTheme.typography.bodySmall,
            color = if (ratio < 3.0) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Text(t("Teinte : ${spec.hueDeg.roundToInt()}°"), style = MaterialTheme.typography.labelLarge)
        Slider(
            value = spec.hueDeg,
            onValueChange = { spec = spec.copy(hueDeg = it).sanitized() },
            valueRange = 0f..360f,
            modifier = Modifier.testTag("theme_editor_hue"),
        )
        Text(
            t("Chroma (intensité colorée) : ${(spec.chroma * 100).roundToInt()} %"),
            style = MaterialTheme.typography.labelLarge,
        )
        Slider(
            value = spec.chroma,
            onValueChange = { spec = spec.copy(chroma = it).sanitized() },
            valueRange = 0f..1f,
            modifier = Modifier.testTag("theme_editor_chroma"),
        )
        Text(
            t("Contraste : ${(spec.contrast * 100).roundToInt()} %"),
            style = MaterialTheme.typography.labelLarge,
        )
        Slider(
            value = spec.contrast,
            onValueChange = { spec = spec.copy(contrast = it).sanitized() },
            valueRange = -1f..1f,
            modifier = Modifier.testTag("theme_editor_contrast"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EsButton(
                label = t("Appliquer cette couleur"),
                role = EsButtonRole.Primary,
                onClick = {
                    PlusPrefs.setThemeEditor(context, spec)
                    onApplyAccent(spec.accentArgb(dark))
                },
                modifier = Modifier.weight(1f).testTag("theme_editor_apply"),
            )
            EsButton(
                label = t("Réinitialiser"),
                role = EsButtonRole.Ghost,
                onClick = { spec = ThemeEditorSpec() },
            )
        }
    }
}

// ------------------------------------------- fond rotatif / écransaver

/**
 * Fond rotatif depuis les affiches favorites (opt-in vérifié par
 * l'appelant). Aucune affiche = rien n'est dessiné.
 */
@Composable
fun RotatingPosterBackground(
    posterUrls: List<String>,
    intervalMs: Long,
    modifier: Modifier = Modifier,
) {
    val posters = remember(posterUrls) {
        posterUrls.filter { it.isNotBlank() }.distinct().take(40)
    }
    if (posters.isEmpty()) return
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(posters, intervalMs) {
        while (true) {
            delay(intervalMs.coerceAtLeast(5_000L))
            nowMs = System.currentTimeMillis()
        }
    }
    val index = rotatingPosterIndex(posters.size, nowMs, intervalMs)
    if (index < 0) return
    Box(modifier.fillMaxSize().testTag("rotating_poster_bg")) {
        SafeAsyncImage(
            url = posters[index],
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.78f)),
        )
    }
}

/**
 * Écransaver bibliothèque (TV, opt-in) : affiches locales en plein
 * écran, titre lisible, n'importe quel appui le ferme (géré par
 * l'appelant qui capte les touches).
 */
@Composable
fun LibraryScreensaver(
    items: List<SearchItemUi>,
    intervalMs: Long = 12_000L,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit = {},
) {
    val withPosters = remember(items) {
        items.filter { !it.posterUrl.isNullOrBlank() || !it.bannerUrl.isNullOrBlank() }
            .distinctBy { it.id }
            .take(40)
    }
    if (withPosters.isEmpty()) return
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(withPosters, intervalMs) {
        while (true) {
            delay(intervalMs.coerceAtLeast(5_000L))
            nowMs = System.currentTimeMillis()
        }
    }
    val index = rotatingPosterIndex(withPosters.size, nowMs, intervalMs)
    if (index < 0) return
    val item = withPosters[index]
    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { onDismiss() }
            .testTag("library_screensaver"),
    ) {
        SafeAsyncImage(
            url = item.bannerUrl ?: item.posterUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f)),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(40.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                item.title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                item.year?.toString(),
                item.genres.take(3).joinToString(" · ").takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.85f))
            }
            Text(
                t("Appuyez sur une touche pour revenir"),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
            )
        }
    }
}

// --------------------------------------------------- sliders découverte

/**
 * Éditeur des sliders de découverte : activer/désactiver, valeur,
 * ordre (monter/descendre). Persisté localement, effet immédiat
 * dans Explorer.
 */
@Composable
fun DiscoverySlidersEditor(
    sliders: List<DiscoverySlider>,
    onChange: (List<DiscoverySlider>) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().testTag("discovery_sliders_editor"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            t("Curseurs de découverte"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            t("Chaque curseur devient une rangée dans Explorer, filtrée sur les catalogues déjà chargés. Aucun appel supplémentaire."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        sliders.forEachIndexed { index, slider ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Switch(
                    checked = slider.enabled,
                    onCheckedChange = { enabled ->
                        onChange(sliders.mapIndexed { i, s ->
                            if (i == index) s.copy(enabled = enabled) else s
                        })
                    },
                    modifier = Modifier.testTag("discovery_slider_toggle_${slider.id}"),
                )
                Column(Modifier.weight(1f)) {
                    Text(t(slider.title), style = MaterialTheme.typography.bodyLarge)
                    OutlinedTextField(
                        value = slider.value,
                        onValueChange = { value ->
                            onChange(sliders.mapIndexed { i, s ->
                                if (i == index) s.copy(value = value.take(60)) else s
                            })
                        },
                        singleLine = true,
                        label = {
                            Text(
                                t(
                                    when (slider.id) {
                                        "genre" -> "Genre (vide = tous)"
                                        "type" -> "Type (vide = tous)"
                                        "year" -> "Année minimum"
                                        "rating" -> "Note minimum"
                                        else -> "Valeur (vide = tout)"
                                    },
                                ),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Column {
                    EsChipAction(
                        label = "↑",
                        selected = false,
                        enabled = index > 0,
                        onClick = {
                            val reordered = sliders.toMutableList()
                            val moved = reordered.removeAt(index)
                            reordered.add(index - 1, moved)
                            onChange(reordered)
                        },
                    )
                    EsChipAction(
                        label = "↓",
                        selected = false,
                        enabled = index < sliders.lastIndex,
                        onClick = {
                            val reordered = sliders.toMutableList()
                            val moved = reordered.removeAt(index)
                            reordered.add(index + 1, moved)
                            onChange(reordered)
                        },
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------ recherche globale

/** Résultats locaux groupés de la recherche globale, actions comprises. */
@Composable
fun GlobalSearchHits(
    hits: List<GlobalHit>,
    onHit: (GlobalHit) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (hits.isEmpty()) return
    Column(
        modifier = modifier.fillMaxWidth().testTag("global_search_hits"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        hits.groupBy { it.kind }.forEach { (kind, group) ->
            Text(
                t(kind.label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp),
            )
            group.forEach { hit ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { onHit(hit) }
                        .testTag("global_hit_${hit.actionId}"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            hit.title,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (hit.subtitle.isNotBlank()) {
                            Text(
                                hit.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------- options de rangée

/** Feuille d'options d'une rangée : épingler, plafond, compteur, densité. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RowOptionsSheet(
    rowTitle: String,
    options: RowDisplayOptions,
    onChange: (RowDisplayOptions) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("row_options_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                t("Options de la rangée"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                rowTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PushPin, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("Épingler en haut de l'accueil"), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        t("Les rangées épinglées passent avant les autres, dans leur ordre actuel."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = options.pinned,
                    onCheckedChange = { onChange(options.copy(pinned = it)) },
                    modifier = Modifier.testTag("row_option_pinned"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(t("Afficher le nombre de titres"), style = MaterialTheme.typography.bodyLarge)
                }
                Switch(
                    checked = options.showCount,
                    onCheckedChange = { onChange(options.copy(showCount = it)) },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(t("Cartes compactes pour cette rangée"), style = MaterialTheme.typography.bodyLarge)
                }
                Switch(
                    checked = options.compact,
                    onCheckedChange = { onChange(options.copy(compact = it)) },
                )
            }
            Text(
                t(
                    if (options.maxItems == 0) {
                        "Titres affichés : réglage global"
                    } else {
                        "Titres affichés au maximum : ${options.maxItems}"
                    },
                ),
                style = MaterialTheme.typography.labelLarge,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0, 6, 10, 15, 20, 30).forEach { cap ->
                    EsChipAction(
                        label = if (cap == 0) t("Global") else cap.toString(),
                        selected = options.maxItems == cap,
                        onClick = { onChange(options.copy(maxItems = cap)) },
                    )
                }
            }
            EsButton(
                label = t("Fermer"),
                role = EsButtonRole.Primary,
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ------------------------------------------------------ profil sous-titres

/** Éditeur du profil de sous-titres d'une série (local, par fiche). */
@Composable
fun SubtitleProfileEditor(
    mediaId: String,
    modifier: Modifier = Modifier,
    onProfileChanged: (SubtitleSeriesProfile) -> Unit = {},
) {
    val context = LocalContext.current
    var profile by remember(mediaId) {
        mutableStateOf(PlusPrefs.subtitleProfile(context, mediaId))
    }
    fun update(next: SubtitleSeriesProfile) {
        profile = next.sanitized()
        PlusPrefs.setSubtitleProfile(context, mediaId, profile)
        onProfileChanged(profile)
    }
    Column(
        modifier = modifier.fillMaxWidth().testTag("subtitle_profile_editor"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            t("Profil de sous-titres de cette série"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            t("Langue, décalage et vitesse mémorisés pour cette série uniquement."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = profile.language,
            onValueChange = { update(profile.copy(language = it)) },
            singleLine = true,
            label = { Text(t("Langue préférée (ex. français)")) },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            t("Décalage : ${profile.delayMs} ms"),
            style = MaterialTheme.typography.labelLarge,
        )
        Slider(
            value = profile.delayMs.toFloat(),
            onValueChange = { update(profile.copy(delayMs = it.roundToInt())) },
            valueRange = -10_000f..10_000f,
            modifier = Modifier.testTag("subtitle_profile_delay"),
        )
        Text(
            t("Vitesse des sous-titres : ${profile.speedPercent} %"),
            style = MaterialTheme.typography.labelLarge,
        )
        Slider(
            value = profile.speedPercent.toFloat(),
            onValueChange = { update(profile.copy(speedPercent = it.roundToInt())) },
            valueRange = 80f..125f,
        )
        if (!profile.isDefault) {
            EsButton(
                label = t("Effacer ce profil"),
                role = EsButtonRole.Ghost,
                onClick = { update(SubtitleSeriesProfile()) },
            )
        }
    }
}

// -------------------------------------------------------- store extensions

/**
 * Bloc « store » d'une fiche extension : captures déclarées (si le
 * dépôt en fournit), versions, permissions expliquées, état.
 * Sans captures déclarées, on le dit au lieu d'inventer des images.
 */
@Composable
fun ExtensionStoreExtras(
    screenshots: List<String>,
    installedVersionLabel: String?,
    availableVersionLabel: String?,
    permissions: List<String>,
    stateLabel: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().testTag("extension_store_extras"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Text(
                t(stateLabel),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        val versions = listOfNotNull(
            installedVersionLabel?.takeIf { it.isNotBlank() }
                ?.let { t("Installée : v$it") },
            availableVersionLabel?.takeIf { it.isNotBlank() }
                ?.let { t("Disponible : v$it") },
        )
        if (versions.isNotEmpty()) {
            Text(
                versions.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            t("Captures"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        val shots = screenshots.filter { it.startsWith("https://") }.distinct().take(8)
        if (shots.isEmpty()) {
            Text(
                t("Aucune capture déclarée par ce dépôt."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                shots.forEach { url ->
                    Box(
                        Modifier
                            .width(150.dp)
                            .height(260.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        SafeAsyncImage(
                            url = url,
                            contentDescription = t("Capture de l'extension"),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
            }
        }
        Text(
            t("Permissions déclarées"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        if (permissions.isEmpty()) {
            Text(
                t("Aucune permission déclarée."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            permissions.distinct().forEach { permission ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                    Text(
                        t(extensionPermissionLabel(permission)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
