@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.endlesssea.app.ui.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.tracking.TrackerRegistry
import dev.endlesssea.app.tracking.TrackerSearchHit
import dev.endlesssea.app.ui.tracking.EpisodeMatchingControls
import dev.endlesssea.app.ui.tracking.TrackerProgressEditor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailsTrackerSheet(
    viewModel: DetailsViewModel,
    onDismiss: () -> Unit,
    onOpenTrackers: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val link by viewModel.trackerLink.collectAsStateWithLifecycle()
    val services by viewModel.connectedServices.collectAsStateWithLifecycle()
    val preferredTracker by viewModel.defaultTrackerService.collectAsStateWithLifecycle()
    val search by viewModel.trackerSearch.collectAsStateWithLifecycle()
    val tick by viewModel.trackerTick.collectAsStateWithLifecycle()

    var changeTracker by remember { mutableStateOf(false) }
    var matchQuery by remember { mutableStateOf("") }
    var metadataConfirm by remember { mutableStateOf<Pair<String, String>?>(null) }
    var seasonTarget by remember { mutableStateOf<TrackerSearchHit?>(null) }
    var seasonNumber by remember { mutableStateOf("1") }
    var seasonLang by remember { mutableStateOf("") }
    var selectedMatch by remember { mutableStateOf<TrackerSearchHit?>(null) }
    var visibleTrackerHits by remember(
        search.service,
        search.hits.size,
        search.hits.firstOrNull()?.remoteId,
    ) { mutableStateOf(minOf(8, search.hits.size)) }

    val seasonMeta = state.details?.seasons.orEmpty().associateBy { it.number }
    val matchCatalog = buildEpisodeCatalog(state.episodes, seasonMeta.mapValues { it.value.name })
    val matchSeasons = matchCatalog.slots.map { it.rawSeason }.distinct().ifEmpty { listOf(null) }
    val matchLabels: Map<Int?, String> = matchSeasons.associateWith { number ->
        if (number == null) "Sans saison" else trackingSeasonName(number, seasonMeta[number]?.name, seasonMeta[number]?.arcName)
    }
    var autoMatch by remember { mutableStateOf(false) }
    var matchSeason by remember(matchSeasons) { mutableStateOf(matchSeasons.firstOrNull()) }

    LaunchedEffect(tick) { changeTracker = false }

    metadataConfirm?.let { (service, id) ->
        AlertDialog(
            onDismissRequest = { metadataConfirm = null },
            title = { Text(t("Importer les métadonnées ?")) },
            text = { Text("Importer titre, affiche, synopsis et genres depuis $service. Vos corrections personnelles restent prioritaires.") },
            confirmButton = {
                TextButton(onClick = { viewModel.importTrackerMetadata(service, id); metadataConfirm = null }) { Text(t("Importer")) }
            },
            dismissButton = { TextButton(onClick = { metadataConfirm = null }) { Text(t("Annuler")) } },
        )
    }

    seasonTarget?.let { hit ->
        AlertDialog(
            onDismissRequest = { seasonTarget = null },
            title = { Text(t("Suivre une saison")) },
            text = {
                Column {
                    Text(hit.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    OutlinedTextField(
                        value = seasonNumber,
                        onValueChange = { seasonNumber = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text(t("Numéro de saison")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val number = seasonNumber.toIntOrNull()
                    val service = search.service
                    if (number != null && number > 0 && service != null) viewModel.followSeason(number, service, hit, seasonLang)
                    seasonTarget = null
                }) { Text(t("Suivre")) }
            },
            dismissButton = { TextButton(onClick = { seasonTarget = null }) { Text(t("Annuler")) } },
        )
    }

    selectedMatch?.let { hit ->
        AlertDialog(
            onDismissRequest = { selectedMatch = null },
            title = { Text(t("Confirmer le rattachement")) },
            text = {
                Column(Modifier.heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.65f).verticalScroll(rememberScrollState())) {
                    Text("Lier cette fiche à ${hit.title}" + (hit.year?.let { " ($it)" } ?: "") + " ?")
                    if (search.service == "ANILIST") {
                        TextButton(onClick = { metadataConfirm = "ANILIST" to hit.remoteId; selectedMatch = null }) {
                            Text(t("Métadonnées seulement, sans suivi"))
                        }
                    }
                    EpisodeMatchingControls(autoMatch, matchSeason, matchSeasons, matchLabels) { enabled, season ->
                        autoMatch = enabled; matchSeason = season
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    search.service?.let { viewModel.linkTracker(it, hit, autoMatch, matchSeason) }
                    selectedMatch = null
                }) { Text(t("Confirmer")) }
            },
            dismissButton = { TextButton(onClick = { selectedMatch = null }) { Text(t("Annuler")) } },
        )
    }

    // Meme remise au style que « Parametres de la fiche » : la feuille
    // empruntait GlassCard et les couleurs par defaut, pas la langue visuelle
    // de la fiche.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DetailsGlassPalette.FloatingBarBg,
        contentColor = DetailsGlassPalette.SoftText,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.88f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                t("Suivi & Trackers"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = androidx.compose.ui.graphics.Color.White,
            )

            if (state.inLibrary) {
                // Les statuts etaient coupes au bord de l'ecran.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("WISHLIST", "WATCHING", "COMPLETED", "DROPPED").forEach { st ->
                        FilterChip(
                            selected = state.libraryStatus == st,
                            onClick = { viewModel.setLibraryStatus(st) },
                            label = { Text(watchStatusLabel(st)) },
                        )
                    }
                }
            }

            FrostedDetailCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (changeTracker) {
                        TextButton(onClick = { changeTracker = false }) { Text(t("Annuler le changement")) }
                    }

                    val currentLink = link
                    when {
                        currentLink != null && !changeTracker -> {
                            val l = currentLink
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(l.title.ifBlank { l.remoteId }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${TrackerRegistry.LABELS[l.service] ?: l.service} · ${trackerProgressLabel(l.progress, l.totalEpisodes)}" + if (l.pendingSync) " · …" else "",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(onClick = { viewModel.markNextWatched() }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Filled.Add, "+1")
                                }
                                var statusMenu by remember { mutableStateOf(false) }
                                val statuses = listOf("PLANNING" to "À voir", "WATCHING" to "En cours", "PAUSED" to "En pause", "COMPLETED" to "Terminé", "DROPPED" to "Abandonné")
                                    .let { if (l.service == "ANILIST") it + ("REPEATING" to "Revoir") else it }
                                Row {
                                    TextButton(onClick = { statusMenu = true }) {
                                        Text(t(statuses.firstOrNull { it.first == l.status }?.second ?: "Statut"))
                                    }
                                    DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                                        statuses.forEach { (key, label) ->
                                            DropdownMenuItem(text = { Text(t(label)) }, onClick = { viewModel.setTrackerStatus(key); statusMenu = false })
                                        }
                                    }
                                }
                            }
                            EpisodeMatchingControls(l.autoMatchEpisodes, l.autoMatchSeason, matchSeasons, matchLabels) { enabled, season ->
                                viewModel.setEpisodeMatching(enabled, season)
                            }
                            TrackerProgressEditor(l.progress, l.totalEpisodes) { viewModel.setTrackerProgress(it) }
                            val currentScore = remember(tick, state.message) { viewModel.currentScore() }
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    t("Note") + if (currentScore > 0) " ($currentScore/10)" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DetailsGlassPalette.MutedText,
                                    modifier = Modifier.padding(end = 4.dp),
                                )
                                (1..10).forEach { score ->
                                    FilterChip(
                                        selected = currentScore == score,
                                        onClick = { viewModel.setLocalScore(score) },
                                        label = { Text(score.toString()) },
                                    )
                                }
                            }
                            SeasonEntryListBlock(viewModel, matchCatalog, services, tick, seasonMeta) { season, lang ->
                                seasonNumber = season.toString()
                                seasonLang = lang
                                val named = trackingSeasonName(season, seasonMeta[season]?.name, seasonMeta[season]?.arcName)
                                val query = if (named.startsWith("Saison ") || named == "Spéciaux") listOfNotNull(state.details?.title, named, lang) else listOf(named, lang)
                                viewModel.searchTracker(l.service, query.filter { it.isNotBlank() }.joinToString(" "))
                                changeTracker = true
                            }
                            if (l.service == "ANILIST") {
                                TextButton(onClick = { metadataConfirm = l.service to l.remoteId }) { Text(t("Importer les métadonnées AniList")) }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                TextButton(onClick = { changeTracker = true; viewModel.searchTracker(l.service, l.title) }) {
                                    Text(t("Changer"))
                                }
                                TextButton(onClick = { viewModel.unlinkTracker() }) {
                                    Text(t("Ne plus suivre"), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }

                        else -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { viewModel.trackLocally() }, modifier = Modifier.weight(1f)) {
                                    Text(t("Suivi LocalList (sans compte)"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(onClick = { onDismiss(); onOpenTrackers() }) {
                                    Text(t("Comptes"), maxLines = 1)
                                }
                            }
                            val remoteServices = services.filter { it != "LOCAL" }
                            if (remoteServices.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    remoteServices.sortedBy { if (it == preferredTracker) 0 else 1 }.forEach { id ->
                                        FilterChip(
                                            selected = search.service == id,
                                            onClick = { viewModel.searchTracker(id) },
                                            label = { Text(TrackerRegistry.LABELS[id] ?: id, maxLines = 1) },
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = matchQuery,
                                    onValueChange = { matchQuery = it },
                                    label = { Text(t("Titre à rechercher (vide : titre de la fiche)")) },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                )
                                search.service?.let { service ->
                                    TextButton(onClick = { viewModel.searchTracker(service, matchQuery) }) { Text(t("Rechercher")) }
                                }
                                if (search.loading) {
                                    Text(t("Recherche…"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                search.hits.take(visibleTrackerHits).forEach { hit ->
                                    Row(
                                        Modifier.fillMaxWidth().clickable { selectedMatch = hit }.padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        hit.posterUrl?.let { url ->
                                            SafeAsyncImage(url = url, contentDescription = null, modifier = Modifier.padding(end = 10.dp).size(40.dp, 58.dp), targetWidthDp = 40f, targetHeightDp = 58f)
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(t(hit.title), style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                            Text(
                                                listOfNotNull(hit.year?.toString(), hit.totalEpisodes?.takeIf { it > 0 }?.let { "Ép. $it" }).joinToString(" · "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = DetailsGlassPalette.MutedText,
                                            )
                                        }
                                        IconButton(onClick = { seasonNumber = (matchSeason ?: 1).toString(); seasonLang = ""; seasonTarget = hit }) {
                                            Icon(Icons.Filled.BookmarkAdd, t("Suivre cette saison"))
                                        }
                                    }
                                }
                                if (visibleTrackerHits < search.hits.size) {
                                    TextButton(
                                        onClick = {
                                            visibleTrackerHits =
                                                (visibleTrackerHits + 8)
                                                    .coerceAtMost(search.hits.size)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                            .testTag("details_tracker_hits_show_more"),
                                    ) {
                                        Text(
                                            t("Afficher la suite") +
                                                " (${search.hits.size - visibleTrackerHits})",
                                        )
                                    }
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
private fun SeasonEntryListBlock(
    viewModel: DetailsViewModel,
    catalog: EpisodeCatalogView,
    services: List<String>,
    tick: Int,
    seasonMeta: Map<Int, dev.endlesssea.extensions.api.model.Season>,
    onFollow: (Int, String) -> Unit,
) {
    if (services.isEmpty()) return
    val rows = catalog.slots.mapNotNull { slot ->
        val season = slot.displaySeason ?: slot.rawSeason ?: return@mapNotNull null
        season to (slot.language?.id ?: "")
    }.distinct()
    val tracks = remember(tick) { viewModel.seasonTracks() }
    if (rows.isEmpty() && tracks.isEmpty()) return
    Text(t("Chaque saison"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
    val shown = (rows + tracks.map { it.season to it.lang }).distinct()
    shown.forEach { (season, lang) ->
        val track = tracks.firstOrNull { it.season == season && it.lang == lang }
        val meta = seasonMeta[season]
        val label = buildString {
            append(trackingSeasonName(season, meta?.name, meta?.arcName))
            if (lang.isNotBlank()) append(" ${lang.uppercase()}")
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (track != null) {
                    Text(
                        "ép. ${track.progress}" + if (track.total > 0) "/${track.total}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (track == null) {
                TextButton(onClick = { onFollow(season, lang) }) { Text(t("Suivre")) }
            } else {
                IconButton(onClick = { viewModel.unfollowSeason(season, lang) }) {
                    Icon(Icons.Filled.Delete, "Retirer $label")
                }
            }
        }
    }
}
