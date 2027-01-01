package dev.endlesssea.app.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.search.AdvancedDiscoveryFilter
import dev.endlesssea.app.search.AdvancedDiscoveryHit
import dev.endlesssea.app.search.AdvancedSearchHelper
import dev.endlesssea.app.ui.components.EsLoadingIndicator
import dev.endlesssea.app.ui.components.EsTonalCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchDiscoveryDialog(
    filter: AdvancedDiscoveryFilter,
    onUpdateFilter: ((AdvancedDiscoveryFilter) -> AdvancedDiscoveryFilter) -> Unit,
    onDiscover: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var yearInput by remember(filter.year) { mutableStateOf(filter.year?.toString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(
                onClick = {
                    val y = yearInput.trim().toIntOrNull()?.takeIf { it in 1960..2035 }
                    onUpdateFilter { it.copy(year = y) }
                    onDiscover()
                    onDismiss()
                },
                modifier = Modifier.testTag("search_discovery_apply"),
            ) {
                Text(t("Lancer la découverte"))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    yearInput = ""
                    onReset()
                }) { Text(t("Réinitialiser")) }
                TextButton(onClick = onDismiss) { Text(t("Fermer")) }
            }
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(t("Découverte avancée"))
            }
        },
        text = {
            Column(
                Modifier.heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(440.dp)).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = yearInput,
                    onValueChange = { raw ->
                        yearInput = raw.filter { ch -> ch.isDigit() }.take(4)
                    },
                    label = { Text(t("Année (ex. 2024)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("search_discovery_year_input"),
                )

                Text(t("Format"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = filter.format.isBlank(), onClick = { onUpdateFilter { it.copy(format = "") } }, label = { Text(t("Tous")) })
                    AdvancedSearchHelper.FORMATS.forEach { fmt ->
                        FilterChip(selected = filter.format == fmt, onClick = { onUpdateFilter { it.copy(format = if (it.format == fmt) "" else fmt) } }, label = { Text(fmt) })
                    }
                }

                Text(t("Statut"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("" to "Tous", "RELEASING" to "En cours", "FINISHED" to "Terminé", "NOT_YET_RELEASED" to "À venir").forEach { (key, lbl) ->
                        FilterChip(selected = filter.status == key, onClick = { onUpdateFilter { it.copy(status = key) } }, label = { Text(t(lbl)) })
                    }
                }

                Text(t("Saison"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("" to "Toutes", "WINTER" to "Hiver", "SPRING" to "Printemps", "SUMMER" to "Été", "FALL" to "Automne").forEach { (key, lbl) ->
                        FilterChip(selected = filter.season == key, onClick = { onUpdateFilter { it.copy(season = key) } }, label = { Text(t(lbl)) })
                    }
                }

                Text(t("Tri"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AdvancedSearchHelper.SORTS.forEach { (key, lbl) ->
                        FilterChip(selected = filter.sort == key, onClick = { onUpdateFilter { it.copy(sort = key) } }, label = { Text(t(lbl)) })
                    }
                }

                Text(
                    "${t("Score minimum")} : ${filter.minScorePercent}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Slider(
                    value = filter.minScorePercent.toFloat(),
                    onValueChange = { v -> onUpdateFilter { it.copy(minScorePercent = ((v / 5f).toInt() * 5).coerceIn(0, 95)) } },
                    valueRange = 0f..95f,
                    steps = 18,
                )

                Text(t("Inclure genres (appui = inclure)"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AdvancedSearchHelper.COMMON_GENRES.forEach { g ->
                        val inc = g in filter.includeGenres
                        FilterChip(
                            selected = inc,
                            onClick = {
                                onUpdateFilter { cur ->
                                    val next = cur.includeGenres.toMutableSet().apply { if (!add(g)) remove(g) }
                                    cur.copy(includeGenres = next, excludeGenres = cur.excludeGenres - g)
                                }
                            },
                            label = { Text(g, maxLines = 1, softWrap = false) },
                        )
                    }
                }

                Text(t("Exclure genres"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AdvancedSearchHelper.COMMON_GENRES.forEach { g ->
                        val exc = g in filter.excludeGenres
                        FilterChip(
                            selected = exc,
                            onClick = {
                                onUpdateFilter { cur ->
                                    val next = cur.excludeGenres.toMutableSet().apply { if (!add(g)) remove(g) }
                                    cur.copy(excludeGenres = next, includeGenres = cur.includeGenres - g)
                                }
                            },
                            label = { Text(g, maxLines = 1, softWrap = false) },
                        )
                    }
                }
            }
        },
    )
}

@Composable
internal fun SearchDiscoveryResultsStrip(
    loading: Boolean,
    hits: List<AdvancedDiscoveryHit>,
    message: String? = null,
    onSelectTitle: (String) -> Unit,
    onClear: () -> Unit,
) {
    if (!loading && hits.isEmpty() && message == null) return
    EsTonalCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("search_discovery_results"),
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        "${t("Découverte")} (${hits.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(onClick = onClear, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = t("Fermer"), modifier = Modifier.size(18.dp))
                }
            }
            if (loading) {
                EsLoadingIndicator(Modifier.padding(vertical = 8.dp))
            } else if (hits.isEmpty() && message != null) {
                Text(
                    t(message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(hits, key = { it.anilistId }) { hit ->
                        EsTonalCard(
                            modifier = Modifier
                                .width(132.dp)
                                .clickable { onSelectTitle(hit.title) }
                                .testTag("discovery_hit_${hit.anilistId}"),
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(8.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (!hit.posterUrl.isNullOrBlank()) {
                                    SafeAsyncImage(
                                        url = hit.posterUrl,
                                        contentDescription = hit.title,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(148.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                }
                                Text(
                                    hit.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    hit.score?.let { sc ->
                                        Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                                        Text("$sc%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    }
                                    hit.year?.let { y ->
                                        Text("$y", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    hit.episodes?.let { ep ->
                                        Text("${ep}ep", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
