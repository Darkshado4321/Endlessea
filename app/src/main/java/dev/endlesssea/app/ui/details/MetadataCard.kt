package dev.endlesssea.app.ui.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.tracking.TrackerSearchHit
import dev.endlesssea.app.ui.components.GlassCard

/** Metadata choice is deliberately separate from the progress tracker, including on movies. */
@Composable
internal fun MetadataCard(viewModel: DetailsViewModel, onOpenAccounts: () -> Unit) {
    val services by viewModel.metadataServices.collectAsState()
    val search by viewModel.metadataSearch.collectAsState()
    var expanded by rememberSaveable { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selection by remember { mutableStateOf<Pair<String, TrackerSearchHit>?>(null) }
    GlassCard(Modifier.fillMaxWidth().padding(horizontal=16.dp), contentPadding=PaddingValues(14.dp)) {
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(dev.endlesssea.app.i18n.t("Métadonnées"), style=MaterialTheme.typography.titleSmall)
                TextButton(onClick={ expanded = !expanded }) { Text(if (expanded) "Réduire" else "Ouvrir") }
            }
            if (expanded) {
                Text(dev.endlesssea.app.i18n.t("Titre, affiche, bannière et synopsis (AniList public ou compte connecté), sans changer le suivi."), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { open = true }) {
                        Text(dev.endlesssea.app.i18n.t("Rechercher et importer"))
                    }
                    if ("TMDB" !in services) {
                        TextButton(onClick = onOpenAccounts) {
                            Text(dev.endlesssea.app.i18n.t("Connecter TMDB / trackers"))
                        }
                    }
                }
            }
        }
    }
    if (open) AlertDialog(onDismissRequest = { open = false }, title = { Text(dev.endlesssea.app.i18n.t("Source des métadonnées")) },
        text = { Column {
            OutlinedTextField(query, { query = it }, label = { Text(dev.endlesssea.app.i18n.t("Titre (vide : titre de la fiche)")) }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                services.forEach { service ->
                    FilterChip(
                        selected = search.service == service,
                        onClick = { viewModel.searchMetadata(service, query) },
                        label = { Text(if (service == "TMDB") "TMDB" else "AniList") },
                    )
                }
            }
            if (search.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (search.error != null) Text(search.error.orEmpty(), color = MaterialTheme.colorScheme.error)
            else if (search.service != null && search.hits.isEmpty()) Text(dev.endlesssea.app.i18n.t("Aucun résultat. Modifiez le titre, puis touchez la source pour relancer."))
            LazyColumn(Modifier.heightIn(max = 280.dp)) {
                items(search.hits, key = { it.remoteId }) { hit ->
                    Row(Modifier.fillMaxWidth().clickable { search.service?.let { selection = it to hit } }.padding(vertical = 8.dp)) {
                        hit.posterUrl?.let { url ->
                            dev.endlesssea.app.SafeAsyncImage(
                                url = url,
                                contentDescription = hit.title,
                                modifier = Modifier.padding(end = 10.dp).size(width = 40.dp, height = 56.dp),
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(dev.endlesssea.app.i18n.t(hit.title), style = MaterialTheme.typography.bodyLarge)
                            Text(listOfNotNull(hit.year?.toString(), hit.totalEpisodes?.let { "$it ép." }, when { hit.remoteId.startsWith("movie:") -> "Film"; hit.remoteId.startsWith("tv:") -> "Série"; else -> "Anime" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        } }, confirmButton = { TextButton(onClick = { open = false }) { Text(dev.endlesssea.app.i18n.t("Fermer")) } })
    selection?.let { (service, hit) ->
        AlertDialog(onDismissRequest = { selection = null }, title = { Text("Importer depuis $service ?") },
            text = { Text("${hit.title}\nVos corrections personnelles restent prioritaires. Le tracker, la progression et les fichiers ne changent pas.") },
            confirmButton = { TextButton(onClick = { viewModel.importTrackerMetadata(service, hit.remoteId); selection = null; open = false }) { Text(dev.endlesssea.app.i18n.t("Importer")) } },
            dismissButton = { TextButton(onClick = { selection = null }) { Text(dev.endlesssea.app.i18n.t("Annuler")) } })
    }
}
