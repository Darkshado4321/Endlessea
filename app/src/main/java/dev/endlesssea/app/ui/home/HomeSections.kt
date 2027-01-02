package dev.endlesssea.app.ui.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.components.glass
import dev.endlesssea.app.ui.components.MediaCard
import dev.endlesssea.app.ui.components.UiTuning
import dev.endlesssea.app.ui.details.LanguageMatch
import dev.endlesssea.app.ui.local.LocalVideoThumbnail
import dev.endlesssea.app.ui.motion.LocalAppMotion
import dev.endlesssea.app.ui.search.SearchItemUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

@Composable
internal fun HomeQuickShortcutsRow(
    onOpenForYou: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenTrackers: () -> Unit,
    onOpenExtensions: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HomeShortcutChip(t("Pour vous"), Icons.Filled.AutoAwesome, "home_chip_foryou", onOpenForYou)
        HomeShortcutChip(t("Calendrier"), Icons.Filled.CalendarMonth, "home_chip_calendar", onOpenCalendar)
        HomeShortcutChip(t("Historique"), Icons.Filled.History, "home_chip_history", onOpenHistory)
        HomeShortcutChip(t("Trackers"), Icons.Filled.BookmarkAdded, "home_chip_trackers", onOpenTrackers)
        HomeShortcutChip(t("Extensions"), Icons.Filled.Extension, "home_chip_extensions", onOpenExtensions)
    }
}

@Composable
private fun HomeShortcutChip(
    label: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = false,
        onClick = onClick,
        modifier = Modifier.testTag(tag),
        leadingIcon = {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        },
        label = {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
            labelColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = false,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
    )
}

internal data class HeroPresentation(
    val large: Boolean,
    val height: androidx.compose.ui.unit.Dp,
    val centered: Boolean = false,
    val showActions: Boolean = true,
    val bottomGlass: Boolean = false,
    val compactCopy: Boolean = false,
)

/**
 * Les variantes gardent des identifiants persistés : leur rendu et leur nom
 * visible peuvent évoluer sans réinitialiser le choix d'un utilisateur.
 */
internal fun heroPresentation(style: String): HeroPresentation = when (style) {
    "cloudstream" -> HeroPresentation(large = true, height = 520.dp)
    "nuvio" -> HeroPresentation(large = true, height = 560.dp, centered = true)
    "zangetsu" -> HeroPresentation(large = true, height = 500.dp, showActions = false, compactCopy = true)
    "glass" -> HeroPresentation(large = true, height = 550.dp, bottomGlass = true)
    "showcase" -> HeroPresentation(large = true, height = 570.dp)
    "showcase_clean" -> HeroPresentation(large = true, height = 535.dp, showActions = false, compactCopy = true)
    // Le défaut conserve exactement sa forme compacte historique, mais n'y
    // superpose plus de boutons : toute la forme reste la cible d'ouverture.
    else -> HeroPresentation(large = false, height = 310.dp, showActions = false)
}

internal fun isLargeHeroStyle(style: String): Boolean = heroPresentation(style).large

internal fun resolvedHeroHeight(style: String, screenWidthDp: Int, screenHeightDp: Int): androidx.compose.ui.unit.Dp {
    val presentation = heroPresentation(style)
    if (!presentation.large) return presentation.height
    val viewportHeight = if (screenWidthDp >= 600) {
        (screenHeightDp * 0.66f).dp.coerceIn(380.dp, 600.dp)
    } else {
        (screenHeightDp * 0.72f).dp.coerceIn(420.dp, 600.dp)
    }
    return minOf(presentation.height, viewportHeight)
}

/** Garde au plus sept repères visibles, centrés autour de la page courante. */
internal fun heroIndicatorWindow(itemCount: Int, currentPage: Int): IntRange {
    if (itemCount <= 0) return 1..0
    val visible = minOf(itemCount, 7)
    val start = (currentPage - visible / 2).coerceIn(0, itemCount - visible)
    return start until (start + visible)
}

