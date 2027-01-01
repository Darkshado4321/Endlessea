package dev.endlesssea.app.ui.surfaces

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.crossapp.ContrastChecker
import dev.endlesssea.app.crossapp.InboxGroup
import dev.endlesssea.app.crossapp.InboxItem
import dev.endlesssea.app.crossapp.InboxState
import dev.endlesssea.app.crossapp.InboxTriage
import dev.endlesssea.app.crossapp.JustifiedGrid
import dev.endlesssea.app.crossapp.PosterTile
import dev.endlesssea.app.crossapp.QueueRepeat
import dev.endlesssea.app.crossapp.TitleNote
import dev.endlesssea.app.crossapp.TitleNotes
import dev.endlesssea.app.crossapp.TrashBin
import dev.endlesssea.app.crossapp.TrashEntry
import dev.endlesssea.app.crossapp.TrashKind
import dev.endlesssea.app.crossapp.TrashPolicy
import dev.endlesssea.app.crossapp.WatchQueue
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.inedit.WhereWasI
import dev.endlesssea.app.inedit.WhereWasIFacts
import dev.endlesssea.app.refplus.SectionsPersonnalisees
import dev.endlesssea.app.transposable.LibraryFilterSet
import dev.endlesssea.app.transposable.TriState
import dev.endlesssea.app.ui.components.EsButton
import dev.endlesssea.app.ui.components.EsButtonRole
import dev.endlesssea.app.ui.components.EsChipAction
import dev.endlesssea.app.ui.components.EsIconButton
import dev.endlesssea.app.ui.components.EsToggleButton
import dev.endlesssea.app.ui.search.SearchItemUi
import dev.endlesssea.app.ui.theme.PosterPaletteSpec

/**
 * Composants surfaces tranche 15 : boutons du système unifié (états
 * normal/pressé/sélectionné/chargement/succès/erreur, 48 dp, focus TV),
 * cartes lisibles, aucun nom d'autre application, textes neutres.
 */

@Composable
fun SurfacesCard(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
        ),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                t(title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    t(subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content()
        }
    }
}

