package dev.endlesssea.app.ui.extensions

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.downloads.PriorityCriterion
import dev.endlesssea.app.downloads.SourcePriorityEngine
import dev.endlesssea.app.i18n.t

/**
 * Éditeur complet des priorités vidéo : critères de Lecture vs Téléchargement,
 * ordre des sources, ordre multilingue personnalisable et réinitialisation de santé des serveurs.
 */
@Composable
internal fun SourcePriorityDialog(
    sources: List<Pair<String, String>>,
    order: List<String>,
    languages: List<String>,
    playbackCriteriaIds: List<String> = PriorityCriterion.DEFAULT_PLAYBACK.map { it.id },
    downloadCriteriaIds: List<String> = PriorityCriterion.DEFAULT_DOWNLOAD.map { it.id },
    preferDirectDownloads: Boolean = false,
    onSave: (List<String>, List<String>) -> Unit,
    onSaveCriteria: (List<String>, List<String>, Boolean) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit,
) {
    // Ouvert depuis « Priorité des sources » : on montre d'abord les sources.
    var activeSection by remember { mutableStateOf("sources") }
    var sourcesOrder by remember(sources, order) {
        mutableStateOf(sources.sortedBy { (id, name) ->
            val index = order.indexOfFirst { it.equals(id, true) || it.equals(name, true) }
            if (index < 0) order.size else index
        })
    }
    var languageOrder by remember(languages) { mutableStateOf(languages) }
    var customLangInput by remember { mutableStateOf("") }
    var visibleSources by remember(sources.size) { mutableStateOf(minOf(10, sources.size)) }
    var visibleLanguages by remember(languages.size) { mutableStateOf(minOf(10, languages.size)) }
    var playbackCriteria by remember(playbackCriteriaIds) {
        mutableStateOf(PriorityCriterion.decode(playbackCriteriaIds, PriorityCriterion.DEFAULT_PLAYBACK))
    }
    var downloadCriteria by remember(downloadCriteriaIds) {
        mutableStateOf(PriorityCriterion.decode(downloadCriteriaIds, PriorityCriterion.DEFAULT_DOWNLOAD))
    }
    var preferDirect by remember(preferDirectDownloads) { mutableStateOf(preferDirectDownloads) }
    var degradedCount by remember { mutableStateOf(SourcePriorityEngine.degradedServersSnapshot().size) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Priorité des sources")) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        "sources" to "Sources",
                        "criteria" to "Critères vidéo",
                        "langs" to "Langues",
                    ).forEach { (id, label) ->
                        FilterChip(
                            selected = activeSection == id,
                            onClick = { activeSection = id },
                            label = { Text(t(label), maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("priority_tab_$id"),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Column(Modifier.heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(380.dp)).verticalScroll(rememberScrollState())) {
                    when (activeSection) {
                        "criteria" -> {
                            Text(
                                t("Lecture : ordre de préférence automatique"),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                t("Le 1er critère prévaut sur les suivants lors du choix du serveur."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            playbackCriteria.forEachIndexed { index, criterion ->
                                ReorderablePriorityRow(
                                    index = index,
                                    total = playbackCriteria.size,
                                    label = t(criterion.label),
                                    onMove = { delta -> playbackCriteria = playbackCriteria.moved(index, delta) },
                                )
                            }
                            HorizontalDivider(Modifier.padding(vertical = 8.dp))
                            Text(
                                t("Téléchargement : ordre de préférence"),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            downloadCriteria.forEachIndexed { index, criterion ->
                                ReorderablePriorityRow(
                                    index = index,
                                    total = downloadCriteria.size,
                                    label = t(criterion.label),
                                    onMove = { delta -> downloadCriteria = downloadCriteria.moved(index, delta) },
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(t("Prioriser MP4/MKV directs"), style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        t("Place les fichiers directs avant les flux HLS/DASH"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(checked = preferDirect, onCheckedChange = { preferDirect = it })
                            }
                            if (degradedCount > 0) {
                                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                OutlinedButton(
                                    onClick = {
                                        SourcePriorityEngine.clearServerHealth()
                                        degradedCount = 0
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(t("Réinitialiser $degradedCount serveur(s) en erreur"))
                                }
                            }
                        }

                        "sources" -> {
                            Text(
                                t("Les sources du haut sont essayées en premier. Utilisez les flèches pour réordonner, puis Enregistrer."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (sourcesOrder.isEmpty()) {
                                Text(
                                    t("Aucune source installée pour le moment."),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            } else {
                                sourcesOrder.take(visibleSources)
                                    .forEachIndexed { index, (_, name) ->
                                        ReorderablePriorityRow(
                                            index = index,
                                            total = sourcesOrder.size,
                                            label = name,
                                            onMove = {
                                                delta -> sourcesOrder = sourcesOrder.moved(index, delta)
                                            },
                                        )
                                    }
                                if (visibleSources < sourcesOrder.size) {
                                    TextButton(
                                        onClick = {
                                            visibleSources = (visibleSources + 10)
                                                .coerceAtMost(sourcesOrder.size)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                            .testTag("priority_sources_show_more"),
                                    ) {
                                        Text(t("Afficher la suite") +
                                            " (${sourcesOrder.size - visibleSources})")
                                    }
                                }
                            }
                        }

                        else -> {
                            Text(
                                t("Langues audio / sous-titres priorisées dans cet ordre (toute langue acceptée)."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                Modifier.fillMaxWidth().padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = customLangInput,
                                    onValueChange = { customLangInput = it },
                                    label = { Text(t("Ajouter langue (EN, JA, ES…)")) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("custom_lang_priority_input"),
                                )
                                IconButton(
                                    onClick = {
                                        val token = customLangInput.trim().uppercase()
                                        if (token.isNotBlank() && languageOrder.none { it.equals(token, true) }) {
                                            languageOrder = listOf(token) + languageOrder
                                            customLangInput = ""
                                        }
                                    },
                                    modifier = Modifier.testTag("add_custom_lang_priority_button"),
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = t("Ajouter"))
                                }
                            }
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf("VF", "VOSTFR", "VOSTEN", "EN", "JA", "ES", "DE", "IT", "PT", "AR", "KO", "MULTI", "VO")
                                    .filter { preset -> languageOrder.none { it.equals(preset, true) } }
                                    .forEach { preset ->
                                        FilterChip(
                                            selected = false,
                                            onClick = { languageOrder = languageOrder + preset },
                                            label = { Text("+ $preset", maxLines = 1, softWrap = false) },
                                        )
                                    }
                            }
                            languageOrder.take(visibleLanguages).forEachIndexed { index, name ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${index + 1}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
                                    Text(name, modifier = Modifier.weight(1f), maxLines = 1)
                                    IconButton(onClick = { languageOrder = languageOrder.moved(index, -1) }, enabled = index > 0) {
                                        Icon(Icons.Filled.KeyboardArrowUp, t("Monter") + " " + name)
                                    }
                                    IconButton(onClick = { languageOrder = languageOrder.moved(index, 1) }, enabled = index < languageOrder.lastIndex) {
                                        Icon(Icons.Filled.KeyboardArrowDown, t("Descendre") + " " + name)
                                    }
                                    if (languageOrder.size > 1 && name !in setOf("VF", "VOSTFR", "MULTI", "VO", "OTHER")) {
                                        IconButton(onClick = { languageOrder = languageOrder.filterNot { it == name } }) {
                                            Icon(Icons.Filled.Close, t("Retirer") + " " + name)
                                        }
                                    }
                                }
                            }
                            if (visibleLanguages < languageOrder.size) {
                                TextButton(
                                    onClick = {
                                        visibleLanguages = (visibleLanguages + 10)
                                            .coerceAtMost(languageOrder.size)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                        .testTag("priority_languages_show_more"),
                                ) {
                                    Text(t("Afficher la suite") +
                                        " (${languageOrder.size - visibleLanguages})")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(sourcesOrder.map { it.first }, languageOrder)
                onSaveCriteria(
                    playbackCriteria.map { it.id },
                    downloadCriteria.map { it.id },
                    preferDirect,
                )
                onDismiss()
            }) { Text(t("Enregistrer")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Annuler")) } },
    )
}

@Composable
private fun ReorderablePriorityRow(
    index: Int,
    total: Int,
    label: String,
    onMove: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${index + 1}",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(
            label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { onMove(-1) }, enabled = index > 0) {
            Icon(Icons.Filled.KeyboardArrowUp, t("Monter") + " " + label)
        }
        IconButton(onClick = { onMove(1) }, enabled = index < total - 1) {
            Icon(Icons.Filled.KeyboardArrowDown, t("Descendre") + " " + label)
        }
    }
}

private fun <T> List<T>.moved(index: Int, delta: Int): List<T> {
    val target = index + delta
    if (index !in indices || target !in indices) return this
    return toMutableList().apply { add(target, removeAt(index)) }
}