@Composable
internal fun FeaturedBanner(
    items: List<SearchItemUi>,
    autoScroll: Boolean,
    style: String = "classic",
    heightOverride: androidx.compose.ui.unit.Dp? = null,
    onClick: (String) -> Unit,
    onPlay: (String) -> Unit,
    onAdd: (String) -> Unit,
    onLongClick: ((String) -> Unit)? = null,
) {
    if (items.isEmpty()) return
    val pager = rememberPagerState(pageCount = { items.size })
    val scope = rememberCoroutineScope()
    val presentation = heroPresentation(style)
    val motion = LocalAppMotion.current
    val configuration = LocalConfiguration.current
    val heroHeight = heightOverride ?: resolvedHeroHeight(
        style = style,
        screenWidthDp = configuration.screenWidthDp,
        screenHeightDp = configuration.screenHeightDp,
    )

    LaunchedEffect(autoScroll, items.size, motion.loop) {
        if (!autoScroll || items.size < 2 || !motion.loop) return@LaunchedEffect
        while (true) {
            delay(8_000)
            // Ne jamais arracher le pager au doigt. Après un geste, un cycle
            // complet s'écoule avant que la rotation automatique reprenne.
            if (!pager.isScrollInProgress) {
                pager.animateScrollToPage((pager.currentPage + 1) % items.size)
            }
        }
    }

    val heroShape = if (presentation.large) {
        RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)
    } else {
        RoundedCornerShape(26.dp)
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .then(if (presentation.large) Modifier else Modifier.padding(horizontal = 16.dp))
            .clip(heroShape),
    ) {
        HorizontalPager(
            state = pager,
            key = { items[it].id },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val item = items[page]
            val pageOffset = ((pager.currentPage - page) + pager.currentPageOffsetFraction)
                .coerceIn(-1f, 1f)
            Box(
                Modifier
                    .fillMaxSize()
                    .combinedClickable(
                        onClickLabel = t("Ouvrir la fiche"),
                        role = Role.Button,
                        onClick = { onClick(item.id) },
                        onLongClick = { onLongClick?.invoke(item.id) },
                    ),
            ) {
                // Repli soigné pour les sources sans bannière et pour l'aperçu
                // hors ligne des réglages : jamais de grand rectangle vide.
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.70f),
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.34f),
                                    MaterialTheme.colorScheme.surface,
                                ),
                            ),
                        ),
                )
                AsyncImage(
                    model = item.bannerUrl ?: item.posterUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // Le léger recadrage reste stable lorsque les
                            // animations sont coupées ; seuls les mouvements
                            // et variations disparaissent.
                            val scale = 1.04f + if (motion.enabled) pageOffset.absoluteValue * 0.025f else 0f
                            scaleX = scale
                            scaleY = scale
                            if (motion.enabled) {
                                // L'image glisse moins vite que le doigt : le plan
                                // garde de la profondeur sans retarder le geste.
                                translationX = pageOffset * size.width * 0.10f
                            }
                        },
                )
                HeroImageTreatment(style)

                LanguageMatch.shortBadge(item.subtitle)?.let { badge ->
                    HeroLanguageBadge(
                        badge = badge,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = if (presentation.large) 92.dp else 14.dp, end = 14.dp),
                    )
                }

                if (presentation.bottomGlass) {
                    // Une seule nappe de verre, intégrée au bas de l'image :
                    // jamais une carte flottante déposée dans la bannière.
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(238.dp)
                            .glass(cornerRadius = 0.dp, scaleRadiusWithTuning = false)
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = 0.34f),
                                shape = RoundedCornerShape(topStart = 1.dp, topEnd = 1.dp),
                            ),
                    )
                }

                HeroCopy(
                    item = item,
                    presentation = presentation,
                    style = style,
                    modifier = Modifier
                        .align(if (presentation.centered) Alignment.BottomCenter else Alignment.BottomStart)
                        .fillMaxWidth(if (presentation.large) 0.90f else 1f)
                        .graphicsLayer {
                            if (motion.enabled) {
                                translationX = pageOffset * size.width * 0.16f
                                alpha = 1f - pageOffset.absoluteValue * 0.58f
                            }
                        }
                        .padding(
                            start = if (presentation.large) 24.dp else 16.dp,
                            end = if (presentation.large) 24.dp else 16.dp,
                            bottom = if (presentation.large) 36.dp else 28.dp,
                        ),
                    onPlay = { onPlay(item.id) },
                    onAdd = { onAdd(item.id) },
                )
            }
        }

        if (items.size > 1) {
            Row(
                Modifier
                    .align(if (presentation.centered) Alignment.BottomCenter else Alignment.BottomEnd)
                    .padding(
                        end = if (presentation.centered) 0.dp else if (presentation.large) 24.dp else 16.dp,
                        bottom = 13.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                heroIndicatorWindow(items.size, pager.currentPage).forEach { index ->
                    val selected = index == pager.currentPage
                    val elementLabel = t("Élément")
                    val indicatorWidth by animateDpAsState(
                        targetValue = if (selected) 26.dp else 7.dp,
                        animationSpec = if (motion.enabled) {
                            spring(dampingRatio = 0.82f, stiffness = 520f)
                        } else {
                            snap()
                        },
                        label = "hero_indicator_width",
                    )
                    Box(
                        Modifier
                            .width(indicatorWidth)
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (selected) 0.96f else 0.38f))
                            .semantics {
                                contentDescription = "$elementLabel ${index + 1} / ${items.size}"
                                this.selected = selected
                                role = Role.Button
                            }
                            .clickable {
                                scope.launch {
                                    if (motion.enabled) pager.animateScrollToPage(index)
                                    else pager.scrollToPage(index)
                                }
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroImageTreatment(style: String) {
    val brush = when (style) {
        "cloudstream" -> Brush.horizontalGradient(
            listOf(Color.Black.copy(alpha = 0.88f), Color.Black.copy(alpha = 0.30f), Color.Transparent),
        )
        "zangetsu", "showcase_clean" -> Brush.linearGradient(
            listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent, Color.Black.copy(alpha = 0.30f)),
        )
        "nuvio" -> Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.04f), Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.90f)),
        )
        "showcase" -> Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.02f), Color.Transparent, Color.Black.copy(alpha = 0.95f)),
        )
        "glass" -> Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.02f), Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.62f)),
        )
        else -> Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.22f), Color.Black.copy(alpha = 0.88f)),
        )
    }
    Box(Modifier.fillMaxSize().background(brush))
}

