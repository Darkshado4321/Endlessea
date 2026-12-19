package dev.endlesssea.app.ui.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard

/** Grille « Tout voir » paginée : catalogue complet d'une extension. */
@Composable
fun SeeAllScreen(
    onMediaClick: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: SeeAllViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()

    // Pagination automatique quand on approche du bas
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= info.totalItemsCount - 6 && last >= 0
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && state.hasNextPage && !state.loadingMore) viewModel.loadNext()
    }

    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    // Le filtre ne porte que sur les pages deja chargees : il ne relance pas
    // de recherche serveur, et le dire evite de le prendre pour une recherche
    // globale muette.
    val shownItems = remember(state.items, query) {
        val q = query.trim()
        if (q.isEmpty()) state.items else state.items.filter { it.title.contains(q, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize()) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("see_all_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Retour"))
                }
                Text(
                    state.extensionName.ifBlank { t("Catalogue") },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // §outils-catalogue : filtrer et tirer au hasard appartiennent
                // a cet ecran, pas aux rangees de l'accueil. Ici l'utilisateur
                // est deja venu chercher un titre dans une liste longue.
                if (state.items.isNotEmpty()) {
                    Text(
                        "${state.items.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                    IconButton(onClick = { state.items.randomOrNull()?.let { onMediaClick(it.id) } }) {
                        Icon(Icons.Filled.Shuffle, contentDescription = t("Au hasard"))
                    }
                    IconButton(
                        onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) query = ""
                        },
                    ) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = t("Filtrer"),
                            tint = if (searchOpen) MaterialTheme.colorScheme.primary
                            else LocalContentColor.current,
                        )
                    }
                }
            }
        }
        if (searchOpen) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                singleLine = true,
                placeholder = { Text(t("Filtrer ce catalogue")) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            )
        }
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                dev.endlesssea.app.ui.components.CatalogLoadingSkeleton()
            }
            state.error != null && state.items.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlassCard(cornerRadius = 24.dp, contentPadding = PaddingValues(24.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(t("Erreur de chargement"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            state.error ?: "",
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { viewModel.loadNext() },
                            modifier = Modifier.testTag("see_all_retry_button"),
                        ) { Text(t("Réessayer")) }
                    }
                }
            }
            else -> LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(dev.endlesssea.app.ui.components.CardMetrics.columnWidth()),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(shownItems, key = { it.id }) { item ->
                    dev.endlesssea.app.ui.components.CatalogPoster(item = item, onClick = { onMediaClick(item.id) })
                }
                if (state.loadingMore) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            dev.endlesssea.app.ui.components.EsLoadingIndicator(Modifier.height(28.dp), strokeWidth = 2.dp)
                        }
                    }
                }
                if (!state.hasNextPage && state.items.isNotEmpty()) {
                    item {
                        Text(
                            t("— Fin du catalogue —"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
