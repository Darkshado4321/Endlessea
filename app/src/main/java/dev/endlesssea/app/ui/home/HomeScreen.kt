package dev.endlesssea.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Home
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import coil.compose.AsyncImage
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.components.LocalSectionMenu
import dev.endlesssea.app.ui.components.glass
import dev.endlesssea.app.ui.search.SearchItemUi
import kotlinx.coroutines.delay

/**
 * Accueil (spec §10) : grande bannière horizontale auto/manuelle + rangées
 * « Ajouts récents », « Reprendre », « Téléchargements en cours », « Favoris ».
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class) // ModalBottomSheet
@Composable
fun HomeScreen(
    onMediaClick: (String) -> Unit,
    /** §barre-haut (conversation 4) : bouton loupe de la barre. */
    onSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    /** §tout-voir : (source, catégorie) → page complète du catalogue. */
    onSeeAll: (String, String) -> Unit = { _, _ -> },
    viewModel: HomeViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    /** Reprend directement l'épisode indiqué dans l'historique. */
    onContinue: (ContinueItemUi) -> Unit = { onMediaClick(it.id) },
    /** Ouvre la fiche du média, distincte de la cible épisode. */
    onOpenContinueDetails: (ContinueItemUi) -> Unit = { onMediaClick(it.mediaId) },
    onOpenAgenda: (String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    // §fournisseurs : état et feuille modale hissés hors de la LazyColumn —
    // LazyListScope n'est pas @Composable, on ne peut y appeler ni remember
    // ni ModalBottomSheet (erreur « @Composable invocations can only happen
    // from the context of a @Composable function »).
    var providerSheetOpen by remember { mutableStateOf(false) }
    var forYouOpen by remember { mutableStateOf(false) }
    val carouselStyle by dev.endlesssea.app.ui.components.UiTuning.carouselStyle.collectAsState()
    val forYouPlace by viewModel.forYouPlace.collectAsState()
    // §fournisseur-en-haut : la barre du haut demande l'ouverture de la feuille
    val providerRequest by HomeUiBus.providerSheetRequest.collectAsState()
    androidx.compose.runtime.LaunchedEffect(providerRequest) {
        if (providerRequest > 0) providerSheetOpen = true
    }
    // Le libellé affiché dans la barre suit le filtre courant
    androidx.compose.runtime.LaunchedEffect(state.sourceFilter, state.sources) {
        HomeUiBus.publishProvider(
            state.sources.firstOrNull { it.first == state.sourceFilter }?.second ?: "Toutes mes sources",
            state.sourceFilter,
        )
    }
    val animationsOn = dev.endlesssea.app.ui.motion.LocalAppMotion.current.loop

    // §accueil-actualiser : tirer vers le bas recharge les catalogues des extensions
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = state.loading,
        onRefresh = {
            viewModel.loadRemote()
            viewModel.publishSources()
        },
        modifier = Modifier.fillMaxSize(),
    ) {

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            // §barre-haut (conversation 4) : la barre en verre liquide remplace
            // les boutons flottants — titre = source courante, sous-titre fixe.
            HomeTopBar(
                activeExtensionName = state.sources.firstOrNull { it.first == state.sourceFilter }?.second,
                onOpenSettings = onOpenSettings,
                onOpenSearch = onSearch,
                onOpenMenu = { HomeUiBus.openProviderSheet() },
            )
        }
        item {
            androidx.compose.runtime.key(state.sourceFilter) {
            if (state.featured.isNotEmpty()) {
                // §anymex-ui : « Carousel Style » — bannière pleine largeur (classic)
                // ou rangée d'affiches verticales (portrait).
                if (carouselStyle == "portrait") {
                    PortraitCarousel(items = state.featured, onClick = onMediaClick)
                } else if (carouselStyle == "affiches") {
                    PosterPeekCarousel(items = state.featured, onClick = onMediaClick)
                } else
                FeaturedBanner(
                    items = state.featured,
                    autoScroll = state.bannerAutoScroll && animationsOn,
                    onClick = onMediaClick,
                    onPlay = { onMediaClick(it) },
                    onAdd = { viewModel.onAddToLibrary(it) },
                )
            } else if (state.loading) {
                Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                    dev.endlesssea.app.ui.components.CatalogLoadingSkeleton()
                }
            } else {
                val sectionMenu = LocalSectionMenu.current
                EmptyHome(onBrowseExtensions = sectionMenu.extensions)
            }
            }
        }

        // §reprendre : masquée s'il n'y a rien (plus de rangée vide).
        // §carte-historique : mêmes cartes que la page Historique — vignette 16:9,
        // barre de progression, temps restant et date de visionnage (conversation 9).
        if (state.continueWatching.isNotEmpty()) {
            item {
                ContinueWatchingRow(
                    items = state.continueWatching,
                    onContinue = onContinue,
                    onOpenDetails = onOpenContinueDetails,
                    onDeleteHistory = viewModel::deleteHistoryEntry,
                )
            }
        }

        val forYouItems = state.remoteRows.flatMap { it.items }.distinctBy { it.id }.take(20)
        if ((forYouPlace == "home" || forYouPlace == "both") && forYouItems.isNotEmpty()) {
            item {
                MediaRow(
                    title = "Pour vous",
                    items = forYouItems,
                    onMediaClick = onMediaClick,
                    onSeeAll = { forYouOpen = true },
                )
            }
        }

        // §fournisseur-en-haut : le bouton n'est plus au milieu de la liste,
        // il vit dans la barre du haut (MainActivity) ; seule la feuille reste ici.

        // §fournisseur-en-haut : la rangée de pastilles de sources a disparu —
        // le bouton de la barre du haut suffit (demande utilisateur).

        state.remoteRows
            .filter { state.sourceFilter == "ALL" || it.sourcePkg == state.sourceFilter }
            .forEach { row ->
            item(key = "remote-${row.sourcePkg}-${row.category}") {
                MediaRow(
                    title = row.title, items = row.items, onMediaClick = onMediaClick,
                    iconUrl = row.iconUrl,
                    onSeeAll = { onSeeAll(row.sourcePkg, row.category) },
                )
            }
        }

        // §accueil-favoris : la rangée « Favoris » a été retirée de l'accueil
        // (demande utilisateur) — elle reste dans la bibliothèque.
    }

            if (providerSheetOpen) {
                androidx.compose.material3.ModalBottomSheet(
                    onDismissRequest = { providerSheetOpen = false },
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        Text(dev.endlesssea.app.i18n.t("Choisir le fournisseur"), style = MaterialTheme.typography.titleLarge)
                        Text(
                            dev.endlesssea.app.i18n.t("Quelle source alimente l'accueil « à la une » ?"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))

                        ProviderRow(
                            title = "Toutes mes sources",
                            subtitle = "Les catalogues de chaque extension fusionnés",
                            selected = state.sourceFilter == "ALL",
                            enabled = true,
                        ) { viewModel.setSourceFilter("ALL"); providerSheetOpen = false }

                        state.sources.forEach { (pkg, name, iconUrl) ->
                            ProviderRow(
                                title = name,
                                subtitle = "Catalogue de l'extension $name",
                                iconUrl = iconUrl,
                                selected = state.sourceFilter == pkg,
                                enabled = true,
                            ) { viewModel.setSourceFilter(pkg); providerSheetOpen = false }
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            dev.endlesssea.app.i18n.t("Trackers & métadonnées (gratuits)"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        listOf(
                            "AniList" to "Suivi anime & manga (gratuit)",
                            "MyAnimeList" to "La plus grande base anime & manga",
                        ).forEach { (t, sub) ->
                            ProviderRow(
                                title = t, subtitle = "$sub · bientôt dans Endless Sea",
                                selected = false, enabled = false,
                            ) {}
                        }
                        ProviderRow(
                            title = "Simkl",
                            subtitle = "Films, séries et anime — compte dans Comptes & suivi",
                            selected = false,
                            enabled = false,
                        ) {}
                        Spacer(Modifier.height(28.dp))
                    }
                }
            }
            if (forYouOpen) {
                val mixed = state.remoteRows.flatMap { it.items }.distinctBy { it.id }.take(40)
                androidx.compose.material3.ModalBottomSheet(onDismissRequest = { forYouOpen = false }) {
                    Text(dev.endlesssea.app.i18n.t("Pour vous"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp), maxLines = 1, softWrap = false)
                    Text(
                        dev.endlesssea.app.i18n.t("Suggestions de toutes les extensions, pas d'une seule source."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                        columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(120.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth().height(560.dp),
                    ) {
                        gridItems(mixed, key = { it.id }) { item ->
                            dev.endlesssea.app.ui.components.MediaCard(item = item, onClick = {
                                forYouOpen = false
                                onMediaClick(item.id)
                            })
                        }
                    }
                }
            }
    }
}

// ---------------------------------------------------------------- banner

@Composable
private fun FeaturedBanner(
    items: List<SearchItemUi>,
    autoScroll: Boolean,
    onClick: (String) -> Unit,
    onPlay: (String) -> Unit,
    onAdd: (String) -> Unit,
) {
    val pager = rememberPagerState(pageCount = { items.size })

    // Défilement automatique optionnel (spec §10)
    LaunchedEffect(autoScroll, items.size) {
        if (!autoScroll || items.size < 2) return@LaunchedEffect
        while (true) {
            delay(5_000)
            pager.animateScrollToPage((pager.currentPage + 1) % items.size)
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(320.dp)
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(24.dp))
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            val item = items[page]
            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = item.bannerUrl ?: item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clickable { onClick(item.id) },
                )
                // Dégradé lisibilité
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.88f))
                        )
                    )
                )
                // Badge année / type (style Anymex)
                dev.endlesssea.app.ui.details.LanguageMatch.shortBadge(item.subtitle)?.let { badge ->
                    androidx.compose.material3.Surface(
                        modifier = Modifier.align(Alignment.TopEnd).padding(14.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xBD0A0E18),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    ) {
                        Text(
                            badge,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        dev.endlesssea.app.i18n.t(item.title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val blurb = item.subtitle?.takeIf { dev.endlesssea.app.ui.details.LanguageMatch.shortBadge(it) == null }
                    if (!blurb.isNullOrBlank()) {
                        Text(
                            blurb,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onAdd(item.id) },
                            modifier = Modifier.testTag("home_banner_add_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xBA0A0E18),
                                contentColor = Color.White,
                            ),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
                        ) {
                            Icon(Icons.Filled.Add, null)
                            Spacer(Modifier.width(4.dp))
                            Text(dev.endlesssea.app.i18n.t("Ajouter"), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
        // Indicateurs + flèches ← → (défilement manuel, spec §10)
        Row(
            Modifier.align(Alignment.BottomEnd).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(items.size.coerceAtMost(8)) { i ->
                Box(
                    Modifier
                        .width(if (i == pager.currentPage) 18.dp else 8.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            if (i == pager.currentPage) Color.White
                            else Color.White.copy(alpha = 0.4f)
                        )
                )
            }
        }
    }
}

// ---------------------------------------------------------------- rows

@Composable
private fun HomeLinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(dev.endlesssea.app.i18n.t(title), style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
            Text(
                dev.endlesssea.app.i18n.t(subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
        Text(dev.endlesssea.app.i18n.t("Ouvrir"), color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
    }
}

@Composable
fun MediaRow(
    title: String,
    items: List<SearchItemUi>,
    onMediaClick: (String) -> Unit,
    /** Icône de la source (accueil multi-extensions §accueil-multi). */
    iconUrl: String? = null,
    /** « Tout voir » : affiché uniquement si une action est fournie. */
    onSeeAll: (() -> Unit)? = null,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (iconUrl != null) {
                    dev.endlesssea.app.SafeAsyncImage(
                        url = iconUrl,
                        contentDescription = null,
                        modifier = Modifier.width(22.dp).height(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(dev.endlesssea.app.i18n.t(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            if (onSeeAll != null) {
                TextButton(onClick = onSeeAll) { Text(dev.endlesssea.app.i18n.t("Tout voir")) }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(dev.endlesssea.app.ui.components.UiTuning.cardGap.collectAsState().value.dp),
        ) {
            items(items, key = { it.id }) { item ->
                // §styles-interface : l'accueil utilise la MÊME carte que le reste
                // de l'application — le style choisi dans Réglages s'y applique
                // donc aussi (c'était la seule liste à dessiner sa propre carte).
                dev.endlesssea.app.ui.components.MediaCard(
                    item = item,
                    onClick = { onMediaClick(item.id) },
                )
            }
        }
    }
}

@Composable
private fun EmptyHome(onBrowseExtensions: () -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(24.dp),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Extension,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                dev.endlesssea.app.i18n.t("Aucune extension installée"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                dev.endlesssea.app.i18n.t("Endless Sea ne contient aucune source en dur. Ajoutez un dépôt d'extensions pour commencer."),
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
                Text(dev.endlesssea.app.i18n.t("Ouvrir Extensions"), maxLines = 1, softWrap = false)
            }
        }
    }
}


@Composable
private fun ProviderRow(
    title: String,
    subtitle: String,
    iconUrl: String? = null,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    androidx.compose.material3.Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        color = if (!enabled) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
        else if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconUrl != null) {
                dev.endlesssea.app.SafeAsyncImage(
                    url = iconUrl, contentDescription = null,
                    modifier = Modifier.width(36.dp).height(36.dp),
                )
            } else {
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                ) {
                    Icon(
                        Icons.Filled.Extension, contentDescription = null,
                        modifier = Modifier.padding(8.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(dev.endlesssea.app.i18n.t(title), style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(dev.endlesssea.app.i18n.t(subtitle), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            if (selected) {
                Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}


/**
 * §anymex-ui — carrousel « Portrait » : les titres à la une défilent en cartes
 * d'affiches verticales au lieu d'une bannière pleine largeur.
 */
@Composable
fun ForYouScreen(onMediaClick: (String) -> Unit, onBack: () -> Unit, viewModel: HomeViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val items = state.remoteRows.flatMap { it.items }.distinctBy { it.id }
    Column(Modifier.fillMaxSize()) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("for_you_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = dev.endlesssea.app.i18n.t("Retour"))
                }
                Text(
                    dev.endlesssea.app.i18n.t("Pour vous"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        if (state.loading && items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                dev.endlesssea.app.ui.components.CatalogLoadingSkeleton()
            }
        } else if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                GlassCard(cornerRadius = 22.dp, contentPadding = PaddingValues(24.dp)) {
                    Text(
                        dev.endlesssea.app.i18n.t("Aucune suggestion pour le moment."),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(120.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                gridItems(items, key = { it.id }) { item ->
                    dev.endlesssea.app.ui.components.MediaCard(item = item, onClick = { onMediaClick(item.id) })
                }
            }
        }
    }
}

@Composable
private fun PosterPeekCarousel(items: List<SearchItemUi>, onClick: (String) -> Unit) {
    val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { items.size })
    androidx.compose.foundation.pager.HorizontalPager(
        state = pager,
        contentPadding = PaddingValues(horizontal = 48.dp),
        pageSpacing = 12.dp,
    ) { page ->
        val item = items[page]
        Column(Modifier.fillMaxWidth().clickable { onClick(item.id) }) {
            Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(18.dp))) {
                coil.compose.AsyncImage(
                    item.posterUrl,
                    item.title,
                    Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
            }
            Text(
                dev.endlesssea.app.i18n.t(item.title),
                Modifier.padding(top = 8.dp),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PortraitCarousel(items: List<SearchItemUi>, onClick: (String) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(
        horizontalArrangement = Arrangement.spacedBy(dev.endlesssea.app.ui.components.UiTuning.cardGap.collectAsState().value.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        items(items, key = { it.id }) { item ->
            dev.endlesssea.app.ui.components.MediaCard(item = item, onClick = { onClick(item.id) })
        }
    }
}

/**
 * §carte-historique — « Reprendre la lecture » avec les cartes de la page
 * Historique : vignette 16:9, barre de progression, temps restant et date.
 * (Adapté de la conversation « La reprendre lecture doivent suivre l'interface
 * carte historique », mais branché sur la table `watch_history` déjà en place.)
 */
@Composable
private fun ContinueWatchingRow(
    items: List<ContinueItemUi>,
    onContinue: (ContinueItemUi) -> Unit,
    onOpenDetails: (ContinueItemUi) -> Unit,
    onDeleteHistory: (String) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<ContinueItemUi?>(null) }
    Column {
        Text(
            dev.endlesssea.app.i18n.t("Reprendre la lecture"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(8.dp))
        val cardStyle by dev.endlesssea.app.ui.components.UiTuning.historyCardStyle.collectAsState()
        if (cardStyle == "bootiful") {
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(dev.endlesssea.app.ui.components.UiTuning.cardGap.collectAsState().value.dp),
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
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            title = { Text(dev.endlesssea.app.i18n.t("Supprimer de l’historique ?")) },
            text = {
                Text("« ${item.title} » sera retiré de l’historique. Le fichier ou l’épisode ne sera pas supprimé.")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteHistory(item.episodeId)
                    pendingDelete = null
                }) { Text(dev.endlesssea.app.i18n.t("Supprimer")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(dev.endlesssea.app.i18n.t("Annuler")) }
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
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    Box {
        Column(Modifier.width(112.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(shape)
                    .combinedClickable(
                        onClick = onOpenDetails,
                        onLongClick = { menuOpen = true },
                    ),
            ) {
                when {
                    !item.thumbUrl.isNullOrBlank() -> AsyncImage(
                        model = item.thumbUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    item.localVideoUri != null -> dev.endlesssea.app.ui.local.LocalVideoThumbnail(
                        uri = item.localVideoUri,
                        bytes = 0L,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                val percent = (item.progress * 100).toInt().coerceIn(0, 100)
                if (percent in 1..99) {
                    Text(
                        "$percent %",
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { item.progress },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    drawStopIndicator = {},
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                dev.endlesssea.app.i18n.t(item.title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onPlay,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.fillMaxWidth().height(32.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, dev.endlesssea.app.i18n.t("Lire"), Modifier.size(16.dp))
                val episode = episodePill(item.subtitle)
                if (episode.isNotBlank()) {
                    Spacer(Modifier.width(4.dp))
                    Text(episode, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
        ) {
            if (item.mediaId.isNotBlank()) {
                DropdownMenuItem(
                    text = { Text(dev.endlesssea.app.i18n.t("Ouvrir la fiche")) },
                    onClick = {
                        menuOpen = false
                        onOpenDetails()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(dev.endlesssea.app.i18n.t("Supprimer de l’historique")) },
                onClick = {
                    menuOpen = false
                    onRequestDelete()
                },
            )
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
            Box(Modifier.size(width = 72.dp, height = 40.dp).clip(RoundedCornerShape(8.dp))) {
                when {
                    !item.thumbUrl.isNullOrBlank() -> AsyncImage(item.thumbUrl, item.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    item.localVideoUri != null -> dev.endlesssea.app.ui.local.LocalVideoThumbnail(item.localVideoUri, 0L, Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(dev.endlesssea.app.i18n.t(item.title), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                Text(item.remainingLabel, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onPlay) { Icon(Icons.Filled.PlayArrow, dev.endlesssea.app.i18n.t("Lire")) }
            IconButton(onClick = onRequestDelete) { Icon(Icons.Filled.Delete, dev.endlesssea.app.i18n.t("Supprimer")) }
        }
    }
    if (frosted) {
        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
            rowContent()
        }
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
        episode != null -> episode
        else -> ""
    }
}