@Composable
private fun HeroCopy(
    item: SearchItemUi,
    presentation: HeroPresentation,
    style: String,
    modifier: Modifier,
    onPlay: () -> Unit,
    onAdd: () -> Unit,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (presentation.centered) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text(
            text = t(item.title),
            style = if (presentation.large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black,
            color = Color.White,
            textAlign = if (presentation.centered) TextAlign.Center else TextAlign.Start,
            maxLines = if (presentation.compactCopy) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (presentation.large && !presentation.compactCopy) {
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                item.rating?.takeIf { it > 0.0 }?.let { HeroMetaChip("★ ${"%.1f".format(it)}") }
                item.year?.takeIf { it > 0 }?.let { HeroMetaChip(it.toString()) }
                item.type?.let { HeroMetaChip(it.name.lowercase().replaceFirstChar(Char::uppercase)) }
            }
        }
        val blurb = item.subtitle?.takeIf { LanguageMatch.shortBadge(it) == null }
        if (!blurb.isNullOrBlank() && !presentation.compactCopy) {
            Text(
                text = blurb,
                modifier = Modifier.padding(top = 7.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.86f),
                textAlign = if (presentation.centered) TextAlign.Center else TextAlign.Start,
                maxLines = if (style == "classic") 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (presentation.showActions) {
            Spacer(Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroPrimaryButton(onClick = onPlay)
                HeroAddButton(onClick = onAdd)
            }
        }
    }
}

@Composable
private fun HeroPrimaryButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .height(48.dp)
            .testTag("home_banner_play_button"),
        shape = CircleShape,
        color = Color.White,
        contentColor = Color(0xFF101218),
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF101218)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(21.dp),
                    tint = Color.White,
                )
            }
            Text(t("Ouvrir"), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun HeroAddButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .testTag("home_banner_add_button"),
        shape = CircleShape,
        color = Color(0xA61A1D25),
        contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.38f)),
        shadowElevation = 5.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, contentDescription = t("Ajouter"), modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun HeroLanguageBadge(badge: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color(0xA6111319),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
    ) {
        Text(
            badge,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun HeroMetaChip(label: String) {
    Text(
        text = label,
        color = Color.White.copy(alpha = 0.86f),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
    )
}

@Composable
internal fun PosterPeekCarousel(items: List<SearchItemUi>, onClick: (String) -> Unit) {
    val pager = rememberPagerState(pageCount = { items.size })
    HorizontalPager(
        state = pager,
        contentPadding = PaddingValues(horizontal = 28.dp),
        pageSpacing = 12.dp,
    ) { page ->
        val item = items[page]
        Column(Modifier.fillMaxWidth().clickable { onClick(item.id) }) {
            Box(Modifier.fillMaxWidth().aspectRatio(0.78f).clip(RoundedCornerShape(22.dp))) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Text(
                t(item.title),
                Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun PortraitCarousel(items: List<SearchItemUi>, onClick: (String) -> Unit) {
    val cardGap by UiTuning.cardGap.collectAsState()
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(cardGap.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        items(items, key = { it.id }) { item ->
            MediaCard(item = item, onClick = { onClick(item.id) })
        }
    }
}

@Composable
fun MediaRow(
    title: String,
    items: List<SearchItemUi>,
    onMediaClick: (String) -> Unit,
    iconUrl: String? = null,
    onSeeAll: (() -> Unit)? = null,
    /**
     * §accueil : masquer cette rangee. `null` = rangee non masquable (local,
     * apercu), ce qui evite d'offrir une action sans effet.
     */
    onHide: (() -> Unit)? = null,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // §accueil : le logo de l'extension est MASQUE par defaut devant
            // le titre des rangees. Les rangees portent deja le nom de leur
            // categorie, et la meme vignette repetee a chaque ligne alourdit
            // la lecture. Le reglage « Interface » permet de les remettre.
            val showSourceIcons by UiTuning.showRowSourceIcons.collectAsState()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (iconUrl != null && showSourceIcons) {
                    SafeAsyncImage(
                        url = iconUrl,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    t(title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // Compteur de titres, comme dans Dantotsu. La recherche et le
                // tirage au hasard, eux, ont ete retires de la rangee a la
                // demande de l'utilisateur : ils alourdissaient l'accueil.
                // Ils vivent desormais dans l'ecran « Tout voir ».
                if (items.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    ) {
                        Text(
                            "${items.size}",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (onSeeAll != null) {
                TextButton(onClick = onSeeAll) {
                    Text(t("Tout voir"), color = MaterialTheme.colorScheme.primary)
                }
            }
            // §accueil : masquage de la rangee depuis l'accueil. Volontairement
            // discret — une icone sans libelle — pour ne pas alourdir l'en-tete.
            if (onHide != null) {
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = t("Options de la section"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(t("Masquer cette section")) },
                            leadingIcon = { Icon(Icons.Filled.VisibilityOff, null) },
                            onClick = { menuOpen = false; onHide() },
                        )
                    }
                }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(UiTuning.cardGap.collectAsState().value.dp),
        ) {
            items(items, key = { it.id }) { item ->
                MediaCard(item = item, onClick = { onMediaClick(item.id) })
            }
        }
    }
}

@Composable
internal fun EmptyHome(onBrowseExtensions: () -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(24.dp),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.size(32.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                t("Aucune extension installée"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                t("Endless Sea ne contient aucune source en dur. Ajoutez un dépôt d'extensions pour commencer."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onBrowseExtensions,
                modifier = Modifier.testTag("home_empty_extensions_button"),
            ) {
                Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(t("Ouvrir Extensions"), maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
internal fun ProviderRow(
    title: String,
    subtitle: String,
    iconUrl: String? = null,
    selected: Boolean,
    enabled: Boolean = true,
    health: dev.endlesssea.app.extensions.SourceHealthReport? = null,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconUrl != null) {
                SafeAsyncImage(url = iconUrl, contentDescription = null, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)))
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.padding(8.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    t(title),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                )
                val statusLabel = when (health?.status) {
                    dev.endlesssea.app.extensions.SourceHealthStatus.HEALTHY -> "OK · ${health.latencyMs} ms"
                    dev.endlesssea.app.extensions.SourceHealthStatus.DEGRADED -> t("Dégradé") + " · ${health.detail}"
                    dev.endlesssea.app.extensions.SourceHealthStatus.DOWN -> t("Source en panne — inutile d'insister")
                    dev.endlesssea.app.extensions.SourceHealthStatus.CHECKING -> t("Vérification…")
                    else -> null
                }
                Text(
                    statusLabel ?: t(subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = when (health?.status) {
                        dev.endlesssea.app.extensions.SourceHealthStatus.DOWN -> MaterialTheme.colorScheme.error
                        dev.endlesssea.app.extensions.SourceHealthStatus.DEGRADED -> MaterialTheme.colorScheme.tertiary
                        else -> if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

@Composable
internal fun ContinueWatchingRow(
    items: List<ContinueItemUi>,
    onContinue: (ContinueItemUi) -> Unit,
    onOpenDetails: (ContinueItemUi) -> Unit,
    /** (episodeId, mediaId) : le mediaId permet de retirer toute la serie que la carte represente. */
    onDeleteHistory: (String, String?) -> Unit,
    onOpenHistory: (() -> Unit)? = null,
) {
    var pendingDelete by remember { mutableStateOf<ContinueItemUi?>(null) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                t("Reprendre la lecture"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (onOpenHistory != null) {
                TextButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.testTag("home_continue_history_button"),
                ) {
                    Text(t("Historique"), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        val cardStyle by UiTuning.historyCardStyle.collectAsState()
        if (cardStyle == "bootiful") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(UiTuning.cardGap.collectAsState().value.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    ContinueWatchingCard(
                        item = item,
                        onOpenDetails = { onOpenDetails(item) },
                        onPlay = { onContinue(item) },
                        onRequestDelete = { pendingDelete = item },
                    )
                }
            }
        } else {
            val lineGap by UiTuning.cardGap.collectAsState()
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(lineGap.dp)) {
                items.forEach { item ->
                    ContinueWatchingLine(
                        item = item,
                        frosted = cardStyle == "frosted",
                        onOpenDetails = { onOpenDetails(item) },
                        onPlay = { onContinue(item) },
                        onRequestDelete = { pendingDelete = item },
                    )
                }
            }
        }
    }
    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(t("Supprimer de l’historique ?")) },
            text = {
                // La carte represente la serie entiere : le dire, sinon
                // l'utilisateur croit ne retirer qu'un episode.
                val whole = item.mediaId.isNotBlank()
                Text(
                    if (whole) {
                        "« ${item.title} » sera retiré de l’historique, avec tous ses épisodes en cours. Aucun fichier ne sera supprimé."
                    } else {
                        "« ${item.title} » sera retiré de l’historique. Le fichier ou l’épisode ne sera pas supprimé."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = { onDeleteHistory(item.episodeId, item.mediaId); pendingDelete = null }) {
                    Text(t("Supprimer"))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(t("Annuler")) }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueWatchingCard(
    item: ContinueItemUi,
    onOpenDetails: () -> Unit,
    onPlay: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    var menuOpen by remember(item.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val playContentDesc = t("Lire")
    val nextReadyText = if (item.nextPreloaded) {
        val label = item.nextEpisodeLabel.orEmpty()
        if (label.isNotBlank()) t("Suivant prêt") + " · $label" else t("Suivant prêt")
    } else null

    // §tailles-de-reference : la carte « continuer » est en paysage. Elle
    // faisait 196 x 112, soit un rapport de 1,75 — ni le 16:9 de la vignette
    // qu'elle affiche, ni la largeur de reference. L'image etait donc
    // legerement rognee ou etiree. On passe a 185 de large et a un 16:9
    // exact, et la taille suit le reglage global des cartes.
    val cwScale by UiTuning.cardScale.collectAsState()
    val cwWidth = (185f * cwScale).dp
    val cwThumbHeight = cwWidth * 9f / 16f

    Box {
        GlassCard(
            modifier = Modifier.width(cwWidth),
            cornerRadius = 18.dp,
            contentPadding = PaddingValues(8.dp),
        ) {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(cwThumbHeight)
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(onClick = onOpenDetails, onLongClick = { menuOpen = true }),
                ) {
                    when {
                        !item.thumbUrl.isNullOrBlank() -> AsyncImage(
                            model = item.thumbUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        item.localVideoUri != null -> LocalVideoThumbnail(
                            uri = item.localVideoUri,
                            bytes = 0L,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.65f),
                                    ),
                                ),
                            ),
                    )
                    val epLabel = episodePill(item.subtitle).ifBlank { item.subtitle }
                    if (epLabel.isNotBlank()) {
                        Text(
                            epLabel,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.68f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                    // §personnalisation : la forme de la progression vient du
                    // reglage fin de la carte. Le champ « progress » de
                    // CardStyleSpec n'avait aucun lecteur : la barre etait
                    // toujours affichee, le reglage sans effet. Il ne pouvait
                    // pas vivre dans MediaCard, qui ignore tout de la
                    // progression — c'est ici que la donnee existe.
                    val cardStyleId by dev.endlesssea.app.ui.components.UiTuning.cardStyle.collectAsState()
                    val progressStyle = dev.endlesssea.app.ui.components.UiTuning
                        .cardSpecFor(cardStyleId).progress
                    val percent = (item.progress * 100).toInt().coerceIn(0, 100)
                    if (percent in 1..99 &&
                        progressStyle != dev.endlesssea.app.ui.components.CardStyleSpec.Progress.NONE
                    ) {
                        Text(
                            "$percent%",
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.68f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                    if (nextReadyText != null) {
                        Text(
                            nextReadyText,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 6.dp, bottom = 8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.90f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (progressStyle != dev.endlesssea.app.ui.components.CardStyleSpec.Progress.NONE) {
                        // PILL : barre plus epaisse et arrondie, comme une
                        // pastille. BAR et OUTSIDE gardent le filet fin.
                        val pill = progressStyle == dev.endlesssea.app.ui.components.CardStyleSpec.Progress.PILL
                        LinearProgressIndicator(
                            progress = { item.progress },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(if (pill) 0.88f else 1f)
                                .padding(bottom = if (pill) 5.dp else 0.dp)
                                .then(if (pill) Modifier.clip(RoundedCornerShape(50)) else Modifier)
                                .height(if (pill) 6.dp else 4.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            drawStopIndicator = {},
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenDetails),
                    ) {
                        Text(
                            t(item.title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val metaLine = item.remainingLabel.ifBlank { item.watchedLabel }
                        if (metaLine.isNotBlank()) {
                            Text(
                                metaLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        onClick = onPlay,
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_continue_play_${item.episodeId}"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.PlayArrow, playContentDesc, Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (item.mediaId.isNotBlank()) {
                DropdownMenuItem(text = { Text(t("Ouvrir la fiche")) }, onClick = { menuOpen = false; onOpenDetails() })
            }
            DropdownMenuItem(text = { Text(t("Supprimer de l’historique")) }, onClick = { menuOpen = false; onRequestDelete() })
        }
    }
}

@Composable
private fun ContinueWatchingLine(
    item: ContinueItemUi,
    frosted: Boolean,
    onOpenDetails: () -> Unit,
    onPlay: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val rowContent: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenDetails)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // §tailles-de-reference : la vignette suit l'echelle des cartes,
            // en 16:9 comme la carte « continuer » au-dessus.
            val lineScale by UiTuning.cardScale.collectAsState()
            val lineThumbW = (72f * lineScale).dp
            Box(Modifier.size(width = lineThumbW, height = lineThumbW * 9f / 16f).clip(RoundedCornerShape(8.dp))) {
                when {
                    !item.thumbUrl.isNullOrBlank() -> AsyncImage(item.thumbUrl, item.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    item.localVideoUri != null -> LocalVideoThumbnail(item.localVideoUri, 0L, Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(t(item.title), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                val infoLine = buildString {
                    append(item.remainingLabel.ifBlank { item.subtitle })
                    if (item.nextPreloaded) {
                        append(" · ")
                        append(t("Suivant prêt"))
                    }
                }
                Text(infoLine, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(
                onClick = onPlay,
                modifier = Modifier.size(48.dp).testTag("home_continue_play_${item.episodeId}"),
            ) { Icon(Icons.Filled.PlayArrow, t("Lire"), tint = MaterialTheme.colorScheme.primary) }
            IconButton(
                onClick = onRequestDelete,
                modifier = Modifier.size(48.dp),
            ) { Icon(Icons.Filled.Delete, t("Supprimer"), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    if (frosted) {
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) { rowContent() }
    } else {
        rowContent()
    }
}

private fun episodePill(subtitle: String): String {
    val season = Regex("(?i)\\bS(\\d+)").find(subtitle)?.groupValues?.get(1)
    val episode = Regex("(?i)épisode\\s*(\\d+)").find(subtitle)?.groupValues?.get(1)
        ?: Regex("(?i)\\bE(\\d+)").find(subtitle)?.groupValues?.get(1)
    return when {
        season != null && episode != null -> "S$season E$episode"
        episode != null -> "E$episode"
        else -> ""
    }
}
