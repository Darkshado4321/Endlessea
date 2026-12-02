package dev.endlesssea.app.ui.extensions

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** One ordered list. First is tried first. Languages are not repeated per source. */
@Composable
internal fun SourcePriorityDialog(
    sources: List<Pair<String, String>>,
    order: List<String>,
    languages: List<String>,
    onSave: (List<String>, List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var sourcesOrder by remember(sources, order) {
        mutableStateOf(sources.sortedBy { (id, name) ->
            val index = order.indexOfFirst { it.equals(id, true) || it.equals(name, true) }
            if (index < 0) order.size else index
        })
    }
    var languageOrder by remember(languages) { mutableStateOf(languages) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dev.endlesssea.app.i18n.t("Priorité des sources")) },
        text = {
            androidx.compose.foundation.layout.Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
            ) {
                Text(
                    dev.endlesssea.app.i18n.t("Le premier est essayé en premier. Une seule liste de langues, pour toutes les sources."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                sourcesOrder.forEachIndexed { index, (id, name) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(
                            name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { sourcesOrder = sourcesOrder.moved(index, -1) }, enabled = index > 0) {
                            Icon(Icons.Filled.KeyboardArrowUp, dev.endlesssea.app.i18n.t("Monter"))
                        }
                        IconButton(
                            onClick = { sourcesOrder = sourcesOrder.moved(index, 1) },
                            enabled = index < sourcesOrder.lastIndex,
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, dev.endlesssea.app.i18n.t("Descendre"))
                        }
                    }
                }
                Text(
                    dev.endlesssea.app.i18n.t("Langues"),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
                languageOrder.forEachIndexed { index, name ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}", modifier = Modifier.padding(end = 8.dp))
                        Text(name, modifier = Modifier.weight(1f), maxLines = 1)
                        IconButton(onClick = { languageOrder = languageOrder.moved(index, -1) }, enabled = index > 0) {
                            Icon(Icons.Filled.KeyboardArrowUp, dev.endlesssea.app.i18n.t("Monter"))
                        }
                        IconButton(
                            onClick = { languageOrder = languageOrder.moved(index, 1) },
                            enabled = index < languageOrder.lastIndex,
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, dev.endlesssea.app.i18n.t("Descendre"))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(sourcesOrder.map { it.first }, languageOrder)
                onDismiss()
            }) { Text(dev.endlesssea.app.i18n.t("Enregistrer")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dev.endlesssea.app.i18n.t("Annuler")) } },
    )
}

private fun <T> List<T>.moved(index: Int, delta: Int): List<T> {
    val target = index + delta
    if (index !in indices || target !in indices) return this
    return toMutableList().apply { add(target, removeAt(index)) }
}