@Composable
private fun PosterThumb(url: String?, title: String, widthDp: Int = 84, heightDp: Int = 126) {
    Box(
        Modifier
            .width(widthDp.dp)
            .height(heightDp.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        SafeAsyncImage(
            url = url,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            targetWidthDp = widthDp.toFloat(),
            targetHeightDp = heightDp.toFloat(),
        )
    }
}

// ---------------------------------------------------------------- À suivre (accueil)
@Composable
fun NextUpRow(
    items: List<SurfacesLogic.NextUpItem>,
    onOpen: (String) -> Unit,
    onQueue: (SurfacesLogic.NextUpItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    SurfacesCard(
        title = "À suivre",
        subtitle = "Épisode terminé, suite connue déjà disponible — distinct de « Reprendre ».",
        modifier = modifier,
        testTag = "surfaces_next_up",
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.candidate.mediaId }) { item ->
                Column(Modifier.width(128.dp)) {
                    Box(
                        Modifier
                            .clickable { onOpen(item.candidate.mediaId) }
                            .semantics {
                                contentDescription =
                                    "${item.candidate.title}. ${item.reasonFr}. Ouvrir la fiche."
                            },
                    ) {
                        PosterThumb(
                            item.candidate.posterUrl ?: item.candidate.bannerUrl,
                            item.candidate.title,
                            widthDp = 128,
                            heightDp = 180,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        item.candidate.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        t(item.reasonFr),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                    )
                    EsButton(
                        label = t("Mettre en file"),
                        onClick = { onQueue(item) },
                        icon = Icons.Filled.Add,
                        role = EsButtonRole.Ghost,
                        modifier = Modifier.testTag("next_up_queue_${item.candidate.mediaId}"),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- file « À suivre »
@Composable
fun WatchQueueCard(
    queue: WatchQueue,
    onOpen: (String) -> Unit,
    onChange: (WatchQueue) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (queue.entries.isEmpty()) return
    var visibleQueueEntries by remember { mutableStateOf(8) }
    SurfacesCard(
        title = "Ma file à suivre",
        subtitle = "${queue.entries.size} titre(s) en file, gardés sur cet appareil.",
        modifier = modifier,
        testTag = "surfaces_queue",
    ) {
        queue.entries.take(visibleQueueEntries).forEachIndexed { index, entry ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "${index + 1}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(24.dp),
                )
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { onOpen(entry.titleId) }
                        .semantics { contentDescription = "${entry.title}. Ouvrir la fiche." }
                        .padding(vertical = 8.dp),
                ) {
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    entry.episodeLabel?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                EsIconButton(
                    icon = Icons.Filled.ArrowUpward,
                    contentDescription = t("Monter dans la file"),
                    onClick = { onChange(queue.move(index, (index - 1).coerceAtLeast(0))) },
                    enabled = index > 0,
                )
                EsIconButton(
                    icon = Icons.Filled.ArrowDownward,
                    contentDescription = t("Descendre dans la file"),
                    onClick = {
                        onChange(queue.move(index, (index + 1).coerceAtMost(queue.entries.lastIndex)))
                    },
                    enabled = index < queue.entries.lastIndex,
                )
                EsIconButton(
                    icon = Icons.Filled.Close,
                    contentDescription = t("Retirer de la file"),
                    onClick = { onChange(queue.removeAt(index)) },
                )
            }
        }
        if (visibleQueueEntries < queue.entries.size) {
            EsButton(
                label = t("Afficher la suite") +
                    " (${queue.entries.size - visibleQueueEntries})",
                onClick = {
                    visibleQueueEntries =
                        (visibleQueueEntries + 8).coerceAtMost(queue.entries.size)
                },
                role = EsButtonRole.Ghost,
                modifier = Modifier.fillMaxWidth().testTag("surfaces_queue_show_more"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EsToggleButton(
                label = t("Mélanger"),
                selected = queue.shuffled,
                selectedLabel = t("Mélangé"),
                icon = Icons.Filled.Shuffle,
                onClick = {
                    onChange(queue.setShuffled(!queue.shuffled, System.currentTimeMillis()))
                },
            )
            EsButton(
                label = when (queue.repeat) {
                    QueueRepeat.OFF -> t("Répétition : non")
                    QueueRepeat.ALL -> t("Répétition : tout")
                    QueueRepeat.ONE -> t("Répétition : un")
                },
                onClick = { onChange(queue.cycleRepeat()) },
                icon = Icons.Filled.Refresh,
                role = EsButtonRole.Secondary,
            )
            EsButton(
                label = t("Vider"),
                onClick = { onChange(queue.clearAll()) },
                icon = Icons.Filled.Delete,
                role = EsButtonRole.Danger,
            )
        }
    }
}

// ---------------------------------------------------------------- boîte nouveautés
@Composable
fun InboxCard(
    items: List<InboxItem>,
    onOpen: (String) -> Unit,
    onChange: (List<InboxItem>) -> Unit,
    onQueue: (InboxItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = remember(items) { System.currentTimeMillis() }
    val groups = remember(items, now) { InboxTriage.grouped(items, now) }
    if (groups.isEmpty()) return
    var undoSnapshot by remember { mutableStateOf<List<InboxItem>?>(null) }
    var visibleByGroup by remember(items.size, items.firstOrNull()?.id) {
        mutableStateOf<Map<String, Int>>(emptyMap())
    }
    SurfacesCard(
        title = "Nouveautés à trier",
        subtitle = "Titres de votre bibliothèque avec des épisodes à voir. Reportez, mettez en file ou ignorez — tout est réversible.",
        modifier = modifier,
        testTag = "surfaces_inbox",
    ) {
        groups.forEach { (group, groupItems) ->
            val visibleCount = visibleByGroup[group.name] ?: minOf(8, groupItems.size)
            Text(
                t(group.labelFr),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            groupItems.take(visibleCount).forEach { item ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .clickable { onOpen(item.titleId) }
                            .padding(vertical = 8.dp),
                    ) {
                        Text(item.title, style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        item.episodeLabel?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    EsIconButton(
                        icon = Icons.Filled.PushPin,
                        contentDescription = if (item.pinned) t("Désépingler") else t("Épingler"),
                        selected = item.pinned,
                        onClick = {
                            onChange(items.map {
                                if (it.id == item.id) it.copy(pinned = !it.pinned) else it
                            })
                        },
                    )
                    EsButton(
                        label = t("File"),
                        onClick = {
                            onQueue(item)
                            onChange(items.map {
                                if (it.id == item.id) it.copy(state = InboxState.QUEUED) else it
                            })
                        },
                        role = EsButtonRole.Ghost,
                    )
                    EsButton(
                        label = t("Reporter"),
                        onClick = {
                            val until = InboxTriage.snoozeOptionsFr(now)[2].second
                            onChange(items.map {
                                if (it.id == item.id) InboxTriage.snooze(it, until) else it
                            })
                        },
                        role = EsButtonRole.Ghost,
                    )
                    EsIconButton(
                        icon = Icons.Filled.Close,
                        contentDescription = t("Ignorer cette nouveauté"),
                        onClick = {
                            undoSnapshot = items
                            onChange(items.map {
                                if (it.id == item.id) it.copy(state = InboxState.IGNORED) else it
                            })
                        },
                    )
                }
            }
            if (visibleCount < groupItems.size) {
                TextButton(
                    onClick = {
                        visibleByGroup = visibleByGroup +
                            (group.name to (visibleCount + 8).coerceAtMost(groupItems.size))
                    },
                    modifier = Modifier.fillMaxWidth()
                        .testTag("surfaces_inbox_show_more_${group.name}"),
                ) {
                    Text(t("Afficher la suite") + " (${groupItems.size - visibleCount})")
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EsButton(
                label = t("Tout ignorer"),
                onClick = {
                    val ids = InboxTriage.visible(items, now).map { it.id }.toSet()
                    val (next, touched) = InboxTriage.markAll(items, ids, InboxState.IGNORED)
                    if (touched.isNotEmpty()) {
                        undoSnapshot = items
                        onChange(next)
                    }
                },
                role = EsButtonRole.Secondary,
            )
            if (undoSnapshot != null) {
                EsButton(
                    label = t("Annuler"),
                    onClick = {
                        undoSnapshot?.let(onChange)
                        undoSnapshot = null
                    },
                    role = EsButtonRole.Primary,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- notes + fil + récap (fiche)
@Composable
fun TitleNotesCard(
    mediaId: String,
    title: String,
    modifier: Modifier = Modifier,
    onNotesChanged: (Int) -> Unit = {},
) {
    val context = LocalContext.current
    var allNotes by remember(mediaId) { mutableStateOf(SurfacesStore.notes(context)) }
    var draft by remember(mediaId) { mutableStateOf("") }
    var draftTags by remember(mediaId) { mutableStateOf("") }
    var editingId by remember(mediaId) { mutableStateOf<String?>(null) }
    var query by remember(mediaId) { mutableStateOf("") }
    var showTrash by remember(mediaId) { mutableStateOf(false) }
    var feedback by remember(mediaId) { mutableStateOf<String?>(null) }

    fun persist(next: List<TitleNote>) {
        // Corbeille bornée : purge des notes supprimées depuis 30 jours.
        val (kept, _) = TitleNotes.purgeExpired(next, System.currentTimeMillis())
        allNotes = kept
        SurfacesStore.saveNotes(context, kept)
        onNotesChanged(TitleNotes.forTitle(kept, mediaId).size)
    }

    val mine = TitleNotes.forTitle(allNotes, mediaId)
    val shown = if (query.isBlank()) mine else TitleNotes.search(mine, query)
    val trashed = allNotes.filter { it.titleId == mediaId && it.trashedAtMs != null }
    var visibleNotes by remember(mediaId, query, shown.size) {
        mutableStateOf(minOf(8, shown.size))
    }
    var visibleTrashedNotes by remember(mediaId, trashed.size) {
        mutableStateOf(minOf(8, trashed.size))
    }
    val trashEntries = trashed.map {
        TrashEntry(
            id = it.id, kind = TrashKind.LIBRARY_ENTRY, label = it.text.take(60),
            sizeBytes = it.text.length.toLong(),
            trashedAtMs = it.trashedAtMs ?: 0L, restoreRef = it.id,
        )
    }

    SurfacesCard(
        title = "Mes notes sur ce titre",
        subtitle = "Privées, sur cet appareil. Théories, repères, où vous en étiez dans l'histoire.",
        modifier = modifier,
        testTag = "surfaces_notes",
    ) {
        if (mine.size > 2) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(t("Filtrer mes notes")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (shown.isEmpty()) {
            Text(
                t(if (mine.isEmpty()) "Aucune note pour l'instant." else "Aucune note ne correspond au filtre."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        shown.take(visibleNotes).forEach { note ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(note.text, style = MaterialTheme.typography.bodyMedium)
                    val meta = buildList {
                        if (note.pinned) add(t("Épinglée"))
                        if (note.tags.isNotEmpty()) add(note.tags.joinToString(" ") { "#$it" })
                        add("${TitleNotes.wordCount(note.text)} mot(s)")
                    }.joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                EsIconButton(
                    icon = Icons.Filled.PushPin,
                    contentDescription = if (note.pinned) t("Désépingler la note") else t("Épingler la note"),
                    selected = note.pinned,
                    onClick = {
                        persist(allNotes.map {
                            if (it.id == note.id) {
                                it.copy(pinned = !it.pinned, updatedAtMs = System.currentTimeMillis())
                            } else it
                        })
                    },
                )
                EsIconButton(
                    icon = Icons.Filled.Edit,
                    contentDescription = t("Modifier la note"),
                    onClick = {
                        editingId = note.id
                        draft = note.text
                        draftTags = note.tags.joinToString(", ")
                    },
                )
                EsIconButton(
                    icon = Icons.Filled.Delete,
                    contentDescription = t("Mettre la note à la corbeille"),
                    onClick = {
                        persist(allNotes.map {
                            if (it.id == note.id) TitleNotes.trash(it, System.currentTimeMillis()) else it
                        })
                        feedback = t("Note mise à la corbeille (restaurable 30 jours).")
                    },
                )
            }
        }
        if (visibleNotes < shown.size) {
            EsButton(
                label = t("Afficher la suite") + " (${shown.size - visibleNotes})",
                onClick = {
                    visibleNotes = (visibleNotes + 8).coerceAtMost(shown.size)
                },
                role = EsButtonRole.Ghost,
                modifier = Modifier.fillMaxWidth().testTag("surfaces_notes_show_more"),
            )
        }
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it.take(4_000) },
            label = { Text(t(if (editingId == null) "Nouvelle note" else "Modifier la note")) },
            modifier = Modifier.fillMaxWidth().testTag("surfaces_note_input"),
            minLines = 2,
        )
        OutlinedTextField(
            value = draftTags,
            onValueChange = { draftTags = it.take(200) },
            label = { Text(t("Étiquettes (séparées par des virgules)")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EsButton(
                label = t(if (editingId == null) "Ajouter la note" else "Enregistrer"),
                onClick = {
                    val text = draft.trim()
                    if (text.isEmpty()) {
                        feedback = t("Écrivez d'abord votre note.")
                        return@EsButton
                    }
                    val now = System.currentTimeMillis()
                    val tags = draftTags.split(',').map { it.trim().removePrefix("#") }
                        .filter { it.isNotEmpty() }.take(8).toSet()
                    val next = if (editingId == null) {
                        allNotes + TitleNote(
                            id = "note:$mediaId:$now",
                            titleId = mediaId,
                            text = text,
                            tags = tags,
                            createdAtMs = now,
                            updatedAtMs = now,
                        )
                    } else {
                        allNotes.map {
                            if (it.id == editingId) {
                                it.copy(text = text, tags = tags, updatedAtMs = now)
                            } else it
                        }
                    }
                    persist(next)
                    draft = ""
                    draftTags = ""
                    editingId = null
                    feedback = t("Note enregistrée sur cet appareil.")
                },
                icon = Icons.Filled.Check,
                role = EsButtonRole.Primary,
                modifier = Modifier.testTag("surfaces_note_save"),
            )
            if (editingId != null) {
                EsButton(
                    label = t("Annuler"),
                    onClick = { editingId = null; draft = ""; draftTags = "" },
                    role = EsButtonRole.Ghost,
                )
            }
            if (mine.isNotEmpty()) {
                EsButton(
                    label = t("Partager mes notes"),
                    onClick = {
                        val markdown = TitleNotes.exportMarkdown(mine, { title }) { ms ->
                            val totalSec = ms / 1000
                            "%d:%02d".format(totalSec / 60, totalSec % 60)
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, title)
                            putExtra(Intent.EXTRA_TEXT, markdown)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, t("Partager mes notes")))
                        }.onFailure { feedback = t("Partage impossible sur cet appareil.") }
                    },
                    icon = Icons.Filled.Share,
                    role = EsButtonRole.Secondary,
                )
            }
        }
        if (trashed.isNotEmpty()) {
            EsToggleButton(
                label = t("Corbeille (${trashed.size})"),
                selected = showTrash,
                selectedLabel = t("Masquer la corbeille"),
                onClick = { showTrash = !showTrash },
            )
            if (showTrash) {
                Text(
                    TrashBin.summaryFr(trashEntries),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                trashed.take(visibleTrashedNotes).forEach { note ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            note.text.take(80),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val daysLeft = TrashBin.daysLeft(
                            TrashEntry(
                                id = note.id, kind = TrashKind.LIBRARY_ENTRY,
                                label = note.text.take(40),
                                trashedAtMs = note.trashedAtMs ?: 0L,
                                restoreRef = note.id,
                            ),
                            TrashPolicy(),
                            System.currentTimeMillis(),
                        )
                        if (daysLeft != null) {
                            Text(t("encore $daysLeft j"), style = MaterialTheme.typography.bodySmall)
                        }
                        EsButton(
                            label = t("Restaurer"),
                            onClick = {
                                val (restoredEntries, restored) =
                                    TrashBin.restore(trashEntries, note.id)
                                if (restored != null && restoredEntries.size < trashEntries.size) {
                                    persist(allNotes.map {
                                        if (it.id == note.id) TitleNotes.restore(it) else it
                                    })
                                    feedback = t("Note restaurée.")
                                }
                            },
                            role = EsButtonRole.Secondary,
                        )
                    }
                }
                if (visibleTrashedNotes < trashed.size) {
                    EsButton(
                        label = t("Afficher la suite") +
                            " (${trashed.size - visibleTrashedNotes})",
                        onClick = {
                            visibleTrashedNotes = (visibleTrashedNotes + 8)
                                .coerceAtMost(trashed.size)
                        },
                        role = EsButtonRole.Ghost,
                        modifier = Modifier.fillMaxWidth()
                            .testTag("surfaces_trashed_notes_show_more"),
                    )
                }
            }
        }
        feedback?.let {
            Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun TitleThreadCard(
    thread: SurfacesLogic.TitleThread,
    recapFacts: WhereWasIFacts?,
    modifier: Modifier = Modifier,
) {
    val recap = recapFacts?.let { WhereWasI.recap(it, System.currentTimeMillis()) }
    if (!thread.hasAnything && recap == null) return
    SurfacesCard(
        title = "Votre fil",
        subtitle = "Ce que vous avez déjà fait de ce titre, sur cet appareil.",
        modifier = modifier,
        testTag = "surfaces_title_thread",
    ) {
        thread.linesFr.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconDot()
                Text(t(line), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (recap != null && recapFacts != null && recapFacts.lastWatchedAtMs > 0L) {
            Text(
                t(recap.headlineFr),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            recap.linesFr.forEach { line ->
                Text(t(line), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun IconDot() {
    Box(
        Modifier
            .padding(top = 7.dp)
            .size(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(MaterialTheme.colorScheme.primary),
    )
}

// ---------------------------------------------------------------- favori du jour
@Composable
fun FavoritePickCard(
    favorites: List<SearchItemUi>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var offset by remember { mutableIntStateOf(0) }
    val epochDay = remember { java.time.LocalDate.now().toEpochDay() }
    val pick = remember(favorites, epochDay, offset) {
        SurfacesLogic.favoritePick(favorites, epochDay, offset)
    } ?: return
    SurfacesCard(
        title = "Un favori pour aujourd'hui",
        modifier = modifier,
        testTag = "surfaces_favorite_pick",
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.clickable { onOpen(pick.item.id) }) {
                PosterThumb(pick.item.posterUrl ?: pick.item.bannerUrl, pick.item.title)
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(pick.item.title, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                Text(t(pick.reasonFr), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EsButton(
                        label = t("Voir la fiche"),
                        onClick = { onOpen(pick.item.id) },
                        role = EsButtonRole.Primary,
                    )
                    EsButton(
                        label = t("Un autre"),
                        onClick = { offset += 1 },
                        icon = Icons.Filled.Refresh,
                        role = EsButtonRole.Ghost,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- collection : mosaïque + stats
@Composable
fun CollectionCoverMosaic(items: List<SearchItemUi>, modifier: Modifier = Modifier) {
    val posters = SurfacesLogic.mosaicPosters(items)
    if (posters.isEmpty()) return
    Row(
        modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(16.dp)),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        posters.forEach { url ->
            Box(Modifier.weight(1f).fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant)) {
                SafeAsyncImage(
                    url = url,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    targetWidthDp = 120f,
                    targetHeightDp = 120f,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- mur justifié (bibliothèque)
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun JustifiedPosterWall(
    items: List<SearchItemUi>,
    onOpen: (SearchItemUi) -> Unit,
    onLongClick: ((SearchItemUi) -> Unit)? = null,
    selectedIds: Set<String> = emptySet(),
    columns: Int = 3,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        val width = maxWidth.value
        val tiles = items.map { item ->
            PosterTile(
                id = item.id,
                aspectRatio = if (item.bannerUrl != null && item.posterUrl == null) 1.78f else 0.67f,
                groupKey = item.year?.toString(),
            )
        }
        val layout = remember(items, width, columns) {
            JustifiedGrid.layout(
                tiles = tiles,
                containerWidth = width,
                targetRowHeight = JustifiedGrid.targetHeightForColumns(width, columns, spacing = 6f),
                spacing = 6f,
            )
        }
        val byId = items.associateBy { it.id }
        Box(Modifier.fillMaxWidth().height(layout.totalHeight.dp)) {
            layout.tiles.forEach { placed ->
                val item = byId[placed.id] ?: return@forEach
                val selected = item.id in selectedIds
                Box(
                    Modifier
                        .offset(x = placed.x.dp, y = placed.y.dp)
                        .width(placed.width.dp)
                        .height(placed.height.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .then(
                            if (selected) {
                                Modifier.border(
                                    3.dp, MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(14.dp),
                                )
                            } else Modifier,
                        )
                        .combinedClickable(onClick = { onOpen(item) }, onLongClick = { onLongClick?.invoke(item) })
                        .semantics {
                            contentDescription = item.title +
                                if (selected) ". Sélectionné." else ". Ouvrir la fiche."
                        }
                        .testTag("justified_${item.id}"),
                ) {
                    SafeAsyncImage(
                        url = item.posterUrl ?: item.bannerUrl,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        targetWidthDp = placed.width,
                        targetHeightDp = placed.height,
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                                ),
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(
                            item.title,
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (selected) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(28.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.material3.Icon(
                                Icons.Filled.Check,
                                contentDescription = t("Sélectionné"),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- filtres trois états (bibliothèque)
@Composable
fun TriStateChip(
    label: String,
    count: Int,
    state: TriState,
    onCycle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val suffix = when (state) {
        TriState.IGNORED -> ""
        TriState.INCLUDE -> " : seulement"
        TriState.EXCLUDE -> " : sauf"
    }
    EsChipAction(
        label = t("$label ($count)$suffix"),
        onClick = onCycle,
        selected = state != TriState.IGNORED,
        modifier = modifier.semantics {
            contentDescription = "$label, $count titre(s). État : " +
                when (state) {
                    TriState.IGNORED -> "indifférent"
                    TriState.INCLUDE -> "seulement ceux-ci"
                    TriState.EXCLUDE -> "sauf ceux-ci"
                } + ". Toucher pour changer."
        },
    )
}

@Composable
fun LibraryFiltersBar(
    filters: LibraryFilterSet,
    counts: Map<String, Int>,
    saved: List<SurfacesStore.SavedFilter>,
    onChange: (LibraryFilterSet) -> Unit,
    onSaveCurrent: (String) -> Unit,
    onDeleteSaved: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var saveOpen by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("") }
    var visibleSavedFilters by remember(saved.size) {
        mutableStateOf(minOf(8, saved.size))
    }
    val orderedSavedFilters = saved.sortedByDescending { it.filters == filters }
    SurfacesCard(
        title = "Filtres précis",
        subtitle = "Touchez une puce : seulement, sauf, puis indifférent. Compteurs réels de la liste affichée.",
        modifier = modifier,
        testTag = "surfaces_library_filters",
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TriStateChip(t("Favoris"), counts["favorite"] ?: 0, filters.favorite,
                        { onChange(filters.copy(favorite = filters.favorite.next())) })
                    TriStateChip(t("À voir"), counts["unseen"] ?: 0, filters.unseen,
                        { onChange(filters.copy(unseen = filters.unseen.next())) })
                    TriStateChip(t("Commencés"), counts["started"] ?: 0, filters.started,
                        { onChange(filters.copy(started = filters.started.next())) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TriStateChip(t("Terminés"), counts["completed"] ?: 0, filters.completed,
                        { onChange(filters.copy(completed = filters.completed.next())) })
                    TriStateChip(t("Hors ligne"), counts["downloaded"] ?: 0, filters.downloaded,
                        { onChange(filters.copy(downloaded = filters.downloaded.next())) })
                    TriStateChip(t("Suivis"), counts["tracked"] ?: 0, filters.tracked,
                        { onChange(filters.copy(tracked = filters.tracked.next())) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (filters.isActive) {
                EsButton(
                    label = t("Tout effacer"),
                    onClick = { onChange(LibraryFilterSet()) },
                    role = EsButtonRole.Ghost,
                )
                EsButton(
                    label = t("Enregistrer ce filtre"),
                    onClick = { saveOpen = true },
                    role = EsButtonRole.Secondary,
                )
            }
        }
        if (saved.isNotEmpty()) {
            Text(t("Filtres enregistrés"), style = MaterialTheme.typography.labelLarge)
            orderedSavedFilters.take(visibleSavedFilters).forEach { entry ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EsChipAction(
                        label = entry.label,
                        onClick = { onChange(entry.filters) },
                        selected = filters == entry.filters,
                        modifier = Modifier.weight(1f),
                    )
                    EsIconButton(
                        icon = Icons.Filled.Delete,
                        contentDescription = t("Supprimer le filtre ${entry.label}"),
                        onClick = { onDeleteSaved(entry.label) },
                    )
                }
            }
            if (visibleSavedFilters < orderedSavedFilters.size) {
                EsButton(
                    label = t("Afficher la suite") +
                        " (${orderedSavedFilters.size - visibleSavedFilters})",
                    onClick = {
                        visibleSavedFilters = (visibleSavedFilters + 8)
                            .coerceAtMost(orderedSavedFilters.size)
                    },
                    role = EsButtonRole.Ghost,
                    modifier = Modifier.fillMaxWidth()
                        .testTag("surfaces_saved_filters_show_more"),
                )
            }
        }
    }
    if (saveOpen) {
        AlertDialog(
            onDismissRequest = { saveOpen = false },
            title = { Text(t("Enregistrer ce filtre")) },
            text = {
                OutlinedTextField(
                    value = saveName,
                    onValueChange = { saveName = it.take(60) },
                    label = { Text(t("Nom du filtre")) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (saveName.isNotBlank()) {
                            onSaveCurrent(saveName.trim())
                            saveName = ""
                            saveOpen = false
                        }
                    },
                ) { Text(t("Enregistrer")) }
            },
            dismissButton = {
                TextButton(onClick = { saveOpen = false }) { Text(t("Annuler")) }
            },
        )
    }
}

// ---------------------------------------------------------------- sections personnalisées (accueil)
@Composable
fun CustomSectionEditor(
    existing: List<SectionsPersonnalisees.Section>,
    previewCount: (SectionsPersonnalisees.Section) -> Int,
    onSave: (SectionsPersonnalisees.Section) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var genres by remember { mutableStateOf("") }
    var excluded by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SectionsPersonnalisees.Tri.NOTE) }
    val section = SectionsPersonnalisees.Section(
        titre = title,
        genres = genres.split(',').map { it.trim() }.filter { it.isNotEmpty() },
        genresExclus = excluded.split(',').map { it.trim() }.filter { it.isNotEmpty() },
        requete = query,
        tri = sort,
    )
    val problems = SectionsPersonnalisees.problemes(section, existing.map { it.titre })
    val count = if (problems.isEmpty()) previewCount(section) else 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Nouvelle rangée personnalisée")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it.take(60) },
                    label = { Text(t("Titre de la rangée")) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(genres, { genres = it },
                    label = { Text(t("Genres requis (virgules)")) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(excluded, { excluded = it },
                    label = { Text(t("Genres exclus (virgules)")) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(query, { query = it },
                    label = { Text(t("Titre contient (optionnel)")) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionsPersonnalisees.Tri.entries.forEach { tri ->
                        EsChipAction(
                            label = when (tri) {
                                SectionsPersonnalisees.Tri.NOTE -> t("Note")
                                SectionsPersonnalisees.Tri.ALPHABETIQUE -> t("A-Z")
                                SectionsPersonnalisees.Tri.RECENT -> t("Récents")
                                else -> t("Tendance")
                            },
                            onClick = { sort = tri },
                            selected = sort == tri,
                        )
                    }
                }
                if (problems.isNotEmpty()) {
                    problems.forEach {
                        Text(t(it), color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text(
                        t("Aperçu : $count titre(s) de vos catalogues et de votre bibliothèque entreraient dans cette rangée."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (problems.isEmpty()) onSave(section) },
                enabled = problems.isEmpty(),
            ) { Text(t("Créer la rangée")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(t("Annuler")) }
        },
    )
}

// ---------------------------------------------------------------- couleur affiche vérifiée
/**
 * Preuve visible de la couleur par affiche : ratios de contraste calculés
 * (WCAG) des paires texte/fond réellement utilisées par la palette.
 */
@Composable
fun PosterContrastProof(spec: PosterPaletteSpec, modifier: Modifier = Modifier) {
    val pairs = listOf(
        t("Accent") to ContrastChecker.contrastRatio(spec.accent, spec.backgroundTint),
        t("Texte sur accent") to ContrastChecker.contrastRatio(spec.onAccent, spec.accent),
        t("Chip sélectionné") to ContrastChecker.contrastRatio(spec.chipSelectedFg, spec.chipSelectedBg),
        t("Chip au repos") to ContrastChecker.contrastRatio(spec.chipIdleFg, spec.chipIdleBg),
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        pairs.forEach { (label, ratio) ->
            val grade = ContrastChecker.grade(ratio)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(label, style = MaterialTheme.typography.bodySmall)
                Text(
                    "${"%.1f".format(ratio).replace('.', ',')}:1 · ${t(grade.labelFr)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ratio >= 4.5) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
        }
        // Échantillons réels de la palette (aperçu = couleurs effectives).
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                spec.accent, spec.secondaryAccent, spec.accentContainer,
                spec.backgroundTint, spec.surfaceContainerTint, spec.outlineTint,
            ).forEach { argb ->
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(argb))
                        .border(
                            1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            RoundedCornerShape(8.dp),
                        )
                        .semantics {
                            contentDescription = "Couleur ${Integer.toHexString(argb)}"
                        },
                )
            }
        }
        // Voile minimal calculé pour du texte sur l'accent (preuve du calcul).
        val scrim = ContrastChecker.scrimOpacityForText(spec.accent, whiteText = true)
        Text(
            t("Voile minimal pour texte blanc sur l'accent : ${(scrim * 100).toInt()} %."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

