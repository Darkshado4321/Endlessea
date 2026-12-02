package dev.endlesssea.app.ui.details

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.downloads.ServerRank

@Composable
internal fun ServerOrderBlock(
    servers: List<String>,
    inactive: Set<String>,
    ranks: Map<String, ServerRank>,
    showRanks: Boolean,
    onMove: (Int, Int) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onRank: (String, ServerRank) -> Unit,
    resolutions: Map<String, String> = emptyMap(),
) {
    dev.endlesssea.app.ui.components.ReorderableColumn(
        items = servers,
        key = { it },
        onMove = onMove,
    ) { server, index, dragging, handle ->
        Column {
            dev.endlesssea.app.ui.components.ServerPriorityRow(
                rank = index + 1,
                server = server,
                active = server !in inactive,
                dragging = dragging,
                onToggle = { on -> onToggle(server, on) },
                handleModifier = handle,
            )
            resolutions[server]?.takeIf { it.isNotBlank() }?.let { labels ->
                Text(
                    labels,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
                )
            }
            if (showRanks && server !in inactive) {
                val rank = ranks[server] ?: ServerRank()
                Text(dev.endlesssea.app.i18n.t("Langues"), style = MaterialTheme.typography.labelMedium)
                RankLine(rank.languages) { next -> onRank(server, rank.copy(languages = next)) }
                Text(dev.endlesssea.app.i18n.t("Qualités"), style = MaterialTheme.typography.labelMedium)
                RankLine(rank.qualities.map { labelOf(it) }) { next ->
                    onRank(server, rank.copy(qualities = next.map { codeOf(it) }))
                }
            }
        }
    }
}

@Composable
internal fun RankLine(order: List<String>, onChange: (List<String>) -> Unit) {
    val latest by rememberUpdatedState(order)
    dev.endlesssea.app.ui.components.ReorderableColumn(
        items = order,
        key = { it },
        onMove = { from, to ->
            val current = latest
            if (from == to || from !in current.indices || to !in current.indices) return@ReorderableColumn
            onChange(current.toMutableList().apply { add(to, removeAt(from)) })
        },
    ) { item, index, dragging, handle ->
        Row(
            handle.fillMaxWidth().padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${index + 1}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(
                item,
                style = MaterialTheme.typography.bodyLarge,
                color = if (dragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun labelOf(code: String) = when (code) {
    "Q4K" -> "2160p"
    "Q1440" -> "1440p"
    "Q1080" -> "1080p"
    "Q720" -> "720p"
    "Q480" -> "480p"
    "Q360" -> "360p"
    else -> "?"
}

private fun codeOf(label: String) = when (label) {
    "2160p" -> "Q4K"
    "1440p" -> "Q1440"
    "1080p" -> "Q1080"
    "720p" -> "Q720"
    "480p" -> "Q480"
    "360p" -> "Q360"
    else -> "UNKNOWN"
}
