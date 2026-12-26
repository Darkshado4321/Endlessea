package dev.endlesssea.app.ui.tracking

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.tracking.RemoteLibraryEntry
import dev.endlesssea.app.tracking.TrackerRegistry
import dev.endlesssea.app.tracking.remoteStatusLabel
import dev.endlesssea.app.ui.components.CatalogPoster
import dev.endlesssea.app.ui.components.LocalSectionMenu
import dev.endlesssea.app.ui.search.SearchItemUi

@Composable
internal fun AniListLibraryPanel(
    query: String,
    onMediaClick: (String) -> Unit,
    onFindSource: (String) -> Unit,
    model: AniListLibraryViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, model) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) model.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val menus = LocalSectionMenu.current
    var status by remember { mutableStateOf("ALL") }
    var statuses by remember { mutableStateOf(false) }
    var selected by remember(state.account, state.service) { mutableStateOf<RemoteLibraryEntry?>(null) }
    var matching by remember(state.account, state.service) { mutableStateOf(false) }
    var targetQuery by remember(state.account, state.service) { mutableStateOf("") }
    var target by remember(state.account, state.service) { mutableStateOf<SearchItemUi?>(null) }
    val selectedLinks = state.linked[selected?.id].orEmpty()
    var visibleSelectedLinks by remember(selected?.id, selectedLinks.size) {
        mutableStateOf(minOf(4, selectedLinks.size))
    }

    if (state.account == null) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t("Retrouvez vos listes AniList, MAL et Simkl"), style = MaterialTheme.typography.titleLarge)
            Text(
                t("Connectez un service de suivi pour importer votre progression et l'associer à vos sources locales ou en ligne."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            Button(onClick = menus.trackers, modifier = Modifier.testTag("tracker_panel_connect_button")) {
                Text(t("Connecter un compte"))
            }
        }
        return
    }

    val serviceLabel = TrackerRegistry.LABELS[state.service] ?: state.service
    Column(Modifier.fillMaxSize()) {
        if (state.availableServices.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.availableServices.forEach { tracker ->
                    FilterChip(
                        selected = tracker.service == state.service,
                        onClick = { model.selectService(tracker.service) },
                        label = { Text(tracker.label) },
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("$serviceLabel · ${state.account}", style = MaterialTheme.typography.labelLarge)
                Text(
                    if (state.updatedAt > 0) "Importé le ${java.text.DateFormat.getDateTimeInstance(3, 3).format(java.util.Date(state.updatedAt))}"
                    else "Pas encore importé",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                TextButton(onClick = { statuses = true }) {
                    Text(if (status == "ALL") t("Tous les statuts") else remoteStatusLabel(status))
                }
                DropdownMenu(statuses, { statuses = false }) {
                    listOf("ALL", "WATCHING", "PLANNING", "COMPLETED", "PAUSED", "DROPPED", "REPEATING").forEach { s ->
                        DropdownMenuItem(
                            text = { Text(if (s == "ALL") t("Tous") else remoteStatusLabel(s)) },
                            onClick = { status = s; statuses = false },
                        )
                    }
                }
            }
            IconButton(onClick = model::refresh, enabled = !state.busy) {
                Icon(Icons.Default.Refresh, contentDescription = t("Actualiser la liste"))
            }
        }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
        val entries = state.entries.filter { (status == "ALL" || status == it.status) && it.title.contains(query, true) }
        if (entries.isEmpty() && !state.busy) {
            Text(
                t("Aucun titre pour cette sélection. Vérifiez le compte et actualisez si nécessaire."),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        }
        val cardResolution = dev.endlesssea.app.ui.components.rememberEsCardResolution()
        LazyVerticalGrid(
            GridCells.Adaptive(dev.endlesssea.app.ui.components.CardMetrics.columnWidth()),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(entries, key = { "${state.service}:${it.id}" }) { entry ->
                val isLinked = !state.linked[entry.id].isNullOrEmpty()
                CatalogPoster(
                    SearchItemUi(entry.id, entry.title, entry.poster),
                    onClick = { selected = entry; matching = false; target = null },
                    caption = listOfNotNull(
                        entry.format,
                        entry.year?.toString(),
                        "${entry.progress}/${entry.total ?: "?"} ép.",
                        remoteStatusLabel(entry.status),
                    ).joinToString(" · "),
                    originLabel = if (isLinked) t("Lié") else null,
                    resolution = cardResolution,
                )
            }
        }
    }

    selected?.let { entry ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(entry.title) },
            text = {
                Column {
                    Text(
                        listOfNotNull(
                            entry.format,
                            entry.year?.toString(),
                            "${remoteStatusLabel(entry.status)} · ${entry.progress}/${entry.total ?: "?"} épisodes",
                        ).joinToString(" · "),
                    )
                    Text(
                        t("Le tracker fournit la progression et les métadonnées ; choisissez une source pour lire."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                    if (matching) {
                        OutlinedTextField(
                            value = targetQuery,
                            onValueChange = { targetQuery = it },
                            label = { Text(t("Filtrer · ma liste")) },
                            singleLine = true,
                        )
                        LazyColumn(Modifier.heightIn(max = 260.dp)) {
                            items(state.targets.filter { it.title.contains(targetQuery, true) }, key = { it.id }) { item ->
                                TextButton(onClick = { target = item }) {
                                    Text((if (target?.id == item.id) "✓ " else "") + item.title)
                                }
                            }
                        }
                        Text(
                            t("Associe la fiche sélectionnée à ce tracker sans modifier votre liste distante."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        selectedLinks.take(visibleSelectedLinks).forEach { id ->
                            TextButton(onClick = { selected = null; onMediaClick(id) }) {
                                Text(t("Ouvrir la fiche associée"))
                            }
                        }
                        if (visibleSelectedLinks < selectedLinks.size) {
                            TextButton(
                                onClick = {
                                    visibleSelectedLinks = (visibleSelectedLinks + 4)
                                        .coerceAtMost(selectedLinks.size)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(t("Afficher la suite") +
                                    " (${selectedLinks.size - visibleSelectedLinks})")
                            }
                        }
                        TextButton(onClick = { matching = true; targetQuery = entry.title }) {
                            Text(t("Associer manuellement à ma liste"))
                        }
                        TextButton(onClick = { selected = null; onFindSource(entry.title) }) {
                            Text(t("Rechercher dans les extensions"))
                        }
                    }
                }
            },
            confirmButton = {
                if (matching) {
                    TextButton(
                        enabled = target != null,
                        onClick = {
                            target?.let { model.match(it.id, entry) { selected = null; onMediaClick(it.id) } }
                        },
                    ) { Text(t("Confirmer l'association")) }
                }
            },
            dismissButton = {
                TextButton(onClick = { selected = null }) { Text(t("Fermer")) }
            },
        )
    }
}
